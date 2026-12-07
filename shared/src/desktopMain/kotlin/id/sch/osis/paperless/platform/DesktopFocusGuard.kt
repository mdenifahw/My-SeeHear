package id.sch.osis.paperless.platform

import id.sch.osis.paperless.core.Ids
import id.sch.osis.paperless.core.nowMillis
import id.sch.osis.paperless.domain.DeviceLockState
import id.sch.osis.paperless.domain.ViolationKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.Frame
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JFrame
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * Implementasi Focus Lock System pada Desktop (Windows / macOS / Linux):
 * - Always-on-Top Maximized Kiosk Guard selama peserta berada di ruang rapat LIVE.
 * - Memblokir penutupan jendela paksa & pintasan Alt+F4 / Ctrl+W / Cmd+Q.
 * - Mendeteksi kehilangan fokus jendela (Alt+Tab) -> menarik kembali ke depan & mencatat ke Audit Log.
 */
class DesktopFocusGuard : FocusGuard {
    private var window: JFrame? = null
    private var previousBounds: java.awt.Rectangle? = null

    private val _lockState = MutableStateFlow(DeviceLockState.UNLOCKED)
    override val lockState: StateFlow<DeviceLockState> = _lockState.asStateFlow()

    private val _violations = MutableSharedFlow<Pair<ViolationKind, String>>(extraBufferCapacity = 32)
    override val violations: Flow<Pair<ViolationKind, String>> = _violations.asSharedFlow()

    override val isSupported: Boolean = true

    @Volatile
    private var shouldBeLocked: Boolean = false

    private val keyDispatcher = KeyEventDispatcher { e ->
        if (!shouldBeLocked) return@KeyEventDispatcher false
        val isBlockedCombo =
            (e.isAltDown && e.keyCode == KeyEvent.VK_F4) ||
                (e.isControlDown && (e.keyCode == KeyEvent.VK_W || e.keyCode == KeyEvent.VK_Q)) ||
                (e.isMetaDown && (e.keyCode == KeyEvent.VK_Q || e.keyCode == KeyEvent.VK_W || e.keyCode == KeyEvent.VK_H))
        if (isBlockedCombo && e.id == KeyEvent.KEY_PRESSED) {
            _violations.tryEmit(ViolationKind.WINDOW_SWITCH to "Pintasan keluar aplikasi diblokir saat rapat")
            true
        } else {
            false
        }
    }

    fun attachWindow(frame: JFrame) {
        window = frame
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keyDispatcher)

        frame.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent?) {
                if (shouldBeLocked) {
                    _violations.tryEmit(ViolationKind.WINDOW_SWITCH to "Mencoba menutup jendela Desktop tanpa izin Pimpinan")
                }
            }

            override fun windowIconified(e: WindowEvent?) {
                if (shouldBeLocked) {
                    SwingUtilities.invokeLater {
                        frame.extendedState = Frame.MAXIMIZED_BOTH
                        frame.toFront()
                    }
                    _violations.tryEmit(ViolationKind.APP_BACKGROUNDED to "Mencoba meminimalkan jendela Desktop")
                }
            }
        })

        frame.addWindowFocusListener(object : WindowAdapter() {
            override fun windowLostFocus(e: WindowEvent?) {
                // Abaikan jika fokus pindah ke dialog anak milik aplikasi sendiri
                if (shouldBeLocked && e?.oppositeWindow == null) {
                    _violations.tryEmit(ViolationKind.FOCUS_LOST to "Berpindah dari jendela rapat Desktop")
                    SwingUtilities.invokeLater {
                        if (shouldBeLocked) {
                            frame.extendedState = Frame.MAXIMIZED_BOTH
                            frame.isAlwaysOnTop = true
                            frame.toFront()
                            frame.requestFocus()
                        }
                    }
                }
            }
        })
    }

    fun isCurrentlyLocked(): Boolean = shouldBeLocked

    override fun engageLock() {
        shouldBeLocked = true
        SwingUtilities.invokeLater {
            window?.let { f ->
                if (previousBounds == null) previousBounds = f.bounds
                f.defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
                f.isAlwaysOnTop = true
                f.extendedState = Frame.MAXIMIZED_BOTH
                f.toFront()
                f.requestFocus()
            }
            _lockState.value = DeviceLockState.LOCKED
        }
    }

    override fun releaseLock(temporary: Boolean) {
        shouldBeLocked = false
        SwingUtilities.invokeLater {
            window?.let { f ->
                f.isAlwaysOnTop = false
                previousBounds?.let { b ->
                    f.extendedState = Frame.NORMAL
                    f.bounds = b
                }
                previousBounds = null
            }
            _lockState.value = if (temporary) DeviceLockState.TEMP_UNLOCKED else DeviceLockState.UNLOCKED
        }
    }
}

class DesktopNotificationFeed : NotificationFeed {
    private val _notifications = MutableStateFlow<List<IncomingNotification>>(emptyList())
    override val notifications: StateFlow<List<IncomingNotification>> = _notifications.asStateFlow()

    override val isPermissionGranted: StateFlow<Boolean> = MutableStateFlow(true)

    override fun openPermissionSettings() = Unit

    override fun clear() {
        _notifications.value = emptyList()
    }

    override fun pushSimulated(appName: String, title: String, body: String) {
        val item = IncomingNotification(
            id = Ids.newId("n"),
            appName = appName,
            packageName = "desktop.${appName.lowercase()}",
            title = title,
            body = body,
            receivedAt = nowMillis(),
        )
        _notifications.value = (listOf(item) + _notifications.value).take(50)
    }
}
