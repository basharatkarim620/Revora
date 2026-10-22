package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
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
import com.example.ui.components.RoomCredentialsSheet
import com.example.ui.components.TournamentDetailDialog
import com.example.ui.screens.AuthScreen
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
    val currentUser by viewModel.currentUser.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()

    val selectedTournamentForDetail by viewModel.selectedTournamentForDetail.collectAsState()
    val tournamentToJoin by viewModel.tournamentToJoin.collectAsState()
    val tournamentForRoomAccess by viewModel.tournamentForRoomAccess.collectAsState()
    val showCreateTournamentDialog by viewModel.showCreateTournamentDialog.collectAsState()
    val showCreateTicketDialog by viewModel.showCreateTicketDialog.collectAsState()
    val showDepositDialog by viewModel.showDepositDialog.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvent.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (currentUser == null) {
        // Unauthenticated view
        AuthScreen(viewModel = viewModel)
    } else {
        val user = currentUser!!
        val joinedTournamentIds = userRegistrations.map { it.tournamentId }.toSet()

        val appColors = com.example.ui.theme.LocalAppColors.current

        Scaffold(
            topBar = {
                ArenaXTopBar(
                    user = user,
                    onNotificationClick = { viewModel.postNotification("No new tournament alerts at this time.") },
                    onRoleBadgeClick = { viewModel.selectTab(5) },
                    onWalletClick = { viewModel.selectTab(2) }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = appColors.surface,
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .testTag("bottom_nav_bar")
                ) {
                    val tabs = listOf(
                        Triple(0, "Home", Icons.Default.Home),
                        Triple(1, "Tournaments", Icons.Default.EmojiEvents),
                        Triple(2, "Wallet", Icons.Default.AccountBalanceWallet),
                        Triple(3, "My Games", Icons.Default.SportsEsports),
                        Triple(4, "Chat", Icons.Default.Chat),
                        Triple(5, "Profile", Icons.Default.Person)
                    )

                    tabs.forEach { (index, title, icon) ->
                        val isSelected = selectedTab == index
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { viewModel.selectTab(index) },
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = title
                                )
                            },
                            label = {
                                Text(
                                    text = title,
                                    fontSize = 9.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VoidBlack,
                                unselectedIconColor = appColors.textSecondary,
                                selectedTextColor = FireOrange,
                                unselectedTextColor = appColors.textSecondary,
                                indicatorColor = FireOrange
                            ),
                            modifier = Modifier.testTag("nav_tab_$index")
                        )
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
        selectedTournamentForDetail?.let { tournament ->
            TournamentDetailDialog(
                tournament = tournament,
                isJoined = joinedTournamentIds.contains(tournament.id),
                onDismiss = { viewModel.selectedTournamentForDetail.value = null },
                onJoinClick = {
                    viewModel.selectedTournamentForDetail.value = null
                    viewModel.tournamentToJoin.value = tournament
                },
                onViewRoomClick = {
                    viewModel.selectedTournamentForDetail.value = null
                    viewModel.openRoomAccess(tournament)
                }
            )
        }

        val showDepositDialog by viewModel.showDepositDialog.collectAsState()
        val showWithdrawDialog by viewModel.showWithdrawDialog.collectAsState()
        val walletAccount by viewModel.walletAccount.collectAsState()
        val walletSettings by viewModel.walletSettings.collectAsState()

        tournamentToJoin?.let { tournament ->
            JoinTournamentDialog(
                tournament = tournament,
                user = user,
                onDismiss = { viewModel.tournamentToJoin.value = null },
                onAddCoinsClick = { viewModel.openDepositDialog(tournament) },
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
        if (showCreateTournamentDialog) {
            CreateTournamentDialog(
                onDismiss = { viewModel.showCreateTournamentDialog.value = false },
                isUploadingImage = isUploadingImage,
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
    }
}
