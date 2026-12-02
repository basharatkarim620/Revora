package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.data.remote.dto.ModerationActionType
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ArenaXViewModel

@Composable
fun AdminModerationSection(
    currentAdmin: UserEntity,
    viewModel: ArenaXViewModel
) {
    val appColors = LocalAppColors.current
    val searchResults by viewModel.moderationSearchResults.collectAsState()
    val selectedUser by viewModel.selectedModerationUser.collectAsState()
    val history by viewModel.selectedUserModerationHistory.collectAsState()
    val isLoading by viewModel.isModerationLoading.collectAsState()
    val moderationError by viewModel.moderationError.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var moderationReason by remember { mutableStateOf("") }
    var durationHoursText by remember { mutableStateOf("24") }
    var pendingConfirmAction by remember { mutableStateOf<ModerationActionType?>(null) }

    LaunchedEffect(Unit) {
        if (searchResults.isEmpty()) {
            viewModel.searchUsersForModeration("")
        }
    }

    pendingConfirmAction?.let { action ->
        val target = selectedUser
        if (target != null) {
            val hoursInt = durationHoursText.toIntOrNull()
            AlertDialog(
                onDismissRequest = { if (!isLoading) pendingConfirmAction = null },
                title = {
                    Text(
                        text = when (action) {
                            ModerationActionType.BAN_TEMPORARY -> "Confirm Temporary Ban"
                            ModerationActionType.BAN_PERMANENT -> "Confirm Permanent Ban"
                            ModerationActionType.UNBAN -> "Confirm Unban User"
                        },
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Player: ${target.freeFireIgn.ifBlank { target.username }} (${target.email})",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            fontSize = 13.sp
                        )
                        if (action == ModerationActionType.BAN_TEMPORARY) {
                            Text(
                                text = "Duration: ${hoursInt ?: 0} hour(s)",
                                color = StatusWarning,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = "Reason: ${moderationReason.trim()}",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val confirmedAction = action
                            pendingConfirmAction = null
                            viewModel.executeUserModeration(
                                targetUserId = target.id,
                                actionType = confirmedAction,
                                reason = moderationReason.trim(),
                                durationHours = if (confirmedAction == ModerationActionType.BAN_TEMPORARY) hoursInt else null
                            ) { ok, _ ->
                                if (ok) {
                                    moderationReason = ""
                                }
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when (action) {
                                ModerationActionType.BAN_PERMANENT -> StatusError
                                ModerationActionType.BAN_TEMPORARY -> StatusWarning
                                ModerationActionType.UNBAN -> StatusSuccess
                            }
                        ),
                        modifier = Modifier.testTag("btn_confirm_moderation_action")
                    ) {
                        Text("Confirm", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingConfirmAction = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("admin_moderation_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = "User Moderation",
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "PLAYER MODERATION & ACCESS CONTROL",
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                color = appColors.primaryAction
                            )
                            Text(
                                text = "Search by IGN, username, Free Fire UID, email, or user UUID.",
                                fontSize = 11.sp,
                                color = appColors.textSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search player IGN, email, UID...", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.PersonSearch, contentDescription = "Search player")
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_moderation_search")
                        )
                        Button(
                            onClick = { viewModel.searchUsersForModeration(searchQuery) },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_moderation_search")
                        ) {
                            Text("Search", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (!moderationError.isNullOrBlank()) {
                        Surface(
                            color = StatusError.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = moderationError.orEmpty(),
                                color = StatusError,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isLoading && searchResults.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = appColors.primaryAction)
                }
            }
        }

        selectedUser?.let { target ->
            val isSelf = target.id.equals(currentAdmin.id, ignoreCase = true)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_selected_moderation_user"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.freeFireIgn.ifBlank { target.username.ifBlank { target.fullName } },
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "${target.email} • UID: ${target.freeFireUid.ifBlank { "N/A" }} • Role: ${target.role}",
                                    fontSize = 11.sp,
                                    color = appColors.textSecondary
                                )
                            }
                            TextButton(onClick = { viewModel.selectModerationUser(null) }) {
                                Text("Clear", fontSize = 12.sp)
                            }
                        }

                        if (isSelf) {
                            Surface(
                                color = StatusWarning.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Self-moderation is blocked. You cannot ban or restrict your own administrator account.",
                                    color = StatusWarning,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = moderationReason,
                            onValueChange = { moderationReason = it },
                            label = { Text("Moderation Reason (Required)") },
                            placeholder = { Text("e.g., Teaming / account sharing / chargeback abuse") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_moderation_reason")
                        )

                        Text(
                            text = "TEMPORARY BAN DURATION (HOURS)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textSecondary
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("1" to "1h", "6" to "6h", "24" to "24h", "72" to "3d", "168" to "7d", "720" to "30d").forEach { (hrs, label) ->
                                FilterChip(
                                    selected = durationHoursText == hrs,
                                    onClick = { durationHoursText = hrs },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = durationHoursText,
                            onValueChange = { durationHoursText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Custom Duration (Hours)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_moderation_duration_hours")
                        )

                        val canSubmitReason = moderationReason.trim().length >= 3 && !isLoading && !isSelf
                        val validHours = (durationHoursText.toIntOrNull() ?: 0) > 0

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { pendingConfirmAction = ModerationActionType.BAN_TEMPORARY },
                                enabled = canSubmitReason && validHours,
                                colors = ButtonDefaults.buttonColors(containerColor = StatusWarning),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_ban_temporary")
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Temp Ban", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Button(
                                onClick = { pendingConfirmAction = ModerationActionType.BAN_PERMANENT },
                                enabled = canSubmitReason,
                                colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_ban_permanent")
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Perm Ban", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        OutlinedButton(
                            onClick = { pendingConfirmAction = ModerationActionType.UNBAN },
                            enabled = canSubmitReason,
                            border = BorderStroke(1.dp, StatusSuccess),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_unban_user")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusSuccess)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unban User / Restore Access", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusSuccess)
                        }

                        HorizontalDivider(color = appColors.divider)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "MODERATION HISTORY (${history.size})",
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = appColors.textSecondary
                            )
                        }

                        if (history.isEmpty()) {
                            Text(
                                text = if (isLoading) "Loading moderation audit log..." else "No moderation actions recorded for this player.",
                                fontSize = 12.sp,
                                color = appColors.textTertiary
                            )
                        } else {
                            history.forEach { entry ->
                                val badgeColor = when (entry.parsedActionType) {
                                    ModerationActionType.BAN_PERMANENT -> StatusError
                                    ModerationActionType.BAN_TEMPORARY -> StatusWarning
                                    ModerationActionType.UNBAN -> StatusSuccess
                                }
                                Surface(
                                    color = appColors.cardElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.5.dp, appColors.divider),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(badgeColor.copy(alpha = 0.16f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = entry.parsedActionType.label,
                                                    color = badgeColor,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                text = if (entry.isActive) "ACTIVE" else if (!entry.revokedAt.isNullOrBlank()) "REVOKED" else "HISTORICAL",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (entry.isActive) badgeColor else appColors.textTertiary
                                            )
                                        }
                                        if (entry.reason.isNotBlank()) {
                                            Text(text = entry.reason, fontSize = 12.sp, color = appColors.textPrimary)
                                        }
                                        val metaParts = buildList {
                                            entry.durationHours?.let { add("${it}h") }
                                            entry.expiresAt?.takeIf { it.isNotBlank() }?.let { add("Until: $it") }
                                            entry.actorName?.takeIf { it.isNotBlank() }?.let { add("By: $it") }
                                            if (entry.createdAt.isNotBlank()) add(entry.createdAt)
                                        }
                                        if (metaParts.isNotEmpty()) {
                                            Text(
                                                text = metaParts.joinToString(" • "),
                                                fontSize = 10.sp,
                                                color = appColors.textTertiary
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

        items(searchResults, key = { it.id }) { player ->
            val isSelected = selectedUser?.id.equals(player.id, ignoreCase = true)
            val isSelfRow = player.id.equals(currentAdmin.id, ignoreCase = true)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectModerationUser(player) }
                    .testTag("moderation_user_${player.id}"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) appColors.primaryAction.copy(alpha = 0.10f) else appColors.surface
                ),
                border = BorderStroke(1.dp, if (isSelected) appColors.primaryAction else appColors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = buildString {
                                append(player.freeFireIgn.ifBlank { player.username.ifBlank { player.fullName } })
                                if (isSelfRow) append(" (You)")
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = appColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${player.email.ifBlank { player.username }} • UID: ${player.freeFireUid.ifBlank { "N/A" }}",
                            fontSize = 11.sp,
                            color = appColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isSelected) "Selected" else "Inspect",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = appColors.primaryAction
                    )
                }
            }
        }
    }
}
