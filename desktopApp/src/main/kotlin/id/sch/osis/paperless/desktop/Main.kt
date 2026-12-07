package id.sch.osis.paperless.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import id.sch.osis.paperless.app.AppController
import id.sch.osis.paperless.platform.DesktopDocumentBridge
import id.sch.osis.paperless.platform.DesktopFocusGuard
import id.sch.osis.paperless.platform.DesktopNotificationFeed
import id.sch.osis.paperless.platform.PlatformServices
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.ui.OsisPaperlessApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.awt.Dimension

fun main() = application {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val focusGuard = DesktopFocusGuard()
    val notificationFeed = DesktopNotificationFeed()
    var awtWindowRef: java.awt.Frame? = null
    val documentBridge = DesktopDocumentBridge { awtWindowRef }

    val controller = AppController(
        scope = appScope,
        platform = PlatformServices(
            focusGuard = focusGuard,
            notificationFeed = notificationFeed,
            documentBridge = documentBridge,
        ),
    )

    val windowState = rememberWindowState(
        size = DpSize(1280.dp, 820.dp),
        position = WindowPosition.Aligned(Alignment.Center),
    )

    Window(
        onCloseRequest = {
            if (focusGuard.isCurrentlyLocked()) {
                controller.showBanner(
                    NoticeLevel.ERROR,
                    "Rapat sedang berlangsung — minta izin Pimpinan Rapat terlebih dahulu melalui tombol Keluar.",
                )
            } else {
                exitApplication()
            }
        },
        state = windowState,
        title = "My SeeHear — Rapat Paperless OSIS & MPK SMA Negeri 15",
        icon = painterResource("logo15.png"),
    ) {
        LaunchedEffect(window) {
            awtWindowRef = window
            window.minimumSize = Dimension(960, 640)
            focusGuard.attachWindow(window)
        }
        OsisPaperlessApp(controller)
    }
}
