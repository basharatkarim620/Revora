package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.ui.components.AboutRevoraDialog
import com.example.ui.components.AdvancedMatchResultsDialog
import com.example.ui.components.CancelMatchDialog
import com.example.ui.components.CancelTournamentDialog
import com.example.ui.components.CompletePayoutDialog
import com.example.ui.components.ContactAndSocialDialog
import com.example.ui.components.ImportantNoticesDialog
import com.example.ui.components.LeaderboardDialog
import com.example.ui.components.PlayerProfileOptionsCard
import com.example.ui.components.PlayerStatisticsDialog
import com.example.ui.components.PrivacyPolicyDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.components.RejectDepositDialog
import com.example.ui.components.RejectWithdrawalDialog
import com.example.ui.components.RevoraAvatarImage
import com.example.ui.components.RevoraFaqDialog
import com.example.ui.components.TermsAndConditionsDialog
import com.example.ui.components.calculateRealPlayerStats
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalThemeMode
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThemeManager
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.RosterCodec

@Composable
fun ProfileAndAdminScreen(viewModel: ArenaXViewModel) {
    val appColors = LocalAppColors.current
    val currentThemeMode = LocalThemeMode.current
    val context = LocalContext.current

    val currentUser by viewModel.currentUser.collectAsState()
    val allTournaments by viewModel.allTournaments.collectAsState()
    val allMatches by viewModel.allMatches.collectAsState()
    val allResults by viewModel.allResults.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val walletLedger by viewModel.walletLedger.collectAsState()
    val userNotifications by viewModel.userNotifications.collectAsState()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsState()
    val allTickets by viewModel.allTickets.collectAsState()
    val walletSettings by viewModel.walletSettings.collectAsState()
    val allDeposits by viewModel.allDeposits.collectAsState()
    val allWithdrawals by viewModel.allWithdrawals.collectAsState()
    val allTeams by viewModel.allTeams.collectAsState()
    val allTeamMembers by viewModel.allTeamMembers.collectAsState()
    val inspectedSquadForDetails by viewModel.inspectedSquadForDetails.collectAsState()
    val isLoadingSquadDetails by viewModel.isLoadingSquadDetails.collectAsState()
    val inspectedPublicProfileUserId by viewModel.inspectedPublicProfileUserId.collectAsState()
    val inspectedPublicProfile by viewModel.inspectedPublicProfile.collectAsState()
    val isLoadingPublicProfile by viewModel.isLoadingPublicProfile.collectAsState()
    val publicProfileError by viewModel.publicProfileError.collectAsState()

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var showLeaderboardDialog by remember { mutableStateOf(false) }
    var showImportantNoticeDialog by remember { mutableStateOf(false) }
    var showFaqDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteAccountReason by remember { mutableStateOf("") }

    val externalAdminSectionFilter by viewModel.adminDashboardSectionFilter.collectAsState()
    var showControlCenter by rememberSaveable { mutableStateOf(false) }
    var controlCenterInitialSection by rememberSaveable { mutableStateOf("OVERVIEW") }

    LaunchedEffect(externalAdminSectionFilter) {
        if (externalAdminSectionFilter.isNotBlank() && externalAdminSectionFilter != "ALL") {
            controlCenterInitialSection = externalAdminSectionFilter
            showControlCenter = true
        }
    }

    var selectedTournamentForRoomMgmt by remember { mutableStateOf<TournamentEntity?>(null) }
    var selectedTournamentForResults by remember { mutableStateOf<TournamentEntity?>(null) }
    var selectedTournamentForRoster by remember { mutableStateOf<TournamentEntity?>(null) }

    var depositToReject by remember { mutableStateOf<WalletDepositEntity?>(null) }
    var withdrawalToComplete by remember { mutableStateOf<WalletWithdrawalEntity?>(null) }
    var withdrawalToReject by remember { mutableStateOf<WalletWithdrawalEntity?>(null) }
    var tournamentToCancel by remember { mutableStateOf<TournamentEntity?>(null) }
    var matchToCancel by remember { mutableStateOf<TournamentMatchEntity?>(null) }

    val showE2EStorageTest by viewModel.showE2EStorageTestScreen.collectAsState()
    val rankedProfile by viewModel.currentPlayerRankedProfile.collectAsState()
    val activeSeason by viewModel.activeSeason.collectAsState()
    val rankTierConfigs by viewModel.rankTierConfigs.collectAsState()
    val missionsWithProgress by viewModel.missionsWithProgress.collectAsState()
    val rpLedger by viewModel.currentPlayerRpLedger.collectAsState()
    val seasonHistory by viewModel.currentPlayerSeasonHistory.collectAsState()
    val isRankedOfflineFallback by viewModel.isRankedOfflineFallback.collectAsState()
    val isUploadingImage by viewModel.isUploadingImage.collectAsState()

    var showRankedFullScreen by rememberSaveable { mutableStateOf(false) }
    var pendingAvatarCropUri by remember { mutableStateOf<Uri?>(null) }

    val directAvatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAvatarCropUri = uri
        }
    }

    LaunchedEffect(currentUser?.id, allTournaments.size, allResults.size) {
        viewModel.syncRankedAndMissions()
    }

    LaunchedEffect(showRankedFullScreen) {
        if (showRankedFullScreen) {
            viewModel.refreshMissionsOnOpen()
        }
    }

    pendingAvatarCropUri?.let { cropUri ->
        com.example.ui.components.AvatarCropPreviewDialog(
            uri = cropUri,
            isUploading = isUploadingImage,
            onConfirmCropAndUpload = { croppedBitmap ->
                viewModel.uploadAndSaveCroppedProfileAvatar(croppedBitmap) { _, _ ->
                    pendingAvatarCropUri = null
                }
            },
            onDismiss = { pendingAvatarCropUri = null }
        )
    }

    currentUser?.let { user ->
        val isOrganizer = user.role == "ORGANIZER" || user.role == "ADMIN" || user.role == "SUPER_ADMIN"
        val isAdmin = user.role == "ADMIN" || user.role == "SUPER_ADMIN"
        val realStats = remember(user, userRegistrations, allResults, allTournaments, walletLedger) {
            calculateRealPlayerStats(user, userRegistrations, allResults, allTournaments, walletLedger)
        }
        val claimableMissionsCount = remember(missionsWithProgress) {
            missionsWithProgress.count { it.second.isClaimable }
        }

        androidx.activity.compose.BackHandler(enabled = showRankedFullScreen) {
            showRankedFullScreen = false
        }

        if (showE2EStorageTest) {
            E2EStorageTestScreen(
                viewModel = viewModel,
                onClose = { viewModel.closeE2EStorageTest() }
            )
        } else if (showRankedFullScreen) {
            com.example.ui.components.RevoraRankedFullScreen(
                profile = rankedProfile,
                activeSeason = activeSeason,
                tierConfigs = rankTierConfigs,
                missionsWithProgress = missionsWithProgress,
                rpLedger = rpLedger,
                seasonHistory = seasonHistory,
                onClaimMissionReward = { missionId -> viewModel.claimMissionReward(missionId) },
                onEquipTitle = { title -> viewModel.equipRankedTitle(title) },
                onUpdateFeaturedBadges = { badges -> viewModel.updateFeaturedBadges(badges) },
                isOfflineFallback = isRankedOfflineFallback,
                onOpenMissions = { viewModel.refreshMissionsOnOpen() },
                onBack = { showRankedFullScreen = false }
            )
        } else if (showControlCenter && isOrganizer) {
            ControlCenterScreen(
                user = user,
                viewModel = viewModel,
                initialSectionKey = controlCenterInitialSection,
                onClose = {
                    showControlCenter = false
                    viewModel.adminDashboardSectionFilter.value = "ALL"
                },
                onOpenRoomMgmtModal = { tour -> selectedTournamentForRoomMgmt = tour },
                onOpenResultsModal = { tour -> selectedTournamentForResults = tour },
                onOpenRosterModal = { tour ->
                    selectedTournamentForRoster = tour
                    viewModel.syncRegistrationsForTournament(tour.id)
                },
                onRequestCancelTournament = { tour -> tournamentToCancel = tour },
                onRequestCancelMatch = { match -> matchToCancel = match },
                onRequestRejectDeposit = { dep -> depositToReject = dep },
                onRequestCompleteWithdrawal = { wth -> withdrawalToComplete = wth },
                onRequestRejectWithdrawal = { wth -> withdrawalToReject = wth }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appColors.background)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // SECTION 1: OPEN EDITORIAL PLAYER IDENTITY & COMPETITIVE STATS
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            directAvatarPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        .testTag("profile_avatar_tap_target"),
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = user.avatarUrl,
                                        ignOrName = user.freeFireIgn.ifBlank { user.fullName },
                                        userId = user.id,
                                        sizeDp = 64.dp,
                                        fontSize = 20.sp,
                                        borderColor = appColors.primaryAction,
                                        isOnlineOverride = true,
                                        modifier = Modifier.testTag("profile_avatar_image")
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(appColors.primaryAction)
                                            .border(1.5.dp, appColors.background, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = "Change Profile Picture",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        com.example.ui.components.RevoraRankedUsernameText(
                                            username = user.fullName.ifBlank { user.freeFireIgn },
                                            userId = user.id,
                                            explicitRankTier = rankedProfile.careerTierEnum,
                                            fontSize = 18.sp,
                                            showMiniBadge = true
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    when {
                                                        isAdmin -> StatusError.copy(alpha = 0.16f)
                                                        isOrganizer -> ElectricCyan.copy(alpha = 0.16f)
                                                        else -> appColors.primaryAction.copy(alpha = 0.14f)
                                                    }
                                                )
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                .testTag("profile_role_badge")
                                        ) {
                                            Text(
                                                text = when {
                                                    isAdmin -> "Staff Admin"
                                                    isOrganizer -> "Organizer"
                                                    else -> "Player"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    isAdmin -> StatusError
                                                    isOrganizer -> ElectricCyan
                                                    else -> appColors.primaryAction
                                                }
                                            )
                                        }
                                    }

                                    Text(
                                        text = "IGN: ${user.freeFireIgn} • UID: ${user.freeFireUid}",
                                        color = appColors.textSecondary,
                                        fontSize = 13.sp
                                    )
                                    val userSquad = remember(allTeams, allTeamMembers, user.id, user.teamName) {
                                        allTeams.firstOrNull {
                                            it.leaderUserId == user.id ||
                                                (user.teamName.isNotBlank() && it.name.equals(user.teamName, ignoreCase = true))
                                        } ?: allTeams.firstOrNull { t ->
                                            allTeamMembers.any { m -> m.teamId == t.id && m.userId == user.id }
                                        }
                                    }
                                    Text(
                                        text = "Rank: ${rankedProfile.formattedCareerRank} (${rankedProfile.careerRp} RP) • Squad: ${userSquad?.name ?: user.teamName.ifBlank { "Independent" }}",
                                        color = appColors.primaryAction,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .clickable(enabled = userSquad != null || user.teamName.isNotBlank()) {
                                                val targetKey = userSquad?.id ?: user.teamName
                                                if (targetKey.isNotBlank()) {
                                                    viewModel.openSquadDetails(targetKey)
                                                }
                                            }
                                            .testTag("profile_squad_link")
                                    )
                                    if (userSquad != null) {
                                        Text(
                                            text = "Squad ID: ${userSquad.id.take(12)} • Tap to view members & logo",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp,
                                            modifier = Modifier
                                                .clickable { viewModel.openSquadDetails(userSquad.id) }
                                                .testTag("profile_squad_id_badge")
                                        )
                                    }
                                    if (user.mobileNumber.isNotBlank()) {
                                        Text(
                                            text = "Mobile: ${user.mobileNumber}",
                                            color = appColors.textTertiary,
                                            fontSize = 11.sp,
                                            modifier = Modifier.testTag("profile_mobile_number")
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier.testTag("btn_edit_profile")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profile",
                                    tint = appColors.primaryAction,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        val userBiosMap by com.example.data.remote.SupabaseConfig.userBios.collectAsState()
                        val availabilityPosts by viewModel.playerAvailabilityPosts.collectAsState()
                        val resolvedUserBio = remember(user.id, user.freeFireIgn, userBiosMap, availabilityPosts) {
                            com.example.data.remote.SupabaseConfig.getUserBio(user.id, user.freeFireIgn)
                                .ifBlank {
                                    availabilityPosts.firstOrNull { it.playerId == user.id }?.description.orEmpty()
                                }
                                .trim()
                        }
                        var isBioExpanded by rememberSaveable { mutableStateOf(false) }

                        if (resolvedUserBio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_bio_container")
                            ) {
                                val isLongBio = resolvedUserBio.length > 110 || resolvedUserBio.count { it == '\n' } >= 2
                                Text(
                                    text = if (isLongBio && !isBioExpanded) {
                                        resolvedUserBio.take(110).trimEnd() + "…"
                                    } else {
                                        resolvedUserBio
                                    },
                                    color = appColors.textPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (isLongBio) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isBioExpanded) "Show less" else "Read more",
                                        color = appColors.primaryAction,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { isBioExpanded = !isBioExpanded }
                                            .testTag("btn_toggle_profile_bio")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                        Spacer(modifier = Modifier.height(12.dp))

                        // De-boxed Open Horizontal Telemetry Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatBox(label = "Matches", value = "${realStats.matchesJoined}", color = appColors.textPrimary)
                            Box(modifier = Modifier.width(0.5.dp).height(28.dp).background(appColors.divider))
                            StatBox(label = "#1 Wins", value = "${realStats.winsCount}", color = BooyahGold)
                            Box(modifier = Modifier.width(0.5.dp).height(28.dp).background(appColors.divider))
                            StatBox(label = "Total Kills", value = "${realStats.totalKills}", color = appColors.primaryAction)
                            Box(modifier = Modifier.width(0.5.dp).height(28.dp).background(appColors.divider))
                            StatBox(label = "Win Rate", value = "${realStats.winRatePercent}%", color = StatusSuccess)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                    }
                }

                // SECTION 1.25: DEDICATED MY SQUAD SECTION
                item {
                    val userActiveMembership = remember(allTeams, allTeamMembers, user.id, user.freeFireIgn) {
                        val memberEntry = allTeamMembers.firstOrNull {
                            (user.id.isNotBlank() && it.userId.equals(user.id, ignoreCase = true)) ||
                                (user.freeFireIgn.isNotBlank() && it.ign.equals(user.freeFireIgn, ignoreCase = true))
                        }
                        val team = allTeams.firstOrNull {
                            (user.id.isNotBlank() && it.leaderUserId.equals(user.id, ignoreCase = true)) ||
                                (memberEntry != null && it.id == memberEntry.teamId)
                        }
                        team to memberEntry
                    }
                    val mySquad = userActiveMembership.first
                    val myMemberRow = userActiveMembership.second
                    var showLeaveSquadConfirm by remember { mutableStateOf(false) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_profile_my_squad"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(0.5.dp, if (mySquad != null) ElectricCyan.copy(alpha = 0.45f) else appColors.divider),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "MY SQUAD",
                                        fontWeight = FontWeight.Bold,
                                        color = appColors.textPrimary,
                                        fontSize = 13.sp,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                                if (mySquad != null) {
                                    val roleLabel = when {
                                        mySquad.leaderUserId.equals(user.id, ignoreCase = true) -> "LEADER"
                                        myMemberRow?.role?.isNotBlank() == true -> myMemberRow.role.uppercase()
                                        else -> "MEMBER"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ElectricCyan.copy(alpha = 0.16f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = roleLabel,
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (mySquad != null) {
                                val squadMembers = allTeamMembers.filter { it.teamId == mySquad.id }
                                val memberCount = squadMembers.size.coerceIn(1, 4)
                                val squadLogoUrl = com.example.data.remote.SupabaseConfig.getTeamLogo(
                                    mySquad.id,
                                    mySquad.name
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.components.RevoraTeamLogoImage(
                                        rawLogoUrl = squadLogoUrl,
                                        teamName = mySquad.name,
                                        teamTag = mySquad.tag,
                                        sizeDp = 48.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${mySquad.name} [${mySquad.tag}]",
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            text = "$memberCount/4 Active Members • Leader: ${mySquad.leaderIgn.ifBlank { user.freeFireIgn }}",
                                            color = appColors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.openSquadDetails(mySquad.id) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_profile_view_my_squad"),
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "View Squad",
                                            color = com.example.ui.theme.VoidBlack,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.selectTab(4)
                                            viewModel.openSquadConversation(mySquad.id)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_profile_open_squad_chat"),
                                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Squad Chat",
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showLeaveSquadConfirm = true },
                                        modifier = Modifier.testTag("btn_profile_leave_squad"),
                                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Leave",
                                            color = StatusError,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (showLeaveSquadConfirm) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = StatusError.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Leave '${mySquad.name}'?",
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "Leaving your current squad allows you to join or create another squad.",
                                                color = appColors.textSecondary,
                                                fontSize = 12.sp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        showLeaveSquadConfirm = false
                                                        viewModel.leaveSquad(mySquad.id)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) {
                                                    Text("Confirm Leave", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = { showLeaveSquadConfirm = false },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) {
                                                    Text("Cancel", color = appColors.textSecondary, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "You are not currently in an active squad. Join an open squad or create your own squad to compete in Duo & Squad tournaments.",
                                    color = appColors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { viewModel.selectTab(0) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_profile_find_or_create_squad"),
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "FIND OR CREATE SQUAD",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            val teamInvitations by viewModel.teamInvitations.collectAsState()
                            val myPendingInvites = remember(teamInvitations, user.id) {
                                teamInvitations.filter {
                                    it.playerId.equals(user.id, ignoreCase = true) && it.isPending
                                }
                            }
                            if (myPendingInvites.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = appColors.divider)
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SQUAD INVITATIONS (${myPendingInvites.size})",
                                        fontWeight = FontWeight.Black,
                                        color = BooyahGold,
                                        fontSize = 11.sp
                                    )
                                    TextButton(
                                        onClick = { viewModel.openSquadFinder("INVITATIONS") },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("btn_profile_view_all_invites")
                                    ) {
                                        Text(
                                            text = "View All",
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                myPendingInvites.take(2).forEach { invite ->
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = appColors.cardElevated,
                                        border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("profile_pending_invite_${invite.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = buildString {
                                                    append(invite.teamName.ifBlank { "Squad" })
                                                    if (invite.teamTag.isNotBlank()) append(" [${invite.teamTag}]")
                                                },
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                            if (invite.leaderIgn.isNotBlank()) {
                                                Text(
                                                    text = "Invited by ${invite.leaderIgn}",
                                                    color = appColors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            if (invite.message.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "\"${invite.message}\"",
                                                    color = appColors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { viewModel.openSquadDetails(invite.teamId) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f).height(34.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("View Squad", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                                Button(
                                                    onClick = { viewModel.respondTeamInvitation(invite.id, accept = true) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .testTag("btn_profile_accept_invite_${invite.id}"),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = { viewModel.respondTeamInvitation(invite.id, accept = false) },
                                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .testTag("btn_profile_reject_invite_${invite.id}"),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Reject", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // SECTION 1.5: REVORA RANKED & INTERACTIVE MISSIONS ENTRY CARD (Parts 5, 6, 7 & 8)
                item {
                    com.example.ui.components.RevoraRankedEntryCard(
                        profile = rankedProfile,
                        activeSeason = activeSeason,
                        claimableMissionsCount = claimableMissionsCount,
                        onClick = { showRankedFullScreen = true }
                    )
                }

                // SECTION 2: DEDICATED ADMIN & ORGANIZER CONTROL CENTER ENTRY CARD (Phase 3 & 4)
                if (isOrganizer) {
                    item {
                        val pendingDepositsCount = allDeposits.count { it.status == "PENDING" }
                        val pendingWithdrawalsCount = allWithdrawals.count { it.status == "PENDING" || it.status == "PROCESSING" }
                        val openTicketsCount = allTickets.count { it.status != "RESOLVED" }
                        val pendingTotal = pendingDepositsCount + pendingWithdrawalsCount + openTicketsCount

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controlCenterInitialSection = "OVERVIEW"
                                    showControlCenter = true
                                }
                                .testTag("btn_open_control_center"),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.5.dp, appColors.primaryAction),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(appColors.primaryAction.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AdminPanelSettings,
                                                contentDescription = null,
                                                tint = appColors.primaryAction,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Admin & Organizer Control Center",
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary,
                                                fontSize = 15.sp
                                            )
                                            Text(
                                                text = if (isAdmin) {
                                                    "Full dashboard: Tournaments, Championships, Results, Wallet, Banners & Support"
                                                } else {
                                                    "Organizer dashboard: Host Tournaments, Custom Rooms, Rosters & Match Results"
                                                },
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Open Control Center",
                                        tint = appColors.primaryAction
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            controlCenterInitialSection = "OVERVIEW"
                                            showControlCenter = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (pendingTotal > 0 && isAdmin) {
                                                "OPEN DASHBOARD ($pendingTotal PENDING)"
                                            } else {
                                                "OPEN CONTROL CENTER"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 11.sp
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { viewModel.showCreateTournamentDialog.value = true },
                                        border = BorderStroke(1.dp, appColors.primaryAction),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("btn_host_new_tournament")
                                    ) {
                                        Text(
                                            text = "HOST MATCH",
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.primaryAction,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // SECTION 3: APP THEME & APPEARANCE SELECTION CARD
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_theme_settings"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = null,
                                        tint = appColors.primaryAction,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "APP THEME & APPEARANCE",
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary,
                                        fontSize = 12.sp,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                                Text(
                                    text = when (currentThemeMode) {
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                        ThemeMode.SYSTEM -> "System Default"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.primaryAction,
                                    fontSize = 11.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    ThemeMode.LIGHT to "LIGHT",
                                    ThemeMode.DARK to "DARK",
                                    ThemeMode.SYSTEM to "SYSTEM"
                                ).forEach { (mode, label) ->
                                    val isSelected = currentThemeMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) appColors.primaryAction else appColors.background)
                                            .border(1.dp, if (isSelected) appColors.primaryAction else appColors.border, RoundedCornerShape(8.dp))
                                            .clickable { ThemeManager.setThemeMode(mode) }
                                            .padding(vertical = 8.dp)
                                            .testTag("theme_option_${label.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontWeight = FontWeight.Black,
                                            color = if (isSelected) Color.White else appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // SECTION 4: PLAYER HUB, TOP PLAYERS, NOTIFICATIONS, FAQ, ABOUT, LEGAL & SUPPORT
                item {
                    val announcementCount = userNotifications.count {
                        it.notificationType.contains("ANNOUNCEMENT", ignoreCase = true) ||
                            it.notificationType.contains("SYSTEM", ignoreCase = true) ||
                            it.notificationType.contains("NOTICE", ignoreCase = true)
                    }
                    PlayerProfileOptionsCard(
                        unreadNotificationCount = unreadNotificationCount,
                        announcementCount = announcementCount,
                        onOpenStatistics = { showStatsDialog = true },
                        onOpenLeaderboard = { showLeaderboardDialog = true },
                        onOpenNotifications = { viewModel.showNotificationCenter.value = true },
                        onOpenImportantNotice = { showImportantNoticeDialog = true },
                        onOpenFaq = { showFaqDialog = true },
                        onOpenAbout = { showAboutDialog = true },
                        onOpenContact = { showContactDialog = true },
                        onOpenPrivacyPolicy = { showPrivacyDialog = true },
                        onOpenTerms = { showTermsDialog = true }
                    )
                }

                // SECTION 5: COMMUNITY CHANNELS & CONNECTIONS (Instagram, WhatsApp, Squad Connections)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "OFFICIAL COMMUNITY & CONNECTIONS",
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                fontSize = 12.sp,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // Instagram Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val igUrl = walletSettings?.instagramUrl?.trim().orEmpty()
                                        if (igUrl.isNotBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(igUrl)))
                                            }
                                        } else {
                                            showContactDialog = true
                                        }
                                    }
                                    .padding(vertical = 10.dp)
                                    .testTag("btn_profile_instagram"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("Instagram", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Follow official Revora tournament highlights & winners", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = appColors.textTertiary)
                            }
                            HorizontalDivider(color = appColors.divider)

                            // WhatsApp Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val waUrl = walletSettings?.whatsappUrl?.trim().orEmpty()
                                        if (waUrl.isNotBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                            }
                                        } else {
                                            showContactDialog = true
                                        }
                                    }
                                    .padding(vertical = 10.dp)
                                    .testTag("btn_profile_whatsapp"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("WhatsApp Community", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Instant room updates, scrim schedules & community alerts", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = appColors.textTertiary)
                            }
                            HorizontalDivider(color = appColors.divider)

                            // Squad & Player Connections Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openTeamChat() }
                                    .padding(vertical = 10.dp)
                                    .testTag("btn_profile_connections"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("Squad & Player Connections", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Manage squad roster, friend requests & team chats", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = appColors.textTertiary)
                            }
                        }
                    }
                }

                // Standard Player Organizer Accreditation Info
                if (!isOrganizer) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Organizer Accreditation", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "To host esports tournaments, create custom rooms, and configure per-kill bounties on Revora, request verified organizer access via Support Desk.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp)
                                )
                            }
                        }
                    }
                }

                // Logout & Account Deletion Options
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { viewModel.logout(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("btn_logout"),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LOG OUT OF REVORA", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("btn_request_account_deletion"),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "DELETE ACCOUNT & PERSONAL DATA",
                            color = StatusError,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAboutDialog = true }
                            .testTag("card_revora_version_info"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "APPLICATION VERSION",
                                    color = appColors.textTertiary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.6.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Revora v${com.example.BuildConfig.VERSION_NAME}",
                                    color = appColors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(appColors.primaryAction.copy(alpha = 0.15f))
                                    .border(1.dp, appColors.primaryAction.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "v${com.example.BuildConfig.VERSION_NAME} STABLE",
                                    color = appColors.primaryAction,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(30.dp))
                }
            }
        }

        // Player Hub & Platform Option Dialogs
        if (showStatsDialog) {
            PlayerStatisticsDialog(
                user = user,
                stats = realStats,
                onDismiss = { showStatsDialog = false }
            )
        }
        if (showLeaderboardDialog) {
            LeaderboardDialog(
                results = allResults,
                tournaments = allTournaments,
                onDismiss = { showLeaderboardDialog = false },
                tierConfigs = rankTierConfigs
            )
        }
        if (showImportantNoticeDialog) {
            ImportantNoticesDialog(
                notifications = userNotifications,
                onDismiss = { showImportantNoticeDialog = false }
            )
        }
        if (showFaqDialog) {
            RevoraFaqDialog(onDismiss = { showFaqDialog = false })
        }
        if (showAboutDialog) {
            AboutRevoraDialog(onDismiss = { showAboutDialog = false })
        }
        if (showContactDialog) {
            ContactAndSocialDialog(
                walletSettings = walletSettings,
                onOpenSupportDesk = { viewModel.openSupportDesk() },
                onDismiss = { showContactDialog = false }
            )
        }
        if (showPrivacyDialog) {
            PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
        }
        if (showTermsDialog) {
            TermsAndConditionsDialog(onDismiss = { showTermsDialog = false })
        }
        inspectedSquadForDetails?.let { squad ->
            val squadRoster = remember(allTeamMembers, squad.id) {
                allTeamMembers.filter { it.teamId == squad.id }
            }
            val allJoinRequests by viewModel.teamJoinRequests.collectAsState()
            val pendingForSquad = remember(allJoinRequests, squad.id) {
                allJoinRequests.filter { it.teamId == squad.id && it.status.equals("PENDING", ignoreCase = true) }
            }
            com.example.ui.components.RevoraSquadDetailsDialog(
                team = squad,
                members = squadRoster,
                currentUser = user,
                isLoadingMembers = isLoadingSquadDetails,
                isUploadingImage = isUploadingImage,
                pendingJoinRequests = pendingForSquad,
                onRefreshMembers = { viewModel.refreshSquadDetails(squad.id) },
                onUploadCroppedLogo = { bitmap, onDone ->
                    viewModel.uploadAndSaveCroppedSquadLogo(squad.id, bitmap, onDone)
                },
                onRemoveLogo = { onDone ->
                    viewModel.removeSquadLogo(squad.id, onDone)
                },
                onUpdateDescription = { desc ->
                    viewModel.updateSquadDescription(squad.id, desc)
                },
                onRespondJoinRequest = { reqId, accept ->
                    viewModel.respondTeamJoinRequest(reqId, accept)
                },
                onSetViceCaptain = { memberUserId, _, promote ->
                    viewModel.setSquadViceCaptain(squad.id, memberUserId, promote)
                },
                onSetViceCaptainReviewPermission = { canReview ->
                    viewModel.setViceCaptainReviewPermission(squad.id, canReview)
                },
                onRemoveMember = { member ->
                    viewModel.removeTeammate(member.id)
                },
                onInitiateLeadershipTransfer = { targetUserId, targetIgn ->
                    viewModel.initiateSquadLeadershipTransfer(squad.id, targetUserId, targetIgn)
                },
                onConfirmLeadershipTransfer = { accept ->
                    viewModel.respondSquadLeadershipTransfer(squad.id, accept, "VICE_CAPTAIN")
                },
                onOpenMemberProfile = { memberUserId, memberIgn ->
                    viewModel.openPublicPlayerProfile(memberUserId.ifBlank { memberIgn }, memberIgn)
                },
                onOpenSquadChat = { teamId ->
                    viewModel.closeSquadDetails()
                    viewModel.openSquadConversation(teamId)
                },
                onDismiss = { viewModel.closeSquadDetails() }
            )
        }
        if (inspectedPublicProfileUserId != null) {
            val remoteFriendRequests by viewModel.friendRequests.collectAsState()
            val blockedByMeMap by com.example.data.remote.SupabaseConfig.blockedUsersByMe.collectAsState()
            val blockedByPeerSet by com.example.data.remote.SupabaseConfig.usersWhoBlockedMe.collectAsState()
            val profileTargetId = inspectedPublicProfile?.id.orEmpty().ifBlank { inspectedPublicProfileUserId.orEmpty() }
            val profileTargetIgn = inspectedPublicProfile?.freeFireIgn.orEmpty().ifBlank { inspectedPublicProfile?.username.orEmpty() }
            val profileRelationship = remember(
                user.id,
                user.freeFireIgn,
                profileTargetId,
                profileTargetIgn,
                remoteFriendRequests,
                blockedByMeMap,
                blockedByPeerSet
            ) {
                viewModel.resolveFriendRelationship(profileTargetId, profileTargetIgn)
            }
            com.example.ui.components.PublicPlayerProfileDialog(
                user = inspectedPublicProfile,
                isLoading = isLoadingPublicProfile,
                errorMessage = publicProfileError,
                currentUserId = user.id,
                currentUserIgn = user.freeFireIgn,
                relationshipStatus = profileRelationship,
                onRetry = { viewModel.retryLoadPublicPlayerProfile() },
                onOpenSquadDetails = { squadNameOrId ->
                    viewModel.closePublicPlayerProfile()
                    viewModel.openSquadDetails(squadNameOrId)
                },
                onDirectMessage = { peerIgn, peerUserId ->
                    viewModel.closePublicPlayerProfile()
                    viewModel.openPersonalConversation(peerIgn, peerUserId)
                },
                onSendFriendRequest = { targetUserId ->
                    viewModel.sendFriendRequest(targetUserId)
                },
                onAcceptFriendRequest = { targetKey ->
                    val matchingReq = remoteFriendRequests.firstOrNull { req ->
                        req.status.equals("PENDING", ignoreCase = true) && (
                            req.effectiveSenderId.equals(targetKey, ignoreCase = true) ||
                                req.senderIgn.equals(targetKey, ignoreCase = true) ||
                                req.effectiveSenderId.equals(profileTargetId, ignoreCase = true) ||
                                req.senderIgn.equals(profileTargetIgn, ignoreCase = true)
                            )
                    }
                    if (matchingReq != null) {
                        viewModel.respondFriendRequest(matchingReq.id, accept = true)
                    }
                },
                onRejectFriendRequest = { targetKey ->
                    val matchingReq = remoteFriendRequests.firstOrNull { req ->
                        req.status.equals("PENDING", ignoreCase = true) && (
                            req.effectiveSenderId.equals(targetKey, ignoreCase = true) ||
                                req.senderIgn.equals(targetKey, ignoreCase = true) ||
                                req.effectiveSenderId.equals(profileTargetId, ignoreCase = true) ||
                                req.senderIgn.equals(profileTargetIgn, ignoreCase = true)
                            )
                    }
                    if (matchingReq != null) {
                        viewModel.respondFriendRequest(matchingReq.id, accept = false)
                    }
                },
                onCancelFriendRequest = { targetKey ->
                    val matchingReq = remoteFriendRequests.firstOrNull { req ->
                        req.status.equals("PENDING", ignoreCase = true) && (
                            req.effectiveRecipientId.equals(targetKey, ignoreCase = true) ||
                                req.recipientIgn.equals(targetKey, ignoreCase = true) ||
                                req.effectiveRecipientId.equals(profileTargetId, ignoreCase = true) ||
                                req.recipientIgn.equals(profileTargetIgn, ignoreCase = true)
                            )
                    }
                    if (matchingReq != null) {
                        viewModel.cancelFriendRequest(matchingReq.id)
                    }
                },
                onBlockUser = { targetId, targetIgn ->
                    viewModel.blockUser(targetId, targetIgn)
                },
                onUnblockUser = { targetId, targetIgn ->
                    viewModel.unblockUser(targetId, targetIgn)
                },
                onToggleMuteConversation = { targetId, targetIgn, muted ->
                    viewModel.toggleDirectPeerMute(targetId, targetIgn, muted, context)
                },
                onDismiss = { viewModel.closePublicPlayerProfile() }
            )
        }
        if (showDeleteAccountDialog) {
            Dialog(onDismissRequest = { showDeleteAccountDialog = false }) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                        .testTag("dialog_delete_account"),
                    color = appColors.surface
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "DELETE ACCOUNT & DATA",
                            fontWeight = FontWeight.Black,
                            color = StatusError,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Submitting this request initiates permanent deletion of your Revora account profile, personal identity data, and saved device tokens. Any active session will be signed out immediately.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        OutlinedTextField(
                            value = deleteAccountReason,
                            onValueChange = { deleteAccountReason = it },
                            label = { Text("Reason for deletion (Optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_delete_account_reason"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StatusError,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showDeleteAccountDialog = false },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, appColors.border)
                            ) {
                                Text("CANCEL", color = appColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                            Button(
                                onClick = {
                                    showDeleteAccountDialog = false
                                    viewModel.requestAccountDeletion(
                                        reason = deleteAccountReason,
                                        context = context
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_confirm_account_deletion"),
                                colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                            ) {
                                Text("CONFIRM DELETE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-Screen: Edit Gaming Profile (Including Real Player DP Upload, Sections, and Field Validation)
    if (showEditProfileDialog && currentUser != null) {
        val user = currentUser!!
        val isUploadingAvatar by viewModel.isUploadingImage.collectAsState()
        var ign by remember { mutableStateOf(user.freeFireIgn) }
        var uid by remember { mutableStateOf(user.freeFireUid) }
        var mode by remember { mutableStateOf(user.preferredMode) }
        var team by remember { mutableStateOf(user.teamName) }
        var mobile by remember { mutableStateOf(user.mobileNumber) }
        var avatarUrl by remember { mutableStateOf(user.avatarUrl) }
        var bioText by remember {
            mutableStateOf(
                com.example.data.remote.SupabaseConfig.getUserBio(user.id, user.freeFireIgn)
            )
        }
        var validationError by remember { mutableStateOf("") }

        var pendingDialogCropUri by remember { mutableStateOf<Uri?>(null) }
        val avatarPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { pickedUri: Uri? ->
            if (pickedUri != null) {
                pendingDialogCropUri = pickedUri
            }
        }

        pendingDialogCropUri?.let { cropUri ->
            com.example.ui.components.AvatarCropPreviewDialog(
                uri = cropUri,
                isUploading = isUploadingAvatar,
                onConfirmCropAndUpload = { croppedBitmap ->
                    viewModel.uploadAndSaveCroppedProfileAvatar(croppedBitmap) { success, uploadedUrl ->
                        if (success && uploadedUrl.isNotBlank()) {
                            avatarUrl = uploadedUrl
                        }
                        pendingDialogCropUri = null
                    }
                },
                onDismiss = { pendingDialogCropUri = null }
            )
        }

        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showEditProfileDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                color = appColors.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Bar
                    Surface(
                        color = appColors.surface,
                        border = BorderStroke(0.5.dp, appColors.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showEditProfileDialog = false },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel",
                                        tint = appColors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Edit Gaming Profile",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary,
                                        fontSize = 17.sp
                                    )
                                )
                            }

                            Button(
                                onClick = {
                                    if (ign.isBlank()) {
                                        validationError = "In-game name (IGN) cannot be empty."
                                        return@Button
                                    }
                                    validationError = ""
                                    com.example.data.remote.SupabaseConfig.registerUserBio(
                                        userId = user.id,
                                        ign = ign.trim(),
                                        bio = bioText.trim(),
                                        context = context
                                    )
                                    viewModel.updateProfile(
                                        ign = ign.trim(),
                                        uid = uid.trim(),
                                        mode = mode.trim(),
                                        team = team.trim(),
                                        mobileNumber = mobile.trim(),
                                        avatarUrl = avatarUrl.trim(),
                                        bio = bioText.trim()
                                    )
                                    showEditProfileDialog = false
                                },
                                enabled = !isUploadingAvatar,
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("btn_save_profile")
                            ) {
                                Text(
                                    text = if (isUploadingAvatar) "SAVING..." else "SAVE",
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Content Scroll
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (validationError.isNotBlank()) {
                            Surface(
                                color = StatusError.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = validationError,
                                    color = StatusError,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // SECTION 1: Profile Picture (DP)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "PROFILE PICTURE (DP)",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.primaryAction,
                                    fontSize = 12.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = avatarUrl,
                                        ignOrName = ign.ifBlank { user.fullName },
                                        userId = user.id,
                                        sizeDp = 64.dp,
                                        fontSize = 20.sp,
                                        borderColor = appColors.primaryAction
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Upload custom avatar",
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Displayed across Global Chat, Squads, and Public Profiles. Auto-compressed.",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = {
                                                avatarPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            enabled = !isUploadingAvatar,
                                            border = BorderStroke(1.dp, appColors.primaryAction),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("btn_upload_profile_dp")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                tint = appColors.primaryAction,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isUploadingAvatar) "UPLOADING..." else "CHANGE PHOTO",
                                                color = appColors.primaryAction,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = avatarUrl,
                                    onValueChange = { avatarUrl = it },
                                    label = { Text("Profile Picture URL (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_avatar_url"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )
                            }
                        }

                        // SECTION 2: Gaming Identity
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "GAMING IDENTITY",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.primaryAction,
                                    fontSize = 12.sp
                                )

                                OutlinedTextField(
                                    value = ign,
                                    onValueChange = {
                                        ign = it
                                        validationError = ""
                                    },
                                    label = { Text("Player In-Game Name (IGN) *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_ign"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = uid,
                                    onValueChange = { uid = it },
                                    label = { Text("Player Game UID (Numeric)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_uid"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = mode,
                                    onValueChange = { mode = it },
                                    label = { Text("Preferred Match Mode (e.g. BR Squad, CS Ranked)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_mode"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = bioText,
                                    onValueChange = { if (it.length <= 300) bioText = it },
                                    label = { Text("Player Bio / About Me (Max 300 chars)") },
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_bio"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )
                            }
                        }

                        // SECTION 3: Squad & Contact Details
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "SQUAD & CONTACT",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.primaryAction,
                                    fontSize = 12.sp
                                )

                                OutlinedTextField(
                                    value = team,
                                    onValueChange = { team = it },
                                    label = { Text("Squad / Team Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_team"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = mobile,
                                    onValueChange = { mobile = it },
                                    label = { Text("Contact Mobile Number (Private - Never Shared)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_edit_mobile"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = appColors.primaryAction,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    )
                                )
                            }
                        }

                        // Role notice (Read-only for safety)
                        Text(
                            text = "Note: Security role (${user.role}) is managed directly by Revora Administration and cannot be altered here.",
                            color = appColors.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // Modal: Custom Room Management for Tournament Matches
    val canManageRooms = currentUser?.let {
        it.role == "ADMIN" || it.role == "SUPER_ADMIN" || it.role == "ORGANIZER"
    } == true
    if (!canManageRooms && selectedTournamentForRoomMgmt != null) {
        selectedTournamentForRoomMgmt = null
    }
    selectedTournamentForRoomMgmt?.takeIf { canManageRooms }?.let { tour ->
        val matches = allMatches.filter { it.tournamentId == tour.id }
        var selectedMatchId by remember(tour.id) { mutableStateOf(matches.firstOrNull()?.id ?: "") }
        val activeMatch = matches.firstOrNull { it.id == selectedMatchId } ?: matches.firstOrNull()
        val isTrustedOwnerOrAdmin = currentUser?.let {
            it.role == "ADMIN" || it.role == "SUPER_ADMIN" || (it.id.isNotBlank() && tour.organizerId == it.id)
        } == true

        var serverRoomId by remember(tour.id) {
            mutableStateOf(if (isTrustedOwnerOrAdmin) tour.roomId.orEmpty() else "")
        }
        var serverRoomPass by remember(tour.id) {
            mutableStateOf(if (isTrustedOwnerOrAdmin) tour.roomPassword.orEmpty() else "")
        }
        var serverRoomReleased by remember(tour.id) { mutableStateOf(tour.roomReleased) }

        var roomId by remember(tour.id) {
            mutableStateOf(
                if (isTrustedOwnerOrAdmin) {
                    activeMatch?.roomId?.takeIf { it.isNotBlank() } ?: tour.roomId ?: ""
                } else {
                    ""
                }
            )
        }
        var roomPass by remember(tour.id) {
            mutableStateOf(
                if (isTrustedOwnerOrAdmin) {
                    activeMatch?.roomPassword?.takeIf { it.isNotBlank() } ?: tour.roomPassword ?: ""
                } else {
                    ""
                }
            )
        }
        var isPublished by remember(tour.id) {
            mutableStateOf(if (isTrustedOwnerOrAdmin) (activeMatch?.isRoomPublished ?: tour.roomReleased) else false)
        }
        var hasUserEdited by remember(tour.id) { mutableStateOf(false) }
        var prefillNotice by remember(tour.id) { mutableStateOf("") }

        LaunchedEffect(tour.id) {
            viewModel.loadRoomCredentialsForManagement(
                tournamentId = tour.id,
                onUnavailable = { msg ->
                    if (!hasUserEdited && !isTrustedOwnerOrAdmin) {
                        serverRoomId = ""
                        serverRoomPass = ""
                        roomId = ""
                        roomPass = ""
                        isPublished = false
                    }
                    if (currentUser?.role == "ORGANIZER") {
                        prefillNotice = msg
                    }
                },
                onLoaded = { fetchedId, fetchedPass, fetchedReleased ->
                    prefillNotice = ""
                    serverRoomId = fetchedId
                    serverRoomPass = fetchedPass
                    serverRoomReleased = fetchedReleased
                    if (!hasUserEdited) {
                        val matchRoomId = activeMatch?.roomId?.takeIf { it.isNotBlank() }
                        val matchRoomPass = activeMatch?.roomPassword?.takeIf { it.isNotBlank() }
                        roomId = matchRoomId ?: fetchedId
                        roomPass = matchRoomPass ?: fetchedPass
                        isPublished = if (activeMatch?.isRoomPublished == true) true else fetchedReleased
                    }
                }
            )
        }

        LaunchedEffect(activeMatch?.id, activeMatch?.roomId, activeMatch?.roomPassword, activeMatch?.isRoomPublished) {
            if (!hasUserEdited && activeMatch != null && (isTrustedOwnerOrAdmin || serverRoomId.isNotBlank())) {
                val mRoomId = activeMatch.roomId?.takeIf { it.isNotBlank() }
                val mRoomPass = activeMatch.roomPassword?.takeIf { it.isNotBlank() }
                if (mRoomId != null) {
                    roomId = mRoomId
                    roomPass = mRoomPass ?: serverRoomPass
                    isPublished = activeMatch.isRoomPublished || serverRoomReleased
                }
            }
        }

        Dialog(onDismissRequest = { selectedTournamentForRoomMgmt = null }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
                color = appColors.surface
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "CUSTOM ROOM MANAGEMENT",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(text = tour.name, color = appColors.primaryAction, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    if (prefillNotice.isNotBlank() && roomId.isBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = prefillNotice,
                            color = appColors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (matches.size > 1) {
                        Text(text = "Select Match to Configure:", color = appColors.textSecondary, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            matches.forEach { m ->
                                val isSelected = m.id == activeMatch?.id
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) appColors.primaryAction else appColors.cardElevated)
                                        .clickable {
                                            selectedMatchId = m.id
                                            roomId = m.roomId?.takeIf { it.isNotBlank() } ?: serverRoomId
                                            roomPass = m.roomPassword?.takeIf { it.isNotBlank() } ?: serverRoomPass
                                            isPublished = if (m.isRoomPublished) true else serverRoomReleased
                                            hasUserEdited = false
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "M#${m.matchNumber}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else appColors.textSecondary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = roomId,
                        onValueChange = {
                            roomId = it
                            hasUserEdited = true
                        },
                        label = { Text("Custom Room ID") },
                        modifier = Modifier.fillMaxWidth().testTag("input_manage_room_id"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = appColors.primaryAction, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = roomPass,
                        onValueChange = {
                            roomPass = it
                            hasUserEdited = true
                        },
                        label = { Text("Custom Room Password") },
                        modifier = Modifier.fillMaxWidth().testTag("input_manage_room_pass"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = appColors.primaryAction, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Publish Room Credentials", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                            Text("Only verified registered players can view", color = appColors.textSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = isPublished,
                            onCheckedChange = {
                                isPublished = it
                                hasUserEdited = true
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = appColors.primaryAction)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { selectedTournamentForRoomMgmt = null }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)) {
                            Text("CANCEL", color = appColors.textSecondary)
                        }

                        Button(
                            onClick = {
                                if (activeMatch != null) {
                                    viewModel.updateMatchRoom(
                                        matchId = activeMatch.id,
                                        roomId = roomId,
                                        roomPassword = roomPass,
                                        isPublished = isPublished,
                                        status = if (isPublished) "READY" else "PENDING"
                                    )
                                }
                                if (isPublished) {
                                    viewModel.publishRoom(tour.id, roomId, roomPass)
                                } else {
                                    viewModel.saveRoomDraft(tour.id, roomId, roomPass)
                                }
                                selectedTournamentForRoomMgmt = null
                            },
                            modifier = Modifier.weight(1f).testTag("btn_save_room_credentials"),
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                        ) {
                            Text("SAVE ROOM", fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    // Modal: Record Results & Per-Player AC Rewards (Advanced Match Results)
    selectedTournamentForResults?.let { tour ->
        AdvancedMatchResultsDialog(
            tournament = tour,
            viewModel = viewModel,
            onDismiss = { selectedTournamentForResults = null }
        )
    }

    depositToReject?.let { dep ->
        RejectDepositDialog(
            deposit = dep,
            onDismiss = { depositToReject = null },
            onConfirm = { reason ->
                viewModel.rejectDeposit(dep.id, reason)
                depositToReject = null
            }
        )
    }

    withdrawalToComplete?.let { wth ->
        CompletePayoutDialog(
            withdrawal = wth,
            onDismiss = { withdrawalToComplete = null },
            onConfirmWithResult = { payoutUtr, onDone ->
                viewModel.completeWithdrawalPayout(wth.id, payoutUtr) { success, msg ->
                    onDone(success, msg)
                    if (success) {
                        withdrawalToComplete = null
                    }
                }
            }
        )
    }

    withdrawalToReject?.let { wth ->
        RejectWithdrawalDialog(
            withdrawal = wth,
            onDismiss = { withdrawalToReject = null },
            onConfirmWithResult = { reason, onDone ->
                viewModel.rejectWithdrawal(wth.id, reason) { success, msg ->
                    onDone(success, msg)
                    if (success) {
                        withdrawalToReject = null
                    }
                }
            }
        )
    }

    tournamentToCancel?.let { tour ->
        CancelTournamentDialog(
            tournament = tour,
            onDismiss = { tournamentToCancel = null },
            onConfirmWithResult = { reason, onDone ->
                viewModel.cancelTournament(tour.id, reason) { success, msg ->
                    onDone(success, msg)
                    if (success) {
                        tournamentToCancel = null
                    }
                }
            }
        )
    }

    matchToCancel?.let { match ->
        CancelMatchDialog(
            match = match,
            onDismiss = { matchToCancel = null },
            onConfirm = { reason ->
                viewModel.cancelMatch(match.id, match.tournamentId, reason) { _, _ ->
                    matchToCancel = null
                }
            }
        )
    }

    selectedTournamentForRoster?.let { tour ->
        AdminTournamentRosterDialog(
            tournament = tour,
            viewModel = viewModel,
            onDismiss = { selectedTournamentForRoster = null }
        )
    }
}

@Composable
private fun AdminTournamentRosterDialog(
    tournament: TournamentEntity,
    viewModel: ArenaXViewModel,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    val registrations by viewModel.getRegistrationsForTournament(tournament.id).collectAsState(initial = emptyList())

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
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
                            text = "REGISTERED PARTICIPANTS",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${tournament.name} (${tournament.mode}) • ${registrations.size}/${tournament.maxSlots} Slots",
                            color = appColors.primaryAction,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (registrations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No teams or players have registered for this tournament yet.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(registrations) { reg ->
                            val regTime = DateTimeUtils.formatTimeIST(reg.registeredAt)
                            val decodedRoster = remember(reg.teammateIgnList, reg.playerIgn, reg.playerUid) {
                                RosterCodec.decodeRoster(
                                    rawContactPhone = reg.teammateIgnList,
                                    fallbackCaptainIgn = reg.playerIgn,
                                    fallbackCaptainUid = reg.playerUid
                                )
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Slot #${reg.slotNumber} • ${reg.teamName}",
                                            fontWeight = FontWeight.Black,
                                            color = appColors.primaryAction,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "${reg.paymentStatus} (${reg.status})",
                                            fontWeight = FontWeight.Bold,
                                            color = if (reg.status == "CONFIRMED") StatusSuccess else StatusWarning,
                                            fontSize = 10.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "Captain: ${decodedRoster.captain.ign} (UID: ${decodedRoster.captain.uid})",
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )

                                    if (decodedRoster.participants.size > 1) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Roster (${decodedRoster.participants.size} players): ${decodedRoster.toDisplaySummary()}",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    } else if (reg.teammateIgnList.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Roster: ${decodedRoster.toDisplaySummary()}",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }

                                    if (decodedRoster.contactPhone.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Contact: ${decodedRoster.contactPhone}",
                                            color = appColors.textTertiary,
                                            fontSize = 10.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "Registered: $regTime • Ref: ${reg.transactionRef}",
                                        color = appColors.textTertiary,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("btn_close_roster_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color = TextPrimary) {
    val appColors = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, color = color))
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(color = appColors.textSecondary, fontSize = 10.sp))
    }
}
