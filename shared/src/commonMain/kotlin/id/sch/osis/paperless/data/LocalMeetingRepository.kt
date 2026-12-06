package id.sch.osis.paperless.data

import id.sch.osis.paperless.core.DeviceType
import id.sch.osis.paperless.domain.RoomState
import id.sch.osis.paperless.domain.SampleData
import id.sch.osis.paperless.domain.UserProfile
import id.sch.osis.paperless.engine.MeetingEngine
import id.sch.osis.paperless.protocol.ClientCommand
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.protocol.ServerEvent
import id.sch.osis.paperless.protocol.isFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Penyimpanan lokal bersih (tanpa data dummy dan tanpa bot simulasi).
 * Seluruh anggota, pimpinan, dokumen rapat, dan status akses dikelola langsung oleh pengguna.
 */
class LocalMeetingRepository(private val scope: CoroutineScope) : MeetingRepository {
    private val engine = MeetingEngine(
        seedAccounts = SampleData.accounts(),
        initialDocument = null,
        seedAttendance = SampleData.attendanceHistory(),
        sessionTitle = "Rapat OSIS & MPK",
    )
    private var me: UserProfile? = null
    private val jobs = mutableListOf<Job>()

    private val _room = MutableStateFlow<RoomState?>(null)
    override val room: StateFlow<RoomState?> = _room
    override val connection: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.DEMO)
    private val _notices = MutableSharedFlow<ServerEvent.Notice>(extraBufferCapacity = 64)
    override val notices: SharedFlow<ServerEvent.Notice> = _notices

    override suspend fun login(username: String, pin: String, device: DeviceType): Result<UserProfile> {
        val user = engine.authenticate(username, pin)
            ?: return Result.failure(IllegalArgumentException("Username atau PIN salah. (Admin awal: ketum / PIN 1234)"))
        if (!user.isLeader && !user.roomAccess) {
            return Result.failure(IllegalStateException("Akun belum memiliki hak masuk ruang rapat."))
        }
        me = user
        jobs += scope.launch { engine.state.collect { _room.value = it } }
        jobs += scope.launch { engine.notices.collect { n -> me?.let { if (n.isFor(it)) _notices.emit(n) } } }
        jobs += scope.launch { while (isActive) { delay(1000); engine.tick() } }
        engine.handle(user.id, ClientCommand.JoinRoom(device))
        return Result.success(user)
    }

    override suspend fun send(command: ClientCommand): String? {
        val user = me ?: return "Belum masuk."
        val error = engine.handle(user.id, command)
        if (error != null) _notices.emit(ServerEvent.Notice(NoticeLevel.ERROR, error, user.id))
        return error
    }

    override suspend fun close() {
        me?.let { engine.handle(it.id, ClientCommand.LeaveRoom) }
        jobs.forEach { it.cancel() }
        jobs.clear()
        me = null
        _room.value = null
    }
}
