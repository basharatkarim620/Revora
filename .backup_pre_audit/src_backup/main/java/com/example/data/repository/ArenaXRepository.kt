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
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.SupportTicketDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.TournamentResultDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.util.MatchRewardCalculator
import com.example.util.ParticipantResultState
import com.example.util.TournamentUtils.resolveTournamentId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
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

class ArenaXRepository(
    private val dao: ArenaXDao,
    private val remote: SupabaseDataSource = SupabaseDataSource(),
    autoInitSync: Boolean = true
) {

    private val tag = "ArenaXRepository"

    val currentUser: Flow<UserEntity?> = dao.getCurrentUser().catch { e ->
        Log.e(tag, "Error observing currentUser", e)
        emit(null)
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

    init {
        if (autoInitSync) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    restoreSession()
                    syncTournaments()
                    syncWalletSettings()
                    syncHomeBanners()
                } catch (e: Exception) {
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

    fun getUserTickets(userId: String): Flow<List<SupportTicketEntity>> = dao.getUserTickets(userId)

    fun getResultsForTournament(tournamentId: String): Flow<List<TournamentResultEntity>> =
        dao.getResultsForTournament(resolveTournamentId(tournamentId))

    fun getWalletAccount(userId: String): Flow<WalletAccountEntity?> = dao.getWalletAccount(userId)

    fun getWalletLedger(userId: String): Flow<List<WalletLedgerEntity>> = dao.getWalletLedger(userId)

    fun getWalletDeposits(userId: String): Flow<List<WalletDepositEntity>> = dao.getWalletDeposits(userId)

    fun getUserWithdrawals(userId: String): Flow<List<WalletWithdrawalEntity>> = dao.getUserWithdrawals(userId)

    fun getUserRefundRequests(userId: String): Flow<List<RefundRequestEntity>> = dao.getUserRefundRequests(userId)

    suspend fun restoreSession() {
        Log.d("ArenaX_Auth", "Session check in restoreSession: hasActiveSession=${remote.hasActiveSession()}")
        if (!remote.hasActiveSession()) {
            Log.d("ArenaX_Auth", "No active session detected. Ensuring local users are logged out.")
            dao.logoutAllUsers()
            return
        }
        val userDto = remote.restoreSession()
        if (userDto != null) {
            Log.d("ArenaX_Auth", "Active session successfully restored for user ID: ${userDto.id}")
            val userEntity = userDto.toEntity(isLoggedIn = true)
            dao.insertUser(userEntity)
            dao.loginUser(userEntity.id)
            syncUserData(userEntity.id)
        } else {
            Log.d("ArenaX_Auth", "Restore session returned null user. Logging out local state.")
            dao.logoutAllUsers()
        }
    }

    suspend fun login(email: String, pass: String): com.example.data.remote.supabase.AuthResult {
        Log.d("ArenaX_Auth", "Repository login initiated")
        return when (val res = remote.signIn(email, pass)) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting authenticated user into Room cache: ${res.user.id}")
                dao.logoutAllUsers()
                val userEntity = res.user.toEntity(isLoggedIn = true)
                dao.insertUser(userEntity)
                dao.loginUser(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Log.d("ArenaX_Auth", "Profile synchronization started for user ID: ${userEntity.id}")
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncHomeBanners()
                        Log.d("ArenaX_Auth", "Profile synchronization completed for user ID: ${userEntity.id}")
                    } catch (e: Exception) {
                        Log.w("ArenaX_Auth", "Post-login sync caught error (auth preserved): ${e.message}")
                    }
                }
                res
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
        return when (val res = remote.signUp(
            email = email,
            pass = pass,
            fullName = fullName,
            username = username,
            ign = ign,
            uid = uid,
            mode = mode,
            teamName = teamName,
            mobileNumber = mobileNumber
        )) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting registered user into Room cache: ${res.user.id}")
                dao.logoutAllUsers()
                val userEntity = res.user.toEntity(isLoggedIn = true)
                dao.insertUser(userEntity)
                dao.loginUser(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Log.d("ArenaX_Auth", "Profile synchronization started for user ID: ${userEntity.id}")
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncHomeBanners()
                        Log.d("ArenaX_Auth", "Profile synchronization completed for user ID: ${userEntity.id}")
                    } catch (e: Exception) {
                        Log.w("ArenaX_Auth", "Post-signup sync caught error (auth preserved): ${e.message}")
                    }
                }
                res
            }
            is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> res
            is com.example.data.remote.supabase.AuthResult.Error -> res
        }
    }

    fun isAuthCallbackIntent(intent: android.content.Intent?): Boolean {
        return remote.isAuthCallbackIntent(intent)
    }

    suspend fun handleAuthDeepLink(intent: android.content.Intent): com.example.data.remote.supabase.AuthResult {
        Log.d("ArenaX_Auth", "Repository handling auth callback deep link")
        return when (val res = remote.handleAuthDeepLink(intent)) {
            is com.example.data.remote.supabase.AuthResult.Authenticated -> {
                Log.d("ArenaX_Auth", "Repository inserting verified user from deep link into Room cache: ${res.user.id}")
                dao.logoutAllUsers()
                val userEntity = res.user.toEntity(isLoggedIn = true)
                dao.insertUser(userEntity)
                dao.loginUser(userEntity.id)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        syncUserData(userEntity.id)
                        syncTournaments()
                        syncHomeBanners()
                    } catch (e: Exception) {
                        Log.w("ArenaX_Auth", "Post-deeplink sync caught error (auth preserved): ${e.message}")
                    }
                }
                res
            }
            is com.example.data.remote.supabase.AuthResult.ConfirmationEmailSent -> res
            is com.example.data.remote.supabase.AuthResult.Error -> res
        }
    }

    suspend fun logout() {
        Log.d("ArenaX_Auth", "Signout initiated: clearing Supabase session and local database auth state")
        remote.signOut()
        dao.logoutAllUsers()
        dao.clearAllDeposits()
        dao.clearAllWithdrawals()
        dao.clearAllRefundRequests()
        dao.clearAllTickets()
        dao.clearAllTournamentRoomCredentials()
        dao.clearAllMatchRoomCredentials()
        Log.d("ArenaX_Auth", "Signout completed: local session cleared")
    }

    suspend fun updateUserProfile(user: UserEntity) {
        dao.updateUser(user)
        remote.updateUserProfile(
            userId = user.id,
            ign = user.freeFireIgn,
            uid = user.freeFireUid,
            mode = user.preferredMode,
            teamName = user.teamName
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
                val remoteTournaments = tournamentsRes.getOrThrow()
                val now = System.currentTimeMillis()
                val entities = remoteTournaments.map { tDto ->
                    val startMillis = com.example.util.DateTimeUtils.parseIsoUTC(tDto.startTime)
                    if (tDto.status == "UPCOMING" && startMillis > now) {
                        val statusUpdated = remote.updateTournamentStatus(tDto.id, "REGISTRATION_OPEN").isSuccess
                        if (statusUpdated) {
                            tDto.copy(status = "REGISTRATION_OPEN").toEntity()
                        } else {
                            tDto.toEntity()
                        }
                    } else {
                        tDto.toEntity()
                    }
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
                        val leaderIgn = localUser?.freeFireIgn?.takeIf { it.isNotBlank() }
                            ?: profilesMap[leaderId]?.freeFireIgn.orEmpty()
                        val entity = primaryTeam.toEntity(leaderIgn = leaderIgn)
                        dao.reconcileLeaderTeamId(
                            leaderUserId = leaderId,
                            authoritativeTeam = entity
                        )
                        authoritativeEntities.add(entity)
                        // Also retain any additional teams for the same leader if present remotely
                        leaderTeams.drop(1).forEach { extraTeam ->
                            authoritativeEntities.add(extraTeam.toEntity(leaderIgn = leaderIgn))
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

    private suspend fun syncTeamMembersFromRemote(teamId: String, knownLeader: UserEntity? = null) {
        val membersRes = remote.fetchTeamMembersResult(teamId)
        if (membersRes.isFailure) return
        val remoteMembers = membersRes.getOrThrow()
        if (remoteMembers.isEmpty()) {
            dao.reconcileTeamMembers(teamId, emptyList())
            return
        }
        val memberUserIds = remoteMembers.map { it.userId }.distinct()
        val profilesMap = remote.fetchPublicPlayerProfilesByIds(memberUserIds).getOrDefault(emptyMap())
        val existingLocalById = dao.getTeamMembersOnce(teamId).associateBy { it.userId }

        val entities = remoteMembers.map { mDto ->
            val profile = profilesMap[mDto.userId]
            val localExisting = existingLocalById[mDto.userId]
            val isKnownLeader = knownLeader != null && knownLeader.id == mDto.userId
            val ign = when {
                isKnownLeader && knownLeader!!.freeFireIgn.isNotBlank() -> knownLeader.freeFireIgn
                !profile?.freeFireIgn.isNullOrBlank() -> profile!!.freeFireIgn!!
                !profile?.username.isNullOrBlank() -> profile!!.username!!
                !localExisting?.ign.isNullOrBlank() -> localExisting!!.ign
                else -> "Player"
            }
            val uid = when {
                isKnownLeader && knownLeader!!.freeFireUid.isNotBlank() -> knownLeader.freeFireUid
                !profile?.freeFireUid.isNullOrBlank() -> profile!!.freeFireUid!!
                !localExisting?.uid.isNullOrBlank() -> localExisting!!.uid
                else -> "Verified"
            }
            mDto.toEntity(ign = ign, uid = uid)
        }
        dao.reconcileTeamMembers(teamId, entities)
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
            // Network/session error: do not create anything remotely; fall back to existing local ID if present
            return localTeam?.id ?: preferredTeamId.takeIf { it.isNotBlank() }
        }
    }

    suspend fun syncUserData(userId: String) {
        try {
            val remoteProfile = remote.getUserProfile(userId)
            var currentEntity = if (remoteProfile != null) {
                val ent = remoteProfile.toEntity(isLoggedIn = true)
                dao.updateUser(ent)
                ent
            } else {
                dao.getUserById(userId)
            }

            // Reconcile user's team state against authoritative Supabase teams & memberships
            // NEVER auto-recreate a team that was deleted on Supabase merely because local data has a teamName.
            if (currentEntity != null) {
                val leaderTeamsRes = remote.fetchTeamsByLeaderResult(userId)
                val membershipsRes = remote.fetchUserTeamMembershipsResult(userId)

                if (leaderTeamsRes.isSuccess) {
                    val remoteLeaderTeams = leaderTeamsRes.getOrThrow()
                    if (remoteLeaderTeams.isNotEmpty()) {
                        val primaryTeam = remoteLeaderTeams.first()
                        val authoritativeEntity = primaryTeam.toEntity(leaderIgn = currentEntity.freeFireIgn)
                        dao.reconcileLeaderTeamId(userId, authoritativeEntity)
                        syncTeamMembersFromRemote(primaryTeam.id, currentEntity)
                        val remoteMessages = remote.getChatMessages("TEAM", primaryTeam.id)
                        if (remoteMessages.isNotEmpty()) {
                            dao.insertChatMessages(remoteMessages.map { it.toEntity() })
                        }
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
                                            dao.insertChatMessages(remoteMessages.map { it.toEntity() })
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
        val rpcStatus = resObj["status"]?.jsonPrimitive?.content.orEmpty()
        val tour = dao.getTournamentByIdOnce(resolvedTourId)

        if (rpcStatus == "UPCOMING_FALLBACK") {
            val requiredAc = ((tour?.entryFee ?: 0.0) * 10).toInt()
            val walletAccount = dao.getWalletAccountOnce(user.id)
            val availableAc = walletAccount?.availableBalance ?: (user.walletBalance * 10).toInt()
            if (requiredAc > 0 && availableAc < requiredAc) {
                return Result.failure(
                    Exception("Insufficient coins. Required: $requiredAc AC, Available: $availableAc AC")
                )
            }
            val nextSlot = (tour?.registeredSlots ?: dao.getRegistrationCount(resolvedTourId)) + 1
            val regId = resObj["registration_id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
            val regEntity = RegistrationEntity(
                id = regId,
                tournamentId = resolvedTourId,
                userId = user.id,
                playerIgn = playerIgn,
                playerUid = playerUid,
                teamName = teamName.ifEmpty { "Squad $playerIgn" },
                teammateIgnList = teammateList,
                entryFeePaid = (tour?.entryFee ?: 0.0),
                paymentStatus = if (requiredAc > 0) "COMPLETED" else "FREE",
                transactionRef = regId.take(8),
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = nextSlot
            )
            dao.insertRegistration(regEntity)
            if (tour != null) {
                dao.updateTournament(tour.copy(registeredSlots = (tour.registeredSlots + 1).coerceAtMost(tour.maxSlots)))
            }
            if (requiredAc > 0) {
                val newAvailableAc = (availableAc - requiredAc).coerceAtLeast(0)
                if (walletAccount != null) {
                    dao.updateWalletAccount(
                        walletAccount.copy(
                            availableBalance = newAvailableAc,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                dao.updateUser(user.copy(walletBalance = newAvailableAc / 10.0))
                dao.insertLedgerTransaction(
                    WalletLedgerEntity(
                        id = UUID.randomUUID().toString(),
                        userId = user.id,
                        walletAccountId = walletAccount?.id ?: "",
                        transactionType = "TOURNAMENT_ENTRY",
                        direction = "DEBIT",
                        amount = requiredAc,
                        currencyCode = "AC",
                        status = "COMPLETED",
                        idempotencyKey = idempotencyKey,
                        referenceType = "REGISTRATION",
                        referenceId = resolvedTourId,
                        description = "Tournament Entry Fee: ${tour?.name ?: "Tournament"} (-$requiredAc AC)"
                    )
                )
            }
            return Result.success(regEntity)
        }

        val regId = resObj["registration_id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
        val slotNumber = resObj["slot_number"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1
        val feePaidAc = resObj["entry_fee_ac"]?.jsonPrimitive?.content?.toDoubleOrNull()
            ?: resObj["entry_fee_paid"]?.jsonPrimitive?.content?.toDoubleOrNull()
            ?: ((tour?.entryFee ?: 0.0) * 10.0)

        val regEntity = RegistrationEntity(
            id = regId,
            tournamentId = resolvedTourId,
            userId = user.id,
            playerIgn = playerIgn,
            playerUid = playerUid,
            teamName = teamName.ifEmpty { "Squad $playerIgn" },
            teammateIgnList = teammateList,
            entryFeePaid = feePaidAc / 10.0,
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
        if (tour != null) {
            dao.updateTournament(tour.copy(roomId = roomId, roomPassword = roomPassword, roomReleased = true))
        }
        return Result.success(Pair(roomId, roomPassword))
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
        val coinAmount = resObj["coin_amount"]?.jsonPrimitive?.content?.toIntOrNull() ?: (amountInr * 10)

        val user = dao.getUserById(userId)
        val deposit = WalletDepositEntity(
            id = depId,
            userId = userId,
            userFullName = user?.fullName ?: "",
            userIgn = user?.freeFireIgn ?: "",
            amountInrPaise = amountInr * 100L,
            coinAmount = coinAmount,
            conversionRateSnapshot = 10,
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
    }

    suspend fun rejectDeposit(depositId: String, adminId: String, reason: String): Result<WalletDepositEntity> {
        val res = remote.adminRejectDeposit(depositId, reason)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Deposit rejection failed."))
        }
        val deposit = dao.getDepositById(depositId)
        val updated = deposit?.copy(
            status = "REJECTED",
            rejectionReason = reason,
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
    }

    suspend fun submitWithdrawalRequest(
        userId: String,
        amountAc: Int,
        receivingUpiId: String
    ): Result<WalletWithdrawalEntity> {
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

        val withdrawal = WalletWithdrawalEntity(
            id = wthId,
            userId = userId,
            userFullName = user?.fullName ?: "Player",
            userIgn = user?.freeFireIgn ?: "",
            coinAmount = amountAc,
            amountInr = (amountAc.toDouble() / 10.0),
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
        val wth = dao.getWithdrawalById(withdrawalId)
            ?: return Result.failure(Exception("Withdrawal '$withdrawalId' not found."))
        val updated = wth.copy(
            status = "PROCESSING",
            reviewedBy = adminId,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateWithdrawal(updated)
        return Result.success(updated)
    }

    suspend fun approveAndCompleteWithdrawalPayout(
        withdrawalId: String,
        adminId: String,
        payoutReference: String
    ): Result<WalletWithdrawalEntity> {
        val res = remote.adminCompleteWithdrawal(withdrawalId, payoutReference)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Withdrawal completion failed."))
        }

        val wth = dao.getWithdrawalById(withdrawalId)
        val updated = wth?.copy(
            status = "COMPLETED",
            payoutReference = payoutReference,
            reviewedBy = adminId,
            reviewedAt = System.currentTimeMillis()
        ) ?: WalletWithdrawalEntity(
            id = withdrawalId,
            userId = "",
            coinAmount = 0,
            amountInr = 0.0,
            receivingUpiId = "",
            status = "COMPLETED"
        )
        dao.updateWithdrawal(updated)
        if (updated.userId.isNotEmpty()) {
            syncUserData(updated.userId)
        }
        syncAdminDepositsAndWithdrawals()
        return Result.success(updated)
    }

    suspend fun rejectWithdrawal(
        withdrawalId: String,
        adminId: String,
        reason: String
    ): Result<WalletWithdrawalEntity> {
        val res = remote.adminRejectWithdrawal(withdrawalId, reason)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Withdrawal rejection failed."))
        }

        val wth = dao.getWithdrawalById(withdrawalId)
        val updated = wth?.copy(
            status = "REJECTED",
            rejectionReason = reason,
            reviewedBy = adminId,
            reviewedAt = System.currentTimeMillis()
        ) ?: WalletWithdrawalEntity(
            id = withdrawalId,
            userId = "",
            coinAmount = 0,
            amountInr = 0.0,
            receivingUpiId = "",
            status = "REJECTED"
        )
        dao.updateWithdrawal(updated)
        if (updated.userId.isNotEmpty()) {
            syncUserData(updated.userId)
        }
        syncAdminDepositsAndWithdrawals()
        return Result.success(updated)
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
        val dto = com.example.data.remote.dto.WalletSettingsDto(
            id = settings.id,
            conversionRate = settings.conversionRate,
            minDepositInr = settings.minDepositInr,
            maxDepositInr = settings.maxDepositInr,
            minWithdrawalAc = settings.minWithdrawalAc,
            maxWithdrawalAc = settings.maxWithdrawalAc,
            isDepositEnabled = settings.isDepositEnabled,
            isWithdrawalEnabled = settings.isWithdrawalEnabled,
            isCoinEntryEnabled = settings.isCoinEntryEnabled,
            isRewardCreditEnabled = settings.isRewardCreditEnabled,
            adminUpiId = settings.adminUpiId,
            adminPayeeName = settings.adminPayeeName,
            adminQrCodeUrl = settings.adminUpiQrUrl,
            depositInstructions = settings.paymentInstructions,
            withdrawalInstructions = "Withdrawals are processed within 2-24 hours via UPI."
        )
        val remoteRes = remote.updateWalletSettings(dto)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to update wallet settings on server.")
            )
        }
        dao.updateWalletSettings(settings)
        return Result.success(Unit)
    }

    // ========================================================================
    // TOURNAMENTS & MATCHES
    // ========================================================================

    private fun normalizeRemoteMatchStatus(localStatus: String): String = when (localStatus.uppercase()) {
        "LIVE", "ONGOING" -> "LIVE"
        "FINISHED", "COMPLETED" -> "FINISHED"
        "ABANDONED", "CANCELLED" -> "ABANDONED"
        else -> "PENDING"
    }

    suspend fun createTournamentWithMatches(
        tournament: TournamentEntity,
        matches: List<TournamentMatchEntity>
    ): Result<TournamentEntity> {
        val resolvedTourId = resolveTournamentId(tournament.id)
        val tDto = TournamentDto(
            id = resolvedTourId,
            title = tournament.name,
            gameMode = tournament.mode,
            map = tournament.mapName,
            matchType = "BATTLE_ROYALE",
            entryFeeAc = (tournament.entryFee * 10).toInt(),
            prizePoolAc = (tournament.prizePool * 10).toInt(),
            perKillAc = (tournament.rewardPerKill * 10).toInt(),
            maxSlots = tournament.maxSlots,
            registeredSlots = tournament.registeredSlots,
            status = tournament.status,
            startTime = com.example.util.DateTimeUtils.formatIsoUTC(tournament.matchTimeMillis),
            roomId = tournament.roomId ?: "",
            roomPassword = tournament.roomPassword ?: "",
            roomReleased = tournament.roomReleased,
            rules = tournament.rules,
            bannerUrl = tournament.bannerUrl,
            rewardNotes = tournament.rewardNotes
        )
        val mDtos = matches.map { m ->
            TournamentMatchDto(
                id = m.id,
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
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to create tournament on server."))
        }
        val savedTournament = tournament.copy(id = resolvedTourId)
        dao.insertTournament(savedTournament)
        if (matches.isNotEmpty()) {
            dao.insertMatches(matches.map { it.copy(tournamentId = resolvedTourId) })
        }
        return Result.success(savedTournament)
    }

    suspend fun updateTournament(tournament: TournamentEntity): Result<TournamentEntity> {
        if (!remote.hasActiveSession()) {
            return Result.failure(Exception("Authentication session required to update tournament."))
        }
        val resolvedTourId = resolveTournamentId(tournament.id)
        val tDto = TournamentDto(
            id = resolvedTourId,
            title = tournament.name,
            gameMode = tournament.mode,
            map = tournament.mapName,
            matchType = "BATTLE_ROYALE",
            entryFeeAc = (tournament.entryFee * 10).toInt(),
            prizePoolAc = (tournament.prizePool * 10).toInt(),
            perKillAc = (tournament.rewardPerKill * 10).toInt(),
            maxSlots = tournament.maxSlots,
            registeredSlots = tournament.registeredSlots,
            status = tournament.status,
            startTime = com.example.util.DateTimeUtils.formatIsoUTC(tournament.matchTimeMillis),
            roomId = tournament.roomId ?: "",
            roomPassword = tournament.roomPassword ?: "",
            roomReleased = tournament.roomReleased,
            rules = tournament.rules,
            bannerUrl = tournament.bannerUrl,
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
            registrationDeadlineMillis = tournament.registrationDeadlineMillis
        )
        dao.insertTournament(updatedEntity)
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

        // 1. Remote cancellation and atomic server-side refund
        val remoteRes = remote.cancelTournament(resolvedTourId, reason)
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to cancel tournament."))
        }

        // 2. Update local state
        dao.updateTournamentStatus(resolvedTourId, "CANCELLED")
        dao.updateMatchesStatusForTournament(resolvedTourId, "ABANDONED")
        dao.cancelTournamentRegistrations(resolvedTourId)

        // 3. Sync tournaments and user data
        syncTournaments()

        val json = remoteRes.getOrNull()
        val refundedCount = json?.get("refunded_count")?.jsonPrimitive?.intOrNull ?: 0
        val refundedTotal = json?.get("refunded_total_ac")?.jsonPrimitive?.intOrNull ?: 0
        val msg = json?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "Tournament cancelled. $refundedCount participant(s) refunded a total of $refundedTotal AC."

        return Result.success(msg)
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

    suspend fun publishRoomCredentials(tournamentId: String, roomId: String, pass: String): Result<Unit> {
        val cleanRoomId = roomId.trim()
        val cleanPass = pass.trim()
        if (cleanRoomId.isBlank() || cleanPass.isBlank()) {
            return Result.failure(Exception("Room ID and Room Password cannot be blank."))
        }
        val resolvedTourId = resolveTournamentId(tournamentId)
        val remoteRes = remote.publishRoomCredentials(resolvedTourId, cleanRoomId, cleanPass)
        if (remoteRes.isFailure) {
            return Result.failure(
                remoteRes.exceptionOrNull() ?: Exception("Failed to publish room credentials on server.")
            )
        }
        val tour = dao.getTournamentByIdOnce(resolvedTourId)
        if (tour != null) {
            dao.updateTournament(
                tour.copy(
                    roomId = cleanRoomId,
                    roomPassword = cleanPass,
                    roomReleased = true
                )
            )
        }
        val matches = dao.getMatchesForTournamentOnce(resolvedTourId)
        matches.forEach { match ->
            if (match.roomId.isNullOrBlank()) {
                val matchRemoteRes = remote.updateMatch(
                    TournamentMatchDto(
                        id = match.id,
                        tournamentId = resolvedTourId,
                        matchNumber = match.matchNumber,
                        mapName = match.mapName,
                        status = normalizeRemoteMatchStatus("READY"),
                        roomId = cleanRoomId,
                        roomPassword = cleanPass,
                        startTime = com.example.util.DateTimeUtils.formatIsoUTC(match.startTimeMillis)
                    )
                )
                if (matchRemoteRes.isSuccess) {
                    dao.updateMatchRoom(match.id, cleanRoomId, cleanPass, true, "READY")
                }
            }
        }
        return Result.success(Unit)
    }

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
        val entities = results.map { item ->
            TournamentResultEntity(
                id = "res_${resolvedTourId}_${item.userId}",
                tournamentId = resolvedTourId,
                matchId = matchId,
                rank = item.rank,
                teamOrPlayerName = item.participantName,
                kills = item.kills,
                placementPoints = when (item.rank) {
                    1 -> 12
                    2 -> 9
                    3 -> 8
                    else -> maxOf(0, 10 - item.rank)
                },
                totalPoints = item.kills + (when (item.rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(0, 10 - item.rank) }),
                prizeWon = item.totalRewardAc.toDouble() / 10.0,
                isBooyah = item.rank == 1,
                eligibleKills = item.kills,
                perKillRate = item.killRewardAc.toDouble() / 10.0,
                calculatedKillReward = item.killRewardAc.toDouble() / 10.0,
                verificationStatus = "DRAFT",
                payoutStatus = "DRAFT"
            )
        }
        dao.insertResults(entities)
    }

    suspend fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        results: List<ParticipantResultState>
    ): Result<RewardDistributionReport> {
        val resolvedTourId = resolveTournamentId(tournamentId)

        // Build authoritative JSON payload for the server
        val payload = buildJsonArray {
            results.forEach { item ->
                add(
                    buildJsonObject {
                        put("user_id", item.userId)
                        put("registration_id", item.registrationId)
                        put("participant_name", item.participantName)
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
            val pArr = json?.get("participants")?.jsonArray

            pArr?.forEach { pEl ->
                val pObj = pEl.jsonObject
                val uid = pObj["user_id"]?.jsonPrimitive?.contentOrNull ?: ""
                val status = pObj["payout_status"]?.jsonPrimitive?.contentOrNull ?: "DISTRIBUTED"
                if (uid.isNotEmpty()) {
                    statuses[uid] = status
                }
            }

            // Update local Room database with results
            val entities = results.map { item ->
                val serverStatus = statuses[item.userId] ?: (if (item.totalRewardAc > 0) "DISTRIBUTED" else "SKIPPED_ZERO")
                TournamentResultEntity(
                    id = "res_${resolvedTourId}_${item.userId}",
                    tournamentId = resolvedTourId,
                    matchId = matchId,
                    rank = item.rank,
                    teamOrPlayerName = item.participantName,
                    kills = item.kills,
                    placementPoints = when (item.rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(0, 10 - item.rank) },
                    totalPoints = item.kills + (when (item.rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(0, 10 - item.rank) }),
                    prizeWon = item.totalRewardAc.toDouble() / 10.0,
                    isBooyah = item.rank == 1,
                    eligibleKills = item.kills,
                    perKillRate = item.killRewardAc.toDouble() / 10.0,
                    calculatedKillReward = item.killRewardAc.toDouble() / 10.0,
                    verificationStatus = "VERIFIED",
                    payoutStatus = serverStatus
                )
            }
            dao.insertResults(entities)
            dao.updateTournamentStatus(resolvedTourId, "COMPLETED")
            if (matchId != null && matchId.isNotBlank()) {
                dao.updateMatchStatus(matchId, "COMPLETED")
            }
            syncTournaments()

            return Result.success(
                RewardDistributionReport(
                    success = true,
                    creditedCount = credited,
                    totalDistributedAc = totalAc,
                    participantStatuses = statuses,
                    message = "Successfully published results and credited $credited participant(s) a total of $totalAc AC."
                )
            )
        } else {
            // Atomic fallback if RPC has not been migrated on Supabase yet
            Log.w(tag, "Executing client-side idempotent reward distribution fallback using creditTournamentReward RPC.")
            var credited = 0
            var totalAc = 0

            for (item in results) {
                if (item.totalRewardAc > 0 && item.userId.isNotBlank()) {
                    val key = MatchRewardCalculator.makeIdempotencyKey(resolvedTourId, matchId, item.userId)
                    val creditRes = remote.creditTournamentReward(
                        tournamentId = resolvedTourId,
                        winnerUserId = item.userId,
                        amountAc = item.totalRewardAc,
                        rewardType = if (item.rank == 1) "WINNER_PRIZE" else "TOURNAMENT_REWARD",
                        rankPosition = item.rank.toString(),
                        idempotencyKey = key
                    )
                    if (creditRes.isSuccess) {
                        statuses[item.userId] = "DISTRIBUTED"
                        credited++
                        totalAc += item.totalRewardAc
                    } else {
                        val errMsg = creditRes.exceptionOrNull()?.message ?: ""
                        if (errMsg.contains("already credited", ignoreCase = true) || errMsg.contains("idempotent", ignoreCase = true)) {
                            statuses[item.userId] = "ALREADY_CREDITED"
                        } else {
                            statuses[item.userId] = "FAILED"
                        }
                    }
                } else {
                    statuses[item.userId] = "SKIPPED_ZERO"
                }
            }

            // Save results to Room
            val entities = results.map { item ->
                val fallbackStatus = statuses[item.userId] ?: (if (item.totalRewardAc > 0) "DISTRIBUTED" else "SKIPPED_ZERO")
                TournamentResultEntity(
                    id = "res_${resolvedTourId}_${item.userId}",
                    tournamentId = resolvedTourId,
                    matchId = matchId,
                    rank = item.rank,
                    teamOrPlayerName = item.participantName,
                    kills = item.kills,
                    placementPoints = when (item.rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(0, 10 - item.rank) },
                    totalPoints = item.kills + (when (item.rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(0, 10 - item.rank) }),
                    prizeWon = item.totalRewardAc.toDouble() / 10.0,
                    isBooyah = item.rank == 1,
                    eligibleKills = item.kills,
                    perKillRate = item.killRewardAc.toDouble() / 10.0,
                    calculatedKillReward = item.killRewardAc.toDouble() / 10.0,
                    verificationStatus = "VERIFIED",
                    payoutStatus = fallbackStatus
                )
            }
            dao.insertResults(entities)
            dao.updateTournamentStatus(resolvedTourId, "COMPLETED")
            if (matchId != null && matchId.isNotBlank()) {
                dao.updateMatchStatus(matchId, "COMPLETED")
            }
            syncTournaments()

            return Result.success(
                RewardDistributionReport(
                    success = true,
                    creditedCount = credited,
                    totalDistributedAc = totalAc,
                    participantStatuses = statuses,
                    message = "Results published and rewards distributed. $credited participant(s) credited $totalAc AC."
                )
            )
        }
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
                prizeAmountAc = (r.prizeWon * 10).toInt()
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

    suspend fun sendChatMessage(
        channelType: String,
        channelId: String,
        sender: UserEntity,
        text: String
    ): Result<ChatMessageEntity> {
        val effectiveChannelId = when (channelType) {
            "TEAM" -> ensureAuthoritativeTeamForUser(channelId, sender, allowCreateRemote = false)
                ?: return Result.failure(Exception("Active squad required"))
            "GLOBAL" -> channelId.ifBlank { "global_community" }
            else -> channelId
        }
        if (effectiveChannelId.isBlank()) {
            return Result.failure(Exception("Channel ID cannot be blank"))
        }

        val msg = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            channelType = channelType,
            channelId = effectiveChannelId,
            senderId = sender.id,
            senderName = sender.freeFireIgn.ifEmpty { sender.fullName },
            senderRole = sender.role,
            message = text.trim(),
            timestamp = System.currentTimeMillis()
        )
        dao.insertChatMessage(msg)
        val remoteRes = remote.sendChatMessage(
            ChatMessageDto(
                id = msg.id,
                senderId = msg.senderId,
                channelType = msg.channelType,
                channelId = msg.channelId,
                senderName = msg.senderName,
                senderRole = msg.senderRole,
                message = msg.message
            )
        )
        return if (remoteRes.isSuccess) {
            Result.success(msg)
        } else {
            Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to send message to server"))
        }
    }

    suspend fun syncChatMessages(channelType: String, channelId: String): Result<List<ChatMessageEntity>> {
        val effectiveChannelId = if (channelType == "GLOBAL" && channelId.isBlank()) "global_community" else channelId
        val dtos = remote.getChatMessages(channelType, effectiveChannelId)
        if (dtos.isNotEmpty()) {
            val entities = dtos.map { it.toEntity() }
            dao.insertChatMessages(entities)
            return Result.success(entities)
        }
        return Result.success(emptyList())
    }

    suspend fun createSupportTicket(
        user: UserEntity,
        category: String,
        title: String,
        description: String
    ): SupportTicketEntity {
        val ticketId = UUID.randomUUID().toString()
        val ticket = SupportTicketEntity(
            id = ticketId,
            userId = user.id,
            userName = user.fullName,
            category = category,
            title = title,
            description = description,
            status = "OPEN"
        )
        dao.insertTicket(ticket)
        remote.createSupportTicket(
            SupportTicketDto(
                id = ticketId,
                userId = user.id,
                subject = title,
                category = category,
                description = description,
                status = "OPEN"
            )
        )
        return ticket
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

    suspend fun createTeam(name: String, tag: String, leader: UserEntity): Result<TeamEntity> {
        val preferredId = UUID.randomUUID().toString()
        val remoteRes = remote.createTeam(
            name = name,
            tag = tag,
            leaderUserId = leader.id,
            preferredTeamId = preferredId
        )
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to create squad on server."))
        }
        val authoritativeId = remoteRes.getOrNull()?.id ?: preferredId
        val teamEntity = TeamEntity(
            id = authoritativeId,
            name = name,
            tag = tag,
            leaderUserId = leader.id,
            leaderIgn = leader.freeFireIgn
        )
        dao.reconcileLeaderTeamId(leader.id, teamEntity)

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
        val updatedLeader = leader.copy(teamName = name)
        dao.updateUser(updatedLeader)
        remote.updateUserProfile(
            userId = leader.id,
            ign = leader.freeFireIgn,
            uid = leader.freeFireUid,
            mode = leader.preferredMode,
            teamName = name
        )
        return Result.success(teamEntity)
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
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("Failed to remove member on server."))
        }
        dao.removeTeamMember(memberId)
        return Result.success(Unit)
    }

    suspend fun uploadPaymentOrQrImage(
        folder: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> {
        val cleanFolder = folder.trim('/')
        val storagePath = "$cleanFolder/$fileName"
        return remote.uploadImageToStorage(
            bucketName = "arenax-assets",
            storagePath = storagePath,
            imageBytes = imageBytes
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
        val dto = com.example.data.remote.dto.HomeBannerDto(
            id = banner.id,
            imageUrl = banner.imageUrl,
            title = banner.title,
            subtitle = banner.subtitle,
            prizePoolAc = banner.prizePoolAc,
            entryFeeAc = banner.entryFeeAc,
            targetTournamentId = banner.targetTournamentId,
            displayOrder = banner.displayOrder,
            isActive = banner.isActive
        )
        val res = remote.createHomeBanner(dto)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to create banner on server."))
        }
        dao.insertHomeBanner(banner)
        syncHomeBanners()
        return Result.success(Unit)
    }

    suspend fun updateHomeBanner(banner: com.example.data.local.HomeBannerEntity): Result<Unit> {
        val dto = com.example.data.remote.dto.HomeBannerDto(
            id = banner.id,
            imageUrl = banner.imageUrl,
            title = banner.title,
            subtitle = banner.subtitle,
            prizePoolAc = banner.prizePoolAc,
            entryFeeAc = banner.entryFeeAc,
            targetTournamentId = banner.targetTournamentId,
            displayOrder = banner.displayOrder,
            isActive = banner.isActive
        )
        val res = remote.updateHomeBanner(dto)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: Exception("Failed to update banner on server."))
        }
        dao.updateHomeBanner(banner)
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
}

