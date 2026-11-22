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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
            com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
                tournament = t,
                championshipTournamentIds = champTourIds,
                championshipIds = champIds
            )
        }
        val existingIds = fromTournaments.map { it.id }.toSet()
        val mappedStandaloneChampionships = championships
            .filter { it.id.isNotBlank() && it.id !in existingIds && !it.status.equals("CANCELLED", ignoreCase = true) }
            .map { dto ->
                val startMillis = com.example.util.DateTimeUtils.parseIsoUTC(dto.startTime.orEmpty())
                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                val prizeInr = dto.resolvedPrizePoolAc / 10.0
                TournamentEntity(
                    id = dto.id,
                    name = dto.resolvedName.ifBlank { "Revora Esports Championship" },
                    bannerUrl = dto.resolvedBannerUrl,
                    entryFee = (dto.entryFeeAc / 10.0),
                    prizePool = prizeInr,
                    firstPrize = prizeInr * 0.5,
                    secondPrize = prizeInr * 0.3,
                    perKillPrize = (dto.rewardPerKillAc / 10.0),
                    rewardPerKill = (dto.rewardPerKillAc / 10.0),
                    matchTimeMillis = startMillis,
                    registrationDeadlineMillis = (startMillis - 1800_000L).coerceAtLeast(0L),
                    mode = dto.gameMode.ifBlank { "SQUAD" },
                    mapName = dto.mapName.ifBlank { "Prime Arena" },
                    maxSlots = dto.maxTeams.coerceAtLeast(12),
                    registeredSlots = dto.registeredTeams.coerceAtLeast(0),
                    status = dto.status.ifBlank { "REGISTRATION_OPEN" },
                    organizerId = dto.effectiveOwnerUserId,
                    format = "MULTI_STAGE",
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
                LaunchedEffect(championship.id) {
                    viewModel.loadChampionshipDetails(championship.id)
                }
                ChampionshipDetailsFullScreen(
                    tournament = championship,
                    matches = allMatches.filter { it.tournamentId == championship.id },
                    registrations = userRegistrations.filter { it.tournamentId == championship.id && it.status != "CANCELLED" },
                    teams = allTeams,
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
    val prizeAc = (tournament.prizePool * 10).toInt()
    val entryAc = (tournament.entryFee * 10).toInt()
    val stageBadge = when {
        matchCount >= 3 -> "MULTI-STAGE SERIES ($matchCount STAGES)"
        matchCount == 2 -> "QUALIFIERS + GRAND FINAL"
        else -> "OFFICIAL CHAMPIONSHIP"
    }
    val hasBanner = SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl).isNotBlank()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
            .let { if (isPrimaryFeatured) it.testTag("featured_banner_card") else it },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(
            width = if (isPrimaryFeatured) 1.5.dp else 1.dp,
            color = if (isPrimaryFeatured) appColors.primaryAction else appColors.border
        )
    ) {
        Column {
            if (hasBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    RevoraNetworkImage(
                        rawUrlOrPath = tournament.bannerUrl,
                        contentDescription = tournament.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stageBadge,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = appColors.primaryAction,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "${tournament.registeredSlots}/${tournament.maxSlots} TEAMS",
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(appColors.primaryAction.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stageBadge,
                            fontWeight = FontWeight.Black,
                            color = appColors.primaryAction,
                            fontSize = 9.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(appColors.background)
                            .border(1.dp, appColors.border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${tournament.mode} • ${tournament.mapName}",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textSecondary,
                            fontSize = 9.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = tournament.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Schedule: ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)} • Teams: ${tournament.registeredSlots}/${tournament.maxSlots}",
                    color = appColors.textSecondary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = appColors.divider)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PRIZE POOL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = appColors.textTertiary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "$prizeAc AC (₹${tournament.prizePool.toInt()})",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction
                            )
                        )
                        Text(
                            text = if (tournament.entryFee <= 0.0) "Entry: FREE" else "Entry: $entryAc AC",
                            color = appColors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onCardClick,
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "CHAMPIONSHIP HUB",
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 10.sp
                            )
                        }

                        if (isJoined) {
                            Button(
                                onClick = onQuickInspectClick,
                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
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
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = if (isPrimaryFeatured) Modifier.testTag("btn_featured_join") else Modifier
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
                        t.mode.equals(modeName, ignoreCase = true) ||
                            t.format.contains(modeName, ignoreCase = true) ||
                            t.name.contains(modeName, ignoreCase = true)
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
    val customTeamDescriptions = remember { mutableStateMapOf<String, String>() }

    val filteredTeams = remember(
        teams,
        teamMembers,
        squadRecruitmentPosts,
        squadRecruitmentStatusMap,
        searchQuery,
        selectedRoleFilter,
        selectedModeFilter,
        selectedRecruitmentStatusFilter,
        customTeamModes,
        customTeamRoles
    ) {
        teams.filter { team ->
            val post = squadRecruitmentPosts.firstOrNull { it.teamId == team.id }
            val teamStatus = squadRecruitmentStatusMap[team.id] ?: "OPEN"
            val isClosedSquad = teamStatus.equals("CLOSED", ignoreCase = true) ||
                (post != null && (post.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true) || !post.isOpen))
            if (isClosedSquad) {
                false
            } else {
                val teamMode = post?.gameMode?.ifBlank { null } ?: post?.preferredMode?.ifBlank { null } ?: customTeamModes[team.id] ?: "BR Squad"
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
                val matchesStatus = when (selectedRecruitmentStatusFilter) {
                    "Open Slots" -> hasOpenSlots
                    "Roster Full" -> !hasOpenSlots
                    else -> true
                }
                matchesQuery && matchesRole && matchesMode && matchesStatus
            }
        }
    }

    val filteredPlayers = remember(recruitablePlayers, searchQuery, selectedRoleFilter, selectedModeFilter) {
        recruitablePlayers.filter { player ->
            val matchesQuery = searchQuery.isBlank() ||
                player.ign.contains(searchQuery, ignoreCase = true) ||
                player.uid.contains(searchQuery, ignoreCase = true) ||
                player.primaryRole.contains(searchQuery, ignoreCase = true) ||
                player.playStyle.contains(searchQuery, ignoreCase = true)
            val matchesRole = selectedRoleFilter == "All Roles" || player.primaryRole.equals(selectedRoleFilter, ignoreCase = true)
            val matchesMode = selectedModeFilter == "All Modes" || player.preferredMode.equals(selectedModeFilter, ignoreCase = true)
            matchesQuery && matchesRole && matchesMode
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = appColors.textPrimary)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text("Find Your Squad", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 16.sp)
                            Text("Discover recruiting teams or invite verified esports players", color = appColors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(
                        onClick = { showCreateSquadForm = !showCreateSquadForm },
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CREATE SQUAD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }
                HorizontalDivider(color = appColors.divider)
            }
        }

        // PART 12 — Top navigation & filter controls scroll smoothly both horizontally and vertically inside LazyColumn
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item(key = "squad_finder_scrollable_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val myPendingInvitesCount = remember(teamInvitations, currentUser?.id) {
                        teamInvitations.count {
                            currentUser != null && it.playerId.equals(currentUser.id, ignoreCase = true) && it.isPending
                        }
                    }
                    // Primary Mode Switch: Find a Team vs Recruit Players vs Invitations
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTab == "FIND_TEAM",
                                onClick = { selectedTab = "FIND_TEAM" },
                                label = { Text("Find a Team (${filteredTeams.size})", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = appColors.primaryAction,
                                    selectedLabelColor = Color.White,
                                    containerColor = appColors.surface,
                                    labelColor = appColors.textSecondary
                                ),
                                modifier = Modifier.testTag("tab_find_team")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTab == "RECRUIT_PLAYERS",
                                onClick = { selectedTab = "RECRUIT_PLAYERS" },
                                label = { Text("Recruit Players (${filteredPlayers.size})", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = appColors.primaryAction,
                                    selectedLabelColor = Color.White,
                                    containerColor = appColors.surface,
                                    labelColor = appColors.textSecondary
                                ),
                                modifier = Modifier.testTag("tab_recruit_players")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTab == "INVITATIONS",
                                onClick = { selectedTab = "INVITATIONS" },
                                label = {
                                    Text(
                                        text = if (myPendingInvitesCount > 0) "Invitations ($myPendingInvitesCount)" else "Invitations",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BooyahGold,
                                    selectedLabelColor = Color.Black,
                                    containerColor = appColors.surface,
                                    labelColor = if (myPendingInvitesCount > 0) BooyahGold else appColors.textSecondary
                                ),
                                modifier = Modifier.testTag("tab_squad_invitations")
                            )
                        }
                    }

                    // Role Filters: Horizontal scroll inside vertical LazyColumn
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(APPROVED_SQUAD_ROLES) { role ->
                            val isSelected = selectedRoleFilter == role
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedRoleFilter = role },
                                leadingIcon = if (role != "All Roles") {
                                    {
                                        Icon(
                                            imageVector = RevoraIcons.iconForPlayerRole(role),
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else appColors.primaryAction,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(role, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = appColors.primaryAction,
                                    selectedLabelColor = Color.White,
                                    containerColor = appColors.surface,
                                    labelColor = appColors.textSecondary
                                )
                            )
                        }
                    }

                    // Game Mode + Recruitment Status Filters: Horizontal scroll inside vertical LazyColumn
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(SQUAD_GAME_MODES) { gMode ->
                            val isSelected = selectedModeFilter == gMode
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedModeFilter = gMode },
                                label = { Text(gMode, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = appColors.primaryAction.copy(alpha = 0.16f),
                                    selectedLabelColor = appColors.primaryAction,
                                    containerColor = appColors.surface,
                                    labelColor = appColors.textSecondary
                                )
                            )
                        }
                        if (selectedTab == "FIND_TEAM") {
                            items(listOf("All Status", "Open Slots", "Roster Full")) { statusOption ->
                                val isSelected = selectedRecruitmentStatusFilter == statusOption
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedRecruitmentStatusFilter = statusOption },
                                    label = { Text(statusOption, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusSuccess.copy(alpha = 0.16f),
                                        selectedLabelColor = StatusSuccess,
                                        containerColor = appColors.surface,
                                        labelColor = appColors.textSecondary
                                    )
                                )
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
                                Text("Tap CREATE SQUAD above to register your team or connect in Global Recruitment Chat.", color = appColors.textSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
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
                    items(filteredTeams, key = { it.id }) { team ->
                        val roster = teamMembers.filter { it.teamId == team.id }
                        val currentCount = roster.size.coerceAtLeast(1)
                        val maxCount = 4
                        val openSlots = (maxCount - currentCount).coerceAtLeast(0)
                        val post = squadRecruitmentPosts.firstOrNull { it.teamId == team.id }
                        val isPausedListing = post?.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true)
                        val teamMode = post?.gameMode?.ifBlank { null } ?: customTeamModes[team.id] ?: "BR Squad"
                        val teamPreferredRank = post?.preferredRank?.ifBlank { null } ?: "Any"
                        val teamType = customTeamTypes[team.id] ?: "Tournament Squad"
                        val requiredRoles = post?.neededRolesList?.takeIf { it.isNotEmpty() }
                            ?: customTeamRoles[team.id]
                            ?: if (selectedRoleFilter == "All Roles") {
                                listOf("Assault", "Rush", "Sniper", "IGL")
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
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(team.id, team.name),
                                            teamId = team.id,
                                            teamName = team.name,
                                            teamTag = team.tag,
                                            sizeDp = 48.dp
                                        )
                                        Column {
                                            Text(
                                                text = "${team.name} [${team.tag}]",
                                                fontWeight = FontWeight.Black,
                                                color = appColors.textPrimary,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Leader: ${team.leaderIgn.ifBlank { "Verified Captain" }} • $teamMode",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    // Recruitment Status & Slots Badge
                                    Column(horizontalAlignment = Alignment.End) {
                                        val statusLabel = when {
                                            isPausedListing -> "PAUSED"
                                            openSlots > 0 -> "OPEN"
                                            else -> "FULL"
                                        }
                                        val statusColor = when {
                                            isPausedListing -> BooyahGold
                                            openSlots > 0 -> StatusSuccess
                                            else -> appColors.textSecondary
                                        }
                                        Surface(
                                            color = statusColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = statusLabel,
                                                color = statusColor,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 9.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "$currentCount/$maxCount Slots",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                // Required Roles, Preferred Rank & Playstyle Tags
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
                                            text = "Rank: $teamPreferredRank",
                                            color = BooyahGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    Surface(
                                        color = appColors.background,
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = teamType,
                                            color = appColors.textSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    requiredRoles.forEach { r ->
                                        Surface(
                                            color = appColors.primaryAction.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Need: $r",
                                                color = appColors.primaryAction,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (myCardLatestReq != null && !alreadyMemberOfCardTeam) {
                                        val reqStatusLabel = "Application: ${myCardLatestReq.normalizedStatusLabel}"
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
                                                text = reqStatusLabel,
                                                color = reqColor,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = appColors.divider)

                                // Action Buttons: View Team + Request to Join / Withdraw
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { selectedTeamForInspection = team },
                                        border = BorderStroke(1.dp, appColors.border),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("VIEW TEAM", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp)
                                    }
                                    if (myCardPendingReq != null && !alreadyMemberOfCardTeam) {
                                        OutlinedButton(
                                            onClick = {
                                                onCancelTeamJoinRequest(myCardPendingReq.id) { ok, _ ->
                                                    if (ok) requestedTeamIds.remove(team.id)
                                                }
                                            },
                                            border = BorderStroke(1.dp, StatusError),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("WITHDRAW REQUEST", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 10.sp)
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
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = when {
                                                    alreadyMemberOfCardTeam -> "YOUR SQUAD"
                                                    isPausedListing -> "RECRUITMENT PAUSED"
                                                    openSlots <= 0 -> "ROSTER FULL"
                                                    hasRequestedCard -> "REQUEST PENDING"
                                                    else -> "REQUEST TO JOIN"
                                                },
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
 * PHASE 8: ESPORTS CHAMPIONSHIPS FLAGSHIP EXPERIENCE (8 Complete Sections)
 */
@Composable
private fun ChampionshipDetailsFullScreen(
    tournament: TournamentEntity,
    matches: List<TournamentMatchEntity>,
    registrations: List<RegistrationEntity>,
    teams: List<TeamEntity>,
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
    var selectedMatchFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    val participantCount = maxOf(registrations.size, teams.size, tournament.registeredSlots)
    val tabs = listOf(
        "1. Overview",
        "2. Participating Teams ($participantCount)",
        "3. Stages",
        "4. Match Schedule (${matches.size.coerceAtLeast(1)})",
        "5. Standings (${results.size})",
        "6. Results",
        "7. Prize Pool",
        "8. Rules"
    )
    val prizePreview = remember(tournament) { MatchRewardCalculator.buildPrizePreview(tournament) }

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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tournament.name, fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${tournament.mode} • ${tournament.mapName} • Official Esports Championship", color = appColors.primaryAction, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                    // 1. OVERVIEW
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column {
                                if (SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl).isNotBlank()) {
                                    RevoraNetworkImage(
                                        rawUrlOrPath = tournament.bannerUrl,
                                        contentDescription = tournament.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                    )
                                }
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("CHAMPIONSHIP OVERVIEW", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                    if (tournament.description.isNotBlank()) {
                                        Text(tournament.description, color = appColors.textSecondary, fontSize = 12.sp)
                                    }
                                    HorizontalDivider(color = appColors.divider)
                                    Text("Total Prize Pool: ${(tournament.prizePool * 10).toInt()} AC (${prizePreview.formattedTotalPrizePool})", fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 13.sp)
                                    Text("Entry Fee: ${if (tournament.entryFee <= 0.0) "FREE" else "${(tournament.entryFee * 10).toInt()} AC (₹${tournament.entryFee.toInt()})"}", color = appColors.textPrimary, fontSize = 12.sp)
                                    Text("Per-Kill Bounty: ${prizePreview.perKillSummaryText.ifBlank { "${(tournament.rewardPerKill * 10).toInt()} AC" }}", color = appColors.textPrimary, fontSize = 12.sp)
                                    Text("Participating Teams: ${tournament.registeredSlots} / ${tournament.maxSlots}", color = appColors.textSecondary, fontSize = 12.sp)
                                    Text("Start Time (IST): ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)}", color = appColors.textSecondary, fontSize = 12.sp)
                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Visual Stage Progression Diagram
                                    Text("CHAMPIONSHIP STAGE PROGRESSION", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 11.sp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf("QUALIFIERS", "SEMI-FINALS", "GRAND FINAL").forEachIndexed { idx, stage ->
                                            val isCurrentStage = (idx == 0 && tournament.status != "COMPLETED") || (idx == 2 && tournament.status == "COMPLETED")
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isCurrentStage) appColors.primaryAction.copy(alpha = 0.14f) else appColors.background)
                                                    .border(1.dp, if (isCurrentStage) appColors.primaryAction else appColors.border, RoundedCornerShape(8.dp))
                                                    .clickable { selectedTab = 2 }
                                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${idx + 1}. $stage",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (isCurrentStage) appColors.primaryAction else appColors.textSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Context-Aware Action Button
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
                                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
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
                }

                1 -> {
                    // 2. PARTICIPATING TEAMS
                    if (registrations.isEmpty() && teams.isEmpty()) {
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
                                    Text("No Teams Registered Yet", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                    Text("Be the first squad to lock a championship slot!", color = appColors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    } else if (registrations.isNotEmpty()) {
                        items(registrations.sortedBy { it.slotNumber }, key = { it.id }) { reg ->
                            val displayTeam = reg.teamName.ifBlank { reg.playerIgn }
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(null, displayTeam),
                                            teamName = displayTeam,
                                            teamTag = displayTeam.take(3),
                                            sizeDp = 40.dp
                                        )
                                        Column {
                                            Text(displayTeam, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                            Text("Captain: ${reg.playerIgn} (UID: ${reg.playerUid})", color = appColors.textSecondary, fontSize = 11.sp)
                                        }
                                    }
                                    Surface(
                                        color = appColors.primaryAction.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "SLOT #${reg.slotNumber.coerceAtLeast(1)}",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(teams, key = { it.id }) { t ->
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(t.id, t.name),
                                            teamId = t.id,
                                            teamName = t.name,
                                            teamTag = t.tag,
                                            sizeDp = 40.dp
                                        )
                                        Column {
                                            Text("${t.name} [${t.tag}]", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                            Text("Leader: ${t.leaderIgn}", color = appColors.textSecondary, fontSize = 11.sp)
                                        }
                                    }
                                    Surface(
                                        color = appColors.primaryAction.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "VERIFIED SQUAD",
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // 3. STAGES
                    val stageItems = listOf(
                        Triple("STAGE 1: QUALIFIERS", "Open Qualifier Lobby • Top teams advance based on cumulative placement + kill points", "ACTIVE / SCHEDULED"),
                        Triple("STAGE 2: SEMI-FINALS", "Qualified contenders battle across Prime Arena & Citadel drops for Grand Final berths", "UPCOMING"),
                        Triple("STAGE 3: GRAND FINAL", "Championship Finals • Official Trophy, Placement Pool & Per-Kill Bounties", if (tournament.status == "COMPLETED") "COMPLETED" else "FINAL STAGE")
                    )
                    items(stageItems) { (title, desc, badge) ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(title, fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                    Surface(
                                        color = appColors.primaryAction.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            color = appColors.primaryAction,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(desc, color = appColors.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                3 -> {
                    // 4. MATCH SCHEDULE
                    if (matches.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Match #1: Main Event (${tournament.mapName})", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                    Text("Scheduled: ${DateTimeUtils.formatDateTimeIST(tournament.matchTimeMillis)}", color = appColors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        items(matches) { m ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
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
                                    Text(m.status, fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                4 -> {
                    // 5. STANDINGS
                    if (results.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Overall championship standings will appear here once official match results are published.",
                                    color = appColors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(results.sortedBy { it.rank }) { res ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, if (res.rank == 1) BooyahGold else appColors.border),
                                shape = RoundedCornerShape(10.dp)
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        RevoraTeamLogoImage(
                                            rawLogoUrl = SupabaseConfig.getTeamLogo(null, res.teamOrPlayerName),
                                            teamName = res.teamOrPlayerName,
                                            teamTag = res.teamOrPlayerName.take(3),
                                            sizeDp = 36.dp
                                        )
                                        Column {
                                            Text(
                                                text = "#${res.rank} ${res.teamOrPlayerName}",
                                                fontWeight = FontWeight.Bold,
                                                color = if (res.rank == 1) BooyahGold else appColors.textPrimary,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "${res.kills} Kills • ${res.totalPoints} Total Pts",
                                                color = appColors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    if (res.prizeWon > 0) {
                                        Text(
                                            text = "+${(res.prizeWon * 10).toInt()} AC",
                                            fontWeight = FontWeight.Black,
                                            color = StatusSuccess,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> {
                    // 6. RESULTS (Match-by-Match Results Selector)
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val matchOptions = listOf("All Matches") + matches.map { "Match #${it.matchNumber}" }
                            items(matchOptions.size) { idx ->
                                FilterChip(
                                    selected = selectedMatchFilterIndex == idx,
                                    onClick = { selectedMatchFilterIndex = idx },
                                    label = { Text(matchOptions[idx], fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }
                    if (results.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Verified match-by-match results and kill tallies will be published upon round completion.",
                                    color = appColors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(results.sortedBy { it.rank }) { res ->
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
                                        Text("Rank #${res.rank} — ${res.teamOrPlayerName}", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Kills: ${res.kills} • Placement: ${res.placementPoints} pts", color = appColors.textSecondary, fontSize = 11.sp)
                                    }
                                    Text("${res.totalPoints} PTS", fontWeight = FontWeight.Black, color = appColors.primaryAction, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                6 -> {
                    // 7. PRIZE DISTRIBUTION
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("OFFICIAL PRIZE POOL DISTRIBUTION", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                Text("Total Pool: ${prizePreview.formattedTotalPrizePool}", fontWeight = FontWeight.Bold, color = appColors.primaryAction, fontSize = 13.sp)
                                HorizontalDivider(color = appColors.divider)
                                prizePreview.placementItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.label, fontWeight = FontWeight.SemiBold, color = appColors.textPrimary, fontSize = 12.sp)
                                        Text("${item.amountAc} AC (${item.formattedInr})", fontWeight = FontWeight.Bold, color = BooyahGold, fontSize = 12.sp)
                                    }
                                }
                                HorizontalDivider(color = appColors.divider)
                                Text("Per-Kill Bounty: ${prizePreview.perKillSummaryText.ifBlank { prizePreview.formattedPerKill }}", fontWeight = FontWeight.SemiBold, color = StatusSuccess, fontSize = 12.sp)
                            }
                        }
                    }
                }

                7 -> {
                    // 8. RULES
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("CHAMPIONSHIP RULES & FAIR PLAY", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 13.sp)
                                HorizontalDivider(color = appColors.divider)
                                Text(tournament.rules.ifBlank { "1. Gun Attributes OFF.\n2. Emulators/PC prohibited.\n3. Official points table applies." }, color = appColors.textSecondary, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("REFUND & CANCELLATION POLICY", fontWeight = FontWeight.Black, color = appColors.textPrimary, fontSize = 12.sp)
                                Text(tournament.refundPolicy, color = appColors.textSecondary, fontSize = 11.sp)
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
            categorizeTournamentStatusV21(t.status) != "CANCELLED" &&
                (t.mode.equals(modeName, ignoreCase = true) ||
                    t.format.contains(modeName, ignoreCase = true) ||
                    t.name.contains(modeName, ignoreCase = true) ||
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
