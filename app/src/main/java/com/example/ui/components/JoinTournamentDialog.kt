package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.TournamentEntity
import com.example.data.local.UserEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.VoidBlack
import com.example.util.RosterCodec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun JoinTournamentDialog(
    tournament: TournamentEntity,
    user: UserEntity,
    onDismiss: () -> Unit,
    onAddCoinsClick: () -> Unit = {},
    availableSquads: List<com.example.data.local.TeamEntity> = emptyList(),
    allTeams: List<com.example.data.local.TeamEntity> = availableSquads,
    allTeamMembers: List<com.example.data.local.TeamMemberEntity> = emptyList(),
    onCreateSquadInline: ((name: String, tag: String) -> Unit)? = null,
    onConfirmJoin: (
        playerIgn: String,
        playerUid: String,
        teamName: String,
        teammates: String,
        paymentMethod: String
    ) -> Unit
) {
    val appColors = LocalAppColors.current
    val entryFeeAc = (tournament.entryFee * 10).toInt()
    val userAvailableAc = (user.walletBalance * 10).toInt()
    val isBalanceSufficient = userAvailableAc >= entryFeeAc

    var step by remember { mutableIntStateOf(1) } // 1: Participant details, 2: Payment/Review, 3: Processing

    // Solo / Captain Details
    var p1Ign by remember { mutableStateOf(user.freeFireIgn) }
    var p1Uid by remember { mutableStateOf(user.freeFireUid) }

    // Filter squads where the current user is the leader or a verified member
    val userOwnedOrMemberSquads = remember(availableSquads, allTeams, allTeamMembers, user.id, user.freeFireIgn) {
        val memberTeamIds = allTeamMembers
            .filter {
                (user.id.isNotBlank() && it.userId.equals(user.id, ignoreCase = true)) ||
                    (user.freeFireIgn.isNotBlank() && it.ign.equals(user.freeFireIgn, ignoreCase = true))
            }
            .map { it.teamId }
            .toSet()
        (availableSquads + allTeams)
            .distinctBy { it.id }
            .filter { team ->
                (user.id.isNotBlank() && team.leaderUserId.equals(user.id, ignoreCase = true)) ||
                    team.id in memberTeamIds
            }
    }

    var selectedSquadId by remember(userOwnedOrMemberSquads) {
        mutableStateOf(userOwnedOrMemberSquads.firstOrNull()?.id.orEmpty())
    }
    var showInlineSquadCreator by remember { mutableStateOf(false) }
    var newSquadNameInput by remember { mutableStateOf("") }
    var newSquadTagInput by remember { mutableStateOf("") }
    var leaderConfirmedLineup by remember { mutableStateOf(true) }
    var playersConfirmedParticipation by remember { mutableStateOf(true) }

    // Duo / Squad Team Name
    val defaultTeamName = userOwnedOrMemberSquads.firstOrNull()?.name
        ?: user.teamName.takeIf { !it.equals("Team Phoenix", ignoreCase = true) }.orEmpty()
    var teamName by remember { mutableStateOf(if (tournament.mode == "SOLO") user.freeFireIgn else defaultTeamName) }

    // Duo Player 2
    var p2Ign by remember { mutableStateOf("") }
    var p2Uid by remember { mutableStateOf("") }

    // Squad Players 3 & 4
    var p3Ign by remember { mutableStateOf("") }
    var p3Uid by remember { mutableStateOf("") }
    var p4Ign by remember { mutableStateOf("") }
    var p4Uid by remember { mutableStateOf("") }

    // Prefill lineup from selected squad roster while keeping tournament lineup independent
    androidx.compose.runtime.LaunchedEffect(selectedSquadId, allTeamMembers) {
        if (selectedSquadId.isNotBlank()) {
            val sq = userOwnedOrMemberSquads.firstOrNull { it.id == selectedSquadId }
            if (sq != null) {
                teamName = sq.name
                val roster = allTeamMembers.filter { it.teamId == sq.id }
                    .filterNot {
                        (user.id.isNotBlank() && it.userId.equals(user.id, ignoreCase = true)) ||
                            (user.freeFireIgn.isNotBlank() && it.ign.equals(user.freeFireIgn, ignoreCase = true))
                    }
                roster.getOrNull(0)?.let { m ->
                    p2Ign = m.ign
                    if (m.uid.all { it.isDigit() } && m.uid.length in 6..14) p2Uid = m.uid
                }
                roster.getOrNull(1)?.let { m ->
                    p3Ign = m.ign
                    if (m.uid.all { it.isDigit() } && m.uid.length in 6..14) p3Uid = m.uid
                }
                roster.getOrNull(2)?.let { m ->
                    p4Ign = m.ign
                    if (m.uid.all { it.isDigit() } && m.uid.length in 6..14) p4Uid = m.uid
                }
            }
        }
    }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val canonicalMode = com.example.util.TournamentUtils.normalizeDatabaseGameMode(tournament.mode)

    fun validateUid(uid: String): Boolean {
        val trimmed = uid.trim()
        return trimmed.length in 6..14 && trimmed.all { it.isDigit() }
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(320.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(18.dp)),
                color = appColors.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    // Pinned Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (step == 1) "TOURNAMENT REGISTRATION" else "ENTRY CHECKOUT",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary
                                )
                            )
                            Text(
                                text = "${tournament.name} (${tournament.mode} • ${tournament.mapName})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = FireOrange,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }

                        if (!isProcessing) {
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag("btn_close_join_dialog")) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Scrollable Middle Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {

                if (isProcessing) {
                    // Processing state
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = FireOrange, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Securing Tournament Slot...",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (tournament.entryFee > 0.0) "Verifying Revora Coins payment & assigning slot..." else "Validating tournament roster credentials...",
                            style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else if (step == 1) {
                    // STEP 1: Participant Forms for SOLO, DUO, and SQUAD (Section 6)
                    Text(
                        text = when (canonicalMode) {
                            "SOLO" -> "SOLO PARTICIPANT CREDENTIALS"
                            "DUO" -> "DUO ROSTER (CAPTAIN + TEAMMATE)"
                            else -> "SQUAD ROSTER (4 PARTICIPANTS)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = ElectricCyan,
                            letterSpacing = 0.5.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // ISSUE 1 — Select an Existing Squad, Display Squad Roster, or Create Squad During Registration
                    if (canonicalMode != "SOLO") {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_join_squad_selector"),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SELECT VERIFIED SQUAD OR CREATE NEW",
                                        fontWeight = FontWeight.Black,
                                        color = ElectricCyan,
                                        fontSize = 11.sp
                                    )
                                    androidx.compose.material3.TextButton(
                                        onClick = { showInlineSquadCreator = !showInlineSquadCreator }
                                    ) {
                                        Text(
                                            text = if (showInlineSquadCreator) "Hide Creator" else "+ Create Squad",
                                            color = FireOrange,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (userOwnedOrMemberSquads.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        userOwnedOrMemberSquads.take(4).forEach { sq ->
                                            val isSelected = selectedSquadId == sq.id
                                            androidx.compose.material3.FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedSquadId = sq.id
                                                    teamName = sq.name
                                                    errorMessage = ""
                                                },
                                                label = {
                                                    Text("${sq.name} [${sq.tag}]", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            )
                                        }
                                    }
                                    val activeSquad = userOwnedOrMemberSquads.firstOrNull { it.id == selectedSquadId }
                                    if (activeSquad != null) {
                                        val squadRosterMembers = allTeamMembers.filter { it.teamId == activeSquad.id }
                                        Text(
                                            text = "Active Squad Roster (${squadRosterMembers.size.coerceAtLeast(1)}/4): " +
                                                (if (squadRosterMembers.isEmpty()) user.freeFireIgn else squadRosterMembers.joinToString(", ") { "${it.ign} (${it.role})" }),
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                if (showInlineSquadCreator) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = newSquadNameInput,
                                            onValueChange = { newSquadNameInput = it },
                                            label = { Text("New Squad Name") },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = newSquadTagInput,
                                            onValueChange = { newSquadTagInput = it.take(5).uppercase() },
                                            label = { Text("Tag") },
                                            modifier = Modifier.width(90.dp),
                                            singleLine = true
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val cleanName = newSquadNameInput.trim()
                                            val cleanTag = newSquadTagInput.trim().ifBlank { "RV" }
                                            if (cleanName.length >= 3) {
                                                teamName = cleanName
                                                onCreateSquadInline?.invoke(cleanName, cleanTag)
                                                showInlineSquadCreator = false
                                                newSquadNameInput = ""
                                                newSquadTagInput = ""
                                            } else {
                                                errorMessage = "Squad name must be at least 3 characters."
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Create & Use Squad for Tournament", color = VoidBlack, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = teamName,
                            onValueChange = { teamName = it; errorMessage = "" },
                            label = { Text(if (canonicalMode == "DUO") "Duo / Team Name *" else "Squad Team Name *") },
                            leadingIcon = { Icon(Icons.Default.Group, contentDescription = null, tint = ElectricCyan) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_join_team_name"),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary,
                                focusedContainerColor = appColors.card,
                                unfocusedContainerColor = appColors.card
                            ),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // PLAYER 1 (Captain / Registering User)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (canonicalMode == "SOLO") "PLAYER CREDENTIALS" else "PLAYER 1 (CAPTAIN / YOU)",
                                fontWeight = FontWeight.Bold,
                                color = FireOrange,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            OutlinedTextField(
                                value = p1Ign,
                                onValueChange = { p1Ign = it; errorMessage = "" },
                                label = { Text("In-Game Name (IGN) *") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = FireOrange) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_join_ign"),
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FireOrange,
                                    unfocusedBorderColor = appColors.border,
                                    focusedTextColor = appColors.textPrimary,
                                    unfocusedTextColor = appColors.textPrimary,
                                    focusedContainerColor = appColors.card,
                                    unfocusedContainerColor = appColors.card
                                ),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = p1Uid,
                                onValueChange = { p1Uid = it; errorMessage = "" },
                                label = { Text("Game UID (8-12 digits) *") },
                                leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = FireOrange) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_join_uid"),
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FireOrange,
                                    unfocusedBorderColor = appColors.border,
                                    focusedTextColor = appColors.textPrimary,
                                    unfocusedTextColor = appColors.textPrimary,
                                    focusedContainerColor = appColors.card,
                                    unfocusedContainerColor = appColors.card
                                ),
                                singleLine = true
                            )
                        }
                    }

                    // PLAYER 2 (For DUO and SQUAD)
                    if (canonicalMode == "DUO" || canonicalMode == "SQUAD") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "PLAYER 2 (TEAMMATE)",
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCyan,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))

                                OutlinedTextField(
                                    value = p2Ign,
                                    onValueChange = { p2Ign = it; errorMessage = "" },
                                    label = { Text("Teammate 2 In-Game Name (IGN) *") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = ElectricCyan) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p2_ign"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ElectricCyan,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = p2Uid,
                                    onValueChange = { p2Uid = it; errorMessage = "" },
                                    label = { Text("Teammate 2 Game UID *") },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = ElectricCyan) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p2_uid"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ElectricCyan,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )
                            }
                        }
                    }

                    // PLAYERS 3 & 4 (For SQUAD)
                    if (canonicalMode == "SQUAD") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "PLAYER 3 (TEAMMATE)",
                                    fontWeight = FontWeight.Bold,
                                    color = BooyahGold,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))

                                OutlinedTextField(
                                    value = p3Ign,
                                    onValueChange = { p3Ign = it; errorMessage = "" },
                                    label = { Text("Teammate 3 In-Game Name (IGN) *") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = BooyahGold) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p3_ign"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = BooyahGold,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = p3Uid,
                                    onValueChange = { p3Uid = it; errorMessage = "" },
                                    label = { Text("Teammate 3 Game UID *") },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = BooyahGold) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p3_uid"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = BooyahGold,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "PLAYER 4 (TEAMMATE)",
                                    fontWeight = FontWeight.Bold,
                                    color = NeonGreen,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))

                                OutlinedTextField(
                                    value = p4Ign,
                                    onValueChange = { p4Ign = it; errorMessage = "" },
                                    label = { Text("Teammate 4 In-Game Name (IGN) *") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = NeonGreen) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p4_ign"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeonGreen,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = p4Uid,
                                    onValueChange = { p4Uid = it; errorMessage = "" },
                                    label = { Text("Teammate 4 Game UID *") },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = NeonGreen) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_join_p4_uid"),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeonGreen,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary,
                                        focusedContainerColor = appColors.card,
                                        unfocusedContainerColor = appColors.card
                                    ),
                                    singleLine = true
                                )
                            }
                        }
                    }

                    if (canonicalMode != "SOLO") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "SQUAD & LINEUP VERIFICATION",
                                    fontWeight = FontWeight.Black,
                                    color = ElectricCyan,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { leaderConfirmedLineup = !leaderConfirmedLineup; errorMessage = "" },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.Checkbox(
                                        checked = leaderConfirmedLineup,
                                        onCheckedChange = { leaderConfirmedLineup = it; errorMessage = "" },
                                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = ElectricCyan)
                                    )
                                    Text(
                                        text = "Leader Confirmation: I confirm this tournament lineup and accept that the tournament roster will be locked separately from permanent squad membership.",
                                        color = appColors.textPrimary,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { playersConfirmedParticipation = !playersConfirmedParticipation; errorMessage = "" },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.Checkbox(
                                        checked = playersConfirmedParticipation,
                                        onCheckedChange = { playersConfirmedParticipation = it; errorMessage = "" },
                                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = NeonGreen)
                                    )
                                    Text(
                                        text = "Player Participation Confirmation: All listed squad members have confirmed participation and verified their Game UIDs.",
                                        color = appColors.textPrimary,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    if (errorMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage,
                            color = CrimsonRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                } else if (step == 2) {
                    // STEP 2: Checkout / Payment confirmation
                    Text(
                        text = "STEP 2: CONFIRMATION & PAYMENT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Roster summary card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LOCKED TOURNAMENT ROSTER",
                                    fontWeight = FontWeight.Black,
                                    color = ElectricCyan,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "VERIFIED & LOCKED",
                                    fontWeight = FontWeight.Black,
                                    color = NeonGreen,
                                    fontSize = 9.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            if (tournament.mode != "SOLO") {
                                Text(
                                    text = "Team: $teamName",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 13.sp
                                )
                            }
                            Text(
                                text = "Captain: $p1Ign ($p1Uid)",
                                color = appColors.textSecondary,
                                fontSize = 12.sp
                            )
                            if (tournament.mode == "DUO") {
                                Text(
                                    text = "Teammate: $p2Ign ($p2Uid)",
                                    color = appColors.textSecondary,
                                    fontSize = 12.sp
                                )
                            } else if (tournament.mode == "SQUAD") {
                                Text(
                                    text = "Teammates: $p2Ign ($p2Uid), $p3Ign ($p3Uid), $p4Ign ($p4Uid)",
                                    color = appColors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Summary receipt card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Tournament Entry Fee", color = appColors.textSecondary, fontSize = 12.sp)
                                Text(
                                    text = if (tournament.entryFee == 0.0) "FREE (0 Coins)" else "$entryFeeAc Coins (₹${tournament.entryFee.toInt()})",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Your Available Balance", color = appColors.textSecondary, fontSize = 12.sp)
                                Text(
                                    text = "$userAvailableAc Coins",
                                    color = if (isBalanceSufficient) NeonGreen else CrimsonRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(appColors.border))
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Total Payable Amount", color = appColors.textPrimary, fontWeight = FontWeight.Black)
                                Text(
                                    text = if (tournament.entryFee == 0.0) "0 Coins" else "$entryFeeAc Coins",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = if (tournament.entryFee == 0.0) NeonGreen else FireOrange
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (tournament.entryFee > 0.0) {
                        if (!isBalanceSufficient) {
                            // Insufficient balance card
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("card_insufficient_balance"),
                                colors = CardDefaults.cardColors(containerColor = CrimsonRed.copy(alpha = 0.12f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = CrimsonRed, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Insufficient balance. Add coins to your wallet to continue.",
                                            color = CrimsonRed,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "You need $entryFeeAc Coins, but only have $userAvailableAc Coins. Please add at least ${entryFeeAc - userAvailableAc} Coins.",
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onAddCoinsClick()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                        modifier = Modifier.fillMaxWidth().height(40.dp).testTag("btn_join_add_coins"),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.AddCircle, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ADD COINS TO WALLET", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 12.sp)
                                    }
                                }
                            }
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                                border = androidx.compose.foundation.BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(text = "Revora Coins (Instant Deduction)", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text(
                                            text = "Available: $userAvailableAc Coins • $entryFeeAc Coins will be deducted atomically.",
                                            style = MaterialTheme.typography.bodySmall.copy(color = NeonGreen, fontSize = 11.sp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = androidx.compose.foundation.BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "This tournament is free to enter! No entry fee will be charged.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textPrimary)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                } // End Scrollable Middle Body

                // Pinned Bottom Action Bar (Always accessible above system bars & keyboard)
                if (!isProcessing) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(appColors.border.copy(alpha = 0.6f)))
                    Spacer(modifier = Modifier.height(10.dp))

                    if (step == 1) {
                        Button(
                            onClick = {
                                // Validation checks
                                if (p1Ign.isBlank() || p1Uid.isBlank()) {
                                    errorMessage = "Player 1 IGN and Game UID are required."
                                    return@Button
                                }
                                if (!validateUid(p1Uid)) {
                                    errorMessage = "Player 1 UID must be numeric (6-14 digits)."
                                    return@Button
                                }

                                if (canonicalMode != "SOLO") {
                                    val normalizedTeamName = teamName.trim()
                                    val conflictingTeam = allTeams.firstOrNull {
                                        it.name.trim().equals(normalizedTeamName, ignoreCase = true)
                                    }
                                    if (conflictingTeam != null) {
                                        val isUserAuthorizedForTeam = conflictingTeam.leaderUserId == user.id ||
                                            allTeamMembers.any {
                                                it.teamId == conflictingTeam.id &&
                                                    it.userId == user.id &&
                                                    (it.role.equals("LEADER", ignoreCase = true) ||
                                                        it.role.equals("CAPTAIN", ignoreCase = true) ||
                                                        it.role.equals("VICE_CAPTAIN", ignoreCase = true))
                                            }
                                        if (!isUserAuthorizedForTeam) {
                                            errorMessage = "Squad name '${conflictingTeam.name}' belongs to another verified squad. Select your own squad or choose a unique team name."
                                            return@Button
                                        }
                                    }
                                    if (!leaderConfirmedLineup) {
                                        errorMessage = "Squad Leader confirmation of the tournament lineup is required."
                                        return@Button
                                    }
                                    if (!playersConfirmedParticipation) {
                                        errorMessage = "Participation confirmation from all lineup players is required."
                                        return@Button
                                    }
                                }

                                if (canonicalMode == "DUO") {
                                    if (teamName.isBlank()) {
                                        errorMessage = "Duo Team Name is required."
                                        return@Button
                                    }
                                    if (p2Ign.isBlank() || p2Uid.isBlank()) {
                                        errorMessage = "Player 2 IGN and Game UID are required."
                                        return@Button
                                    }
                                    if (!validateUid(p2Uid)) {
                                        errorMessage = "Player 2 UID must be numeric (6-14 digits)."
                                        return@Button
                                    }
                                    if (p1Ign.trim().equals(p2Ign.trim(), ignoreCase = true)) {
                                        errorMessage = "Player 1 and Player 2 cannot have the same in-game name."
                                        return@Button
                                    }
                                    if (p1Uid.trim() == p2Uid.trim()) {
                                        errorMessage = "Player 1 and Player 2 cannot have the same Game UID."
                                        return@Button
                                    }
                                }

                                if (canonicalMode == "SQUAD") {
                                    if (teamName.isBlank()) {
                                        errorMessage = "Squad Team Name is required."
                                        return@Button
                                    }
                                    val ignList = listOf(p1Ign.trim(), p2Ign.trim(), p3Ign.trim(), p4Ign.trim())
                                    val uidList = listOf(p1Uid.trim(), p2Uid.trim(), p3Uid.trim(), p4Uid.trim())

                                    if (ignList.any { it.isBlank() } || uidList.any { it.isBlank() }) {
                                        errorMessage = "All 4 squad participants must have a valid IGN and UID."
                                        return@Button
                                    }
                                    if (uidList.any { !validateUid(it) }) {
                                        errorMessage = "All participant Game UIDs must be numeric (6-14 digits)."
                                        return@Button
                                    }
                                    val lowerIgns = ignList.map { it.lowercase() }
                                    if (lowerIgns.distinct().size < 4) {
                                        errorMessage = "Duplicate player in squad lineup: each player must have a distinct IGN."
                                        return@Button
                                    }
                                    if (uidList.distinct().size < 4) {
                                        errorMessage = "Duplicate Game UID in squad lineup: each player must have a distinct UID."
                                        return@Button
                                    }
                                }

                                errorMessage = ""
                                step = 2
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_join_continue_step2"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (tournament.entryFee == 0.0) "PROCEED TO FREE REGISTRATION" else "CONTINUE TO PAYMENT ($entryFeeAc Coins)",
                                fontWeight = FontWeight.Black,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                        }
                    } else if (step == 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { step = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(text = "BACK", color = appColors.textSecondary, fontWeight = FontWeight.Bold)
                            }

                            if (!isBalanceSufficient && tournament.entryFee > 0.0) {
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onAddCoinsClick()
                                    },
                                    modifier = Modifier
                                        .weight(2f)
                                        .height(48.dp)
                                        .testTag("btn_confirm_pay_and_join"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "ADD COINS TO PROCEED",
                                        fontWeight = FontWeight.Black,
                                        color = androidx.compose.ui.graphics.Color.White
                                    )
                                }
                            } else {
                                Button(
                                    onClick = {
                                        isProcessing = true
                                        scope.launch {
                                            delay(400)
                                            val serializedRoster = RosterCodec.encodeRoster(
                                                mode = tournament.mode,
                                                p1Ign = p1Ign,
                                                p1Uid = p1Uid,
                                                p2Ign = p2Ign,
                                                p2Uid = p2Uid,
                                                p3Ign = p3Ign,
                                                p3Uid = p3Uid,
                                                p4Ign = p4Ign,
                                                p4Uid = p4Uid,
                                                contactPhone = user.mobileNumber
                                            )

                                            val resolvedTeamId = selectedSquadId.takeIf { it.isNotBlank() } ?: "custom_${teamName.trim().lowercase()}"
                                            com.example.data.remote.SupabaseConfig.registerLockedTournamentRoster(
                                                com.example.data.remote.SupabaseConfig.LockedTournamentRoster(
                                                    tournamentId = tournament.id,
                                                    squadId = resolvedTeamId,
                                                    squadName = if (tournament.mode == "SOLO") p1Ign.trim() else teamName.trim(),
                                                    leaderUserId = user.id,
                                                    confirmedPlayerIds = setOf(user.id),
                                                    memberSnapshots = listOf(serializedRoster)
                                                )
                                            )

                                            onConfirmJoin(
                                                RosterCodec.sanitizeToken(p1Ign),
                                                RosterCodec.sanitizeToken(p1Uid),
                                                if (tournament.mode == "SOLO") RosterCodec.sanitizeToken(p1Ign) else RosterCodec.sanitizeToken(teamName),
                                                serializedRoster,
                                                if (tournament.entryFee == 0.0) "FREE" else "WALLET"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(2f)
                                        .height(48.dp)
                                        .testTag("btn_confirm_pay_and_join"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (tournament.entryFee == 0.0) "CONFIRM ENTRY" else "CONFIRM & PAY ($entryFeeAc Coins)",
                                        fontWeight = FontWeight.Black,
                                        color = androidx.compose.ui.graphics.Color.White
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
