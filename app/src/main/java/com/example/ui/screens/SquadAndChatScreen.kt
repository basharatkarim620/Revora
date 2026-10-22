package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.ChatMessageEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamMemberEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SquadAndChatScreen(viewModel: ArenaXViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()
    val teamMessages by viewModel.currentTeamMessages.collectAsState()
    val userTickets by viewModel.userTickets.collectAsState()
    val ticketMessages by viewModel.currentTicketMessages.collectAsState()
    val selectedTicketId by viewModel.selectedTicketId.collectAsState()
    val initialSubTab by viewModel.chatInitialSubTab.collectAsState()

    var selectedTab by remember { mutableIntStateOf(initialSubTab) } // 0: Team Chat, 1: Support Desk

    LaunchedEffect(initialSubTab) {
        selectedTab = initialSubTab
    }

    val appColors = com.example.ui.theme.LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Exactly Two Primary Tabs: Team Chat & Support Desk (Section 7)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = appColors.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = FireOrange,
                        height = 3.dp
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "TEAM CHAT",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = if (selectedTab == 0) FireOrange else appColors.textSecondary
                        )
                    },
                    modifier = Modifier.testTag("tab_team_chat")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            "SUPPORT DESK",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = if (selectedTab == 1) FireOrange else appColors.textSecondary
                        )
                    },
                    modifier = Modifier.testTag("tab_support_desk")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            0 -> TeamChatView(
                messages = teamMessages,
                onSendMessage = { viewModel.sendTeamMessage(it) }
            )
            1 -> SupportDeskView(
                tickets = userTickets,
                selectedTicketId = selectedTicketId,
                messages = ticketMessages,
                onSelectTicket = { viewModel.selectTicket(it) },
                onCreateTicketClick = { viewModel.showCreateTicketDialog.value = true },
                onSendMessage = { text ->
                    selectedTicketId?.let { id -> viewModel.sendTicketMessage(id, text) }
                }
            )
        }
    }
}

@Composable
private fun TeamChatView(
    messages: List<ChatMessageEntity>,
    onSendMessage: (String) -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val appColors = com.example.ui.theme.LocalAppColors.current

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(FireOrange.copy(alpha = 0.15f))
                            .border(1.dp, FireOrange.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Chat,
                            contentDescription = null,
                            tint = FireOrange,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Revora Community Team Chat",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Be the first to say hello, find scrim partners, and discuss Free Fire tournament strategies with players across Revora.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    ChatBubble(msg)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Message input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Message Revora community...", color = appColors.textTertiary) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_team_chat"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.card,
                    unfocusedContainerColor = appColors.card,
                    focusedBorderColor = FireOrange,
                    unfocusedBorderColor = appColors.border,
                    focusedTextColor = appColors.textPrimary,
                    unfocusedTextColor = appColors.textPrimary
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = {
                    if (textInput.isNotBlank()) {
                        onSendMessage(textInput)
                        textInput = ""
                    }
                },
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(FireOrange)
                    .testTag("btn_send_team_message")
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = VoidBlack)
            }
        }
    }
}

@Composable
private fun SupportDeskView(
    tickets: List<SupportTicketEntity>,
    selectedTicketId: String?,
    messages: List<ChatMessageEntity>,
    onSelectTicket: (String) -> Unit,
    onCreateTicketClick: () -> Unit,
    onSendMessage: (String) -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    val appColors = com.example.ui.theme.LocalAppColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YOUR SUPPORT TICKETS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = ElectricCyan,
                    letterSpacing = 1.sp
                )
            )

            Button(
                onClick = onCreateTicketClick,
                colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_open_new_ticket")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("NEW TICKET", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (tickets.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.card),
                border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No Support Tickets Yet",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Need assistance with a tournament, wallet deposit, or match room? Tap 'NEW TICKET' above to contact Revora staff.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else {
            // Ticket Selector chips
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tickets) { ticket ->
                    val isSelected = ticket.id == selectedTicketId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) appColors.cardElevated else appColors.card)
                            .border(1.dp, if (isSelected) FireOrange else appColors.border, RoundedCornerShape(8.dp))
                            .clickable { onSelectTicket(ticket.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column {
                            Text(
                                text = "#${ticket.id.takeLast(4)} • ${ticket.category}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) FireOrange else appColors.textSecondary,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = ticket.status,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (ticket.status == "RESOLVED") NeonGreen else FlameYellow,
                                    fontSize = 9.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Active Ticket conversation thread
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                ChatBubble(msg)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Reply field
        if (selectedTicketId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("Reply to support staff...", color = appColors.textTertiary) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_ticket_reply"),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.card,
                        unfocusedContainerColor = appColors.card,
                        focusedBorderColor = FireOrange,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            onSendMessage(textInput)
                            textInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(FireOrange)
                        .testTag("btn_send_ticket_reply")
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = VoidBlack)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessageEntity) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val timeStr = timeFormat.format(Date(message.timestamp))
    val appColors = com.example.ui.theme.LocalAppColors.current

    if (message.isSystemMessage) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = appColors.cardElevated.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodySmall.copy(color = ElectricCyan, fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (message.senderRole == "ADMIN") CrimsonRed.copy(alpha = 0.12f) else appColors.card
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (message.senderRole == "ADMIN") CrimsonRed.copy(alpha = 0.4f) else appColors.border
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = message.senderName.ifBlank { "Player" },
                            fontWeight = FontWeight.Bold,
                            color = if (message.senderRole == "ADMIN") CrimsonRed else ElectricCyan,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(appColors.cardElevated)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = message.senderRole,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textTertiary
                            )
                        }
                    }
                    Text(text = timeStr, color = appColors.textTertiary, fontSize = 10.sp)
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodyMedium.copy(color = appColors.textPrimary, lineHeight = 18.sp)
                )
            }
        }
    }
}

