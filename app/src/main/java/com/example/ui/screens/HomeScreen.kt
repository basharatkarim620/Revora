package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.HomeBannerEntity
import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.RevoraAvatarImage
import com.example.ui.components.RevoraLogoMark
import com.example.ui.components.RevoraNetworkImage
import com.example.ui.components.RevoraTeamLogoImage
import com.example.ui.components.StatusChip
import com.example.ui.components.TournamentCard
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusError
import com.example.ui.theme.RevoraIcons
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.EsportsScoringEngine
import com.example.util.MatchRewardCalculator
import kotlinx.coroutines.delay

/**
 * Approved competitive player roles for Revora v2.1 Squad Finder & Recruitment.
 */
val APPROVED_SQUAD_ROLES = listOf("All Roles", "Assault", "Rush", "Sniper", "Support", "IGL")
val SQUAD_GAME_MODES = listOf("All Modes", "BR Squad", "CS 4v4", "BR Duo", "CS 2v2", "Lone Wolf")

/**
 * Real player recruitment card model built strictly from real database entities (no fake users).
 */
data class RecruitablePlayerCardModel(
    val userId: String,
    val ign: String,
    val uid: String,
    val avatarUrl: String,
    val primaryRole: String,
    val preferredMode: String,
    val playStyle: String = "Balanced",
    val availability: String = "Evening",
    val currentRank: String = "Unranked",
    val bio: String = "",
    val skillTags: List<String>,
    val availabilityStatus: String,
    val matchesPlayed: Int,
    val totalKills: Int,
    val currentSquadName: String
)

private sealed class HomeSubPage {
    data object None : HomeSubPage()
    data class TournamentHubView(val category: String) : HomeSubPage() // UPCOMING, MY_MATCHES, COMPLETED
    data class SquadFinderView(val mode: String) : HomeSubPage() // FIND_TEAM, RECRUIT_PLAYERS, INVITATIONS
    data class ChampionshipDetailView(val tournamentId: String) : HomeSubPage()
    data class MatchModeView(val modeName: String) : HomeSubPage()
}

@Composable
fun HomeScreen(viewModel: ArenaXViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()
    val allTournaments by viewModel.allTournaments.collectAsState()
    val allMatches by viewModel.allMatches.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val allResults by viewModel.allResults.collectAsState()
    val allTeams by viewModel.allTeams.collectAsState()
    val allTeamMembers by viewModel.allTeamMembers.collectAsState()
    val allHomeBanners by viewModel.allHomeBanners.collectAsState()
    val isUploadingImage by viewModel.isUploadingImage.collectAsState()
    val remoteMatchModes by viewModel.matchModesConfig.collectAsState()
    val squadRecruitmentPosts by viewModel.squadRecruitmentPosts.collectAsState()
    val playerAvailabilityPosts by viewModel.playerAvailabilityPosts.collectAsState()
    val teamJoinRequests by viewModel.teamJoinRequests.collectAsState()
    val teamInvitations by viewModel.teamInvitations.collectAsState()
    val requestedSquadFinderMode by viewModel.requestedSquadFinderMode.collectAsState()
    val championships by viewModel.championships.collectAsState()
    val championshipMatches by viewModel.championshipMatches.collectAsState()
    val championshipStandings by viewModel.championshipStandings.collectAsState()
    val inspectedPublicProfileUserId by viewModel.inspectedPublicProfileUserId.collectAsState()
    val inspectedPublicProfile by viewModel.inspectedPublicProfile.collectAsState()
    val isLoadingPublicProfile by viewModel.isLoadingPublicProfile.collectAsState()
    val publicProfileError by viewModel.publicProfileError.collectAsState()
    val inspectedSquadForDetails by viewModel.inspectedSquadForDetails.collectAsState()
    val isLoadingSquadDetails by viewModel.isLoadingSquadDetails.collectAsState()

    val appColors = LocalAppColors.current
    val context = LocalContext.current

    LaunchedEffect(currentUser?.id, allTournaments.size, allResults.size) {
        viewModel.syncRankedAndMissions()
        viewModel.syncChampionships()
    }

    var activeSubPage by remember { mutableStateOf<HomeSubPage>(HomeSubPage.None) }

    LaunchedEffect(requestedSquadFinderMode) {
        val mode = requestedSquadFinderMode
        if (!mode.isNullOrBlank()) {
            activeSubPage = HomeSubPage.SquadFinderView(mode)
            viewModel.consumeRequestedSquadFinderMode()
        }
    }

    BackHandler(enabled = activeSubPage != HomeSubPage.None) {
        activeSubPage = HomeSubPage.None
    }

    val joinedTournamentIds = remember(userRegistrations) {
        userRegistrations.filter { it.status != "CANCELLED" }.map { it.tournamentId }.toSet()
    }

    val upcomingTournaments = remember(allTournaments) {
        allTournaments.filter { categorizeTournamentStatusV21(it.status) in listOf("UPCOMING", "CURRENT_LIVE") }
    }
    val myJoinedTournaments = remember(allTournaments, joinedTournamentIds) {
        allTournaments.filter {
            it.id in joinedTournamentIds && categorizeTournamentStatusV21(it.status) != "CANCELLED"
        }
    }
    // Completed strictly excludes cancelled tournaments per Phase 6 & Phase 10
    val completedTournaments = remember(allTournaments) {
        allTournaments.filter { categorizeTournamentStatusV21(it.status) == "COMPLETED" }
    }

    // PART 2 — Dedicated Esports Championships ONLY (excludes regular admin/organizer tournaments)
    val dedicatedChampionshipTournaments = remember(upcomingTournaments, completedTournaments, championships) {
        val champIds = championships.map { it.id }.toSet()
        val champTourIds = championships.mapNotNull { it.tournamentId?.takeIf { id -> id.isNotBlank() } }.toSet()
        val fromTournaments = (upcomingTournaments + completedTournaments).filter { t ->
            !t.status.equals("DRAFT", ignoreCase = true) &&
                !t.status.equals("CANCELLED", ignoreCase = true) &&
                com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
                    tournament = t,
                    championshipTournamentIds = champTourIds,
                    championshipIds = champIds
                )
        }
        val existingIds = fromTournaments.map { it.id }.toSet()
        val mappedStandaloneChampionships = championships
            .filter {
                it.id.isNotBlank() &&
                    it.id !in existingIds &&
                    !it.status.equals("CANCELLED", ignoreCase = true) &&
                    !it.status.equals("DRAFT", ignoreCase = true)
            }
            .map { dto ->
                val startMillis = com.example.util.DateTimeUtils.parseIsoUTC(dto.startTime.orEmpty())
                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                val prizeInr = dto.resolvedPrizePoolAc.toDouble()
                TournamentEntity(
                    id = dto.id,
                    name = dto.resolvedName.ifBlank { "Revora Esports Championship" },
                    bannerUrl = dto.resolvedBannerUrl,
                    entryFee = dto.entryFeeAc.toDouble(),
                    prizePool = prizeInr,
                    firstPrize = prizeInr * 0.5,
                    secondPrize = prizeInr * 0.3,
                    perKillPrize = dto.rewardPerKillAc.toDouble(),
                    rewardPerKill = dto.rewardPerKillAc.toDouble(),
                    matchTimeMillis = startMillis,
                    registrationDeadlineMillis = (startMillis - 1800_000L).coerceAtLeast(0L),
                    mode = dto.gameMode.ifBlank { "BR Squad" },
                    mapName = dto.mapName.ifBlank { "Prime Arena" },
                    maxSlots = dto.maxTeams.coerceAtLeast(12),
                    registeredSlots = dto.registeredTeams.coerceAtLeast(0),
                    status = dto.status.ifBlank { "REGISTRATION_OPEN" },
                    organizerId = dto.effectiveOwnerUserId,
                    format = if (dto.format.contains("CHAMPIONSHIP", ignoreCase = true)) dto.format else "CHAMPIONSHIP — MULTI_STAGE",
                    rules = dto.rules
                )
            }
        (fromTournaments + mappedStandaloneChampionships).distinctBy { it.id }
    }

    val activeBanners = remember(allHomeBanners) {
        allHomeBanners.filter { it.isActive }.sortedBy { it.displayOrder }
    }

    if (inspectedPublicProfileUserId != null) {
        val remoteFriendRequests by viewModel.friendRequests.collectAsState()
        val blockedByMeMap by com.example.data.remote.SupabaseConfig.blockedUsersByMe.collectAsState()
        val blockedByPeerSet by com.example.data.remote.SupabaseConfig.usersWhoBlockedMe.collectAsState()
        val profileTargetId = inspectedPublicProfile?.id.orEmpty().ifBlank { inspectedPublicProfileUserId.orEmpty() }
        val profileTargetIgn = inspectedPublicProfile?.freeFireIgn.orEmpty().ifBlank { inspectedPublicProfile?.username.orEmpty() }
        val profileRelationship = remember(
            currentUser?.id,
            currentUser?.freeFireIgn,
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
            currentUserId = currentUser?.id.orEmpty(),
            currentUserIgn = currentUser?.freeFireIgn.orEmpty(),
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
            currentUser = currentUser,
            isLoadingMembers = isLoadingSquadDetails,
            isUploadingImage = isUploadingImage,
            pendingJoinRequests = pendingForSquad,
            onRespondJoinRequest = { reqId, accept ->
                viewModel.respondTeamJoinRequest(reqId, accept)
            },
            onSetViceCaptain = { memberUserId, _, promote ->
                viewModel.setSquadViceCaptain(squad.id, memberUserId, promote)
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
            onUpdateDescription = { desc ->
                viewModel.updateSquadDescription(squad.id, desc)
            },
            onRefreshMembers = { viewModel.refreshSquadDetails(squad.id) },
            onUploadCroppedLogo = { bitmap, onDone ->
                viewModel.uploadAndSaveCroppedSquadLogo(squad.id, bitmap, onDone)
            },
            onRemoveLogo = { onDone ->
                viewModel.removeSquadLogo(squad.id, onDone)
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

    when (val subPage = activeSubPage) {
        is HomeSubPage.TournamentHubView -> {
            TournamentHubSubScreen(
                initialCategory = subPage.category,
                upcomingTournaments = upcomingTournaments,
                myMatches = myJoinedTournaments,
                completedTournaments = completedTournaments,
                joinedTournamentIds = joinedTournamentIds,
                allResults = allResults,
                onBack = { activeSubPage = HomeSubPage.None },
                onTournamentClick = { viewModel.selectedTournamentForDetail.value = it },
                onJoinClick = { viewModel.tournamentToJoin.value = it },
                onOpenRoomClick = { viewModel.openRoomAccess(it) }
            )
            return
        }

        is HomeSubPage.SquadFinderView -> {
            LaunchedEffect(subPage.mode) {
                viewModel.syncSquadRecruitmentData()
            }
            SquadFinderSubScreen(
                initialMode = subPage.mode,
                currentUser = currentUser,
                teams = allTeams,
                teamMembers = allTeamMembers,
                allRegistrations = userRegistrations,
                allResults = allResults,
                squadRecruitmentPosts = squadRecruitmentPosts,
                playerAvailabilityPosts = playerAvailabilityPosts,
                teamJoinRequests = teamJoinRequests,
                teamInvitations = teamInvitations,
                isUploadingImage = isUploadingImage,
                onUploadTeamLogo = { uri, cb ->
                    viewModel.uploadImageFromUri(context, uri, folder = "team-logos", onUploaded = cb)
                },
                onRefreshTeamDetails = { teamId ->
                    viewModel.refreshSquadDetails(teamId)
                },
                onUploadCroppedSquadLogo = { teamId, bitmap, onDone ->
                    viewModel.uploadAndSaveCroppedSquadLogo(teamId, bitmap, onDone)
                },
                onRemoveSquadLogo = { teamId, onDone ->
                    viewModel.removeSquadLogo(teamId, onDone)
                },
                onOpenPlayerProfile = { userId, ign ->
                    viewModel.openPublicPlayerProfile(userId.ifBlank { ign }, ign)
                },
                onOpenSquadDetailsById = { teamId ->
                    viewModel.openSquadDetails(teamId)
                },
                onBack = { activeSubPage = HomeSubPage.None },
                onCreateSquad = { name, tag, logoUrl -> viewModel.createTeam(name, tag, logoUrl) },
                onRequestTeamJoin = { teamId, role, msg, cb ->
                    viewModel.requestTeamJoin(teamId, role, msg, cb)
                },
                onCancelTeamJoinRequest = { requestId, cb ->
                    viewModel.cancelTeamJoinRequest(requestId, cb)
                },
                onRespondTeamJoinRequest = { requestId, accept, cb ->
                    viewModel.respondTeamJoinRequest(requestId, accept, cb)
                },
                onSendTeamInvitation = { teamId, playerId, msg, cb ->
                    viewModel.sendTeamInvitation(teamId, playerId, msg, cb)
                },
                onRespondTeamInvitation = { invitationId, accept, cb ->
                    viewModel.respondTeamInvitation(invitationId, accept, cb)
                },
                onCancelTeamInvitation = { invitationId, cb ->
                    viewModel.cancelTeamInvitation(invitationId, cb)
                },
                onPublishSquadRecruitment = { teamId, roles, preferredRank, mode, slots, desc, status ->
                    viewModel.publishSquadRecruitmentPost(
                        roleNeeded = roles.firstOrNull() ?: "Assault",
                        preferredMode = mode,
                        description = desc,
                        teamIdOverride = teamId,
                        requiredRolesOverride = roles,
                        preferredRank = preferredRank,
                        openSlots = slots,
                        recruitmentStatus = status
                    )
                },
                onDeleteSquadRecruitment = { postId, teamId ->
                    viewModel.deleteSquadRecruitmentPost(postId, teamId)
                },
                onUpsertPlayerAvailability = { role, mode, playStyle, availability, bio, rank, cb ->
                    viewModel.upsertPlayerAvailabilityPost(
                        primaryRole = role,
                        preferredMode = mode,
                        playStyle = playStyle,
                        availability = availability,
                        description = bio,
                        isActive = true,
                        currentRank = rank,
                        onComplete = cb
                    )
                },
                onSetPlayerAvailabilityActive = { active, cb ->
                    viewModel.setPlayerAvailabilityActive(active, cb)
                },
                onOpenSquadChat = { teamId ->
                    viewModel.setActiveTeamIdForChat(teamId)
                    viewModel.selectChatChannelMode("SQUAD")
                    viewModel.openTeamChat()
                },
                onOpenGlobalRecruitChat = {
                    viewModel.selectChatChannelMode("GLOBAL")
                    viewModel.openTeamChat()
                },
                onSendRecruitMessage = { msg ->
                    viewModel.selectChatChannelMode("GLOBAL")
                    viewModel.sendTeamMessage(msg)
                }
            )
            return
        }

        is HomeSubPage.ChampionshipDetailView -> {
            val championship = dedicatedChampionshipTournaments.firstOrNull { it.id == subPage.tournamentId }
                ?: allTournaments.firstOrNull { it.id == subPage.tournamentId }
                ?: dedicatedChampionshipTournaments.firstOrNull()
            if (championship != null) {
                val champRegistrations by viewModel.getRegistrationsForTournament(championship.id)
                    .collectAsState(initial = emptyList())
                LaunchedEffect(championship.id) {
                    viewModel.loadChampionshipDetails(championship.id)
                    viewModel.syncRegistrationsForTournament(championship.id)
                }
                ChampionshipDetailsFullScreen(
                    tournament = championship,
                    matches = allMatches.filter { it.tournamentId == championship.id },
                    registrations = champRegistrations.ifEmpty {
                        userRegistrations.filter { it.tournamentId == championship.id && it.status != "CANCELLED" }
                    },
                    teams = allTeams,
                    teamMembers = allTeamMembers,
                    results = allResults.filter { it.tournamentId == championship.id },
                    standings = championshipStandings[championship.id].orEmpty(),
                    isJoined = championship.id in joinedTournamentIds,
                    onBack = { activeSubPage = HomeSubPage.None },
                    onJoinClick = { viewModel.tournamentToJoin.value = championship },
                    onViewRoomClick = { viewModel.openRoomAccess(championship) },
                    onOpenFullModal = { viewModel.selectedTournamentForDetail.value = championship }
                )
                return
            } else {
                activeSubPage = HomeSubPage.None
            }
        }

        is HomeSubPage.MatchModeView -> {
            MatchModeFilteredSubScreen(
                modeName = subPage.modeName,
                allTournaments = allTournaments,
                joinedTournamentIds = joinedTournamentIds,
                onBack = { activeSubPage = HomeSubPage.None },
                onTournamentClick = { viewModel.selectedTournamentForDetail.value = it },
                onJoinClick = { viewModel.tournamentToJoin.value = it }
            )
            return
        }

        HomeSubPage.None -> Unit
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 16.dp)
            .testTag("home_screen_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp)
    ) {
        // =========================================================================
        // 1. BANNER SECTION (Image-only 16:9 carousel, dots below, 5s auto-scroll)
        // =========================================================================
        item(key = "home_section_1_banner") {
            HomeBannerCarousel(
                banners = activeBanners,
                tournaments = allTournaments,
                onBannerClick = { banner ->
                    when (banner.destinationType) {
                        "WALLET" -> viewModel.selectTab(2)
                        "WHATSAPP", "TELEGRAM", "YOUTUBE", "INSTAGRAM", "HTTPS", "URL" -> {
                            val rawUrl = banner.destinationValue.trim()
                            val normalizedUrl = if (
                                rawUrl.startsWith("http://", ignoreCase = true) ||
                                rawUrl.startsWith("https://", ignoreCase = true)
                            ) rawUrl else "https://$rawUrl"
                            val parsedUri = runCatching { Uri.parse(normalizedUrl) }.getOrNull()
                            if (parsedUri != null && (parsedUri.scheme == "https" || parsedUri.scheme == "http") && !parsedUri.host.isNullOrBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, parsedUri))
                                }
                            }
                        }
                        "TOURNAMENT" -> {
                            val targetId = banner.destinationValue.ifBlank { banner.targetTournamentId }
                            val matchedTour = allTournaments.firstOrNull { it.id == targetId }
                            if (matchedTour != null) {
                                viewModel.selectedTournamentForDetail.value = matchedTour
                            } else {
                                viewModel.selectTab(1)
                            }
                        }
                        else -> viewModel.selectTab(1)
                    }
                },
                onFallbackTournamentClick = { tour ->
                    if (tour != null) {
                        viewModel.selectedTournamentForDetail.value = tour
                    } else {
                        viewModel.selectTab(1)
                    }
                }
            )
        }

        // =========================================================================
        // 2. TOURNAMENT HUB (Open Editorial Strip: Upcoming, My Matches, Completed)
        // =========================================================================
        item(key = "home_section_2_tournament_hub") {
            Column {
                HomeSectionHeader(
                    title = "TOURNAMENT HUB",
                    subtitle = "Quick access to schedules, your active slots & verified results"
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = appColors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.5.dp, appColors.divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("home_tournament_hub_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TournamentHubCompactOption(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_option_upcoming"),
                            icon = Icons.Default.Schedule,
                            title = "Upcoming Matches",
                            countLabel = "${upcomingTournaments.size} Live/Open",
                            onClick = { activeSubPage = HomeSubPage.TournamentHubView("UPCOMING") }
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(42.dp)
                                .background(appColors.divider)
                        )
                        TournamentHubCompactOption(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_option_my_matches"),
                            icon = Icons.Default.SportsEsports,
                            title = "My Matches",
                            countLabel = "${myJoinedTournaments.size} Joined",
                            onClick = { activeSubPage = HomeSubPage.TournamentHubView("MY_MATCHES") }
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(42.dp)
                                .background(appColors.divider)
                        )
                        TournamentHubCompactOption(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_option_completed"),
                            icon = Icons.Default.CheckCircle,
                            title = "Completed",
                            countLabel = "${completedTournaments.size} Finished",
                            onClick = { activeSubPage = HomeSubPage.TournamentHubView("COMPLETED") }
                        )
                    }
                }
            }
        }

        // =========================================================================
        // 3. FIND YOUR SQUAD (Two Independent Square Image Cards per Section 5.D)
        // =========================================================================
        item(key = "home_section_3_find_your_squad") {
            val findTeamImageUrl by SupabaseConfig.findATeamCardImageUrl.collectAsState()
            val findTeamActive by SupabaseConfig.findATeamCardActive.collectAsState()
            val recruitPlayersImageUrl by SupabaseConfig.recruitPlayersCardImageUrl.collectAsState()
            val recruitPlayersActive by SupabaseConfig.recruitPlayersCardActive.collectAsState()

            if (findTeamActive || recruitPlayersActive) {
                Column {
                    HomeSectionHeader(
                        title = "FIND YOUR SQUAD",
                        subtitle = "Discover competitive squads or build your tournament lineup"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_find_squad_row"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (findTeamActive) {
                            SquadCompactEntryCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .testTag("card_find_team"),
                                icon = RevoraIcons.FindTeam,
                                title = "Find a Team",
                                subtitle = "Discover Your Squad",
                                badgeText = "${allTeams.size} Squads",
                                imageUrl = findTeamImageUrl,
                                onClick = { activeSubPage = HomeSubPage.SquadFinderView("FIND_TEAM") }
                            )
                        }
                        if (recruitPlayersActive) {
                            SquadCompactEntryCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .testTag("card_recruit_players"),
                                icon = RevoraIcons.RecruitPlayers,
                                title = "Recruit Players",
                                subtitle = "Build Your Lineup",
                                badgeText = "Assault • Sniper • IGL",
                                imageUrl = recruitPlayersImageUrl,
                                onClick = { activeSubPage = HomeSubPage.SquadFinderView("RECRUIT_PLAYERS") }
                            )
                        }
                    }
                    val pendingInvitesForHome = teamInvitations.count {
                        currentUser != null && it.playerId.equals(currentUser?.id.orEmpty(), ignoreCase = true) && it.isPending
                    }
                    if (pendingInvitesForHome > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BooyahGold.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeSubPage = HomeSubPage.SquadFinderView("INVITATIONS") }
                                .testTag("home_pending_squad_invites_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "You have $pendingInvitesForHome pending squad invitation${if (pendingInvitesForHome > 1) "s" else ""}",
                                    color = BooyahGold,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "VIEW INVITES",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 4. ESPORTS CHAMPIONSHIPS (Prominent Championship cards & series details)
        // =========================================================================
        item(key = "home_section_4_esports_championships") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HomeSectionHeader(
                        title = "ESPORTS CHAMPIONSHIPS",
                        subtitle = "Official single-match & multi-stage championship series"
                    )
                    Text(
                        text = "VIEW ALL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = appColors.primaryAction
                        ),
                        modifier = Modifier
                            .clickable { viewModel.selectTab(1) }
                            .padding(4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (dedicatedChampionshipTournaments.isEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_no_tournaments_home"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            RevoraLogoMark(sizeDp = 42)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No Championships Currently Scheduled",
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Official multi-stage Esports Championships appear here. Regular match-mode tournaments are available in Tournament Hub & Match Modes.",
                                color = appColors.textSecondary,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.selectTab(1) },
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("EXPLORE TOURNAMENT LOBBY", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    val championshipList = dedicatedChampionshipTournaments.take(3)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        championshipList.forEachIndexed { idx, championship ->
                            val matchesForChamp = allMatches.filter { it.tournamentId == championship.id }
                            EsportsChampionshipCard(
                                tournament = championship,
                                matchCount = matchesForChamp.size.coerceAtLeast(1),
                                isJoined = joinedTournamentIds.contains(championship.id),
                                isPrimaryFeatured = idx == 0,
                                onCardClick = {
                                    activeSubPage = HomeSubPage.ChampionshipDetailView(championship.id)
                                },
                                onQuickInspectClick = {
                                    viewModel.selectedTournamentForDetail.value = championship
                                },
                                onJoinClick = {
                                    viewModel.tournamentToJoin.value = championship
                                }
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 5. MATCH MODES (Configured via match_modes_config with fallback to 14 Approved Modes)
        // =========================================================================
        item(key = "home_section_5_match_modes") {
            val mergedMatchModes = remember(remoteMatchModes) {
                com.example.data.remote.dto.MatchModeConfigDto.mergeWithDefaults(remoteMatchModes)
            }
            val effectiveModes = remember(mergedMatchModes) {
                mergedMatchModes
                    .filter { it.resolvedIsActive }
                    .sortedBy { it.resolvedSortOrder }
                    .map { it.displayName }
                    .distinct()
            }
            Column {
                HomeSectionHeader(
                    title = "MATCH MODES",
                    subtitle = "Select a competitive mode to view matching tournaments"
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (effectiveModes.isEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_match_modes_empty"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "No active match modes configured.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    MatchModesCompactGrid(
                        modes = effectiveModes,
                        allTournaments = upcomingTournaments,
                        remoteConfigs = remoteMatchModes,
                        onModeClick = { modeName ->
                            activeSubPage = HomeSubPage.MatchModeView(modeName)
                        }
                    )
                }
            }
        }

        // Help & Support Footer Callout
        item(key = "home_footer_support") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openSupportDesk() },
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HeadsetMic,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Need Help or Rule Clarification?",
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Chat directly with Revora tournament officials",
                                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp)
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
private fun HomeSectionHeader(
    title: String,
    subtitle: String
) {
    val appColors = LocalAppColors.current
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = appColors.textPrimary,
                fontSize = 13.sp
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                color = appColors.textSecondary,
                fontSize = 11.sp
            )
        )
    }
}

/**
 * Clean Image-Only 16:9 Banner Carousel
 */
@Composable
private fun HomeBannerCarousel(
    banners: List<HomeBannerEntity>,
    tournaments: List<TournamentEntity>,
    onBannerClick: (HomeBannerEntity) -> Unit,
    onFallbackTournamentClick: (TournamentEntity?) -> Unit
) {
    val appColors = LocalAppColors.current
    if (banners.isEmpty()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .testTag("home_banner_carousel_empty"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.surface),
            border = BorderStroke(1.dp, appColors.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RevoraLogoMark(sizeDp = 40)
                    Text(
                        text = "Revora Esports Official Arena",
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Verified Esports Championships, Custom Rooms & Instant Rewards",
                        color = appColors.textSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { banners.size })
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(banners.size, isDragged) {
        if (banners.size > 1 && !isDragged) {
            while (true) {
                delay(5000L)
                val nextPage = (pagerState.currentPage + 1) % banners.size
                runCatching { pagerState.animateScrollToPage(nextPage) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_banner_carousel")
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 12.dp
        ) { page ->
            val banner = banners[page]
            val rawBannerImg = banner.imageUrl.ifBlank { banner.storagePath }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clickable {
                        if (banners.isNotEmpty()) {
                            onBannerClick(banner)
                        } else {
                            val tour = tournaments.firstOrNull { it.id == banner.targetTournamentId }
                            onFallbackTournamentClick(tour)
                        }
                    }
                    .testTag("home_banner_slide_$page"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border)
            ) {
                RevoraNetworkImage(
                    rawUrlOrPath = rawBannerImg,
                    contentDescription = banner.title.ifBlank { "Promotional Banner" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    fallbackContent = {
                        RevoraLogoMark(sizeDp = 44)
                    }
                )
            }
        }

        if (banners.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(banners.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (isSelected) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) appColors.primaryAction else appColors.border)
                    )
                }
            }
        }
    }
}

@Composable
private fun TournamentHubCompactOption(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    countLabel: String,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Column(
        modifier = modifier
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = appColors.primaryAction,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = appColors.textPrimary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = countLabel,
            color = appColors.primaryAction,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SquadCompactEntryCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String = "",
    imageUrl: String = "",
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    val normalizedImg = SupabaseConfig.normalizeStoragePublicUrl(imageUrl).ifBlank { imageUrl.trim() }

    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-background image or rich competitive dark slate backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF0E1726),
                                Color(0xFF162742),
                                appColors.primaryAction.copy(alpha = 0.42f)
                            )
                        )
                    )
            ) {
                // Decorative geometric icon watermark in upper-right when no custom image is uploaded
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.09f),
                    modifier = Modifier
                        .size(96.dp)
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 4.dp)
                )
            }

            if (normalizedImg.isNotBlank()) {
                RevoraNetworkImage(
                    rawUrlOrPath = normalizedImg,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Readability scrim so white title and subtitle directly over the image always have high contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.45f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
            )

            // Top row: Icon badge + live badge pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(appColors.primaryAction.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (badgeText.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Bottom overlay: Title and Subtitle directly over the square image with strong contrast
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EsportsChampionshipCard(
    tournament: TournamentEntity,
    matchCount: Int,
    isJoined: Boolean,
    isPrimaryFeatured: Boolean,
    onCardClick: () -> Unit,
    onQuickInspectClick: () -> Unit,
    onJoinClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    val prizeAc = kotlin.math.round(tournament.prizePool).toInt()
    val entryAc = kotlin.math.round(tournament.entryFee).toInt()
    val stageBadge = when {
        matchCount >= 3 -> "MULTI-STAGE SERIES • $matchCount MATCHES"
        matchCount == 2 -> "QUALIFIERS + GRAND FINAL"
        else -> "OFFICIAL CHAMPIONSHIP"
    }
    val hasBanner = SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl).isNotBlank()
    val canonicalMode = remember(tournament.mode, tournament.format) {
        EsportsScoringEngine.resolveCanonicalMode(tournament.mode, tournament.format)
    }
    val slotRatio = (tournament.registeredSlots.toFloat() / tournament.maxSlots.coerceAtLeast(1)).coerceIn(0f, 1f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
            .let { if (isPrimaryFeatured) it.testTag("featured_banner_card") else it },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPrimaryFeatured) appColors.primaryAction.copy(alpha = 0.55f) else appColors.border
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0E1626),
                                    Color(0xFF152540),
                                    appColors.primaryAction.copy(alpha = 0.28f)
                                )
                            )
                        )
                )
                if (hasBanner) {
                    RevoraNetworkImage(
                        rawUrlOrPath = tournament.bannerUrl,
                        contentDescription = tournament.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 18.dp)
                    ) {
                        RevoraLogoMark(sizeDp = 76)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = if (hasBanner) 0.16f else 0.10f),
                                    Color.Black.copy(alpha = 0.86f)
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Text(
                                text = stageBadge,
                                fontWeight = FontWeight.Black,
                                color = ElectricCyan,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${canonicalMode.displayLabel} • ${tournament.mapName}",
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                    StatusChip(status = tournament.status)
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = tournament.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            fontSize = 17.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Official Organiser: ${tournament.organizerName.ifBlank { "Revora Official" }} • ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)}",
                        color = Color(0xFFC8D3E6),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PRIZE POOL",
                            color = appColors.textTertiary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$prizeAc AC",
                            color = BooyahGold,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(appColors.divider)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Text(
                            text = "ENTRY FEE",
                            color = appColors.textTertiary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (tournament.entryFee <= 0.0) "FREE" else "$entryAc AC",
                            color = if (tournament.entryFee <= 0.0) StatusSuccess else appColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(appColors.divider)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Text(
                            text = "PARTICIPANTS",
                            color = appColors.textTertiary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${tournament.registeredSlots}/${tournament.maxSlots}",
                            color = appColors.primaryAction,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Registration Fill",
                        color = appColors.textSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "${(slotRatio * 100).toInt()}%",
                        color = appColors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { slotRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = appColors.primaryAction,
                    trackColor = appColors.cardElevated
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCardClick,
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "CHAMPIONSHIP HUB",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            fontSize = 10.5.sp
                        )
                    }

                    if (isJoined) {
                        Button(
                            onClick = onQuickInspectClick,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (tournament.roomReleased) "VIEW CREDENTIALS" else "REGISTERED",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    } else if (categorizeTournamentStatusV21(tournament.status) != "COMPLETED") {
                        Button(
                            onClick = onJoinClick,
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .let { if (isPrimaryFeatured) it.testTag("btn_featured_join") else it }
                        ) {
                            Text(
                                text = "JOIN NOW",
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Match Modes Grid (14 Approved Modes, no "BR Survival 2")
 * Renders mode thumbnail if available or clean mode vector icon.
 */
@Composable
private fun MatchModesCompactGrid(
    modes: List<String>,
    allTournaments: List<TournamentEntity>,
    remoteConfigs: List<com.example.data.remote.dto.MatchModeConfigDto> = emptyList(),
    onModeClick: (String) -> Unit
) {
    val appColors = LocalAppColors.current
    val rows = remember(modes) { modes.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_match_modes_grid"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { modeName ->
                    val matchingTours = allTournaments.filter { t ->
                        categorizeTournamentStatusV21(t.status) !in listOf("CANCELLED", "DRAFT") &&
                            (t.mode.equals(modeName, ignoreCase = true) ||
                                t.format.contains(modeName, ignoreCase = true) ||
                                t.name.contains(modeName, ignoreCase = true) ||
                                com.example.util.EsportsScoringEngine.resolveCanonicalMode(t.mode, t.format)
                                    .displayLabel.equals(modeName, ignoreCase = true))
                    }
                    val matchingCount = matchingTours.size
                    val canonicalConfigs = com.example.data.remote.dto.MatchModeConfigDto.mergeWithDefaults(remoteConfigs)
                    val matchedConfig = canonicalConfigs.firstOrNull {
                        it.modeKey.equals(modeName, ignoreCase = true) ||
                            it.displayName.equals(modeName, ignoreCase = true)
                    }
                    val modeDescription = matchedConfig?.description?.trim().orEmpty()
                    // Strictly use only this mode's own configured image_url so changing one mode never affects another mode
                    val modeThumbnail = matchedConfig?.resolvedImageUrl?.takeIf { it.isNotBlank() }.orEmpty()

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onModeClick(modeName) }
                            .testTag("mode_chip_${modeName.lowercase().replace(" ", "_")}"),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.dp, appColors.border),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(appColors.primaryAction.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (modeThumbnail.isNotBlank()) {
                                        RevoraNetworkImage(
                                            rawUrlOrPath = modeThumbnail,
                                            contentDescription = modeName,
                                            modifier = Modifier.fillMaxSize(),
                                            fallbackContent = {
                                                Icon(
                                                    imageVector = RevoraIcons.iconForMatchMode(modeName),
                                                    contentDescription = modeName,
                                                    tint = appColors.primaryAction,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        )
                                    } else {
                                        Icon(
                                            imageVector = RevoraIcons.iconForMatchMode(modeName),
                                            contentDescription = modeName,
                                            tint = appColors.primaryAction,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = modeName,
                                        fontWeight = FontWeight.Bold,
                                        color = appColors.textPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            matchingCount > 0 -> "$matchingCount Open"
                                            modeDescription.isNotBlank() -> modeDescription
                                            else -> "Official Mode"
                                        },
                                        color = if (matchingCount > 0) appColors.primaryAction else appColors.textTertiary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = appColors.textTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ============================================================================
// DEDICATED SUB-SCREENS FOR HOME HUBS
// ============================================================================

@Composable
private fun TournamentHubSubScreen(
    initialCategory: String,
    upcomingTournaments: List<TournamentEntity>,
    myMatches: List<TournamentEntity>,
    completedTournaments: List<TournamentEntity>,
    joinedTournamentIds: Set<String>,
    allResults: List<TournamentResultEntity>,
    onBack: () -> Unit,
    onTournamentClick: (TournamentEntity) -> Unit,
    onJoinClick: (TournamentEntity) -> Unit,
    onOpenRoomClick: (TournamentEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    var selectedCategory by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }

    val listToShow = when (selectedCategory) {
        "MY_MATCHES" -> myMatches
        "COMPLETED" -> completedTournaments
        else -> upcomingTournaments
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
    ) {
        Surface(color = appColors.surface, tonalElevation = 2.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = appColors.textPrimary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text("Tournament Hub", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 16.sp)
                        Text("Upcoming matches, your active slots & completed standings", color = appColors.textSecondary, fontSize = 11.sp)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "UPCOMING" to "Upcoming (${upcomingTournaments.size})",
                        "MY_MATCHES" to "My Matches (${myMatches.size})",
                        "COMPLETED" to "Completed (${completedTournaments.size})"
                    ).forEach { (key, label) ->
                        val selected = selectedCategory == key
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = appColors.primaryAction,
                                selectedLabelColor = Color.White,
                                containerColor = appColors.background,
                                labelColor = appColors.textSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(color = appColors.divider)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            if (listToShow.isEmpty()) {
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
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = appColors.textTertiary, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when (selectedCategory) {
                                    "MY_MATCHES" -> "You haven't joined any active matches yet"
                                    "COMPLETED" -> "No completed matches yet"
                                    else -> "No upcoming matches scheduled"
                                },
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                items(listToShow, key = { it.id }) { tour ->
                    TournamentCard(
                        tournament = tour,
                        isJoined = joinedTournamentIds.contains(tour.id),
                        onCardClick = { onTournamentClick(tour) },
                        onJoinClick = { onJoinClick(tour) }
                    )
                }
            }
        }
    }
}

/**
 * PHASE 5: FIND YOUR SQUAD COMPLETE REDESIGN
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SquadFinderSubScreen(
    initialMode: String,
    currentUser: UserEntity?,
    teams: List<TeamEntity>,
    teamMembers: List<TeamMemberEntity>,
    allRegistrations: List<RegistrationEntity>,
    allResults: List<TournamentResultEntity>,
    squadRecruitmentPosts: List<com.example.data.remote.dto.SquadRecruitmentPostDto> = emptyList(),
    playerAvailabilityPosts: List<com.example.data.remote.dto.PlayerAvailabilityPostDto> = emptyList(),
    teamJoinRequests: List<com.example.data.remote.dto.TeamJoinRequestDto> = emptyList(),
    teamInvitations: List<com.example.data.remote.dto.TeamInvitationDto> = emptyList(),
    isUploadingImage: Boolean = false,
    onUploadTeamLogo: (Uri, (String) -> Unit) -> Unit = { uri, cb -> cb(uri.toString()) },
    onRefreshTeamDetails: (String) -> Unit = {},
    onUploadCroppedSquadLogo: (String, android.graphics.Bitmap, (Boolean, String?) -> Unit) -> Unit = { _, _, cb -> cb(false, null) },
    onRemoveSquadLogo: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onOpenPlayerProfile: (String, String) -> Unit = { _, _ -> },
    onOpenSquadDetailsById: (String) -> Unit = {},
    onBack: () -> Unit,
    onCreateSquad: (String, String, String) -> Unit,
    onRequestTeamJoin: (String, String, String, (Boolean, String) -> Unit) -> Unit = { _, _, _, cb -> cb(false, "") },
    onCancelTeamJoinRequest: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "") },
    onRespondTeamJoinRequest: (String, Boolean, (Boolean, String) -> Unit) -> Unit = { _, _, cb -> cb(false, "") },
    onSendTeamInvitation: (String, String, String, (Boolean, String) -> Unit) -> Unit = { _, _, _, cb -> cb(false, "") },
    onRespondTeamInvitation: (String, Boolean, (Boolean, String) -> Unit) -> Unit = { _, _, cb -> cb(false, "") },
    onCancelTeamInvitation: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "") },
    onPublishSquadRecruitment: (
        teamId: String,
        roles: List<String>,
        preferredRank: String,
        mode: String,
        openSlots: Int,
        description: String,
        status: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteSquadRecruitment: (postId: String, teamId: String) -> Unit = { _, _ -> },
    onUpsertPlayerAvailability: (
        role: String,
        mode: String,
        playStyle: String,
        availability: String,
        bio: String,
        currentRank: String,
        onComplete: (Boolean, String) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(false, "") },
    onSetPlayerAvailabilityActive: (Boolean, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "") },
    onOpenSquadChat: (String) -> Unit,
    onOpenGlobalRecruitChat: () -> Unit,
    onSendRecruitMessage: (String) -> Unit
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val squadRecruitmentStatusMap by SupabaseConfig.squadRecruitmentStatusById.collectAsState()
    var selectedTab by rememberSaveable(initialMode) {
        mutableStateOf(
            when (initialMode.uppercase()) {
                "RECRUIT_PLAYERS" -> "RECRUIT_PLAYERS"
                "INVITATIONS" -> "INVITATIONS"
                else -> "FIND_TEAM"
            }
        )
    }
    var selectedRoleFilter by rememberSaveable { mutableStateOf("All Roles") }
    var selectedModeFilter by rememberSaveable { mutableStateOf("All Modes") }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Create Squad Form State
    var showCreateSquadForm by remember { mutableStateOf(false) }
    var newSquadName by remember { mutableStateOf("") }
    var newSquadTag by remember { mutableStateOf("") }
    var newSquadLogoUrl by remember { mutableStateOf("") }
    var newSquadMode by remember { mutableStateOf("BR Squad") }
    val newSquadRecruitingRoles = remember { mutableStateListOf("Assault", "Rush", "Sniper", "Support", "IGL") }

    // Custom recruitment metadata per team
    val customTeamModes = remember { mutableStateMapOf<String, String>() }
    val customTeamTypes = remember { mutableStateMapOf<String, String>() }
    val customTeamRoles = remember { mutableStateMapOf<String, List<String>>() }
    val requestedTeamIds = remember { mutableStateListOf<String>() }
    val invitedPlayerIds = remember { mutableStateListOf<String>() }

    // Current user's existing availability post from Supabase
    val existingMyAvailabilityPost = remember(playerAvailabilityPosts, currentUser?.id) {
        playerAvailabilityPosts.firstOrNull { it.playerId == currentUser?.id }
    }
    val rankedRegistryVersion by SupabaseConfig.rankedRegistryVersion.collectAsState()
    val userRankedProfile = remember(currentUser?.id, rankedRegistryVersion) {
        SupabaseConfig.getUserRankedProfile(userId = currentUser?.id)
    }

    // Current user's personal availability card state mapped to live player_availability_posts columns
    var myPrimaryRole by rememberSaveable(existingMyAvailabilityPost?.preferredRole) {
        mutableStateOf(existingMyAvailabilityPost?.preferredRole?.takeIf { it.isNotBlank() } ?: "Assault")
    }
    var myPreferredMode by rememberSaveable(existingMyAvailabilityPost?.preferredMode) {
        mutableStateOf(existingMyAvailabilityPost?.preferredMode?.takeIf { it.isNotBlank() } ?: (currentUser?.preferredMode ?: "BR Squad"))
    }
    var myPlayStyle by rememberSaveable(existingMyAvailabilityPost?.playStyle) {
        mutableStateOf(existingMyAvailabilityPost?.playStyle?.takeIf { it.isNotBlank() } ?: "Balanced")
    }
    var myAvailabilityWindow by rememberSaveable(existingMyAvailabilityPost?.availability) {
        val raw = existingMyAvailabilityPost?.availability?.takeIf {
            it.isNotBlank() && !it.equals("UNAVAILABLE", ignoreCase = true)
        }
        mutableStateOf(raw ?: "Evening")
    }
    var myCurrentRank by rememberSaveable(currentUser?.id, userRankedProfile?.formattedCareerRank) {
        mutableStateOf(userRankedProfile?.formattedCareerRank ?: "Unranked")
    }
    var myShortBio by rememberSaveable(existingMyAvailabilityPost?.description) {
        mutableStateOf(
            existingMyAvailabilityPost?.description?.takeIf { it.isNotBlank() }
                ?: SupabaseConfig.getUserBio(currentUser?.id, currentUser?.freeFireIgn).ifBlank {
                    "Looking for a dedicated tournament squad with active comms."
                }
        )
    }
    var isMyAvailabilityActive by rememberSaveable(existingMyAvailabilityPost?.isActive) {
        mutableStateOf(existingMyAvailabilityPost?.isActive ?: false)
    }
    var showEditMyAvailability by remember { mutableStateOf(false) }

    // Squad Leader multi-squad recruitment management state
    val myLedTeams = remember(teams, currentUser?.id) {
        teams.filter { currentUser != null && it.leaderUserId.equals(currentUser.id, ignoreCase = true) }
    }
    var selectedManagedSquadId by rememberSaveable(myLedTeams.size) {
        mutableStateOf(myLedTeams.firstOrNull()?.id.orEmpty())
    }
    val activeManagedSquad = remember(myLedTeams, selectedManagedSquadId) {
        myLedTeams.firstOrNull { it.id == selectedManagedSquadId } ?: myLedTeams.firstOrNull()
    }
    var showEditSquadRecruitment by remember { mutableStateOf(false) }

    // Modal inspection states
    var selectedTeamForInspection by remember { mutableStateOf<TeamEntity?>(null) }
    var selectedPlayerForInspection by remember { mutableStateOf<RecruitablePlayerCardModel?>(null) }

    val teamLogoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadTeamLogo(uri) { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    newSquadLogoUrl = uploadedUrl
                }
            }
        }
    }

    val rolesPool = listOf("Assault", "Rush", "Sniper", "Support", "IGL")
    val modesPool = listOf("BR Squad", "CS 4v4", "BR Duo", "CS 2v2")
    val playStylesPool = listOf("Balanced", "Aggressive", "Tactical", "Support", "Sniper")
    val availabilityPool = listOf("Morning", "Afternoon", "Evening", "Late Night", "Flexible")
    val ranksPool = listOf("Any", "Bronze III", "Silver I", "Gold I", "Platinum I", "Diamond I", "Master", "Legend")

    // Discover active recruitment profiles from Supabase player_availability_posts (not fabricated local data)
    val recruitablePlayers = remember(
        currentUser,
        teams,
        teamMembers,
        playerAvailabilityPosts,
        rankedRegistryVersion,
        myPrimaryRole,
        myPreferredMode,
        myPlayStyle,
        myAvailabilityWindow,
        myCurrentRank,
        myShortBio,
        isMyAvailabilityActive
    ) {
        val mapByKey = linkedMapOf<String, RecruitablePlayerCardModel>()
        playerAvailabilityPosts.filter { it.isActive }.forEach { post ->
            if (post.playerId.isNotBlank()) {
                val isSelf = currentUser != null && post.playerId.equals(currentUser.id, ignoreCase = true)
                val resolvedIgn = if (isSelf && currentUser?.freeFireIgn?.isNotBlank() == true) {
                    currentUser.freeFireIgn
                } else {
                    post.playerIgn.ifBlank { "Verified Player" }
                }
                val selfTeamName = if (isSelf && currentUser != null) {
                    teams.firstOrNull {
                        it.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
                            teamMembers.any { m -> m.teamId == it.id && m.userId.equals(currentUser.id, ignoreCase = true) }
                    }?.name ?: "Free Agent"
                } else {
                    post.currentSquadName.ifBlank { "Free Agent" }
                }
                mapByKey[post.playerId.lowercase()] = RecruitablePlayerCardModel(
                    userId = post.playerId,
                    ign = resolvedIgn,
                    uid = post.playerUid.ifBlank { "Verified" },
                    avatarUrl = post.avatarUrl?.ifBlank { null } ?: SupabaseConfig.getUserAvatar(post.playerId, resolvedIgn),
                    primaryRole = post.resolvedPrimaryRole,
                    preferredMode = post.preferredMode.ifBlank { "BR Squad" },
                    playStyle = post.playStyle.ifBlank { "Balanced" },
                    availability = post.availability.ifBlank { "Evening" },
                    currentRank = SupabaseConfig.getUserRankedProfile(userId = post.playerId)?.formattedCareerRank
                        ?: post.currentRank.takeUnless { it.isBlank() || it.equals("Bronze III", ignoreCase = true) }
                        ?: "Unranked",
                    bio = post.description,
                    skillTags = post.skillTags.ifEmpty { listOf("Active", post.resolvedPrimaryRole) },
                    availabilityStatus = post.resolvedAvailabilityStatus,
                    matchesPlayed = post.matchesPlayed,
                    totalKills = post.totalKills,
                    currentSquadName = selfTeamName
                )
            }
        }

        mapByKey.values.toList()
    }

    var selectedRecruitmentStatusFilter by rememberSaveable { mutableStateOf("All Status") }
    var selectedRankFilter by rememberSaveable { mutableStateOf("All Ranks") }
    var sortMode by rememberSaveable { mutableStateOf("Recommended") }
    val bookmarkedTeamIds = remember { mutableStateListOf<String>() }
    val customTeamDescriptions = remember { mutableStateMapOf<String, String>() }

    val filteredTeams = remember(
        teams,
        teamMembers,
        squadRecruitmentPosts,
        squadRecruitmentStatusMap,
        searchQuery,
        selectedRoleFilter,
        selectedModeFilter,
        selectedRankFilter,
        selectedRecruitmentStatusFilter,
        sortMode,
        customTeamModes,
        customTeamRoles
    ) {
        val base = teams.filter { team ->
            val post = squadRecruitmentPosts.firstOrNull { it.teamId == team.id }
            val teamStatus = squadRecruitmentStatusMap[team.id] ?: "OPEN"
            val isClosedSquad = teamStatus.equals("CLOSED", ignoreCase = true) ||
                (post != null && (post.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true) || !post.isOpen))
            if (isClosedSquad) {
                false
            } else {
                val teamMode = post?.gameMode?.ifBlank { null } ?: post?.preferredMode?.ifBlank { null } ?: customTeamModes[team.id] ?: "BR Squad"
                val teamRank = post?.preferredRank?.ifBlank { null } ?: "Any"
                val teamRoles = post?.neededRolesList?.takeIf { it.isNotEmpty() } ?: customTeamRoles[team.id] ?: rolesPool
                val rosterSize = teamMembers.count { it.teamId == team.id }.coerceAtLeast(1)
                val maxSize = 4
                val hasOpenSlots = rosterSize < maxSize && !teamStatus.equals("FULL", ignoreCase = true)
                val matchesQuery = searchQuery.isBlank() ||
                    team.name.contains(searchQuery, ignoreCase = true) ||
                    team.tag.contains(searchQuery, ignoreCase = true) ||
                    team.leaderIgn.contains(searchQuery, ignoreCase = true)
                val matchesRole = selectedRoleFilter == "All Roles" || teamRoles.any { it.equals(selectedRoleFilter, ignoreCase = true) }
                val matchesMode = selectedModeFilter == "All Modes" || teamMode.equals(selectedModeFilter, ignoreCase = true)
                val matchesRank = selectedRankFilter == "All Ranks" || teamRank.equals(selectedRankFilter, ignoreCase = true)
                val matchesStatus = when (selectedRecruitmentStatusFilter) {
                    "Open Slots" -> hasOpenSlots
                    "Roster Full" -> !hasOpenSlots
                    else -> true
                }
                matchesQuery && matchesRole && matchesMode && matchesRank && matchesStatus
            }
        }
        when (sortMode) {
            "Open Slots" -> base.sortedByDescending { team ->
                val count = teamMembers.count { it.teamId == team.id }.coerceAtLeast(1)
                (4 - count).coerceAtLeast(0)
            }
            "A - Z" -> base.sortedBy { it.name.lowercase() }
            else -> base.sortedByDescending { team ->
                val count = teamMembers.count { it.teamId == team.id }.coerceAtLeast(1)
                val post = squadRecruitmentPosts.firstOrNull { it.teamId == team.id }
                (if (count < 4) 100 else 0) + (if (post != null && post.isOpen) 50 else 0)
            }
        }
    }

    val filteredPlayers = remember(recruitablePlayers, searchQuery, selectedRoleFilter, selectedModeFilter, selectedRankFilter) {
        recruitablePlayers.filter { player ->
            val matchesQuery = searchQuery.isBlank() ||
                player.ign.contains(searchQuery, ignoreCase = true) ||
                player.uid.contains(searchQuery, ignoreCase = true) ||
                player.primaryRole.contains(searchQuery, ignoreCase = true) ||
                player.playStyle.contains(searchQuery, ignoreCase = true)
            val matchesRole = selectedRoleFilter == "All Roles" || player.primaryRole.equals(selectedRoleFilter, ignoreCase = true)
            val matchesMode = selectedModeFilter == "All Modes" || player.preferredMode.equals(selectedModeFilter, ignoreCase = true)
            val matchesRank = selectedRankFilter == "All Ranks" || selectedRankFilter == "Any" || player.currentRank.contains(selectedRankFilter, ignoreCase = true)
            matchesQuery && matchesRole && matchesMode && matchesRank
        }
    }

    // Dedicated Team Details Modal (STRICT: Shows ONLY team logo, never a separate team cover banner)
    selectedTeamForInspection?.let { rawInspectedTeam ->
        val inspectedTeam = teams.firstOrNull { it.id == rawInspectedTeam.id } ?: rawInspectedTeam
        LaunchedEffect(inspectedTeam.id) {
            onRefreshTeamDetails(inspectedTeam.id)
        }

        var pendingInspectLogoCropUri by remember(inspectedTeam.id) { mutableStateOf<Uri?>(null) }
        val inspectLogoPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri: Uri? ->
            if (uri != null) {
                pendingInspectLogoCropUri = uri
            }
        }

        pendingInspectLogoCropUri?.let { cropUri ->
            com.example.ui.components.AvatarCropPreviewDialog(
                uri = cropUri,
                isUploading = isUploadingImage,
                onConfirmCropAndUpload = { croppedBitmap ->
                    onUploadCroppedSquadLogo(inspectedTeam.id, croppedBitmap) { _, _ ->
                        pendingInspectLogoCropUri = null
                    }
                },
                onDismiss = { pendingInspectLogoCropUri = null }
            )
        }

        val roster = remember(teamMembers, inspectedTeam.id, inspectedTeam.leaderUserId, inspectedTeam.leaderIgn) {
            val raw = teamMembers.filter { it.teamId == inspectedTeam.id }.toMutableList()
            if (inspectedTeam.leaderUserId.isNotBlank() || inspectedTeam.leaderIgn.isNotBlank()) {
                val hasLeader = raw.any {
                    (inspectedTeam.leaderUserId.isNotBlank() && it.userId == inspectedTeam.leaderUserId) ||
                        (inspectedTeam.leaderIgn.isNotBlank() && it.ign.equals(inspectedTeam.leaderIgn, ignoreCase = true))
                }
                if (!hasLeader) {
                    raw.add(
                        0,
                        TeamMemberEntity(
                            id = "${inspectedTeam.id}_${inspectedTeam.leaderUserId.ifBlank { "leader" }}",
                            teamId = inspectedTeam.id,
                            userId = inspectedTeam.leaderUserId,
                            ign = inspectedTeam.leaderIgn.ifBlank { "Squad Leader" },
                            uid = "Leader",
                            role = "LEADER"
                        )
                    )
                }
            }
            raw.distinctBy { it.userId.ifBlank { it.ign.lowercase() } }
        }
        val effectiveRosterCount = roster.size.coerceAtLeast(1)
        val maxRosterSize = 4
        val openSlots = (maxRosterSize - effectiveRosterCount).coerceAtLeast(0)
        val teamPost = squadRecruitmentPosts.firstOrNull { it.teamId == inspectedTeam.id }
        val teamRoles = teamPost?.neededRolesList?.takeIf { it.isNotEmpty() } ?: customTeamRoles[inspectedTeam.id] ?: rolesPool
        val teamMode = teamPost?.preferredMode?.ifBlank { null } ?: customTeamModes[inspectedTeam.id] ?: "BR Squad"
        val teamType = customTeamTypes[inspectedTeam.id] ?: "Competitive Tournament Squad"
        val teamDesc = teamPost?.description?.ifBlank { null }
            ?: customTeamDescriptions[inspectedTeam.id]
            ?: "Competitive esports squad recruiting dedicated players for daily scrims and official Revora tournaments."

        // Real pending join requests for this squad from Supabase/Repository
        val pendingTeamReqs = teamJoinRequests.filter {
            it.teamId == inspectedTeam.id && it.status.equals("PENDING", ignoreCase = true)
        }
        // CRITICAL SECURITY CHECK (Part 11.3 & 11.4): Only the verified Squad Leader (or Admin) can accept/decline join requests or edit squad image
        val isStrictTeamLeader = currentUser != null && (
            inspectedTeam.leaderUserId == currentUser.id ||
                currentUser.role == "ADMIN" ||
                currentUser.role == "SUPER_ADMIN"
            )
        val myPendingRequest = pendingTeamReqs.firstOrNull { req ->
            currentUser != null && (
                req.playerId.equals(currentUser.id, ignoreCase = true) ||
                    (req.applicantIgn.isNotBlank() && req.applicantIgn.equals(currentUser.freeFireIgn, ignoreCase = true))
                )
        }

        Dialog(
            onDismissRequest = { selectedTeamForInspection = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                    .testTag("dialog_home_squad_details"),
                color = appColors.surface
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                                rawLogoUrl = SupabaseConfig.getTeamLogo(inspectedTeam.id, inspectedTeam.name),
                                teamId = inspectedTeam.id,
                                teamName = inspectedTeam.name,
                                teamTag = inspectedTeam.tag,
                                sizeDp = 56.dp
                            )
                            Column {
                                Text(
                                    text = "${inspectedTeam.name} [${inspectedTeam.tag}]",
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "$teamMode • $teamType",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Squad ID: ${inspectedTeam.id}",
                                    color = appColors.textSecondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.testTag("home_squad_details_id")
                                )
                            }
                        }
                        IconButton(onClick = { selectedTeamForInspection = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                        }
                    }

                    if (isStrictTeamLeader) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    inspectLogoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isUploadingImage,
                                border = BorderStroke(1.dp, appColors.primaryAction),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_home_squad_upload_logo")
                            ) {
                                Text(
                                    text = if (isUploadingImage) "UPLOADING..." else "CHANGE SQUAD IMAGE",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                            if (!SupabaseConfig.getTeamLogo(inspectedTeam.id, inspectedTeam.name).isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        onRemoveSquadLogo(inspectedTeam.id) { _, _ -> }
                                    },
                                    enabled = !isUploadingImage,
                                    border = BorderStroke(1.dp, appColors.border),
                                    modifier = Modifier.testTag("btn_home_squad_remove_logo")
                                ) {
                                    Text(
                                        text = "REMOVE",
                                        color = appColors.textSecondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = appColors.divider)

                    // Leader & Slot Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onOpenPlayerProfile(
                                        inspectedTeam.leaderUserId.ifBlank { inspectedTeam.leaderIgn },
                                        inspectedTeam.leaderIgn
                                    )
                                }
                                .padding(4.dp)
                                .testTag("home_squad_leader_row")
                        ) {
                            RevoraAvatarImage(
                                rawAvatarUrl = SupabaseConfig.getUserAvatar(inspectedTeam.leaderUserId, inspectedTeam.leaderIgn),
                                userId = inspectedTeam.leaderUserId,
                                ignOrName = inspectedTeam.leaderIgn.ifBlank { "Leader" },
                                sizeDp = 32.dp
                            )
                            Column {
                                Text("Squad Leader • Tap for profile", color = appColors.textTertiary, fontSize = 10.sp)
                                com.example.ui.components.RevoraRankedUsernameText(
                                    username = inspectedTeam.leaderIgn.ifBlank { "Verified Captain" },
                                    userId = inspectedTeam.leaderUserId,
                                    fontSize = 12.sp,
                                    showMiniBadge = true
                                )
                            }
                        }
                        Surface(
                            color = if (openSlots > 0) StatusSuccess.copy(alpha = 0.14f) else appColors.border.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (openSlots > 0) "RECRUITING ($openSlots SLOTS OPEN)" else "ROSTER FULL",
                                color = if (openSlots > 0) StatusSuccess else appColors.textSecondary,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Required Positions
                    Text("Open / Required Roles", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        teamRoles.forEach { role ->
                            Surface(
                                color = appColors.primaryAction.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = role,
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Active Roster Members (Part 11.5: Profile picture, username, Revora rank badge, squad role, clickable profile)
                    Text(
                        text = "Current Squad Roster ($effectiveRosterCount/$maxRosterSize)",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 12.sp
                    )
                    roster.forEach { member ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = appColors.background),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenPlayerProfile(
                                        member.userId.ifBlank { member.ign },
                                        member.ign
                                    )
                                }
                                .testTag("home_squad_member_${member.ign}")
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = SupabaseConfig.getUserAvatar(member.userId, member.ign),
                                        userId = member.userId,
                                        ignOrName = member.ign,
                                        sizeDp = 34.dp
                                    )
                                    Column {
                                        com.example.ui.components.RevoraRankedUsernameText(
                                            username = member.ign,
                                            userId = member.userId,
                                            fontSize = 12.sp,
                                            showMiniBadge = true
                                        )
                                        Text("UID: ${member.uid.ifBlank { "Verified" }} • Tap for profile", color = appColors.textSecondary, fontSize = 10.sp)
                                    }
                                }
                                Surface(
                                    color = appColors.primaryAction.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = member.role.uppercase(),
                                        color = appColors.primaryAction,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Team Description
                    Text(
                        text = teamDesc,
                        color = appColors.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )

                    // Applicant's own request status & Withdraw action
                    val myLatestTeamRequest = remember(teamJoinRequests, inspectedTeam.id, currentUser?.id, currentUser?.freeFireIgn) {
                        teamJoinRequests.firstOrNull { req ->
                            req.teamId == inspectedTeam.id &&
                                currentUser != null &&
                                (req.playerId.equals(currentUser.id, ignoreCase = true) ||
                                    (req.applicantIgn.isNotBlank() && req.applicantIgn.equals(currentUser.freeFireIgn, ignoreCase = true)))
                        }
                    }
                    // Strict Squad Leader-only review (Hotfix requirement 7)
                    val canReviewInspectedTeamRequests = isStrictTeamLeader

                    if (!canReviewInspectedTeamRequests && myPendingRequest != null) {
                        Surface(
                            color = appColors.primaryAction.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Application Status: PENDING (${myPendingRequest.effectiveRequestedRole})",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onCancelTeamJoinRequest(myPendingRequest.id) { ok, _ ->
                                            if (ok) requestedTeamIds.remove(inspectedTeam.id)
                                        }
                                    },
                                    border = BorderStroke(1.dp, StatusError),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.testTag("btn_withdraw_join_request_modal")
                                ) {
                                    Text("WITHDRAW", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                }
                            }
                        }
                    } else if (!canReviewInspectedTeamRequests && myLatestTeamRequest != null) {
                        val badgeColor = when {
                            myLatestTeamRequest.status.equals("ACCEPTED", ignoreCase = true) -> StatusSuccess
                            myLatestTeamRequest.status.equals("CANCELLED", ignoreCase = true) -> appColors.textSecondary
                            else -> StatusError
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Application Status: ${myLatestTeamRequest.normalizedStatusLabel.uppercase()}",
                                color = badgeColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Strict Squad Leader Join Requests Review
                    val leaderReviewableRequests = pendingTeamReqs.filter { req ->
                        canReviewInspectedTeamRequests && !req.playerId.equals(currentUser?.id.orEmpty(), ignoreCase = true)
                    }
                    if (canReviewInspectedTeamRequests && leaderReviewableRequests.isNotEmpty()) {
                        HorizontalDivider(color = appColors.divider)
                        Text(
                            text = "Pending Join Requests (${leaderReviewableRequests.size})",
                            fontWeight = FontWeight.Black,
                            color = appColors.primaryAction,
                            fontSize = 12.sp
                        )
                        leaderReviewableRequests.forEach { req ->
                            val applicantIgn = req.applicantIgn.ifBlank { "Player" }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = appColors.background),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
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
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RevoraAvatarImage(
                                            rawAvatarUrl = SupabaseConfig.getUserAvatar(req.playerId, applicantIgn),
                                            userId = req.playerId,
                                            ignOrName = applicantIgn,
                                            sizeDp = 30.dp
                                        )
                                        Column {
                                            com.example.ui.components.RevoraRankedUsernameText(
                                                username = applicantIgn,
                                                userId = req.playerId,
                                                fontSize = 12.sp,
                                                showMiniBadge = true
                                            )
                                            Text(
                                                text = "Role: ${req.effectiveRequestedRole}",
                                                color = appColors.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                if (openSlots <= 0) {
                                                    Toast.makeText(context, "Squad is already at maximum capacity", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    onRespondTeamJoinRequest(req.id, true) { _, _ -> }
                                                }
                                            },
                                            enabled = openSlots > 0,
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text("Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onRespondTeamJoinRequest(req.id, false) { _, _ -> }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text("Reject", color = appColors.textSecondary, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isClosedInspected = (squadRecruitmentStatusMap[inspectedTeam.id] ?: "OPEN").equals("CLOSED", ignoreCase = true) ||
                            (teamPost != null && (teamPost.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true) || !teamPost.isOpen))
                        val alreadyRequested = requestedTeamIds.contains(inspectedTeam.id) || myPendingRequest != null
                        val alreadyMember = isStrictTeamLeader || roster.any {
                            (currentUser?.id?.isNotBlank() == true && it.userId == currentUser.id) ||
                                (currentUser?.freeFireIgn?.isNotBlank() == true && it.ign.equals(currentUser.freeFireIgn, ignoreCase = true))
                        }
                        if (alreadyMember) {
                            OutlinedButton(
                                onClick = {
                                    selectedTeamForInspection = null
                                    onOpenSquadChat(inspectedTeam.id)
                                },
                                border = BorderStroke(1.dp, appColors.primaryAction),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("SQUAD CHAT", fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 11.sp)
                            }
                        }
                        if (myPendingRequest != null && !alreadyMember) {
                            OutlinedButton(
                                onClick = {
                                    onCancelTeamJoinRequest(myPendingRequest.id) { ok, _ ->
                                        if (ok) requestedTeamIds.remove(inspectedTeam.id)
                                    }
                                },
                                border = BorderStroke(1.dp, StatusError),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("WITHDRAW REQUEST", fontWeight = FontWeight.Bold, color = StatusError, fontSize = 11.sp)
                            }
                        } else {
                            Button(
                                onClick = {
                                    when {
                                        alreadyMember -> {
                                            Toast.makeText(context, "You are already a member of ${inspectedTeam.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        isClosedInspected -> {
                                            Toast.makeText(context, RevoraErrorHandler.MSG_SQUAD_CLOSED, Toast.LENGTH_SHORT).show()
                                        }
                                        openSlots <= 0 -> {
                                            Toast.makeText(context, "${inspectedTeam.name} is currently full", Toast.LENGTH_SHORT).show()
                                        }
                                        alreadyRequested -> {
                                            Toast.makeText(context, "Join request already pending leader review", Toast.LENGTH_SHORT).show()
                                        }
                                        else -> {
                                            val applicantIgn = currentUser?.freeFireIgn?.ifBlank { currentUser.fullName } ?: "Verified Player"
                                            onRequestTeamJoin(
                                                inspectedTeam.id,
                                                myPrimaryRole,
                                                "$applicantIgn requested to join ${inspectedTeam.name}"
                                            ) { ok, _ ->
                                                if (ok && !requestedTeamIds.contains(inspectedTeam.id)) {
                                                    requestedTeamIds.add(inspectedTeam.id)
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !alreadyMember && !isClosedInspected && openSlots > 0 && !alreadyRequested,
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = when {
                                        alreadyMember -> "TEAM MEMBER"
                                        isClosedInspected -> "CLOSED"
                                        openSlots <= 0 -> "ROSTER FULL"
                                        alreadyRequested -> "REQUEST SENT"
                                        else -> "REQUEST TO JOIN"
                                    },
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dedicated Player Profile Modal
    selectedPlayerForInspection?.let { player ->
        Dialog(
            onDismissRequest = { selectedPlayerForInspection = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
                color = appColors.surface
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RevoraAvatarImage(
                                rawAvatarUrl = player.avatarUrl,
                                userId = player.userId,
                                ignOrName = player.ign,
                                sizeDp = 60.dp,
                                borderColor = appColors.primaryAction
                            )
                            Column {
                                Text(player.ign, fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 16.sp)
                                Text("Game UID: ${player.uid}", color = appColors.textSecondary, fontSize = 11.sp)
                                Text("${player.primaryRole} • ${player.preferredMode}", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        IconButton(onClick = { selectedPlayerForInspection = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                        }
                    }

                    HorizontalDivider(color = appColors.divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.background),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${player.matchesPlayed}", fontWeight = FontWeight.Black, color = appColors.primaryAction, fontSize = 15.sp)
                                Text("Matches", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.background),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${player.totalKills}", fontWeight = FontWeight.Black, color = appColors.primaryAction, fontSize = 15.sp)
                                Text("Verified Kills", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = appColors.background),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(player.currentSquadName, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Current Team", color = appColors.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        player.skillTags.forEach { tag ->
                            Surface(
                                color = appColors.primaryAction.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = tag,
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val modalInviterSquad = activeManagedSquad ?: teams.firstOrNull {
                        currentUser != null && it.leaderUserId.equals(currentUser.id, ignoreCase = true)
                    }
                    val modalIsAlreadyInvited = modalInviterSquad != null && (
                        invitedPlayerIds.contains(player.userId) ||
                            teamInvitations.any {
                                it.teamId == modalInviterSquad.id &&
                                    it.playerId.equals(player.userId, ignoreCase = true) &&
                                    it.isPending
                            }
                        )
                    Button(
                        onClick = {
                            if (modalInviterSquad == null || currentUser == null) {
                                Toast.makeText(context, "Create or lead a squad first to invite players.", Toast.LENGTH_SHORT).show()
                            } else if (player.userId.equals(currentUser.id, ignoreCase = true)) {
                                Toast.makeText(context, "You cannot invite yourself.", Toast.LENGTH_SHORT).show()
                            } else {
                                onSendTeamInvitation(
                                    modalInviterSquad.id,
                                    player.userId,
                                    "Join ${modalInviterSquad.name} [${modalInviterSquad.tag}] as ${player.primaryRole}"
                                ) { ok, _ ->
                                    if (ok) {
                                        if (!invitedPlayerIds.contains(player.userId)) {
                                            invitedPlayerIds.add(player.userId)
                                        }
                                        selectedPlayerForInspection = null
                                    }
                                }
                            }
                        },
                        enabled = !modalIsAlreadyInvited,
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (modalIsAlreadyInvited) "INVITATION SENT" else "INVITE TO SQUAD",
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    var showModeDropdown by remember { mutableStateOf(false) }
    var showRolesDropdown by remember { mutableStateOf(false) }
    var showRankDropdown by remember { mutableStateOf(false) }
    var showRequirementsDropdown by remember { mutableStateOf(false) }
    var showSortDropdown by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
    ) {
        // Atmospheric Esports Header Banner (Figma Col 5)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0C1524),
                            Color(0xFF101B2E),
                            appColors.surface
                        )
                    )
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Find Your Squad",
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                fontSize = 20.sp
                            )
                            Text(
                                text = "Discover competitive teams, join a squad, and compete together.",
                                color = Color(0xFFA7B3C5),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { showCreateSquadForm = !showCreateSquadForm },
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Create Squad", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                // Underline Tab Strip (Find a Team | Recruit Players | Invitations)
                val myPendingInvitesCount = remember(teamInvitations, currentUser?.id) {
                    teamInvitations.count {
                        currentUser != null && it.playerId.equals(currentUser.id, ignoreCase = true) && it.isPending
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val squadTabs = listOf(
                        Triple("FIND_TEAM", "Find a Team", Icons.Default.Groups to "tab_find_team"),
                        Triple("RECRUIT_PLAYERS", "Recruit Players", Icons.Default.PersonSearch to "tab_recruit_players"),
                        Triple(
                            "INVITATIONS",
                            if (myPendingInvitesCount > 0) "Invitations ($myPendingInvitesCount)" else "Invitations",
                            Icons.Default.MailOutline to "tab_squad_invitations"
                        )
                    )
                    squadTabs.forEach { (key, label, iconAndTag) ->
                        val (icon, tag) = iconAndTag
                        val selected = selectedTab == key
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .clickable { selectedTab = key }
                                .padding(top = 8.dp)
                                .testTag(tag),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) appColors.primaryAction else Color(0xFF93A0B4),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = label,
                                    color = if (selected) Color.White else Color(0xFF93A0B4),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(2.5.dp)
                                    .background(if (selected) appColors.primaryAction else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = appColors.divider)
            }
        }

        // Scrollable Search, Filter Pills & Squad / Player Feed
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item(key = "squad_finder_search_and_dropdown_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = if (selectedTab == "FIND_TEAM") "Search teams, leaders, or tags..." else "Search players by IGN, UID, or role...",
                                color = appColors.textTertiary,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = appColors.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = appColors.surface,
                            unfocusedContainerColor = appColors.surface,
                            focusedBorderColor = appColors.primaryAction,
                            unfocusedBorderColor = appColors.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedTab != "INVITATIONS") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Mode Dropdown Pill
                            Box {
                                val modeActive = selectedModeFilter != "All Modes"
                                Surface(
                                    onClick = { showModeDropdown = true },
                                    color = if (modeActive) appColors.primaryAction.copy(alpha = 0.14f) else appColors.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (modeActive) appColors.primaryAction else appColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Default.SportsEsports, contentDescription = null, tint = if (modeActive) appColors.primaryAction else appColors.textSecondary, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = if (modeActive) selectedModeFilter else "Mode",
                                            color = if (modeActive) appColors.primaryAction else appColors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                DropdownMenu(expanded = showModeDropdown, onDismissRequest = { showModeDropdown = false }) {
                                    SQUAD_GAME_MODES.forEach { gMode ->
                                        DropdownMenuItem(
                                            text = { Text(gMode, fontWeight = if (selectedModeFilter == gMode) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                selectedModeFilter = gMode
                                                showModeDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Roles Dropdown Pill
                            Box {
                                val roleActive = selectedRoleFilter != "All Roles"
                                Surface(
                                    onClick = { showRolesDropdown = true },
                                    color = if (roleActive) appColors.primaryAction.copy(alpha = 0.14f) else appColors.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (roleActive) appColors.primaryAction else appColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Default.People, contentDescription = null, tint = if (roleActive) appColors.primaryAction else appColors.textSecondary, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = if (roleActive) selectedRoleFilter else "Roles",
                                            color = if (roleActive) appColors.primaryAction else appColors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                DropdownMenu(expanded = showRolesDropdown, onDismissRequest = { showRolesDropdown = false }) {
                                    APPROVED_SQUAD_ROLES.forEach { role ->
                                        DropdownMenuItem(
                                            text = { Text(role, fontWeight = if (selectedRoleFilter == role) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                selectedRoleFilter = role
                                                showRolesDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Rank Dropdown Pill
                            Box {
                                val rankActive = selectedRankFilter != "All Ranks"
                                Surface(
                                    onClick = { showRankDropdown = true },
                                    color = if (rankActive) appColors.primaryAction.copy(alpha = 0.14f) else appColors.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (rankActive) appColors.primaryAction else appColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = if (rankActive) BooyahGold else appColors.textSecondary, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = if (rankActive) selectedRankFilter else "Rank",
                                            color = if (rankActive) appColors.primaryAction else appColors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                DropdownMenu(expanded = showRankDropdown, onDismissRequest = { showRankDropdown = false }) {
                                    (listOf("All Ranks") + ranksPool).forEach { rk ->
                                        DropdownMenuItem(
                                            text = { Text(rk, fontWeight = if (selectedRankFilter == rk) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                selectedRankFilter = rk
                                                showRankDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Requirements / Status Dropdown Pill
                            if (selectedTab == "FIND_TEAM") {
                                Box {
                                    val statusActive = selectedRecruitmentStatusFilter != "All Status"
                                    Surface(
                                        onClick = { showRequirementsDropdown = true },
                                        color = if (statusActive) StatusSuccess.copy(alpha = 0.14f) else appColors.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (statusActive) StatusSuccess else appColors.border)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Default.FilterList, contentDescription = null, tint = if (statusActive) StatusSuccess else appColors.textSecondary, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = if (statusActive) selectedRecruitmentStatusFilter else "Requirements",
                                                color = if (statusActive) StatusSuccess else appColors.textPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    DropdownMenu(expanded = showRequirementsDropdown, onDismissRequest = { showRequirementsDropdown = false }) {
                                        listOf("All Status", "Open Slots", "Roster Full").forEach { statusOption ->
                                            DropdownMenuItem(
                                                text = { Text(statusOption, fontWeight = if (selectedRecruitmentStatusFilter == statusOption) FontWeight.Bold else FontWeight.Normal) },
                                                onClick = {
                                                    selectedRecruitmentStatusFilter = statusOption
                                                    showRequirementsDropdown = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == "FIND_TEAM") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Discover Teams",
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Browse and find a squad that fits your playstyle.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Box {
                                Surface(
                                    onClick = { showSortDropdown = true },
                                    color = appColors.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, appColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(sortMode, color = appColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                DropdownMenu(expanded = showSortDropdown, onDismissRequest = { showSortDropdown = false }) {
                                    listOf("Recommended", "Open Slots", "A - Z").forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option, fontWeight = if (sortMode == option) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                sortMode = option
                                                showSortDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (showCreateSquadForm) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(1.5.dp, appColors.primaryAction),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("CREATE & LIST YOUR COMPETITIVE SQUAD", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)

                            // Team Logo Upload Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RevoraTeamLogoImage(
                                    rawLogoUrl = newSquadLogoUrl,
                                    teamName = newSquadName.ifBlank { "Squad" },
                                    teamTag = newSquadTag.ifBlank { "SQ" },
                                    sizeDp = 52.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Squad Emblem / Team Logo", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                    Text("Upload from gallery or enter image URL below", color = appColors.textSecondary, fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        teamLogoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isUploadingImage,
                                    border = BorderStroke(1.dp, appColors.primaryAction),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isUploadingImage) "UPLOADING..." else "UPLOAD LOGO", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                }
                            }

                            OutlinedTextField(
                                value = newSquadLogoUrl,
                                onValueChange = { newSquadLogoUrl = it },
                                label = { Text("Team Logo URL (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newSquadName,
                                    onValueChange = { newSquadName = it },
                                    label = { Text("Squad Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = newSquadTag,
                                    onValueChange = { newSquadTag = it },
                                    label = { Text("Clan Tag (e.g. RVX)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text("Primary Game Mode", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("BR Squad", "CS 4v4", "BR Duo", "CS 2v2").forEach { m ->
                                    FilterChip(
                                        selected = newSquadMode == m,
                                        onClick = { newSquadMode = m },
                                        label = { Text(m, fontSize = 10.sp) }
                                    )
                                }
                            }

                            Text("Required Roles Open for Recruitment", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rolesPool.forEach { r ->
                                    val isChosen = newSquadRecruitingRoles.contains(r)
                                    FilterChip(
                                        selected = isChosen,
                                        onClick = {
                                            if (isChosen && newSquadRecruitingRoles.size > 1) {
                                                newSquadRecruitingRoles.remove(r)
                                            } else if (!isChosen) {
                                                newSquadRecruitingRoles.add(r)
                                            }
                                        },
                                        label = { Text(r, fontSize = 10.sp) }
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (newSquadName.isNotBlank()) {
                                        val cleanName = newSquadName.trim()
                                        val cleanTag = newSquadTag.trim().ifBlank { "SQD" }
                                        val cleanLogo = newSquadLogoUrl.trim()
                                        if (cleanLogo.isNotBlank()) {
                                            SupabaseConfig.registerTeamLogo(null, cleanName, cleanLogo)
                                        }
                                        onCreateSquad(cleanName, cleanTag, cleanLogo)
                                        newSquadName = ""
                                        newSquadTag = ""
                                        newSquadLogoUrl = ""
                                        showCreateSquadForm = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("PUBLISH SQUAD & OPEN RECRUITMENT", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = if (selectedTab == "FIND_TEAM") "Search squads, tags, leaders, or roles..." else "Search players by IGN, UID, or role...",
                            color = appColors.placeholder,
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.primaryAction) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedTab == "FIND_TEAM") {
                val uid = currentUser?.id.orEmpty()
                // Strict Squad Leader only: only the actual leader can see and act on join requests for their squad
                val ledTeamIds = if (uid.isBlank()) {
                    emptySet()
                } else {
                    teams.filter { it.leaderUserId.equals(uid, ignoreCase = true) }.map { it.id }.toSet()
                }
                val myIncomingJoinRequests = teamJoinRequests.filter { req ->
                    req.teamId in ledTeamIds && req.status.equals("PENDING", ignoreCase = true)
                }
                if (myIncomingJoinRequests.isNotEmpty()) {
                    item(key = "leader_pending_join_requests_banner") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.5.dp, appColors.primaryAction),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "PENDING SQUAD JOIN REQUESTS (${myIncomingJoinRequests.size})",
                                        fontWeight = FontWeight.Black,
                                        color = appColors.primaryAction,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "LEADER REVIEW",
                                        fontWeight = FontWeight.Bold,
                                        color = StatusSuccess,
                                        fontSize = 10.sp
                                    )
                                }
                                myIncomingJoinRequests.forEach { req ->
                                    val targetTeam = teams.firstOrNull { it.id == req.teamId }
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = appColors.background),
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = req.applicantIgn.ifBlank { "Player" },
                                                    fontWeight = FontWeight.Bold,
                                                    color = appColors.textPrimary,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = "Squad: ${targetTeam?.name ?: req.teamName.ifBlank { "Your Squad" }} • Role: ${req.resolvedRole}",
                                                    color = appColors.textSecondary,
                                                    fontSize = 10.sp
                                                )
                                                if (req.message.isNotBlank()) {
                                                    Text(
                                                        text = req.message,
                                                        color = appColors.textSecondary,
                                                        fontSize = 10.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Button(
                                                    onClick = { onRespondTeamJoinRequest(req.id, true) { _, _ -> } },
                                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text("Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = { onRespondTeamJoinRequest(req.id, false) { _, _ -> } },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text("Reject", color = appColors.textSecondary, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (filteredTeams.isEmpty()) {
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
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No Active Squads Match Your Filter", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Tap Create Squad above to register your team or connect in Global Recruitment Chat.", color = appColors.textSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onOpenGlobalRecruitChat,
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                                ) {
                                    Text("OPEN COMMUNITY RECRUITMENT CHAT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredTeams.size, key = { idx -> filteredTeams[idx].id }) { idx ->
                        val team = filteredTeams[idx]
                        val roster = teamMembers.filter { it.teamId == team.id }
                        val currentCount = roster.size.coerceAtLeast(1)
                        val maxCount = 4
                        val openSlots = (maxCount - currentCount).coerceAtLeast(0)
                        val post = squadRecruitmentPosts.firstOrNull { it.teamId == team.id }
                        val isPausedListing = post?.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true)
                        val isFeaturedSpotlight = idx == 0 && openSlots > 0 && !isPausedListing
                        val isBookmarked = bookmarkedTeamIds.contains(team.id)
                        val teamMode = post?.gameMode?.ifBlank { null } ?: customTeamModes[team.id] ?: "BR Squad"
                        val teamPreferredRank = post?.preferredRank?.ifBlank { null } ?: "Any"
                        val teamType = customTeamTypes[team.id] ?: "Tournament Squad"
                        val requiredRoles = post?.neededRolesList?.takeIf { it.isNotEmpty() }
                            ?: customTeamRoles[team.id]
                            ?: if (selectedRoleFilter == "All Roles") {
                                listOf("Assault", "Sniper", "Support")
                            } else {
                                listOf(selectedRoleFilter, "Support")
                            }
                        val alreadyMemberOfCardTeam = currentUser != null && (
                            team.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
                                roster.any {
                                    it.userId.equals(currentUser.id, ignoreCase = true) ||
                                        (currentUser.freeFireIgn.isNotBlank() && it.ign.equals(currentUser.freeFireIgn, ignoreCase = true))
                                }
                            )
                        val myCardPendingReq = teamJoinRequests.firstOrNull { req ->
                            req.teamId == team.id &&
                                req.status.equals("PENDING", ignoreCase = true) &&
                                currentUser != null &&
                                (req.playerId.equals(currentUser.id, ignoreCase = true) ||
                                    (req.applicantIgn.isNotBlank() && req.applicantIgn.equals(currentUser.freeFireIgn, ignoreCase = true)))
                        }
                        val myCardLatestReq = teamJoinRequests.firstOrNull { req ->
                            req.teamId == team.id &&
                                currentUser != null &&
                                (req.playerId.equals(currentUser.id, ignoreCase = true) ||
                                    (req.applicantIgn.isNotBlank() && req.applicantIgn.equals(currentUser.freeFireIgn, ignoreCase = true)))
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTeamForInspection = team },
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(
                                width = if (isFeaturedSpotlight) 1.2.dp else 0.85.dp,
                                color = if (isFeaturedSpotlight) appColors.primaryAction.copy(alpha = 0.65f) else appColors.border
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (isFeaturedSpotlight) {
                                    Surface(
                                        color = BooyahGold.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(0.5.dp, BooyahGold.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = BooyahGold, modifier = Modifier.size(11.dp))
                                            Text(
                                                text = "Featured Team",
                                                color = BooyahGold,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(team.id, team.name),
                                            teamId = team.id,
                                            teamName = team.name,
                                            teamTag = team.tag,
                                            sizeDp = 50.dp
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "${team.name} [${team.tag}]",
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Led by ${team.leaderIgn.ifBlank { "Verified Captain" }}",
                                                    color = appColors.textSecondary,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.Verified,
                                                    contentDescription = "Verified Leader",
                                                    tint = appColors.primaryAction,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            Text(
                                                text = "$teamType • $currentCount/$maxCount • Rank: $teamPreferredRank",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Status Pill ("• Open" / "Full" / "Paused")
                                    val statusLabel = when {
                                        isPausedListing -> "Paused"
                                        openSlots > 0 -> "• Open"
                                        else -> "Full"
                                    }
                                    val statusColor = when {
                                        isPausedListing -> BooyahGold
                                        openSlots > 0 -> StatusSuccess
                                        else -> appColors.textSecondary
                                    }
                                    Surface(
                                        color = statusColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.5.dp, statusColor.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Member Avatar Strip + Open Slots summary
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy((-6).dp)
                                    ) {
                                        val displayRoster = roster.take(4)
                                        if (displayRoster.isEmpty()) {
                                            RevoraAvatarImage(
                                                rawAvatarUrl = SupabaseConfig.getUserAvatar(team.leaderUserId, team.leaderIgn),
                                                userId = team.leaderUserId,
                                                ignOrName = team.leaderIgn.ifBlank { "L" },
                                                sizeDp = 26.dp,
                                                borderColor = appColors.surface
                                            )
                                        } else {
                                            displayRoster.forEach { member ->
                                                RevoraAvatarImage(
                                                    rawAvatarUrl = SupabaseConfig.getUserAvatar(member.userId, member.ign),
                                                    userId = member.userId,
                                                    ignOrName = member.ign.ifBlank { "P" },
                                                    sizeDp = 26.dp,
                                                    borderColor = appColors.surface
                                                )
                                            }
                                        }
                                        if (openSlots > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(appColors.cardElevated)
                                                    .border(1.dp, appColors.border, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = "Open Slot",
                                                    tint = appColors.textSecondary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = when {
                                            openSlots > 0 -> "Needs $openSlots Player${if (openSlots > 1) "s" else ""} • $teamMode"
                                            else -> "Roster Complete • $teamMode"
                                        },
                                        color = appColors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                // Needs Roles Row + Optional Application Status
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Needs:",
                                        color = appColors.textTertiary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    requiredRoles.forEach { r ->
                                        Surface(
                                            color = appColors.cardElevated,
                                            border = BorderStroke(0.5.dp, appColors.border),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = r,
                                                color = appColors.textPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.5.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (myCardLatestReq != null && !alreadyMemberOfCardTeam) {
                                        val reqColor = when (myCardLatestReq.normalizedStatusLabel) {
                                            "Accepted" -> StatusSuccess
                                            "Rejected" -> StatusError
                                            "Cancelled" -> appColors.textSecondary
                                            else -> BooyahGold
                                        }
                                        Surface(
                                            color = reqColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = myCardLatestReq.normalizedStatusLabel,
                                                color = reqColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = appColors.divider)

                                // Action Row: Bookmark + View Team + Request to Join / Withdraw
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = {
                                            if (isBookmarked) bookmarkedTeamIds.remove(team.id)
                                            else bookmarkedTeamIds.add(team.id)
                                        },
                                        color = appColors.background,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (isBookmarked) appColors.primaryAction else appColors.border),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "Save Squad",
                                                tint = if (isBookmarked) appColors.primaryAction else appColors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { selectedTeamForInspection = team },
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(0.8f)
                                    ) {
                                        Text("View Team", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.5.sp)
                                    }
                                    if (myCardPendingReq != null && !alreadyMemberOfCardTeam) {
                                        OutlinedButton(
                                            onClick = {
                                                onCancelTeamJoinRequest(myCardPendingReq.id) { ok, _ ->
                                                    if (ok) requestedTeamIds.remove(team.id)
                                                }
                                            },
                                            border = BorderStroke(1.dp, StatusError),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1.2f)
                                        ) {
                                            Text("Withdraw", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                        }
                                    } else {
                                        val hasRequestedCard = requestedTeamIds.contains(team.id) || myCardPendingReq != null
                                        val canApplyToSquad = !alreadyMemberOfCardTeam && openSlots > 0 && !isPausedListing && !hasRequestedCard
                                        Button(
                                            onClick = {
                                                if (canApplyToSquad) {
                                                    val applicantIgn = currentUser?.freeFireIgn ?: "Verified Player"
                                                    onRequestTeamJoin(
                                                        team.id,
                                                        myPrimaryRole,
                                                        "$applicantIgn requested to join ${team.name} [${team.tag}]"
                                                    ) { ok, _ ->
                                                        if (ok && !requestedTeamIds.contains(team.id)) {
                                                            requestedTeamIds.add(team.id)
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = canApplyToSquad,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = appColors.primaryAction,
                                                disabledContainerColor = appColors.cardElevated
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1.2f)
                                        ) {
                                            if (canApplyToSquad) {
                                                Icon(
                                                    imageVector = Icons.Default.MailOutline,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                            }
                                            Text(
                                                text = when {
                                                    alreadyMemberOfCardTeam -> "Your Squad"
                                                    isPausedListing -> "Paused"
                                                    openSlots <= 0 -> "Full"
                                                    hasRequestedCard -> "Requested"
                                                    else -> "Request to Join"
                                                },
                                                color = if (canApplyToSquad) Color.White else appColors.textSecondary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedTab == "RECRUIT_PLAYERS") {
                // =========================================================================
                // B. RECRUIT PLAYERS TAB (Squad Recruitment Manager + Player Availability Editor + Player Cards)
                // =========================================================================
                if (activeManagedSquad != null) {
                    item(key = "squad_leader_recruitment_manager") {
                        val managedPost = squadRecruitmentPosts.firstOrNull { it.teamId == activeManagedSquad.id }
                        val managedRosterSize = teamMembers.count { it.teamId == activeManagedSquad.id }.coerceAtLeast(1)
                        val managedOpenSlots = (4 - managedRosterSize).coerceAtLeast(0)
                        var draftPreferredRank by remember(activeManagedSquad.id, managedPost?.preferredRank) {
                            mutableStateOf(managedPost?.preferredRank?.ifBlank { "Any" } ?: "Any")
                        }
                        var draftMode by remember(activeManagedSquad.id, managedPost?.gameMode) {
                            mutableStateOf(managedPost?.gameMode?.ifBlank { "BR Squad" } ?: "BR Squad")
                        }
                        var draftDesc by remember(activeManagedSquad.id, managedPost?.description) {
                            mutableStateOf(
                                managedPost?.description?.ifBlank { null }
                                    ?: "Recruiting competitive players with active comms for tournaments and scrims."
                            )
                        }
                        val draftRoles = remember(activeManagedSquad.id, managedPost?.requiredRoles) {
                            mutableStateListOf<String>().apply {
                                val initial = managedPost?.resolvedRequiredRoles?.takeIf { it.isNotEmpty() } ?: listOf("Assault", "Support")
                                addAll(initial)
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_squad_recruitment_manager"),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.2.dp, BooyahGold.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "SQUAD RECRUITMENT LISTING",
                                            fontWeight = FontWeight.Black,
                                            color = BooyahGold,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "${activeManagedSquad.name} [${activeManagedSquad.tag}] • ${if (managedPost == null) "Not Published" else managedPost.resolvedRecruitmentStatus}",
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        val isCurrentlyUnpublished = managedPost != null && (
                                            managedPost.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true) || !managedPost.isOpen
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                onPublishSquadRecruitment(
                                                    activeManagedSquad.id,
                                                    draftRoles.toList(),
                                                    draftPreferredRank,
                                                    draftMode,
                                                    managedOpenSlots.coerceAtLeast(1),
                                                    draftDesc,
                                                    if (managedPost == null || isCurrentlyUnpublished) "OPEN" else "CLOSED"
                                                )
                                            },
                                            border = BorderStroke(1.dp, if (isCurrentlyUnpublished || managedPost == null) StatusSuccess else StatusWarning),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (managedPost == null || isCurrentlyUnpublished) "PUBLISH" else "UNPUBLISH",
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrentlyUnpublished || managedPost == null) StatusSuccess else StatusWarning,
                                                fontSize = 10.sp
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showEditSquadRecruitment = !showEditSquadRecruitment },
                                            border = BorderStroke(1.dp, BooyahGold),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (showEditSquadRecruitment) "CLOSE" else "EDIT",
                                                fontWeight = FontWeight.Bold,
                                                color = BooyahGold,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }

                                if (myLedTeams.size > 1) {
                                    Text("Select Squad to Manage:", fontSize = 10.sp, color = appColors.textSecondary, fontWeight = FontWeight.SemiBold)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        myLedTeams.forEach { ledSquad ->
                                            FilterChip(
                                                selected = ledSquad.id == activeManagedSquad.id,
                                                onClick = { selectedManagedSquadId = ledSquad.id },
                                                label = { Text("${ledSquad.name} [${ledSquad.tag}]", fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }

                                if (showEditSquadRecruitment) {
                                    HorizontalDivider(color = appColors.divider)
                                    Text("Required Roles", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        rolesPool.forEach { role ->
                                            val isSelected = draftRoles.contains(role)
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    if (isSelected && draftRoles.size > 1) draftRoles.remove(role)
                                                    else if (!isSelected) draftRoles.add(role)
                                                },
                                                label = { Text(role, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Preferred Player Rank", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ranksPool.forEach { rk ->
                                            FilterChip(
                                                selected = draftPreferredRank == rk,
                                                onClick = { draftPreferredRank = rk },
                                                label = { Text(rk, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Game Mode", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        modesPool.forEach { m ->
                                            FilterChip(
                                                selected = draftMode == m,
                                                onClick = { draftMode = m },
                                                label = { Text(m, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = draftDesc,
                                        onValueChange = { draftDesc = it },
                                        label = { Text("Squad Requirements & Description") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onPublishSquadRecruitment(
                                                    activeManagedSquad.id,
                                                    draftRoles.toList(),
                                                    draftPreferredRank,
                                                    draftMode,
                                                    managedOpenSlots.coerceAtLeast(1),
                                                    draftDesc,
                                                    "OPEN"
                                                )
                                                showEditSquadRecruitment = false
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "PUBLISH SQUAD",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (managedPost != null) {
                                            val isCurrentlyPaused = managedPost.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true)
                                            OutlinedButton(
                                                onClick = {
                                                    onPublishSquadRecruitment(
                                                        activeManagedSquad.id,
                                                        draftRoles.toList(),
                                                        draftPreferredRank,
                                                        draftMode,
                                                        managedOpenSlots,
                                                        draftDesc,
                                                        if (isCurrentlyPaused) "OPEN" else "CLOSED"
                                                    )
                                                    showEditSquadRecruitment = false
                                                },
                                                border = BorderStroke(1.dp, BooyahGold),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = if (isCurrentlyPaused) "REPUBLISH" else "UNPUBLISH",
                                                    color = BooyahGold,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (currentUser != null) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                        RevoraAvatarImage(
                                            rawAvatarUrl = currentUser.avatarUrl,
                                            userId = currentUser.id,
                                            ignOrName = currentUser.freeFireIgn.ifBlank { currentUser.username },
                                            sizeDp = 42.dp,
                                            borderColor = appColors.primaryAction
                                        )
                                        Column {
                                            Text(
                                                text = "Your Player Availability Card • ${if (isMyAvailabilityActive) "Published" else "Unpublished"}",
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = "${currentUser.freeFireIgn} • Role: $myPrimaryRole • Rank: $myCurrentRank",
                                                color = appColors.primaryAction,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
                                            onClick = {
                                                if (isMyAvailabilityActive) {
                                                    onSetPlayerAvailabilityActive(false) { ok, _ ->
                                                        if (ok) isMyAvailabilityActive = false
                                                    }
                                                } else {
                                                    onUpsertPlayerAvailability(
                                                        myPrimaryRole,
                                                        myPreferredMode,
                                                        myPlayStyle,
                                                        myAvailabilityWindow,
                                                        myShortBio,
                                                        myCurrentRank
                                                    ) { ok, _ ->
                                                        if (ok) isMyAvailabilityActive = true
                                                    }
                                                }
                                            },
                                            border = BorderStroke(1.dp, if (isMyAvailabilityActive) StatusWarning else StatusSuccess),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (isMyAvailabilityActive) "UNPUBLISH" else "PUBLISH",
                                                fontWeight = FontWeight.Bold,
                                                color = if (isMyAvailabilityActive) StatusWarning else StatusSuccess,
                                                fontSize = 10.sp
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showEditMyAvailability = !showEditMyAvailability },
                                            border = BorderStroke(1.dp, appColors.border),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (showEditMyAvailability) "DONE" else "EDIT",
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }

                                if (showEditMyAvailability) {
                                    HorizontalDivider(color = appColors.divider)
                                    Text("Select Your Primary Role", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rolesPool.forEach { r ->
                                            FilterChip(
                                                selected = myPrimaryRole == r,
                                                onClick = { myPrimaryRole = r },
                                                label = { Text(r, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Select Preferred Mode", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        modesPool.forEach { m ->
                                            FilterChip(
                                                selected = myPreferredMode == m,
                                                onClick = { myPreferredMode = m },
                                                label = { Text(m, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Select Play Style", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        playStylesPool.forEach { style ->
                                            FilterChip(
                                                selected = myPlayStyle == style,
                                                onClick = { myPlayStyle = style },
                                                label = { Text(style, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Select Availability", fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        availabilityPool.forEach { slot ->
                                            FilterChip(
                                                selected = myAvailabilityWindow == slot,
                                                onClick = { myAvailabilityWindow = slot },
                                                label = { Text(slot, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = myShortBio,
                                        onValueChange = { myShortBio = it },
                                        label = { Text("Short Introduction / Description") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onUpsertPlayerAvailability(
                                                    myPrimaryRole,
                                                    myPreferredMode,
                                                    myPlayStyle,
                                                    myAvailabilityWindow,
                                                    myShortBio,
                                                    myCurrentRank
                                                ) { ok, _ ->
                                                    if (ok) {
                                                        isMyAvailabilityActive = true
                                                        showEditMyAvailability = false
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("PUBLISH PROFILE CARD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                        if (existingMyAvailabilityPost != null || isMyAvailabilityActive) {
                                            OutlinedButton(
                                                onClick = {
                                                    onSetPlayerAvailabilityActive(false) { ok, _ ->
                                                        if (ok) {
                                                            isMyAvailabilityActive = false
                                                            showEditMyAvailability = false
                                                        }
                                                    }
                                                },
                                                border = BorderStroke(1.dp, StatusWarning)
                                            ) {
                                                Text("UNPUBLISH CARD", color = StatusWarning, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredPlayers.isEmpty()) {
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
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No Available Players Match This Filter", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Switch to 'All Roles' or post a recruitment call in Global Chat.", color = appColors.textSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onOpenGlobalRecruitChat,
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction)
                                ) {
                                    Text("OPEN RECRUITMENT CHAT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredPlayers, key = { it.userId.ifBlank { it.ign } }) { player ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPlayerForInspection = player },
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                        RevoraAvatarImage(
                                            rawAvatarUrl = player.avatarUrl,
                                            userId = player.userId,
                                            ignOrName = player.ign,
                                            sizeDp = 48.dp,
                                            borderColor = appColors.primaryAction.copy(alpha = 0.5f)
                                        )
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                com.example.ui.components.RevoraRankedUsernameText(
                                                    username = player.ign,
                                                    userId = player.userId,
                                                    fontSize = 15.sp,
                                                    showMiniBadge = true
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.Verified,
                                                    contentDescription = "Verified",
                                                    tint = appColors.primaryAction,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = "UID: ${player.uid} • ${player.preferredMode} • Rank: ${player.currentRank}",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                            if (player.bio.isNotBlank()) {
                                                Text(
                                                    text = player.bio,
                                                    color = appColors.textPrimary.copy(alpha = 0.85f),
                                                    fontSize = 11.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Surface(
                                            color = StatusSuccess.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = player.availabilityStatus,
                                                color = StatusSuccess,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 9.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "Role: ${player.primaryRole}",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                // Skill tags & real stats
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = appColors.background,
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${player.matchesPlayed} Matches • ${player.totalKills} Kills",
                                            color = appColors.textSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    player.skillTags.forEach { tag ->
                                        Surface(
                                            color = appColors.primaryAction.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = tag,
                                                color = appColors.primaryAction,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = appColors.divider)

                                // Action Buttons: View Profile + Invite Player
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { selectedPlayerForInspection = player },
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("VIEW PROFILE", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp)
                                    }
                                    val cardInviterSquad = activeManagedSquad ?: teams.firstOrNull {
                                        currentUser != null && it.leaderUserId.equals(currentUser.id, ignoreCase = true)
                                    }
                                    val isCardAlreadyInvited = cardInviterSquad != null && (
                                        invitedPlayerIds.contains(player.userId) ||
                                            teamInvitations.any {
                                                it.teamId == cardInviterSquad.id &&
                                                    it.playerId.equals(player.userId, ignoreCase = true) &&
                                                    it.isPending
                                            }
                                        )
                                    Button(
                                        onClick = {
                                            if (cardInviterSquad == null || currentUser == null) {
                                                Toast.makeText(context, "Create or lead a squad first to invite players.", Toast.LENGTH_SHORT).show()
                                            } else if (player.userId.equals(currentUser.id, ignoreCase = true)) {
                                                Toast.makeText(context, "You cannot invite yourself.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                onSendTeamInvitation(
                                                    cardInviterSquad.id,
                                                    player.userId,
                                                    "Join ${cardInviterSquad.name} [${cardInviterSquad.tag}] as ${player.primaryRole}"
                                                ) { ok, _ ->
                                                    if (ok && !invitedPlayerIds.contains(player.userId)) {
                                                        invitedPlayerIds.add(player.userId)
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !isCardAlreadyInvited,
                                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (isCardAlreadyInvited) "INVITED" else "INVITE PLAYER",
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
            } else {
                // =========================================================================
                // C. INVITATIONS TAB (Received Invitations + Sent Invitations for Leaders)
                // =========================================================================
                val myId = currentUser?.id.orEmpty()
                val myLedTeamIds = myLedTeams.map { it.id }.toSet()
                val receivedInvites = teamInvitations.filter {
                    myId.isNotBlank() && it.playerId.equals(myId, ignoreCase = true)
                }
                val sentInvites = teamInvitations.filter { inv ->
                    myId.isNotBlank() && (
                        inv.invitedBy.equals(myId, ignoreCase = true) || inv.teamId in myLedTeamIds
                        )
                }

                item(key = "received_invitations_header") {
                    Text(
                        text = "RECEIVED SQUAD INVITATIONS (${receivedInvites.size})",
                        fontWeight = FontWeight.Black,
                        color = BooyahGold,
                        fontSize = 12.sp
                    )
                }
                if (receivedInvites.isEmpty()) {
                    item(key = "no_received_invitations") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "You have no squad invitations yet. Publish your player profile in Recruit Players so squad leaders can invite you!",
                                color = appColors.textSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(receivedInvites, key = { "recv_${it.id}" }) { invite ->
                        val inviteTeam = teams.firstOrNull { it.id == invite.teamId }
                        val displayTeamName = invite.teamName.ifBlank { inviteTeam?.name ?: "Squad" }
                        val displayTag = invite.teamTag.ifBlank { inviteTeam?.tag.orEmpty() }
                        val badgeColor = when {
                            invite.isAccepted -> StatusSuccess
                            invite.isRejected -> StatusError
                            invite.isCancelled -> appColors.textSecondary
                            else -> BooyahGold
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("received_invite_${invite.id}"),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, if (invite.isPending) BooyahGold.copy(alpha = 0.6f) else appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (displayTag.isNotBlank()) "$displayTeamName [$displayTag]" else displayTeamName,
                                            fontWeight = FontWeight.Black,
                                            color = appColors.textPrimary,
                                            fontSize = 14.sp
                                        )
                                        if (invite.leaderIgn.isNotBlank()) {
                                            Text(
                                                text = "Invited by ${invite.leaderIgn}",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = invite.normalizedStatusLabel,
                                            color = badgeColor,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (invite.message.isNotBlank()) {
                                    Text(
                                        text = invite.message,
                                        color = appColors.textPrimary.copy(alpha = 0.85f),
                                        fontSize = 11.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (inviteTeam != null) {
                                                selectedTeamForInspection = inviteTeam
                                            } else {
                                                onOpenSquadDetailsById(invite.teamId)
                                            }
                                        },
                                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("VIEW SQUAD", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                    if (invite.isPending) {
                                        Button(
                                            onClick = { onRespondTeamInvitation(invite.id, true) { _, _ -> } },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("ACCEPT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { onRespondTeamInvitation(invite.id, false) { _, _ -> } },
                                            border = BorderStroke(1.dp, StatusError),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("REJECT", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (sentInvites.isNotEmpty() || myLedTeamIds.isNotEmpty()) {
                    item(key = "sent_invitations_header") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "SENT INVITATIONS (${sentInvites.size})",
                            fontWeight = FontWeight.Black,
                            color = appColors.primaryAction,
                            fontSize = 12.sp
                        )
                    }
                    if (sentInvites.isEmpty()) {
                        item(key = "no_sent_invitations") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "No invitations sent by your squad yet. Invite available players from the Recruit Players tab.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(sentInvites, key = { "sent_${it.id}" }) { invite ->
                            val badgeColor = when {
                                invite.isAccepted -> StatusSuccess
                                invite.isRejected -> StatusError
                                invite.isCancelled -> appColors.textSecondary
                                else -> BooyahGold
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("sent_invite_${invite.id}"),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = invite.playerIgn.ifBlank { "Player" },
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "UID: ${invite.playerUid.ifBlank { "Verified" }} • ${invite.teamName.ifBlank { "Your Squad" }}",
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = badgeColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = invite.normalizedStatusLabel,
                                                color = badgeColor,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (invite.isPending) {
                                            OutlinedButton(
                                                onClick = { onCancelTeamInvitation(invite.id) { _, _ -> } },
                                                border = BorderStroke(1.dp, StatusError),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text("CANCEL", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 10.sp)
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
}

/**
 * PHASE 8 / FIGMA HUB REDESIGN: ESPORTS CHAMPIONSHIPS FLAGSHIP EXPERIENCE (8 Complete Sections Retained)
 */
@Composable
private fun ChampionshipDetailsFullScreen(
    tournament: TournamentEntity,
    matches: List<TournamentMatchEntity>,
    registrations: List<RegistrationEntity>,
    teams: List<TeamEntity>,
    teamMembers: List<TeamMemberEntity> = emptyList(),
    results: List<TournamentResultEntity>,
    standings: List<com.example.data.remote.dto.ChampionshipStandingDto> = emptyList(),
    isJoined: Boolean,
    onBack: () -> Unit,
    onJoinClick: () -> Unit,
    onViewRoomClick: () -> Unit,
    onOpenFullModal: () -> Unit
) {
    val appColors = LocalAppColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedResultsMatchIndex by rememberSaveable(tournament.id) {
        mutableIntStateOf(if (matches.isNotEmpty()) 1 else 0)
    }
    var teamSearchQuery by rememberSaveable(tournament.id) { mutableStateOf("") }

    val sortedMatches = remember(matches, tournament.id) {
        matches
            .filter { it.tournamentId == tournament.id && !it.status.equals("CANCELLED", ignoreCase = true) }
            .sortedBy { it.matchNumber }
    }
    val finishedMatchCount = remember(sortedMatches, results) {
        if (sortedMatches.isNotEmpty()) {
            sortedMatches.count { m ->
                m.status.equals("FINISHED", ignoreCase = true) ||
                    m.status.equals("COMPLETED", ignoreCase = true) ||
                    results.any { it.matchId == m.id }
            }
        } else {
            if (results.isNotEmpty() || tournament.status.equals("COMPLETED", ignoreCase = true)) 1 else 0
        }
    }
    val totalMatchCount = sortedMatches.size.coerceAtLeast(1)
    val overallProgress = (finishedMatchCount.toFloat() / totalMatchCount.toFloat()).coerceIn(0f, 1f)
    val participantCount = maxOf(registrations.size, tournament.registeredSlots)
    val tabs = listOf(
        "1. Overview",
        "2. Participating Teams ($participantCount)",
        "3. Stages",
        "4. Match Schedule (${sortedMatches.size.coerceAtLeast(1)})",
        "5. Standings (${results.size})",
        "6. Results",
        "7. Prize Pool",
        "8. Rules"
    )
    val prizePreview = remember(tournament) { MatchRewardCalculator.buildPrizePreview(tournament) }
    val canonicalMode = remember(tournament.mode, tournament.format) {
        EsportsScoringEngine.resolveCanonicalMode(tournament.mode, tournament.format)
    }
    val computedStandings = remember(tournament.mode, tournament.format, results, sortedMatches, registrations, teams, teamMembers) {
        EsportsScoringEngine.computeStandings(
            tournamentMode = tournament.mode,
            tournamentFormat = tournament.format,
            results = results,
            matches = sortedMatches,
            registrations = registrations,
            teams = teams,
            teamMembers = teamMembers,
            filterMatchId = null
        )
    }
    val nextScheduledMatch = remember(sortedMatches) {
        sortedMatches.firstOrNull {
            !it.status.equals("FINISHED", ignoreCase = true) && !it.status.equals("COMPLETED", ignoreCase = true)
        } ?: sortedMatches.firstOrNull()
    }
    val prizeAc = kotlin.math.round(tournament.prizePool).toInt()
    val entryAc = kotlin.math.round(tournament.entryFee).toInt()
    val hasBanner = SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl).isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .testTag("championship_details_hub")
    ) {
        Surface(color = appColors.surface, tonalElevation = 0.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("btn_back_from_championship")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = appColors.textPrimary)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tournament.name,
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${canonicalMode.displayLabel} • ${tournament.mapName} • Official Esports Championship",
                            color = appColors.primaryAction,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    StatusChip(status = tournament.status)
                }

                // Compact Hero Summary Strip matching Figma Col 8
                Surface(
                    color = appColors.cardElevated,
                    border = BorderStroke(0.8.dp, appColors.border),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                RevoraLogoMark(sizeDp = 24)
                                Column {
                                    Text(
                                        text = "Official Organiser: ${tournament.organizerName.ifBlank { "Revora Official" }}",
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${canonicalMode.displayLabel} • ${if (canonicalMode.isTeamMode) "Team Ranking" else "Solo Ranking"}",
                                        color = appColors.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Prize Pool", color = appColors.textTertiary, fontSize = 9.sp)
                                Text("$prizeAc AC", color = BooyahGold, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Overall Progress ($finishedMatchCount/$totalMatchCount Matches)",
                                color = appColors.textSecondary,
                                fontSize = 10.sp
                            )
                            Text(
                                text = "${(overallProgress * 100).toInt()}%",
                                color = appColors.primaryAction,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                        LinearProgressIndicator(
                            progress = { overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = appColors.primaryAction,
                            trackColor = appColors.surface
                        )
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = appColors.surface,
                    contentColor = appColors.primaryAction,
                    edgePadding = 12.dp,
                    indicator = { tabPositions ->
                        if (selectedTab < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = appColors.primaryAction,
                                height = 2.5.dp
                            )
                        }
                    }
                ) {
                    tabs.forEachIndexed { idx, label ->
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
                HorizontalDivider(color = appColors.divider)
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
                    // 1. OVERVIEW (Figma Col 8 Top-Left)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column {
                                if (hasBanner) {
                                    RevoraNetworkImage(
                                        rawUrlOrPath = tournament.bannerUrl,
                                        contentDescription = tournament.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(148.dp)
                                    )
                                }
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Competition Overview",
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary,
                                        fontSize = 14.sp
                                    )
                                    if (tournament.description.isNotBlank()) {
                                        Text(tournament.description, color = appColors.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            color = appColors.cardElevated,
                                            border = BorderStroke(0.8.dp, appColors.border),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("PRIZE POOL", color = appColors.textTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                Text("$prizeAc AC", color = BooyahGold, fontWeight = FontWeight.Black, fontSize = 13.5.sp)
                                                Text(prizePreview.formattedTotalPrizePool, color = appColors.textSecondary, fontSize = 9.5.sp)
                                            }
                                        }
                                        Surface(
                                            color = appColors.cardElevated,
                                            border = BorderStroke(0.8.dp, appColors.border),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("ENTRY FEE", color = appColors.textTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = if (tournament.entryFee <= 0.0) "FREE" else "$entryAc AC",
                                                    color = if (tournament.entryFee <= 0.0) StatusSuccess else appColors.textPrimary,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 13.5.sp
                                                )
                                                Text("Per-Kill: ${kotlin.math.round(tournament.rewardPerKill).toInt()} AC", color = appColors.textSecondary, fontSize = 9.5.sp)
                                            }
                                        }
                                    }

                                    // Next Match / Schedule Spotlight Card
                                    Surface(
                                        color = appColors.cardElevated,
                                        border = BorderStroke(0.8.dp, appColors.border),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("NEXT MATCH", color = ElectricCyan, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                                Text(
                                                    text = nextScheduledMatch?.let { "Match #${it.matchNumber}: ${it.name}" }
                                                        ?: "Main Championship Lobby (${tournament.mapName})",
                                                    color = appColors.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp
                                                )
                                                Text(
                                                    text = DateTimeUtils.formatDateTimeIST(nextScheduledMatch?.startTimeMillis ?: tournament.matchTimeMillis),
                                                    color = appColors.textSecondary,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { selectedTab = 3 },
                                                border = BorderStroke(1.dp, appColors.primaryAction),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Schedule", color = appColors.primaryAction, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    // Context-Aware Primary Action Button
                                    when {
                                        !isJoined && categorizeTournamentStatusV21(tournament.status) != "COMPLETED" -> {
                                            Button(
                                                onClick = onJoinClick,
                                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("JOIN CHAMPIONSHIP", fontWeight = FontWeight.Black, color = Color.White)
                                            }
                                        }
                                        isJoined && tournament.roomReleased -> {
                                            Button(
                                                onClick = onViewRoomClick,
                                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Default.Key, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("VIEW CREDENTIALS", fontWeight = FontWeight.Black, color = Color.White)
                                            }
                                        }
                                        isJoined && !tournament.roomReleased -> {
                                            OutlinedButton(
                                                onClick = {},
                                                enabled = false,
                                                border = BorderStroke(1.dp, appColors.border),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("WAITING FOR CREDENTIALS", fontWeight = FontWeight.Bold, color = appColors.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Overview Quick Snapshot: Top 3 Standings + Participants Counter
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Card(
                                modifier = Modifier
                                    .weight(1.4f)
                                    .clickable { selectedTab = 4 },
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Top 3 Standings (Overall)", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                    if (computedStandings.isEmpty()) {
                                        Text(
                                            text = "Standings appear once match results are verified.",
                                            color = appColors.textSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    } else {
                                        computedStandings.take(3).forEach { row ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "#${row.rank} ${row.displayTitle}",
                                                    color = if (row.rank == 1) BooyahGold else appColors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "${row.totalPoints} pts",
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTab = 1 },
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Participants", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                    Text(
                                        text = "$participantCount/${tournament.maxSlots}",
                                        color = appColors.primaryAction,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp
                                    )
                                    Text(
                                        text = if (canonicalMode.isTeamMode) "Teams Registered" else "Players Joined",
                                        color = appColors.textSecondary,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { selectedTab = 2 },
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("View All Stages", color = appColors.primaryAction, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                1 -> {
                    // 2. PARTICIPATING TEAMS (Figma Col 8 Bottom-Left, preserves Team Name + Member IGNs)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (canonicalMode.isTeamMode) "Teams & Participants ($participantCount)" else "Registered Players ($participantCount)",
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "${tournament.registeredSlots}/${tournament.maxSlots} Slots",
                                    color = appColors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                            if (registrations.isNotEmpty() || teams.isNotEmpty()) {
                                OutlinedTextField(
                                    value = teamSearchQuery,
                                    onValueChange = { teamSearchQuery = it },
                                    placeholder = { Text("Search team, IGN, or slot...", color = appColors.textTertiary, fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.textSecondary, modifier = Modifier.size(18.dp)) },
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
                            }
                        }
                    }

                    val filteredRegs = registrations
                        .sortedBy { it.slotNumber }
                        .filter { reg ->
                            val q = teamSearchQuery.trim()
                            q.isBlank() || reg.teamName.contains(q, true) || reg.playerIgn.contains(q, true) || reg.playerUid.contains(q, true)
                        }

                    if (filteredRegs.isEmpty() && teams.isEmpty()) {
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
                                    Text("No Teams Registered Yet", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                    Text("Be the first squad to lock a championship slot!", color = appColors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    } else if (filteredRegs.isNotEmpty()) {
                        items(filteredRegs, key = { it.id }) { reg ->
                            val displayTeam = if (canonicalMode.isTeamMode) reg.teamName.ifBlank { reg.playerIgn } else reg.playerIgn
                            val matchedTeam = teams.firstOrNull { t ->
                                (reg.teamName.isNotBlank() && t.name.equals(reg.teamName, ignoreCase = true)) ||
                                    (reg.userId.isNotBlank() && t.leaderUserId == reg.userId)
                            }
                            val rosterNames = if (canonicalMode.isTeamMode) {
                                val fromMembers = matchedTeam?.let { t ->
                                    teamMembers.filter { it.teamId == t.id }.map { it.ign.trim() }.filter { it.isNotBlank() }
                                }.orEmpty()
                                val fromTeammates = reg.teammateIgnList.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                val combined = (listOf(reg.playerIgn.trim()) + fromMembers + fromTeammates).filter { it.isNotBlank() }.distinct()
                                combined.joinToString(", ")
                            } else {
                                "UID: ${reg.playerUid.ifBlank { "Verified" }}"
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(matchedTeam?.id, displayTeam),
                                            teamId = matchedTeam?.id.orEmpty(),
                                            teamName = displayTeam,
                                            teamTag = matchedTeam?.tag ?: displayTeam.take(3),
                                            sizeDp = 42.dp
                                        )
                                        Column {
                                            Text(displayTeam, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.5.sp)
                                            if (rosterNames.isNotBlank()) {
                                                Text(rosterNames, color = appColors.textSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Surface(
                                            color = StatusSuccess.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "✓ Registered",
                                                color = StatusSuccess,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = "Slot #${reg.slotNumber.coerceAtLeast(1)}",
                                            color = appColors.textTertiary,
                                            fontSize = 9.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val filteredTeams = teams.filter { t ->
                            val q = teamSearchQuery.trim()
                            q.isBlank() || t.name.contains(q, true) || t.tag.contains(q, true) || t.leaderIgn.contains(q, true)
                        }
                        items(filteredTeams, key = { it.id }) { t ->
                            val members = teamMembers.filter { it.teamId == t.id }.map { it.ign }.distinct()
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(t.id, t.name),
                                            teamId = t.id,
                                            teamName = t.name,
                                            teamTag = t.tag,
                                            sizeDp = 42.dp
                                        )
                                        Column {
                                            Text("${t.name} [${t.tag}]", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.5.sp)
                                            Text(
                                                text = if (members.isNotEmpty()) members.joinToString(", ") else "Leader: ${t.leaderIgn}",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        color = StatusSuccess.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "✓ Registered",
                                            color = StatusSuccess,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // 3. STAGES (Figma Col 8 Top-Right Progression Cards)
                    val isCompletedChamp = categorizeTournamentStatusV21(tournament.status) == "COMPLETED"
                    val qCompleted = isCompletedChamp || finishedMatchCount >= 1 && totalMatchCount >= 3
                    val gOngoing = !isCompletedChamp && (finishedMatchCount > 0 || sortedMatches.isNotEmpty())
                    val stageItems = listOf(
                        Triple(
                            "Qualifiers",
                            "${sortedMatches.size.coerceAtLeast(1)} Match${if (sortedMatches.size > 1) "es" else ""} • Open Lobby Entry",
                            if (qCompleted) "Completed" else "Active"
                        ),
                        Triple(
                            "Group Stage / Semi-Finals",
                            "Cumulative Placement + Kill Points • Verified Top Contenders",
                            if (isCompletedChamp) "Completed" else if (gOngoing) "Ongoing" else "Upcoming"
                        ),
                        Triple(
                            "Grand Final",
                            "Championship Finals • Official Trophy, Placement Pool & Tie-Breaker",
                            if (isCompletedChamp) "Completed" else "Locked"
                        )
                    )
                    items(stageItems) { (title, desc, statusLabel) ->
                        val isDone = statusLabel == "Completed"
                        val isLive = statusLabel == "Ongoing" || statusLabel == "Active"
                        val accentColor = when {
                            isDone -> StatusSuccess
                            isLive -> appColors.primaryAction
                            else -> appColors.textTertiary
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, if (isLive) appColors.primaryAction.copy(alpha = 0.45f) else appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.14f))
                                        .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isDone -> Icons.Default.Check
                                            isLive -> Icons.Default.SportsEsports
                                            else -> Icons.Default.Lock
                                        },
                                        contentDescription = statusLabel,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(title, fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.5.sp)
                                        Surface(
                                            color = accentColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = statusLabel,
                                                color = accentColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(desc, color = appColors.textSecondary, fontSize = 11.sp)
                                    if (isDone || isLive) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                            Text(
                                                text = "View Schedule →",
                                                color = appColors.primaryAction,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.clickable { selectedTab = 3 }
                                            )
                                            Text(
                                                text = "View Results →",
                                                color = ElectricCyan,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.clickable { selectedTab = 5 }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // 4. MATCH SCHEDULE
                    if (sortedMatches.isEmpty()) {
                        item {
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
                                        Text("Match #1: Main Event (${tournament.mapName})", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Scheduled: ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)}", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                    StatusChip(status = tournament.status)
                                }
                            }
                        }
                    } else {
                        items(sortedMatches, key = { it.id }) { m ->
                            val hasMatchResults = results.any { it.matchId == m.id } || m.status.equals("FINISHED", true)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedResultsMatchIndex = m.matchNumber.coerceAtLeast(1)
                                        selectedTab = 5
                                    },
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
                                        Text("Match #${m.matchNumber}: ${m.name}", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("${m.mapName} • ${DateTimeUtils.formatDateTimeIST(m.startTimeMillis)}", color = appColors.textSecondary, fontSize = 11.sp)
                                        if (m.notes.isNotBlank()) {
                                            Text(m.notes, color = appColors.textTertiary, fontSize = 10.sp)
                                        }
                                    }
                                    Surface(
                                        color = (if (hasMatchResults) StatusSuccess else appColors.primaryAction).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (hasMatchResults) "✓ Verified" else m.status,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasMatchResults) StatusSuccess else appColors.primaryAction,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    // 5. OVERALL STANDINGS (Unified Esports Points Table - Figma Col 1 & 2)
                    item {
                        com.example.ui.components.UnifiedEsportsPointsTable(
                            tournament = tournament,
                            matches = sortedMatches,
                            results = results,
                            registrations = registrations,
                            teams = teams,
                            teamMembers = teamMembers,
                            initialMatchIndex = 0
                        )
                    }
                }

                5 -> {
                    // 6. MATCH-BY-MATCH RESULTS (Figma Col 8 Middle-Right Selector + Col 2 Table)
                    if (sortedMatches.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Match Results", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 14.sp)
                                sortedMatches.forEachIndexed { idx, matchItem ->
                                    val matchTabIdx = idx + 1
                                    val isVerified = results.any { it.matchId == matchItem.id } || matchItem.status.equals("FINISHED", true)
                                    val isChosen = selectedResultsMatchIndex == matchTabIdx
                                    Surface(
                                        onClick = { selectedResultsMatchIndex = matchTabIdx },
                                        color = if (isChosen) appColors.primaryAction.copy(alpha = 0.12f) else appColors.surface,
                                        border = BorderStroke(1.dp, if (isChosen) appColors.primaryAction else appColors.border),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Match ${matchItem.matchNumber} (${matchItem.mapName})",
                                                    color = appColors.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp
                                                )
                                                Text(
                                                    text = DateTimeUtils.formatDateTimeIST(matchItem.startTimeMillis),
                                                    color = appColors.textSecondary,
                                                    fontSize = 10.sp
                                                )
                                            }
                                            Surface(
                                                color = (if (isVerified) StatusSuccess else BooyahGold).copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isVerified) "✓ Verified" else "Pending",
                                                    color = if (isVerified) StatusSuccess else BooyahGold,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        com.example.ui.components.UnifiedEsportsPointsTable(
                            tournament = tournament,
                            matches = sortedMatches,
                            results = results,
                            registrations = registrations,
                            teams = teams,
                            teamMembers = teamMembers,
                            initialMatchIndex = if (sortedMatches.isNotEmpty()) selectedResultsMatchIndex.coerceIn(1, sortedMatches.size) else 0
                        )
                    }
                }

                6 -> {
                    // 7. PRIZE DISTRIBUTION
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("OFFICIAL PRIZE POOL DISTRIBUTION", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.5.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Total Prize Pool", color = appColors.textSecondary, fontSize = 12.sp)
                                    Text("$prizeAc AC (${prizePreview.formattedTotalPrizePool})", fontWeight = FontWeight.Black, color = appColors.primaryAction, fontSize = 14.sp)
                                }
                                HorizontalDivider(color = appColors.divider)
                                prizePreview.placementItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(item.label, fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 12.5.sp)
                                        Text("${item.amountAc} AC (${item.formattedInr})", fontWeight = FontWeight.Bold, color = BooyahGold, fontSize = 12.5.sp)
                                    }
                                }
                                HorizontalDivider(color = appColors.divider)
                                Text(
                                    text = "Per-Kill Bounty: ${prizePreview.perKillSummaryText.ifBlank { prizePreview.formattedPerKill }}",
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusSuccess,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (canonicalMode.isTeamMode) {
                                        "Team Mode Routing: Duo/Squad placement prizes credit transparently to the registered Team Reward Ledger."
                                    } else {
                                        "Solo Mode Routing: Individual rewards credit directly to the verified player's Revora Wallet."
                                    },
                                    color = appColors.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }

                7 -> {
                    // 8. RULES (Figma Col 8 Bottom-Right Structured Subsections)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Competition Format", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.5.sp)
                                    Text(
                                        text = "• Mode: ${canonicalMode.displayLabel} (${if (canonicalMode.isTeamMode) "Team Standings" else "Individual Standings"})\n• Map: ${tournament.mapName}\n• Scheduled Matches: $totalMatchCount",
                                        color = appColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Scoring Rules", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.5.sp)
                                    Text(
                                        text = if (canonicalMode.isClashSquad) {
                                            "• Match Win: 12 Placement Pts • Elimination / Kill: +1 PT per kill."
                                        } else {
                                            "• 1st (Booyah): 12 pts • 2nd: 9 • 3rd: 8 • 4th: 7 • 5th: 6 • 6th: 5 • 7th: 4 • 8th: 3 • 9th: 2 • 10th: 1 • 11th+: 0.\n• Kill Points: +1 PT per verified elimination."
                                        },
                                        color = appColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                    HorizontalDivider(color = appColors.divider)
                                    Text("5-Tier Tie-Breakers", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.5.sp)
                                    Text(
                                        text = "1. Total Points\n2. Total Booyah / Wins\n3. Total Placement Points\n4. Total Kills\n5. Latest Match Best Rank",
                                        color = appColors.textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Fair Play & Eligibility", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.5.sp)
                                    Text(
                                        text = tournament.rules.ifBlank { "1. Gun Attributes OFF.\n2. Emulators/PC and third-party scripts prohibited.\n3. Official esports scoring & verification applies." },
                                        color = appColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                    HorizontalDivider(color = appColors.divider)
                                    Text("Refund & Cancellation Policy", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.5.sp)
                                    Text(tournament.refundPolicy, color = appColors.textSecondary, fontSize = 11.sp, lineHeight = 16.sp)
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
private fun MatchModeFilteredSubScreen(
    modeName: String,
    allTournaments: List<TournamentEntity>,
    joinedTournamentIds: Set<String>,
    onBack: () -> Unit,
    onTournamentClick: (TournamentEntity) -> Unit,
    onJoinClick: (TournamentEntity) -> Unit
) {
    val appColors = LocalAppColors.current
    val matchingTournaments = remember(allTournaments, modeName) {
        allTournaments.filter { t ->
            categorizeTournamentStatusV21(t.status) !in listOf("CANCELLED", "DRAFT") &&
                (t.mode.equals(modeName, ignoreCase = true) ||
                    t.format.contains(modeName, ignoreCase = true) ||
                    t.name.contains(modeName, ignoreCase = true) ||
                    com.example.util.EsportsScoringEngine.resolveCanonicalMode(t.mode, t.format)
                        .displayLabel.equals(modeName, ignoreCase = true) ||
                    (modeName.startsWith("BR", ignoreCase = true) && t.mode in listOf("SOLO", "DUO", "SQUAD")))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
    ) {
        Surface(color = appColors.surface, tonalElevation = 2.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = appColors.textPrimary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = RevoraIcons.iconForMatchMode(modeName),
                        contentDescription = null,
                        tint = appColors.primaryAction,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(modeName, fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 16.sp)
                        Text("${matchingTournaments.size} Verified Tournaments Available", color = appColors.textSecondary, fontSize = 11.sp)
                    }
                }
                HorizontalDivider(color = appColors.divider)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            if (matchingTournaments.isEmpty()) {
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
                                imageVector = RevoraIcons.iconForMatchMode(modeName),
                                contentDescription = null,
                                tint = appColors.textTertiary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No $modeName Matches Open Right Now", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                            Text("New $modeName custom rooms are published daily by Revora organizers.", color = appColors.textSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                items(matchingTournaments, key = { it.id }) { tour ->
                    TournamentCard(
                        tournament = tour,
                        isJoined = joinedTournamentIds.contains(tour.id),
                        onCardClick = { onTournamentClick(tour) },
                        onJoinClick = { onJoinClick(tour) }
                    )
                }
            }
        }
    }
}
