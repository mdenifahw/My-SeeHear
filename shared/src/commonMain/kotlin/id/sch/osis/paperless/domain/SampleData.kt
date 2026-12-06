package id.sch.osis.paperless.domain

/**
 * Data awal bersih: tidak ada data anggota dummy, tidak ada dokumen dummy, dan tidak ada riwayat dummy.
 * Hanya 1 akun Admin awal (Ketua Umum) agar Anda dapat masuk lalu menambahkan sendiri seluruh
 * pengurus/anggota rapat beserta jabatan dan status aksesnya.
 */
object SampleData {
    const val DEFAULT_PIN = "1234"

    fun accounts(): List<UserAccount> = listOf(
        UserAccount(
            profile = UserProfile(
                id = "u_admin_ketum",
                username = "ketum",
                name = "Ketua Umum OSIS",
                kelas = "XI",
                jabatan = LeaderPosition.KETUA_UMUM.label,
                role = UserRole.LEADER,
                leaderPosition = LeaderPosition.KETUA_UMUM,
                category = OrgCategory.PIMPINAN,
                unit = OrgCatalog.LEADER_UNIT,
                roomAccess = true,
            ),
            pin = DEFAULT_PIN,
        ),
    )

    fun attendanceHistory(): List<AttendanceRecord> = emptyList()
}
