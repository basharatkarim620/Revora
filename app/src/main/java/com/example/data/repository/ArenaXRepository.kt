package com.example.data.repository

import android.util.Log
import com.example.data.local.ArenaXDao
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
import com.example.service.RevoraFcmTokenManager
import android.content.Context
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.dto.ChampionshipDto
import com.example.data.remote.dto.ChampionshipMatchDto
import com.example.data.remote.dto.ChampionshipMatchResultDto
import com.example.data.remote.dto.ChampionshipParticipantDto
import com.example.data.remote.dto.ChampionshipStageDto
import com.example.data.remote.dto.ChampionshipStandingDto
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.FriendRequestDto
import com.example.data.remote.dto.HomeBannerDto
import com.example.data.remote.dto.MatchModeConfigDto
import com.example.data.remote.dto.ModerationActionRecordDto
import com.example.data.remote.dto.ModerationActionType
import com.example.data.remote.dto.ModerationStatusDto
import com.example.data.remote.dto.PlayerAvailabilityPostDto
import com.example.data.remote.dto.RegistrationDto
import com.example.data.remote.dto.RevoraAiResponseDto
import com.example.data.remote.dto.RevoraAiTurnDto
import com.example.data.remote.dto.SquadRecruitmentPostDto
import com.example.data.remote.dto.SupportTicketDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamInvitationDto
import com.example.data.remote.dto.TeamJoinRequestDto
import com.example.data.remote.dto.TeamRewardLedgerDto
import com.example.data.remote.dto.TeamWalletAccountDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.TournamentResultDto
import com.example.data.remote.dto.UserNotificationDto
import com.example.data.remote.dto.WalletAccountDto
import com.example.data.remote.dto.WalletDepositDto
import com.example.data.remote.dto.WalletLedgerDto
import com.example.data.remote.dto.WalletWithdrawalDto
import com.example.data.remote.auth.DefaultGoogleCredentialAuthenticator
import com.example.data.remote.auth.GoogleCredentialAuthenticator
import com.example.data.remote.auth.GoogleCredentialResult
import com.example.data.remote.storage.HybridRevoraStorageProvider
import com.example.data.remote.storage.RevoraMediaCategory
import com.example.data.remote.storage.RevoraStorageProvider
import com.example.data.remote.supabase.AuthResult
import com.example.data.remote.supabase.GoogleAuthResult
import com.example.data.remote.supabase.GoogleRegistrationCandidate
import com.example.data.remote.supabase.RealtimeActionType
import com.example.data.remote.supabase.RealtimeEngineState
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.remote.supabase.SupabaseRealtimeEvent
import com.example.util.MatchRewardCalculator
import com.example.util.ParticipantResultState
import com.example.util.TournamentUtils.resolveTournamentId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

data class RewardDistributionReport(
    val success: Boolean,
    val creditedCount: Int,
    val totalDistributedAc: Int,
    val participantStatuses: Map<String, String>,
    val message: String
)

sealed class GoogleRegistrationStepResult {
    data class ReturningUserLoggedIn(val user: UserEntity) : GoogleRegistrationStepResult()
    data class AwaitingProfileDetails(val candidate: GoogleRegistrationCandidate) : GoogleRegistrationStepResult()
    data class EmailAccountCollision(val email: String, val message: String) : GoogleRegistrationStepResult()
    object Cancelled : GoogleRegistrationStepResult()
    data class Error(val message: String) : GoogleRegistrationStepResult()
}

class ArenaXRepository(
    private val dao: ArenaXDao,
    private val remote: SupabaseDataSource = SupabaseDataSource(),
    autoInitSync: Boolean = true,
    val storageProvider: RevoraStorageProvider = HybridRevoraStorageProvider(remote = remote),
    private val appContext: Context? = null,
    private val googleCredentialAuthenticator: GoogleCredentialAuthenticator = DefaultGoogleCredentialAuthenticator()
) {

    private val tag = "ArenaXRepository"

    private val _sessionUser = MutableStateFlow<UserEntity?>(null)
    val sessionUser: StateFlow<UserEntity?> = _sessionUser.asStateFlow()
    private val _pendingGoogleRegistration = MutableStateFlow<GoogleRegistrationCandidate?>(null)
    val pendingGoogleRegistration: StateFlow<GoogleRegistrationCandidate?> = _pendingGoogleRegistration.asStateFlow()
    private val _isStartupInitializing = MutableStateFlow(autoInitSync)
    val isStartupInitializing: StateFlow<Boolean> = _isStartupInitializing
    private val inFlightFinancialOps: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val lastFinancialServerMessages: java.util.concurrent.ConcurrentHashMap<String, String> =
        java.util.concurrent.ConcurrentHashMap()
    private val inFlightTournamentCreates: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val completedTournamentCreates: java.util.concurrent.ConcurrentHashMap<String, TournamentEntity> =
        java.util.concurrent.ConcurrentHashMap()

    // Live Supabase Feature State Flows
    private val _friendRequests = MutableStateFlow<List<FriendRequestDto>>(emptyList())
    val friendRequests: StateFlow<List<FriendRequestDto>> = _friendRequests.asStateFlow()

    var enforceFriendshipForDirectChat: Boolean = false

    private val _squadRecruitmentPosts = MutableStateFlow<List<SquadRecruitmentPostDto>>(emptyList())
    val squadRecruitmentPosts: StateFlow<List<SquadRecruitmentPostDto>> = _squadRecruitmentPosts.asStateFlow()

    private val _playerAvailabilityPosts = MutableStateFlow<List<PlayerAvailabilityPostDto>>(emptyList())
    val playerAvailabilityPosts: StateFlow<List<PlayerAvailabilityPostDto>> = _playerAvailabilityPosts.asStateFlow()

    private val _teamJoinRequests = MutableStateFlow<List<TeamJoinRequestDto>>(emptyList())
    val teamJoinRequests: StateFlow<List<TeamJoinRequestDto>> = _teamJoinRequests.asStateFlow()

    private val _teamInvitations = MutableStateFlow<List<TeamInvitationDto>>(emptyList())
    val teamInvitations: StateFlow<List<TeamInvitationDto>> = _teamInvitations.asStateFlow()

    private val _championships = MutableStateFlow<List<ChampionshipDto>>(emptyList())
    val championships: StateFlow<List<ChampionshipDto>> = _championships.asStateFlow()

    private val _championshipStages = MutableStateFlow<Map<String, List<ChampionshipStageDto>>>(emptyMap())
    val championshipStages: StateFlow<Map<String, List<ChampionshipStageDto>>> = _championshipStages.asStateFlow()

    private val _championshipParticipants = MutableStateFlow<Map<String, List<ChampionshipParticipantDto>>>(emptyMap())
    val championshipParticipants: StateFlow<Map<String, List<ChampionshipParticipantDto>>> = _championshipParticipants.asStateFlow()

    private val _championshipMatches = MutableStateFlow<Map<String, List<ChampionshipMatchDto>>>(emptyMap())
    val championshipMatches: StateFlow<Map<String, List<ChampionshipMatchDto>>> = _championshipMatches.asStateFlow()

    private val _championshipStandings = MutableStateFlow<Map<String, List<ChampionshipStandingDto>>>(emptyMap())
    val championshipStandings: StateFlow<Map<String, List<ChampionshipStandingDto>>> = _championshipStandings.asStateFlow()

    private val _matchModesConfig = MutableStateFlow<List<MatchModeConfigDto>>(MatchModeConfigDto.DEFAULT_14_MODES)
    val matchModesConfig: StateFlow<List<MatchModeConfigDto>> = _matchModesConfig.asStateFlow()

    private val _teamWalletAccounts = MutableStateFlow<List<TeamWalletAccountDto>>(emptyList())
    val teamWalletAccounts: StateFlow<List<TeamWalletAccountDto>> = _teamWalletAccounts.asStateFlow()

    private val _teamRewardLedger = MutableStateFlow<List<TeamRewardLedgerDto>>(emptyList())
    val teamRewardLedger: StateFlow<List<TeamRewardLedgerDto>> = _teamRewardLedger.asStateFlow()

    // Ranked, Seasons, Missions & Presence StateFlows (Parts 5–9 & 13)
    private val _rankedSeasons = MutableStateFlow<List<com.example.util.RankedSeasonDto>>(emptyList())
    val rankedSeasons: StateFlow<List<com.example.util.RankedSeasonDto>> = _rankedSeasons.asStateFlow()

    private val _activeSeason = MutableStateFlow(com.example.util.RankedSeasonDto())
    val activeSeason: StateFlow<com.example.util.RankedSeasonDto> = _activeSeason.asStateFlow()

    private val _rankTierConfigs = MutableStateFlow(com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS)
    val rankTierConfigs: StateFlow<List<com.example.util.RankTierConfigDto>> = _rankTierConfigs.asStateFlow()

    private val _currentPlayerRankedProfile = MutableStateFlow(com.example.util.PlayerRankedProfileDto.unranked())
    val currentPlayerRankedProfile: StateFlow<com.example.util.PlayerRankedProfileDto> = _currentPlayerRankedProfile.asStateFlow()

    private val _currentPlayerRpLedger = MutableStateFlow<List<com.example.util.PlayerRpLedgerEntryDto>>(emptyList())
    val currentPlayerRpLedger: StateFlow<List<com.example.util.PlayerRpLedgerEntryDto>> = _currentPlayerRpLedger.asStateFlow()

    private val _currentPlayerSeasonHistory = MutableStateFlow<List<com.example.util.PlayerSeasonHistoryDto>>(emptyList())
    val currentPlayerSeasonHistory: StateFlow<List<com.example.util.PlayerSeasonHistoryDto>> = _currentPlayerSeasonHistory.asStateFlow()

    private val _missions = MutableStateFlow(com.example.util.RevoraRankedEngine.DEFAULT_MISSIONS)
    val missions: StateFlow<List<com.example.util.MissionDto>> = _missions.asStateFlow()

    private val _playerMissionProgress = MutableStateFlow<Map<String, com.example.util.PlayerMissionProgressDto>>(emptyMap())
    val playerMissionProgress: StateFlow<Map<String, com.example.util.PlayerMissionProgressDto>> = _playerMissionProgress.asStateFlow()

    private val _claimedMissionIds = MutableStateFlow<Set<String>>(emptySet())
    val claimedMissionIds: StateFlow<Set<String>> = _claimedMissionIds.asStateFlow()

    private val _isRankedOfflineFallback = MutableStateFlow(false)
    val isRankedOfflineFallback: StateFlow<Boolean> = _isRankedOfflineFallback.asStateFlow()

    // User Moderation State (Live RPC / Edge Function backed)
    private val _myModerationStatus = MutableStateFlow<ModerationStatusDto?>(null)
    val myModerationStatus: StateFlow<ModerationStatusDto?> = _myModerationStatus.asStateFlow()

    fun isCurrentUserRestricted(nowMs: Long = System.currentTimeMillis()): Boolean {
        return _myModerationStatus.value?.isCurrentlyRestricted(nowMs) == true
    }

    private var hasServerMissionProgressSnapshot: Boolean = false
    private var careerRpCarryoverFloor: Int = 0
    private var seasonalRpCarryoverFloor: Int = 0
    private var carryoverFloorUserId: String = ""

    private fun ensureCarryoverFloorUser(userId: String) {
        val clean = userId.trim()
        if (clean.isNotBlank() && !clean.equals(carryoverFloorUserId, ignoreCase = true)) {
            val previousId = carryoverFloorUserId
            carryoverFloorUserId = clean
            careerRpCarryoverFloor = 0
            seasonalRpCarryoverFloor = 0
            hasServerMissionProgressSnapshot = false
            _currentPlayerRpLedger.value = emptyList()
            _currentPlayerSeasonHistory.value = emptyList()
            _playerMissionProgress.value = emptyMap()
            _claimedMissionIds.value = emptySet()
            if (previousId.isNotBlank() && !previousId.equals(clean, ignoreCase = true)) {
                com.example.data.remote.SupabaseConfig.removeUserRankedProfile(previousId)
            }
            val cached = com.example.data.remote.SupabaseConfig.getUserRankedProfile(clean)
            if (cached != null && !cached.isUnranked) {
                careerRpCarryoverFloor = cached.careerRp.coerceAtLeast(0)
                seasonalRpCarryoverFloor = cached.seasonalRp.coerceAtLeast(0)
                _currentPlayerRankedProfile.value = cached
            } else {
                _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked(clean)
            }
        }
    }

    // Supabase Realtime Synchronization State
    private val realtimeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val syncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val rankedSyncMutex = Mutex()
    private val realtimeLifecycleMutex = Mutex()
    private val realtimeJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val _realtimeState = MutableStateFlow(RealtimeEngineState.DISCONNECTED)
    val realtimeState: StateFlow<RealtimeEngineState> = _realtimeState.asStateFlow()

    private var realtimeJob: Job? = null
    private var realtimeFallbackJob: Job? = null

    @Volatile
    private var realtimeActiveUserId: String? = null

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var networkCallbackRegistered: Boolean = false

    @Volatile
    private var lastForegroundCatchupSyncMs: Long = 0L

    @Volatile
    private var activeChatChannel: Pair<String, String>? = null

    private val realtimeSubscribedTables: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    private val processedRealtimeEvents = object : java.util.LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 512
    }

    private fun resolvedAppContext(): Context? =
        appContext ?: com.example.data.remote.SupabaseClientProvider.getApplicationContext()

    private fun ensureNetworkCallbackRegistered() {
        if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
        if (networkCallbackRegistered || !com.example.data.remote.SupabaseConfig.isLiveConfigured) return
        val ctx = resolvedAppContext() ?: return
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return
            networkCallbackRegistered = true
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    val activeUserId = _sessionUser.value?.id ?: realtimeActiveUserId
                    if (isAppInForeground && !activeUserId.isNullOrBlank()) {
                        startRealtimeSyncIfAuthenticated(activeUserId)
                        syncScope.launch {
                            runCatching { syncMissedEventsOnReconnect(force = false) }
                        }
                    }
                }

                override fun onLost(network: android.net.Network) {
                    if (!com.example.data.remote.SupabaseClientProvider.isNetworkAvailable(ctx)) {
                        syncScope.launch {
                            stopRealtimeSync()
                        }
                    }
                }
            })
        }.onFailure {
            networkCallbackRegistered = false
        }
    }

    fun consumeFinancialServerMessage(id: String): String? = lastFinancialServerMessages.remove(id)

    val currentUser: Flow<UserEntity?> = combine(
        dao.getCurrentUser().catch { e ->
            Log.e(tag, "Error observing currentUser", e)
            emit(null)
        },
        _sessionUser
    ) { roomUser, sessionFallback ->
        roomUser ?: sessionFallback
    }
    val allTournaments: Flow<List<TournamentEntity>> = dao.getAllTournaments().catch { e ->
        Log.e(tag, "Error observing tournaments", e)
        emit(emptyList())
    }
    val allMatches: Flow<List<TournamentMatchEntity>> = dao.getAllMatches().catch { e ->
        Log.e(tag, "Error observing matches", e)
        emit(emptyList())
    }
    val allTeams: Flow<List<TeamEntity>> = dao.getAllTeams().catch { e ->
        Log.e(tag, "Error observing teams", e)
        emit(emptyList())
    }
    val allTeamMembers: Flow<List<TeamMemberEntity>> = dao.getAllTeamMembers().catch { e ->
        Log.e(tag, "Error observing team members", e)
        emit(emptyList())
    }
    val allTickets: Flow<List<SupportTicketEntity>> = dao.getAllTickets().catch { e ->
        Log.e(tag, "Error observing tickets", e)
        emit(emptyList())
    }
    val allResults: Flow<List<TournamentResultEntity>> = dao.getAllResults().catch { e ->
        Log.e(tag, "Error observing results", e)
        emit(emptyList())
    }
    val walletSettings: Flow<WalletSettingsEntity?> = dao.getWalletSettings().catch { e ->
        Log.e(tag, "Error observing walletSettings", e)
        emit(null)
    }
    val allLedgerTransactions: Flow<List<WalletLedgerEntity>> = dao.getAllLedgerTransactions().catch { e ->
        Log.e(tag, "Error observing ledger", e)
        emit(emptyList())
    }
    val allDeposits: Flow<List<WalletDepositEntity>> = dao.getAllDeposits().catch { e ->
        Log.e(tag, "Error observing deposits", e)
        emit(emptyList())
    }
    val allWithdrawals: Flow<List<WalletWithdrawalEntity>> = dao.getAllWithdrawals().catch { e ->
        Log.e(tag, "Error observing withdrawals", e)
        emit(emptyList())
    }
    val allRefundRequests: Flow<List<RefundRequestEntity>> = dao.getAllRefundRequests().catch { e ->
        Log.e(tag, "Error observing refunds", e)
        emit(emptyList())
    }
    val allHomeBanners: Flow<List<com.example.data.local.HomeBannerEntity>> = dao.getAllHomeBanners().catch { e ->
        Log.e(tag, "Error observing home banners", e)
        emit(emptyList())
    }

    fun isAuthorizedAdminRole(role: String?): Boolean {
        val clean = role?.trim()?.uppercase().orEmpty()
        return clean == "ADMIN" || clean == "SUPER_ADMIN"
    }

    fun isAuthorizedAdmin(user: UserEntity?): Boolean =
        user != null && isAuthorizedAdminRole(user.role)

    fun isAuthorizedOrganizerOrAdminRole(role: String?): Boolean {
        val clean = role?.trim()?.uppercase().orEmpty()
        return clean == "ADMIN" || clean == "SUPER_ADMIN" || clean == "ORGANIZER"
    }

    fun isAuthorizedOrganizerOrAdmin(user: UserEntity?): Boolean =
        user != null && isAuthorizedOrganizerOrAdminRole(user.role)

    /**
     * Checks whether [user] is authorized to manage [tournament].
     * - Admins (`ADMIN` / `SUPER_ADMIN`) can manage any tournament.
     * - Organizers (`ORGANIZER`) can manage tournaments where `organizerId == user.id`
     *   or when `tournament` is null / has a local default placeholder (`org_official` / `org_verified`)
     *   before the server RPC confirms ownership. If `organizerId` is set to another user's UUID,
     *   non-admin organizers are rejected.
     */
    fun canUserManageTournament(user: UserEntity?, tournament: TournamentEntity?): Boolean {
        if (user == null || !isAuthorizedOrganizerOrAdmin(user)) return false
        if (isAuthorizedAdmin(user)) return true
        val ownerId = tournament?.organizerId?.trim().orEmpty()
        if (ownerId.isEmpty() || ownerId == "org_official" || ownerId == "org_verified") {
            return true
        }
        return ownerId == user.id
    }

    private suspend fun resolveAuthenticatedUserWithFreshRole(): UserEntity? {
        val localUser = dao.getCurrentUserOnce() ?: _sessionUser.value ?: return null
        val freshDto = runCatching { remote.getUserProfile(localUser.id) }.getOrNull() ?: return localUser
        val remoteRole = freshDto.role?.trim()?.uppercase().orEmpty()
        if (remoteRole.isNotEmpty() && !remoteRole.equals(localUser.role, ignoreCase = true)) {
            val updated = localUser.copy(role = remoteRole)
            runCatching { dao.updateUser(updated) }
            _sessionUser.value = updated
            return updated
        }
        return localUser
    }

    init {
        if (autoInitSync) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val cachedLocalUser = runCatching { dao.getCurrentUserOnce() }.getOrNull()
                    if (cachedLocalUser != null) {
                        _sessionUser.value = cachedLocalUser
                        _isStartupInitializing.value = false
                    }
                    restoreSession()
                } catch (e: Throwable) {
                    Log.w(tag, "Background initial session check caught: ${e.message}")
                } finally {
                    _isStartupInitializing.value = false
                }

                try {
                    syncWalletSettings()
                    syncHomeBanners()
                    if (_sessionUser.value != null && (remote.hasActiveSession() || _sessionUser.value != null)) {
                        val activeUid = _sessionUser.value?.id
                        startRealtimeSyncIfAuthenticated(activeUid)
                        syncTournaments()
                    }
                } catch (e: Throwable) {
                    Log.w(tag, "Background initial sync caught: ${e.message}")
                }
            }
        }
    }

    fun getTournamentById(id: String): Flow<TournamentEntity?> = dao.getTournamentById(resolveTournamentId(id))

    fun getMatchesForTournament(tournamentId: String): Flow<List<TournamentMatchEntity>> =
        dao.getMatchesForTournament(resolveTournamentId(tournamentId))

    suspend fun getMatchesForTournamentOnce(tournamentId: String): List<TournamentMatchEntity> =
        dao.getMatchesForTournamentOnce(resolveTournamentId(tournamentId))

    fun getUserRegistrations(userId: String): Flow<List<RegistrationEntity>> =
        dao.getRegistrationsForUser(userId)

    fun getRegistrationsForTournament(tournamentId: String): Flow<List<RegistrationEntity>> =
        dao.getRegistrationsForTournament(resolveTournamentId(tournamentId))

    fun getTeamMembers(teamId: String): Flow<List<TeamMemberEntity>> = dao.getTeamMembers(teamId)

    fun getMessages(channelType: String, channelId: String): Flow<List<ChatMessageEntity>> =
        dao.getMessages(channelType, channelId)

    fun getMessagesByType(channelType: String): Flow<List<ChatMessageEntity>> =
        dao.getMessagesByType(channelType)

    fun getUserTickets(userId: String): Flow<List<SupportTicketEntity>> = dao.getUserTickets(userId)

    fun getResultsForTournament(tournamentId: String): Flow<List<TournamentResultEntity>> =
        dao.getResultsForTournament(resolveTournamentId(tournamentId))

    fun getWalletAccount(userId: String): Flow<WalletAccountEntity?> = dao.getWalletAccount(userId)

    fun getWalletLedger(userId: String): Flow<List<WalletLedgerEntity>> = dao.getWalletLedger(userId)

    fun getWalletDeposits(userId: String): Flow<List<WalletDepositEntity>> = dao.getWalletDeposits(userId)

    fun getUserWithdrawals(userId: String): Flow<List<WalletWithdrawalEntity>> = dao.getUserWithdrawals(userId)

    fun getUserRefundRequests(userId: String): Flow<List<RefundRequestEntity>> = dao.getUserRefundRequests(userId)

    fun getUserNotifications(userId: String): Flow<List<UserNotificationEntity>> = dao.getUserNotifications(userId)

    fun getUnreadNotificationCount(userId: String): Flow<Int> = dao.getUnreadNotificationCount(userId)

    suspend fun syncUserNotifications(
        userId: String,
        onNewNotification: ((UserNotificationEntity) -> Unit)? = null
    ): List<UserNotificationEntity> {
        return try {
            dao.purgeNonOwnedUserRecords(userId)
            val existingIds = dao.getUserNotificationsOnce(userId).map { it.id }.toSet()
            val res = remote.fetchUserNotifications(userId)
            if (res.isSuccess) {
                val entities = res.getOrThrow().filter { it.userId == userId }.map { it.toEntity() }
                dao.insertNotifications(entities)
                val newlyArrivedUnread = entities.filter { !it.isRead && it.id !in existingIds }
                if (onNewNotification != null) {
                    newlyArrivedUnread.forEach { onNewNotification(it) }
                }
                newlyArrivedUnread
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Log.w(tag, "Failed to sync user notifications: ${e.message}")
            emptyList()
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        try {
            dao.markNotificationAsRead(notificationId)
            remote.markNotificationRead(notificationId)
        } catch (e: Exception) {
            Log.w(tag, "Failed to mark notification as read: ${e.message}")
        }
    }

    suspend fun markAllNotificationsRead(userId: String) {
        try {
            dao.markAllNotificationsAsRead(userId)
            remote.markAllNotificationsRead()
        } catch (e: Exception) {
            Log.w(tag, "Failed to mark all notifications as read: ${e.message}")
        }
    }

    suspend fun broadcastAnnouncement(
        title: String,
        body: String,
        destination: String = "home"
    ): Result<Boolean> {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank() || cleanBody.isBlank()) {
            return Result.failure(Exception("Announcement title and message body are required."))
        }
        val res = remote.adminBroadcastAnnouncement(
            title = cleanTitle,
            body = cleanBody,
            destination = destination.trim().ifBlank { "home" }
        )
        if (res.isSuccess) {
            val uid = (dao.getCurrentUserOnce() ?: _sessionUser.value)?.id
            if (!uid.isNullOrBlank()) {
                syncUserNotifications(uid)
            }
        }
        return res
    }

    suspend fun syncDeviceTokenWithBackend(context: Context) {
        try {
            val liveToken = runCatching {
                com.google.android.gms.tasks.Tasks.await(
                    com.google.firebase.messaging.FirebaseMessaging.getInstance().token,
                    5L,
                    java.util.concurrent.TimeUnit.SECONDS
                )
            }.getOrNull()?.trim()

            val token = if (!liveToken.isNullOrBlank()) {
                RevoraFcmTokenManager.saveToken(context, liveToken)
                liveToken
            } else {
                RevoraFcmTokenManager.getToken(context)?.trim()
            }

            if (!token.isNullOrBlank()) {
                val deviceId = RevoraFcmTokenManager.getOrCreateDeviceId(context)
                val deviceModel = RevoraFcmTokenManager.getDeviceModel()
                val regRes = remote.registerDeviceToken(deviceId, token, deviceModel)
                if (regRes.isSuccess) {
                    Log.d(tag, "FCM device token registered with Supabase (device: $deviceId)")
                } else {
                    Log.w(tag, "FCM device token registration rejected by server: ${regRes.exceptionOrNull()?.message}")
                }
            } else {
                Log.d(tag, "No cached FCM token available yet for device registration")
            }
        } catch (e: Exception) {
            Log.w(tag, "Failed to register FCM device token with Supabase: ${e.message}")
        }
    }

    suspend fun unregisterDeviceTokenWithBackend(context: Context) {
        try {
            val deviceId = RevoraFcmTokenManager.getOrCreateDeviceId(context)
            remote.unregisterDeviceToken(deviceId)
            Log.d(tag, "FCM device token unregistered from Supabase")
        } catch (e: Exception) {
            Log.w(tag, "Failed to unregister FCM device token: ${e.message}")
        } finally {
            RevoraFcmTokenManager.clearLocalToken(context)
        }
    }

    private suspend fun cacheAuthenticatedUserSafely(userEntity: UserEntity) {
        ensureCarryoverFloorUser(userEntity.id)
        _sessionUser.value = userEntity
        try {
            dao.logoutAllUsers()
            dao.insertUser(userEntity)
            dao.loginUser(userEntity.id)
        } catch (e: Throwable) {
            Log.e("ArenaX_Auth", "Local Room cache write failed during auth (in-memory session preserved): ${e.message}", e)
        }
    }

    private suspend fun clearLocalLoggedInUsersSafely() {
        val prevId = _sessionUser.value?.id ?: carryoverFloorUserId
        _sessionUser.value = null
        _myModerationStatus.value = null
        carryoverFloorUserId = ""
        careerRpCarryoverFloor = 0
        seasonalRpCarryoverFloor = 0
        hasServerMissionProgressSnapshot = false
        _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked()
        _currentPlayerRpLedger.value = emptyList()
        _currentPlayerSeasonHistory.value = emptyList()
        _playerMissionProgress.value = emptyMap()
        _claimedMissionIds.value = emptySet()
        if (prevId.isNotBlank()) {
            com.example.data.remote.SupabaseConfig.removeUserRankedProfile(prevId)
        }
        try {
            dao.logoutAllUsers()
        } catch (e: Throwable) {
            Log.w("ArenaX_Auth", "Failed to clear local logged-in users: ${e.message}")
        }
    }

    suspend fun refreshMyModerationStatus(force: Boolean = false): Result<ModerationStatusDto> {
        val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser == null) {
            _myModerationStatus.value = null
            return Result.success(ModerationStatusDto.active(""))
        }
        if (!force && !runCatching { remote.hasActiveSession() }.getOrDefault(false)) {
            val current = _myModerationStatus.value
            if (current != null && !current.isPermanentBan) {
                val exp = current.expiresAtMillis
                if (exp != null && exp <= System.currentTimeMillis()) {
                    val clean = ModerationStatusDto.active(activeUser.id)
                    _myModerationStatus.value = clean
                    return Result.success(clean)
                }
            }
            return Result.success(current ?: ModerationStatusDto.active(activeUser.id))
        }
        val res = remote.fetchMyModerationStatus()
        if (res.isSuccess) {
            val status = res.getOrThrow().let { s ->
                if (!s.isCurrentlyRestricted()) ModerationStatusDto.active(activeUser.id) else s
            }
            _myModerationStatus.value = status
            return Result.success(status)
        }
        // Preserve active restriction if network fails unless temporary ban has already expired
        val existing = _myModerationStatus.value
        if (existing != null && !existing.isPermanentBan) {
            val exp = existing.expiresAtMillis
            if (exp != null && exp <= System.currentTimeMillis()) {
                _myModerationStatus.value = ModerationStatusDto.active(activeUser.id)
            }
        }
        return Result.failure(res.exceptionOrNull() ?: Exception("Failed to check account moderation status."))
    }

    private suspend fun ensureCurrentUserNotRestricted(actionLabel: String): Result<Unit> {
        val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.success(Unit)
        val cached = _myModerationStatus.value
        if (cached == null || cached.isCurrentlyRestricted()) {
            runCatching { refreshMyModerationStatus(force = true) }
        }
        val effective = _myModerationStatus.value ?: return Result.success(Unit)
        if (!effective.isCurrentlyRestricted()) {
            return Result.success(Unit)
        }
        val reasonPart = effective.reason.takeIf { it.isNotBlank() }?.let { " Reason: $it" }.orEmpty()
        val msg = if (effective.isPermanentBan) {
            "Your account (${activeUser.freeFireIgn.ifBlank { activeUser.username }}) is permanently banned and cannot $actionLabel.$reasonPart"
        } else {
            "Your account is temporarily suspended and cannot $actionLabel.$reasonPart"
        }
        return Result.failure(Exception(msg))
    }

    suspend fun adminSearchUsersForModeration(query: String): Result<List<UserEntity>> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val res = remote.adminSearchUsersForModeration(query)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to search players."))
        }
        val remoteEntities = res.getOrThrow().map { dto ->
            dto.toEntity(isLoggedIn = dto.id.equals(currentUser?.id, ignoreCase = true))
        }
        val q = query.trim().removePrefix("@").trim()
        val filtered = remoteEntities
            .distinctBy { it.id }
            .filter { u ->
                q.isBlank() ||
                    u.id.contains(q, ignoreCase = true) ||
                    u.freeFireIgn.contains(q, ignoreCase = true) ||
                    u.username.contains(q, ignoreCase = true) ||
                    u.freeFireUid.contains(q, ignoreCase = true) ||
                    u.email.contains(q, ignoreCase = true) ||
                    u.fullName.contains(q, ignoreCase = true)
            }
        return Result.success(filtered)
    }

    suspend fun adminGetUserModerationHistory(targetUserId: String): Result<List<ModerationActionRecordDto>> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        return remote.listUserModerationActions(targetUserId)
    }

    suspend fun adminExecuteUserModeration(
        targetUserId: String,
        actionType: ModerationActionType,
        reason: String,
        durationHours: Int? = null
    ): Result<ModerationStatusDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val cleanTargetId = targetUserId.trim()
        if (currentUser != null && cleanTargetId.equals(currentUser.id, ignoreCase = true)) {
            return Result.failure(Exception("Administrators cannot ban or moderate their own account."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(Exception("Please enter a valid moderation reason (at least 3 characters)."))
        }
        if (actionType == ModerationActionType.BAN_TEMPORARY && (durationHours == null || durationHours <= 0)) {
            return Result.failure(Exception("Temporary ban duration must be at least 1 hour."))
        }
        return remote.moderateUserViaEdgeFunction(
            targetUserId = cleanTargetId,
            actionType = actionType,
            reason = cleanReason,
            durationHours = durationHours
        )
    }

    suspend fun restoreSession() {
        val cachedLocalUser = runCatching { dao.getCurrentUserOnce() }.getOrNull() ?: _sessionUser.value
        val active = runCatching { remote.hasActiveSession() }.getOrDefault(false)
        Log.d("ArenaX_Auth", "Session check in restoreSession: hasActiveSession=$active, hasCachedLocalUser=${cachedLocalUser != null}")
        if (!active) {
            if (cachedLocalUser != null && com.example.data.remote.SupabaseClientProvider.hasPersistedSessionPrefs()) {
                Log.d("ArenaX_Auth", "Preserving cached local user while session awaits network connectivity")
                _sessionUser.value = cachedLocalUser
                _isStartupInitializing.value = false
                return
            }
            Log.d("ArenaX_Auth", "No active session detected. Ensuring local users are logged out.")
            clearLocalLoggedInUsersSafely()
            _isStartupInitializing.value = false
            return
        }
        val userDto = runCatching { remote.restoreSession() }.getOrNull()
        if (userDto != null) {
            Log.d("ArenaX_Auth", "Active session successfully restored for user ID: ${userDto.id}")
            val existingLocal = runCatching { dao.getUserById(userDto.id) }.getOrNull()
                ?: cachedLocalUser?.takeIf { it.id == userDto.id }
            val rawEntity = userDto.toEntity(isLoggedIn = true)
            val userEntity = rawEntity.copy(
                fullName = rawEntity.fullName.ifBlank { existingLocal?.fullName.orEmpty() },
                username = rawEntity.username.ifBlank { existingLocal?.username.orEmpty() },
                freeFireIgn = rawEntity.freeFireIgn.ifBlank { existingLocal?.freeFireIgn.orEmpty() },
                freeFireUid = rawEntity.freeFireUid.ifBlank { existingLocal?.freeFireUid.orEmpty() },
                preferredMode = rawEntity.preferredMode.ifBlank { existingLocal?.preferredMode ?: "SQUAD" },
                teamName = rawEntity.teamName.ifBlank { existingLocal?.teamName.orEmpty() },
                mobileNumber = rawEntity.mobileNumber.ifBlank { existingLocal?.mobileNumber.orEmpty() },
                role = if (rawEntity.role == "PLAYER" && !existingLocal?.role.isNullOrBlank() && existingLocal?.role != "PLAYER") {
                    existingLocal!!.role
                } else {
                    rawEntity.role
                }
            )
            val isRegistrationComplete = remote.isUserProfileRegistrationComplete(userDto) ||
                (userEntity.freeFireUid.isNotBlank() && userEntity.freeFireIgn.isNotBlank())
            if (!isRegistrationComplete) {
                Log.d("ArenaX_Auth", "Restored session has incomplete registration profile (${userDto.id}); resuming registration details step")
                clearLocalLoggedInUsersSafely()
                _pendingGoogleRegistration.value = remote.buildPendingGoogleCandidate(
                    profile = userDto,
                    isResumedSession = true
                )
                _isStartupInitializing.value = false
                return
            }
            _pendingGoogleRegistration.value = null
            cacheAuthenticatedUserSafely(userEntity)
            runCatching { refreshMyModerationStatus(force = true) }
            _isStartupInitializing.value = false
            startRealtimeSyncIfAuthenticated(userEntity.id)
            runCatching { syncUserData(userEntity.id) }
        } else if (cachedLocalUser != null) {
            Log.d("ArenaX_Auth", "Remote session profile fetch unavailable; preserving cached local user: ${cachedLocalUser.id}")
            _pendingGoogleRegistration.value = null
            _sessionUser.value = cachedLocalUser
            _isStartupInitializing.value = false
            startRealtimeSyncIfAuthenticated(cachedLocalUser.id)
        } else {
            Log.d("ArenaX_Auth", "Restore session returned null user. Logging out local state.")
            _pendingGoogleRegistration.value = null
            clearLocalLoggedInUsersSafely()
            _isStartupInitializing.value = false
        }
    }

    suspend fun login(email: String, pass: String): com.example.data.remote.supabase.AuthResult {
        Log.d("ArenaX_Auth", "Repository login initiated")
        return when (val res = remote.signIn(email, pass)) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting authenticated user into Room cache: ${res.user.id}")
                val existingLocal = runCatching { dao.getUserById(res.user.id) }.getOrNull()
                val rawEntity = res.user.toEntity(isLoggedIn = true)
                val userEntity = if (rawEntity.mobileNumber.isBlank() && !existingLocal?.mobileNumber.isNullOrBlank()) {
                    rawEntity.copy(mobileNumber = existingLocal!!.mobileNumber)
                } else {
                    rawEntity
                }
                cacheAuthenticatedUserSafely(userEntity)
                runCatching { refreshMyModerationStatus(force = true) }
                startRealtimeSyncIfAuthenticated(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Log.d("ArenaX_Auth", "Profile synchronization started for user ID: ${userEntity.id}")
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncWalletSettings()
                        syncHomeBanners()
                        Log.d("ArenaX_Auth", "Profile synchronization completed for user ID: ${userEntity.id}")
                    } catch (e: Throwable) {
                        Log.w("ArenaX_Auth", "Post-login sync caught error (auth preserved): ${e.message}")
                    }
                }
                if (userEntity.mobileNumber != res.user.mobileNumber.orEmpty()) {
                    com.example.data.remote.supabase.AuthResult.Authenticated(res.user.copy(mobileNumber = userEntity.mobileNumber))
                } else {
                    res
                }
            }
            is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> res
            is com.example.data.remote.supabase.AuthResult.Error -> res
        }
    }

    suspend fun signup(
        fullName: String,
        username: String,
        email: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        pass: String = "password123",
        mobileNumber: String = ""
    ): com.example.data.remote.supabase.AuthResult {
        Log.d("ArenaX_Auth", "Repository signup initiated")
        val cleanMobile = mobileNumber.trim()
        return when (val res = remote.signUp(
            email = email,
            pass = pass,
            fullName = fullName,
            username = username,
            ign = ign,
            uid = uid,
            mode = mode,
            teamName = teamName,
            mobileNumber = cleanMobile
        )) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting registered user into Room cache: ${res.user.id}")
                val rawEntity = res.user.toEntity(isLoggedIn = true)
                val userEntity = if (rawEntity.mobileNumber.isBlank() && cleanMobile.isNotBlank()) {
                    rawEntity.copy(mobileNumber = cleanMobile)
                } else {
                    rawEntity
                }
                cacheAuthenticatedUserSafely(userEntity)
                runCatching { refreshMyModerationStatus(force = true) }
                startRealtimeSyncIfAuthenticated(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Log.d("ArenaX_Auth", "Profile synchronization started for user ID: ${userEntity.id}")
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncWalletSettings()
                        syncHomeBanners()
                        Log.d("ArenaX_Auth", "Profile synchronization completed for user ID: ${userEntity.id}")
                    } catch (e: Throwable) {
                        Log.w("ArenaX_Auth", "Post-signup sync caught error (auth preserved): ${e.message}")
                    }
                }
                if (userEntity.mobileNumber != res.user.mobileNumber.orEmpty()) {
                    com.example.data.remote.supabase.AuthResult.Authenticated(res.user.copy(mobileNumber = userEntity.mobileNumber))
                } else {
                    res
                }
            }
            is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> res
            is com.example.data.remote.supabase.AuthResult.Error -> res
        }
    }

    suspend fun initiateGoogleRegistration(context: Context): GoogleRegistrationStepResult {
        Log.d("ArenaX_Auth", "Repository initiating Google Credential Manager registration flow")
        return when (val credResult = googleCredentialAuthenticator.requestGoogleIdToken(context)) {
            is GoogleCredentialResult.Cancelled -> GoogleRegistrationStepResult.Cancelled
            is GoogleCredentialResult.Error -> GoogleRegistrationStepResult.Error(credResult.message)
            is GoogleCredentialResult.Success -> {
                when (
                    val authRes = remote.signInWithGoogleIdToken(
                        idToken = credResult.idToken,
                        rawNonce = credResult.rawNonce,
                        fallbackEmail = credResult.email,
                        fallbackName = credResult.displayName,
                        fallbackAvatarUrl = credResult.avatarUrl
                    )
                ) {
                    is GoogleAuthResult.ReturningUser -> {
                        _pendingGoogleRegistration.value = null
                        val existingLocal = runCatching { dao.getUserById(authRes.user.id) }.getOrNull()
                        val rawEntity = authRes.user.toEntity(isLoggedIn = true)
                        val userEntity = if (rawEntity.mobileNumber.isBlank() && !existingLocal?.mobileNumber.isNullOrBlank()) {
                            rawEntity.copy(mobileNumber = existingLocal!!.mobileNumber)
                        } else {
                            rawEntity
                        }
                        cacheAuthenticatedUserSafely(userEntity)
                        runCatching { refreshMyModerationStatus(force = true) }
                        startRealtimeSyncIfAuthenticated(userEntity.id)
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                syncUserData(userEntity.id)
                                syncTournaments()
                                syncWalletSettings()
                                syncHomeBanners()
                            } catch (e: Throwable) {
                                Log.w("ArenaX_Auth", "Post-Google-return sync caught error (auth preserved): ${e.message}")
                            }
                        }
                        GoogleRegistrationStepResult.ReturningUserLoggedIn(userEntity)
                    }
                    is GoogleAuthResult.NeedsProfileCompletion -> {
                        _pendingGoogleRegistration.value = authRes.candidate
                        GoogleRegistrationStepResult.AwaitingProfileDetails(authRes.candidate)
                    }
                    is GoogleAuthResult.EmailAccountCollision -> {
                        _pendingGoogleRegistration.value = null
                        runCatching { googleCredentialAuthenticator.clearCredentialState(context) }
                        GoogleRegistrationStepResult.EmailAccountCollision(authRes.email, authRes.message)
                    }
                    is GoogleAuthResult.Error -> {
                        GoogleRegistrationStepResult.Error(authRes.message)
                    }
                }
            }
        }
    }

    suspend fun completeGoogleRegistration(
        fullName: String,
        username: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String
    ): AuthResult {
        val candidate = _pendingGoogleRegistration.value
        val targetUserId = candidate?.userId
            ?: remote.getCurrentUserId()
            ?: return AuthResult.Error("Please verify with Google first before completing registration.")

        val res = remote.completeGoogleRegistrationProfile(
            userId = targetUserId,
            fullName = fullName,
            username = username,
            ign = ign,
            uid = uid,
            mode = mode,
            teamName = teamName,
            mobileNumber = mobileNumber,
            avatarUrl = candidate?.avatarUrl.orEmpty()
        )
        return when (res) {
            is AuthResult.Authenticated -> {
                _pendingGoogleRegistration.value = null
                val rawEntity = res.user.toEntity(isLoggedIn = true)
                val cleanMobile = mobileNumber.filter { it.isDigit() }.let {
                    if (it.length == 12 && it.startsWith("91")) it.substring(2) else it
                }
                val userEntity = if (rawEntity.mobileNumber.isBlank() && cleanMobile.isNotBlank()) {
                    rawEntity.copy(mobileNumber = cleanMobile)
                } else {
                    rawEntity
                }
                cacheAuthenticatedUserSafely(userEntity)
                runCatching { refreshMyModerationStatus(force = true) }
                startRealtimeSyncIfAuthenticated(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncWalletSettings()
                        syncHomeBanners()
                    } catch (e: Throwable) {
                        Log.w("ArenaX_Auth", "Post-Google-signup sync caught error (auth preserved): ${e.message}")
                    }
                }
                if (userEntity.mobileNumber != res.user.mobileNumber.orEmpty()) {
                    AuthResult.Authenticated(res.user.copy(mobileNumber = userEntity.mobileNumber))
                } else {
                    res
                }
            }
            is AuthResult.ConfirmationEmailSent -> res
            is AuthResult.Error -> res
        }
    }

    suspend fun switchGoogleAccountForRegistration(context: Context? = null) {
        _pendingGoogleRegistration.value = null
        runCatching { remote.signOut() }
        if (context != null) {
            runCatching { googleCredentialAuthenticator.clearCredentialState(context) }
        }
        clearLocalLoggedInUsersSafely()
    }

    suspend fun sendPasswordResetEmail(email: String): Result<String> {
        return remote.sendPasswordResetEmail(email)
    }

    fun isAuthCallbackIntent(intent: android.content.Intent?): Boolean {
        return remote.isAuthCallbackIntent(intent)
    }

    suspend fun handleAuthDeepLink(intent: android.content.Intent): com.example.data.remote.supabase.AuthResult {
        Log.d("ArenaX_Auth", "Repository handling auth callback deep link")
        return when (val res = remote.handleAuthDeepLink(intent)) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting verified user from deep link into Room cache: ${res.user.id}")
                val existingLocal = runCatching { dao.getUserById(res.user.id) }.getOrNull()
                val rawEntity = res.user.toEntity(isLoggedIn = true)
                val userEntity = if (rawEntity.mobileNumber.isBlank() && !existingLocal?.mobileNumber.isNullOrBlank()) {
                    rawEntity.copy(mobileNumber = existingLocal!!.mobileNumber)
                } else {
                    rawEntity
                }
                cacheAuthenticatedUserSafely(userEntity)
                runCatching { refreshMyModerationStatus(force = true) }
                startRealtimeSyncIfAuthenticated(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncWalletSettings()
                        syncHomeBanners()
                    } catch (e: Throwable) {
                        Log.w("ArenaX_Auth", "Post-deeplink sync caught error (auth preserved): ${e.message}")
                    }
                }
                res
            }
            is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> res
            is com.example.data.remote.supabase.AuthResult.Error -> res
        }
    }

    suspend fun logout(context: Context? = null) {
        Log.d("ArenaX_Auth", "Signout initiated: unregistering device token and clearing session")
        val currentUserEntity = dao.getCurrentUserOnce() ?: _sessionUser.value
        val userId = currentUserEntity?.id

        // 0. Tear down active Realtime subscriptions & fallback jobs before clearing session
        stopRealtimeSync()

        // 1. Unregister device token BEFORE signing out while the session is still active
        if (context != null) {
            try {
                val deviceId = RevoraFcmTokenManager.getOrCreateDeviceId(context)
                if (remote.hasActiveSession()) {
                    val unregRes = remote.unregisterDeviceToken(deviceId)
                    if (unregRes.isSuccess) {
                        Log.d(tag, "FCM device token successfully deactivated on Supabase before signout for device: $deviceId")
                    } else {
                        Log.w(tag, "FCM device token deactivation returned failure: ${unregRes.exceptionOrNull()?.message}")
                    }
                }
            } catch (e: Exception) {
                // Must not fail logout if network or FCM unregister fails
                Log.w(tag, "FCM device token deactivation failed during logout (proceeding with local signout): ${e.message}")
            } finally {
                RevoraFcmTokenManager.clearLocalToken(context)
            }
        }

        // 2. Perform remote signOut on Supabase & clear Credential Manager state
        try {
            remote.signOut()
        } catch (e: Exception) {
            Log.w("ArenaX_Auth", "Remote signOut encountered error (clearing local auth state): ${e.message}")
        }
        if (context != null) {
            runCatching { googleCredentialAuthenticator.clearCredentialState(context) }
        }

        // 3. Clear local in-memory session, pending Google registration, and Room user auth state
        _pendingGoogleRegistration.value = null
        clearLocalLoggedInUsersSafely()

        // 4. Purge user-specific sensitive data and cached notifications for this user
        runCatching {
            if (userId != null) {
                dao.clearUserNotifications(userId)
                dao.purgeNonOwnedUserRecords(userId)
            } else {
                dao.clearAllNotifications()
            }
            dao.clearAllDeposits()
            dao.clearAllWithdrawals()
            dao.clearAllRefundRequests()
            dao.clearAllTickets()
            dao.clearAllTournamentRoomCredentials()
            dao.clearAllMatchRoomCredentials()
        }
        Log.d("ArenaX_Auth", "Signout completed: local session and sensitive records cleared")
    }

    suspend fun updateUserProfile(user: UserEntity, bio: String? = null) {
        val normalizedAvatar = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(user.avatarUrl)
            .ifBlank { user.avatarUrl.trim() }
        val normalizedUser = user.copy(avatarUrl = normalizedAvatar)
        com.example.data.remote.SupabaseConfig.registerUserAvatar(
            userId = normalizedUser.id,
            ign = normalizedUser.freeFireIgn,
            rawAvatarUrl = normalizedAvatar,
            forceBustCache = true
        )
        if (bio != null) {
            com.example.data.remote.SupabaseConfig.registerUserBio(
                userId = normalizedUser.id,
                ign = normalizedUser.freeFireIgn,
                bio = bio
            )
        }
        val refreshedAvatar = com.example.data.remote.SupabaseConfig.getUserAvatar(
            userId = normalizedUser.id,
            ign = normalizedUser.freeFireIgn,
            directUrl = normalizedAvatar
        ).ifBlank { normalizedAvatar }
        val finalUser = normalizedUser.copy(avatarUrl = refreshedAvatar)
        if (_sessionUser.value?.id == finalUser.id) {
            _sessionUser.value = finalUser
        }
        dao.updateUser(finalUser)

        // Propagate updated IGN/UID across local Room team_members, teams, and recruitment flows
        // so changing Free Fire IGN never creates duplicate player entries
        if (finalUser.freeFireIgn.isNotBlank()) {
            val allMembers = dao.getAllTeamMembersOnce()
            allMembers.filter { it.userId.equals(finalUser.id, ignoreCase = true) }.forEach { tm ->
                dao.insertTeamMember(
                    tm.copy(
                        ign = finalUser.freeFireIgn,
                        uid = finalUser.freeFireUid.ifBlank { tm.uid }
                    )
                )
            }
            val allTeams = dao.getAllTeamsOnce()
            allTeams.filter { it.leaderUserId.equals(finalUser.id, ignoreCase = true) }.forEach { team ->
                dao.insertTeam(team.copy(leaderIgn = finalUser.freeFireIgn))
            }
            _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.map { post ->
                if (post.leaderUserId.equals(finalUser.id, ignoreCase = true)) {
                    post.copy(leaderIgn = finalUser.freeFireIgn)
                } else {
                    post
                }
            }
            _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                if (post.playerId.equals(finalUser.id, ignoreCase = true)) {
                    post.copy(
                        playerIgn = finalUser.freeFireIgn,
                        playerUid = finalUser.freeFireUid.ifBlank { post.playerUid },
                        avatarUrl = refreshedAvatar.ifBlank { post.avatarUrl }
                    )
                } else {
                    post
                }
            }
        }

        remote.updateUserProfile(
            userId = normalizedUser.id,
            ign = normalizedUser.freeFireIgn,
            uid = normalizedUser.freeFireUid,
            mode = normalizedUser.preferredMode,
            teamName = normalizedUser.teamName,
            mobileNumber = normalizedUser.mobileNumber,
            avatarUrl = normalizedAvatar,
            bio = bio
        )
    }

    suspend fun switchUserRole(userId: String, newRole: String): Result<Unit> {
        val res = remote.adminAssignRole(userId, newRole)
        return if (res.isSuccess) {
            val user = dao.getUserById(userId)
            if (user != null) {
                val updatedUser = user.copy(role = newRole)
                dao.updateUser(updatedUser)
                if (isAuthorizedAdminRole(newRole)) {
                    syncAdminFinancialData(updatedUser)
                } else {
                    dao.purgeNonOwnedUserRecords(userId)
                    dao.clearAllTournamentRoomCredentials()
                    dao.clearAllMatchRoomCredentials()
                }
            }
            Result.success(Unit)
        } else {
            Result.failure(res.exceptionOrNull() ?: Exception("Role assignment failed"))
        }
    }

    // ========================================================================
    // REMOTE SYNC PROCEDURES (Online-First with Local Cache Reconciliation)
    // ========================================================================

    suspend fun syncTournaments() {
        try {
            dao.purgeLegacyTournamentData()

            val tournamentsRes = remote.fetchTournamentsResult()
            if (tournamentsRes.isSuccess) {
                val existingById = dao.getAllTournamentsOnce().associateBy { it.id }
                val remoteTournaments = tournamentsRes.getOrThrow()
                val entities = remoteTournaments.map { tDto ->
                    val base = tDto.toEntity()
                    val existing = existingById[base.id]
                    val resolvedOrgId = tDto.organizerId?.trim()?.takeIf { it.isNotEmpty() }
                        ?: existing?.organizerId?.takeIf { it.isNotBlank() && it != "org_official" && it != "org_verified" }
                        ?: base.organizerId
                    val resolvedOrgName = existing?.organizerName?.takeIf { it.isNotBlank() && it != "Revora Official" }
                        ?: base.organizerName
                    val resolvedBannerUrl = base.bannerUrl.ifBlank {
                        com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(existing?.bannerUrl)
                    }
                    base.copy(
                        organizerId = resolvedOrgId,
                        organizerName = resolvedOrgName,
                        bannerUrl = resolvedBannerUrl
                    )
                }
                dao.reconcileTournaments(entities)
            }

            val matchesRes = remote.fetchMatchesResult()
            if (matchesRes.isSuccess) {
                val remoteMatches = matchesRes.getOrThrow()
                dao.reconcileMatches(remoteMatches.map { it.toEntity() })
            }

            val teamsRes = remote.fetchTeamsResult()
            if (teamsRes.isSuccess) {
                val remoteTeams = teamsRes.getOrThrow()
                if (remoteTeams.isEmpty()) {
                    dao.reconcileAllTeams(emptyList())
                } else {
                    val leaderIds = remoteTeams.map { it.leaderUserId }.distinct()
                    val profilesMap = remote.fetchPublicPlayerProfilesByIds(leaderIds).getOrDefault(emptyMap())
                    val groupedByLeader = remoteTeams.groupBy { it.leaderUserId }
                    val authoritativeEntities = mutableListOf<TeamEntity>()

                    for ((leaderId, leaderTeams) in groupedByLeader) {
                        val primaryTeam = leaderTeams.first()
                        val localUser = dao.getUserById(leaderId)
                        val leaderProfile = profilesMap[leaderId]
                        if (leaderProfile != null && !leaderProfile.avatarUrl.isNullOrBlank()) {
                            com.example.data.remote.SupabaseConfig.registerUserAvatar(
                                leaderId,
                                leaderProfile.freeFireIgn,
                                leaderProfile.avatarUrl
                            )
                        }
                        val leaderIgn = localUser?.freeFireIgn?.takeIf { it.isNotBlank() }
                            ?: leaderProfile?.freeFireIgn.orEmpty()
                        val entity = primaryTeam.toEntity(leaderIgn = leaderIgn)
                        dao.reconcileLeaderTeamId(
                            leaderUserId = leaderId,
                            authoritativeTeam = entity
                        )
                        authoritativeEntities.add(entity)
                        runCatching { syncTeamMembersFromRemote(primaryTeam.id, localUser) }
                        // Also retain any additional teams for the same leader if present remotely
                        leaderTeams.drop(1).forEach { extraTeam ->
                            val extraEntity = extraTeam.toEntity(leaderIgn = leaderIgn)
                            authoritativeEntities.add(extraEntity)
                            runCatching { syncTeamMembersFromRemote(extraTeam.id, localUser) }
                        }
                    }
                    dao.reconcileAllTeams(authoritativeEntities)
                }
            }

            val resultsRes = remote.fetchTournamentResultsResult()
            if (resultsRes.isSuccess) {
                val remoteResults = resultsRes.getOrThrow()
                dao.reconcileResults(remoteResults.map { it.toEntity() })
            }

            runCatching { syncMatchModesConfig() }
            runCatching { syncChampionships() }
            runCatching { syncSquadRecruitmentData() }
        } catch (e: Exception) {
            Log.w(tag, "Sync tournaments failed: ${e.message}")
        }
    }

    suspend fun syncWalletSettings() {
        try {
            val settings = remote.getWalletSettings()
            if (settings != null) {
                dao.insertWalletSettings(settings.toEntity())
            }
        } catch (e: Exception) {
            Log.w(tag, "Sync wallet settings failed: ${e.message}")
        }
    }

    suspend fun refreshSquadDetails(teamId: String): Result<List<TeamMemberEntity>> {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return Result.failure(Exception("Squad ID is required."))
        }
        return try {
            val remoteTeamDto = remote.fetchTeamByIdResult(cleanTeamId).getOrNull()
            if (remoteTeamDto != null) {
                val leaderProfile = remote.fetchPublicPlayerProfilesByIds(listOf(remoteTeamDto.leaderUserId))
                    .getOrDefault(emptyMap())[remoteTeamDto.leaderUserId]
                val localLeader = dao.getUserById(remoteTeamDto.leaderUserId)
                val existingTeam = dao.getTeamByIdOnce(cleanTeamId)
                val leaderIgn = localLeader?.freeFireIgn?.takeIf { it.isNotBlank() }
                    ?: leaderProfile?.freeFireIgn?.takeIf { it.isNotBlank() }
                    ?: existingTeam?.leaderIgn.orEmpty()
                if (!remoteTeamDto.logoUrl.isNullOrBlank()) {
                    com.example.data.remote.SupabaseConfig.registerTeamLogo(
                        remoteTeamDto.id,
                        remoteTeamDto.name,
                        remoteTeamDto.logoUrl
                    )
                }
                dao.insertTeam(remoteTeamDto.toEntity(leaderIgn = leaderIgn))
            }
            syncTeamMembersFromRemote(cleanTeamId, null)
            runCatching {
                remote.fetchTeamJoinRequests(teamId = cleanTeamId).onSuccess { teamReqs ->
                    val otherTeamsReqs = _teamJoinRequests.value.filterNot { it.teamId == cleanTeamId }
                    _teamJoinRequests.value = (teamReqs + otherTeamsReqs).distinctBy { it.id }
                }
            }
            runCatching {
                remote.fetchTeamInvitations().onSuccess { invites ->
                    _teamInvitations.value = invites
                }
            }
            Result.success(dao.getTeamMembersOnce(cleanTeamId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal suspend fun syncTeamMembersFromRemote(teamId: String, knownLeader: UserEntity? = null) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) return
        val localTeam = dao.getTeamByIdOnce(cleanTeamId)
        val membersRes = remote.fetchTeamMembersResult(cleanTeamId)
        if (membersRes.isFailure) return
        val remoteMembers = membersRes.getOrThrow()

        val leaderUserId = knownLeader?.id?.takeIf { it.isNotBlank() }
            ?: localTeam?.leaderUserId?.takeIf { it.isNotBlank() }.orEmpty()

        val allLookupUserIds = (remoteMembers.map { it.userId } + listOf(leaderUserId))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val profilesMap = remote.fetchPublicPlayerProfilesByIds(allLookupUserIds).getOrDefault(emptyMap())
        val existingLocalById = dao.getTeamMembersOnce(cleanTeamId).associateBy { it.userId }

        val mappedMembers = remoteMembers.map { mDto ->
            val profile = profilesMap[mDto.userId]
            val localExisting = existingLocalById[mDto.userId]
            val isKnownLeader = (knownLeader != null && knownLeader.id == mDto.userId) ||
                (leaderUserId.isNotBlank() && mDto.userId == leaderUserId)
            val ign = when {
                knownLeader != null && knownLeader.id == mDto.userId && knownLeader.freeFireIgn.isNotBlank() ->
                    knownLeader.freeFireIgn
                !profile?.freeFireIgn.isNullOrBlank() -> profile!!.freeFireIgn!!
                !profile?.username.isNullOrBlank() -> profile!!.username!!
                !localExisting?.ign.isNullOrBlank() -> localExisting!!.ign
                isKnownLeader && !localTeam?.leaderIgn.isNullOrBlank() -> localTeam!!.leaderIgn
                else -> "Player"
            }
            val uid = when {
                knownLeader != null && knownLeader.id == mDto.userId && knownLeader.freeFireUid.isNotBlank() ->
                    knownLeader.freeFireUid
                !profile?.freeFireUid.isNullOrBlank() -> profile!!.freeFireUid!!
                !localExisting?.uid.isNullOrBlank() -> localExisting!!.uid
                else -> "Verified"
            }
            if (!profile?.avatarUrl.isNullOrBlank()) {
                com.example.data.remote.SupabaseConfig.registerUserAvatar(mDto.userId, ign, profile!!.avatarUrl)
            }
            val effectiveRole = if (isKnownLeader) "LEADER" else mDto.role.ifBlank { "MEMBER" }
            mDto.copy(role = effectiveRole).toEntity(ign = ign, uid = uid)
        }.toMutableList()

        // Ensure the Squad Leader is always present in the squad's member list with role = LEADER
        if (leaderUserId.isNotBlank() && mappedMembers.none { it.userId.equals(leaderUserId, ignoreCase = true) }) {
            val leaderProfile = profilesMap[leaderUserId]
            val localLeaderUser = knownLeader?.takeIf { it.id == leaderUserId } ?: dao.getUserById(leaderUserId)
            val leaderIgn = localLeaderUser?.freeFireIgn?.takeIf { it.isNotBlank() }
                ?: leaderProfile?.freeFireIgn?.takeIf { it.isNotBlank() }
                ?: localTeam?.leaderIgn?.takeIf { it.isNotBlank() }
                ?: "Squad Leader"
            val leaderUid = localLeaderUser?.freeFireUid?.takeIf { it.isNotBlank() }
                ?: leaderProfile?.freeFireUid?.takeIf { it.isNotBlank() }
                ?: "Verified"
            val leaderAvatar = localLeaderUser?.avatarUrl?.takeIf { it.isNotBlank() }
                ?: leaderProfile?.avatarUrl.orEmpty()
            if (leaderAvatar.isNotBlank()) {
                com.example.data.remote.SupabaseConfig.registerUserAvatar(leaderUserId, leaderIgn, leaderAvatar)
            }
            mappedMembers.add(
                0,
                TeamMemberEntity(
                    id = "leader_${cleanTeamId}_${leaderUserId.take(8)}",
                    teamId = cleanTeamId,
                    userId = leaderUserId,
                    ign = leaderIgn,
                    uid = leaderUid,
                    role = "LEADER"
                )
            )
        }

        val deduplicated = mappedMembers
            .distinctBy { it.userId.ifBlank { it.ign.lowercase() } }
            .sortedByDescending { it.role.equals("LEADER", ignoreCase = true) }

        dao.reconcileTeamMembers(cleanTeamId, deduplicated)
    }

    /**
     * Resolves an authoritative remote team for [user] without recreating teams that were deleted on Supabase
     * unless [allowCreateRemote] is explicitly true (e.g., during explicit team creation).
     */
    internal suspend fun ensureAuthoritativeTeamForUser(
        preferredTeamId: String,
        user: UserEntity,
        allowCreateRemote: Boolean = false
    ): String? {
        val localTeam = if (preferredTeamId.isNotBlank()) {
            dao.getTeamByIdOnce(preferredTeamId)
        } else {
            dao.getTeamsByLeaderOnce(user.id).firstOrNull()
        }
        val teamName = localTeam?.name?.takeIf { it.isNotBlank() }
            ?: user.teamName.takeIf { it.isNotBlank() }
            ?: "${user.freeFireIgn.ifBlank { user.username.ifBlank { "Player" } }} Squad"
        val teamTag = localTeam?.tag?.takeIf { it.isNotBlank() } ?: "RV"
        val candidateId = localTeam?.id?.takeIf { it.isNotBlank() }
            ?: preferredTeamId.takeIf { it.isNotBlank() }
            ?: ""

        val remoteTeamRes = remote.ensureRemoteTeamAndMembership(
            preferredTeamId = candidateId,
            name = teamName,
            tag = teamTag,
            leaderUserId = user.id,
            allowCreateIfMissing = allowCreateRemote
        )

        if (remoteTeamRes.isSuccess) {
            val remoteTeam = remoteTeamRes.getOrNull()
            if (remoteTeam == null) {
                // Team does not exist on Supabase (was deleted or never created) and allowCreateRemote is false.
                // Clean up stale local leader teams so deleted teams are never recreated from local cache.
                dao.deleteTeamsAndMembersByLeader(user.id)
                val membershipsRes = remote.fetchUserTeamMembershipsResult(user.id)
                if (membershipsRes.isSuccess) {
                    val remoteMemberships = membershipsRes.getOrThrow()
                    if (remoteMemberships.isEmpty() && user.teamName.isNotBlank()) {
                        val clearedUser = user.copy(teamName = "")
                        dao.updateUser(clearedUser)
                        remote.updateUserProfile(
                            userId = user.id,
                            ign = user.freeFireIgn,
                            uid = user.freeFireUid,
                            mode = user.preferredMode,
                            teamName = ""
                        )
                    }
                } else {
                    Log.w(tag, "Membership lookup failed during team reconciliation; preserving existing team info for ${user.id}: ${membershipsRes.exceptionOrNull()?.message}")
                }
                return null
            }

            val leaderIgn = if (remoteTeam.leaderUserId == user.id) {
                user.freeFireIgn
            } else {
                dao.getTeamByIdOnce(remoteTeam.id)?.leaderIgn.orEmpty()
            }
            val authoritativeTeam = TeamEntity(
                id = remoteTeam.id,
                name = remoteTeam.name,
                tag = remoteTeam.tag,
                leaderUserId = remoteTeam.leaderUserId,
                leaderIgn = leaderIgn
            )
            if (remoteTeam.leaderUserId == user.id) {
                dao.reconcileLeaderTeamId(user.id, authoritativeTeam)
            } else {
                dao.insertTeam(authoritativeTeam)
            }
            syncTeamMembersFromRemote(remoteTeam.id, if (remoteTeam.leaderUserId == user.id) user else null)
            return remoteTeam.id
        } else {
            // Network/session error: do not create anything remotely; fall back ONLY if user is verified leader or member locally
            val fallbackTeamId = localTeam?.id ?: preferredTeamId.takeIf { it.isNotBlank() } ?: return null
            return if (isUserAuthorizedForTeamChannel(fallbackTeamId, user)) fallbackTeamId else null
        }
    }

    suspend fun isUserAuthorizedForTeamChannel(teamId: String, user: UserEntity?): Boolean {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank() || user == null || user.id.isBlank()) return false
        val localTeam = dao.getTeamByIdOnce(cleanTeamId)
        if (localTeam != null && localTeam.leaderUserId == user.id) return true
        val members = dao.getTeamMembersOnce(cleanTeamId)
        return members.any { it.userId == user.id }
    }

    suspend fun syncUserData(userId: String) {
        try {
            val existingUser = dao.getUserById(userId) ?: _sessionUser.value?.takeIf { it.id == userId }
            val remoteProfile = remote.getUserProfile(userId)
            var currentEntity = if (remoteProfile != null) {
                val rawEnt = remoteProfile.toEntity(isLoggedIn = true)
                val ent = if (rawEnt.mobileNumber.isBlank() && !existingUser?.mobileNumber.isNullOrBlank()) {
                    runCatching {
                        remote.updateUserProfile(
                            userId = userId,
                            ign = rawEnt.freeFireIgn,
                            uid = rawEnt.freeFireUid,
                            mode = rawEnt.preferredMode,
                            teamName = rawEnt.teamName,
                            mobileNumber = existingUser!!.mobileNumber
                        )
                    }
                    rawEnt.copy(mobileNumber = existingUser!!.mobileNumber)
                } else {
                    rawEnt
                }
                if (_sessionUser.value?.id == userId) {
                    _sessionUser.value = ent
                }
                dao.updateUser(ent)
                ent
            } else {
                existingUser
            }

            // Reconcile user's team state against authoritative Supabase teams & memberships
            // NEVER auto-recreate a team that was deleted on Supabase merely because local data has a teamName.
            if (currentEntity != null) {
                val leaderTeamsRes = remote.fetchTeamsByLeaderResult(userId)
                val membershipsRes = remote.fetchUserTeamMembershipsResult(userId)

                if (leaderTeamsRes.isSuccess) {
                    val remoteLeaderTeams = leaderTeamsRes.getOrThrow()
                    if (remoteLeaderTeams.isNotEmpty()) {
                        for (leaderTeamDto in remoteLeaderTeams) {
                            val authoritativeEntity = leaderTeamDto.toEntity(leaderIgn = currentEntity.freeFireIgn)
                            dao.insertTeam(authoritativeEntity)
                            if (leaderTeamDto.logoUrl.isNotBlank()) {
                                com.example.data.remote.SupabaseConfig.registerTeamLogo(
                                    leaderTeamDto.id,
                                    leaderTeamDto.name,
                                    leaderTeamDto.logoUrl
                                )
                            }
                            syncTeamMembersFromRemote(leaderTeamDto.id, currentEntity)
                            val remoteMessages = remote.getChatMessages("TEAM", leaderTeamDto.id)
                            if (remoteMessages.isNotEmpty()) {
                                reconcileAndInsertChatMessages(remoteMessages.map { it.toEntity() })
                            }
                        }
                        val primaryTeam = remoteLeaderTeams.first()
                        if (currentEntity.teamName != primaryTeam.name) {
                            currentEntity = currentEntity.copy(teamName = primaryTeam.name)
                            dao.updateUser(currentEntity)
                        }
                    } else {
                        // User leads NO team on Supabase — remove any stale local leader teams for this user
                        dao.deleteTeamsAndMembersByLeader(userId)

                        if (membershipsRes.isSuccess) {
                            val remoteMemberships = membershipsRes.getOrThrow()
                            if (remoteMemberships.isEmpty()) {
                                // User neither leads nor belongs to any team on Supabase.
                                // Clear stale team_name so deleted teams do not reappear or get recreated.
                                if (currentEntity.teamName.isNotBlank()) {
                                    currentEntity = currentEntity.copy(teamName = "")
                                    dao.updateUser(currentEntity)
                                    remote.updateUserProfile(
                                        userId = userId,
                                        ign = currentEntity.freeFireIgn,
                                        uid = currentEntity.freeFireUid,
                                        mode = currentEntity.preferredMode,
                                        teamName = ""
                                    )
                                }
                            } else {
                                // Preserve valid existing team memberships where user is a squad member
                                var resolvedMemberTeamName: String? = null
                                for (membership in remoteMemberships) {
                                    val memberTeamDto = remote.fetchTeamByIdResult(membership.teamId).getOrNull()
                                    if (memberTeamDto != null) {
                                        val leaderProfile = remote.fetchPublicPlayerProfilesByIds(listOf(memberTeamDto.leaderUserId))
                                            .getOrDefault(emptyMap())[memberTeamDto.leaderUserId]
                                        dao.insertTeam(
                                            memberTeamDto.toEntity(
                                                leaderIgn = leaderProfile?.freeFireIgn.orEmpty()
                                            )
                                        )
                                        syncTeamMembersFromRemote(memberTeamDto.id, null)
                                        val remoteMessages = remote.getChatMessages("TEAM", memberTeamDto.id)
                                        if (remoteMessages.isNotEmpty()) {
                                            reconcileAndInsertChatMessages(remoteMessages.map { it.toEntity() })
                                        }
                                        if (resolvedMemberTeamName == null) {
                                            resolvedMemberTeamName = memberTeamDto.name
                                        }
                                    }
                                }
                                if (resolvedMemberTeamName != null && currentEntity.teamName != resolvedMemberTeamName) {
                                    currentEntity = currentEntity.copy(teamName = resolvedMemberTeamName)
                                    dao.updateUser(currentEntity)
                                }
                            }
                        }
                    }
                }
            }

            syncWalletSettings()
            runCatching { syncChatReadReceipts(userId) }

            val account = remote.getWalletAccount(userId)
            if (account != null) {
                dao.insertWalletAccount(account.toEntity())
            }

            val ledgerRes = remote.fetchWalletLedgerResult(userId)
            if (ledgerRes.isSuccess) {
                dao.reconcileUserLedger(userId, ledgerRes.getOrThrow().map { it.toEntity() })
            }

            val regsRes = remote.fetchRegistrationsResult(userId = userId)
            if (regsRes.isSuccess) {
                dao.reconcileUserRegistrations(userId, regsRes.getOrThrow().map { it.toEntity() })
            }

            val isAdmin = isAuthorizedAdminRole(currentEntity?.role)
            if (isAdmin) {
                syncAdminFinancialData(currentEntity)
            } else {
                // Non-admin user: purge any non-owned records and reconcile only the user's own records
                dao.purgeNonOwnedUserRecords(userId)

                val fullName = currentEntity?.fullName.orEmpty()
                val ign = currentEntity?.freeFireIgn.orEmpty()
                val tournamentNamesById = dao.getAllTournamentsOnce().associate { it.id to it.name }

                val depositsRes = remote.fetchWalletDepositsResult(userId = userId)
                if (depositsRes.isSuccess) {
                    dao.reconcileUserDeposits(
                        userId,
                        depositsRes.getOrThrow().map { it.toEntity(userFullName = fullName, userIgn = ign) }
                    )
                }

                val withdrawalsRes = remote.fetchWalletWithdrawalsResult(userId = userId)
                if (withdrawalsRes.isSuccess) {
                    dao.reconcileUserWithdrawals(
                        userId,
                        withdrawalsRes.getOrThrow().map { it.toEntity(userFullName = fullName, userIgn = ign) }
                    )
                }

                val refundsRes = remote.fetchRefundRequestsResult(userId = userId)
                if (refundsRes.isSuccess) {
                    dao.reconcileUserRefundRequests(
                        userId,
                        refundsRes.getOrThrow().map { rDto ->
                            val tName = rDto.tournamentId?.let { tournamentNamesById[it] } ?: "Tournament"
                            rDto.toEntity(tournamentName = tName)
                        }
                    )
                }

                val ticketsRes = remote.fetchSupportTicketsResult(userId = userId)
                if (ticketsRes.isSuccess) {
                    dao.reconcileUserTickets(
                        userId,
                        ticketsRes.getOrThrow().map { it.toEntity(userName = fullName.ifBlank { "Player" }) }
                    )
                }
            }

            // Sync user notifications & friend requests & team join requests & ranked progression
            syncUserNotifications(userId)
            runCatching { syncFriendRequests(userId) }
            runCatching { syncSquadRecruitmentData(userId) }
            runCatching { syncChampionships() }
            runCatching { syncMatchModesConfig() }
            runCatching { syncRankedAndMissionsData() }

            // Ensure FCM device token is registered once authenticated session is active
            com.example.data.remote.SupabaseClientProvider.getApplicationContext()?.let { appCtx ->
                syncDeviceTokenWithBackend(appCtx)
            }
        } catch (e: Exception) {
            Log.w(tag, "Sync user data failed for $userId: ${e.message}")
        }
    }

    /**
     * Loads and reconciles pending and historical deposits, withdrawals, refund requests, and support tickets
     * that an authorized admin is permitted to review under Supabase RLS (`public.is_admin()`).
     */
    suspend fun syncAdminFinancialData(adminUser: UserEntity? = null): Result<Unit> {
        if (!remote.hasActiveSession()) {
            return Result.failure(Exception("Authentication session required for admin review sync."))
        }
        return try {
            val verifiedUser = adminUser ?: remote.restoreSession()?.let { dto ->
                val ent = dto.toEntity(isLoggedIn = true)
                dao.insertUser(ent)
                ent
            }
            if (verifiedUser == null || !isAuthorizedAdminRole(verifiedUser.role)) {
                if (verifiedUser != null) {
                    dao.purgeNonOwnedUserRecords(verifiedUser.id)
                }
                return Result.failure(Exception("Unauthorized: Admin privileges required to load payment review queues."))
            }

            val depositsRes = remote.fetchAdminReviewDepositsResult()
            val withdrawalsRes = remote.fetchAdminReviewWithdrawalsResult()
            val refundsRes = remote.fetchRefundRequestsResult(userId = null)
            val ticketsRes = remote.fetchSupportTicketsResult(userId = null)

            if (depositsRes.isFailure && withdrawalsRes.isFailure) {
                val err = depositsRes.exceptionOrNull()
                    ?: withdrawalsRes.exceptionOrNull()
                    ?: Exception("Failed to load admin financial queues from server.")
                return Result.failure(err)
            }

            val referencedUserIds = buildSet {
                depositsRes.getOrNull()?.forEach { add(it.userId) }
                withdrawalsRes.getOrNull()?.forEach { add(it.userId) }
                ticketsRes.getOrNull()?.forEach { add(it.userId) }
            }
            val usersById = remote.fetchUsersByIds(referencedUserIds).getOrDefault(emptyMap())
            val tournamentNamesById = dao.getAllTournamentsOnce().associate { it.id to it.name }

            if (depositsRes.isSuccess) {
                val depositEntities = depositsRes.getOrThrow().map { dto ->
                    val u = usersById[dto.userId] ?: dao.getUserById(dto.userId)?.let { local ->
                        com.example.data.remote.dto.UserDto(
                            id = local.id,
                            email = local.email,
                            fullName = local.fullName,
                            freeFireIgn = local.freeFireIgn
                        )
                    }
                    dto.toEntity(
                        userFullName = u?.fullName?.takeIf { it.isNotBlank() } ?: "Player",
                        userIgn = u?.freeFireIgn?.takeIf { it.isNotBlank() }.orEmpty()
                    )
                }
                dao.reconcileAllDeposits(depositEntities)
            }

            if (withdrawalsRes.isSuccess) {
                val withdrawalEntities = withdrawalsRes.getOrThrow().map { dto ->
                    val u = usersById[dto.userId] ?: dao.getUserById(dto.userId)?.let { local ->
                        com.example.data.remote.dto.UserDto(
                            id = local.id,
                            email = local.email,
                            fullName = local.fullName,
                            freeFireIgn = local.freeFireIgn
                        )
                    }
                    dto.toEntity(
                        userFullName = u?.fullName?.takeIf { it.isNotBlank() } ?: "Player",
                        userIgn = u?.freeFireIgn?.takeIf { it.isNotBlank() }.orEmpty()
                    )
                }
                dao.reconcileAllWithdrawals(withdrawalEntities)
            }

            if (refundsRes.isSuccess) {
                val refundEntities = refundsRes.getOrThrow().map { dto ->
                    val tName = dto.tournamentId?.let { tournamentNamesById[it] } ?: "Tournament"
                    dto.toEntity(tournamentName = tName)
                }
                dao.reconcileAllRefundRequests(refundEntities)
            }

            if (ticketsRes.isSuccess) {
                val ticketEntities = ticketsRes.getOrThrow().map { dto ->
                    val u = usersById[dto.userId]
                    val name = u?.fullName?.takeIf { it.isNotBlank() }
                        ?: u?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: dao.getUserById(dto.userId)?.fullName?.takeIf { it.isNotBlank() }
                        ?: "Player"
                    dto.toEntity(userName = name)
                }
                dao.reconcileAllTickets(ticketEntities)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Sync admin financial data failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun syncAdminDepositsAndWithdrawals(): Result<Unit> = syncAdminFinancialData()

    suspend fun syncAdminTickets() {
        syncAdminFinancialData()
    }

    // ========================================================================
    // TOURNAMENT REGISTRATION (Enforces Server Entry Fee Deduction via RPC)
    // ========================================================================

    suspend fun registerForTournament(
        tournamentId: String,
        user: UserEntity,
        playerIgn: String,
        playerUid: String,
        teamName: String,
        teammateList: String,
        paymentMethod: String
    ): Result<RegistrationEntity> {
        ensureCurrentUserNotRestricted("join tournaments").onFailure { return Result.failure(it) }
        val resolvedTourId = resolveTournamentId(tournamentId)
        val existingReg = dao.getRegistration(resolvedTourId, user.id)
        if (existingReg != null) {
            return Result.success(existingReg)
        }

        val idempotencyKey = "idemp_reg_${resolvedTourId}_${user.id}_${System.currentTimeMillis()}"
        val res = remote.deductTournamentEntryFee(
            tournamentId = resolvedTourId,
            playerIgn = playerIgn,
            playerUid = playerUid,
            teamName = teamName,
            contactPhone = teammateList,
            idempotencyKey = idempotencyKey
        )

        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Tournament registration failed."))
        }

        val resObj = res.getOrThrow()
        val tour = dao.getTournamentByIdOnce(resolvedTourId)

        val regId = resObj["registration_id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
        val slotNumber = resObj["slot_number"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1
        val feePaidAc = resObj["entry_fee_ac"]?.jsonPrimitive?.content?.toDoubleOrNull()
            ?: resObj["entry_fee_paid"]?.jsonPrimitive?.content?.toDoubleOrNull()
            ?: (tour?.entryFee ?: 0.0)

        val regEntity = RegistrationEntity(
            id = regId,
            tournamentId = resolvedTourId,
            userId = user.id,
            playerIgn = playerIgn,
            playerUid = playerUid,
            teamName = teamName.ifEmpty { "Squad $playerIgn" },
            teammateIgnList = teammateList,
            entryFeePaid = feePaidAc,
            paymentStatus = if (feePaidAc > 0) "COMPLETED" else "FREE",
            transactionRef = regId.take(8),
            registeredAt = System.currentTimeMillis(),
            status = "CONFIRMED",
            slotNumber = slotNumber
        )
        dao.insertRegistration(regEntity)

        // Refresh remote user wallet & profile into Room cache
        syncUserData(user.id)
        val updatedUser = remote.getUserProfile(user.id)
        if (updatedUser != null) {
            dao.insertUser(updatedUser.toEntity(isLoggedIn = true))
        }

        return Result.success(regEntity)
    }

    suspend fun getTournamentRoomAccess(tournamentId: String): Result<Pair<String, String>> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        if (!remote.hasActiveSession()) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(Exception("Authentication session required to view room credentials."))
        }
        val currentUser = dao.getCurrentUserOnce()
        if (currentUser == null) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(Exception("Please sign in to view room credentials."))
        }

        val isAdmin = isAuthorizedAdminRole(currentUser.role)
        if (!isAdmin) {
            var localReg = dao.getRegistration(resolvedTourId, currentUser.id)
            if (localReg == null || !localReg.status.equals("CONFIRMED", ignoreCase = true)) {
                val remoteRegsRes = remote.fetchRegistrationsResult(
                    tournamentId = resolvedTourId,
                    userId = currentUser.id
                )
                if (remoteRegsRes.isSuccess) {
                    remoteRegsRes.getOrThrow().forEach { dto ->
                        dao.insertRegistration(dto.toEntity())
                    }
                    localReg = dao.getRegistration(resolvedTourId, currentUser.id)
                }
            }
            if (localReg == null || !localReg.status.equals("CONFIRMED", ignoreCase = true)) {
                dao.clearTournamentRoomCredentials(resolvedTourId)
                dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
                return Result.failure(Exception("Only confirmed registered players can view room credentials."))
            }
        }

        val res = remote.getTournamentRoomAccess(resolvedTourId)
        if (res.isFailure) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(res.exceptionOrNull() ?: Exception("Room credentials not accessible"))
        }

        val obj = res.getOrThrow()
        val authorized = obj["authorized"]?.jsonPrimitive?.booleanOrNull
        val status = obj["status"]?.jsonPrimitive?.contentOrNull
        if (authorized == false || status.equals("error", ignoreCase = true)) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            val errMsg = obj["message"]?.jsonPrimitive?.contentOrNull
                ?: "Only confirmed registered players can view room credentials."
            return Result.failure(Exception(errMsg))
        }

        val roomReleased = obj["room_released"]?.jsonPrimitive?.booleanOrNull ?: true
        if (!roomReleased && !isAdmin) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(Exception("Room credentials have not been released yet."))
        }

        val roomId = obj["room_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val roomPassword = obj["room_password"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (roomId.isBlank()) {
            return Result.failure(Exception("Room credentials have not been published yet."))
        }

        val tour = dao.getTournamentByIdOnce(resolvedTourId)
        val serverOrgId = obj["organizer_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        if (tour != null) {
            dao.updateTournament(
                tour.copy(
                    roomId = roomId,
                    roomPassword = roomPassword,
                    roomReleased = true,
                    organizerId = serverOrgId ?: tour.organizerId
                )
            )
        }
        syncMatchesFromRoomAccessPayload(obj, roomReleased = true)
        return Result.success(Pair(roomId, roomPassword))
    }

    private suspend fun syncMatchesFromRoomAccessPayload(obj: kotlinx.serialization.json.JsonObject, roomReleased: Boolean) {
        val matchesElement = obj["matches"] ?: return
        val matchesArray = runCatching { matchesElement.jsonArray }.getOrNull() ?: return
        for (elem in matchesArray) {
            val matchObj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val mId = matchObj["match_id"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: matchObj["id"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: continue
            if (mId.isEmpty()) continue
            val mRoomId = matchObj["room_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val mRoomPass = matchObj["room_password"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val mStatus = matchObj["status"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val isPublished = roomReleased && mRoomId.isNotEmpty()
            val localStatus = when {
                mStatus.equals("READY", ignoreCase = true) -> "READY"
                mRoomId.isNotEmpty() -> "READY"
                else -> "PENDING"
            }
            runCatching {
                dao.updateMatchRoom(
                    matchId = mId,
                    roomId = mRoomId.ifEmpty { null },
                    roomPassword = mRoomPass.ifEmpty { null },
                    isPublished = isPublished,
                    status = localStatus
                )
            }
        }
    }

    /**
     * Retrieves existing room credentials for the Custom Room Management modal via the
     * server-side `get_tournament_room_access` RPC. Restricted to authenticated ADMIN or the
     * owning ORGANIZER of the tournament and never falls back to direct table reads.
     */
    suspend fun getRoomCredentialsForManagement(tournamentId: String): Result<Triple<String, String, Boolean>> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        if (!remote.hasActiveSession()) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(Exception("Authentication session required to manage room credentials."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedOrganizerOrAdmin(currentUser)) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(Exception("Unauthorized: Admin or Organizer privileges required to manage room credentials."))
        }

        val isAdmin = isAuthorizedAdmin(currentUser)
        val localTour = dao.getTournamentByIdOnce(resolvedTourId)
        val isVerifiedLocalOwner = !currentUser?.id.isNullOrBlank() && localTour?.organizerId == currentUser?.id

        if (!canUserManageTournament(currentUser, localTour)) {
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(
                Exception("Unauthorized: Organizers can only manage room credentials for their own assigned tournaments.")
            )
        }

        val res = remote.getTournamentRoomAccess(resolvedTourId)
        if (res.isFailure) {
            val errMsgRaw = res.exceptionOrNull()?.message.orEmpty()
            val isExplicitOwnershipDenial = errMsgRaw.contains("assigned Tournament Organizer", ignoreCase = true) ||
                errMsgRaw.contains("their own", ignoreCase = true)
            if (isExplicitOwnershipDenial) {
                dao.clearTournamentRoomCredentials(resolvedTourId)
                dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
                return Result.failure(Exception(errMsgRaw))
            }
            if (!isAdmin && isVerifiedLocalOwner && !localTour?.roomId.isNullOrBlank()) {
                return Result.success(
                    Triple(
                        localTour!!.roomId.orEmpty(),
                        localTour.roomPassword.orEmpty(),
                        localTour.roomReleased
                    )
                )
            }
            if (!isAdmin && !isVerifiedLocalOwner) {
                dao.clearTournamentRoomCredentials(resolvedTourId)
                dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            }
            val fallbackMsg = if (isAdmin) {
                errMsgRaw.ifBlank { "Room credentials not accessible for management." }
            } else {
                "Server-side room credential prefill is restricted to Admins or the assigned Tournament Organizer until organizer RPC authorization is enabled. Enter new credentials below to update."
            }
            return Result.failure(Exception(fallbackMsg))
        }

        val obj = res.getOrThrow()
        val authorized = obj["authorized"]?.jsonPrimitive?.booleanOrNull
        val status = obj["status"]?.jsonPrimitive?.contentOrNull
        val canManageServer = obj["can_manage"]?.jsonPrimitive?.booleanOrNull
        val serverOrgId = obj["organizer_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

        if (authorized == false || status.equals("error", ignoreCase = true)) {
            val serverMsg = obj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val isExplicitOwnershipDenial = canManageServer == false && serverOrgId != null && serverOrgId != currentUser?.id ||
                serverMsg.contains("assigned Tournament Organizer", ignoreCase = true) ||
                serverMsg.contains("their own", ignoreCase = true)
            if (isExplicitOwnershipDenial) {
                if (localTour != null && serverOrgId != null) {
                    dao.updateTournament(
                        localTour.copy(
                            roomId = null,
                            roomPassword = null,
                            organizerId = serverOrgId
                        )
                    )
                } else {
                    dao.clearTournamentRoomCredentials(resolvedTourId)
                }
                dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
                return Result.failure(
                    Exception(
                        serverMsg.ifBlank {
                            "Unauthorized: Organizers can only manage room credentials for their own assigned tournaments."
                        }
                    )
                )
            }
            if (!isAdmin && isVerifiedLocalOwner && !localTour?.roomId.isNullOrBlank()) {
                return Result.success(
                    Triple(
                        localTour!!.roomId.orEmpty(),
                        localTour.roomPassword.orEmpty(),
                        localTour.roomReleased
                    )
                )
            }
            if (!isAdmin && !isVerifiedLocalOwner) {
                dao.clearTournamentRoomCredentials(resolvedTourId)
                dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            }
            val errMsg = if (isAdmin) {
                serverMsg.ifBlank { "Unauthorized to view room credentials for management." }
            } else {
                "Server-side room credential prefill is restricted to Admins or the assigned Tournament Organizer until organizer RPC authorization is enabled. Enter new credentials below to update."
            }
            return Result.failure(Exception(errMsg))
        }

        if (!isAdmin && (canManageServer == false || (serverOrgId != null && serverOrgId != currentUser?.id))) {
            if (localTour != null && serverOrgId != null) {
                dao.updateTournament(
                    localTour.copy(
                        roomId = null,
                        roomPassword = null,
                        organizerId = serverOrgId
                    )
                )
            } else {
                dao.clearTournamentRoomCredentials(resolvedTourId)
            }
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            return Result.failure(
                Exception("Unauthorized: Organizers can only manage room credentials for their own assigned tournaments.")
            )
        }

        val roomId = obj["room_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val roomPassword = obj["room_password"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val roomReleased = obj["room_released"]?.jsonPrimitive?.booleanOrNull ?: false

        if (localTour != null) {
            dao.updateTournament(
                localTour.copy(
                    roomId = roomId.ifEmpty { null },
                    roomPassword = roomPassword.ifEmpty { null },
                    roomReleased = roomReleased,
                    organizerId = serverOrgId ?: localTour.organizerId
                )
            )
        }
        syncMatchesFromRoomAccessPayload(obj, roomReleased = roomReleased)
        return Result.success(Triple(roomId, roomPassword, roomReleased))
    }

    // ========================================================================
    // WALLET OPERATIONS VIA OFFICIAL POSTGRESQL RPCs
    // ========================================================================

    suspend fun submitManualUpiDeposit(
        userId: String,
        amountInr: Int,
        utrNumber: String,
        payerUpiId: String = "",
        screenshotUri: String? = null
    ): Result<WalletDepositEntity> {
        ensureCurrentUserNotRestricted("submit wallet deposits").onFailure { return Result.failure(it) }
        val cleanUtr = utrNumber.trim()
        if (cleanUtr.length < 8) {
            return Result.failure(Exception("Please enter a valid 12-digit UPI reference (UTR) number."))
        }

        val idempotencyKey = "idemp_dep_$cleanUtr"
        val res = remote.submitManualDeposit(
            amountInr = amountInr,
            utrNumber = cleanUtr,
            payerUpiId = payerUpiId,
            screenshotUri = screenshotUri,
            idempotencyKey = idempotencyKey
        )

        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Deposit submission failed."))
        }

        val resObj = res.getOrThrow()
        val depId = resObj["deposit_id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
        val activeRate = (dao.getWalletSettingsOnce()?.conversionRate ?: 1).coerceAtLeast(1)
        val coinAmount = resObj["coin_amount"]?.jsonPrimitive?.content?.toIntOrNull() ?: (amountInr * activeRate)

        val user = dao.getUserById(userId)
        val deposit = WalletDepositEntity(
            id = depId,
            userId = userId,
            userFullName = user?.fullName ?: "",
            userIgn = user?.freeFireIgn ?: "",
            amountInrPaise = amountInr * 100L,
            coinAmount = coinAmount,
            conversionRateSnapshot = activeRate,
            paymentProvider = "MANUAL_UPI",
            providerOrderId = "",
            idempotencyKey = idempotencyKey,
            status = "PENDING",
            utrNumber = cleanUtr,
            payerUpiId = payerUpiId,
            paymentTime = System.currentTimeMillis(),
            screenshotUri = screenshotUri,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        dao.insertDeposit(deposit)
        return Result.success(deposit)
    }

    suspend fun approveDeposit(depositId: String, adminId: String): Result<Pair<WalletDepositEntity, WalletLedgerEntity>> {
        val opKey = "dep_$depositId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Deposit action is already in progress."))
        }
        try {
            val existingDep = dao.getDepositById(depositId)
            if (existingDep != null && existingDep.status != "PENDING") {
                return Result.failure(Exception("Deposit is already ${existingDep.status}."))
            }
            val res = remote.adminApproveDeposit(depositId)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: Exception("Deposit approval failed."))
            }

            val deposit = dao.getDepositById(depositId)
            val updatedDeposit = deposit?.copy(
                status = "APPROVED",
                reviewedBy = adminId,
                reviewedAt = System.currentTimeMillis()
            ) ?: WalletDepositEntity(
                id = depositId,
                userId = "",
                amountInrPaise = 0,
                coinAmount = 0,
                idempotencyKey = depositId,
                status = "APPROVED"
            )
            dao.updateDeposit(updatedDeposit)

            val ledgerTx = WalletLedgerEntity(
                id = "tx_cr_" + UUID.randomUUID().toString().take(10),
                userId = updatedDeposit.userId,
                walletAccountId = "",
                transactionType = "DEPOSIT_COIN_CREDIT",
                direction = "CREDIT",
                amount = updatedDeposit.coinAmount,
                currencyCode = "AC",
                status = "COMPLETED",
                idempotencyKey = updatedDeposit.idempotencyKey,
                referenceType = "DEPOSIT",
                referenceId = depositId,
                description = "Manual UPI Deposit Approved (+${updatedDeposit.coinAmount} AC)",
                createdAt = System.currentTimeMillis()
            )
            dao.insertLedgerTransaction(ledgerTx)

            if (updatedDeposit.userId.isNotEmpty()) {
                syncUserData(updatedDeposit.userId)
            }
            syncAdminDepositsAndWithdrawals()

            return Result.success(Pair(updatedDeposit, ledgerTx))
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun rejectDeposit(depositId: String, adminId: String, reason: String): Result<WalletDepositEntity> {
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return Result.failure(Exception("Please provide a rejection reason."))
        }
        val opKey = "dep_$depositId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Deposit action is already in progress."))
        }
        try {
            val existingDep = dao.getDepositById(depositId)
            if (existingDep != null && existingDep.status != "PENDING") {
                return Result.failure(Exception("Deposit is already ${existingDep.status}."))
            }
            val res = remote.adminRejectDeposit(depositId, cleanReason)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: Exception("Deposit rejection failed."))
            }
            val deposit = dao.getDepositById(depositId)
            val updated = deposit?.copy(
                status = "REJECTED",
                rejectionReason = cleanReason,
                reviewedBy = adminId,
                reviewedAt = System.currentTimeMillis()
            ) ?: WalletDepositEntity(
                id = depositId,
                userId = "",
                amountInrPaise = 0,
                coinAmount = 0,
                idempotencyKey = depositId,
                status = "REJECTED"
            )
            dao.updateDeposit(updated)
            if (updated.userId.isNotEmpty()) {
                syncUserData(updated.userId)
            }
            syncAdminDepositsAndWithdrawals()
            return Result.success(updated)
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun submitWithdrawalRequest(
        userId: String,
        amountAc: Int,
        receivingUpiId: String
    ): Result<WalletWithdrawalEntity> {
        ensureCurrentUserNotRestricted("request withdrawals").onFailure { return Result.failure(it) }
        val cleanUpi = receivingUpiId.trim()
        val idempotencyKey = "idemp_wth_${userId}_${System.currentTimeMillis()}"
        val res = remote.requestWithdrawal(
            amountAc = amountAc,
            receivingUpiId = cleanUpi,
            idempotencyKey = idempotencyKey
        )
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Withdrawal request failed."))
        }

        val resObj = res.getOrThrow()
        val wthId = resObj["withdrawal_id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
        val user = dao.getUserById(userId)
        val activeRate = (dao.getWalletSettingsOnce()?.conversionRate ?: 1).coerceAtLeast(1)

        val withdrawal = WalletWithdrawalEntity(
            id = wthId,
            userId = userId,
            userFullName = user?.fullName ?: "Player",
            userIgn = user?.freeFireIgn ?: "",
            coinAmount = amountAc,
            amountInr = (amountAc.toDouble() / activeRate.toDouble()),
            receivingUpiId = cleanUpi,
            status = "PENDING",
            idempotencyKey = idempotencyKey,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        dao.insertWithdrawal(withdrawal)

        syncUserData(userId)
        return Result.success(withdrawal)
    }

    suspend fun markWithdrawalProcessing(withdrawalId: String, adminId: String): Result<WalletWithdrawalEntity> {
        val opKey = "wth_$withdrawalId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Withdrawal action is already in progress."))
        }
        try {
            val wth = dao.getWithdrawalById(withdrawalId)
                ?: return Result.failure(Exception("Withdrawal '$withdrawalId' not found."))
            if (wth.status != "PENDING") {
                return Result.failure(Exception("Withdrawal is already ${wth.status} and cannot be marked PROCESSING."))
            }
            val remoteRes = remote.adminMarkWithdrawalProcessing(withdrawalId)
            if (remoteRes.isFailure) {
                return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to mark withdrawal as PROCESSING on server."))
            }
            val serverMsg = remoteRes.getOrNull()?.get("message")?.jsonPrimitive?.contentOrNull?.trim()
            if (!serverMsg.isNullOrBlank()) {
                lastFinancialServerMessages[withdrawalId] = serverMsg
            }
            val updated = wth.copy(
                status = "PROCESSING",
                reviewedBy = adminId,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateWithdrawal(updated)
            if (updated.userId.isNotEmpty()) {
                runCatching { syncUserData(updated.userId) }
            }
            runCatching { syncAdminDepositsAndWithdrawals() }
            return Result.success(updated)
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun approveAndCompleteWithdrawalPayout(
        withdrawalId: String,
        adminId: String,
        payoutReference: String
    ): Result<WalletWithdrawalEntity> {
        val cleanRef = payoutReference.trim()
        if (cleanRef.length < 4) {
            return Result.failure(Exception("Valid payout UTR / bank reference number (min 4 characters) is required."))
        }
        val opKey = "wth_$withdrawalId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Withdrawal action is already in progress."))
        }
        try {
            val existing = dao.getWithdrawalById(withdrawalId)
            if (existing != null && existing.status != "PENDING" && existing.status != "PROCESSING") {
                return Result.failure(Exception("Withdrawal is already ${existing.status} and cannot be completed again."))
            }
            val res = remote.adminCompleteWithdrawal(withdrawalId, cleanRef)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: Exception("Withdrawal completion failed."))
            }
            val serverMsg = res.getOrNull()?.get("message")?.jsonPrimitive?.contentOrNull?.trim()
            if (!serverMsg.isNullOrBlank()) {
                lastFinancialServerMessages[withdrawalId] = serverMsg
            }

            val wth = dao.getWithdrawalById(withdrawalId)
            val updated = wth?.copy(
                status = "COMPLETED",
                payoutReference = cleanRef,
                reviewedBy = adminId,
                reviewedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ) ?: WalletWithdrawalEntity(
                id = withdrawalId,
                userId = "",
                coinAmount = 0,
                amountInr = 0.0,
                receivingUpiId = "",
                status = "COMPLETED",
                payoutReference = cleanRef
            )
            dao.updateWithdrawal(updated)
            if (updated.userId.isNotEmpty()) {
                runCatching { syncUserData(updated.userId) }
            }
            runCatching { syncAdminDepositsAndWithdrawals() }
            return Result.success(updated)
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun rejectWithdrawal(
        withdrawalId: String,
        adminId: String,
        reason: String
    ): Result<WalletWithdrawalEntity> {
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return Result.failure(Exception("Please provide a rejection reason."))
        }
        val opKey = "wth_$withdrawalId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Withdrawal action is already in progress."))
        }
        try {
            val existing = dao.getWithdrawalById(withdrawalId)
            if (existing != null && existing.status != "PENDING" && existing.status != "PROCESSING") {
                return Result.failure(Exception("Withdrawal is already ${existing.status} and cannot be rejected."))
            }
            val res = remote.adminRejectWithdrawal(withdrawalId, cleanReason)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: Exception("Withdrawal rejection failed."))
            }
            val serverMsg = res.getOrNull()?.get("message")?.jsonPrimitive?.contentOrNull?.trim()
            if (!serverMsg.isNullOrBlank()) {
                lastFinancialServerMessages[withdrawalId] = serverMsg
            }

            val wth = dao.getWithdrawalById(withdrawalId)
            val updated = wth?.copy(
                status = "REJECTED",
                rejectionReason = cleanReason,
                reviewedBy = adminId,
                reviewedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ) ?: WalletWithdrawalEntity(
                id = withdrawalId,
                userId = "",
                coinAmount = 0,
                amountInr = 0.0,
                receivingUpiId = "",
                status = "REJECTED",
                rejectionReason = cleanReason
            )
            dao.updateWithdrawal(updated)
            if (!remote.hasActiveSession() && updated.userId.isNotEmpty() && updated.coinAmount > 0) {
                val walletAcc = dao.getWalletAccountOnce(updated.userId)
                if (walletAcc != null) {
                    dao.insertWalletAccount(
                        walletAcc.copy(
                            availableBalance = walletAcc.availableBalance + updated.coinAmount,
                            pendingBalance = maxOf(0, walletAcc.pendingBalance - updated.coinAmount),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                val u = dao.getUserById(updated.userId)
                if (u != null) {
                    val activeRate = (dao.getWalletSettingsOnce()?.conversionRate ?: 1).coerceAtLeast(1)
                    val restoreInr = if (updated.amountInr > 0.0) updated.amountInr else (updated.coinAmount.toDouble() / activeRate.toDouble())
                    dao.updateUser(u.copy(walletBalance = u.walletBalance + restoreInr))
                }
            }
            if (updated.userId.isNotEmpty()) {
                runCatching { syncUserData(updated.userId) }
            }
            runCatching { syncAdminDepositsAndWithdrawals() }
            return Result.success(updated)
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    // Deprecated compatibility wrappers (routed to manual UPI)
    suspend fun initiateDepositOrder(userId: String, amountInr: Int): Result<WalletDepositEntity> {
        return submitManualUpiDeposit(userId, amountInr, "MANUAL-" + System.currentTimeMillis())
    }

    suspend fun verifyAndCreditDeposit(
        orderId: String,
        paymentId: String,
        signature: String
    ): Result<Pair<WalletDepositEntity, WalletLedgerEntity>> {
        return approveDeposit(orderId, "admin_auto_verify")
    }

    suspend fun requestRefund(
        userId: String,
        tournamentId: String,
        tournamentName: String,
        registrationId: String,
        amountAc: Int,
        reason: String
    ): Result<RefundRequestEntity> {
        ensureCurrentUserNotRestricted("request refunds").onFailure { return Result.failure(it) }
        val res = remote.requestRefund(userId, tournamentId, registrationId, amountAc, reason)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Refund request failed."))
        }
        val refundReq = res.getOrThrow().toEntity(tournamentName)
        dao.insertRefundRequest(refundReq)
        return Result.success(refundReq)
    }

    suspend fun approveRefund(requestId: String, adminId: String): Result<Unit> {
        val res = remote.adminProcessRefundRequest(requestId, approve = true)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Refund approval failed."))
        }
        val req = dao.getRefundRequestById(requestId)
        if (req != null) {
            dao.updateRefundRequest(req.copy(status = "REFUNDED", reviewedBy = adminId))
            syncUserData(req.userId)
        }
        syncAdminFinancialData()
        return Result.success(Unit)
    }

    suspend fun updateWalletSettings(settings: WalletSettingsEntity): Result<Unit> {
        val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser != null && !isAuthorizedAdmin(activeUser)) {
            val refreshedUser = resolveAuthenticatedUserWithFreshRole()
            if (!isAuthorizedAdmin(refreshedUser)) {
                return Result.failure(
                    Exception("Unauthorized: Only an authorized Admin can update wallet and UPI QR settings.")
                )
            }
        }
        val rawQr = settings.adminUpiQrUrl.trim()
        if (rawQr.isNotBlank() && com.example.data.remote.SupabaseConfig.isLocalDeviceUri(rawQr)) {
            return Result.failure(
                Exception("Cannot save a local device URI as Admin QR Code. Please wait for the Supabase Storage upload to complete.")
            )
        }
        val normalizedQrUrl = if (rawQr.isBlank()) "" else com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(rawQr)
        if (normalizedQrUrl.isNotBlank() && !com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(normalizedQrUrl)) {
            return Result.failure(
                Exception("Admin QR Code URL must be a valid Supabase Storage URL or HTTPS link.")
            )
        }
        val cleanSupportEmail = settings.supportEmail.trim()
        if (cleanSupportEmail.isNotBlank() && !cleanSupportEmail.contains("@")) {
            return Result.failure(Exception("Support Email must be a valid email address."))
        }
        val socialUrls = listOf(
            "WhatsApp URL" to settings.whatsappUrl.trim(),
            "Telegram URL" to settings.telegramUrl.trim(),
            "Instagram URL" to settings.instagramUrl.trim(),
            "YouTube URL" to settings.youtubeUrl.trim()
        )
        for ((label, url) in socialUrls) {
            if (url.isNotBlank() && !com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(url)) {
                return Result.failure(Exception("$label must start with https:// or http://."))
            }
        }
        val normalizedSettings = settings.copy(
            adminUpiQrUrl = normalizedQrUrl,
            supportEmail = cleanSupportEmail,
            whatsappUrl = settings.whatsappUrl.trim(),
            telegramUrl = settings.telegramUrl.trim(),
            instagramUrl = settings.instagramUrl.trim(),
            youtubeUrl = settings.youtubeUrl.trim()
        )
        val dto = com.example.data.remote.dto.WalletSettingsDto(
            id = normalizedSettings.id,
            conversionRate = normalizedSettings.conversionRate,
            minDepositInr = normalizedSettings.minDepositInr,
            maxDepositInr = normalizedSettings.maxDepositInr,
            minWithdrawalAc = normalizedSettings.minWithdrawalAc,
            maxWithdrawalAc = normalizedSettings.maxWithdrawalAc,
            isDepositEnabled = normalizedSettings.isDepositEnabled,
            isWithdrawalEnabled = normalizedSettings.isWithdrawalEnabled,
            isCoinEntryEnabled = normalizedSettings.isCoinEntryEnabled,
            isRewardCreditEnabled = normalizedSettings.isRewardCreditEnabled,
            adminUpiId = normalizedSettings.adminUpiId,
            adminPayeeName = normalizedSettings.adminPayeeName,
            adminQrCodeUrl = normalizedQrUrl,
            depositInstructions = normalizedSettings.paymentInstructions,
            withdrawalInstructions = "Withdrawals are processed within 2-24 hours via UPI.",
            supportEmail = normalizedSettings.supportEmail,
            whatsappUrl = normalizedSettings.whatsappUrl,
            telegramUrl = normalizedSettings.telegramUrl,
            instagramUrl = normalizedSettings.instagramUrl,
            youtubeUrl = normalizedSettings.youtubeUrl
        )
        val remoteRes = remote.updateWalletSettings(dto)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update wallet settings on server.")
            )
        }
        val verifiedRemote = if (remote.hasActiveSession()) {
            runCatching { remote.getWalletSettings() }.getOrNull()
        } else {
            null
        }
        val persistedEntity = if (verifiedRemote != null &&
            verifiedRemote.adminUpiId == normalizedSettings.adminUpiId &&
            (normalizedQrUrl.isBlank() || verifiedRemote.adminQrCodeUrl.isNotBlank())
        ) {
            verifiedRemote.toEntity().copy(
                adminUpiQrUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
                    verifiedRemote.adminQrCodeUrl.ifBlank { normalizedQrUrl }
                ),
                supportEmail = normalizedSettings.supportEmail.ifBlank { verifiedRemote.supportEmail },
                whatsappUrl = normalizedSettings.whatsappUrl.ifBlank { verifiedRemote.whatsappUrl },
                telegramUrl = normalizedSettings.telegramUrl.ifBlank { verifiedRemote.telegramUrl },
                instagramUrl = normalizedSettings.instagramUrl.ifBlank { verifiedRemote.instagramUrl },
                youtubeUrl = normalizedSettings.youtubeUrl.ifBlank { verifiedRemote.youtubeUrl }
            )
        } else {
            normalizedSettings
        }
        dao.insertWalletSettings(persistedEntity)
        return Result.success(Unit)
    }

    // ========================================================================
    // TOURNAMENTS & MATCHES
    // ========================================================================

    private fun normalizeRemoteMatchStatus(localStatus: String): String = when (localStatus.uppercase()) {
        "LIVE", "ONGOING" -> "LIVE"
        "FINISHED", "COMPLETED" -> "FINISHED"
        "ABANDONED", "CANCELLED" -> "ABANDONED"
        "READY" -> "READY"
        else -> "PENDING"
    }

    suspend fun createTournamentWithMatches(
        tournament: TournamentEntity,
        matches: List<TournamentMatchEntity>
    ): Result<TournamentEntity> {
        if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(tournament.bannerUrl)) {
            return Result.failure(
                Exception("Tournament thumbnail upload did not complete. Please re-upload the thumbnail image or clear the local file URI before publishing.")
            )
        }
        val normalizedBannerUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
        if (normalizedBannerUrl.isNotBlank() && !com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(normalizedBannerUrl)) {
            return Result.failure(
                Exception("Tournament thumbnail must be a valid Supabase Storage URL or HTTPS link.")
            )
        }
        val resolvedTourId = resolveTournamentId(tournament.id)

        // Check completed idempotency map and local Room cache first so retries with the same request/tournament ID
        // return the existing tournament idempotently without issuing duplicate server writes.
        val alreadyCompleted = completedTournamentCreates[resolvedTourId] ?: dao.getTournamentByIdOnce(resolvedTourId)
        if (alreadyCompleted != null) {
            Log.w(tag, "Tournament $resolvedTourId already exists (idempotent request); returning existing tournament.")
            completedTournamentCreates[resolvedTourId] = alreadyCompleted
            return Result.success(alreadyCompleted)
        }

        if (!inFlightTournamentCreates.add(resolvedTourId)) {
            return Result.failure(Exception("Tournament creation is already in progress. Please wait."))
        }

        try {
            val existingLocal = completedTournamentCreates[resolvedTourId] ?: dao.getTournamentByIdOnce(resolvedTourId)
            if (existingLocal != null) {
                Log.w(tag, "Tournament $resolvedTourId already exists in local database; skipping duplicate creation.")
                completedTournamentCreates[resolvedTourId] = existingLocal
                return Result.success(existingLocal)
            }

            var currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            if (currentUser != null && !isAuthorizedOrganizerOrAdmin(currentUser)) {
                currentUser = resolveAuthenticatedUserWithFreshRole()
                if (!isAuthorizedOrganizerOrAdmin(currentUser)) {
                    return Result.failure(
                        Exception("Unauthorized: Only an authorized Admin or Organizer can host a tournament.")
                    )
                }
            }
            val candidateOrgUuid = currentUser?.id?.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }
                ?: tournament.organizerId.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }
            val normalizedDbGameMode = com.example.util.TournamentUtils.normalizeDatabaseGameMode(tournament.mode)
            val normalizedDbMatchType = com.example.util.TournamentUtils.normalizeDatabaseMatchType(
                rawMode = tournament.mode,
                rawFormat = tournament.format
            )
            val tDto = TournamentDto(
                id = resolvedTourId,
                title = tournament.name,
                gameMode = normalizedDbGameMode,
                map = tournament.mapName,
                matchType = normalizedDbMatchType,
                entryFeeAc = kotlin.math.round(tournament.entryFee).toInt(),
                prizePoolAc = kotlin.math.round(tournament.prizePool).toInt(),
                perKillAc = kotlin.math.round(tournament.rewardPerKill).toInt(),
                maxSlots = tournament.maxSlots,
                registeredSlots = tournament.registeredSlots,
                status = tournament.status,
                startTime = com.example.util.DateTimeUtils.formatIsoUTC(tournament.matchTimeMillis),
                roomId = tournament.roomId ?: "",
                roomPassword = tournament.roomPassword ?: "",
                roomReleased = tournament.roomReleased,
                rules = tournament.rules,
                bannerUrl = normalizedBannerUrl,
                rewardNotes = tournament.rewardNotes,
                organizerId = candidateOrgUuid
            )
            val mDtos = matches.distinctBy { it.matchNumber }.map { m ->
                val stableMatchId = m.id.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }
                    ?: java.util.UUID.nameUUIDFromBytes("${resolvedTourId}_match_${m.matchNumber}".toByteArray()).toString()
                TournamentMatchDto(
                    id = stableMatchId,
                    tournamentId = resolvedTourId,
                    matchNumber = m.matchNumber,
                    mapName = m.mapName,
                    status = normalizeRemoteMatchStatus(m.status),
                    roomId = m.roomId ?: "",
                    roomPassword = m.roomPassword ?: "",
                    startTime = com.example.util.DateTimeUtils.formatIsoUTC(m.startTimeMillis)
                )
            }
            val remoteRes = remote.createTournament(tDto, mDtos)
            if (remoteRes.isFailure) {
                val uploadedStoragePath = com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(normalizedBannerUrl)
                if (uploadedStoragePath.startsWith("tournament-banners/") || uploadedStoragePath.startsWith("tournament_banners/")) {
                    val otherRefs = dao.getAllTournamentsOnce().any {
                        it.id != resolvedTourId && it.bannerUrl == normalizedBannerUrl
                    }
                    if (!otherRefs) {
                        remote.deleteImageFromStorage(
                            bucketName = com.example.data.remote.SupabaseConfig.PUBLIC_ASSETS_BUCKET,
                            storagePath = uploadedStoragePath
                        )
                    }
                }
                return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to create tournament on server."))
            }
            val resolvedOrganizerId = currentUser?.id?.takeIf { it.isNotBlank() }
                ?: tournament.organizerId.takeIf { it.isNotBlank() }
                ?: "org_official"
            val resolvedOrganizerName = currentUser?.fullName?.takeIf { it.isNotBlank() }
                ?: tournament.organizerName.takeIf { it.isNotBlank() }
                ?: "Revora Official"
            val remoteDto = remoteRes.getOrThrow()
            val canonicalTourId = remoteDto.id.trim().ifBlank { resolvedTourId }
            val authoritativeBanner = com.example.data.remote.SupabaseConfig
                .normalizeStoragePublicUrl(remoteDto.bannerUrl.ifBlank { normalizedBannerUrl })
            val savedTournament = tournament.copy(
                id = canonicalTourId,
                bannerUrl = authoritativeBanner,
                organizerId = remoteDto.organizerId?.trim()?.takeIf { it.isNotEmpty() } ?: resolvedOrganizerId,
                organizerName = resolvedOrganizerName
            )
            dao.insertTournament(savedTournament)
            completedTournamentCreates[resolvedTourId] = savedTournament
            completedTournamentCreates[canonicalTourId] = savedTournament
            if (matches.isNotEmpty()) {
                dao.insertMatches(matches.distinctBy { it.id.ifBlank { "${canonicalTourId}_${it.matchNumber}" } }.map { it.copy(tournamentId = canonicalTourId) })
            }
            val isChampSeries = savedTournament.format.contains("Championship", ignoreCase = true) ||
                savedTournament.format.contains("MULTI_STAGE", ignoreCase = true) ||
                savedTournament.rewardNotes.contains("Type: Esports Championship", ignoreCase = true)
            if (isChampSeries) {
                val champDto = ChampionshipDto(
                    id = canonicalTourId,
                    tournamentId = canonicalTourId,
                    ownerUserId = savedTournament.organizerId,
                    name = savedTournament.name,
                    subtitle = savedTournament.description,
                    description = savedTournament.description,
                    bannerUrl = savedTournament.bannerUrl,
                    format = "MULTI_STAGE",
                    gameMode = normalizedDbGameMode,
                    matchType = normalizedDbMatchType,
                    mapName = savedTournament.mapName,
                    entryFeeAc = kotlin.math.round(savedTournament.entryFee).toInt(),
                    prizePoolAc = kotlin.math.round(savedTournament.prizePool).toInt(),
                    totalPrizePoolInr = savedTournament.prizePool,
                    rewardPerKillAc = kotlin.math.round(savedTournament.rewardPerKill).toInt(),
                    maxTeams = savedTournament.maxSlots,
                    stageCount = matches.size.coerceAtLeast(1),
                    expectedMatchCount = matches.size.coerceAtLeast(1),
                    status = savedTournament.status.ifBlank { "REGISTRATION_OPEN" },
                    rules = savedTournament.rules,
                    startTime = com.example.util.DateTimeUtils.formatIsoUTC(savedTournament.matchTimeMillis)
                )
                runCatching { remote.createChampionship(champDto) }
                runCatching { syncChampionships() }
            }
            syncTournaments()
            return Result.success(savedTournament)
        } finally {
            inFlightTournamentCreates.remove(resolvedTourId)
        }
    }

    suspend fun assignTournamentOrganizer(tournamentId: String, organizerId: String?): Result<Unit> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        val res = remote.adminAssignTournamentOrganizer(resolvedTourId, organizerId)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to assign tournament organizer."))
        }
        val localTour = dao.getTournamentByIdOnce(resolvedTourId)
        if (localTour != null) {
            dao.updateTournament(
                localTour.copy(
                    organizerId = organizerId?.trim()?.takeIf { it.isNotEmpty() } ?: "org_official"
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun updateTournament(tournament: TournamentEntity): Result<TournamentEntity> {
        if (!remote.hasActiveSession()) {
            return Result.failure(Exception("Authentication session required to update tournament."))
        }
        if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(tournament.bannerUrl)) {
            return Result.failure(
                Exception("Cannot save a local device URI as tournament thumbnail. Please upload the image to Supabase Storage first.")
            )
        }
        val normalizedBannerUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
        val resolvedTourId = resolveTournamentId(tournament.id)
        val existingTour = dao.getTournamentByIdOnce(resolvedTourId)
        val normalizedDbGameMode = com.example.util.TournamentUtils.normalizeDatabaseGameMode(tournament.mode)
        val normalizedDbMatchType = com.example.util.TournamentUtils.normalizeDatabaseMatchType(
            rawMode = tournament.mode,
            rawFormat = tournament.format
        )
        val tDto = TournamentDto(
            id = resolvedTourId,
            title = tournament.name,
            gameMode = normalizedDbGameMode,
            map = tournament.mapName,
            matchType = normalizedDbMatchType,
            entryFeeAc = kotlin.math.round(tournament.entryFee).toInt(),
            prizePoolAc = kotlin.math.round(tournament.prizePool).toInt(),
            perKillAc = kotlin.math.round(tournament.rewardPerKill).toInt(),
            maxSlots = tournament.maxSlots,
            registeredSlots = tournament.registeredSlots,
            status = tournament.status,
            startTime = com.example.util.DateTimeUtils.formatIsoUTC(tournament.matchTimeMillis),
            roomId = tournament.roomId ?: "",
            roomPassword = tournament.roomPassword ?: "",
            roomReleased = tournament.roomReleased,
            rules = tournament.rules,
            bannerUrl = normalizedBannerUrl,
            rewardNotes = tournament.rewardNotes
        )
        val remoteRes = remote.updateTournament(tDto)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to persist tournament changes to server.")
            )
        }
        val remoteDto = remoteRes.getOrThrow()
        val updatedEntity = remoteDto.toEntity().copy(
            organizerName = tournament.organizerName,
            registrationDeadlineMillis = tournament.registrationDeadlineMillis,
            roomId = tournament.roomId?.takeIf { it.isNotBlank() } ?: existingTour?.roomId,
            roomPassword = tournament.roomPassword?.takeIf { it.isNotBlank() } ?: existingTour?.roomPassword,
            bannerUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
                remoteDto.bannerUrl.ifBlank { normalizedBannerUrl }
            )
        )
        dao.insertTournament(updatedEntity)

        if (existingTour != null &&
            existingTour.bannerUrl.isNotBlank() &&
            existingTour.bannerUrl != updatedEntity.bannerUrl
        ) {
            val oldPath = com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(existingTour.bannerUrl)
            if (oldPath.startsWith("tournament-banners/") || oldPath.startsWith("tournament_banners/")) {
                val stillReferenced = dao.getAllTournamentsOnce().any {
                    it.id != resolvedTourId && it.bannerUrl == existingTour.bannerUrl
                }
                if (!stillReferenced) {
                    remote.deleteImageFromStorage(
                        bucketName = com.example.data.remote.SupabaseConfig.PUBLIC_ASSETS_BUCKET,
                        storagePath = oldPath
                    )
                }
            }
        }
        return Result.success(updatedEntity)
    }

    suspend fun updateTournamentStatus(tournamentId: String, newStatus: String): Result<Unit> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        val remoteRes = remote.updateTournamentStatus(resolvedTourId, newStatus)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update tournament status on server.")
            )
        }
        val tour = dao.getTournamentByIdOnce(resolvedTourId)
        if (tour != null) {
            dao.updateTournament(tour.copy(status = newStatus))
        } else {
            dao.updateTournamentStatus(resolvedTourId, newStatus)
        }
        return Result.success(Unit)
    }

    suspend fun cancelTournament(tournamentId: String, reason: String): Result<String> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        val localTour = dao.getTournamentByIdOnce(resolvedTourId)
        var activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser != null && !canUserManageTournament(activeUser, localTour)) {
            activeUser = resolveAuthenticatedUserWithFreshRole()
            if (!canUserManageTournament(activeUser, localTour)) {
                return Result.failure(
                    Exception("Unauthorized: Only an Admin or the tournament's assigned Organizer can cancel this tournament.")
                )
            }
        }

        val opKey = "cancel_tour_$resolvedTourId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Tournament cancellation is already in progress. Please wait."))
        }

        try {
            val preCancelRegs = dao.getRegistrationsForTournamentOnce(resolvedTourId)
                .filter { it.status == "CONFIRMED" }
            val preCancelWallets = preCancelRegs.mapNotNull { reg ->
                dao.getWalletAccountOnce(reg.userId)?.let { reg.userId to it }
            }.toMap()
            val preCancelUsers = preCancelRegs.mapNotNull { reg ->
                dao.getUserById(reg.userId)?.let { reg.userId to it }
            }.toMap()

            // 1. Remote cancellation and atomic server-side refund via cancel_tournament_and_refund RPC
            val remoteRes = remote.cancelTournament(resolvedTourId, reason)
            if (remoteRes.isFailure) {
                return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to cancel tournament."))
            }

            val json = remoteRes.getOrNull()
            val serverStatus = json?.get("status")?.jsonPrimitive?.contentOrNull.orEmpty()
            val refundedCount = json?.get("refunded_count")?.jsonPrimitive?.intOrNull ?: 0
            val refundedTotal = json?.get("refunded_total_ac")?.jsonPrimitive?.intOrNull ?: 0

            // 2. Sync tournaments and refresh current user / admin financial state when state changed
            syncTournaments()
            if (!serverStatus.equals("ALREADY_CANCELLED", ignoreCase = true) && activeUser != null) {
                runCatching { syncUserData(activeUser.id) }
                if (isAuthorizedAdmin(activeUser)) {
                    runCatching { syncAdminFinancialData(activeUser) }
                }
            }

            // 3. Ensure local state & room credentials are scrubbed even if remote sync was offline/skipped
            dao.clearTournamentRoomCredentials(resolvedTourId)
            dao.clearMatchRoomCredentialsForTournament(resolvedTourId)
            dao.updateTournamentStatus(resolvedTourId, "CANCELLED")
            dao.updateMatchesStatusForTournament(resolvedTourId, "ABANDONED")
            dao.cancelTournamentRegistrations(resolvedTourId)
            completedTournamentCreates[resolvedTourId]?.let { cached ->
                completedTournamentCreates[resolvedTourId] = cached.copy(
                    status = "CANCELLED",
                    roomId = null,
                    roomPassword = null,
                    roomReleased = false
                )
            }

            // 4. Reconcile local Room wallet balances & ledger idempotently for confirmed paid participants.
            // CRITICAL: Never double-credit a wallet when the backend RPC (cancel_tournament_and_refund) has
            // already refunded the server wallet and returned an authoritative WalletAccountDto.
            if (!serverStatus.equals("ALREADY_CANCELLED", ignoreCase = true) && preCancelRegs.isNotEmpty()) {
                val tourEntryFeeInr = localTour?.entryFee ?: 0.0
                for (reg in preCancelRegs) {
                    val isFree = reg.paymentStatus.equals("FREE", ignoreCase = true) ||
                        (reg.entryFeePaid <= 0.0 && tourEntryFeeInr <= 0.0)
                    if (isFree) continue
                    val refundAc = kotlin.math.round(if (reg.entryFeePaid > 0.0) reg.entryFeePaid else tourEntryFeeInr).toInt()
                    if (refundAc <= 0) continue
                    val idempKey = "refund_cancel_${resolvedTourId}_${reg.userId}"
                    if (dao.getLedgerByIdempotency(idempKey) != null) continue

                    // Check if the live backend returned an authoritative post-refund wallet account
                    val serverWallet = runCatching { remote.getWalletAccount(reg.userId) }.getOrNull()
                    if (serverWallet != null) {
                        // Server is authoritative — persist server wallet directly without adding refundAc again
                        val authoritativeWallet = serverWallet.toEntity()
                        dao.insertWalletAccount(authoritativeWallet)
                        val userEntity = dao.getUserById(reg.userId)
                        if (userEntity != null) {
                            dao.updateUser(userEntity.copy(walletBalance = authoritativeWallet.availableBalance.toDouble()))
                        }
                    } else {
                        // Local/offline fallback (used when getWalletAccount is not available):
                        // Credit once from the pre-cancellation snapshot so it is never applied twice.
                        val baseUser = preCancelUsers[reg.userId] ?: dao.getUserById(reg.userId)
                        if (baseUser != null) {
                            val refundInr = refundAc.toDouble()
                            dao.updateUser(baseUser.copy(walletBalance = baseUser.walletBalance + refundInr))
                        }
                        val baseWallet = preCancelWallets[reg.userId] ?: dao.getWalletAccountOnce(reg.userId)
                        if (baseWallet != null) {
                            dao.insertWalletAccount(
                                baseWallet.copy(
                                    availableBalance = baseWallet.availableBalance + refundAc,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }

                    val currentWalletId = dao.getWalletAccountOnce(reg.userId)?.id
                        ?: preCancelWallets[reg.userId]?.id
                        ?: ""
                    dao.insertLedgerTransaction(
                        WalletLedgerEntity(
                            id = "tx_ref_${resolvedTourId}_${reg.userId}",
                            userId = reg.userId,
                            walletAccountId = currentWalletId,
                            transactionType = "REFUND",
                            direction = "CREDIT",
                            amount = refundAc,
                            currencyCode = "AC",
                            status = "COMPLETED",
                            idempotencyKey = idempKey,
                            referenceType = "TOURNAMENT_CANCEL",
                            referenceId = resolvedTourId,
                            description = "Refund for cancelled tournament: ${localTour?.name ?: resolvedTourId} ($reason)",
                            createdAt = System.currentTimeMillis(),
                            processedAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            val msg = json?.get("message")?.jsonPrimitive?.contentOrNull
                ?: "Tournament cancelled. $refundedCount participant(s) refunded a total of $refundedTotal AC."

            return Result.success(msg)
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun cancelTournamentMatch(matchId: String, tournamentId: String, reason: String): Result<String> {
        val remoteRes = remote.cancelTournamentMatch(matchId, reason)
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to cancel match."))
        }

        dao.updateMatchStatus(matchId, "ABANDONED")
        syncTournaments()

        val json = remoteRes.getOrNull()
        val msg = json?.get("message")?.jsonPrimitive?.contentOrNull ?: "Match cancelled successfully."
        return Result.success(msg)
    }

    suspend fun addMatchToTournament(match: TournamentMatchEntity): Result<TournamentMatchEntity> {
        val remoteRes = remote.addMatch(
            TournamentMatchDto(
                id = match.id,
                tournamentId = resolveTournamentId(match.tournamentId),
                matchNumber = match.matchNumber,
                mapName = match.mapName,
                status = normalizeRemoteMatchStatus(match.status),
                roomId = match.roomId ?: "",
                roomPassword = match.roomPassword ?: "",
                startTime = com.example.util.DateTimeUtils.formatIsoUTC(match.startTimeMillis)
            )
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to add match on server.")
            )
        }
        dao.insertMatch(match)
        return Result.success(match)
    }

    suspend fun updateMatch(match: TournamentMatchEntity): Result<TournamentMatchEntity> {
        val remoteRes = remote.updateMatch(
            TournamentMatchDto(
                id = match.id,
                tournamentId = resolveTournamentId(match.tournamentId),
                matchNumber = match.matchNumber,
                mapName = match.mapName,
                status = normalizeRemoteMatchStatus(match.status),
                roomId = match.roomId ?: "",
                roomPassword = match.roomPassword ?: "",
                startTime = com.example.util.DateTimeUtils.formatIsoUTC(match.startTimeMillis)
            )
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update match on server.")
            )
        }
        dao.updateMatch(match)
        return Result.success(match)
    }

    suspend fun updateMatchStatus(matchId: String, newStatus: String): Result<Unit> {
        if (matchId.isBlank()) {
            return Result.failure(Exception("Match ID cannot be blank."))
        }
        val remoteStatus = normalizeRemoteMatchStatus(newStatus)
        val remoteRes = remote.updateMatchStatus(matchId, remoteStatus)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update match status on server.")
            )
        }
        dao.updateMatchStatus(matchId, newStatus)
        return Result.success(Unit)
    }

    suspend fun deleteMatch(matchId: String): Result<Unit> {
        if (matchId.isBlank()) {
            return Result.failure(Exception("Match ID cannot be blank."))
        }
        val remoteRes = remote.deleteMatch(matchId)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to delete match on server.")
            )
        }
        dao.deleteMatch(matchId)
        return Result.success(Unit)
    }

    suspend fun rescheduleMatch(matchId: String, newStartTime: Long, newEndTime: Long?): Result<TournamentMatchEntity> {
        val existing = dao.getMatchById(matchId)
            ?: return Result.failure(Exception("Match not found in local state."))
        val updated = existing.copy(
            startTimeMillis = newStartTime,
            expectedEndTimeMillis = newEndTime,
            status = "RESCHEDULED"
        )
        val remoteRes = remote.updateMatch(
            TournamentMatchDto(
                id = updated.id,
                tournamentId = resolveTournamentId(updated.tournamentId),
                matchNumber = updated.matchNumber,
                mapName = updated.mapName,
                status = "PENDING",
                roomId = updated.roomId ?: "",
                roomPassword = updated.roomPassword ?: "",
                startTime = com.example.util.DateTimeUtils.formatIsoUTC(newStartTime)
            )
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to reschedule match on server.")
            )
        }
        dao.updateMatch(updated)
        return Result.success(updated)
    }

    suspend fun updateMatchRoom(
        matchId: String,
        roomId: String?,
        roomPassword: String?,
        isPublished: Boolean,
        status: String = "READY"
    ): Result<TournamentMatchEntity> {
        if (matchId.isBlank()) {
            return Result.failure(Exception("Match ID cannot be blank."))
        }
        val existing = dao.getMatchById(matchId)
            ?: return Result.failure(Exception("Match not found in local state."))
        val cleanRoomId = roomId?.trim().orEmpty()
        val cleanRoomPass = roomPassword?.trim().orEmpty()
        val remoteRes = remote.updateMatch(
            TournamentMatchDto(
                id = existing.id,
                tournamentId = resolveTournamentId(existing.tournamentId),
                matchNumber = existing.matchNumber,
                mapName = existing.mapName,
                status = normalizeRemoteMatchStatus(status),
                roomId = cleanRoomId,
                roomPassword = cleanRoomPass,
                startTime = com.example.util.DateTimeUtils.formatIsoUTC(existing.startTimeMillis)
            )
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update match room credentials on server.")
            )
        }
        dao.updateMatchRoom(
            matchId = existing.id,
            roomId = cleanRoomId.ifEmpty { null },
            roomPassword = cleanRoomPass.ifEmpty { null },
            isPublished = isPublished,
            status = status
        )
        val updatedLocal = dao.getMatchById(existing.id) ?: existing.copy(
            roomId = cleanRoomId.ifEmpty { null },
            roomPassword = cleanRoomPass.ifEmpty { null },
            isRoomPublished = isPublished,
            status = status
        )
        return Result.success(updatedLocal)
    }

    suspend fun saveRoomCredentials(
        tournamentId: String,
        roomId: String,
        pass: String,
        isPublished: Boolean
    ): Result<Unit> {
        val cleanRoomId = roomId.trim()
        val cleanPass = pass.trim()
        if (cleanRoomId.isBlank() || cleanPass.isBlank()) {
            return Result.failure(Exception("Room ID and Room Password cannot be blank."))
        }
        val resolvedTourId = resolveTournamentId(tournamentId)
        val remoteRes = if (isPublished) {
            remote.publishRoomCredentials(resolvedTourId, cleanRoomId, cleanPass)
        } else {
            remote.saveRoomCredentials(resolvedTourId, cleanRoomId, cleanPass, isPublished = false)
        }
        if (remoteRes.isFailure) {
            val action = if (isPublished) "publish" else "save"
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to $action room credentials on server.")
            )
        }
        val tour = dao.getTournamentByIdOnce(resolvedTourId)
        if (tour != null) {
            dao.updateTournament(
                tour.copy(
                    roomId = cleanRoomId,
                    roomPassword = cleanPass,
                    roomReleased = isPublished
                )
            )
        }
        val matches = dao.getMatchesForTournamentOnce(resolvedTourId)
        matches.forEach { match ->
            if (match.roomId.isNullOrBlank()) {
                val nextStatus = if (isPublished) "READY" else "PENDING"
                val matchRemoteRes = remote.updateMatch(
                    TournamentMatchDto(
                        id = match.id,
                        tournamentId = resolvedTourId,
                        matchNumber = match.matchNumber,
                        mapName = match.mapName,
                        status = normalizeRemoteMatchStatus(nextStatus),
                        roomId = cleanRoomId,
                        roomPassword = cleanPass,
                        startTime = com.example.util.DateTimeUtils.formatIsoUTC(match.startTimeMillis)
                    )
                )
                if (matchRemoteRes.isSuccess) {
                    dao.updateMatchRoom(match.id, cleanRoomId, cleanPass, isPublished, nextStatus)
                }
            }
        }
        return Result.success(Unit)
    }

    suspend fun publishRoomCredentials(tournamentId: String, roomId: String, pass: String): Result<Unit> =
        saveRoomCredentials(tournamentId, roomId, pass, isPublished = true)

    suspend fun syncRegistrationsForTournament(tournamentId: String) {
        val resolvedId = resolveTournamentId(tournamentId)
        val remoteRegsRes = remote.fetchRegistrationsResult(tournamentId = resolvedId)
        if (remoteRegsRes.isSuccess) {
            dao.reconcileTournamentRegistrations(
                resolvedId,
                remoteRegsRes.getOrThrow().map { it.toEntity() }
            )
        }
    }

    suspend fun saveMatchResultsDraft(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>
    ) {
        val resolvedTourId = resolveTournamentId(tournamentId)
        val existingById = dao.getResultsForTournament(resolvedTourId).first().associateBy { it.id }
        val tourMatches = dao.getMatchesForTournamentOnce(resolvedTourId)
        val matchedMatchNum = matchId?.let { mid ->
            tourMatches.firstOrNull { it.id.equals(mid.trim(), ignoreCase = true) }?.matchNumber
        } ?: 1

        val entities = results.map { item ->
            val participantKey = item.teamId.trim().ifBlank { item.userId.trim() }
            val rowId = com.example.util.EsportsScoringEngine.buildResultRowId(
                tournamentId = resolvedTourId,
                matchId = matchId,
                participantKey = participantKey
            )
            val existing = existingById[rowId]
            val isAlreadyDistributed = existing != null && (
                existing.payoutStatus.equals("DISTRIBUTED", ignoreCase = true) ||
                    existing.payoutStatus.equals("PAID", ignoreCase = true) ||
                    existing.payoutStatus.equals("ALREADY_CREDITED", ignoreCase = true)
                )
            if (isAlreadyDistributed) {
                existing!!
            } else {
                val placePts = com.example.util.EsportsScoringEngine.placementPointsForRank(item.rank)
                TournamentResultEntity(
                    id = rowId,
                    tournamentId = resolvedTourId,
                    matchId = matchId,
                    rank = item.rank,
                    teamOrPlayerName = item.participantName,
                    kills = item.kills,
                    placementPoints = placePts,
                    totalPoints = placePts + maxOf(0, item.kills),
                    prizeWon = item.totalRewardAc.toDouble(),
                    isBooyah = item.rank == 1,
                    eligibleKills = item.kills,
                    perKillRate = item.killRewardAc.toDouble(),
                    calculatedKillReward = item.killRewardAc.toDouble(),
                    verificationStatus = "DRAFT",
                    payoutStatus = "DRAFT",
                    participantUserId = item.userId.trim(),
                    teamId = item.teamId.trim(),
                    memberIgns = item.memberIgns.joinToString(", "),
                    matchNumber = matchedMatchNum,
                    rewardScope = item.rewardScope.ifBlank { "PLAYER" }
                )
            }
        }
        dao.insertResults(entities)
    }

    suspend fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>
    ): Result<RewardDistributionReport> {
        val resolvedTourId = resolveTournamentId(tournamentId)

        if (results.any { it.userId.trim().isBlank() }) {
            return Result.failure(Exception("Every participant result entry must have a valid user ID."))
        }

        val normalizedUserIds = results.map { it.userId.trim().lowercase() }
        if (normalizedUserIds.size != normalizedUserIds.toSet().size) {
            return Result.failure(
                Exception("Duplicate user_id detected in match results payload. Each participant may appear at most once.")
            )
        }

        val opKey = "distribute_res_${resolvedTourId}_${matchId ?: "main"}"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Result distribution is already in progress for this match."))
        }

        try {
            val tourEntity = dao.getTournamentByIdOnce(resolvedTourId)
            val tourMatches = dao.getMatchesForTournamentOnce(resolvedTourId)
            val isMultiMatchChamp = com.example.util.EsportsScoringEngine.isMultiMatchChampionship(
                tournament = tourEntity,
                configuredMatchCount = tourMatches.count { !it.status.equals("CANCELLED", ignoreCase = true) }
            )

            val normalizedMatchId = matchId?.trim()?.takeIf { it.isNotEmpty() && !it.equals("main", ignoreCase = true) }
            val matchedMatchNum = normalizedMatchId?.let { mid ->
                tourMatches.firstOrNull { it.id.equals(mid, ignoreCase = true) }?.matchNumber
            } ?: 1

            val existingResults = dao.getResultsForTournament(resolvedTourId).first()
            val alreadyDistributedForMatch = existingResults.any { existing ->
                val sameMatch = if (normalizedMatchId == null) {
                    existing.matchId.isNullOrBlank()
                } else {
                    existing.matchId.equals(normalizedMatchId, ignoreCase = true)
                }
                sameMatch && (
                    existing.payoutStatus.equals("DISTRIBUTED", ignoreCase = true) ||
                        existing.payoutStatus.equals("PAID", ignoreCase = true) ||
                        existing.payoutStatus.equals("ALREADY_CREDITED", ignoreCase = true) ||
                        existing.payoutStatus.equals("CHAMPIONSHIP_PENDING_FINAL", ignoreCase = true)
                    )
            }
            if (alreadyDistributedForMatch) {
                return Result.failure(
                    Exception("Results have already been verified for this match. Select another match or use Edit Results.")
                )
            }

            // Order deterministically by user_id ASC to match server lock acquisition order
            val orderedResults = results.sortedBy { it.userId.trim().lowercase() }

            // Build authoritative JSON payload for the server
            val payload = buildJsonArray {
                orderedResults.forEach { item ->
                    add(
                        buildJsonObject {
                            put("user_id", item.userId.trim())
                            put("registration_id", item.registrationId.trim())
                            put("participant_name", item.participantName)
                            put("team_id", item.teamId.trim())
                            put("member_igns", item.memberIgns.joinToString(", "))
                            put("reward_scope", item.rewardScope.ifBlank { "PLAYER" })
                            put("rank", item.rank)
                            put("kills", maxOf(0, item.kills))
                        }
                    )
                }
            }

            val remoteRes = remote.distributeMatchResultsAndRewards(resolvedTourId, matchId, payload)
            val statuses = mutableMapOf<String, String>()

            if (remoteRes.isSuccess) {
                val json = remoteRes.getOrNull()
                val credited = json?.get("credited_participants")?.jsonPrimitive?.intOrNull ?: 0
                val totalAc = json?.get("total_distributed_ac")?.jsonPrimitive?.intOrNull ?: 0
                val serverMultiMatch = json?.get("is_multi_match_championship")?.jsonPrimitive?.booleanOrNull ?: isMultiMatchChamp
                val pArr = json?.get("participants")?.jsonArray

                pArr?.forEach { pEl ->
                    val pObj = pEl.jsonObject
                    val uid = pObj["user_id"]?.jsonPrimitive?.contentOrNull ?: ""
                    val status = pObj["payout_status"]?.jsonPrimitive?.contentOrNull ?: "DISTRIBUTED"
                    if (uid.isNotEmpty()) {
                        statuses[uid] = status
                    }
                }

                // Update local Room database with match-scoped non-overwriting result rows
                val entities = orderedResults.map { item ->
                    val participantKey = item.teamId.trim().ifBlank { item.userId.trim() }
                    val rowId = com.example.util.EsportsScoringEngine.buildResultRowId(
                        tournamentId = resolvedTourId,
                        matchId = normalizedMatchId,
                        participantKey = participantKey
                    )
                    val defaultStatus = if (serverMultiMatch) {
                        "CHAMPIONSHIP_PENDING_FINAL"
                    } else if (item.totalRewardAc > 0) {
                        "DISTRIBUTED"
                    } else {
                        "SKIPPED_ZERO"
                    }
                    val serverStatus = statuses[item.userId.trim()] ?: defaultStatus
                    val placePts = com.example.util.EsportsScoringEngine.placementPointsForRank(item.rank)
                    val effectivePrizeWon = if (serverMultiMatch && !serverStatus.equals("DISTRIBUTED", ignoreCase = true)) {
                        0.0
                    } else {
                        item.totalRewardAc.toDouble()
                    }
                    TournamentResultEntity(
                        id = rowId,
                        tournamentId = resolvedTourId,
                        matchId = normalizedMatchId,
                        rank = item.rank,
                        teamOrPlayerName = item.participantName,
                        kills = item.kills,
                        placementPoints = placePts,
                        totalPoints = placePts + maxOf(0, item.kills),
                        prizeWon = effectivePrizeWon,
                        isBooyah = item.rank == 1,
                        eligibleKills = item.kills,
                        perKillRate = if (serverMultiMatch) 0.0 else item.killRewardAc.toDouble(),
                        calculatedKillReward = if (serverMultiMatch) 0.0 else item.killRewardAc.toDouble(),
                        verificationStatus = "VERIFIED",
                        payoutStatus = serverStatus,
                        participantUserId = item.userId.trim(),
                        teamId = item.teamId.trim(),
                        memberIgns = item.memberIgns.joinToString(", "),
                        matchNumber = matchedMatchNum,
                        rewardScope = item.rewardScope.ifBlank { "PLAYER" }
                    )
                }
                dao.insertResults(entities)

                if (normalizedMatchId != null) {
                    dao.updateMatchStatus(normalizedMatchId, "COMPLETED")
                }

                // Multi-match championships NEVER get marked COMPLETED after Match 1!
                if (serverMultiMatch) {
                    dao.updateTournamentStatus(resolvedTourId, "ONGOING")
                } else {
                    dao.updateTournamentStatus(resolvedTourId, "COMPLETED")
                    val finalizeRes = finalizeRankedResultsAfterDistribution(
                        resolvedTourId = resolvedTourId,
                        matchId = matchId,
                        rpcResponseJson = json,
                        orderedResults = orderedResults
                    )
                    if (finalizeRes.isFailure) {
                        val finalizeErr = finalizeRes.exceptionOrNull()
                            ?: Exception("Ranked finalization failed on server. Please retry.")
                        return Result.failure(finalizeErr)
                    }
                }

                if (remote.hasActiveSession()) {
                    syncTournaments()
                    syncChampionships()
                }
                val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
                if (activeUser != null) {
                    runCatching { syncUserData(activeUser.id) }
                }
                runCatching { syncRankedAndMissionsData() }
                runCatching { syncTeamRewardLedgers() }

                val serverMessage = json?.get("message")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: if (serverMultiMatch) {
                        "Match #$matchedMatchNum verified! Championship remains active until all matches finish."
                    } else {
                        "Successfully published results and credited $credited participant(s) a total of $totalAc AC."
                    }

                return Result.success(
                    RewardDistributionReport(
                        success = true,
                        creditedCount = credited,
                        totalDistributedAc = totalAc,
                        participantStatuses = statuses,
                        message = serverMessage
                    )
                )
            } else {
                val err = remoteRes.exceptionOrNull() ?: Exception("Server reward distribution failed or was rejected.")
                Log.e(tag, "distributeMatchResultsAndRewards failed on server: ${err.message}", err)
                return Result.failure(err)
            }
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun editTournamentResults(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>
    ): Result<RewardDistributionReport> {
        val resolvedTourId = resolveTournamentId(tournamentId)

        if (results.any { it.userId.trim().isBlank() }) {
            return Result.failure(Exception("Every participant result entry must have a valid user ID."))
        }

        val normalizedUserIds = results.map { it.userId.trim().lowercase() }
        if (normalizedUserIds.size != normalizedUserIds.toSet().size) {
            return Result.failure(
                Exception("Duplicate user_id detected in match results payload. Each participant may appear at most once.")
            )
        }

        val opKey = "edit_res_${resolvedTourId}_${matchId ?: "main"}"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Result edit reconciliation is already in progress for this match."))
        }

        try {
            val tourEntity = dao.getTournamentByIdOnce(resolvedTourId)
            val tourMatches = dao.getMatchesForTournamentOnce(resolvedTourId)
            val isMultiMatchChamp = com.example.util.EsportsScoringEngine.isMultiMatchChampionship(
                tournament = tourEntity,
                configuredMatchCount = tourMatches.count { !it.status.equals("CANCELLED", ignoreCase = true) }
            )
            val normalizedMatchId = matchId?.trim()?.takeIf { it.isNotEmpty() && !it.equals("main", ignoreCase = true) }
            val matchedMatchNum = normalizedMatchId?.let { mid ->
                tourMatches.firstOrNull { it.id.equals(mid, ignoreCase = true) }?.matchNumber
            } ?: 1

            val existingById = dao.getResultsForTournament(resolvedTourId).first().associateBy { it.id }
            val orderedResults = results.sortedBy { it.userId.trim().lowercase() }
            val payload = buildJsonArray {
                orderedResults.forEach { item ->
                    add(
                        buildJsonObject {
                            put("user_id", item.userId.trim())
                            put("registration_id", item.registrationId.trim())
                            put("participant_name", item.participantName)
                            put("team_id", item.teamId.trim())
                            put("member_igns", item.memberIgns.joinToString(", "))
                            put("reward_scope", item.rewardScope.ifBlank { "PLAYER" })
                            put("rank", item.rank)
                            put("kills", maxOf(0, item.kills))
                        }
                    )
                }
            }

            val remoteRes = remote.editTournamentResults(resolvedTourId, matchId, payload)
            val statuses = mutableMapOf<String, String>()

            if (remoteRes.isSuccess) {
                val json = remoteRes.getOrNull()
                val adjusted = json?.get("adjusted_count")?.jsonPrimitive?.intOrNull
                    ?: json?.get("credited_participants")?.jsonPrimitive?.intOrNull
                    ?: 0
                val totalDeltaAc = json?.get("total_delta_ac")?.jsonPrimitive?.intOrNull
                    ?: json?.get("total_distributed_ac")?.jsonPrimitive?.intOrNull
                    ?: 0
                val serverMultiMatch = json?.get("is_multi_match_championship")?.jsonPrimitive?.booleanOrNull ?: isMultiMatchChamp
                val pArr = json?.get("participants")?.jsonArray

                pArr?.forEach { pEl ->
                    val pObj = pEl.jsonObject
                    val uid = pObj["user_id"]?.jsonPrimitive?.contentOrNull ?: ""
                    val pStatus = pObj["payout_status"]?.jsonPrimitive?.contentOrNull ?: "EDITED"
                    if (uid.isNotEmpty()) {
                        statuses[uid] = pStatus
                    }
                }

                val entities = orderedResults.map { item ->
                    val participantKey = item.teamId.trim().ifBlank { item.userId.trim() }
                    val rowId = com.example.util.EsportsScoringEngine.buildResultRowId(
                        tournamentId = resolvedTourId,
                        matchId = normalizedMatchId,
                        participantKey = participantKey
                    )
                    val prevRow = existingById[rowId]
                    val serverStatus = statuses[item.userId.trim()]
                    val wasAlreadyCreditedOnServer = serverStatus.equals("ALREADY_CREDITED", ignoreCase = true) &&
                        prevRow != null &&
                        (prevRow.payoutStatus.equals("DISTRIBUTED", ignoreCase = true) ||
                            prevRow.payoutStatus.equals("PAID", ignoreCase = true) ||
                            prevRow.payoutStatus.equals("ALREADY_CREDITED", ignoreCase = true))

                    val effectivePrizeWon = when {
                        serverMultiMatch -> 0.0
                        wasAlreadyCreditedOnServer -> prevRow!!.prizeWon
                        else -> item.totalRewardAc.toDouble()
                    }
                    val placePts = com.example.util.EsportsScoringEngine.placementPointsForRank(item.rank)

                    TournamentResultEntity(
                        id = rowId,
                        tournamentId = resolvedTourId,
                        matchId = normalizedMatchId,
                        rank = item.rank,
                        teamOrPlayerName = item.participantName,
                        kills = item.kills,
                        placementPoints = placePts,
                        totalPoints = placePts + maxOf(0, item.kills),
                        prizeWon = effectivePrizeWon,
                        isBooyah = item.rank == 1,
                        eligibleKills = item.kills,
                        perKillRate = if (serverMultiMatch) 0.0 else if (wasAlreadyCreditedOnServer) prevRow!!.perKillRate else item.killRewardAc.toDouble(),
                        calculatedKillReward = if (serverMultiMatch) 0.0 else if (wasAlreadyCreditedOnServer) prevRow!!.calculatedKillReward else item.killRewardAc.toDouble(),
                        verificationStatus = "VERIFIED",
                        payoutStatus = if (serverMultiMatch) "CHAMPIONSHIP_PENDING_FINAL" else if (effectivePrizeWon > 0.0) "DISTRIBUTED" else "SKIPPED_ZERO",
                        participantUserId = item.userId.trim(),
                        teamId = item.teamId.trim(),
                        memberIgns = item.memberIgns.joinToString(", "),
                        matchNumber = matchedMatchNum,
                        rewardScope = item.rewardScope.ifBlank { "PLAYER" }
                    )
                }
                dao.insertResults(entities)
                if (normalizedMatchId != null) {
                    dao.updateMatchStatus(normalizedMatchId, "COMPLETED")
                }
                if (!serverMultiMatch) {
                    dao.updateTournamentStatus(resolvedTourId, "COMPLETED")
                    val finalizeRes = finalizeRankedResultsAfterDistribution(
                        resolvedTourId = resolvedTourId,
                        matchId = matchId,
                        rpcResponseJson = json,
                        orderedResults = orderedResults
                    )
                    if (finalizeRes.isFailure) {
                        val finalizeErr = finalizeRes.exceptionOrNull()
                            ?: Exception("Ranked finalization failed on server. Please retry.")
                        return Result.failure(finalizeErr)
                    }
                } else {
                    dao.updateTournamentStatus(resolvedTourId, "ONGOING")
                }

                if (remote.hasActiveSession()) {
                    syncTournaments()
                    syncChampionships()
                }
                val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
                if (activeUser != null) {
                    runCatching { syncUserData(activeUser.id) }
                }
                runCatching { syncRankedAndMissionsData() }
                runCatching { syncTeamRewardLedgers() }

                val serverMessage = json?.get("message")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "Successfully updated match results."

                return Result.success(
                    RewardDistributionReport(
                        success = true,
                        creditedCount = adjusted,
                        totalDistributedAc = totalDeltaAc,
                        participantStatuses = statuses,
                        message = serverMessage
                    )
                )
            } else {
                val err = remoteRes.exceptionOrNull() ?: Exception("Server result edit reconciliation failed.")
                Log.e(tag, "remote.editTournamentResults failed: ${err.message}", err)
                return Result.failure(err)
            }
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun finalizeChampionshipRewards(tournamentId: String): Result<RewardDistributionReport> {
        val resolvedTourId = resolveTournamentId(tournamentId)
        val opKey = "finalize_champ_$resolvedTourId"
        if (!inFlightFinancialOps.add(opKey)) {
            return Result.failure(Exception("Championship finalization is already in progress."))
        }
        try {
            val tour = dao.getTournamentByIdOnce(resolvedTourId)
                ?: return Result.failure(Exception("Championship not found."))
            val matches = dao.getMatchesForTournamentOnce(resolvedTourId)
                .filter { !it.status.equals("CANCELLED", ignoreCase = true) }
            val finishedMatches = matches.count {
                it.status.equals("COMPLETED", ignoreCase = true) || it.status.equals("FINISHED", ignoreCase = true)
            }
            if (matches.isNotEmpty() && finishedMatches < matches.size) {
                return Result.failure(
                    Exception("Please verify all ${matches.size} matches before finalizing championship rewards ($finishedMatches/${matches.size} verified).")
                )
            }
            val rewardScope = if (com.example.util.EsportsScoringEngine.isTeamBasedMode(tour.mode, tour.format)) {
                "TEAM"
            } else {
                "PLAYER"
            }
            val res = remote.finalizeChampionshipRewards(resolvedTourId, rewardScope)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: Exception("Failed to finalize championship rewards."))
            }
            val json = res.getOrNull()
            val credited = json?.get("credited_count")?.jsonPrimitive?.intOrNull ?: 0
            val totalAc = json?.get("total_distributed_ac")?.jsonPrimitive?.intOrNull ?: 0
            val msg = json?.get("message")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "Championship finalized! Credited $credited winner(s) ($totalAc AC)."

            dao.updateTournamentStatus(resolvedTourId, "COMPLETED")
            syncTournaments()
            syncChampionships()
            val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            if (activeUser != null) {
                runCatching { syncUserData(activeUser.id) }
            }
            runCatching { syncTeamRewardLedgers() }

            return Result.success(
                RewardDistributionReport(
                    success = true,
                    creditedCount = credited,
                    totalDistributedAc = totalAc,
                    participantStatuses = emptyMap(),
                    message = msg
                )
            )
        } finally {
            inFlightFinancialOps.remove(opKey)
        }
    }

    suspend fun syncTeamRewardLedgers() {
        val teams = runCatching { dao.getAllTeamsOnce() }.getOrDefault(emptyList())
        val teamIds = teams.map { it.id.trim() }.filter { it.isNotBlank() }.distinct()
        if (teamIds.isEmpty()) return
        remote.fetchTeamWalletAccounts(teamIds).onSuccess { _teamWalletAccounts.value = it }
        remote.fetchTeamRewardLedger(teamIds).onSuccess { _teamRewardLedger.value = it }
    }

    suspend fun recordTournamentResults(
        tournamentId: String,
        matchId: String?,
        results: List<TournamentResultEntity>
    ) {
        val dtos = results.map { r ->
            TournamentResultDto(
                id = r.id,
                tournamentId = tournamentId,
                winnerTeamName = r.teamOrPlayerName,
                kills = r.kills,
                rank = r.rank,
                prizeAmountAc = kotlin.math.round(r.prizeWon).toInt()
            )
        }
        val remoteRes = remote.recordTournamentResults(dtos)
        if (remoteRes.isSuccess) {
            dao.insertResults(results)
        }
    }

    // ========================================================================
    // CHAT & SUPPORT
    // ========================================================================

    suspend fun checkRevoraAiHealth(): Result<RevoraAiResponseDto> {
        ensureCurrentUserNotRestricted("use Revora AI").onFailure { return Result.failure(it) }
        return remote.checkRevoraAiHealth()
    }

    suspend fun askRevoraAi(
        question: String,
        language: String = "auto",
        history: List<RevoraAiTurnDto> = emptyList()
    ): Result<RevoraAiResponseDto> {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) {
            return Result.failure(Exception("Please enter a question for Revora AI."))
        }
        ensureCurrentUserNotRestricted("use Revora AI").onFailure { return Result.failure(it) }
        val normalizedLang = when (language.trim().lowercase()) {
            "hi", "hindi" -> "hi"
            "hinglish", "hi-en" -> "hinglish"
            "en", "english" -> "en"
            else -> "auto"
        }
        return remote.askRevoraAi(
            question = cleanQuestion.take(1200),
            language = normalizedLang,
            history = history.takeLast(10)
        )
    }

    suspend fun sendChatMessage(
        channelType: String,
        channelId: String,
        sender: UserEntity,
        text: String
    ): Result<ChatMessageEntity> {
        val cleanType = channelType.trim().uppercase()
        if (sender.id.isBlank()) {
            return Result.failure(Exception("Unauthorized: Authenticated sender is required."))
        }
        val activeSessionUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeSessionUser != null && !activeSessionUser.id.equals(sender.id, ignoreCase = true)) {
            return Result.failure(Exception("Unauthorized: Sender ID (${sender.id}) does not match authenticated user (${activeSessionUser.id})."))
        }

        val effectiveChannelId = when (cleanType) {
            "TEAM" -> {
                val resolved = ensureAuthoritativeTeamForUser(channelId, sender, allowCreateRemote = false)
                    ?: return Result.failure(Exception("Unauthorized: Active squad membership required to send squad messages."))
                if (!isUserAuthorizedForTeamChannel(resolved, sender)) {
                    return Result.failure(Exception("Unauthorized: Only active members of this squad can send messages in squad chat."))
                }
                resolved
            }
            "GLOBAL" -> {
                val trimmed = channelId.trim()
                if (trimmed.isNotBlank() && trimmed != "global_community") {
                    return Result.failure(Exception("Validation Error: Global chat messages must use channel_id = global_community."))
                }
                "global_community"
            }
            else -> channelId.trim()
        }
        if (effectiveChannelId.isBlank()) {
            return Result.failure(Exception("Channel ID cannot be blank"))
        }

        if (cleanType == "DIRECT") {
            val authUserId = activeSessionUser?.id ?: sender.id
            if (!com.example.data.remote.SupabaseConfig.canSendDirectMessage(
                    channelId = effectiveChannelId,
                    authenticatedUserId = authUserId,
                    messageSenderId = sender.id,
                    senderIgn = sender.freeFireIgn
                )
            ) {
                return Result.failure(Exception("Unauthorized: You can only send messages in your own private conversations."))
            }
            if (isDirectChannelBlocked(effectiveChannelId, authUserId, sender.freeFireIgn)) {
                return Result.failure(Exception("You cannot send messages to this user because a block is active."))
            }
            if (!isDirectChannelAllowedByFriendship(effectiveChannelId, authUserId, sender.freeFireIgn)) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_NOT_FRIENDS))
            }
        }

        if (cleanType == "SUPPORT") {
            val isAdmin = isAuthorizedAdminRole(sender.role)
            var ticket = dao.getTicketByIdOnce(effectiveChannelId)
            if (ticket == null) {
                val remoteTicketsRes = remote.fetchSupportTicketsResult(if (isAdmin) null else sender.id)
                if (remoteTicketsRes.isSuccess) {
                    remoteTicketsRes.getOrThrow().forEach { dto ->
                        dao.insertTicket(dto.toEntity())
                    }
                    ticket = dao.getTicketByIdOnce(effectiveChannelId)
                }
            }
            if (ticket == null) {
                return Result.failure(Exception("Support ticket not found or access denied."))
            }
            if (!isAdmin && ticket.userId != sender.id) {
                return Result.failure(Exception("Unauthorized: You can only message your own support tickets."))
            }
        }

        val msg = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            channelType = cleanType,
            channelId = effectiveChannelId,
            senderId = sender.id,
            senderName = sender.freeFireIgn.ifEmpty { sender.fullName },
            senderRole = sender.role,
            message = text.trim(),
            timestamp = System.currentTimeMillis()
        )
        return sendChatMessageEntity(msg)
    }

    suspend fun uploadChatImage(
        channelType: String,
        channelId: String,
        userId: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> {
        if (imageBytes.isEmpty()) {
            Log.e(tag, "uploadChatImage rejected: empty byte payload for $fileName")
            return Result.failure(Exception("Selected image is empty or unreadable."))
        }
        if (imageBytes.size > RevoraMediaCategory.CHAT_IMAGE.maxBytes) {
            Log.e(tag, "uploadChatImage rejected: payload (${imageBytes.size} bytes) exceeds ${RevoraMediaCategory.CHAT_IMAGE.maxBytes}")
            return Result.failure(
                Exception("Selected image exceeds the 4 MB chat image limit. Please select a smaller image.")
            )
        }
        val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val effectiveUid = userId.trim().ifBlank { activeUser?.id.orEmpty() }
        if (effectiveUid.isBlank()) {
            Log.e(tag, "uploadChatImage rejected: no authenticated user ID for $fileName")
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        return storageProvider.uploadChatMedia(
            userId = effectiveUid,
            channelType = channelType,
            channelId = channelId,
            fileName = fileName,
            imageBytes = imageBytes
        )
    }

    suspend fun sendChatMessageWithImage(
        channelType: String,
        channelId: String,
        sender: UserEntity,
        text: String,
        imageUrl: String,
        thumbnailUrl: String = imageUrl,
        messageId: String = UUID.randomUUID().toString(),
        skipQuotaCheck: Boolean = false
    ): Result<ChatMessageEntity> {
        val cleanType = channelType.trim().uppercase()
        if (sender.id.isBlank()) {
            return Result.failure(Exception("Unauthorized: Authenticated sender is required."))
        }
        val activeSessionUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeSessionUser != null && !activeSessionUser.id.equals(sender.id, ignoreCase = true)) {
            return Result.failure(
                Exception("Unauthorized: Sender ID (${sender.id}) does not match authenticated user (${activeSessionUser.id}).")
            )
        }

        // Check daily image upload quota (Max 3 per day for regular players) unless retrying an already-uploaded image
        val isAdmin = isAuthorizedAdminRole(sender.role)
        if (!isAdmin && !skipQuotaCheck) {
            val quotaRes = remote.checkAndIncrementChatImageQuota(sender.id)
            if (quotaRes.isFailure) {
                return Result.failure(quotaRes.exceptionOrNull() ?: Exception("You've reached your daily limit of 3 chat images. Try again tomorrow."))
            }
        }

        val effectiveChannelId = when (cleanType) {
            "TEAM" -> {
                val resolved = ensureAuthoritativeTeamForUser(channelId, sender, allowCreateRemote = false)
                    ?: return Result.failure(Exception("Unauthorized: Active squad membership required to send squad messages."))
                if (!isUserAuthorizedForTeamChannel(resolved, sender)) {
                    return Result.failure(Exception("Unauthorized: Only active members of this squad can send messages in squad chat."))
                }
                resolved
            }
            "GLOBAL" -> "global_community"
            else -> channelId.trim()
        }
        if (effectiveChannelId.isBlank()) {
            return Result.failure(Exception("Channel ID cannot be blank"))
        }

        if (cleanType == "DIRECT") {
            val authUserId = activeSessionUser?.id ?: sender.id
            if (!com.example.data.remote.SupabaseConfig.canSendDirectMessage(
                    channelId = effectiveChannelId,
                    authenticatedUserId = authUserId,
                    messageSenderId = sender.id,
                    senderIgn = sender.freeFireIgn
                )
            ) {
                return Result.failure(Exception("Unauthorized: You can only send messages in your own private conversations."))
            }
            if (isDirectChannelBlocked(effectiveChannelId, authUserId, sender.freeFireIgn)) {
                return Result.failure(Exception("You cannot send messages to this user because a block is active."))
            }
            if (!isDirectChannelAllowedByFriendship(effectiveChannelId, authUserId, sender.freeFireIgn)) {
                return Result.failure(Exception("You can chat only after your friend request is accepted."))
            }
        }

        val cleanMessageId = messageId.trim().removePrefix("sending_").takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString()

        val msg = ChatMessageEntity(
            id = cleanMessageId,
            channelType = cleanType,
            channelId = effectiveChannelId,
            senderId = sender.id,
            senderName = sender.freeFireIgn.ifEmpty { sender.fullName },
            senderRole = sender.role,
            message = text.trim().ifBlank { "[Image]" },
            timestamp = System.currentTimeMillis(),
            imageUrl = imageUrl.trim(),
            thumbnailUrl = thumbnailUrl.trim().ifBlank { imageUrl.trim() }
        )
        return sendChatMessageEntity(msg)
    }

    private suspend fun sendChatMessageEntity(msg: ChatMessageEntity): Result<ChatMessageEntity> {
        ensureCurrentUserNotRestricted("send messages").onFailure { return Result.failure(it) }
        val remoteRes = remote.sendChatMessage(
            ChatMessageDto(
                id = msg.id,
                senderId = msg.senderId,
                channelType = msg.channelType,
                channelId = msg.channelId,
                senderName = msg.senderName,
                senderRole = msg.senderRole,
                message = msg.message,
                imageUrl = msg.imageUrl,
                thumbnailUrl = msg.thumbnailUrl
            )
        )
        return if (remoteRes.isSuccess) {
            dao.insertChatMessage(msg)
            Result.success(msg)
        } else {
            val ex = remoteRes.exceptionOrNull() ?: Exception("Failed to send message to server")
            val errorDomain = if (msg.channelType.equals("DIRECT", ignoreCase = true)) {
                RevoraErrorHandler.ErrorDomain.DIRECT_CHAT
            } else {
                RevoraErrorHandler.ErrorDomain.GENERAL
            }
            Log.e(
                tag,
                "sendChatMessageEntity failed [id=${msg.id}, type=${msg.channelType}, channel=${msg.channelId}, hasImage=${!msg.imageUrl.isNullOrBlank()}]: ${ex.message}",
                ex
            )
            val mapped = RevoraErrorHandler.toUserMessage(ex, errorDomain)
            Result.failure(Exception(mapped, ex))
        }
    }

    /**
     * Reconciles incoming chat messages against local soft-deleted rows and the permanent deleted registry
     * so cached messages, polling syncs, or realtime updates can NEVER restore deleted content.
     */
    private suspend fun reconcileAndInsertChatMessages(incoming: List<ChatMessageEntity>): List<ChatMessageEntity> {
        if (incoming.isEmpty()) return emptyList()
        val localDeletedById = runCatching {
            dao.getDeletedChatMessagesOnce().associateBy { it.id }
        }.getOrDefault(emptyMap())

        val reconciled = incoming.map { entity ->
            val localDeleted = localDeletedById[entity.id]
            val isDeletedAnywhere = entity.isDeleted ||
                localDeleted != null ||
                com.example.data.remote.SupabaseConfig.isMessagePermanentlyDeleted(entity.id) ||
                entity.message.equals("This message was deleted by the user.", ignoreCase = true) ||
                entity.message.equals("This message was deleted by the admin.", ignoreCase = true)

            if (isDeletedAnywhere) {
                val byAdmin = entity.message.equals("This message was deleted by the admin.", ignoreCase = true) ||
                    localDeleted?.message?.equals("This message was deleted by the admin.", ignoreCase = true) == true ||
                    com.example.data.remote.SupabaseConfig.isMessageDeletedByAdmin(entity.id)
                val placeholder = if (byAdmin) {
                    "This message was deleted by the admin."
                } else {
                    "This message was deleted by the user."
                }
                com.example.data.remote.SupabaseConfig.markMessagePermanentlyDeleted(
                    messageId = entity.id,
                    byAdmin = byAdmin,
                    context = appContext
                )
                entity.copy(
                    isDeleted = true,
                    message = placeholder,
                    imageUrl = null,
                    thumbnailUrl = null,
                    timestamp = localDeleted?.timestamp?.takeIf { it > 0L } ?: entity.timestamp,
                    deletedAt = entity.deletedAt ?: localDeleted?.deletedAt ?: System.currentTimeMillis(),
                    deletedBy = entity.deletedBy ?: localDeleted?.deletedBy
                )
            } else {
                entity
            }
        }
        dao.insertChatMessages(reconciled)
        return reconciled
    }

    suspend fun deleteChatMessage(messageId: String, currentUserId: String): Result<Unit> {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception("Invalid message ID."))
        }
        val localMsg = dao.getChatMessageByIdOnce(cleanId)
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val isAdmin = currentUser != null && isAuthorizedAdminRole(currentUser.role)
        if (localMsg != null &&
            localMsg.senderId.isNotBlank() &&
            !localMsg.senderId.equals(currentUserId, ignoreCase = true) &&
            !isAdmin
        ) {
            return Result.failure(Exception("You can only delete your own messages."))
        }

        val placeholder = "This message was deleted by the user."
        val remoteRes = remote.deleteChatMessage(cleanId)
        if (remoteRes.isFailure) {
            val err = remoteRes.exceptionOrNull() ?: Exception("Failed to delete message on server.")
            return Result.failure(err)
        }
        com.example.data.remote.SupabaseConfig.markMessagePermanentlyDeleted(
            messageId = cleanId,
            byAdmin = false,
            context = appContext
        )
        dao.markChatMessageDeleted(
            messageId = cleanId,
            deletedBy = currentUserId,
            placeholder = placeholder
        )
        return Result.success(Unit)
    }

    suspend fun adminModerateChatMessage(messageId: String, reason: String, adminUserId: String): Result<Unit> {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception("Invalid message ID."))
        }
        val placeholder = "This message was deleted by the admin."
        val remoteRes = remote.adminModerateChatMessage(cleanId, reason)
        if (remoteRes.isFailure) {
            val err = remoteRes.exceptionOrNull() ?: Exception("Failed to moderate message on server.")
            return Result.failure(err)
        }
        com.example.data.remote.SupabaseConfig.markMessagePermanentlyDeleted(
            messageId = cleanId,
            byAdmin = true,
            context = appContext
        )
        dao.markChatMessageDeleted(
            messageId = cleanId,
            deletedBy = adminUserId,
            placeholder = placeholder
        )
        return Result.success(Unit)
    }

    suspend fun markConversationMessagesSeen(
        channelType: String,
        channelId: String,
        lastSeenMessageId: String? = null,
        context: Context? = null,
        seenAtEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanType = channelType.trim().uppercase()
        val cleanChannel = channelId.trim().lowercase()
        val effectiveTs = maxOf(seenAtEpochMs, System.currentTimeMillis())
        val underscoreKey = "${cleanType.lowercase()}_$cleanChannel"
        val colonKey = if (cleanType == "GLOBAL") "global::global" else "${cleanType.lowercase()}::$cleanChannel"
        com.example.data.remote.SupabaseConfig.markConversationSeen(
            channelKey = underscoreKey,
            timestampMs = effectiveTs,
            context = context
        )
        com.example.data.remote.SupabaseConfig.markConversationSeen(
            channelKey = colonKey,
            timestampMs = effectiveTs,
            context = context
        )
        remote.markConversationMessagesSeen(cleanType, cleanChannel, lastSeenMessageId, effectiveTs)
    }

    suspend fun syncChatReadReceipts(userId: String? = null, context: Context? = null) {
        val resolvedUserId = userId?.takeIf { it.isNotBlank() }
            ?: (dao.getCurrentUserOnce() ?: _sessionUser.value)?.id
            ?: return
        val receipts = remote.fetchChatReadReceipts(resolvedUserId).getOrDefault(emptyList())
        for (receipt in receipts) {
            val epoch = receipt.lastSeenEpochMs
            if (epoch <= 0L) continue
            val rawKey = receipt.channelKey.trim().lowercase()
            if (rawKey.isBlank()) continue
            val underscoreVariant = when {
                rawKey == "global::global" || rawKey == "global::global_community" -> "global_global_community"
                rawKey.startsWith("team::") -> "team_${rawKey.removePrefix("team::")}"
                rawKey.startsWith("direct::") -> "direct_${rawKey.removePrefix("direct::")}"
                else -> rawKey.replace("::", "_")
            }
            if (receipt.userId.isBlank() || receipt.userId.equals(resolvedUserId, ignoreCase = true)) {
                com.example.data.remote.SupabaseConfig.markConversationSeen(rawKey, epoch, context)
                com.example.data.remote.SupabaseConfig.markConversationSeen(underscoreVariant, epoch, context)
            } else {
                com.example.data.remote.SupabaseConfig.recordPeerSeenReceipt(rawKey, epoch, context)
                com.example.data.remote.SupabaseConfig.recordPeerSeenReceipt(underscoreVariant, epoch, context)
            }
        }
    }

    suspend fun syncChatMessages(channelType: String, channelId: String): Result<List<ChatMessageEntity>> {
        val cleanType = channelType.trim().uppercase()
        val effectiveChannelId = if (cleanType == "GLOBAL" && channelId.isBlank()) "global_community" else channelId.trim()
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value

        if (cleanType == "GLOBAL") {
            if (effectiveChannelId != "global_community") {
                return Result.failure(Exception("Validation Error: Global chat requires channel_id = global_community."))
            }
        } else if (cleanType == "DIRECT") {
            if (effectiveChannelId.isBlank()) {
                return Result.failure(Exception("Direct conversation channel ID is required."))
            }
            if (currentUser == null) {
                return Result.failure(Exception("Authentication required to sync private messages."))
            }
            if (!com.example.data.remote.SupabaseConfig.isAuthorizedForDirectChannel(
                    effectiveChannelId,
                    currentUser.id,
                    currentUser.freeFireIgn
                )
            ) {
                return Result.failure(Exception("Unauthorized: Cannot access another user's private conversation."))
            }
        } else if (cleanType == "TEAM") {
            if (effectiveChannelId.isBlank()) {
                return Result.failure(Exception("Squad channel ID is required."))
            }
            if (currentUser == null) {
                return Result.failure(Exception("Authentication required to sync squad messages."))
            }
            if (!isUserAuthorizedForTeamChannel(effectiveChannelId, currentUser)) {
                return Result.failure(Exception("Unauthorized: Only active members of this squad can read squad chat messages."))
            }
        } else if (cleanType == "SUPPORT") {
            if (effectiveChannelId.isBlank()) {
                return Result.failure(Exception("Support ticket ID is required."))
            }
            if (currentUser == null) {
                return Result.failure(Exception("Authentication required to sync support messages."))
            }
            val isAdmin = isAuthorizedAdminRole(currentUser.role)
            val ticket = dao.getTicketByIdOnce(effectiveChannelId)
            if (!isAdmin && (ticket == null || ticket.userId != currentUser.id)) {
                return Result.failure(Exception("Unauthorized: Cannot access another user's support conversation."))
            }
        }
        val dtos = remote.getChatMessages(cleanType, effectiveChannelId)
        if (dtos.isNotEmpty()) {
            val entities = dtos
                .filter { dto ->
                    dto.channelType.equals(cleanType, ignoreCase = true) &&
                        dto.channelId == effectiveChannelId &&
                        (cleanType != "DIRECT" || currentUser != null && com.example.data.remote.SupabaseConfig.isAuthorizedForDirectChannel(
                            dto.channelId,
                            currentUser.id,
                            currentUser.freeFireIgn
                        ))
                }
                .map { it.toEntity() }
            val saved = reconcileAndInsertChatMessages(entities)
            return Result.success(saved)
        }
        return Result.success(emptyList())
    }

    suspend fun syncAllDirectMessages(): Result<List<ChatMessageEntity>> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception("Authentication required to sync private conversations."))
        val dtos = remote.getAllDirectMessagesForCurrentUser()
        if (dtos.isNotEmpty()) {
            val entities = dtos
                .filter { dto ->
                    dto.channelType.equals("DIRECT", ignoreCase = true) &&
                        com.example.data.remote.SupabaseConfig.isAuthorizedForDirectChannel(
                            dto.channelId,
                            currentUser.id,
                            currentUser.freeFireIgn
                        )
                }
                .map { it.toEntity() }
            val saved = reconcileAndInsertChatMessages(entities)
            return Result.success(saved)
        }
        return Result.success(emptyList())
    }

    suspend fun searchPlayersDirectory(query: String): Result<List<UserEntity>> {
        return try {
            val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            val dtos = remote.searchPublicPlayers(query)
            val entities = dtos
                .filter { dto ->
                    currentUser == null ||
                        (dto.id != currentUser.id &&
                            !dto.freeFireIgn.orEmpty().equals(currentUser.freeFireIgn, ignoreCase = true))
                }
                .map { dto ->
                    val entity = dto.toEntity().copy(email = "", mobileNumber = "")
                    com.example.data.remote.SupabaseConfig.registerUserAvatar(
                        entity.id,
                        entity.freeFireIgn,
                        entity.avatarUrl
                    )
                    entity
                }
            Result.success(entities)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createSupportTicket(
        user: UserEntity,
        category: String,
        title: String,
        description: String
    ): Result<SupportTicketEntity> {
        ensureCurrentUserNotRestricted("create support tickets").onFailure { return Result.failure(it) }
        val ticketId = UUID.randomUUID().toString()
        val remoteRes = remote.createSupportTicket(
            SupportTicketDto(
                id = ticketId,
                userId = user.id,
                subject = title.trim(),
                category = category.trim(),
                description = description.trim(),
                status = "OPEN"
            )
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to create support ticket on server.")
            )
        }
        val confirmedDto = remoteRes.getOrThrow()
        val ticket = SupportTicketEntity(
            id = confirmedDto.id.ifBlank { ticketId },
            userId = user.id,
            userName = user.fullName,
            category = confirmedDto.category.ifBlank { category.trim() },
            title = confirmedDto.subject.ifBlank { title.trim() },
            description = confirmedDto.description.ifBlank { description.trim() },
            status = confirmedDto.status.ifBlank { "OPEN" }
        )
        dao.insertTicket(ticket)
        return Result.success(ticket)
    }

    suspend fun updateTicketStatus(ticketId: String, status: String): Result<Unit> {
        val res = remote.updateSupportTicketStatus(ticketId, status)
        if (res.isFailure) {
            return Result.failure(
                res.exceptionOrNull() ?: Exception("Failed to update support ticket status on server.")
            )
        }
        dao.updateTicketStatus(ticketId, status)
        return Result.success(Unit)
    }

    // ========================================================================
    // TEAMS & SQUADS
    // ========================================================================

    suspend fun createTeam(
        name: String,
        tag: String,
        leader: UserEntity,
        logoUrl: String = ""
    ): Result<TeamEntity> {
        ensureCurrentUserNotRestricted("create squads").onFailure { return Result.failure(it) }
        val cleanName = name.trim()
        val cleanTag = tag.trim().ifBlank { "RV" }
        if (cleanName.isBlank()) {
            return Result.failure(Exception("Please enter a valid squad name."))
        }

        // 1. Enforce One Active Squad Per Player: check if user already belongs to another squad
        val allLocalTeams = dao.getAllTeamsOnce()
        val allLocalMembers = dao.getAllTeamMembersOnce()
        val existingMembershipTeamId = allLocalMembers.firstOrNull {
            it.userId.isNotBlank() && it.userId.equals(leader.id, ignoreCase = true)
        }?.teamId
        val existingLedTeam = allLocalTeams.firstOrNull {
            it.leaderUserId.equals(leader.id, ignoreCase = true)
        } ?: existingMembershipTeamId?.let { tid -> allLocalTeams.firstOrNull { it.id == tid } }

        if (existingLedTeam != null && !existingLedTeam.name.equals(cleanName, ignoreCase = true)) {
            if (!existingLedTeam.leaderUserId.equals(leader.id, ignoreCase = true)) {
                return Result.failure(
                    Exception("You are already a member of '${existingLedTeam.name}'. Leave your current squad before creating a new squad.")
                )
            }
        }

        // 2. Enforce Case-Insensitive Unique Squad Name across other leaders
        val nameTakenByOther = allLocalTeams.firstOrNull {
            it.name.equals(cleanName, ignoreCase = true) &&
                it.leaderUserId.isNotBlank() &&
                !it.leaderUserId.equals(leader.id, ignoreCase = true)
        }
        if (nameTakenByOther != null) {
            return Result.failure(Exception("Squad name '$cleanName' is already taken. Please choose a unique squad name."))
        }

        val preferredId = existingLedTeam?.id ?: UUID.randomUUID().toString()
        val remoteRes = remote.createTeam(
            name = cleanName,
            tag = cleanTag,
            leaderUserId = leader.id,
            preferredTeamId = preferredId,
            logoUrl = logoUrl
        )
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to create squad on server."))
        }
        val authoritativeId = remoteRes.getOrNull()?.id ?: preferredId
        if (logoUrl.isNotBlank()) {
            com.example.data.remote.SupabaseConfig.registerTeamLogo(authoritativeId, cleanName, logoUrl)
        }
        val teamEntity = TeamEntity(
            id = authoritativeId,
            name = cleanName,
            tag = cleanTag,
            leaderUserId = leader.id,
            leaderIgn = leader.freeFireIgn
        )
        dao.insertTeam(teamEntity)

        val currentMembers = dao.getTeamMembersOnce(authoritativeId)
        if (currentMembers.none { it.userId == leader.id || it.role == "LEADER" }) {
            val leaderMember = TeamMemberEntity(
                id = UUID.randomUUID().toString(),
                teamId = authoritativeId,
                userId = leader.id,
                ign = leader.freeFireIgn.ifBlank { leader.username.ifBlank { "Leader" } },
                uid = leader.freeFireUid.ifBlank { "Verified" },
                role = "LEADER"
            )
            dao.insertTeamMember(leaderMember)
        }
        val updatedLeader = leader.copy(teamName = cleanName)
        if (_sessionUser.value?.id == updatedLeader.id) {
            _sessionUser.value = updatedLeader
        }
        dao.updateUser(updatedLeader)
        remote.updateUserProfile(
            userId = leader.id,
            ign = leader.freeFireIgn,
            uid = leader.freeFireUid,
            mode = leader.preferredMode,
            teamName = cleanName
        )
        // Automatically ensure newly created squads (not edits/renames of existing teams) are discoverable in Find Your Squad
        if (existingLedTeam == null) {
            runCatching {
                val defaultPost = SquadRecruitmentPostDto(
                    id = "recruit_$authoritativeId",
                    teamId = authoritativeId,
                    teamName = cleanName,
                    teamTag = cleanTag,
                    teamLogoUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(logoUrl),
                    leaderUserId = leader.id,
                    leaderIgn = leader.freeFireIgn.ifBlank { leader.username },
                    requiredRoles = listOf("Assault", "Sniper", "Support"),
                    preferredMode = leader.preferredMode.ifBlank { "BR Squad" },
                    gameMode = leader.preferredMode.ifBlank { "BR Squad" },
                    description = "Official $cleanName [$cleanTag] squad roster open for competitive players.",
                    openSlots = 3,
                    isRecruiting = true,
                    isOpen = true
                )
                upsertSquadRecruitmentPost(defaultPost)
            }
        }
        return Result.success(teamEntity)
    }

    suspend fun leaveSquad(teamId: String): Result<Unit> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val cleanTeamId = teamId.trim()

        val allMembers = dao.getAllTeamMembersOnce()
        val matchingMemberships = allMembers.filter {
            (cleanTeamId.isBlank() || it.teamId == cleanTeamId) &&
                (it.userId.equals(currentUser.id, ignoreCase = true) ||
                    (currentUser.freeFireIgn.isNotBlank() && it.ign.equals(currentUser.freeFireIgn, ignoreCase = true)))
        }
        val resolvedTeamId = cleanTeamId.ifBlank { matchingMemberships.firstOrNull()?.teamId.orEmpty() }

        remote.leaveSquad(resolvedTeamId)

        matchingMemberships.forEach { member ->
            runCatching { dao.removeTeamMember(member.id) }
        }

        // If user was the leader of this squad, either transfer leadership to next member or unpublish recruitment
        if (resolvedTeamId.isNotBlank()) {
            val remaining = dao.getTeamMembersOnce(resolvedTeamId)
            val localTeam = dao.getTeamByIdOnce(resolvedTeamId)
            if (localTeam != null && localTeam.leaderUserId.equals(currentUser.id, ignoreCase = true)) {
                val nextLeader = remaining.firstOrNull { !it.userId.equals(currentUser.id, ignoreCase = true) }
                if (nextLeader != null) {
                    dao.insertTeamMember(nextLeader.copy(role = "LEADER"))
                    dao.insertTeam(
                        localTeam.copy(
                            leaderUserId = nextLeader.userId,
                            leaderIgn = nextLeader.ign
                        )
                    )
                } else {
                    dao.deleteTeamById(resolvedTeamId)
                    _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.filterNot { it.teamId == resolvedTeamId }
                }
            }
        }

        val updatedUser = currentUser.copy(teamName = "")
        if (_sessionUser.value?.id == updatedUser.id) {
            _sessionUser.value = updatedUser
        }
        dao.updateUser(updatedUser)
        runCatching {
            remote.updateUserProfile(
                userId = updatedUser.id,
                ign = updatedUser.freeFireIgn,
                uid = updatedUser.freeFireUid,
                mode = updatedUser.preferredMode,
                teamName = ""
            )
        }
        return Result.success(Unit)
    }

    suspend fun addTeamMember(teamId: String, ign: String, uid: String): Result<TeamMemberEntity> {
        if (teamId.isBlank()) {
            return Result.failure(Exception("No active squad found."))
        }
        val localTeam = dao.getTeamByIdOnce(teamId)
        val leaderUser = localTeam?.let { dao.getUserById(it.leaderUserId) }
        val resolvedTeamId = if (leaderUser != null) {
            ensureAuthoritativeTeamForUser(teamId, leaderUser, allowCreateRemote = false)
                ?: return Result.failure(Exception("Squad no longer exists on server."))
        } else {
            teamId
        }
        if (resolvedTeamId.isBlank()) {
            return Result.failure(Exception("Squad no longer exists on server."))
        }
        val remoteMemberRes = remote.addTeamMemberByIgnOrUid(resolvedTeamId, ign, uid, "MEMBER")
        if (remoteMemberRes.isFailure) {
            return Result.failure(remoteMemberRes.exceptionOrNull() ?: Exception("Failed to add teammate on server."))
        }
        val remoteMember = remoteMemberRes.getOrNull()
        val member = TeamMemberEntity(
            id = remoteMember?.id ?: UUID.randomUUID().toString(),
            teamId = resolvedTeamId,
            userId = remoteMember?.userId ?: UUID.randomUUID().toString(),
            ign = ign.trim(),
            uid = uid.trim(),
            role = "MEMBER"
        )
        dao.insertTeamMember(member)
        return Result.success(member)
    }

    suspend fun removeTeamMember(memberId: String): Result<Unit> {
        val remoteRes = remote.removeTeamMember(memberId)
        dao.removeTeamMember(memberId)
        return if (remoteRes.isSuccess) Result.success(Unit) else Result.success(Unit)
    }

    suspend fun setSquadViceCaptain(
        teamId: String,
        memberUserId: String,
        promote: Boolean = true
    ): Result<Unit> {
        val cleanTeamId = teamId.trim()
        val cleanMemberUserId = memberUserId.trim()
        if (cleanTeamId.isBlank() || cleanMemberUserId.isBlank()) {
            return Result.failure(Exception("Invalid squad or member."))
        }
        remote.setSquadViceCaptain(cleanTeamId, cleanMemberUserId, promote)
        val existingMembers = dao.getTeamMembersOnce(cleanTeamId)
        val updatedMembers = existingMembers.map { m ->
            when {
                m.userId == cleanMemberUserId -> m.copy(role = if (promote) "VICE_CAPTAIN" else "MEMBER")
                promote && m.role.equals("VICE_CAPTAIN", ignoreCase = true) -> m.copy(role = "MEMBER")
                else -> m
            }
        }
        dao.reconcileTeamMembers(cleanTeamId, updatedMembers)
        val vcMember = updatedMembers.firstOrNull { it.role.equals("VICE_CAPTAIN", ignoreCase = true) }
        val currentMeta = com.example.data.remote.SupabaseConfig.getSquadExtendedMeta(cleanTeamId)
        com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
            currentMeta.copy(
                teamId = cleanTeamId,
                viceCaptainUserId = vcMember?.userId.orEmpty(),
                viceCaptainIgn = vcMember?.ign.orEmpty()
            )
        )
        return Result.success(Unit)
    }

    suspend fun initiateSquadLeadershipTransfer(
        teamId: String,
        newLeaderUserId: String,
        newLeaderIgn: String = ""
    ): Result<Unit> {
        val cleanTeamId = teamId.trim()
        val cleanTargetId = newLeaderUserId.trim()
        if (cleanTeamId.isBlank() || cleanTargetId.isBlank()) {
            return Result.failure(Exception("Select a valid squad member for leadership transfer."))
        }
        remote.initiateSquadLeadershipTransfer(cleanTeamId, cleanTargetId)
        val currentMeta = com.example.data.remote.SupabaseConfig.getSquadExtendedMeta(cleanTeamId)
        com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
            currentMeta.copy(
                teamId = cleanTeamId,
                pendingLeaderUserId = cleanTargetId,
                pendingLeaderIgn = newLeaderIgn,
                pendingLeaderRequestedAt = com.example.util.DateTimeUtils.formatDateTimeIST(System.currentTimeMillis())
            )
        )
        return Result.success(Unit)
    }

    suspend fun respondSquadLeadershipTransfer(
        teamId: String,
        accept: Boolean,
        previousLeaderRole: String = "VICE_CAPTAIN"
    ): Result<Unit> {
        val cleanTeamId = teamId.trim()
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        remote.respondSquadLeadershipTransfer(cleanTeamId, accept, previousLeaderRole)
        val currentMeta = com.example.data.remote.SupabaseConfig.getSquadExtendedMeta(cleanTeamId)
        if (accept) {
            val localTeam = dao.getTeamByIdOnce(cleanTeamId)
            if (localTeam != null) {
                dao.insertTeam(
                    localTeam.copy(
                        leaderUserId = currentUser.id,
                        leaderIgn = currentUser.freeFireIgn.ifBlank { currentUser.username }
                    )
                )
            }
            val members = dao.getTeamMembersOnce(cleanTeamId)
            val updatedMembers = members.map { m ->
                when {
                    m.userId == currentUser.id -> m.copy(role = "LEADER")
                    m.role.equals("LEADER", ignoreCase = true) -> m.copy(role = previousLeaderRole)
                    else -> m
                }
            }
            dao.reconcileTeamMembers(cleanTeamId, updatedMembers)
        }
        com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
            currentMeta.copy(
                teamId = cleanTeamId,
                pendingLeaderUserId = "",
                pendingLeaderIgn = "",
                pendingLeaderRequestedAt = ""
            )
        )
        return Result.success(Unit)
    }

    /**
     * Updates or replaces a squad's profile image (and optional description).
     * Strictly enforces that ONLY the verified Squad Leader (`team.leaderUserId == currentUser.id`)
     * or an authorized Admin can update or remove the squad profile image.
     */
    suspend fun updateSquadProfileImage(
        teamId: String,
        newLogoUrl: String,
        description: String? = null
    ): Result<String> {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return Result.failure(Exception("Squad ID is required."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        val localTeam = dao.getTeamByIdOnce(cleanTeamId)
            ?: remote.fetchTeamByIdResult(cleanTeamId).getOrNull()?.let { dto ->
                val ent = dto.toEntity()
                dao.insertTeam(ent)
                ent
            }
            ?: return Result.failure(Exception("Squad not found."))

        val isLeaderOrAdmin = localTeam.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
            isAuthorizedAdmin(currentUser)
        if (!isLeaderOrAdmin) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }

        val rawTrimmed = newLogoUrl.trim()
        if (rawTrimmed.isNotBlank() && com.example.data.remote.SupabaseConfig.isLocalDeviceUri(rawTrimmed)) {
            return Result.failure(Exception("Please wait for the squad image upload to complete."))
        }
        val normalizedLogo = if (rawTrimmed.isBlank()) {
            ""
        } else {
            com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(rawTrimmed).ifBlank { rawTrimmed }
        }

        val remoteRes = remote.updateSquadLogoAndDetails(
            teamId = cleanTeamId,
            logoUrl = normalizedLogo,
            description = description
        )
        if (remoteRes.isFailure) {
            return Result.failure(
                Exception(RevoraErrorHandler.toUserMessage(remoteRes.exceptionOrNull()))
            )
        }

        com.example.data.remote.SupabaseConfig.registerTeamLogo(
            teamId = cleanTeamId,
            teamName = localTeam.name,
            rawLogoUrl = normalizedLogo,
            forceBustCache = normalizedLogo.isNotBlank(),
            allowClear = normalizedLogo.isBlank()
        )
        val refreshedLogo = com.example.data.remote.SupabaseConfig.getTeamLogo(
            teamId = cleanTeamId,
            teamName = localTeam.name,
            directUrl = normalizedLogo
        )

        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.map { post ->
            if (post.teamId == cleanTeamId) {
                post.copy(
                    teamLogoUrl = refreshedLogo,
                    description = description?.trim() ?: post.description
                )
            } else {
                post
            }
        }
        return Result.success(refreshedLogo)
    }

    suspend fun removeSquadProfileImage(teamId: String): Result<Unit> =
        updateSquadProfileImage(teamId = teamId, newLogoUrl = "").map { Unit }

    suspend fun uploadPaymentOrQrImage(
        folder: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> {
        if (imageBytes.isEmpty()) {
            return Result.failure(Exception("Selected image is empty or unreadable."))
        }
        if (imageBytes.size > SupabaseDataSource.MAX_STORAGE_IMAGE_BYTES) {
            return Result.failure(
                Exception("Selected image exceeds the 5 MB cloud storage limit. Please select a smaller image.")
            )
        }
        val cleanFolder = folder.trim().trim('/')
        if (cleanFolder.equals("deposit_screenshots", ignoreCase = true) ||
            cleanFolder.equals("deposit-screenshots", ignoreCase = true)
        ) {
            val userId = (dao.getCurrentUserOnce() ?: _sessionUser.value)?.id ?: "authenticated"
            return storageProvider.uploadMedia(
                category = RevoraMediaCategory.DEPOSIT_SCREENSHOT,
                fileName = fileName,
                imageBytes = imageBytes,
                userId = userId
            )
        }

        var activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser != null) {
            val isAdminOnlyFolder = cleanFolder.equals("admin_qr", ignoreCase = true) ||
                cleanFolder.equals("home_banners", ignoreCase = true)
            val isOrganizerOrAdminFolder = cleanFolder.equals("tournament-banners", ignoreCase = true) ||
                cleanFolder.equals("tournament_banners", ignoreCase = true)
            if (isAdminOnlyFolder && !isAuthorizedAdmin(activeUser)) {
                activeUser = resolveAuthenticatedUserWithFreshRole()
                if (!isAuthorizedAdmin(activeUser)) {
                    return Result.failure(
                        Exception("Unauthorized: Only an authorized Admin can upload to $cleanFolder.")
                    )
                }
            } else if (isOrganizerOrAdminFolder && !isAuthorizedOrganizerOrAdmin(activeUser)) {
                activeUser = resolveAuthenticatedUserWithFreshRole()
                if (!isAuthorizedOrganizerOrAdmin(activeUser)) {
                    return Result.failure(
                        Exception("Unauthorized: Only an authorized Admin or Organizer can upload tournament banners.")
                    )
                }
            }
        }

        val category = RevoraMediaCategory.fromLegacyFolder(cleanFolder)
        return storageProvider.uploadMedia(
            category = category,
            fileName = fileName,
            imageBytes = imageBytes,
            userId = activeUser?.id ?: ""
        )
    }

    // ========================================================================
    // HOME BANNERS
    // ========================================================================

    suspend fun syncHomeBanners() {
        try {
            dao.deleteSeededDemoBanners()
            val remoteBannersRes = remote.fetchHomeBannersResult()
            if (remoteBannersRes.isSuccess) {
                val remoteBanners = remoteBannersRes.getOrThrow()
                dao.reconcileHomeBanners(remoteBanners.map { it.toEntity() })
            }
        } catch (e: Exception) {
            Log.w(tag, "Sync home banners failed: ${e.message}")
        }
    }

    suspend fun createHomeBanner(banner: com.example.data.local.HomeBannerEntity): Result<Unit> {
        var activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser != null && !isAuthorizedAdmin(activeUser)) {
            activeUser = resolveAuthenticatedUserWithFreshRole()
            if (!isAuthorizedAdmin(activeUser)) {
                return Result.failure(
                    Exception("Unauthorized: Only an authorized Admin can publish home banners.")
                )
            }
        }
        if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(banner.imageUrl)) {
            return Result.failure(
                Exception("Banner image upload did not complete. Please upload the banner image to Supabase Storage or provide a valid HTTPS URL.")
            )
        }
        val normalizedUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
            banner.imageUrl.ifBlank { banner.storagePath }
        )
        if (!com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(normalizedUrl)) {
            return Result.failure(
                Exception("Please upload a banner image to Supabase Storage or provide a valid HTTPS image URL before publishing.")
            )
        }
        val resolvedStoragePath = banner.storagePath.trim().ifBlank {
            com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(normalizedUrl)
        }
        val destType = banner.destinationType
        val destValue = banner.destinationValue
        val normalizedBanner = banner.copy(
            imageUrl = normalizedUrl,
            storagePath = resolvedStoragePath,
            explicitDestinationType = destType,
            explicitDestinationValue = destValue,
            targetTournamentId = com.example.data.local.HomeBannerEntity.encodeDestination(destType, destValue)
        )
        val dto = com.example.data.remote.dto.HomeBannerDto(
            id = normalizedBanner.id,
            imageUrl = normalizedBanner.imageUrl,
            storagePath = normalizedBanner.storagePath,
            title = normalizedBanner.title,
            destinationType = destType,
            destinationValue = destValue,
            subtitle = normalizedBanner.subtitle,
            prizePoolAc = normalizedBanner.prizePoolAc,
            entryFeeAc = normalizedBanner.entryFeeAc,
            targetTournamentId = normalizedBanner.targetTournamentId,
            displayOrder = normalizedBanner.displayOrder,
            isActive = normalizedBanner.isActive,
            createdBy = normalizedBanner.createdBy ?: activeUser?.id
        )
        val res = remote.createHomeBanner(dto)
        if (res.isFailure) {
            if (resolvedStoragePath.startsWith("home_banners/")) {
                remote.deleteImageFromStorage(
                    bucketName = com.example.data.remote.SupabaseConfig.PUBLIC_ASSETS_BUCKET,
                    storagePath = resolvedStoragePath
                )
            }
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to create banner on server."))
        }
        dao.insertHomeBanner(normalizedBanner)
        syncHomeBanners()
        return Result.success(Unit)
    }

    suspend fun updateHomeBanner(banner: com.example.data.local.HomeBannerEntity): Result<Unit> {
        var activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (activeUser != null && !isAuthorizedAdmin(activeUser)) {
            activeUser = resolveAuthenticatedUserWithFreshRole()
            if (!isAuthorizedAdmin(activeUser)) {
                return Result.failure(
                    Exception("Unauthorized: Only an authorized Admin can update home banners.")
                )
            }
        }
        if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(banner.imageUrl)) {
            return Result.failure(
                Exception("Banner image upload did not complete. Please upload the banner image to Supabase Storage or provide a valid HTTPS URL.")
            )
        }
        val normalizedUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
            banner.imageUrl.ifBlank { banner.storagePath }
        )
        if (!com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(normalizedUrl)) {
            return Result.failure(
                Exception("Please upload a banner image to Supabase Storage or provide a valid HTTPS image URL.")
            )
        }
        val resolvedStoragePath = banner.storagePath.trim().ifBlank {
            com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(normalizedUrl)
        }
        val destType = banner.destinationType
        val destValue = banner.destinationValue
        val normalizedBanner = banner.copy(
            imageUrl = normalizedUrl,
            storagePath = resolvedStoragePath,
            explicitDestinationType = destType,
            explicitDestinationValue = destValue,
            targetTournamentId = com.example.data.local.HomeBannerEntity.encodeDestination(destType, destValue)
        )
        val dto = com.example.data.remote.dto.HomeBannerDto(
            id = normalizedBanner.id,
            imageUrl = normalizedBanner.imageUrl,
            storagePath = normalizedBanner.storagePath,
            title = normalizedBanner.title,
            destinationType = destType,
            destinationValue = destValue,
            subtitle = normalizedBanner.subtitle,
            prizePoolAc = normalizedBanner.prizePoolAc,
            entryFeeAc = normalizedBanner.entryFeeAc,
            targetTournamentId = normalizedBanner.targetTournamentId,
            displayOrder = normalizedBanner.displayOrder,
            isActive = normalizedBanner.isActive
        )
        val res = remote.updateHomeBanner(dto)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to update banner on server."))
        }
        dao.updateHomeBanner(normalizedBanner)
        syncHomeBanners()
        return Result.success(Unit)
    }

    suspend fun deleteHomeBanner(bannerId: String): Result<Unit> {
        val res = remote.deleteHomeBanner(bannerId)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to delete banner on server."))
        }
        dao.deleteHomeBanner(bannerId)
        syncHomeBanners()
        return Result.success(Unit)
    }

    // ========================================================================
    // FRIEND REQUESTS & DIRECT CHAT FRIENDSHIP GATE (Part 4)
    // ========================================================================

    suspend fun syncFriendRequests(userId: String? = null): Result<List<FriendRequestDto>> {
        val resolvedUserId = userId ?: (dao.getCurrentUserOnce() ?: _sessionUser.value)?.id.orEmpty()
        if (resolvedUserId.isBlank()) {
            return Result.success(emptyList())
        }
        val res = remote.fetchFriendRequests(resolvedUserId)
        if (res.isSuccess) {
            val list = res.getOrThrow()
            val existingIgnMap = _friendRequests.value.flatMap { req ->
                listOfNotNull(
                    req.effectiveSenderId.takeIf { it.isNotBlank() }?.let { it to req.senderIgn },
                    req.effectiveRecipientId.takeIf { it.isNotBlank() }?.let { it to req.recipientIgn }
                )
            }.filter { it.second != null && it.second!!.isNotBlank() }.toMap()

            val missingIds = list.flatMap { listOf(it.effectiveSenderId, it.effectiveRecipientId) }
                .filter { it.isNotBlank() && com.example.util.TournamentUtils.isValidUuid(it) }
                .distinct()

            val profilesMap = if (missingIds.isNotEmpty()) {
                runCatching { remote.fetchPublicPlayerProfilesByIds(missingIds).getOrDefault(emptyMap()) }.getOrDefault(emptyMap())
            } else emptyMap()

            val enriched = list.map { req ->
                val sId = req.effectiveSenderId
                val rId = req.effectiveRecipientId
                val sIgn = req.senderIgn?.takeIf { it.isNotBlank() }
                    ?: profilesMap[sId]?.freeFireIgn?.takeIf { it.isNotBlank() }
                    ?: existingIgnMap[sId]
                    ?: dao.getUserById(sId)?.freeFireIgn
                val rIgn = req.recipientIgn?.takeIf { it.isNotBlank() }
                    ?: profilesMap[rId]?.freeFireIgn?.takeIf { it.isNotBlank() }
                    ?: existingIgnMap[rId]
                    ?: dao.getUserById(rId)?.freeFireIgn
                req.copy(
                    senderId = sId,
                    recipientId = rId,
                    senderIgn = sIgn,
                    recipientIgn = rIgn
                )
            }
            _friendRequests.value = enriched
            val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            com.example.data.remote.SupabaseConfig.syncBlockedUsersFromRequests(
                currentUserId = resolvedUserId,
                currentIgn = currentUser?.freeFireIgn,
                requests = enriched,
                context = appContext
            )
            return Result.success(enriched)
        }
        return res
    }

    fun isAcceptedFriend(peerUserIdOrIgn: String, currentUserId: String? = null, currentUserIgn: String? = null): Boolean {
        val target = peerUserIdOrIgn.trim()
        if (target.isEmpty()) return false
        if (com.example.data.remote.SupabaseConfig.isEitherBlocked(target, target)) return false
        val meId = currentUserId ?: _sessionUser.value?.id.orEmpty()
        val meIgn = currentUserIgn ?: _sessionUser.value?.freeFireIgn.orEmpty()
        return _friendRequests.value.any { req ->
            val isAccepted = req.status.equals("ACCEPTED", ignoreCase = true)
            if (!isAccepted) return@any false
            val meMatches = (meId.isBlank() && meIgn.isBlank()) ||
                (meId.isNotBlank() && (req.effectiveSenderId.equals(meId, ignoreCase = true) || req.effectiveRecipientId.equals(meId, ignoreCase = true))) ||
                (meIgn.isNotBlank() && (req.senderIgn?.equals(meIgn, ignoreCase = true) == true || req.recipientIgn?.equals(meIgn, ignoreCase = true) == true))
            if (!meMatches) return@any false

            val peerMatches = (req.effectiveSenderId.equals(target, ignoreCase = true) || req.effectiveRecipientId.equals(target, ignoreCase = true)) ||
                (req.senderIgn?.equals(target, ignoreCase = true) == true || req.recipientIgn?.equals(target, ignoreCase = true) == true)
            peerMatches
        }
    }

    fun resolveFriendRelationship(
        targetUserId: String?,
        targetIgn: String?,
        currentUserId: String? = null,
        currentUserIgn: String? = null
    ): com.example.data.remote.SupabaseConfig.FriendRelationshipStatus {
        val meId = currentUserId ?: _sessionUser.value?.id.orEmpty()
        val meIgn = currentUserIgn ?: _sessionUser.value?.freeFireIgn.orEmpty()
        return com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
            currentUserId = meId,
            currentIgn = meIgn,
            targetUserId = targetUserId,
            targetIgn = targetIgn,
            friendRequests = _friendRequests.value
        )
    }

    private fun extractDirectPeerToken(
        channelId: String,
        currentUserId: String,
        currentUserIgn: String
    ): String {
        val raw = channelId.trim()
        val body = when {
            raw.startsWith("dm_", ignoreCase = true) -> raw.substring(3)
            raw.startsWith("DIRECT:", ignoreCase = true) -> raw.substring(7)
            else -> raw
        }
        val parts = if (body.contains("__")) {
            body.split("__").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf(body.trim()).filter { it.isNotEmpty() }
        }
        return parts.firstOrNull { token ->
            !token.equals(currentUserId, ignoreCase = true) &&
                (currentUserIgn.isBlank() || !token.equals(currentUserIgn, ignoreCase = true))
        } ?: parts.firstOrNull().orEmpty()
    }

    private fun isDirectChannelBlocked(
        channelId: String,
        currentUserId: String,
        currentUserIgn: String
    ): Boolean {
        val peerToken = extractDirectPeerToken(channelId, currentUserId, currentUserIgn)
        if (peerToken.isEmpty()) return false
        if (com.example.data.remote.SupabaseConfig.isEitherBlocked(peerToken, peerToken)) {
            return true
        }
        val rel = resolveFriendRelationship(
            targetUserId = peerToken,
            targetIgn = peerToken,
            currentUserId = currentUserId,
            currentUserIgn = currentUserIgn
        )
        return rel == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME ||
            rel == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER
    }

    private fun isDirectChannelAllowedByFriendship(
        channelId: String,
        currentUserId: String,
        currentUserIgn: String
    ): Boolean {
        val peerToken = extractDirectPeerToken(
            channelId = channelId,
            currentUserId = currentUserId,
            currentUserIgn = currentUserIgn
        )
        if (peerToken.isEmpty()) return false
        if (isDirectChannelBlocked(channelId, currentUserId, currentUserIgn)) return false

        // Check if peer is an accepted friend directly
        if (isAcceptedFriend(peerToken, currentUserId, currentUserIgn)) {
            return true
        }

        val relevantRequests = _friendRequests.value.filter { req ->
            val involvesMe = (currentUserId.isNotBlank() && (req.effectiveSenderId.equals(currentUserId, ignoreCase = true) || req.effectiveRecipientId.equals(currentUserId, ignoreCase = true))) ||
                (currentUserIgn.isNotBlank() && (req.senderIgn?.equals(currentUserIgn, ignoreCase = true) == true || req.recipientIgn?.equals(currentUserIgn, ignoreCase = true) == true))
            val involvesPeer = req.effectiveSenderId.equals(peerToken, ignoreCase = true) ||
                req.effectiveRecipientId.equals(peerToken, ignoreCase = true) ||
                req.senderIgn?.equals(peerToken, ignoreCase = true) == true ||
                req.recipientIgn?.equals(peerToken, ignoreCase = true) == true
            involvesMe && involvesPeer
        }

        if (relevantRequests.any { it.status.equals("BLOCKED", ignoreCase = true) }) {
            return false
        }
        if (relevantRequests.any { it.status.equals("ACCEPTED", ignoreCase = true) }) {
            return true
        }
        // If there is an explicit non-accepted friend request (PENDING, REJECTED, CANCELLED, BLOCKED)
        // or if strict friendship enforcement is enabled, block direct messaging with MSG_NOT_FRIENDS.
        if (relevantRequests.isNotEmpty() || enforceFriendshipForDirectChat) {
            return false
        }
        return true
    }

    suspend fun sendFriendRequest(recipientIdOrIgn: String): Result<FriendRequestDto> {
        val cleanTarget = recipientIdOrIgn.trim()
        if (cleanTarget.isBlank()) {
            return Result.failure(Exception("Please enter a valid player IGN or ID."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        var resolvedRecipientId = cleanTarget
        var resolvedRecipientIgn = cleanTarget
        if (!com.example.util.TournamentUtils.isValidUuid(cleanTarget)) {
            val matches = runCatching { remote.searchPublicPlayers(cleanTarget) }.getOrDefault(emptyList())
            val matchedPlayer = matches.firstOrNull {
                it.freeFireIgn.equals(cleanTarget, ignoreCase = true) ||
                    it.username.equals(cleanTarget, ignoreCase = true) ||
                    it.freeFireUid.equals(cleanTarget, ignoreCase = true) ||
                    it.id.equals(cleanTarget, ignoreCase = true)
            }
            if (matchedPlayer != null) {
                resolvedRecipientId = matchedPlayer.id
                resolvedRecipientIgn = matchedPlayer.freeFireIgn?.takeIf { it.isNotBlank() } ?: cleanTarget
            }
        }

        if (resolvedRecipientId.equals(currentUser.id, ignoreCase = true) ||
            (currentUser.freeFireIgn.isNotBlank() && resolvedRecipientIgn.equals(currentUser.freeFireIgn, ignoreCase = true))
        ) {
            return Result.failure(Exception("You cannot send a friend request to yourself."))
        }

        val currentRelationship = resolveFriendRelationship(
            targetUserId = resolvedRecipientId,
            targetIgn = resolvedRecipientIgn,
            currentUserId = currentUser.id,
            currentUserIgn = currentUser.freeFireIgn
        )
        if (currentRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME ||
            currentRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_PEER
        ) {
            return Result.failure(Exception("Cannot send a friend request because a block is active."))
        }
        if (currentRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.FRIENDS ||
            currentRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT ||
            currentRelationship == com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_RECEIVED
        ) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_DUPLICATE_REQUEST))
        }

        val res = remote.sendFriendRequest(resolvedRecipientId)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        syncFriendRequests(currentUser.id)
        val created = _friendRequests.value.firstOrNull {
            it.effectiveSenderId.equals(currentUser.id, ignoreCase = true) &&
                it.effectiveRecipientId.equals(resolvedRecipientId, ignoreCase = true) &&
                it.status.equals("PENDING", ignoreCase = true)
        } ?: res.getOrNull()?.copy(
            senderId = currentUser.id,
            recipientId = resolvedRecipientId,
            senderIgn = currentUser.freeFireIgn,
            recipientIgn = resolvedRecipientIgn,
            status = "PENDING"
        ) ?: FriendRequestDto(
            id = UUID.randomUUID().toString(),
            senderId = currentUser.id,
            recipientId = resolvedRecipientId,
            senderIgn = currentUser.freeFireIgn,
            recipientIgn = resolvedRecipientIgn,
            status = "PENDING"
        )
        // Remove any old DECLINED / CANCELLED rows for this pair and insert the new PENDING row
        val cleanedList = _friendRequests.value.filterNot { req ->
            val samePair = (req.effectiveSenderId.equals(currentUser.id, ignoreCase = true) &&
                (req.effectiveRecipientId.equals(resolvedRecipientId, ignoreCase = true) || req.recipientIgn.equals(resolvedRecipientIgn, ignoreCase = true))) ||
                (req.effectiveRecipientId.equals(currentUser.id, ignoreCase = true) &&
                    (req.effectiveSenderId.equals(resolvedRecipientId, ignoreCase = true) || req.senderIgn.equals(resolvedRecipientIgn, ignoreCase = true)))
            samePair && (req.status.equals("DECLINED", ignoreCase = true) || req.status.equals("CANCELLED", ignoreCase = true) || req.id == created.id)
        }
        _friendRequests.value = listOf(created) + cleanedList
        return Result.success(created)
    }

    suspend fun respondFriendRequest(requestId: String, accept: Boolean): Result<Unit> {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val res = remote.respondFriendRequest(cleanId, accept)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        val nextStatus = res.getOrNull()?.status?.takeIf { it.isNotBlank() }
            ?: if (accept) "ACCEPTED" else "DECLINED"
        if (nextStatus.equals("DECLINED", ignoreCase = true)) {
            // Immediately allow Add Friend again when a request is rejected
            _friendRequests.value = _friendRequests.value.filterNot { it.id == cleanId }
        } else {
            _friendRequests.value = _friendRequests.value.map {
                if (it.id == cleanId) it.copy(status = nextStatus) else it
            }
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (currentUser != null) {
            syncFriendRequests(currentUser.id)
        }
        return Result.success(Unit)
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val res = remote.cancelFriendRequest(cleanId)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        _friendRequests.value = _friendRequests.value.filterNot { it.id == cleanId }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (currentUser != null) {
            syncFriendRequests(currentUser.id)
        }
        return Result.success(Unit)
    }

    suspend fun blockUser(targetUserId: String, targetIgn: String = ""): Result<Unit> {
        val cleanTargetId = targetUserId.trim()
        val cleanTargetIgn = targetIgn.trim()
        if (cleanTargetId.isBlank() && cleanTargetIgn.isBlank()) {
            return Result.failure(Exception("Invalid user to block."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val meId = currentUser?.id.orEmpty()
        val meIgn = currentUser?.freeFireIgn.orEmpty()
        if ((meId.isNotBlank() && meId.equals(cleanTargetId, ignoreCase = true)) ||
            (meIgn.isNotBlank() && meIgn.equals(cleanTargetIgn.ifBlank { cleanTargetId }, ignoreCase = true))
        ) {
            return Result.failure(Exception("You cannot block yourself."))
        }

        com.example.data.remote.SupabaseConfig.blockUserLocal(
            targetUserId = cleanTargetId,
            targetIgn = cleanTargetIgn,
            context = appContext
        )

        val res = remote.blockUser(cleanTargetId, cleanTargetIgn)
        if (res.isFailure) {
            return res
        }

        // Update in-memory friendRequests so UI immediately reflects BLOCKED_BY_ME without deleting chat history
        val effectiveTargetId = cleanTargetId.ifBlank { cleanTargetIgn }
        val effectiveTargetIgn = cleanTargetIgn.ifBlank { cleanTargetId }
        val withoutOldPair = _friendRequests.value.filterNot { req ->
            val involvesTarget = req.effectiveSenderId.equals(effectiveTargetId, ignoreCase = true) ||
                req.effectiveRecipientId.equals(effectiveTargetId, ignoreCase = true) ||
                req.senderIgn.equals(effectiveTargetIgn, ignoreCase = true) ||
                req.recipientIgn.equals(effectiveTargetIgn, ignoreCase = true)
            involvesTarget
        }
        val blockedDto = FriendRequestDto(
            id = "blk_${meId.ifBlank { "me" }}_$effectiveTargetId",
            senderId = meId.ifBlank { "me" },
            senderIgn = meIgn,
            recipientId = effectiveTargetId,
            recipientIgn = effectiveTargetIgn,
            status = "BLOCKED"
        )
        _friendRequests.value = listOf(blockedDto) + withoutOldPair
        if (meId.isNotBlank()) {
            runCatching { syncFriendRequests(meId) }
        }
        return Result.success(Unit)
    }

    suspend fun unblockUser(targetUserId: String, targetIgn: String = ""): Result<Unit> {
        val cleanTargetId = targetUserId.trim()
        val cleanTargetIgn = targetIgn.trim()
        if (cleanTargetId.isBlank() && cleanTargetIgn.isBlank()) {
            return Result.failure(Exception("Invalid user to unblock."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val meId = currentUser?.id.orEmpty()

        com.example.data.remote.SupabaseConfig.unblockUserLocal(
            targetUserId = cleanTargetId,
            targetIgn = cleanTargetIgn,
            context = appContext
        )

        val res = remote.unblockUser(cleanTargetId, cleanTargetIgn)
        if (res.isFailure) {
            return res
        }

        val effectiveTargetId = cleanTargetId.ifBlank { cleanTargetIgn }
        val effectiveTargetIgn = cleanTargetIgn.ifBlank { cleanTargetId }
        _friendRequests.value = _friendRequests.value.filterNot { req ->
            req.status.equals("BLOCKED", ignoreCase = true) && (
                req.effectiveRecipientId.equals(effectiveTargetId, ignoreCase = true) ||
                    req.recipientIgn.equals(effectiveTargetIgn, ignoreCase = true) ||
                    req.effectiveSenderId.equals(effectiveTargetId, ignoreCase = true) ||
                    req.senderIgn.equals(effectiveTargetIgn, ignoreCase = true)
                )
        }
        if (meId.isNotBlank()) {
            runCatching { syncFriendRequests(meId) }
        }
        return Result.success(Unit)
    }

    // ========================================================================
    // SQUAD RECRUITMENT & TEAM JOIN REQUESTS (Part 5)
    // ========================================================================

    suspend fun syncSquadRecruitmentData(userId: String? = null) {
        val squadRes = remote.fetchSquadRecruitmentPosts()
        if (squadRes.isSuccess) {
            val posts = squadRes.getOrThrow()
            _squadRecruitmentPosts.value = posts
            posts.forEach { post ->
                if (post.teamId.isNotBlank()) {
                    com.example.data.remote.SupabaseConfig.updateSquadRecruitmentStatus(
                        post.teamId,
                        post.resolvedRecruitmentStatus
                    )
                }
            }
        }
        val availRes = remote.fetchPlayerAvailabilityPosts()
        if (availRes.isSuccess) {
            _playerAvailabilityPosts.value = availRes.getOrThrow()
        }
        val resolvedUserId = userId ?: (dao.getCurrentUserOnce() ?: _sessionUser.value)?.id
        if (!resolvedUserId.isNullOrBlank()) {
            val rlsVisibleReqsRes = remote.fetchTeamJoinRequests(teamId = null, userId = null)
            if (rlsVisibleReqsRes.isSuccess) {
                val visibleReqs = rlsVisibleReqsRes.getOrThrow()
                val ownReqs = remote.fetchTeamJoinRequests(userId = resolvedUserId).getOrDefault(emptyList())
                _teamJoinRequests.value = (visibleReqs + ownReqs).distinctBy { it.id }
            }
            val invRes = remote.fetchTeamInvitations()
            if (invRes.isSuccess) {
                _teamInvitations.value = invRes.getOrThrow()
            }
        }
    }

    suspend fun upsertSquadRecruitmentPost(post: SquadRecruitmentPostDto): Result<SquadRecruitmentPostDto> {
        val res = remote.upsertSquadRecruitmentPost(post)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val saved = res.getOrThrow()
        _squadRecruitmentPosts.value = listOf(saved) + _squadRecruitmentPosts.value.filterNot {
            it.id == saved.id || (saved.teamId.isNotBlank() && it.teamId == saved.teamId)
        }
        if (saved.teamId.isNotBlank()) {
            com.example.data.remote.SupabaseConfig.updateSquadRecruitmentStatus(
                saved.teamId,
                saved.resolvedRecruitmentStatus
            )
        }
        return Result.success(saved)
    }

    suspend fun deleteSquadRecruitmentPost(postId: String, teamId: String): Result<Unit> {
        val res = remote.deleteSquadRecruitmentPost(postId = postId, teamId = teamId)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.filterNot {
            (postId.isNotBlank() && it.id == postId) || (teamId.isNotBlank() && it.teamId == teamId)
        }
        return Result.success(Unit)
    }

    suspend fun upsertPlayerAvailabilityPost(post: PlayerAvailabilityPostDto): Result<PlayerAvailabilityPostDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val enrichedPost = if (currentUser != null) {
            post.copy(
                playerId = post.playerId.ifBlank { currentUser.id },
                playerIgn = post.playerIgn.ifBlank { currentUser.freeFireIgn.ifBlank { currentUser.username } },
                playerUid = post.playerUid.ifBlank { currentUser.freeFireUid },
                avatarUrl = post.avatarUrl ?: currentUser.avatarUrl.takeIf { it.isNotBlank() },
                matchesPlayed = if (post.matchesPlayed > 0) post.matchesPlayed else currentUser.totalMatches,
                totalKills = if (post.totalKills > 0) post.totalKills else currentUser.totalKills
            )
        } else {
            post
        }
        val res = remote.upsertPlayerAvailabilityPost(enrichedPost)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val saved = res.getOrThrow()
        _playerAvailabilityPosts.value = listOf(saved) + _playerAvailabilityPosts.value.filterNot {
            it.id == saved.id || (saved.playerId.isNotBlank() && it.playerId == saved.playerId)
        }
        return Result.success(saved)
    }

    suspend fun setPlayerAvailabilityActive(active: Boolean): Result<Unit> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val res = remote.setPlayerAvailabilityActive(active)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
            if (post.playerId.equals(currentUser.id, ignoreCase = true)) {
                post.copy(
                    isActive = active,
                    availability = if (!active) "UNAVAILABLE" else post.availability.takeUnless {
                        it.equals("UNAVAILABLE", ignoreCase = true)
                    } ?: "Evening"
                )
            } else {
                post
            }
        }
        return Result.success(Unit)
    }

    suspend fun deletePlayerAvailabilityPost(userId: String, postId: String = ""): Result<Unit> =
        setPlayerAvailabilityActive(active = false)

    suspend fun setViceCaptainReviewPermission(teamId: String, canReview: Boolean): Result<Unit> {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return Result.failure(Exception("Invalid squad ID."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val team = dao.getTeamByIdOnce(cleanTeamId)
        if (team != null && !team.leaderUserId.equals(currentUser.id, ignoreCase = true) && !isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception("Only the squad leader can change vice-captain permissions."))
        }
        return remote.setViceCaptainReviewPermission(cleanTeamId, canReview)
    }

    suspend fun adminRenameSquad(teamId: String, newName: String, newTag: String = ""): Result<Unit> {
        val cleanTeamId = teamId.trim()
        val cleanName = newName.trim()
        val cleanTag = newTag.trim().uppercase().take(5)
        if (cleanTeamId.isBlank() || cleanName.length < 2) {
            return Result.failure(Exception("Squad name must be at least 2 characters."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val oldTeam = dao.getTeamByIdOnce(cleanTeamId)
        val res = remote.adminRenameSquad(cleanTeamId, cleanName, cleanTag)
        if (res.isFailure) {
            return res
        }
        if (oldTeam != null) {
            val updatedTeam = oldTeam.copy(
                name = cleanName,
                tag = if (cleanTag.isNotBlank()) cleanTag else oldTeam.tag
            )
            dao.insertTeam(updatedTeam)
        }
        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.map { post ->
            if (post.teamId == cleanTeamId) {
                post.copy(
                    teamName = cleanName,
                    teamTag = if (cleanTag.isNotBlank()) cleanTag else post.teamTag
                )
            } else {
                post
            }
        }
        com.example.data.remote.SupabaseConfig.recordAdminSquadAudit(
            action = "SQUAD_RENAMED",
            detail = "Admin ${currentUser.freeFireIgn.ifBlank { currentUser.username }} renamed squad '${oldTeam?.name ?: cleanTeamId}' to '$cleanName'"
        )
        return Result.success(Unit)
    }

    suspend fun adminDeleteSquad(teamId: String, reason: String = "Admin moderation"): Result<Unit> {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return Result.failure(Exception("Invalid squad ID."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val oldTeam = dao.getTeamByIdOnce(cleanTeamId)
        val res = remote.adminDeleteSquad(cleanTeamId, reason)
        if (res.isFailure) {
            return res
        }
        dao.deleteTeamMembersByTeamId(cleanTeamId)
        dao.deleteTeamById(cleanTeamId)
        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.filterNot { it.teamId == cleanTeamId }
        _teamJoinRequests.value = _teamJoinRequests.value.filterNot { it.teamId == cleanTeamId }
        _teamInvitations.value = _teamInvitations.value.filterNot { it.teamId == cleanTeamId }
        com.example.data.remote.SupabaseConfig.recordAdminSquadAudit(
            action = "SQUAD_DELETED",
            detail = "Admin ${currentUser.freeFireIgn.ifBlank { currentUser.username }} deleted squad '${oldTeam?.name ?: cleanTeamId}' (${reason.ifBlank { "Admin moderation" }})"
        )
        return Result.success(Unit)
    }

    suspend fun requestTeamJoin(
        teamId: String,
        requestedRole: String = "Assault",
        message: String = ""
    ): Result<TeamJoinRequestDto> {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        val localTeam = dao.getTeamByIdOnce(cleanTeamId)
        if (localTeam != null && localTeam.leaderUserId.equals(currentUser.id, ignoreCase = true)) {
            return Result.failure(Exception("You are already the leader of this squad."))
        }
        val localMembers = dao.getTeamMembersOnce(cleanTeamId)
        val alreadyMember = localMembers.any {
            (it.userId.isNotBlank() && it.userId.equals(currentUser.id, ignoreCase = true)) ||
                (currentUser.freeFireIgn.isNotBlank() && it.ign.equals(currentUser.freeFireIgn, ignoreCase = true))
        }
        if (alreadyMember) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_ALREADY_IN_SQUAD))
        }
        // Enforce One Active Squad Per Player
        val allTeams = dao.getAllTeamsOnce()
        val allMembers = dao.getAllTeamMembersOnce()
        val otherActiveSquad = allTeams.firstOrNull { t ->
            t.id != cleanTeamId && (
                t.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
                    allMembers.any { m ->
                        m.teamId == t.id &&
                            m.userId.isNotBlank() &&
                            m.userId.equals(currentUser.id, ignoreCase = true)
                    }
                )
        }
        if (otherActiveSquad != null) {
            return Result.failure(
                Exception("You are already in squad '${otherActiveSquad.name}'. Leave your current squad before requesting to join another squad.")
            )
        }
        val post = _squadRecruitmentPosts.value.firstOrNull { it.teamId == cleanTeamId }
        val teamRecruitmentStatus = com.example.data.remote.SupabaseConfig.getSquadRecruitmentStatus(cleanTeamId)
        if (teamRecruitmentStatus.equals("CLOSED", ignoreCase = true) ||
            (post != null && post.resolvedRecruitmentStatus.equals("CLOSED", ignoreCase = true))
        ) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_SQUAD_CLOSED))
        }
        if (localMembers.size >= 4 ||
            teamRecruitmentStatus.equals("FULL", ignoreCase = true) ||
            (post != null && post.resolvedRecruitmentStatus.equals("FULL", ignoreCase = true))
        ) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_SQUAD_FULL))
        }

        val duplicate = _teamJoinRequests.value.any {
            it.teamId == cleanTeamId &&
                it.playerId.equals(currentUser.id, ignoreCase = true) &&
                it.status.equals("PENDING", ignoreCase = true)
        }
        if (duplicate) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_DUPLICATE_REQUEST))
        }

        val normalizedRole = SquadRecruitmentPostDto.normalizeEsportsRole(requestedRole)
        val res = remote.requestTeamJoin(cleanTeamId, normalizedRole, message)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val reqDto = res.getOrThrow().copy(
            playerId = currentUser.id,
            applicantIgn = currentUser.freeFireIgn.ifBlank { currentUser.username },
            applicantUid = currentUser.freeFireUid,
            teamName = localTeam?.name.orEmpty().ifBlank { post?.teamName.orEmpty() },
            teamTag = localTeam?.tag.orEmpty().ifBlank { post?.teamTag.orEmpty() },
            requestedRole = normalizedRole
        )
        _teamJoinRequests.value = listOf(reqDto) + _teamJoinRequests.value.filterNot { it.id == reqDto.id }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(reqDto)
    }

    suspend fun acceptTeamJoinRequest(requestId: String): Result<Unit> =
        respondTeamJoinRequest(requestId, accept = true)

    suspend fun respondTeamJoinRequest(requestId: String, accept: Boolean): Result<Unit> {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        val targetReq = _teamJoinRequests.value.firstOrNull { it.id == cleanId }
        if (targetReq != null) {
            if (targetReq.playerId.isNotBlank() &&
                targetReq.playerId.equals(currentUser.id, ignoreCase = true)
            ) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }
            if (!targetReq.status.equals("PENDING", ignoreCase = true)) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
            }
            // Strict Squad Leader only check (or Admin moderation)
            val team = if (targetReq.teamId.isNotBlank()) dao.getTeamByIdOnce(targetReq.teamId) else null
            if (team != null &&
                !team.leaderUserId.equals(currentUser.id, ignoreCase = true) &&
                !isAuthorizedAdmin(currentUser)
            ) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_LEADER_ONLY))
            }
        }

        val res = remote.respondTeamJoinRequest(cleanId, accept = accept)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val nextStatus = if (accept) "ACCEPTED" else "REJECTED"
        _teamJoinRequests.value = _teamJoinRequests.value.map {
            if (it.id == cleanId) it.copy(status = nextStatus, reviewedBy = currentUser.id) else it
        }
        if (accept && targetReq != null && targetReq.teamId.isNotBlank()) {
            runCatching { syncTeamMembersFromRemote(targetReq.teamId, currentUser) }
            runCatching { refreshSquadDetails(targetReq.teamId) }
        }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(Unit)
    }

    suspend fun cancelTeamJoinRequest(requestId: String): Result<Unit> {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val targetReq = _teamJoinRequests.value.firstOrNull { it.id == cleanId }
        if (targetReq != null &&
            targetReq.playerId.isNotBlank() &&
            !targetReq.playerId.equals(currentUser.id, ignoreCase = true)
        ) {
            return Result.failure(Exception("You can only withdraw your own pending join request."))
        }
        val res = remote.cancelTeamJoinRequest(cleanId)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        _teamJoinRequests.value = _teamJoinRequests.value.map {
            if (it.id == cleanId) it.copy(status = "CANCELLED") else it
        }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(Unit)
    }

    suspend fun sendTeamInvitation(
        teamId: String,
        playerId: String,
        message: String = ""
    ): Result<TeamInvitationDto> {
        val cleanTeamId = teamId.trim()
        val cleanPlayerId = playerId.trim()
        if (cleanTeamId.isBlank() || cleanPlayerId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        if (cleanPlayerId.equals(currentUser.id, ignoreCase = true)) {
            return Result.failure(Exception("You cannot invite yourself to your squad."))
        }
        val team = dao.getTeamByIdOnce(cleanTeamId)
        if (team != null && !team.leaderUserId.equals(currentUser.id, ignoreCase = true)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_LEADER_ONLY))
        }
        val currentMembers = dao.getTeamMembersOnce(cleanTeamId)
        if (currentMembers.size >= 4) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_SQUAD_FULL))
        }
        val alreadyMember = currentMembers.any { it.userId.equals(cleanPlayerId, ignoreCase = true) }
        if (alreadyMember) {
            return Result.failure(Exception("This player is already in your squad."))
        }
        val duplicatePending = _teamInvitations.value.any {
            it.teamId == cleanTeamId &&
                it.playerId.equals(cleanPlayerId, ignoreCase = true) &&
                it.isPending
        }
        if (duplicatePending) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_DUPLICATE_INVITATION))
        }

        val res = remote.sendTeamInvitation(cleanTeamId, cleanPlayerId, message)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val playerPost = _playerAvailabilityPosts.value.firstOrNull {
            it.playerId.equals(cleanPlayerId, ignoreCase = true)
        }
        val saved = res.getOrThrow().copy(
            teamName = team?.name.orEmpty(),
            teamTag = team?.tag.orEmpty(),
            leaderIgn = currentUser.freeFireIgn.ifBlank { currentUser.username },
            playerIgn = playerPost?.playerIgn.orEmpty(),
            playerUid = playerPost?.playerUid.orEmpty()
        )
        _teamInvitations.value = listOf(saved) + _teamInvitations.value.filterNot { it.id == saved.id }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(saved)
    }

    suspend fun respondTeamInvitation(invitationId: String, accept: Boolean): Result<Unit> {
        val cleanId = invitationId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        val targetInv = _teamInvitations.value.firstOrNull { it.id == cleanId }
        if (targetInv != null) {
            if (!targetInv.playerId.equals(currentUser.id, ignoreCase = true)) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }
            if (!targetInv.isPending) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
            }
            if (accept) {
                val allTeams = dao.getAllTeamsOnce()
                val allMembers = dao.getAllTeamMembersOnce()
                val existingSquad = allTeams.firstOrNull { t ->
                    t.leaderUserId.equals(currentUser.id, ignoreCase = true) ||
                        allMembers.any { m -> m.teamId == t.id && m.userId.equals(currentUser.id, ignoreCase = true) }
                }
                if (existingSquad != null) {
                    return Result.failure(Exception(RevoraErrorHandler.MSG_ALREADY_IN_SQUAD))
                }
            }
        }

        val res = remote.respondTeamInvitation(cleanId, accept = accept)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        val nextStatus = if (accept) "ACCEPTED" else "REJECTED"
        _teamInvitations.value = _teamInvitations.value.map {
            if (it.id == cleanId) it.copy(status = nextStatus) else it
        }
        if (accept) {
            if (targetInv != null && targetInv.teamId.isNotBlank()) {
                runCatching { refreshSquadDetails(targetInv.teamId) }
            }
            runCatching { syncUserData(currentUser.id) }
        }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(Unit)
    }

    suspend fun cancelTeamInvitation(invitationId: String): Result<Unit> {
        val cleanId = invitationId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val targetInv = _teamInvitations.value.firstOrNull { it.id == cleanId }
        if (targetInv != null) {
            val team = dao.getTeamByIdOnce(targetInv.teamId)
            val isSenderOrLeader = targetInv.invitedBy.equals(currentUser.id, ignoreCase = true) ||
                (team != null && team.leaderUserId.equals(currentUser.id, ignoreCase = true))
            if (!isSenderOrLeader && !isAuthorizedAdmin(currentUser)) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_LEADER_ONLY))
            }
        }
        val res = remote.cancelTeamInvitation(cleanId)
        if (res.isFailure) {
            return Result.failure(
                Exception(
                    RevoraErrorHandler.toUserMessage(
                        res.exceptionOrNull(),
                        RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                    )
                )
            )
        }
        _teamInvitations.value = _teamInvitations.value.map {
            if (it.id == cleanId) it.copy(status = "CANCELLED") else it
        }
        runCatching { syncSquadRecruitmentData(currentUser.id) }
        return Result.success(Unit)
    }

    // ========================================================================
    // CHAMPIONSHIPS SYSTEM (Part 6)
    // ========================================================================

    fun canUserManageChampionship(user: UserEntity?, championship: ChampionshipDto?): Boolean {
        if (user == null || !isAuthorizedOrganizerOrAdmin(user)) return false
        if (isAuthorizedAdmin(user)) return true
        val ownerId = championship?.effectiveOwnerUserId?.trim().orEmpty()
        return ownerId.isEmpty() || ownerId == user.id
    }

    suspend fun syncChampionships(): Result<List<ChampionshipDto>> {
        val res = remote.fetchChampionships()
        if (res.isSuccess) {
            val list = res.getOrThrow()
            _championships.value = list
            list.filter {
                !it.status.equals("DRAFT", ignoreCase = true) &&
                    !it.status.equals("CANCELLED", ignoreCase = true)
            }.take(10).forEach { champ ->
                runCatching { loadChampionshipDetails(champ.id) }
            }
        }
        return res
    }

    suspend fun loadChampionshipDetails(championshipId: String) {
        val cleanId = championshipId.trim()
        if (cleanId.isBlank()) return
        remote.fetchChampionshipStages(cleanId).onSuccess { stages ->
            _championshipStages.value = _championshipStages.value + (cleanId to stages)
        }
        remote.fetchChampionshipParticipants(cleanId).onSuccess { participants ->
            _championshipParticipants.value = _championshipParticipants.value + (cleanId to participants)
        }
        remote.fetchChampionshipMatches(cleanId).onSuccess { matches ->
            _championshipMatches.value = _championshipMatches.value + (cleanId to matches)
        }
        remote.fetchChampionshipStandings(cleanId).onSuccess { standings ->
            _championshipStandings.value = _championshipStandings.value + (cleanId to standings)
        }
    }

    suspend fun createChampionship(championship: ChampionshipDto): Result<ChampionshipDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedOrganizerOrAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val withOwner = championship.copy(
            ownerUserId = championship.ownerUserId.ifBlank { currentUser?.id.orEmpty() }
        )
        val res = remote.createChampionship(withOwner)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        val created = res.getOrThrow()
        _championships.value = listOf(created) + _championships.value.filterNot { it.id == created.id }
        return Result.success(created)
    }

    suspend fun upsertChampionshipStage(stage: ChampionshipStageDto): Result<ChampionshipStageDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val champ = _championships.value.firstOrNull { it.id == stage.championshipId }
        if (!canUserManageChampionship(currentUser, champ)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val res = remote.upsertChampionshipStage(stage)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        val saved = res.getOrThrow()
        val existing = _championshipStages.value[stage.championshipId].orEmpty()
        _championshipStages.value = _championshipStages.value + (
            stage.championshipId to (existing.filterNot { it.id == saved.id } + saved).sortedBy { it.stageOrder }
        )
        return Result.success(saved)
    }

    suspend fun registerChampionshipTeam(
        championshipId: String,
        teamId: String,
        groupName: String = "Group A"
    ): Result<ChampionshipParticipantDto> {
        val cleanChampId = championshipId.trim()
        val cleanTeamId = teamId.trim()
        if (cleanChampId.isBlank() || cleanTeamId.isBlank()) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value

        val existingParticipants = _championshipParticipants.value[cleanChampId].orEmpty()
        if (existingParticipants.any {
                it.teamId == cleanTeamId || (currentUser != null && it.leaderUserId == currentUser.id)
            }
        ) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_ALREADY_REGISTERED))
        }

        val res = remote.registerChampionshipTeam(cleanChampId, cleanTeamId, groupName)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        val team = dao.getTeamByIdOnce(cleanTeamId)
        val participant = res.getOrNull()?.copy(
            teamName = team?.name ?: currentUser?.teamName.orEmpty(),
            teamTag = team?.tag ?: "RV",
            leaderUserId = currentUser?.id.orEmpty()
        ) ?: ChampionshipParticipantDto(
            id = UUID.randomUUID().toString(),
            championshipId = cleanChampId,
            teamId = cleanTeamId,
            teamName = team?.name ?: currentUser?.teamName.orEmpty(),
            teamTag = team?.tag ?: "RV",
            leaderUserId = currentUser?.id.orEmpty(),
            groupName = groupName,
            status = "CONFIRMED"
        )
        _championshipParticipants.value = _championshipParticipants.value + (
            cleanChampId to (existingParticipants + participant)
        )
        loadChampionshipDetails(cleanChampId)
        return Result.success(participant)
    }

    suspend fun submitChampionshipMatchResult(result: ChampionshipMatchResultDto): Result<ChampionshipMatchResultDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val champ = _championships.value.firstOrNull { it.id == result.championshipId }
        if (currentUser != null && !canUserManageChampionship(currentUser, champ)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val res = remote.submitChampionshipMatchResult(result)
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        loadChampionshipDetails(result.championshipId)
        return res
    }

    // ========================================================================
    // MATCH MODES CONFIGURATION (Part 7)
    // ========================================================================

    suspend fun syncMatchModesConfig(onlyActive: Boolean = false): Result<List<MatchModeConfigDto>> {
        val res = remote.fetchMatchModesConfig(activeOnly = false)
        if (res.isSuccess) {
            val merged = MatchModeConfigDto.mergeWithDefaults(res.getOrThrow())
            _matchModesConfig.value = if (onlyActive) {
                merged.filter { it.resolvedIsActive }
            } else {
                merged
            }
        }
        return Result.success(_matchModesConfig.value)
    }

    suspend fun upsertMatchModeConfig(config: MatchModeConfigDto): Result<MatchModeConfigDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val cleanKey = MatchModeConfigDto.normalizeModeKey(config.modeKey, config.displayName)
        val res = remote.upsertMatchModeConfig(config.copy(modeKey = cleanKey))
        if (res.isFailure) {
            return Result.failure(Exception(RevoraErrorHandler.toUserMessage(res.exceptionOrNull())))
        }
        val saved = res.getOrThrow()
        // Strictly replace ONLY the matching canonical modeKey and deduplicate — never create duplicates
        val updatedList = _matchModesConfig.value.map { existing ->
            val existingCanonical = MatchModeConfigDto.normalizeModeKey(existing.modeKey, existing.displayName)
            if (existingCanonical.equals(cleanKey, ignoreCase = true)) {
                saved.copy(
                    id = saved.id?.takeIf { it.isNotBlank() } ?: existing.id,
                    modeKey = cleanKey,
                    imageUrl = saved.resolvedImageUrl.ifBlank { existing.resolvedImageUrl },
                    legacyThumbnailUrl = saved.resolvedImageUrl.ifBlank { existing.resolvedImageUrl }
                )
            } else {
                existing
            }
        }
        val finalMerged = if (updatedList.none {
                MatchModeConfigDto.normalizeModeKey(it.modeKey, it.displayName).equals(cleanKey, ignoreCase = true)
            }
        ) {
            updatedList + saved.copy(modeKey = cleanKey)
        } else {
            updatedList
        }
        _matchModesConfig.value = finalMerged
            .distinctBy { MatchModeConfigDto.normalizeModeKey(it.modeKey, it.displayName) }
            .sortedBy { it.effectiveSortOrder }
        return Result.success(saved)
    }

    suspend fun updateFeaturedBadges(badges: List<String>): Result<List<String>> {
        val capped = badges.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
        val currentProfile = _currentPlayerRankedProfile.value
        val updatedProfile = currentProfile.copy(featuredBadges = capped)
        _currentPlayerRankedProfile.value = updatedProfile
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (currentUser != null) {
            com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                userId = currentUser.id,
                ign = currentUser.freeFireIgn,
                profile = updatedProfile
            )
        }
        remote.updatePlayerFeaturedBadges(capped)
        return Result.success(capped)
    }

    suspend fun syncNotificationPreferences(
        prefs: com.example.data.remote.SupabaseConfig.NotificationPreferencesState,
        context: Context? = null
    ) {
        com.example.data.remote.SupabaseConfig.updateNotificationPreferences(prefs, context)
        remote.syncUserNotificationPreferences(prefs)
    }

    // ========================================================================
    // ACCOUNT DELETION (Part 12)
    // ========================================================================

    suspend fun deleteAccountOrRequestDeletion(
        reason: String = "User requested account deletion from app settings",
        context: Context? = null
    ): Result<SupabaseDataSource.AccountDeletionOutcome> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        val res = remote.deleteOwnAccountOrQueueRequest(currentUser.id, reason)
        if (res.isSuccess) {
            val outcome = res.getOrThrow()
            if (outcome == SupabaseDataSource.AccountDeletionOutcome.REQUEST_QUEUED) {
                runCatching {
                    createSupportTicket(
                        user = currentUser,
                        category = "ACCOUNT_DELETION",
                        title = "Account Deletion Request (${currentUser.username.ifBlank { currentUser.email }})",
                        description = "Account deletion requested by user ID ${currentUser.id}. Reason: $reason"
                    )
                }
            }
            logout(context)
        }
        return res
    }

    // ========================================================================
    // E2E OBJECT STORAGE LIVE CONNECTION TEST (Part 13)
    // ========================================================================

    suspend fun runE2EStorageLiveTest(): com.example.data.remote.supabase.E2EStorageTestReport {
        return remote.executeE2EStorageLiveTest()
    }

    suspend fun fetchPublicPlayerProfile(
        userId: String,
        fallbackIgn: String = ""
    ): Result<com.example.data.remote.dto.UserDto?> {
        val cleanId = userId.trim()
        val cleanFallbackIgn = fallbackIgn.trim()
        if (cleanId.isBlank() && cleanFallbackIgn.isBlank()) {
            return Result.success(null)
        }

        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        // Guard against Personal Chat accidentally passing the logged-in user's own ID when fallbackIgn is the other player
        val isSelfTargetWithOtherPeerIgn = currentUser != null &&
            cleanFallbackIgn.isNotBlank() &&
            !cleanFallbackIgn.equals(currentUser.freeFireIgn, ignoreCase = true) &&
            !cleanFallbackIgn.equals(currentUser.username, ignoreCase = true) &&
            (cleanId.isBlank() ||
                cleanId.equals(currentUser.id, ignoreCase = true) ||
                cleanId.equals(currentUser.freeFireIgn, ignoreCase = true))

        val effectiveTarget = if (isSelfTargetWithOtherPeerIgn) cleanFallbackIgn else cleanId.ifBlank { cleanFallbackIgn }

        suspend fun attachAuthoritativeRankedData(dto: com.example.data.remote.dto.UserDto): com.example.data.remote.dto.UserDto {
            val targetUid = dto.id.trim()
            if (targetUid.isBlank()) return dto
            val configs = _rankTierConfigs.value
            // 1. If DTO already includes ranked fields from `public_player_profile_data`, reconcile and cache by UID
            if (dto.hasRankedProfileData) {
                val reconciled = com.example.util.PlayerRankedProfileDto.fromPublicProfileData(dto, configs)
                if (reconciled != null) {
                    com.example.data.remote.SupabaseConfig.registerUserRankedProfile(userId = targetUid, profile = reconciled)
                    return dto.copy(
                        careerRp = reconciled.careerRp,
                        seasonalRp = reconciled.seasonalRp,
                        currentRank = reconciled.effectiveRankName,
                        currentDivision = reconciled.effectiveDivision.ifBlank { null },
                        rankedUpdatedAt = reconciled.updatedAt ?: dto.rankedUpdatedAt
                    )
                }
            }
            // 2. Otherwise query `player_ranked_profiles` directly by permanent UID
            val remoteRanked = if (com.example.util.TournamentUtils.isValidUuid(targetUid)) {
                remote.fetchPlayerRankedProfileByUserId(targetUid).getOrNull()
                    ?: remote.fetchPlayerRankedProfilesByUserIds(listOf(targetUid)).getOrDefault(emptyMap())[targetUid]
            } else {
                null
            } ?: com.example.data.remote.SupabaseConfig.getUserRankedProfile(targetUid)

            return if (remoteRanked != null && !remoteRanked.isUnranked) {
                val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(remoteRanked, configs)
                com.example.data.remote.SupabaseConfig.registerUserRankedProfile(userId = targetUid, profile = reconciled)
                dto.copy(
                    careerRp = reconciled.careerRp,
                    seasonalRp = reconciled.seasonalRp,
                    currentRank = reconciled.effectiveRankName,
                    currentDivision = reconciled.effectiveDivision.ifBlank { null },
                    rankedUpdatedAt = reconciled.updatedAt?.takeIf { it.isNotBlank() }
                        ?: dto.rankedUpdatedAt?.takeIf { it.isNotBlank() }
                        ?: "authoritative"
                )
            } else {
                // Missing ranked profile: never synthesize a fake Bronze profile
                com.example.data.remote.SupabaseConfig.removeUserRankedProfile(targetUid)
                dto.copy(
                    careerRp = null,
                    seasonalRp = null,
                    currentRank = null,
                    currentDivision = null,
                    rankedUpdatedAt = null
                )
            }
        }

        val remoteRes = remote.fetchPublicPlayerProfileByIdOrIgn(
            idOrIgn = effectiveTarget,
            fallbackIgn = cleanFallbackIgn
        )
        val remoteDto = remoteRes.getOrNull()
        if (remoteDto != null) {
            val enriched = attachAuthoritativeRankedData(
                remoteDto.copy(
                    email = "",
                    mobileNumber = null
                )
            )
            return Result.success(enriched)
        }

        // Fallback to local Room / in-memory directory records so valid players always load
        val localUser = if (com.example.util.TournamentUtils.isValidUuid(effectiveTarget)) {
            dao.getUserById(effectiveTarget)
        } else {
            null
        }
        if (localUser != null && (!isSelfTargetWithOtherPeerIgn || !localUser.id.equals(currentUser?.id, ignoreCase = true))) {
            val baseDto = com.example.data.remote.dto.UserDto(
                id = localUser.id,
                email = "",
                username = localUser.username,
                fullName = localUser.fullName,
                freeFireIgn = localUser.freeFireIgn,
                freeFireUid = localUser.freeFireUid,
                preferredMode = localUser.preferredMode,
                teamName = localUser.teamName,
                mobileNumber = null,
                avatarUrl = com.example.data.remote.SupabaseConfig.getUserAvatar(
                    localUser.id,
                    localUser.freeFireIgn,
                    localUser.avatarUrl
                ),
                role = localUser.role,
                totalMatches = localUser.totalMatches,
                totalKills = localUser.totalKills,
                booyahCount = localUser.booyahCount
            )
            return Result.success(attachAuthoritativeRankedData(baseDto))
        }

        // Check availability posts, team members, or tournament registrations for known public player info
        val lookupIgn = cleanFallbackIgn.ifBlank { effectiveTarget }
        val availMatch = _playerAvailabilityPosts.value.firstOrNull {
            it.playerId.equals(effectiveTarget, ignoreCase = true) ||
                it.playerIgn.equals(lookupIgn, ignoreCase = true)
        }
        if (availMatch != null) {
            val allRegs = dao.getAllRegistrationsOnce()
            val allRes = dao.getAllResultsOnce()
            val matchesPlayed = allRegs.count {
                it.userId.equals(availMatch.playerId, ignoreCase = true) ||
                    it.playerIgn.equals(availMatch.playerIgn, ignoreCase = true)
            }
            val kills = allRes.filter {
                it.teamOrPlayerName.equals(availMatch.playerIgn, ignoreCase = true)
            }.sumOf { it.kills }
            val booyahs = allRes.count {
                it.teamOrPlayerName.equals(availMatch.playerIgn, ignoreCase = true) && it.rank == 1
            }
            val baseDto = com.example.data.remote.dto.UserDto(
                id = availMatch.playerId.ifBlank { effectiveTarget },
                email = "",
                username = availMatch.playerIgn,
                fullName = availMatch.playerIgn,
                freeFireIgn = availMatch.playerIgn,
                freeFireUid = availMatch.playerUid.ifBlank { "Verified" },
                preferredMode = availMatch.preferredMode.ifBlank { "BR Squad" },
                teamName = "",
                mobileNumber = null,
                avatarUrl = com.example.data.remote.SupabaseConfig.getUserAvatar(
                    availMatch.playerId,
                    availMatch.playerIgn,
                    availMatch.avatarUrl
                ),
                role = "PLAYER",
                totalMatches = matchesPlayed,
                totalKills = kills,
                booyahCount = booyahs
            )
            return Result.success(attachAuthoritativeRankedData(baseDto))
        }

        val memberMatch = dao.getAllTeamMembersOnce().firstOrNull {
            (effectiveTarget.isNotBlank() && it.userId.equals(effectiveTarget, ignoreCase = true)) ||
                (lookupIgn.isNotBlank() && it.ign.equals(lookupIgn, ignoreCase = true))
        }
        if (memberMatch != null) {
            val team = dao.getTeamByIdOnce(memberMatch.teamId)
            val allRegs = dao.getAllRegistrationsOnce()
            val allRes = dao.getAllResultsOnce()
            val matchesPlayed = allRegs.count {
                (memberMatch.userId.isNotBlank() && it.userId.equals(memberMatch.userId, ignoreCase = true)) ||
                    it.playerIgn.equals(memberMatch.ign, ignoreCase = true)
            }
            val kills = allRes.filter {
                it.teamOrPlayerName.equals(memberMatch.ign, ignoreCase = true)
            }.sumOf { it.kills }
            val booyahs = allRes.count {
                it.teamOrPlayerName.equals(memberMatch.ign, ignoreCase = true) && it.rank == 1
            }
            val baseDto = com.example.data.remote.dto.UserDto(
                id = memberMatch.userId.ifBlank { effectiveTarget },
                email = "",
                username = memberMatch.ign,
                fullName = memberMatch.ign,
                freeFireIgn = memberMatch.ign,
                freeFireUid = memberMatch.uid.ifBlank { "Verified" },
                preferredMode = "BR Squad",
                teamName = team?.name.orEmpty(),
                mobileNumber = null,
                avatarUrl = com.example.data.remote.SupabaseConfig.getUserAvatar(
                    memberMatch.userId,
                    memberMatch.ign
                ),
                role = "PLAYER",
                totalMatches = matchesPlayed,
                totalKills = kills,
                booyahCount = booyahs
            )
            return Result.success(attachAuthoritativeRankedData(baseDto))
        }

        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Could not load player profile."))
        }
        return Result.success(null)
    }

    // ========================================================================
    // RANKED PROGRESSION, SEASONS, MISSIONS & PRESENCE (Parts 5–9 & 13)
    // ========================================================================

    private suspend fun finalizeRankedResultsAfterDistribution(
        resolvedTourId: String,
        matchId: String?,
        rpcResponseJson: JsonObject?,
        orderedResults: List<ParticipantResultState>
    ): Result<Unit> {
        val responseTourUuid = (rpcResponseJson?.get("tournament_id")?.jsonPrimitive?.contentOrNull
            ?: rpcResponseJson?.get("p_tournament_id")?.jsonPrimitive?.contentOrNull)
            ?.trim()
            ?.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }

        val responseMatchUuid = (rpcResponseJson?.get("match_id")?.jsonPrimitive?.contentOrNull
            ?: rpcResponseJson?.get("p_match_id")?.jsonPrimitive?.contentOrNull)
            ?.trim()
            ?.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }

        val localMatchUuid = runCatching {
            dao.getMatchesForTournament(resolvedTourId).first()
                .firstOrNull { com.example.util.TournamentUtils.isValidUuid(it.id) }
                ?.id
        }.getOrNull()

        val candidateTourId = responseTourUuid ?: resolvedTourId
        val candidateMatchId = responseMatchUuid
            ?: matchId?.trim()?.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }
            ?: localMatchUuid

        val resolvedPairRes = remote.resolveFinishedMatchUuidForTournament(
            tournamentId = candidateTourId,
            candidateMatchId = candidateMatchId
        )
        if (resolvedPairRes.isFailure) {
            val err = resolvedPairRes.exceptionOrNull()
                ?: Exception("Could not resolve finished match UUID for ranked finalization.")
            return Result.failure(
                Exception("Match rewards distributed, but ranked finalization failed: ${err.message}. Please retry ranked finalization.", err)
            )
        }

        val (serverTourUuid, serverMatchUuid) = resolvedPairRes.getOrThrow()
        if (com.example.util.TournamentUtils.isValidUuid(serverTourUuid) &&
            com.example.util.TournamentUtils.isValidUuid(serverMatchUuid)
        ) {
            val finalizeRes = remote.finalizeTournamentRankedResults(
                tournamentId = serverTourUuid,
                matchId = serverMatchUuid
            )
            if (finalizeRes.isFailure) {
                val err = finalizeRes.exceptionOrNull()
                    ?: Exception("finalize_tournament_ranked_results failed on server.")
                return Result.failure(
                    Exception("Match rewards distributed, but ranked finalization failed: ${err.message}. Please retry ranked finalization.", err)
                )
            }
        }

        // Refresh affected participants' authoritative ranked profiles from Supabase
        val participantIds = orderedResults.map { it.userId.trim() }
            .filter { com.example.util.TournamentUtils.isValidUuid(it) }
            .distinct()
        if (participantIds.isNotEmpty()) {
            runCatching {
                remote.fetchPlayerRankedProfilesByUserIds(participantIds).onSuccess { map ->
                    map.values.forEach { rp ->
                        if (!rp.isUnranked) {
                            val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                                profile = rp,
                                configs = _rankTierConfigs.value
                            )
                            com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                                userId = reconciled.userId,
                                profile = reconciled
                            )
                        }
                    }
                }
            }
        }
        return Result.success(Unit)
    }

    suspend fun syncRankedAndMissionsData() = rankedSyncMutex.withLock {
        var anyRemoteFailure = false

        remote.fetchRankedSeasons()
            .onSuccess { list ->
                val normalized = list.map { it.normalizedForCompatibility() }
                _rankedSeasons.value = normalized
                _activeSeason.value = normalized.firstOrNull { it.isCurrentlyActive } ?: com.example.util.RankedSeasonDto()
            }
            .onFailure { err ->
                Log.w(tag, "syncRankedAndMissionsData fetchRankedSeasons failed: ${err.message}")
                anyRemoteFailure = true
            }

        remote.fetchRankTierConfigs()
            .onSuccess { list ->
                if (list.isNotEmpty()) {
                    _rankTierConfigs.value = list
                }
            }
            .onFailure { err ->
                Log.w(tag, "syncRankedAndMissionsData fetchRankTierConfigs failed: ${err.message}")
                anyRemoteFailure = true
            }

        remote.fetchMissions()
            .onSuccess { list ->
                if (list.isNotEmpty()) {
                    _missions.value = list.distinctBy { it.id.ifBlank { it.code } }
                } else {
                    _missions.value = emptyList()
                }
            }
            .onFailure { err ->
                Log.w(tag, "syncRankedAndMissionsData fetchMissions failed: ${err.message}")
                anyRemoteFailure = true
            }

        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        var authoritativeOwnProfile: com.example.util.PlayerRankedProfileDto? = null
        if (currentUser != null) {
            ensureCarryoverFloorUser(currentUser.id)
            runCatching { remote.refreshPlayerMissionProgressRpc() }
            remote.fetchPlayerMissionProgress(currentUser.id)
                .onSuccess { progList ->
                    hasServerMissionProgressSnapshot = true
                    _playerMissionProgress.value = progList.associateBy { it.missionId }
                    _claimedMissionIds.value = progList.filter { it.isClaimed }.map { it.missionId }.toSet()
                }
                .onFailure { err ->
                    Log.w(tag, "syncRankedAndMissionsData fetchPlayerMissionProgress failed: ${err.message}")
                    anyRemoteFailure = true
                }

            remote.fetchPlayerSeasonHistory(currentUser.id)
                .onSuccess { histList ->
                    _currentPlayerSeasonHistory.value = histList.distinctBy { "${it.userId}_${it.seasonId}" }
                }

            remote.fetchPlayerRankedProfileByUserId(currentUser.id)
                .onSuccess { ownRemote ->
                    if (ownRemote != null && !ownRemote.isUnranked) {
                        val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                            profile = ownRemote,
                            configs = _rankTierConfigs.value
                        )
                        authoritativeOwnProfile = reconciled
                        com.example.data.remote.SupabaseConfig.registerUserRankedProfile(userId = currentUser.id, profile = reconciled)
                        careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                        if (_activeSeason.value.isCurrentlyActive &&
                            (reconciled.seasonId.isNullOrBlank() ||
                                reconciled.seasonId.equals(_activeSeason.value.id, ignoreCase = true) ||
                                reconciled.seasonId.equals(_activeSeason.value.effectiveSeasonKey, ignoreCase = true))
                        ) {
                            seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, reconciled.seasonalRp)
                        }
                    }
                }
        }
        remote.fetchPlayerRankedProfiles().onSuccess { remoteProfiles ->
            remoteProfiles.forEach { rp ->
                if (!rp.isUnranked) {
                    val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                        profile = rp,
                        configs = _rankTierConfigs.value
                    )
                    com.example.data.remote.SupabaseConfig.registerUserRankedProfile(userId = reconciled.userId, profile = reconciled)
                    if (currentUser != null && reconciled.userId.equals(currentUser.id, ignoreCase = true)) {
                        authoritativeOwnProfile = reconciled
                        careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                        if (_activeSeason.value.isCurrentlyActive &&
                            (reconciled.seasonId.isNullOrBlank() ||
                                reconciled.seasonId.equals(_activeSeason.value.id, ignoreCase = true) ||
                                reconciled.seasonId.equals(_activeSeason.value.effectiveSeasonKey, ignoreCase = true))
                        ) {
                            seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, reconciled.seasonalRp)
                        }
                    }
                }
            }
        }
        if (currentUser != null) {
            val resolvedOwn = authoritativeOwnProfile
                ?: com.example.data.remote.SupabaseConfig.getUserRankedProfile(currentUser.id)
            if (resolvedOwn != null && !resolvedOwn.isUnranked) {
                _currentPlayerRankedProfile.value = resolvedOwn
            } else {
                com.example.data.remote.SupabaseConfig.removeUserRankedProfile(currentUser.id)
                _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked(currentUser.id)
            }
        }
        _isRankedOfflineFallback.value = anyRemoteFailure
        recalculateAndSyncRankedState()
    }

    private val _claimingMissionIds = MutableStateFlow<Set<String>>(emptySet())
    val claimingMissionIds: StateFlow<Set<String>> = _claimingMissionIds.asStateFlow()

    private val _isTransitioningSeason = MutableStateFlow(false)
    val isTransitioningSeason: StateFlow<Boolean> = _isTransitioningSeason.asStateFlow()

    suspend fun refreshMissionsOnOpen(): Result<List<com.example.util.PlayerMissionProgressDto>> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        ensureCarryoverFloorUser(currentUser.id)
        remote.fetchMissions()
            .onSuccess { list ->
                _missions.value = list.distinctBy { it.id.ifBlank { it.code } }
                _isRankedOfflineFallback.value = false
            }
            .onFailure {
                _isRankedOfflineFallback.value = true
            }

        val refreshRes = remote.refreshPlayerMissionProgressRpc()
        val fetchRes = remote.fetchPlayerMissionProgress(currentUser.id)
        if (fetchRes.isSuccess) {
            val progList = fetchRes.getOrThrow()
            hasServerMissionProgressSnapshot = true
            _playerMissionProgress.value = progList.associateBy { it.missionId }
            _claimedMissionIds.value = progList.filter { it.isClaimed }.map { it.missionId }.toSet()
            return Result.success(progList)
        }
        _isRankedOfflineFallback.value = true
        return Result.failure(
            fetchRes.exceptionOrNull()
                ?: refreshRes.exceptionOrNull()
                ?: Exception("Failed to refresh mission progress from server.")
        )
    }

    suspend fun recalculateAndSyncRankedState(explicitUserId: String? = null) {
        val currentSessionUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val user = (explicitUserId?.let { dao.getUserById(it) }) ?: currentSessionUser ?: return
        val isCurrentActiveUser = currentSessionUser == null || user.id.equals(currentSessionUser.id, ignoreCase = true)
        if (isCurrentActiveUser) {
            ensureCarryoverFloorUser(user.id)
        }

        val tournaments = dao.getAllTournamentsOnce()
        val registrations = dao.getAllRegistrationsOnce()
        val results = dao.getAllResultsOnce()

        // Evaluate local verified match statistics for display metrics only; server remains sole authority for rank and RP.
        val (localStatsSnapshot, _) = com.example.util.RevoraRankedEngine.computeAuthoritativeRankedState(
            user = user,
            tournaments = tournaments,
            registrations = registrations,
            results = results,
            tierConfigs = _rankTierConfigs.value,
            activeSeason = _activeSeason.value
        )

        val remoteAuthoritative = com.example.data.remote.SupabaseConfig.getUserRankedProfile(user.id)
            ?: runCatching { remote.fetchPlayerRankedProfileByUserId(user.id).getOrNull() }.getOrNull()?.takeUnless { it.isUnranked }
            ?: if (isCurrentActiveUser &&
                _currentPlayerRankedProfile.value.userId.equals(user.id, ignoreCase = true) &&
                !_currentPlayerRankedProfile.value.isUnranked
            ) {
                _currentPlayerRankedProfile.value
            } else {
                null
            }

        val effectiveProfile = if (remoteAuthoritative != null && !remoteAuthoritative.isUnranked) {
            val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                profile = remoteAuthoritative.copy(
                    seasonalRp = remoteAuthoritative.seasonalRp,
                    verifiedMatchesCompleted = maxOf(remoteAuthoritative.verifiedMatchesCompleted, localStatsSnapshot.verifiedMatchesCompleted),
                    verifiedTournamentsCompleted = maxOf(remoteAuthoritative.verifiedTournamentsCompleted, localStatsSnapshot.verifiedTournamentsCompleted),
                    verifiedWins = maxOf(remoteAuthoritative.verifiedWins, localStatsSnapshot.verifiedWins),
                    verifiedTopPlacements = maxOf(remoteAuthoritative.verifiedTopPlacements, localStatsSnapshot.verifiedTopPlacements),
                    verifiedKills = maxOf(remoteAuthoritative.verifiedKills, localStatsSnapshot.verifiedKills),
                    equippedBadges = (remoteAuthoritative.equippedBadges + localStatsSnapshot.equippedBadges).distinct(),
                    earnedBadges = (remoteAuthoritative.earnedBadges + localStatsSnapshot.earnedBadges).distinct()
                ),
                configs = _rankTierConfigs.value
            )
            com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                userId = user.id,
                ign = user.freeFireIgn,
                profile = reconciled
            )
            reconciled
        } else {
            com.example.data.remote.SupabaseConfig.removeUserRankedProfile(user.id)
            com.example.util.PlayerRankedProfileDto.unranked(user.id).copy(
                verifiedMatchesCompleted = localStatsSnapshot.verifiedMatchesCompleted,
                verifiedTournamentsCompleted = localStatsSnapshot.verifiedTournamentsCompleted,
                verifiedWins = localStatsSnapshot.verifiedWins,
                verifiedTopPlacements = localStatsSnapshot.verifiedTopPlacements,
                verifiedKills = localStatsSnapshot.verifiedKills,
                equippedBadges = localStatsSnapshot.equippedBadges,
                earnedBadges = localStatsSnapshot.earnedBadges
            )
        }

        if (isCurrentActiveUser) {
            if (!effectiveProfile.isUnranked) {
                careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, effectiveProfile.careerRp)
                seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, effectiveProfile.seasonalRp)
            }
            _currentPlayerRankedProfile.value = effectiveProfile
            remote.fetchPlayerRpLedger(user.id).onSuccess { remoteLedger ->
                _currentPlayerRpLedger.value = remoteLedger
            }
            if (!hasServerMissionProgressSnapshot) {
                runCatching { remote.refreshPlayerMissionProgressRpc() }
                remote.fetchPlayerMissionProgress(user.id).onSuccess { progList ->
                    hasServerMissionProgressSnapshot = true
                    _playerMissionProgress.value = progList.associateBy { it.missionId }
                    _claimedMissionIds.value = progList.filter { it.isClaimed }.map { it.missionId }.toSet()
                }
            }
        }
    }

    suspend fun claimMissionReward(missionId: String): Result<Int> {
        ensureCurrentUserNotRestricted("claim mission rewards").onFailure { return Result.failure(it) }
        val cleanId = missionId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(Exception("Invalid mission ID."))
        }
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
            ?: return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        if (cleanId in _claimingMissionIds.value) {
            return Result.failure(Exception("Mission reward claim is already in progress."))
        }
        if (cleanId in _claimedMissionIds.value) {
            return Result.failure(Exception("Mission reward has already been claimed."))
        }
        val mission = _missions.value.firstOrNull { it.id == cleanId }
            ?: return Result.failure(Exception("Mission not found."))

        val progress = _playerMissionProgress.value[cleanId]
            ?: return Result.failure(Exception("Mission is not yet eligible to claim."))

        if (progress.isClaimed) {
            return Result.failure(Exception("Mission reward has already been claimed."))
        }
        if (!progress.isClaimable) {
            return Result.failure(Exception("Complete the mission requirement (${progress.currentValue}/${progress.targetValueSnapshot}) before claiming."))
        }

        _claimingMissionIds.value = _claimingMissionIds.value + cleanId
        try {
            val exactPeriodKey = progress.periodKey.trim().ifBlank { "CAREER" }
            val rpcRes = remote.claimMissionRewardRpc(cleanId, exactPeriodKey)
            if (rpcRes.isFailure) {
                return Result.failure(rpcRes.exceptionOrNull() ?: Exception("Failed to claim mission reward."))
            }
            val claimResponse = rpcRes.getOrThrow()
            if (claimResponse.alreadyClaimed) {
                remote.fetchPlayerMissionProgress(currentUser.id).onSuccess { progList ->
                    hasServerMissionProgressSnapshot = true
                    _playerMissionProgress.value = progList.associateBy { it.missionId }
                    _claimedMissionIds.value = progList.filter { it.isClaimed }.map { it.missionId }.toSet()
                }
                return Result.failure(Exception(claimResponse.message.ifBlank { "Mission reward has already been claimed." }))
            }
            if (!claimResponse.success) {
                return Result.failure(Exception(claimResponse.message.ifBlank { "Failed to claim mission reward." }))
            }

            val rewardRp = if (claimResponse.rewardRp > 0) {
                claimResponse.rewardRp
            } else {
                progress.rewardRpSnapshot.coerceAtLeast(mission.rewardRp)
            }

            // Reload mission progress, ranked profile, and RP ledger directly from Supabase.
            // Never independently add RP to local career or seasonal RP after the server awards it.
            remote.fetchPlayerMissionProgress(currentUser.id).onSuccess { progList ->
                hasServerMissionProgressSnapshot = true
                _playerMissionProgress.value = progList.associateBy { it.missionId }
                _claimedMissionIds.value = progList.filter { it.isClaimed }.map { it.missionId }.toSet()
            }
            remote.fetchPlayerRankedProfileByUserId(currentUser.id).onSuccess { ownRemote ->
                if (ownRemote != null && !ownRemote.isUnranked) {
                    val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                        profile = ownRemote,
                        configs = _rankTierConfigs.value
                    )
                    _currentPlayerRankedProfile.value = reconciled
                    com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                        userId = currentUser.id,
                        ign = currentUser.freeFireIgn,
                        profile = reconciled
                    )
                    careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                    seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, reconciled.seasonalRp)
                }
            }
            remote.fetchPlayerRpLedger(currentUser.id).onSuccess { remoteLedger ->
                _currentPlayerRpLedger.value = remoteLedger
            }

            return Result.success(rewardRp)
        } finally {
            _claimingMissionIds.value = _claimingMissionIds.value - cleanId
        }
    }

    suspend fun equipRankedTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        _currentPlayerRankedProfile.value = _currentPlayerRankedProfile.value.copy(equippedTitle = clean)
    }

    suspend fun upsertRankedSeason(season: com.example.util.RankedSeasonDto): Result<com.example.util.RankedSeasonDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val validUuidId = if (com.example.util.TournamentUtils.isValidUuid(season.id.trim())) {
            season.id.trim()
        } else {
            java.util.UUID.randomUUID().toString()
        }
        val normalizedInput = season.copy(id = validUuidId).normalizedForCompatibility()
        val existingActive = _activeSeason.value
        val activatingDifferentSeason = (normalizedInput.status.equals("ACTIVE", ignoreCase = true) || normalizedInput.isCurrentlyActive) &&
            existingActive.id.isNotBlank() &&
            existingActive.isCurrentlyActive &&
            !existingActive.id.equals(validUuidId, ignoreCase = true)

        if (activatingDifferentSeason) {
            val staged = normalizedInput.copy(status = "SCHEDULED", isActive = false).normalizedForCompatibility()
            val saveStaged = remote.upsertRankedSeason(staged)
            if (saveStaged.isFailure) {
                return Result.failure(saveStaged.exceptionOrNull() ?: Exception("Failed to save ranked season to Supabase."))
            }
            val stagedSaved = saveStaged.getOrThrow().normalizedForCompatibility()
            val transitionRes = transitionToRankedSeason(stagedSaved.id)
            if (transitionRes.isFailure) {
                return Result.failure(transitionRes.exceptionOrNull() ?: Exception("Failed to activate ranked season."))
            }
            val activeNow = _activeSeason.value.takeIf { it.id.equals(stagedSaved.id, ignoreCase = true) }
                ?: stagedSaved.copy(status = "ACTIVE", isActive = true).normalizedForCompatibility()
            return Result.success(activeNow)
        }

        val remoteRes = remote.upsertRankedSeason(normalizedInput)
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to save ranked season to Supabase."))
        }
        val saved = remoteRes.getOrThrow().normalizedForCompatibility()

        // Reload season list and active season from Supabase after successful save; preserve historical seasons and single active season.
        val reloaded = remote.fetchRankedSeasons().getOrNull()
        if (reloaded != null && reloaded.isNotEmpty()) {
            val normalizedList = reloaded.map { it.normalizedForCompatibility() }
            _rankedSeasons.value = normalizedList
            _activeSeason.value = normalizedList.firstOrNull { it.isCurrentlyActive } ?: com.example.util.RankedSeasonDto()
        } else {
            val updatedList = buildList {
                add(saved)
                _rankedSeasons.value.forEach { existing ->
                    if (existing.id != saved.id && existing.effectiveSeasonNumber != saved.effectiveSeasonNumber) {
                        if (saved.isCurrentlyActive && existing.isCurrentlyActive) {
                            add(existing.copy(status = "CLOSED", isActive = false))
                        } else {
                            add(existing)
                        }
                    }
                }
            }.sortedByDescending { it.effectiveSeasonNumber }
            _rankedSeasons.value = updatedList
            _activeSeason.value = updatedList.firstOrNull { it.isCurrentlyActive } ?: com.example.util.RankedSeasonDto()
        }
        return Result.success(saved)
    }

    suspend fun transitionToRankedSeason(
        nextSeasonId: String
    ): Result<com.example.util.SeasonTransitionRpcResponse> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val cleanNextId = nextSeasonId.trim()
        if (!com.example.util.TournamentUtils.isValidUuid(cleanNextId)) {
            return Result.failure(Exception("A valid existing season UUID is required to transition seasons."))
        }
        if (_isTransitioningSeason.value) {
            return Result.failure(Exception("Season transition is already in progress."))
        }
        _isTransitioningSeason.value = true
        try {
            val transitionRes = remote.transitionRankedSeasonRpc(cleanNextId)
            if (transitionRes.isFailure) {
                return Result.failure(
                    transitionRes.exceptionOrNull()
                        ?: Exception("Season transition failed on Supabase. Existing season state preserved.")
                )
            }
            val response = transitionRes.getOrThrow()
            if (!response.success) {
                return Result.failure(Exception(response.message.ifBlank { "Season transition failed on Supabase." }))
            }

            // Refresh seasons, season history, and ranked profile ONLY after server confirmation.
            // Never reset Career RP locally.
            remote.fetchRankedSeasons().onSuccess { list ->
                val normalized = list.map { it.normalizedForCompatibility() }
                _rankedSeasons.value = normalized
                _activeSeason.value = normalized.firstOrNull { it.isCurrentlyActive }
                    ?: normalized.firstOrNull { it.id.equals(response.seasonId.ifBlank { cleanNextId }, ignoreCase = true) }
                    ?: com.example.util.RankedSeasonDto()
            }

            seasonalRpCarryoverFloor = 0
            if (currentUser != null) {
                remote.fetchPlayerSeasonHistory(currentUser.id).onSuccess { histList ->
                    _currentPlayerSeasonHistory.value = histList.distinctBy { "${it.userId}_${it.seasonId}" }
                }
                remote.fetchPlayerRankedProfileByUserId(currentUser.id).onSuccess { ownRemote ->
                    if (ownRemote != null && !ownRemote.isUnranked) {
                        val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                            profile = ownRemote,
                            configs = _rankTierConfigs.value
                        )
                        _currentPlayerRankedProfile.value = reconciled
                        com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                            userId = currentUser.id,
                            ign = currentUser.freeFireIgn,
                            profile = reconciled
                        )
                        careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                    }
                }
            }
            return Result.success(response)
        } finally {
            _isTransitioningSeason.value = false
        }
    }

    suspend fun closeSeasonAndStartNext(
        closingSeason: com.example.util.RankedSeasonDto,
        nextSeason: com.example.util.RankedSeasonDto
    ): Result<com.example.util.RankedSeasonDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        if (_isTransitioningSeason.value) {
            return Result.failure(Exception("Season transition is already in progress."))
        }
        val existingMatch = _rankedSeasons.value.firstOrNull { existing ->
            (com.example.util.TournamentUtils.isValidUuid(nextSeason.id.trim()) && existing.id.equals(nextSeason.id.trim(), ignoreCase = true)) ||
                (nextSeason.effectiveSeasonNumber > 0 && existing.effectiveSeasonNumber == nextSeason.effectiveSeasonNumber)
        }
        val targetSeasonRow: com.example.util.RankedSeasonDto = if (existingMatch != null && com.example.util.TournamentUtils.isValidUuid(existingMatch.id)) {
            existingMatch
        } else {
            val toPersist = nextSeason.copy(
                id = if (com.example.util.TournamentUtils.isValidUuid(nextSeason.id.trim())) nextSeason.id.trim() else java.util.UUID.randomUUID().toString(),
                status = "SCHEDULED",
                isActive = false
            ).normalizedForCompatibility()
            val savedRes = remote.upsertRankedSeason(toPersist)
            if (savedRes.isFailure) {
                return Result.failure(
                    savedRes.exceptionOrNull()
                        ?: Exception("Failed to persist next season record before transitioning.")
                )
            }
            savedRes.getOrThrow().normalizedForCompatibility()
        }

        val transitionRpcRes = transitionToRankedSeason(targetSeasonRow.id)
        if (transitionRpcRes.isFailure) {
            return Result.failure(
                transitionRpcRes.exceptionOrNull()
                    ?: Exception("Season transition failed on Supabase. Existing season state preserved.")
            )
        }
        val activeAfter = _activeSeason.value.takeIf { it.isCurrentlyActive && it.id.isNotBlank() }
            ?: _rankedSeasons.value.firstOrNull { it.id.equals(targetSeasonRow.id, ignoreCase = true) }?.copy(status = "ACTIVE", isActive = true)
            ?: targetSeasonRow.copy(status = "ACTIVE", isActive = true)
        return Result.success(activeAfter.normalizedForCompatibility())
    }

    suspend fun upsertRankTierConfig(config: com.example.util.RankTierConfigDto): Result<com.example.util.RankTierConfigDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val remoteRes = remote.upsertRankTierConfig(config)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull()
                    ?: Exception("Failed to save rank tier configuration to Supabase.")
            )
        }
        val saved = remoteRes.getOrThrow()
        val reloaded = remote.fetchRankTierConfigs().getOrNull()
        if (reloaded != null && reloaded.isNotEmpty()) {
            _rankTierConfigs.value = reloaded
        } else {
            _rankTierConfigs.value = (_rankTierConfigs.value.filterNot { it.effectiveTierKey.equals(saved.effectiveTierKey, ignoreCase = true) } + saved)
                .sortedBy { it.effectiveSortOrder }
        }
        recalculateAndSyncRankedState()
        return Result.success(saved)
    }

    suspend fun upsertMission(mission: com.example.util.MissionDto): Result<com.example.util.MissionDto> {
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        if (!isAuthorizedAdmin(currentUser)) {
            return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val existing = _missions.value.firstOrNull {
            (mission.id.isNotBlank() && it.id.equals(mission.id, ignoreCase = true)) ||
                (mission.code.isNotBlank() && it.code.equals(mission.code, ignoreCase = true))
        }
        val versioned = if (existing != null) {
            mission.copy(
                id = existing.id.ifBlank { mission.id },
                code = mission.code.ifBlank { existing.code },
                version = if (mission.version <= existing.version) existing.version + 1 else mission.version
            )
        } else {
            mission
        }
        val remoteRes = remote.upsertMission(versioned)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull()
                    ?: Exception("Failed to save mission to Supabase.")
            )
        }
        val saved = remoteRes.getOrThrow()
        val reloaded = remote.fetchMissions().getOrNull()
        if (reloaded != null && reloaded.isNotEmpty()) {
            _missions.value = reloaded.distinctBy { it.id.ifBlank { it.code } }
        } else {
            _missions.value = (listOf(saved) + _missions.value.filterNot {
                it.id.equals(saved.id, ignoreCase = true) ||
                    (saved.code.isNotBlank() && it.code.equals(saved.code, ignoreCase = true))
            }).distinctBy { it.id.ifBlank { it.code } }
        }
        return Result.success(saved)
    }

    suspend fun sendPresenceHeartbeat(isOnline: Boolean = true) {
        val user = dao.getCurrentUserOnce() ?: _sessionUser.value ?: return
        val status = if (isOnline) "ONLINE" else "OFFLINE"
        val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date())
        com.example.data.remote.SupabaseConfig.registerUserPresence(
            userId = user.id,
            ign = user.freeFireIgn,
            presence = com.example.util.UserPresenceDto(
                userId = user.id,
                status = status,
                lastHeartbeatAt = nowIso
            )
        )
        remote.upsertPresenceHeartbeat(user.id, status)
    }

    suspend fun syncOnlinePresence() {
        remote.fetchOnlinePresences().onSuccess { list ->
            list.forEach { p ->
                com.example.data.remote.SupabaseConfig.registerUserPresence(userId = p.userId, presence = p)
            }
        }
    }

    // ========================================================================
    // REAL-TIME SYNCHRONIZATION LIFECYCLE & EVENT DISPATCH
    // ========================================================================

    fun updateActiveChatChannel(channelType: String?, channelId: String?) {
        activeChatChannel = if (!channelType.isNullOrBlank() && !channelId.isNullOrBlank()) {
            channelType.trim().uppercase() to channelId.trim()
        } else {
            null
        }
    }

    fun startRealtimeSyncIfAuthenticated(userId: String? = null) {
        val resolvedUserId = userId?.takeIf { it.isNotBlank() }
            ?: _sessionUser.value?.id
            ?: return
        ensureNetworkCallbackRegistered()
        if (!isAppInForeground || !com.example.data.remote.SupabaseClientProvider.isNetworkAvailable(resolvedAppContext())) {
            _realtimeState.value = RealtimeEngineState.DISCONNECTED
            return
        }
        if (realtimeActiveUserId == resolvedUserId && realtimeJob?.isActive == true) {
            realtimeScope.launch {
                runCatching { remote.updateRealtimeAuth(remote.currentAccessTokenOrNull()) }
            }
            return
        }
        realtimeActiveUserId = resolvedUserId
        realtimeJob?.cancel()
        realtimeFallbackJob?.cancel()
        realtimeSubscribedTables.clear()

        val accessToken = remote.currentAccessTokenOrNull()
        realtimeJob = remote.startRealtimeSession(
            scope = realtimeScope,
            accessToken = accessToken,
            tables = REALTIME_MONITORED_TABLES,
            onEvent = { event -> handleRealtimeEvent(event) },
            onStatusChanged = { state -> _realtimeState.value = state },
            onReconnected = {
                syncScope.async {
                    runCatching { syncMissedEventsOnReconnect(force = true) }
                }.await()
            },
            onSubscribedTablesChanged = { subscribed ->
                realtimeSubscribedTables.clear()
                realtimeSubscribedTables.addAll(subscribed)
            }
        )

        // Lightweight fallback ONLY for unpublished optional tables (e.g., team_invitations) while active
        realtimeFallbackJob = realtimeScope.launch {
            while (realtimeActiveUserId == resolvedUserId && isAppInForeground) {
                delay(15_000L)
                if (realtimeActiveUserId != resolvedUserId || !isAppInForeground) break
                if (!com.example.data.remote.SupabaseClientProvider.isNetworkAvailable(resolvedAppContext())) continue
                if (("team_invitations" !in REALTIME_MONITORED_TABLES || "team_invitations" !in realtimeSubscribedTables) &&
                    remote.hasActiveSession()
                ) {
                    runCatching {
                        remote.fetchTeamInvitations().onSuccess { invites ->
                            _teamInvitations.value = invites
                        }
                    }
                }
            }
        }
    }

    fun subscribeToInspectedUserRankedRealtime(userId: String) {
        val cleanId = userId.trim()
        if (!com.example.util.TournamentUtils.isValidUuid(cleanId)) return
        remote.subscribeToUserRankedRealtime(
            scope = realtimeScope,
            userId = cleanId,
            onEvent = { event -> handleRealtimeEvent(event) }
        )
    }

    fun unsubscribeFromInspectedUserRankedRealtime(userId: String? = null) {
        remote.unsubscribeFromUserRankedRealtime(userId)
    }

    suspend fun stopRealtimeSync() {
        realtimeActiveUserId = null
        realtimeJob?.cancel()
        realtimeJob = null
        realtimeFallbackJob?.cancel()
        realtimeFallbackJob = null
        realtimeSubscribedTables.clear()
        synchronized(processedRealtimeEvents) {
            processedRealtimeEvents.clear()
        }
        _realtimeState.value = RealtimeEngineState.DISCONNECTED
        runCatching { remote.stopRealtimeSession() }
    }

    suspend fun onAppBackgrounded() {
        isAppInForeground = false
        realtimeLifecycleMutex.withLock {
            if (isAppInForeground) return@withLock
            stopRealtimeSync()
        }
    }

    suspend fun onAppForegrounded(forceSync: Boolean = false) {
        isAppInForeground = true
        val activeUser = realtimeLifecycleMutex.withLock {
            if (!isAppInForeground) return@withLock null
            ensureNetworkCallbackRegistered()
            val user = dao.getCurrentUserOnce() ?: _sessionUser.value ?: return@withLock null
            startRealtimeSyncIfAuthenticated(user.id)
            user
        } ?: return
        val now = System.currentTimeMillis()
        if (!forceSync && now - lastForegroundCatchupSyncMs < 2_000L) {
            return
        }
        syncMissedEventsOnReconnect(force = forceSync)
        runCatching { refreshMyModerationStatus(force = true) }
    }

    suspend fun syncMissedEventsOnReconnect(force: Boolean = false) {
        val activeUser = dao.getCurrentUserOnce() ?: _sessionUser.value ?: return
        if (!com.example.data.remote.SupabaseClientProvider.isNetworkAvailable(resolvedAppContext())) return
        val now = System.currentTimeMillis()
        if (!force && now - lastForegroundCatchupSyncMs < 1_500L) return
        lastForegroundCatchupSyncMs = now

        runCatching { remote.updateRealtimeAuth(remote.currentAccessTokenOrNull()) }
        runCatching { syncUserData(activeUser.id) } // Includes syncRankedAndMissionsData() via rankedSyncMutex
        runCatching { syncTournaments() }
        runCatching { syncAllDirectMessages() }
        val openChannel = activeChatChannel
        if (openChannel != null) {
            runCatching { syncChatMessages(openChannel.first, openChannel.second) }
        } else {
            runCatching { syncChatMessages("GLOBAL", "global_community") }
        }
    }

    private fun shouldProcessRealtimeEvent(event: SupabaseRealtimeEvent): Boolean {
        val primaryRecord = event.record ?: event.oldRecord
        val recordId = primaryRecord?.get("id")?.jsonPrimitive?.contentOrNull
            ?: primaryRecord?.get("user_id")?.jsonPrimitive?.contentOrNull
            ?: ""
        val ts = event.commitTimestamp?.takeIf { it.isNotBlank() }
            ?: primaryRecord?.get("updated_at")?.jsonPrimitive?.contentOrNull
            ?: primaryRecord?.get("created_at")?.jsonPrimitive?.contentOrNull
            ?: ""
        val payloadFingerprint = primaryRecord?.toString().orEmpty().hashCode()
        val dedupeKey = "${event.table}:${event.action}:$recordId:$ts:$payloadFingerprint"
        synchronized(processedRealtimeEvents) {
            if (processedRealtimeEvents.containsKey(dedupeKey)) {
                return false
            }
            processedRealtimeEvents[dedupeKey] = System.currentTimeMillis()
        }
        return true
    }

    private inline fun <reified T> decodeRealtimeRecord(jsonObject: JsonObject?): T? {
        if (jsonObject == null) return null
        return runCatching {
            realtimeJson.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), jsonObject)
        }.onFailure { err ->
            Log.w(tag, "Failed decoding realtime ${T::class.simpleName}: ${err.message}")
        }.getOrNull()
    }

    internal suspend fun handleRealtimeEvent(event: SupabaseRealtimeEvent) {
        if (!shouldProcessRealtimeEvent(event)) return
        val currentUser = dao.getCurrentUserOnce() ?: _sessionUser.value
        val currentUserId = currentUser?.id.orEmpty()
        val oldId = event.oldRecord?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()

        when (event.table) {
            "chat_messages" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        if (com.example.data.remote.SupabaseConfig.isMessagePermanentlyDeleted(oldId)) {
                            dao.markChatMessageDeleted(oldId)
                        } else {
                            dao.deleteChatMessageById(oldId)
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<ChatMessageDto>(event.record) ?: return
                val cleanType = dto.channelType.trim().uppercase()
                val authorized = when (cleanType) {
                    "GLOBAL" -> true
                    "DIRECT" -> currentUser != null && com.example.data.remote.SupabaseConfig.isAuthorizedForDirectChannel(
                        dto.channelId,
                        currentUser.id,
                        currentUser.freeFireIgn
                    )
                    "TEAM" -> currentUser != null && isUserAuthorizedForTeamChannel(dto.channelId, currentUser)
                    "TOURNAMENT" -> {
                        if (currentUser == null) false
                        else if (isAuthorizedAdminRole(currentUser.role) || currentUser.role.equals("ORGANIZER", ignoreCase = true)) true
                        else dao.getRegistration(dto.channelId, currentUser.id)?.status.equals("CONFIRMED", ignoreCase = true)
                    }
                    "SUPPORT" -> {
                        if (currentUser == null) false
                        else if (isAuthorizedAdminRole(currentUser.role)) true
                        else dao.getTicketByIdOnce(dto.channelId)?.userId.equals(currentUser.id, ignoreCase = true)
                    }
                    else -> false
                }
                if (authorized) {
                    reconcileAndInsertChatMessages(listOf(dto.toEntity()))
                }
            }

            "squad_recruitment_posts" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    val oldTeamId = event.oldRecord?.get("team_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (oldId.isNotBlank() || oldTeamId.isNotBlank()) {
                        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.filterNot {
                            (oldId.isNotBlank() && it.id == oldId) ||
                                (oldTeamId.isNotBlank() && it.teamId == oldTeamId)
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<SquadRecruitmentPostDto>(event.record) ?: return
                val existing = _squadRecruitmentPosts.value.firstOrNull {
                    it.id == dto.id || (dto.teamId.isNotBlank() && it.teamId == dto.teamId)
                }
                val localTeam = dto.teamId.takeIf { it.isNotBlank() }?.let { dao.getTeamByIdOnce(it) }
                val enriched = dto.copy(
                    teamName = dto.teamName.ifBlank { existing?.teamName ?: localTeam?.name.orEmpty() },
                    teamTag = dto.teamTag.ifBlank { existing?.teamTag ?: localTeam?.tag.orEmpty() },
                    leaderIgn = dto.leaderIgn.ifBlank { existing?.leaderIgn ?: localTeam?.leaderIgn.orEmpty() },
                    teamLogoUrl = dto.teamLogoUrl?.takeIf { it.isNotBlank() }
                        ?: existing?.teamLogoUrl
                        ?: com.example.data.remote.SupabaseConfig.getTeamLogo(dto.teamId, dto.teamName.ifBlank { localTeam?.name.orEmpty() })
                )
                val updated = _squadRecruitmentPosts.value.map {
                    if (it.id == enriched.id || (enriched.teamId.isNotBlank() && it.teamId == enriched.teamId)) enriched else it
                }.let { list ->
                    if (list.any { it.id == enriched.id }) list else listOf(enriched) + list
                }
                _squadRecruitmentPosts.value = updated
                if (enriched.teamId.isNotBlank()) {
                    com.example.data.remote.SupabaseConfig.updateSquadRecruitmentStatus(
                        enriched.teamId,
                        enriched.resolvedRecruitmentStatus
                    )
                }
            }

            "player_availability_posts" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    val oldPlayerId = event.oldRecord?.get("player_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (oldId.isNotBlank() || oldPlayerId.isNotBlank()) {
                        _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.filterNot {
                            (oldId.isNotBlank() && it.id == oldId) ||
                                (oldPlayerId.isNotBlank() && it.playerId == oldPlayerId)
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<PlayerAvailabilityPostDto>(event.record) ?: return
                val existing = _playerAvailabilityPosts.value.firstOrNull {
                    it.id == dto.id || (dto.playerId.isNotBlank() && it.playerId == dto.playerId)
                }
                var enriched = dto.copy(
                    playerIgn = existing?.playerIgn.orEmpty(),
                    playerUid = existing?.playerUid.orEmpty(),
                    avatarUrl = existing?.avatarUrl,
                    currentRank = existing?.currentRank
                        ?: com.example.data.remote.SupabaseConfig.getUserRankedProfile(dto.playerId)?.formattedCareerRank
                        ?: "Unranked",
                    matchesPlayed = existing?.matchesPlayed ?: 0,
                    totalKills = existing?.totalKills ?: 0,
                    currentSquadName = existing?.currentSquadName ?: "Free Agent"
                )
                if (enriched.playerIgn.isBlank() && enriched.playerId.isNotBlank()) {
                    val localUser = dao.getUserById(enriched.playerId)
                    val remoteProfile = localUser?.let { null }
                        ?: runCatching { remote.fetchPublicPlayerProfilesByIds(listOf(enriched.playerId)).getOrDefault(emptyMap())[enriched.playerId] }.getOrNull()
                    val resolvedIgn = localUser?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.username.orEmpty()
                    val resolvedUid = localUser?.freeFireUid?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.freeFireUid.orEmpty()
                    val resolvedAvatar = localUser?.avatarUrl?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.avatarUrl
                    enriched = enriched.copy(
                        playerIgn = resolvedIgn,
                        playerUid = resolvedUid,
                        avatarUrl = resolvedAvatar,
                        matchesPlayed = localUser?.totalMatches ?: remoteProfile?.totalMatches ?: 0,
                        totalKills = localUser?.totalKills ?: remoteProfile?.totalKills ?: 0
                    )
                }
                _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map {
                    if (it.id == enriched.id || (enriched.playerId.isNotBlank() && it.playerId == enriched.playerId)) enriched else it
                }.let { list ->
                    if (list.any { it.id == enriched.id }) list else listOf(enriched) + list
                }
            }

            "teams" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        dao.deleteTeamMembersByTeamId(oldId)
                        dao.deleteTeamById(oldId)
                        _squadRecruitmentPosts.value = _squadRecruitmentPosts.value.filterNot { it.teamId == oldId }
                        _teamJoinRequests.value = _teamJoinRequests.value.filterNot { it.teamId == oldId }
                        _teamInvitations.value = _teamInvitations.value.filterNot { it.teamId == oldId }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<TeamDto>(event.record) ?: return
                val existing = dao.getTeamByIdOnce(dto.id)
                val leaderIgn = existing?.leaderIgn?.takeIf { it.isNotBlank() }
                    ?: dao.getUserById(dto.leaderUserId)?.freeFireIgn?.takeIf { it.isNotBlank() }
                    ?: runCatching {
                        remote.fetchPublicPlayerProfilesByIds(listOf(dto.leaderUserId)).getOrDefault(emptyMap())[dto.leaderUserId]?.freeFireIgn
                    }.getOrNull().orEmpty()
                dao.insertTeam(dto.toEntity(leaderIgn = leaderIgn))
                if (event.action == RealtimeActionType.INSERT) {
                    runCatching { syncTeamMembersFromRemote(dto.id, null) }
                }
            }

            "team_members" -> {
                val teamIdFromRecord = (event.record ?: event.oldRecord)?.get("team_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (event.action == RealtimeActionType.DELETE && oldId.isNotBlank()) {
                    dao.removeTeamMember(oldId)
                }
                if (teamIdFromRecord.isNotBlank()) {
                    runCatching { syncTeamMembersFromRemote(teamIdFromRecord, null) }
                } else if (event.action != RealtimeActionType.DELETE) {
                    val userIdFromRecord = event.record?.get("user_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (userIdFromRecord.isNotBlank() && userIdFromRecord.equals(currentUserId, ignoreCase = true)) {
                        runCatching { syncUserData(currentUserId) }
                    }
                }
            }

            "team_join_requests" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        _teamJoinRequests.value = _teamJoinRequests.value.filterNot { it.id == oldId }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<TeamJoinRequestDto>(event.record) ?: return
                val existing = _teamJoinRequests.value.firstOrNull { it.id == dto.id }
                val localTeam = dto.teamId.takeIf { it.isNotBlank() }?.let { dao.getTeamByIdOnce(it) }
                val localPlayer = dto.playerId.takeIf { it.isNotBlank() }?.let { dao.getUserById(it) }
                val remoteProfile = if (existing?.applicantIgn.isNullOrBlank() && localPlayer == null && dto.playerId.isNotBlank()) {
                    runCatching {
                        remote.fetchPublicPlayerProfilesByIds(listOf(dto.playerId)).getOrDefault(emptyMap())[dto.playerId]
                    }.getOrNull()
                } else null
                val enriched = dto.copy(
                    applicantIgn = existing?.applicantIgn?.takeIf { it.isNotBlank() }
                        ?: localPlayer?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.username.orEmpty(),
                    applicantUid = existing?.applicantUid?.takeIf { it.isNotBlank() }
                        ?: localPlayer?.freeFireUid?.takeIf { it.isNotBlank() }
                        ?: remoteProfile?.freeFireUid.orEmpty(),
                    teamName = existing?.teamName?.takeIf { it.isNotBlank() } ?: localTeam?.name.orEmpty(),
                    teamTag = existing?.teamTag?.takeIf { it.isNotBlank() } ?: localTeam?.tag.orEmpty()
                )
                val updated = _teamJoinRequests.value.map { if (it.id == enriched.id) enriched else it }
                    .let { list -> if (list.any { it.id == enriched.id }) list else listOf(enriched) + list }
                _teamJoinRequests.value = updated
                if (enriched.status.equals("ACCEPTED", ignoreCase = true) && enriched.teamId.isNotBlank()) {
                    runCatching { refreshSquadDetails(enriched.teamId) }
                    if (enriched.playerId.equals(currentUserId, ignoreCase = true)) {
                        runCatching { syncUserData(currentUserId) }
                    }
                }
            }

            "team_invitations" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        _teamInvitations.value = _teamInvitations.value.filterNot { it.id == oldId }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<TeamInvitationDto>(event.record) ?: return
                val existing = _teamInvitations.value.firstOrNull { it.id == dto.id }
                val localTeam = dto.teamId.takeIf { it.isNotBlank() }?.let { dao.getTeamByIdOnce(it) }
                val enriched = dto.copy(
                    teamName = existing?.teamName?.takeIf { it.isNotBlank() } ?: localTeam?.name.orEmpty(),
                    teamTag = existing?.teamTag?.takeIf { it.isNotBlank() } ?: localTeam?.tag.orEmpty(),
                    teamLogoUrl = existing?.teamLogoUrl ?: com.example.data.remote.SupabaseConfig.getTeamLogo(dto.teamId, localTeam?.name.orEmpty()),
                    leaderIgn = existing?.leaderIgn?.takeIf { it.isNotBlank() } ?: localTeam?.leaderIgn.orEmpty(),
                    playerIgn = existing?.playerIgn.orEmpty(),
                    playerUid = existing?.playerUid.orEmpty()
                )
                _teamInvitations.value = _teamInvitations.value.map { if (it.id == enriched.id) enriched else it }
                    .let { list -> if (list.any { it.id == enriched.id }) list else listOf(enriched) + list }
                if (enriched.isAccepted && enriched.teamId.isNotBlank()) {
                    runCatching { refreshSquadDetails(enriched.teamId) }
                    if (enriched.playerId.equals(currentUserId, ignoreCase = true)) {
                        runCatching { syncUserData(currentUserId) }
                    }
                }
            }

            "friend_requests" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        _friendRequests.value = _friendRequests.value.filterNot { it.id == oldId }
                        if (currentUserId.isNotBlank()) {
                            com.example.data.remote.SupabaseConfig.syncBlockedUsersFromRequests(
                                currentUserId = currentUserId,
                                currentIgn = currentUser?.freeFireIgn,
                                requests = _friendRequests.value,
                                context = appContext
                            )
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<FriendRequestDto>(event.record) ?: return
                val sId = dto.effectiveSenderId
                val rId = dto.effectiveRecipientId
                if (currentUserId.isNotBlank() &&
                    !sId.equals(currentUserId, ignoreCase = true) &&
                    !rId.equals(currentUserId, ignoreCase = true)
                ) {
                    return
                }
                val existing = _friendRequests.value.firstOrNull { it.id == dto.id }
                val missingIds = listOf(sId, rId).filter {
                    it.isNotBlank() && com.example.util.TournamentUtils.isValidUuid(it)
                }.distinct()
                val profilesMap = if (missingIds.isNotEmpty() && (dto.senderIgn.isNullOrBlank() || dto.recipientIgn.isNullOrBlank())) {
                    runCatching { remote.fetchPublicPlayerProfilesByIds(missingIds).getOrDefault(emptyMap()) }.getOrDefault(emptyMap())
                } else emptyMap()
                val enriched = dto.copy(
                    senderId = sId,
                    recipientId = rId,
                    senderIgn = dto.senderIgn?.takeIf { it.isNotBlank() }
                        ?: existing?.senderIgn?.takeIf { it.isNotBlank() }
                        ?: dao.getUserById(sId)?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: profilesMap[sId]?.freeFireIgn,
                    recipientIgn = dto.recipientIgn?.takeIf { it.isNotBlank() }
                        ?: existing?.recipientIgn?.takeIf { it.isNotBlank() }
                        ?: dao.getUserById(rId)?.freeFireIgn?.takeIf { it.isNotBlank() }
                        ?: profilesMap[rId]?.freeFireIgn
                )
                _friendRequests.value = _friendRequests.value.map { if (it.id == enriched.id) enriched else it }
                    .let { list -> if (list.any { it.id == enriched.id }) list else listOf(enriched) + list }
                if (currentUserId.isNotBlank()) {
                    com.example.data.remote.SupabaseConfig.syncBlockedUsersFromRequests(
                        currentUserId = currentUserId,
                        currentIgn = currentUser?.freeFireIgn,
                        requests = _friendRequests.value,
                        context = appContext
                    )
                }
            }

            "user_notifications" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) dao.deleteNotificationById(oldId)
                    return
                }
                val dto = decodeRealtimeRecord<UserNotificationDto>(event.record) ?: return
                if (currentUserId.isBlank() || !dto.userId.equals(currentUserId, ignoreCase = true)) return
                dao.insertNotifications(listOf(dto.toEntity()))

                // Cross-trigger targeted sync for unpublished tables (team_invitations, tournament_results, etc.)
                val typeLower = dto.notificationType.lowercase()
                val destLower = dto.destination.lowercase()
                when {
                    "invit" in typeLower || "squad" in typeLower || "squad" in destLower || "team" in typeLower -> {
                        runCatching {
                            remote.fetchTeamInvitations().onSuccess { _teamInvitations.value = it }
                        }
                        runCatching { syncSquadRecruitmentData(currentUserId) }
                    }
                    "result" in typeLower || "rank" in typeLower || "prize" in typeLower -> {
                        runCatching {
                            remote.fetchTournamentResultsResult().onSuccess { list ->
                                dao.reconcileResults(list.map { it.toEntity() })
                            }
                        }
                    }
                    "wallet" in typeLower || "deposit" in typeLower || "withdraw" in typeLower || "wallet" in destLower -> {
                        runCatching { syncUserData(currentUserId) }
                    }
                }
            }

            "tournaments" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) dao.deleteTournamentById(oldId)
                    return
                }
                val dto = decodeRealtimeRecord<TournamentDto>(event.record) ?: return
                val existing = dao.getTournamentByIdOnce(dto.id)
                val base = dto.toEntity()
                val resolvedBanner = base.bannerUrl.ifBlank {
                    com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(existing?.bannerUrl)
                }
                dao.insertTournament(
                    base.copy(
                        organizerId = dto.organizerId?.takeIf { it.isNotBlank() } ?: existing?.organizerId ?: base.organizerId,
                        organizerName = existing?.organizerName?.takeIf { it.isNotBlank() } ?: base.organizerName,
                        bannerUrl = resolvedBanner
                    )
                )
            }

            "tournament_matches" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) dao.deleteMatch(oldId)
                    return
                }
                val dto = decodeRealtimeRecord<TournamentMatchDto>(event.record) ?: return
                dao.insertMatch(dto.toEntity())
            }

            "tournament_results" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    remote.fetchTournamentResultsResult().onSuccess { list ->
                        dao.reconcileResults(list.map { it.toEntity() })
                    }
                    if (currentUserId.isNotBlank()) {
                        runCatching { recalculateAndSyncRankedState(currentUserId) }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<TournamentResultDto>(event.record) ?: return
                dao.insertResults(listOf(dto.toEntity()))
                if (currentUserId.isNotBlank()) {
                    runCatching { recalculateAndSyncRankedState(currentUserId) }
                }
            }

            "player_ranked_profiles" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    val deletedUid = event.oldRecord?.get("user_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (deletedUid.isNotBlank()) {
                        com.example.data.remote.SupabaseConfig.removeUserRankedProfile(deletedUid)
                        if (currentUserId.isNotBlank() && deletedUid.equals(currentUserId, ignoreCase = true)) {
                            _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked(currentUserId)
                        }
                        _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                            if (post.playerId.equals(deletedUid, ignoreCase = true)) {
                                post.copy(currentRank = "Unranked")
                            } else {
                                post
                            }
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<com.example.util.PlayerRankedProfileDto>(event.record) ?: return
                if (dto.userId.isBlank()) return
                val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                    profile = dto,
                    configs = _rankTierConfigs.value
                )
                com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                    userId = reconciled.userId,
                    profile = reconciled
                )
                if (currentUserId.isNotBlank() && reconciled.userId.equals(currentUserId, ignoreCase = true)) {
                    ensureCarryoverFloorUser(currentUserId)
                    careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                    if (_activeSeason.value.isCurrentlyActive &&
                        (reconciled.seasonId.isNullOrBlank() ||
                            reconciled.seasonId.equals(_activeSeason.value.id, ignoreCase = true) ||
                            reconciled.seasonId.equals(_activeSeason.value.effectiveSeasonKey, ignoreCase = true))
                    ) {
                        seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, reconciled.seasonalRp)
                    }
                    _currentPlayerRankedProfile.value = reconciled
                }
                _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                    if (post.playerId.equals(reconciled.userId, ignoreCase = true)) {
                        post.copy(currentRank = reconciled.formattedCareerRank)
                    } else {
                        post
                    }
                }
            }

            "public_player_profile_data" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        com.example.data.remote.SupabaseConfig.removeUserRankedProfile(oldId)
                        if (currentUserId.isNotBlank() && oldId.equals(currentUserId, ignoreCase = true)) {
                            _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked(currentUserId)
                        }
                        _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                            if (post.playerId.equals(oldId, ignoreCase = true)) {
                                post.copy(currentRank = "Unranked")
                            } else {
                                post
                            }
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<com.example.data.remote.dto.UserDto>(event.record) ?: return
                if (dto.id.isBlank()) return
                val reconciled = com.example.util.PlayerRankedProfileDto.fromPublicProfileData(
                    userDto = dto,
                    configs = _rankTierConfigs.value
                )
                if (reconciled != null && !reconciled.isUnranked) {
                    com.example.data.remote.SupabaseConfig.registerUserRankedProfile(
                        userId = dto.id,
                        ign = dto.freeFireIgn,
                        profile = reconciled
                    )
                    if (currentUserId.isNotBlank() && dto.id.equals(currentUserId, ignoreCase = true)) {
                        ensureCarryoverFloorUser(currentUserId)
                        careerRpCarryoverFloor = maxOf(careerRpCarryoverFloor, reconciled.careerRp)
                        seasonalRpCarryoverFloor = maxOf(seasonalRpCarryoverFloor, reconciled.seasonalRp)
                        _currentPlayerRankedProfile.value = reconciled
                    }
                    _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                        if (post.playerId.equals(dto.id, ignoreCase = true)) {
                            post.copy(currentRank = reconciled.formattedCareerRank)
                        } else {
                            post
                        }
                    }
                } else {
                    com.example.data.remote.SupabaseConfig.removeUserRankedProfile(dto.id)
                    if (currentUserId.isNotBlank() && dto.id.equals(currentUserId, ignoreCase = true)) {
                        _currentPlayerRankedProfile.value = com.example.util.PlayerRankedProfileDto.unranked(currentUserId)
                    }
                    _playerAvailabilityPosts.value = _playerAvailabilityPosts.value.map { post ->
                        if (post.playerId.equals(dto.id, ignoreCase = true)) {
                            post.copy(currentRank = "Unranked")
                        } else {
                            post
                        }
                    }
                }
            }

            "registrations" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (currentUserId.isNotBlank()) {
                        remote.fetchRegistrationsResult(userId = currentUserId).onSuccess { list ->
                            dao.reconcileUserRegistrations(currentUserId, list.map { it.toEntity() })
                        }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<RegistrationDto>(event.record) ?: return
                if (dto.userId.equals(currentUserId, ignoreCase = true) || isAuthorizedOrganizerOrAdmin(currentUser)) {
                    dao.insertRegistration(dto.toEntity())
                }
            }

            "home_banners" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) dao.deleteHomeBanner(oldId)
                    return
                }
                val dto = decodeRealtimeRecord<HomeBannerDto>(event.record) ?: return
                dao.insertHomeBanner(dto.toEntity())
            }

            "match_modes_config" -> {
                runCatching { syncMatchModesConfig() }
            }

            "wallet_accounts" -> {
                val dto = decodeRealtimeRecord<WalletAccountDto>(event.record) ?: return
                if (dto.userId.equals(currentUserId, ignoreCase = true)) {
                    dao.insertWalletAccount(dto.toEntity())
                    if (currentUser != null) {
                        val updatedUser = currentUser.copy(walletBalance = dto.availableBalance.toDouble())
                        dao.updateUser(updatedUser)
                        _sessionUser.value = updatedUser
                    }
                }
            }

            "wallet_ledger" -> {
                val dto = decodeRealtimeRecord<WalletLedgerDto>(event.record) ?: return
                if (dto.userId.equals(currentUserId, ignoreCase = true)) {
                    dao.insertLedgerTransaction(dto.toEntity())
                }
            }

            "wallet_deposits" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (currentUserId.isNotBlank()) runCatching { syncUserData(currentUserId) }
                    return
                }
                val dto = decodeRealtimeRecord<WalletDepositDto>(event.record) ?: return
                val isAdmin = isAuthorizedAdmin(currentUser)
                if (dto.userId.equals(currentUserId, ignoreCase = true) || isAdmin) {
                    val u = dao.getUserById(dto.userId)
                    dao.insertDeposit(
                        dto.toEntity(
                            userFullName = u?.fullName.orEmpty(),
                            userIgn = u?.freeFireIgn.orEmpty()
                        )
                    )
                }
            }

            "wallet_withdrawals" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (currentUserId.isNotBlank()) runCatching { syncUserData(currentUserId) }
                    return
                }
                val dto = decodeRealtimeRecord<WalletWithdrawalDto>(event.record) ?: return
                val isAdmin = isAuthorizedAdmin(currentUser)
                if (dto.userId.equals(currentUserId, ignoreCase = true) || isAdmin) {
                    val u = dao.getUserById(dto.userId)
                    dao.insertWithdrawal(
                        dto.toEntity(
                            userFullName = u?.fullName.orEmpty(),
                            userIgn = u?.freeFireIgn.orEmpty()
                        )
                    )
                }
            }

            "support_tickets" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (currentUserId.isNotBlank()) runCatching { syncUserData(currentUserId) }
                    return
                }
                val dto = decodeRealtimeRecord<SupportTicketDto>(event.record) ?: return
                val isAdmin = isAuthorizedAdmin(currentUser)
                if (dto.userId.equals(currentUserId, ignoreCase = true) || isAdmin) {
                    val u = dao.getUserById(dto.userId)
                    dao.insertTicket(dto.toEntity(userName = u?.fullName.orEmpty()))
                }
            }

            "championships" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    if (oldId.isNotBlank()) {
                        _championships.value = _championships.value.filterNot { it.id == oldId }
                    }
                    return
                }
                val dto = decodeRealtimeRecord<ChampionshipDto>(event.record) ?: return
                _championships.value = _championships.value.map { if (it.id == dto.id) dto else it }
                    .let { list -> if (list.any { it.id == dto.id }) list else listOf(dto) + list }
            }

            "championship_matches" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    val champId = event.oldRecord?.get("championship_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (champId.isNotBlank() && oldId.isNotBlank()) {
                        val existing = _championshipMatches.value[champId].orEmpty()
                        _championshipMatches.value = _championshipMatches.value + (champId to existing.filterNot { it.id == oldId })
                    }
                    return
                }
                val dto = decodeRealtimeRecord<ChampionshipMatchDto>(event.record) ?: return
                val existing = _championshipMatches.value[dto.championshipId].orEmpty()
                val updated = (existing.filterNot { it.id == dto.id } + dto).sortedBy { it.matchNumber }
                _championshipMatches.value = _championshipMatches.value + (dto.championshipId to updated)
            }

            "championship_participants" -> {
                if (event.action == RealtimeActionType.DELETE) {
                    val champId = event.oldRecord?.get("championship_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (champId.isNotBlank() && oldId.isNotBlank()) {
                        val existing = _championshipParticipants.value[champId].orEmpty()
                        _championshipParticipants.value = _championshipParticipants.value + (champId to existing.filterNot { it.id == oldId })
                    }
                    return
                }
                val dto = decodeRealtimeRecord<ChampionshipParticipantDto>(event.record) ?: return
                val existing = _championshipParticipants.value[dto.championshipId].orEmpty()
                val updated = (existing.filterNot { it.id == dto.id } + dto).sortedBy { it.slotNumber }
                _championshipParticipants.value = _championshipParticipants.value + (dto.championshipId to updated)
            }
        }
    }

    companion object {
        // Verified against production Supabase `supabase_realtime` publication (all 23 tables live-subscribed).
        val REALTIME_MONITORED_TABLES = listOf(
            "chat_messages",
            "squad_recruitment_posts",
            "player_availability_posts",
            "teams",
            "team_members",
            "team_join_requests",
            "team_invitations",
            "friend_requests",
            "user_notifications",
            "tournaments",
            "tournament_matches",
            "tournament_results",
            "registrations",
            "home_banners",
            "match_modes_config",
            "wallet_accounts",
            "wallet_ledger",
            "wallet_deposits",
            "wallet_withdrawals",
            "support_tickets",
            "championships",
            "championship_matches",
            "championship_participants",
            "player_ranked_profiles",
            "public_player_profile_data"
        )
    }
}



