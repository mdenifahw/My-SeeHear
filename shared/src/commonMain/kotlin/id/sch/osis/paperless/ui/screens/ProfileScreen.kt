package id.sch.osis.paperless.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.sch.osis.paperless.app.AppController
import id.sch.osis.paperless.app.AppUiState
import id.sch.osis.paperless.core.formatDate
import id.sch.osis.paperless.data.CsvAccountParser
import id.sch.osis.paperless.domain.AccountInput
import id.sch.osis.paperless.domain.LeaderPosition
import id.sch.osis.paperless.domain.OrgCatalog
import id.sch.osis.paperless.domain.OrgCategory
import id.sch.osis.paperless.domain.Permissions
import id.sch.osis.paperless.ui.components.AvatarBadge
import id.sch.osis.paperless.ui.components.EmptyPlaceholder
import id.sch.osis.paperless.ui.components.OrgBadge
import id.sch.osis.paperless.ui.components.OsisCard
import id.sch.osis.paperless.ui.components.SectionHeader
import id.sch.osis.paperless.ui.components.StatusPill
import id.sch.osis.paperless.ui.theme.OsisColors

@Composable
fun ProfileScreen(ui: AppUiState, controller: AppController) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val canManage = Permissions.canManageAccounts(me)
    val canAddLeaders = Permissions.canEnd(me)

    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<id.sch.osis.paperless.domain.UserProfile?>(null) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var csvText by remember { mutableStateOf(CsvAccountParser.TEMPLATE) }

    val revisions = remember(room.messages) { room.messages.filter { it.revision } }
    val myAttendance = remember(room.attendance, me.id) { room.attendance.filter { it.userId == me.id }.sortedByDescending { it.date } }
    val managedMembers = remember(room.users, me.id) { room.users.filter { it.id != me.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Profil Minimalis Terpusat (ala layar Profile di referensi UI/UX)
        item(key = "id_card") {
            OsisCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AvatarBadge(me.initials, me.category, size = 68.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(me.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text("${me.jabatan} • Kelas ${me.kelas}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OrgBadge(me.category, me.orgLabel)
                        StatusPill("@${me.username}", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Pengaturan Tema Gelap / Terang
        item(key = "theme_toggle") {
            OsisCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Mode Gelap (Dark Mode)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Nyaman untuk rapat di ruangan redup", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(checked = ui.darkMode, onCheckedChange = { controller.toggleDarkMode() })
                }
            }
        }

        // Panel Manajemen Anggota & Pimpinan Rapat (Ketua Umum & Sekretaris)
        if (canManage) {
            item(key = "manage_hdr") {
                SectionHeader(
                    title = "Kelola Anggota Rapat (${managedMembers.size})",
                    subtitle = "Tambahkan anggota, pilih jabatan/status, atau atur hak masuk ruang rapat",
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Anggota")
                    }
                    FilledTonalButton(
                        onClick = { showCsvDialog = true },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Impor CSV")
                    }
                }
            }

            if (managedMembers.isEmpty()) {
                item(key = "empty_members") {
                    OsisCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyPlaceholder(
                            icon = Icons.Rounded.PersonAdd,
                            title = "Daftar Anggota Masih Kosong",
                            subtitle = "Tekan tombol Tambah Anggota untuk mendaftarkan Ketua 1, Sekretaris, Sekbid, Fraksi OSIS, Ekstrakurikuler, atau MPK.",
                        )
                    }
                }
            } else {
                items(managedMembers, key = { it.id }) { p ->
                    OsisCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AvatarBadge(p.initials, p.category, size = 38.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "${p.jabatan} • ${p.kelas} • ${p.orgLabel} (@${p.username})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!p.isLeader) {
                                Switch(
                                    checked = p.roomAccess,
                                    onCheckedChange = { controller.setRoomAccess(p.id, it) },
                                )
                            } else {
                                StatusPill("Wakil", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { editTarget = p }) {
                                Icon(Icons.Rounded.Edit, "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { controller.deleteAccount(p.id) }) {
                                Icon(Icons.Rounded.Delete, "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        } else if (!me.isLeader) {
            item(key = "revisions_hdr") {
                SectionHeader(
                    title = "Rekap Poin Revisi Laporan (${revisions.size})",
                    subtitle = "Akses baca-saja terhadap daftar perbaikan yang ditandai Sekretaris",
                )
            }
            if (revisions.isEmpty()) {
                item(key = "no_rev") {
                    OsisCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Belum ada poin revisi yang ditandai pada sesi ini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(revisions, key = { "rev_${it.id}" }) { rev ->
                    OsisCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        rev.anchor?.let { a ->
                            Text("Hal. ${a.page}: \"${a.quote}\"", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        if (rev.text.isNotBlank()) Text(rev.text, style = MaterialTheme.typography.bodyMedium)
                        rev.revisionNote?.let { Text("Catatan Sekretaris: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
                    }
                }
            }

            item(key = "att_hdr") {
                SectionHeader("Riwayat Kehadiran Rapat (${myAttendance.size})")
            }
            if (myAttendance.isEmpty()) {
                item(key = "no_att") {
                    OsisCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Belum ada riwayat rapat sebelumnya.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(myAttendance, key = { "${it.sessionId}_${it.date}" }) { rec ->
                    OsisCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rec.sessionTitle, style = MaterialTheme.typography.titleSmall)
                                Text(formatDate(rec.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                rec.status,
                                if (rec.status.startsWith("Hadir")) OsisColors.SuccessSoft else OsisColors.WarningSoft,
                                if (rec.status.startsWith("Hadir")) OsisColors.SuccessDark else OsisColors.WarningDark,
                                icon = Icons.Rounded.VerifiedUser,
                            )
                        }
                    }
                }
            }
        }

        // Tombol Keluar Akun
        item(key = "logout") {
            OutlinedButton(
                onClick = controller::logout,
                enabled = !ui.isLockedForMe,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (ui.isLockedForMe) "Keluar Akun (Terkunci Saat Rapat)" else "Keluar Akun")
            }
        }
    }

    if (showAddDialog || editTarget != null) {
        AddOrEditMemberDialog(
            existing = editTarget,
            canAddLeaders = canAddLeaders,
            onDismiss = { showAddDialog = false; editTarget = null },
            onSave = { input -> controller.upsertAccount(input); showAddDialog = false; editTarget = null },
        )
    }

    if (showCsvDialog) {
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Impor Akun Peserta (CSV)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Format: nama,kelas,jabatan,kategori(SEKBID/FRAKSI/EKSKUL/MPK),unit,username,pin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = CsvAccountParser.parse(csvText)
                        if (parsed.accounts.isNotEmpty()) controller.importAccounts(parsed.accounts)
                        showCsvDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Impor Sekarang") }
            },
            dismissButton = { TextButton(onClick = { showCsvDialog = false }) { Text("Batal") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddOrEditMemberDialog(
    existing: id.sch.osis.paperless.domain.UserProfile?,
    canAddLeaders: Boolean,
    onDismiss: () -> Unit,
    onSave: (AccountInput) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var kelas by remember(existing) { mutableStateOf(existing?.kelas ?: "XI-1") }
    var jabatan by remember(existing) { mutableStateOf(existing?.jabatan ?: "Anggota") }
    var category by remember(existing) { mutableStateOf(existing?.category ?: OrgCategory.SEKBID) }
    var leaderPos by remember(existing) { mutableStateOf(existing?.leaderPosition ?: LeaderPosition.KETUA_1) }
    var unit by remember(existing) { mutableStateOf(existing?.unit ?: OrgCatalog.sekbidUnits.first()) }
    var username by remember(existing) { mutableStateOf(existing?.username.orEmpty()) }
    var pin by remember(existing) { mutableStateOf(if (existing == null) "1234" else "") }

    val availableCategories = if (canAddLeaders) OrgCategory.entries else OrgCatalog.participantCategories

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Anggota Rapat" else "Edit Anggota Rapat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = kelas, onValueChange = { kelas = it }, label = { Text("Kelas") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = jabatan, onValueChange = { jabatan = it }, label = { Text("Jabatan / Status") }, singleLine = true, modifier = Modifier.weight(1.5f))
                }
                Text("Kategori / Peran:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableCategories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                unit = OrgCatalog.unitsFor(cat).first()
                                if (cat == OrgCategory.PIMPINAN) jabatan = leaderPos.label
                            },
                            label = { Text(cat.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                if (category == OrgCategory.PIMPINAN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(LeaderPosition.KETUA_1, LeaderPosition.SEKRETARIS).forEach { pos ->
                            FilterChip(
                                selected = leaderPos == pos,
                                onClick = { leaderPos = pos; jabatan = pos.label },
                                label = { Text(pos.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit / Asal Organisasi (Sekbid / Fraksi / Ekskul)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it.lowercase().trim() }, label = { Text("Username") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 6) pin = it.filter(Char::isDigit) },
                        label = { Text(if (existing == null) "PIN" else "PIN Baru (opsional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AccountInput(
                            id = existing?.id,
                            name = name,
                            kelas = kelas,
                            jabatan = jabatan,
                            category = category,
                            unit = unit,
                            username = username,
                            pin = pin,
                            roomAccess = existing?.roomAccess ?: true,
                            leaderPosition = if (category == OrgCategory.PIMPINAN) leaderPos else null,
                        ),
                    )
                },
                enabled = name.isNotBlank() && username.length >= 3 && (existing != null || pin.length >= 4),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
