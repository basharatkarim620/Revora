package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.TournamentCard
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.ArenaXViewModel

@Composable
fun TournamentsScreen(viewModel: ArenaXViewModel) {
    val appColors = LocalAppColors.current
    val currentUser by viewModel.currentUser.collectAsState()
    val filteredTournaments by viewModel.filteredTournaments.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val joinedTournamentIds = remember(userRegistrations) {
        userRegistrations.filter { it.status != "CANCELLED" }.map { it.tournamentId }.toSet()
    }

    val searchQuery by viewModel.searchQuery.collectAsState()
    val modeFilter by viewModel.modeFilter.collectAsState()
    val feeFilter by viewModel.feeFilter.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()

    var myMatchesOnly by rememberSaveable { mutableStateOf(false) }

    val displayedTournaments = remember(filteredTournaments, myMatchesOnly, joinedTournamentIds) {
        if (myMatchesOnly) {
            filteredTournaments.filter { it.id in joinedTournamentIds && !it.status.equals("CANCELLED", ignoreCase = true) }
        } else {
            filteredTournaments
        }
    }

    val isOrganizerOrAdmin = currentUser?.role == "ORGANIZER" || currentUser?.role == "ADMIN"

    Scaffold(
        floatingActionButton = {
            if (isOrganizerOrAdmin) {
                FloatingActionButton(
                    onClick = { viewModel.showCreateTournamentDialog.value = true },
                    containerColor = appColors.primaryAction,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("fab_host_tournament")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("HOST TOURNAMENT", fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }
        },
        containerColor = appColors.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .testTag("tournaments_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 84.dp)
        ) {
            item(key = "search_and_filters_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.searchQuery.value = it },
                        placeholder = { Text("Search competitive matches, map, mode...", color = appColors.textTertiary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.primaryAction) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = appColors.textSecondary)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_tournament_search"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = appColors.surface,
                            unfocusedContainerColor = appColors.surface,
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Primary Matches Categories (Section 8: All, Upcoming, Live, My Matches, Completed)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val categories = listOf(
                            Triple("ALL", "All Matches", false),
                            Triple("OPEN", "Upcoming", false),
                            Triple("ONGOING", "Live", false),
                            Triple("ALL", "My Matches (${joinedTournamentIds.size})", true),
                            Triple("COMPLETED", "Completed", false)
                        )
                        items(categories) { (statusVal, label, isMyMatchesTab) ->
                            val selected = if (isMyMatchesTab) {
                                myMatchesOnly
                            } else {
                                !myMatchesOnly && statusFilter == statusVal
                            }
                            FilterChip(
                                label = label,
                                isSelected = selected,
                                testTag = if (isMyMatchesTab) "filter_chip_MY_MATCHES" else "filter_chip_$statusVal",
                                onClick = {
                                    myMatchesOnly = isMyMatchesTab
                                    viewModel.statusFilter.value = statusVal
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Mode & Entry Fee Filters row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                text = "MODE:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textTertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        items(listOf("ALL", "SQUAD", "DUO", "SOLO")) { mode ->
                            FilterChip(
                                label = mode,
                                isSelected = modeFilter == mode,
                                onClick = { viewModel.modeFilter.value = mode }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ENTRY:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textTertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        items(listOf("ALL", "FREE", "PAID")) { fee ->
                            FilterChip(
                                label = fee,
                                isSelected = feeFilter == fee,
                                onClick = { viewModel.feeFilter.value = fee }
                            )
                        }
                    }
                }
            }

            if (displayedTournaments.isEmpty()) {
                item(key = "empty_tournaments_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 56.dp, bottom = 32.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = null,
                                tint = appColors.textTertiary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (myMatchesOnly) "No Joined Matches Yet" else "No Matches Found",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary
                                )
                            )
                            Text(
                                text = if (myMatchesOnly) "Join an upcoming tournament to track your slot and room credentials here."
                                else "Try adjusting your filters or search keywords.",
                                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary)
                            )
                        }
                    }
                }
            } else {
                items(
                    items = displayedTournaments,
                    key = { it.id }
                ) { tournament ->
                    TournamentCard(
                        tournament = tournament,
                        isJoined = joinedTournamentIds.contains(tournament.id),
                        onCardClick = { viewModel.selectedTournamentForDetail.value = tournament },
                        onJoinClick = { viewModel.tournamentToJoin.value = tournament }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    isSelected: Boolean,
    testTag: String = "filter_chip_$label",
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) appColors.primaryAction else appColors.surface)
            .border(1.dp, if (isSelected) appColors.primaryAction else appColors.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                color = if (isSelected) Color.White else appColors.textSecondary
            ),
            maxLines = 1
        )
    }
}
