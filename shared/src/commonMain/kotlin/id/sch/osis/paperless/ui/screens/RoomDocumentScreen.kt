package id.sch.osis.paperless.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.sch.osis.paperless.app.AppController
import id.sch.osis.paperless.app.AppUiState
import id.sch.osis.paperless.domain.BlockKind
import id.sch.osis.paperless.domain.ChatMessage
import id.sch.osis.paperless.domain.DocBlock
import id.sch.osis.paperless.domain.HighlightAnchor
import id.sch.osis.paperless.domain.MessageKind
import id.sch.osis.paperless.domain.Permissions
import id.sch.osis.paperless.domain.SessionStatus
import id.sch.osis.paperless.domain.UserRole
import id.sch.osis.paperless.ui.components.EmptyPlaceholder
import id.sch.osis.paperless.ui.components.FocusModeBanner
import id.sch.osis.paperless.ui.components.HeroGradientCard
import id.sch.osis.paperless.ui.components.OsisCard
import id.sch.osis.paperless.ui.components.QuickActionTile
import id.sch.osis.paperless.ui.components.StatusPill
import id.sch.osis.paperless.ui.theme.OsisColors

@Composable
fun RoomDocumentScreen(ui: AppUiState, controller: AppController) {
    val room = ui.room ?: return
    val user = ui.user ?: return
    val doc = room.document
    val page = doc?.pages?.getOrNull(ui.viewingPage - 1)
    val pageHighlights = remember(room.messages, ui.viewingPage) {
        room.messages.filter { it.kind == MessageKind.HIGHLIGHT && it.anchor?.page == ui.viewingPage }
    }

    var selectedAnchor by remember { mutableStateOf<HighlightAnchor?>(null) }
    var highlightComment by remember { mutableStateOf("") }
    var showBreakDialog by remember { mutableStateOf(false) }
    var showEndDialog by remember { mutableStateOf(false) }
    var showNewSessionDialog by remember { mutableStateOf(false) }
    var newSessionTitle by remember { mutableStateOf(room.session.title) }

    val listState = rememberLazyListState()

    LaunchedEffect(ui.focusedAnchor) {
        val anchor = ui.focusedAnchor ?: return@LaunchedEffect
        val idx = page?.blocks?.indexOfFirst { it.id == anchor.blockId } ?: -1
        if (idx >= 0) {
            listState.animateScrollToItem(idx + 3)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Kartu Utama Gradien Royal Blue (ala referensi UI/UX)
        item(key = "hero") {
            HeroGradientCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Kode Sesi • ${room.session.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    StatusPill(
                        text = room.session.status.label,
                        bgColor = Color.White.copy(alpha = 0.22f),
                        fgColor = Color.White,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    room.session.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    doc?.let { "${it.fileName} • ${it.pageCount} halaman" } ?: "Belum ada laporan PDF/Word dilampirkan",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                )
                if (Permissions.canCreateRoom(user) && (room.session.status == SessionStatus.PREPARING || room.session.status == SessionStatus.ENDED)) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = { showNewSessionDialog = true },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buat Ruang Rapat Baru")
                    }
                }
            }
        }

        // Baris Aksi Cepat 4 Kolom (Khusus Pimpinan Rapat — ala baris Featured referensi)
        if (user.isLeader) {
            item(key = "quick_actions") {
                OsisCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        QuickActionTile(
                            icon = Icons.Rounded.UploadFile,
                            label = "Unggah",
                            enabled = Permissions.canUpload(user) && !ui.isBusy && room.session.status != SessionStatus.LIVE,
                            onClick = controller::pickAndUploadDocument,
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            icon = if (room.session.status == SessionStatus.ENDED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                            label = when (room.session.status) {
                                SessionStatus.BREAK -> "Lanjut"
                                SessionStatus.ENDED -> "Sesi Baru"
                                else -> "Mulai"
                            },
                            enabled = when (room.session.status) {
                                SessionStatus.PREPARING -> doc != null
                                SessionStatus.BREAK -> true
                                SessionStatus.ENDED -> true
                                SessionStatus.LIVE -> false
                            },
                            tint = OsisColors.SuccessDark,
                            containerColor = OsisColors.SuccessSoft,
                            onClick = {
                                when (room.session.status) {
                                    SessionStatus.BREAK -> controller.resumeMeeting()
                                    SessionStatus.ENDED -> showNewSessionDialog = true
                                    else -> controller.startMeeting()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            icon = Icons.Rounded.Pause,
                            label = "Jeda",
                            enabled = room.session.status == SessionStatus.LIVE,
                            tint = OsisColors.WarningDark,
                            containerColor = OsisColors.WarningSoft,
                            onClick = { showBreakDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            icon = Icons.Rounded.Stop,
                            label = "Akhiri",
                            enabled = Permissions.canEnd(user) && (room.session.status == SessionStatus.LIVE || room.session.status == SessionStatus.BREAK),
                            tint = OsisColors.DangerDark,
                            containerColor = OsisColors.DangerSoft,
                            onClick = { showEndDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Banner Status Mode Fokus (untuk Peserta atau saat LIVE/BREAK)
        if (!user.isLeader || room.session.status != SessionStatus.PREPARING) {
            item(key = "banner") {
                FocusModeBanner(
                    sessionStatus = room.session.status,
                    isLeader = user.isLeader,
                    isLockedForMe = ui.isLockedForMe,
                    remainingUnlockMillis = ui.activeUnlockGrant?.expiresAt?.let { (it - ui.now).coerceAtLeast(0) },
                    remainingBreakMillis = room.session.breakUntil?.let { (it - ui.now).coerceAtLeast(0) },
                )
            }
        }

        // Toolbar Penampil Dokumen
        if (doc != null && page != null) {
            item(key = "doc_toolbar") {
                OsisCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { controller.changePage(ui.viewingPage - 1) },
                                enabled = ui.viewingPage > 1,
                            ) { Icon(Icons.Rounded.ChevronLeft, "Halaman sebelumnya") }
                            Text(
                                "Hal. ${ui.viewingPage} / ${doc.pageCount}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            IconButton(
                                onClick = { controller.changePage(ui.viewingPage + 1) },
                                enabled = ui.viewingPage < doc.pageCount,
                            ) { Icon(Icons.Rounded.ChevronRight, "Halaman berikutnya") }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { controller.setZoom(ui.docZoom - 0.1f) }) {
                                Icon(Icons.Rounded.Remove, "Perkecil", modifier = Modifier.size(18.dp))
                            }
                            Text("${(ui.docZoom * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { controller.setZoom(ui.docZoom + 0.1f) }) {
                                Icon(Icons.Rounded.Add, "Perbesar", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FilterChip(
                            selected = ui.followLeader,
                            onClick = { controller.setFollowLeader(!ui.followLeader) },
                            leadingIcon = { Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    if (user.isLeader) "Sinkron ke Peserta"
                                    else "Ikuti Pimpinan (Hal. ${room.session.leaderPage})",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Highlight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            Text("Ketuk kalimat untuk komentar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            items(page.blocks, key = { it.id }) { block ->
                DocumentBlockView(
                    block = block,
                    zoom = ui.docZoom,
                    highlights = pageHighlights,
                    focusedAnchor = ui.focusedAnchor,
                    onSentenceClick = { sentenceIdx, quote ->
                        selectedAnchor = HighlightAnchor(page.number, block.id, sentenceIdx, sentenceIdx, quote)
                        highlightComment = ""
                        controller.clearFocusedAnchor()
                    },
                )
            }
        } else {
            item(key = "empty_doc") {
                OsisCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Description,
                        title = "Belum Ada Dokumen Rapat",
                        subtitle = if (user.isLeader) "Ketuk tombol Unggah di atas untuk melampirkan file PDF atau Word (.docx) yang akan dibahas."
                        else "Menunggu Pimpinan Rapat melampirkan laporan.",
                    )
                }
            }
        }
    }

    selectedAnchor?.let { anchor ->
        AlertDialog(
            onDismissRequest = { selectedAnchor = null },
            icon = { Icon(Icons.Rounded.Highlight, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Sorot Kalimat (Hal. ${anchor.page})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = if (user.isLeader) OsisColors.HighlightLeaderBg else OsisColors.HighlightParticipantBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (user.isLeader) OsisColors.HighlightLeader else OsisColors.HighlightParticipant,
                        ),
                    ) {
                        Text(
                            "\"${anchor.quote}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OsisColors.TextPrimary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    OutlinedTextField(
                        value = highlightComment,
                        onValueChange = { highlightComment = it },
                        label = { Text("Komentar / Pertanyaan / Usul Revisi") },
                        placeholder = { Text("Opsional — ketik tanggapan Anda…") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.sendHighlight(anchor, highlightComment)
                        selectedAnchor = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Kirim ke Diskusi") }
            },
            dismissButton = {
                TextButton(onClick = { selectedAnchor = null }) { Text("Batal") }
            },
        )
    }

    if (showBreakDialog) {
        AlertDialog(
            onDismissRequest = { showBreakDialog = false },
            title = { Text("Jeda / Istirahat Rapat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Kunci perangkat peserta akan dibuka sementara selama durasi istirahat, lalu otomatis terkunci kembali.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { m ->
                            FilledTonalButton(
                                onClick = { controller.pauseMeeting(m); showBreakDialog = false },
                                modifier = Modifier.weight(1f),
                            ) { Text("$m mnt") }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showBreakDialog = false }) { Text("Tutup") } },
        )
    }

    if (showEndDialog) {
        AlertDialog(
            onDismissRequest = { showEndDialog = false },
            title = { Text("Akhiri Rapat?") },
            text = { Text("Seluruh kunci perangkat peserta akan dilepas dan data kehadiran serta rekap revisi akan disimpan.") },
            confirmButton = {
                Button(
                    onClick = { controller.endMeeting(); showEndDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = OsisColors.Danger),
                ) { Text("Akhiri Rapat") }
            },
            dismissButton = { TextButton(onClick = { showEndDialog = false }) { Text("Batal") } },
        )
    }

    if (showNewSessionDialog) {
        AlertDialog(
            onDismissRequest = { showNewSessionDialog = false },
            title = { Text("Siapkan Sesi Rapat Baru") },
            text = {
                OutlinedTextField(
                    value = newSessionTitle,
                    onValueChange = { newSessionTitle = it },
                    label = { Text("Judul Rapat") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                Button(onClick = { controller.prepareNewSession(newSessionTitle); showNewSessionDialog = false }) {
                    Text("Buat Sesi")
                }
            },
            dismissButton = { TextButton(onClick = { showNewSessionDialog = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun DocumentBlockView(
    block: DocBlock,
    zoom: Float,
    highlights: List<ChatMessage>,
    focusedAnchor: HighlightAnchor?,
    onSentenceClick: (Int, String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.sentences.forEachIndexed { idx, sentence ->
                val matching = highlights.filter { it.anchor?.covers(block.id, idx) == true }
                val isFocused = focusedAnchor?.covers(block.id, idx) == true
                val hasLeader = matching.any { it.senderRole == UserRole.LEADER }
                val hasParticipant = matching.any { it.senderRole == UserRole.PARTICIPANT }

                val bg = when {
                    isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    hasLeader -> OsisColors.HighlightLeader.copy(alpha = 0.45f)
                    hasParticipant -> OsisColors.HighlightParticipant.copy(alpha = 0.5f)
                    else -> Color.Transparent
                }

                val baseSize = when (block.kind) {
                    BlockKind.TITLE -> 18f
                    BlockKind.HEADING -> 15.5f
                    BlockKind.TABLE_ROW -> 12.5f
                    else -> 14f
                }
                val weight = when (block.kind) {
                    BlockKind.TITLE, BlockKind.HEADING -> FontWeight.Bold
                    else -> FontWeight.Normal
                }
                val prefix = if (block.kind == BlockKind.BULLET && idx == 0) "•  " else ""

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .clickable { onSentenceClick(idx, sentence) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Column {
                        Text(
                            text = prefix + sentence,
                            fontSize = (baseSize * zoom).sp,
                            lineHeight = (baseSize * 1.48f * zoom).sp,
                            fontWeight = weight,
                            color = if (block.kind == BlockKind.TITLE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (matching.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${matching.size} sorotan • ${matching.last().senderName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
