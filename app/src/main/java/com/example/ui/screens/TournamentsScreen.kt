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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.TournamentCard
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.ArenaXViewModel

private data class TournamentCategoryTab(
    val statusValue: String,
    val label: String,
    val isMyMatches: Boolean,
    val icon: ImageVector,
    val testTag: String
)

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

    val featuredTournament = remember(displayedTournaments) {
        displayedTournaments.firstOrNull {
            it.status.equals("OPEN", ignoreCase = true) ||
                it.status.equals("REGISTRATION_OPEN", ignoreCase = true) ||
                it.status.equals("ONGOING", ignoreCase = true)
        } ?: displayedTournaments.firstOrNull()
    }
    val remainingTournaments = remember(displayedTournaments, featuredTournament) {
        if (featuredTournament == null) emptyList()
        else displayedTournaments.filter { it.id != featuredTournament.id }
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
            item(key = "discover_tournaments_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Figma Col 7: // Discover Tournaments Editorial Header
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "// ",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction,
                                fontSize = 22.sp
                            )
                        )
                        Text(
                            text = "Discover",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                fontSize = 22.sp
                            )
                        )
                    }
                    Text(
                        text = "Tournaments",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = appColors.primaryAction,
                            fontSize = 24.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Compete. Win. Earn.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.searchQuery.value = it },
                        placeholder = {
                            Text(
                                "Search competitive matches, map, mode...",
                                color = appColors.textTertiary,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = appColors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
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

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary Matches Categories (Icon-enhanced tabs matching Figma Col 7)
                    val categories = listOf(
                        TournamentCategoryTab("ALL", "All Matches", false, Icons.Default.EmojiEvents, "filter_chip_ALL"),
                        TournamentCategoryTab("OPEN", "Upcoming", false, Icons.Default.CalendarMonth, "filter_chip_OPEN"),
                        TournamentCategoryTab("ONGOING", "Live", false, Icons.Default.Sensors, "filter_chip_ONGOING"),
                        TournamentCategoryTab("ALL", "My Matches (${joinedTournamentIds.size})", true, Icons.Default.ConfirmationNumber, "filter_chip_MY_MATCHES"),
                        TournamentCategoryTab("COMPLETED", "Completed", false, Icons.Default.Verified, "filter_chip_COMPLETED")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(categories, key = { it.testTag }) { tab ->
                            val selected = if (tab.isMyMatches) {
                                myMatchesOnly
                            } else {
                                !myMatchesOnly && statusFilter == tab.statusValue
                            }
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        myMatchesOnly = tab.isMyMatches
                                        viewModel.statusFilter.value = tab.statusValue
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag(tab.testTag),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (selected) appColors.primaryAction else appColors.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) appColors.textPrimary else appColors.textSecondary,
                                            fontSize = 12.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (selected) 48.dp else 0.dp)
                                        .height(2.dp)
                                        .background(if (selected) appColors.primaryAction else Color.Transparent)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = appColors.divider)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode & Entry Fee Filters strip
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Filters",
                                tint = appColors.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        item {
                            Text(
                                text = "Mode:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textTertiary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        items(listOf("ALL" to "All", "SQUAD" to "Squad", "DUO" to "Duo", "SOLO" to "Solo")) { (modeKey, modeLabel) ->
                            FilterChip(
                                label = modeLabel,
                                isSelected = modeFilter == modeKey,
                                testTag = if (modeKey == "ALL") "filter_chip_mode_ALL" else "filter_chip_$modeKey",
                                onClick = { viewModel.modeFilter.value = modeKey }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Entry:",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textTertiary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        items(listOf("ALL" to "All", "FREE" to "Free", "PAID" to "Paid")) { (feeKey, feeLabel) ->
                            FilterChip(
                                label = feeLabel,
                                isSelected = feeFilter == feeKey,
                                testTag = if (feeKey == "ALL") "filter_chip_fee_ALL" else "filter_chip_$feeKey",
                                onClick = { viewModel.feeFilter.value = feeKey }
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
                featuredTournament?.let { featured ->
                    item(key = "section_featured_tournament_header") {
                        DiscoverSectionHeading(title = "Featured Tournament")
                    }
                    item(key = featured.id) {
                        TournamentCard(
                            tournament = featured,
                            isJoined = joinedTournamentIds.contains(featured.id),
                            onCardClick = { viewModel.selectedTournamentForDetail.value = featured },
                            onJoinClick = { viewModel.tournamentToJoin.value = featured },
                            isHeroCard = true
                        )
                    }
                }

                if (remainingTournaments.isNotEmpty()) {
                    item(key = "section_more_tournaments_header") {
                        Spacer(modifier = Modifier.height(4.dp))
                        DiscoverSectionHeading(title = "More Tournaments")
                    }
                    items(
                        items = remainingTournaments,
                        key = { it.id }
                    ) { tournament ->
                        TournamentCard(
                            tournament = tournament,
                            isJoined = joinedTournamentIds.contains(tournament.id),
                            onCardClick = { viewModel.selectedTournamentForDetail.value = tournament },
                            onJoinClick = { viewModel.tournamentToJoin.value = tournament },
                            isHeroCard = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSectionHeading(title: String) {
    val appColors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "// ",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                color = appColors.primaryAction,
                fontSize = 16.sp
            )
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary,
                fontSize = 16.sp
            )
        )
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
            .padding(horizontal = 11.dp, vertical = 5.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) Color.White else appColors.textSecondary,
                fontSize = 11.sp
            ),
            maxLines = 1
        )
    }
}
