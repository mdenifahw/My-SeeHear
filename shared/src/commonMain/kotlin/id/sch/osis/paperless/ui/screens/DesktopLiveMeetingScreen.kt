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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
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
import id.sch.osis.paperless.app.DesktopLiveSubPage
import id.sch.osis.paperless.core.decodeImageBitmap
import id.sch.osis.paperless.core.formatCountdown
import id.sch.osis.paperless.core.formatElapsed
import id.sch.osis.paperless.core.formatTime
import id.sch.osis.paperless.domain.BlockKind
import id.sch.osis.paperless.domain.ChatMessage
import id.sch.osis.paperless.domain.DocBlock
import id.sch.osis.paperless.domain.HighlightAnchor
import id.sch.osis.paperless.domain.MessageKind
import id.sch.osis.paperless.domain.Permissions
import id.sch.osis.paperless.domain.PresenceStatus
import id.sch.osis.paperless.domain.RaisedHand
import id.sch.osis.paperless.domain.RoomState
import id.sch.osis.paperless.domain.SessionStatus
import id.sch.osis.paperless.domain.UnlockRequest
import id.sch.osis.paperless.domain.UnlockStatus
import id.sch.osis.paperless.domain.UserProfile
import id.sch.osis.paperless.domain.UserRole
import id.sch.osis.paperless.protocol.NoticeLevel
import id.sch.osis.paperless.ui.components.AvatarBadge
import id.sch.osis.paperless.ui.components.EmptyPlaceholder
import id.sch.osis.paperless.ui.components.OrgBadge
import id.sch.osis.paperless.ui.components.StatusPill
import id.sch.osis.paperless.ui.theme.OsisColors
import kotlin.math.max
import kotlin.math.min

/**
 * Dashboard Ruang Rapat Aktif khusus Desktop App (sesuai 3 gambar rancangan Desktop):
 *  - Gambar 1 (Pimpinan - MAIN_REPORT): Laporan PDF/Word (kiri) + Pertanyaan yang Diajukan (kanan)
 *    + tombol bawah [Page X/Y] [Kirim Chat] [Izin Peserta] ... [Akhiri Rapat].
 *  - Gambar 2 (Pimpinan - PARTICIPANT_MANAGEMENT): Peserta yang Mengajukan / Terjawab (kiri)
 *    + Daftar Hadir Peserta & Notifikasi Izin Keluar (kanan) + tombol bawah [Halaman Laporan].
 *  - Gambar 3 (Peserta Desktop): Laporan PDF/Word (kiri) + Pertanyaan yang Diajukan (kanan)
 *    + tombol bawah [Page X/Y] [Kirim Chat].
 */
@Composable
fun DesktopLiveMeetingScreen(ui: AppUiState, controller: AppController) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val doc = room.document
    val totalPages = (doc?.pageCount ?: 1).coerceAtLeast(1)
    val currentPageNum = ui.viewingPage.coerceIn(1, totalPages)
    val currentPage = doc?.pages?.getOrNull(currentPageNum - 1)
    val pageBitmap = remember(currentPage?.imageBase64) { currentPage?.imageBase64?.let(::decodeImageBitmap) }

    var blockedAnchor by remember(currentPageNum, doc?.id) { mutableStateOf<HighlightAnchor?>(null) }
    var showPageJumpDialog by remember { mutableStateOf(false) }
    var showSendChatDialog by remember { mutableStateOf(false) }
    var questionNote by remember { mutableStateOf("") }
    var showExitDialog by remember { mutableStateOf(false) }
    var showEndConfirmDialog by remember { mutableStateOf(false) }

    val submittedQuestions = remember(room.messages) {
        room.messages.filter { it.kind == MessageKind.HIGHLIGHT && it.anchor != null }
    }
    val pageHighlights = remember(submittedQuestions, currentPageNum) {
        submittedQuestions.filter { it.anchor?.page == currentPageNum }
    }
    val pendingUnlocks = remember(room.unlockRequests) {
        room.unlockRequests.filter { it.status == UnlockStatus.PENDING }
    }

    val elapsedMillis = (ui.now - (room.session.startedAt ?: ui.now)).coerceAtLeast(0L)
    val timeText = if (room.session.status == SessionStatus.BREAK && room.session.breakUntil != null) {
        "Istirahat • ${formatCountdown((room.session.breakUntil - ui.now).coerceAtLeast(0L))}"
    } else {
        formatElapsed(elapsedMillis)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Banner feedback singkat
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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // ── BARIS ATAS: [ Keluar ]  |  [ Judul Rapat atau Sidang ]  |  [ Waktu Rapat Berlangsung ] ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = { showExitDialog = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.height(48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        if (ui.isLockedForMe) Icons.Rounded.Lock else Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = "Keluar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "Keluar",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = room.session.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.height(48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            "Waktu Rapat Berlangsung",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            timeText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // ── AREA TENGAH & BAWAH (Menyesuaikan Peran & Sub-Dashboard) ──
        if (me.isLeader && ui.desktopSubPage == DesktopLiveSubPage.PARTICIPANT_MANAGEMENT) {
            // ════════════ GAMBAR KEDUA: [Peserta yang Mengajukan] | [Daftar Hadir Peserta] ════════════
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Kotak Kiri: Peserta yang Mengajukan (Konfirmasi Pertanyaan Terjawab)
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                ) {
                    AnsweredConfirmationPanel(
                        questions = submittedQuestions,
                        onConfirmAnswered = { msgId, answered -> controller.markQuestionAnswered(msgId, answered) },
                        onJumpToPage = { anchor -> controller.jumpToHighlight(anchor) },
                    )
                }

                // Kotak Kanan: Daftar Hadir Peserta + Notifikasi Izin Keluar Aplikasi
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                ) {
                    AttendeeAndExitRequestsPanel(
                        room = room,
                        pendingUnlocks = pendingUnlocks,
                        onDecideUnlock = { reqId, approve ->
                            controller.decideUnlock(reqId, approve = approve, minutes = 5)
                        },
                    )
                }
            }

            // Baris Bawah Gambar Kedua: [ Halaman Laporan ] di tengah
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = { controller.setDesktopSubPage(DesktopLiveSubPage.MAIN_REPORT) },
                    modifier = Modifier.width(240.dp).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Halaman Laporan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // ════════════ GAMBAR PERTAMA (Pimpinan) & GAMBAR KETIGA (Peserta Desktop) ════════════
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Bingkai Kiri (66%): Tampilan Laporan PDF atau Word
                Surface(
                    modifier = Modifier.weight(0.66f).fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                ) {
                    DesktopReportViewerPane(
                        doc = doc,
                        page = currentPage,
                        pageNumber = currentPageNum,
                        pageBitmap = pageBitmap,
                        zoom = ui.docZoom,
                        onZoomChange = controller::setZoom,
                        pageHighlights = pageHighlights,
                        focusedAnchor = ui.focusedAnchor,
                        blockedAnchor = blockedAnchor,
                        onSentenceTap = { block, sentenceIdx ->
                            controller.clearFocusedAnchor()
                            val cur = blockedAnchor
                            blockedAnchor = when {
                                cur != null && cur.blockId == block.id && cur.startSentence == sentenceIdx && cur.endSentence == sentenceIdx -> null
                                cur != null && cur.blockId == block.id -> {
                                    val start = min(cur.startSentence, sentenceIdx)
                                    val end = max(cur.endSentence, sentenceIdx)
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
                    )
                }

                // Bingkai Kanan (34%): Pertanyaan yang Diajukan
                Surface(
                    modifier = Modifier.weight(0.34f).fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                ) {
                    DesktopSubmittedQuestionsPane(
                        me = me,
                        questions = submittedQuestions,
                        raisedHands = room.raisedHands,
                        isHandRaised = room.hasRaisedHand(me.id),
                        onToggleRaiseHand = controller::toggleRaiseHand,
                        onClearRaisedHand = controller::clearRaisedHand,
                        onJumpToPage = controller::jumpToHighlight,
                        onMarkAnswered = { msgId, answered -> controller.markQuestionAnswered(msgId, answered) },
                        onToggleRevision = { msg -> controller.toggleRevision(msg.id, !msg.revision) },
                    )
                }
            }

            // Baris Tombol Bawah (Gambar 1 untuk Pimpinan vs Gambar 3 untuk Peserta Desktop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Area bawah Bingkai Kiri
                Row(
                    modifier = Modifier.weight(0.66f),
                    horizontalArrangement = if (me.isLeader) Arrangement.spacedBy(10.dp) else Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // [ Page 1/100 ]
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        modifier = (if (me.isLeader) Modifier.weight(1f) else Modifier.width(210.dp)).height(46.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { if (currentPageNum > 1) controller.changePage(currentPageNum - 1) },
                                enabled = currentPageNum > 1,
                            ) { Icon(Icons.Rounded.ChevronLeft, "Sebelumnya") }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = doc != null) { showPageJumpDialog = true }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "Page $currentPageNum/$totalPages",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            IconButton(
                                onClick = { if (currentPageNum < totalPages) controller.changePage(currentPageNum + 1) },
                                enabled = currentPageNum < totalPages,
                            ) { Icon(Icons.Rounded.ChevronRight, "Berikutnya") }
                        }
                    }

                    // [ Kirim Chat ]
                    Button(
                        onClick = {
                            if (blockedAnchor == null) {
                                controller.showBanner(
                                    NoticeLevel.WARNING,
                                    "Blok (klik) kalimat pada laporan terlebih dahulu sebelum menekan Kirim Chat.",
                                )
                            } else {
                                questionNote = ""
                                showSendChatDialog = true
                            }
                        },
                        modifier = (if (me.isLeader) Modifier.weight(1f) else Modifier.width(210.dp)).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (blockedAnchor != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            contentColor = if (blockedAnchor != null) Color.White else MaterialTheme.colorScheme.onSurface,
                        ),
                        border = if (blockedAnchor == null) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kirim Chat", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }

                    // [ Izin Peserta ] — khusus Pimpinan / Wakil Rapat (Gambar Pertama -> menuju Gambar Kedua)
                    if (me.isLeader) {
                        Button(
                            onClick = { controller.setDesktopSubPage(DesktopLiveSubPage.PARTICIPANT_MANAGEMENT) },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (pendingUnlocks.isNotEmpty()) OsisColors.Warning else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (pendingUnlocks.isNotEmpty()) Color.White else MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(Icons.Rounded.ManageAccounts, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Izin Peserta", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            if (pendingUnlocks.isNotEmpty()) {
                                Spacer(Modifier.width(6.dp))
                                Badge(containerColor = OsisColors.Danger, contentColor = Color.White) {
                                    Text("${pendingUnlocks.size}")
                                }
                            }
                        }
                    }
                }

                // Area bawah Bingkai Kanan: [ Akhiri Rapat ] khusus Pimpinan Rapat (Gambar Pertama)
                Box(
                    modifier = Modifier.weight(0.34f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (me.isLeader && Permissions.canEnd(me)) {
                        Button(
                            onClick = { showEndConfirmDialog = true },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OsisColors.Danger,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Akhiri Rapat", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // ── Dialog Input Nomor Halaman ──
    if (showPageJumpDialog && doc != null) {
        var pageInput by remember { mutableStateOf(currentPageNum.toString()) }
        AlertDialog(
            onDismissRequest = { showPageJumpDialog = false },
            title = { Text("Pindah ke Halaman Laporan") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("Nomor Halaman (1–$totalPages)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pageInput.toIntOrNull()?.coerceIn(1, totalPages) ?: currentPageNum
                        controller.changePage(target)
                        showPageJumpDialog = false
                    },
                ) { Text("Buka Halaman") }
            },
            dismissButton = { TextButton(onClick = { showPageJumpDialog = false }) { Text("Batal") } },
        )
    }

    // ── Dialog Kirim Chat ──
    if (showSendChatDialog && blockedAnchor != null) {
        val anchor = blockedAnchor!!
        AlertDialog(
            onDismissRequest = { showSendChatDialog = false },
            title = { Text("Kirim Bagian Laporan (Hal. ${anchor.page})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = if (me.isLeader) OsisColors.HighlightLeaderBg else OsisColors.HighlightParticipantBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (me.isLeader) OsisColors.HighlightLeader else OsisColors.HighlightParticipant),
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
                        placeholder = { Text("Ketik pertanyaan atau catatan…") },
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
                ) { Text("Kirim") }
            },
            dismissButton = { TextButton(onClick = { showSendChatDialog = false }) { Text("Batal") } },
        )
    }

    // ── Dialog Konfirmasi Akhiri Rapat ──
    if (showEndConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showEndConfirmDialog = false },
            title = { Text("Akhiri Rapat Sekarang?") },
            text = {
                Text("Seluruh perangkat peserta akan dibuka kuncinya dan rekap kehadiran beserta daftar pertanyaan akan disimpan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.endMeeting()
                        showEndConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OsisColors.Danger),
                ) { Text("Akhiri Rapat") }
            },
            dismissButton = { TextButton(onClick = { showEndConfirmDialog = false }) { Text("Batal") } },
        )
    }

    // ── Dialog Tombol "Keluar" ──
    if (showExitDialog) {
        if (me.isLeader) {
            AlertDialog(
                onDismissRequest = { showExitDialog = false },
                title = { Text("Navigasi Pimpinan Rapat") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Rapat tetap berlangsung bagi seluruh peserta saat Anda membuka Panel Pengurus (5 Halaman: Dokumen, Kehadiran, Izin & Kunci, Diskusi, Profil & Akun).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                showExitDialog = false
                                controller.setLeaderInLiveView(false)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Buka Panel Pengurus (5 Halaman)") }

                        if (room.session.status == SessionStatus.LIVE) {
                            OutlinedButton(
                                onClick = { controller.pauseMeeting(5); showExitDialog = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Jeda Istirahat 5 Menit") }
                        } else if (room.session.status == SessionStatus.BREAK) {
                            Button(
                                onClick = { controller.resumeMeeting(); showExitDialog = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Lanjutkan Rapat") }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Tutup") } },
            )
        } else {
            DesktopParticipantExitDialog(
                ui = ui,
                controller = controller,
                onDismiss = { showExitDialog = false },
            )
        }
    }
}

@Composable
private fun DesktopReportViewerPane(
    doc: id.sch.osis.paperless.domain.MeetingDocument?,
    page: id.sch.osis.paperless.domain.DocPage?,
    pageNumber: Int,
    pageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    pageHighlights: List<ChatMessage>,
    focusedAnchor: HighlightAnchor?,
    blockedAnchor: HighlightAnchor?,
    onSentenceTap: (DocBlock, Int) -> Unit,
    onClearBlock: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(focusedAnchor, pageNumber) {
        val anchor = focusedAnchor ?: return@LaunchedEffect
        if (anchor.page != pageNumber) return@LaunchedEffect
        val idx = page?.blocks?.indexOfFirst { it.id == anchor.blockId } ?: -1
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bingkai laporan + kontrol zoom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                doc?.let { "${it.fileName} — Halaman $pageNumber" } ?: "Tampilan Laporan PDF atau Word",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onZoomChange(zoom - 0.1f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Remove, "Perkecil", modifier = Modifier.size(16.dp))
                }
                Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp))
                IconButton(onClick = { onZoomChange(zoom + 0.1f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Add, "Perbesar", modifier = Modifier.size(16.dp))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (doc == null || page == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Description,
                        title = "Belum Ada Laporan",
                        subtitle = "Lampirkan laporan PDF atau Word melalui menu Dokumen sebelum memulai rapat.",
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (pageBitmap != null) {
                        item(key = "desktop_pdf_img_$pageNumber") {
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
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                            block.sentences.forEachIndexed { idx, sentence ->
                                val isBlockedNow = blockedAnchor?.covers(block.id, idx) == true
                                val isFocused = focusedAnchor?.covers(block.id, idx) == true
                                val submitted = pageHighlights.filter { it.anchor?.covers(block.id, idx) == true }

                                val bg = when {
                                    isBlockedNow -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    isFocused -> OsisColors.HighlightLeader.copy(alpha = 0.55f)
                                    submitted.isNotEmpty() -> OsisColors.HighlightParticipant.copy(alpha = 0.45f)
                                    else -> Color.Transparent
                                }
                                val baseSize = when (block.kind) {
                                    BlockKind.TITLE -> 19f
                                    BlockKind.HEADING -> 16f
                                    BlockKind.TABLE_ROW -> 13f
                                    else -> 14.5f
                                }
                                val weight = if (block.kind == BlockKind.TITLE || block.kind == BlockKind.HEADING) FontWeight.Bold else FontWeight.Normal
                                val prefix = if (block.kind == BlockKind.BULLET && idx == 0) "•  " else ""

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .clickable { onSentenceTap(block, idx) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = prefix + sentence,
                                        fontSize = (baseSize * zoom).sp,
                                        lineHeight = (baseSize * 1.52f * zoom).sp,
                                        fontWeight = weight,
                                        color = if (block.kind == BlockKind.TITLE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (blockedAnchor != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Highlight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Kalimat diblok (Hal. ${blockedAnchor.page}): \"${blockedAnchor.quote}\"",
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
    }
}

@Composable
private fun DesktopSubmittedQuestionsPane(
    me: UserProfile,
    questions: List<ChatMessage>,
    raisedHands: List<RaisedHand>,
    isHandRaised: Boolean,
    onToggleRaiseHand: () -> Unit,
    onClearRaisedHand: (String) -> Unit,
    onJumpToPage: (HighlightAnchor) -> Unit,
    onMarkAnswered: (String, Boolean) -> Unit,
    onToggleRevision: (ChatMessage) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Pertanyaan yang Diajukan (${questions.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            if (!me.isLeader) {
                FilterChip(
                    selected = isHandRaised,
                    onClick = onToggleRaiseHand,
                    leadingIcon = { Icon(Icons.Rounded.FrontHand, null, modifier = Modifier.size(14.dp)) },
                    label = { Text(if (isHandRaised) "Tangan Diangkat" else "Angkat Tangan", style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Antrean Angkat Tangan Lisan
        if (raisedHands.isNotEmpty()) {
            Surface(color = OsisColors.WarningSoft.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "✋ Angkat Tangan (${raisedHands.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OsisColors.WarningDark,
                    )
                    raisedHands.forEach { rh ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${rh.userName} (${rh.userOrg}) • Hal. ${rh.page}",
                                style = MaterialTheme.typography.bodySmall,
                                color = OsisColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (me.isLeader) {
                                TextButton(
                                    onClick = { onClearRaisedHand(rh.userId) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                ) { Text("Selesai", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (questions.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyPlaceholder(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    title = "Belum Ada Pertanyaan",
                    subtitle = "Kalimat yang diblok dan dikirim peserta akan muncul secara real-time di panel ini.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(questions, key = { it.id }) { msg ->
                    val anchor = msg.anchor ?: return@items
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (msg.answered) OsisColors.SuccessSoft.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            when {
                                msg.answered -> OsisColors.Success
                                msg.revision -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(msg.senderName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text("${msg.senderOrg} • ${formatTime(msg.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(
                                    onClick = { onJumpToPage(anchor) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = OsisColors.PrimarySoft,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text("Hal. ${anchor.page}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = OsisColors.PrimaryDark)
                                        Icon(Icons.Rounded.OpenInNew, null, tint = OsisColors.PrimaryDark, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }

                            Surface(
                                onClick = { onJumpToPage(anchor) },
                                color = if (msg.senderRole == UserRole.LEADER) OsisColors.HighlightLeaderBg else OsisColors.HighlightParticipantBg,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "\"${anchor.quote}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OsisColors.TextPrimary,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }

                            if (msg.text.isNotBlank()) {
                                Text(msg.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (msg.answered) {
                                    StatusPill("✓ Terjawab", OsisColors.SuccessSoft, OsisColors.SuccessDark)
                                } else {
                                    Spacer(Modifier.width(4.dp))
                                }

                                if (me.isLeader) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { onMarkAnswered(msg.id, !msg.answered) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        ) {
                                            Icon(
                                                if (msg.answered) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (msg.answered) "Batal" else "Terjawab",
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        IconButton(onClick = { onToggleRevision(msg) }, modifier = Modifier.size(26.dp)) {
                                            Icon(
                                                if (msg.revision) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                "Tandai Notulensi",
                                                modifier = Modifier.size(16.dp),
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
}

/**
 * Gambar Kedua — Kotak Kiri: "Peserta yang Mengajukan"
 * Menampilkan pertanyaan yang sudah terjawab dan yang menunggu konfirmasi terjawab oleh Pimpinan Rapat.
 */
@Composable
private fun AnsweredConfirmationPanel(
    questions: List<ChatMessage>,
    onConfirmAnswered: (String, Boolean) -> Unit,
    onJumpToPage: (HighlightAnchor) -> Unit,
) {
    var showAnsweredOnly by remember { mutableStateOf(false) }
    val answeredList = remember(questions) { questions.filter { it.answered } }
    val displayed = if (showAnsweredOnly) answeredList else questions

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Peserta yang Mengajukan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${answeredList.size} dari ${questions.size} pertanyaan dikonfirmasi terjawab",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = !showAnsweredOnly,
                    onClick = { showAnsweredOnly = false },
                    label = { Text("Semua (${questions.size})", style = MaterialTheme.typography.labelSmall) },
                )
                FilterChip(
                    selected = showAnsweredOnly,
                    onClick = { showAnsweredOnly = true },
                    label = { Text("Terjawab (${answeredList.size})", style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (displayed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyPlaceholder(
                    icon = Icons.Rounded.CheckCircle,
                    title = if (showAnsweredOnly) "Belum Ada Pertanyaan Terjawab" else "Belum Ada Pengajuan Pertanyaan",
                    subtitle = "Konfirmasi pertanyaan peserta yang telah selesai dibahas dan terjawab di ruangan rapat.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(displayed, key = { "ans_${it.id}" }) { msg ->
                    val anchor = msg.anchor ?: return@items
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (msg.answered) OsisColors.SuccessSoft.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (msg.answered) OsisColors.Success else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(msg.senderName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${msg.senderOrg} • Halaman ${anchor.page}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (msg.answered) {
                                    StatusPill("✓ Sudah Terjawab", OsisColors.SuccessSoft, OsisColors.SuccessDark)
                                } else {
                                    StatusPill("Menunggu Konfirmasi", OsisColors.WarningSoft, OsisColors.WarningDark)
                                }
                            }

                            Text("\"${anchor.quote}\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            if (msg.text.isNotBlank()) {
                                Text("Pertanyaan: ${msg.text}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onJumpToPage(anchor) }) {
                                    Text("Buka Halaman ${anchor.page}", style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = { onConfirmAnswered(msg.id, !msg.answered) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (msg.answered) MaterialTheme.colorScheme.surfaceVariant else OsisColors.SuccessDark,
                                        contentColor = if (msg.answered) MaterialTheme.colorScheme.onSurface else Color.White,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        if (msg.answered) "Batalkan Konfirmasi" else "Konfirmasi Terjawab",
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

/**
 * Gambar Kedua — Kotak Kanan: "Daftar Hadir Peserta"
 * Menampilkan notifikasi permintaan izin keluar aplikasi di bagian atas + daftar hadir seluruh peserta
 * lengkap dengan Nama, Perwakilan Organisasi, dan Kelas.
 */
@Composable
private fun AttendeeAndExitRequestsPanel(
    room: RoomState,
    pendingUnlocks: List<UnlockRequest>,
    onDecideUnlock: (String, Boolean) -> Unit,
) {
    val presentParticipants = remember(room.participants, room.presence) {
        room.participants.sortedByDescending { u ->
            val st = room.presenceOf(u.id)?.status
            st == PresenceStatus.ONLINE || st == PresenceStatus.ON_LEAVE
        }
    }
    val activeCount = remember(room.participants, room.presence) {
        room.participants.count {
            val st = room.presenceOf(it.id)?.status
            st == PresenceStatus.ONLINE || st == PresenceStatus.ON_LEAVE
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Daftar Hadir Peserta", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "$activeCount hadir dari ${room.participants.size} peserta terdaftar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (pendingUnlocks.isNotEmpty()) {
                StatusPill(
                    text = "${pendingUnlocks.size} Minta Izin Keluar",
                    bgColor = OsisColors.DangerSoft,
                    fgColor = OsisColors.DangerDark,
                    icon = Icons.Rounded.NotificationsActive,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Notifikasi Permintaan Izin Keluar Aplikasi secara Real-Time
            if (pendingUnlocks.isNotEmpty()) {
                items(pendingUnlocks, key = { "req_${it.id}" }) { req ->
                    val u = room.user(req.userId)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OsisColors.WarningSoft.copy(alpha = 0.7f),
                        border = BorderStroke(1.5.dp, OsisColors.Warning),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.NotificationsActive, null, tint = OsisColors.WarningDark, modifier = Modifier.size(18.dp))
                                Text(
                                    "Permintaan Izin Keluar Aplikasi",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OsisColors.WarningDark,
                                )
                            }
                            Text(
                                "${req.userName} • ${req.userOrg}" + (u?.kelas?.takeIf { it.isNotBlank() }?.let { " • Kelas $it" } ?: ""),
                                style = MaterialTheme.typography.titleSmall,
                                color = OsisColors.TextPrimary,
                            )
                            Text("Alasan: \"${req.reason}\"", style = MaterialTheme.typography.bodySmall, color = OsisColors.TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onDecideUnlock(req.id, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OsisColors.SuccessDark),
                                    shape = RoundedCornerShape(10.dp),
                                ) { Text("Izinkan Keluar") }
                                OutlinedButton(
                                    onClick = { onDecideUnlock(req.id, false) },
                                    shape = RoundedCornerShape(10.dp),
                                ) { Text("Tolak", color = OsisColors.DangerDark) }
                            }
                        }
                    }
                }
            }

            if (presentParticipants.isEmpty()) {
                item(key = "empty_attendees") {
                    EmptyPlaceholder(
                        icon = Icons.Rounded.Groups,
                        title = "Belum Ada Peserta Terdaftar",
                        subtitle = "Tambahkan akun anggota rapat melalui halaman Profil & Akun.",
                    )
                }
            } else {
                items(presentParticipants, key = { "att_${it.id}" }) { member ->
                    val presence = room.presenceOf(member.id)
                    val st = presence?.status ?: PresenceStatus.OFFLINE
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AvatarBadge(member.initials, member.category, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OrgBadge(member.category, member.orgLabel)
                                    Text(
                                        "Kelas ${member.kelas.ifBlank { "-" }}" + (presence?.device?.label?.let { " • $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val (bg, fg) = when (st) {
                                PresenceStatus.ONLINE -> OsisColors.SuccessSoft to OsisColors.SuccessDark
                                PresenceStatus.ON_LEAVE -> OsisColors.WarningSoft to OsisColors.WarningDark
                                PresenceStatus.OFFLINE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            StatusPill(st.label, bg, fg)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopParticipantExitDialog(
    ui: AppUiState,
    controller: AppController,
    onDismiss: () -> Unit,
) {
    val room = ui.room ?: return
    val me = ui.user ?: return
    val myLatestReq = room.unlockRequests.filter { it.userId == me.id }.maxByOrNull { it.createdAt }
    val isPending = myLatestReq?.status == UnlockStatus.PENDING
    var reason by remember { mutableStateOf("") }
    val presets = listOf("Izin ke toilet", "Dipanggil guru / pembina", "Keperluan mendesak")

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (ui.isLockedForMe) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                null,
                tint = if (ui.isLockedForMe) OsisColors.Danger else OsisColors.SuccessDark,
            )
        },
        title = { Text(if (!ui.isLockedForMe) "Izin Keluar Disetujui" else "Izin Keluar Aplikasi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    !ui.isLockedForMe -> {
                        Text("Pimpinan Rapat telah menyetujui izin Anda. Anda dapat keluar dari ruang rapat sekarang.")
                    }
                    isPending && myLatestReq != null -> {
                        Text(
                            "Permintaan izin keluar Anda (\"${myLatestReq.reason}\") sedang ditampilkan di dashboard Pimpinan Rapat. Harap tunggu konfirmasi.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    else -> {
                        Text(
                            "Selama rapat berlangsung, Anda memerlukan izin Pimpinan Rapat untuk keluar dari aplikasi:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            presets.forEach { p ->
                                FilterChip(
                                    selected = reason == p,
                                    onClick = { reason = p },
                                    label = { Text(p, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Alasan izin keluar") },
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
                        onClick = { onDismiss(); controller.logout() },
                        colors = ButtonDefaults.buttonColors(containerColor = OsisColors.Danger),
                    ) { Text("Keluar Ruang Rapat") }
                }
                isPending && myLatestReq != null -> {
                    OutlinedButton(onClick = { controller.cancelUnlock(myLatestReq.id) }) { Text("Batalkan") }
                }
                else -> {
                    Button(
                        onClick = { controller.requestUnlock(reason, 5); reason = "" },
                        enabled = reason.isNotBlank(),
                    ) { Text("Kirim Permintaan Izin") }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
