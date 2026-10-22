package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

    // Duo / Squad Team Name
    val defaultTeamName = user.teamName.takeIf { !it.equals("Team Phoenix", ignoreCase = true) }.orEmpty()
    var teamName by remember { mutableStateOf(if (tournament.mode == "SOLO") user.freeFireIgn else defaultTeamName) }

    // Duo Player 2
    var p2Ign by remember { mutableStateOf("") }
    var p2Uid by remember { mutableStateOf("") }

    // Squad Players 3 & 4
    var p3Ign by remember { mutableStateOf("") }
    var p3Uid by remember { mutableStateOf("") }
    var p4Ign by remember { mutableStateOf("") }
    var p4Uid by remember { mutableStateOf("") }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun validateUid(uid: String): Boolean {
        val trimmed = uid.trim()
        return trimmed.length in 6..14 && trimmed.all { it.isDigit() }
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(18.dp)),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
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

                Spacer(modifier = Modifier.height(14.dp))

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
                            text = if (tournament.entryFee > 0.0) "Verifying Revora Coins payment & assigning slot..." else "Validating Free Fire roster credentials...",
                            style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else if (step == 1) {
                    // STEP 1: Participant Forms for SOLO, DUO, and SQUAD (Section 6)
                    Text(
                        text = when (tournament.mode) {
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

                    // Team / Duo Name Input (Required for Duo & Squad)
                    if (tournament.mode != "SOLO") {
                        OutlinedTextField(
                            value = teamName,
                            onValueChange = { teamName = it; errorMessage = "" },
                            label = { Text(if (tournament.mode == "DUO") "Duo / Team Name *" else "Squad Team Name *") },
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
                                text = if (tournament.mode == "SOLO") "PLAYER CREDENTIALS" else "PLAYER 1 (CAPTAIN / YOU)",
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
                                label = { Text("Free Fire UID (8-12 digits) *") },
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
                    if (tournament.mode == "DUO" || tournament.mode == "SQUAD") {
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
                                    label = { Text("Teammate 2 Free Fire UID *") },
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
                    if (tournament.mode == "SQUAD") {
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
                                    label = { Text("Teammate 3 Free Fire UID *") },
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
                                    label = { Text("Teammate 4 Free Fire UID *") },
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

                    if (errorMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage,
                            color = CrimsonRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            // Validation checks
                            if (p1Ign.isBlank() || p1Uid.isBlank()) {
                                errorMessage = "Player 1 IGN and Free Fire UID are required."
                                return@Button
                            }
                            if (!validateUid(p1Uid)) {
                                errorMessage = "Player 1 UID must be numeric (6-14 digits)."
                                return@Button
                            }

                            if (tournament.mode == "DUO") {
                                if (teamName.isBlank()) {
                                    errorMessage = "Duo Team Name is required."
                                    return@Button
                                }
                                if (p2Ign.isBlank() || p2Uid.isBlank()) {
                                    errorMessage = "Player 2 IGN and Free Fire UID are required."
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
                                    errorMessage = "Player 1 and Player 2 cannot have the same Free Fire UID."
                                    return@Button
                                }
                            }

                            if (tournament.mode == "SQUAD") {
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
                                    errorMessage = "All participant Free Fire UIDs must be numeric (6-14 digits)."
                                    return@Button
                                }
                                val lowerIgns = ignList.map { it.lowercase() }
                                if (lowerIgns.distinct().size < 4) {
                                    errorMessage = "Duplicate player in squad lineup: each player must have a distinct IGN."
                                    return@Button
                                }
                                if (uidList.distinct().size < 4) {
                                    errorMessage = "Duplicate Free Fire UID in squad lineup: each player must have a distinct UID."
                                    return@Button
                                }
                            }

                            errorMessage = ""
                            step = 2
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("btn_join_continue_step2"),
                        colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (tournament.entryFee == 0.0) "PROCEED TO FREE REGISTRATION" else "CONTINUE TO PAYMENT ($entryFeeAc AC)",
                            fontWeight = FontWeight.Black,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    }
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
                            Text(
                                text = "ROSTER DETAILS",
                                fontWeight = FontWeight.Black,
                                color = ElectricCyan,
                                fontSize = 11.sp
                            )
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
                                    text = if (tournament.entryFee == 0.0) "FREE (0 AC)" else "$entryFeeAc AC (₹${tournament.entryFee.toInt()})",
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
                                    text = "$userAvailableAc AC",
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
                                    text = if (tournament.entryFee == 0.0) "0 AC" else "$entryFeeAc AC",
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
                                        text = "You need $entryFeeAc AC, but only have $userAvailableAc AC. Please add at least ${entryFeeAc - userAvailableAc} AC.",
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
                                            text = "Available: $userAvailableAc AC • $entryFeeAc AC will be deducted atomically.",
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

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { step = 1 },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(text = "BACK", color = appColors.textSecondary)
                        }

                        if (!isBalanceSufficient && tournament.entryFee > 0.0) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onAddCoinsClick()
                                },
                                modifier = Modifier
                                    .weight(2f)
                                    .height(46.dp)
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
                                    .height(46.dp)
                                    .testTag("btn_confirm_pay_and_join"),
                                colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (tournament.entryFee == 0.0) "CONFIRM ENTRY" else "CONFIRM & PAY $entryFeeAc AC",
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
