package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.ArenaXTopBar
import com.example.ui.components.CreateTicketDialog
import com.example.ui.components.CreateTournamentDialog
import com.example.ui.components.JoinTournamentDialog
import com.example.ui.components.NotificationCenterDialog
import com.example.ui.components.RevoraLogoMark
import com.example.ui.components.RoomCredentialsSheet
import com.example.ui.components.TournamentDetailDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BannedAccountScreen
import com.example.ui.screens.ManualUpiDepositDialog
import com.example.ui.screens.WithdrawCoinsDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyGamesScreen
import com.example.ui.screens.ProfileAndAdminScreen
import com.example.ui.screens.SquadAndChatScreen
import com.example.ui.screens.TournamentsScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.FireOrange
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import kotlinx.coroutines.flow.collectLatest

@Composable
fun ArenaXApp(viewModel: ArenaXViewModel) {
    val isStartupInitializing by viewModel.isStartupInitializing.collectAsState()
    val currentUserState by viewModel.currentUser.collectAsState()
    val sessionUserState by viewModel.sessionUser.collectAsState()
    val currentUser = currentUserState ?: sessionUserState
    val selectedTab by viewModel.selectedTab.collectAsState()
    val chatDestination by viewModel.chatDestination.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val myModerationStatus by viewModel.myModerationStatus.collectAsState()

    val allTournaments by viewModel.allTournaments.collectAsState()
    val selectedTournamentForDetail by viewModel.selectedTournamentForDetail.collectAsState()
    val tournamentToJoin by viewModel.tournamentToJoin.collectAsState()
    val tournamentForRoomAccess by viewModel.tournamentForRoomAccess.collectAsState()
    val showCreateTournamentDialog by viewModel.showCreateTournamentDialog.collectAsState()
    val showCreateTicketDialog by viewModel.showCreateTicketDialog.collectAsState()
    val showDepositDialog by viewModel.showDepositDialog.collectAsState()
    val userNotifications by viewModel.userNotifications.collectAsState()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsState()
    val showNotificationCenter by viewModel.showNotificationCenter.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.postNotification("Push notifications enabled for match & tournament alerts")
            viewModel.syncDeviceToken(context)
        }
    }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            viewModel.refreshMyModerationStatus(force = true)
            viewModel.syncDeviceToken(context)
            viewModel.syncUserNotifications()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPermission) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvent.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val activeRestriction = myModerationStatus?.takeIf { it.isCurrentlyRestricted() }

    if (currentUser == null && isStartupInitializing) {
        RevoraSplashScreen()
    } else if (currentUser == null) {
        // Unauthenticated view (only displayed after startup session check confirms no active session)
        AuthScreen(viewModel = viewModel)
    } else if (activeRestriction != null) {
        BannedAccountScreen(
            user = currentUser,
            moderationStatus = activeRestriction,
            onCheckStatus = { viewModel.refreshMyModerationStatus(force = true) },
            onSignOut = { viewModel.logout(context) }
        )
    } else {
        val user = currentUser
        val joinedTournamentIds = userRegistrations.map { it.tournamentId }.toSet()

        val appColors = com.example.ui.theme.LocalAppColors.current
        val density = LocalDensity.current
        val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0

        BackHandler(enabled = true) {
            val handledInternally = viewModel.handleBackNavigation()
            if (!handledInternally) {
                (context as? Activity)?.moveTaskToBack(true)
            }
        }

        val isFullScreenChatSubScreen =
            selectedTab == 4 && chatDestination != com.example.ui.viewmodel.ChatNavigationDestination.CHAT_INDEX

        Scaffold(
            topBar = {
                if (selectedTab != 4) {
                    ArenaXTopBar(
                        user = user,
                        onNotificationClick = { viewModel.openNotificationCenter() },
                        onRoleBadgeClick = { viewModel.selectTab(5) },
                        onWalletClick = { viewModel.selectTab(2) },
                        unreadNotificationCount = unreadNotificationCount
                    )
                }
            },
            bottomBar = {
                if (!isKeyboardOpen && !isFullScreenChatSubScreen) {
                    NavigationBar(
                        containerColor = appColors.surface,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .height(60.dp)
                            .testTag("bottom_nav_bar")
                    ) {
                        val navDestinations = listOf(
                            Triple(0, "Home", com.example.ui.theme.RevoraIcons.Home to com.example.ui.theme.RevoraIcons.HomeOutlined),
                            Triple(1, "Matches", com.example.ui.theme.RevoraIcons.Matches to com.example.ui.theme.RevoraIcons.MatchesOutlined),
                            Triple(4, "Chat", com.example.ui.theme.RevoraIcons.Chat to com.example.ui.theme.RevoraIcons.ChatOutlined),
                            Triple(2, "Wallet", com.example.ui.theme.RevoraIcons.Wallet to com.example.ui.theme.RevoraIcons.WalletOutlined),
                            Triple(5, "Profile", com.example.ui.theme.RevoraIcons.Profile to com.example.ui.theme.RevoraIcons.ProfileOutlined)
                        )

                        navDestinations.forEach { (tabIndex, contentDesc, iconPair) ->
                            val isSelected = selectedTab == tabIndex || (tabIndex == 1 && selectedTab == 3)
                            val (activeIcon, inactiveIcon) = iconPair
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (tabIndex == 4 && selectedTab == 4) {
                                        viewModel.resetToChatIndex()
                                    } else {
                                        viewModel.selectTab(tabIndex)
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) activeIcon else inactiveIcon,
                                        contentDescription = contentDesc,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = null,
                                alwaysShowLabel = false,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = appColors.primaryAction,
                                    unselectedIconColor = appColors.textSecondary,
                                    indicatorColor = appColors.primaryAction.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("nav_tab_$tabIndex")
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = appColors.background
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .consumeWindowInsets(paddingValues)
                    .imePadding()
            ) {
                when (selectedTab) {
                    0 -> HomeScreen(viewModel = viewModel)
                    1 -> TournamentsScreen(viewModel = viewModel)
                    2 -> WalletScreen(viewModel = viewModel)
                    3 -> MyGamesScreen(viewModel = viewModel)
                    4 -> SquadAndChatScreen(viewModel = viewModel)
                    5 -> ProfileAndAdminScreen(viewModel = viewModel)
                }
            }
        }

        // --- Active Dialogs and Sheets ---
        selectedTournamentForDetail?.let { rawTournament ->
            val tournament = allTournaments.firstOrNull { it.id == rawTournament.id } ?: rawTournament
            val myReg = userRegistrations.firstOrNull { it.tournamentId == tournament.id }
            TournamentDetailDialog(
                tournament = tournament,
                isJoined = joinedTournamentIds.contains(tournament.id),
                assignedSlot = myReg?.slotNumber,
                viewModel = viewModel,
                onDismiss = { viewModel.selectedTournamentForDetail.value = null },
                onJoinClick = {
                    viewModel.selectedTournamentForDetail.value = null
                    viewModel.tournamentToJoin.value = tournament
                },
                onOpenRoomSheet = {
                    viewModel.selectedTournamentForDetail.value = null
                    viewModel.openRoomAccess(tournament)
                }
            )
        }

        val showDepositDialog by viewModel.showDepositDialog.collectAsState()
        val showWithdrawDialog by viewModel.showWithdrawDialog.collectAsState()
        val walletAccount by viewModel.walletAccount.collectAsState()
        val walletSettings by viewModel.walletSettings.collectAsState()

        val allTeams by viewModel.allTeams.collectAsState()
        val allTeamMembers by viewModel.allTeamMembers.collectAsState()
        val userSquads = remember(allTeams, allTeamMembers, user.id, user.freeFireUid) {
            val memberTeamIds = allTeamMembers.filter { m ->
                m.userId == user.id || (user.freeFireUid.isNotBlank() && m.uid.equals(user.freeFireUid, ignoreCase = true))
            }.map { it.teamId }.toSet()
            allTeams.filter { t -> t.leaderUserId == user.id || t.id in memberTeamIds }
        }

        tournamentToJoin?.let { tournament ->
            JoinTournamentDialog(
                tournament = tournament,
                user = user,
                availableSquads = userSquads,
                allTeams = allTeams,
                allTeamMembers = allTeamMembers,
                onDismiss = { viewModel.tournamentToJoin.value = null },
                onAddCoinsClick = { viewModel.openDepositDialog(tournament) },
                onCreateSquadInline = { name, tag ->
                    viewModel.createTeam(name, tag)
                },
                onConfirmJoin = { ign, uid, teamName, teammates, paymentMethod ->
                    viewModel.joinTournament(
                        tournament = tournament,
                        playerIgn = ign,
                        playerUid = uid,
                        teamName = teamName,
                        teammates = teammates,
                        paymentMethod = paymentMethod,
                        onSuccess = {
                            viewModel.selectTab(3) // Jump to My Games to see slot & room status
                        }
                    )
                }
            )
        }

        if (showDepositDialog) {
            ManualUpiDepositDialog(
                settings = walletSettings ?: com.example.data.local.WalletSettingsEntity(),
                onDismiss = { viewModel.showDepositDialog.value = false },
                onUploadScreenshot = { ctx, uri, onDone ->
                    viewModel.uploadImageFromUri(ctx, uri, "deposit_screenshots", onDone)
                },
                onSubmitDeposit = { amountInr, utr, payerUpi, screenshotUri, onResult ->
                    viewModel.submitManualDeposit(amountInr, utr, payerUpi, screenshotUri, onResult)
                }
            )
        }

        if (showWithdrawDialog) {
            WithdrawCoinsDialog(
                account = walletAccount,
                settings = walletSettings ?: com.example.data.local.WalletSettingsEntity(),
                onDismiss = { viewModel.showWithdrawDialog.value = false },
                onSubmitWithdrawal = { amountAc, receivingUpi, onResult ->
                    viewModel.submitWithdrawal(amountAc, receivingUpi, onResult)
                }
            )
        }

        tournamentForRoomAccess?.let { tournament ->
            val myReg = userRegistrations.firstOrNull { it.tournamentId == tournament.id }
            RoomCredentialsSheet(
                tournament = tournament,
                slotNumber = myReg?.slotNumber ?: 1,
                onDismiss = { viewModel.tournamentForRoomAccess.value = null },
                onCopyFeedback = { feedback -> viewModel.postNotification(feedback) }
            )
        }

        val isUploadingImage by viewModel.isUploadingImage.collectAsState()
        val isCreatingTournament by viewModel.isCreatingTournament.collectAsState()
        if (showCreateTournamentDialog) {
            CreateTournamentDialog(
                onDismiss = { viewModel.showCreateTournamentDialog.value = false },
                isUploadingImage = isUploadingImage,
                isSubmitting = isCreatingTournament,
                onUploadBannerImage = { ctx, uri, onUploaded ->
                    viewModel.uploadImageFromUri(ctx, uri, "tournament-banners", onUploaded)
                },
                onCreate = { tournament, matches ->
                    viewModel.createTournamentWithMatches(tournament, matches)
                }
            )
        }

        if (showCreateTicketDialog) {
            CreateTicketDialog(
                onDismiss = { viewModel.showCreateTicketDialog.value = false },
                onCreate = { category, title, description ->
                    viewModel.createTicket(category, title, description)
                }
            )
        }

        if (showNotificationCenter) {
            NotificationCenterDialog(
                notifications = userNotifications,
                unreadCount = unreadNotificationCount,
                userSquads = userSquads,
                onDismiss = { viewModel.showNotificationCenter.value = false },
                onNotificationClick = { notification ->
                    viewModel.markNotificationRead(notification.id)
                    viewModel.showNotificationCenter.value = false
                    when (notification.destination.lowercase().trim()) {
                        "wallet" -> viewModel.selectTab(2)
                        "tournaments" -> viewModel.selectTab(1)
                        "my_games", "room" -> viewModel.selectTab(3)
                        "support" -> viewModel.openSupportDesk()
                        "chat" -> viewModel.openTeamChat()
                        "profile" -> viewModel.selectTab(5)
                        "admin_deposits" -> {
                            viewModel.selectTab(5)
                            viewModel.adminDashboardSectionFilter.value = "DEPOSITS"
                        }
                        "admin_withdrawals" -> {
                            viewModel.selectTab(5)
                            viewModel.adminDashboardSectionFilter.value = "WITHDRAWALS"
                        }
                        "squad_invitations", "team_invitation", "squad_invitation", "team_invitations" -> {
                            viewModel.openSquadFinder("INVITATIONS")
                        }
                        "squad_join_requests", "team_join_request", "join_request", "team_join_requests", "recruit_players" -> {
                            viewModel.openSquadFinder("RECRUIT_PLAYERS")
                        }
                        "squad_finder", "find_team", "squad" -> {
                            viewModel.openSquadFinder("FIND_SQUAD")
                        }
                        else -> viewModel.selectTab(0)
                    }
                },
                onMarkAllReadClick = {
                    viewModel.markAllNotificationsRead()
                }
            )
        }
    }
}

@Composable
fun RevoraSplashScreen() {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .testTag("revora_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            RevoraLogoMark(sizeDp = 88)
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "REV",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        letterSpacing = 1.5.sp
                    )
                )
                Text(
                    text = "ORA",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        color = FireOrange,
                        letterSpacing = 1.5.sp
                    )
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "COMPETITIVE ESPORTS ARENA",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = appColors.textSecondary,
                    letterSpacing = 1.5.sp
                )
            )
            Spacer(modifier = Modifier.height(24.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                color = FireOrange,
                strokeWidth = 2.5.dp
            )
        }
    }
}

