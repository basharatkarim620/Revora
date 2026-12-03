package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.HomeBannerEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.AdminBroadcastAnnouncementCard
import com.example.ui.components.AdminDepositRequestCard
import com.example.ui.components.AdminHomeBannersCard
import com.example.ui.components.AdminWalletSettingsCard
import com.example.ui.components.AdminWithdrawalRequestCard
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RevoraIcons
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.RosterCodec
import java.util.UUID

/**
 * Approved 14 Match Modes for Revora v2.1 (excludes deprecated "BR Survival 2").
 */
val APPROVED_V21_MATCH_MODES = listOf(
    "BR Full Map",
    "BR Survival",
    "BR Rush",
    "Only UMP",
    "Free Match",
    "CS 1v1",
    "CS 2v2",
    "CS 4v4",
    "CS 1 Tap",
    "CS Match",
    "Lone Wolf 1v1",
    "Lone Wolf 2v2",
    "Lone Wolf Duos",
    "Lone Wolf Headshot"
)

/**
 * Categorizes a tournament into one of the 4 strict v2.1 status categories:
 * - CURRENT_LIVE
 * - UPCOMING
 * - COMPLETED
 * - CANCELLED
 * Cancelled tournaments are never mixed into Completed.
 */
fun categorizeTournamentStatusV21(status: String): String {
    return when (status.trim().uppercase()) {
        "CANCELLED", "DELETED", "ABANDONED" -> "CANCELLED"
        "DRAFT" -> "DRAFT"
        "COMPLETED", "FINISHED" -> "COMPLETED"
        "ONGOING", "LIVE", "IN_PROGRESS", "READY" -> "CURRENT_LIVE"
        else -> "UPCOMING" // REGISTRATION_OPEN, UPCOMING, SCHEDULED, etc.
    }
}

enum class ControlCenterSection(val key: String, val title: String, val subtitle: String, val adminOnly: Boolean = false) {
    OVERVIEW("OVERVIEW", "Dashboard Overview", "Summary stats, pending actions & quick links", false),
    TOURNAMENTS("TOURNAMENTS", "Tournament Management", "Current/Live, Upcoming, Completed & Cancelled matches", false),
    CHAMPIONSHIPS("CHAMPIONSHIPS", "Championship Management", "Multi-stage series, qualifiers, finals & standings", false),
    RESULTS("RESULTS", "Results & Scoring", "Placement points, kill bounties & prize distribution", false),
    PLAYERS("PLAYERS", "Player & Team Management", "Registered rosters, squads & participant records", false),
    WALLET("WALLET", "Wallet & Payments", "Deposits, withdrawals, refunds & UPI/QR configuration", true),
    CONTENT("CONTENT", "Communication & Content", "Home banners, broadcast alerts & notices", false),
    SUPPORT("SUPPORT", "Community & Support", "Player support tickets & squad moderation", true),
    CONFIG("CONFIG", "Configuration", "Match modes, social links & platform preferences", true),
    RANKED("RANKED", "Rank & Seasons", "Ranked seasons, RP thresholds & interactive missions", true),
    MODERATION("MODERATION", "User Moderation", "Temporary bans, permanent bans, unbans & audit logs", true),
    AUDIT("AUDIT", "Activity & Audit Logs", "Financial, tournament & administrative activity log", true)
}

@Composable
fun ControlCenterScreen(
    user: UserEntity,
    viewModel: ArenaXViewModel,
    initialSectionKey: String = "OVERVIEW",
    onClose: () -> Unit,
    onOpenRoomMgmtModal: (TournamentEntity) -> Unit,
    onOpenResultsModal: (TournamentEntity) -> Unit,
    onOpenRosterModal: (TournamentEntity) -> Unit,
    onRequestCancelTournament: (TournamentEntity) -> Unit,
    onRequestCancelMatch: (TournamentMatchEntity) -> Unit,
    onRequestRejectDeposit: (WalletDepositEntity) -> Unit,
    onRequestCompleteWithdrawal: (WalletWithdrawalEntity) -> Unit,
    onRequestRejectWithdrawal: (WalletWithdrawalEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    val isAdmin = user.role == "ADMIN" || user.role == "SUPER_ADMIN"
    val isOrganizer = isAdmin || user.role == "ORGANIZER"

    val allTournaments by viewModel.allTournaments.collectAsState()
    val allMatches by viewModel.allMatches.collectAsState()
    val allResults by viewModel.allResults.collectAsState()
    val allTeams by viewModel.allTeams.collectAsState()
    val allTickets by viewModel.allTickets.collectAsState()
    val allHomeBanners by viewModel.allHomeBanners.collectAsState()
    val walletSettings by viewModel.walletSettings.collectAsState()
    val allDeposits by viewModel.allDeposits.collectAsState()
    val allWithdrawals by viewModel.allWithdrawals.collectAsState()
    val allRefundRequests by viewModel.allRefundRequests.collectAsState()
    val allLedgerTransactions by viewModel.allLedgerTransactions.collectAsState()
    val processingFinancialIds by viewModel.processingFinancialIds.collectAsState()

    val availableSections = remember(isAdmin) {
        ControlCenterSection.entries.filter { !it.adminOnly || isAdmin }
    }

    var activeSection by rememberSaveable(initialSectionKey) {
        mutableStateOf(
            when (initialSectionKey.uppercase()) {
                "DEPOSITS", "WITHDRAWALS", "WALLET" -> if (isAdmin) ControlCenterSection.WALLET else ControlCenterSection.OVERVIEW
                "TOURNAMENTS" -> ControlCenterSection.TOURNAMENTS
                "CHAMPIONSHIPS" -> ControlCenterSection.CHAMPIONSHIPS
                "RESULTS" -> ControlCenterSection.RESULTS
                "PLAYERS" -> ControlCenterSection.PLAYERS
                "BANNERS", "ANNOUNCEMENTS", "CONTENT" -> ControlCenterSection.CONTENT
                "SUPPORT" -> if (isAdmin) ControlCenterSection.SUPPORT else ControlCenterSection.OVERVIEW
                "CONFIG" -> if (isAdmin) ControlCenterSection.CONFIG else ControlCenterSection.OVERVIEW
                "RANKED", "SEASONS", "MISSIONS" -> if (isAdmin) ControlCenterSection.RANKED else ControlCenterSection.OVERVIEW
                "MODERATION", "BANS", "USERS" -> if (isAdmin) ControlCenterSection.MODERATION else ControlCenterSection.OVERVIEW
                "AUDIT" -> if (isAdmin) ControlCenterSection.AUDIT else ControlCenterSection.OVERVIEW
                else -> ControlCenterSection.OVERVIEW
            }
        )
    }

    var walletInitialTab by rememberSaveable(initialSectionKey) {
        mutableIntStateOf(
            when (initialSectionKey.uppercase()) {
                "WITHDRAWALS" -> 1
                "WALLET" -> 3
                else -> 0
            }
        )
    }

    // Selected individual tournament for 7-section deep management
    var selectedTournamentIdForDeepMgmt by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedTournamentForDeepMgmt = remember(allTournaments, selectedTournamentIdForDeepMgmt) {
        allTournaments.firstOrNull { it.id == selectedTournamentIdForDeepMgmt }
    }

    BackHandler(enabled = true) {
        when {
            selectedTournamentIdForDeepMgmt != null -> {
                selectedTournamentIdForDeepMgmt = null
            }
            activeSection != ControlCenterSection.OVERVIEW -> {
                activeSection = ControlCenterSection.OVERVIEW
            }
            else -> {
                onClose()
            }
        }
    }

    val manageableTournaments = remember(allTournaments, isAdmin, user.id) {
        allTournaments.filter { tour ->
            isAdmin ||
                tour.organizerId == user.id ||
                tour.organizerId == "org_official" ||
                tour.organizerId == "org_verified" ||
                tour.organizerId.isBlank()
        }
    }

    val liveTournaments = remember(manageableTournaments) {
        manageableTournaments.filter { categorizeTournamentStatusV21(it.status) == "CURRENT_LIVE" }
    }
    val upcomingTournaments = remember(manageableTournaments) {
        manageableTournaments.filter { categorizeTournamentStatusV21(it.status) == "UPCOMING" }
    }
    val completedTournaments = remember(manageableTournaments) {
        manageableTournaments.filter { categorizeTournamentStatusV21(it.status) == "COMPLETED" }
    }
    val cancelledTournaments = remember(manageableTournaments) {
        manageableTournaments.filter { categorizeTournamentStatusV21(it.status) == "CANCELLED" }
    }

    val pendingDepositsCount = allDeposits.count { it.status == "PENDING" }
    val pendingWithdrawalsCount = allWithdrawals.count { it.status == "PENDING" || it.status == "PROCESSING" }
    val openTicketsCount = allTickets.count { it.status != "RESOLVED" }
    val pendingRefundsCount = allRefundRequests.count { it.status == "PENDING" }
    val resultsTournamentIds = remember(allResults) { allResults.map { it.tournamentId }.toSet() }
    val tournamentsAwaitingResultsCount = manageableTournaments.count {
        categorizeTournamentStatusV21(it.status) in listOf("CURRENT_LIVE", "UPCOMING") &&
            it.id !in resultsTournamentIds
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .testTag("control_center_screen")
    ) {
        // Dedicated Control Center Top Bar
        Surface(
            color = appColors.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = {
                                when {
                                    selectedTournamentIdForDeepMgmt != null -> selectedTournamentIdForDeepMgmt = null
                                    activeSection != ControlCenterSection.OVERVIEW -> activeSection = ControlCenterSection.OVERVIEW
                                    else -> onClose()
                                }
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("btn_close_control_center")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = appColors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = selectedTournamentForDeepMgmt?.name
                                    ?: "Admin & Organizer Control Center",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedTournamentForDeepMgmt != null) {
                                    "Tournament Management • ${selectedTournamentForDeepMgmt.mode}"
                                } else {
                                    activeSection.subtitle
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(appColors.primaryAction.copy(alpha = 0.14f))
                                .border(1.dp, appColors.primaryAction.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("control_center_role_badge")
                        ) {
                            Text(
                                text = if (isAdmin) "ADMIN" else "ORGANIZER",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction
                            )
                        }

                        if (isAdmin) {
                            IconButton(
                                onClick = { viewModel.refreshAdminFinancialData() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Data",
                                    tint = appColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Section Navigation Bar (when not inside a single tournament detail view)
                if (selectedTournamentForDeepMgmt == null) {
                    val selectedIdx = availableSections.indexOf(activeSection).coerceAtLeast(0)
                    ScrollableTabRow(
                        selectedTabIndex = selectedIdx,
                        containerColor = appColors.surface,
                        contentColor = appColors.primaryAction,
                        edgePadding = 12.dp,
                        indicator = { tabPositions ->
                            if (selectedIdx < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    Modifier.tabIndicatorOffset(tabPositions[selectedIdx]),
                                    color = appColors.primaryAction,
                                    height = 2.5.dp
                                )
                            }
                        },
                        divider = { HorizontalDivider(color = appColors.divider) }
                    ) {
                        availableSections.forEach { section ->
                            val isSelected = activeSection == section
                            Tab(
                                selected = isSelected,
                                onClick = { activeSection = section },
                                modifier = Modifier.testTag("tab_cc_${section.key.lowercase()}"),
                                text = {
                                    Text(
                                        text = section.title,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) appColors.primaryAction else appColors.textSecondary
                                    )
                                }
                            )
                        }
                    }
                } else {
                    HorizontalDivider(color = appColors.divider)
                }
            }
        }

        // Body Content
        if (selectedTournamentForDeepMgmt != null) {
            IndividualTournamentManagementView(
                tournament = selectedTournamentForDeepMgmt,
                matches = allMatches.filter { it.tournamentId == selectedTournamentForDeepMgmt.id },
                results = allResults.filter { it.tournamentId == selectedTournamentForDeepMgmt.id },
                viewModel = viewModel,
                processingFinancialIds = processingFinancialIds,
                onOpenRoomMgmtModal = { onOpenRoomMgmtModal(selectedTournamentForDeepMgmt) },
                onOpenResultsModal = { onOpenResultsModal(selectedTournamentForDeepMgmt) },
                onOpenRosterModal = { onOpenRosterModal(selectedTournamentForDeepMgmt) },
                onRequestCancelTournament = { onRequestCancelTournament(selectedTournamentForDeepMgmt) },
                onRequestCancelMatch = onRequestCancelMatch
            )
        } else {
            when (activeSection) {
                ControlCenterSection.OVERVIEW -> {
                    ControlCenterOverviewSection(
                        isAdmin = isAdmin,
                        isOrganizer = isOrganizer,
                        totalTournaments = manageableTournaments.size,
                        liveCount = liveTournaments.size,
                        upcomingCount = upcomingTournaments.size,
                        completedCount = completedTournaments.size,
                        cancelledCount = cancelledTournaments.size,
                        pendingDepositsCount = pendingDepositsCount,
                        pendingWithdrawalsCount = pendingWithdrawalsCount,
                        tournamentsAwaitingResultsCount = tournamentsAwaitingResultsCount,
                        openTicketsCount = openTicketsCount,
                        pendingRefundsCount = pendingRefundsCount,
                        availableSections = availableSections,
                        onNavigateSection = { section, walletSubTab ->
                            if (walletSubTab != null) {
                                walletInitialTab = walletSubTab
                            }
                            activeSection = section
                        },
                        onCreateTournamentClick = { viewModel.showCreateTournamentDialog.value = true }
                    )
                }

                ControlCenterSection.TOURNAMENTS -> {
                    TournamentManagementSectionView(
                        liveTournaments = liveTournaments,
                        upcomingTournaments = upcomingTournaments,
                        completedTournaments = completedTournaments,
                        cancelledTournaments = cancelledTournaments,
                        allMatches = allMatches,
                        processingFinancialIds = processingFinancialIds,
                        onSelectTournamentDetail = { tour ->
                            viewModel.syncRegistrationsForTournament(tour.id)
                            selectedTournamentIdForDeepMgmt = tour.id
                        },
                        onCreateTournamentClick = { viewModel.showCreateTournamentDialog.value = true },
                        onOpenRoomMgmtModal = onOpenRoomMgmtModal,
                        onOpenResultsModal = onOpenResultsModal,
                        onOpenRosterModal = { tour ->
                            viewModel.syncRegistrationsForTournament(tour.id)
                            onOpenRosterModal(tour)
                        },
                        onRequestCancelTournament = onRequestCancelTournament,
                        onRequestCancelMatch = onRequestCancelMatch
                    )
                }

                ControlCenterSection.CHAMPIONSHIPS -> {
                    ChampionshipManagementSectionView(
                        tournaments = manageableTournaments,
                        allMatches = allMatches,
                        allResults = allResults,
                        onCreateChampionshipClick = { viewModel.showCreateTournamentDialog.value = true },
                        onManageTournament = { tour ->
                            viewModel.syncRegistrationsForTournament(tour.id)
                            selectedTournamentIdForDeepMgmt = tour.id
                        },
                        onOpenResultsModal = onOpenResultsModal,
                        onFinalizeChampionship = { tour ->
                            viewModel.finalizeChampionshipRewards(tour.id)
                        }
                    )
                }

                ControlCenterSection.RESULTS -> {
                    ResultsAndScoringSectionView(
                        tournaments = manageableTournaments.filter {
                            categorizeTournamentStatusV21(it.status) != "CANCELLED"
                        },
                        allResults = allResults,
                        onOpenResultsModal = onOpenResultsModal
                    )
                }

                ControlCenterSection.PLAYERS -> {
                    PlayerAndTeamManagementSectionView(
                        tournaments = manageableTournaments,
                        teams = allTeams,
                        results = allResults,
                        isAdmin = isAdmin,
                        onInspectSquad = { teamId -> viewModel.openSquadDetails(teamId) },
                        onAdminRenameSquad = { teamId, newName, newTag, _ ->
                            viewModel.adminRenameSquad(teamId, newName, newTag)
                        },
                        onAdminDeleteSquad = { teamId, reason ->
                            viewModel.adminDeleteSquad(teamId, reason)
                        },
                        onOpenRosterModal = { tour ->
                            viewModel.syncRegistrationsForTournament(tour.id)
                            onOpenRosterModal(tour)
                        }
                    )
                }

                ControlCenterSection.WALLET -> {
                    if (isAdmin) {
                        WalletAndPaymentsSectionView(
                            initialTab = walletInitialTab,
                            allDeposits = allDeposits,
                            allWithdrawals = allWithdrawals,
                            allRefunds = allRefundRequests,
                            walletSettings = walletSettings ?: WalletSettingsEntity(),
                            processingFinancialIds = processingFinancialIds,
                            viewModel = viewModel,
                            onRequestRejectDeposit = onRequestRejectDeposit,
                            onRequestCompleteWithdrawal = onRequestCompleteWithdrawal,
                            onRequestRejectWithdrawal = onRequestRejectWithdrawal
                        )
                    }
                }

                ControlCenterSection.CONTENT -> {
                    CommunicationAndContentSectionView(
                        isAdmin = isAdmin,
                        banners = allHomeBanners,
                        tournaments = allTournaments,
                        viewModel = viewModel
                    )
                }

                ControlCenterSection.SUPPORT -> {
                    if (isAdmin) {
                        CommunityAndSupportSectionView(
                            tickets = allTickets,
                            teams = allTeams,
                            onResolveTicket = { ticketId ->
                                viewModel.updateTicketStatus(ticketId, "RESOLVED")
                            }
                        )
                    }
                }

                ControlCenterSection.CONFIG -> {
                    if (isAdmin) {
                        ConfigurationSectionView(
                            walletSettings = walletSettings ?: WalletSettingsEntity(),
                            viewModel = viewModel
                        )
                    }
                }

                ControlCenterSection.RANKED -> {
                    if (isAdmin) {
                        val activeSeason by viewModel.activeSeason.collectAsState()
                        val rankedSeasons by viewModel.rankedSeasons.collectAsState()
                        val rankTierConfigs by viewModel.rankTierConfigs.collectAsState()
                        val missions by viewModel.missions.collectAsState()
                        val isTransitioningSeason by viewModel.isTransitioningSeason.collectAsState()
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(vertical = 14.dp)
                        ) {
                            item {
                                com.example.ui.components.AdminRankAndSeasonSection(
                                    activeSeason = activeSeason,
                                    seasons = rankedSeasons,
                                    tierConfigs = rankTierConfigs,
                                    missions = missions,
                                    onSaveSeason = { viewModel.upsertRankedSeason(it) },
                                    onCloseSeasonAndStartNext = { closedId, nextSeason ->
                                        viewModel.closeSeasonAndStartNext(closedId, nextSeason)
                                    },
                                    onSaveTierConfig = { viewModel.upsertRankTierConfig(it) },
                                    onSaveMission = { viewModel.upsertMission(it) },
                                    isTransitioningSeason = isTransitioningSeason,
                                    onActivateSeason = { viewModel.activateRankedSeason(it) }
                                )
                            }
                        }
                    }
                }

                ControlCenterSection.MODERATION -> {
                    if (isAdmin) {
                        AdminModerationSection(
                            currentAdmin = user,
                            viewModel = viewModel
                        )
                    }
                }

                ControlCenterSection.AUDIT -> {
                    if (isAdmin) {
                        ActivityAndAuditLogsSectionView(
                            deposits = allDeposits,
                            withdrawals = allWithdrawals,
                            tournaments = allTournaments,
                            ledger = allLedgerTransactions
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlCenterOverviewSection(
    isAdmin: Boolean,
    isOrganizer: Boolean,
    totalTournaments: Int,
    liveCount: Int,
    upcomingCount: Int,
    completedCount: Int,
    cancelledCount: Int,
    pendingDepositsCount: Int,
    pendingWithdrawalsCount: Int,
    tournamentsAwaitingResultsCount: Int,
    openTicketsCount: Int,
    pendingRefundsCount: Int,
    availableSections: List<ControlCenterSection>,
    onNavigateSection: (ControlCenterSection, Int?) -> Unit,
    onCreateTournamentClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    val totalPendingRequests = pendingDepositsCount + pendingWithdrawalsCount + openTicketsCount + pendingRefundsCount

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        // 1. Summary Statistics Grid
        item {
            Text(
                text = "SUMMARY STATISTICS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = appColors.textSecondary,
                    letterSpacing = 0.8.sp
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Total Events",
                        value = "$totalTournaments",
                        accentColor = appColors.primaryAction,
                        onClick = { onNavigateSection(ControlCenterSection.TOURNAMENTS, null) }
                    )
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Current / Live",
                        value = "$liveCount",
                        accentColor = StatusSuccess,
                        onClick = { onNavigateSection(ControlCenterSection.TOURNAMENTS, null) }
                    )
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Upcoming",
                        value = "$upcomingCount",
                        accentColor = appColors.primaryAction,
                        onClick = { onNavigateSection(ControlCenterSection.TOURNAMENTS, null) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Completed",
                        value = "$completedCount",
                        accentColor = BooyahGold,
                        onClick = { onNavigateSection(ControlCenterSection.TOURNAMENTS, null) }
                    )
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Cancelled",
                        value = "$cancelledCount",
                        accentColor = StatusError,
                        onClick = { onNavigateSection(ControlCenterSection.TOURNAMENTS, null) }
                    )
                    SummaryMetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Pending Actions",
                        value = "$totalPendingRequests",
                        accentColor = if (totalPendingRequests > 0) StatusWarning else appColors.textSecondary,
                        onClick = {
                            if (isAdmin) onNavigateSection(ControlCenterSection.WALLET, 0)
                            else onNavigateSection(ControlCenterSection.TOURNAMENTS, null)
                        }
                    )
                }
            }
        }

        // 2. Quick Actions
        item {
            Text(
                text = "QUICK ACTIONS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = appColors.textSecondary,
                    letterSpacing = 0.8.sp
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCreateTournamentClick,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_host_new_tournament")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Tournament", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = { onNavigateSection(ControlCenterSection.RESULTS, null) },
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Leaderboard, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Manage Results", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp, maxLines = 1)
                }
            }
            if (isAdmin) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onNavigateSection(ControlCenterSection.CONTENT, null) },
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Broadcast Alert", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { onNavigateSection(ControlCenterSection.CONFIG, null) },
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("App Settings", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        // 3. Pending Actions Queue
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "PENDING ACTIONS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            letterSpacing = 0.8.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (isAdmin) {
                        PendingActionRow(
                            title = "Deposits Awaiting Verification",
                            count = pendingDepositsCount,
                            badgeColor = if (pendingDepositsCount > 0) StatusWarning else appColors.textSecondary,
                            onClick = { onNavigateSection(ControlCenterSection.WALLET, 0) }
                        )
                        HorizontalDivider(color = appColors.divider)
                        PendingActionRow(
                            title = "Withdrawals Awaiting Approval",
                            count = pendingWithdrawalsCount,
                            badgeColor = if (pendingWithdrawalsCount > 0) appColors.primaryAction else appColors.textSecondary,
                            onClick = { onNavigateSection(ControlCenterSection.WALLET, 1) }
                        )
                        HorizontalDivider(color = appColors.divider)
                    }

                    PendingActionRow(
                        title = "Tournaments Awaiting Results Publication",
                        count = tournamentsAwaitingResultsCount,
                        badgeColor = if (tournamentsAwaitingResultsCount > 0) BooyahGold else appColors.textSecondary,
                        onClick = { onNavigateSection(ControlCenterSection.RESULTS, null) }
                    )

                    if (isAdmin) {
                        HorizontalDivider(color = appColors.divider)
                        PendingActionRow(
                            title = "Support Tickets Awaiting Response",
                            count = openTicketsCount,
                            badgeColor = if (openTicketsCount > 0) StatusError else appColors.textSecondary,
                            onClick = { onNavigateSection(ControlCenterSection.SUPPORT, null) }
                        )
                        HorizontalDivider(color = appColors.divider)
                        PendingActionRow(
                            title = "Refund Requests Requiring Attention",
                            count = pendingRefundsCount,
                            badgeColor = if (pendingRefundsCount > 0) StatusWarning else appColors.textSecondary,
                            onClick = { onNavigateSection(ControlCenterSection.WALLET, 2) }
                        )
                    }
                }
            }
        }

        // 4. All Management Sections Directory
        item {
            Text(
                text = "MANAGEMENT SECTIONS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = appColors.textSecondary,
                    letterSpacing = 0.8.sp
                )
            )
        }

        items(availableSections.filter { it != ControlCenterSection.OVERVIEW }) { section ->
            val icon = when (section) {
                ControlCenterSection.TOURNAMENTS -> Icons.Default.EmojiEvents
                ControlCenterSection.CHAMPIONSHIPS -> Icons.Default.MilitaryTech
                ControlCenterSection.RESULTS -> Icons.Default.Leaderboard
                ControlCenterSection.PLAYERS -> Icons.Default.Group
                ControlCenterSection.WALLET -> Icons.Default.AccountBalanceWallet
                ControlCenterSection.CONTENT -> Icons.Default.Campaign
                ControlCenterSection.SUPPORT -> Icons.Default.SupportAgent
                ControlCenterSection.CONFIG -> Icons.Default.Settings
                ControlCenterSection.MODERATION -> Icons.Default.Block
                ControlCenterSection.AUDIT -> Icons.Default.History
                else -> Icons.Default.VerifiedUser
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateSection(section, null) }
                    .testTag("card_cc_section_${section.key.lowercase()}"),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(appColors.primaryAction.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = appColors.primaryAction,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = section.title,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 14.sp
                            )
                            Text(
                                text = section.subtitle,
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = appColors.textTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    color = accentColor
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = appColors.textSecondary,
                    fontSize = 10.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PendingActionRow(
    title: String,
    count: Int,
    badgeColor: Color,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = appColors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$count",
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = appColors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Priority 3: Tournament Management Redesign
 * Strictly separates tournaments into 4 status categories:
 * 1. Current / Live
 * 2. Upcoming
 * 3. Completed (never mixes cancelled tournaments)
 * 4. Cancelled
 */
@Composable
private fun TournamentManagementSectionView(
    liveTournaments: List<TournamentEntity>,
    upcomingTournaments: List<TournamentEntity>,
    completedTournaments: List<TournamentEntity>,
    cancelledTournaments: List<TournamentEntity>,
    allMatches: List<TournamentMatchEntity>,
    processingFinancialIds: Set<String>,
    onSelectTournamentDetail: (TournamentEntity) -> Unit,
    onCreateTournamentClick: () -> Unit,
    onOpenRoomMgmtModal: (TournamentEntity) -> Unit,
    onOpenResultsModal: (TournamentEntity) -> Unit,
    onOpenRosterModal: (TournamentEntity) -> Unit,
    onRequestCancelTournament: (TournamentEntity) -> Unit,
    onRequestCancelMatch: (TournamentMatchEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    var selectedStatusCategory by rememberSaveable { mutableStateOf("UPCOMING") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var formatFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, SOLO, DUO, SQUAD

    val statusTabs = listOf(
        "CURRENT_LIVE" to "Current / Live (${liveTournaments.size})",
        "UPCOMING" to "Upcoming (${upcomingTournaments.size})",
        "COMPLETED" to "Completed (${completedTournaments.size})",
        "CANCELLED" to "Cancelled (${cancelledTournaments.size})"
    )

    val baseList = when (selectedStatusCategory) {
        "CURRENT_LIVE" -> liveTournaments
        "UPCOMING" -> upcomingTournaments
        "COMPLETED" -> completedTournaments
        "CANCELLED" -> cancelledTournaments
        else -> upcomingTournaments
    }

    val filteredList = remember(baseList, searchQuery, formatFilter) {
        baseList.filter { t ->
            val matchesSearch = searchQuery.isBlank() ||
                t.name.contains(searchQuery, ignoreCase = true) ||
                t.id.contains(searchQuery, ignoreCase = true) ||
                t.mapName.contains(searchQuery, ignoreCase = true)
            val matchesFormat = formatFilter == "ALL" ||
                t.mode.contains(formatFilter, ignoreCase = true)
            matchesSearch && matchesFormat
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOURNAMENT MANAGEMENT",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary
                        )
                    )
                    Text(
                        text = "Tap any tournament to manage overview, roster, rooms, schedule, results & refunds.",
                        color = appColors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onCreateTournamentClick,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("btn_host_new_tournament")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CREATE", fontWeight = FontWeight.Black, color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // 4 Status Category Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(statusTabs) { (key, label) ->
                    val isSelected = selectedStatusCategory == key
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedStatusCategory = key },
                        label = {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = appColors.primaryAction,
                            selectedLabelColor = Color.White,
                            containerColor = appColors.surface,
                            labelColor = appColors.textSecondary
                        ),
                        border = BorderStroke(1.dp, if (isSelected) appColors.primaryAction else appColors.border),
                        modifier = Modifier.testTag("chip_tour_cat_${key.lowercase()}")
                    )
                }
            }
        }

        // Search & Format Filters
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by tournament name, ID, or map...", color = appColors.placeholder, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.primaryAction) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = appColors.textSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.surface,
                    unfocusedContainerColor = appColors.surface,
                    focusedBorderColor = appColors.primaryAction,
                    unfocusedBorderColor = appColors.border,
                    focusedTextColor = appColors.textPrimary,
                    unfocusedTextColor = appColors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("ALL", "SOLO", "DUO", "SQUAD")) { fmt ->
                    val selected = formatFilter == fmt
                    FilterChip(
                        selected = selected,
                        onClick = { formatFilter = fmt },
                        label = { Text(fmt, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = appColors.primaryAction.copy(alpha = 0.16f),
                            selectedLabelColor = appColors.primaryAction,
                            containerColor = appColors.surface,
                            labelColor = appColors.textSecondary
                        ),
                        border = BorderStroke(1.dp, if (selected) appColors.primaryAction else appColors.border)
                    )
                }
            }
        }

        if (filteredList.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = appColors.textTertiary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Tournaments in This Category",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Switch status tabs above or tap CREATE to publish a new tournament.",
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(filteredList, key = { it.id }) { tour ->
                val tourMatches = allMatches.filter { it.tournamentId == tour.id }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTournamentDetail(tour) },
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tour.name,
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "${tour.mode} • ${tour.mapName} • Slots: ${tour.registeredSlots}/${tour.maxSlots}",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            StatusPillBadge(status = tour.status, tag = "badge_tour_status_${tour.id}")
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Prize: ${kotlin.math.round(tour.prizePool).toInt()} AC • Entry: ${if (tour.entryFee <= 0.0) "FREE" else "${kotlin.math.round(tour.entryFee).toInt()} AC"}",
                                color = appColors.primaryAction,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = DateTimeUtils.formatDateTimeIST(tour.matchTimeMillis),
                                color = appColors.textTertiary,
                                fontSize = 10.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action Buttons (Scoped to active/completed tournaments, hidden on cancelled)
                        if (categorizeTournamentStatusV21(tour.status) != "CANCELLED") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onOpenRoomMgmtModal(tour) },
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .testTag("btn_room_mgmt_${tour.id}")
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("MANAGE ROOMS", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 11.sp, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = { onOpenResultsModal(tour) },
                                    border = BorderStroke(1.dp, appColors.border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .testTag("btn_record_results_${tour.id}")
                                ) {
                                    Text(
                                        text = if (tour.status == "COMPLETED") "EDIT RESULTS" else "RECORD RESULTS",
                                        fontWeight = FontWeight.Bold,
                                        color = appColors.textPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenRosterModal(tour) },
                                border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("btn_view_roster_${tour.id}")
                            ) {
                                Icon(Icons.Default.Group, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ROSTER", fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { onSelectTournamentDetail(tour) },
                                border = BorderStroke(1.dp, appColors.border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Text("OPEN FULL MANAGE", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp)
                            }
                        }

                        if (categorizeTournamentStatusV21(tour.status) !in listOf("CANCELLED", "COMPLETED")) {
                            val isCancellingTour = "cancel_tour_${tour.id}" in processingFinancialIds
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { if (!isCancellingTour) onRequestCancelTournament(tour) },
                                enabled = !isCancellingTour,
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("btn_cancel_tour_${tour.id}")
                            ) {
                                Icon(Icons.Default.Cancel, contentDescription = null, tint = StatusError, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCancellingTour) "CANCELLING & REFUNDING..." else "CANCEL TOURNAMENT & REFUND",
                                    fontWeight = FontWeight.Bold,
                                    color = StatusError,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (tourMatches.isNotEmpty() && categorizeTournamentStatusV21(tour.status) != "CANCELLED") {
                            Spacer(modifier = Modifier.height(8.dp))
                            tourMatches.forEach { match ->
                                val startIST = DateTimeUtils.formatTimeIST(match.startTimeMillis)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• ${match.name} ($startIST)",
                                        fontSize = 11.sp,
                                        color = appColors.textSecondary
                                    )
                                    if (match.status !in listOf("ABANDONED", "CANCELLED", "COMPLETED")) {
                                        Text(
                                            text = "CANCEL",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = StatusError,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(3.dp))
                                                .clickable { onRequestCancelMatch(match) }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                                .testTag("btn_cancel_match_${match.id}")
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
}

/**
 * Individual Tournament Management Page with 7 clearly separated sections:
 * 1. Overview
 * 2. Registrations & Participants
 * 3. Custom Room Management (scoped inside the tournament)
 * 4. Match Schedule
 * 5. Results & Scoring
 * 6. Payments & Refunds
 * 7. Tournament Settings
 */
@Composable
private fun IndividualTournamentManagementView(
    tournament: TournamentEntity,
    matches: List<TournamentMatchEntity>,
    results: List<TournamentResultEntity>,
    viewModel: ArenaXViewModel,
    processingFinancialIds: Set<String>,
    onOpenRoomMgmtModal: () -> Unit,
    onOpenResultsModal: () -> Unit,
    onOpenRosterModal: () -> Unit,
    onRequestCancelTournament: () -> Unit,
    onRequestCancelMatch: (TournamentMatchEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    val registrations by viewModel.getRegistrationsForTournament(tournament.id).collectAsState(initial = emptyList())
    var selectedTabIdx by rememberSaveable(tournament.id) { mutableIntStateOf(0) }
    val subSections = listOf(
        "Overview",
        "Registrations (${registrations.size})",
        "Custom Room",
        "Match Schedule (${matches.size})",
        "Results & Scoring",
        "Payments & Refunds",
        "Settings"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTabIdx,
            containerColor = appColors.surface,
            contentColor = appColors.primaryAction,
            edgePadding = 12.dp,
            indicator = { tabPositions ->
                if (selectedTabIdx < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIdx]),
                        color = appColors.primaryAction,
                        height = 2.5.dp
                    )
                }
            },
            divider = { HorizontalDivider(color = appColors.divider) }
        ) {
            subSections.forEachIndexed { idx, title ->
                val isSelected = selectedTabIdx == idx
                Tab(
                    selected = isSelected,
                    onClick = { selectedTabIdx = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) appColors.primaryAction else appColors.textSecondary
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            when (selectedTabIdx) {
                0 -> {
                    // 1. Overview
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("TOURNAMENT OVERVIEW", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                    StatusPillBadge(status = tournament.status)
                                }
                                HorizontalDivider(color = appColors.divider)
                                DetailKeyValueRow("Tournament ID", tournament.id)
                                DetailKeyValueRow("Game Mode", tournament.mode)
                                DetailKeyValueRow("Map", tournament.mapName)
                                DetailKeyValueRow("Prize Pool", "${kotlin.math.round(tournament.prizePool).toInt()} AC (₹${kotlin.math.round(tournament.prizePool).toInt()})")
                                DetailKeyValueRow("Entry Fee", if (tournament.entryFee <= 0.0) "FREE" else "${kotlin.math.round(tournament.entryFee).toInt()} AC")
                                DetailKeyValueRow("Per-Kill Bounty", "${kotlin.math.round(tournament.rewardPerKill).toInt()} AC")
                                DetailKeyValueRow("Slots", "${registrations.size} / ${tournament.maxSlots}")
                                DetailKeyValueRow("Scheduled Start (IST)", DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis))
                            }
                        }
                    }
                }

                1 -> {
                    // 2. Registrations & Participants
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CONFIRMED PARTICIPANTS (${registrations.size}/${tournament.maxSlots})",
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                fontSize = 13.sp
                            )
                            OutlinedButton(
                                onClick = onOpenRosterModal,
                                border = BorderStroke(1.dp, appColors.primaryAction),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Full Roster Modal", color = appColors.primaryAction, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (registrations.isEmpty()) {
                        item {
                            Text("No registrations recorded for this tournament yet.", color = appColors.textSecondary, fontSize = 12.sp)
                        }
                    } else {
                        items(registrations) { reg ->
                            val decoded = remember(reg.teammateIgnList, reg.playerIgn, reg.playerUid) {
                                RosterCodec.decodeRoster(reg.teammateIgnList, reg.playerIgn, reg.playerUid)
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Slot #${reg.slotNumber} • ${reg.teamName}", fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 12.sp)
                                        Text(reg.status, fontWeight = FontWeight.Bold, color = StatusSuccess, fontSize = 11.sp)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Captain: ${decoded.captain.ign} (UID: ${decoded.captain.uid})", color = appColors.textPrimary, fontSize = 11.sp)
                                    if (decoded.participants.size > 1) {
                                        Text("Roster: ${decoded.toDisplaySummary()}", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // 3. Custom Room Management (Scoped strictly inside this tournament)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("CUSTOM ROOM CREDENTIALS", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                Text(
                                    text = "Configure Custom Room ID & Password for this tournament. Credentials are encrypted and revealed only to confirmed registered players once published.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                                DetailKeyValueRow("Publication Status", if (tournament.roomReleased) "PUBLISHED TO PLAYERS" else "CONFIDENTIAL DRAFT")
                                Button(
                                    onClick = onOpenRoomMgmtModal,
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("CONFIGURE / PUBLISH ROOM CREDENTIALS", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // 4. Match Schedule
                    item {
                        Text("MATCH SCHEDULE (${matches.size})", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                    }
                    if (matches.isEmpty()) {
                        item {
                            Text("Single-match tournament scheduled at ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)}.", color = appColors.textSecondary, fontSize = 12.sp)
                        }
                    } else {
                        items(matches) { match ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Match #${match.matchNumber}: ${match.name}", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                        Text("${match.mapName} • ${DateTimeUtils.formatDateTimeIST(match.startTimeMillis)}", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                    if (match.status !in listOf("CANCELLED", "ABANDONED", "COMPLETED")) {
                                        OutlinedButton(
                                            onClick = { onRequestCancelMatch(match) },
                                            border = BorderStroke(1.dp, StatusError),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("CANCEL", color = StatusError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        StatusPillBadge(status = match.status)
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    // 5. Results & Scoring
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("RESULTS & REWARD DISTRIBUTION", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                Text(
                                    text = "Record placement ranks, kills, and automatically distribute winner prizes and per-kill Arena Coin bounties.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                                Button(
                                    onClick = onOpenResultsModal,
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Leaderboard, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (results.isNotEmpty()) "EDIT PUBLISHED RESULTS (${results.size})" else "RECORD & PUBLISH RESULTS",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                5 -> {
                    // 6. Payments & Refunds
                    item {
                        val totalCollectedAc = registrations.size * kotlin.math.round(tournament.entryFee).toInt()
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("PAYMENTS & REFUND CONTROLS", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                DetailKeyValueRow("Confirmed Paid Entries", "${registrations.size}")
                                DetailKeyValueRow("Total Entry Pool Collected", "$totalCollectedAc AC")
                                if (categorizeTournamentStatusV21(tournament.status) !in listOf("CANCELLED", "COMPLETED")) {
                                    val isCancelling = "cancel_tour_${tournament.id}" in processingFinancialIds
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { if (!isCancelling) onRequestCancelTournament() },
                                        enabled = !isCancelling,
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (isCancelling) "CANCELLING & REFUNDING..." else "CANCEL TOURNAMENT & REFUND ALL PLAYERS",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                6 -> {
                    // 7. Tournament Settings
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("TOURNAMENT STATUS & SETTINGS", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                Text("Update live tournament lifecycle state:", color = appColors.textSecondary, fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("REGISTRATION_OPEN", "ONGOING", "COMPLETED").forEach { st ->
                                        val isCurrent = tournament.status.equals(st, ignoreCase = true)
                                        FilterChip(
                                            selected = isCurrent,
                                            onClick = { viewModel.updateTournamentStatus(tournament.id, st) },
                                            label = { Text(st.replace("_", " "), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = appColors.primaryAction,
                                                selectedLabelColor = Color.White,
                                                containerColor = appColors.cardElevated,
                                                labelColor = appColors.textSecondary
                                            )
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
}

@Composable
private fun ChampionshipManagementSectionView(
    tournaments: List<TournamentEntity>,
    allMatches: List<TournamentMatchEntity>,
    allResults: List<TournamentResultEntity>,
    onCreateChampionshipClick: () -> Unit,
    onManageTournament: (TournamentEntity) -> Unit,
    onOpenResultsModal: (TournamentEntity) -> Unit,
    onFinalizeChampionship: (TournamentEntity) -> Unit = {}
) {
    val appColors = LocalAppColors.current
    val activeChampionships = remember(tournaments) {
        tournaments.filter { categorizeTournamentStatusV21(it.status) != "CANCELLED" }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CHAMPIONSHIPS & SERIES", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
                    Text("Manage single-match and multi-stage championships (Qualifiers, Semi-Finals, Grand Finals).", color = appColors.textSecondary, fontSize = 11.sp)
                }
                Button(
                    onClick = onCreateChampionshipClick,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("NEW SERIES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        if (activeChampionships.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border)
                ) {
                    Text(
                        text = "No championships created yet. Tap NEW SERIES to create a single-match or multi-match championship.",
                        color = appColors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(activeChampionships) { tour ->
                val matches = allMatches.filter {
                    it.tournamentId == tour.id && !it.status.equals("CANCELLED", ignoreCase = true)
                }
                val tourResults = allResults.filter { it.tournamentId == tour.id }
                val isMultiMatch = com.example.util.EsportsScoringEngine.isMultiMatchChampionship(tour, matches.size)
                val verifiedMatchCount = matches.count { m ->
                    m.status.equals("FINISHED", ignoreCase = true) ||
                        m.status.equals("COMPLETED", ignoreCase = true) ||
                        tourResults.any { r ->
                            r.matchId == m.id &&
                                (r.verificationStatus == "VERIFIED" ||
                                    r.payoutStatus == "DISTRIBUTED" ||
                                    r.payoutStatus == "PAID" ||
                                    r.payoutStatus == "CHAMPIONSHIP_PENDING_FINAL")
                        }
                }
                val readyToFinalize = isMultiMatch &&
                    matches.isNotEmpty() &&
                    verifiedMatchCount >= matches.size &&
                    !tour.status.equals("COMPLETED", ignoreCase = true)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, if (readyToFinalize) ElectricCyan else appColors.border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tour.name, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 14.sp)
                                Text(
                                    text = "${if (matches.size > 1) "Multi-Match Series (${matches.size} Matches)" else "Single-Match Championship"} • ${tour.mode}",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            }
                            StatusPillBadge(status = tour.status)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Prize Pool: ${kotlin.math.round(tour.prizePool).toInt()} AC • Registered: ${tour.registeredSlots}/${tour.maxSlots} • Published Rows: ${tourResults.size}",
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                        if (isMultiMatch && matches.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (tour.status.equals("COMPLETED", ignoreCase = true)) {
                                    "All ${matches.size} matches verified • Final championship rewards credited"
                                } else {
                                    "Match Progress: $verifiedMatchCount / ${matches.size} Verified • Rewards credit on finalization"
                                },
                                color = if (readyToFinalize || tour.status.equals("COMPLETED", ignoreCase = true)) NeonGreen else ElectricCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onManageTournament(tour) },
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("MANAGE STAGES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { onOpenResultsModal(tour) },
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("STANDINGS & RESULTS", color = appColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        if (readyToFinalize) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onFinalizeChampionship(tour) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_cc_finalize_championship_${tour.id}")
                            ) {
                                Text("FINALIZE CHAMPIONSHIP & CREDIT REWARDS", color = VoidBlack, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsAndScoringSectionView(
    tournaments: List<TournamentEntity>,
    allResults: List<TournamentResultEntity>,
    onOpenResultsModal: (TournamentEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("RESULTS & SCORING DASHBOARD", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
            Text(
                text = "Supports BR Solo/Duo/Squad placement + kill points, Clash Squad 1v1/2v2/4v4 round scores, Lone Wolf, and Headshot/One Tap formats.",
                color = appColors.textSecondary,
                fontSize = 11.sp
            )
        }
        items(tournaments) { tour ->
            val count = allResults.count { it.tournamentId == tour.id }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tour.name, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                        Text("${tour.mode} • ${tour.mapName} • $count Result Rows", color = appColors.textSecondary, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { onOpenResultsModal(tour) },
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (count > 0) "EDIT RESULTS" else "ENTER RESULTS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAndTeamManagementSectionView(
    tournaments: List<TournamentEntity>,
    teams: List<com.example.data.local.TeamEntity>,
    results: List<TournamentResultEntity>,
    isAdmin: Boolean = false,
    onInspectSquad: (String) -> Unit = {},
    onAdminRenameSquad: (teamId: String, newName: String, newTag: String, reason: String) -> Unit = { _, _, _, _ -> },
    onAdminDeleteSquad: (teamId: String, reason: String) -> Unit = { _, _ -> },
    onOpenRosterModal: (TournamentEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    var search by rememberSaveable { mutableStateOf("") }
    var teamToRename by remember { mutableStateOf<com.example.data.local.TeamEntity?>(null) }
    var renameNameInput by remember { mutableStateOf("") }
    var renameTagInput by remember { mutableStateOf("") }
    var renameReasonInput by remember { mutableStateOf("Admin moderation") }

    var teamToDelete by remember { mutableStateOf<com.example.data.local.TeamEntity?>(null) }
    var deleteReasonInput by remember { mutableStateOf("Violates community guidelines") }

    val filteredTeams = remember(teams, search) {
        teams.filter {
            search.isBlank() ||
                it.name.contains(search, ignoreCase = true) ||
                it.tag.contains(search, ignoreCase = true) ||
                it.leaderIgn.contains(search, ignoreCase = true) ||
                it.id.contains(search, ignoreCase = true)
        }
    }

    if (teamToRename != null) {
        val target = teamToRename!!
        AlertDialog(
            onDismissRequest = { teamToRename = null },
            containerColor = appColors.surface,
            title = {
                Text(
                    text = "ADMIN RENAME SQUAD",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Current: ${target.name} [${target.tag}]",
                        color = appColors.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = renameNameInput,
                        onValueChange = { renameNameInput = it },
                        label = { Text("New Squad Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_admin_rename_squad_name")
                    )
                    OutlinedTextField(
                        value = renameTagInput,
                        onValueChange = { renameTagInput = it.take(5).uppercase() },
                        label = { Text("Squad Tag (2-5 chars)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_admin_rename_squad_tag")
                    )
                    OutlinedTextField(
                        value = renameReasonInput,
                        onValueChange = { renameReasonInput = it },
                        label = { Text("Audit Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAdminRenameSquad(target.id, renameNameInput.trim(), renameTagInput.trim(), renameReasonInput.trim())
                        teamToRename = null
                    },
                    enabled = renameNameInput.trim().length >= 2,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    modifier = Modifier.testTag("btn_confirm_admin_rename_squad")
                ) {
                    Text("SAVE NAME", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { teamToRename = null }) {
                    Text("CANCEL", color = appColors.textSecondary)
                }
            }
        )
    }

    if (teamToDelete != null) {
        val target = teamToDelete!!
        AlertDialog(
            onDismissRequest = { teamToDelete = null },
            containerColor = appColors.surface,
            title = {
                Text(
                    text = "DELETE SQUAD PERMANENTLY?",
                    fontWeight = FontWeight.Black,
                    color = StatusError,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This will permanently delete squad '${target.name}' [${target.tag}], remove its member roster, and clear its recruitment posts. Player accounts will NOT be deleted.",
                        color = appColors.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = deleteReasonInput,
                        onValueChange = { deleteReasonInput = it },
                        label = { Text("Moderation Audit Reason") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_admin_delete_squad_reason")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAdminDeleteSquad(target.id, deleteReasonInput.trim())
                        teamToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("btn_confirm_admin_delete_squad")
                ) {
                    Text("DELETE SQUAD", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { teamToDelete = null }) {
                    Text("CANCEL", color = appColors.textSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("PLAYER & SQUAD DIRECTORY", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search squads by name, tag, leader IGN, or ID...", color = appColors.placeholder, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.primaryAction) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_admin_search_squads")
            )
        }

        item {
            Text("REGISTERED SQUADS (${filteredTeams.size})", fontWeight = FontWeight.Bold, color = appColors.textSecondary, fontSize = 11.sp)
        }

        if (filteredTeams.isEmpty()) {
            item {
                Text("No squads matching search filter.", color = appColors.textSecondary, fontSize = 12.sp)
            }
        } else {
            items(filteredTeams, key = { it.id }) { team ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_squad_card_${team.id}"),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${team.name} [${team.tag}]",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Leader: ${team.leaderIgn.ifBlank { "Assigned" }} • ID: ${team.id.take(12)}",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(appColors.primaryAction.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("ACTIVE SQUAD", color = appColors.primaryAction, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onInspectSquad(team.id) },
                                border = BorderStroke(1.dp, appColors.border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_admin_inspect_squad_${team.id}")
                            ) {
                                Text("INSPECT", color = appColors.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (isAdmin) {
                                OutlinedButton(
                                    onClick = {
                                        renameNameInput = team.name
                                        renameTagInput = team.tag
                                        renameReasonInput = "Admin moderation"
                                        teamToRename = team
                                    },
                                    border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("btn_admin_rename_squad_${team.id}")
                                ) {
                                    Text("RENAME", color = appColors.primaryAction, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        deleteReasonInput = "Admin squad moderation"
                                        teamToDelete = team
                                    },
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("btn_admin_delete_squad_${team.id}")
                                ) {
                                    Text("DELETE", color = StatusError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("TOURNAMENT PARTICIPANT ROSTERS", fontWeight = FontWeight.Bold, color = appColors.textSecondary, fontSize = 11.sp)
        }

        items(tournaments.take(15)) { tour ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tour.name, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                        Text("Registered Slots: ${tour.registeredSlots}/${tour.maxSlots}", color = appColors.textSecondary, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenRosterModal(tour) },
                        border = BorderStroke(1.dp, appColors.primaryAction),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("INSPECT ROSTER", color = appColors.primaryAction, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletAndPaymentsSectionView(
    initialTab: Int,
    allDeposits: List<WalletDepositEntity>,
    allWithdrawals: List<WalletWithdrawalEntity>,
    allRefunds: List<com.example.data.local.RefundRequestEntity>,
    walletSettings: WalletSettingsEntity,
    processingFinancialIds: Set<String>,
    viewModel: ArenaXViewModel,
    onRequestRejectDeposit: (WalletDepositEntity) -> Unit,
    onRequestCompleteWithdrawal: (WalletWithdrawalEntity) -> Unit,
    onRequestRejectWithdrawal: (WalletWithdrawalEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var depositFilter by rememberSaveable { mutableStateOf("ALL") }
    var withdrawalFilter by rememberSaveable { mutableStateOf("ALL") }

    val walletTabs = listOf(
        "Deposits (${allDeposits.count { it.status == "PENDING" }})",
        "Withdrawals (${allWithdrawals.count { it.status == "PENDING" || it.status == "PROCESSING" }})",
        "Refunds (${allRefunds.count { it.status == "PENDING" }})",
        "UPI & QR Settings"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = appColors.surface,
            contentColor = appColors.primaryAction,
            edgePadding = 12.dp
        ) {
            walletTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) appColors.primaryAction else appColors.textSecondary
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val depFilters = listOf(
                                "ALL" to "All (${allDeposits.size})",
                                "PENDING" to "Pending (${allDeposits.count { it.status == "PENDING" }})",
                                "APPROVED" to "Approved (${allDeposits.count { it.status == "APPROVED" }})",
                                "REJECTED" to "Rejected (${allDeposits.count { it.status == "REJECTED" }})"
                            )
                            items(depFilters) { (key, label) ->
                                val isSelected = depositFilter == key
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { depositFilter = key },
                                    label = { Text(label, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = appColors.primaryAction,
                                        selectedLabelColor = Color.White,
                                        containerColor = appColors.surface,
                                        labelColor = appColors.textSecondary
                                    ),
                                    modifier = Modifier.testTag("chip_dep_filter_${key.lowercase()}")
                                )
                            }
                        }
                    }
                    val filteredDeposits = when (depositFilter) {
                        "PENDING" -> allDeposits.filter { it.status == "PENDING" }
                        "APPROVED" -> allDeposits.filter { it.status == "APPROVED" }
                        "REJECTED" -> allDeposits.filter { it.status == "REJECTED" }
                        else -> allDeposits
                    }
                    if (filteredDeposits.isEmpty()) {
                        item {
                            Text("No deposit requests in this category.", color = appColors.textSecondary, fontSize = 12.sp)
                        }
                    } else {
                        items(filteredDeposits) { dep ->
                            AdminDepositRequestCard(
                                deposit = dep,
                                onApprove = { viewModel.approveDeposit(dep.id) },
                                onReject = { onRequestRejectDeposit(dep) }
                            )
                        }
                    }
                }

                1 -> {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val wthFilters = listOf(
                                "ALL" to "All (${allWithdrawals.size})",
                                "PENDING" to "Pending (${allWithdrawals.count { it.status == "PENDING" }})",
                                "PROCESSING" to "Processing (${allWithdrawals.count { it.status == "PROCESSING" }})",
                                "COMPLETED" to "Completed (${allWithdrawals.count { it.status == "COMPLETED" }})",
                                "REJECTED" to "Rejected (${allWithdrawals.count { it.status == "REJECTED" }})"
                            )
                            items(wthFilters) { (key, label) ->
                                val isSelected = withdrawalFilter == key
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { withdrawalFilter = key },
                                    label = { Text(label, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = appColors.primaryAction,
                                        selectedLabelColor = Color.White,
                                        containerColor = appColors.surface,
                                        labelColor = appColors.textSecondary
                                    ),
                                    modifier = Modifier.testTag("chip_wth_filter_${key.lowercase()}")
                                )
                            }
                        }
                    }
                    val filteredWithdrawals = when (withdrawalFilter) {
                        "PENDING" -> allWithdrawals.filter { it.status == "PENDING" }
                        "PROCESSING" -> allWithdrawals.filter { it.status == "PROCESSING" }
                        "COMPLETED" -> allWithdrawals.filter { it.status == "COMPLETED" }
                        "REJECTED" -> allWithdrawals.filter { it.status == "REJECTED" }
                        else -> allWithdrawals
                    }
                    if (filteredWithdrawals.isEmpty()) {
                        item {
                            Text("No withdrawal requests in this category.", color = appColors.textSecondary, fontSize = 12.sp)
                        }
                    } else {
                        items(filteredWithdrawals) { wth ->
                            AdminWithdrawalRequestCard(
                                withdrawal = wth,
                                isProcessingAction = wth.id in processingFinancialIds,
                                onMarkProcessing = { viewModel.markWithdrawalProcessing(wth.id) },
                                onMarkProcessingWithResult = { onDone -> viewModel.markWithdrawalProcessing(wth.id, onDone) },
                                onCompletePayout = { onRequestCompleteWithdrawal(wth) },
                                onReject = { onRequestRejectWithdrawal(wth) }
                            )
                        }
                    }
                }

                2 -> {
                    if (allRefunds.isEmpty()) {
                        item {
                            Text("No refund requests pending.", color = appColors.textSecondary, fontSize = 12.sp)
                        }
                    } else {
                        items(allRefunds) { req ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${req.tournamentName} • ${req.amountAc} AC", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                        Text("Reason: ${req.reason}", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                    if (req.status == "PENDING") {
                                        Button(
                                            onClick = { viewModel.approveRefund(req.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("APPROVE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        }
                                    } else {
                                        StatusPillBadge(status = req.status)
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        AdminWalletSettingsCard(
                            settings = walletSettings,
                            onUploadQrImage = { ctx, uri, onDone ->
                                viewModel.uploadImageFromUri(ctx, uri, "admin_qr", onDone)
                            },
                            onSaveWithResult = { updated, onResult ->
                                viewModel.updateWalletSettings(updated, onResult)
                            },
                            onSave = { updated -> viewModel.updateWalletSettings(updated) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunicationAndContentSectionView(
    isAdmin: Boolean,
    banners: List<HomeBannerEntity>,
    tournaments: List<TournamentEntity>,
    viewModel: ArenaXViewModel
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            AdminHomeBannersCard(
                banners = banners,
                tournaments = tournaments,
                onUploadBannerImage = { ctx, uri, onDone ->
                    viewModel.uploadImageFromUri(ctx, uri, "home_banners", onDone)
                },
                onCreateBanner = { imageUrl, title, subtitle, prizePoolAc, entryFeeAc, targetTournamentId, displayOrder, isActive ->
                    val cleanImg = SupabaseConfig.normalizeStoragePublicUrl(imageUrl)
                    val storagePath = SupabaseConfig.extractStoragePathFromPublicUrl(cleanImg)
                    viewModel.createHomeBanner(
                        HomeBannerEntity(
                            id = UUID.randomUUID().toString(),
                            imageUrl = cleanImg,
                            storagePath = storagePath,
                            title = title,
                            subtitle = subtitle,
                            prizePoolAc = prizePoolAc,
                            entryFeeAc = entryFeeAc,
                            targetTournamentId = targetTournamentId,
                            displayOrder = displayOrder,
                            isActive = isActive
                        )
                    )
                },
                onUpdateBanner = { updated -> viewModel.updateHomeBanner(updated) },
                onDeleteBanner = { bannerId -> viewModel.deleteHomeBanner(bannerId) }
            )
        }

        if (isAdmin) {
            item {
                AdminFindYourSquadCardsManager(viewModel = viewModel)
            }
            item {
                AdminBroadcastAnnouncementCard(
                    onBroadcast = { title, body, destination ->
                        viewModel.broadcastAnnouncement(title, body, destination)
                    },
                    onSendTargetedPush = { title, body, destination, targetUserIds ->
                        viewModel.broadcastTargetedAnnouncement(title, body, destination, targetUserIds)
                    }
                )
            }
        }
    }
}

@Composable
private fun AdminFindYourSquadCardsManager(viewModel: ArenaXViewModel) {
    val c = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current

    val findTeamUrl by SupabaseConfig.findATeamCardImageUrl.collectAsState()
    val findTeamActive by SupabaseConfig.findATeamCardActive.collectAsState()
    val recruitPlayersUrl by SupabaseConfig.recruitPlayersCardImageUrl.collectAsState()
    val recruitPlayersActive by SupabaseConfig.recruitPlayersCardActive.collectAsState()

    var findTeamDraftUrl by remember(findTeamUrl) { mutableStateOf(findTeamUrl) }
    var recruitPlayersDraftUrl by remember(recruitPlayersUrl) { mutableStateOf(recruitPlayersUrl) }
    var uploadingCard1 by remember { mutableStateOf(false) }
    var uploadingCard2 by remember { mutableStateOf(false) }

    val card1Picker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            uploadingCard1 = true
            viewModel.uploadImageFromUri(context, uri, "squad_cards") { publicUrl ->
                uploadingCard1 = false
                if (!publicUrl.isNullOrBlank()) {
                    findTeamDraftUrl = publicUrl
                    SupabaseConfig.updateFindATeamCardConfig(publicUrl, findTeamActive)
                }
            }
        }
    }

    val card2Picker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            uploadingCard2 = true
            viewModel.uploadImageFromUri(context, uri, "squad_cards") { publicUrl ->
                uploadingCard2 = false
                if (!publicUrl.isNullOrBlank()) {
                    recruitPlayersDraftUrl = publicUrl
                    SupabaseConfig.updateRecruitPlayersCardConfig(publicUrl, recruitPlayersActive)
                }
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_admin_find_squad_cards"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = c.surface),
        border = BorderStroke(1.dp, c.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = RevoraIcons.FindTeam,
                    contentDescription = "Find Your Squad Cards",
                    tint = c.primaryAction,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Find Your Squad — Square Entry Cards",
                        color = c.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Manage independent 1:1 square background images for Find a Team & Recruit Players.",
                        color = c.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            HorizontalDivider(color = c.divider)

            // Card 1: Find a Team — Discover Your Squad
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Card 1: Find a Team",
                            color = c.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Subtitle: Discover Your Squad",
                            color = c.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (findTeamActive) "Active" else "Hidden",
                            color = if (findTeamActive) StatusSuccess else c.placeholder,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = findTeamActive,
                            onCheckedChange = { active ->
                                SupabaseConfig.updateFindATeamCardConfig(findTeamDraftUrl, active)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.RevoraNetworkImage(
                        rawUrlOrPath = findTeamDraftUrl,
                        contentDescription = "Find a Team Square Card Preview",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = findTeamDraftUrl,
                        onValueChange = { findTeamDraftUrl = it },
                        placeholder = { Text("https://... square image URL", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            card1Picker.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        enabled = !uploadingCard1,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (uploadingCard1) "Uploading..." else "Upload Image", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            SupabaseConfig.updateFindATeamCardConfig(findTeamDraftUrl, findTeamActive)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primaryAction,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Card 1", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = c.divider)

            // Card 2: Recruit Players — Build Your Lineup
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Card 2: Recruit Players",
                            color = c.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Subtitle: Build Your Lineup",
                            color = c.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (recruitPlayersActive) "Active" else "Hidden",
                            color = if (recruitPlayersActive) StatusSuccess else c.placeholder,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = recruitPlayersActive,
                            onCheckedChange = { active ->
                                SupabaseConfig.updateRecruitPlayersCardConfig(recruitPlayersDraftUrl, active)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.RevoraNetworkImage(
                        rawUrlOrPath = recruitPlayersDraftUrl,
                        contentDescription = "Recruit Players Square Card Preview",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = recruitPlayersDraftUrl,
                        onValueChange = { recruitPlayersDraftUrl = it },
                        placeholder = { Text("https://... square image URL", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            card2Picker.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        enabled = !uploadingCard2,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (uploadingCard2) "Uploading..." else "Upload Image", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            SupabaseConfig.updateRecruitPlayersCardConfig(recruitPlayersDraftUrl, recruitPlayersActive)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primaryAction,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Card 2", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = c.divider)

            // Developer Diagnostics: E2E Object Storage Test Runner
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Developer Diagnostics: E2E Storage Test",
                                color = c.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(c.primaryAction.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "LIVE TEST",
                                    color = c.primaryAction,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                        Text(
                            text = "Test real HTTP PUT upload & GET download via revora-media and E2E Object Storage",
                            color = c.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.openE2EStorageTest() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("btn_open_e2e_storage_test_control_center"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.primaryAction)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = c.primaryAction,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LAUNCH E2E STORAGE LIVE TEST SCREEN",
                        color = c.primaryAction,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityAndSupportSectionView(
    tickets: List<com.example.data.local.SupportTicketEntity>,
    teams: List<com.example.data.local.TeamEntity>,
    onResolveTicket: (String) -> Unit
) {
    val appColors = LocalAppColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("SUPPORT TICKETS (${tickets.size})", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
        }
        if (tickets.isEmpty()) {
            item {
                Text("No support tickets submitted.", color = appColors.textSecondary, fontSize = 12.sp)
            }
        } else {
            items(tickets) { ticket ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ticket.userName} • ${ticket.category}", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                            Text(ticket.title, color = appColors.textSecondary, fontSize = 11.sp)
                            if (ticket.description.isNotBlank()) {
                                Text(ticket.description, color = appColors.textTertiary, fontSize = 10.sp, maxLines = 2)
                            }
                        }
                        if (ticket.status != "RESOLVED") {
                            Button(
                                onClick = { onResolveTicket(ticket.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("RESOLVE", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 10.sp)
                            }
                        } else {
                            StatusPillBadge(status = "RESOLVED")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigurationSectionView(
    walletSettings: WalletSettingsEntity,
    viewModel: ArenaXViewModel
) {
    val appColors = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val remoteModes by viewModel.matchModesConfig.collectAsState()
    val canonicalModes = remember(remoteModes) {
        com.example.data.remote.dto.MatchModeConfigDto.mergeWithDefaults(remoteModes)
    }
    var targetUploadModeKey by remember { mutableStateOf("") }

    val modeImagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val modeKeyToUpdate = targetUploadModeKey.trim().uppercase()
        if (pickedUri != null && modeKeyToUpdate.isNotBlank()) {
            viewModel.uploadImageFromUri(context, pickedUri, "match_modes") { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    val existing = canonicalModes.firstOrNull {
                        it.modeKey.equals(modeKeyToUpdate, ignoreCase = true)
                    }
                    if (existing != null) {
                        val updatedDto = existing.copy(
                            imageUrl = uploadedUrl,
                            legacyThumbnailUrl = uploadedUrl
                        )
                        viewModel.upsertMatchModeConfig(updatedDto)
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "APPROVED MATCH MODES (14 MODES)",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Configure active match modes displayed in the Home Match Modes hub. Each mode is stored independently by mode_key.",
                        color = appColors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    canonicalModes.forEachIndexed { index, modeCfg ->
                        val modeName = modeCfg.resolvedDisplayName
                        val isEnabled = modeCfg.resolvedIsActive
                        val thumbUrl = modeCfg.resolvedImageUrl

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(appColors.primaryAction.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumbUrl.isNotBlank()) {
                                        com.example.ui.components.RevoraNetworkImage(
                                            rawUrlOrPath = thumbUrl,
                                            contentDescription = modeName,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = RevoraIcons.iconForMatchMode(modeName),
                                            contentDescription = null,
                                            tint = appColors.primaryAction,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${index + 1}. $modeName",
                                        fontWeight = FontWeight.SemiBold,
                                        color = appColors.textPrimary,
                                        fontSize = 12.5.sp
                                    )
                                    Text(
                                        text = "${modeCfg.modeKey} • " + if (thumbUrl.isBlank()) "Default icon" else "Custom image active",
                                        color = if (thumbUrl.isBlank()) appColors.textSecondary else StatusSuccess,
                                        fontSize = 10.sp
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        targetUploadModeKey = modeCfg.modeKey
                                        modeImagePickerLauncher.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, appColors.border)
                                ) {
                                    Text("Image", fontSize = 10.sp, color = appColors.primaryAction)
                                }

                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { checked ->
                                        val updatedDto = modeCfg.copy(
                                            isActive = checked,
                                            legacyIsEnabled = checked
                                        )
                                        viewModel.upsertMatchModeConfig(updatedDto)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = appColors.primaryAction
                                    )
                                )
                            }
                        }
                        if (index < canonicalModes.lastIndex) {
                            HorizontalDivider(color = appColors.divider)
                        }
                    }
                }
            }
        }

        item {
            val activeSeason by viewModel.activeSeason.collectAsState()
            val rankedSeasons by viewModel.rankedSeasons.collectAsState()
            val rankTierConfigs by viewModel.rankTierConfigs.collectAsState()
            val missions by viewModel.missions.collectAsState()
            val isTransitioningSeason by viewModel.isTransitioningSeason.collectAsState()
            com.example.ui.components.AdminRankAndSeasonSection(
                activeSeason = activeSeason,
                seasons = rankedSeasons,
                tierConfigs = rankTierConfigs,
                missions = missions,
                onSaveSeason = { viewModel.upsertRankedSeason(it) },
                onCloseSeasonAndStartNext = { closedId, nextSeason ->
                    viewModel.closeSeasonAndStartNext(closedId, nextSeason)
                },
                onSaveTierConfig = { viewModel.upsertRankTierConfig(it) },
                onSaveMission = { viewModel.upsertMission(it) },
                isTransitioningSeason = isTransitioningSeason,
                onActivateSeason = { viewModel.activateRankedSeason(it) }
            )
        }

        item {
            AdminWalletSettingsCard(
                settings = walletSettings,
                onUploadQrImage = { ctx, uri, onDone ->
                    viewModel.uploadImageFromUri(ctx, uri, "admin_qr", onDone)
                },
                onSaveWithResult = { updated, onResult ->
                    viewModel.updateWalletSettings(updated, onResult)
                },
                onSave = { updated -> viewModel.updateWalletSettings(updated) }
            )
        }
    }
}

@Composable
private fun ActivityAndAuditLogsSectionView(
    deposits: List<WalletDepositEntity>,
    withdrawals: List<WalletWithdrawalEntity>,
    tournaments: List<TournamentEntity>,
    ledger: List<com.example.data.local.WalletLedgerEntity>
) {
    val appColors = LocalAppColors.current
    val squadAuditLogs by com.example.data.remote.SupabaseConfig.adminSquadAuditLogs.collectAsState()
    val auditEntries = remember(deposits, withdrawals, tournaments, ledger, squadAuditLogs) {
        buildList {
            squadAuditLogs.take(20).forEach { entry ->
                add(
                    Triple(
                        entry.timestampMs,
                        "SQUAD MODERATION • ${entry.action}",
                        entry.detail
                    )
                )
            }
            deposits.take(10).forEach { dep ->
                add(
                    Triple(
                        dep.updatedAt,
                        "DEPOSIT • ${dep.status}",
                        "User ${dep.userId.take(8)} • ₹${dep.amountInrPaise / 100} (${dep.coinAmount} AC) • UTR: ${dep.utrNumber}"
                    )
                )
            }
            withdrawals.take(10).forEach { wth ->
                add(
                    Triple(
                        wth.updatedAt,
                        "WITHDRAWAL • ${wth.status}",
                        "User ${wth.userId.take(8)} • ${wth.coinAmount} AC (₹${wth.amountInr})"
                    )
                )
            }
            tournaments.take(10).forEach { tour ->
                add(
                    Triple(
                        tour.matchTimeMillis,
                        "TOURNAMENT • ${tour.status}",
                        "${tour.name} (${tour.mode}) • Slots: ${tour.registeredSlots}/${tour.maxSlots}"
                    )
                )
            }
        }.sortedByDescending { it.first }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("ACTIVITY & AUDIT LOGS", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
            Text("Real-time administrative and financial audit trail.", color = appColors.textSecondary, fontSize = 11.sp)
        }
        if (auditEntries.isEmpty()) {
            item {
                Text("No administrative audit events recorded yet.", color = appColors.textSecondary, fontSize = 12.sp)
            }
        } else {
            items(auditEntries) { (timestamp, category, detail) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(category, fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 11.sp)
                            Text(DateTimeUtils.formatDateTimeIST(timestamp), color = appColors.textTertiary, fontSize = 10.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(detail, color = appColors.textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPillBadge(status: String, tag: String? = null) {
    val category = categorizeTournamentStatusV21(status)
    val badgeColor = when (category) {
        "CANCELLED" -> StatusError
        "DRAFT" -> StatusWarning
        "COMPLETED" -> StatusSuccess
        "CURRENT_LIVE" -> ElectricCyan
        else -> Color(0xFF0095F6)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeColor.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .let { if (tag != null) it.testTag(tag) else it }
    ) {
        Text(
            text = status,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            color = badgeColor
        )
    }
}

@Composable
private fun DetailKeyValueRow(label: String, value: String) {
    val appColors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = appColors.textSecondary, fontSize = 12.sp)
        Text(value, color = appColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
