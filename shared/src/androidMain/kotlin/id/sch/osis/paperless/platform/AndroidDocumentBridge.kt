package id.sch.osis.paperless.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import id.sch.osis.paperless.core.Ids
import id.sch.osis.paperless.core.formatDate
import id.sch.osis.paperless.core.nowMillis
import id.sch.osis.paperless.document.DocumentFactory
import id.sch.osis.paperless.document.DocxParser
import id.sch.osis.paperless.document.PdfTextLayout
import id.sch.osis.paperless.document.RawBlock
import id.sch.osis.paperless.domain.BlockKind
import id.sch.osis.paperless.domain.DocumentFormat
import id.sch.osis.paperless.domain.MeetingDocument
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * Bridge dokumen Android:
 * - Memilih PDF / Microsoft Word (.docx / .doc) via Storage Access Framework.
 * - Mengonversi `.docx` (ZIP + `word/document.xml`) menjadi blok kalimat terstandarisasi lewat [DocxParser].
 * - Membaca metadata halaman `.pdf` via `PdfRenderer` + ekstraksi teks dasar.
 * - Mengekspor daftar poin revisi / notulensi rapat ke file PDF nyata menggunakan `android.graphics.pdf.PdfDocument`.
 */
class AndroidDocumentBridge(private val activity: ComponentActivity) : DocumentBridge {

    private var pendingPick: CompletableDeferred<Uri?>? = null

    private val openDocLauncher: ActivityResultLauncher<Array<String>> =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            pendingPick?.complete(uri)
            pendingPick = null
        }

    override suspend fun pickAndConvert(uploaderId: String, uploaderName: String): Result<MeetingDocument?> {
        val deferred = CompletableDeferred<Uri?>()
        pendingPick = deferred
        withContext(Dispatchers.Main) {
            openDocLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/msword",
                    "text/plain",
                ),
            )
        }
        val uri = deferred.await() ?: return Result.success(null)
        return withContext(Dispatchers.IO) {
            runCatching { convertUri(uri, uploaderId, uploaderName) }
        }
    }

    private fun convertUri(uri: Uri, uploaderId: String, uploaderName: String): MeetingDocument {
        val fileName = resolveFileName(uri)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val title = fileName.substringBeforeLast('.').ifBlank { fileName }
        val now = nowMillis()

        return when (ext) {
            "docx" -> {
                val xml = extractDocxXml(uri) ?: error("Berkas .docx tidak memiliki word/document.xml yang valid.")
                val pages = DocxParser.parse(xml)
                DocumentFactory.build(
                    id = Ids.newId("doc"),
                    title = title,
                    fileName = fileName,
                    format = DocumentFormat.DOCX,
                    pages = pages,
                    uploaderId = uploaderId,
                    uploaderName = uploaderName,
                    uploadedAt = now,
                    sourceKey = uri.toString(),
                    conversionNote = "Dikonversi dari Word (.docx) ke kanvas kalimat terstandarisasi.",
                )
            }
            "pdf" -> {
                val (pages, images) = extractPdfPagesAndImages(uri, title)
                DocumentFactory.build(
                    id = Ids.newId("doc"),
                    title = title,
                    fileName = fileName,
                    format = DocumentFormat.PDF,
                    pages = pages,
                    uploaderId = uploaderId,
                    uploaderName = uploaderName,
                    uploadedAt = now,
                    sourceKey = uri.toString(),
                    conversionNote = "Dokumen PDF (${pages.size} halaman).",
                    pageImages = images,
                )
            }
            else -> {
                val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val blocks = PdfTextLayout.toBlocks(text)
                DocumentFactory.build(
                    id = Ids.newId("doc"),
                    title = title,
                    fileName = fileName,
                    format = if (ext == "doc") DocumentFormat.DOC else DocumentFormat.PDF,
                    pages = DocumentFactory.paginate(blocks),
                    uploaderId = uploaderId,
                    uploaderName = uploaderName,
                    uploadedAt = now,
                    sourceKey = uri.toString(),
                )
            }
        }
    }

    private fun extractDocxXml(uri: Uri): String? {
        activity.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        return zis.bufferedReader(Charsets.UTF_8).readText()
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return null
    }

    private fun extractPdfPagesAndImages(uri: Uri, title: String): Pair<List<List<RawBlock>>, List<String?>> {
        val renderedImages = mutableListOf<String?>()
        runCatching {
            activity.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceIn(1, 25)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetW = 900
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(200, 1600)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val out = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, 65, out)
                            bmp.recycle()
                            renderedImages += Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }
                    }
                }
            }
        }
        val pageCount = renderedImages.size.coerceAtLeast(1)

        // Ekstraksi teks PDF (mendukung stream teks langsung maupun stream FlateDecode terkompresi)
        val rawBytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val extractedLines = extractPdfTextLines(rawBytes)

        val textPages: List<List<RawBlock>> = if (extractedLines.size >= 2) {
            val allBlocks = PdfTextLayout.toBlocks(extractedLines.joinToString("\n"))
            val chunked = if (pageCount > 1 && allBlocks.size >= pageCount) {
                val perPage = (allBlocks.size + pageCount - 1) / pageCount
                allBlocks.chunked(perPage)
            } else {
                DocumentFactory.paginate(allBlocks)
            }
            if (chunked.size < pageCount) {
                chunked + List(pageCount - chunked.size) { listOf(RawBlock(BlockKind.HEADING, "$title — Halaman ${chunked.size + it + 1}")) }
            } else chunked
        } else {
            (1..pageCount).map { p ->
                listOf(
                    RawBlock(BlockKind.HEADING, "$title — Halaman $p"),
                    RawBlock(BlockKind.PARAGRAPH, "Halaman $p ditampilkan sebagai gambar PDF di atas. Ketuk kalimat ini jika ingin mengajukan pertanyaan terkait Halaman $p."),
                )
            }
        }
        return textPages to renderedImages
    }

    private fun extractPdfTextLines(rawBytes: ByteArray): List<String> {
        val rawAscii = String(rawBytes, Charsets.ISO_8859_1)
        val textBuffers = mutableListOf(rawAscii)

        // Dekompresi stream FlateDecode agar PDF dari Word / Google Docs / Canva terbaca teksnya
        var searchIdx = 0
        while (true) {
            val streamStart = rawAscii.indexOf("stream", searchIdx)
            if (streamStart < 0) break
            var dataStart = streamStart + 6
            if (dataStart < rawBytes.size && rawBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < rawBytes.size && rawBytes[dataStart] == '\n'.code.toByte()) dataStart++
            val streamEnd = rawAscii.indexOf("endstream", dataStart)
            if (streamEnd < 0) break
            if (streamEnd > dataStart && streamEnd - dataStart < 2_000_000) {
                runCatching {
                    val inflater = Inflater()
                    inflater.setInput(rawBytes, dataStart, streamEnd - dataStart)
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    while (!inflater.finished()) {
                        val n = inflater.inflate(buf)
                        if (n == 0) break
                        out.write(buf, 0, n)
                    }
                    inflater.end()
                    val decompressed = out.toString(Charsets.ISO_8859_1.name())
                    if (decompressed.contains("Tj") || decompressed.contains("TJ")) {
                        textBuffers += decompressed
                    }
                }
            }
            searchIdx = streamEnd + 9
        }

        val lines = mutableListOf<String>()
        val tjRegex = Regex("\\(([^()]{1,240})\\)\\s*Tj")
        val tjArrayRegex = Regex("\\[(.*?)\\]\\s*TJ", setOf(RegexOption.DOT_MATCHES_ALL))
        val innerParen = Regex("\\(([^()]*)\\)")

        for (buf in textBuffers) {
            tjRegex.findAll(buf).forEach { m ->
                val clean = m.groupValues[1].replace("\\(", "(").replace("\\)", ")").replace("\\n", " ").trim()
                if (clean.count { it.isLetterOrDigit() } >= 2) lines += clean
            }
            tjArrayRegex.findAll(buf).forEach { m ->
                val combined = innerParen.findAll(m.groupValues[1])
                    .joinToString("") { it.groupValues[1].replace("\\(", "(").replace("\\)", ")") }
                    .trim()
                if (combined.count { it.isLetterOrDigit() } >= 3) lines += combined
            }
        }
        return lines.distinct()
    }

    private fun resolveFileName(uri: Uri): String {
        activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Laporan_OSIS.docx"
    }

    override suspend fun exportRevisionPdf(
        sessionTitle: String,
        sessionCode: String,
        documentTitle: String,
        lines: List<RevisionExportItem>,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val pdf = PdfDocument()
            val pageWidth = 595 // A4 72dpi
            val pageHeight = 842
            val margin = 44f
            val maxWidth = pageWidth - margin * 2

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 10.5f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 11.5f
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4A7CE0")
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin + 12f

            fun newPageIfNeeded(required: Float) {
                if (y + required > pageHeight - margin) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin + 12f
                }
            }

            fun drawWrapped(text: String, paint: Paint, lineHeight: Float = 16f) {
                val words = text.split(' ')
                var line = ""
                for (w in words) {
                    val candidate = if (line.isEmpty()) w else "$line $w"
                    if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                        newPageIfNeeded(lineHeight)
                        canvas.drawText(line, margin, y, paint)
                        y += lineHeight
                        line = w
                    } else {
                        line = candidate
                    }
                }
                if (line.isNotEmpty()) {
                    newPageIfNeeded(lineHeight)
                    canvas.drawText(line, margin, y, paint)
                    y += lineHeight
                }
            }

            drawWrapped("NOTULENSI & POIN REVISI — MY SEEHEAR", titlePaint, 22f)
            drawWrapped("Rapat: $sessionTitle (Kode: $sessionCode)", metaPaint, 15f)
            drawWrapped("Dokumen: $documentTitle • Tanggal: ${formatDate(nowMillis())}", metaPaint, 18f)
            y += 8f

            lines.forEachIndexed { idx, item ->
                newPageIfNeeded(54f)
                val header = "${idx + 1}. " + (item.page?.let { "Halaman $it • " } ?: "") + item.author
                drawWrapped(header, accentPaint, 16f)
                item.quote?.let { drawWrapped("Kutipan: \"$it\"", bodyPaint, 15f) }
                if (item.comment.isNotBlank()) drawWrapped("Tanggapan: ${item.comment}", bodyPaint, 15f)
                item.note?.let { drawWrapped("Catatan Sekretaris: $it", metaPaint, 15f) }
                y += 10f
            }

            pdf.finishPage(page)
            val dir = File(activity.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "MySeeHear").apply { mkdirs() }
            val outFile = File(dir, "Notulensi_${sessionCode}_${nowMillis()}.pdf")
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()
            outFile.absolutePath
        }
    }
}
