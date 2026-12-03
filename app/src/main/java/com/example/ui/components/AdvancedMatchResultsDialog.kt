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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.util.EsportsScoringEngine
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
    val allTeams by viewModel.allTeams.collectAsState()
    val allTeamMembers by viewModel.allTeamMembers.collectAsState()

    val isMultiMatchChamp = remember(tournament, tournamentMatches.size) {
        EsportsScoringEngine.isMultiMatchChampionship(tournament, tournamentMatches.size)
    }
    val nonCancelledMatches = remember(tournamentMatches) {
        tournamentMatches.filter { !it.status.equals("CANCELLED", ignoreCase = true) }
    }

    // 2. Parse authoritative reward configuration from tournament entity
    val rewardConfig = remember(tournament) {
        MatchRewardCalculator.parseConfig(tournament)
    }

    // 3. Check if results are already published & locked for the currently selected match
    val activeMatchResults = remember(existingResults, selectedMatch?.id, nonCancelledMatches.size) {
        val currentMatchId = selectedMatch?.id
        if (currentMatchId != null) {
            existingResults.filter {
                it.matchId == currentMatchId ||
                    (nonCancelledMatches.size <= 1 && it.matchId.isNullOrBlank())
            }
        } else {
            existingResults
        }
    }

    val isAlreadyDistributed = remember(activeMatchResults, tournament.status, isMultiMatchChamp, selectedMatch?.status) {
        activeMatchResults.any {
            it.payoutStatus == "DISTRIBUTED" ||
                it.payoutStatus == "PAID" ||
                it.payoutStatus == "CHAMPIONSHIP_PENDING_FINAL" ||
                it.verificationStatus == "VERIFIED"
        } || (selectedMatch?.status?.equals("FINISHED", ignoreCase = true) == true) ||
            (!isMultiMatchChamp && tournament.status.equals("COMPLETED", ignoreCase = true))
    }

    val allMatchesVerified = remember(nonCancelledMatches, existingResults) {
        if (nonCancelledMatches.isEmpty()) {
            false
        } else {
            nonCancelledMatches.all { m ->
                m.status.equals("FINISHED", ignoreCase = true) ||
                    m.status.equals("COMPLETED", ignoreCase = true) ||
                    existingResults.any { r ->
                        r.matchId == m.id &&
                            (r.verificationStatus == "VERIFIED" ||
                                r.payoutStatus == "DISTRIBUTED" ||
                                r.payoutStatus == "PAID" ||
                                r.payoutStatus == "CHAMPIONSHIP_PENDING_FINAL")
                    }
            }
        }
    }

    // 4. Participant Result States List (Immutable items so replacements trigger immediate Compose recomposition)
    val participantStates = remember { mutableStateListOf<ParticipantResultState>() }
    var hasUserEditedResults by remember { mutableStateOf(false) }
    var loadedMatchKey by remember { mutableStateOf<String?>(null) }

    // Synchronize participant states with registrations, selected match, and existing results (including saved drafts)
    LaunchedEffect(registrations, activeMatchResults, selectedMatch?.id, allTeams, allTeamMembers) {
        val currentMatchKey = selectedMatch?.id ?: "single"
        val matchChanged = loadedMatchKey != currentMatchKey
        if (matchChanged) {
            hasUserEditedResults = false
            loadedMatchKey = currentMatchKey
        }
        if (registrations.isNotEmpty()) {
            if (participantStates.isEmpty() || !hasUserEditedResults || matchChanged) {
                val initialList = registrations.mapIndexed { index, reg ->
                    val identity = EsportsScoringEngine.resolveCompetitorIdentity(
                        registration = reg,
                        mode = tournament.mode,
                        format = tournament.format,
                        teams = allTeams,
                        teamMembers = allTeamMembers
                    )
                    val expectedRowId = EsportsScoringEngine.buildResultRowId(
                        tournamentId = tournament.id,
                        matchId = selectedMatch?.id,
                        participantKey = identity.participantKey
                    )
                    val legacyRowId = "res_${tournament.id}_${reg.userId}"
                    val prevResult = activeMatchResults.firstOrNull {
                        it.id == expectedRowId ||
                            (identity.teamId.isNotBlank() && it.teamId == identity.teamId) ||
                            it.participantUserId == reg.userId ||
                            it.id == legacyRowId ||
                            it.teamOrPlayerName.equals(identity.displayTitle, ignoreCase = true) ||
                            it.teamOrPlayerName.equals(reg.playerIgn, ignoreCase = true)
                    }
                    val initialRank = (prevResult?.rank ?: (index + 1)).coerceAtLeast(1)
                    val initialKills = (prevResult?.kills ?: 0).coerceAtLeast(0)
                    val breakdown = MatchRewardCalculator.calculate(rewardConfig, initialRank, initialKills)

                    ParticipantResultState(
                        userId = reg.userId,
                        registrationId = reg.id,
                        participantName = identity.displayTitle,
                        teamName = if (identity.rewardScope == "TEAM") identity.displayTitle else reg.teamName,
                        teamId = identity.teamId,
                        memberIgns = identity.memberIgns,
                        rewardScope = identity.rewardScope,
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
            } else {
                // Preserve user's active edits while syncing payoutStatus (e.g. after Save Draft or Distribute)
                for (i in participantStates.indices) {
                    val current = participantStates[i]
                    val matchResult = activeMatchResults.firstOrNull {
                        (current.teamId.isNotBlank() && it.teamId == current.teamId) ||
                            it.participantUserId == current.userId ||
                            it.id == "res_${tournament.id}_${current.userId}" ||
                            it.teamOrPlayerName.equals(current.participantName, ignoreCase = true)
                    }
                    if (matchResult != null && matchResult.payoutStatus != current.payoutStatus) {
                        participantStates[i] = current.copy(payoutStatus = matchResult.payoutStatus)
                    }
                }
            }
        }
    }

    // Replace participant row with recalculated rewards so SnapshotStateList immediately recomposes UI
    fun updateParticipantRow(index: Int, newRank: Int, newKills: Int) {
        if (index in participantStates.indices) {
            hasUserEditedResults = true
            val current = participantStates[index]
            participantStates[index] = current.withRecalculatedRewards(
                config = rewardConfig,
                newRank = newRank,
                newKills = newKills
            )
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
    var isEditMode by remember { mutableStateOf(false) }
    var showConfirmEditDialog by remember { mutableStateOf(false) }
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

                // Status Warning if already published
                if (isAlreadyDistributed) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isEditMode) FlameYellow.copy(alpha = 0.15f) else NeonGreen.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, if (isEditMode) FlameYellow else NeonGreen.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isEditMode) Icons.Default.Warning else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isEditMode) FlameYellow else NeonGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isEditMode)
                                    "EDIT MODE ACTIVE: You can modify placements, winner, and kill tallies. Differences in reward AC will be reconciled automatically via the wallet ledger upon confirmation."
                                else
                                    "RESULTS PUBLISHED & REWARDS CREDITED. To correct scores, winner, or per-kill bounties, tap 'EDIT RESULTS' below to reconcile delta rewards.",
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
                                onClick = {
                                    if (!isPublishing) {
                                        selectedMatch = match
                                        isEditMode = false
                                        operationResultMessage = null
                                    }
                                },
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

                if (isMultiMatchChamp) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = ElectricCyan.copy(alpha = 0.1f)),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "MULTI-MATCH CHAMPIONSHIP (${nonCancelledMatches.size} MATCHES) • MATCH #${selectedMatch?.matchNumber ?: 1}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = ElectricCyan
                            )
                            Text(
                                text = "Per-match verification records standings only. Final 1st/2nd/3rd championship prizes credit once after all matches are verified and finalized.",
                                fontSize = 10.sp,
                                color = TextPrimary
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
                        items(
                            count = participantStates.size,
                            key = { idx -> "${selectedMatch?.id ?: "single"}_${participantStates[idx].userId}" }
                        ) { index ->
                            val item = participantStates[index]
                            ParticipantResultCard(
                                item = item,
                                rewardConfig = rewardConfig,
                                isLocked = isAlreadyDistributed && !isEditMode,
                                onRankChange = { newRank ->
                                    updateParticipantRow(index, newRank, item.kills)
                                },
                                onKillsChange = { newKills ->
                                    updateParticipantRow(index, item.rank, newKills)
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
                                        Text(
                                            if (isMultiMatchChamp) "VERIFYING MATCH..." else "DISTRIBUTING REWARDS...",
                                            fontWeight = FontWeight.Black,
                                            color = VoidBlack,
                                            fontSize = 11.sp
                                        )
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (isMultiMatchChamp) "VERIFY MATCH #${selectedMatch?.matchNumber ?: 1} RESULTS"
                                            else "PUBLISH & DISTRIBUTE ($totalCalculatedLiabilityAc AC)",
                                            fontWeight = FontWeight.Black,
                                            color = VoidBlack,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            } else if (!isEditMode) {
                                Button(
                                    onClick = { isEditMode = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("btn_edit_tournament_results"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("EDIT RESULTS", color = VoidBlack, fontWeight = FontWeight.Black)
                                }

                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                                ) {
                                    Text("CLOSE", color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = { showConfirmEditDialog = true },
                                    enabled = !isPublishing && participantStates.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("btn_save_edit_results"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("RECONCILE & UPDATE REWARDS", color = VoidBlack, fontWeight = FontWeight.Black)
                                }

                                OutlinedButton(
                                    onClick = { isEditMode = false },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    border = BorderStroke(1.dp, OutlineBorder)
                                ) {
                                    Text("CANCEL EDIT", color = TextSecondary, fontWeight = FontWeight.Bold)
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
                                        Text(if (isMultiMatchChamp) "VERIFYING..." else "DISTRIBUTING...", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (isMultiMatchChamp) "VERIFY MATCH #${selectedMatch?.matchNumber ?: 1}"
                                            else "PUBLISH & DISTRIBUTE ($totalCalculatedLiabilityAc AC)",
                                            fontWeight = FontWeight.Black,
                                            color = VoidBlack,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            } else if (!isEditMode) {
                                Button(
                                    onClick = { isEditMode = true },
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .height(42.dp)
                                        .testTag("btn_edit_tournament_results"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("EDIT RESULTS", color = VoidBlack, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { isEditMode = false },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    border = BorderStroke(1.dp, OutlineBorder)
                                ) {
                                    Text("CANCEL EDIT", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = { showConfirmEditDialog = true },
                                    enabled = !isPublishing && participantStates.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(42.dp)
                                        .testTag("btn_save_edit_results"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("RECONCILE REWARDS", color = VoidBlack, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                if (isMultiMatchChamp && allMatchesVerified && !tournament.status.equals("COMPLETED", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            isPublishing = true
                            viewModel.finalizeChampionshipRewards(tournament.id) { success, msg ->
                                isPublishing = false
                                operationSuccess = success
                                operationResultMessage = msg
                            }
                        },
                        enabled = !isPublishing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("btn_finalize_championship_rewards"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isPublishing) "FINALIZING CHAMPIONSHIP..." else "FINALIZE CHAMPIONSHIP & CREDIT REWARDS",
                            fontWeight = FontWeight.Black,
                            color = VoidBlack,
                            fontSize = 11.sp
                        )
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
                            Text("Total AC to Distribute: $totalCalculatedLiabilityAc AC (₹$totalCalculatedLiabilityAc)", fontWeight = FontWeight.Bold, color = BooyahGold, fontSize = 12.sp)
                            Text("Total Verified Kills: $totalKillsEntered kills", color = TextSecondary, fontSize = 11.sp)
                            Text("Eligible Participants: ${participantStates.size} players", color = TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Text(
                        text = if (isMultiMatchChamp) {
                            "Overall standings update immediately. Championship placement prizes will credit once after all ${nonCancelledMatches.size} matches are verified and finalized."
                        } else {
                            "Wallet balances will be credited immediately through authoritative server ledger transactions. Once published, results are locked to prevent duplicate credits."
                        },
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

    // Confirmation Modal before reconciling edited results and adjusting wallets
    if (showConfirmEditDialog) {
        Dialog(onDismissRequest = { if (!isPublishing) showConfirmEditDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, FireOrange, RoundedCornerShape(14.dp)),
                color = SurfaceDark
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = FireOrange, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("CONFIRM RESULT EDIT & RECONCILIATION", fontWeight = FontWeight.Black, color = FireOrange, fontSize = 13.sp)
                    }

                    Text(
                        text = "You are about to save corrected match results for ${participantStates.size} participant(s).",
                        fontSize = 11.sp,
                        color = TextPrimary
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardElevated),
                        border = BorderStroke(1.dp, OutlineBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Recalculated Liability: $totalCalculatedLiabilityAc AC (₹$totalCalculatedLiabilityAc)", fontWeight = FontWeight.Bold, color = BooyahGold, fontSize = 12.sp)
                            Text("Total Verified Kills: $totalKillsEntered kills", color = TextSecondary, fontSize = 11.sp)
                            Text("Reconciliation Policy: Any delta (positive or negative) from previous payouts will be automatically credited or adjusted via the wallet ledger.", color = TextSecondary, fontSize = 10.sp)
                        }
                    }

                    Text(
                        text = "Ledger transactions will record 'RESULT_EDIT_DELTA' adjustments with full audit history.",
                        fontSize = 10.sp,
                        color = TextTertiary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmEditDialog = false },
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
                                viewModel.editTournamentResults(
                                    tournamentId = tournament.id,
                                    matchId = selectedMatch?.id,
                                    results = participantStates.toList()
                                ) { success, msg ->
                                    isPublishing = false
                                    showConfirmEditDialog = false
                                    isEditMode = false
                                    operationSuccess = success
                                    operationResultMessage = msg
                                }
                            },
                            enabled = !isPublishing,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(42.dp)
                                .testTag("btn_confirm_edit_results"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                            } else {
                                Text("CONFIRM & RECONCILE", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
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
                    text = "$totalLiabilityAc AC (₹$totalLiabilityAc)",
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
    // Cursor-safe local text buffers synced with external stepper changes
    var rankText by remember(item.userId) { mutableStateOf(item.rank.toString()) }
    LaunchedEffect(item.rank) {
        if (rankText.isNotEmpty() && rankText.toIntOrNull() != item.rank) {
            rankText = item.rank.toString()
        }
    }

    var killsText by remember(item.userId) { mutableStateOf(item.kills.toString()) }
    LaunchedEffect(item.kills) {
        val currentParsed = if (killsText.isEmpty()) 0 else killsText.toIntOrNull()
        if (currentParsed != item.kills) {
            killsText = item.kills.toString()
        }
    }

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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.participantName,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                fontSize = 12.sp
                            )
                            if (item.rank == 1) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "VICTORY!",
                                    fontWeight = FontWeight.Black,
                                    color = BooyahGold,
                                    fontSize = 9.sp
                                )
                            }
                        }
                        if (item.memberIgns.isNotEmpty()) {
                            Text(
                                text = item.memberIgns.joinToString(" • "),
                                fontSize = 10.sp,
                                color = ElectricCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Slot #${item.slotNumber} • ${if (item.rewardScope == "TEAM") "Team Ledger" else "UID: ${item.playerUid.ifBlank { item.userId.take(8) }}"}",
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

            // Placement Rank and Verified Kills Stepper + Direct Numeric Keyboard Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Placement Rank Input + Stepper
                Column(modifier = Modifier.weight(1f)) {
                    Text("Placement Rank (#)", fontSize = 10.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!isLocked) {
                            IconButton(
                                onClick = {
                                    val nextRank = maxOf(1, item.rank - 1)
                                    rankText = nextRank.toString()
                                    onRankChange(nextRank)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(CardElevated, RoundedCornerShape(6.dp))
                                    .testTag("btn_decrease_rank_${item.userId}")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Rank", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(VoidBlack.copy(alpha = 0.6f))
                                .border(
                                    1.dp,
                                    if (item.rank == 1) BooyahGold else OutlineBorder,
                                    RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = rankText,
                                onValueChange = { raw ->
                                    if (!isLocked) {
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        if (digits.isEmpty()) {
                                            rankText = ""
                                        } else {
                                            val parsed = digits.toIntOrNull()
                                            if (parsed != null && parsed >= 1) {
                                                rankText = parsed.toString()
                                                onRankChange(parsed)
                                            }
                                        }
                                    }
                                },
                                enabled = !isLocked,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                cursorBrush = SolidColor(BooyahGold),
                                textStyle = TextStyle(
                                    color = if (item.rank == 1) BooyahGold else TextPrimary,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                                    .testTag("input_rank_${item.userId}")
                            )
                        }

                        if (!isLocked) {
                            IconButton(
                                onClick = {
                                    val nextRank = item.rank + 1
                                    rankText = nextRank.toString()
                                    onRankChange(nextRank)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(CardElevated, RoundedCornerShape(6.dp))
                                    .testTag("btn_increase_rank_${item.userId}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase Rank", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Verified Kills Input + Stepper
                Column(modifier = Modifier.weight(1f)) {
                    Text("Verified Kills", fontSize = 10.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!isLocked) {
                            IconButton(
                                onClick = {
                                    val nextKills = maxOf(0, item.kills - 1)
                                    killsText = nextKills.toString()
                                    onKillsChange(nextKills)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(CardElevated, RoundedCornerShape(6.dp))
                                    .testTag("btn_decrease_kills_${item.userId}")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Kills", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(VoidBlack.copy(alpha = 0.6f))
                                .border(1.dp, FlameYellow.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = killsText,
                                onValueChange = { raw ->
                                    if (!isLocked) {
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        if (digits.isEmpty()) {
                                            killsText = ""
                                            onKillsChange(0)
                                        } else {
                                            val parsed = digits.toIntOrNull()
                                            if (parsed != null && parsed >= 0) {
                                                killsText = parsed.toString()
                                                onKillsChange(parsed)
                                            }
                                        }
                                    }
                                },
                                enabled = !isLocked,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                cursorBrush = SolidColor(FlameYellow),
                                textStyle = TextStyle(
                                    color = FlameYellow,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                                    .testTag("input_kills_${item.userId}")
                            )
                        }

                        if (!isLocked) {
                            IconButton(
                                onClick = {
                                    val nextKills = item.kills + 1
                                    killsText = nextKills.toString()
                                    onKillsChange(nextKills)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(CardElevated, RoundedCornerShape(6.dp))
                                    .testTag("btn_increase_kills_${item.userId}")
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
                        color = if (item.totalRewardAc > 0) NeonGreen else TextTertiary,
                        modifier = Modifier.testTag("txt_participant_total_reward_${item.userId}")
                    )
                }
            }
        }
    }
}
