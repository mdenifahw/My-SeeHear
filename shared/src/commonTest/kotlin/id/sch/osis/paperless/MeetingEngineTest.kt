package id.sch.osis.paperless

import id.sch.osis.paperless.core.DeviceType
import id.sch.osis.paperless.data.CsvAccountParser
import id.sch.osis.paperless.document.DocumentFactory
import id.sch.osis.paperless.document.DocxParser
import id.sch.osis.paperless.domain.AccountInput
import id.sch.osis.paperless.domain.DocumentFormat
import id.sch.osis.paperless.domain.HighlightAnchor
import id.sch.osis.paperless.domain.LeaderPosition
import id.sch.osis.paperless.domain.OrgCategory
import id.sch.osis.paperless.domain.SampleData
import id.sch.osis.paperless.domain.SessionStatus
import id.sch.osis.paperless.domain.UnlockStatus
import id.sch.osis.paperless.domain.ViolationKind
import id.sch.osis.paperless.engine.MeetingEngine
import id.sch.osis.paperless.protocol.ClientCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeetingEngineTest {
    private fun sampleDoc() = DocumentFactory.build(
        id = "doc_test",
        title = "Laporan Uji",
        fileName = "Laporan_Uji.docx",
        format = DocumentFormat.DOCX,
        pages = DocumentFactory.parseMarkup("# Judul Laporan\nKalimat pertama rapat. Kalimat kedua rapat."),
        uploaderId = "u_admin_ketum",
        uploaderName = "Ketua Umum OSIS",
        uploadedAt = 1_000_000L,
    )

    @Test
    fun cleanStartAndFullLifecycleFlow() {
        var clock = 1_000_000L
        val engine = MeetingEngine(seedAccounts = SampleData.accounts(), initialDocument = null, clock = { clock })
        // Pastikan data awal bersih (hanya 1 admin awal, 0 peserta dummy, 0 dokumen)
        assertEquals(1, engine.state.value.users.size)
        assertEquals(0, engine.state.value.participants.size)
        assertNull(engine.state.value.document)

        val ketum = engine.authenticate("ketum", "1234")!!
        assertNull(engine.handle(ketum.id, ClientCommand.JoinRoom(DeviceType.ANDROID)))

        // Admin menambahkan sendiri peserta & sekretaris
        assertNull(
            engine.handle(
                ketum.id,
                ClientCommand.UpsertAccount(
                    AccountInput("Budi", "XI-2", "Koordinator Sekbid 4", OrgCategory.SEKBID, "Sekbid 4", "budi", "1234"),
                ),
            ),
        )
        assertNull(
            engine.handle(
                ketum.id,
                ClientCommand.UpsertAccount(
                    AccountInput("Salsa", "XI-1", "Sekretaris", OrgCategory.PIMPINAN, "Pengurus Inti OSIS", "salsa", "1234", leaderPosition = LeaderPosition.SEKRETARIS),
                ),
            ),
        )

        val budi = engine.authenticate("budi", "1234")!!
        assertNull(engine.handle(budi.id, ClientCommand.JoinRoom(DeviceType.ANDROID)))
        assertEquals(SessionStatus.IDLE, engine.state.value.session.status)
        assertNull(engine.handle(ketum.id, ClientCommand.PrepareNewSession("Rapat Pleno OSIS 15")))
        assertEquals(SessionStatus.PREPARING, engine.state.value.session.status)
        assertNull(engine.handle(ketum.id, ClientCommand.UploadDocument(sampleDoc())))
        assertNull(engine.handle(ketum.id, ClientCommand.StartMeeting))
        assertEquals(SessionStatus.LIVE, engine.state.value.session.status)

        // Peserta mengangkat tangan untuk bertanya lisan langsung di ruangan
        assertNull(engine.handle(budi.id, ClientCommand.ToggleRaiseHand(page = 1)))
        assertTrue(engine.state.value.hasRaisedHand(budi.id))
        assertEquals("Sekbid 4", engine.state.value.raisedHands.first().userOrg)
        assertNull(engine.handle(ketum.id, ClientCommand.ClearRaisedHand(budi.id)))
        assertTrue(engine.state.value.raisedHands.isEmpty())

        // Peserta meminta izin 2 menit
        assertNull(engine.handle(budi.id, ClientCommand.RequestUnlock("Hubungi orang tua", 2)))
        val req = engine.state.value.unlockRequests.first()
        assertEquals(UnlockStatus.PENDING, req.status)

        // Ketua Umum menyetujui 2 menit
        assertNull(engine.handle(ketum.id, ClientCommand.DecideUnlock(req.id, approve = true, minutes = 2)))
        assertNotNull(engine.state.value.activeGrantFor(budi.id, clock))

        // Setelah 2 menit + 1 detik, izin otomatis kadaluarsa & kembali terkunci
        clock += 121_000L
        engine.tick()
        assertNull(engine.state.value.activeGrantFor(budi.id, clock))
        assertEquals(UnlockStatus.EXPIRED, engine.state.value.unlockRequests.first().status)

        // Pelanggaran keluar paksa tercatat di audit log
        assertNull(engine.handle(budi.id, ClientCommand.ReportViolation(ViolationKind.HOME_OR_RECENTS, "Test")))
        assertTrue(engine.state.value.auditLog.any { it.type.isViolation && it.actorId == budi.id })
    }

    @Test
    fun highlightAndCsvImportWork() {
        val engine = MeetingEngine(SampleData.accounts(), sampleDoc())
        val ketum = engine.authenticate("ketum", "1234")!!
        val doc = engine.state.value.document!!
        val firstBlock = doc.pages.first().blocks.first()

        assertNull(
            engine.handle(
                ketum.id,
                ClientCommand.SendHighlight(HighlightAnchor(1, firstBlock.id, 0, 0, firstBlock.sentences.first()), "Periksa judul"),
            ),
        )
        val msg = engine.state.value.messages.last()
        assertNull(engine.handle(ketum.id, ClientCommand.ToggleRevision(msg.id, true, "Perbaiki huruf kapital")))
        assertTrue(engine.state.value.messages.last().revision)

        // Pimpinan mengonfirmasi pertanyaan telah terjawab di rapat
        assertNull(engine.handle(ketum.id, ClientCommand.MarkQuestionAnswered(msg.id, true)))
        assertTrue(engine.state.value.messages.last().answered)
        assertNull(engine.handle(ketum.id, ClientCommand.MarkQuestionAnswered(msg.id, true)))
        assertTrue(engine.state.value.messages.last().answered)

        val parsed = CsvAccountParser.parse(CsvAccountParser.TEMPLATE)
        assertEquals(4, parsed.accounts.size)
        assertTrue(parsed.errors.isEmpty())
    }

    @Test
    fun docxParserExtractsParagraphsAndHeadings() {
        val xml = """
            <w:document><w:body>
              <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Bab I Pendahuluan</w:t></w:r></w:p>
              <w:p><w:r><w:t>Laporan kegiatan OSIS telah selesai disusun. Semua data telah diverifikasi.</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        val pages = DocxParser.parse(xml)
        assertEquals(1, pages.size)
        assertEquals(2, pages.first().size)
    }
}
