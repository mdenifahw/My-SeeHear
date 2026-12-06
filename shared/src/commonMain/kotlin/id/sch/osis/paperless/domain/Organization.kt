package id.sch.osis.paperless.domain

/** Katalog struktur organisasi OSIS & MPK tingkat SMA. */
object OrgCatalog {
    val sekbidUnits: List<String> = (1..7).map { "Sekbid $it" }

    val sekbidDescriptions: Map<String, String> = mapOf(
        "Sekbid 1" to "Ketakwaan terhadap Tuhan YME",
        "Sekbid 2" to "Budi Pekerti Luhur & Akhlak Mulia",
        "Sekbid 3" to "Kepribadian Unggul & Wawasan Kebangsaan",
        "Sekbid 4" to "Prestasi Akademik, Seni & Olahraga",
        "Sekbid 5" to "Demokrasi, HAM & Pendidikan Politik",
        "Sekbid 6" to "Kreativitas, Keterampilan & Kewirausahaan",
        "Sekbid 7" to "Kesehatan Jasmani & Gizi",
    )

    val fraksiUnits: List<String> = listOf("Fraksi 1", "Fraksi 3")

    val ekskulUnits: List<String> = listOf(
        "Pramuka", "PMR", "Paskibra", "Basket", "Futsal", "Voli",
        "Rohis", "KIR", "Jurnalistik", "Paduan Suara", "Teater", "English Club",
    )

    const val MPK_UNIT = "MPK"
    const val LEADER_UNIT = "Pengurus Inti OSIS"

    fun unitsFor(category: OrgCategory): List<String> = when (category) {
        OrgCategory.SEKBID -> sekbidUnits
        OrgCategory.OSIS_FRAKSI -> fraksiUnits
        OrgCategory.EKSKUL -> ekskulUnits
        OrgCategory.MPK -> listOf(MPK_UNIT)
        OrgCategory.PIMPINAN -> listOf(LEADER_UNIT)
    }

    val participantCategories = listOf(OrgCategory.SEKBID, OrgCategory.OSIS_FRAKSI, OrgCategory.EKSKUL, OrgCategory.MPK)
}

/**
 * Matriks hak akses My SeeHear:
 * - Pimpinan Rapat (Ketua Umum): Hak akses penuh — membuat & mengakhiri ruang rapat,
 *   serta menambah, mengedit, menghapus anggota & mengatur statusnya.
 * - Wakil Rapat (Ketua 1 & Sekretaris): Membantu mengelola ruang rapat (unggah PDF/Word,
 *   mulai/jeda rapat, navigasi halaman, persetujuan izin, tandai revisi & ekspor notulensi).
 * - Peserta Rapat: Membaca laporan (read-only) & memblok kalimat untuk berkomentar/bertanya (ala Google Docs).
 */
object Permissions {
    private fun UserProfile.pos() = leaderPosition

    fun canCreateRoom(u: UserProfile) = u.pos() == LeaderPosition.KETUA_UMUM
    fun canEnd(u: UserProfile) = u.pos() == LeaderPosition.KETUA_UMUM
    fun canManageAccounts(u: UserProfile) = u.pos() == LeaderPosition.KETUA_UMUM
    fun canVeto(u: UserProfile) = u.pos() == LeaderPosition.KETUA_UMUM

    // Wakil Rapat (Ketua 1 & Sekretaris) bersama Pimpinan Rapat mengelola jalannya ruang rapat
    fun canStartOrPause(u: UserProfile) = u.isLeader
    fun canNavigate(u: UserProfile) = u.isLeader
    fun canUpload(u: UserProfile) = u.isLeader
    fun canDecideUnlock(u: UserProfile) = u.isLeader
    fun canMarkRevision(u: UserProfile) = u.isLeader
    fun canExport(u: UserProfile) = u.isLeader

    fun describe(u: UserProfile): List<String> = buildList {
        if (!u.isLeader) {
            add("Membaca laporan PDF/Word secara real-time (mode baca)")
            add("Memblok kalimat & memberikan komentar/pertanyaan (ala Google Docs)")
            add("Mengajukan izin sementara membuka aplikasi lain")
            return@buildList
        }
        if (canCreateRoom(u)) add("Membuat & mengakhiri ruang rapat (Pimpinan Rapat)")
        if (canManageAccounts(u)) add("Hak penuh: tambah, edit, hapus anggota & atur status akses")
        if (canVeto(u)) add("Hak veto izin peserta")
        add("Mengelola ruang rapat: unggah PDF/Word, mulai/jeda & navigasi halaman")
        add("Menyetujui/menolak izin peserta & menandai poin revisi notulensi")
    }
}
