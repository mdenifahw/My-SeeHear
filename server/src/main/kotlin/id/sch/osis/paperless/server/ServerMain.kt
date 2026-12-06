package id.sch.osis.paperless.server

import id.sch.osis.paperless.domain.SampleData
import id.sch.osis.paperless.domain.UserAccount
import id.sch.osis.paperless.engine.MeetingEngine
import id.sch.osis.paperless.protocol.ClientCommand
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.protocol.OsisJson
import id.sch.osis.paperless.protocol.ServerEvent
import id.sch.osis.paperless.protocol.isFor
import io.ktor.http.ContentType
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

private class ConnectedClient(
    val userId: String,
    val session: DefaultWebSocketServerSession,
)

private class AccountStore(private val file: File) {
    fun load(): List<UserAccount> {
        if (!file.exists()) return SampleData.accounts()
        return runCatching {
            OsisJson.decodeFromString<List<UserAccount>>(file.readText())
        }.getOrElse { SampleData.accounts() }.ifEmpty { SampleData.accounts() }
    }

    fun save(accounts: List<UserAccount>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(OsisJson.encodeToString(accounts))
        }
    }
}

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val dataDir = File(System.getenv("MYSEEHEAR_DATA_DIR") ?: "data")
    val accountStore = AccountStore(File(dataDir, "accounts.json"))

    val mutex = Mutex()
    val engine = MeetingEngine(
        seedAccounts = accountStore.load(),
        initialDocument = null,
        seedAttendance = emptyList(),
        sessionTitle = "Belum Ada Ruang Rapat Aktif",
    )
    val clients = ConcurrentHashMap<String, ConnectedClient>()
    val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var lastPublishedDocId: String? = null

    suspend fun sendEvent(session: DefaultWebSocketServerSession, event: ServerEvent) {
        runCatching { session.send(Frame.Text(OsisJson.encodeToString<ServerEvent>(event))) }
    }

    suspend fun broadcastState() {
        val state = engine.state.value
        val doc = state.document
        if (doc != null && doc.id != lastPublishedDocId) {
            lastPublishedDocId = doc.id
            val docEvent = ServerEvent.DocumentPublished(doc)
            clients.values.forEach { sendEvent(it.session, docEvent) }
        }
        val compact = state.copy(document = null)
        val snap = ServerEvent.Snapshot(compact)
        clients.values.forEach { sendEvent(it.session, snap) }
    }

    // Broadcast notices to target users / roles
    serverScope.launch {
        engine.notices.collect { notice ->
            clients.values.forEach { c ->
                val profile = engine.profile(c.userId)
                if (profile != null && notice.isFor(profile)) {
                    sendEvent(c.session, notice)
                }
            }
        }
    }

    // 1-second authoritative tick (unlock expiration & break countdown)
    serverScope.launch {
        while (isActive) {
            delay(1000)
            var changed = false
            mutex.withLock {
                val before = engine.state.value.revision
                engine.tick()
                changed = engine.state.value.revision != before
            }
            if (changed) broadcastState()
        }
    }

    val lanIp = detectLanIp()
    println("============================================================")
    println("  My SeeHear Real-Time Server (OSIS 15)")
    println("  Local : ws://localhost:$port/ws")
    println("  Wi-Fi : ws://$lanIp:$port/ws")
    println("  Health: http://$lanIp:$port/health")
    println("  Admin : username=ketum  PIN=1234")
    println("============================================================")

    embeddedServer(Netty, host = "0.0.0.0", port = port) {
        install(WebSockets) {
            pingPeriod = 20.seconds
            timeout = 45.seconds
            maxFrameSize = 16L * 1024 * 1024 // 16 MB untuk dokumen laporan besar
        }

        routing {
            get("/health") {
                val st = engine.state.value
                val json = """{"status":"ok","app":"My SeeHear","session":"${st.session.title}","sessionStatus":"${st.session.status}","connected":${clients.size},"members":${st.users.size}}"""
                call.respondText(json, ContentType.Application.Json)
            }

            webSocket("/ws") {
                var authedUserId: String? = null
                try {
                    for (frame in incoming) {
                        if (frame !is Frame.Text) continue
                        val cmd = runCatching { OsisJson.decodeFromString<ClientCommand>(frame.readText()) }.getOrNull() ?: continue

                        if (cmd is ClientCommand.Hello) {
                            val profile = mutex.withLock { engine.authenticate(cmd.username, cmd.pin) }
                            if (profile == null) {
                                sendEvent(this, ServerEvent.AuthFailed("Username atau PIN salah."))
                                continue
                            }
                            if (!profile.isLeader && !profile.roomAccess) {
                                sendEvent(this, ServerEvent.AuthFailed("Hak masuk ruang rapat Anda sedang dinonaktifkan oleh Pimpinan Rapat."))
                                continue
                            }
                            authedUserId = profile.id
                            clients[profile.id] = ConnectedClient(profile.id, this)
                            sendEvent(this, ServerEvent.AuthOk(profile))
                            // Kirim dokumen aktif (jika ada) + snapshot lengkap ke klien yang baru terhubung
                            val current = engine.state.value
                            current.document?.let { sendEvent(this, ServerEvent.DocumentPublished(it)) }
                            sendEvent(this, ServerEvent.Snapshot(current.copy(document = null)))
                            continue
                        }

                        val uid = authedUserId ?: continue
                        val err = mutex.withLock {
                            val result = engine.handle(uid, cmd)
                            if (result == null && (cmd is ClientCommand.UpsertAccount || cmd is ClientCommand.DeleteAccount || cmd is ClientCommand.ImportAccounts || cmd is ClientCommand.SetRoomAccess)) {
                                accountStore.save(engine.exportAccounts())
                            }
                            result
                        }
                        if (err != null) {
                            sendEvent(this, ServerEvent.Notice(NoticeLevel.ERROR, err, uid))
                        } else {
                            broadcastState()
                        }
                    }
                } finally {
                    authedUserId?.let { uid ->
                        clients.remove(uid)
                        mutex.withLock { engine.disconnect(uid) }
                        broadcastState()
                    }
                }
            }
        }
    }.start(wait = true)
}

private fun detectLanIp(): String = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        ?.hostAddress ?: "127.0.0.1"
}.getOrDefault("127.0.0.1")
