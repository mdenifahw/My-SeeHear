package id.sch.osis.paperless.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.sch.osis.paperless.app.AppController
import id.sch.osis.paperless.app.AppUiState
import id.sch.osis.paperless.app.LiveRoomSubPage
import id.sch.osis.paperless.core.decodeImageBitmap
import id.sch.osis.paperless.core.formatCountdown
import id.sch.osis.paperless.core.formatTime
import id.sch.osis.paperless.domain.BlockKind
import id.sch.osis.paperless.domain.ChatMessage
import id.sch.osis.paperless.domain.DocBlock
import id.sch.osis.paperless.domain.HighlightAnchor
import id.sch.osis.paperless.domain.MessageKind
import id.sch.osis.paperless.domain.Permissions
import id.sch.osis.paperless.domain.SessionStatus
import id.sch.osis.paperless.domain.UnlockStatus
import id.sch.osis.paperless.domain.UserRole
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.ui.components.EmptyPlaceholder
import id.sch.osis.paperless.ui.components.IncomingNotificationBanner
import id.sch.osis.paperless.ui.components.StatusPill
import id.sch.osis.paperless.ui.theme.OsisColors
import kotlin.math.max
import kotlin.math.min

/**
 * Halaman Ruang Rapat Aktif khusus Mobile App yang terbagi menjadi 2 bagian halaman:
 *  - Bagian 1 ([LiveRoomSubPage.DOCUMENT]): Tampilan Word/PDF Laporan Full Page + Page X/Y + Kirim Chat.
 *  - Bagian 2 ([LiveRoomSubPage.SUBMITTED_SENTENCES]): Berisikan Seluruh Kalimat yang Diajukan.
 */
@Composable
fun LiveMeetingScreen(ui: AppUiState, controller: AppController) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val doc = room.document
    val totalPages = (doc?.pageCount ?: 1).coerceAtLeast(1)
    val currentPageNum = ui.viewingPage.coerceIn(1, totalPages)
    val currentPage = doc?.pages?.getOrNull(currentPageNum - 1)
    val pageBitmap = remember(currentPage?.imageBase64) { currentPage?.imageBase64?.let(::decodeImageBitmap) }

    // Kalimat yang sedang diblok oleh peserta pada halaman saat ini sebelum menekan "Kirim Chat"
    var blockedAnchor by remember(currentPageNum, doc?.id) { mutableStateOf<HighlightAnchor?>(null) }
    var showPageJumpDialog by remember { mutableStateOf(false) }
    var showSendChatDialog by remember { mutableStateOf(false) }
    var questionNote by remember { mutableStateOf("") }
    var showExitDialog by remember { mutableStateOf(false) }

    val submittedHighlights = remember(room.messages) {
        room.messages.filter { it.kind == MessageKind.HIGHLIGHT && it.anchor != null }
    }
    val pageHighlights = remember(submittedHighlights, currentPageNum) {
        submittedHighlights.filter { it.anchor?.page == currentPageNum }
    }

    val isHandRaised = room.hasRaisedHand(me.id)
    val pendingUnlockCount = if (me.isLeader) room.unlockRequests.count { it.status == UnlockStatus.PENDING } else 0
    val leaderAlertCount = if (me.isLeader) pendingUnlockCount + room.raisedHands.size else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Banner notifikasi masuk aman / feedback singkat
        ui.latestNotificationBanner?.let { notif ->
            IncomingNotificationBanner(notif, onDismiss = controller::dismissNotificationBanner)
        }
        ui.banner?.let { b ->
            val (bg, fg) = when (b.level) {
                NoticeLevel.SUCCESS -> OsisColors.SuccessSoft to OsisColors.SuccessDark
                NoticeLevel.WARNING -> OsisColors.WarningSoft to OsisColors.WarningDark
                NoticeLevel.ERROR -> OsisColors.DangerSoft to OsisColors.DangerDark
                NoticeLevel.INFO -> OsisColors.PrimarySoft to OsisColors.PrimaryDark
            }
            Surface(
                onClick = controller::dismissBanner,
                modifier = Modifier.fillMaxWidth(),
                color = bg,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    b.message,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        // ── BARIS 1: [ Keluar ]  |  [ Judul Rapat atau Sidang ] ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = { showExitDialog = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.height(46.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        if (ui.isLockedForMe) Icons.Rounded.Lock else Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = "Keluar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        "Keluar",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (leaderAlertCount > 0) {
                        Badge(containerColor = OsisColors.Danger, contentColor = Color.White) {
                            Text("$leaderAlertCount")
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(46.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = room.session.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // ── BARIS 2: BINGKAI UTAMA FULL PAGE (Laporan ATAU Kalimat yang Diajukan) ──
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        ) {
            when (ui.liveSubPage) {
                LiveRoomSubPage.DOCUMENT -> {
                    DocumentFullPageContent(
                        doc = doc,
                        page = currentPage,
                        pageNumber = currentPageNum,
                        totalPages = totalPages,
                        pageBitmap = pageBitmap,
                        zoom = ui.docZoom,
                        pageHighlights = pageHighlights,
                        focusedAnchor = ui.focusedAnchor,
                        blockedAnchor = blockedAnchor,
                        onSentenceTap = { block, sentenceIdx ->
                            controller.clearFocusedAnchor()
                            val current = blockedAnchor
                            blockedAnchor = when {
                                current != null && current.blockId == block.id && current.startSentence == sentenceIdx && current.endSentence == sentenceIdx -> null
                                current != null && current.blockId == block.id -> {
                                    val start = min(current.startSentence, sentenceIdx)
                                    val end = max(current.endSentence, sentenceIdx)
                                    val quote = block.sentences.subList(start, end + 1).joinToString(" ")
                                    HighlightAnchor(currentPageNum, block.id, start, end, quote)
                                }
                                else -> HighlightAnchor(
                                    page = currentPageNum,
                                    blockId = block.id,
                                    startSentence = sentenceIdx,
                                    endSentence = sentenceIdx,
                                    quote = block.sentences[sentenceIdx],
                                )
                            }
                        },
                        onClearBlock = { blockedAnchor = null },
                        onPrevPage = { if (currentPageNum > 1) controller.changePage(currentPageNum - 1) },
                        onNextPage = { if (currentPageNum < totalPages) controller.changePage(currentPageNum + 1) },
                        onPageButtonClick = { if (doc != null) showPageJumpDialog = true },
                        onSendChatClick = {
                            if (blockedAnchor == null) {
                                controller.showBanner(
                                    NoticeLevel.WARNING,
                                    "Blok (ketuk) kalimat pada laporan terlebih dahulu sebelum menekan Kirim Chat.",
                                )
                            } else {
                                questionNote = ""
                                showSendChatDialog = true
                            }
                        },
                    )
                }

                LiveRoomSubPage.SUBMITTED_SENTENCES -> {
                    SubmittedSentencesContent(
                        submitted = submittedHighlights,
                        raisedHands = room.raisedHands,
                        canMarkRevision = Permissions.canMarkRevision(me),
                        onJumpToPage = { anchor -> controller.jumpToHighlight(anchor) },
                        onToggleRevision = { msg ->
                            controller.toggleRevision(msg.id, marked = !msg.revision)
                        },
                    )
                }
            }
        }

        // ── BARIS 3: [ Angkat Tangan ]  |  [ Kolom Chat / Halaman Rapat ] ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = controller::toggleRaiseHand,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isHandRaised) OsisColors.Warning else MaterialTheme.colorScheme.surface,
                    contentColor = if (isHandRaised) Color.White else MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(
                    1.5.dp,
                    if (isHandRaised) OsisColors.Warning else MaterialTheme.colorScheme.outline,
                ),
            ) {
                Icon(Icons.Rounded.FrontHand, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isHandRaised) "Tangan Diangkat" else "Angkat Tangan",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (ui.liveSubPage == LiveRoomSubPage.DOCUMENT) {
                Button(
                    onClick = { controller.setLiveSubPage(LiveRoomSubPage.SUBMITTED_SENTENCES) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Kolom Chat",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    if (submittedHighlights.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Badge(containerColor = Color.White, contentColor = MaterialTheme.colorScheme.primary) {
                            Text("${submittedHighlights.size}")
                        }
                    }
                }
            } else {
                Button(
                    onClick = { controller.setLiveSubPage(LiveRoomSubPage.DOCUMENT) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Halaman Rapat",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        // ── BARIS 4: Catatan Bawah ──
        Text(
            text = "* Blok Bagian yang ingin ditanyakan",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }

    // ── Dialog Pindah Halaman (Input Nomor Halaman) ──
    if (showPageJumpDialog && doc != null) {
        var pageInput by remember { mutableStateOf(currentPageNum.toString()) }
        AlertDialog(
            onDismissRequest = { showPageJumpDialog = false },
            title = { Text("Pindah ke Halaman") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Masukkan nomor halaman (1 – $totalPages) untuk langsung membuka halaman laporan tersebut.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { pageInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("Nomor Halaman (1–$totalPages)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pageInput.toIntOrNull()?.coerceIn(1, totalPages) ?: currentPageNum
                        controller.changePage(target)
                        showPageJumpDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Buka Halaman") }
            },
            dismissButton = {
                TextButton(onClick = { showPageJumpDialog = false }) { Text("Batal") }
            },
        )
    }

    // ── Dialog Kirim Chat (Mengirim Kalimat yang Diblok ke "Kalimat yang Diajukan") ──
    if (showSendChatDialog && blockedAnchor != null) {
        val anchor = blockedAnchor!!
        AlertDialog(
            onDismissRequest = { showSendChatDialog = false },
            icon = { Icon(Icons.AutoMirrored.Rounded.Send, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Ajukan Bagian Laporan (Hal. ${anchor.page})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = OsisColors.HighlightParticipantBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OsisColors.HighlightParticipant),
                    ) {
                        Text(
                            "\"${anchor.quote}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OsisColors.TextPrimary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    OutlinedTextField(
                        value = questionNote,
                        onValueChange = { questionNote = it },
                        label = { Text("Pertanyaan / Catatan (Opsional)") },
                        placeholder = { Text("Tulis apa yang ingin ditanyakan…") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.sendHighlight(anchor, questionNote)
                        blockedAnchor = null
                        showSendChatDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Kirim ke Kalimat Diajukan") }
            },
            dismissButton = {
                TextButton(onClick = { showSendChatDialog = false }) { Text("Batal") }
            },
        )
    }

    // ── Dialog Tombol "Keluar" (Izin Pimpinan untuk Peserta / Kontrol Cepat untuk Pimpinan) ──
    if (showExitDialog) {
        if (me.isLeader) {
            LeaderQuickRoomDialog(
                ui = ui,
                controller = controller,
                onDismiss = { showExitDialog = false },
            )
        } else {
            ParticipantExitPermissionDialog(
                ui = ui,
                controller = controller,
                onDismiss = { showExitDialog = false },
            )
        }
    }
}

@Composable
private fun DocumentFullPageContent(
    doc: id.sch.osis.paperless.domain.MeetingDocument?,
    page: id.sch.osis.paperless.domain.DocPage?,
    pageNumber: Int,
    totalPages: Int,
    pageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    zoom: Float,
    pageHighlights: List<ChatMessage>,
    focusedAnchor: HighlightAnchor?,
    blockedAnchor: HighlightAnchor?,
    onSentenceTap: (DocBlock, Int) -> Unit,
    onClearBlock: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onPageButtonClick: () -> Unit,
    onSendChatClick: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(focusedAnchor, pageNumber) {
        val anchor = focusedAnchor ?: return@LaunchedEffect
        if (anchor.page != pageNumber) return@LaunchedEffect
        val idx = page?.blocks?.indexOfFirst { it.id == anchor.blockId } ?: -1
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Area Utama Laporan Full Page
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (doc == null || page == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Description,
                        title = "Belum Ada Laporan",
                        subtitle = "Menunggu Pimpinan Rapat melampirkan file Word atau PDF laporan.",
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (pageBitmap != null) {
                        item(key = "pdf_visual_$pageNumber") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Image(
                                    bitmap = pageBitmap,
                                    contentDescription = "Halaman $pageNumber PDF",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    items(page.blocks, key = { it.id }) { block ->
                        FullPageSentenceBlock(
                            block = block,
                            zoom = zoom,
                            pageHighlights = pageHighlights,
                            focusedAnchor = focusedAnchor,
                            blockedAnchor = blockedAnchor,
                            onSentenceTap = { idx -> onSentenceTap(block, idx) },
                        )
                    }
                }
            }
        }

        // Pratinjau bagian yang sedang diblok peserta sebelum dikirim
        if (blockedAnchor != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Highlight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Diblok: \"${blockedAnchor.quote}\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClearBlock, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, "Batal blok", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Baris Bawah DI DALAM Bingkai Utama: [ Page 1/100 ]  |  [ Kirim Chat ]
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onPrevPage, enabled = pageNumber > 1, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, "Sebelumnya", modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onPageButtonClick)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Page $pageNumber/$totalPages",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = onNextPage, enabled = pageNumber < totalPages, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronRight, "Berikutnya", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Button(
                onClick = onSendChatClick,
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (blockedAnchor != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (blockedAnchor != null) Color.White else MaterialTheme.colorScheme.onSurface,
                ),
                border = if (blockedAnchor == null) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kirim Chat", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FullPageSentenceBlock(
    block: DocBlock,
    zoom: Float,
    pageHighlights: List<ChatMessage>,
    focusedAnchor: HighlightAnchor?,
    blockedAnchor: HighlightAnchor?,
    onSentenceTap: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        block.sentences.forEachIndexed { idx, sentence ->
            val isBlockedNow = blockedAnchor?.covers(block.id, idx) == true
            val isFocused = focusedAnchor?.covers(block.id, idx) == true
            val submittedForSentence = pageHighlights.filter { it.anchor?.covers(block.id, idx) == true }

            val bg = when {
                isBlockedNow -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                isFocused -> OsisColors.HighlightLeader.copy(alpha = 0.55f)
                submittedForSentence.isNotEmpty() -> OsisColors.HighlightParticipant.copy(alpha = 0.45f)
                else -> Color.Transparent
            }

            val baseSize = when (block.kind) {
                BlockKind.TITLE -> 17.5f
                BlockKind.HEADING -> 15f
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
                    .clickable { onSentenceTap(idx) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(
                    text = prefix + sentence,
                    fontSize = (baseSize * zoom).sp,
                    lineHeight = (baseSize * 1.5f * zoom).sp,
                    fontWeight = weight,
                    color = if (block.kind == BlockKind.TITLE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * Bagian 2 (Gambar Kedua): Berisikan Seluruh Kalimat yang Diajukan
 * Menampilkan Nama Pengaju, Bagian Peserta (OSIS/Ekskul/Sekbid/MPK), Halaman yang Diajukan, serta kutipan kalimatnya.
 */
@Composable
private fun SubmittedSentencesContent(
    submitted: List<ChatMessage>,
    raisedHands: List<id.sch.osis.paperless.domain.RaisedHand>,
    canMarkRevision: Boolean,
    onJumpToPage: (HighlightAnchor) -> Unit,
    onToggleRevision: (ChatMessage) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Header dalam bingkai
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Kalimat yang Diajukan (${submitted.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (raisedHands.isNotEmpty()) {
                StatusPill(
                    text = "✋ ${raisedHands.size} Angkat Tangan",
                    bgColor = OsisColors.WarningSoft,
                    fgColor = OsisColors.WarningDark,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Daftar peserta yang sedang angkat tangan (pertanyaan lisan langsung di ruangan)
        if (raisedHands.isNotEmpty()) {
            Surface(
                color = OsisColors.WarningSoft.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "Antrean Angkat Tangan (Pertanyaan Langsung):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OsisColors.WarningDark,
                    )
                    raisedHands.forEachIndexed { i, rh ->
                        Text(
                            "${i + 1}. ${rh.userName} • ${rh.userOrg} (Hal. ${rh.page})",
                            style = MaterialTheme.typography.bodySmall,
                            color = OsisColors.TextPrimary,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (submitted.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyPlaceholder(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    title = "Belum Ada Kalimat yang Diajukan",
                    subtitle = "Blok kalimat di Halaman Rapat lalu tekan \"Kirim Chat\" agar muncul di daftar ini.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(submitted, key = { it.id }) { msg ->
                    val anchor = msg.anchor ?: return@items
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (msg.revision) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Data Pengaju: (a) Nama pengaju, (b) Bagian peserta, (c) Halaman yang diajukan
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            text = msg.senderOrg.ifBlank { "Peserta" },
                                            bgColor = MaterialTheme.colorScheme.primaryContainer,
                                            fgColor = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = formatTime(msg.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { onJumpToPage(anchor) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = OsisColors.PrimarySoft,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Halaman ${anchor.page}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = OsisColors.PrimaryDark,
                                        )
                                        Icon(Icons.Rounded.OpenInNew, null, tint = OsisColors.PrimaryDark, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }

                            // Kalimat yang diblok dari laporan
                            Surface(
                                onClick = { onJumpToPage(anchor) },
                                color = if (msg.senderRole == UserRole.LEADER) OsisColors.HighlightLeaderBg else OsisColors.HighlightParticipantBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (msg.senderRole == UserRole.LEADER) OsisColors.HighlightLeader else OsisColors.HighlightParticipant,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "\"${anchor.quote}\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OsisColors.TextPrimary,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }

                            if (msg.text.isNotBlank()) {
                                Text(
                                    text = "Pertanyaan: ${msg.text}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (canMarkRevision) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = { onToggleRevision(msg) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Icon(
                                            if (msg.revision) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (msg.revision) "Ditandai Notulensi" else "Tandai Notulensi",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog Tombol "Keluar" untuk Peserta Rapat:
 * Peserta tidak dapat keluar dari ruang rapat / aplikasi selama rapat berlangsung
 * kecuali telah diizinkan oleh Pimpinan Rapat (atau rapat telah selesai).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParticipantExitPermissionDialog(
    ui: AppUiState,
    controller: AppController,
    onDismiss: () -> Unit,
) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val activeGrant = ui.activeUnlockGrant
    val myLatestReq = room.unlockRequests.filter { it.userId == me.id }.maxByOrNull { it.createdAt }
    val isPending = myLatestReq?.status == UnlockStatus.PENDING

    var reason by remember { mutableStateOf("") }
    val presets = listOf("Izin ke toilet", "Dipanggil guru / pembina", "Keperluan darurat keluarga")

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (ui.isLockedForMe) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = if (ui.isLockedForMe) OsisColors.Danger else OsisColors.SuccessDark,
            )
        },
        title = {
            Text(
                if (!ui.isLockedForMe) "Izin Keluar Aktif"
                else "Izin Keluar Ruang Rapat",
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    !ui.isLockedForMe -> {
                        val remText = activeGrant?.expiresAt?.let {
                            " (sisa waktu izin ${formatCountdown((it - ui.now).coerceAtLeast(0))})"
                        }.orEmpty()
                        Text(
                            "Pimpinan Rapat telah mengizinkan Anda$remText. Anda dapat keluar dari ruang rapat sekarang.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    isPending && myLatestReq != null -> {
                        Surface(
                            color = OsisColors.WarningSoft,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Menunggu Persetujuan Pimpinan Rapat…",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OsisColors.WarningDark,
                                )
                                Text(
                                    "Alasan: \"${myLatestReq.reason}\"\nAnda belum dapat keluar sampai Pimpinan menyetujui atau rapat selesai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OsisColors.WarningDark,
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            "Selama rapat berlangsung, peserta tidak dapat keluar dari aplikasi tanpa izin Pimpinan Rapat. Tuliskan alasan Anda:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (myLatestReq?.status == UnlockStatus.REJECTED) {
                            Surface(color = OsisColors.DangerSoft, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    "Ditolak oleh ${myLatestReq.decidedByName ?: "Pimpinan"}: ${myLatestReq.note ?: "-"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OsisColors.DangerDark,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            presets.forEach { p ->
                                FilterChip(
                                    selected = reason == p,
                                    onClick = { reason = p },
                                    label = { Text(p, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Alasan izin keluar") },
                            placeholder = { Text("Tulis alasan kepada Pimpinan Rapat…") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                !ui.isLockedForMe -> {
                    Button(
                        onClick = {
                            onDismiss()
                            controller.logout()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OsisColors.Danger),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Keluar Ruang Rapat") }
                }

                isPending && myLatestReq != null -> {
                    OutlinedButton(
                        onClick = { controller.cancelUnlock(myLatestReq.id) },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Batalkan Permintaan") }
                }

                else -> {
                    Button(
                        onClick = {
                            controller.requestUnlock(reason, minutes = 5)
                            reason = ""
                        },
                        enabled = reason.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Minta Izin Pimpinan") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

/**
 * Panel cepat Pimpinan / Wakil Rapat saat menekan tombol "Keluar" di layar Ruang Rapat:
 * menyetujui/menolak permintaan keluar peserta, melihat antrean angkat tangan, menjeda/mengakhiri rapat,
 * atau membuka Panel Pengurus (kelola anggota & ekspor notulensi).
 */
@Composable
private fun LeaderQuickRoomDialog(
    ui: AppUiState,
    controller: AppController,
    onDismiss: () -> Unit,
) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val pendingUnlocks = room.unlockRequests.filter { it.status == UnlockStatus.PENDING }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kontrol Ruang Rapat") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Antrean Izin Keluar Peserta
                Text(
                    "Permintaan Izin Keluar (${pendingUnlocks.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (pendingUnlocks.isEmpty()) {
                    Text("Tidak ada permintaan izin keluar saat ini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    pendingUnlocks.forEach { req ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${req.userName} (${req.userOrg})", style = MaterialTheme.typography.titleSmall)
                                Text("Alasan: \"${req.reason}\"", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = { controller.decideUnlock(req.id, approve = true, minutes = 5) },
                                        colors = ButtonDefaults.buttonColors(containerColor = OsisColors.SuccessDark),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                    ) { Text("Izinkan (5 mnt)", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { controller.decideUnlock(req.id, approve = false) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                    ) { Text("Tolak", color = OsisColors.Danger, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 2. Antrean Peserta Angkat Tangan
                Text(
                    "Peserta Angkat Tangan (${room.raisedHands.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (room.raisedHands.isEmpty()) {
                    Text("Belum ada peserta yang mengangkat tangan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    room.raisedHands.forEach { rh ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rh.userName, style = MaterialTheme.typography.labelLarge)
                                Text("${rh.userOrg} • Hal. ${rh.page}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { controller.clearRaisedHand(rh.userId) }) {
                                Text("Selesai")
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 3. Navigasi & Kontrol Sesi Pimpinan
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        controller.setLeaderInLiveView(false)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("Buka Panel Pengurus (Anggota / Kehadiran)") }

                if (room.session.status == SessionStatus.LIVE) {
                    OutlinedButton(
                        onClick = { controller.pauseMeeting(5); onDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Jeda Istirahat 5 Menit") }
                } else if (room.session.status == SessionStatus.BREAK) {
                    Button(
                        onClick = { controller.resumeMeeting(); onDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Lanjutkan Rapat") }
                }

                if (Permissions.canEnd(me)) {
                    Button(
                        onClick = { controller.endMeeting(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = OsisColors.Danger),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Akhiri Rapat (Buka Kunci Semua Peserta)") }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}
