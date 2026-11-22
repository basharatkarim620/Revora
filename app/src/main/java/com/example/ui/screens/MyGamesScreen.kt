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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RegistrationEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.RosterCodec

@Composable
fun MyGamesScreen(viewModel: ArenaXViewModel) {
    val allTournaments by viewModel.allTournaments.collectAsState()
    val allMatches by viewModel.allMatches.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val allResults by viewModel.allResults.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Registered Matches, 1: Past Results

    val activeRegistrations = remember(userRegistrations, allTournaments) {
        userRegistrations.filter { reg ->
            val tour = allTournaments.firstOrNull { it.id == reg.tournamentId }
            reg.status != "CANCELLED" && tour != null && tour.status !in listOf("CANCELLED", "DELETED", "ABANDONED")
        }
    }

    val registeredTournamentMap = remember(allTournaments, activeRegistrations) {
        activeRegistrations.associateWith { reg ->
            allTournaments.firstOrNull { it.id == reg.tournamentId }
        }
    }

    val appColors = com.example.ui.theme.LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Tabs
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
                        height = 2.5.dp
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "REGISTERED (${activeRegistrations.size})",
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTab == 0) FireOrange else appColors.textSecondary
                        )
                    },
                    modifier = Modifier.testTag("tab_my_registered")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = "RESULTS & PER-KILL BOUNTIES",
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTab == 1) FireOrange else appColors.textSecondary
                        )
                    },
                    modifier = Modifier.testTag("tab_my_results")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (selectedTab == 0) {
            // REGISTERED MATCHES LIST
            if (activeRegistrations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 80.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = appColors.textTertiary,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Active Registrations",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Join an ongoing esports tournament from the Matches tab to reserve your slot.",
                            style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.selectTab(1) },
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("EXPLORE TOURNAMENTS", fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(activeRegistrations) { reg ->
                        val tour = registeredTournamentMap[reg]
                        if (tour != null) {
                            val matchesForTour = allMatches.filter { it.tournamentId == tour.id }
                            MyRegistrationCard(
                                registration = reg,
                                tournament = tour,
                                matches = matchesForTour,
                                onOpenRoom = { viewModel.openRoomAccess(tour) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(30.dp)) }
                }
            }
        } else {
            // RESULTS & STANDINGS WITH PER-KILL REWARDS (Section 3)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "MATCH RESULTS & PER-KILL REWARD TALLY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = ElectricCyan,
                            letterSpacing = 1.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                items(allResults) { result ->
                    MatchResultLeaderboardRow(result = result)
                }
                item { Spacer(modifier = Modifier.height(30.dp)) }
            }
        }
    }
}

@Composable
private fun MyRegistrationCard(
    registration: RegistrationEntity,
    tournament: TournamentEntity,
    matches: List<TournamentMatchEntity>,
    onOpenRoom: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    val matchTimeStr = DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)
    val decodedRoster = remember(registration.teammateIgnList, registration.playerIgn, registration.playerUid) {
        RosterCodec.decodeRoster(
            rawContactPhone = registration.teammateIgnList,
            fallbackCaptainIgn = registration.playerIgn,
            fallbackCaptainUid = registration.playerUid
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Status & Slot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StatusSuccess)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "SLOT #${registration.slotNumber}",
                            fontWeight = FontWeight.Black,
                            color = VoidBlack,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${tournament.mode} • ${tournament.mapName}",
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan,
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(appColors.cardElevated)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = registration.paymentStatus,
                        fontWeight = FontWeight.Bold,
                        color = if (registration.paymentStatus == "FREE") StatusSuccess else FireOrange,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = tournament.name,
                fontWeight = FontWeight.Black,
                color = appColors.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = appColors.textTertiary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "Schedule (IST): $matchTimeStr", style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary))
            }

            // Multiple Matches Breakdown (Section 2 & 11)
            if (matches.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(text = "Scheduled Matches in Tournament:", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        matches.forEach { match ->
                            val startIST = DateTimeUtils.formatTimeIST(match.startTimeMillis)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• ${match.name} (${match.mapName})",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = startIST,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Roster and ref info
            Text(
                text = "Lineup (${decodedRoster.participants.size}): ${decodedRoster.toDisplaySummary()}",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = appColors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
            )
            Text(
                text = "Ref: ${registration.transactionRef} • Slot Reserved",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = appColors.textTertiary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Action: Unlock Room
            Button(
                onClick = onOpenRoom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .testTag("btn_access_room_${tournament.id}"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (tournament.roomReleased) StatusSuccess else appColors.cardElevated
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = if (tournament.roomReleased) VoidBlack else ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (tournament.roomReleased) "CUSTOM ROOM CREDENTIALS (UNLOCKED)" else "VIEW ROOM ACCESS STATUS",
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = if (tournament.roomReleased) VoidBlack else ElectricCyan
                )
            }
        }
    }
}

@Composable
private fun MatchResultLeaderboardRow(result: TournamentResultEntity) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (result.isBooyah) BooyahGold else appColors.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when (result.rank) {
                                1 -> BooyahGold
                                2 -> Color(0xFFC0C0C0)
                                3 -> Color(0xFFCD7F32)
                                else -> appColors.cardElevated
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#${result.rank}",
                        fontWeight = FontWeight.Black,
                        color = if (result.rank <= 3) VoidBlack else appColors.textSecondary,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = result.teamOrPlayerName,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (result.isBooyah) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(BooyahGold)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "VICTORY",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 8.sp,
                                    color = VoidBlack
                                )
                            }
                        }
                    }
                    Text(
                        text = "${result.kills} Kills • ${result.placementPoints} Placement Pts",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    )
                    if (result.calculatedKillReward > 0 || result.eligibleKills > 0) {
                        Text(
                            text = "Kill Bounty: ₹${result.calculatedKillReward.toInt()} (${result.eligibleKills} eligible kills)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = FireOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${result.totalPoints} PTS",
                    fontWeight = FontWeight.Black,
                    color = ElectricCyan,
                    style = MaterialTheme.typography.titleMedium
                )
                if (result.prizeWon > 0) {
                    Text(
                        text = "+₹${result.prizeWon.toInt()}",
                        fontWeight = FontWeight.Bold,
                        color = StatusSuccess,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
