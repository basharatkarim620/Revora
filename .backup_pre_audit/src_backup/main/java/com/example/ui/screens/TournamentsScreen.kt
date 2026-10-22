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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.TournamentCard
import com.example.ui.theme.FireOrange
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel

@Composable
fun TournamentsScreen(viewModel: ArenaXViewModel) {
    val appColors = LocalAppColors.current
    val currentUser by viewModel.currentUser.collectAsState()
    val filteredTournaments by viewModel.filteredTournaments.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val joinedTournamentIds = userRegistrations.map { it.tournamentId }.toSet()

    val searchQuery by viewModel.searchQuery.collectAsState()
    val modeFilter by viewModel.modeFilter.collectAsState()
    val feeFilter by viewModel.feeFilter.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()

    val isOrganizerOrAdmin = currentUser?.role == "ORGANIZER" || currentUser?.role == "ADMIN"

    Scaffold(
        floatingActionButton = {
            if (isOrganizerOrAdmin) {
                FloatingActionButton(
                    onClick = { viewModel.showCreateTournamentDialog.value = true },
                    containerColor = FireOrange,
                    contentColor = VoidBlack,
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
        // Search bar and filters are items inside the LazyColumn so they scroll away naturally with the list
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
                        placeholder = { Text("Search Free Fire tournaments, map...", color = appColors.textTertiary) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = FireOrange) },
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
                            focusedContainerColor = appColors.card,
                            unfocusedContainerColor = appColors.card,
                            focusedBorderColor = FireOrange,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode Filters row: ALL, SQUAD, DUO, SOLO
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
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Fee & Status filters row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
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

                        item {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "STATUS:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textTertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        items(listOf("ALL", "OPEN", "ONGOING", "COMPLETED")) { status ->
                            FilterChip(
                                label = status,
                                isSelected = statusFilter == status,
                                onClick = { viewModel.statusFilter.value = status }
                            )
                        }
                    }
                }
            }

            if (filteredTournaments.isEmpty()) {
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
                                text = "No Tournaments Found",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary
                                )
                            )
                            Text(
                                text = "Try adjusting your filters or search keywords.",
                                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary)
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredTournaments,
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
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) FireOrange else appColors.cardElevated)
            .border(1.dp, if (isSelected) FireOrange else appColors.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("filter_chip_$label")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = if (isSelected) VoidBlack else appColors.textSecondary,
                fontSize = 11.sp
            )
        )
    }
}
