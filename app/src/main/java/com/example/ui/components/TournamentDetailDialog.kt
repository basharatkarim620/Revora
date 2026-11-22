package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.MatchRewardCalculator
import java.util.UUID

@Composable
fun TournamentDetailDialog(
    tournament: TournamentEntity,
    isJoined: Boolean,
    assignedSlot: Int? = null,
    viewModel: ArenaXViewModel? = null,
    onDismiss: () -> Unit,
    onJoinClick: () -> Unit,
    onOpenRoomSheet: () -> Unit = {},
    onViewRoomClick: () -> Unit = onOpenRoomSheet
) {
    val appColors = LocalAppColors.current
    val currentUser = viewModel?.currentUser?.collectAsState()?.value
    val matches = if (viewModel != null) {
        viewModel.getMatchesForTournament(tournament.id).collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }
    val results = if (viewModel != null) {
        viewModel.getTournamentResults(tournament.id).collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }
    val isOrganizerOrAdmin = currentUser?.role == "ORGANIZER" || currentUser?.role == "ADMIN"

    var showEditModal by remember { mutableStateOf(false) }
    var showAddMatchModal by remember { mutableStateOf(false) }
    var matchToReschedule by remember { mutableStateOf<TournamentMatchEntity?>(null) }

    val prizePreview = remember(tournament) { MatchRewardCalculator.buildPrizePreview(tournament) }
    val startIST = DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)
    val deadlineIST = DateTimeUtils.formatDateTimeIST(tournament.registrationDeadlineMillis)
    val prizePoolAc = (tournament.prizePool * 10).toInt()
    val entryFeeAc = (tournament.entryFee * 10).toInt()
    val perKillAc = prizePreview.perKillAc

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isCompactHeight = maxHeight < 640.dp
            val maxModalHeight = maxHeight * 0.92f
            val horizontalPad = if (maxWidth < 360.dp) 12.dp else 16.dp
            val verticalPad = if (isCompactHeight) 10.dp else 14.dp

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .heightIn(max = maxModalHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(18.dp))
                    .testTag("tournament_detail_modal"),
                color = appColors.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // 1. TOP HEADER: Title, Mode, Map, Status & Close Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(appColors.surface)
                            .padding(
                                start = horizontalPad,
                                end = 8.dp,
                                top = verticalPad,
                                bottom = 10.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ModeBadge(mode = tournament.mode)
                                StatusChip(status = tournament.status)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(appColors.cardElevated)
                                        .border(0.5.dp, appColors.border, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = tournament.mapName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = tournament.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = if (isCompactHeight) 16.sp else 18.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = "Verified Organizer",
                                    tint = appColors.primaryAction,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Hosted by ${tournament.organizerName}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isOrganizerOrAdmin) {
                                IconButton(
                                    onClick = { showEditModal = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_edit_tournament_header")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Tournament",
                                        tint = appColors.primaryAction,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_close_tournament_detail")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Details",
                                    tint = appColors.textSecondary
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = appColors.border.copy(alpha = 0.8f))

                    // 2. SINGLE NATURAL SCROLLABLE PAGE CONTENT (Includes Action Buttons in Accessible Position)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPad, vertical = verticalPad)
                            .testTag("tournament_detail_scroll_content"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val normalizedBanner = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
                        if (normalizedBanner.isNotBlank()) {
                            RevoraNetworkImage(
                                rawUrlOrPath = normalizedBanner,
                                contentDescription = tournament.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(156.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, appColors.border, RoundedCornerShape(12.dp))
                            )
                        }

                        // Key Metrics Row (Prize Pool, Per Kill, Entry Fee)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMiniBox(
                                icon = Icons.Default.EmojiEvents,
                                label = "PRIZE POOL",
                                value = "$prizePoolAc AC",
                                valueColor = appColors.primaryAction,
                                modifier = Modifier.weight(1f)
                            )
                            StatMiniBox(
                                icon = Icons.Default.MilitaryTech,
                                label = "PER KILL",
                                value = if (tournament.enablePerKillReward) "$perKillAc AC" else "OFF",
                                valueColor = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            StatMiniBox(
                                icon = Icons.Default.Paid,
                                label = "ENTRY FEE",
                                value = if (entryFeeAc == 0) "FREE" else "$entryFeeAc AC",
                                valueColor = if (entryFeeAc == 0) NeonGreen else appColors.primaryAction,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Phase 8: Primary Action Section inside scrollable content (not permanently sticky)
                        TournamentRegistrationActionSection(
                            tournament = tournament,
                            isJoined = isJoined,
                            assignedSlot = assignedSlot,
                            entryFeeAc = entryFeeAc,
                            onJoinClick = onJoinClick,
                            onOpenRoomSheet = onViewRoomClick
                        )

                        // Dynamic Prize Breakdown & IST Schedule Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "PRIZE POOL BREAKDOWN",
                                        color = appColors.textSecondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "Total: ${prizePreview.formattedTotalPrizePool}",
                                        color = BooyahGold,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        modifier = Modifier.testTag("text_total_prize_pool")
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))

                                prizePreview.placementItems.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                            .testTag("prize_item_rank_${item.rank}"),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.label, color = appColors.textSecondary, fontSize = 12.sp)
                                        Text(
                                            text = "${item.formattedInr} (${item.amountAc} AC)",
                                            color = if (item.rank == 1) BooyahGold else appColors.textPrimary,
                                            fontWeight = if (item.rank == 1) FontWeight.Black else FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (prizePreview.enablePerKillReward) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                            .testTag("prize_item_per_kill"),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Per Kill (${prizePreview.rewardScope}):",
                                            color = appColors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "${prizePreview.formattedPerKill} (${prizePreview.perKillAc} AC)",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = appColors.border
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = FlameYellow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Starts: $startIST",
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Reg. Closes: $deadlineIST • Format: ${tournament.format}",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (prizePreview.enablePerKillReward && prizePreview.perKillSummaryText.isNotBlank()) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("card_per_kill_bounty"),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "PER-KILL BOUNTY",
                                        color = appColors.primaryAction,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = prizePreview.perKillSummaryText,
                                        color = appColors.textPrimary,
                                        fontSize = 12.sp
                                    )
                                    if (prizePreview.cleanNotes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = prizePreview.cleanNotes,
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Official Match Schedule Section
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OFFICIAL MATCH SCHEDULE (${matches.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = appColors.primaryAction,
                                    letterSpacing = 0.8.sp
                                )
                            )
                            if (isOrganizerOrAdmin) {
                                OutlinedButton(
                                    onClick = { showAddMatchModal = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, appColors.primaryAction),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ADD MATCH", fontSize = 10.sp, color = appColors.primaryAction, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (matches.isEmpty()) {
                            Text(
                                text = "Single main match scheduled at $startIST",
                                color = appColors.textSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            matches.forEach { m ->
                                val mTimeIST = DateTimeUtils.formatDateTimeIST(m.startTimeMillis)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                                    border = BorderStroke(1.dp, appColors.border),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Match #${m.matchNumber} • ${m.mapName}",
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        when (m.status) {
                                                            "READY", "LIVE" -> StatusSuccess.copy(alpha = 0.16f)
                                                            "RESCHEDULED" -> StatusWarning.copy(alpha = 0.16f)
                                                            else -> appColors.cardElevated
                                                        }
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = m.status,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when (m.status) {
                                                        "READY", "LIVE" -> StatusSuccess
                                                        "RESCHEDULED" -> StatusWarning
                                                        else -> appColors.textSecondary
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Start: $mTimeIST",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )

                                        if (isJoined && m.isRoomPublished && !m.roomId.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(StatusSuccess.copy(alpha = 0.12f))
                                                    .padding(8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "Room ID: ${m.roomId} | Pass: ${m.roomPassword ?: "None"}",
                                                        color = StatusSuccess,
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                                Text(
                                                    text = "COPY ID",
                                                    color = appColors.primaryAction,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(appColors.primaryAction.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                        }

                                        if (isOrganizerOrAdmin) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { matchToReschedule = m },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text("RESCHEDULE", fontSize = 9.sp, color = FlameYellow)
                                                }
                                                OutlinedButton(
                                                    onClick = { viewModel.deleteMatch(m.id) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text("DELETE", fontSize = 9.sp, color = StatusError)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Official Standings & Results (when available)
                        if (results.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = BooyahGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "VERIFIED RESULTS & STANDINGS",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary
                                            )
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    results.sortedBy { it.rank }.forEach { res ->
                                        val prizeAc = (res.prizeWon * 10).toInt()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "#${res.rank}",
                                                    fontWeight = FontWeight.Black,
                                                    color = if (res.rank == 1) BooyahGold else appColors.textPrimary,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.width(28.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = res.teamOrPlayerName,
                                                        fontWeight = FontWeight.Bold,
                                                        color = appColors.textPrimary,
                                                        fontSize = 12.sp
                                                    )
                                                    Text(
                                                        text = "${res.kills} Kills • ${res.totalPoints} Pts",
                                                        color = appColors.textSecondary,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                            if (prizeAc > 0) {
                                                Text(
                                                    text = "+$prizeAc AC",
                                                    fontWeight = FontWeight.Black,
                                                    color = StatusSuccess,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Official Rules & Fair-Play Protocol Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Gavel,
                                        contentDescription = null,
                                        tint = appColors.primaryAction,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "OFFICIAL RULES & FAIR-PLAY",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = tournament.rules,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = appColors.textSecondary,
                                        lineHeight = 17.sp,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sub-Modal: Organizer Edit Tournament Settings & Per-Kill Reward
    if (showEditModal && viewModel != null) {
        EditTournamentModal(
            tournament = tournament,
            isUploadingBanner = viewModel.isUploadingImage.collectAsState().value,
            onUploadBannerImage = { ctx, uri, onDone ->
                viewModel.uploadImageFromUri(ctx, uri, "tournament-banners", onDone)
            },
            onDismiss = { showEditModal = false },
            onSave = { updated, onResult ->
                viewModel.updateTournament(updated, onResult)
            }
        )
    }

    // Sub-Modal: Add Match to Schedule
    if (showAddMatchModal && viewModel != null) {
        AddMatchModal(
            tournament = tournament,
            nextMatchNumber = matches.size + 1,
            onDismiss = { showAddMatchModal = false },
            onAdd = { newMatch ->
                viewModel.addMatch(newMatch)
                showAddMatchModal = false
            }
        )
    }

    // Sub-Modal: Reschedule Match in IST
    matchToReschedule?.let { m ->
        RescheduleMatchModal(
            match = m,
            onDismiss = { matchToReschedule = null },
            onSave = { newStartMillis, newEndMillis ->
                viewModel?.rescheduleMatch(m.id, newStartMillis, newEndMillis)
                matchToReschedule = null
            }
        )
    }
}

/**
 * Phase 8 — Join Tournament & View Credentials Action Section.
 * Scrolls naturally inside the tournament details page (not permanently sticky at the bottom).
 * State rules:
 * 1. Before registration -> Show "Join Tournament" (do NOT display View Credentials).
 * 2. After registration, before room credentials are published -> Show "Waiting for Credentials".
 * 3. After room credentials are published -> Show "View Credentials".
 */
@Composable
fun TournamentRegistrationActionSection(
    tournament: TournamentEntity,
    isJoined: Boolean,
    assignedSlot: Int?,
    entryFeeAc: Int,
    onJoinClick: () -> Unit,
    onOpenRoomSheet: () -> Unit
) {
    val appColors = LocalAppColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tournament_detail_action_card"),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = BorderStroke(
            width = 1.dp,
            color = if (isJoined) StatusSuccess.copy(alpha = 0.5f) else appColors.primaryAction.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isJoined) {
                // BEFORE REGISTRATION: Show Join Tournament ONLY (never show View Credentials before registration)
                val canRegister = (tournament.status == "REGISTRATION_OPEN" || tournament.status == "OPEN") &&
                    tournament.registeredSlots < tournament.maxSlots

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Registration Status",
                        color = appColors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${tournament.registeredSlots}/${tournament.maxSlots} Slots Filled",
                        color = appColors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onJoinClick,
                    enabled = canRegister,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_dialog_join_tournament"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.primaryAction,
                        contentColor = Color.White,
                        disabledContainerColor = appColors.cardElevated,
                        disabledContentColor = appColors.textSecondary
                    )
                ) {
                    val btnLabel = when {
                        tournament.status == "COMPLETED" || tournament.status == "FINISHED" -> "TOURNAMENT COMPLETED"
                        tournament.status == "CANCELLED" -> "TOURNAMENT CANCELLED"
                        tournament.registeredSlots >= tournament.maxSlots || tournament.status == "FULL" -> "SLOTS FULL"
                        tournament.status == "UPCOMING" -> "REGISTRATION OPENS SOON"
                        entryFeeAc == 0 -> "JOIN TOURNAMENT • FREE"
                        else -> "JOIN TOURNAMENT • $entryFeeAc AC"
                    }
                    Text(
                        text = btnLabel,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                // AFTER REGISTRATION: Show Confirmed Slot badge + either Waiting for Credentials OR View Credentials
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Registered • Slot #${assignedSlot ?: 1} Confirmed",
                            color = StatusSuccess,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = if (tournament.roomReleased) "Room Published" else "Room Pending",
                        color = if (tournament.roomReleased) StatusSuccess else StatusWarning,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                if (tournament.roomReleased) {
                    // AFTER CREDENTIALS PUBLISHED: Show View Credentials
                    Button(
                        onClick = onOpenRoomSheet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_dialog_view_room"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.primaryAction,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "VIEW CREDENTIALS",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                } else {
                    // AFTER REGISTRATION, BEFORE CREDENTIALS PUBLISHED: Show Waiting for Credentials
                    OutlinedButton(
                        onClick = onOpenRoomSheet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_dialog_waiting_credentials"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = appColors.cardElevated,
                            contentColor = StatusWarning
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassTop,
                            contentDescription = null,
                            tint = StatusWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WAITING FOR CREDENTIALS",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditTournamentModal(
    tournament: TournamentEntity,
    isUploadingBanner: Boolean,
    onUploadBannerImage: (android.content.Context, android.net.Uri, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TournamentEntity, (Boolean, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    var name by remember { mutableStateOf(tournament.name) }
    var mapName by remember { mutableStateOf(tournament.mapName) }
    var entryFeeAcText by remember { mutableStateOf(((tournament.entryFee * 10).toInt()).toString()) }
    var prizePoolAcText by remember { mutableStateOf(((tournament.prizePool * 10).toInt()).toString()) }
    var maxSlots by remember { mutableStateOf(tournament.maxSlots.toString()) }
    var enableKillReward by remember { mutableStateOf(tournament.enablePerKillReward) }
    var rewardPerKillAcText by remember { mutableStateOf(((tournament.rewardPerKill * 10).toInt()).toString()) }
    var rewardCapKills by remember { mutableStateOf(tournament.rewardCapKills.toString()) }
    var rules by remember { mutableStateOf(tournament.rules) }
    var bannerUrl by remember { mutableStateOf(tournament.bannerUrl) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val bannerPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            errorMessage = null
            onUploadBannerImage(context, uri) { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    bannerUrl = uploadedUrl
                } else {
                    errorMessage = "Image upload to Supabase Storage failed. Please try again."
                }
            }
        }
    }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "EDIT TOURNAMENT & KILL REWARDS",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tournament Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = appColors.primaryAction,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mapName,
                        onValueChange = { mapName = it },
                        label = { Text("Map") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                    OutlinedTextField(
                        value = maxSlots,
                        onValueChange = { maxSlots = it },
                        label = { Text("Max Slots") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entryFeeAcText,
                        onValueChange = { entryFeeAcText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Entry Fee (AC)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                    OutlinedTextField(
                        value = prizePoolAcText,
                        onValueChange = { prizePoolAcText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Prize Pool (AC)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Enable Per-Kill Reward",
                        color = appColors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Switch(
                        checked = enableKillReward,
                        onCheckedChange = { enableKillReward = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = appColors.primaryAction)
                    )
                }

                if (enableKillReward) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rewardPerKillAcText,
                            onValueChange = { rewardPerKillAcText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Reward / Kill (AC)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = appColors.primaryAction,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary
                            )
                        )
                        OutlinedTextField(
                            value = rewardCapKills,
                            onValueChange = { rewardCapKills = it },
                            label = { Text("Max Kill Cap") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = appColors.primaryAction,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary
                            )
                        )
                    }
                }

                // Tournament Thumbnail Image Upload
                Text(
                    text = "TOURNAMENT THUMBNAIL IMAGE",
                    color = appColors.primaryAction,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { bannerPickerLauncher.launch("image/*") },
                        enabled = !isUploadingBanner && !isSaving,
                        border = BorderStroke(1.dp, appColors.primaryAction),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = when {
                                isUploadingBanner -> "UPLOADING..."
                                bannerUrl.isNotBlank() -> "REPLACE THUMBNAIL"
                                else -> "UPLOAD FROM DEVICE"
                            },
                            color = appColors.primaryAction,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    if (bannerUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { bannerUrl = "" },
                            enabled = !isUploadingBanner && !isSaving,
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Text("CLEAR", color = appColors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
                val normalizedEditPreview = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(bannerUrl)
                if (normalizedEditPreview.isNotBlank()) {
                    AsyncImage(
                        model = normalizedEditPreview,
                        contentDescription = "Tournament Thumbnail Preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, appColors.border, RoundedCornerShape(8.dp))
                    )
                }

                OutlinedTextField(
                    value = rules,
                    onValueChange = { rules = it },
                    label = { Text("Rules & Instructions") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = appColors.primaryAction,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    )
                )

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = StatusError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        enabled = !isSaving && !isUploadingBanner,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)
                    ) {
                        Text("CANCEL", color = appColors.textSecondary)
                    }
                    Button(
                        onClick = {
                            if (isUploadingBanner) {
                                errorMessage = "Please wait for the thumbnail image upload to complete."
                                return@Button
                            }
                            if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(bannerUrl)) {
                                errorMessage = "Thumbnail image did not finish uploading to Supabase Storage."
                                return@Button
                            }
                            isSaving = true
                            errorMessage = null
                            val newPoolInr = (prizePoolAcText.toDoubleOrNull() ?: (tournament.prizePool * 10.0)) / 10.0
                            val newFeeInr = (entryFeeAcText.toDoubleOrNull() ?: (tournament.entryFee * 10.0)) / 10.0
                            val newKillInr = (rewardPerKillAcText.toDoubleOrNull() ?: (tournament.rewardPerKill * 10.0)) / 10.0
                            val updatedEntity = tournament.copy(
                                name = name.trim().ifEmpty { tournament.name },
                                mapName = mapName.trim().ifEmpty { tournament.mapName },
                                entryFee = newFeeInr,
                                prizePool = newPoolInr,
                                firstPrize = newPoolInr * 0.6,
                                secondPrize = newPoolInr * 0.25,
                                maxSlots = maxSlots.toIntOrNull() ?: tournament.maxSlots,
                                enablePerKillReward = enableKillReward,
                                rewardPerKill = newKillInr,
                                perKillPrize = if (enableKillReward) newKillInr else 0.0,
                                rewardCapKills = rewardCapKills.toIntOrNull() ?: tournament.rewardCapKills,
                                rules = rules.trim().ifEmpty { tournament.rules },
                                bannerUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(bannerUrl)
                            )
                            onSave(updatedEntity) { success, msg ->
                                isSaving = false
                                if (success) {
                                    onDismiss()
                                } else {
                                    errorMessage = msg
                                }
                            }
                        },
                        enabled = !isSaving && !isUploadingBanner,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                    ) {
                        Text(
                            text = if (isSaving) "SAVING..." else "SAVE",
                            color = Color.White,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMatchModal(
    tournament: TournamentEntity,
    nextMatchNumber: Int,
    onDismiss: () -> Unit,
    onAdd: (TournamentMatchEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    var mapName by remember { mutableStateOf(tournament.mapName) }
    var dateText by remember { mutableStateOf(DateTimeUtils.formatDateIST(System.currentTimeMillis() + 86_400_000L)) }
    var timeText by remember { mutableStateOf("07:00 PM") }
    var notes by remember { mutableStateOf("Lobby opens 15 mins prior") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ADD MATCH #$nextMatchNumber (IST)",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = mapName,
                    onValueChange = { mapName = it },
                    label = { Text("Arena Map Name (Prime Arena / Citadel / Outpost)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = appColors.primaryAction,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Date (dd MMM yyyy)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Time IST (hh:mm a)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Match Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = appColors.primaryAction,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)
                    ) {
                        Text("CANCEL", color = appColors.textSecondary)
                    }
                    Button(
                        onClick = {
                            val startMillis = DateTimeUtils.parseDateAndTimeToMillis(dateText, timeText)
                                ?: (System.currentTimeMillis() + 3600000L)
                            onAdd(
                                TournamentMatchEntity(
                                    id = UUID.randomUUID().toString(),
                                    tournamentId = tournament.id,
                                    matchNumber = nextMatchNumber,
                                    roundNumber = 1,
                                    name = "Match #$nextMatchNumber — $mapName",
                                    mapName = mapName.ifBlank { "Prime Arena" },
                                    matchDateMillis = startMillis,
                                    startTimeMillis = startMillis,
                                    expectedEndTimeMillis = startMillis + 1800000L,
                                    checkInDeadlineMillis = startMillis - 900000L,
                                    status = "SCHEDULED",
                                    notes = notes
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                    ) {
                        Text("ADD MATCH", color = Color.White, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun RescheduleMatchModal(
    match: TournamentMatchEntity,
    onDismiss: () -> Unit,
    onSave: (Long, Long?) -> Unit
) {
    val appColors = LocalAppColors.current
    var dateText by remember { mutableStateOf(DateTimeUtils.formatDateIST(match.startTimeMillis)) }
    var timeText by remember { mutableStateOf("08:00 PM") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "RESCHEDULE MATCH #${match.matchNumber} (IST)",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Current: ${DateTimeUtils.formatDateTimeIST(match.startTimeMillis)}",
                    color = appColors.textSecondary,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("New Date (dd MMM yyyy)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("New Time IST (hh:mm a)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)
                    ) {
                        Text("CANCEL", color = appColors.textSecondary)
                    }
                    Button(
                        onClick = {
                            val newStart = DateTimeUtils.parseDateAndTimeToMillis(dateText, timeText)
                                ?: (match.startTimeMillis + 1800000L)
                            onSave(newStart, newStart + 1800000L)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                    ) {
                        Text("SAVE IST TIME", color = Color.White, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}
