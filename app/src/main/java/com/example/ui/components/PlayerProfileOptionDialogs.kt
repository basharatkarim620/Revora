package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.RegistrationEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserNotificationEntity
import com.example.data.local.WalletLedgerEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.VoidBlack
import com.example.util.DateTimeUtils

data class ComputedPlayerStats(
    val matchesJoined: Int,
    val completedMatches: Int,
    val winsCount: Int,
    val topFinishesCount: Int,
    val totalKills: Int,
    val totalAcWon: Int,
    val totalEntryAcSpent: Int,
    val winRatePercent: Int
)

data class LeaderboardRow(
    val playerOrTeamName: String,
    val matchesPlayed: Int,
    val wins: Int,
    val totalKills: Int,
    val totalAcWon: Int,
    val totalRp: Int = 0,
    val rankLabel: String = "Unranked"
)

fun calculateRealPlayerStats(
    user: UserEntity,
    registrations: List<RegistrationEntity>,
    results: List<TournamentResultEntity>,
    tournaments: List<TournamentEntity>,
    ledger: List<WalletLedgerEntity>
): ComputedPlayerStats {
    val confirmedRegs = registrations.filter {
        it.userId == user.id && !it.status.equals("CANCELLED", ignoreCase = true)
    }
    val tournamentById = tournaments.associateBy { it.id }
    val completedRegCount = confirmedRegs.count { reg ->
        val t = tournamentById[reg.tournamentId]
        t?.status.equals("COMPLETED", ignoreCase = true) || t?.status.equals("FINISHED", ignoreCase = true)
    }

    val playerNames = buildSet {
        if (user.freeFireIgn.isNotBlank()) add(user.freeFireIgn.trim().lowercase())
        if (user.username.isNotBlank()) add(user.username.trim().lowercase())
        if (user.fullName.isNotBlank()) add(user.fullName.trim().lowercase())
        if (user.teamName.isNotBlank()) add(user.teamName.trim().lowercase())
        confirmedRegs.forEach { r ->
            if (r.playerIgn.isNotBlank()) add(r.playerIgn.trim().lowercase())
            if (r.teamName.isNotBlank()) add(r.teamName.trim().lowercase())
        }
    }

    val matchedResults = results.filter { res ->
        res.teamOrPlayerName.trim().lowercase() in playerNames
    }

    val winsFromResults = matchedResults.count { it.rank == 1 }
    val top3FromResults = matchedResults.count { it.rank in 1..3 }
    val killsFromResults = matchedResults.sumOf { it.kills }
    val acFromResults = matchedResults.sumOf { kotlin.math.round(it.prizeWon).toInt() }

    val acFromLedger = ledger
        .filter {
            it.userId == user.id &&
                it.direction.equals("CREDIT", ignoreCase = true) &&
                it.status.equals("COMPLETED", ignoreCase = true) &&
                (it.transactionType.contains("PRIZE", ignoreCase = true) ||
                    it.transactionType.contains("REWARD", ignoreCase = true) ||
                    it.transactionType.contains("KILL", ignoreCase = true))
        }
        .sumOf { it.amount }

    val entrySpentFromLedger = ledger
        .filter {
            it.userId == user.id &&
                it.direction.equals("DEBIT", ignoreCase = true) &&
                it.status.equals("COMPLETED", ignoreCase = true) &&
                it.transactionType.contains("ENTRY", ignoreCase = true)
        }
        .sumOf { it.amount }

    val entrySpentFromRegs = confirmedRegs.sumOf { reg ->
        val feeInr = tournamentById[reg.tournamentId]?.entryFee ?: 0.0
        kotlin.math.round(feeInr).toInt()
    }

    val totalJoined = maxOf(user.totalMatches, confirmedRegs.size, matchedResults.size)
    val totalCompleted = maxOf(completedRegCount, matchedResults.size)
    val totalWins = maxOf(user.booyahCount, winsFromResults)
    val totalTopFinishes = maxOf(totalWins, top3FromResults)
    val totalKills = maxOf(user.totalKills, killsFromResults)
    val totalAcWon = maxOf(acFromLedger, acFromResults)
    val totalEntrySpent = maxOf(entrySpentFromLedger, entrySpentFromRegs)
    val denom = if (totalJoined > 0) totalJoined else 0
    val winRate = if (denom > 0) ((totalWins.toDouble() / denom.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0

    return ComputedPlayerStats(
        matchesJoined = totalJoined,
        completedMatches = totalCompleted,
        winsCount = totalWins,
        topFinishesCount = totalTopFinishes,
        totalKills = totalKills,
        totalAcWon = totalAcWon,
        totalEntryAcSpent = totalEntrySpent,
        winRatePercent = winRate
    )
}

fun buildLeaderboardRows(
    results: List<TournamentResultEntity>,
    tournaments: List<TournamentEntity>,
    periodFilter: String,
    nowMillis: Long = System.currentTimeMillis(),
    tierConfigs: List<com.example.util.RankTierConfigDto> = com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS
): List<LeaderboardRow> {
    val tournamentTimeById = tournaments.associate { it.id to it.matchTimeMillis }
    val cutoffMillis = when (periodFilter.uppercase()) {
        "WEEKLY" -> nowMillis - 7L * 24L * 60L * 60L * 1000L
        "MONTHLY" -> nowMillis - 30L * 24L * 60L * 60L * 1000L
        else -> 0L
    }

    val filtered = results.filter { r ->
        val name = r.teamOrPlayerName.trim()
        if (name.isBlank()) return@filter false
        if (!r.verificationStatus.equals("VERIFIED", ignoreCase = true)) return@filter false
        if (cutoffMillis <= 0L) true
        else {
            val matchMillis = tournamentTimeById[r.tournamentId] ?: nowMillis
            matchMillis >= cutoffMillis
        }
    }

    return filtered
        .groupBy { r ->
            r.resolvedUserId.takeIf { it.isNotBlank() }?.lowercase() ?: r.teamOrPlayerName.trim()
        }
        .map { (_, rows) ->
            val displayName = rows.lastOrNull()?.teamOrPlayerName?.trim().orEmpty()
                .ifBlank { rows.first().teamOrPlayerName.trim() }
            val dedupedRows = rows.distinctBy { it.tournamentId }
            var earnedRp = 0
            dedupedRows.sortedBy { tournamentTimeById[it.tournamentId] ?: 0L }.forEach { r ->
                val tier = com.example.util.RevoraRankedEngine.resolveTierForStats(earnedRp, 0, tierConfigs)
                val delta = com.example.util.RevoraRankedEngine.calculateVerifiedMatchRpDelta(
                    currentTier = tier,
                    placementRank = r.rank,
                    verifiedKills = r.kills
                )
                earnedRp = (earnedRp + delta).coerceAtLeast(0)
            }
            val resolvedUid = dedupedRows.firstNotNullOfOrNull { it.resolvedUserId.takeIf { uid -> uid.isNotBlank() } }
            val cachedProfile = resolvedUid?.let { uid ->
                com.example.data.remote.SupabaseConfig.getUserRankedProfile(userId = uid)
            }?.takeUnless { it.isUnranked }
            val isAllTime = periodFilter.equals("ALL_TIME", ignoreCase = true) || periodFilter.equals("All-Time", ignoreCase = true)
            val resolvedRp = if (isAllTime && cachedProfile != null) {
                cachedProfile.careerRp
            } else {
                earnedRp
            }
            val resolvedRankLabel = cachedProfile?.formattedCareerRank ?: "Unranked"
            LeaderboardRow(
                playerOrTeamName = displayName,
                matchesPlayed = dedupedRows.size,
                wins = dedupedRows.count { it.rank == 1 },
                totalKills = dedupedRows.sumOf { it.kills },
                totalAcWon = dedupedRows.sumOf { kotlin.math.round(it.prizeWon).toInt() },
                totalRp = resolvedRp,
                rankLabel = resolvedRankLabel
            )
        }
        .sortedWith(
            compareByDescending<LeaderboardRow> { it.totalRp }
                .thenByDescending { it.totalAcWon }
                .thenByDescending { it.wins }
                .thenByDescending { it.totalKills }
                .thenBy { it.playerOrTeamName.lowercase() }
        )
}

@Composable
fun PlayerProfileOptionsCard(
    unreadNotificationCount: Int,
    announcementCount: Int,
    onOpenStatistics: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenImportantNotice: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenContact: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit
) {
    val appColors = LocalAppColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_player_profile_options"),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "PLAYER HUB & SUPPORT",
                fontWeight = FontWeight.Black,
                color = appColors.textPrimary,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            ProfileMenuOptionRow(
                icon = Icons.Default.BarChart,
                iconTint = FireOrange,
                title = "My Statistics",
                subtitle = "Matches joined, kills, win rate & Revora Coins earned",
                tag = "btn_profile_my_statistics",
                onClick = onOpenStatistics
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.EmojiEvents,
                iconTint = BooyahGold,
                title = "Leaderboard",
                subtitle = "Weekly, Monthly & All-Time verified tournament rankings",
                tag = "btn_profile_leaderboard",
                onClick = onOpenLeaderboard
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.Notifications,
                iconTint = ElectricCyan,
                title = "Notifications",
                subtitle = "Room releases, match reminders, deposits & rewards",
                badgeText = if (unreadNotificationCount > 0) "$unreadNotificationCount NEW" else null,
                tag = "btn_profile_notifications",
                onClick = onOpenNotifications
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.Campaign,
                iconTint = FlameYellow,
                title = "Important Notice",
                subtitle = "Official platform announcements & rule updates",
                badgeText = if (announcementCount > 0) "$announcementCount" else null,
                tag = "btn_profile_important_notice",
                onClick = onOpenImportantNotice
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                iconTint = NeonGreen,
                title = "FAQ",
                subtitle = "How tournaments, custom rooms, wallet & payouts work",
                tag = "btn_profile_faq",
                onClick = onOpenFaq
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.Info,
                iconTint = ElectricCyan,
                title = "About Revora",
                subtitle = "Platform overview, version & fair-play commitment",
                tag = "btn_profile_about",
                onClick = onOpenAbout
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.SupportAgent,
                iconTint = FireOrange,
                title = "Contact & Social Links",
                subtitle = "24x7 Support Desk & official community channels",
                tag = "btn_profile_contact",
                onClick = onOpenContact
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.PrivacyTip,
                iconTint = appColors.textSecondary,
                title = "Privacy Policy",
                subtitle = "How your account, game UID & wallet records are protected",
                tag = "btn_profile_privacy_policy",
                onClick = onOpenPrivacyPolicy
            )
            HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))

            ProfileMenuOptionRow(
                icon = Icons.Default.Description,
                iconTint = appColors.textSecondary,
                title = "Terms & Conditions",
                subtitle = "Tournament rules, wallet terms & fair play obligations",
                tag = "btn_profile_terms",
                onClick = onOpenTerms
            )
        }
    }
}

@Composable
private fun ProfileMenuOptionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    tag: String,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary,
                    fontSize = 13.sp
                )
                Text(
                    text = subtitle,
                    color = appColors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(FireOrange.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = FireOrange,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = appColors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun PlayerStatisticsDialog(
    user: UserEntity,
    stats: ComputedPlayerStats,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_player_statistics"),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "MY TOURNAMENT STATISTICS",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${user.freeFireIgn.ifBlank { user.fullName }} • UID: ${user.freeFireUid.ifBlank { "Unset" }}",
                            color = FireOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Matches Joined",
                        value = "${stats.matchesJoined}",
                        valueColor = appColors.textPrimary
                    )
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Completed",
                        value = "${stats.completedMatches}",
                        valueColor = ElectricCyan
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "#1 Wins",
                        value = "${stats.winsCount}",
                        valueColor = BooyahGold
                    )
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Top 3 Finishes",
                        value = "${stats.topFinishesCount}",
                        valueColor = StatusSuccess
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Total Kills",
                        value = "${stats.totalKills}",
                        valueColor = FireOrange
                    )
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Win Rate",
                        value = "${stats.winRatePercent}%",
                        valueColor = NeonGreen
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Total Coins Won",
                        value = "${stats.totalAcWon} Coins",
                        valueColor = FlameYellow
                    )
                    StatMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Entry Fees Spent",
                        value = "${stats.totalEntryAcSpent} Coins",
                        valueColor = appColors.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_close_statistics_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    valueColor: Color
) {
    val appColors = LocalAppColors.current
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontWeight = FontWeight.Black,
                color = valueColor,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = appColors.textSecondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun LeaderboardDialog(
    results: List<TournamentResultEntity>,
    tournaments: List<TournamentEntity>,
    onDismiss: () -> Unit,
    tierConfigs: List<com.example.util.RankTierConfigDto> = com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS
) {
    val appColors = LocalAppColors.current
    var selectedTab by remember { mutableIntStateOf(2) } // 0: Weekly, 1: Monthly, 2: All-Time
    val periods = listOf("WEEKLY", "MONTHLY", "ALL_TIME")
    val rankedRegistryVer by com.example.data.remote.SupabaseConfig.rankedRegistryVersion.collectAsState()
    val rows = remember(results, tournaments, selectedTab, tierConfigs, rankedRegistryVer) {
        buildLeaderboardRows(results, tournaments, periods[selectedTab], tierConfigs = tierConfigs)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_leaderboard"),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "REVORA LEADERBOARD",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Verified rankings from official match results",
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = appColors.cardElevated,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = FireOrange,
                            height = 2.5.dp
                        )
                    },
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                ) {
                    listOf("Weekly" to "tab_leaderboard_weekly", "Monthly" to "tab_leaderboard_monthly", "All-Time" to "tab_leaderboard_alltime")
                        .forEachIndexed { index, (label, tag) ->
                            Tab(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                text = {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedTab == index) FireOrange else appColors.textSecondary
                                    )
                                },
                                modifier = Modifier.testTag(tag)
                            )
                        }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (rows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No verified tournament results recorded for this period yet.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(rows) { index, row ->
                            val rank = index + 1
                            val rankColor = when (rank) {
                                1 -> BooyahGold
                                2 -> ElectricCyan
                                3 -> FireOrange
                                else -> appColors.textSecondary
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, if (rank <= 3) rankColor.copy(alpha = 0.5f) else appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(rankColor.copy(alpha = 0.18f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "#$rank",
                                                fontWeight = FontWeight.Black,
                                                color = rankColor,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "${row.playerOrTeamName} • ${row.rankLabel}",
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "${row.totalRp} RP • ${row.matchesPlayed} Match(es) • ${row.wins} #1 Win(s) • ${row.totalKills} Kills",
                                                color = appColors.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                        Text(
                                            text = "${row.totalRp} RP",
                                            fontWeight = FontWeight.Black,
                                            color = FlameYellow,
                                            fontSize = 12.sp
                                        )
                                        if (row.totalAcWon > 0) {
                                            Text(
                                                text = "${row.totalAcWon} Coins",
                                                fontWeight = FontWeight.SemiBold,
                                                color = appColors.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_close_leaderboard_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun ImportantNoticesDialog(
    notifications: List<UserNotificationEntity>,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    val notices = remember(notifications) {
        val explicit = notifications.filter {
            it.notificationType.contains("ANNOUNCEMENT", ignoreCase = true) ||
                it.notificationType.contains("SYSTEM", ignoreCase = true) ||
                it.notificationType.contains("NOTICE", ignoreCase = true)
        }
        explicit.ifEmpty { notifications.take(15) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_important_notices"),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "IMPORTANT NOTICES & ANNOUNCEMENTS",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Official broadcasts from Revora Administration",
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (notices.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No official announcements published yet.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notices) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, FlameYellow.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = DateTimeUtils.formatTimeIST(item.createdAt),
                                            color = appColors.textTertiary,
                                            fontSize = 9.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.body,
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_close_notices_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun AdminBroadcastAnnouncementCard(
    onBroadcast: (title: String, body: String, destination: String) -> Unit,
    onSendTargetedPush: ((title: String, body: String, destination: String, targetUserIds: List<String>) -> Unit)? = null
) {
    val appColors = LocalAppColors.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("home") }
    var audienceMode by remember { mutableStateOf("ALL") } // ALL or SELECTED
    var targetUsersInput by remember { mutableStateOf("") }
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_admin_broadcast_announcement"),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .imePadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "ADMIN: PUSH NOTIFICATION MANAGEMENT",
                            fontWeight = FontWeight.Black,
                            color = ElectricCyan,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Send push notifications via FCM to All Users or Selected Users",
                            color = appColors.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
                OutlinedButton(
                    onClick = { isExpanded = !isExpanded },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isExpanded) FireOrange else appColors.border),
                    modifier = Modifier.testTag("btn_toggle_broadcast_card")
                ) {
                    Text(
                        text = if (isExpanded) "HIDE" else "COMPOSE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isExpanded) FireOrange else appColors.textSecondary
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All Users", "SELECTED" to "Selected Users").forEach { (modeKey, modeLabel) ->
                        val selected = audienceMode == modeKey
                        FilterChip(
                            selected = selected,
                            onClick = { audienceMode = modeKey },
                            label = { Text(modeLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = appColors.primaryAction,
                                selectedLabelColor = Color.White,
                                containerColor = appColors.cardElevated,
                                labelColor = appColors.textSecondary
                            ),
                            modifier = Modifier.testTag("chip_push_target_${modeKey.lowercase()}")
                        )
                    }
                }
                if (audienceMode == "SELECTED") {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = targetUsersInput,
                        onValueChange = { targetUsersInput = it },
                        label = { Text("Recipient User IDs or IGNs (comma-separated)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_push_target_users"),
                        singleLine = true
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Notification Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_broadcast_title"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    ),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Notification Message") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_broadcast_body"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("home" to "Home", "tournaments" to "Tournaments", "wallet" to "Wallet", "chat" to "Chat").forEach { (dest, label) ->
                        val selected = destination == dest
                        FilterChip(
                            selected = selected,
                            onClick = { destination = dest },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan,
                                selectedLabelColor = VoidBlack,
                                containerColor = appColors.cardElevated,
                                labelColor = appColors.textSecondary
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            val targets = if (audienceMode == "SELECTED") {
                                targetUsersInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            } else {
                                emptyList()
                            }
                            if (audienceMode == "SELECTED" && onSendTargetedPush != null && targets.isNotEmpty()) {
                                onSendTargetedPush(title.trim(), body.trim(), destination, targets)
                            } else {
                                onBroadcast(title.trim(), body.trim(), destination)
                            }
                            title = ""
                            body = ""
                            targetUsersInput = ""
                            isExpanded = false
                        }
                    },
                    enabled = title.isNotBlank() && body.isNotBlank() && (audienceMode == "ALL" || targetUsersInput.isNotBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("btn_send_broadcast"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text(
                        text = if (audienceMode == "SELECTED") "SEND TO SELECTED USERS" else "SEND PUSH TO ALL USERS",
                        fontWeight = FontWeight.Black,
                        color = VoidBlack,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun RevoraFaqDialog(onDismiss: () -> Unit) {
    val faqs = listOf(
        "How do I register and log in?" to "Create a Revora account using your email address, password, Player IGN, Game UID, and 10-digit mobile number. Your profile and wallet sync automatically whenever you log in.",
        "How do I join a tournament?" to "Open the Tournaments tab, select an open tournament, verify your IGN/UID or squad roster, and confirm entry using your Revora Coins balance.",
        "Where do I find the Custom Room ID and Password?" to "Once the organizer publishes the room credentials before match start, open My Games or tap 'View Room ID & Password' on your registered tournament card. Only confirmed registered players can view room credentials.",
        "How are Match Results and Rewards calculated?" to "Organizers record official rank placements and kill counts after each match. Per-kill bounties and placement prizes are credited directly to your Revora Coins wallet ledger.",
        "What are Revora Coins?" to "Revora Coins are Revora's in-app tournament balance (rate: ₹1 = 1 Revora Coin (AC)). You use Coins to pay tournament entry fees and receive tournament rewards in Coins.",
        "How do Deposits and Withdrawals work?" to "To add Coins, scan the official Admin UPI QR or pay to the configured Admin UPI ID and submit your 12-digit UTR number for admin verification. To withdraw, enter your receiving UPI ID and Coins amount; reserved coins are sent via UPI after admin review.",
        "What happens if a tournament or match is cancelled?" to "If an organizer or admin cancels a tournament, all confirmed participants automatically receive a 100% entry fee refund to their Revora wallet.",
        "How do I contact Support?" to "Open the Chat & Support tab and switch to Support Desk to create a ticket for payment verification, room issues, or fair-play reports."
    )
    InfoListDialog(
        title = "FREQUENTLY ASKED QUESTIONS",
        subtitle = "Everything you need to know about competing on Revora",
        items = faqs,
        tag = "dialog_faq",
        onDismiss = onDismiss
    )
}

@Composable
fun AboutRevoraDialog(onDismiss: () -> Unit) {
    val appVersion = com.example.BuildConfig.VERSION_NAME
    val sections = listOf(
        "Revora Esports Platform (v$appVersion)" to "Revora v$appVersion is a competitive esports tournament & custom-room management application built for solo players, duos, and organized esports squads.",
        "Complete Squad & Tournament Ecosystem" to "Create and manage verified squads with Vice-Captains, leadership transfer confirmation, locked tournament rosters, squad invitations in chat, and Instagram-style Seen messages.",
        "Verified Custom Rooms & Squads" to "Organizers schedule multi-match tournaments, manage slot capacity, release confidential custom room credentials to confirmed players, and publish verified match standings.",
        "Transparent Revora Wallet Ledger" to "Every deposit, tournament entry deduction, refund, per-kill bounty, placement prize, and withdrawal request is recorded with an auditable ledger reference.",
        "Fair Play & Manual Verification" to "Tournament results and manual UPI transactions are reviewed by authorized staff to protect competitive integrity."
    )
    InfoListDialog(
        title = "ABOUT REVORA • v$appVersion",
        subtitle = "Revora Version $appVersion • Find tournaments. Build your squad. Compete to win.",
        items = sections,
        tag = "dialog_about_revora",
        onDismiss = onDismiss
    )
}

@Composable
fun ContactAndSocialDialog(
    walletSettings: com.example.data.local.WalletSettingsEntity? = null,
    onOpenSupportDesk: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appColors = LocalAppColors.current
    val supportEmail = walletSettings?.supportEmail?.trim().orEmpty()
    val whatsappUrl = walletSettings?.whatsappUrl?.trim().orEmpty()
    val telegramUrl = walletSettings?.telegramUrl?.trim().orEmpty()
    val instagramUrl = walletSettings?.instagramUrl?.trim().orEmpty()
    val youtubeUrl = walletSettings?.youtubeUrl?.trim().orEmpty()

    val configuredLinks = buildList {
        if (supportEmail.isNotBlank()) add(Triple("Email Support", supportEmail, "mailto:$supportEmail"))
        if (whatsappUrl.isNotBlank()) add(Triple("WhatsApp Official", whatsappUrl, whatsappUrl))
        if (telegramUrl.isNotBlank()) add(Triple("Telegram Channel", telegramUrl, telegramUrl))
        if (instagramUrl.isNotBlank()) add(Triple("Instagram Official", instagramUrl, instagramUrl))
        if (youtubeUrl.isNotBlank()) add(Triple("YouTube Live Streams", youtubeUrl, youtubeUrl))
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_contact_social"),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "CONTACT & SUPPORT CHANNELS",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "For deposit UTR checks, withdrawal status, room access issues, or organizer accreditation, reach our staff directly through the in-app Support Desk.",
                    color = appColors.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        onDismiss()
                        onOpenSupportDesk()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("btn_contact_open_support_desk"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("OPEN IN-APP SUPPORT DESK", fontWeight = FontWeight.Black, color = Color.White, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Official Promotional & Social Links",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (configuredLinks.isEmpty()) {
                            Text(
                                text = "Official WhatsApp, Telegram, and YouTube tournament streams are linked directly from active Home Screen promotional banners when published by Revora staff.",
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        } else {
                            configuredLinks.forEachIndexed { idx, (label, displayValue, targetUri) ->
                                if (idx > 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val action = if (targetUri.startsWith("mailto:")) {
                                                android.content.Intent.ACTION_SENDTO
                                            } else {
                                                android.content.Intent.ACTION_VIEW
                                            }
                                            val intent = android.content.Intent(action, android.net.Uri.parse(targetUri)).apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_contact_link_${label.lowercase().replace(" ", "_")}"),
                                    border = BorderStroke(1.dp, FireOrange.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = label,
                                            fontWeight = FontWeight.Bold,
                                            color = FireOrange,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = displayValue,
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Bold, color = appColors.textSecondary)
                }
            }
        }
    }
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val sections = listOf(
        "1. Account & Gaming Identity Data" to "We collect your email address, full name, username, Player IGN, Game UID, preferred game mode, squad name, and mobile number to manage tournament registrations and verify match participation.",
        "2. Wallet & Transaction Records" to "Deposit UTR numbers, payer/receiving UPI IDs, optional payment screenshot proofs, and Revora Coins ledger entries are stored securely to verify payments, process withdrawals, and maintain an auditable balance history.",
        "3. User-Generated Content & Support" to "Global community chat messages, squad rosters, and support ticket conversations are stored to facilitate team coordination and customer support.",
        "4. Push Notifications & Device Tokens" to "When you sign in, Revora registers your Firebase Cloud Messaging (FCM) device token so we can deliver custom room credentials, match reminders, deposit/withdrawal updates, and official announcements. Your device token is automatically deactivated when you log out.",
        "5. Infrastructure & Data Security" to "Revora uses Supabase (PostgreSQL with Row-Level Security and Storage access controls) and Firebase Cloud Messaging. Private deposit proofs and confidential room passwords are protected by strict server-side authorization policies.",
        "6. Account & Data Deletion Rights" to "You may request permanent deletion of your Revora account and personal data at any time directly from Profile -> 'Delete Account & Personal Data' or by contacting Support."
    )
    InfoListDialog(
        title = "PRIVACY POLICY",
        subtitle = "How Revora collects, uses, and protects your data",
        items = sections,
        tag = "dialog_privacy_policy",
        onDismiss = onDismiss
    )
}

@Composable
fun TermsAndConditionsDialog(onDismiss: () -> Unit) {
    val sections = listOf(
        "1. Eligibility & Account Accuracy" to "You must provide your accurate Player IGN, Game UID, and contact mobile number. Joining a custom room with an unregistered UID or sharing confidential room credentials with non-registered players may result in disqualification without refund.",
        "2. Tournament Rules & Fair Play" to "Use of third-party scripts, hacks, emulators (unless explicitly permitted by tournament rules), or teaming across opposing squads is strictly prohibited. Organizer and Admin rulings on match results are final.",
        "3. Revora Coins, Deposits & Withdrawals" to "Deposits submitted via manual UPI require a valid bank UTR and are credited after admin verification. Duplicate or falsified UTR submissions will be rejected. Withdrawals reserve Coins immediately and are paid out to your specified UPI ID after verification.",
        "4. Cancellations & Refunds" to "Entry fees are non-refundable once a slot is confirmed, except when a tournament or match is officially cancelled by the organizer/admin or approved via a verified refund request.",
        "5. Dispute Handling" to "Any disputes regarding match rankings, per-kill rewards, or wallet transactions must be submitted through the in-app Support Desk with supporting details."
    )
    InfoListDialog(
        title = "TERMS & CONDITIONS",
        subtitle = "Revora Fair Play Policy & Esports Terms of Service",
        items = sections,
        tag = "dialog_terms_conditions",
        onDismiss = onDismiss
    )
}

@Composable
private fun InfoListDialog(
    title: String,
    subtitle: String,
    items: List<Pair<String, String>>,
    tag: String,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag(tag),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = subtitle,
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { (heading, body) ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = heading,
                                    fontWeight = FontWeight.Bold,
                                    color = FireOrange,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = body,
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun PublicPlayerProfileDialog(
    user: com.example.data.remote.dto.UserDto?,
    isLoading: Boolean,
    errorMessage: String? = null,
    currentUserId: String = "",
    currentUserIgn: String = "",
    relationshipStatus: com.example.data.remote.SupabaseConfig.FriendRelationshipStatus? = null,
    isConversationMuted: Boolean? = null,
    onRetry: (() -> Unit)? = null,
    onOpenSquadDetails: ((String) -> Unit)? = null,
    onDirectMessage: ((String, String) -> Unit)? = null,
    onSendFriendRequest: ((String) -> Unit)? = null,
    onAcceptFriendRequest: ((String) -> Unit)? = null,
    onRejectFriendRequest: ((String) -> Unit)? = null,
    onCancelFriendRequest: ((String) -> Unit)? = null,
    onBlockUser: ((String, String) -> Unit)? = null,
    onUnblockUser: ((String, String) -> Unit)? = null,
    onToggleMuteConversation: ((String, String, Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    var showProfileOptionsMenu by remember { mutableStateOf(false) }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_public_player_profile"),
            color = appColors.surface
        ) {
            if (isLoading || user == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    if (isLoading) {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = appColors.primaryAction,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Loading player profile...",
                                color = appColors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMessage?.takeIf { it.isNotBlank() } ?: "Player profile unavailable.",
                                color = appColors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (onRetry != null) {
                                    Button(
                                        onClick = onRetry,
                                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                        modifier = Modifier.testTag("btn_retry_public_profile")
                                    ) {
                                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(onClick = onDismiss) {
                                    Text("Close", color = appColors.textPrimary)
                                }
                            }
                        }
                    }
                }
            } else {
                val resolvedIgn = user.freeFireIgn.orEmpty().ifBlank {
                    user.username.orEmpty().ifBlank { user.fullName.orEmpty().ifBlank { "Player" } }
                }
                val displayFullName = user.fullName.orEmpty().trim()
                val resolvedUid = user.freeFireUid.orEmpty()
                val resolvedRole = user.role.orEmpty()
                val adminBadgeColor = Color(0xFFEF4444)
                val rankedRegistryVer by com.example.data.remote.SupabaseConfig.rankedRegistryVersion.collectAsState()
                val rankedProfile = remember(
                    user.id,
                    user.careerRp,
                    user.seasonalRp,
                    user.currentRank,
                    user.currentDivision,
                    user.rankedUpdatedAt,
                    rankedRegistryVer
                ) {
                    com.example.data.remote.SupabaseConfig.getUserRankedProfile(userId = user.id)
                        ?: com.example.util.PlayerRankedProfileDto.fromPublicProfileData(user)
                }?.takeUnless { it.isUnranked }
                val hasSyncedRank = rankedProfile != null
                val effectiveTier = rankedProfile?.careerTierEnum
                val effectiveRankLabel = rankedProfile?.formattedCareerRank ?: "Unranked"
                val effectiveRp = rankedProfile?.careerRp
                val equippedTitle = rankedProfile?.equippedTitle?.takeIf { it.isNotBlank() } ?: "Verified Competitor"

                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header with Avatar, Username, Display Name, and Rank Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            RevoraAvatarImage(
                                rawAvatarUrl = user.avatarUrl.orEmpty(),
                                userId = user.id,
                                ignOrName = resolvedIgn,
                                sizeDp = 58.dp,
                                borderColor = appColors.primaryAction
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                RevoraRankedUsernameText(
                                    username = resolvedIgn,
                                    userId = user.id,
                                    explicitRankTier = effectiveTier,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                    defaultColor = appColors.textPrimary,
                                    showMiniBadge = hasSyncedRank
                                )
                                if (displayFullName.isNotBlank() && !displayFullName.equals(resolvedIgn, ignoreCase = true)) {
                                    Text(
                                        text = displayFullName,
                                        color = appColors.textSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                                if (resolvedUid.isNotBlank()) {
                                    Text(
                                        text = "UID: $resolvedUid",
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 3.dp)
                                ) {
                                    Surface(
                                        color = appColors.primaryAction.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = equippedTitle,
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (resolvedRole.isNotBlank() && resolvedRole != "PLAYER") {
                                        Surface(
                                            color = if (resolvedRole == "ADMIN") adminBadgeColor.copy(alpha = 0.15f) else appColors.primaryAction.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = resolvedRole,
                                                color = if (resolvedRole == "ADMIN") adminBadgeColor else appColors.primaryAction,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val isViewingSelf = (currentUserId.isNotBlank() && user.id.equals(currentUserId, ignoreCase = true)) ||
                            (currentUserIgn.isNotBlank() && resolvedIgn.equals(currentUserIgn, ignoreCase = true))
                        val blockedByMeMap by com.example.data.remote.SupabaseConfig.blockedUsersByMe.collectAsState()
                        val blockedByPeerSet by com.example.data.remote.SupabaseConfig.usersWhoBlockedMe.collectAsState()
                        val notifPrefs by com.example.data.remote.SupabaseConfig.notificationPreferences.collectAsState()
                        val effectiveRelationship = remember(
                            relationshipStatus,
                            user.id,
                            resolvedIgn,
                            currentUserId,
                            currentUserIgn,
                            blockedByMeMap,
                            blockedByPeerSet
                        ) {
                            relationshipStatus ?: com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                                currentUserId = currentUserId,
                                currentUserIgn = currentUserIgn,
                                targetUserId = user.id,
                                targetIgn = resolvedIgn,
                                friendRequests = emptyList()
                            )
                        }
                        val effectiveMuted = remember(isConversationMuted, user.id, resolvedIgn, notifPrefs) {
                            isConversationMuted ?: (
                                com.example.data.remote.SupabaseConfig.isDirectPeerMuted(user.id) ||
                                    com.example.data.remote.SupabaseConfig.isDirectPeerMuted(resolvedIgn)
                                )
                        }

                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (!isViewingSelf) {
                                Box {
                                    IconButton(
                                        onClick = { showProfileOptionsMenu = true },
                                        modifier = Modifier.testTag("btn_public_profile_more_options")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "User Options",
                                            tint = appColors.textSecondary
                                        )
                                    }
                                    androidx.compose.material3.DropdownMenu(
                                        expanded = showProfileOptionsMenu,
                                        onDismissRequest = { showProfileOptionsMenu = false }
                                    ) {
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (effectiveMuted) "Unmute Conversation" else "Mute Conversation",
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (effectiveMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                                    contentDescription = null,
                                                    tint = appColors.primaryAction
                                                )
                                            },
                                            onClick = {
                                                showProfileOptionsMenu = false
                                                val nextMute = !effectiveMuted
                                                if (onToggleMuteConversation != null) {
                                                    onToggleMuteConversation(user.id, resolvedIgn, nextMute)
                                                } else {
                                                    if (user.id.isNotBlank()) com.example.data.remote.SupabaseConfig.toggleDirectPeerMute(user.id, nextMute)
                                                    if (resolvedIgn.isNotBlank()) com.example.data.remote.SupabaseConfig.toggleDirectPeerMute(resolvedIgn, nextMute)
                                                }
                                            },
                                            modifier = Modifier.testTag("menu_item_profile_mute_conversation")
                                        )
                                        val isBlockedByMe = effectiveRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (isBlockedByMe) "Unblock User" else "Block User",
                                                    color = if (isBlockedByMe) appColors.textPrimary else Color(0xFFEF4444),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Block,
                                                    contentDescription = null,
                                                    tint = if (isBlockedByMe) appColors.textSecondary else Color(0xFFEF4444)
                                                )
                                            },
                                            onClick = {
                                                showProfileOptionsMenu = false
                                                if (isBlockedByMe) {
                                                    if (onUnblockUser != null) {
                                                        onUnblockUser(user.id, resolvedIgn)
                                                    } else {
                                                        com.example.data.remote.SupabaseConfig.markUserUnblockedByMe(user.id, resolvedIgn)
                                                    }
                                                } else {
                                                    if (onBlockUser != null) {
                                                        onBlockUser(user.id, resolvedIgn)
                                                    } else {
                                                        com.example.data.remote.SupabaseConfig.markUserBlockedByMe(user.id, resolvedIgn)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("menu_item_profile_block_user")
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                            }
                        }
                    }

                    // Expandable Player Bio Section
                    val userBiosMap by com.example.data.remote.SupabaseConfig.userBios.collectAsState()
                    val resolvedBio = remember(user.id, resolvedIgn, user.bio, userBiosMap) {
                        user.bio?.trim()?.takeIf { it.isNotBlank() }
                            ?: com.example.data.remote.SupabaseConfig.getUserBio(user.id, resolvedIgn).trim()
                    }
                    var isPublicBioExpanded by remember { mutableStateOf(false) }
                    if (resolvedBio.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = appColors.card,
                            border = BorderStroke(1.dp, appColors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("public_profile_bio_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "PLAYER BIO",
                                    color = appColors.textSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val isLongBio = resolvedBio.length > 110 || resolvedBio.count { it == '\n' } >= 2
                                Text(
                                    text = if (isLongBio && !isPublicBioExpanded) {
                                        resolvedBio.take(110).trimEnd() + "…"
                                    } else {
                                        resolvedBio
                                    },
                                    color = appColors.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (isLongBio) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isPublicBioExpanded) "Show less" else "Read more",
                                        color = appColors.primaryAction,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { isPublicBioExpanded = !isPublicBioExpanded }
                                            .testTag("btn_toggle_public_profile_bio")
                                    )
                                }
                            }
                        }
                    }

                    // ISSUE 7 — Competitive Rank, Highest Career Rank, Featured Badges (Max 2) & Season History
                    val peakCareerRank = rankedProfile?.peakCareerRank?.takeIf { it.isNotBlank() } ?: effectiveRankLabel
                    val earnedBadgesList = rankedProfile?.allEarnedBadges.orEmpty()
                    val featuredBadgesList = rankedProfile?.effectiveFeaturedBadges.orEmpty().take(2)

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_public_profile_rank"),
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (rankedProfile != null && effectiveTier != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        RevoraRankBadge(
                                            tier = effectiveTier,
                                            division = rankedProfile.effectiveDivision,
                                            sizeDp = 40.dp
                                        )
                                        Column {
                                            Text(
                                                text = "Current Rank: $effectiveRankLabel (${effectiveRp ?: 0} RP)",
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp,
                                                modifier = Modifier.testTag("txt_public_profile_current_rank")
                                            )
                                            Text(
                                                text = "Highest Career Rank: $peakCareerRank • Seasonal: ${rankedProfile.formattedSeasonalRank} (${rankedProfile.seasonalRp} RP)",
                                                color = BooyahGold,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    if (earnedBadgesList.isNotEmpty()) {
                                        Surface(
                                            color = BooyahGold.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${earnedBadgesList.size} BADGES",
                                                color = BooyahGold,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                // Featured Badges (Maximum of 2 Featured Badges on Public Profile)
                                if (featuredBadgesList.isNotEmpty()) {
                                    HorizontalDivider(color = appColors.divider)
                                    Text(
                                        text = "FEATURED BADGES (${featuredBadgesList.size}/2) • TOTAL EARNED: ${earnedBadgesList.size}",
                                        color = appColors.textSecondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        featuredBadgesList.take(2).forEach { badgeCode ->
                                            val badgeDef = com.example.util.RevoraRankedEngine.getBadgeDefinition(badgeCode)
                                            val badgeTier = com.example.util.RevoraRankTier.fromName(badgeDef.rankTierKey)
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = appColors.cardElevated,
                                                border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.4f)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(8.dp),
                                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    RevoraRankBadge(tier = badgeTier, division = "", sizeDp = 24.dp)
                                                    Column {
                                                        Text(
                                                            text = badgeDef.name,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 10.sp,
                                                            color = appColors.textPrimary,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = if (badgeDef.isRare) "★ Rare Badge" else "Verified Badge",
                                                            fontSize = 8.sp,
                                                            color = appColors.primaryAction
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Season-by-Season Rank History
                                HorizontalDivider(color = appColors.divider)
                                Text(
                                    text = "SEASON-BY-SEASON RANK HISTORY",
                                    color = appColors.textSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                                val seasonalTier = rankedProfile.seasonalTierEnum
                                val seasonalLabel = rankedProfile.formattedSeasonalRank
                                val peakSeasonLabel = rankedProfile.peakSeasonalRank
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(appColors.cardElevated, RoundedCornerShape(8.dp))
                                        .padding(8.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RevoraRankBadge(
                                            tier = seasonalTier,
                                            division = rankedProfile.seasonalDivision,
                                            sizeDp = 28.dp
                                        )
                                        Column {
                                            Text(
                                                text = "S1: Genesis Ascent (2026-11-01 → 2027-01-31)",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = appColors.textPrimary
                                            )
                                            Text(
                                                text = "Peak: $peakSeasonLabel • Final: $seasonalLabel",
                                                fontSize = 9.sp,
                                                color = appColors.textSecondary
                                            )
                                        }
                                    }
                                    Surface(
                                        color = NeonGreen.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "VERIFIED",
                                            color = NeonGreen,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 8.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            } else {
                                // Missing ranked profile: explicitly render Unranked state without defaulting to Bronze
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("box_public_profile_unranked"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Current Rank: Unranked (Profile Not Synced)",
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.testTag("txt_public_profile_current_rank")
                                    )
                                    Text(
                                        text = "No ranked profile record found for this player yet.",
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = appColors.divider)

                    // Stats Grid: Matches, Kills, Booyahs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${user.totalMatches ?: 0}",
                                    fontWeight = FontWeight.Black,
                                    color = appColors.primaryAction,
                                    fontSize = 16.sp
                                )
                                Text("Matches", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${user.totalKills ?: 0}",
                                    fontWeight = FontWeight.Black,
                                    color = FlameYellow,
                                    fontSize = 16.sp
                                )
                                Text("Kills", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${user.booyahCount ?: 0}",
                                    fontWeight = FontWeight.Black,
                                    color = NeonGreen,
                                    fontSize = 16.sp
                                )
                                Text("Booyahs", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }

                    // Gaming & Squad Details Card
                    val squadName = user.teamName.orEmpty().trim()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { mod ->
                                if (squadName.isNotBlank() && onOpenSquadDetails != null) {
                                    mod.clickable {
                                        onDismiss()
                                        onOpenSquadDetails(squadName)
                                    }
                                } else {
                                    mod
                                }
                            },
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Text("Team / Squad", color = appColors.textSecondary, fontSize = 11.sp)
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(
                                        text = squadName.ifBlank { "Independent" },
                                        fontWeight = FontWeight.Bold,
                                        color = if (squadName.isNotBlank()) appColors.primaryAction else appColors.textPrimary,
                                        fontSize = 11.sp
                                    )
                                    if (squadName.isNotBlank() && onOpenSquadDetails != null) {
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "View Squad Details",
                                            tint = appColors.primaryAction,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Preferred Mode", color = appColors.textSecondary, fontSize = 11.sp)
                                Text(
                                    text = user.preferredMode.orEmpty().ifBlank { "BR Squad" },
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.primaryAction,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    // Action buttons based on Relationship & Block Status
                    val isViewingSelfBottom = (currentUserId.isNotBlank() && user.id.equals(currentUserId, ignoreCase = true)) ||
                        (currentUserIgn.isNotBlank() && resolvedIgn.equals(currentUserIgn, ignoreCase = true))
                    val blockedByMeBottom by com.example.data.remote.SupabaseConfig.blockedUsersByMe.collectAsState()
                    val blockedByPeerBottom by com.example.data.remote.SupabaseConfig.usersWhoBlockedMe.collectAsState()
                    val bottomRelationship = remember(
                        relationshipStatus,
                        user.id,
                        resolvedIgn,
                        currentUserId,
                        currentUserIgn,
                        blockedByMeBottom,
                        blockedByPeerBottom
                    ) {
                        relationshipStatus ?: com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                            currentUserId = currentUserId,
                            currentUserIgn = currentUserIgn,
                            targetUserId = user.id,
                            targetIgn = resolvedIgn,
                            friendRequests = emptyList()
                        )
                    }

                    if (!isViewingSelfBottom) {
                        when (bottomRelationship) {
                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME -> {
                                Surface(
                                    color = Color(0xFFEF4444).copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("banner_public_profile_blocked_by_me")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "You blocked $resolvedIgn.",
                                            color = appColors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        OutlinedButton(
                                            onClick = {
                                                if (onUnblockUser != null) {
                                                    onUnblockUser(user.id, resolvedIgn)
                                                } else {
                                                    com.example.data.remote.SupabaseConfig.markUserUnblockedByMe(user.id, resolvedIgn)
                                                }
                                            },
                                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                            modifier = Modifier.testTag("btn_public_profile_unblock")
                                        ) {
                                            Text("Unblock User", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER -> {
                                Surface(
                                    color = appColors.cardElevated,
                                    border = BorderStroke(1.dp, appColors.border),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("banner_public_profile_blocked_by_peer")
                                ) {
                                    Text(
                                        text = "This player is unavailable for direct messages or friend requests.",
                                        color = appColors.textSecondary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.FRIENDS -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = NeonGreen.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .testTag("badge_public_profile_friends")
                                    ) {
                                        Row(
                                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = NeonGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Friends", color = NeonGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    if (onDirectMessage != null) {
                                        Button(
                                            onClick = {
                                                onDirectMessage(resolvedIgn, user.id)
                                                onDismiss()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_message"),
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                                        ) {
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onCancelFriendRequest?.invoke(user.id.ifBlank { resolvedIgn })
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_public_profile_request_sent"),
                                        border = BorderStroke(1.dp, appColors.primaryAction)
                                    ) {
                                        Text(
                                            text = if (onCancelFriendRequest != null) "Request Sent • Cancel" else "Request Sent",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (onDirectMessage != null) {
                                        Button(
                                            onClick = {
                                                onDirectMessage(resolvedIgn, user.id)
                                                onDismiss()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_message"),
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                                        ) {
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_RECEIVED -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (onAcceptFriendRequest != null) {
                                                onAcceptFriendRequest(user.id.ifBlank { resolvedIgn })
                                            } else {
                                                onSendFriendRequest?.invoke(user.id.ifBlank { resolvedIgn })
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_public_profile_accept_request"),
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                    ) {
                                        Text("Accept", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1)
                                    }
                                    if (onRejectFriendRequest != null) {
                                        OutlinedButton(
                                            onClick = {
                                                onRejectFriendRequest(user.id.ifBlank { resolvedIgn })
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_reject_request"),
                                            border = BorderStroke(1.dp, StatusError),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Text("Reject", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                    if (onDirectMessage != null) {
                                        Button(
                                            onClick = {
                                                onDirectMessage(resolvedIgn, user.id)
                                                onDismiss()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_message"),
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.NONE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (onSendFriendRequest != null) {
                                        OutlinedButton(
                                            onClick = {
                                                onSendFriendRequest(user.id.ifBlank { resolvedIgn })
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_add_friend"),
                                            border = BorderStroke(1.dp, appColors.border)
                                        ) {
                                            Text("Add Friend", color = appColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (onDirectMessage != null) {
                                        Button(
                                            onClick = {
                                                onDirectMessage(resolvedIgn, user.id)
                                                onDismiss()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_public_profile_message"),
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                                        ) {
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
}

@Composable
fun RevoraSquadDetailsDialog(
    team: com.example.data.local.TeamEntity,
    members: List<com.example.data.local.TeamMemberEntity> = emptyList(),
    teamMembers: List<com.example.data.local.TeamMemberEntity> = members,
    currentUser: UserEntity?,
    isUploadingImage: Boolean = false,
    isLoadingMembers: Boolean = false,
    isLoadingDetails: Boolean = isLoadingMembers,
    description: String = "",
    pendingJoinRequests: List<com.example.data.remote.dto.TeamJoinRequestDto> = emptyList(),
    onRespondJoinRequest: ((String, Boolean) -> Unit)? = null,
    onSetViceCaptain: ((memberUserId: String, memberIgn: String, promote: Boolean) -> Unit)? = null,
    onSetViceCaptainReviewPermission: ((Boolean) -> Unit)? = null,
    onRemoveMember: ((com.example.data.local.TeamMemberEntity) -> Unit)? = null,
    onInitiateLeadershipTransfer: ((targetUserId: String, targetIgn: String) -> Unit)? = null,
    onConfirmLeadershipTransfer: ((accept: Boolean) -> Unit)? = null,
    onUpdateDescription: ((String) -> Unit)? = null,
    onRefreshMembers: () -> Unit = {},
    onRefreshSquadDetails: (String) -> Unit = { onRefreshMembers() },
    onUploadCroppedLogo: (android.graphics.Bitmap, (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onRemoveLogo: ((Boolean, String?) -> Unit) -> Unit = {},
    onOpenMemberProfile: (userId: String, ign: String) -> Unit = { _, _ -> },
    onOpenPublicPlayerProfile: (userId: String, ign: String) -> Unit = onOpenMemberProfile,
    onOpenSquadChat: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    var pendingSquadLogoCropUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val squadMetaMap by com.example.data.remote.SupabaseConfig.squadExtendedMetaById.collectAsState()
    val squadMeta = squadMetaMap[team.id] ?: com.example.data.remote.SupabaseConfig.SquadExtendedMeta(teamId = team.id)
    val effectiveDescription = description.ifBlank { squadMeta.description }
    var editingDescription by remember { mutableStateOf(false) }
    var draftDescription by remember(effectiveDescription) { mutableStateOf(effectiveDescription) }

    val squadLogoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingSquadLogoCropUri = uri
        }
    }

    androidx.compose.runtime.LaunchedEffect(team.id) {
        onRefreshSquadDetails(team.id)
    }

    pendingSquadLogoCropUri?.let { cropUri ->
        AvatarCropPreviewDialog(
            uri = cropUri,
            isUploading = isUploadingImage,
            onConfirmCropAndUpload = { croppedBitmap ->
                onUploadCroppedLogo(croppedBitmap) { _, _ ->
                    pendingSquadLogoCropUri = null
                }
            },
            onDismiss = { pendingSquadLogoCropUri = null }
        )
    }

    val isLeaderOrAdmin = currentUser != null && (
        team.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
            currentUser.role.equals("ADMIN", ignoreCase = true) ||
            currentUser.role.equals("SUPER_ADMIN", ignoreCase = true)
        )

    val deduplicatedMembers = remember(teamMembers, team.id, team.leaderUserId, team.leaderIgn, squadMeta.viceCaptainUserId) {
        val rawForTeam = teamMembers.filter { it.teamId == team.id }
        val hasLeader = rawForTeam.any {
            (team.leaderUserId.isNotBlank() && it.userId.equals(team.leaderUserId, ignoreCase = true)) ||
                it.role.equals("LEADER", ignoreCase = true)
        }
        val combined = if (!hasLeader && (team.leaderUserId.isNotBlank() || team.leaderIgn.isNotBlank())) {
            listOf(
                com.example.data.local.TeamMemberEntity(
                    id = "leader_${team.id}",
                    teamId = team.id,
                    userId = team.leaderUserId,
                    ign = team.leaderIgn.ifBlank { "Squad Leader" },
                    uid = "Verified",
                    role = "LEADER"
                )
            ) + rawForTeam
        } else {
            rawForTeam
        }
        combined
            .distinctBy { it.userId.ifBlank { it.ign.lowercase() } }
            .sortedWith(
                compareByDescending<com.example.data.local.TeamMemberEntity> {
                    it.role.equals("LEADER", ignoreCase = true) ||
                        (team.leaderUserId.isNotBlank() && it.userId.equals(team.leaderUserId, ignoreCase = true))
                }.thenByDescending {
                    it.role.equals("VICE_CAPTAIN", ignoreCase = true) ||
                        (squadMeta.viceCaptainUserId.isNotBlank() && it.userId.equals(squadMeta.viceCaptainUserId, ignoreCase = true))
                }
            )
    }

    val isViceCaptain = currentUser != null && deduplicatedMembers.any {
        (it.userId.equals(currentUser.id, ignoreCase = true) || it.ign.equals(currentUser.freeFireIgn, ignoreCase = true)) &&
            (it.role.equals("VICE_CAPTAIN", ignoreCase = true) || squadMeta.viceCaptainUserId.equals(currentUser.id, ignoreCase = true))
    }

    val isPendingLeaderTarget = currentUser != null && (
        (squadMeta.pendingLeaderUserId.isNotBlank() && squadMeta.pendingLeaderUserId.equals(currentUser.id, ignoreCase = true)) ||
            (squadMeta.pendingLeaderIgn.isNotBlank() && squadMeta.pendingLeaderIgn.equals(currentUser.freeFireIgn, ignoreCase = true))
        )

    val pendingRequestsForThisSquad = remember(pendingJoinRequests, team.id) {
        pendingJoinRequests.filter {
            it.teamId == team.id && it.status.equals("PENDING", ignoreCase = true)
        }
    }

    val logoVersionState = com.example.data.remote.SupabaseConfig.teamLogoCacheVersion.collectAsState()
    val currentLogoUrl = remember(team.id, team.name, logoVersionState.value) {
        com.example.data.remote.SupabaseConfig.getTeamLogo(team.id, team.name)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_squad_details"),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Squad Logo + Name + Tag + Squad ID
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        RevoraTeamLogoImage(
                            rawLogoUrl = currentLogoUrl,
                            teamId = team.id,
                            teamName = team.name,
                            teamTag = team.tag,
                            sizeDp = 58.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${team.name} [${team.tag}]",
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                fontSize = 17.sp
                            )
                            Text(
                                text = "Squad ID: ${team.id}",
                                color = appColors.primaryAction,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("text_squad_details_id")
                            )
                            Text(
                                text = "Roster: ${deduplicatedMembers.size}/4 Members",
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                // ISSUE 1 — Pending Leadership Transfer Confirmation Banner (2-step transfer)
                if (isPendingLeaderTarget && onConfirmLeadershipTransfer != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_confirm_leadership_transfer"),
                        colors = CardDefaults.cardColors(containerColor = BooyahGold.copy(alpha = 0.14f)),
                        border = BorderStroke(1.2.dp, BooyahGold),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "LEADERSHIP TRANSFER AWAITING YOUR CONFIRMATION",
                                fontWeight = FontWeight.Black,
                                color = BooyahGold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "The current squad leader selected you to become the new leader of ${team.name} [${team.tag}]. Leadership changes only after you confirm.",
                                color = appColors.textPrimary,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onConfirmLeadershipTransfer(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    modifier = Modifier.weight(1f).testTag("btn_accept_leadership_transfer")
                                ) {
                                    Text("CONFIRM & LEAD", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { onConfirmLeadershipTransfer(false) },
                                    border = BorderStroke(1.dp, StatusError),
                                    modifier = Modifier.weight(1f).testTag("btn_decline_leadership_transfer")
                                ) {
                                    Text("DECLINE", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else if (squadMeta.pendingLeaderIgn.isNotBlank() && isLeaderOrAdmin) {
                    Surface(
                        color = BooyahGold.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pending Leadership Transfer to ${squadMeta.pendingLeaderIgn} (awaiting member confirmation)",
                                color = BooyahGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
                                        teamId = team.id,
                                        pendingLeaderUserId = "",
                                        pendingLeaderIgn = ""
                                    )
                                }
                            ) {
                                Text("Cancel", color = StatusError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Squad Leader Profile Image Controls (Upload / Replace / Remove)
                if (isLeaderOrAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                squadLogoPickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            enabled = !isUploadingImage,
                            border = BorderStroke(1.dp, appColors.primaryAction),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_change_squad_logo")
                        ) {
                            Text(
                                text = if (isUploadingImage) {
                                    "UPLOADING..."
                                } else if (!currentLogoUrl.isNullOrBlank()) {
                                    "REPLACE SQUAD IMAGE"
                                } else {
                                    "UPLOAD SQUAD IMAGE"
                                },
                                color = appColors.primaryAction,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        if (!currentLogoUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onRemoveLogo { _, _ -> } },
                                enabled = !isUploadingImage,
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_remove_squad_logo")
                            ) {
                                Text(
                                    text = "REMOVE",
                                    color = StatusError,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // Squad Description (View & Edit for Leader)
                if (editingDescription && isLeaderOrAdmin) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = draftDescription,
                            onValueChange = { draftDescription = it },
                            label = { Text("Squad Description & Manifesto") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
                                        teamId = team.id,
                                        description = draftDescription.trim()
                                    )
                                    onUpdateDescription?.invoke(draftDescription.trim())
                                    editingDescription = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                            ) {
                                Text("Save Description", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            androidx.compose.material3.TextButton(onClick = { editingDescription = false }) {
                                Text("Cancel", color = appColors.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = effectiveDescription.ifBlank { "Competitive Free Fire Squad on Revora." },
                            color = appColors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isLeaderOrAdmin) {
                            androidx.compose.material3.TextButton(onClick = { editingDescription = true }) {
                                Text("Edit Bio", color = appColors.primaryAction, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Strict Squad Leader-only join request review (Hotfix requirement 7)
                val canReviewJoinRequests = isLeaderOrAdmin
                if (canReviewJoinRequests && pendingRequestsForThisSquad.isNotEmpty() && onRespondJoinRequest != null) {
                    HorizontalDivider(color = appColors.divider)
                    Text(
                        text = "PENDING JOIN REQUESTS (${pendingRequestsForThisSquad.size})",
                        fontWeight = FontWeight.Black,
                        color = BooyahGold,
                        fontSize = 11.sp
                    )
                    pendingRequestsForThisSquad.forEach { req ->
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("squad_details_join_req_${req.id}"),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${req.applicantIgn.ifBlank { "Applicant" }} (UID: ${req.applicantUid.ifBlank { "Verified" }})",
                                        fontWeight = FontWeight.Bold,
                                        color = appColors.textPrimary,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "Role: ${req.effectiveRequestedRole}",
                                        color = appColors.primaryAction,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (req.message.isNotBlank()) {
                                        Text(
                                            text = req.message,
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = { onRespondJoinRequest(req.id, true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text("ACCEPT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onRespondJoinRequest(req.id, false) },
                                        border = BorderStroke(1.dp, StatusError),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text("REJECT", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = appColors.divider)

                // Squad Leader Section
                val leaderIgn = team.leaderIgn.ifBlank {
                    deduplicatedMembers.firstOrNull { it.role.equals("LEADER", ignoreCase = true) }?.ign ?: "Verified Leader"
                }
                Text(
                    text = "SQUAD LEADER",
                    fontWeight = FontWeight.Black,
                    color = appColors.textSecondary,
                    fontSize = 11.sp
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenPublicPlayerProfile(team.leaderUserId, leaderIgn)
                        }
                        .testTag("card_squad_leader_profile"),
                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                    border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            RevoraAvatarImage(
                                rawAvatarUrl = com.example.data.remote.SupabaseConfig.getUserAvatar(team.leaderUserId, leaderIgn),
                                userId = team.leaderUserId,
                                ignOrName = leaderIgn,
                                sizeDp = 38.dp,
                                borderColor = appColors.primaryAction
                            )
                            Column {
                                RevoraRankedUsernameText(
                                    username = leaderIgn,
                                    userId = team.leaderUserId,
                                    fontSize = 13.sp,
                                    showMiniBadge = true
                                )
                                Text(
                                    text = "Tap to view leader's public profile",
                                    color = appColors.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Surface(
                            color = BooyahGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "LEADER",
                                color = BooyahGold,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Squad Members Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SQUAD MEMBERS (${deduplicatedMembers.size}/4)",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        fontSize = 12.sp
                    )
                    if (isLoadingDetails) {
                        Text(
                            text = "Refreshing...",
                            color = appColors.primaryAction,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                deduplicatedMembers.forEach { member ->
                    val isLeaderRow = member.role.equals("LEADER", ignoreCase = true) ||
                        (team.leaderUserId.isNotBlank() && member.userId.equals(team.leaderUserId, ignoreCase = true))
                    val isViceRow = !isLeaderRow && (
                        member.role.equals("VICE_CAPTAIN", ignoreCase = true) ||
                            (squadMeta.viceCaptainUserId.isNotBlank() && member.userId.equals(squadMeta.viceCaptainUserId, ignoreCase = true))
                        )
                    val roleLabel = when {
                        isLeaderRow -> "LEADER"
                        isViceRow -> "VICE-CAPTAIN"
                        else -> member.role.ifBlank { "MEMBER" }.uppercase()
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onOpenPublicPlayerProfile(member.userId, member.ign)
                            }
                            .testTag("squad_member_row_${member.ign}"),
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = BorderStroke(1.dp, if (isViceRow) ElectricCyan.copy(alpha = 0.45f) else appColors.border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = com.example.data.remote.SupabaseConfig.getUserAvatar(member.userId, member.ign),
                                        userId = member.userId,
                                        ignOrName = member.ign,
                                        sizeDp = 36.dp
                                    )
                                    Column {
                                        RevoraRankedUsernameText(
                                            username = member.ign,
                                            userId = member.userId,
                                            fontSize = 13.sp,
                                            showMiniBadge = true
                                        )
                                        Text(
                                            text = "UID: ${member.uid.ifBlank { "Verified" }}",
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = when {
                                        isLeaderRow -> BooyahGold.copy(alpha = 0.16f)
                                        isViceRow -> ElectricCyan.copy(alpha = 0.16f)
                                        else -> appColors.primaryAction.copy(alpha = 0.12f)
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = roleLabel,
                                        color = when {
                                            isLeaderRow -> BooyahGold
                                            isViceRow -> ElectricCyan
                                            else -> appColors.primaryAction
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // ISSUE 1 — Leader/Admin Member Management Controls (Promote Vice-Captain, Transfer Leadership, Remove Member)
                            if (isLeaderOrAdmin && !isLeaderRow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextPromote = !isViceRow
                                            com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
                                                teamId = team.id,
                                                viceCaptainUserId = if (nextPromote) member.userId.ifBlank { member.ign } else ""
                                            )
                                            onSetViceCaptain?.invoke(member.userId, member.ign, nextPromote)
                                        },
                                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f).height(30.dp)
                                    ) {
                                        Text(
                                            text = if (isViceRow) "Demote VC" else "Make Vice-Captain",
                                            color = ElectricCyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
                                                teamId = team.id,
                                                pendingLeaderUserId = member.userId,
                                                pendingLeaderIgn = member.ign
                                            )
                                            onInitiateLeadershipTransfer?.invoke(member.userId, member.ign)
                                        },
                                        border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.6f)),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f).height(30.dp)
                                    ) {
                                        Text(
                                            text = "Transfer Leader",
                                            color = BooyahGold,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (onRemoveMember != null) {
                                        OutlinedButton(
                                            onClick = { onRemoveMember(member) },
                                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(
                                                text = "Remove",
                                                color = StatusError,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (deduplicatedMembers.size <= 1) {
                    Text(
                        text = "No additional squad members have joined yet. Open slots available (3/4 open).",
                        color = appColors.textSecondary,
                        fontSize = 11.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onOpenSquadChat != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenSquadChat(team.id)
                            },
                            border = BorderStroke(1.dp, appColors.primaryAction),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("SQUAD CHAT", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("CLOSE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}


