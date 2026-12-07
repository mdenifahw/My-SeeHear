package id.sch.osis.paperless.core

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val currentDeviceType: DeviceType = DeviceType.DESKTOP

private val idLocale = Locale.forLanguageTag("id-ID")

actual fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", idLocale).format(Date(epochMillis))

actual fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy", idLocale).format(Date(epochMillis))

actual fun decodeImageBitmap(base64: String): ImageBitmap? = runCatching {
    val bytes = Base64.getDecoder().decode(base64)
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
