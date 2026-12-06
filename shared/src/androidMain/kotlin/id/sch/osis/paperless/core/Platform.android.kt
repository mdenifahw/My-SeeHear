package id.sch.osis.paperless.core

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val currentDeviceType: DeviceType = DeviceType.ANDROID

private val idLocale = Locale.forLanguageTag("id-ID")

actual fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", idLocale).format(Date(epochMillis))

actual fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy", idLocale).format(Date(epochMillis))

actual fun decodeImageBitmap(base64: String): ImageBitmap? = runCatching {
    val bytes = Base64.decode(base64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
