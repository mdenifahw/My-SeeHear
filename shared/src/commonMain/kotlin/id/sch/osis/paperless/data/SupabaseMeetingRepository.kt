package id.sch.osis.paperless.data

import id.sch.osis.paperless.core.DeviceType
import id.sch.osis.paperless.domain.LeaderPosition
import id.sch.osis.paperless.domain.OrgCategory
import id.sch.osis.paperless.domain.RoomState
import id.sch.osis.paperless.domain.SampleData
import id.sch.osis.paperless.domain.UserAccount
import id.sch.osis.paperless.domain.UserProfile
import id.sch.osis.paperless.domain.UserRole
import id.sch.osis.paperless.engine.MeetingEngine
import id.sch.osis.paperless.protocol.ClientCommand
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.protocol.OsisJson
import id.sch.osis.paperless.protocol.ServerEvent
import id.sch.osis.paperless.protocol.isFor
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class SupabaseUserRow(
    val id: String,
    val username: String,
    val password: String,
    val name: String,
    val kelas: String = "",
    val jabatan: String = "Peserta Rapat",
    val role: String = "PARTICIPANT",
    @SerialName("leader_position") val leaderPosition: String? = null,
    val category: String = "SEKBID",
    val unit: String = "Sekbid 1",
    @SerialName("room_access") val roomAccess: Boolean = true,
) {
    fun toUserAccount(): UserAccount = UserAccount(
        profile = UserProfile(
            id = id,
            username = username,
            name = name,
            kelas = kelas,
            jabatan = jabatan,
            role = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.PARTICIPANT),
            leaderPosition = leaderPosition?.let { runCatching { LeaderPosition.valueOf(it) }.getOrNull() },
            category = runCatching { OrgCategory.valueOf(category) }.getOrDefault(OrgCategory.SEKBID),
            unit = unit,
            roomAccess = roomAccess,
        ),
        pin = password,
    )
}

@Serializable
private data class SupabaseRoomRow(
    val id: String = "main",
    @SerialName("state_json") val stateJson: RoomState,
    val revision: Long = 0,
)

private fun UserAccount.toRow(): SupabaseUserRow = SupabaseUserRow(
    id = profile.id,
    username = profile.username,
    password = pin,
    name = profile.name,
    kelas = profile.kelas,
    jabatan = profile.jabatan,
    role = profile.role.name,
    leaderPosition = profile.leaderPosition?.name,
    category = profile.category.name,
    unit = profile.unit,
    roomAccess = profile.roomAccess,
)

/**
 * Repositori Real-Time berbasis Supabase (PostgREST + sinkronisasi berkala 1.5 detik).
 * Semua akun anggota & state ruang rapat (dokumen PDF/Word, halaman aktif, komentar sorotan,
 * kehadiran, dan permintaan izin) disimpan langsung di database Supabase.
 */
class SupabaseMeetingRepository(private val scope: CoroutineScope) : MeetingRepository {
    private val client by lazy { createRealtimeHttpClient() }
    private val mutex = Mutex()

    private val _room = MutableStateFlow<RoomState?>(null)
    override val room: StateFlow<RoomState?> = _room

    private val _connection = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connection: StateFlow<ConnectionState> = _connection

    private val _notices = MutableSharedFlow<ServerEvent.Notice>(extraBufferCapacity = 64)
    override val notices: SharedFlow<ServerEvent.Notice> = _notices

    private var engine: MeetingEngine? = null
    private var me: UserProfile? = null
    private val jobs = mutableListOf<Job>()
    private var lastSyncedRevision: Long = -1L

    private fun baseUrl(): String = SupabaseConfig.URL.trimEnd('/')

    private fun HttpRequestBuilder.applySupabaseHeaders() {
        header("apikey", SupabaseConfig.ANON_KEY)
        // Publishable key baru (sb_publishable_...) hanya memakai header apikey;
        // legacy anon JWT (eyJ...) juga menerima Authorization: Bearer.
        if (SupabaseConfig.ANON_KEY.startsWith("eyJ")) {
            header(HttpHeaders.Authorization, "Bearer ${SupabaseConfig.ANON_KEY}")
        }
    }

    private suspend fun fetchUsers(): List<UserAccount> {
        val resp = client.get("${baseUrl()}/rest/v1/app_users?select=*") {
            applySupabaseHeaders()
        }
        if (resp.status.value == 404) {
            error("Tabel database Supabase belum dibuat. Jalankan script supabase/schema.sql di Supabase SQL Editor terlebih dahulu.")
        }
        if (!resp.status.isSuccess()) error("Gagal memuat akun dari Supabase (HTTP ${resp.status.value}).")
        return OsisJson.decodeFromString<List<SupabaseUserRow>>(resp.bodyAsText()).map { it.toUserAccount() }
    }

    private suspend fun fetchRoomState(): RoomState? {
        val resp = client.get("${baseUrl()}/rest/v1/room_state_store?id=eq.main&select=*") {
            applySupabaseHeaders()
        }
        if (!resp.status.isSuccess()) return null
        val rows = OsisJson.decodeFromString<List<SupabaseRoomRow>>(resp.bodyAsText())
        return rows.firstOrNull()?.stateJson
    }

    private suspend fun pushRoomState(state: RoomState) {
        val row = SupabaseRoomRow(id = "main", stateJson = state, revision = state.revision)
        client.post("${baseUrl()}/rest/v1/room_state_store?on_conflict=id") {
            applySupabaseHeaders()
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(OsisJson.encodeToString(row))
        }
        lastSyncedRevision = state.revision
    }

    private suspend fun syncUsersToSupabase(accounts: List<UserAccount>, deletedUserId: String? = null) {
        if (deletedUserId != null) {
            client.delete("${baseUrl()}/rest/v1/app_users?id=eq.$deletedUserId") {
                applySupabaseHeaders()
            }
            return
        }
        val rows = accounts.map { it.toRow() }
        client.post("${baseUrl()}/rest/v1/app_users?on_conflict=id") {
            applySupabaseHeaders()
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(OsisJson.encodeToString(rows))
        }
    }

    override suspend fun login(username: String, pin: String, device: DeviceType): Result<UserProfile> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(
                IllegalStateException(
                    "Database Supabase belum dihubungkan. Isi URL & Anon Key proyek Supabase Anda di SupabaseConfig.kt lalu jalankan supabase/schema.sql.",
                ),
            )
        }
        _connection.value = ConnectionState.CONNECTING
        return runCatching {
            val accounts = fetchUsers().ifEmpty { SampleData.accounts() }
            val matched = accounts.firstOrNull {
                it.profile.username.equals(username.trim(), ignoreCase = true) && it.pin == pin.trim()
            } ?: error("Username atau Password salah.")

            if (!matched.profile.isLeader && !matched.profile.roomAccess) {
                error("Hak masuk ruang rapat Anda sedang dinonaktifkan oleh Pimpinan Rapat.")
            }

            val remoteRoom = fetchRoomState()
            val eng = MeetingEngine(
                seedAccounts = accounts,
                initialDocument = remoteRoom?.document,
                seedAttendance = remoteRoom?.attendance ?: emptyList(),
                sessionTitle = remoteRoom?.session?.title ?: "Rapat OSIS & MPK",
            )
            if (remoteRoom != null) {
                eng.replaceState(remoteRoom, accounts)
            }
            engine = eng
            me = matched.profile

            jobs += scope.launch { eng.state.collect { _room.value = it } }
            jobs += scope.launch { eng.notices.collect { n -> me?.let { if (n.isFor(it)) _notices.emit(n) } } }

            // Bergabung ke ruang rapat & unggah state ke Supabase
            mutex.withLock {
                eng.handle(matched.profile.id, ClientCommand.JoinRoom(device))
                pushRoomState(eng.state.value)
            }
            _connection.value = ConnectionState.CONNECTED

            // Loop sinkronisasi real-time dengan Supabase (setiap 1.5 detik) + timer lokal
            jobs += scope.launch {
                while (isActive) {
                    delay(1500)
                    runCatching {
                        val latestUsers = fetchUsers()
                        val latestRoom = fetchRoomState()
                        mutex.withLock {
                            val currentRev = eng.state.value.revision
                            if (latestRoom != null && latestRoom.revision > currentRev) {
                                eng.replaceState(latestRoom, latestUsers)
                                lastSyncedRevision = latestRoom.revision
                            } else if (latestUsers.size != eng.exportAccounts().size) {
                                eng.replaceAccounts(latestUsers)
                            }
                            val beforeTick = eng.state.value.revision
                            eng.tick()
                            if (eng.state.value.revision != beforeTick) {
                                pushRoomState(eng.state.value)
                            }
                        }
                        if (_connection.value != ConnectionState.CONNECTED) {
                            _connection.value = ConnectionState.CONNECTED
                        }
                    }.onFailure {
                        _connection.value = ConnectionState.RECONNECTING
                    }
                }
            }

            matched.profile
        }.onFailure {
            _connection.value = ConnectionState.DISCONNECTED
        }
    }

    override suspend fun send(command: ClientCommand): String? {
        val user = me ?: return "Belum masuk."
        val eng = engine ?: return "Belum terhubung."
        return mutex.withLock {
            val error = eng.handle(user.id, command)
            if (error != null) {
                _notices.emit(ServerEvent.Notice(NoticeLevel.ERROR, error, user.id))
                return@withLock error
            }
            runCatching {
                when (command) {
                    is ClientCommand.UpsertAccount,
                    is ClientCommand.ImportAccounts,
                    is ClientCommand.SetRoomAccess -> syncUsersToSupabase(eng.exportAccounts())
                    is ClientCommand.DeleteAccount -> syncUsersToSupabase(eng.exportAccounts(), deletedUserId = command.userId)
                    else -> Unit
                }
                pushRoomState(eng.state.value)
            }.onFailure { err ->
                _notices.emit(ServerEvent.Notice(NoticeLevel.WARNING, "Sinkronisasi Supabase tertunda: ${err.message}", user.id))
            }
            null
        }
    }

    override suspend fun close() {
        val user = me
        val eng = engine
        if (user != null && eng != null) {
            runCatching {
                mutex.withLock {
                    eng.handle(user.id, ClientCommand.LeaveRoom)
                    pushRoomState(eng.state.value)
                }
            }
        }
        jobs.forEach { it.cancel() }
        jobs.clear()
        engine = null
        me = null
        _room.value = null
        _connection.value = ConnectionState.DISCONNECTED
    }
}
