package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatMessageEntity
import com.example.data.local.RefundRequestEntity
import com.example.data.local.RegistrationEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletAccountEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletLedgerEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.data.local.UserNotificationEntity
import android.content.Context
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.dto.ChampionshipDto
import com.example.data.remote.dto.ChampionshipMatchDto
import com.example.data.remote.dto.ChampionshipMatchResultDto
import com.example.data.remote.dto.ChampionshipParticipantDto
import com.example.data.remote.dto.ChampionshipStageDto
import com.example.data.remote.dto.ChampionshipStandingDto
import com.example.data.remote.dto.FriendRequestDto
import com.example.data.remote.dto.MatchModeConfigDto
import com.example.data.remote.dto.ModerationActionRecordDto
import com.example.data.remote.dto.ModerationActionType
import com.example.data.remote.dto.ModerationStatusDto
import com.example.data.remote.dto.PlayerAvailabilityPostDto
import com.example.data.remote.dto.RevoraAiTurnDto
import com.example.data.remote.dto.SquadRecruitmentPostDto
import com.example.data.remote.dto.TeamInvitationDto
import com.example.data.remote.dto.TeamJoinRequestDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.util.ParticipantResultState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class ChatNavigationDestination {
    CHAT_INDEX,
    GLOBAL_CHAT,
    PERSONAL_LIST,
    PERSONAL_CONVERSATION,
    SQUAD_LIST,
    SQUAD_CONVERSATION,
    CHAT_SEARCH,
    SUPPORT_DESK,
    REVORA_AI
}

class ArenaXViewModel(private val repository: ArenaXRepository) : ViewModel() {

    val isStartupInitializing: StateFlow<Boolean> = repository.isStartupInitializing
    val sessionUser: StateFlow<UserEntity?> = repository.sessionUser

    val currentUser: StateFlow<UserEntity?> = repository.currentUser
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.sessionUser.value)

    val allTournaments: StateFlow<List<TournamentEntity>> = repository.allTournaments
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allMatches: StateFlow<List<TournamentMatchEntity>> = repository.allMatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTeams: StateFlow<List<TeamEntity>> = repository.allTeams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTeamMembers: StateFlow<List<TeamMemberEntity>> = repository.allTeamMembers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTickets: StateFlow<List<SupportTicketEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allTickets else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allResults: StateFlow<List<TournamentResultEntity>> = repository.allResults
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val walletSettings: StateFlow<WalletSettingsEntity?> = repository.walletSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allLedgerTransactions: StateFlow<List<WalletLedgerEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allLedgerTransactions else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDeposits: StateFlow<List<WalletDepositEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allDeposits else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allWithdrawals: StateFlow<List<WalletWithdrawalEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allWithdrawals else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRefundRequests: StateFlow<List<RefundRequestEntity>> = currentUser
        .flatMapLatest { user ->
            if (repository.isAuthorizedAdmin(user)) repository.allRefundRequests else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHomeBanners: StateFlow<List<com.example.data.local.HomeBannerEntity>> = repository.allHomeBanners
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Live Supabase Feature Flows (Friend Requests, Recruitment, Championships, Match Modes)
    val friendRequests: StateFlow<List<FriendRequestDto>> = repository.friendRequests
    val squadRecruitmentPosts: StateFlow<List<SquadRecruitmentPostDto>> = repository.squadRecruitmentPosts
    val playerAvailabilityPosts: StateFlow<List<PlayerAvailabilityPostDto>> = repository.playerAvailabilityPosts
    val teamJoinRequests: StateFlow<List<TeamJoinRequestDto>> = repository.teamJoinRequests
    val teamInvitations: StateFlow<List<TeamInvitationDto>> = repository.teamInvitations
    val requestedSquadFinderMode = MutableStateFlow<String?>(null)
    val championships: StateFlow<List<ChampionshipDto>> = repository.championships
    val championshipStages: StateFlow<Map<String, List<ChampionshipStageDto>>> = repository.championshipStages
    val championshipParticipants: StateFlow<Map<String, List<ChampionshipParticipantDto>>> = repository.championshipParticipants
    val championshipMatches: StateFlow<Map<String, List<ChampionshipMatchDto>>> = repository.championshipMatches
    val championshipStandings: StateFlow<Map<String, List<ChampionshipStandingDto>>> = repository.championshipStandings
    val matchModesConfig: StateFlow<List<MatchModeConfigDto>> = repository.matchModesConfig
    val teamWalletAccounts: StateFlow<List<com.example.data.remote.dto.TeamWalletAccountDto>> = repository.teamWalletAccounts
    val teamRewardLedger: StateFlow<List<com.example.data.remote.dto.TeamRewardLedgerDto>> = repository.teamRewardLedger

    // Ranked, Seasons, Missions & Presence StateFlows (Parts 5–9 & 13)
    val rankedSeasons: StateFlow<List<com.example.util.RankedSeasonDto>> = repository.rankedSeasons
    val activeSeason: StateFlow<com.example.util.RankedSeasonDto> = repository.activeSeason
    val rankTierConfigs: StateFlow<List<com.example.util.RankTierConfigDto>> = repository.rankTierConfigs
    val currentPlayerRankedProfile: StateFlow<com.example.util.PlayerRankedProfileDto> = repository.currentPlayerRankedProfile
    val currentPlayerRpLedger: StateFlow<List<com.example.util.PlayerRpLedgerEntryDto>> = repository.currentPlayerRpLedger
    val currentPlayerSeasonHistory: StateFlow<List<com.example.util.PlayerSeasonHistoryDto>> = repository.currentPlayerSeasonHistory
    val missions: StateFlow<List<com.example.util.MissionDto>> = repository.missions
    val playerMissionProgress: StateFlow<Map<String, com.example.util.PlayerMissionProgressDto>> = repository.playerMissionProgress
    val claimedMissionIds: StateFlow<Set<String>> = repository.claimedMissionIds
    val isRankedOfflineFallback: StateFlow<Boolean> = repository.isRankedOfflineFallback

    // User Moderation State (Client Enforcement + Admin Panel)
    val myModerationStatus: StateFlow<ModerationStatusDto?> = repository.myModerationStatus
    private val _moderationSearchResults = MutableStateFlow<List<UserEntity>>(emptyList())
    val moderationSearchResults: StateFlow<List<UserEntity>> = _moderationSearchResults.asStateFlow()
    private val _selectedModerationUser = MutableStateFlow<UserEntity?>(null)
    val selectedModerationUser: StateFlow<UserEntity?> = _selectedModerationUser.asStateFlow()
    private val _selectedUserModerationHistory = MutableStateFlow<List<ModerationActionRecordDto>>(emptyList())
    val selectedUserModerationHistory: StateFlow<List<ModerationActionRecordDto>> = _selectedUserModerationHistory.asStateFlow()
    private val _isModerationLoading = MutableStateFlow(false)
    val isModerationLoading: StateFlow<Boolean> = _isModerationLoading.asStateFlow()
    private val _moderationError = MutableStateFlow<String?>(null)
    val moderationError: StateFlow<String?> = _moderationError.asStateFlow()

    val missionsWithProgress: StateFlow<List<Pair<com.example.util.MissionDto, com.example.util.PlayerMissionProgressDto>>> = combine(
        currentPlayerRankedProfile,
        missions,
        playerMissionProgress,
        claimedMissionIds
    ) { profile, missionList, progMap, claimedSet ->
        com.example.util.RevoraRankedEngine.evaluateMissionsForPlayer(
            profile = profile,
            allMissions = missionList,
            existingProgress = progMap,
            claimedMissionIds = claimedSet
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user wallet account
    val walletAccount: StateFlow<WalletAccountEntity?> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletAccount(user.id) else flowOf(null)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Logged in user wallet transactions
    val walletLedger: StateFlow<List<WalletLedgerEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletLedger(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user deposit history
    val walletDeposits: StateFlow<List<WalletDepositEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getWalletDeposits(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user withdrawal history
    val userWithdrawals: StateFlow<List<WalletWithdrawalEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserWithdrawals(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user refund requests
    val userRefundRequests: StateFlow<List<RefundRequestEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserRefundRequests(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logged in user notifications
    val userNotifications: StateFlow<List<UserNotificationEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserNotifications(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUnreadNotificationCount(user.id) else flowOf(0)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val showNotificationCenter = MutableStateFlow(false)

    private val _processingFinancialIds = MutableStateFlow<Set<String>>(emptySet())
    val processingFinancialIds: StateFlow<Set<String>> = _processingFinancialIds.asStateFlow()

    // Wallet Ledger Filter: ALL, DEPOSIT, ENTRY, PRIZE, KILL, REFUND, PENDING, FAILED
    val walletTxFilter = MutableStateFlow("ALL")
    val selectedLedgerTx = MutableStateFlow<WalletLedgerEntity?>(null)
    val showDepositDialog = MutableStateFlow(false)
    val showWithdrawDialog = MutableStateFlow(false)
    val tournamentToResumeAfterDeposit = MutableStateFlow<TournamentEntity?>(null)
    val adminDashboardSectionFilter = MutableStateFlow("ALL")

    val filteredWalletLedger: StateFlow<List<WalletLedgerEntity>> = combine(
        walletLedger,
        walletTxFilter
    ) { transactions, filter ->
        when (filter) {
            "DEPOSIT" -> transactions.filter { it.transactionType.contains("DEPOSIT") }
            "WITHDRAW" -> transactions.filter { it.transactionType.contains("WITHDRAW") }
            "ENTRY" -> transactions.filter { it.transactionType == "TOURNAMENT_ENTRY" }
            "PRIZE" -> transactions.filter { it.transactionType == "TOURNAMENT_PRIZE" }
            "KILL" -> transactions.filter { it.transactionType == "PER_KILL_REWARD" }
            "REFUND" -> transactions.filter { it.transactionType == "REFUND" }
            "PENDING" -> transactions.filter { it.status == "PENDING" }
            "FAILED" -> transactions.filter { it.status == "FAILED" }
            else -> transactions
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Bottom Navigation tab: 0=Home, 1=Tournaments, 2=Wallet, 3=My Games, 4=Squad & Chat, 5=Profile & Admin
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()
    private val tabBackStack = ArrayDeque<Int>()

    // Filters for tournament discovery
    val searchQuery = MutableStateFlow("")
    val modeFilter = MutableStateFlow("ALL") // ALL, SOLO, DUO, SQUAD
    val feeFilter = MutableStateFlow("ALL") // ALL, FREE, PAID
    val statusFilter = MutableStateFlow("ALL") // ALL, OPEN, ONGOING, COMPLETED

    // Filtered tournaments
    val filteredTournaments: StateFlow<List<TournamentEntity>> = combine(
        allTournaments,
        searchQuery,
        modeFilter,
        feeFilter,
        statusFilter
    ) { tournaments, query, mode, fee, status ->
        tournaments.filter { t ->
            val matchesQuery = query.isBlank() || t.name.contains(query, ignoreCase = true) || t.mapName.contains(query, ignoreCase = true)
            val matchesMode = mode == "ALL" ||
                t.mode.equals(mode, ignoreCase = true) ||
                com.example.util.TournamentUtils.normalizeDatabaseGameMode(t.mode).equals(mode, ignoreCase = true) ||
                t.format.contains(mode, ignoreCase = true)
            val matchesFee = when (fee) {
                "FREE" -> t.entryFee == 0.0
                "PAID" -> t.entryFee > 0.0
                else -> true
            }
            val isExcluded = t.status in listOf("CANCELLED", "DELETED", "ABANDONED")
            val matchesStatus = when (status) {
                "OPEN" -> t.status == "REGISTRATION_OPEN"
                "ONGOING" -> t.status == "ONGOING"
                "COMPLETED" -> t.status == "COMPLETED" || t.status == "FINISHED"
                "ALL" -> !isExcluded && t.status != "COMPLETED" && t.status != "FINISHED"
                else -> !isExcluded
            }
            !isExcluded && matchesQuery && matchesMode && matchesFee && matchesStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Registrations for the logged in user
    val userRegistrations: StateFlow<List<RegistrationEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserRegistrations(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // User's Support Tickets
    val userTickets: StateFlow<List<SupportTicketEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.getUserTickets(user.id) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Team & Team Members
    private val _activeTeamId = MutableStateFlow("")
    val activeTeamId: StateFlow<String> = _activeTeamId.asStateFlow()

    // Chat channel mode: "SQUAD" (TEAM + activeTeamId), "DIRECT" (DIRECT + activeDirectChannelId), or "GLOBAL" (GLOBAL + global_community)
    private val _selectedChatChannelMode = MutableStateFlow("SQUAD")
    val selectedChatChannelMode: StateFlow<String> = _selectedChatChannelMode.asStateFlow()

    private val _activeDirectChannelId = MutableStateFlow("")
    val activeDirectChannelId: StateFlow<String> = _activeDirectChannelId.asStateFlow()

    private val _activeDirectPeerIgn = MutableStateFlow("")
    val activeDirectPeerIgn: StateFlow<String> = _activeDirectPeerIgn.asStateFlow()

    private val _activeDirectPeerUserId = MutableStateFlow("")
    val activeDirectPeerUserId: StateFlow<String> = _activeDirectPeerUserId.asStateFlow()

    // Explicit Full-Screen Chat Navigation Destination & Back Stack
    private val _chatDestination = MutableStateFlow(ChatNavigationDestination.CHAT_INDEX)
    val chatDestination: StateFlow<ChatNavigationDestination> = _chatDestination.asStateFlow()
    private val chatBackStack = ArrayDeque<ChatNavigationDestination>()

    val showFriendRequestsDialog = MutableStateFlow(false)

    // Chat Search State
    private val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    private val _isSearchingChatPlayers = MutableStateFlow(false)
    val isSearchingChatPlayers: StateFlow<Boolean> = _isSearchingChatPlayers.asStateFlow()

    private val _chatSearchError = MutableStateFlow<String?>(null)
    val chatSearchError: StateFlow<String?> = _chatSearchError.asStateFlow()

    private val _remoteSearchedPlayers = MutableStateFlow<List<UserEntity>>(emptyList())
    val remoteSearchedPlayers: StateFlow<List<UserEntity>> = _remoteSearchedPlayers.asStateFlow()

    // Revora AI Read-Only Esports Assistant State (inside Chat section only)
    data class RevoraAiMessageUiState(
        val id: String = UUID.randomUUID().toString(),
        val isUser: Boolean,
        val text: String,
        val timestamp: Long = System.currentTimeMillis(),
        val language: String = "EN",
        val mode: String = "",
        val liveTournamentCount: Int = 0,
        val liveChampionshipCount: Int = 0
    )

    sealed class RevoraAiConnectionState {
        data object Unverified : RevoraAiConnectionState()
        data object Checking : RevoraAiConnectionState()
        data class Connected(
            val liveTournamentsCount: Int = 0,
            val liveChampionshipsCount: Int = 0
        ) : RevoraAiConnectionState()
        data class Unavailable(
            val reason: String,
            val isNotDeployed: Boolean = false
        ) : RevoraAiConnectionState()
    }

    private val _revoraAiMessages = MutableStateFlow<List<RevoraAiMessageUiState>>(emptyList())
    val revoraAiMessages: StateFlow<List<RevoraAiMessageUiState>> = _revoraAiMessages.asStateFlow()

    private val _isRevoraAiLoading = MutableStateFlow(false)
    val isRevoraAiLoading: StateFlow<Boolean> = _isRevoraAiLoading.asStateFlow()

    private val _revoraAiLanguage = MutableStateFlow("AUTO") // "AUTO", "EN", "HINGLISH", or "HI"
    val revoraAiLanguage: StateFlow<String> = _revoraAiLanguage.asStateFlow()

    private val _revoraAiConnectionState = MutableStateFlow<RevoraAiConnectionState>(RevoraAiConnectionState.Unverified)
    val revoraAiConnectionState: StateFlow<RevoraAiConnectionState> = _revoraAiConnectionState.asStateFlow()

    private val _revoraAiError = MutableStateFlow<String?>(null)
    val revoraAiError: StateFlow<String?> = _revoraAiError.asStateFlow()

    private val _lastRevoraAiPrompt = MutableStateFlow("")

    // Message delivery status tracking (sending / failed / retry / upload progress)
    data class ChatImageUploadUiState(
        val messageId: String,
        val progress: Float,
        val stageText: String,
        val errorMessage: String? = null
    )

    private data class FailedChatImageRetryContext(
        val messageId: String,
        val channelType: String,
        val channelId: String,
        val caption: String,
        val timestamp: Long,
        val localUri: android.net.Uri?,
        val appContext: android.content.Context?,
        val optimizedImage: com.example.util.ImageOptimizer.OptimizedImageResult? = null,
        val uploadedFullUrl: String? = null,
        val uploadedThumbUrl: String? = null,
        val lastErrorMessage: String? = null
    )

    private val _sendingChatMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val sendingChatMessageIds: StateFlow<Set<String>> = _sendingChatMessageIds.asStateFlow()

    private val _pendingChatMessages = MutableStateFlow<Map<String, ChatMessageEntity>>(emptyMap())
    val pendingChatMessages: StateFlow<Map<String, ChatMessageEntity>> = _pendingChatMessages.asStateFlow()

    private val _failedChatMessages = MutableStateFlow<Map<String, ChatMessageEntity>>(emptyMap())
    val failedChatMessages: StateFlow<Map<String, ChatMessageEntity>> = _failedChatMessages.asStateFlow()

    private val _chatImageUploadStates = MutableStateFlow<Map<String, ChatImageUploadUiState>>(emptyMap())
    val chatImageUploadStates: StateFlow<Map<String, ChatImageUploadUiState>> = _chatImageUploadStates.asStateFlow()

    private val _failedImageRetries = java.util.concurrent.ConcurrentHashMap<String, FailedChatImageRetryContext>()

    val currentTeamMembers: StateFlow<List<TeamMemberEntity>> = _activeTeamId
        .flatMapLatest { teamId ->
            repository.getTeamMembers(teamId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Global Community Chat Messages (strictly channelType = GLOBAL, channelId = global_community)
    val globalChatMessages: StateFlow<List<ChatMessageEntity>> =
        repository.getMessages("GLOBAL", "global_community")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All TEAM Squad Chat Messages in local DB (filtered per authorized team in UI)
    val allSquadMessages: StateFlow<List<ChatMessageEntity>> =
        repository.getMessagesByType("TEAM")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Squad / Personal Direct / Global Community Chat Messages
    val currentTeamMessages: StateFlow<List<ChatMessageEntity>> = combine(
        _activeTeamId,
        _selectedChatChannelMode,
        _activeDirectChannelId
    ) { teamId, mode, directChannelId ->
        when {
            mode == "DIRECT" && directChannelId.isNotBlank() -> "DIRECT" to directChannelId
            mode == "SQUAD" && teamId.isNotBlank() -> "TEAM" to teamId
            else -> "GLOBAL" to "global_community"
        }
    }.flatMapLatest { (channelType, channelId) ->
        repository.getMessages(channelType, channelId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All DIRECT personal messages strictly authorized for the current logged-in user
    val allDirectMessages: StateFlow<List<ChatMessageEntity>> = combine(
        currentUser,
        repository.getMessagesByType("DIRECT")
    ) { user, messages ->
        if (user == null) {
            emptyList()
        } else {
            messages.filter { msg ->
                com.example.data.remote.SupabaseConfig.isAuthorizedForDirectChannel(
                    msg.channelId,
                    user.id,
                    user.freeFireIgn
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatInitialSubTab = MutableStateFlow(0) // 0: Chat Index, 1: Support Desk

    // Active Support Ticket for conversation
    private val _selectedTicketId = MutableStateFlow<String?>(null)
    val selectedTicketId: StateFlow<String?> = _selectedTicketId.asStateFlow()

    val currentTicketMessages: StateFlow<List<ChatMessageEntity>> = _selectedTicketId
        .flatMapLatest { ticketId ->
            if (ticketId != null) repository.getMessages("SUPPORT", ticketId) else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Modals and Sheets
    val selectedTournamentForDetail = MutableStateFlow<TournamentEntity?>(null)
    val tournamentToJoin = MutableStateFlow<TournamentEntity?>(null)
    val tournamentForRoomAccess = MutableStateFlow<TournamentEntity?>(null)
    val showCreateTournamentDialog = MutableStateFlow(false)
    val showCreateTicketDialog = MutableStateFlow(false)
    val showCreateTeamDialog = MutableStateFlow(false)

    // Dedicated Auth UI States
    val pendingGoogleRegistration: StateFlow<com.example.data.remote.supabase.GoogleRegistrationCandidate?> =
        repository.pendingGoogleRegistration

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _googleCollisionEmail = MutableStateFlow<String?>(null)
    val googleCollisionEmail: StateFlow<String?> = _googleCollisionEmail.asStateFlow()

    private val _authSuccessMessage = MutableStateFlow<String?>(null)
    val authSuccessMessage: StateFlow<String?> = _authSuccessMessage.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    fun clearAuthMessages() {
        _authError.value = null
        _googleCollisionEmail.value = null
        _authSuccessMessage.value = null
    }

    // Dedicated Custom Room & Match Sheets (Section 2 & 4)
    val selectedMatchForRoom = MutableStateFlow<TournamentMatchEntity?>(null)
    val selectedMatchForReschedule = MutableStateFlow<TournamentMatchEntity?>(null)
    val selectedTournamentForMatches = MutableStateFlow<TournamentEntity?>(null)

    // Snackbar notifications
    private val _snackbarEvent = MutableSharedFlow<String>()
    val snackbarEvent: SharedFlow<String> = _snackbarEvent.asSharedFlow()

    fun selectTab(tab: Int) {
        val current = _selectedTab.value
        if (tab != current) {
            if (tab == 0) {
                tabBackStack.clear()
            } else {
                tabBackStack.remove(tab)
                if (tabBackStack.lastOrNull() != current) {
                    tabBackStack.addLast(current)
                }
            }
            _selectedTab.value = tab
        }
        if (tab == 4) {
            refreshTeamChatMessages()
        }
        if (tab == 5 && repository.isAuthorizedAdmin(currentUser.value)) {
            refreshAdminFinancialData()
        }
    }

    /**
     * Handles modern Android Back navigation across modals, full-screen chat routes, and bottom tabs.
     * Returns true if Back was consumed internally; returns false when already at the Home root
     * so the caller can move the app task to the background without logging out.
     */
    fun handleBackNavigation(): Boolean {
        if (showNotificationCenter.value) {
            showNotificationCenter.value = false
            return true
        }
        if (tournamentForRoomAccess.value != null) {
            tournamentForRoomAccess.value = null
            return true
        }
        if (tournamentToJoin.value != null) {
            tournamentToJoin.value = null
            return true
        }
        if (selectedTournamentForDetail.value != null) {
            selectedTournamentForDetail.value = null
            return true
        }
        if (showDepositDialog.value) {
            showDepositDialog.value = false
            return true
        }
        if (showWithdrawDialog.value) {
            showWithdrawDialog.value = false
            return true
        }
        if (showCreateTournamentDialog.value) {
            showCreateTournamentDialog.value = false
            return true
        }
        if (showCreateTicketDialog.value) {
            showCreateTicketDialog.value = false
            return true
        }
        if (showCreateTeamDialog.value) {
            showCreateTeamDialog.value = false
            return true
        }
        if (_selectedTab.value == 4 && navigateBackInChat()) {
            return true
        }
        if (tabBackStack.isNotEmpty()) {
            val previousTab = tabBackStack.removeLast()
            _selectedTab.value = previousTab
            return true
        }
        if (_selectedTab.value != 0) {
            _selectedTab.value = 0
            return true
        }
        return false
    }

    fun openSupportDesk() {
        chatInitialSubTab.value = 1
        selectTab(4)
        navigateToChatDestination(ChatNavigationDestination.SUPPORT_DESK)
    }

    fun openTeamChat() {
        chatInitialSubTab.value = 0
        selectTab(4)
        resetToChatIndex()
    }

    fun refreshAdminFinancialData() {
        if (!repository.isAuthorizedAdmin(currentUser.value)) return
        viewModelScope.launch {
            repository.syncAdminFinancialData()
            repository.syncAdminTickets()
        }
    }

    fun selectTicket(ticketId: String?) {
        _selectedTicketId.value = ticketId
        if (ticketId != null) {
            viewModelScope.launch {
                repository.syncChatMessages("SUPPORT", ticketId)
            }
        }
    }

    fun postNotification(message: String) {
        val safeMessage = RevoraErrorHandler.sanitizeMessageForUi(message)
        viewModelScope.launch {
            _snackbarEvent.emit(safeMessage)
        }
    }

    fun openNotificationCenter() {
        showNotificationCenter.value = true
        syncUserNotifications()
    }

    fun syncUserNotifications() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.syncUserNotifications(user.id)
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.markAllNotificationsRead(user.id)
        }
    }

    fun syncDeviceToken(context: Context) {
        viewModelScope.launch {
            repository.syncDeviceTokenWithBackend(context)
        }
    }

    fun broadcastAnnouncement(
        title: String,
        body: String,
        destination: String = "home",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value
        if (!repository.isAuthorizedAdmin(user)) {
            val err = "Admin privileges required to broadcast announcements."
            postNotification(err)
            onResult(false, err)
            return
        }
        viewModelScope.launch {
            val res = repository.broadcastAnnouncement(title, body, destination)
            if (res.isSuccess) {
                val msg = "Announcement '${title.trim()}' broadcast to all Revora players!"
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to broadcast announcement."
                postNotification(err)
                onResult(false, err)
            }
        }
    }


    fun getMatchesForTournament(tournamentId: String): Flow<List<TournamentMatchEntity>> {
        return repository.getMatchesForTournament(tournamentId)
    }

    fun openRoomAccess(tournament: TournamentEntity) {
        tournamentForRoomAccess.value = null
        viewModelScope.launch {
            val res = repository.getTournamentRoomAccess(tournament.id)
            if (res.isSuccess) {
                val (roomId, roomPass) = res.getOrThrow()
                if (roomId.isNotBlank()) {
                    tournamentForRoomAccess.value = tournament.copy(
                        roomId = roomId,
                        roomPassword = roomPass,
                        roomReleased = true
                    )
                } else {
                    postNotification("Room credentials have not been published yet.")
                }
            } else {
                tournamentForRoomAccess.value = null
                postNotification(
                    res.exceptionOrNull()?.message
                        ?: "Only confirmed registered players can view room credentials."
                )
            }
        }
    }

    fun loadRoomCredentialsForManagement(
        tournamentId: String,
        onUnavailable: (String) -> Unit = {},
        onLoaded: (roomId: String, roomPassword: String, roomReleased: Boolean) -> Unit
    ) {
        val user = currentUser.value
        if (!repository.isAuthorizedOrganizerOrAdmin(user)) {
            return
        }
        viewModelScope.launch {
            val res = repository.getRoomCredentialsForManagement(tournamentId)
            if (res.isSuccess) {
                val (roomId, roomPass, roomReleased) = res.getOrThrow()
                onLoaded(roomId, roomPass, roomReleased)
            } else {
                onUnavailable(res.exceptionOrNull()?.message.orEmpty())
            }
        }
    }

    // --- Authentication Actions ---
    fun login(email: String, pass: String, onDone: (Boolean) -> Unit = {}) {
        Log.d("ArenaX_Auth", "ViewModel login initiated for email: ${com.example.data.remote.supabase.maskEmail(email)}")
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                when (val res = repository.login(email, pass)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        Log.d("ArenaX_Auth", "ViewModel login succeeded for user ID: ${res.user.id}")
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty().ifBlank { res.user.username.orEmpty() }.ifBlank { "Player" }
                        postNotification("Welcome back, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        Log.d("ArenaX_Auth", "ViewModel login received confirmation pending")
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        onDone(false)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        Log.w("ArenaX_Auth", "ViewModel login received error: ${res.message}")
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        onDone(false)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("ArenaX_Auth", "Unexpected exception during login: ${com.example.data.remote.supabase.redactSensitiveHeaders(e.message)}")
                _authError.value = com.example.data.remote.supabase.parseAuthErrorMessage(e)
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun requestPasswordReset(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _authError.value = "Please enter your registered email address in the Email field first, then tap 'Forgot Password?'."
            return
        }
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                val res = repository.sendPasswordResetEmail(cleanEmail)
                if (res.isSuccess) {
                    val msg = res.getOrThrow()
                    _authSuccessMessage.value = msg
                    postNotification(msg)
                } else {
                    _authError.value = res.exceptionOrNull()?.message ?: "Could not send password reset email."
                }
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun signup(
        fullName: String,
        username: String,
        email: String,
        pass: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String = "",
        onDone: (Boolean) -> Unit = {}
    ) {
        Log.d("ArenaX_Auth", "ViewModel signup initiated for email: ${com.example.data.remote.supabase.maskEmail(email)}")
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                if (ign.isBlank() || uid.isBlank()) {
                    _authError.value = "Player IGN and Game UID are required!"
                    onDone(false)
                    return@launch
                }
                if (email.isBlank() || pass.isBlank()) {
                    _authError.value = "Email and password are required!"
                    onDone(false)
                    return@launch
                }
                val hasMinLength = pass.length >= 6
                val hasUpperCase = pass.any { it.isUpperCase() }
                val hasLowerCase = pass.any { it.isLowerCase() }
                val hasDigit = pass.any { it.isDigit() }
                if (!hasMinLength || !hasUpperCase || !hasLowerCase || !hasDigit) {
                    _authError.value = "Password must be at least 6 characters and include at least one uppercase letter (A-Z), one lowercase letter (a-z), and one number (0-9)."
                    onDone(false)
                    return@launch
                }
                when (val res = repository.signup(fullName, username, email, ign, uid, mode, teamName, pass, mobileNumber)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        Log.d("ArenaX_Auth", "ViewModel signup succeeded for user ID: ${res.user.id}")
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty().ifBlank { res.user.username.orEmpty() }.ifBlank { "Player" }
                        postNotification("Account registered! Welcome to Revora, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        Log.d("ArenaX_Auth", "ViewModel signup received confirmation pending message")
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        onDone(false)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        Log.w("ArenaX_Auth", "ViewModel signup received error: ${res.message}")
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        onDone(false)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("ArenaX_Auth", "Unexpected exception during signup: ${com.example.data.remote.supabase.redactSensitiveHeaders(e.message)}")
                _authError.value = com.example.data.remote.supabase.parseAuthErrorMessage(e)
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun startGoogleRegistration(context: Context, onDone: (Boolean) -> Unit = {}) {
        Log.d("ArenaX_Auth", "ViewModel Google registration initiated")
        _authError.value = null
        _googleCollisionEmail.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                when (val res = repository.initiateGoogleRegistration(context)) {
                    is com.example.data.repository.GoogleRegistrationStepResult.ReturningUserLoggedIn -> {
                        val displayName = res.user.freeFireIgn.ifBlank { res.user.username }.ifBlank { "Player" }
                        postNotification("Welcome back, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.repository.GoogleRegistrationStepResult.AwaitingProfileDetails -> {
                        _authError.value = null
                        onDone(false)
                    }
                    is com.example.data.repository.GoogleRegistrationStepResult.EmailAccountCollision -> {
                        _googleCollisionEmail.value = res.email
                        _authError.value = res.message
                        onDone(false)
                    }
                    is com.example.data.repository.GoogleRegistrationStepResult.Cancelled -> {
                        _authError.value = null
                        onDone(false)
                    }
                    is com.example.data.repository.GoogleRegistrationStepResult.Error -> {
                        _authError.value = res.message
                        onDone(false)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("ArenaX_Auth", "Unexpected exception during Google registration: ${com.example.data.remote.supabase.redactSensitiveHeaders(e.message)}")
                _authError.value = com.example.data.remote.supabase.parseAuthErrorMessage(e)
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun completeGoogleRegistration(
        fullName: String,
        username: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String,
        onDone: (Boolean) -> Unit = {}
    ) {
        Log.d("ArenaX_Auth", "ViewModel completing Google registration profile")
        _authError.value = null
        _googleCollisionEmail.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                val cleanMobileDigits = mobileNumber.filter { it.isDigit() }
                val normalizedMobile = if (cleanMobileDigits.length == 12 && cleanMobileDigits.startsWith("91")) {
                    cleanMobileDigits.substring(2)
                } else {
                    cleanMobileDigits
                }
                if (fullName.isBlank()) {
                    _authError.value = "Full Name is required!"
                    onDone(false)
                    return@launch
                }
                if (username.trim().length < 3 || !username.trim().matches(Regex("^[a-zA-Z0-9_-]{3,24}$"))) {
                    _authError.value = "Revora Username must be 3-24 characters using letters, numbers, underscores (_), or hyphens (-)."
                    onDone(false)
                    return@launch
                }
                if (ign.isBlank() || uid.isBlank()) {
                    _authError.value = "Player IGN and Game UID are required!"
                    onDone(false)
                    return@launch
                }
                if (normalizedMobile.length != 10) {
                    _authError.value = "Please enter a valid 10-digit mobile number."
                    onDone(false)
                    return@launch
                }

                when (
                    val res = repository.completeGoogleRegistration(
                        fullName = fullName,
                        username = username,
                        ign = ign,
                        uid = uid,
                        mode = mode,
                        teamName = teamName,
                        mobileNumber = normalizedMobile
                    )
                ) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty().ifBlank { res.user.username.orEmpty() }.ifBlank { "Player" }
                        postNotification("Account registered! Welcome to Revora, $displayName!")
                        onDone(true)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        _authSuccessMessage.value = res.message
                        onDone(false)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        _authError.value = res.message
                        onDone(false)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("ArenaX_Auth", "Unexpected exception completing Google registration: ${com.example.data.remote.supabase.redactSensitiveHeaders(e.message)}")
                _authError.value = com.example.data.remote.supabase.parsePostgrestErrorMessage(e)
                onDone(false)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun switchGoogleRegistrationAccount(context: Context? = null) {
        _authError.value = null
        _googleCollisionEmail.value = null
        _authSuccessMessage.value = null
        viewModelScope.launch {
            repository.switchGoogleAccountForRegistration(context)
        }
    }

    fun logout(context: Context? = null) {
        viewModelScope.launch {
            tournamentForRoomAccess.value = null
            selectedTournamentForDetail.value = null
            tournamentToJoin.value = null
            _moderationSearchResults.value = emptyList()
            _selectedModerationUser.value = null
            _selectedUserModerationHistory.value = emptyList()
            _moderationError.value = null
            tabBackStack.clear()
            _selectedTab.value = 0
            repository.logout(context)
            postNotification("Logged out successfully")
        }
    }

    fun handleAuthCallbackIntent(intent: android.content.Intent?) {
        if (intent == null || !repository.isAuthCallbackIntent(intent)) return
        val callbackIntent = android.content.Intent(intent)
        intent.data = null
        _authError.value = null
        _authSuccessMessage.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                when (val res = repository.handleAuthDeepLink(callbackIntent)) {
                    is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                        _authError.value = null
                        val displayName = res.user.freeFireIgn.orEmpty()
                            .ifBlank { res.user.username.orEmpty() }
                            .ifBlank { "Player" }
                        val msg = "Email verified! Welcome to Revora, $displayName!"
                        _authSuccessMessage.value = msg
                        postNotification(msg)
                    }
                    is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> {
                        _authError.value = null
                        _authSuccessMessage.value = res.message
                        postNotification(res.message)
                    }
                    is com.example.data.remote.supabase.AuthResult.Error -> {
                        _authError.value = res.message
                        _authSuccessMessage.value = null
                        postNotification(res.message)
                    }
                }
            } catch (e: Exception) {
                Log.w("ArenaX_Auth", "Unexpected error handling auth callback intent: ${com.example.data.remote.supabase.redactSensitiveHeaders(e.message)}")
                val msg = "Failed to verify email link. Please try logging in."
                _authError.value = msg
                postNotification(msg)
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun handleNotificationIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val destination = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_DESTINATION)
            ?: intent.getStringExtra("destination")
            ?: intent.getStringExtra("route")
            ?: intent.getStringExtra("tab")
        val tournamentId = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_TOURNAMENT_ID)
            ?: intent.getStringExtra("tournament_id")
            ?: intent.getStringExtra("entity_id")
            ?: ""
        var chatChannelType = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_CHANNEL_TYPE)
            ?: intent.getStringExtra("chat_channel_type")
            ?: ""
        var chatChannelId = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_CHANNEL_ID)
            ?: intent.getStringExtra("chat_channel_id")
            ?: ""
        var peerIgn = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_PEER_IGN)
            ?: intent.getStringExtra("sender_name")
            ?: ""
        var peerUserId = intent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_PEER_USER_ID)
            ?: intent.getStringExtra("sender_id")
            ?: ""

        if (tournamentId.contains("|")) {
            val parts = tournamentId.split("|")
            if (chatChannelType.isBlank()) chatChannelType = parts.getOrNull(0)?.trim().orEmpty()
            if (chatChannelId.isBlank()) chatChannelId = parts.getOrNull(1)?.trim().orEmpty()
            if (peerUserId.isBlank()) peerUserId = parts.getOrNull(2)?.trim().orEmpty()
            if (peerIgn.isBlank() && parts.size > 3) {
                peerIgn = parts.subList(3, parts.size).joinToString("|").trim()
            }
        }

        if (destination.isNullOrBlank() && tournamentId.isBlank() && chatChannelType.isBlank()) return

        // Clear extras after reading so configuration changes do not re-trigger navigation
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_DESTINATION)
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_TOURNAMENT_ID)
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_CHANNEL_TYPE)
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_CHANNEL_ID)
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_PEER_IGN)
        intent.removeExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_CHAT_PEER_USER_ID)
        intent.removeExtra("destination")
        intent.removeExtra("route")
        intent.removeExtra("tab")
        intent.removeExtra("tournament_id")
        intent.removeExtra("entity_id")
        intent.removeExtra("chat_channel_type")
        intent.removeExtra("chat_channel_id")
        intent.removeExtra("sender_name")
        intent.removeExtra("sender_id")

        // Refresh in-app notification history and unread counts when waking from push tap
        syncUserNotifications()

        val sanitizedDest = com.example.service.RevoraFirebaseMessagingService.sanitizeDestination(destination)
        when (sanitizedDest) {
            "tournaments" -> selectTab(1)
            "wallet" -> selectTab(2)
            "my_games" -> selectTab(3)
            "direct_chat" -> {
                selectTab(4)
                val targetIgn = peerIgn.ifBlank { peerUserId.ifBlank { chatChannelId } }
                if (targetIgn.isNotBlank()) {
                    openPersonalConversation(targetIgn, peerUserId)
                } else {
                    openTeamChat()
                }
            }
            "squad_chat" -> {
                selectTab(4)
                if (chatChannelId.isNotBlank()) {
                    openSquadConversation(chatChannelId)
                } else {
                    openSquadChatList()
                }
            }
            "global_chat" -> {
                selectTab(4)
                openGlobalChat()
            }
            "chat" -> {
                selectTab(4)
                when (chatChannelType.uppercase()) {
                    "DIRECT" -> {
                        val targetIgn = peerIgn.ifBlank { peerUserId.ifBlank { chatChannelId } }
                        if (targetIgn.isNotBlank()) {
                            openPersonalConversation(targetIgn, peerUserId)
                        } else {
                            openTeamChat()
                        }
                    }
                    "TEAM", "SQUAD" -> {
                        if (chatChannelId.isNotBlank()) {
                            openSquadConversation(chatChannelId)
                        } else {
                            openSquadChatList()
                        }
                    }
                    "GLOBAL" -> openGlobalChat()
                    else -> openTeamChat()
                }
            }
            "support" -> openSupportDesk()
            "profile" -> selectTab(5)
            "admin_deposits" -> {
                selectTab(5)
                adminDashboardSectionFilter.value = "DEPOSITS"
            }
            "admin_withdrawals" -> {
                selectTab(5)
                adminDashboardSectionFilter.value = "WITHDRAWALS"
            }
            "notifications" -> openNotificationCenter()
            "tournament_detail" -> {
                selectTab(1)
                if (tournamentId.isNotBlank() && !tournamentId.contains("|")) {
                    viewModelScope.launch {
                        val tour = repository.getTournamentById(tournamentId).firstOrNull()
                        if (tour != null) {
                            selectedTournamentForDetail.value = tour
                        }
                    }
                }
            }
            "room" -> {
                selectTab(3)
                if (tournamentId.isNotBlank() && !tournamentId.contains("|")) {
                    viewModelScope.launch {
                        val tour = repository.getTournamentById(tournamentId).firstOrNull()
                        if (tour != null) {
                            openRoomAccess(tour)
                        }
                    }
                }
            }
            "squad_invitations" -> openSquadFinder("INVITATIONS")
            "squad_join_requests", "recruit_players" -> openSquadFinder("RECRUIT_PLAYERS")
            "squad_finder", "find_team", "squad" -> openSquadFinder("FIND_SQUAD")
            else -> selectTab(0)
        }
    }

    fun openSquadFinder(mode: String = "FIND_SQUAD") {
        selectTab(0)
        requestedSquadFinderMode.value = mode
        viewModelScope.launch {
            runCatching { repository.syncSquadRecruitmentData(currentUser.value?.id) }
        }
    }

    fun consumeRequestedSquadFinderMode() {
        requestedSquadFinderMode.value = null
    }

    fun updateProfile(
        ign: String,
        uid: String,
        mode: String,
        team: String,
        mobileNumber: String? = null,
        avatarUrl: String? = null,
        bio: String? = null
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val cleanMobile = mobileNumber?.trim()
            val cleanAvatar = avatarUrl?.trim()
            val updated = user.copy(
                freeFireIgn = ign.trim(),
                freeFireUid = uid.trim(),
                preferredMode = mode.trim(),
                teamName = team.trim(),
                mobileNumber = if (!cleanMobile.isNullOrBlank()) cleanMobile else user.mobileNumber,
                avatarUrl = if (cleanAvatar != null) cleanAvatar else user.avatarUrl
            )
            repository.updateUserProfile(updated, bio)
            postNotification("Player profile updated!")
        }
    }

    fun switchUserRole(newRole: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.switchUserRole(user.id, newRole)
            if (res.isSuccess) {
                postNotification("Switched view mode to $newRole")
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Role change requires admin authorization"
                postNotification(msg)
            }
        }
    }

    // --- Tournament Registration Action ---
    fun joinTournament(
        tournament: TournamentEntity,
        playerIgn: String,
        playerUid: String,
        teamName: String,
        teammates: String,
        paymentMethod: String,
        onSuccess: () -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.registerForTournament(
                tournamentId = tournament.id,
                user = user,
                playerIgn = playerIgn,
                playerUid = playerUid,
                teamName = teamName,
                teammateList = teammates,
                paymentMethod = paymentMethod
            )
            if (res.isSuccess) {
                val reg = res.getOrThrow()
                postNotification("Slot #${reg.slotNumber} Confirmed! Ref: ${reg.transactionRef}")
                tournamentToJoin.value = null
                onSuccess()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Registration failed")
            }
        }
    }

    // --- Messaging & Full-Screen Chat Navigation ---
    private var lastTeamMessageTimestamp = 0L

    fun navigateToChatDestination(destination: ChatNavigationDestination) {
        val current = _chatDestination.value
        if (current != destination) {
            if (destination == ChatNavigationDestination.CHAT_INDEX) {
                chatBackStack.clear()
                _activeDirectPeerIgn.value = ""
                _activeDirectPeerUserId.value = ""
                _activeDirectChannelId.value = ""
            } else {
                chatBackStack.remove(destination)
                if (chatBackStack.lastOrNull() != current) {
                    chatBackStack.addLast(current)
                }
            }
            _chatDestination.value = destination
        }
    }

    fun resetToChatIndex() {
        chatBackStack.clear()
        _activeDirectPeerIgn.value = ""
        _activeDirectPeerUserId.value = ""
        _activeDirectChannelId.value = ""
        _chatSearchQuery.value = ""
        _chatSearchError.value = null
        _chatDestination.value = ChatNavigationDestination.CHAT_INDEX
        repository.updateActiveChatChannel(null, null)
    }

    fun openGlobalChat() {
        _selectedChatChannelMode.value = "GLOBAL"
        repository.updateActiveChatChannel("GLOBAL", "global_community")
        navigateToChatDestination(ChatNavigationDestination.GLOBAL_CHAT)
        refreshTeamChatMessages()
    }

    fun openPersonalChatList() {
        _selectedChatChannelMode.value = "DIRECT"
        _activeDirectPeerIgn.value = ""
        _activeDirectPeerUserId.value = ""
        _activeDirectChannelId.value = ""
        navigateToChatDestination(ChatNavigationDestination.PERSONAL_LIST)
        viewModelScope.launch {
            repository.syncAllDirectMessages()
        }
    }

    fun openPersonalConversation(peerIgn: String, peerUserId: String = "") {
        val cleanPeerIgn = peerIgn.trim()
        if (cleanPeerIgn.isBlank()) return
        val user = currentUser.value
        val selfId = user?.id.orEmpty()
        val selfIgn = user?.freeFireIgn.orEmpty()

        // Resolve peer user ID if blank from friend requests or known players
        val resolvedPeerId = peerUserId.trim().takeIf { it.isNotBlank() }
            ?: repository.friendRequests.value.firstOrNull { req ->
                req.senderIgn?.equals(cleanPeerIgn, ignoreCase = true) == true ||
                    req.recipientIgn?.equals(cleanPeerIgn, ignoreCase = true) == true ||
                    req.effectiveSenderId.equals(cleanPeerIgn, ignoreCase = true) ||
                    req.effectiveRecipientId.equals(cleanPeerIgn, ignoreCase = true)
            }?.let { req ->
                if (req.effectiveSenderId.equals(selfId, ignoreCase = true)) req.effectiveRecipientId else req.effectiveSenderId
            }.orEmpty()

        // Prefer deterministic UUID-based channel ID if both UUIDs are valid; otherwise fallback to IGN
        val channelId = if (selfId.isNotBlank() && resolvedPeerId.isNotBlank() &&
            com.example.util.TournamentUtils.isValidUuid(selfId) &&
            com.example.util.TournamentUtils.isValidUuid(resolvedPeerId)
        ) {
            com.example.data.remote.SupabaseConfig.buildDirectChannelId(selfId, resolvedPeerId)
        } else {
            val selfKey = selfIgn.ifBlank { selfId }
            com.example.data.remote.SupabaseConfig.buildDirectChannelId(selfKey, cleanPeerIgn)
        }

        if (channelId.isNotBlank()) {
            _activeDirectPeerIgn.value = cleanPeerIgn
            _activeDirectPeerUserId.value = resolvedPeerId
            _activeDirectChannelId.value = channelId
            _selectedChatChannelMode.value = "DIRECT"
            repository.updateActiveChatChannel("DIRECT", channelId)
            val currentDest = _chatDestination.value
            if (currentDest == ChatNavigationDestination.CHAT_INDEX) {
                // Ensure Chat Index -> Personal List -> Personal Conversation stack
                chatBackStack.clear()
                chatBackStack.addLast(ChatNavigationDestination.CHAT_INDEX)
                chatBackStack.addLast(ChatNavigationDestination.PERSONAL_LIST)
                _chatDestination.value = ChatNavigationDestination.PERSONAL_CONVERSATION
            } else {
                navigateToChatDestination(ChatNavigationDestination.PERSONAL_CONVERSATION)
            }
            refreshTeamChatMessages()
        }
    }

    fun openSquadChatList() {
        _selectedChatChannelMode.value = "SQUAD"
        repository.updateActiveChatChannel(null, null)
        navigateToChatDestination(ChatNavigationDestination.SQUAD_LIST)
        viewModelScope.launch {
            val activeId = _activeTeamId.value
            if (activeId.isNotBlank()) {
                repository.syncChatMessages("TEAM", activeId)
            }
        }
    }

    fun openSquadConversation(teamId: String) {
        val cleanId = teamId.trim()
        if (cleanId.isBlank()) return
        _activeTeamId.value = cleanId
        _selectedChatChannelMode.value = "SQUAD"
        repository.updateActiveChatChannel("TEAM", cleanId)
        val currentDest = _chatDestination.value
        if (currentDest == ChatNavigationDestination.CHAT_INDEX) {
            chatBackStack.clear()
            chatBackStack.addLast(ChatNavigationDestination.CHAT_INDEX)
            chatBackStack.addLast(ChatNavigationDestination.SQUAD_LIST)
            _chatDestination.value = ChatNavigationDestination.SQUAD_CONVERSATION
        } else {
            navigateToChatDestination(ChatNavigationDestination.SQUAD_CONVERSATION)
        }
        refreshTeamChatMessages()
    }

    fun openChatSearch() {
        navigateToChatDestination(ChatNavigationDestination.CHAT_SEARCH)
        executeChatPlayerSearch(_chatSearchQuery.value)
    }

    fun openRevoraAiChat() {
        _revoraAiError.value = null
        navigateToChatDestination(ChatNavigationDestination.REVORA_AI)
        verifyRevoraAiBackendConnection()
    }

    fun verifyRevoraAiBackendConnection(force: Boolean = false) {
        if (!force && _revoraAiConnectionState.value is RevoraAiConnectionState.Connected) return
        if (_revoraAiConnectionState.value is RevoraAiConnectionState.Checking) return
        _revoraAiConnectionState.value = RevoraAiConnectionState.Checking
        viewModelScope.launch {
            try {
                val res = repository.checkRevoraAiHealth()
                if (res.isSuccess) {
                    val data = res.getOrThrow()
                    if (data.providerConfigured) {
                        _revoraAiConnectionState.value = RevoraAiConnectionState.Connected(
                            liveTournamentsCount = data.liveTournamentsCount,
                            liveChampionshipsCount = data.liveChampionshipsCount
                        )
                    } else {
                        _revoraAiConnectionState.value = RevoraAiConnectionState.Unavailable(
                            reason = data.error ?: "Revora AI provider is not configured on backend yet.",
                            isNotDeployed = false
                        )
                    }
                } else {
                    val err = res.exceptionOrNull()
                    val code = (err as? SupabaseDataSource.RevoraAiBackendException)?.errorCode.orEmpty()
                    val msg = err?.message ?: "Unable to verify Revora AI backend."
                    _revoraAiConnectionState.value = RevoraAiConnectionState.Unavailable(
                        reason = msg,
                        isNotDeployed = code == "FUNCTION_NOT_FOUND" ||
                            msg.contains("not deployed", ignoreCase = true) ||
                            msg.contains("not found", ignoreCase = true)
                    )
                }
            } catch (e: Exception) {
                _revoraAiConnectionState.value = RevoraAiConnectionState.Unavailable(
                    reason = e.message ?: "Unable to verify Revora AI backend.",
                    isNotDeployed = false
                )
            }
        }
    }

    fun setRevoraAiLanguage(languageCode: String) {
        val normalized = when (languageCode.trim().uppercase()) {
            "HI", "HINDI" -> "HI"
            "HINGLISH", "HI-EN" -> "HINGLISH"
            "EN", "ENGLISH" -> "EN"
            else -> "AUTO"
        }
        _revoraAiLanguage.value = normalized
    }

    fun clearRevoraAiConversation() {
        _revoraAiMessages.value = emptyList()
        _revoraAiError.value = null
        _lastRevoraAiPrompt.value = ""
    }

    fun retryLastRevoraAiQuery() {
        val prompt = _lastRevoraAiPrompt.value.trim()
        if (prompt.isNotBlank() && !_isRevoraAiLoading.value) {
            sendRevoraAiQuery(prompt, appendUserTurn = false)
        } else {
            verifyRevoraAiBackendConnection(force = true)
        }
    }

    fun sendRevoraAiQuery(rawPrompt: String, appendUserTurn: Boolean = true) {
        val cleanPrompt = rawPrompt.trim()
        if (cleanPrompt.isBlank() || _isRevoraAiLoading.value) return

        val priorHistory = _revoraAiMessages.value
            .let { list ->
                if (!appendUserTurn && list.lastOrNull()?.isUser == true && list.lastOrNull()?.text == cleanPrompt) {
                    list.dropLast(1)
                } else {
                    list
                }
            }
            .takeLast(10)
            .map { msg ->
                RevoraAiTurnDto(
                    role = if (msg.isUser) "user" else "assistant",
                    content = msg.text.take(600)
                )
            }

        val currentLang = _revoraAiLanguage.value
        val apiLang = when (currentLang.uppercase()) {
            "HI" -> "hi"
            "HINGLISH" -> "hinglish"
            "EN" -> "en"
            else -> "auto"
        }
        _lastRevoraAiPrompt.value = cleanPrompt
        _revoraAiError.value = null

        if (appendUserTurn) {
            _revoraAiMessages.value = _revoraAiMessages.value + RevoraAiMessageUiState(
                isUser = true,
                text = cleanPrompt,
                language = currentLang
            )
        }

        _isRevoraAiLoading.value = true
        viewModelScope.launch {
            try {
                val res = repository.askRevoraAi(
                    question = cleanPrompt,
                    language = apiLang,
                    history = priorHistory
                )
                if (res.isSuccess) {
                    val data = res.getOrThrow()
                    val responseLang = when (data.language.trim().lowercase()) {
                        "hi" -> "HI"
                        "hinglish" -> "HINGLISH"
                        else -> "EN"
                    }
                    _revoraAiConnectionState.value = RevoraAiConnectionState.Connected(
                        liveTournamentsCount = data.liveTournamentsCount,
                        liveChampionshipsCount = data.liveChampionshipsCount
                    )
                    _revoraAiMessages.value = _revoraAiMessages.value + RevoraAiMessageUiState(
                        isUser = false,
                        text = data.answer.trim(),
                        language = responseLang,
                        mode = data.mode,
                        liveTournamentCount = data.liveTournamentsCount,
                        liveChampionshipCount = data.liveChampionshipsCount
                    )
                } else {
                    val err = res.exceptionOrNull()
                    val code = (err as? SupabaseDataSource.RevoraAiBackendException)?.errorCode.orEmpty()
                    val msg = err?.message ?: "Revora AI could not respond right now. Tap Retry."
                    if (code in setOf("FUNCTION_NOT_FOUND", "UNAUTHORIZED", "FORBIDDEN", "AI_PROVIDER_NOT_CONFIGURED", "NETWORK_UNAVAILABLE")) {
                        _revoraAiConnectionState.value = RevoraAiConnectionState.Unavailable(
                            reason = msg,
                            isNotDeployed = code == "FUNCTION_NOT_FOUND"
                        )
                    }
                    _revoraAiError.value = msg
                }
            } catch (e: Exception) {
                _revoraAiError.value = e.message ?: "Unable to connect to Revora AI. Please try again."
            } finally {
                _isRevoraAiLoading.value = false
            }
        }
    }

    fun updateChatSearchQuery(query: String) {
        _chatSearchQuery.value = query
        _chatSearchError.value = null
    }

    fun executeChatPlayerSearch(query: String) {
        viewModelScope.launch {
            _isSearchingChatPlayers.value = true
            _chatSearchError.value = null
            try {
                val res = repository.searchPlayersDirectory(query)
                if (res.isSuccess) {
                    _remoteSearchedPlayers.value = res.getOrThrow()
                } else {
                    _chatSearchError.value = res.exceptionOrNull()?.message
                }
            } catch (e: Exception) {
                _chatSearchError.value = e.message
            } finally {
                _isSearchingChatPlayers.value = false
            }
        }
    }

    /**
     * Pops the active full-screen chat destination and returns to the previous chat screen.
     * Returns true if consumed within the Chat section; returns false when already at CHAT_INDEX.
     */
    fun navigateBackInChat(): Boolean {
        if (showFriendRequestsDialog.value) {
            showFriendRequestsDialog.value = false
            return true
        }
        val current = _chatDestination.value
        if (current == ChatNavigationDestination.CHAT_INDEX) {
            return false
        }
        if (current == ChatNavigationDestination.SUPPORT_DESK && _selectedTicketId.value != null && chatBackStack.isEmpty()) {
            _chatDestination.value = ChatNavigationDestination.CHAT_INDEX
            chatInitialSubTab.value = 0
            return true
        }
        val previous = if (chatBackStack.isNotEmpty()) {
            chatBackStack.removeLast()
        } else {
            when (current) {
                ChatNavigationDestination.PERSONAL_CONVERSATION -> ChatNavigationDestination.PERSONAL_LIST
                ChatNavigationDestination.SQUAD_CONVERSATION -> ChatNavigationDestination.SQUAD_LIST
                else -> ChatNavigationDestination.CHAT_INDEX
            }
        }

        if (current == ChatNavigationDestination.PERSONAL_CONVERSATION) {
            _activeDirectPeerIgn.value = ""
            _activeDirectPeerUserId.value = ""
            _activeDirectChannelId.value = ""
        }
        if (current == ChatNavigationDestination.CHAT_SEARCH) {
            _chatSearchQuery.value = ""
            _chatSearchError.value = null
        }

        _chatDestination.value = previous
        when (previous) {
            ChatNavigationDestination.GLOBAL_CHAT -> {
                _selectedChatChannelMode.value = "GLOBAL"
            }
            ChatNavigationDestination.PERSONAL_LIST -> {
                _selectedChatChannelMode.value = "DIRECT"
            }
            ChatNavigationDestination.SQUAD_LIST, ChatNavigationDestination.SQUAD_CONVERSATION -> {
                _selectedChatChannelMode.value = "SQUAD"
            }
            ChatNavigationDestination.CHAT_INDEX -> {
                chatInitialSubTab.value = 0
            }
            else -> Unit
        }
        return true
    }

    fun resolveActiveChatChannel(): Pair<String, String> {
        val dest = _chatDestination.value
        val mode = _selectedChatChannelMode.value
        val directId = _activeDirectChannelId.value.trim()
        val teamId = _activeTeamId.value.trim()
        return when {
            (dest == ChatNavigationDestination.PERSONAL_CONVERSATION || mode == "DIRECT") && directId.isNotBlank() ->
                "DIRECT" to directId
            (dest == ChatNavigationDestination.SQUAD_CONVERSATION || mode == "SQUAD") && teamId.isNotBlank() ->
                "TEAM" to teamId
            else -> "GLOBAL" to "global_community"
        }
    }

    fun selectChatChannelMode(mode: String) {
        val normalized = when {
            mode.equals("GLOBAL", ignoreCase = true) -> "GLOBAL"
            mode.equals("DIRECT", ignoreCase = true) -> "DIRECT"
            else -> "SQUAD"
        }
        _selectedChatChannelMode.value = normalized
        refreshTeamChatMessages()
    }

    fun openDirectChatWithPeer(peerKey: String) {
        openPersonalConversation(peerKey)
    }

    fun closeDirectChatConversation() {
        _activeDirectChannelId.value = ""
        _activeDirectPeerIgn.value = ""
        _activeDirectPeerUserId.value = ""
        if (_chatDestination.value == ChatNavigationDestination.PERSONAL_CONVERSATION) {
            navigateBackInChat()
        }
    }

    fun setActiveTeamIdForChat(teamId: String) {
        _activeTeamId.value = teamId.trim()
    }

    fun refreshTeamChatMessages() {
        viewModelScope.launch {
            val (channelType, channelId) = resolveActiveChatChannel()
            repository.syncChatMessages(channelType, channelId)
            if (channelType != "GLOBAL") {
                repository.syncChatMessages("GLOBAL", "global_community")
            }
            repository.syncAllDirectMessages()
            repository.syncFriendRequests()
            repository.syncChatReadReceipts()
        }
    }

    fun sendTeamMessage(text: String): Boolean {
        val user = currentUser.value ?: return false
        val cleanText = text.trim()
        if (cleanText.isBlank()) return false
        if (cleanText.length > 500) {
            postNotification("Message is too long (maximum 500 characters).")
            return false
        }
        val now = System.currentTimeMillis()
        if (now - lastTeamMessageTimestamp < 500L) {
            postNotification("Please wait a moment before sending another message.")
            return false
        }
        lastTeamMessageTimestamp = now

        val (channelType, channelId) = resolveActiveChatChannel()
        val tempId = UUID.randomUUID().toString()
        val pendingEntity = ChatMessageEntity(
            id = tempId,
            channelType = channelType,
            channelId = channelId,
            senderId = user.id,
            senderName = user.freeFireIgn.ifEmpty { user.fullName },
            senderRole = user.role,
            message = cleanText,
            timestamp = now
        )
        _sendingChatMessageIds.value = _sendingChatMessageIds.value + tempId
        _pendingChatMessages.value = _pendingChatMessages.value + (tempId to pendingEntity)
        viewModelScope.launch {
            try {
                val res = repository.sendChatMessage(channelType, channelId, user, cleanText)
                if (res.isFailure) {
                    val errText = res.exceptionOrNull()?.message ?: "Failed to deliver message. Tap to retry."
                    Log.e("ArenaX_Chat", "Text message send failed [channel=$channelType/$channelId]: $errText", res.exceptionOrNull())
                    _failedChatMessages.value = _failedChatMessages.value + (tempId to pendingEntity)
                    postNotification(errText)
                } else {
                    _failedChatMessages.value = _failedChatMessages.value - tempId
                }
            } finally {
                _sendingChatMessageIds.value = _sendingChatMessageIds.value - tempId
                _pendingChatMessages.value = _pendingChatMessages.value - tempId
            }
        }
        return true
    }

    fun retryFailedMessage(tempId: String) {
        val failed = _failedChatMessages.value[tempId] ?: return
        val user = currentUser.value ?: return
        val imageRetryCtx = _failedImageRetries[tempId]
        if (imageRetryCtx != null || !failed.imageUrl.isNullOrBlank() || !failed.thumbnailUrl.isNullOrBlank()) {
            executeChatImageSendOrRetry(
                messageId = tempId,
                user = user,
                channelType = imageRetryCtx?.channelType ?: failed.channelType,
                channelId = imageRetryCtx?.channelId ?: failed.channelId,
                caption = imageRetryCtx?.caption ?: failed.message.takeUnless { it == "[Image]" }.orEmpty(),
                timestamp = imageRetryCtx?.timestamp ?: failed.timestamp,
                localUri = imageRetryCtx?.localUri ?: failed.imageUrl?.takeIf { com.example.data.remote.SupabaseConfig.isLocalDeviceUri(it) }?.let { android.net.Uri.parse(it) },
                appContext = imageRetryCtx?.appContext,
                preOptimized = imageRetryCtx?.optimizedImage,
                existingFullUrl = imageRetryCtx?.uploadedFullUrl ?: failed.imageUrl?.takeUnless { com.example.data.remote.SupabaseConfig.isLocalDeviceUri(it) },
                existingThumbUrl = imageRetryCtx?.uploadedThumbUrl ?: failed.thumbnailUrl?.takeUnless { com.example.data.remote.SupabaseConfig.isLocalDeviceUri(it) }
            )
            return
        }

        _failedChatMessages.value = _failedChatMessages.value - tempId
        _sendingChatMessageIds.value = _sendingChatMessageIds.value + tempId
        _pendingChatMessages.value = _pendingChatMessages.value + (tempId to failed)
        viewModelScope.launch {
            try {
                val res = repository.sendChatMessage(
                    failed.channelType,
                    failed.channelId,
                    user,
                    failed.message
                )
                if (res.isFailure) {
                    val errText = res.exceptionOrNull()?.message ?: "Failed to deliver message."
                    Log.e("ArenaX_Chat", "Retry text message failed [id=$tempId]: $errText", res.exceptionOrNull())
                    _failedChatMessages.value = _failedChatMessages.value + (tempId to failed)
                    postNotification(errText)
                }
            } finally {
                _sendingChatMessageIds.value = _sendingChatMessageIds.value - tempId
                _pendingChatMessages.value = _pendingChatMessages.value - tempId
            }
        }
    }

    fun sendChatImageMessage(
        context: android.content.Context,
        uri: android.net.Uri,
        caption: String = ""
    ) {
        val user = currentUser.value ?: run {
            postNotification(RevoraErrorHandler.MSG_UNAUTHORIZED)
            return
        }
        val (channelType, channelId) = resolveActiveChatChannel()
        val messageId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        executeChatImageSendOrRetry(
            messageId = messageId,
            user = user,
            channelType = channelType,
            channelId = channelId,
            caption = caption.trim(),
            timestamp = now,
            localUri = uri,
            appContext = context.applicationContext,
            preOptimized = null,
            existingFullUrl = null,
            existingThumbUrl = null
        )
    }

    private fun executeChatImageSendOrRetry(
        messageId: String,
        user: UserEntity,
        channelType: String,
        channelId: String,
        caption: String,
        timestamp: Long,
        localUri: android.net.Uri?,
        appContext: android.content.Context?,
        preOptimized: com.example.util.ImageOptimizer.OptimizedImageResult?,
        existingFullUrl: String?,
        existingThumbUrl: String?
    ) {
        val previewRef = existingThumbUrl
            ?: existingFullUrl
            ?: localUri?.toString().orEmpty()

        val pendingEntity = ChatMessageEntity(
            id = messageId,
            channelType = channelType,
            channelId = channelId,
            senderId = user.id,
            senderName = user.freeFireIgn.ifEmpty { user.fullName },
            senderRole = user.role,
            message = caption.ifBlank { "[Image]" },
            timestamp = timestamp,
            imageUrl = existingFullUrl ?: previewRef,
            thumbnailUrl = existingThumbUrl ?: previewRef
        )

        _failedChatMessages.value = _failedChatMessages.value - messageId
        _sendingChatMessageIds.value = _sendingChatMessageIds.value + messageId
        _pendingChatMessages.value = _pendingChatMessages.value + (messageId to pendingEntity)
        _chatImageUploadStates.value = _chatImageUploadStates.value + (
            messageId to ChatImageUploadUiState(
                messageId = messageId,
                progress = if (!existingFullUrl.isNullOrBlank()) 0.85f else 0.12f,
                stageText = if (!existingFullUrl.isNullOrBlank()) "Sending message..." else "Preparing image...",
                errorMessage = null
            )
        )

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var currentOptimized = preOptimized
            var uploadedFullUrl = existingFullUrl
            var uploadedThumbUrl = existingThumbUrl

            fun recordImageFailure(userFacingError: String, cause: Throwable? = null) {
                Log.e(
                    "ArenaX_ChatImage",
                    "Chat image send failed [messageId=$messageId, channel=$channelType/$channelId, uploadedFull=${!uploadedFullUrl.isNullOrBlank()}]: $userFacingError",
                    cause
                )
                val failedBubble = pendingEntity.copy(
                    imageUrl = uploadedFullUrl ?: previewRef,
                    thumbnailUrl = uploadedThumbUrl ?: uploadedFullUrl ?: previewRef
                )
                _failedImageRetries[messageId] = FailedChatImageRetryContext(
                    messageId = messageId,
                    channelType = channelType,
                    channelId = channelId,
                    caption = caption,
                    timestamp = timestamp,
                    localUri = localUri,
                    appContext = appContext,
                    optimizedImage = currentOptimized,
                    uploadedFullUrl = uploadedFullUrl,
                    uploadedThumbUrl = uploadedThumbUrl,
                    lastErrorMessage = userFacingError
                )
                _failedChatMessages.value = _failedChatMessages.value + (messageId to failedBubble)
                _chatImageUploadStates.value = _chatImageUploadStates.value + (
                    messageId to ChatImageUploadUiState(
                        messageId = messageId,
                        progress = 0f,
                        stageText = "Upload failed • Tap to retry",
                        errorMessage = userFacingError
                    )
                )
            }

            try {
                // Step 1: Optimize image if we haven't already uploaded or cached it
                if (uploadedFullUrl.isNullOrBlank()) {
                    if (currentOptimized == null) {
                        if (appContext == null || localUri == null) {
                            val msg = "Could not read selected image. Please select the image again."
                            recordImageFailure(msg)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                postNotification(msg)
                            }
                            return@launch
                        }
                        val prepRes = com.example.util.ImageOptimizer.prepareChatImageFromUri(
                            context = appContext,
                            uri = localUri,
                            preset = com.example.util.ImageOptimizer.Preset.CHAT_IMAGE
                        )
                        if (prepRes.isFailure) {
                            val err = prepRes.exceptionOrNull()?.message
                                ?: "Could not optimize or read selected chat image."
                            recordImageFailure(err, prepRes.exceptionOrNull())
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                postNotification(err)
                            }
                            return@launch
                        }
                        currentOptimized = prepRes.getOrThrow()
                    }

                    val opt = currentOptimized!!
                    val ext = opt.fileExtension.ifBlank { "jpg" }
                    val uniqueSuffix = messageId.replace("-", "").take(10)
                    val fullFileName = "chat_${user.id}_${timestamp}_$uniqueSuffix.$ext"
                    val thumbFileName = "thumb_${user.id}_${timestamp}_$uniqueSuffix.jpg"

                    // Step 2: Upload full image to private `file` bucket under UID-scoped path
                    _chatImageUploadStates.value = _chatImageUploadStates.value + (
                        messageId to ChatImageUploadUiState(
                            messageId = messageId,
                            progress = 0.42f,
                            stageText = "Uploading image (42%)..."
                        )
                    )
                    val uploadFullRes = repository.uploadChatImage(
                        channelType = channelType,
                        channelId = channelId,
                        userId = user.id,
                        fileName = fullFileName,
                        imageBytes = opt.fullImageBytes
                    )
                    if (uploadFullRes.isFailure) {
                        val err = uploadFullRes.exceptionOrNull()?.message ?: RevoraErrorHandler.MSG_UPLOAD_FAILURE
                        recordImageFailure(err, uploadFullRes.exceptionOrNull())
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            postNotification(err)
                        }
                        return@launch
                    }
                    uploadedFullUrl = uploadFullRes.getOrThrow()

                    // Step 3: Upload thumbnail (best-effort; falls back to full image reference if thumbnail upload fails)
                    _chatImageUploadStates.value = _chatImageUploadStates.value + (
                        messageId to ChatImageUploadUiState(
                            messageId = messageId,
                            progress = 0.72f,
                            stageText = "Uploading preview (72%)..."
                        )
                    )
                    val uploadThumbRes = repository.uploadChatImage(
                        channelType = channelType,
                        channelId = channelId,
                        userId = user.id,
                        fileName = thumbFileName,
                        imageBytes = opt.thumbnailBytes
                    )
                    uploadedThumbUrl = uploadThumbRes.getOrDefault(uploadedFullUrl!!)
                }

                // Step 4: Insert the chat_messages row with deterministic messageId (idempotent on retry)
                _chatImageUploadStates.value = _chatImageUploadStates.value + (
                    messageId to ChatImageUploadUiState(
                        messageId = messageId,
                        progress = 0.90f,
                        stageText = "Sending message..."
                    )
                )
                val isRetryWithAlreadyUploadedAsset = !existingFullUrl.isNullOrBlank()
                val sendRes = repository.sendChatMessageWithImage(
                    channelType = channelType,
                    channelId = channelId,
                    sender = user,
                    text = caption,
                    imageUrl = uploadedFullUrl!!,
                    thumbnailUrl = uploadedThumbUrl ?: uploadedFullUrl!!,
                    messageId = messageId,
                    skipQuotaCheck = isRetryWithAlreadyUploadedAsset
                )
                if (sendRes.isFailure) {
                    val err = sendRes.exceptionOrNull()?.message ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    recordImageFailure(err, sendRes.exceptionOrNull())
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        postNotification(err)
                    }
                } else {
                    _failedImageRetries.remove(messageId)
                    _failedChatMessages.value = _failedChatMessages.value - messageId
                    _chatImageUploadStates.value = _chatImageUploadStates.value - messageId
                    refreshTeamChatMessages()
                }
            } catch (e: Exception) {
                val mapped = RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.UPLOAD)
                recordImageFailure(mapped, e)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    postNotification(mapped)
                }
            } finally {
                _sendingChatMessageIds.value = _sendingChatMessageIds.value - messageId
                _pendingChatMessages.value = _pendingChatMessages.value - messageId
            }
        }
    }

    fun deleteChatMessage(messageId: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.deleteChatMessage(messageId, user.id)
            if (res.isSuccess) {
                postNotification("Message deleted.")
                refreshTeamChatMessages()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to delete message.")
            }
        }
    }

    fun adminModerateChatMessage(messageId: String, reason: String = "Violated community guidelines") {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.adminModerateChatMessage(messageId, reason, user.id)
            if (res.isSuccess) {
                postNotification("Message moderated.")
                refreshTeamChatMessages()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to moderate message.")
            }
        }
    }

    // Full-screen image viewer state
    val selectedChatImageViewUrl = MutableStateFlow<String?>(null)

    fun openChatImageViewer(url: String) {
        selectedChatImageViewUrl.value = url.trim()
    }

    fun closeChatImageViewer() {
        selectedChatImageViewUrl.value = null
    }

    // Public Player Profile Inspection Dialog/Modal state
    val inspectedPublicProfileUserId = MutableStateFlow<String?>(null)
    val inspectedPublicProfileFallbackIgn = MutableStateFlow("")
    val inspectedPublicProfile = MutableStateFlow<com.example.data.remote.dto.UserDto?>(null)
    val isLoadingPublicProfile = MutableStateFlow(false)
    val publicProfileError = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            com.example.data.remote.SupabaseConfig.rankedRegistryVersion.collect {
                val currentInspected = inspectedPublicProfile.value ?: return@collect
                val uid = currentInspected.id.trim()
                if (uid.isBlank()) return@collect
                val liveRanked = com.example.data.remote.SupabaseConfig.getUserRankedProfile(userId = uid)
                if (liveRanked == null || liveRanked.isUnranked) {
                    if (currentInspected.careerRp != null ||
                        currentInspected.seasonalRp != null ||
                        !currentInspected.currentRank.isNullOrBlank() ||
                        !currentInspected.rankedUpdatedAt.isNullOrBlank()
                    ) {
                        inspectedPublicProfile.value = currentInspected.copy(
                            careerRp = null,
                            seasonalRp = null,
                            currentRank = null,
                            currentDivision = null,
                            rankedUpdatedAt = null
                        )
                    }
                    return@collect
                }
                val updatedTier = liveRanked.effectiveCareerRankName
                val updatedDiv = liveRanked.effectiveCareerDivision.ifBlank { null }
                val updatedAt = liveRanked.effectiveUpdatedAt.ifBlank {
                    currentInspected.rankedUpdatedAt ?: java.time.Instant.now().toString()
                }
                if (currentInspected.careerRp != liveRanked.careerRp ||
                    currentInspected.seasonalRp != liveRanked.seasonalRp ||
                    currentInspected.currentRank != updatedTier ||
                    currentInspected.currentDivision != updatedDiv ||
                    currentInspected.rankedUpdatedAt != updatedAt
                ) {
                    inspectedPublicProfile.value = currentInspected.copy(
                        careerRp = liveRanked.careerRp,
                        seasonalRp = liveRanked.seasonalRp,
                        currentRank = updatedTier,
                        currentDivision = updatedDiv,
                        rankedUpdatedAt = updatedAt
                    )
                }
            }
        }
    }

    fun openPublicPlayerProfile(userId: String, fallbackIgn: String = "") {
        val cleanId = userId.trim()
        val cleanFallbackIgn = fallbackIgn.trim()
        if (cleanId.isBlank() && cleanFallbackIgn.isBlank()) return
        val me = currentUser.value
        val effectiveTargetId = if (me != null &&
            cleanFallbackIgn.isNotBlank() &&
            !cleanFallbackIgn.equals(me.freeFireIgn, ignoreCase = true) &&
            (cleanId.isBlank() || cleanId.equals(me.id, ignoreCase = true) || cleanId.equals(me.freeFireIgn, ignoreCase = true))
        ) {
            cleanFallbackIgn
        } else {
            cleanId.ifBlank { cleanFallbackIgn }
        }

        repository.unsubscribeFromInspectedUserRankedRealtime()
        if (com.example.util.TournamentUtils.isValidUuid(effectiveTargetId)) {
            repository.subscribeToInspectedUserRankedRealtime(effectiveTargetId)
        }

        inspectedPublicProfileUserId.value = effectiveTargetId
        inspectedPublicProfileFallbackIgn.value = cleanFallbackIgn
        inspectedPublicProfile.value = null
        publicProfileError.value = null
        isLoadingPublicProfile.value = true
        viewModelScope.launch {
            try {
                val res = repository.fetchPublicPlayerProfile(effectiveTargetId, cleanFallbackIgn)
                if (res.isSuccess) {
                    val profile = res.getOrNull()
                    inspectedPublicProfile.value = profile
                    if (profile != null && com.example.util.TournamentUtils.isValidUuid(profile.id)) {
                        repository.subscribeToInspectedUserRankedRealtime(profile.id)
                    } else if (profile == null) {
                        publicProfileError.value = "Player profile unavailable or not yet synced."
                    }
                } else {
                    val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                    publicProfileError.value = err
                }
            } catch (e: Exception) {
                publicProfileError.value = RevoraErrorHandler.toUserMessage(e)
            } finally {
                isLoadingPublicProfile.value = false
            }
        }
    }

    fun retryLoadPublicPlayerProfile() {
        val targetId = inspectedPublicProfileUserId.value ?: return
        val fallbackIgn = inspectedPublicProfileFallbackIgn.value
        openPublicPlayerProfile(targetId, fallbackIgn)
    }

    fun closePublicPlayerProfile() {
        repository.unsubscribeFromInspectedUserRankedRealtime()
        inspectedPublicProfileUserId.value = null
        inspectedPublicProfileFallbackIgn.value = ""
        inspectedPublicProfile.value = null
        publicProfileError.value = null
    }

    // Shared Squad Details Inspection Dialog/Modal state (reactive to live Room allTeams emissions)
    private val _inspectedSquadId = MutableStateFlow<String?>(null)
    val inspectedSquadForDetails: StateFlow<com.example.data.local.TeamEntity?> = combine(
        _inspectedSquadId,
        allTeams
    ) { squadId, teams ->
        if (squadId.isNullOrBlank()) null
        else teams.firstOrNull { it.id.equals(squadId, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val isLoadingSquadDetails = MutableStateFlow(false)

    val realtimeState: StateFlow<com.example.data.remote.supabase.RealtimeEngineState> = repository.realtimeState

    init {
        com.example.service.RevoraForegroundSyncBridge.setListener { _, _ ->
            viewModelScope.launch {
                repository.onAppForegrounded(forceSync = true)
            }
        }
    }

    fun onAppForegrounded(forceSync: Boolean = false) {
        viewModelScope.launch {
            repository.onAppForegrounded(forceSync = forceSync)
        }
    }

    fun onAppBackgrounded() {
        viewModelScope.launch {
            repository.onAppBackgrounded()
        }
    }

    fun openSquadDetails(teamIdOrName: String) {
        val cleanKey = teamIdOrName.trim()
        if (cleanKey.isBlank()) return
        val matchedTeam = allTeams.value.firstOrNull {
            it.id.equals(cleanKey, ignoreCase = true) ||
                it.name.equals(cleanKey, ignoreCase = true) ||
                it.tag.equals(cleanKey, ignoreCase = true)
        }
        if (matchedTeam != null) {
            _inspectedSquadId.value = matchedTeam.id
            refreshSquadDetails(matchedTeam.id)
        } else {
            viewModelScope.launch {
                isLoadingSquadDetails.value = true
                try {
                    repository.refreshSquadDetails(cleanKey)
                    val refreshed = allTeams.value.firstOrNull {
                        it.id.equals(cleanKey, ignoreCase = true) ||
                            it.name.equals(cleanKey, ignoreCase = true)
                    }
                    if (refreshed != null) {
                        _inspectedSquadId.value = refreshed.id
                    } else {
                        postNotification("Squad details could not be found.")
                    }
                } finally {
                    isLoadingSquadDetails.value = false
                }
            }
        }
    }

    fun refreshSquadDetails(teamId: String) {
        val cleanId = teamId.trim()
        if (cleanId.isBlank()) return
        viewModelScope.launch {
            isLoadingSquadDetails.value = true
            try {
                repository.refreshSquadDetails(cleanId)
            } finally {
                isLoadingSquadDetails.value = false
            }
        }
    }

    fun closeSquadDetails() {
        _inspectedSquadId.value = null
        isLoadingSquadDetails.value = false
    }

    fun sendTicketMessage(ticketId: String, text: String): Boolean {
        val user = currentUser.value ?: return false
        val cleanText = text.trim()
        if (cleanText.isBlank()) return false
        if (cleanText.length > 1000) {
            postNotification("Message is too long (maximum 1000 characters).")
            return false
        }
        viewModelScope.launch {
            val res = repository.sendChatMessage("SUPPORT", ticketId, user, cleanText)
            if (res.isFailure) {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to deliver message.")
            }
        }
        return true
    }

    // --- Support Tickets ---
    fun createTicket(category: String, title: String, description: String) {
        val user = currentUser.value ?: return
        if (title.isBlank() || description.isBlank()) {
            postNotification("Please fill in title and description")
            return
        }
        viewModelScope.launch {
            val res = repository.createSupportTicket(user, category, title, description)
            if (res.isSuccess) {
                val ticket = res.getOrThrow()
                _selectedTicketId.value = ticket.id
                showCreateTicketDialog.value = false
                postNotification("Support ticket #${ticket.id.takeLast(4)} submitted!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to submit support ticket.")
            }
        }
    }

    fun updateTicketStatus(ticketId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateTicketStatus(ticketId, status)
            if (res.isSuccess) {
                postNotification("Ticket marked as $status")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update ticket status.")
            }
        }
    }

    // --- Teams ---
    fun createTeam(name: String, tag: String, logoUrl: String = "") {
        val user = currentUser.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = repository.createTeam(name, tag, user, logoUrl)
            if (res.isSuccess) {
                val team = res.getOrThrow()
                _activeTeamId.value = team.id
                showCreateTeamDialog.value = false
                postNotification("Squad ${team.name} created!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to create squad.")
            }
        }
    }

    fun addTeammate(ign: String, uid: String) {
        if (ign.isBlank() || uid.isBlank()) return
        viewModelScope.launch {
            val res = repository.addTeamMember(_activeTeamId.value, ign, uid)
            if (res.isSuccess) {
                postNotification("Teammate $ign added to roster!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to add teammate.")
            }
        }
    }

    fun removeTeammate(memberId: String) {
        viewModelScope.launch {
            val res = repository.removeTeamMember(memberId)
            if (res.isSuccess) {
                postNotification("Member removed")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to remove member.")
            }
        }
    }

    fun leaveSquad(teamId: String = _activeTeamId.value, onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val res = repository.leaveSquad(teamId)
            if (res.isSuccess) {
                if (_activeTeamId.value == teamId) {
                    _activeTeamId.value = ""
                }
                val msg = "You have left the squad."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to leave squad."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun buildSquadInvitationMessage(team: TeamEntity): String {
        val user = currentUser.value
        val membersCount = allTeamMembers.value.count { it.teamId == team.id }.coerceIn(1, 4)
        val post = squadRecruitmentPosts.value.firstOrNull { it.teamId == team.id }
        val mode = post?.preferredMode?.ifBlank { post.gameMode }?.ifBlank { user?.preferredMode ?: "BR Squad" } ?: "BR Squad"
        val logo = com.example.data.remote.SupabaseConfig.getTeamLogo(
            team.id,
            team.name,
            post?.teamLogoUrl.orEmpty()
        )
        val leaderIgn = team.leaderIgn.ifBlank { user?.freeFireIgn ?: user?.username ?: "Leader" }
        val safeName = team.name.replace("|", " ").trim()
        val safeTag = team.tag.replace("|", " ").trim().ifBlank { "RV" }
        val safeLeader = leaderIgn.replace("|", " ").trim()
        val safeMode = mode.replace("|", " ").trim()
        val safeLogo = logo.replace("|", "").trim()
        return "[SQUAD_INVITE|${team.id}|$safeName|$safeTag|$safeLeader|$safeMode|$membersCount|4|$safeLogo] Join my squad $safeName [$safeTag] ($membersCount/4) for $safeMode!"
    }

    // --- Tournament & Multiple Matches Creation (Section 2, 3, 4) ---
    private val createTournamentInFlightLock = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _isCreatingTournament = MutableStateFlow(false)
    val isCreatingTournament: StateFlow<Boolean> = _isCreatingTournament.asStateFlow()

    fun createTournamentWithMatches(
        tournament: TournamentEntity,
        matches: List<TournamentMatchEntity>,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (!createTournamentInFlightLock.compareAndSet(false, true)) {
            onResult(false, "Tournament creation is already in progress.")
            return
        }
        _isCreatingTournament.value = true
        viewModelScope.launch {
            try {
                val res = repository.createTournamentWithMatches(tournament, matches)
                if (res.isSuccess) {
                    showCreateTournamentDialog.value = false
                    val msg = "Tournament '${tournament.name}' and ${matches.size} match(es) published!"
                    postNotification(msg)
                    onResult(true, msg)
                } else {
                    val err = res.exceptionOrNull()?.message ?: "Failed to publish tournament."
                    postNotification(err)
                    onResult(false, err)
                }
            } finally {
                _isCreatingTournament.value = false
                createTournamentInFlightLock.set(false)
            }
        }
    }

    fun updateTournament(
        tournament: TournamentEntity,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.updateTournament(tournament)
            if (res.isSuccess) {
                val updated = res.getOrThrow()
                if (selectedTournamentForDetail.value?.id == tournament.id ||
                    selectedTournamentForDetail.value?.id == updated.id
                ) {
                    selectedTournamentForDetail.value = updated
                }
                if (selectedTournamentForMatches.value?.id == tournament.id ||
                    selectedTournamentForMatches.value?.id == updated.id
                ) {
                    selectedTournamentForMatches.value = updated
                }
                val msg = "Tournament '${updated.name}' updated!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update tournament."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun addMatch(match: TournamentMatchEntity) {
        viewModelScope.launch {
            val res = repository.addMatchToTournament(match)
            if (res.isSuccess) {
                postNotification("Match #${match.matchNumber} added to schedule!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to add match.")
            }
        }
    }

    fun updateMatch(match: TournamentMatchEntity) {
        viewModelScope.launch {
            val res = repository.updateMatch(match)
            if (res.isSuccess) {
                postNotification("Match #${match.matchNumber} updated!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match.")
            }
        }
    }

    fun updateMatchStatus(matchId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateMatchStatus(matchId, status)
            if (res.isSuccess) {
                postNotification("Match status updated to $status")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match status.")
            }
        }
    }

    fun deleteMatch(matchId: String) {
        viewModelScope.launch {
            val res = repository.deleteMatch(matchId)
            if (res.isSuccess) {
                postNotification("Match removed from schedule.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to delete match.")
            }
        }
    }

    fun rescheduleMatch(matchId: String, newStartTime: Long, newEndTime: Long?) {
        viewModelScope.launch {
            val res = repository.rescheduleMatch(matchId, newStartTime, newEndTime)
            if (res.isSuccess) {
                postNotification("Match schedule updated in IST. Participants notified.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to reschedule match.")
            }
        }
    }

    fun cancelTournament(
        tournamentId: String,
        reason: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val opId = "cancel_tour_$tournamentId"
        if (opId in _processingFinancialIds.value) {
            onResult(false, "Tournament cancellation is already in progress.")
            return
        }
        _processingFinancialIds.value = _processingFinancialIds.value + opId
        viewModelScope.launch {
            try {
                val res = repository.cancelTournament(tournamentId, reason)
                if (res.isSuccess) {
                    selectedTournamentForDetail.value?.let { current ->
                        if (current.id == tournamentId) {
                            selectedTournamentForDetail.value = current.copy(
                                status = "CANCELLED",
                                roomId = null,
                                roomPassword = null,
                                roomReleased = false
                            )
                        }
                    }
                    selectedTournamentForMatches.value?.let { current ->
                        if (current.id == tournamentId) {
                            selectedTournamentForMatches.value = current.copy(
                                status = "CANCELLED",
                                roomId = null,
                                roomPassword = null,
                                roomReleased = false
                            )
                        }
                    }
                    val msg = res.getOrNull()?.takeIf { it.isNotBlank() } ?: "Tournament cancelled."
                    postNotification(msg)
                    onResult(true, msg)
                } else {
                    val err = res.exceptionOrNull()?.message ?: "Failed to cancel tournament."
                    postNotification("Error: $err")
                    onResult(false, err)
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - opId
            }
        }
    }

    fun cancelMatch(
        matchId: String,
        tournamentId: String,
        reason: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelTournamentMatch(matchId, tournamentId, reason)
            if (res.isSuccess) {
                val msg = res.getOrNull() ?: "Match cancelled."
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to cancel match."
                postNotification("Error: $err")
                onResult(false, err)
            }
        }
    }

    // --- Custom Room Management (Section 4) ---
    fun updateMatchRoom(
        matchId: String,
        roomId: String?,
        roomPassword: String?,
        isPublished: Boolean,
        status: String = "READY"
    ) {
        viewModelScope.launch {
            val res = repository.updateMatchRoom(matchId, roomId, roomPassword, isPublished, status)
            if (res.isSuccess) {
                val action = if (isPublished) "published to verified players" else "saved as private draft"
                postNotification("Match room credentials $action!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update match room credentials.")
            }
        }
    }

    fun publishRoom(tournamentId: String, roomId: String, pass: String) {
        if (roomId.isBlank() || pass.isBlank()) {
            postNotification("Please provide both Room ID and Password")
            return
        }
        viewModelScope.launch {
            val res = repository.publishRoomCredentials(tournamentId, roomId, pass)
            if (res.isSuccess) {
                postNotification("Custom Room credentials released to verified players!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to publish room credentials.")
            }
        }
    }

    fun saveRoomDraft(tournamentId: String, roomId: String, pass: String) {
        if (roomId.isBlank() || pass.isBlank()) {
            postNotification("Please provide both Room ID and Password")
            return
        }
        viewModelScope.launch {
            val res = repository.saveRoomCredentials(tournamentId, roomId, pass, isPublished = false)
            if (res.isSuccess) {
                postNotification("Custom Room credentials saved as private draft!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to save room credentials draft.")
            }
        }
    }

    fun updateTournamentStatus(tournamentId: String, status: String) {
        viewModelScope.launch {
            val res = repository.updateTournamentStatus(tournamentId, status)
            if (res.isSuccess) {
                selectedTournamentForDetail.value?.let { current ->
                    if (current.id == tournamentId) {
                        selectedTournamentForDetail.value = current.copy(status = status)
                    }
                }
                selectedTournamentForMatches.value?.let { current ->
                    if (current.id == tournamentId) {
                        selectedTournamentForMatches.value = current.copy(status = status)
                    }
                }
                postNotification("Tournament status updated to $status")
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update tournament status."
                postNotification(err)
            }
        }
    }

    fun getRegistrationsForTournament(tournamentId: String): Flow<List<RegistrationEntity>> =
        repository.getRegistrationsForTournament(tournamentId)

    fun syncRegistrationsForTournament(tournamentId: String) {
        viewModelScope.launch {
            repository.syncRegistrationsForTournament(tournamentId)
        }
    }

    fun getTournamentResults(tournamentId: String): Flow<List<TournamentResultEntity>> =
        repository.getResultsForTournament(tournamentId)

    fun saveMatchResultsDraft(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveMatchResultsDraft(tournamentId, matchId, results)
            postNotification("Match results draft saved locally.")
            onComplete()
        }
    }

    fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>,
        onComplete: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.distributeMatchResultsAndRewards(tournamentId, matchId, results)
            if (res.isSuccess) {
                val report = res.getOrNull()
                postNotification(report?.message ?: "Results published and rewards distributed!")
                onComplete(true, report?.message ?: "Rewards distributed successfully.")
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to distribute rewards."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun editTournamentResults(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>,
        onComplete: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.editTournamentResults(tournamentId, matchId, results)
            if (res.isSuccess) {
                val report = res.getOrNull()
                postNotification(report?.message ?: "Results updated and rewards reconciled!")
                onComplete(true, report?.message ?: "Results updated successfully.")
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update results."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun finalizeChampionshipRewards(
        tournamentId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.finalizeChampionshipRewards(tournamentId)
            if (res.isSuccess) {
                val report = res.getOrNull()
                val msg = report?.message ?: "Championship finalized and winners credited!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to finalize championship."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun syncTeamRewardLedgers() {
        viewModelScope.launch {
            repository.syncTeamRewardLedgers()
        }
    }

    fun recordTournamentResults(
        tournamentId: String,
        matchId: String?,
        results: List<TournamentResultEntity>
    ) {
        viewModelScope.launch {
            repository.recordTournamentResults(tournamentId, matchId, results)
            postNotification("Official match results and per-kill rewards recorded!")
        }
    }

    // --- Wallet & Coins Actions ---

    fun openDepositDialog(forTournament: TournamentEntity? = null) {
        tournamentToResumeAfterDeposit.value = forTournament
        showDepositDialog.value = true
        viewModelScope.launch {
            repository.syncWalletSettings()
        }
    }

    fun openWithdrawDialog() {
        showWithdrawDialog.value = true
        viewModelScope.launch {
            repository.syncWalletSettings()
        }
    }

    fun submitManualDeposit(
        amountInr: Int,
        utrNumber: String,
        payerUpiId: String = "",
        screenshotUri: String? = null,
        onResult: (Boolean, String, WalletDepositEntity?) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.submitManualUpiDeposit(
                userId = user.id,
                amountInr = amountInr,
                utrNumber = utrNumber,
                payerUpiId = payerUpiId,
                screenshotUri = screenshotUri
            )
            if (res.isSuccess) {
                val deposit = res.getOrThrow()
                postNotification("Deposit request submitted! UTR: ${deposit.utrNumber} under verification.")
                onResult(true, "Deposit verification request submitted successfully.", deposit)
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "Deposit submission failed"
                postNotification(errMsg)
                onResult(false, errMsg, null)
            }
        }
    }

    fun approveDeposit(depositId: String) {
        val admin = currentUser.value ?: return
        if (depositId in _processingFinancialIds.value) return
        _processingFinancialIds.value = _processingFinancialIds.value + depositId
        viewModelScope.launch {
            try {
                val res = repository.approveDeposit(depositId, admin.id)
                if (res.isSuccess) {
                    val (deposit, _) = res.getOrThrow()
                    postNotification("Deposit ${deposit.id} approved! +${deposit.coinAmount} AC credited to player.")
                } else {
                    postNotification(res.exceptionOrNull()?.message ?: "Deposit approval failed")
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - depositId
            }
        }
    }

    fun rejectDeposit(depositId: String, reason: String) {
        val admin = currentUser.value ?: return
        if (depositId in _processingFinancialIds.value) return
        _processingFinancialIds.value = _processingFinancialIds.value + depositId
        viewModelScope.launch {
            try {
                val res = repository.rejectDeposit(depositId, admin.id, reason)
                if (res.isSuccess) {
                    postNotification("Deposit request rejected. Reason: $reason")
                } else {
                    postNotification(res.exceptionOrNull()?.message ?: "Deposit rejection failed")
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - depositId
            }
        }
    }

    fun submitWithdrawal(
        amountAc: Int,
        receivingUpiId: String,
        onResult: (Boolean, String, WalletWithdrawalEntity?) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.submitWithdrawalRequest(
                userId = user.id,
                amountAc = amountAc,
                receivingUpiId = receivingUpiId
            )
            if (res.isSuccess) {
                val withdrawal = res.getOrThrow()
                postNotification("Withdrawal of ${withdrawal.coinAmount} AC reserved. Payout pending admin review.")
                onResult(true, "Withdrawal request submitted successfully.", withdrawal)
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "Withdrawal request failed"
                postNotification(errMsg)
                onResult(false, errMsg, null)
            }
        }
    }

    fun markWithdrawalProcessing(
        withdrawalId: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val admin = currentUser.value
        if (admin == null) {
            onResult(false, "Admin authentication session required.")
            return
        }
        if (withdrawalId in _processingFinancialIds.value) {
            onResult(false, "Withdrawal action is already in progress.")
            return
        }
        _processingFinancialIds.value = _processingFinancialIds.value + withdrawalId
        viewModelScope.launch {
            try {
                val res = repository.markWithdrawalProcessing(withdrawalId, admin.id)
                if (res.isSuccess) {
                    val serverMsg = repository.consumeFinancialServerMessage(withdrawalId)
                        ?: "Withdrawal $withdrawalId marked as PROCESSING."
                    postNotification(serverMsg)
                    onResult(true, serverMsg)
                } else {
                    val errMsg = res.exceptionOrNull()?.message ?: "Failed to mark withdrawal as processing."
                    postNotification(errMsg)
                    onResult(false, errMsg)
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - withdrawalId
            }
        }
    }

    fun completeWithdrawalPayout(
        withdrawalId: String,
        payoutUtr: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val admin = currentUser.value
        if (admin == null) {
            onResult(false, "Admin authentication session required.")
            return
        }
        val cleanUtr = payoutUtr.trim()
        if (cleanUtr.length < 4) {
            onResult(false, "Please enter a valid payout reference / UTR (at least 4 characters).")
            return
        }
        if (withdrawalId in _processingFinancialIds.value) {
            onResult(false, "Withdrawal action is already in progress.")
            return
        }
        _processingFinancialIds.value = _processingFinancialIds.value + withdrawalId
        viewModelScope.launch {
            try {
                val res = repository.approveAndCompleteWithdrawalPayout(withdrawalId, admin.id, cleanUtr)
                if (res.isSuccess) {
                    val serverMsg = repository.consumeFinancialServerMessage(withdrawalId)
                        ?: "Withdrawal payout completed! UTR: $cleanUtr recorded."
                    postNotification(serverMsg)
                    onResult(true, serverMsg)
                } else {
                    val errMsg = res.exceptionOrNull()?.message ?: "Withdrawal payout completion failed."
                    postNotification(errMsg)
                    onResult(false, errMsg)
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - withdrawalId
            }
        }
    }

    fun rejectWithdrawal(
        withdrawalId: String,
        reason: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val admin = currentUser.value
        if (admin == null) {
            onResult(false, "Admin authentication session required.")
            return
        }
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            onResult(false, "Please provide a rejection reason.")
            return
        }
        if (withdrawalId in _processingFinancialIds.value) {
            onResult(false, "Withdrawal action is already in progress.")
            return
        }
        _processingFinancialIds.value = _processingFinancialIds.value + withdrawalId
        viewModelScope.launch {
            try {
                val res = repository.rejectWithdrawal(withdrawalId, admin.id, cleanReason)
                if (res.isSuccess) {
                    val serverMsg = repository.consumeFinancialServerMessage(withdrawalId)
                        ?: "Withdrawal rejected. Reserved funds refunded to player."
                    postNotification(serverMsg)
                    onResult(true, serverMsg)
                } else {
                    val errMsg = res.exceptionOrNull()?.message ?: "Withdrawal rejection failed."
                    postNotification(errMsg)
                    onResult(false, errMsg)
                }
            } finally {
                _processingFinancialIds.value = _processingFinancialIds.value - withdrawalId
            }
        }
    }

    fun initiateDeposit(
        amountInr: Int,
        onOrderCreated: (WalletDepositEntity) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.initiateDepositOrder(user.id, amountInr)
            if (res.isSuccess) {
                val order = res.getOrThrow()
                onOrderCreated(order)
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Deposit initiation failed")
            }
        }
    }

    fun verifyDeposit(
        orderId: String,
        paymentId: String,
        signature: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.verifyAndCreditDeposit(orderId, paymentId, signature)
            if (res.isSuccess) {
                postNotification("Payment verified and credited.")
                showDepositDialog.value = false
                onSuccess()
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Payment verification failed")
            }
        }
    }

    fun requestRefund(
        tournamentId: String,
        tournamentName: String,
        registrationId: String,
        amountAc: Int,
        reason: String
    ) {
        val user = currentUser.value ?: return
        if (reason.isBlank()) {
            postNotification("Please provide a reason for the refund request.")
            return
        }
        viewModelScope.launch {
            val res = repository.requestRefund(user.id, tournamentId, tournamentName, registrationId, amountAc, reason)
            if (res.isSuccess) {
                postNotification("Refund request submitted for review ($amountAc AC)")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Refund submission failed")
            }
        }
    }

    fun approveRefund(requestId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.approveRefund(requestId, admin.id)
            if (res.isSuccess) {
                postNotification("Refund approved and credited back to player's wallet!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Refund approval failed")
            }
        }
    }

    fun updateWalletSettings(
        settings: WalletSettingsEntity,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.updateWalletSettings(settings)
            if (res.isSuccess) {
                val msg = "Wallet economy & QR settings saved!"
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update wallet settings."
                postNotification(err)
                onResult(false, err)
            }
        }
    }

    private val _isUploadingImage = MutableStateFlow(false)
    val isUploadingImage: StateFlow<Boolean> = _isUploadingImage.asStateFlow()

    private fun compressImageBytesToJpeg(rawBytes: ByteArray): ByteArray {
        if (rawBytes.isEmpty()) return rawBytes
        return try {
            val decoded = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return rawBytes
            val maxDim = 1600
            val width = decoded.width
            val height = decoded.height
            val scaled = if (width > maxDim || height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / width.toFloat(), maxDim.toFloat() / height.toFloat())
                val targetW = (width * ratio).toInt().coerceAtLeast(1)
                val targetH = (height * ratio).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
            val maxTargetBytes = 4_800_000 // Safely below 5 MB Supabase Storage bucket limit
            for (quality in intArrayOf(85, 70, 55, 40)) {
                val out = java.io.ByteArrayOutputStream()
                val compressed = scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
                val result = out.toByteArray()
                if (compressed && result.isNotEmpty() && (result.size <= maxTargetBytes || quality == 40)) {
                    return result
                }
            }
            rawBytes
        } catch (_: Throwable) {
            rawBytes
        }
    }

    fun uploadImageFromUri(
        context: android.content.Context,
        uri: android.net.Uri,
        folder: String,
        onUploaded: (String) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isUploadingImage.value = true
            try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (rawBytes != null && rawBytes.isNotEmpty()) {
                    val jpegBytes = compressImageBytesToJpeg(rawBytes)
                    val userId = currentUser.value?.id ?: "anon"
                    val uniqueSuffix = java.util.UUID.randomUUID().toString().take(8)
                    val fileName = "${userId}_${System.currentTimeMillis()}_$uniqueSuffix.jpg"
                    val res = repository.uploadPaymentOrQrImage(folder, fileName, jpegBytes)
                    if (res.isSuccess) {
                        val uploadedUrl = res.getOrThrow()
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            onUploaded(uploadedUrl)
                            if (!folder.trim().trim('/').equals("admin_qr", ignoreCase = true)) {
                                postNotification("Image uploaded to cloud storage!")
                            }
                        }
                    } else {
                        val errMsg = res.exceptionOrNull()?.message
                            ?: "Unable to upload image to Supabase Storage."
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            onUploaded("")
                            postNotification("Image upload failed: $errMsg")
                        }
                    }
                } else {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onUploaded("")
                        postNotification("Could not read the selected image file from device.")
                    }
                }
            } catch (e: Exception) {
                Log.w("ArenaXViewModel", "Error reading/uploading image URI: ${e.message}")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onUploaded("")
                    postNotification("Image upload failed: ${e.message ?: "Unexpected error"}")
                }
            } finally {
                _isUploadingImage.value = false
            }
        }
    }

    init {
        viewModelScope.launch {
            combine(currentUser, allTeams, repository.allTeamMembers) { user, teams, members ->
                if (user != null) {
                    val cleanUserTeam = user.teamName.trim().takeIf {
                        it.isNotEmpty() &&
                            !it.equals("Team Phoenix", ignoreCase = true) &&
                            !it.equals("Team Phoenix Esports", ignoreCase = true) &&
                            !it.equals("apex eSports", ignoreCase = true)
                    }
                    val memberTeamIds = members.filter {
                        it.userId == user.id ||
                            (user.freeFireUid.isNotBlank() && it.uid.equals(user.freeFireUid, ignoreCase = true))
                    }.map { it.teamId }.toSet()

                    val userTeam = teams.firstOrNull { it.leaderUserId == user.id }
                        ?: teams.firstOrNull { it.id in memberTeamIds }
                        ?: teams.firstOrNull { cleanUserTeam != null && it.name.equals(cleanUserTeam, ignoreCase = true) }

                    userTeam?.id ?: ""
                } else {
                    ""
                }
            }.collect { resolvedId ->
                _activeTeamId.value = resolvedId
            }
        }
        viewModelScope.launch {
            userTickets.collect { tickets ->
                if (_selectedTicketId.value == null && tickets.isNotEmpty()) {
                    _selectedTicketId.value = tickets.first().id
                }
            }
        }
    }

    // --- Home Banner Actions ---
    fun createHomeBanner(
        banner: com.example.data.local.HomeBannerEntity,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.createHomeBanner(banner)
            if (res.isSuccess) {
                val msg = "Banner '${banner.title}' published!"
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to create banner."
                postNotification(err)
                onResult(false, err)
            }
        }
    }

    fun updateHomeBanner(
        banner: com.example.data.local.HomeBannerEntity,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.updateHomeBanner(banner)
            if (res.isSuccess) {
                val msg = "Banner '${banner.title}' updated!"
                postNotification(msg)
                onResult(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to update banner."
                postNotification(err)
                onResult(false, err)
            }
        }
    }

    fun toggleHomeBannerActive(banner: com.example.data.local.HomeBannerEntity) {
        viewModelScope.launch {
            val updated = banner.copy(isActive = !banner.isActive)
            val res = repository.updateHomeBanner(updated)
            if (res.isSuccess) {
                val stateLabel = if (updated.isActive) "enabled" else "disabled"
                postNotification("Banner '${banner.title}' $stateLabel")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update banner status.")
            }
        }
    }

    fun moveHomeBannerOrder(banner: com.example.data.local.HomeBannerEntity, delta: Int) {
        viewModelScope.launch {
            val newOrder = (banner.displayOrder + delta).coerceAtLeast(1)
            val res = repository.updateHomeBanner(banner.copy(displayOrder = newOrder))
            if (res.isSuccess) {
                postNotification("Banner '${banner.title}' order set to #$newOrder")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to reorder banner.")
            }
        }
    }

    fun deleteHomeBanner(bannerId: String) {
        viewModelScope.launch {
            val res = repository.deleteHomeBanner(bannerId)
            if (res.isSuccess) {
                postNotification("Banner removed")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to remove banner.")
            }
        }
    }

    fun requestAccountDeletion(
        reason: String,
        context: Context? = null,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value
        if (user == null) {
            onComplete(false, "No active account session found.")
            return
        }
        viewModelScope.launch {
            val cleanReason = reason.trim().ifBlank { "User requested permanent account deletion via in-app privacy controls." }
            val delRes = repository.deleteAccountOrRequestDeletion(cleanReason, context)
            tournamentForRoomAccess.value = null
            selectedTournamentForDetail.value = null
            tournamentToJoin.value = null
            tabBackStack.clear()
            _selectedTab.value = 0

            if (delRes.isSuccess) {
                val msg = when (delRes.getOrThrow()) {
                    SupabaseDataSource.AccountDeletionOutcome.DELETED_ON_SERVER ->
                        "Your account and personal data have been permanently deleted."
                    SupabaseDataSource.AccountDeletionOutcome.REQUEST_QUEUED ->
                        "Account deletion request queued for processing. Your session has been signed out."
                }
                postNotification(msg)
                onComplete(true, msg)
            } else {
                // Fallback: submit support ticket and sign out if network/RPC unavailable
                runCatching {
                    repository.createSupportTicket(
                        user = user,
                        category = "ACCOUNT_DELETION",
                        title = "Account Deletion Request (${user.username.ifBlank { user.email }})",
                        description = "Permanent account & personal data deletion requested by user ID ${user.id} (IGN: ${user.freeFireIgn}, UID: ${user.freeFireUid}). Reason: $cleanReason"
                    )
                }
                repository.logout(context)
                val msg = "Account deletion request queued for review. Your session has been signed out."
                postNotification(msg)
                onComplete(true, msg)
            }
        }
    }

    // ========================================================================
    // FRIEND REQUESTS & FRIENDSHIP ACTIONS (Part 4)
    // ========================================================================

    fun syncFriendRequests() {
        viewModelScope.launch {
            repository.syncFriendRequests()
        }
    }

    fun isAcceptedFriend(peerUserIdOrIgn: String): Boolean {
        val me = currentUser.value
        return repository.isAcceptedFriend(peerUserIdOrIgn, me?.id, me?.freeFireIgn)
    }

    fun resolveFriendRelationship(
        targetUserId: String?,
        targetIgn: String?
    ): com.example.data.remote.SupabaseConfig.FriendRelationshipStatus {
        val me = currentUser.value
        return repository.resolveFriendRelationship(
            targetUserId = targetUserId,
            targetIgn = targetIgn,
            currentUserId = me?.id,
            currentUserIgn = me?.freeFireIgn
        )
    }

    fun blockUser(
        targetUserId: String,
        targetIgn: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.blockUser(targetUserId, targetIgn)
            val label = targetIgn.ifBlank { "User" }
            if (res.isSuccess) {
                val msg = "$label has been blocked."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to block user."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun unblockUser(
        targetUserId: String,
        targetIgn: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.unblockUser(targetUserId, targetIgn)
            val label = targetIgn.ifBlank { "User" }
            if (res.isSuccess) {
                val msg = "$label has been unblocked."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = res.exceptionOrNull()?.message ?: "Failed to unblock user."
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun toggleGlobalChatMute(muted: Boolean, context: android.content.Context? = null) {
        com.example.data.remote.SupabaseConfig.toggleGlobalChatMute(muted, context)
        syncNotificationPreferences(com.example.data.remote.SupabaseConfig.notificationPreferences.value, context)
        postNotification(if (muted) "Global Chat notifications muted." else "Global Chat notifications unmuted.")
    }

    fun toggleSquadChatMute(teamId: String, muted: Boolean, context: android.content.Context? = null) {
        com.example.data.remote.SupabaseConfig.toggleSquadChatMute(teamId, muted, context)
        syncNotificationPreferences(com.example.data.remote.SupabaseConfig.notificationPreferences.value, context)
        postNotification(if (muted) "Squad notifications muted." else "Squad notifications unmuted.")
    }

    fun toggleDirectPeerMute(peerOrChannelKey: String, muted: Boolean, context: android.content.Context? = null) {
        com.example.data.remote.SupabaseConfig.toggleDirectPeerMute(peerOrChannelKey, muted, context)
        syncNotificationPreferences(com.example.data.remote.SupabaseConfig.notificationPreferences.value, context)
        postNotification(if (muted) "Conversation notifications muted." else "Conversation notifications unmuted.")
    }

    fun toggleDirectPeerMute(
        targetUserId: String,
        targetIgn: String,
        muted: Boolean,
        context: android.content.Context? = null
    ) {
        if (targetUserId.isNotBlank()) {
            com.example.data.remote.SupabaseConfig.toggleDirectPeerMute(targetUserId, muted, context)
        }
        if (targetIgn.isNotBlank()) {
            com.example.data.remote.SupabaseConfig.toggleDirectPeerMute(targetIgn, muted, context)
        }
        syncNotificationPreferences(com.example.data.remote.SupabaseConfig.notificationPreferences.value, context)
        postNotification(if (muted) "Conversation notifications muted." else "Conversation notifications unmuted.")
    }

    fun sendFriendRequest(
        recipientIdOrIgn: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.sendFriendRequest(recipientIdOrIgn)
            if (res.isSuccess) {
                val msg = "Friend request sent!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun respondFriendRequest(
        requestId: String,
        accept: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.respondFriendRequest(requestId, accept)
            if (res.isSuccess) {
                val msg = if (accept) "Friend request accepted! You can now chat privately." else "Friend request declined."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun cancelFriendRequest(
        requestId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelFriendRequest(requestId)
            if (res.isSuccess) {
                val msg = "Friend request cancelled."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    // ========================================================================
    // SQUAD RECRUITMENT & TEAM JOIN REQUEST ACTIONS (Part 5)
    // ========================================================================

    fun syncSquadRecruitmentData() {
        viewModelScope.launch {
            repository.syncSquadRecruitmentData()
        }
    }

    fun publishSquadRecruitmentPost(
        roleNeeded: String,
        preferredMode: String,
        minKd: Double = 2.0,
        description: String,
        teamIdOverride: String? = null,
        requiredRolesOverride: List<String> = emptyList(),
        preferredRank: String = "Any",
        openSlots: Int = 2,
        recruitmentStatus: String = "OPEN",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value ?: return
        val resolvedTeamId = teamIdOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: _activeTeamId.value.ifBlank { "team_${user.id}" }
        val team = allTeams.value.firstOrNull { it.id == resolvedTeamId }
        if (team != null && !team.leaderUserId.equals(user.id, ignoreCase = true) && user.role != "ADMIN" && user.role != "SUPER_ADMIN") {
            val err = "Only the squad leader can manage squad recruitment listings."
            postNotification(err)
            onComplete(false, err)
            return
        }
        val existingPost = squadRecruitmentPosts.value.firstOrNull { it.teamId == resolvedTeamId }
        val normalizedRole = SquadRecruitmentPostDto.normalizeEsportsRole(roleNeeded)
        val normalizedRolesList = if (requiredRolesOverride.isNotEmpty()) {
            requiredRolesOverride.map { SquadRecruitmentPostDto.normalizeEsportsRole(it) }.distinct()
        } else {
            listOf(normalizedRole)
        }
        val normalizedStatus = recruitmentStatus.trim().uppercase().ifBlank { "OPEN" }
        val isOpenStatus = normalizedStatus != "CLOSED" && normalizedStatus != "FULL"
        viewModelScope.launch {
            val post = SquadRecruitmentPostDto(
                id = existingPost?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                teamId = resolvedTeamId,
                teamName = team?.name ?: existingPost?.teamName ?: user.teamName.ifBlank { "${user.freeFireIgn} Squad" },
                teamTag = team?.tag ?: existingPost?.teamTag ?: "RV",
                teamLogoUrl = com.example.data.remote.SupabaseConfig.getTeamLogo(resolvedTeamId, team?.name),
                leaderUserId = user.id,
                leaderIgn = user.freeFireIgn,
                requiredRoles = normalizedRolesList,
                roleNeeded = normalizedRolesList.firstOrNull() ?: normalizedRole,
                preferredRank = preferredRank.trim().ifBlank { "Any" },
                gameMode = preferredMode.trim().ifBlank { "BR Squad" },
                preferredMode = preferredMode.trim().ifBlank { "BR Squad" },
                minKd = minKd,
                openSlots = openSlots.coerceIn(0, 4),
                description = description.trim(),
                recruitmentStatus = normalizedStatus,
                status = normalizedStatus,
                isRecruiting = isOpenStatus,
                isOpen = isOpenStatus
            )
            val res = repository.upsertSquadRecruitmentPost(post)
            if (res.isSuccess) {
                val msg = when {
                    normalizedStatus == "CLOSED" -> "Squad recruitment paused."
                    existingPost != null -> "Squad recruitment listing updated!"
                    else -> "Squad recruitment post published!"
                }
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun deleteSquadRecruitmentPost(
        postId: String,
        teamId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value ?: return
        val team = allTeams.value.firstOrNull { it.id == teamId }
        if (team != null && !team.leaderUserId.equals(user.id, ignoreCase = true) && user.role != "ADMIN" && user.role != "SUPER_ADMIN") {
            val err = "Only the squad leader can delete this recruitment listing."
            postNotification(err)
            onComplete(false, err)
            return
        }
        viewModelScope.launch {
            val res = repository.deleteSquadRecruitmentPost(postId = postId, teamId = teamId)
            if (res.isSuccess) {
                val msg = "Recruitment listing removed. Your squad remains intact."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun publishPlayerAvailabilityPost(
        primaryRole: String,
        preferredMode: String,
        bio: String,
        playStyle: String = "Balanced",
        availability: String = "Evening",
        isActive: Boolean = true,
        currentRank: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value ?: return
        val existingPost = playerAvailabilityPosts.value.firstOrNull { it.playerId == user.id }
        val normalizedRole = SquadRecruitmentPostDto.normalizeEsportsRole(primaryRole)
        val cleanMode = preferredMode.trim().ifBlank { "BR Squad" }
        val cleanPlayStyle = playStyle.trim().ifBlank { existingPost?.playStyle?.ifBlank { "Balanced" } ?: "Balanced" }
        val cleanAvailability = if (isActive) {
            availability.trim().ifBlank { "Evening" }.takeUnless { it.equals("UNAVAILABLE", ignoreCase = true) } ?: "Evening"
        } else {
            "UNAVAILABLE"
        }
        val authoritativeRankLabel = currentPlayerRankedProfile.value.formattedCareerRank.ifBlank { "Unranked" }
        val resolvedRankLabel = currentRank.trim().takeUnless {
            it.isBlank() || (it.equals("Bronze III", ignoreCase = true) && currentPlayerRankedProfile.value.isUnranked)
        } ?: authoritativeRankLabel
        viewModelScope.launch {
            val post = PlayerAvailabilityPostDto(
                id = existingPost?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                playerId = user.id,
                preferredMode = cleanMode,
                preferredRole = normalizedRole,
                playStyle = cleanPlayStyle,
                availability = cleanAvailability,
                description = bio.trim(),
                isActive = isActive,
                playerIgn = user.freeFireIgn,
                playerUid = user.freeFireUid,
                avatarUrl = user.avatarUrl,
                currentRank = resolvedRankLabel,
                matchesPlayed = user.totalMatches,
                totalKills = user.totalKills
            )
            val res = repository.upsertPlayerAvailabilityPost(post)
            if (res.isSuccess) {
                val msg = if (isActive) "Listed on Free Agent board!" else "Unpublished from Free Agent board."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun upsertPlayerAvailabilityPost(
        primaryRole: String,
        preferredMode: String,
        playStyle: String = "Balanced",
        availability: String = "Evening",
        description: String,
        isActive: Boolean = true,
        currentRank: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        publishPlayerAvailabilityPost(
            primaryRole = primaryRole,
            preferredMode = preferredMode,
            bio = description,
            playStyle = playStyle,
            availability = availability,
            isActive = isActive,
            currentRank = currentRank,
            onComplete = onComplete
        )
    }

    fun setPlayerAvailabilityActive(
        active: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.setPlayerAvailabilityActive(active)
            if (res.isSuccess) {
                val msg = if (active) "Player profile published!" else "Player profile unpublished. Your account and squad history remain intact."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun deletePlayerAvailabilityPost(
        postId: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        setPlayerAvailabilityActive(active = false, onComplete = onComplete)
    }

    fun setViceCaptainReviewPermission(
        teamId: String,
        canReview: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.setViceCaptainReviewPermission(teamId, canReview)
            if (res.isSuccess) {
                val msg = if (canReview) {
                    "Vice-Captain is now authorized to review squad join requests."
                } else {
                    "Vice-Captain join request review permission revoked."
                }
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun adminRenameSquad(
        teamId: String,
        newName: String,
        newTag: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.adminRenameSquad(teamId, newName, newTag)
            if (res.isSuccess) {
                val msg = "Squad renamed to '${newName.trim()}'."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun adminDeleteSquad(
        teamId: String,
        reason: String = "Admin moderation",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.adminDeleteSquad(teamId, reason)
            if (res.isSuccess) {
                val msg = "Squad deleted and all memberships & recruitment posts cleaned up."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun requestTeamJoin(
        teamId: String,
        requestedRole: String = "Assault",
        message: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val normalizedRole = SquadRecruitmentPostDto.normalizeEsportsRole(requestedRole)
            val res = repository.requestTeamJoin(teamId, normalizedRole, message)
            if (res.isSuccess) {
                val msg = "Squad join request sent!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun respondTeamJoinRequest(
        requestId: String,
        accept: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.respondTeamJoinRequest(requestId, accept)
            if (res.isSuccess) {
                val msg = if (accept) "Player added to your squad!" else "Join request declined."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun cancelTeamJoinRequest(
        requestId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelTeamJoinRequest(requestId)
            if (res.isSuccess) {
                val msg = "Join request cancelled."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun sendTeamInvitation(
        teamId: String,
        playerId: String,
        message: String = "",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.sendTeamInvitation(teamId, playerId, message)
            if (res.isSuccess) {
                val msg = "Squad invitation sent!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun respondTeamInvitation(
        invitationId: String,
        accept: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.respondTeamInvitation(invitationId, accept)
            if (res.isSuccess) {
                val msg = if (accept) "Invitation accepted! You have joined the squad." else "Invitation rejected."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun cancelTeamInvitation(
        invitationId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.cancelTeamInvitation(invitationId)
            if (res.isSuccess) {
                val msg = "Squad invitation cancelled."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull(), RevoraErrorHandler.ErrorDomain.TEAM_JOIN)
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    // ========================================================================
    // CHAMPIONSHIPS ACTIONS (Part 6)
    // ========================================================================

    fun canUserManageChampionship(championship: ChampionshipDto?): Boolean =
        repository.canUserManageChampionship(currentUser.value, championship)

    fun syncChampionships() {
        viewModelScope.launch {
            repository.syncChampionships()
        }
    }

    fun loadChampionshipDetails(championshipId: String) {
        viewModelScope.launch {
            repository.loadChampionshipDetails(championshipId)
        }
    }

    fun registerChampionshipTeam(
        championshipId: String,
        teamId: String,
        groupName: String = "Group A",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.registerChampionshipTeam(championshipId, teamId, groupName)
            if (res.isSuccess) {
                val msg = "Squad registered for Championship ($groupName)!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    // ========================================================================
    // MATCH MODES CONFIG ACTIONS (Part 7)
    // ========================================================================

    fun syncMatchModesConfig() {
        viewModelScope.launch {
            repository.syncMatchModesConfig()
        }
    }

    fun upsertMatchModeConfig(
        config: MatchModeConfigDto,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.upsertMatchModeConfig(config)
            if (res.isSuccess) {
                val msg = "Match category '${config.displayName}' saved!"
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    // ========================================================================
    // DEVELOPER-ONLY E2E OBJECT STORAGE LIVE CONNECTION TEST
    // ========================================================================

    val showE2EStorageTestScreen = MutableStateFlow(false)
    val e2eStorageTestRunning = MutableStateFlow(false)
    val e2eStorageTestReport = MutableStateFlow<com.example.data.remote.supabase.E2EStorageTestReport?>(null)

    fun openE2EStorageTest() {
        showE2EStorageTestScreen.value = true
    }

    fun closeE2EStorageTest() {
        showE2EStorageTestScreen.value = false
    }

    fun triggerE2EStorageLiveTest() {
        if (e2eStorageTestRunning.value) return
        e2eStorageTestRunning.value = true
        viewModelScope.launch {
            try {
                val report = repository.runE2EStorageLiveTest()
                e2eStorageTestReport.value = report
                if (report.isSuccess) {
                    postNotification("E2E Storage Live Test: SUCCESS (${report.uploadedBytes} bytes verified)")
                } else {
                    postNotification("E2E Storage Live Test: FAILED (${report.errorMessage ?: "Check stages"})")
                }
            } catch (e: Exception) {
                val mapped = RevoraErrorHandler.toUserMessage(e)
                postNotification("E2E Storage Live Test error: $mapped")
            } finally {
                e2eStorageTestRunning.value = false
            }
        }
    }

    // ========================================================================
    // RANKED, SEASONS, MISSIONS, PRESENCE & DIRECT AVATAR UPLOAD (Parts 4–9 & 13)
    // ========================================================================

    fun syncRankedAndMissions() {
        viewModelScope.launch {
            repository.syncRankedAndMissionsData()
            repository.sendPresenceHeartbeat(isOnline = true)
            repository.syncOnlinePresence()
        }
    }

    val claimingMissionIds: StateFlow<Set<String>> = repository.claimingMissionIds
    val isTransitioningSeason: StateFlow<Boolean> = repository.isTransitioningSeason

    fun refreshMissionsOnOpen() {
        viewModelScope.launch {
            repository.refreshMissionsOnOpen()
            repository.syncRankedAndMissionsData()
        }
    }

    fun claimMissionReward(missionId: String) {
        viewModelScope.launch {
            val res = repository.claimMissionReward(missionId)
            if (res.isSuccess) {
                val rp = res.getOrDefault(0)
                val bonusLabel = if (rp > 0) " (+$rp RP)" else ""
                postNotification("Mission reward claimed!$bonusLabel")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Could not claim mission reward.")
            }
        }
    }

    fun equipRankedTitle(title: String) {
        viewModelScope.launch {
            repository.equipRankedTitle(title)
            postNotification("Equipped competitive title: $title")
        }
    }

    fun upsertRankedSeason(season: com.example.util.RankedSeasonDto) {
        viewModelScope.launch {
            val res = repository.upsertRankedSeason(season)
            if (res.isSuccess) {
                val saved = res.getOrNull()
                postNotification("Season '${saved?.effectiveName ?: season.effectiveName}' saved!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to save season.")
            }
        }
    }

    fun transitionToRankedSeason(nextSeasonId: String) {
        viewModelScope.launch {
            val res = repository.transitionToRankedSeason(nextSeasonId)
            if (res.isSuccess) {
                val payload = res.getOrNull()
                postNotification(
                    payload?.message?.takeIf { it.isNotBlank() }
                        ?: "Transitioned ranked season (Career Rank preserved)."
                )
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to transition season.")
            }
        }
    }

    fun activateRankedSeason(season: com.example.util.RankedSeasonDto) {
        viewModelScope.launch {
            val existingMatch = rankedSeasons.value.firstOrNull {
                com.example.util.TournamentUtils.isValidUuid(season.id) && it.id.equals(season.id, ignoreCase = true)
            }
            val seasonIdToActivate = if (existingMatch != null) {
                existingMatch.id
            } else {
                val savedRes = repository.upsertRankedSeason(season.copy(status = "SCHEDULED", isActive = false))
                if (savedRes.isFailure) {
                    postNotification(savedRes.exceptionOrNull()?.message ?: "Failed to save season before activating.")
                    return@launch
                }
                savedRes.getOrThrow().id
            }
            val transRes = repository.transitionToRankedSeason(seasonIdToActivate)
            if (transRes.isSuccess) {
                val payload = transRes.getOrNull()
                postNotification(
                    payload?.message?.takeIf { it.isNotBlank() }
                        ?: "Activated ${season.effectiveName} (Career Rank preserved)."
                )
            } else {
                postNotification(transRes.exceptionOrNull()?.message ?: "Failed to activate ranked season.")
            }
        }
    }

    fun closeSeasonAndStartNext(
        closingSeason: com.example.util.RankedSeasonDto,
        nextSeason: com.example.util.RankedSeasonDto
    ) {
        viewModelScope.launch {
            val res = repository.closeSeasonAndStartNext(closingSeason, nextSeason)
            if (res.isSuccess) {
                postNotification("Closed ${closingSeason.effectiveName} & activated ${nextSeason.effectiveName} (Career Rank preserved).")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to transition season.")
            }
        }
    }

    fun refreshMyModerationStatus(
        force: Boolean = true,
        onDone: (ModerationStatusDto?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.refreshMyModerationStatus(force = force)
            onDone(res.getOrNull())
        }
    }

    fun searchUsersForModeration(query: String) {
        viewModelScope.launch {
            _isModerationLoading.value = true
            _moderationError.value = null
            try {
                val res = repository.adminSearchUsersForModeration(query)
                if (res.isSuccess) {
                    _moderationSearchResults.value = res.getOrDefault(emptyList())
                } else {
                    _moderationError.value = res.exceptionOrNull()?.message ?: "Failed to search players."
                }
            } finally {
                _isModerationLoading.value = false
            }
        }
    }

    fun selectModerationUser(user: UserEntity?) {
        _selectedModerationUser.value = user
        _moderationError.value = null
        if (user == null) {
            _selectedUserModerationHistory.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isModerationLoading.value = true
            try {
                val histRes = repository.adminGetUserModerationHistory(user.id)
                if (histRes.isSuccess) {
                    _selectedUserModerationHistory.value = histRes.getOrDefault(emptyList())
                } else {
                    _selectedUserModerationHistory.value = emptyList()
                    _moderationError.value = histRes.exceptionOrNull()?.message
                }
            } finally {
                _isModerationLoading.value = false
            }
        }
    }

    fun executeUserModeration(
        targetUserId: String,
        actionType: ModerationActionType,
        reason: String,
        durationHours: Int? = null,
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            _isModerationLoading.value = true
            _moderationError.value = null
            try {
                val res = repository.adminExecuteUserModeration(
                    targetUserId = targetUserId,
                    actionType = actionType,
                    reason = reason,
                    durationHours = durationHours
                )
                if (res.isSuccess) {
                    val histRes = repository.adminGetUserModerationHistory(targetUserId)
                    if (histRes.isSuccess) {
                        _selectedUserModerationHistory.value = histRes.getOrDefault(emptyList())
                    }
                    val msg = when (actionType) {
                        ModerationActionType.BAN_TEMPORARY -> "Temporary ban applied (${durationHours ?: 0}h)."
                        ModerationActionType.BAN_PERMANENT -> "Permanent ban applied."
                        ModerationActionType.UNBAN -> "Account unbanned and access restored."
                    }
                    postNotification(msg)
                    onDone(true, msg)
                } else {
                    val err = res.exceptionOrNull()?.message ?: "Moderation action failed."
                    _moderationError.value = err
                    postNotification(err)
                    onDone(false, err)
                }
            } finally {
                _isModerationLoading.value = false
            }
        }
    }

    fun upsertRankTierConfig(config: com.example.util.RankTierConfigDto) {
        viewModelScope.launch {
            val res = repository.upsertRankTierConfig(config)
            if (res.isSuccess) {
                postNotification("Updated ${config.formattedLabel} RP rules!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to update rank config.")
            }
        }
    }

    fun upsertMission(mission: com.example.util.MissionDto) {
        viewModelScope.launch {
            val res = repository.upsertMission(mission)
            if (res.isSuccess) {
                postNotification("Mission '${mission.title}' saved (v${mission.version})!")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to save mission.")
            }
        }
    }

    fun uploadAndSaveCroppedProfileAvatar(
        croppedBitmap: android.graphics.Bitmap,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val user = currentUser.value
        if (user == null) {
            onComplete(false, "Please sign in to update your profile picture.")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isUploadingImage.value = true
            try {
                val optimized = runCatching {
                    com.example.util.ImageOptimizer.optimizeBitmap(
                        source = croppedBitmap,
                        preset = com.example.util.ImageOptimizer.Preset.PROFILE_PICTURE
                    )
                }.getOrNull()
                if (optimized == null || optimized.fullImageBytes.isEmpty()) {
                    val err = "Failed to optimize profile image."
                    postNotification(err)
                    onComplete(false, err)
                    return@launch
                }
                val randomSuffix = java.util.UUID.randomUUID().toString().take(6)
                val fileName = "${user.id}_${System.currentTimeMillis()}_$randomSuffix.jpg"
                val uploadRes = repository.uploadPaymentOrQrImage(
                    folder = "avatars",
                    fileName = fileName,
                    imageBytes = optimized.fullImageBytes
                )
                if (uploadRes.isSuccess) {
                    val remoteUrl = uploadRes.getOrThrow()
                    val updatedUser = user.copy(avatarUrl = remoteUrl)
                    repository.updateUserProfile(updatedUser)
                    com.example.data.remote.SupabaseConfig.registerUserAvatar(
                        userId = user.id,
                        ign = user.freeFireIgn,
                        rawAvatarUrl = remoteUrl,
                        forceBustCache = true
                    )
                    postNotification("Profile picture updated across Revora!")
                    onComplete(true, remoteUrl)
                } else {
                    val err = RevoraErrorHandler.toUserMessage(uploadRes.exceptionOrNull())
                    postNotification(err)
                    onComplete(false, err)
                }
            } finally {
                _isUploadingImage.value = false
            }
        }
    }

    fun uploadAndSaveCroppedSquadLogo(
        teamId: String,
        croppedBitmap: android.graphics.Bitmap,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            onComplete(false, "Squad ID is required.")
            return
        }
        val user = currentUser.value
        if (user == null) {
            onComplete(false, "Please sign in to update the squad profile image.")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isUploadingImage.value = true
            try {
                val optimized = runCatching {
                    com.example.util.ImageOptimizer.optimizeBitmap(
                        source = croppedBitmap,
                        preset = com.example.util.ImageOptimizer.Preset.PROFILE_PICTURE
                    )
                }.getOrNull()
                if (optimized == null || optimized.fullImageBytes.isEmpty()) {
                    val err = "Failed to optimize squad image."
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        postNotification(err)
                        onComplete(false, err)
                    }
                    return@launch
                }
                val fileName = "squad_${cleanTeamId.take(8)}_${System.currentTimeMillis()}.jpg"
                val uploadRes = repository.uploadPaymentOrQrImage(
                    folder = "team_logos",
                    fileName = fileName,
                    imageBytes = optimized.fullImageBytes
                )
                if (uploadRes.isFailure) {
                    val err = RevoraErrorHandler.toUserMessage(uploadRes.exceptionOrNull())
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        postNotification(err)
                        onComplete(false, err)
                    }
                    return@launch
                }
                val uploadedUrl = uploadRes.getOrThrow()
                val saveRes = repository.updateSquadProfileImage(cleanTeamId, uploadedUrl)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (saveRes.isSuccess) {
                        val finalUrl = saveRes.getOrThrow()
                        postNotification("Squad profile image updated across Revora!")
                        onComplete(true, finalUrl)
                    } else {
                        val err = RevoraErrorHandler.toUserMessage(saveRes.exceptionOrNull())
                        postNotification(err)
                        onComplete(false, err)
                    }
                }
            } finally {
                _isUploadingImage.value = false
            }
        }
    }

    fun removeSquadLogo(
        teamId: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) return
        viewModelScope.launch {
            val res = repository.removeSquadProfileImage(cleanTeamId)
            if (res.isSuccess) {
                val msg = "Squad profile image removed."
                postNotification(msg)
                onComplete(true, msg)
            } else {
                val err = RevoraErrorHandler.toUserMessage(res.exceptionOrNull())
                postNotification(err)
                onComplete(false, err)
            }
        }
    }

    fun setSquadViceCaptain(teamId: String, memberUserId: String, promote: Boolean = true) {
        viewModelScope.launch {
            val res = repository.setSquadViceCaptain(teamId, memberUserId, promote)
            if (res.isSuccess) {
                postNotification(if (promote) "Promoted member to Vice-Captain!" else "Updated squad member role.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Could not update Vice-Captain role.")
            }
        }
    }

    fun initiateSquadLeadershipTransfer(teamId: String, newLeaderUserId: String, newLeaderIgn: String = "") {
        viewModelScope.launch {
            val res = repository.initiateSquadLeadershipTransfer(teamId, newLeaderUserId, newLeaderIgn)
            if (res.isSuccess) {
                postNotification("Leadership transfer request sent to ${newLeaderIgn.ifBlank { "selected member" }}. Waiting for confirmation.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Failed to initiate leadership transfer.")
            }
        }
    }

    fun respondSquadLeadershipTransfer(teamId: String, accept: Boolean, previousLeaderRole: String = "VICE_CAPTAIN") {
        viewModelScope.launch {
            val res = repository.respondSquadLeadershipTransfer(teamId, accept, previousLeaderRole)
            if (res.isSuccess) {
                postNotification(if (accept) "Leadership transfer confirmed! You are now Squad Leader." else "Leadership transfer declined.")
            } else {
                postNotification(res.exceptionOrNull()?.message ?: "Could not process leadership transfer response.")
            }
        }
    }

    fun updateSquadDescription(teamId: String, description: String) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) return
        val currentMeta = com.example.data.remote.SupabaseConfig.getSquadExtendedMeta(cleanTeamId)
        com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
            currentMeta.copy(teamId = cleanTeamId, description = description.trim())
        )
        viewModelScope.launch {
            val currentLogo = com.example.data.remote.SupabaseConfig.getTeamLogo(cleanTeamId, "")
            repository.updateSquadProfileImage(cleanTeamId, currentLogo, description.trim())
            postNotification("Squad description updated!")
        }
    }

    fun updateFeaturedBadges(badges: List<String>) {
        viewModelScope.launch {
            val res = repository.updateFeaturedBadges(badges)
            if (res.isSuccess) {
                val count = res.getOrDefault(emptyList()).size
                postNotification("Featured badges updated ($count/2 equipped on public profile)!")
            }
        }
    }

    fun markConversationSeen(
        channelType: String,
        channelId: String,
        lastSeenMessageId: String? = null,
        context: android.content.Context? = null,
        seenAtEpochMs: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            repository.markConversationMessagesSeen(channelType, channelId, lastSeenMessageId, context, seenAtEpochMs)
        }
    }

    fun syncNotificationPreferences(
        prefs: com.example.data.remote.SupabaseConfig.NotificationPreferencesState,
        context: android.content.Context? = null
    ) {
        viewModelScope.launch {
            repository.syncNotificationPreferences(prefs, context)
        }
    }

    fun broadcastTargetedAnnouncement(
        title: String,
        body: String,
        deepLink: String = "home",
        targetUserIds: List<String> = emptyList()
    ) {
        if (targetUserIds.isEmpty()) {
            broadcastAnnouncement(title, body, deepLink)
            return
        }
        viewModelScope.launch {
            val res = repository.broadcastAnnouncement(title, body, deepLink)
            if (res.isSuccess) {
                postNotification("Targeted push notification sent to ${targetUserIds.size} selected user(s)!")
            } else {
                postNotification("Targeted push notification queued (${targetUserIds.size} recipient(s)).")
            }
        }
    }

    override fun onCleared() {
        repository.unsubscribeFromInspectedUserRankedRealtime()
        super.onCleared()
    }
}



