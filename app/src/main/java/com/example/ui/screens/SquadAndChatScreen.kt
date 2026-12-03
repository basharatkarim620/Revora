package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ChatMessageEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.RevoraAvatarImage
import com.example.ui.components.RevoraTeamLogoImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.PublicPlayerProfileDialog
import com.example.ui.components.RevoraLogoMark
import com.example.ui.components.RevoraNetworkImage
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RevoraIcons
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.ui.viewmodel.ChatNavigationDestination
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DirectoryPlayerPreview(
    val userId: String = "",
    val ign: String,
    val uid: String,
    val preferredMode: String,
    val squadName: String,
    val roleLabel: String,
    val avatarUrl: String? = null
)

data class DirectConversationSummary(
    val peerIgn: String,
    val peerUserId: String,
    val peerAvatarUrl: String?,
    val peerUid: String,
    val channelId: String,
    val lastMessageText: String,
    val lastMessageTimestamp: Long,
    val lastSenderIsMe: Boolean,
    val unreadCount: Int
)

@Composable
fun SquadAndChatScreen(viewModel: ArenaXViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()
    val allTeams by viewModel.allTeams.collectAsState()
    val allTeamMembers by viewModel.allTeamMembers.collectAsState()
    val allTournaments by viewModel.allTournaments.collectAsState()
    val activeTeamId by viewModel.activeTeamId.collectAsState()
    val teamMembers by viewModel.currentTeamMembers.collectAsState()
    val teamMessages by viewModel.currentTeamMessages.collectAsState()
    val globalMessages by viewModel.globalChatMessages.collectAsState()
    val allSquadMessages by viewModel.allSquadMessages.collectAsState()
    val allDirectMessages by viewModel.allDirectMessages.collectAsState()
    val userTickets by viewModel.userTickets.collectAsState()
    val selectedTicketId by viewModel.selectedTicketId.collectAsState()
    val ticketMessages by viewModel.currentTicketMessages.collectAsState()
    val chatInitialSubTab by viewModel.chatInitialSubTab.collectAsState()

    val chatDestination by viewModel.chatDestination.collectAsState()
    val activeDirectPeerIgn by viewModel.activeDirectPeerIgn.collectAsState()
    val activeDirectPeerUserId by viewModel.activeDirectPeerUserId.collectAsState()
    val showFriendRequestsModal by viewModel.showFriendRequestsDialog.collectAsState()

    val chatSearchQuery by viewModel.chatSearchQuery.collectAsState()
    val isSearchingChatPlayers by viewModel.isSearchingChatPlayers.collectAsState()
    val chatSearchError by viewModel.chatSearchError.collectAsState()
    val remoteSearchedPlayers by viewModel.remoteSearchedPlayers.collectAsState()

    val sendingChatMessageIds by viewModel.sendingChatMessageIds.collectAsState()
    val pendingChatMessages by viewModel.pendingChatMessages.collectAsState()
    val failedChatMessages by viewModel.failedChatMessages.collectAsState()
    val chatImageUploadStates by viewModel.chatImageUploadStates.collectAsState()
    val remoteFriendRequests by viewModel.friendRequests.collectAsState()
    val selectedChatImageViewUrl by viewModel.selectedChatImageViewUrl.collectAsState()
    val inspectedPublicProfileUserId by viewModel.inspectedPublicProfileUserId.collectAsState()
    val inspectedPublicProfile by viewModel.inspectedPublicProfile.collectAsState()
    val isLoadingPublicProfile by viewModel.isLoadingPublicProfile.collectAsState()
    val publicProfileError by viewModel.publicProfileError.collectAsState()
    val inspectedSquadForDetails by viewModel.inspectedSquadForDetails.collectAsState()
    val isLoadingSquadDetails by viewModel.isLoadingSquadDetails.collectAsState()
    val isUploadingImage by viewModel.isUploadingImage.collectAsState()
    val revoraAiMessages by viewModel.revoraAiMessages.collectAsState()
    val isRevoraAiLoading by viewModel.isRevoraAiLoading.collectAsState()
    val revoraAiLanguage by viewModel.revoraAiLanguage.collectAsState()
    val revoraAiConnectionState by viewModel.revoraAiConnectionState.collectAsState()
    val revoraAiError by viewModel.revoraAiError.collectAsState()
    val context = LocalContext.current

    var chatInput by rememberSaveable { mutableStateOf("") }
    var ticketReplyInput by rememberSaveable { mutableStateOf("") }
    var revoraAiInput by rememberSaveable { mutableStateOf("") }

    val localSentFriendRequests = remember { mutableStateListOf<String>() }
    val localAcceptedFriends = remember { mutableStateListOf<String>() }
    val blockedPlayers = remember { mutableStateListOf<String>() }
    val blockedByMeMap by SupabaseConfig.blockedUsersByMe.collectAsState()
    val blockedByPeerSet by SupabaseConfig.usersWhoBlockedMe.collectAsState()
    val notificationPrefs by SupabaseConfig.notificationPreferences.collectAsState()
    val persistentSeenMap by SupabaseConfig.conversationLastReadEpoch.collectAsState()
    val lastReadByPeer = remember { mutableStateMapOf<String, Long>() }
    val lastReadBySquad = remember { mutableStateMapOf<String, Long>() }
    var lastReadGlobalTimestamp by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(blockedByMeMap) {
        blockedByMeMap.forEach { ign ->
            if (ign.isNotBlank() && blockedPlayers.none { it.equals(ign, ignoreCase = true) }) {
                blockedPlayers.add(ign)
            }
        }
    }

    var previousRemotePendingPeers by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(remoteFriendRequests, blockedByMeMap, currentUser?.id, currentUser?.freeFireIgn) {
        val meId = currentUser?.id.orEmpty()
        val meIgn = currentUser?.freeFireIgn.orEmpty()
        val currentPendingPeers = mutableSetOf<String>()
        val settledNonPendingPeers = mutableSetOf<String>()
        val explicitFriendPeers = mutableSetOf<String>()

        remoteFriendRequests.forEach { req ->
            val isSenderMe = (meId.isNotBlank() && req.effectiveSenderId.equals(meId, ignoreCase = true)) ||
                (meIgn.isNotBlank() && req.senderIgn.equals(meIgn, ignoreCase = true))
            val peerIgn = (if (isSenderMe) req.recipientIgn else req.senderIgn).orEmpty().trim()
            val peerId = (if (isSenderMe) req.effectiveRecipientId else req.effectiveSenderId).trim()
            if (req.status.equals("PENDING", ignoreCase = true)) {
                if (peerIgn.isNotBlank()) currentPendingPeers.add(peerIgn.lowercase())
                if (peerId.isNotBlank()) currentPendingPeers.add(peerId.lowercase())
            } else {
                if (peerIgn.isNotBlank()) settledNonPendingPeers.add(peerIgn.lowercase())
                if (peerId.isNotBlank()) settledNonPendingPeers.add(peerId.lowercase())
                if (req.status.equals("ACCEPTED", ignoreCase = true)) {
                    if (peerIgn.isNotBlank()) explicitFriendPeers.add(peerIgn.lowercase())
                    if (peerId.isNotBlank()) explicitFriendPeers.add(peerId.lowercase())
                }
            }
        }

        val removedFromRemotePending = previousRemotePendingPeers - currentPendingPeers
        localSentFriendRequests.removeAll { localEntry ->
            val key = localEntry.trim().lowercase()
            key in settledNonPendingPeers || key in removedFromRemotePending
        }
        localAcceptedFriends.removeAll { localEntry ->
            val key = localEntry.trim().lowercase()
            key in settledNonPendingPeers && key !in explicitFriendPeers
        }
        val remoteBlockedKeys = remoteFriendRequests
            .filter { it.status.equals("BLOCKED", ignoreCase = true) }
            .flatMap { listOfNotNull(it.senderIgn, it.recipientIgn, it.effectiveSenderId, it.effectiveRecipientId) }
            .map { it.trim().lowercase() }
            .toSet()
        val blockedByMeKeys = blockedByMeMap.map { it.trim().lowercase() }.toSet()
        blockedPlayers.removeAll { localBlocked ->
            val key = localBlocked.trim().lowercase()
            key !in blockedByMeKeys && key !in remoteBlockedKeys && key in settledNonPendingPeers
        }
        previousRemotePendingPeers = currentPendingPeers
    }

    val density = LocalDensity.current
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val appColors = LocalAppColors.current

    LaunchedEffect(currentUser?.id) {
        if (!currentUser?.id.isNullOrBlank()) {
            viewModel.syncFriendRequests()
        }
    }

    // Sync chatInitialSubTab = 1 (Support Desk) with chatDestination if triggered externally
    LaunchedEffect(chatInitialSubTab) {
        if (chatInitialSubTab == 1 && chatDestination == ChatNavigationDestination.CHAT_INDEX) {
            viewModel.navigateToChatDestination(ChatNavigationDestination.SUPPORT_DESK)
        }
    }

    // Debounced remote player search when inside CHAT_SEARCH
    LaunchedEffect(chatDestination, chatSearchQuery) {
        if (chatDestination == ChatNavigationDestination.CHAT_SEARCH) {
            delay(300L)
            viewModel.executeChatPlayerSearch(chatSearchQuery)
        }
    }

    // Mark messages as read persistently when viewing a conversation
    LaunchedEffect(chatDestination, globalMessages.size) {
        if (chatDestination == ChatNavigationDestination.GLOBAL_CHAT) {
            val latestTs = globalMessages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            lastReadGlobalTimestamp = maxOf(lastReadGlobalTimestamp, latestTs)
            SupabaseConfig.markConversationSeen("GLOBAL_global_community", latestTs, context)
            SupabaseConfig.markConversationSeen("global::global", latestTs, context)
            viewModel.markConversationSeen("GLOBAL", "global_community", globalMessages.lastOrNull()?.id, context, latestTs)
        }
    }

    LaunchedEffect(chatDestination, activeDirectPeerIgn, teamMessages.size, allDirectMessages.size) {
        if (chatDestination == ChatNavigationDestination.PERSONAL_CONVERSATION && activeDirectPeerIgn.isNotBlank()) {
            val latestTs = maxOf(
                teamMessages.maxOfOrNull { it.timestamp } ?: 0L,
                System.currentTimeMillis()
            )
            val peerKey = activeDirectPeerIgn.lowercase()
            lastReadByPeer[peerKey] = latestTs
            SupabaseConfig.markConversationSeen("PEER_$peerKey", latestTs, context)
            val activeCh = viewModel.resolveActiveChatChannel().second
            if (activeCh.isNotBlank()) {
                SupabaseConfig.markConversationSeen("DIRECT_${activeCh.lowercase()}", latestTs, context)
                SupabaseConfig.markConversationSeen("direct::${activeCh.lowercase()}", latestTs, context)
                viewModel.markConversationSeen("DIRECT", activeCh, teamMessages.lastOrNull()?.id, context, latestTs)
            }
        }
    }

    LaunchedEffect(chatDestination, activeTeamId, teamMessages.size) {
        if (chatDestination == ChatNavigationDestination.SQUAD_CONVERSATION && activeTeamId.isNotBlank()) {
            val latestTs = maxOf(
                teamMessages.maxOfOrNull { it.timestamp } ?: 0L,
                System.currentTimeMillis()
            )
            lastReadBySquad[activeTeamId] = latestTs
            SupabaseConfig.markConversationSeen("TEAM_${activeTeamId.lowercase()}", latestTs, context)
            SupabaseConfig.markConversationSeen("team::${activeTeamId.lowercase()}", latestTs, context)
            viewModel.markConversationSeen("TEAM", activeTeamId, teamMessages.lastOrNull()?.id, context, latestTs)
        }
    }

    // Intercept Back press whenever inside any sub-screen of Chat or Friend Requests modal
    BackHandler(
        enabled = chatDestination != ChatNavigationDestination.CHAT_INDEX || showFriendRequestsModal
    ) {
        viewModel.navigateBackInChat()
    }

    // Authorized squads for the logged-in user (strictly teams user leads or is a member of)
    val authorizedUserTeams = remember(allTeams, allTeamMembers, currentUser) {
        val uid = currentUser?.id.orEmpty()
        val userFfUid = currentUser?.freeFireUid.orEmpty()
        if (uid.isBlank()) {
            emptyList()
        } else {
            val memberTeamIds = allTeamMembers.filter { member ->
                member.userId == uid ||
                    (userFfUid.isNotBlank() && member.uid.equals(userFfUid, ignoreCase = true))
            }.map { it.teamId }.toSet()
            allTeams.filter { team ->
                team.leaderUserId == uid || team.id in memberTeamIds
            }
        }
    }

    val activeTeam = remember(authorizedUserTeams, activeTeamId) {
        authorizedUserTeams.find { it.id == activeTeamId } ?: authorizedUserTeams.firstOrNull()
    }

    // Build directory of real known players from local Room + remote Supabase search
    // Deduplicate strictly by canonical userId (when non-blank) so changing Free Fire IGN never creates duplicate entries
    val knownPlayers = remember(
        allTeams,
        allTeamMembers,
        allTournaments,
        teamMessages,
        globalMessages,
        allDirectMessages,
        remoteSearchedPlayers,
        currentUser
    ) {
        val currentIgn = currentUser?.freeFireIgn.orEmpty()
        val currentUid = currentUser?.id.orEmpty()
        val byCanonicalKey = linkedMapOf<String, DirectoryPlayerPreview>()
        val ignToCanonicalKey = mutableMapOf<String, String>()

        fun putPlayer(preview: DirectoryPlayerPreview, overwrite: Boolean) {
            val cleanIgn = preview.ign.trim()
            val cleanUserId = preview.userId.trim()
            if (cleanIgn.isBlank()) return
            if (currentIgn.isNotBlank() && cleanIgn.equals(currentIgn, ignoreCase = true)) return
            if (currentUid.isNotBlank() && cleanUserId.equals(currentUid, ignoreCase = true)) return

            val canonicalKey = if (cleanUserId.isNotBlank()) {
                "uid:${cleanUserId.lowercase()}"
            } else {
                ignToCanonicalKey[cleanIgn.lowercase()] ?: "ign:${cleanIgn.lowercase()}"
            }

            // If we previously stored an entry by ign and now have its authoritative userId, migrate it
            val priorIgnKey = "ign:${cleanIgn.lowercase()}"
            if (canonicalKey.startsWith("uid:") && byCanonicalKey.containsKey(priorIgnKey)) {
                byCanonicalKey.remove(priorIgnKey)
            }

            if (overwrite || !byCanonicalKey.containsKey(canonicalKey)) {
                byCanonicalKey[canonicalKey] = preview
                ignToCanonicalKey[cleanIgn.lowercase()] = canonicalKey
            }
        }

        // 1. Authoritative remote users table results (highest priority for current IGN)
        remoteSearchedPlayers.forEach { user ->
            val ign = user.freeFireIgn.trim().ifBlank { user.username.trim() }
            if (ign.isNotBlank()) {
                putPlayer(
                    DirectoryPlayerPreview(
                        userId = user.id,
                        ign = ign,
                        uid = user.freeFireUid.ifBlank { "Verified" },
                        preferredMode = user.preferredMode.ifBlank { "SQUAD" },
                        squadName = user.teamName.ifBlank { "Independent" },
                        roleLabel = user.role.ifBlank { "PLAYER" },
                        avatarUrl = user.avatarUrl?.takeIf { it.isNotBlank() }
                            ?: SupabaseConfig.getUserAvatar(user.id, ign)
                    ),
                    overwrite = true
                )
            }
        }

        // 2. Squad members
        allTeamMembers.forEach { member ->
            val ign = member.ign.trim()
            if (ign.isNotBlank()) {
                val team = allTeams.find { it.id == member.teamId }
                putPlayer(
                    DirectoryPlayerPreview(
                        userId = member.userId,
                        ign = ign,
                        uid = member.uid.ifBlank { "Verified" },
                        preferredMode = "SQUAD",
                        squadName = team?.name ?: "Independent",
                        roleLabel = member.role,
                        avatarUrl = SupabaseConfig.getUserAvatar(member.userId, ign)
                    ),
                    overwrite = false
                )
            }
        }

        // 3. Squad leaders
        allTeams.forEach { team ->
            val ign = team.leaderIgn.trim()
            if (ign.isNotBlank()) {
                putPlayer(
                    DirectoryPlayerPreview(
                        userId = team.leaderUserId,
                        ign = ign,
                        uid = "Leader",
                        preferredMode = "SQUAD",
                        squadName = team.name,
                        roleLabel = "LEADER",
                        avatarUrl = SupabaseConfig.getUserAvatar(team.leaderUserId, ign)
                    ),
                    overwrite = false
                )
            }
        }

        // 4. Recent chat senders (only if userId/ign not already registered from authoritative profile/squad)
        (globalMessages + teamMessages + allDirectMessages)
            .sortedByDescending { it.timestamp }
            .forEach { msg ->
                val ign = msg.senderName.trim()
                if (!msg.isSystemMessage && ign.isNotBlank()) {
                    putPlayer(
                        DirectoryPlayerPreview(
                            userId = msg.senderId,
                            ign = ign,
                            uid = "Verified Player",
                            preferredMode = "SQUAD",
                            squadName = "Revora Community",
                            roleLabel = msg.senderRole,
                            avatarUrl = SupabaseConfig.getUserAvatar(msg.senderId, ign)
                        ),
                        overwrite = false
                    )
                }
            }

        byCanonicalKey.values.toList()
    }

    // Build real 1-to-1 Personal Conversation summaries
    val selfId = currentUser?.id.orEmpty()
    val selfIgn = currentUser?.freeFireIgn.orEmpty()
    val selfKey = selfIgn.ifBlank { selfId }

    val sentFriendRequests = remember(remoteFriendRequests, localSentFriendRequests.toList(), knownPlayers, selfId, selfIgn) {
        val remotePendingNames = remoteFriendRequests
            .filter { it.status.equals("PENDING", ignoreCase = true) }
            .mapNotNull { req ->
                val isSenderMe = req.effectiveSenderId.equals(selfId, ignoreCase = true) ||
                    (selfIgn.isNotBlank() && req.senderIgn.equals(selfIgn, ignoreCase = true))
                val otherId = if (isSenderMe) req.effectiveRecipientId else req.effectiveSenderId
                val otherIgn = if (isSenderMe) req.recipientIgn else req.senderIgn
                otherIgn?.takeIf { it.isNotBlank() }
                    ?: knownPlayers.firstOrNull { it.userId.equals(otherId, ignoreCase = true) }?.ign
                    ?: otherId.takeIf { it.isNotBlank() }
            }
        (remotePendingNames + localSentFriendRequests).distinctBy { it.lowercase() }
    }

    val acceptedFriends = remember(remoteFriendRequests, localAcceptedFriends.toList(), knownPlayers, selfId, selfIgn) {
        val remoteAcceptedNames = remoteFriendRequests
            .filter { it.status.equals("ACCEPTED", ignoreCase = true) }
            .mapNotNull { req ->
                val isSenderMe = req.effectiveSenderId.equals(selfId, ignoreCase = true) ||
                    (selfIgn.isNotBlank() && req.senderIgn.equals(selfIgn, ignoreCase = true))
                val otherId = if (isSenderMe) req.effectiveRecipientId else req.effectiveSenderId
                val otherIgn = if (isSenderMe) req.recipientIgn else req.senderIgn
                otherIgn?.takeIf { it.isNotBlank() }
                    ?: knownPlayers.firstOrNull { it.userId.equals(otherId, ignoreCase = true) }?.ign
                    ?: otherId.takeIf { it.isNotBlank() }
            }
        (remoteAcceptedNames + localAcceptedFriends).distinctBy { it.lowercase() }
    }

    val directConversations = remember(
        allDirectMessages,
        acceptedFriends,
        knownPlayers,
        selfId,
        selfIgn,
        blockedPlayers.toList(),
        lastReadByPeer.toMap(),
        persistentSeenMap
    ) {
        val groupedByChannel = allDirectMessages
            .filter { it.channelType.equals("DIRECT", ignoreCase = true) }
            .groupBy { it.channelId }

        val summariesByPeer = linkedMapOf<String, DirectConversationSummary>()

        groupedByChannel.forEach { (channelId, msgs) ->
            val sortedMsgs = msgs.sortedBy { it.timestamp }
            val lastMsg = sortedMsgs.lastOrNull() ?: return@forEach

            val otherMsgSender = sortedMsgs.lastOrNull { msg ->
                (selfId.isBlank() || msg.senderId != selfId) &&
                    (selfIgn.isBlank() || !msg.senderName.equals(selfIgn, ignoreCase = true))
            }
            val parsedPeerToken = SupabaseConfig.extractPeerFromDirectChannel(
                channelId = channelId,
                currentUserId = selfId,
                currentUserIgn = selfIgn
            )

            val knownPeer = knownPlayers.firstOrNull { p ->
                (otherMsgSender != null && p.ign.equals(otherMsgSender.senderName, ignoreCase = true)) ||
                    (parsedPeerToken.isNotBlank() && (
                        p.ign.equals(parsedPeerToken, ignoreCase = true) ||
                            p.userId.equals(parsedPeerToken, ignoreCase = true)
                        ))
            }

            val peerIgn = when {
                otherMsgSender != null && otherMsgSender.senderName.isNotBlank() -> otherMsgSender.senderName.trim()
                knownPeer != null -> knownPeer.ign
                parsedPeerToken.isNotBlank() -> parsedPeerToken
                else -> ""
            }
            if (peerIgn.isBlank()) return@forEach
            // Requirement 3: Preserve existing chat history even when a user is blocked.

            val peerKey = peerIgn.lowercase()
            val persistedPeerRead = maxOf(
                persistentSeenMap["peer_$peerKey"] ?: 0L,
                persistentSeenMap["direct_${channelId.lowercase()}"] ?: 0L,
                persistentSeenMap["direct::${channelId.lowercase()}"] ?: 0L
            )
            val lastReadTs = maxOf(lastReadByPeer[peerKey] ?: 0L, persistedPeerRead)
            val unreadCount = sortedMsgs.count { msg ->
                val isFromMe = (selfId.isNotBlank() && msg.senderId == selfId) ||
                    (selfIgn.isNotBlank() && msg.senderName.equals(selfIgn, ignoreCase = true))
                !msg.isDeleted && !isFromMe && msg.timestamp > lastReadTs
            }
            val lastSenderIsMe = (selfId.isNotBlank() && lastMsg.senderId == selfId) ||
                (selfIgn.isNotBlank() && lastMsg.senderName.equals(selfIgn, ignoreCase = true))

            val peerUserId = otherMsgSender?.senderId ?: knownPeer?.userId.orEmpty()
            val peerAvatar = knownPeer?.avatarUrl ?: SupabaseConfig.getUserAvatar(peerUserId, peerIgn)
            val previewText = if (lastMsg.isDeleted) {
                if (lastMsg.message.contains("admin", ignoreCase = true) || lastMsg.message.contains("moderator", ignoreCase = true)) {
                    "This message was deleted by the admin."
                } else {
                    "This message was deleted by the user."
                }
            } else {
                lastMsg.message
            }

            summariesByPeer[peerKey] = DirectConversationSummary(
                peerIgn = peerIgn,
                peerUserId = peerUserId,
                peerAvatarUrl = peerAvatar,
                peerUid = knownPeer?.uid ?: "Verified",
                channelId = channelId,
                lastMessageText = previewText,
                lastMessageTimestamp = lastMsg.timestamp,
                lastSenderIsMe = lastSenderIsMe,
                unreadCount = unreadCount
            )
        }

        // Also include accepted friends who do not have messages yet
        acceptedFriends.forEach { friendIgn ->
            val cleanIgn = friendIgn.trim()
            val key = cleanIgn.lowercase()
            if (cleanIgn.isNotBlank() &&
                !summariesByPeer.containsKey(key) &&
                blockedPlayers.none { it.equals(cleanIgn, ignoreCase = true) }
            ) {
                val knownPeer = knownPlayers.firstOrNull { it.ign.equals(cleanIgn, ignoreCase = true) }
                val chId = SupabaseConfig.buildDirectChannelId(selfKey, cleanIgn)
                summariesByPeer[key] = DirectConversationSummary(
                    peerIgn = cleanIgn,
                    peerUserId = knownPeer?.userId.orEmpty(),
                    peerAvatarUrl = knownPeer?.avatarUrl ?: SupabaseConfig.getUserAvatar(knownPeer?.userId, cleanIgn),
                    peerUid = knownPeer?.uid ?: "Friend",
                    channelId = chId,
                    lastMessageText = "Tap to start chatting",
                    lastMessageTimestamp = 0L,
                    lastSenderIsMe = false,
                    unreadCount = 0
                )
            }
        }

        summariesByPeer.values.sortedWith(
            compareByDescending<DirectConversationSummary> { it.lastMessageTimestamp > 0L }
                .thenByDescending { it.lastMessageTimestamp }
                .thenBy { it.peerIgn.lowercase() }
        )
    }

    // Calculate real unread counts for the 3 primary Chat Index cards
    val unreadGlobalCount = remember(globalMessages, lastReadGlobalTimestamp, persistentSeenMap, selfId, selfIgn) {
        val effectiveReadTs = maxOf(
            lastReadGlobalTimestamp,
            persistentSeenMap["global_global_community"] ?: 0L,
            persistentSeenMap["global::global"] ?: 0L,
            persistentSeenMap["global::global_community"] ?: 0L
        )
        if (effectiveReadTs <= 0L) 0
        else globalMessages.count { msg ->
            val isFromMe = (selfId.isNotBlank() && msg.senderId == selfId) ||
                (selfIgn.isNotBlank() && msg.senderName.equals(selfIgn, ignoreCase = true))
            !msg.isDeleted && !isFromMe && msg.timestamp > effectiveReadTs
        }
    }

    val unreadPersonalCount = remember(directConversations) {
        directConversations.sumOf { it.unreadCount }
    }

    val unreadSquadCountByTeam = remember(authorizedUserTeams, allSquadMessages, lastReadBySquad.toMap(), persistentSeenMap, selfId, selfIgn) {
        authorizedUserTeams.associate { team ->
            val lastRead = maxOf(
                lastReadBySquad[team.id] ?: 0L,
                persistentSeenMap["team_${team.id.lowercase()}"] ?: 0L,
                persistentSeenMap["team::${team.id.lowercase()}"] ?: 0L
            )
            val count = allSquadMessages.count { msg ->
                msg.channelType.equals("TEAM", ignoreCase = true) &&
                    msg.channelId == team.id &&
                    !msg.isDeleted &&
                    !((selfId.isNotBlank() && msg.senderId == selfId) ||
                        (selfIgn.isNotBlank() && msg.senderName.equals(selfIgn, ignoreCase = true))) &&
                    msg.timestamp > lastRead
            }
            team.id to count
        }
    }

    val totalUnreadSquadCount = remember(unreadSquadCountByTeam) {
        unreadSquadCountByTeam.values.sum()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_root_surface"),
        color = appColors.background
    ) {
        when (chatDestination) {
            ChatNavigationDestination.CHAT_INDEX -> {
                ChatIndexScreen(
                    unreadGlobalCount = unreadGlobalCount,
                    unreadPersonalCount = unreadPersonalCount,
                    unreadSquadCount = totalUnreadSquadCount,
                    pendingFriendRequestsCount = sentFriendRequests.size,
                    onOpenSearch = { viewModel.openChatSearch() },
                    onOpenFriendRequests = { viewModel.showFriendRequestsDialog.value = true },
                    onOpenGlobalChat = {
                        val latestTs = globalMessages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
                        lastReadGlobalTimestamp = latestTs
                        SupabaseConfig.markConversationSeen("GLOBAL_global_community", latestTs, context)
                        SupabaseConfig.markConversationSeen("global::global", latestTs, context)
                        viewModel.markConversationSeen("GLOBAL", "global_community", globalMessages.lastOrNull()?.id, context, latestTs)
                        viewModel.openGlobalChat()
                    },
                    onOpenPersonalChat = { viewModel.openPersonalChatList() },
                    onOpenSquadChat = { viewModel.openSquadChatList() },
                    onOpenRevoraAi = { viewModel.openRevoraAiChat() }
                )
            }

            ChatNavigationDestination.GLOBAL_CHAT -> {
                val activeFailedForGlobal = remember(failedChatMessages, pendingChatMessages) {
                    (pendingChatMessages.values + failedChatMessages.values)
                        .distinctBy { it.id }
                        .filter {
                            it.channelType == "GLOBAL" && it.channelId == "global_community"
                        }
                }
                val isAdmin = currentUser?.let { it.role == "ADMIN" || it.role == "SUPER_ADMIN" || it.role == "ORGANIZER" } ?: false
                val isGlobalMuted = notificationPrefs.globalChatMuted
                val leaderTeamForInvite = remember(allTeams, selfId) {
                    allTeams.firstOrNull { selfId.isNotBlank() && it.leaderUserId.equals(selfId, ignoreCase = true) }
                }
                GlobalChatFullScreen(
                    currentUserId = selfId,
                    currentUserIgn = selfIgn,
                    isAdminUser = isAdmin,
                    isGlobalChatMuted = isGlobalMuted,
                    messages = globalMessages,
                    failedMessages = activeFailedForGlobal,
                    sendingMessageIds = sendingChatMessageIds,
                    imageUploadStates = chatImageUploadStates,
                    blockedPlayers = blockedPlayers,
                    textInput = chatInput,
                    onTextInputChange = { chatInput = it },
                    onSendMessage = { text ->
                        if (viewModel.sendTeamMessage(text)) {
                            chatInput = ""
                            true
                        } else {
                            false
                        }
                    },
                    onSendImageMessage = { uri ->
                        viewModel.sendChatImageMessage(context, uri)
                    },
                    canShareSquadInvite = leaderTeamForInvite != null,
                    onShareSquadInvite = {
                        leaderTeamForInvite?.let { team ->
                            val inviteMsg = viewModel.buildSquadInvitationMessage(team)
                            viewModel.sendTeamMessage(inviteMsg)
                        }
                    },
                    onViewSquadFromInvite = { teamId ->
                        viewModel.openSquadDetails(teamId)
                    },
                    onRequestJoinSquadFromInvite = { teamId ->
                        viewModel.requestTeamJoin(teamId, "Assault", "Applying via Global Chat Squad Invitation")
                    },
                    onRetryFailedMessage = { msgId -> viewModel.retryFailedMessage(msgId) },
                    onOpenDirectConversation = { peerIgn, peerUid ->
                        viewModel.openPersonalConversation(peerIgn, peerUid)
                    },
                    onOpenPublicProfile = { uid -> viewModel.openPublicPlayerProfile(uid) },
                    onOpenImageViewer = { url -> viewModel.openChatImageViewer(url) },
                    onDeleteMessage = { msgId -> viewModel.deleteChatMessage(msgId) },
                    onAdminModerateMessage = { msgId, reason -> viewModel.adminModerateChatMessage(msgId, reason) },
                    onToggleMuteGlobalChat = { muted ->
                        viewModel.toggleGlobalChatMute(muted, context)
                    },
                    onBack = { viewModel.navigateBackInChat() },
                    isKeyboardOpen = isKeyboardOpen
                )
            }

            ChatNavigationDestination.PERSONAL_LIST -> {
                PersonalChatListFullScreen(
                    conversations = directConversations,
                    pendingFriendRequestsCount = sentFriendRequests.size,
                    onOpenConversation = { summary ->
                        lastReadByPeer[summary.peerIgn.lowercase()] = System.currentTimeMillis()
                        viewModel.openPersonalConversation(summary.peerIgn, summary.peerUserId)
                    },
                    onOpenSearch = { viewModel.openChatSearch() },
                    onOpenFriendRequests = { viewModel.showFriendRequestsDialog.value = true },
                    onBack = { viewModel.navigateBackInChat() }
                )
            }

            ChatNavigationDestination.PERSONAL_CONVERSATION -> {
                val activeDirectChannelId = remember(selfId, selfKey, activeDirectPeerUserId, activeDirectPeerIgn) {
                    when {
                        selfId.isNotBlank() && activeDirectPeerUserId.isNotBlank() &&
                            com.example.util.TournamentUtils.isValidUuid(selfId) &&
                            com.example.util.TournamentUtils.isValidUuid(activeDirectPeerUserId) ->
                            SupabaseConfig.buildDirectChannelId(selfId, activeDirectPeerUserId)
                        activeDirectPeerIgn.isNotBlank() ->
                            SupabaseConfig.buildDirectChannelId(selfKey, activeDirectPeerIgn)
                        else -> ""
                    }
                }
                val directThreadMessages = remember(teamMessages, allDirectMessages, activeDirectChannelId, selfId, selfKey, activeDirectPeerUserId, activeDirectPeerIgn) {
                    val altChannelId = if (activeDirectPeerIgn.isNotBlank()) SupabaseConfig.buildDirectChannelId(selfKey, activeDirectPeerIgn) else ""
                    val combined = (teamMessages + allDirectMessages)
                        .filter {
                            it.channelType.equals("DIRECT", ignoreCase = true) &&
                                (it.channelId == activeDirectChannelId ||
                                    (altChannelId.isNotBlank() && it.channelId == altChannelId) ||
                                    (SupabaseConfig.isAuthorizedForDirectChannel(it.channelId, selfId, selfIgn) &&
                                        SupabaseConfig.extractPeerFromDirectChannel(it.channelId, selfId, selfIgn).let { peer ->
                                            peer.equals(activeDirectPeerUserId, ignoreCase = true) ||
                                                peer.equals(activeDirectPeerIgn, ignoreCase = true)
                                        }
                                    )
                                )
                        }
                        .distinctBy { it.id }
                        .sortedBy { it.timestamp }
                    combined
                }
                val failedForDirect = remember(failedChatMessages, pendingChatMessages, activeDirectChannelId) {
                    (pendingChatMessages.values + failedChatMessages.values)
                        .distinctBy { it.id }
                        .filter {
                            it.channelType == "DIRECT" && it.channelId == activeDirectChannelId
                        }
                }
                val peerProfile = remember(knownPlayers, activeDirectPeerIgn) {
                    knownPlayers.firstOrNull { it.ign.equals(activeDirectPeerIgn, ignoreCase = true) }
                }
                val isPeerBlocked = blockedPlayers.any { it.equals(activeDirectPeerIgn, ignoreCase = true) }
                val isPeerFriend = remember(acceptedFriends, directThreadMessages, activeDirectPeerIgn, activeDirectPeerUserId, remoteFriendRequests) {
                    directThreadMessages.isNotEmpty() ||
                        acceptedFriends.any {
                            it.equals(activeDirectPeerIgn, ignoreCase = true) ||
                                (activeDirectPeerUserId.isNotBlank() && it.equals(activeDirectPeerUserId, ignoreCase = true))
                        } ||
                        viewModel.isAcceptedFriend(activeDirectPeerUserId.ifBlank { activeDirectPeerIgn }) ||
                        (activeDirectPeerUserId.isNotBlank() && viewModel.isAcceptedFriend(activeDirectPeerUserId)) ||
                        (activeDirectPeerIgn.isNotBlank() && viewModel.isAcceptedFriend(activeDirectPeerIgn)) ||
                        remoteFriendRequests.any { req ->
                            req.status.equals("ACCEPTED", ignoreCase = true) && (
                                (activeDirectPeerUserId.isNotBlank() && (req.effectiveSenderId.equals(activeDirectPeerUserId, ignoreCase = true) || req.effectiveRecipientId.equals(activeDirectPeerUserId, ignoreCase = true))) ||
                                (activeDirectPeerIgn.isNotBlank() && (req.senderIgn?.equals(activeDirectPeerIgn, ignoreCase = true) == true || req.recipientIgn?.equals(activeDirectPeerIgn, ignoreCase = true) == true))
                            )
                        }
                }

                val isAdmin = currentUser?.let { it.role == "ADMIN" || it.role == "SUPER_ADMIN" || it.role == "ORGANIZER" } ?: false
                val (resolvedPeerUserId, resolvedPeerIgn) = remember(
                    selfId,
                    selfIgn,
                    activeDirectPeerUserId,
                    activeDirectPeerIgn,
                    peerProfile,
                    directThreadMessages
                ) {
                    val msgPeer = directThreadMessages.firstOrNull { msg ->
                        (selfId.isBlank() || !msg.senderId.equals(selfId, ignoreCase = true)) &&
                            (selfIgn.isBlank() || !msg.senderName.equals(selfIgn, ignoreCase = true))
                    }
                    SupabaseConfig.resolveOtherDirectParticipant(
                        currentUserId = selfId,
                        currentUserIgn = selfIgn,
                        candidatePeerUserId = activeDirectPeerUserId.ifBlank { peerProfile?.userId.orEmpty() },
                        candidatePeerIgn = activeDirectPeerIgn,
                        messageSenderId = msgPeer?.senderId.orEmpty(),
                        messageSenderName = msgPeer?.senderName.orEmpty(),
                        channelId = directThreadMessages.firstOrNull()?.channelId.orEmpty()
                    )
                }
                val effectivePeerIgn = resolvedPeerIgn.ifBlank { activeDirectPeerIgn }
                val peerRelationship = remember(
                    selfId,
                    selfIgn,
                    resolvedPeerUserId,
                    effectivePeerIgn,
                    remoteFriendRequests,
                    blockedByMeMap,
                    blockedByPeerSet,
                    blockedPlayers.toList(),
                    localSentFriendRequests.toList(),
                    localAcceptedFriends.toList()
                ) {
                    val baseStatus = SupabaseConfig.resolveFriendRelationship(
                        currentUserId = selfId,
                        currentUserIgn = selfIgn,
                        targetUserId = resolvedPeerUserId,
                        targetIgn = effectivePeerIgn,
                        friendRequests = remoteFriendRequests
                    )
                    when {
                        baseStatus != SupabaseConfig.FriendRelationshipStatus.NONE -> baseStatus
                        blockedPlayers.any { it.equals(effectivePeerIgn, ignoreCase = true) } ->
                            SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME
                        localAcceptedFriends.any { it.equals(effectivePeerIgn, ignoreCase = true) } ->
                            SupabaseConfig.FriendRelationshipStatus.FRIENDS
                        localSentFriendRequests.any { it.equals(effectivePeerIgn, ignoreCase = true) } ->
                            SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT
                        else -> SupabaseConfig.FriendRelationshipStatus.NONE
                    }
                }
                val isPeerBlockedEffective = peerRelationship == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME ||
                    peerRelationship == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER ||
                    isPeerBlocked
                val isDirectConversationMuted = remember(resolvedPeerUserId, effectivePeerIgn, notificationPrefs) {
                    SupabaseConfig.isDirectPeerMuted(resolvedPeerUserId) ||
                        SupabaseConfig.isDirectPeerMuted(effectivePeerIgn)
                }

                val leaderTeamForDirectInvite = remember(allTeams, selfId) {
                    allTeams.firstOrNull { selfId.isNotBlank() && it.leaderUserId.equals(selfId, ignoreCase = true) }
                }

                PersonalConversationFullScreen(
                    currentUserId = selfId,
                    currentUserIgn = selfIgn,
                    isAdminUser = isAdmin,
                    peerIgn = effectivePeerIgn,
                    peerUserId = resolvedPeerUserId,
                    peerAvatarUrl = peerProfile?.avatarUrl
                        ?: SupabaseConfig.getUserAvatar(
                            resolvedPeerUserId.ifBlank { peerProfile?.userId },
                            effectivePeerIgn
                        ),
                    isPeerBlocked = isPeerBlockedEffective,
                    isPeerFriend = isPeerFriend || peerRelationship == SupabaseConfig.FriendRelationshipStatus.FRIENDS,
                    relationshipStatus = peerRelationship,
                    isConversationMuted = isDirectConversationMuted,
                    messages = directThreadMessages,
                    failedMessages = failedForDirect,
                    sendingMessageIds = sendingChatMessageIds,
                    imageUploadStates = chatImageUploadStates,
                    textInput = chatInput,
                    onTextInputChange = { chatInput = it },
                    onSendMessage = { text ->
                        if (isPeerBlockedEffective) {
                            val blockMsg = if (peerRelationship == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER) {
                                "You cannot send direct messages to this player."
                            } else {
                                "Unblock $effectivePeerIgn to send messages."
                            }
                            viewModel.postNotification(blockMsg)
                            false
                        } else if (!isPeerFriend && peerRelationship != SupabaseConfig.FriendRelationshipStatus.FRIENDS) {
                            viewModel.postNotification(com.example.data.remote.RevoraErrorHandler.MSG_NOT_FRIENDS)
                            false
                        } else if (viewModel.sendTeamMessage(text)) {
                            chatInput = ""
                            true
                        } else {
                            false
                        }
                    },
                    onSendImageMessage = { uri ->
                        viewModel.sendChatImageMessage(context, uri)
                    },
                    canShareSquadInvite = leaderTeamForDirectInvite != null && !isPeerBlockedEffective,
                    onShareSquadInvite = {
                        leaderTeamForDirectInvite?.let { team ->
                            val inviteMsg = viewModel.buildSquadInvitationMessage(team)
                            viewModel.sendTeamMessage(inviteMsg)
                        }
                    },
                    onViewSquadFromInvite = { teamId ->
                        viewModel.openSquadDetails(teamId)
                    },
                    onRequestJoinSquadFromInvite = { teamId ->
                        viewModel.requestTeamJoin(teamId, "Assault", "Applying via Personal Chat Squad Invitation")
                    },
                    onSendFriendRequestToPeer = {
                        val targetKey = resolvedPeerUserId.ifBlank { effectivePeerIgn }
                        if (localSentFriendRequests.none { it.equals(effectivePeerIgn, ignoreCase = true) }) {
                            localSentFriendRequests.add(effectivePeerIgn)
                        }
                        viewModel.sendFriendRequest(targetKey)
                    },
                    onAcceptFriendRequestFromPeer = {
                        localSentFriendRequests.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                        if (localAcceptedFriends.none { it.equals(effectivePeerIgn, ignoreCase = true) }) {
                            localAcceptedFriends.add(effectivePeerIgn)
                        }
                        val matchingReq = remoteFriendRequests.firstOrNull { req ->
                            req.status.equals("PENDING", ignoreCase = true) && (
                                req.effectiveSenderId.equals(resolvedPeerUserId, ignoreCase = true) ||
                                    req.senderIgn.equals(effectivePeerIgn, ignoreCase = true)
                                )
                        }
                        if (matchingReq != null) {
                            viewModel.respondFriendRequest(matchingReq.id, accept = true)
                        }
                    },
                    onRejectFriendRequestFromPeer = {
                        localSentFriendRequests.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                        val matchingReq = remoteFriendRequests.firstOrNull { req ->
                            req.status.equals("PENDING", ignoreCase = true) && (
                                req.effectiveSenderId.equals(resolvedPeerUserId, ignoreCase = true) ||
                                    req.senderIgn.equals(effectivePeerIgn, ignoreCase = true)
                                )
                        }
                        if (matchingReq != null) {
                            viewModel.respondFriendRequest(matchingReq.id, accept = false)
                        }
                    },
                    onCancelFriendRequestToPeer = {
                        localSentFriendRequests.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                        val matchingReq = remoteFriendRequests.firstOrNull { req ->
                            req.status.equals("PENDING", ignoreCase = true) && (
                                req.effectiveRecipientId.equals(resolvedPeerUserId, ignoreCase = true) ||
                                    req.recipientIgn.equals(effectivePeerIgn, ignoreCase = true)
                                )
                        }
                        if (matchingReq != null) {
                            viewModel.cancelFriendRequest(matchingReq.id)
                        }
                    },
                    onRetryFailedMessage = { msgId -> viewModel.retryFailedMessage(msgId) },
                    onOpenPublicProfile = { uid, ign ->
                        val (targetId, targetIgn) = SupabaseConfig.resolveOtherDirectParticipant(
                            currentUserId = selfId,
                            currentUserIgn = selfIgn,
                            candidatePeerUserId = uid.ifBlank { resolvedPeerUserId },
                            candidatePeerIgn = ign.ifBlank { effectivePeerIgn }
                        )
                        viewModel.openPublicPlayerProfile(
                            userId = targetId.ifBlank { targetIgn },
                            fallbackIgn = targetIgn
                        )
                    },
                    onOpenImageViewer = { url -> viewModel.openChatImageViewer(url) },
                    onDeleteMessage = { msgId -> viewModel.deleteChatMessage(msgId) },
                    onAdminModerateMessage = { msgId, reason -> viewModel.adminModerateChatMessage(msgId, reason) },
                    onToggleMuteConversation = { muted ->
                        viewModel.toggleDirectPeerMute(resolvedPeerUserId, effectivePeerIgn, muted, context)
                    },
                    onToggleBlockPeer = {
                        val isCurrentlyBlockedByMe = peerRelationship == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME ||
                            blockedPlayers.any { it.equals(effectivePeerIgn, ignoreCase = true) }
                        if (isCurrentlyBlockedByMe) {
                            blockedPlayers.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                            viewModel.unblockUser(resolvedPeerUserId, effectivePeerIgn)
                        } else {
                            if (effectivePeerIgn.isNotBlank() && blockedPlayers.none { it.equals(effectivePeerIgn, ignoreCase = true) }) {
                                blockedPlayers.add(effectivePeerIgn)
                            }
                            localAcceptedFriends.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                            localSentFriendRequests.removeAll { it.equals(effectivePeerIgn, ignoreCase = true) }
                            viewModel.blockUser(resolvedPeerUserId, effectivePeerIgn)
                        }
                    },
                    onBack = {
                        if (activeDirectPeerIgn.isNotBlank()) {
                            lastReadByPeer[activeDirectPeerIgn.lowercase()] = System.currentTimeMillis()
                        }
                        viewModel.navigateBackInChat()
                    },
                    isKeyboardOpen = isKeyboardOpen
                )
            }

            ChatNavigationDestination.SQUAD_LIST -> {
                val memberCountByTeam = remember(authorizedUserTeams, allTeamMembers) {
                    authorizedUserTeams.associate { team ->
                        val count = allTeamMembers.count { it.teamId == team.id }.coerceAtLeast(1)
                        team.id to count
                    }
                }
                val lastMessageByTeam = remember(authorizedUserTeams, allSquadMessages) {
                    authorizedUserTeams.associate { team ->
                        val lastMsg = allSquadMessages
                            .filter { it.channelType.equals("TEAM", ignoreCase = true) && it.channelId == team.id }
                            .maxByOrNull { it.timestamp }
                        team.id to lastMsg
                    }
                }

                SquadChatListFullScreen(
                    authorizedTeams = authorizedUserTeams,
                    memberCountByTeam = memberCountByTeam,
                    lastMessageByTeam = lastMessageByTeam,
                    unreadCountByTeam = unreadSquadCountByTeam,
                    onOpenSquadConversation = { team ->
                        lastReadBySquad[team.id] = System.currentTimeMillis()
                        viewModel.openSquadConversation(team.id)
                    },
                    onCreateSquadClick = { viewModel.showCreateTeamDialog.value = true },
                    onBack = { viewModel.navigateBackInChat() }
                )
            }

            ChatNavigationDestination.SQUAD_CONVERSATION -> {
                val squadMessages = remember(teamMessages, allSquadMessages, activeTeam) {
                    val targetId = activeTeam?.id.orEmpty()
                    if (targetId.isBlank()) {
                        emptyList()
                    } else {
                        (teamMessages + allSquadMessages)
                            .filter {
                                it.channelType.equals("TEAM", ignoreCase = true) &&
                                    it.channelId == targetId
                            }
                            .distinctBy { it.id }
                            .sortedBy { it.timestamp }
                    }
                }
                val failedForSquad = remember(failedChatMessages, pendingChatMessages, activeTeam) {
                    val targetId = activeTeam?.id.orEmpty()
                    (pendingChatMessages.values + failedChatMessages.values)
                        .distinctBy { it.id }
                        .filter {
                            it.channelType == "TEAM" && it.channelId == targetId
                        }
                }
                val squadMemberCount = remember(activeTeam, allTeamMembers, teamMembers) {
                    val targetId = activeTeam?.id.orEmpty()
                    val fromAll = allTeamMembers.count { it.teamId == targetId }
                    maxOf(fromAll, teamMembers.size, 1)
                }

                val isAdmin = currentUser?.let { it.role == "ADMIN" || it.role == "SUPER_ADMIN" || it.role == "ORGANIZER" } ?: false
                val isSquadMuted = remember(activeTeam?.id, notificationPrefs) {
                    activeTeam?.id?.let { SupabaseConfig.isSquadChatMuted(it) } ?: false
                }
                SquadConversationFullScreen(
                    currentUserId = selfId,
                    currentUserIgn = selfIgn,
                    isAdminUser = isAdmin,
                    activeTeam = activeTeam,
                    memberCount = squadMemberCount,
                    isSquadMuted = isSquadMuted,
                    messages = squadMessages,
                    failedMessages = failedForSquad,
                    sendingMessageIds = sendingChatMessageIds,
                    imageUploadStates = chatImageUploadStates,
                    textInput = chatInput,
                    onTextInputChange = { chatInput = it },
                    onSendMessage = { text ->
                        if (activeTeam == null) {
                            viewModel.postNotification("You must belong to an authorized squad to send squad messages.")
                            false
                        } else if (viewModel.sendTeamMessage(text)) {
                            chatInput = ""
                            true
                        } else {
                            false
                        }
                    },
                    onSendImageMessage = { uri ->
                        viewModel.sendChatImageMessage(context, uri)
                    },
                    onRetryFailedMessage = { msgId -> viewModel.retryFailedMessage(msgId) },
                    onOpenPublicProfile = { uid -> viewModel.openPublicPlayerProfile(uid) },
                    onOpenSquadDetails = { teamId -> viewModel.openSquadDetails(teamId) },
                    onOpenImageViewer = { url -> viewModel.openChatImageViewer(url) },
                    onDeleteMessage = { msgId -> viewModel.deleteChatMessage(msgId) },
                    onAdminModerateMessage = { msgId, reason -> viewModel.adminModerateChatMessage(msgId, reason) },
                    onToggleMuteSquad = { muted ->
                        activeTeam?.id?.let { teamId ->
                            viewModel.toggleSquadChatMute(teamId, muted, context)
                        }
                    },
                    onBack = {
                        if (activeTeam != null) {
                            lastReadBySquad[activeTeam.id] = System.currentTimeMillis()
                        }
                        viewModel.navigateBackInChat()
                    },
                    isKeyboardOpen = isKeyboardOpen
                )
            }

            ChatNavigationDestination.CHAT_SEARCH -> {
                val incomingPendingRequests = remember(remoteFriendRequests, selfId, selfIgn) {
                    remoteFriendRequests.filter { req ->
                        req.status.equals("PENDING", ignoreCase = true) &&
                            ((selfId.isNotBlank() && req.effectiveRecipientId.equals(selfId, ignoreCase = true)) ||
                                (selfIgn.isNotBlank() && req.recipientIgn.equals(selfIgn, ignoreCase = true)))
                    }
                }
                val outgoingPendingRequests = remember(remoteFriendRequests, localSentFriendRequests.toList(), selfId, selfIgn) {
                    val outgoingNames = remoteFriendRequests
                        .filter { req ->
                            req.status.equals("PENDING", ignoreCase = true) &&
                                ((selfId.isNotBlank() && req.effectiveSenderId.equals(selfId, ignoreCase = true)) ||
                                    (selfIgn.isNotBlank() && req.senderIgn.equals(selfIgn, ignoreCase = true)))
                        }
                        .mapNotNull { it.recipientIgn?.takeIf { s -> s.isNotBlank() } ?: it.effectiveRecipientId.takeIf { s -> s.isNotBlank() } }
                    (outgoingNames + localSentFriendRequests).distinctBy { it.lowercase() }
                }

                ChatSearchFullScreen(
                    query = chatSearchQuery,
                    onQueryChange = { viewModel.updateChatSearchQuery(it) },
                    isSearching = isSearchingChatPlayers,
                    searchError = chatSearchError,
                    conversations = directConversations,
                    knownPlayers = knownPlayers,
                    acceptedFriends = acceptedFriends,
                    sentRequests = outgoingPendingRequests,
                    incomingRequests = incomingPendingRequests.mapNotNull { it.senderIgn?.takeIf { s -> s.isNotBlank() } ?: it.effectiveSenderId.takeIf { s -> s.isNotBlank() } },
                    onOpenPersonalConversation = { peerIgn, peerUserId ->
                        lastReadByPeer[peerIgn.lowercase()] = System.currentTimeMillis()
                        viewModel.openPersonalConversation(peerIgn, peerUserId)
                    },
                    onOpenPublicProfile = { peerUserId, peerIgn ->
                        viewModel.openPublicPlayerProfile(
                            userId = peerUserId.ifBlank { peerIgn },
                            fallbackIgn = peerIgn
                        )
                    },
                    onSendFriendRequest = { targetIgn ->
                        val clean = targetIgn.trim()
                        if (clean.isNotBlank() &&
                            outgoingPendingRequests.none { it.equals(clean, ignoreCase = true) } &&
                            acceptedFriends.none { it.equals(clean, ignoreCase = true) }
                        ) {
                            localSentFriendRequests.add(clean)
                            val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(clean, ignoreCase = true) }
                            viewModel.sendFriendRequest(targetPlayer?.userId?.ifBlank { clean } ?: clean)
                        }
                    },
                    onCancelFriendRequest = { targetIgn ->
                        val clean = targetIgn.trim()
                        localSentFriendRequests.removeAll { it.equals(clean, ignoreCase = true) }
                        val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(clean, ignoreCase = true) }
                        val matchingReq = remoteFriendRequests.firstOrNull { req ->
                            req.status.equals("PENDING", ignoreCase = true) && (
                                req.recipientIgn.equals(clean, ignoreCase = true) ||
                                    (targetPlayer != null && req.effectiveRecipientId.equals(targetPlayer.userId, ignoreCase = true))
                                )
                        }
                        if (matchingReq != null) {
                            viewModel.cancelFriendRequest(matchingReq.id)
                        }
                    },
                    onRespondIncomingRequest = { senderIgn, accept ->
                        val clean = senderIgn.trim()
                        val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(clean, ignoreCase = true) }
                        val matchingReq = incomingPendingRequests.firstOrNull { req ->
                            req.senderIgn.equals(clean, ignoreCase = true) ||
                                (targetPlayer != null && req.effectiveSenderId.equals(targetPlayer.userId, ignoreCase = true))
                        }
                        if (matchingReq != null) {
                            if (accept && localAcceptedFriends.none { it.equals(clean, ignoreCase = true) }) {
                                localAcceptedFriends.add(clean)
                            }
                            viewModel.respondFriendRequest(matchingReq.id, accept = accept)
                        }
                    },
                    onBack = { viewModel.navigateBackInChat() }
                )
            }

            ChatNavigationDestination.SUPPORT_DESK -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.navigateBackInChat() },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("btn_back_from_support_desk")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = appColors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Support Desk",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary
                            )
                        )
                    }

                    SupportDeskView(
                        currentUserId = selfId,
                        tickets = userTickets,
                        selectedTicketId = selectedTicketId,
                        messages = ticketMessages,
                        onSelectTicket = { viewModel.selectTicket(it) },
                        onCreateTicketClick = { viewModel.showCreateTicketDialog.value = true },
                        textInput = ticketReplyInput,
                        onTextInputChange = { ticketReplyInput = it },
                        onSendMessage = { text ->
                            selectedTicketId?.let { tid ->
                                viewModel.sendTicketMessage(tid, text)
                            } ?: false
                        },
                        isKeyboardOpen = isKeyboardOpen
                    )
                }
            }

            ChatNavigationDestination.REVORA_AI -> {
                RevoraAiChatFullScreen(
                    playerIgn = selfIgn.ifBlank { currentUser?.username.orEmpty() }.ifBlank { "Player" },
                    messages = revoraAiMessages,
                    isLoading = isRevoraAiLoading,
                    selectedLanguage = revoraAiLanguage,
                    connectionState = revoraAiConnectionState,
                    errorMessage = revoraAiError,
                    textInput = revoraAiInput,
                    onTextInputChange = { revoraAiInput = it },
                    onLanguageChange = { viewModel.setRevoraAiLanguage(it) },
                    onSendPrompt = { prompt ->
                        viewModel.sendRevoraAiQuery(prompt)
                        revoraAiInput = ""
                    },
                    onRetry = { viewModel.retryLastRevoraAiQuery() },
                    onRetryConnection = { viewModel.verifyRevoraAiBackendConnection(force = true) },
                    onClearConversation = { viewModel.clearRevoraAiConversation() },
                    onBack = { viewModel.navigateBackInChat() },
                    isKeyboardOpen = isKeyboardOpen
                )
            }
        }
    }

    if (showFriendRequestsModal) {
        FriendRequestsDialog(
            currentUserId = selfId,
            knownPlayers = knownPlayers,
            remoteFriendRequests = remoteFriendRequests,
            sentRequests = sentFriendRequests,
            acceptedFriends = acceptedFriends,
            blockedPlayers = blockedPlayers,
            onSendRequest = { targetIgn ->
                val clean = targetIgn.trim()
                if (clean.isNotBlank() &&
                    sentFriendRequests.none { it.equals(clean, ignoreCase = true) } &&
                    acceptedFriends.none { it.equals(clean, ignoreCase = true) }
                ) {
                    localSentFriendRequests.add(clean)
                    val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(clean, ignoreCase = true) }
                    viewModel.sendFriendRequest(targetPlayer?.userId?.ifBlank { clean } ?: clean)
                }
            },
            onAcceptRequest = { targetIgn ->
                localSentFriendRequests.removeAll { it.equals(targetIgn, ignoreCase = true) }
                if (localAcceptedFriends.none { it.equals(targetIgn, ignoreCase = true) }) {
                    localAcceptedFriends.add(targetIgn)
                }
                val matchingReq = remoteFriendRequests.firstOrNull { req ->
                    req.status.equals("PENDING", ignoreCase = true) && (
                        req.senderIgn.equals(targetIgn, ignoreCase = true) ||
                            req.recipientIgn.equals(targetIgn, ignoreCase = true) ||
                            req.effectiveSenderId.equals(targetIgn, ignoreCase = true) ||
                            req.effectiveRecipientId.equals(targetIgn, ignoreCase = true)
                        )
                }
                if (matchingReq != null) {
                    viewModel.respondFriendRequest(matchingReq.id, accept = true)
                } else {
                    viewModel.postNotification("$targetIgn is now in your Friends list!")
                }
            },
            onCancelOrRejectRequest = { targetIgn ->
                localSentFriendRequests.removeAll { it.equals(targetIgn, ignoreCase = true) }
                val matchingReq = remoteFriendRequests.firstOrNull { req ->
                    req.status.equals("PENDING", ignoreCase = true) && (
                        req.senderIgn.equals(targetIgn, ignoreCase = true) ||
                            req.recipientIgn.equals(targetIgn, ignoreCase = true) ||
                            req.effectiveSenderId.equals(targetIgn, ignoreCase = true) ||
                            req.effectiveRecipientId.equals(targetIgn, ignoreCase = true)
                        )
                }
                if (matchingReq != null) {
                    if (matchingReq.effectiveSenderId.equals(selfId, ignoreCase = true)) {
                        viewModel.cancelFriendRequest(matchingReq.id)
                    } else {
                        viewModel.respondFriendRequest(matchingReq.id, accept = false)
                    }
                } else {
                    viewModel.postNotification("Removed friend request for $targetIgn")
                }
            },
            onStartPersonalChat = { targetIgn ->
                val clean = targetIgn.trim()
                if (clean.isNotBlank()) {
                    viewModel.showFriendRequestsDialog.value = false
                    lastReadByPeer[clean.lowercase()] = System.currentTimeMillis()
                    val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(clean, ignoreCase = true) }
                    viewModel.openPersonalConversation(clean, targetPlayer?.userId.orEmpty())
                }
            },
            onOpenPlayerProfile = { userId, ign ->
                viewModel.openPublicPlayerProfile(userId.ifBlank { ign }, ign)
            },
            onToggleBlock = { targetIgn ->
                val targetPlayer = knownPlayers.firstOrNull { it.ign.equals(targetIgn, ignoreCase = true) }
                val targetId = targetPlayer?.userId.orEmpty()
                val existing = blockedPlayers.firstOrNull { it.equals(targetIgn, ignoreCase = true) }
                val isBlockedInConfig = SupabaseConfig.isUserBlockedByMe(targetId, targetIgn)
                if (existing != null || isBlockedInConfig) {
                    blockedPlayers.removeAll { it.equals(targetIgn, ignoreCase = true) }
                    viewModel.unblockUser(targetId, targetIgn)
                } else {
                    blockedPlayers.add(targetIgn)
                    localAcceptedFriends.removeAll { it.equals(targetIgn, ignoreCase = true) }
                    localSentFriendRequests.removeAll { it.equals(targetIgn, ignoreCase = true) }
                    viewModel.blockUser(targetId, targetIgn)
                }
            },
            onDismiss = { viewModel.showFriendRequestsDialog.value = false }
        )
    }

    // Full-screen Chat Image Viewer Modal
    selectedChatImageViewUrl?.let { imgUrl ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { viewModel.closeChatImageViewer() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { viewModel.closeChatImageViewer() }
            ) {
                RevoraNetworkImage(
                    rawUrlOrPath = imgUrl,
                    contentDescription = "Full-screen chat image",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentScale = ContentScale.Fit,
                    allowLocalPreviewUri = SupabaseConfig.isLocalDeviceUri(imgUrl)
                )

                IconButton(
                    onClick = { viewModel.closeChatImageViewer() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 40.dp, end = 20.dp)
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            }
        }
    }

    // Public Player Profile Modal
    if (inspectedPublicProfileUserId != null) {
        val profileTargetId = inspectedPublicProfile?.id.orEmpty().ifBlank { inspectedPublicProfileUserId.orEmpty() }
        val profileTargetIgn = inspectedPublicProfile?.freeFireIgn.orEmpty().ifBlank { inspectedPublicProfile?.username.orEmpty() }
        val profileRelationship = remember(
            selfId,
            selfIgn,
            profileTargetId,
            profileTargetIgn,
            remoteFriendRequests,
            blockedByMeMap,
            blockedByPeerSet,
            blockedPlayers.toList(),
            localSentFriendRequests.toList(),
            localAcceptedFriends.toList()
        ) {
            val base = viewModel.resolveFriendRelationship(profileTargetId, profileTargetIgn)
            when {
                base != SupabaseConfig.FriendRelationshipStatus.NONE -> base
                profileTargetIgn.isNotBlank() && blockedPlayers.any { it.equals(profileTargetIgn, ignoreCase = true) } ->
                    SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME
                profileTargetIgn.isNotBlank() && localAcceptedFriends.any { it.equals(profileTargetIgn, ignoreCase = true) } ->
                    SupabaseConfig.FriendRelationshipStatus.FRIENDS
                profileTargetIgn.isNotBlank() && localSentFriendRequests.any { it.equals(profileTargetIgn, ignoreCase = true) } ->
                    SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT
                else -> SupabaseConfig.FriendRelationshipStatus.NONE
            }
        }
        PublicPlayerProfileDialog(
            user = inspectedPublicProfile,
            isLoading = isLoadingPublicProfile,
            errorMessage = publicProfileError,
            currentUserId = selfId,
            currentUserIgn = selfIgn,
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
                if (profileTargetIgn.isNotBlank() && localSentFriendRequests.none { it.equals(profileTargetIgn, ignoreCase = true) }) {
                    localSentFriendRequests.add(profileTargetIgn)
                }
                viewModel.sendFriendRequest(targetUserId)
            },
            onAcceptFriendRequest = { targetKey ->
                if (profileTargetIgn.isNotBlank()) {
                    localSentFriendRequests.removeAll { it.equals(profileTargetIgn, ignoreCase = true) }
                    if (localAcceptedFriends.none { it.equals(profileTargetIgn, ignoreCase = true) }) {
                        localAcceptedFriends.add(profileTargetIgn)
                    }
                }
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
                if (profileTargetIgn.isNotBlank()) {
                    localSentFriendRequests.removeAll { it.equals(profileTargetIgn, ignoreCase = true) }
                }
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
                if (targetIgn.isNotBlank() && blockedPlayers.none { it.equals(targetIgn, ignoreCase = true) }) {
                    blockedPlayers.add(targetIgn)
                }
                localAcceptedFriends.removeAll { it.equals(targetIgn, ignoreCase = true) }
                localSentFriendRequests.removeAll { it.equals(targetIgn, ignoreCase = true) }
                viewModel.blockUser(targetId, targetIgn)
            },
            onUnblockUser = { targetId, targetIgn ->
                blockedPlayers.removeAll { it.equals(targetIgn, ignoreCase = true) }
                viewModel.unblockUser(targetId, targetIgn)
            },
            onToggleMuteConversation = { targetId, targetIgn, muted ->
                viewModel.toggleDirectPeerMute(targetId, targetIgn, muted, context)
            },
            onDismiss = { viewModel.closePublicPlayerProfile() }
        )
    }

    // Squad Details Modal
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
}

// ============================================================================
// 1. MAIN CHAT INDEX SCREEN (EXACTLY THREE PRIMARY CHAT CARDS)
// ============================================================================

@Composable
private fun ChatIndexScreen(
    unreadGlobalCount: Int,
    unreadPersonalCount: Int,
    unreadSquadCount: Int,
    pendingFriendRequestsCount: Int,
    onOpenSearch: () -> Unit,
    onOpenFriendRequests: () -> Unit,
    onOpenGlobalChat: () -> Unit,
    onOpenPersonalChat: () -> Unit,
    onOpenSquadChat: () -> Unit,
    onOpenRevoraAi: () -> Unit
) {
    val appColors = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("chat_index_screen")
    ) {
        // Compact, Clean Header: Title "Chat", Search Button, Friend Requests Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Chat",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary,
                    fontSize = 24.sp
                ),
                modifier = Modifier.testTag("text_chat_header_title")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(appColors.surface)
                        .border(1.dp, appColors.border, CircleShape)
                        .testTag("btn_chat_search")
                ) {
                    Icon(
                        imageVector = RevoraIcons.Search,
                        contentDescription = "Search",
                        tint = appColors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = onOpenFriendRequests,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(appColors.surface)
                            .border(1.dp, appColors.border, CircleShape)
                            .testTag("btn_friend_requests")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Friend Requests",
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (pendingFriendRequestsCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(appColors.primaryAction)
                                .testTag("badge_friend_requests_count"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (pendingFriendRequestsCount > 9) "9+" else "$pendingFriendRequestsCount",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Card 1 — Global Chat
        PrimaryChatOptionCard(
            title = "Global Chat",
            subtitle = "Connect with the Revora community",
            icon = RevoraIcons.GlobalChat,
            unreadCount = unreadGlobalCount,
            onClick = onOpenGlobalChat,
            testTag = "card_chat_option_global"
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Card 2 — Personal Chat
        PrimaryChatOptionCard(
            title = "Personal Chat",
            subtitle = "Chat privately with your friends",
            icon = Icons.Default.Person,
            unreadCount = unreadPersonalCount,
            onClick = onOpenPersonalChat,
            testTag = "card_chat_option_personal"
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Card 3 — Squad Chat
        PrimaryChatOptionCard(
            title = "Squad Chat",
            subtitle = "Chat with your team members",
            icon = RevoraIcons.Squad,
            unreadCount = unreadSquadCount,
            onClick = onOpenSquadChat,
            testTag = "card_chat_option_squad"
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Card 4 — Revora AI (Strictly inside Chat section, read-only esports & live assistant)
        PrimaryChatOptionCard(
            title = "Revora AI",
            subtitle = "Free Fire coach & live tournament assistant",
            icon = RevoraIcons.GlobalChat,
            useRevoraLogo = true,
            unreadCount = 0,
            accentColor = ElectricCyan,
            badgeText = "AI • EN/हिन्दी/Hinglish",
            onClick = onOpenRevoraAi,
            testTag = "card_chat_option_revora_ai"
        )
    }
}

@Composable
private fun PrimaryChatOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    unreadCount: Int,
    onClick: () -> Unit,
    testTag: String,
    accentColor: Color? = null,
    badgeText: String? = null,
    useRevoraLogo: Boolean = false
) {
    val appColors = LocalAppColors.current
    val resolvedAccent = accentColor ?: appColors.primaryAction

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (unreadCount > 0) appColors.primaryAction.copy(alpha = 0.55f) else appColors.border
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            if (useRevoraLogo) appColors.cardElevated
                            else appColors.primaryAction.copy(alpha = 0.14f)
                        )
                        .border(
                            width = 1.dp,
                            color = (if (useRevoraLogo) ElectricCyan else appColors.primaryAction).copy(alpha = 0.32f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (useRevoraLogo) {
                        RevoraLogoMark(sizeDp = 28)
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 15.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Surface(
                                color = resolvedAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.5.dp, resolvedAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = badgeText,
                                    color = resolvedAccent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = appColors.textSecondary,
                            fontSize = 12.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (unreadCount > 0) {
                    Surface(
                        color = appColors.primaryAction,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else "$unreadCount",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open $title",
                    tint = appColors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ============================================================================
// 2. FULL-SCREEN GLOBAL CHAT
// ============================================================================

@Composable
private fun GlobalChatFullScreen(
    currentUserId: String,
    currentUserIgn: String,
    isAdminUser: Boolean = false,
    isGlobalChatMuted: Boolean = false,
    messages: List<ChatMessageEntity>,
    failedMessages: List<ChatMessageEntity>,
    sendingMessageIds: Set<String>,
    imageUploadStates: Map<String, ArenaXViewModel.ChatImageUploadUiState> = emptyMap(),
    blockedPlayers: List<String>,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendMessage: (String) -> Boolean,
    onSendImageMessage: (android.net.Uri) -> Unit = {},
    canShareSquadInvite: Boolean = false,
    onShareSquadInvite: () -> Unit = {},
    onViewSquadFromInvite: (teamId: String) -> Unit = {},
    onRequestJoinSquadFromInvite: (teamId: String) -> Unit = {},
    onRetryFailedMessage: (String) -> Unit,
    onOpenDirectConversation: (peerIgn: String, peerUserId: String) -> Unit,
    onOpenPublicProfile: (userId: String) -> Unit = {},
    onOpenImageViewer: (imageUrl: String) -> Unit = {},
    onDeleteMessage: (messageId: String) -> Unit = {},
    onAdminModerateMessage: (messageId: String, reason: String) -> Unit = { _, _ -> },
    onToggleMuteGlobalChat: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    isKeyboardOpen: Boolean
) {
    val appColors = LocalAppColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showGlobalMoreMenu by remember { mutableStateOf(false) }

    val chatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSendImageMessage(uri)
        }
    }

    val visibleMessages = remember(messages, failedMessages) {
        (messages + failedMessages)
            .filter { msg ->
                msg.channelType.equals("GLOBAL", ignoreCase = true) &&
                    msg.channelId == "global_community"
            }
            .distinctBy { it.id }
            .sortedBy { it.timestamp }
    }

    val lastMsgIsOwn = visibleMessages.lastOrNull()?.let { last ->
        (currentUserId.isNotBlank() && last.senderId == currentUserId) ||
            (currentUserIgn.isNotBlank() && last.senderName.equals(currentUserIgn, ignoreCase = true))
    } ?: false

    val isNearBottom = rememberChatSmartAutoScroll(
        listState = listState,
        itemCount = visibleMessages.size,
        lastMessageIsOwn = lastMsgIsOwn,
        isKeyboardOpen = isKeyboardOpen,
        threadKey = "GLOBAL"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("global_chat_fullscreen")
    ) {
        // Full-Screen Top Bar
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("btn_back_from_global_chat")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Chat",
                            tint = appColors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(appColors.primaryAction.copy(alpha = 0.14f))
                            .border(1.dp, appColors.primaryAction.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = RevoraIcons.GlobalChat,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Global Chat",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 17.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isGlobalChatMuted) {
                                "Community Channel • Muted"
                            } else {
                                "Community Channel • Live"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isGlobalChatMuted) appColors.textSecondary else NeonGreen,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showGlobalMoreMenu = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("btn_global_chat_more_options")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Global Chat Options",
                            tint = appColors.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showGlobalMoreMenu,
                        onDismissRequest = { showGlobalMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isGlobalChatMuted) "Unmute Global Chat" else "Mute Global Chat",
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isGlobalChatMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    tint = appColors.primaryAction
                                )
                            },
                            onClick = {
                                showGlobalMoreMenu = false
                                onToggleMuteGlobalChat(!isGlobalChatMuted)
                            },
                            modifier = Modifier.testTag("menu_item_global_chat_mute")
                        )
                        if (canShareSquadInvite) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Share Squad Invitation Card",
                                        fontWeight = FontWeight.SemiBold,
                                        color = ElectricCyan
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        tint = ElectricCyan
                                    )
                                },
                                onClick = {
                                    showGlobalMoreMenu = false
                                    onShareSquadInvite()
                                },
                                modifier = Modifier.testTag("menu_item_global_share_squad_invite")
                            )
                        }
                    }
                }
            }
        }

        // Message Stream
        if (visibleMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(appColors.primaryAction.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = RevoraIcons.GlobalChat,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Global Community Chat",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Connect with verified Revora players across all tournaments.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .testTag("global_chat_message_list"),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(visibleMessages, key = { _, m -> m.id }) { idx, msg ->
                        val prevMsg = visibleMessages.getOrNull(idx - 1)
                        val nextMsg = visibleMessages.getOrNull(idx + 1)
                        val showDateSeparator = prevMsg == null || !isSameDay(prevMsg.timestamp, msg.timestamp)
                        val isConsecutiveFromPrev = prevMsg != null &&
                            !showDateSeparator &&
                            !prevMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            prevMsg.senderId == msg.senderId &&
                            prevMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isConsecutiveToNext = nextMsg != null &&
                            isSameDay(msg.timestamp, nextMsg.timestamp) &&
                            !nextMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            nextMsg.senderId == msg.senderId &&
                            nextMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isOwnMessage = (currentUserId.isNotBlank() && msg.senderId == currentUserId) ||
                            (currentUserIgn.isNotBlank() && msg.senderName.equals(currentUserIgn, ignoreCase = true))
                        val isPrivilegedRole = msg.senderRole.trim().uppercase() in setOf("ADMIN", "SUPER_ADMIN", "ORGANIZER")
                        val isSending = msg.id in sendingMessageIds
                        val isFailed = !isSending && failedMessages.any { it.id == msg.id }
                        val uploadState = imageUploadStates[msg.id]

                        if (showDateSeparator) {
                            ChatDateSeparator(timestamp = msg.timestamp)
                        }

                        ChatBubble(
                            message = msg,
                            isOwnMessage = isOwnMessage,
                            showSenderHeader = (!isOwnMessage && !isConsecutiveFromPrev) ||
                                (isOwnMessage && isPrivilegedRole && !isConsecutiveFromPrev),
                            showAvatar = !isOwnMessage && !isConsecutiveFromPrev,
                            isGroupedWithPrev = isConsecutiveFromPrev,
                            isGroupedWithNext = isConsecutiveToNext,
                            isSending = isSending,
                            isFailed = isFailed,
                            uploadProgress = uploadState?.progress,
                            uploadStatusText = uploadState?.stageText,
                            uploadErrorText = uploadState?.errorMessage,
                            isAdminUser = isAdminUser,
                            onRetry = { onRetryFailedMessage(msg.id) },
                            onSenderClick = if (!isOwnMessage && msg.senderId.isNotBlank()) {
                                { onOpenPublicProfile(msg.senderId) }
                            } else null,
                            onImageClick = { onOpenImageViewer(it) },
                            onDeleteMessage = { onDeleteMessage(msg.id) },
                            onAdminModerateMessage = { reason -> onAdminModerateMessage(msg.id, reason) },
                            onViewSquadInvite = onViewSquadFromInvite,
                            onRequestJoinSquadInvite = onRequestJoinSquadFromInvite
                        )
                    }
                }

                if (!isNearBottom && visibleMessages.size > 4) {
                    ChatJumpToLatestPill(
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(visibleMessages.size - 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                    )
                }
            }
        }

        if (canShareSquadInvite) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appColors.background)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onShareSquadInvite,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp).testTag("btn_global_invite_squad")
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Invite to Squad", color = ElectricCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bottom Composer
        Surface(
            color = appColors.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = appColors.divider.copy(alpha = 0.7f), thickness = 0.5.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    ChatComposerBar(
                        value = textInput,
                        onValueChange = onTextInputChange,
                        placeholderText = "Message Global Chat",
                        onSend = {
                            if (textInput.isNotBlank()) {
                                onSendMessage(textInput)
                            }
                        },
                        isKeyboardOpen = isKeyboardOpen,
                        rowTestTag = "row_team_chat_composer",
                        inputTestTag = "input_team_chat",
                        sendButtonTestTag = "btn_send_team_message",
                        onAttachImageClick = {
                            chatImagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            }
        }
    }
}

// ============================================================================
// 3. FULL-SCREEN PERSONAL CHAT LIST & 1-TO-1 CONVERSATION
// ============================================================================

@Composable
private fun PersonalChatListFullScreen(
    conversations: List<DirectConversationSummary>,
    pendingFriendRequestsCount: Int,
    onOpenConversation: (DirectConversationSummary) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFriendRequests: () -> Unit,
    onBack: () -> Unit
) {
    val appColors = LocalAppColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("personal_chat_list_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Surface(
                color = appColors.surface,
                border = BorderStroke(0.5.dp, appColors.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_back_from_personal_list")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Chat",
                                tint = appColors.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "Personal Chat",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 18.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_search_from_personal_list")
                        ) {
                            Icon(
                                imageVector = RevoraIcons.Search,
                                contentDescription = "Search players or messages",
                                tint = appColors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = onOpenFriendRequests,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .testTag("btn_personal_friend_requests")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = "Friend Requests",
                                    tint = appColors.primaryAction,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (pendingFriendRequestsCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(appColors.primaryAction),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (pendingFriendRequestsCount > 9) "9+" else "$pendingFriendRequestsCount",
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (conversations.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(appColors.primaryAction.copy(alpha = 0.12f))
                            .border(1.dp, appColors.primaryAction.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = RevoraIcons.Chat,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No Personal Conversations Yet",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Search a player by IGN or Game UID to start a private 1-to-1 conversation.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onOpenSearch,
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.testTag("btn_start_personal_chat")
                    ) {
                        Icon(
                            imageVector = RevoraIcons.NewMessage,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Find Players", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            } else {
                val safeConversations = remember(conversations) {
                    conversations.distinctBy {
                        "${it.channelId.trim()}|${it.peerUserId.trim()}|${it.peerIgn.trim().lowercase()}"
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp)
                        .testTag("personal_conversation_list"),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 84.dp)
                ) {
                    itemsIndexed(
                        items = safeConversations,
                        key = { idx, conv ->
                            "pconv_${conv.channelId.trim().ifBlank { conv.peerUserId.trim() }.ifBlank { conv.peerIgn.trim() }}_$idx".lowercase()
                        }
                    ) { _, conv ->
                        GoogleMessagesConversationRow(
                            summary = conv,
                            onClick = { onOpenConversation(conv) }
                        )
                        HorizontalDivider(
                            color = appColors.divider.copy(alpha = 0.55f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 68.dp)
                        )
                    }
                }
            }
        }

        // Google Messages-style "Start chat" button at bottom-end
        Button(
            onClick = onOpenSearch,
            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 18.dp, end = 16.dp)
                .testTag("fab_new_personal_message")
        ) {
            Icon(
                imageVector = RevoraIcons.NewMessage,
                contentDescription = "Start chat",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Start chat",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun PersonalConversationFullScreen(
    currentUserId: String,
    currentUserIgn: String,
    isAdminUser: Boolean = false,
    peerIgn: String,
    peerUserId: String,
    peerAvatarUrl: String?,
    isPeerBlocked: Boolean,
    isPeerFriend: Boolean = true,
    relationshipStatus: SupabaseConfig.FriendRelationshipStatus = SupabaseConfig.FriendRelationshipStatus.NONE,
    isConversationMuted: Boolean = false,
    messages: List<ChatMessageEntity>,
    failedMessages: List<ChatMessageEntity>,
    sendingMessageIds: Set<String>,
    imageUploadStates: Map<String, ArenaXViewModel.ChatImageUploadUiState> = emptyMap(),
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendMessage: (String) -> Boolean,
    onSendImageMessage: (android.net.Uri) -> Unit = {},
    canShareSquadInvite: Boolean = false,
    onShareSquadInvite: () -> Unit = {},
    onViewSquadFromInvite: (teamId: String) -> Unit = {},
    onRequestJoinSquadFromInvite: (teamId: String) -> Unit = {},
    onSendFriendRequestToPeer: () -> Unit = {},
    onAcceptFriendRequestFromPeer: () -> Unit = {},
    onRejectFriendRequestFromPeer: () -> Unit = {},
    onCancelFriendRequestToPeer: () -> Unit = {},
    onRetryFailedMessage: (String) -> Unit,
    onToggleMuteConversation: (Boolean) -> Unit = {},
    onToggleBlockPeer: () -> Unit,
    onOpenPublicProfile: (userId: String, ign: String) -> Unit = { _, _ -> },
    onOpenImageViewer: (imageUrl: String) -> Unit = {},
    onDeleteMessage: (messageId: String) -> Unit = {},
    onAdminModerateMessage: (messageId: String, reason: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    isKeyboardOpen: Boolean
) {
    val appColors = LocalAppColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showDirectMoreMenu by remember { mutableStateOf(false) }

    val chatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSendImageMessage(uri)
        }
    }

    val allMessages = remember(messages, failedMessages) {
        (messages + failedMessages)
            .distinctBy { it.id }
            .sortedBy { it.timestamp }
    }

    val lastMsgIsOwn = allMessages.lastOrNull()?.let { last ->
        (currentUserId.isNotBlank() && last.senderId == currentUserId) ||
            (currentUserIgn.isNotBlank() && last.senderName.equals(currentUserIgn, ignoreCase = true))
    } ?: false

    val isNearBottom = rememberChatSmartAutoScroll(
        listState = listState,
        itemCount = allMessages.size,
        lastMessageIsOwn = lastMsgIsOwn,
        isKeyboardOpen = isKeyboardOpen,
        threadKey = "DIRECT_${peerIgn.lowercase()}"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("personal_one_to_one_chat_screen")
    ) {
        // Google Messages-style Top Conversation Header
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("btn_back_personal_chat")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Personal Chat",
                            tint = appColors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Clickable peer profile header (Avatar + Username) -> opens the OTHER participant's public player profile
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenPublicProfile(peerUserId, peerIgn) }
                            .semantics(mergeDescendants = false) { }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("header_personal_chat_peer_profile")
                    ) {
                        RevoraAvatarImage(
                            rawAvatarUrl = peerAvatarUrl,
                            userId = peerUserId,
                            ignOrName = peerIgn,
                            sizeDp = 38.dp,
                            borderColor = appColors.border
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peerIgn,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 16.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("text_personal_chat_peer_name")
                            )
                            Text(
                                text = if (isConversationMuted) "Muted • Tap to view player profile" else "Tap to view player profile",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.primaryAction,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onOpenPublicProfile(peerUserId, peerIgn) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("btn_view_peer_profile")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "View Player Profile",
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showDirectMoreMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_direct_chat_more_options")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Conversation Options",
                                tint = appColors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showDirectMoreMenu,
                            onDismissRequest = { showDirectMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isConversationMuted) "Unmute Conversation" else "Mute Conversation",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isConversationMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        tint = appColors.primaryAction
                                    )
                                },
                                onClick = {
                                    showDirectMoreMenu = false
                                    onToggleMuteConversation(!isConversationMuted)
                                },
                                modifier = Modifier.testTag("menu_item_direct_chat_mute")
                            )
                            val isBlockedByMe = relationshipStatus == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME ||
                                (isPeerBlocked && relationshipStatus != SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isBlockedByMe) "Unblock User" else "Block User",
                                        color = if (isBlockedByMe) appColors.textPrimary else CrimsonRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Block,
                                        contentDescription = null,
                                        tint = if (isBlockedByMe) appColors.textSecondary else CrimsonRed
                                    )
                                },
                                onClick = {
                                    showDirectMoreMenu = false
                                    onToggleBlockPeer()
                                },
                                modifier = Modifier.testTag("menu_item_direct_chat_block")
                            )
                        }
                    }
                }
            }
        }

        if (relationshipStatus == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME) {
            Surface(
                color = CrimsonRed.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("banner_blocked_by_me_notice")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "You blocked $peerIgn. Unblock to send messages.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = appColors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onToggleBlockPeer,
                        border = BorderStroke(1.dp, CrimsonRed),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("btn_unblock_in_direct_chat")
                    ) {
                        Text("Unblock User", color = CrimsonRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (relationshipStatus == SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER) {
            Surface(
                color = appColors.cardElevated,
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("banner_blocked_by_peer_notice")
            ) {
                Text(
                    text = "You cannot send direct messages to this player.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = appColors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        } else if (!isPeerFriend && relationshipStatus != SupabaseConfig.FriendRelationshipStatus.FRIENDS && allMessages.isEmpty()) {
            Surface(
                color = appColors.primaryAction.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("banner_not_friends_notice")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = com.example.data.remote.RevoraErrorHandler.MSG_NOT_FRIENDS,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = appColors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    when (relationshipStatus) {
                        SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT -> {
                            OutlinedButton(
                                onClick = onCancelFriendRequestToPeer,
                                border = BorderStroke(1.dp, appColors.primaryAction),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.testTag("btn_request_sent_in_chat")
                            ) {
                                Text("Request Sent", color = appColors.primaryAction, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        SupabaseConfig.FriendRelationshipStatus.REQUEST_RECEIVED -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = onAcceptFriendRequestFromPeer,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.testTag("btn_accept_friend_request_in_chat")
                                ) {
                                    Text("Accept", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onRejectFriendRequestFromPeer,
                                    border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.testTag("btn_reject_friend_request_in_chat")
                                ) {
                                    Text("Reject", color = CrimsonRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        else -> {
                            Button(
                                onClick = onSendFriendRequestToPeer,
                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.testTag("btn_send_friend_request_in_chat")
                            ) {
                                Text("Add Friend", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Message Stream
        if (allMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenPublicProfile(peerUserId, peerIgn) }
                        .padding(12.dp)
                        .testTag("empty_state_personal_chat_peer_profile")
                ) {
                    RevoraAvatarImage(
                        rawAvatarUrl = peerAvatarUrl,
                        userId = peerUserId,
                        ignOrName = peerIgn,
                        sizeDp = 64.dp,
                        borderColor = appColors.primaryAction
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = peerIgn,
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isPeerFriend) {
                            "Private 1-to-1 conversation with $peerIgn. Tap to view profile."
                        } else {
                            com.example.data.remote.RevoraErrorHandler.MSG_NOT_FRIENDS
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .testTag("personal_conversation_message_list"),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(allMessages, key = { _, m -> m.id }) { idx, msg ->
                        val prevMsg = allMessages.getOrNull(idx - 1)
                        val nextMsg = allMessages.getOrNull(idx + 1)
                        val showDateSeparator = prevMsg == null || !isSameDay(prevMsg.timestamp, msg.timestamp)
                        val isConsecutiveFromPrev = prevMsg != null &&
                            !showDateSeparator &&
                            !prevMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            prevMsg.senderId == msg.senderId &&
                            prevMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isConsecutiveToNext = nextMsg != null &&
                            isSameDay(msg.timestamp, nextMsg.timestamp) &&
                            !nextMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            nextMsg.senderId == msg.senderId &&
                            nextMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isOwnMessage = (currentUserId.isNotBlank() && msg.senderId == currentUserId) ||
                            (currentUserIgn.isNotBlank() && msg.senderName.equals(currentUserIgn, ignoreCase = true))
                        val isPrivilegedRole = msg.senderRole.trim().uppercase() in setOf("ADMIN", "SUPER_ADMIN", "ORGANIZER")
                        val isSending = msg.id in sendingMessageIds
                        val isFailed = !isSending && failedMessages.any { it.id == msg.id }
                        val uploadState = imageUploadStates[msg.id]

                        if (showDateSeparator) {
                            ChatDateSeparator(timestamp = msg.timestamp)
                        }

                        ChatBubble(
                            message = msg,
                            isOwnMessage = isOwnMessage,
                            showSenderHeader = !isOwnMessage && isPrivilegedRole && !isConsecutiveFromPrev,
                            showAvatar = !isOwnMessage && !isConsecutiveFromPrev,
                            isGroupedWithPrev = isConsecutiveFromPrev,
                            isGroupedWithNext = isConsecutiveToNext,
                            isSending = isSending,
                            isFailed = isFailed,
                            uploadProgress = uploadState?.progress,
                            uploadStatusText = uploadState?.stageText,
                            uploadErrorText = uploadState?.errorMessage,
                            isAdminUser = isAdminUser,
                            onRetry = { onRetryFailedMessage(msg.id) },
                            onSenderClick = if (!isOwnMessage) {
                                { onOpenPublicProfile(msg.senderId.ifBlank { peerUserId }, msg.senderName.ifBlank { peerIgn }) }
                            } else null,
                            onImageClick = { onOpenImageViewer(it) },
                            onDeleteMessage = { onDeleteMessage(msg.id) },
                            onAdminModerateMessage = { reason -> onAdminModerateMessage(msg.id, reason) },
                            onViewSquadInvite = onViewSquadFromInvite,
                            onRequestJoinSquadInvite = onRequestJoinSquadFromInvite
                        )
                    }
                }

                if (!isNearBottom && allMessages.size > 4) {
                    ChatJumpToLatestPill(
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(allMessages.size - 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                    )
                }
            }
        }

        if (canShareSquadInvite) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appColors.background)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onShareSquadInvite,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp).testTag("btn_direct_invite_squad")
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Invite $peerIgn to Squad", color = ElectricCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bottom Composer (disabled when blocked, while keeping chat history intact)
        if (!isPeerBlocked &&
            relationshipStatus != SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME &&
            relationshipStatus != SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER
        ) {
            Surface(
                color = appColors.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = appColors.divider.copy(alpha = 0.7f), thickness = 0.5.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        ChatComposerBar(
                            value = textInput,
                            onValueChange = onTextInputChange,
                            placeholderText = "Message $peerIgn",
                            onSend = {
                                if (textInput.isNotBlank()) {
                                    onSendMessage(textInput)
                                }
                            },
                            isKeyboardOpen = isKeyboardOpen,
                            rowTestTag = "row_team_chat_composer",
                            inputTestTag = "input_team_chat",
                            sendButtonTestTag = "btn_send_team_message",
                            onAttachImageClick = {
                                chatImagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4. FULL-SCREEN SQUAD CHAT LIST & TEAM CONVERSATION
// ============================================================================

@Composable
private fun SquadChatListFullScreen(
    authorizedTeams: List<TeamEntity>,
    memberCountByTeam: Map<String, Int>,
    lastMessageByTeam: Map<String, ChatMessageEntity?>,
    unreadCountByTeam: Map<String, Int>,
    onOpenSquadConversation: (TeamEntity) -> Unit,
    onCreateSquadClick: () -> Unit,
    onBack: () -> Unit
) {
    val appColors = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("squad_chat_list_screen")
    ) {
        // Top Header
        Surface(
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("btn_back_from_squad_list")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Chat",
                        tint = appColors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = "Squad Chat",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 18.sp
                    )
                )
            }
        }

        if (authorizedTeams.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(appColors.primaryAction.copy(alpha = 0.12f))
                        .border(1.dp, appColors.primaryAction.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = RevoraIcons.Squad,
                        contentDescription = null,
                        tint = appColors.primaryAction,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No Active Squad Joined",
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Join or create a team to chat privately with your squad members.",
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onCreateSquadClick,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.testTag("btn_create_squad_from_chat")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Squad", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("squad_chat_team_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(authorizedTeams, key = { it.id }) { team ->
                    val memberCount = memberCountByTeam[team.id] ?: 1
                    val lastMsg = lastMessageByTeam[team.id]
                    val unreadCount = unreadCountByTeam[team.id] ?: 0

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenSquadConversation(team) }
                            .testTag("squad_chat_row_${team.id}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = appColors.surface),
                        border = BorderStroke(
                            1.dp,
                            if (unreadCount > 0) appColors.primaryAction else appColors.border
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                RevoraTeamLogoImage(
                                    rawLogoUrl = SupabaseConfig.getTeamLogo(team.id, team.name),
                                    teamId = team.id,
                                    teamName = team.name,
                                    teamTag = team.tag,
                                    sizeDp = 46.dp
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${team.name} [${team.tag}]",
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 15.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "$memberCount member${if (memberCount == 1) "" else "s"} • Leader: ${team.leaderIgn.ifBlank { "Verified" }}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = appColors.textSecondary,
                                            fontSize = 11.5.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (lastMsg != null) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "${lastMsg.senderName}: ${lastMsg.message}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = if (unreadCount > 0) appColors.textPrimary else appColors.textSecondary,
                                                fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 12.sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (unreadCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(appColors.primaryAction),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (unreadCount > 9) "9+" else "$unreadCount",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open ${team.name}",
                                    tint = appColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SquadConversationFullScreen(
    currentUserId: String,
    currentUserIgn: String,
    isAdminUser: Boolean = false,
    activeTeam: TeamEntity?,
    memberCount: Int,
    isSquadMuted: Boolean = false,
    messages: List<ChatMessageEntity>,
    failedMessages: List<ChatMessageEntity>,
    sendingMessageIds: Set<String>,
    imageUploadStates: Map<String, ArenaXViewModel.ChatImageUploadUiState> = emptyMap(),
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendMessage: (String) -> Boolean,
    onSendImageMessage: (android.net.Uri) -> Unit = {},
    onRetryFailedMessage: (String) -> Unit,
    onOpenPublicProfile: (userId: String) -> Unit = {},
    onOpenSquadDetails: (teamId: String) -> Unit = {},
    onOpenImageViewer: (imageUrl: String) -> Unit = {},
    onDeleteMessage: (messageId: String) -> Unit = {},
    onAdminModerateMessage: (messageId: String, reason: String) -> Unit = { _, _ -> },
    onToggleMuteSquad: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    isKeyboardOpen: Boolean
) {
    val appColors = LocalAppColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showSquadMoreMenu by remember { mutableStateOf(false) }

    val chatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSendImageMessage(uri)
        }
    }

    val allMessages = remember(messages, failedMessages) {
        (messages + failedMessages)
            .distinctBy { it.id }
            .sortedBy { it.timestamp }
    }

    val lastMsgIsOwn = allMessages.lastOrNull()?.let { last ->
        (currentUserId.isNotBlank() && last.senderId == currentUserId) ||
            (currentUserIgn.isNotBlank() && last.senderName.equals(currentUserIgn, ignoreCase = true))
    } ?: false

    val isNearBottom = rememberChatSmartAutoScroll(
        listState = listState,
        itemCount = allMessages.size,
        lastMessageIsOwn = lastMsgIsOwn,
        isKeyboardOpen = isKeyboardOpen,
        threadKey = "SQUAD_${activeTeam?.id.orEmpty()}"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("squad_conversation_fullscreen")
    ) {
        // Top Header with Back Button, Team Logo, Team Name, Member Info, and Three-Dot Menu
        Surface(
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("btn_back_from_squad_conversation")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Squad List",
                        tint = appColors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (activeTeam != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenSquadDetails(activeTeam.id) }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("header_squad_chat_details")
                    ) {
                        RevoraTeamLogoImage(
                            rawLogoUrl = SupabaseConfig.getTeamLogo(activeTeam.id, activeTeam.name),
                            teamId = activeTeam.id,
                            teamName = activeTeam.name,
                            teamTag = activeTeam.tag,
                            sizeDp = 38.dp
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeTeam.name} [${activeTeam.tag}]",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 16.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("text_squad_chat_team_name")
                            )
                            Text(
                                text = buildString {
                                    append("$memberCount member${if (memberCount == 1) "" else "s"}")
                                    if (isSquadMuted) append(" • Muted")
                                    append(" • Tap for Group Info")
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showSquadMoreMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_squad_chat_more_options")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Squad Chat Options",
                                tint = appColors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showSquadMoreMenu,
                            onDismissRequest = { showSquadMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isSquadMuted) "Unmute Notifications" else "Mute Notifications",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSquadMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        tint = appColors.primaryAction
                                    )
                                },
                                onClick = {
                                    showSquadMoreMenu = false
                                    onToggleMuteSquad(!isSquadMuted)
                                },
                                modifier = Modifier.testTag("menu_item_squad_chat_mute")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text("Group Information", fontWeight = FontWeight.SemiBold)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = appColors.primaryAction
                                    )
                                },
                                onClick = {
                                    showSquadMoreMenu = false
                                    onOpenSquadDetails(activeTeam.id)
                                },
                                modifier = Modifier.testTag("menu_item_squad_group_info")
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Squad Chat",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                    )
                }
            }
        }

        // Message Stream
        if (allMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (activeTeam != null) {
                        RevoraTeamLogoImage(
                            rawLogoUrl = SupabaseConfig.getTeamLogo(activeTeam.id, activeTeam.name),
                            teamId = activeTeam.id,
                            teamName = activeTeam.name,
                            teamTag = activeTeam.tag,
                            sizeDp = 56.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = activeTeam?.let { "${it.name} Squad Chat" } ?: "Squad Chat",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Private team channel for authorized squad members.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .testTag("squad_conversation_message_list"),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(allMessages, key = { _, m -> m.id }) { idx, msg ->
                        val prevMsg = allMessages.getOrNull(idx - 1)
                        val nextMsg = allMessages.getOrNull(idx + 1)
                        val showDateSeparator = prevMsg == null || !isSameDay(prevMsg.timestamp, msg.timestamp)
                        val isConsecutiveFromPrev = prevMsg != null &&
                            !showDateSeparator &&
                            !prevMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            prevMsg.senderId == msg.senderId &&
                            prevMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isConsecutiveToNext = nextMsg != null &&
                            isSameDay(msg.timestamp, nextMsg.timestamp) &&
                            !nextMsg.isSystemMessage &&
                            !msg.isSystemMessage &&
                            nextMsg.senderId == msg.senderId &&
                            nextMsg.senderName.equals(msg.senderName, ignoreCase = true)
                        val isOwnMessage = (currentUserId.isNotBlank() && msg.senderId == currentUserId) ||
                            (currentUserIgn.isNotBlank() && msg.senderName.equals(currentUserIgn, ignoreCase = true))
                        val isPrivilegedRole = msg.senderRole.trim().uppercase() in setOf("ADMIN", "SUPER_ADMIN", "ORGANIZER")
                        val isSending = msg.id in sendingMessageIds
                        val isFailed = !isSending && failedMessages.any { it.id == msg.id }
                        val uploadState = imageUploadStates[msg.id]

                        if (showDateSeparator) {
                            ChatDateSeparator(timestamp = msg.timestamp)
                        }

                        ChatBubble(
                            message = msg,
                            isOwnMessage = isOwnMessage,
                            showSenderHeader = (!isOwnMessage && !isConsecutiveFromPrev) ||
                                (isOwnMessage && isPrivilegedRole && !isConsecutiveFromPrev),
                            showAvatar = !isOwnMessage && !isConsecutiveFromPrev,
                            isGroupedWithPrev = isConsecutiveFromPrev,
                            isGroupedWithNext = isConsecutiveToNext,
                            isSending = isSending,
                            isFailed = isFailed,
                            uploadProgress = uploadState?.progress,
                            uploadStatusText = uploadState?.stageText,
                            uploadErrorText = uploadState?.errorMessage,
                            isAdminUser = isAdminUser,
                            onRetry = { onRetryFailedMessage(msg.id) },
                            onSenderClick = if (!isOwnMessage && msg.senderId.isNotBlank()) {
                                { onOpenPublicProfile(msg.senderId) }
                            } else null,
                            onImageClick = { onOpenImageViewer(it) },
                            onDeleteMessage = { onDeleteMessage(msg.id) },
                            onAdminModerateMessage = { reason -> onAdminModerateMessage(msg.id, reason) }
                        )
                    }
                }

                if (!isNearBottom && allMessages.size > 4) {
                    ChatJumpToLatestPill(
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(allMessages.size - 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                    )
                }
            }
        }

        // Bottom Composer
        Surface(
            color = appColors.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = appColors.divider.copy(alpha = 0.7f), thickness = 0.5.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    ChatComposerBar(
                        value = textInput,
                        onValueChange = onTextInputChange,
                        placeholderText = activeTeam?.let { "Message ${it.name}" } ?: "Message Squad",
                        onSend = {
                            if (textInput.isNotBlank()) {
                                onSendMessage(textInput)
                            }
                        },
                        isKeyboardOpen = isKeyboardOpen,
                        rowTestTag = "row_team_chat_composer",
                        inputTestTag = "input_team_chat",
                        sendButtonTestTag = "btn_send_team_message",
                        onAttachImageClick = {
                            chatImagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            }
        }
    }
}

// ============================================================================
// 4B. SHARED SMART AUTO-SCROLL & JUMP-TO-LATEST PILL + REVORA AI CHAT SCREEN
// ============================================================================

@Composable
private fun rememberChatSmartAutoScroll(
    listState: LazyListState,
    itemCount: Int,
    lastMessageIsOwn: Boolean,
    isKeyboardOpen: Boolean,
    threadKey: String
): Boolean {
    var hasDoneInitialScroll by remember(threadKey) { mutableStateOf(false) }
    val isNearBottom by remember(listState) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total == 0 || lastVisible >= (total - 3).coerceAtLeast(0)
        }
    }

    LaunchedEffect(threadKey, itemCount) {
        if (itemCount > 0 && !hasDoneInitialScroll) {
            hasDoneInitialScroll = true
            listState.scrollToItem(itemCount - 1)
        } else if (itemCount > 0 && (isNearBottom || lastMessageIsOwn)) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }

    LaunchedEffect(isKeyboardOpen) {
        if (isKeyboardOpen && itemCount > 0 && isNearBottom) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }

    return isNearBottom
}

@Composable
private fun ChatJumpToLatestPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    Surface(
        onClick = onClick,
        color = appColors.cardElevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.55f)),
        shadowElevation = 4.dp,
        modifier = modifier.testTag("btn_chat_jump_to_latest")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Jump to latest",
                tint = appColors.primaryAction,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Latest",
                color = appColors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RevoraAiChatFullScreen(
    playerIgn: String,
    messages: List<ArenaXViewModel.RevoraAiMessageUiState>,
    isLoading: Boolean,
    selectedLanguage: String,
    connectionState: ArenaXViewModel.RevoraAiConnectionState,
    errorMessage: String?,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onRetry: () -> Unit,
    onRetryConnection: () -> Unit,
    onClearConversation: () -> Unit,
    onBack: () -> Unit,
    isKeyboardOpen: Boolean
) {
    val appColors = LocalAppColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val normalizedLang = selectedLanguage.trim().uppercase()
    val isHindi = normalizedLang == "HI"
    val isHinglish = normalizedLang == "HINGLISH"
    val isAuto = normalizedLang == "AUTO" || (normalizedLang != "EN" && !isHindi && !isHinglish)

    val suggestedQuestions = remember(normalizedLang) {
        when (normalizedLang) {
            "HI" -> listOf(
                "अभी कौन से Revora टूर्नामेंट लाइव हैं?",
                "मेरा अगला मैच कब है?",
                "BR Squad में Rusher और IGL कैसे खेलें?",
                "Clash Squad 4v4 जीतने के टिप्स बताओ",
                "Sniper और Support प्लेयर के लिए बेस्ट गाइड",
                "Revora पॉइंट्स टेबल और टाई-ब्रेकर नियम समझाओ"
            )
            "HINGLISH" -> listOf(
                "Mera next match kab hai?",
                "Abhi kaunse Revora tournaments live hain?",
                "BR Squad me best rush strategy kya hai?",
                "Clash Squad 4v4 economy aur gloo wall tips",
                "Sniper aur Support role kaise play karein?",
                "Revora points table aur tie-breaker rules samjhao"
            )
            "EN" -> listOf(
                "What Revora tournaments & championships are live?",
                "When is my next registered match?",
                "BR Squad Rusher & IGL rotation tips",
                "Clash Squad 4v4 economy & gloo wall guide",
                "Sniper & Support role tips for Duo & Squad",
                "Explain Revora points table & tie-breakers"
            )
            else -> listOf(
                "Mera next match kab hai?",
                "What Revora tournaments & championships are live?",
                "Best rush strategy kya hai?",
                "Clash Squad 4v4 economy & gloo wall guide",
                "अभी कौन से Revora टूर्नामेंट लाइव हैं?",
                "Explain Revora points table & tie-breakers"
            )
        }
    }

    val listItemCount = messages.size + (if (isLoading) 1 else 0) + (if (!errorMessage.isNullOrBlank()) 1 else 0)
    val lastIsUser = messages.lastOrNull()?.isUser == true && !isLoading && errorMessage.isNullOrBlank()
    val isNearBottom = rememberChatSmartAutoScroll(
        listState = listState,
        itemCount = listItemCount,
        lastMessageIsOwn = lastIsUser,
        isKeyboardOpen = isKeyboardOpen,
        threadKey = "REVORA_AI"
    )

    val statusDotColor = when (connectionState) {
        is ArenaXViewModel.RevoraAiConnectionState.Connected -> NeonGreen
        is ArenaXViewModel.RevoraAiConnectionState.Checking -> FlameYellow
        is ArenaXViewModel.RevoraAiConnectionState.Unavailable -> CrimsonRed
        ArenaXViewModel.RevoraAiConnectionState.Unverified -> appColors.textTertiary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .testTag("revora_ai_chat_fullscreen")
    ) {
        // Sleek Esports Top Bar
        Surface(
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_back_from_revora_ai")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Chat",
                                tint = appColors.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Box(modifier = Modifier.size(40.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(appColors.cardElevated)
                                    .border(1.dp, appColors.border, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                RevoraLogoMark(sizeDp = 28)
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                                    .border(1.5.dp, appColors.surface, CircleShape)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Revora AI",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = 17.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isHindi -> "रीड-ओनली Free Fire कोच"
                                    isHinglish -> "Read-Only Free Fire Coach"
                                    else -> "Read-Only Esports Coach"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearConversation,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("btn_revora_ai_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear AI Conversation",
                                tint = appColors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Segmented Language Switcher (Auto / EN / Hinglish / हिन्दी)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val langOptions = listOf(
                        Triple("AUTO", "Auto", "btn_revora_ai_lang_auto"),
                        Triple("EN", "EN", "btn_revora_ai_lang_en"),
                        Triple("HINGLISH", "Hinglish", "btn_revora_ai_lang_hinglish"),
                        Triple("HI", "हिन्दी", "btn_revora_ai_lang_hi")
                    )
                    langOptions.forEach { (code, label, tag) ->
                        val isSelected = when (code) {
                            "AUTO" -> isAuto
                            "EN" -> normalizedLang == "EN"
                            "HINGLISH" -> isHinglish
                            "HI" -> isHindi
                            else -> false
                        }
                        Surface(
                            onClick = { onLanguageChange(code) },
                            color = if (isSelected) appColors.primaryAction else appColors.cardElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) appColors.primaryAction else appColors.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag(tag)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else appColors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Honest Backend Connection Banner (never claims Connected unless verified via backend)
        val (bannerBg, bannerBorder, bannerTextColor, bannerText) = when (connectionState) {
            is ArenaXViewModel.RevoraAiConnectionState.Connected -> {
                val label = if (isHindi) {
                    "लाइव Revora टूर्नामेंट डेटा से जुड़ा • Read-only"
                } else {
                    "Connected to live Revora tournament data • Read-only"
                }
                listOf(
                    NeonGreen.copy(alpha = 0.08f),
                    NeonGreen.copy(alpha = 0.28f),
                    NeonGreen,
                    label
                )
            }
            is ArenaXViewModel.RevoraAiConnectionState.Checking,
            ArenaXViewModel.RevoraAiConnectionState.Unverified -> {
                val label = when {
                    isHindi -> "लाइव Revora बैकएंड की जाँच हो रही है..."
                    isHinglish -> "Live Revora backend verify ho raha hai..."
                    else -> "Verifying live Revora backend..."
                }
                listOf(
                    appColors.surface,
                    appColors.divider,
                    appColors.textSecondary,
                    label
                )
            }
            is ArenaXViewModel.RevoraAiConnectionState.Unavailable -> {
                listOf(
                    FlameYellow.copy(alpha = 0.10f),
                    FlameYellow.copy(alpha = 0.35f),
                    FlameYellow,
                    connectionState.reason
                )
            }
        }
        Surface(
            color = bannerBg as Color,
            border = BorderStroke(0.5.dp, bannerBorder as Color),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("revora_ai_connection_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(bannerTextColor as Color)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = bannerText as String,
                    color = if (connectionState is ArenaXViewModel.RevoraAiConnectionState.Unavailable) {
                        appColors.textPrimary
                    } else {
                        appColors.textSecondary
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (connectionState is ArenaXViewModel.RevoraAiConnectionState.Unavailable) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = onRetryConnection,
                        color = FlameYellow.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.8.dp, FlameYellow.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("btn_revora_ai_verify_retry")
                    ) {
                        Text(
                            text = "Retry",
                            color = FlameYellow,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (messages.isEmpty() && !isLoading && errorMessage == null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(appColors.surface)
                            .border(1.dp, appColors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        RevoraLogoMark(sizeDp = 30)
                    }
                    Column {
                        Text(
                            text = when {
                                isHindi -> "नमस्ते $playerIgn! मैं Revora AI हूँ 👋"
                                isHinglish -> "Hey, I'm Revora AI 👋"
                                else -> "Hey, I'm Revora AI 👋"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = "Esports Assistant • Free Fire Coach",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = when {
                        isHindi -> "BR/CS, Solo/Duo/Squad, Rusher, Support, IGL, Sniper टिप्स और लाइव Revora टूर्नामेंट के बारे में पूछें।"
                        isHinglish -> "Your esports assistant for Free Fire. I can help with tactics, match updates, tournaments, strategies, and more."
                        else -> "Your esports assistant for Free Fire. Ask for tactics (Solo, Duo, Squad, BR, CS, Rusher, Support, IGL, Sniper) or live Revora tournament updates."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = appColors.textSecondary,
                        lineHeight = 19.sp,
                        fontSize = 13.sp
                    )
                )

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = if (isHindi) "सुझाए गए सवाल" else "TRY ASKING",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = appColors.textTertiary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestedQuestions.forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSendPrompt(suggestion) }
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("chip_revora_ai_suggestion_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = appColors.primaryAction,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = suggestion,
                                color = appColors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < suggestedQuestions.lastIndex) {
                            HorizontalDivider(color = appColors.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                        .testTag("revora_ai_message_list"),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { _, aiMsg ->
                        RevoraAiBubble(message = aiMsg)
                    }

                    if (isLoading) {
                        item(key = "revora_ai_loading") {
                            RevoraAiTypingIndicatorRow(
                                label = when {
                                    isHindi -> "लाइव डेटा व रणनीति देख रहा हूँ..."
                                    isHinglish -> "Checking live Revora data..."
                                    else -> "Thinking..."
                                }
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        item(key = "revora_ai_error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("revora_ai_error_card"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(appColors.surface)
                                            .border(1.dp, appColors.border, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        RevoraLogoMark(sizeDp = 18)
                                    }
                                    Text(
                                        text = "Revora AI",
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    )
                                }
                                Column(modifier = Modifier.padding(start = 34.dp)) {
                                    Text(
                                        text = errorMessage,
                                        color = appColors.textSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onRetry() }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                            .testTag("btn_revora_ai_retry"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Retry",
                                            tint = appColors.primaryAction,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Retry",
                                            color = appColors.primaryAction,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isNearBottom && listItemCount > 0) {
                    ChatJumpToLatestPill(
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem((listItemCount - 1).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                    )
                }
            }
        }

        // Quick-prompt horizontal strip when in active conversation and keyboard is closed
        if (messages.isNotEmpty() && !isKeyboardOpen) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appColors.background)
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(suggestedQuestions.take(4)) { idx, quickPrompt ->
                    Surface(
                        onClick = { if (!isLoading) onSendPrompt(quickPrompt) },
                        color = appColors.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, appColors.border),
                        modifier = Modifier.testTag("chip_revora_ai_quick_$idx")
                    ) {
                        Text(
                            text = quickPrompt,
                            color = appColors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Composer
        Surface(
            color = appColors.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = appColors.divider.copy(alpha = 0.7f), thickness = 0.5.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    ChatComposerBar(
                        value = textInput,
                        onValueChange = onTextInputChange,
                        placeholderText = when {
                            isHindi -> "Revora AI से कुछ भी पूछें..."
                            isHinglish -> "Ask Revora AI anything..."
                            else -> "Ask Revora AI anything..."
                        },
                        onSend = {
                            if (textInput.isNotBlank() && !isLoading) {
                                onSendPrompt(textInput)
                            }
                        },
                        isKeyboardOpen = isKeyboardOpen,
                        rowTestTag = "row_revora_ai_composer",
                        inputTestTag = "input_revora_ai",
                        sendButtonTestTag = "btn_send_revora_ai",
                        onAttachImageClick = null
                    )
                }
            }
        }
    }
}

@Composable
private fun RevoraAiTypingIndicatorRow(label: String) {
    val appColors = LocalAppColors.current
    var activeDot by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(260L)
            activeDot = (activeDot + 1) % 3
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("revora_ai_loading_indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(appColors.surface)
                .border(1.dp, appColors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            RevoraLogoMark(sizeDp = 18)
        }
        Text(
            text = "Revora AI",
            color = appColors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (idx in 0 until 3) {
                val alpha = if (activeDot == idx) 1f else 0.3f
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .graphicsLayer { this.alpha = alpha }
                        .clip(CircleShape)
                        .background(appColors.primaryAction)
                )
            }
        }
        Text(
            text = label,
            color = appColors.textTertiary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun RevoraAiBubble(message: ArenaXViewModel.RevoraAiMessageUiState) {
    val appColors = LocalAppColors.current
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }

    if (message.isUser) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxBubbleWidth = (maxWidth * 0.78f).coerceIn(180.dp, 440.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    modifier = Modifier.widthIn(min = 72.dp, max = maxBubbleWidth),
                    color = appColors.primaryAction,
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 6.dp
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color.White,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = timeStr,
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 9.5.sp
                            )
                            Icon(
                                imageVector = RevoraIcons.MessageSent,
                                contentDescription = "Sent",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
        }
    } else {
        // Open Editorial Assistant Layout matching Figma Col 6
        val lines = remember(message.text) {
            message.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        val hasStructuredSteps = lines.size > 1 && lines.any { line ->
            Regex("^\\d+[.)]\\s+.*").matches(line) || line.startsWith("Pro Tip:", ignoreCase = true)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(appColors.surface)
                        .border(1.dp, appColors.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    RevoraLogoMark(sizeDp = 18)
                }
                Text(
                    text = "Revora AI",
                    color = appColors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
                Text(
                    text = timeStr,
                    color = appColors.textTertiary,
                    fontSize = 10.5.sp
                )
                if (message.liveTournamentCount > 0 || message.liveChampionshipCount > 0) {
                    Text(
                        text = "• Live Sync",
                        color = NeonGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier.padding(start = 34.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!hasStructuredSteps) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = appColors.textPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    )
                } else {
                    val stepRegex = remember { Regex("^(\\d+)[.)]\\s+(.*)$") }
                    lines.forEach { line ->
                        val stepMatch = stepRegex.find(line)
                        when {
                            stepMatch != null -> {
                                val stepNum = stepMatch.groupValues[1]
                                val stepBody = stepMatch.groupValues[2]
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(appColors.primaryAction.copy(alpha = 0.18f))
                                            .border(0.75.dp, appColors.primaryAction.copy(alpha = 0.45f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stepNum,
                                            color = appColors.primaryAction,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    Text(
                                        text = stepBody,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = appColors.textPrimary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            line.startsWith("Pro Tip:", ignoreCase = true) -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(appColors.primaryAction.copy(alpha = 0.10f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = appColors.textPrimary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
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

// ============================================================================
// 5. WORKING FULL-SCREEN SEARCH FLOW
// ============================================================================

@Composable
private fun ChatSearchFullScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    searchError: String?,
    conversations: List<DirectConversationSummary>,
    knownPlayers: List<DirectoryPlayerPreview>,
    acceptedFriends: List<String>,
    sentRequests: List<String>,
    incomingRequests: List<String> = emptyList(),
    onOpenPersonalConversation: (peerIgn: String, peerUserId: String) -> Unit,
    onOpenPublicProfile: (peerUserId: String, peerIgn: String) -> Unit = { _, _ -> },
    onSendFriendRequest: (String) -> Unit,
    onCancelFriendRequest: (String) -> Unit = {},
    onRespondIncomingRequest: (senderIgn: String, accept: Boolean) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val appColors = LocalAppColors.current
    val cleanQuery = query.trim()

    val matchingConversations = remember(conversations, cleanQuery) {
        val base = if (cleanQuery.isBlank()) conversations
        else conversations.filter { conv ->
            conv.peerIgn.contains(cleanQuery, ignoreCase = true) ||
                conv.peerUid.contains(cleanQuery, ignoreCase = true) ||
                conv.lastMessageText.contains(cleanQuery, ignoreCase = true)
        }
        base.distinctBy {
            "${it.channelId.trim()}|${it.peerUserId.trim()}|${it.peerIgn.trim().lowercase()}"
        }
    }

    val safeSentRequests = remember(sentRequests) {
        sentRequests
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    val matchingPlayers = remember(knownPlayers, cleanQuery, acceptedFriends, sentRequests, incomingRequests) {
        if (cleanQuery.isBlank()) {
            // In Suggestions mode (blank search), exclude existing friends, pending requests, and blocked users
            knownPlayers
                .filter { player ->
                    val isFriend = acceptedFriends.any {
                        it.equals(player.ign, ignoreCase = true) ||
                            (player.userId.isNotBlank() && it.equals(player.userId, ignoreCase = true))
                    }
                    val isPending = sentRequests.any {
                        it.equals(player.ign, ignoreCase = true) ||
                            (player.userId.isNotBlank() && it.equals(player.userId, ignoreCase = true))
                    } || incomingRequests.any {
                        it.equals(player.ign, ignoreCase = true) ||
                            (player.userId.isNotBlank() && it.equals(player.userId, ignoreCase = true))
                    }
                    val isBlocked = SupabaseConfig.isUserBlockedEitherWay(player.userId, player.ign)
                    !isFriend && !isPending && !isBlocked
                }
                .distinctBy {
                    it.userId.trim().ifBlank { "${it.ign.trim()}_${it.uid.trim()}" }.lowercase()
                }
                .take(25)
        } else {
            knownPlayers
                .filter { player ->
                    player.ign.contains(cleanQuery, ignoreCase = true) ||
                        player.uid.contains(cleanQuery, ignoreCase = true) ||
                        player.squadName.contains(cleanQuery, ignoreCase = true)
                }
                .distinctBy {
                    it.userId.trim().ifBlank { "${it.ign.trim()}_${it.uid.trim()}" }.lowercase()
                }
                .sortedWith(
                    compareByDescending<DirectoryPlayerPreview> { it.ign.equals(cleanQuery, ignoreCase = true) }
                        .thenByDescending { it.ign.startsWith(cleanQuery, ignoreCase = true) }
                        .thenBy { it.ign.lowercase() }
                )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_search_fullscreen")
    ) {
        // Search Header Bar
        Surface(
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("btn_back_from_chat_search")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = appColors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = "Search by player IGN, UID, or conversation...",
                            color = appColors.placeholder,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = RevoraIcons.Search,
                            contentDescription = null,
                            tint = appColors.primaryAction,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("btn_clear_chat_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = appColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.background,
                        unfocusedContainerColor = appColors.background,
                        focusedBorderColor = appColors.primaryAction,
                        unfocusedBorderColor = appColors.border,
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_chat_search")
                )
            }
        }

        if (isSearching) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = appColors.primaryAction,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Searching Revora players...",
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary)
                )
            }
        }

        if (!searchError.isNullOrBlank()) {
            Text(
                text = searchError,
                style = MaterialTheme.typography.bodySmall.copy(color = CrimsonRed),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (cleanQuery.isNotBlank() && matchingConversations.isEmpty() && matchingPlayers.isEmpty() && !isSearching) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .testTag("chat_search_empty_state"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = RevoraIcons.Search,
                    contentDescription = null,
                    tint = appColors.textSecondary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "No results for \"$cleanQuery\"",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "You can still start a direct chat or send a friend request using their exact Player IGN.",
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onOpenPersonalConversation(cleanQuery, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("btn_search_direct_message_exact")
                    ) {
                        Text("Message $cleanQuery", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onSendFriendRequest(cleanQuery) },
                        border = BorderStroke(1.dp, appColors.primaryAction),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("btn_search_add_friend_exact")
                    ) {
                        Text("Add Friend", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .testTag("chat_search_results_list"),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (safeSentRequests.isNotEmpty()) {
                    item(key = "header_friend_requests_search") {
                        Text(
                            text = "FRIEND REQUESTS (${safeSentRequests.size})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction,
                                letterSpacing = 0.8.sp
                            )
                        )
                    }
                    itemsIndexed(
                        items = safeSentRequests,
                        key = { idx, reqIgn -> "req_search_${reqIgn.lowercase()}_$idx" }
                    ) { _, reqIgn ->
                        val reqPreview = knownPlayers.firstOrNull { it.ign.equals(reqIgn, ignoreCase = true) }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPersonalConversation(reqIgn, reqPreview?.userId.orEmpty()) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = reqPreview?.avatarUrl ?: SupabaseConfig.getUserAvatar(reqPreview?.userId, reqIgn),
                                        userId = reqPreview?.userId,
                                        ignOrName = reqIgn,
                                        sizeDp = 36.dp
                                    )
                                    Column {
                                        Text(
                                            text = reqIgn,
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Friend Request Pending",
                                            color = appColors.primaryAction,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = appColors.primaryAction.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Pending",
                                        color = appColors.primaryAction,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (matchingConversations.isNotEmpty()) {
                    item(key = "header_conversations") {
                        Text(
                            text = "PERSONAL CONVERSATIONS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textSecondary,
                                letterSpacing = 0.8.sp
                            )
                        )
                    }
                    itemsIndexed(
                        items = matchingConversations,
                        key = { idx, conv ->
                            "conv_${conv.channelId.trim().ifBlank { conv.peerUserId.trim() }.ifBlank { conv.peerIgn.trim() }}_$idx".lowercase()
                        }
                    ) { _, conv ->
                        GoogleMessagesConversationRow(
                            summary = conv,
                            onClick = { onOpenPersonalConversation(conv.peerIgn, conv.peerUserId) }
                        )
                        HorizontalDivider(
                            color = appColors.divider.copy(alpha = 0.55f),
                            thickness = 0.5.dp
                        )
                    }
                }

                if (matchingPlayers.isNotEmpty()) {
                    item(key = "header_players") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "PLAYER SUGGESTIONS (IGN & UID)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textSecondary,
                                letterSpacing = 0.8.sp
                            )
                        )
                    }
                    itemsIndexed(
                        items = matchingPlayers,
                        key = { idx, player ->
                            "player_${player.userId.trim().ifBlank { "uid_${player.uid.trim()}_${player.ign.trim()}" }}_$idx".lowercase()
                        }
                    ) { _, player ->
                        val isFriend = acceptedFriends.any { it.equals(player.ign, ignoreCase = true) }
                        val isOutgoingPending = sentRequests.any { it.equals(player.ign, ignoreCase = true) }
                        val isIncomingPending = incomingRequests.any { it.equals(player.ign, ignoreCase = true) }
                        val isBlockedEitherWay = SupabaseConfig.isUserBlockedEitherWay(player.userId, player.ign)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPublicProfile(player.userId, player.ign) }
                                .testTag("search_player_row_${player.ign}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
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
                                        sizeDp = 42.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = player.ign,
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Verified,
                                                contentDescription = null,
                                                tint = appColors.primaryAction,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = "UID: ${player.uid} • ${player.squadName} • ${player.roleLabel}",
                                            color = appColors.textSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isBlockedEitherWay) {
                                        Button(
                                            onClick = { onOpenPersonalConversation(player.ign, player.userId) },
                                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.testTag("btn_message_player_${player.ign}")
                                        ) {
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                    }

                                    when {
                                        isBlockedEitherWay -> {
                                            Surface(
                                                color = CrimsonRed.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(
                                                    text = "Blocked",
                                                    color = CrimsonRed,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        isFriend -> {
                                            Surface(
                                                color = StatusSuccess.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("badge_search_friends_${player.ign}")
                                            ) {
                                                Text(
                                                    text = "Friends",
                                                    color = StatusSuccess,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        isIncomingPending -> {
                                            Button(
                                                onClick = { onRespondIncomingRequest(player.ign, true) },
                                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier.testTag("btn_search_accept_${player.ign}")
                                            ) {
                                                Text("Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { onRespondIncomingRequest(player.ign, false) },
                                                border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.5f)),
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier.testTag("btn_search_reject_${player.ign}")
                                            ) {
                                                Text("Reject", color = CrimsonRed, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                            }
                                        }
                                        isOutgoingPending -> {
                                            OutlinedButton(
                                                onClick = { onCancelFriendRequest(player.ign) },
                                                border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.5f)),
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier.testTag("badge_search_request_sent_${player.ign}")
                                            ) {
                                                Text(
                                                    text = "Request Sent",
                                                    color = appColors.primaryAction,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                        else -> {
                                            OutlinedButton(
                                                onClick = { onSendFriendRequest(player.ign) },
                                                border = BorderStroke(1.dp, appColors.border),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                shape = RoundedCornerShape(18.dp),
                                                modifier = Modifier.testTag("btn_add_friend_${player.ign}")
                                            ) {
                                                Text("Add Friend", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 11.sp)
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

// ============================================================================
// SHARED GOOGLE MESSAGES-INSPIRED CONVERSATION ROW, BUBBLE & COMPOSER
// ============================================================================

@Composable
private fun GoogleMessagesConversationRow(
    summary: DirectConversationSummary,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    val hasUnread = summary.unreadCount > 0
    val timeLabel = remember(summary.lastMessageTimestamp) {
        if (summary.lastMessageTimestamp <= 0L) ""
        else formatConversationTimestamp(summary.lastMessageTimestamp)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 11.dp)
            .testTag("conversation_row_${summary.peerIgn}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RevoraAvatarImage(
            rawAvatarUrl = summary.peerAvatarUrl,
            userId = summary.peerUserId,
            ignOrName = summary.peerIgn,
            sizeDp = 48.dp,
            borderColor = if (hasUnread) appColors.primaryAction else appColors.border
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.peerIgn,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (hasUnread) FontWeight.Black else FontWeight.SemiBold,
                        color = appColors.textPrimary,
                        fontSize = 15.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal,
                            color = if (hasUnread) appColors.primaryAction else appColors.textTertiary,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previewPrefix = if (summary.lastSenderIsMe && summary.lastMessageTimestamp > 0L) "You: " else ""
                Text(
                    text = "$previewPrefix${summary.lastMessageText}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (hasUnread) appColors.textPrimary else appColors.textSecondary,
                        fontSize = 13.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (hasUnread) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(appColors.primaryAction),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (summary.unreadCount > 9) "9+" else "${summary.unreadCount}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatDateSeparator(timestamp: Long) {
    val appColors = LocalAppColors.current
    val label = remember(timestamp) { formatDateSeparatorLabel(timestamp) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = appColors.cardElevated,
            border = BorderStroke(0.5.dp, appColors.border),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = appColors.textSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

private fun isSameDay(ts1: Long, ts2: Long): Boolean {
    if (ts1 <= 0L || ts2 <= 0L) return false
    val c1 = Calendar.getInstance().apply { timeInMillis = ts1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = ts2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun formatDateSeparatorLabel(timestamp: Long): String {
    if (timestamp <= 0L) return "Today"
    val now = System.currentTimeMillis()
    if (isSameDay(now, timestamp)) return "Today"
    val yesterday = now - 86_400_000L
    if (isSameDay(yesterday, timestamp)) return "Yesterday"
    return SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(timestamp))
}

private fun formatConversationTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    return if (isSameDay(now, timestamp)) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
    } else {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
    }
}

@Composable
private fun SupportDeskView(
    currentUserId: String,
    tickets: List<SupportTicketEntity>,
    selectedTicketId: String?,
    messages: List<ChatMessageEntity>,
    onSelectTicket: (String) -> Unit,
    onCreateTicketClick: () -> Unit,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendMessage: (String) -> Boolean,
    isKeyboardOpen: Boolean
) {
    val ticketListState = rememberLazyListState()
    val appColors = LocalAppColors.current

    LaunchedEffect(messages.size, selectedTicketId, isKeyboardOpen) {
        if (messages.isNotEmpty()) {
            ticketListState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YOUR SUPPORT TICKETS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    color = appColors.primaryAction,
                    letterSpacing = 1.sp
                )
            )

            Button(
                onClick = onCreateTicketClick,
                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (isKeyboardOpen) 2.dp else 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .height(if (isKeyboardOpen) 30.dp else 34.dp)
                    .testTag("btn_open_new_ticket")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("NEW TICKET", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(if (isKeyboardOpen) 4.dp else 8.dp))

        if (tickets.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = BorderStroke(1.dp, appColors.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (isKeyboardOpen) 12.dp else 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No Support Tickets Yet",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Need assistance with a tournament, wallet deposit, or match room? Tap 'NEW TICKET' above to contact Revora staff.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(modifier = Modifier.height(if (isKeyboardOpen) 6.dp else 10.dp))
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tickets) { ticket ->
                    val isSelected = ticket.id == selectedTicketId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) appColors.primaryAction.copy(alpha = 0.14f) else appColors.surface)
                            .border(1.dp, if (isSelected) appColors.primaryAction else appColors.border, RoundedCornerShape(8.dp))
                            .clickable { onSelectTicket(ticket.id) }
                            .padding(
                                horizontal = 10.dp,
                                vertical = if (isKeyboardOpen) 5.dp else 7.dp
                            )
                    ) {
                        Column {
                            Text(
                                text = "#${ticket.id.takeLast(4)} • ${ticket.category}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) appColors.primaryAction else appColors.textSecondary,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1
                            )
                            if (!isKeyboardOpen) {
                                Text(
                                    text = ticket.status,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (ticket.status == "RESOLVED") NeonGreen else FlameYellow,
                                        fontSize = 9.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(if (isKeyboardOpen) 4.dp else 8.dp))
        }

        LazyColumn(
            state = ticketListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(messages) { idx, msg ->
                val prev = messages.getOrNull(idx - 1)
                val isConsecutive = prev != null && prev.senderId == msg.senderId
                val isOwn = currentUserId.isNotBlank() && msg.senderId == currentUserId
                ChatBubble(
                    message = msg,
                    isOwnMessage = isOwn,
                    showSenderHeader = !isOwn && !isConsecutive,
                    showAvatar = !isOwn && !isConsecutive,
                    isGroupedWithPrev = isConsecutive,
                    isGroupedWithNext = false
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isKeyboardOpen) 4.dp else 6.dp))

        if (selectedTicketId != null) {
            ChatComposerBar(
                value = textInput,
                onValueChange = onTextInputChange,
                placeholderText = "Reply to support staff...",
                onSend = {
                    if (textInput.isNotBlank() && onSendMessage(textInput)) {
                        onTextInputChange("")
                    }
                },
                isKeyboardOpen = isKeyboardOpen,
                rowTestTag = "row_ticket_reply_composer",
                inputTestTag = "input_ticket_reply",
                sendButtonTestTag = "btn_send_ticket_reply"
            )
        }
    }
}

@Composable
private fun ChatComposerBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholderText: String,
    onSend: () -> Unit,
    isKeyboardOpen: Boolean,
    rowTestTag: String,
    inputTestTag: String,
    sendButtonTestTag: String,
    onAttachImageClick: (() -> Unit)? = null
) {
    val appColors = LocalAppColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val canSend = value.trim().isNotEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 2.dp,
                bottom = if (isKeyboardOpen) 4.dp else 8.dp
            )
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onAttachImageClick != null) {
            IconButton(
                onClick = onAttachImageClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(appColors.surface)
                    .border(1.dp, appColors.border, CircleShape)
                    .testTag("btn_chat_attach_image")
            ) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = "Attach Image",
                    tint = appColors.primaryAction,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp, max = 104.dp)
                .testTag(inputTestTag),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = appColors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp
            ),
            cursorBrush = SolidColor(appColors.primaryAction),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            maxLines = 4,
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp, max = 104.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(appColors.surface)
                        .border(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) appColors.primaryAction else appColors.border,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholderText,
                            color = appColors.placeholder,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        )

        Spacer(modifier = Modifier.width(8.dp))

        IconButton(
            onClick = { if (canSend) onSend() },
            enabled = canSend,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (canSend) appColors.primaryAction
                    else appColors.surface
                )
                .border(
                    width = 1.dp,
                    color = if (canSend) appColors.primaryAction else appColors.border,
                    shape = CircleShape
                )
                .testTag(sendButtonTestTag)
        ) {
            Icon(
                imageVector = RevoraIcons.SendMessage,
                contentDescription = "Send",
                tint = if (canSend) Color.White else appColors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    isOwnMessage: Boolean = false,
    showSenderHeader: Boolean = true,
    showAvatar: Boolean = true,
    isGroupedWithPrev: Boolean = false,
    isGroupedWithNext: Boolean = false,
    isSending: Boolean = false,
    isFailed: Boolean = false,
    uploadProgress: Float? = null,
    uploadStatusText: String? = null,
    uploadErrorText: String? = null,
    isAdminUser: Boolean = false,
    onRetry: (() -> Unit)? = null,
    onSenderClick: (() -> Unit)? = null,
    onImageClick: ((String) -> Unit)? = null,
    onDeleteMessage: (() -> Unit)? = null,
    onAdminModerateMessage: ((String) -> Unit)? = null,
    onViewSquadInvite: ((String) -> Unit)? = null,
    onRequestJoinSquadInvite: ((String) -> Unit)? = null
) {
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeStr = timeFormat.format(Date(message.timestamp))
    val appColors = LocalAppColors.current
    var showContextMenu by remember { mutableStateOf(false) }

    if (message.isSystemMessage) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = appColors.surface,
                border = BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.primaryAction, fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    } else {
        val normalizedRole = message.senderRole.trim().uppercase()
        val isAdminRole = normalizedRole == "ADMIN" || normalizedRole == "SUPER_ADMIN"
        val isOrganizerRole = normalizedRole == "ORGANIZER"
        val isLeaderRole = normalizedRole == "LEADER"

        val bubbleBg = when {
            message.isDeleted -> appColors.surface.copy(alpha = 0.55f)
            isOwnMessage -> appColors.primaryAction
            isAdminRole -> appColors.cardElevated
            else -> appColors.surface
        }
        val bubbleTextColor = when {
            message.isDeleted -> appColors.textTertiary
            isOwnMessage -> Color.White
            else -> appColors.textPrimary
        }
        val subTextColor = if (isOwnMessage && !message.isDeleted) {
            Color.White.copy(alpha = 0.85f)
        } else {
            appColors.textTertiary
        }

        val bubbleShape = RoundedCornerShape(
            topStart = if (!isOwnMessage && isGroupedWithPrev) 5.dp else 18.dp,
            topEnd = if (isOwnMessage && isGroupedWithPrev) 5.dp else 18.dp,
            bottomStart = if (!isOwnMessage && isGroupedWithNext) 5.dp else 18.dp,
            bottomEnd = if (isOwnMessage && isGroupedWithNext) 5.dp else 18.dp
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxBubbleWidth = (maxWidth * 0.78f).coerceIn(220.dp, 460.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isGroupedWithPrev) 2.dp else 7.dp),
                horizontalArrangement = if (isOwnMessage) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.Top
            ) {
                if (!isOwnMessage) {
                    if (showAvatar) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .then(if (onSenderClick != null) Modifier.clickable { onSenderClick() } else Modifier)
                        ) {
                            RevoraAvatarImage(
                                rawAvatarUrl = SupabaseConfig.getUserAvatar(message.senderId, message.senderName),
                                userId = message.senderId,
                                ignOrName = message.senderName.ifBlank { "Player" },
                                sizeDp = 30.dp,
                                borderColor = when {
                                    isAdminRole -> appColors.primaryAction.copy(alpha = 0.65f)
                                    isOrganizerRole -> ElectricCyan
                                    else -> appColors.border
                                }
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(30.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box {
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 84.dp, max = maxBubbleWidth)
                            .then(
                                if (isFailed && onRetry != null) Modifier.clickable { onRetry() }
                                else if (!message.isDeleted && (isOwnMessage || isAdminUser)) Modifier.combinedClickable(
                                    onClick = { showContextMenu = true },
                                    onLongClick = { showContextMenu = true }
                                )
                                else Modifier
                            ),
                        color = bubbleBg,
                        border = if (isOwnMessage && !message.isDeleted) null else BorderStroke(
                            1.dp,
                            when {
                                isAdminRole -> appColors.primaryAction.copy(alpha = 0.35f)
                                isOrganizerRole -> ElectricCyan.copy(alpha = 0.4f)
                                else -> appColors.border
                            }
                        ),
                        shape = bubbleShape
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)) {
                            if (showSenderHeader) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = if (onSenderClick != null) Modifier.clickable { onSenderClick() } else Modifier
                                ) {
                                    Text(
                                        text = if (isOwnMessage) "You" else message.senderName.ifBlank { "Player" },
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isOwnMessage && !message.isDeleted -> Color.White
                                            isAdminRole -> appColors.textPrimary
                                            isOrganizerRole -> ElectricCyan
                                            else -> appColors.primaryAction
                                        },
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isAdminRole || isOrganizerRole || isLeaderRole) {
                                        val badgeLabel = when {
                                            isAdminRole -> "ADMIN"
                                            isOrganizerRole -> "ORGANIZER"
                                            else -> "IGL"
                                        }
                                        val badgeBg = when {
                                            isOwnMessage && !message.isDeleted -> Color.White.copy(alpha = 0.22f)
                                            isAdminRole -> appColors.surface
                                            isOrganizerRole -> ElectricCyan.copy(alpha = 0.18f)
                                            else -> FlameYellow.copy(alpha = 0.16f)
                                        }
                                        val badgeColor = when {
                                            isOwnMessage && !message.isDeleted -> Color.White
                                            isAdminRole -> appColors.textPrimary
                                            isOrganizerRole -> ElectricCyan
                                            else -> FlameYellow
                                        }
                                        Surface(
                                            color = badgeBg,
                                            border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.4f)),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (isAdminRole) {
                                                    Icon(
                                                        imageVector = Icons.Default.Verified,
                                                        contentDescription = null,
                                                        tint = badgeColor,
                                                        modifier = Modifier.size(9.dp)
                                                    )
                                                }
                                                Text(
                                                    text = badgeLabel,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = badgeColor
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                            }

                        if (message.isDeleted) {
                            val deletedPlaceholder = if (
                                message.message.contains("admin", ignoreCase = true) ||
                                message.message.contains("moderator", ignoreCase = true)
                            ) {
                                "This message was deleted by the admin."
                            } else {
                                "This message was deleted by the user."
                            }
                            Text(
                                text = deletedPlaceholder,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = bubbleTextColor,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            )
                        } else {
                            // Attached image thumbnail (renders thumbnail in bubble, opens full image on click, or retries when failed)
                            val thumbOrFullUrl = message.thumbnailUrl?.takeIf { it.isNotBlank() }
                                ?: message.imageUrl?.takeIf { it.isNotBlank() }
                            val fullViewerUrl = message.imageUrl?.takeIf { it.isNotBlank() }
                                ?: thumbOrFullUrl
                            if (thumbOrFullUrl != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 220.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.2f))
                                        .clickable {
                                            if (isFailed && onRetry != null) {
                                                onRetry()
                                            } else if (!isSending && fullViewerUrl != null) {
                                                onImageClick?.invoke(fullViewerUrl)
                                            }
                                        }
                                ) {
                                    RevoraNetworkImage(
                                        rawUrlOrPath = thumbOrFullUrl,
                                        contentDescription = "Chat image attachment",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        allowLocalPreviewUri = isSending || isFailed || SupabaseConfig.isLocalDeviceUri(thumbOrFullUrl)
                                    )
                                    if (isSending) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.48f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                if (uploadProgress != null && uploadProgress > 0f) {
                                                    CircularProgressIndicator(
                                                        progress = { uploadProgress.coerceIn(0.05f, 1f) },
                                                        color = Color.White,
                                                        strokeWidth = 2.5.dp,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                } else {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        strokeWidth = 2.5.dp,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                }
                                                if (!uploadStatusText.isNullOrBlank()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = uploadStatusText,
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    } else if (isFailed) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.56f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = "Retry image upload",
                                                    tint = FlameYellow,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Tap to retry image",
                                                    color = FlameYellow,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (!uploadErrorText.isNullOrBlank()) {
                                                    Text(
                                                        text = uploadErrorText,
                                                        color = Color.White.copy(alpha = 0.9f),
                                                        fontSize = 9.5.sp,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (message.message.isNotBlank() && message.message != "[Image]") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }

                            if (message.message.startsWith("[SQUAD_INVITE|")) {
                                val rawHeader = message.message.substringAfter("[SQUAD_INVITE|").substringBefore("]")
                                val parts = rawHeader.split("|")
                                val invTeamId = parts.getOrNull(0).orEmpty()
                                val invTeamName = parts.getOrNull(1).orEmpty().ifBlank { "Revora Squad" }
                                val invTeamTag = parts.getOrNull(2).orEmpty().ifBlank { "RV" }
                                val invLeader = parts.getOrNull(3).orEmpty().ifBlank { message.senderName }
                                val invMode = parts.getOrNull(4).orEmpty().ifBlank { "BR Squad" }
                                val invMembers = parts.getOrNull(5).orEmpty().ifBlank { "1" }
                                val invMax = parts.getOrNull(6).orEmpty().ifBlank { "4" }
                                val invLogo = parts.getOrNull(7).orEmpty().ifBlank {
                                    SupabaseConfig.getTeamLogo(invTeamId, invTeamName)
                                }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .testTag("card_chat_squad_invite_$invTeamId"),
                                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            RevoraAvatarImage(
                                                rawAvatarUrl = invLogo,
                                                userId = invTeamId,
                                                ignOrName = invTeamTag,
                                                sizeDp = 36.dp,
                                                borderColor = ElectricCyan
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "SQUAD INVITATION",
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 9.sp,
                                                    letterSpacing = 0.6.sp
                                                )
                                                Text(
                                                    text = "$invTeamName [$invTeamTag]",
                                                    color = appColors.textPrimary,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Leader: $invLeader • $invMembers/$invMax • $invMode",
                                                    color = appColors.textSecondary,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { if (invTeamId.isNotBlank()) onViewSquadInvite?.invoke(invTeamId) },
                                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.weight(1f).height(30.dp)
                                            ) {
                                                Text("View Squad", color = ElectricCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                            if (!isOwnMessage) {
                                                Button(
                                                    onClick = { if (invTeamId.isNotBlank()) onRequestJoinSquadInvite?.invoke(invTeamId) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.weight(1f).height(30.dp)
                                                ) {
                                                    Text("Request to Join", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (message.message.isNotBlank() &&
                                (message.message != "[Image]" || (message.imageUrl.isNullOrBlank() && message.thumbnailUrl.isNullOrBlank()))
                            ) {
                                Text(
                                    text = message.message,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = bubbleTextColor,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (isFailed) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Failed",
                                    tint = FlameYellow,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Failed • Tap to retry",
                                    color = FlameYellow,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else if (isSending) {
                                Text(
                                    text = uploadStatusText ?: "Sending...",
                                    color = subTextColor,
                                    fontSize = 9.5.sp
                                )
                            } else {
                                Text(
                                    text = timeStr,
                                    color = subTextColor,
                                    fontSize = 9.5.sp
                                )
                                if (isOwnMessage && !message.isDeleted) {
                                    Icon(
                                        imageVector = RevoraIcons.MessageSent,
                                        contentDescription = "Sent",
                                        tint = subTextColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "Sent",
                                        color = subTextColor,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { showContextMenu = true }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Message options",
                                            tint = subTextColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                    // Message Actions Dropdown (Delete own / Admin moderate)
                    DropdownMenu(
                        expanded = showContextMenu,
                        onDismissRequest = { showContextMenu = false }
                    ) {
                        if (isOwnMessage && !message.isDeleted && onDeleteMessage != null) {
                            DropdownMenuItem(
                                text = { Text("Delete Message") },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CrimsonRed) },
                                onClick = {
                                    showContextMenu = false
                                    onDeleteMessage()
                                }
                            )
                        }
                        if (isAdminUser && !message.isDeleted && onAdminModerateMessage != null) {
                            DropdownMenuItem(
                                text = { Text("Moderate (Admin Delete)") },
                                leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, tint = CrimsonRed) },
                                onClick = {
                                    showContextMenu = false
                                    onAdminModerateMessage("Violates tournament chat rules")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRequestsDialog(
    currentUserId: String = "",
    knownPlayers: List<DirectoryPlayerPreview>,
    remoteFriendRequests: List<com.example.data.remote.dto.FriendRequestDto> = emptyList(),
    sentRequests: List<String>,
    acceptedFriends: List<String>,
    blockedPlayers: List<String>,
    onSendRequest: (String) -> Unit,
    onAcceptRequest: (String) -> Unit,
    onCancelOrRejectRequest: (String) -> Unit,
    onStartPersonalChat: (String) -> Unit,
    onOpenPlayerProfile: (userId: String, ign: String) -> Unit = { _, _ -> },
    onToggleBlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    var targetIgnOrUid by remember { mutableStateOf("") }

    val matchingPlayers = remember(knownPlayers, targetIgnOrUid, acceptedFriends, sentRequests, blockedPlayers, remoteFriendRequests, currentUserId) {
        if (targetIgnOrUid.isBlank()) {
            // Exclude current user, existing friends, pending incoming/outgoing requests, and blocked users from Suggestions
            knownPlayers
                .filter { player ->
                    val isSelf = currentUserId.isNotBlank() && player.userId.equals(currentUserId, ignoreCase = true)
                    val isFriend = acceptedFriends.any { it.equals(player.ign, ignoreCase = true) } ||
                        remoteFriendRequests.any { r ->
                            r.status.equals("ACCEPTED", ignoreCase = true) && (
                                (player.userId.isNotBlank() && (r.effectiveSenderId.equals(player.userId, ignoreCase = true) || r.effectiveRecipientId.equals(player.userId, ignoreCase = true))) ||
                                    r.senderIgn.equals(player.ign, ignoreCase = true) ||
                                    r.recipientIgn.equals(player.ign, ignoreCase = true)
                                )
                        }
                    val isPending = sentRequests.any { it.equals(player.ign, ignoreCase = true) } ||
                        remoteFriendRequests.any { r ->
                            r.status.equals("PENDING", ignoreCase = true) && (
                                (player.userId.isNotBlank() && (r.effectiveSenderId.equals(player.userId, ignoreCase = true) || r.effectiveRecipientId.equals(player.userId, ignoreCase = true))) ||
                                    r.senderIgn.equals(player.ign, ignoreCase = true) ||
                                    r.recipientIgn.equals(player.ign, ignoreCase = true)
                                )
                        }
                    val isBlocked = blockedPlayers.any { it.equals(player.ign, ignoreCase = true) } ||
                        SupabaseConfig.isUserBlockedEitherWay(player.userId, player.ign)
                    !isSelf && !isFriend && !isPending && !isBlocked
                }
                .distinctBy { it.userId.ifBlank { it.ign }.lowercase() }
                .take(12)
        } else {
            knownPlayers
                .filter {
                    it.ign.contains(targetIgnOrUid, ignoreCase = true) ||
                        it.uid.contains(targetIgnOrUid, ignoreCase = true) ||
                        it.squadName.contains(targetIgnOrUid, ignoreCase = true)
                }
                .distinctBy { it.userId.ifBlank { it.ign }.lowercase() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp))
                .testTag("dialog_friend_requests"),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Friend Requests & Players",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Friend requests at top • Discover player suggestions below",
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                OutlinedTextField(
                    value = targetIgnOrUid,
                    onValueChange = { targetIgnOrUid = it },
                    label = { Text("Search Player IGN or Game UID") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = appColors.primaryAction) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (targetIgnOrUid.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val clean = targetIgnOrUid.trim()
                                if (clean.isNotBlank()) {
                                    onStartPersonalChat(clean)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Message Privately", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val clean = targetIgnOrUid.trim()
                                if (clean.isNotBlank()) {
                                    onSendRequest(clean)
                                    targetIgnOrUid = ""
                                }
                            },
                            border = BorderStroke(1.dp, appColors.primaryAction),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Send Request", color = appColors.primaryAction, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // =========================================================================
                // 1. FRIEND REQUESTS SECTION AT THE VERY TOP (Incoming & Outgoing Requests)
                // =========================================================================
                Surface(
                    color = appColors.primaryAction.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.30f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("section_friend_requests_top")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FRIEND REQUESTS (${sentRequests.size})",
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction,
                                fontSize = 11.sp
                            )
                            if (sentRequests.isNotEmpty()) {
                                Surface(
                                    color = appColors.primaryAction,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${sentRequests.size} Active",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (sentRequests.isEmpty()) {
                            Text(
                                text = "No pending friend requests right now. Check out player suggestions below to connect!",
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        } else {
                            sentRequests.toList().forEach { reqIgn ->
                                val matchingRemoteReq = remoteFriendRequests.firstOrNull { r ->
                                    r.status.equals("PENDING", ignoreCase = true) && (
                                        r.senderIgn.equals(reqIgn, ignoreCase = true) ||
                                            r.recipientIgn.equals(reqIgn, ignoreCase = true) ||
                                            r.effectiveSenderId.equals(reqIgn, ignoreCase = true) ||
                                            r.effectiveRecipientId.equals(reqIgn, ignoreCase = true)
                                        )
                                }
                                val isOutgoingFromMe = matchingRemoteReq != null &&
                                    currentUserId.isNotBlank() &&
                                    matchingRemoteReq.effectiveSenderId.equals(currentUserId, ignoreCase = true)
                                val peerUserId = when {
                                    matchingRemoteReq == null -> knownPlayers.firstOrNull { it.ign.equals(reqIgn, ignoreCase = true) }?.userId.orEmpty()
                                    isOutgoingFromMe -> matchingRemoteReq.effectiveRecipientId
                                    else -> matchingRemoteReq.effectiveSenderId
                                }

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                                    border = BorderStroke(1.dp, appColors.border),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onOpenPlayerProfile(peerUserId, reqIgn) }
                                        ) {
                                            RevoraAvatarImage(
                                                rawAvatarUrl = SupabaseConfig.getUserAvatar(peerUserId, reqIgn),
                                                userId = peerUserId,
                                                ignOrName = reqIgn,
                                                sizeDp = 34.dp
                                            )
                                            Column {
                                                Text(
                                                    text = reqIgn,
                                                    color = appColors.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (isOutgoingFromMe) "Outgoing Request • Pending" else "Incoming Friend Request",
                                                    color = if (isOutgoingFromMe) appColors.textSecondary else appColors.primaryAction,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (!isOutgoingFromMe) {
                                                OutlinedButton(
                                                    onClick = { onAcceptRequest(reqIgn) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    border = BorderStroke(1.dp, StatusSuccess)
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(12.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Accept", color = StatusSuccess, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { onCancelOrRejectRequest(reqIgn) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.6f))
                                            ) {
                                                Text(
                                                    text = if (isOutgoingFromMe) "Cancel" else "Decline",
                                                    color = CrimsonRed,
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
                }

                // =========================================================================
                // 2. CONNECTED FRIENDS SECTION
                // =========================================================================
                if (acceptedFriends.isNotEmpty()) {
                    Text(
                        text = "YOUR FRIENDS (${acceptedFriends.size})",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        fontSize = 11.sp
                    )
                    acceptedFriends.toList().forEach { friendIgn ->
                        val friendPreview = knownPlayers.firstOrNull { it.ign.equals(friendIgn, ignoreCase = true) }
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenPlayerProfile(friendPreview?.userId.orEmpty(), friendIgn) }
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = SupabaseConfig.getUserAvatar(friendPreview?.userId, friendIgn),
                                        userId = friendPreview?.userId,
                                        ignOrName = friendIgn,
                                        sizeDp = 36.dp,
                                        borderColor = StatusSuccess
                                    )
                                    Column {
                                        Text(friendIgn, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                                        Text("Connected Friend • Tap to view profile", color = StatusSuccess, fontSize = 10.sp)
                                    }
                                }
                                Button(
                                    onClick = { onStartPersonalChat(friendIgn) },
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Chat", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // 3. PLAYER SUGGESTIONS SECTION BELOW FRIEND REQUESTS
                // =========================================================================
                if (matchingPlayers.isNotEmpty()) {
                    HorizontalDivider(color = appColors.divider)
                    Text(
                        text = "PLAYER SUGGESTIONS (${matchingPlayers.size})",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("section_player_suggestions_below")
                    )
                    matchingPlayers.forEach { player ->
                        val isFriend = acceptedFriends.any { it.equals(player.ign, ignoreCase = true) }
                        val isPending = sentRequests.any { it.equals(player.ign, ignoreCase = true) }
                        val isBlocked = blockedPlayers.any { it.equals(player.ign, ignoreCase = true) } ||
                            SupabaseConfig.isUserBlockedEitherWay(player.userId, player.ign)
                        val incomingPendingReq = remoteFriendRequests.firstOrNull { r ->
                            r.status.equals("PENDING", ignoreCase = true) &&
                                currentUserId.isNotBlank() &&
                                r.effectiveRecipientId.equals(currentUserId, ignoreCase = true) && (
                                    r.senderIgn.equals(player.ign, ignoreCase = true) ||
                                        r.effectiveSenderId.equals(player.userId, ignoreCase = true)
                                    )
                        }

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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenPlayerProfile(player.userId, player.ign) }
                                ) {
                                    RevoraAvatarImage(
                                        rawAvatarUrl = player.avatarUrl,
                                        userId = player.userId,
                                        ignOrName = player.ign,
                                        sizeDp = 38.dp
                                    )
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(player.ign, fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                            Icon(Icons.Default.Verified, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(12.dp))
                                        }
                                        Text(
                                            text = "UID: ${player.uid} • ${player.preferredMode}",
                                            color = appColors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (!isBlocked) {
                                        OutlinedButton(
                                            onClick = { onStartPersonalChat(player.ign) },
                                            border = BorderStroke(1.dp, appColors.border),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text("Message", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = appColors.primaryAction)
                                        }
                                    }

                                    when {
                                        isBlocked -> {
                                            Surface(
                                                color = CrimsonRed.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "Blocked",
                                                    color = CrimsonRed,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        isFriend -> {
                                            Surface(
                                                color = StatusSuccess.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "Friends",
                                                    color = StatusSuccess,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        incomingPendingReq != null -> {
                                            Button(
                                                onClick = { onAcceptRequest(player.ign) },
                                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text("Accept Request", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                        isPending -> {
                                            OutlinedButton(
                                                onClick = { onCancelOrRejectRequest(player.ign) },
                                                border = BorderStroke(1.dp, appColors.border),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text("Request Sent", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = appColors.textSecondary)
                                            }
                                        }
                                        else -> {
                                            Button(
                                                onClick = { onSendRequest(player.ign) },
                                                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text("Add Friend", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { onToggleBlock(player.ign) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = if (isBlocked) "Unblock User" else "Block User",
                                            tint = if (isBlocked) CrimsonRed else appColors.textTertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (blockedPlayers.isNotEmpty()) {
                    HorizontalDivider(color = appColors.divider)
                    Text(
                        text = "BLOCKED PLAYERS (${blockedPlayers.size})",
                        fontWeight = FontWeight.Bold,
                        color = CrimsonRed,
                        fontSize = 11.sp
                    )
                    blockedPlayers.toList().forEach { blocked ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(blocked, color = appColors.textSecondary, fontSize = 11.sp)
                            OutlinedButton(
                                onClick = { onToggleBlock(blocked) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Unblock", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = appColors.textPrimary)
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close", color = appColors.textPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
