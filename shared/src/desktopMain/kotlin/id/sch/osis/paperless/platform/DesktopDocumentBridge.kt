package id.sch.osis.paperless.platform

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.awt.FileDialog
import java.awt.Frame
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilenameFilter
import java.util.Base64
import java.util.zip.ZipFile
import javax.imageio.ImageIO

/**
 * Bridge dokumen Desktop (Windows / macOS / Linux):
 * - Memilih PDF atau Word (.docx) menggunakan dialog file native OS.
 * - Menggunakan Apache PDFBox 3 untuk merender visual setiap halaman PDF menjadi JPEG tajam
 *   sekaligus mengekstrak teks per halaman secara presisi (tersinkron otomatis ke semua HP peserta via Supabase!).
 * - Mengekspor notulensi / daftar poin revisi ke file PDF di folder Documents/MySeeHear.
 */
class DesktopDocumentBridge(private val parentFrameProvider: () -> Frame? = { null }) : DocumentBridge {

    override suspend fun pickAndConvert(uploaderId: String, uploaderName: String): Result<MeetingDocument?> {
        val pickedFile: File = withContext(Dispatchers.Main) {
            val dialog = FileDialog(parentFrameProvider(), "Pilih Laporan Rapat (PDF / Word .docx)", FileDialog.LOAD)
            dialog.filenameFilter = FilenameFilter { _, name ->
                val lower = name.lowercase()
                lower.endsWith(".pdf") || lower.endsWith(".docx") || lower.endsWith(".doc") || lower.endsWith(".txt")
            }
            dialog.isVisible = true
            val dir = dialog.directory
            val file = dialog.file
            if (dir != null && file != null) File(dir, file) else null
        } ?: return Result.success(null)

        return withContext(Dispatchers.IO) {
            runCatching { convertFile(pickedFile, uploaderId, uploaderName) }
        }
    }

    private fun convertFile(file: File, uploaderId: String, uploaderName: String): MeetingDocument {
        val fileName = file.name
        val ext = file.extension.lowercase()
        val title = file.nameWithoutExtension.ifBlank { fileName }
        val now = nowMillis()

        return when (ext) {
            "docx" -> {
                val xml = extractDocxXml(file) ?: error("Berkas .docx tidak memiliki word/document.xml yang valid.")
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
                    sourceKey = file.absolutePath,
                    conversionNote = "Dikonversi dari Word (.docx) oleh Aplikasi Desktop.",
                )
            }

            "pdf" -> {
                val (pages, images) = extractPdfWithPdfBox(file, title)
                DocumentFactory.build(
                    id = Ids.newId("doc"),
                    title = title,
                    fileName = fileName,
                    format = DocumentFormat.PDF,
                    pages = pages,
                    uploaderId = uploaderId,
                    uploaderName = uploaderName,
                    uploadedAt = now,
                    sourceKey = file.absolutePath,
                    conversionNote = "Dirender & diekstrak dari PDF (${pages.size} halaman).",
                    pageImages = images,
                )
            }

            else -> {
                val text = file.readText()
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
                    sourceKey = file.absolutePath,
                )
            }
        }
    }

    private fun extractDocxXml(file: File): String? {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return null
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }

    private fun extractPdfWithPdfBox(file: File, title: String): Pair<List<List<RawBlock>>, List<String?>> {
        Loader.loadPDF(file).use { doc ->
            val total = doc.numberOfPages.coerceIn(1, 40)
            val renderer = PDFRenderer(doc)
            val stripper = PDFTextStripper()
            val pageBlocks = mutableListOf<List<RawBlock>>()
            val pageImages = mutableListOf<String?>()

            for (i in 0 until total) {
                // 1. Render halaman visual ke JPEG Base64
                val imgBase64 = runCatching {
                    val bim = renderer.renderImageWithDPI(i, 120f, ImageType.RGB)
                    val out = ByteArrayOutputStream()
                    ImageIO.write(bim, "jpg", out)
                    Base64.getEncoder().encodeToString(out.toByteArray())
                }.getOrNull()
                pageImages += imgBase64

                // 2. Ekstrak teks presisi halaman ke-(i+1) agar kalimat dapat diblok di Mobile & Desktop
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                val pageText = runCatching { stripper.getText(doc).trim() }.getOrDefault("")
                val blocks = PdfTextLayout.toBlocks(pageText)
                pageBlocks += blocks.ifEmpty {
                    listOf(
                        RawBlock(BlockKind.HEADING, "$title — Halaman ${i + 1}"),
                        RawBlock(BlockKind.PARAGRAPH, "Ketuk kalimat ini untuk mengajukan pertanyaan terkait Halaman ${i + 1}."),
                    )
                }
            }
            return pageBlocks to pageImages
        }
    }

    override suspend fun exportRevisionPdf(
        sessionTitle: String,
        sessionCode: String,
        documentTitle: String,
        lines: List<RevisionExportItem>,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(System.getProperty("user.home"), "Documents/MySeeHear").apply { mkdirs() }
            val outFile = File(outDir, "Notulensi_${sessionCode}_${nowMillis()}.pdf")

            PDDocument().use { pdf ->
                val fontBold = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
                val fontRegular = PDType1Font(Standard14Fonts.FontName.HELVETICA)
                val margin = 48f
                val pageW = PDRectangle.A4.width
                val pageH = PDRectangle.A4.height
                val usableW = pageW - margin * 2

                var page = PDPage(PDRectangle.A4).also { pdf.addPage(it) }
                var cs = PDPageContentStream(pdf, page)
                var y = pageH - margin

                fun safeAscii(s: String): String =
                    s.map { ch -> if (ch.code in 32..126 || ch.code in 160..255) ch else ' ' }.joinToString("")

                fun writeWrapped(text: String, font: PDType1Font, size: Float, lineGap: Float = size + 5f) {
                    val words = safeAscii(text).split(Regex("\\s+")).filter { it.isNotEmpty() }
                    var line = ""
                    fun flush(l: String) {
                        if (y - lineGap < margin) {
                            cs.close()
                            page = PDPage(PDRectangle.A4).also { pdf.addPage(it) }
                            cs = PDPageContentStream(pdf, page)
                            y = pageH - margin
                        }
                        cs.beginText()
                        cs.setFont(font, size)
                        cs.newLineAtOffset(margin, y)
                        cs.showText(l)
                        cs.endText()
                        y -= lineGap
                    }
                    for (w in words) {
                        val candidate = if (line.isEmpty()) w else "$line $w"
                        val width = (font.getStringWidth(candidate) / 1000f) * size
                        if (width > usableW && line.isNotEmpty()) {
                            flush(line)
                            line = w
                        } else {
                            line = candidate
                        }
                    }
                    if (line.isNotEmpty()) flush(line)
                }

                writeWrapped("NOTULENSI & POIN REVISI — MY SEEHEAR", fontBold, 15f, 22f)
                writeWrapped("Rapat: $sessionTitle (Kode: $sessionCode)", fontRegular, 10.5f, 15f)
                writeWrapped("Dokumen: $documentTitle | Tanggal: ${formatDate(nowMillis())}", fontRegular, 10.5f, 18f)
                y -= 6f

                lines.forEachIndexed { idx, item ->
                    val header = "${idx + 1}. " + (item.page?.let { "Halaman $it - " } ?: "") + item.author
                    writeWrapped(header, fontBold, 11f, 16f)
                    item.quote?.let { writeWrapped("Kutipan: \"$it\"", fontRegular, 10.5f, 15f) }
                    if (item.comment.isNotBlank()) writeWrapped("Pertanyaan/Tanggapan: ${item.comment}", fontRegular, 10.5f, 15f)
                    item.note?.let { writeWrapped("Catatan Pimpinan/Sekretaris: $it", fontRegular, 10f, 15f) }
                    y -= 8f
                }

                cs.close()
                pdf.save(outFile)
            }
            outFile.absolutePath
        }
    }
}
