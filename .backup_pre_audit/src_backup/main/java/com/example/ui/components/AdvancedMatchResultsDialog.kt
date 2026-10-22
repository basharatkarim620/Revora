package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.OutlineBorderLight
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusNeutral
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.MatchRewardCalculator
import com.example.util.ParticipantResultState
import com.example.util.TournamentRewardConfig

/**
 * Production-ready Match Results & Per-Player AC Reward Distribution Screen/Modal.
 *
 * Implements:
 * - Individual editable result entry for EVERY registered participant in the selected match.
 * - Automatic, independent calculations of placement and per-kill AC rewards.
 * - Live calculations & tournament liability preview without premature wallet credits.
 * - Prevention of duplicate placements where unique rank is required.
 * - Server-backed atomic distribution and participant-by-participant idempotency safeguards.
 * - Results lock after distribution to prevent duplicate credits.
 */
@Composable
fun AdvancedMatchResultsDialog(
    tournament: TournamentEntity,
    viewModel: ArenaXViewModel,
    onDismiss: () -> Unit
) {
    // 1. Fetch matches and registrations
    val matches by viewModel.allMatches.collectAsState()
    val tournamentMatches = remember(matches, tournament.id) {
        matches.filter { it.tournamentId == tournament.id }.sortedBy { it.matchNumber }
    }
    var selectedMatch by remember { mutableStateOf<TournamentMatchEntity?>(tournamentMatches.firstOrNull()) }

    // Sync registrations on entry
    LaunchedEffect(tournament.id) {
        viewModel.syncRegistrationsForTournament(tournament.id)
    }

    val registrations by viewModel.getRegistrationsForTournament(tournament.id).collectAsState(initial = emptyList())
    val existingResults by viewModel.getTournamentResults(tournament.id).collectAsState(initial = emptyList())

    // 2. Parse authoritative reward configuration from tournament entity
    val rewardConfig = remember(tournament) {
        MatchRewardCalculator.parseConfig(tournament)
    }

    // 3. Check if results are already published & locked
    val isAlreadyDistributed = remember(existingResults) {
        existingResults.any { it.payoutStatus == "DISTRIBUTED" || it.payoutStatus == "PAID" || it.verificationStatus == "VERIFIED" } ||
                tournament.status == "COMPLETED"
    }

    // 4. Participant Result States List
    val participantStates = remember { mutableStateListOf<ParticipantResultState>() }

    // Synchronize participant states with registrations and existing results
    LaunchedEffect(registrations, existingResults) {
        if (participantStates.isEmpty() && registrations.isNotEmpty()) {
            val initialList = registrations.mapIndexed { index, reg ->
                val prevResult = existingResults.firstOrNull { it.id.endsWith(reg.userId) || it.teamOrPlayerName == reg.playerIgn }
                val initialRank = prevResult?.rank ?: (index + 1)
                val initialKills = prevResult?.kills ?: 0
                val breakdown = MatchRewardCalculator.calculate(rewardConfig, initialRank, initialKills)

                ParticipantResultState(
                    userId = reg.userId,
                    registrationId = reg.id,
                    participantName = reg.playerIgn.ifBlank { reg.teamName.ifBlank { "Slot #${reg.slotNumber}" } },
                    teamName = reg.teamName,
                    playerIgn = reg.playerIgn,
                    playerUid = reg.playerUid,
                    slotNumber = reg.slotNumber,
                    rank = initialRank,
                    kills = initialKills,
                    placementRewardAc = breakdown.placementRewardAc,
                    killRewardAc = breakdown.killRewardAc,
                    totalRewardAc = breakdown.totalRewardAc,
                    payoutStatus = prevResult?.payoutStatus ?: "PENDING"
                )
            }
            participantStates.clear()
            participantStates.addAll(initialList)
        }
    }

    // Recompute rewards immediately whenever a participant's rank or kill count changes
    fun recomputeParticipant(index: Int) {
        if (index in participantStates.indices) {
            val item = participantStates[index]
            val breakdown = MatchRewardCalculator.calculate(rewardConfig, item.rank, item.kills)
            item.placementRewardAc = breakdown.placementRewardAc
            item.killRewardAc = breakdown.killRewardAc
            item.totalRewardAc = breakdown.totalRewardAc
        }
    }

    // Validation: duplicate placement ranks
    val duplicateRanks by remember {
        derivedStateOf {
            val ranks = participantStates.map { it.rank }
            ranks.groupingBy { it }.eachCount().filter { it.value > 1 && it.key > 0 }.keys
        }
    }

    // Total calculated reward liability across all entered results
    val totalCalculatedLiabilityAc by remember {
        derivedStateOf {
            participantStates.sumOf { it.totalRewardAc }
        }
    }

    val totalKillsEntered by remember {
        derivedStateOf {
            participantStates.sumOf { it.kills }
        }
    }

    // Operation states
    var isPublishing by remember { mutableStateOf(false) }
    var showConfirmPublishDialog by remember { mutableStateOf(false) }
    var operationResultMessage by remember { mutableStateOf<String?>(null) }
    var operationSuccess by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.97f)
                .fillMaxHeight(0.95f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, OutlineBorder, RoundedCornerShape(16.dp)),
            color = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = FlameYellow, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MATCH RESULTS & REWARDS",
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                                fontSize = 15.sp
                            )
                        }
                        Text(
                            text = "${tournament.name} • ${tournament.mode} • ${tournament.mapName}",
                            fontSize = 11.sp,
                            color = FireOrange,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isPublishing,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Locked Status Warning if already published
                if (isAlreadyDistributed) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = NeonGreen.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "RESULTS PUBLISHED & REWARDS CREDITED (LOCKED). Results cannot be re-edited to prevent duplicate wallet credits.",
                                fontSize = 10.sp,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Match selector if tournament has multiple scheduled matches
                if (tournamentMatches.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Match:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        for (match in tournamentMatches) {
                            val isSelected = selectedMatch?.id == match.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedMatch = match },
                                label = { Text("Match #${match.matchNumber} (${match.mapName})", fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = FireOrange,
                                    selectedLabelColor = VoidBlack,
                                    containerColor = CardElevated,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                // Authoritative Reward Rules Summary Card
                RewardConfigSummaryBanner(rewardConfig = rewardConfig)

                Spacer(modifier = Modifier.height(8.dp))

                // Real-time Liability & Standings Summary Banner
                TotalLiabilityCard(
                    totalLiabilityAc = totalCalculatedLiabilityAc,
                    totalKills = totalKillsEntered,
                    participantCount = participantStates.size,
                    hasDuplicateRanks = duplicateRanks.isNotEmpty()
                )

                if (duplicateRanks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Warning: Duplicate placement position(s) detected: ${duplicateRanks.joinToString(", ") { "#$it" }}. Please verify unique ranks.",
                        color = StatusWarning,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (operationResultMessage != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = if (operationSuccess) NeonGreen.copy(alpha = 0.15f) else StatusError.copy(alpha = 0.15f)),
                        border = BorderStroke(1.dp, if (operationSuccess) NeonGreen else StatusError)
                    ) {
                        Text(
                            text = operationResultMessage!!,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Participant List Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REGISTERED PARTICIPANTS (${participantStates.size})",
                        fontWeight = FontWeight.Black,
                        color = ElectricCyan,
                        fontSize = 11.sp
                    )

                    Text(
                        text = "Scroll to review all slots",
                        fontSize = 10.sp,
                        color = TextTertiary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Scrollable Participant Results List
                if (participantStates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No registered participants found for this tournament.", color = TextSecondary, fontSize = 12.sp)
                            Text("Participants who register for this tournament will appear here.", color = TextTertiary, fontSize = 10.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(participantStates.size) { index ->
                            val item = participantStates[index]
                            ParticipantResultCard(
                                item = item,
                                rewardConfig = rewardConfig,
                                isLocked = isAlreadyDistributed,
                                onRankChange = { newRank ->
                                    item.rank = newRank
                                    recomputeParticipant(index)
                                },
                                onKillsChange = { newKills ->
                                    item.kills = maxOf(0, newKills)
                                    recomputeParticipant(index)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Action Buttons (Responsive Layout with BoxWithConstraints)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isNarrow = maxWidth < 380.dp

                    if (isNarrow) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isAlreadyDistributed) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveMatchResultsDraft(
                                            tournamentId = tournament.id,
                                            matchId = selectedMatch?.id,
                                            results = participantStates.toList()
                                        ) {
                                            operationSuccess = true
                                            operationResultMessage = "Results draft saved locally. No wallets were credited."
                                        }
                                    },
                                    enabled = !isPublishing,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .testTag("btn_save_results_draft"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, OutlineBorder)
                                ) {
                                    Text("SAVE DRAFT", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { showConfirmPublishDialog = true },
                                    enabled = !isPublishing && participantStates.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("btn_publish_and_distribute"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isPublishing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("DISTRIBUTING REWARDS...", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("PUBLISH & DISTRIBUTE ($totalCalculatedLiabilityAc AC)", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                                ) {
                                    Text("CLOSE", color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CardElevated),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("CLOSE", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            if (!isAlreadyDistributed) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveMatchResultsDraft(
                                            tournamentId = tournament.id,
                                            matchId = selectedMatch?.id,
                                            results = participantStates.toList()
                                        ) {
                                            operationSuccess = true
                                            operationResultMessage = "Results draft saved locally. No wallets were credited."
                                        }
                                    },
                                    enabled = !isPublishing,
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(42.dp)
                                        .testTag("btn_save_results_draft"),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, OutlineBorder)
                                ) {
                                    Text("SAVE DRAFT", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { showConfirmPublishDialog = true },
                                    enabled = !isPublishing && participantStates.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1.8f)
                                        .height(42.dp)
                                        .testTag("btn_publish_and_distribute"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isPublishing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("DISTRIBUTING...", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("PUBLISH & DISTRIBUTE ($totalCalculatedLiabilityAc AC)", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation Modal before publishing results and crediting wallets
    if (showConfirmPublishDialog) {
        Dialog(onDismissRequest = { if (!isPublishing) showConfirmPublishDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, FlameYellow, RoundedCornerShape(14.dp)),
                color = SurfaceDark
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = FlameYellow, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("CONFIRM REWARD DISTRIBUTION", fontWeight = FontWeight.Black, color = FlameYellow, fontSize = 13.sp)
                    }

                    Text(
                        text = "You are about to publish the official match results for ${participantStates.size} participant(s).",
                        fontSize = 11.sp,
                        color = TextPrimary
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardElevated),
                        border = BorderStroke(1.dp, OutlineBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Total AC to Distribute: $totalCalculatedLiabilityAc AC (₹${totalCalculatedLiabilityAc / 10})", fontWeight = FontWeight.Bold, color = BooyahGold, fontSize = 12.sp)
                            Text("Total Verified Kills: $totalKillsEntered kills", color = TextSecondary, fontSize = 11.sp)
                            Text("Eligible Participants: ${participantStates.size} players", color = TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Text(
                        text = "Wallet balances will be credited immediately through authoritative server ledger transactions. Once published, results are locked to prevent duplicate credits.",
                        fontSize = 10.sp,
                        color = TextTertiary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmPublishDialog = false },
                            enabled = !isPublishing,
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Text("CANCEL", color = TextSecondary, fontSize = 11.sp)
                        }

                        Button(
                            onClick = {
                                isPublishing = true
                                viewModel.distributeMatchResultsAndRewards(
                                    tournamentId = tournament.id,
                                    matchId = selectedMatch?.id,
                                    results = participantStates.toList()
                                ) { success, msg ->
                                    isPublishing = false
                                    showConfirmPublishDialog = false
                                    operationSuccess = success
                                    operationResultMessage = msg
                                }
                            },
                            enabled = !isPublishing,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(42.dp)
                                .testTag("btn_confirm_distribute_rewards"),
                            colors = ButtonDefaults.buttonColors(containerColor = FlameYellow),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                            } else {
                                Text("CONFIRM & CREDIT", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Top banner displaying configured placement rewards and per-kill rates.
 */
@Composable
private fun RewardConfigSummaryBanner(rewardConfig: TournamentRewardConfig) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardElevated),
        border = BorderStroke(1.dp, OutlineBorder),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = "CONFIGURED TOURNAMENT REWARD RULES",
                fontWeight = FontWeight.Black,
                color = ElectricCyan,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Placement Rewards summary
                Column(modifier = Modifier.weight(1.2f)) {
                    Text(
                        text = if (rewardConfig.enablePlacementRewards) {
                            val sorted = rewardConfig.placementRewards.entries.sortedBy { it.key }
                            sorted.joinToString(" • ") { "${it.key}st: ${it.value} AC" }
                        } else {
                            "Placement Rewards: Disabled"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }

                // Per-kill Reward summary
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(0.8f)) {
                    Text(
                        text = if (rewardConfig.enablePerKillReward) "${rewardConfig.perKillAc} AC / kill (Cap: ${rewardConfig.maxEligibleKillsCap})" else "Per-Kill: Disabled",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rewardConfig.enablePerKillReward) BooyahGold else TextTertiary
                    )
                }
            }
        }
    }
}

/**
 * Total tournament liability summary card.
 */
@Composable
private fun TotalLiabilityCard(
    totalLiabilityAc: Int,
    totalKills: Int,
    participantCount: Int,
    hasDuplicateRanks: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, if (hasDuplicateRanks) StatusWarning.copy(alpha = 0.6f) else OutlineBorderLight),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Total Reward Liability Preview", fontSize = 10.sp, color = TextSecondary)
                Text(
                    text = "$totalLiabilityAc AC (₹${totalLiabilityAc / 10})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = BooyahGold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total Kills", fontSize = 10.sp, color = TextSecondary)
                    Text("$totalKills kills", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Slots", fontSize = 10.sp, color = TextSecondary)
                    Text("$participantCount slots", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ElectricCyan)
                }
            }
        }
    }
}

/**
 * Individual participant result card with placement rank, kill count stepper, and live breakdown preview.
 */
@Composable
private fun ParticipantResultCard(
    item: ParticipantResultState,
    rewardConfig: TournamentRewardConfig,
    isLocked: Boolean,
    onRankChange: (Int) -> Unit,
    onKillsChange: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("participant_result_card_${item.userId}"),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, when {
            item.rank == 1 -> BooyahGold.copy(alpha = 0.8f)
            item.payoutStatus == "DISTRIBUTED" -> NeonGreen.copy(alpha = 0.6f)
            else -> OutlineBorder
        }),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Participant Info & Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (item.rank == 1) BooyahGold else CardElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#${item.rank}",
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            color = if (item.rank == 1) VoidBlack else TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = item.participantName,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Slot #${item.slotNumber} • UID: ${item.playerUid.ifBlank { item.userId.take(8) }} ${if (item.teamName.isNotBlank()) "• [${item.teamName}]" else ""}",
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Payout status chip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(when (item.payoutStatus) {
                            "DISTRIBUTED" -> NeonGreen.copy(alpha = 0.15f)
                            "SKIPPED_ZERO" -> TextTertiary.copy(alpha = 0.2f)
                            "FAILED" -> StatusError.copy(alpha = 0.2f)
                            "DRAFT" -> FlameYellow.copy(alpha = 0.15f)
                            else -> CardElevated
                        })
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.payoutStatus,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (item.payoutStatus) {
                            "DISTRIBUTED" -> NeonGreen
                            "SKIPPED_ZERO" -> TextTertiary
                            "FAILED" -> StatusError
                            "DRAFT" -> FlameYellow
                            else -> TextSecondary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Placement Rank and Kill Stepper Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rank Input
                Column(modifier = Modifier.weight(1f)) {
                    Text("Placement Rank", fontSize = 10.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isLocked) {
                            IconButton(
                                onClick = { if (item.rank > 1) onRankChange(item.rank - 1) },
                                modifier = Modifier.size(28.dp).background(CardElevated, RoundedCornerShape(4.dp))
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Rank", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = if (item.rank == 1) "1st (Booyah!)" else "${item.rank}th",
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            color = if (item.rank == 1) BooyahGold else TextPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        if (!isLocked) {
                            IconButton(
                                onClick = { onRankChange(item.rank + 1) },
                                modifier = Modifier.size(28.dp).background(CardElevated, RoundedCornerShape(4.dp))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase Rank", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Kill Count Stepper
                Column(modifier = Modifier.weight(1f)) {
                    Text("Verified Kills", fontSize = 10.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isLocked) {
                            IconButton(
                                onClick = { if (item.kills > 0) onKillsChange(item.kills - 1) },
                                modifier = Modifier.size(28.dp).background(CardElevated, RoundedCornerShape(4.dp))
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Kills", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = "${item.kills} kills",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = FlameYellow,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        if (!isLocked) {
                            IconButton(
                                onClick = { onKillsChange(item.kills + 1) },
                                modifier = Modifier.size(28.dp).background(CardElevated, RoundedCornerShape(4.dp))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase Kills", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Calculated Reward Breakdown Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(VoidBlack.copy(alpha = 0.5f))
                    .border(1.dp, OutlineBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Placement: ${item.placementRewardAc} AC  •  Kills: ${item.kills} × ${rewardConfig.perKillAc} = ${item.killRewardAc} AC",
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                    }

                    Text(
                        text = "Total: +${item.totalRewardAc} AC",
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        color = if (item.totalRewardAc > 0) NeonGreen else TextTertiary
                    )
                }
            }
        }
    }
}
