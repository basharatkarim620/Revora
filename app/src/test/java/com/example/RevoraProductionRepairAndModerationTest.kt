package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ModerationActionRecordDto
import com.example.data.remote.dto.ModerationActionType
import com.example.data.remote.dto.ModerationJsonParser
import com.example.data.remote.dto.ModerationStatusDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.ui.ArenaXApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.MissionDto
import com.example.util.PlayerRankedProfileDto
import com.example.util.PlayerSeasonHistoryDto
import com.example.util.RankTierConfigDto
import com.example.util.RankedSeasonDto
import com.example.util.RevoraRankedEngine
import com.example.util.SeasonTransitionRpcResponse
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class RevoraProductionRepairAndModerationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: ArenaXDatabase
    private lateinit var fakeRemote: ProductionRepairFakeDataSource
    private lateinit var repo: ArenaXRepository

    private val adminUser = UserEntity(
        id = "aaaaaaaa-0000-4000-8000-000000000001",
        fullName = "Revora Admin",
        username = "revora_admin",
        email = "admin@revora.gg",
        mobileNumber = "9000000001",
        freeFireIgn = "RVX_ADMIN",
        freeFireUid = "10000001",
        role = "ADMIN",
        isLoggedIn = true
    )

    private val playerUser = UserEntity(
        id = "bbbbbbbb-0000-4000-8000-000000000002",
        fullName = "Revora Player",
        username = "revora_player",
        email = "player@revora.gg",
        mobileNumber = "9000000002",
        freeFireIgn = "RVX_PLAYER",
        freeFireUid = "20000002",
        role = "PLAYER",
        isLoggedIn = true
    )

    @Before
    fun setUp() = runBlocking {
        SupabaseConfig.clearRankedProfilesForTesting()
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Application>(),
            ArenaXDatabase::class.java
        ).allowMainThreadQueries().build()

        db.arenaXDao().insertUser(adminUser)
        fakeRemote = ProductionRepairFakeDataSource().apply {
            activeUserId = adminUser.id
            seededUsers[adminUser.id] = UserDto(
                id = adminUser.id,
                fullName = adminUser.fullName,
                username = adminUser.username,
                email = adminUser.email,
                mobileNumber = adminUser.mobileNumber,
                freeFireIgn = adminUser.freeFireIgn,
                freeFireUid = adminUser.freeFireUid,
                role = "ADMIN"
            )
            seededUsers[playerUser.id] = UserDto(
                id = playerUser.id,
                fullName = playerUser.fullName,
                username = playerUser.username,
                email = playerUser.email,
                mobileNumber = playerUser.mobileNumber,
                freeFireIgn = playerUser.freeFireIgn,
                freeFireUid = playerUser.freeFireUid,
                role = "PLAYER"
            )
        }
        repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )
    }

    @After
    fun tearDown() {
        db.close()
        SupabaseConfig.clearRankedProfilesForTesting()
    }

    @Test
    fun `mission deserialization handles null publish_at and live sync clears offline fallback`() = runBlocking {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
        val rawMissionJson = """
            [{
              "id": "mission_null_pub",
              "code": "DAILY_WARMUP",
              "version": 1,
              "title": "Daily Warmup",
              "description": "Play 1 verified match",
              "category": "DAILY",
              "metric_type": "VERIFIED_MATCHES",
              "target_value": 1,
              "min_rank_tier": "Bronze",
              "max_rank_tier": "Legend",
              "reward_rp": 25,
              "status": "PUBLISHED",
              "publish_at": null,
              "expires_at": null,
              "season_id": null,
              "created_by": null
            }]
        """.trimIndent()
        val parsed = json.decodeFromString<List<MissionDto>>(rawMissionJson)
        assertEquals(1, parsed.size)
        assertEquals(null, parsed.first().publishAt)

        fakeRemote.seededMissions = parsed
        repo.syncRankedAndMissionsData()

        assertFalse(
            "Live ranked & mission sync must clear isRankedOfflineFallback banner flag",
            repo.isRankedOfflineFallback.value
        )
        assertEquals("mission_null_pub", repo.missions.value.first().id)
    }

    @Test
    fun `normalizeAndSortTierConfigs preserves live Supabase bonuses without overwriting defaults`() {
        val customBronze = RankTierConfigDto(
            tierKey = "BRONZE_III",
            rankName = "Bronze",
            division = "III",
            sortOrder = 1,
            minRp = 0,
            minVerifiedMatches = 0,
            participationRpBonus = 11,
            winRpBonus = 44,
            top10RpBonus = 19,
            perKillRpBonus = 5,
            maxKillRpCap = 35,
            allowDemotion = true,
            demotionLossRp = 7
        )
        val sorted = RevoraRankedEngine.normalizeAndSortTierConfigs(listOf(customBronze))
        assertEquals(11, sorted.first().participationRpBonus)
        assertEquals(44, sorted.first().winRpBonus)
        assertEquals(19, sorted.first().top10RpBonus)
        assertEquals(5, sorted.first().perKillRpBonus)
        assertEquals(35, sorted.first().maxKillRpCap)
        assertTrue(sorted.first().allowDemotion)
        assertEquals(7, sorted.first().demotionLossRp)
    }

    @Test
    fun `creating new season with ACTIVE status while season 1 active atomically transitions and preserves Career RP`() = runBlocking {
        fakeRemote.seededProfile = PlayerRankedProfileDto(
            userId = adminUser.id,
            seasonId = fakeRemote.seededSeasons.first().id,
            careerRp = 1250,
            currentRank = "Diamond",
            currentDivision = "I",
            seasonalRp = 420,
            seasonalRank = "Platinum",
            seasonalDivision = "II"
        )
        repo.syncRankedAndMissionsData()

        val draftSeason2 = RankedSeasonDto(
            id = "22222222-0000-4000-8000-000000000002",
            seasonNumber = 2,
            name = "Season 2: Apex Surge",
            subtitle = "Competitive Split 2",
            startDate = "2026-12-01T00:00:00Z",
            endDate = "2027-03-01T00:00:00Z",
            status = "ACTIVE",
            isActive = true
        )
        val result = repo.upsertRankedSeason(draftSeason2)
        assertTrue("Season activation should succeed", result.isSuccess)
        assertTrue("Must transition via server RPC instead of creating 2 active seasons", fakeRemote.transitionSeasonCalled)
        assertEquals(1, fakeRemote.seededSeasons.count { it.isCurrentlyActive })
        assertEquals(draftSeason2.id, repo.activeSeason.value.id)
        assertEquals(1250, repo.currentPlayerRankedProfile.value.careerRp)
        assertEquals(0, repo.currentPlayerRankedProfile.value.seasonalRp)
    }

    @Test
    fun `moderation JSON parser handles temp ban, perm ban, expired temp ban auto-unblock, and history`() {
        val now = 1_800_000_000_000L
        val futureIso = "2027-12-31T23:59:59Z"
        val pastIso = "2020-01-01T00:00:00Z"

        val activeTemp = ModerationJsonParser.parseStatus(
            """{"user_id":"u1","is_banned":true,"status":"TEMPORARY_BAN","action_type":"BAN_TEMPORARY","reason":"Teaming in squad match","expires_at":"$futureIso","duration_hours":24}""",
            fallbackUserId = "u1"
        )
        assertTrue(activeTemp.isCurrentlyRestricted(now))
        assertTrue(activeTemp.isTemporaryBan)
        assertFalse(activeTemp.isPermanentBan)
        assertEquals("Teaming in squad match", activeTemp.reason)

        val expiredTemp = ModerationJsonParser.parseStatus(
            """{"user_id":"u1","is_banned":true,"status":"TEMPORARY_BAN","action_type":"BAN_TEMPORARY","reason":"Cooldown expired","expires_at":"$pastIso","duration_hours":1}""",
            fallbackUserId = "u1"
        )
        assertFalse(
            "Expired temporary ban must auto-unblock once expires_at <= now",
            expiredTemp.isCurrentlyRestricted(now)
        )

        val permBan = ModerationJsonParser.parseStatus(
            """{"user_id":"u1","is_banned":true,"status":"PERMANENT_BAN","action_type":"BAN_PERMANENT","reason":"Cheating verified"}""",
            fallbackUserId = "u1"
        )
        assertTrue(permBan.isCurrentlyRestricted(now))
        assertTrue(permBan.isPermanentBan)
        assertFalse(permBan.isTemporaryBan)

        val unbanned = ModerationJsonParser.parseStatus(
            """{"user_id":"u1","is_banned":false,"status":"ACTIVE","action_type":"UNBAN","reason":"Appeal approved"}""",
            fallbackUserId = "u1"
        )
        assertFalse(unbanned.isCurrentlyRestricted(now))

        val actions = ModerationJsonParser.parseActions(
            """[{"id":"act_1","target_user_id":"u1","action_type":"BAN_TEMPORARY","reason":"Griefing","duration_hours":12,"is_active":true,"actor_name":"Admin"}]""",
            fallbackTargetUserId = "u1"
        )
        assertEquals(1, actions.size)
        assertEquals(ModerationActionType.BAN_TEMPORARY, actions.first().parsedActionType)
        assertTrue(actions.first().isActive)
    }

    @Test
    fun `restricted account blocks gameplay wallet chat missions and support until unbanned`() = runBlocking {
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(playerUser)
        db.arenaXDao().loginUser(playerUser.id)
        fakeRemote.activeUserId = playerUser.id

        // 1. Seed active temporary ban on server
        fakeRemote.moderationStatuses[playerUser.id] = ModerationStatusDto(
            userId = playerUser.id,
            isBanned = true,
            isRestricted = true,
            status = "TEMPORARY_BAN",
            actionType = "BAN_TEMPORARY",
            banType = "TEMPORARY",
            reason = "Match fixing investigation",
            expiresAt = "2028-01-01T00:00:00Z",
            durationHours = 72
        )
        repo.refreshMyModerationStatus(force = true)
        assertTrue(repo.isCurrentUserRestricted())

        assertTrue(repo.registerForTournament("t1", playerUser, "IGN", "123", "Team", "", "AC").isFailure)
        assertTrue(repo.submitManualUpiDeposit(playerUser.id, 100, "123456789012").isFailure)
        assertTrue(repo.submitWithdrawalRequest(playerUser.id, 100, "test@upi").isFailure)
        assertTrue(repo.requestRefund(playerUser.id, "t1", "Tournament 1", "r1", 100, "Refund").isFailure)
        assertTrue(repo.createTeam("BannedSquad", "BAN", playerUser).isFailure)
        assertTrue(repo.sendChatMessage("GLOBAL", "global_community", playerUser, "Hello").isFailure)
        assertTrue(repo.claimMissionReward("mission_1").isFailure)
        assertTrue(repo.createSupportTicket(playerUser, "GENERAL", "Help", "Appeal").isFailure)

        // 2. Unban restores user access
        fakeRemote.moderationStatuses[playerUser.id] = ModerationStatusDto.active(playerUser.id)
        repo.refreshMyModerationStatus(force = true)
        assertFalse(repo.isCurrentUserRestricted())
    }

    @Test
    fun `admin moderation blocks self-ban and executes temp perm and unban for target player`() = runBlocking {
        // Admin cannot ban themselves
        val selfRes = repo.adminExecuteUserModeration(
            targetUserId = adminUser.id,
            actionType = ModerationActionType.BAN_PERMANENT,
            reason = "Self test"
        )
        assertTrue(selfRes.isFailure)

        // Non-admin cannot execute moderation
        db.arenaXDao().insertUser(adminUser.copy(role = "PLAYER"))
        val nonAdminRes = repo.adminExecuteUserModeration(
            targetUserId = playerUser.id,
            actionType = ModerationActionType.BAN_TEMPORARY,
            reason = "Unauthorized",
            durationHours = 24
        )
        assertTrue(nonAdminRes.isFailure)

        // Restore ADMIN role and execute Temp Ban -> Unban
        db.arenaXDao().insertUser(adminUser.copy(role = "ADMIN"))
        val banRes = repo.adminExecuteUserModeration(
            targetUserId = playerUser.id,
            actionType = ModerationActionType.BAN_TEMPORARY,
            reason = "Stream sniping violation",
            durationHours = 24
        )
        assertTrue(banRes.isSuccess)
        assertTrue(banRes.getOrThrow().isCurrentlyRestricted())

        val history = repo.adminGetUserModerationHistory(playerUser.id).getOrThrow()
        assertEquals(1, history.size)
        assertEquals("Stream sniping violation", history.first().reason)

        val unbanRes = repo.adminExecuteUserModeration(
            targetUserId = playerUser.id,
            actionType = ModerationActionType.UNBAN,
            reason = "Manual verification cleared"
        )
        assertTrue(unbanRes.isSuccess)
        assertFalse(unbanRes.getOrThrow().isCurrentlyRestricted())
    }

    @Test
    fun `AuthScreen shows Continue with Google on Login tab`() {
        val viewModel = ArenaXViewModel(repo)
        composeTestRule.setContent {
            MyApplicationTheme {
                AuthScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_submit_login").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_google_login").assertIsDisplayed()
    }

    @Test
    fun `ArenaXApp blocks navigation behind BannedAccountScreen when restricted and unlocks after unban`() {
        runBlocking {
            db.arenaXDao().logoutAllUsers()
            db.arenaXDao().insertUser(playerUser)
            db.arenaXDao().loginUser(playerUser.id)
            fakeRemote.activeUserId = playerUser.id
            fakeRemote.moderationStatuses[playerUser.id] = ModerationStatusDto(
                userId = playerUser.id,
                isBanned = true,
                isRestricted = true,
                status = "PERMANENT_BAN",
                actionType = "BAN_PERMANENT",
                banType = "PERMANENT",
                reason = "Zero-tolerance aimbot confirmation"
            )
            repo.restoreSession()
        }
        val viewModel = ArenaXViewModel(repo)

        composeTestRule.setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("banned_account_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("banned_reason_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bottom_nav_bar").assertDoesNotExist()

        // Admin unbans user -> tapping Check Account Status unlocks main Revora navigation
        fakeRemote.moderationStatuses[playerUser.id] = ModerationStatusDto.active(playerUser.id)
        composeTestRule.onNodeWithTag("btn_check_moderation_status").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            !repo.isCurrentUserRestricted()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("banned_account_screen").assertDoesNotExist()
        composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
    }
}

private class ProductionRepairFakeDataSource : SupabaseDataSource() {
    var activeUserId: String = ""
    var transitionSeasonCalled: Boolean = false
    val seededUsers = mutableMapOf<String, UserDto>()
    val moderationStatuses = mutableMapOf<String, ModerationStatusDto>()
    val moderationHistory = mutableMapOf<String, MutableList<ModerationActionRecordDto>>()

    var seededSeasons = mutableListOf(
        RankedSeasonDto(
            id = "11111111-0000-4000-8000-000000000001",
            seasonNumber = 1,
            seasonKey = "SEASON_1",
            name = "Season 1: Genesis",
            displayName = "Season 1: Genesis",
            subtitle = "Initial Ranked Split",
            startDate = "2026-01-01T00:00:00Z",
            endDate = "2026-12-01T00:00:00Z",
            status = "ACTIVE",
            isActive = true
        )
    )
    var seededMissions: List<MissionDto> = emptyList()
    var seededProfile: PlayerRankedProfileDto? = null
    val seededHistory = mutableListOf<PlayerSeasonHistoryDto>()

    override suspend fun hasActiveSession(): Boolean = activeUserId.isNotBlank()

    override suspend fun restoreSession(): UserDto? = seededUsers[activeUserId]

    override suspend fun fetchRankedSeasons(): Result<List<RankedSeasonDto>> =
        Result.success(seededSeasons.toList())

    override suspend fun upsertRankedSeason(season: RankedSeasonDto): Result<RankedSeasonDto> {
        val norm = season.normalizedForCompatibility()
        val idx = seededSeasons.indexOfFirst { it.id.equals(norm.id, ignoreCase = true) }
        if (idx >= 0) seededSeasons[idx] = norm else seededSeasons.add(norm)
        return Result.success(norm)
    }

    override suspend fun transitionRankedSeasonRpc(nextSeasonId: String): Result<SeasonTransitionRpcResponse> {
        transitionSeasonCalled = true
        val prev = seededSeasons.firstOrNull { it.isCurrentlyActive }
        seededSeasons = seededSeasons.map { s ->
            when {
                s.id.equals(nextSeasonId, ignoreCase = true) -> s.copy(status = "ACTIVE", isActive = true)
                s.isCurrentlyActive -> s.copy(status = "CLOSED", isActive = false)
                else -> s
            }
        }.toMutableList()
        seededProfile = seededProfile?.let { prof ->
            if (prev != null) {
                seededHistory.add(
                    PlayerSeasonHistoryDto(
                        userId = prof.userId,
                        seasonId = prev.id,
                        seasonName = prev.effectiveName,
                        finalSeasonalRp = prof.seasonalRp,
                        careerRpAtClose = prof.careerRp
                    )
                )
            }
            prof.copy(seasonId = nextSeasonId, seasonalRp = 0, seasonalRank = "Unranked", seasonalDivision = "")
        }
        return Result.success(
            SeasonTransitionRpcResponse(
                success = true,
                previousSeasonId = prev?.id,
                seasonId = nextSeasonId,
                careerRpPreserved = true,
                message = "Transitioned cleanly"
            )
        )
    }

    override suspend fun fetchRankTierConfigs(): Result<List<RankTierConfigDto>> =
        Result.success(RevoraRankedEngine.DEFAULT_TIER_CONFIGS)

    override suspend fun fetchMissions(): Result<List<MissionDto>> =
        Result.success(seededMissions)

    override suspend fun refreshPlayerMissionProgressRpc() =
        Result.success(com.example.util.MissionProgressRefreshRpcResponse(success = true))

    override suspend fun fetchPlayerMissionProgress(userId: String) =
        Result.success(emptyList<com.example.util.PlayerMissionProgressDto>())

    override suspend fun fetchPlayerSeasonHistory(userId: String): Result<List<PlayerSeasonHistoryDto>> =
        Result.success(seededHistory.filter { it.userId == userId })

    override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
        Result.success(seededProfile?.takeIf { it.userId == userId })

    override suspend fun fetchPlayerRankedProfiles(): Result<List<PlayerRankedProfileDto>> =
        Result.success(listOfNotNull(seededProfile))

    override suspend fun fetchPlayerRpLedger(userId: String) =
        Result.success(emptyList<com.example.util.PlayerRpLedgerEntryDto>())

    override suspend fun fetchMyModerationStatus(): Result<ModerationStatusDto> =
        Result.success(moderationStatuses[activeUserId] ?: ModerationStatusDto.active(activeUserId))

    override suspend fun listUserModerationActions(targetUserId: String): Result<List<ModerationActionRecordDto>> =
        Result.success(moderationHistory[targetUserId].orEmpty().toList())

    override suspend fun moderateUserViaEdgeFunction(
        targetUserId: String,
        actionType: ModerationActionType,
        reason: String,
        durationHours: Int?
    ): Result<ModerationStatusDto> {
        if (targetUserId.equals(activeUserId, ignoreCase = true)) {
            return Result.failure(Exception("Administrators cannot ban or moderate their own account."))
        }
        val status = when (actionType) {
            ModerationActionType.UNBAN -> ModerationStatusDto.active(targetUserId).copy(reason = reason)
            ModerationActionType.BAN_PERMANENT -> ModerationStatusDto(
                userId = targetUserId,
                isBanned = true,
                isRestricted = true,
                status = "PERMANENT_BAN",
                actionType = actionType.wireValue,
                banType = "PERMANENT",
                reason = reason
            )
            ModerationActionType.BAN_TEMPORARY -> ModerationStatusDto(
                userId = targetUserId,
                isBanned = true,
                isRestricted = true,
                status = "TEMPORARY_BAN",
                actionType = actionType.wireValue,
                banType = "TEMPORARY",
                reason = reason,
                durationHours = durationHours,
                expiresAt = "2028-01-01T00:00:00Z"
            )
        }
        moderationStatuses[targetUserId] = status
        val list = moderationHistory.getOrPut(targetUserId) { mutableListOf() }
        list.add(
            0,
            ModerationActionRecordDto(
                id = "mod_${list.size + 1}",
                targetUserId = targetUserId,
                actionType = actionType.wireValue,
                reason = reason,
                durationHours = durationHours,
                expiresAt = status.expiresAt,
                isActive = actionType != ModerationActionType.UNBAN,
                createdBy = activeUserId,
                actorName = seededUsers[activeUserId]?.freeFireIgn
            )
        )
        return Result.success(status)
    }

    override suspend fun adminSearchUsersForModeration(query: String): Result<List<UserDto>> {
        val q = query.trim()
        val list = seededUsers.values.filter {
            q.isBlank() ||
                it.freeFireIgn?.contains(q, ignoreCase = true) == true ||
                it.username?.contains(q, ignoreCase = true) == true ||
                it.email.contains(q, ignoreCase = true)
        }
        return Result.success(list)
    }
}
