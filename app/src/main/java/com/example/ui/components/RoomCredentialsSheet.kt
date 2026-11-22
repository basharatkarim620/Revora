package com.example.ui.components

import android.content.Intent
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.TournamentEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.util.DateTimeUtils

@Composable
fun RoomCredentialsSheet(
    tournament: TournamentEntity,
    slotNumber: Int,
    matchName: String = "Match 1",
    onDismiss: () -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    val matchTimeIST = DateTimeUtils.formatTimeIST(tournament.matchTimeMillis)
    val isReadyToJoin = tournament.roomReleased && !tournament.roomId.isNullOrBlank()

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
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxModalHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = 1.dp,
                        color = if (isReadyToJoin) StatusSuccess else appColors.border,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .testTag("room_credentials_modal"),
                color = appColors.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // 1. TOP PINNED HEADER: Tournament Name, Match Info, Status & Close Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = horizontalPad,
                                end = 8.dp,
                                top = verticalPad,
                                bottom = 10.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (isReadyToJoin) StatusSuccess.copy(alpha = 0.18f)
                                        else StatusWarning.copy(alpha = 0.18f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isReadyToJoin) Icons.Default.LockOpen else Icons.Default.Lock,
                                    contentDescription = if (isReadyToJoin) "Room Released" else "Room Locked",
                                    tint = if (isReadyToJoin) StatusSuccess else StatusWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tournament.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary,
                                        fontSize = if (isCompactHeight) 15.sp else 16.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$matchName • ${tournament.mode} • ${tournament.mapName} • $matchTimeIST",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isReadyToJoin) {
                                        "OFFICIALLY RELEASED • AUTHORIZED"
                                    } else {
                                        "LOCKED UNTIL 15 MINS BEFORE MATCH"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReadyToJoin) StatusSuccess else StatusWarning,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_close_room_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Room Details",
                                tint = appColors.textSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = appColors.border.copy(alpha = 0.7f))

                    // 2. SCROLLABLE MIDDLE SECTION: Slot, Room ID, Password & Instructions
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPad, vertical = verticalPad)
                            .testTag("room_credentials_scroll_content"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Assigned Slot & Match Details Banner
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ASSIGNED ROOM SLOT",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    )
                                    Text(
                                        text = "Slot #$slotNumber in Custom Lobby",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            color = BooyahGold,
                                            fontSize = 15.sp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(appColors.primaryAction.copy(alpha = 0.16f))
                                        .border(1.dp, appColors.primaryAction, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${tournament.mode} • ${tournament.mapName}",
                                        fontWeight = FontWeight.Bold,
                                        color = appColors.primaryAction,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        if (isReadyToJoin) {
                            val roomIdText = tournament.roomId.orEmpty()
                            val roomPassText = tournament.roomPassword?.takeIf { it.isNotBlank() } ?: "None"

                            // Room ID Card
                            CredentialCopyCard(
                                label = "CUSTOM ROOM ID",
                                value = roomIdText,
                                testTagPrefix = "room_id",
                                onCopy = {
                                    copyToClipboard(context, roomIdText, "Room ID")
                                    onCopyFeedback("Room ID copied to clipboard!")
                                }
                            )

                            // Room Password Card
                            CredentialCopyCard(
                                label = "ROOM PASSWORD",
                                value = roomPassText,
                                testTagPrefix = "room_pass",
                                onCopy = {
                                    copyToClipboard(context, tournament.roomPassword ?: "", "Room Password")
                                    onCopyFeedback("Room Password copied to clipboard!")
                                }
                            )

                            // Important Instructions Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = FlameYellow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "CUSTOM ROOM JOINING PROTOCOL",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = FlameYellow
                                            )
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "1. Tap JOIN ROOM below (Room ID copies automatically).\n" +
                                            "2. Open your Custom Room Lobby -> Paste Room ID.\n" +
                                            "3. Enter password and sit strictly in Slot #$slotNumber before $matchTimeIST.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = appColors.textSecondary,
                                            lineHeight = 17.sp,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                            }
                        } else {
                            // Not released yet card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = StatusWarning,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Room Credentials Confidential",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 15.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Organizer will release Room ID & Password approximately 15 minutes before match start ($matchTimeIST). Please return at that time.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = appColors.textSecondary,
                                            lineHeight = 17.sp,
                                            fontSize = 11.sp
                                        ),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = appColors.border.copy(alpha = 0.7f))

                    // 3. BOTTOM ACTION AREA: Join Room + Close Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(appColors.surface)
                            .padding(
                                horizontal = horizontalPad,
                                vertical = if (isCompactHeight) 10.dp else 12.dp
                            )
                            .testTag("room_credentials_bottom_bar"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(0.38f)
                                .height(48.dp)
                                .testTag("btn_close_room_dialog"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, appColors.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = appColors.cardElevated,
                                contentColor = appColors.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "CLOSE",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                if (isReadyToJoin) {
                                    val roomIdText = tournament.roomId.orEmpty()
                                    copyToClipboard(context, roomIdText, "Room ID")
                                    onCopyFeedback("Room ID $roomIdText copied! Open Custom Room Lobby -> Join Slot #$slotNumber.")
                                } else {
                                    onCopyFeedback("Room credentials unlock 15 minutes before match start ($matchTimeIST).")
                                }
                            },
                            modifier = Modifier
                                .weight(0.62f)
                                .height(48.dp)
                                .testTag("btn_join_room_action"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReadyToJoin) appColors.primaryAction else appColors.cardElevated,
                                contentColor = if (isReadyToJoin) Color.White else appColors.textSecondary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = if (isReadyToJoin) Icons.Default.SportsEsports else Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isReadyToJoin) "JOIN ROOM" else "ROOM LOCKED",
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CredentialCopyCard(
    label: String,
    value: String,
    testTagPrefix: String,
    onCopy: () -> Unit
) {
    val appColors = LocalAppColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = appColors.textTertiary,
                        fontSize = 10.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        color = appColors.primaryAction,
                        fontSize = 15.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onCopy,
                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction.copy(alpha = 0.16f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_copy_$testTagPrefix")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = appColors.primaryAction,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "COPY",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = appColors.primaryAction
                )
            }
        }
    }
}
