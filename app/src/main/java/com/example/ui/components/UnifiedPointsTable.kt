package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusSuccess
import com.example.util.EsportsScoringEngine
import com.example.util.UnifiedStandingRow

private val SilverMedal = Color(0xFFC0C0C0)
private val BronzeMedal = Color(0xFFCD7F32)
private val EsportsPanelBg = Color(0xFF141820)
private val EsportsHeaderBg = Color(0xFF1A202B)
private val EsportsSubtleBorder = Color(0xFF252D3B)
private val EsportsAccentBlue = Color(0xFF168FF0)

/**
 * Shared Responsive Esports Points Table Component.
 *
 * Used identically across ALL modes (BR Solo/Duo/Squad, CS Solo/Duo/Squad)
 * for both standard tournaments and multi-match championships.
 *
 * Includes Overall + Match 1..N tabs, 5-tier tie-breaker ranking, medal rank badges,
 * and Team Name + Member IGNs display for Duo/Squad vs IGN display for Solo.
 */
@Composable
fun UnifiedEsportsPointsTable(
    tournament: TournamentEntity,
    matches: List<TournamentMatchEntity>,
    results: List<TournamentResultEntity>,
    registrations: List<RegistrationEntity> = emptyList(),
    teams: List<TeamEntity> = emptyList(),
    teamMembers: List<TeamMemberEntity> = emptyList(),
    initialMatchIndex: Int = 0, // 0 = Overall, 1..N = Match #
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val sortedMatches = remember(matches, tournament.id) {
        matches
            .filter { it.tournamentId == tournament.id && !it.status.equals("CANCELLED", ignoreCase = true) }
            .sortedBy { it.matchNumber }
    }
    var selectedTabIndex by rememberSaveable(tournament.id, initialMatchIndex) {
        mutableIntStateOf(initialMatchIndex.coerceAtLeast(0))
    }

    val safeTabIndex = if (selectedTabIndex > sortedMatches.size) 0 else selectedTabIndex
    val selectedMatch = if (safeTabIndex in 1..sortedMatches.size) {
        sortedMatches[safeTabIndex - 1]
    } else {
        null
    }

    val canonicalMode = remember(tournament.mode, tournament.format) {
        EsportsScoringEngine.resolveCanonicalMode(tournament.mode, tournament.format)
    }

    val standings = remember(
        tournament.mode,
        tournament.format,
        results,
        sortedMatches,
        registrations,
        teams,
        teamMembers,
        selectedMatch?.id
    ) {
        EsportsScoringEngine.computeStandings(
            tournamentMode = tournament.mode,
            tournamentFormat = tournament.format,
            results = results,
            matches = sortedMatches,
            registrations = registrations,
            teams = teams,
            teamMembers = teamMembers,
            filterMatchId = selectedMatch?.id
        )
    }

    val tabLabels = remember(sortedMatches) {
        listOf("Overall") + sortedMatches.map { "Match ${it.matchNumber}" }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_points_table_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EsportsPanelBg),
        border = BorderStroke(1.dp, EsportsSubtleBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(EsportsAccentBlue.copy(alpha = 0.16f))
                            .border(1.dp, EsportsAccentBlue.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Leaderboard,
                            contentDescription = "Points Table",
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "OFFICIAL ESPORTS POINTS TABLE",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "${canonicalMode.displayLabel} • ${if (canonicalMode.isTeamMode) "Team Standings" else "Solo Standings"}",
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        )
                    }
                }

                Surface(
                    color = EsportsAccentBlue.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, EsportsAccentBlue.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = if (selectedMatch == null) "OVERALL" else "MATCH #${selectedMatch.matchNumber}",
                        color = ElectricCyan,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.5.sp,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (tabLabels.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier.testTag("points_table_match_tabs")
                ) {
                    itemsIndexed(tabLabels) { idx, label ->
                        val isSelected = safeTabIndex == idx
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTabIndex = idx },
                            shape = RoundedCornerShape(10.dp),
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EsportsAccentBlue,
                                selectedLabelColor = Color.White,
                                containerColor = EsportsHeaderBg,
                                labelColor = Color(0xFFAEB9CC)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = EsportsSubtleBorder,
                                selectedBorderColor = EsportsAccentBlue
                            ),
                            modifier = Modifier.testTag("points_tab_${label.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (standings.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, EsportsSubtleBorder, RoundedCornerShape(10.dp))
                ) {
                    // Consistent Header Row even in Empty State (matches Figma Col 1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EsportsHeaderBg)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#",
                            color = Color(0xFF8C97AB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(28.dp)
                        )
                        Text(
                            text = if (canonicalMode.isTeamMode) "Team / Player" else "Player IGN",
                            color = Color(0xFF8C97AB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Kills",
                            color = Color(0xFF8C97AB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(44.dp)
                        )
                        Text(
                            text = "Placement",
                            color = Color(0xFF8C97AB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(66.dp)
                        )
                        Text(
                            text = "Total",
                            color = Color(0xFF8C97AB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(42.dp)
                        )
                    }
                    HorizontalDivider(color = EsportsSubtleBorder, thickness = 0.8.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFF7D8AA1),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (selectedMatch == null) {
                                "Points table standings will update as soon as match results are verified."
                            } else {
                                "Results for Match ${selectedMatch.matchNumber} have not been verified yet."
                            },
                            color = appColors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val horizontalScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, EsportsSubtleBorder, RoundedCornerShape(10.dp))
                        .horizontalScroll(horizontalScroll)
                ) {
                    // Header Row (matches Figma Col 2)
                    Row(
                        modifier = Modifier
                            .background(EsportsHeaderBg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderCell("#", width = 44.dp, align = TextAlign.Center)
                        HeaderCell(
                            text = if (canonicalMode.isTeamMode) "TEAM" else "PLAYER IGN",
                            width = 172.dp,
                            align = TextAlign.Start
                        )
                        HeaderCell("M", width = 32.dp, align = TextAlign.Center)
                        HeaderCell(
                            text = if (canonicalMode.isClashSquad) "WINS" else "BOOYAH",
                            width = 54.dp,
                            align = TextAlign.Center
                        )
                        HeaderCell("KILLS", width = 46.dp, align = TextAlign.Center)
                        HeaderCell("PLACE PTS", width = 66.dp, align = TextAlign.Center)
                        HeaderCell("TOTAL PTS", width = 68.dp, align = TextAlign.Center, highlight = true)
                        HeaderCell("REWARD", width = 78.dp, align = TextAlign.End)
                    }

                    HorizontalDivider(color = EsportsSubtleBorder, thickness = 1.dp)

                    standings.forEachIndexed { index, row ->
                        UnifiedStandingTableRow(row = row, isAlt = index % 2 == 1)
                        if (index < standings.lastIndex) {
                            HorizontalDivider(color = EsportsSubtleBorder.copy(alpha = 0.65f), thickness = 0.6.dp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedMatch == null) {
                            "✓ Overall standings verified • 5-Tier Tie-Breaker active"
                        } else {
                            "✓ Results verified for Match ${selectedMatch.matchNumber}"
                        },
                        color = Color(0xFF93A3BE),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Tie-Breaker: Total Pts → Booyah/Wins → Place Pts → Kills → Latest Match Best Rank",
                    color = Color(0xFF6E7D96),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign,
    highlight: Boolean = false
) {
    Text(
        text = text,
        color = if (highlight) ElectricCyan else Color(0xFF8C9AB0),
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun UnifiedStandingTableRow(
    row: UnifiedStandingRow,
    isAlt: Boolean
) {
    val rankColor = when (row.rank) {
        1 -> BooyahGold
        2 -> SilverMedal
        3 -> BronzeMedal
        else -> Color(0xFF9CB0D1)
    }
    val rowBg = when {
        row.rank == 1 -> BooyahGold.copy(alpha = 0.06f)
        isAlt -> Color(0xFF171C26)
        else -> EsportsPanelBg
    }

    Row(
        modifier = Modifier
            .background(rowBg)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("points_row_${row.rank}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rank Medal Badge (rounded square for Top 3 matching Figma Col 2)
        Box(
            modifier = Modifier.width(44.dp),
            contentAlignment = Alignment.Center
        ) {
            if (row.rank <= 3) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(rankColor.copy(alpha = 0.22f))
                        .border(1.dp, rankColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${row.rank}",
                        color = rankColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            } else {
                Text(
                    text = "${row.rank}",
                    color = Color(0xFF99A8C2),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Team / Player Identity (+ member IGNs underneath for Duo/Squad)
        Column(
            modifier = Modifier
                .width(172.dp)
                .padding(end = 6.dp)
        ) {
            Text(
                text = row.displayTitle,
                color = if (row.rank == 1) BooyahGold else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.isTeamMode && row.memberIgnsSubtitle.isNotBlank()) {
                Text(
                    text = row.memberIgnsSubtitle,
                    color = Color(0xFF8AA0C4),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        MetricCell(row.matchesPlayed.toString(), width = 32.dp)
        MetricCell(
            text = row.booyahWins.toString(),
            width = 54.dp,
            color = if (row.booyahWins > 0) BooyahGold else Color(0xFFD5E1F5),
            bold = row.booyahWins > 0
        )
        MetricCell(row.totalKills.toString(), width = 46.dp)
        MetricCell(row.placementPoints.toString(), width = 66.dp)
        MetricCell(
            text = row.totalPoints.toString(),
            width = 68.dp,
            color = ElectricCyan,
            bold = true
        )
        val rewardAc = kotlin.math.round(row.totalPrizeWonInr).toInt()
        Text(
            text = if (rewardAc > 0) "$rewardAc AC" else "—",
            color = if (rewardAc > 0) BooyahGold else Color(0xFF6B7991),
            fontSize = 11.sp,
            fontWeight = if (rewardAc > 0) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(78.dp)
        )
    }
}

@Composable
private fun MetricCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color = Color(0xFFE6EEF9),
    bold: Boolean = false
) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.Black else FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}
