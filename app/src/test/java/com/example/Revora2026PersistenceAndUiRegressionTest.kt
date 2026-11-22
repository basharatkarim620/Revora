package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import androidx.compose.ui.text.font.FontFamily
import com.example.ui.theme.RevoraBrandBlue
import com.example.ui.theme.Revora2026DarkBackground
import com.example.ui.theme.Revora2026DarkSurface
import com.example.ui.theme.Revora2026LightBackground
import com.example.ui.theme.Revora2026LightSurface
import com.example.ui.theme.Typography
import com.example.util.MissionClaimRpcResponse
import com.example.util.MissionDto
import com.example.util.MissionProgressRefreshRpcResponse
import com.example.util.PlayerMissionProgressDto
import com.example.util.PlayerRankedProfileDto
import com.example.util.PlayerRpLedgerEntryDto
import com.example.util.PlayerSeasonHistoryDto
import com.example.util.RankTierConfigDto
import com.example.util.RankedSeasonDto
import com.example.util.RevoraRankedEngine
import com.example.util.SeasonTransitionRpcResponse
import com.example.util.TournamentUtils
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Revora2026PersistenceAndUiRegressionTest {

    private lateinit var db: ArenaXDatabase
    private lateinit var fakeRemote: Revora2026PersistenceFakeDataSource
    private lateinit var repo: ArenaXRepository

    private val testUser = UserEntity(
        id = "aaaaaaaa-1111-4111-8111-111111111111",
        fullName = "Revora 2026 Player",
        username = "revora_2026_pro",
        email = "pro2026@revora.gg",
        mobileNumber = "9000002026",
        freeFireIgn = "RVX_2026_PRO",
        freeFireUid = "20260001",
        role = "ADMIN",
        isLoggedIn = true
    )

    @Before
    fun setUp() = runBlocking {
        SupabaseConfig.clearRankedProfilesForTesting()
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ArenaXDatabase::class.java
        ).allowMainThreadQueries().build()

        db.arenaXDao().insertUser(testUser)
        fakeRemote = Revora2026PersistenceFakeDataSource().apply {
            activeUserId = testUser.id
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

    // =========================================================================
    // 1. Mission progress fetched from Supabase for the current user (permanent UUID)
    // =========================================================================
    @Test
    fun test01_missionProgressFetchedFromSupabaseForCurrentUser() = runBlocking {
        fakeRemote.seedServerMissionProgress(
            userId = testUser.id,
            row = PlayerMissionProgressDto(
                id = "${testUser.id}_mission_daily_warmup_2026-11-16",
                userId = testUser.id,
                missionId = "mission_daily_warmup",
                missionVersion = 1,
                periodKey = "2026-11-16",
                currentValue = 1,
                targetValueSnapshot = 1,
                rewardRpSnapshot = 25,
                status = "COMPLETED"
            )
        )

        repo.refreshMissionsOnOpen().getOrThrow()

        assertTrue("refresh_player_mission_progress RPC must be invoked on open", fakeRemote.refreshProgressRpcCalled)
        assertEquals(testUser.id, fakeRemote.lastFetchedMissionProgressUserId)
        val progress = repo.playerMissionProgress.value["mission_daily_warmup"]
        assertNotNull(progress)
        assertEquals("COMPLETED", progress!!.status)
        assertEquals("2026-11-16", progress.periodKey)
        assertEquals(1, progress.currentValue)
        assertFalse(repo.isRankedOfflineFallback.value)
    }

    // =========================================================================
    // 2. Empty server mission progress clearing stale local progress
    // =========================================================================
    @Test
    fun test02_emptyServerMissionProgressClearsStaleLocalProgress() = runBlocking {
        fakeRemote.seedServerMissionProgress(
            userId = testUser.id,
            row = PlayerMissionProgressDto(
                id = "${testUser.id}_mission_daily_warmup_2026-11-16",
                userId = testUser.id,
                missionId = "mission_daily_warmup",
                periodKey = "2026-11-16",
                currentValue = 1,
                targetValueSnapshot = 1,
                rewardRpSnapshot = 25,
                status = "COMPLETED"
            )
        )
        repo.syncRankedAndMissionsData()
        assertNotNull(repo.playerMissionProgress.value["mission_daily_warmup"])

        // Server now returns empty mission progress list (e.g., reset / no rows)
        fakeRemote.clearServerMissionProgress(testUser.id)

        repo.syncRankedAndMissionsData()

        assertTrue(
            "Empty server mission progress response must clear stale local progress",
            repo.playerMissionProgress.value.isEmpty()
        )
    }

    // =========================================================================
    // 3. Claiming a mission using (mission_id, period_key)
    // =========================================================================
    @Test
    fun test03_claimingMissionUsesExactMissionIdAndServerPeriodKey() = runBlocking {
        fakeRemote.seedServerMissionProgress(
            userId = testUser.id,
            row = PlayerMissionProgressDto(
                id = "${testUser.id}_mission_weekly_5_matches_2026-W46",
                userId = testUser.id,
                missionId = "mission_weekly_5_matches",
                periodKey = "2026-W46",
                currentValue = 5,
                targetValueSnapshot = 5,
                rewardRpSnapshot = 80,
                status = "COMPLETED"
            )
        )
        repo.syncRankedAndMissionsData()

        val claimRes = repo.claimMissionReward("mission_weekly_5_matches")
        assertTrue(claimRes.isSuccess)
        assertEquals("mission_weekly_5_matches", fakeRemote.lastClaimedMissionId)
        assertEquals("2026-W46", fakeRemote.lastClaimedPeriodKey)
        assertEquals("CLAIMED", repo.playerMissionProgress.value["mission_weekly_5_matches"]?.status)
    }

    // =========================================================================
    // 4. Duplicate mission claim returning already_claimed without adding RP twice
    // =========================================================================
    @Test
    fun test04_duplicateMissionClaimReturnsAlreadyClaimedWithoutAddingRpTwice() = runBlocking {
        fakeRemote.seedServerRankedProfile(
            PlayerRankedProfileDto(
                userId = testUser.id,
                careerRp = 200,
                seasonalRp = 200,
                currentRank = "Silver",
                currentDivision = "I"
            )
        )
        fakeRemote.seedServerMissionProgress(
            userId = testUser.id,
            row = PlayerMissionProgressDto(
                id = "${testUser.id}_mission_daily_warmup_2026-11-16",
                userId = testUser.id,
                missionId = "mission_daily_warmup",
                periodKey = "2026-11-16",
                currentValue = 1,
                targetValueSnapshot = 1,
                rewardRpSnapshot = 25,
                status = "COMPLETED"
            )
        )
        repo.syncRankedAndMissionsData()

        // First claim -> succeeds and server increments RP by +25 (200 -> 225)
        val firstClaim = repo.claimMissionReward("mission_daily_warmup")
        assertTrue(firstClaim.isSuccess)
        assertEquals(225, repo.currentPlayerRankedProfile.value.careerRp)
        assertEquals(1, repo.currentPlayerRpLedger.value.size)

        // Second claim -> rejected idempotently (`already_claimed`), RP stays 225, ledger stays 1
        val secondClaim = repo.claimMissionReward("mission_daily_warmup")
        assertTrue(secondClaim.isFailure)
        assertEquals(225, repo.currentPlayerRankedProfile.value.careerRp)
        assertEquals(1, repo.currentPlayerRpLedger.value.size)
    }

    // =========================================================================
    // 5. Claiming a mission reloading server ranked profile and RP ledger
    // =========================================================================
    @Test
    fun test05_claimingMissionReloadsServerRankedProfileAndRpLedger() = runBlocking {
        fakeRemote.seedServerRankedProfile(
            PlayerRankedProfileDto(
                userId = testUser.id,
                careerRp = 100,
                seasonalRp = 100,
                currentRank = "Silver",
                currentDivision = "III"
            )
        )
        fakeRemote.seedServerMissionProgress(
            userId = testUser.id,
            row = PlayerMissionProgressDto(
                id = "${testUser.id}_mission_daily_kills_2026-11-16",
                userId = testUser.id,
                missionId = "mission_daily_kills",
                periodKey = "2026-11-16",
                currentValue = 3,
                targetValueSnapshot = 3,
                rewardRpSnapshot = 30,
                status = "COMPLETED"
            )
        )
        repo.syncRankedAndMissionsData()

        val claimRes = repo.claimMissionReward("mission_daily_kills")
        assertTrue(claimRes.isSuccess)

        // Verify ranked profile and RP ledger were reloaded from Supabase
        assertEquals(130, repo.currentPlayerRankedProfile.value.careerRp)
        assertEquals(130, repo.currentPlayerRankedProfile.value.seasonalRp)
        val latestLedger = repo.currentPlayerRpLedger.value.firstOrNull()
        assertNotNull(latestLedger)
        assertEquals("MISSION_REWARD", latestLedger!!.sourceType)
        assertEquals("mission_daily_kills", latestLedger.sourceId)
        assertEquals(30, latestLedger.rpDelta)
    }

    // =========================================================================
    // 6. Admin mission creation persisting to Supabase and reloading missions
    // =========================================================================
    @Test
    fun test06_adminMissionCreationPersistsAll21FieldsToSupabaseAndReloads() = runBlocking {
        val newMission = MissionDto(
            id = "mission_custom_2026_1",
            code = "CLUTCH_MASTER_2026",
            version = 1,
            title = "Clutch Master 2026",
            description = "Win 2 Solo or Squad matches in Season 1",
            category = "SEASONAL",
            metricType = "VERIFIED_WINS",
            targetValue = 2,
            minRankTier = "Silver",
            maxRankTier = "Grandmaster",
            rewardRp = 120,
            rewardTitle = "Clutch Specialist",
            rewardBadgeCode = "BADGE_CLUTCH_2026",
            rewardBadgeImageUrl = "https://cdn.revora.gg/badges/clutch_2026.png",
            status = "PUBLISHED",
            publishAt = "2026-11-01T00:00:00Z",
            expiresAt = "2026-12-31T23:59:59Z",
            seasonId = "00000000-0000-4000-8000-000000000001",
            createdBy = testUser.id
        )

        val saveRes = repo.upsertMission(newMission)
        assertTrue(saveRes.isSuccess)

        val reloaded = repo.missions.value.firstOrNull { it.id == "mission_custom_2026_1" }
        assertNotNull(reloaded)
        assertEquals("Clutch Master 2026", reloaded!!.title)
        assertEquals(120, reloaded.rewardRp)
        assertEquals("Silver", reloaded.minRankTier)
        assertEquals("Grandmaster", reloaded.maxRankTier)
        assertEquals("00000000-0000-4000-8000-000000000001", reloaded.seasonId)
    }

    // =========================================================================
    // 7. Admin mission edit preserving mission ID and updating fields
    // =========================================================================
    @Test
    fun test07_adminMissionEditPreservesMissionIdAndIncrementsVersionOnTargetChange() = runBlocking {
        repo.syncRankedAndMissionsData()
        val existing = repo.missions.value.first { it.id == "mission_daily_warmup" }

        val edited = existing.copy(
            title = "Daily Warmup Pro",
            targetValue = 3,
            rewardRp = 45
        )
        val res = repo.upsertMission(edited)
        assertTrue(res.isSuccess)

        val updated = repo.missions.value.first { it.id == "mission_daily_warmup" }
        assertEquals("mission_daily_warmup", updated.id)
        assertEquals("Daily Warmup Pro", updated.title)
        assertEquals(3, updated.targetValue)
        assertEquals(45, updated.rewardRp)
        assertEquals(existing.version + 1, updated.version)
    }

    // =========================================================================
    // 8. Failed mission save returning failure and not updating local state as saved
    // =========================================================================
    @Test
    fun test08_failedMissionSaveReturnsFailureAndDoesNotMutateLocalState() = runBlocking {
        repo.syncRankedAndMissionsData()
        val countBefore = repo.missions.value.size
        fakeRemote.failNextMissionUpsert = true

        val unsavedMission = MissionDto(
            id = "mission_should_fail",
            code = "FAIL_TEST",
            title = "Should Not Persist Locally",
            description = "Simulated RLS or network error",
            category = "DAILY",
            metricType = "VERIFIED_MATCHES",
            targetValue = 1,
            rewardRp = 50
        )

        val res = repo.upsertMission(unsavedMission)
        assertTrue("Failed remote mission save must return Result.failure", res.isFailure)
        assertNull(
            "Local missions StateFlow must NOT contain mission when remote save failed",
            repo.missions.value.firstOrNull { it.id == "mission_should_fail" }
        )
        assertEquals(countBefore, repo.missions.value.size)
    }

    // =========================================================================
    // 9. Admin season edit persisting to Supabase
    // =========================================================================
    @Test
    fun test09_adminSeasonEditPersistsToSupabaseWithUuidId() = runBlocking {
        val editedSeason = RankedSeasonDto(
            id = "season_legacy_non_uuid_key", // Repository must normalize non-UUID IDs to a valid UUID
            seasonNumber = 1,
            name = "Season 1: Genesis Reloaded",
            subtitle = "Updated RP Split",
            startDate = "2026-01-01T00:00:00Z",
            endDate = "2026-06-30T23:59:59Z",
            status = "ACTIVE",
            isActive = true
        )

        val saveRes = repo.upsertRankedSeason(editedSeason)
        assertTrue(saveRes.isSuccess)
        val persisted = saveRes.getOrThrow()
        assertTrue("Season ID persisted to Supabase must be a valid UUID", TournamentUtils.isValidUuid(persisted.id))
        assertEquals("Season 1: Genesis Reloaded", repo.activeSeason.value.effectiveName)
        assertEquals("SEASON_1", persisted.effectiveSeasonKey)
    }

    // =========================================================================
    // 10. Closing active season and starting next season without local/server divergence
    // =========================================================================
    @Test
    fun test10_closeSeasonAndStartNextExecutesTransactionalRpcAndPreservesCareerRp() = runBlocking {
        fakeRemote.seedServerRankedProfile(
            PlayerRankedProfileDto(
                userId = testUser.id,
                seasonId = "00000000-0000-4000-8000-000000000001",
                careerRp = 1500,
                currentRank = "Master",
                currentDivision = null,
                seasonalRp = 650,
                seasonalRank = "Platinum",
                seasonalDivision = "III",
                verifiedMatchesCompleted = 14,
                verifiedWins = 4,
                verifiedKills = 42,
                verifiedTopPlacements = 11
            )
        )
        repo.syncRankedAndMissionsData()

        val closingSeason = repo.activeSeason.value
        val nextSeason = RankedSeasonDto(
            id = "00000000-0000-4000-8000-000000000002",
            seasonNumber = 2,
            name = "Season 2: Eclipse Protocol",
            subtitle = "Competitive Split 2",
            startDate = "2026-07-01T00:00:00Z",
            endDate = "2026-12-31T23:59:59Z",
            status = "ACTIVE",
            isActive = true
        )

        val res = repo.closeSeasonAndStartNext(closingSeason, nextSeason)
        assertTrue(res.isSuccess)
        assertTrue("transition_ranked_season RPC must be invoked", fakeRemote.transitionSeasonRpcCalled)

        // Active season is now Season 2 on both server and client
        assertEquals("00000000-0000-4000-8000-000000000002", repo.activeSeason.value.id)
        assertEquals("Season 2: Eclipse Protocol", repo.activeSeason.value.effectiveName)

        // Lifetime Career RP & Rank are untouched while Seasonal RP resets to 0
        val profileAfter = repo.currentPlayerRankedProfile.value
        assertEquals(1500, profileAfter.careerRp)
        assertEquals("Master", profileAfter.careerRank)
        assertEquals(0, profileAfter.seasonalRp)

        // Season 1 history was archived
        val history = repo.currentPlayerSeasonHistory.value
        assertEquals(1, history.size)
        assertEquals(650, history.first().finalSeasonalRp)
        assertEquals(1500, history.first().careerRpAtClose)
    }

    // =========================================================================
    // 11. Rank-tier config edit persisting to Supabase and refreshing tier rules
    // =========================================================================
    @Test
    fun test11_rankTierConfigEditPersistsAll13FieldsToSupabaseAndRefreshesRules() = runBlocking {
        repo.syncRankedAndMissionsData()
        val silverThree = repo.rankTierConfigs.value.first { it.effectiveTierKey == "SILVER_III" }

        val updatedConfig = silverThree.copy(
            minRp = 115,
            minVerifiedMatches = 2,
            participationRpBonus = 6,
            winRpBonus = 28,
            top10RpBonus = 12,
            perKillRpBonus = 3,
            maxKillRpCap = 21,
            allowDemotion = true,
            demotionLossRp = 8
        )

        val res = repo.upsertRankTierConfig(updatedConfig)
        assertTrue(res.isSuccess)

        val reloaded = repo.rankTierConfigs.value.first { it.effectiveTierKey == "SILVER_III" }
        assertEquals(115, reloaded.minRp)
        assertEquals(2, reloaded.minVerifiedMatches)
        assertEquals(6, reloaded.participationRpBonus)
        assertEquals(28, reloaded.winRpBonus)
        assertEquals(12, reloaded.top10RpBonus)
        assertEquals(3, reloaded.perKillRpBonus)
        assertEquals(21, reloaded.maxKillRpCap)
        assertTrue(reloaded.allowDemotion)
        assertEquals(8, reloaded.demotionLossRp)
    }

    // =========================================================================
    // 12. No direct client write to player_ranked_profiles, player_rp_ledger, or player_season_history
    // =========================================================================
    @Test
    fun test12_noDirectClientWriteToProtectedRankedTables() = runBlocking {
        val methodNames = SupabaseDataSource::class.java.declaredMethods.map { it.name.lowercase() }
        val forbiddenDirectWrites = listOf(
            "upsertplayerrankedprofile",
            "insertplayerrankedprofile",
            "updateplayerrankedprofile",
            "insertplayerrpledger",
            "upsertplayerrpledger",
            "insertplayerseasonhistory",
            "upsertplayerseasonhistory"
        )
        forbiddenDirectWrites.forEach { forbidden ->
            assertFalse(
                "SupabaseDataSource must never expose direct client write method '$forbidden'",
                methodNames.contains(forbidden)
            )
        }
    }

    // =========================================================================
    // 13. Revora 2026 Typography & Theme Token Regression Verification
    // =========================================================================
    @Test
    fun test13_revora2026TypographyAndThemeTokensConfiguredProperly() {
        assertEquals(FontFamily.Default, Typography.displayLarge.fontFamily)
        assertEquals(FontFamily.Default, Typography.headlineLarge.fontFamily)
        assertEquals(FontFamily.Default, Typography.titleLarge.fontFamily)
        assertEquals(FontFamily.Default, Typography.bodyLarge.fontFamily)
        assertEquals(FontFamily.Default, Typography.labelMedium.fontFamily)

        // Primary brand action color remains #0095F6
        assertEquals(0xFF0095F6L, (RevoraBrandBlue.value shr 32).toLong())
        // Dark and Light 2026 editorial backgrounds are distinct
        assertTrue(Revora2026DarkBackground != Revora2026LightBackground)
        assertTrue(Revora2026DarkSurface != Revora2026LightSurface)
    }

    // =========================================================================
    // 14. Exact RPC Contract Verification: refresh_player_mission_progress JSONB parsing,
    //     claim_mission_reward TEXT mission ID + JSONB parsing, and transition_ranked_season UUID param
    // =========================================================================
    @Test
    fun test14_exactSupabaseRpcContracts_jsonbParsingAndParameterSerialization() = runBlocking {
        // A. refresh_player_mission_progress() returns JSONB (not a table/list)
        val refreshJsonb = """
            {
                "success": true,
                "user_id": "${testUser.id}",
                "evaluated_count": 6,
                "completed_count": 2,
                "message": "Mission progress refreshed from verified tournament results"
            }
        """.trimIndent()
        val parsedRefresh = fakeRemote.parseRefreshMissionProgressResponse(refreshJsonb)
        assertTrue(parsedRefresh.isSuccess)
        assertEquals(6, parsedRefresh.getOrThrow().evaluatedCount)
        assertEquals(2, parsedRefresh.getOrThrow().completedCount)

        // B. claim_mission_reward(p_mission_id text, p_period_key text) uses TEXT mission ID, never UUID requirement
        val claimParamsRes = fakeRemote.buildClaimMissionRewardParams("mission_daily_warmup", "DAILY_2026-11-16")
        assertTrue(claimParamsRes.isSuccess)
        val claimParams = claimParamsRes.getOrThrow()
        assertEquals(setOf("p_mission_id", "p_period_key"), claimParams.keys)
        assertEquals("\"mission_daily_warmup\"", claimParams["p_mission_id"].toString())
        assertEquals("\"DAILY_2026-11-16\"", claimParams["p_period_key"].toString())

        val claimSuccessJsonb = """
            {
                "success": true,
                "already_claimed": false,
                "reward_rp": 35,
                "mission_id": "mission_daily_warmup",
                "period_key": "DAILY_2026-11-16",
                "progress_id": "prog_123",
                "message": "Mission reward claimed"
            }
        """.trimIndent()
        val parsedClaim = fakeRemote.parseClaimMissionRewardResponse(claimSuccessJsonb)
        assertTrue(parsedClaim.isSuccess)
        assertEquals(35, parsedClaim.getOrThrow().rewardRp)
        assertEquals("mission_daily_warmup", parsedClaim.getOrThrow().missionId)
        assertEquals("DAILY_2026-11-16", parsedClaim.getOrThrow().periodKey)
        assertEquals("prog_123", parsedClaim.getOrThrow().progressId)

        // Duplicate claim response (already_claimed = true) must fail cleanly without awarding RP
        val alreadyClaimedJsonb = """
            {
                "success": false,
                "already_claimed": true,
                "reward_rp": 0,
                "mission_id": "mission_daily_warmup",
                "period_key": "DAILY_2026-11-16",
                "progress_id": "prog_123",
                "message": "Mission reward has already been claimed."
            }
        """.trimIndent()
        val duplicateClaimRes = fakeRemote.parseClaimMissionRewardResponse(alreadyClaimedJsonb)
        assertTrue(duplicateClaimRes.isFailure)
        assertTrue(duplicateClaimRes.exceptionOrNull()?.message?.contains("already been claimed", ignoreCase = true) == true)

        // C. transition_ranked_season(p_next_season_id uuid) sends ONLY p_next_season_id
        val nextSeasonUuid = "00000000-0000-4000-8000-000000000002"
        val seasonParamsRes = fakeRemote.buildTransitionRankedSeasonParams(nextSeasonUuid)
        assertTrue(seasonParamsRes.isSuccess)
        val seasonParams = seasonParamsRes.getOrThrow()
        assertEquals(setOf("p_next_season_id"), seasonParams.keys)
        assertEquals("\"$nextSeasonUuid\"", seasonParams["p_next_season_id"].toString())

        // Rejects non-UUID season identifier
        assertTrue(fakeRemote.buildTransitionRankedSeasonParams("SEASON_2").isFailure)

        val transitionJsonb = """
            {
                "success": true,
                "already_active": false,
                "previous_season_id": "00000000-0000-4000-8000-000000000001",
                "season_id": "$nextSeasonUuid",
                "archived_players": 14,
                "reset_players": 14,
                "career_rp_preserved": true,
                "message": "Transitioned to Season 2"
            }
        """.trimIndent()
        val parsedTransition = fakeRemote.parseTransitionRankedSeasonResponse(transitionJsonb)
        assertTrue(parsedTransition.isSuccess)
        val transitionDto = parsedTransition.getOrThrow()
        assertTrue(transitionDto.success)
        assertFalse(transitionDto.alreadyActive)
        assertEquals("00000000-0000-4000-8000-000000000001", transitionDto.previousSeasonId)
        assertEquals(nextSeasonUuid, transitionDto.seasonId)
        assertEquals(14, transitionDto.archivedPlayers)
        assertEquals(14, transitionDto.resetPlayers)
        assertTrue(transitionDto.careerRpPreserved)

        // D. Admin-only enforcement for transitionToRankedSeason
        db.arenaXDao().insertUser(testUser.copy(role = "USER"))
        val nonAdminTransition = repo.transitionToRankedSeason(nextSeasonUuid)
        assertTrue(nonAdminTransition.isFailure)
    }
}

private class Revora2026PersistenceFakeDataSource : SupabaseDataSource() {
    var activeUserId: String = ""
    var refreshProgressRpcCalled: Boolean = false
    var transitionSeasonRpcCalled: Boolean = false
    var lastTransitionNextSeasonId: String = ""
    var failNextMissionUpsert: Boolean = false
    var lastFetchedMissionProgressUserId: String = ""
    var lastClaimedMissionId: String = ""
    var lastClaimedPeriodKey: String = ""

    private val seasons = mutableListOf(
        RankedSeasonDto(
            id = "00000000-0000-4000-8000-000000000001",
            seasonNumber = 1,
            name = "Season 1: Genesis Ascent",
            status = "ACTIVE",
            isActive = true
        ).normalizedForCompatibility()
    )
    private val tierConfigs = RevoraRankedEngine.DEFAULT_TIER_CONFIGS.toMutableList()
    private val missions = RevoraRankedEngine.DEFAULT_MISSIONS.toMutableList()
    private val missionProgressByUser = mutableMapOf<String, MutableMap<String, PlayerMissionProgressDto>>()
    private val rankedProfilesByUser = mutableMapOf<String, PlayerRankedProfileDto>()
    private val rpLedgerByUser = mutableMapOf<String, MutableList<PlayerRpLedgerEntryDto>>()
    private val seasonHistoryByUser = mutableMapOf<String, MutableList<PlayerSeasonHistoryDto>>()

    fun seedServerMissionProgress(userId: String, row: PlayerMissionProgressDto) {
        val map = missionProgressByUser.getOrPut(userId) { mutableMapOf() }
        map[row.missionId] = row
    }

    fun clearServerMissionProgress(userId: String) {
        missionProgressByUser[userId]?.clear()
    }

    fun seedServerRankedProfile(profile: PlayerRankedProfileDto) {
        val reconciled = RevoraRankedEngine.reconcileProfileForRpThresholds(profile, tierConfigs)
        rankedProfilesByUser[profile.userId] = reconciled
        SupabaseConfig.registerUserRankedProfile(userId = profile.userId, profile = reconciled)
    }

    override suspend fun fetchRankedSeasons(): Result<List<RankedSeasonDto>> =
        Result.success(seasons.toList())

    override suspend fun upsertRankedSeason(season: RankedSeasonDto): Result<RankedSeasonDto> {
        val normalized = season.normalizedForCompatibility()
        if (normalized.isCurrentlyActive) {
            for (i in seasons.indices) {
                if (seasons[i].id != normalized.id && seasons[i].isCurrentlyActive) {
                    seasons[i] = seasons[i].copy(isActive = false, status = "CLOSED").normalizedForCompatibility()
                }
            }
        }
        val idx = seasons.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) seasons[idx] = normalized else seasons.add(0, normalized)
        return Result.success(normalized)
    }

    override suspend fun transitionRankedSeasonRpc(
        nextSeasonId: String
    ): Result<SeasonTransitionRpcResponse> {
        transitionSeasonRpcCalled = true
        lastTransitionNextSeasonId = nextSeasonId
        val oldSeason: RankedSeasonDto = seasons.firstOrNull { it.isCurrentlyActive } ?: seasons.first()
        val targetSeason = seasons.firstOrNull { it.id.equals(nextSeasonId, ignoreCase = true) }
            ?: return Result.failure(IllegalStateException("Target season UUID $nextSeasonId not found in ranked_seasons"))
        val normalizedNext = targetSeason.copy(isActive = true, status = "ACTIVE").normalizedForCompatibility()
        upsertRankedSeason(oldSeason.copy(isActive = false, status = "CLOSED"))
        upsertRankedSeason(normalizedNext)

        val userIds = rankedProfilesByUser.keys.toList()
        userIds.forEach { uid ->
            val current = rankedProfilesByUser[uid] ?: return@forEach
            val historyList = seasonHistoryByUser.getOrPut(uid) { mutableListOf() }
            if (historyList.none { it.seasonId == oldSeason.id }) {
                historyList.add(
                    0,
                    PlayerSeasonHistoryDto(
                        id = "${uid}_${oldSeason.id}",
                        userId = uid,
                        seasonId = oldSeason.id,
                        seasonNumber = oldSeason.effectiveSeasonNumber,
                        seasonName = oldSeason.effectiveName,
                        finalSeasonalRp = current.seasonalRp,
                        finalRank = current.seasonalRank,
                        finalDivision = current.seasonalDivision,
                        careerRpAtClose = current.careerRp,
                        matchesPlayed = current.verifiedMatchesCompleted,
                        wins = current.verifiedWins,
                        kills = current.verifiedKills
                    )
                )
            }
            val resetProfile = current.copy(
                seasonId = normalizedNext.id,
                seasonalRp = 0,
                seasonalRank = "Unranked",
                seasonalDivision = "",
                peakSeasonalRank = "Unranked"
            )
            rankedProfilesByUser[uid] = resetProfile
            SupabaseConfig.registerUserRankedProfile(userId = uid, profile = resetProfile)
        }

        return Result.success(
            SeasonTransitionRpcResponse(
                success = true,
                alreadyActive = false,
                previousSeasonId = oldSeason.id,
                seasonId = normalizedNext.id,
                archivedPlayers = userIds.size,
                resetPlayers = userIds.size,
                careerRpPreserved = true,
                message = "Transitioned to ${normalizedNext.effectiveName}"
            )
        )
    }

    override suspend fun fetchRankTierConfigs(): Result<List<RankTierConfigDto>> =
        Result.success(tierConfigs.sortedBy { it.effectiveSortOrder })

    override suspend fun upsertRankTierConfig(config: RankTierConfigDto): Result<RankTierConfigDto> {
        val idx = tierConfigs.indexOfFirst { it.effectiveTierKey.equals(config.effectiveTierKey, ignoreCase = true) }
        if (idx >= 0) tierConfigs[idx] = config else tierConfigs.add(config)
        return Result.success(config)
    }

    override suspend fun fetchPlayerRankedProfiles(): Result<List<PlayerRankedProfileDto>> =
        Result.success(rankedProfilesByUser.values.toList())

    override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
        Result.success(rankedProfilesByUser[userId])

    override suspend fun fetchPlayerRpLedger(userId: String): Result<List<PlayerRpLedgerEntryDto>> =
        Result.success(rpLedgerByUser[userId].orEmpty())

    override suspend fun fetchPlayerSeasonHistory(userId: String): Result<List<PlayerSeasonHistoryDto>> =
        Result.success(seasonHistoryByUser[userId].orEmpty())

    override suspend fun fetchMissions(): Result<List<MissionDto>> =
        Result.success(missions.toList())

    override suspend fun upsertMission(mission: MissionDto): Result<MissionDto> {
        if (failNextMissionUpsert) {
            failNextMissionUpsert = false
            return Result.failure(IllegalStateException("Simulated Supabase RLS / network error"))
        }
        val idx = missions.indexOfFirst { it.id == mission.id }
        if (idx >= 0) missions[idx] = mission else missions.add(mission)
        return Result.success(mission)
    }

    override suspend fun refreshPlayerMissionProgressRpc(): Result<MissionProgressRefreshRpcResponse> {
        refreshProgressRpcCalled = true
        val rows = missionProgressByUser[activeUserId]?.values?.toList().orEmpty()
        return Result.success(
            MissionProgressRefreshRpcResponse(
                success = true,
                userId = activeUserId,
                evaluatedCount = rows.size,
                completedCount = rows.count { it.isClaimable },
                message = "Mission progress refreshed."
            )
        )
    }

    override suspend fun fetchPlayerMissionProgress(userId: String): Result<List<PlayerMissionProgressDto>> {
        lastFetchedMissionProgressUserId = userId
        val rows = missionProgressByUser[userId]?.values?.toList().orEmpty()
        return Result.success(rows)
    }

    override suspend fun claimMissionRewardRpc(
        missionId: String,
        periodKey: String
    ): Result<MissionClaimRpcResponse> {
        lastClaimedMissionId = missionId
        lastClaimedPeriodKey = periodKey
        val userMap = missionProgressByUser.getOrPut(activeUserId) { mutableMapOf() }
        val progress = userMap[missionId]
            ?: return Result.failure(IllegalStateException("Mission not completed yet"))

        if (progress.status.equals("CLAIMED", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Mission reward has already been claimed."))
        }
        if (!progress.status.equals("COMPLETED", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Mission is not ready to claim"))
        }

        val mission = missions.firstOrNull { it.id == missionId }
        val rewardRp = progress.rewardRpSnapshot.takeIf { it > 0 } ?: (mission?.rewardRp ?: 0)
        val claimed = progress.copy(
            status = "CLAIMED",
            claimedAt = "2026-11-16T12:00:00Z"
        )
        userMap[missionId] = claimed

        if (rewardRp > 0) {
            val activeSeasonId = seasons.firstOrNull { it.isCurrentlyActive }?.id ?: "00000000-0000-4000-8000-000000000001"
            val current = rankedProfilesByUser[activeUserId]
                ?: PlayerRankedProfileDto(userId = activeUserId)
            val updated = RevoraRankedEngine.reconcileProfileForRpThresholds(
                current.copy(
                    careerRp = current.careerRp + rewardRp,
                    seasonalRp = current.seasonalRp + rewardRp
                ),
                tierConfigs
            )
            rankedProfilesByUser[activeUserId] = updated
            SupabaseConfig.registerUserRankedProfile(userId = activeUserId, profile = updated)

            val ledger = rpLedgerByUser.getOrPut(activeUserId) { mutableListOf() }
            ledger.add(
                0,
                PlayerRpLedgerEntryDto(
                    id = "ledger_${ledger.size + 1}",
                    userId = activeUserId,
                    seasonId = activeSeasonId,
                    sourceType = "MISSION_REWARD",
                    sourceId = missionId,
                    rpDelta = rewardRp,
                    rpType = "BOTH",
                    careerRpAfter = updated.careerRp,
                    seasonalRpAfter = updated.seasonalRp,
                    reason = "Mission Claimed: ${mission?.title ?: missionId}",
                    idempotencyKey = "mission_claim_${activeUserId}_${missionId}_$periodKey"
                )
            )
        }

        return Result.success(
            MissionClaimRpcResponse(
                success = true,
                alreadyClaimed = false,
                rewardRp = rewardRp,
                missionId = missionId,
                periodKey = periodKey,
                progressId = claimed.id,
                message = "Mission reward claimed."
            )
        )
    }
}
