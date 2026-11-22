package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.RegistrationEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.RealtimeActionType
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.remote.supabase.SupabaseRealtimeEvent
import com.example.data.repository.ArenaXRepository
import com.example.ui.components.buildLeaderboardRows
import com.example.util.ParticipantResultState
import com.example.util.PlayerRankedProfileDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraRankedSupabaseIntegrationTest {

    private lateinit var db: ArenaXDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        SupabaseConfig.clearRankedProfilesForTesting()
    }

    @After
    fun tearDown() {
        SupabaseConfig.clearRankedProfilesForTesting()
        db.close()
    }

    @Test
    fun `1 player with no ranked row displays Unranked and never Bronze`() = runBlocking {
        val unrankedUid = "11111111-1111-4111-8111-111111111111"
        val unrankedDto = UserDto(
            id = unrankedUid,
            username = "fresh_competitor",
            fullName = "Fresh Competitor",
            freeFireIgn = "FRESH_FF",
            freeFireUid = "100100100",
            careerRp = null,
            seasonalRp = null,
            currentRank = null,
            currentDivision = null,
            rankedUpdatedAt = null
        )

        assertFalse(unrankedDto.hasRankedProfileData)
        assertNull(PlayerRankedProfileDto.fromPublicProfileData(unrankedDto))
        assertNull(SupabaseConfig.getUserRankedProfile(userId = unrankedUid))

        val unrankedPlaceholder = PlayerRankedProfileDto.unranked(unrankedUid)
        assertTrue(unrankedPlaceholder.isUnranked)
        assertEquals("Unranked", unrankedPlaceholder.formattedCareerRank)
        assertEquals("Unranked", unrankedPlaceholder.formattedSeasonalRank)
        assertEquals("Unranked", unrankedPlaceholder.peakCareerRank)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
                Result.success(null)
            override suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> =
                Result.success(mapOf(unrankedUid to unrankedDto))
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        db.arenaXDao().insertUser(
            UserEntity(
                id = unrankedUid,
                fullName = "Fresh Competitor",
                username = "fresh_competitor",
                email = "fresh@revora.gg",
                mobileNumber = "9000000001",
                freeFireIgn = "FRESH_FF",
                freeFireUid = "100100100",
                isLoggedIn = true
            )
        )

        repo.recalculateAndSyncRankedState(unrankedUid)
        val state = repo.currentPlayerRankedProfile.value
        assertTrue(state.isUnranked)
        assertEquals("Unranked", state.formattedCareerRank)
        assertFalse(state.formattedCareerRank.contains("Bronze", ignoreCase = true))
        assertNull(SupabaseConfig.getUserRankedProfile(userId = unrankedUid))
    }

    @Test
    fun `2 player with valid remote rank displays exact remote RP and rank`() = runBlocking {
        val playerUid = "22222222-2222-4222-8222-222222222222"
        val remoteProfile = PlayerRankedProfileDto(
            userId = playerUid,
            careerRp = 1140,
            seasonalRp = 0,
            seasonId = null,
            currentRank = "Diamond",
            currentDivision = "II",
            updatedAt = "2026-11-14T12:00:00Z"
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
                Result.success(if (userId == playerUid) remoteProfile else null)
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        db.arenaXDao().insertUser(
            UserEntity(
                id = playerUid,
                fullName = "Diamond Player",
                username = "diamond_pro",
                email = "diamond@revora.gg",
                mobileNumber = "9000000002",
                freeFireIgn = "DIAMOND_FF",
                freeFireUid = "200200200",
                isLoggedIn = true
            )
        )

        repo.recalculateAndSyncRankedState(playerUid)
        val current = repo.currentPlayerRankedProfile.value
        assertFalse(current.isUnranked)
        assertEquals(1140, current.careerRp)
        assertEquals(0, current.seasonalRp)
        assertEquals("Diamond", current.effectiveCareerRankName)
        assertEquals("II", current.effectiveCareerDivision)
        assertEquals("Diamond II", current.formattedCareerRank)
    }

    @Test
    fun `3 two different permanent UUIDs never receive each others rank`() {
        val uidAlpha = "aaaaaaaa-1111-4111-8111-111111111111"
        val uidBeta = "bbbbbbbb-2222-4222-8222-222222222222"

        val alphaProfile = PlayerRankedProfileDto(
            userId = uidAlpha,
            careerRp = 2150,
            seasonalRp = 0,
            currentRank = "Legend",
            currentDivision = null,
            updatedAt = "2026-11-14T12:00:00Z"
        )
        val betaProfile = PlayerRankedProfileDto(
            userId = uidBeta,
            careerRp = 340,
            seasonalRp = 0,
            currentRank = "Gold",
            currentDivision = "II",
            updatedAt = "2026-11-14T12:05:00Z"
        )

        SupabaseConfig.registerUserRankedProfile(userId = uidAlpha, ign = "SHARED_NAME", profile = alphaProfile)
        SupabaseConfig.registerUserRankedProfile(userId = uidBeta, ign = "SHARED_NAME", profile = betaProfile)

        val resolvedAlpha = SupabaseConfig.getUserRankedProfile(userId = uidAlpha, ign = "SHARED_NAME")
        val resolvedBeta = SupabaseConfig.getUserRankedProfile(userId = uidBeta, ign = "SHARED_NAME")

        assertNotNull(resolvedAlpha)
        assertNotNull(resolvedBeta)
        assertEquals(2150, resolvedAlpha!!.careerRp)
        assertEquals("Legend", resolvedAlpha.formattedCareerRank)
        assertEquals(340, resolvedBeta!!.careerRp)
        assertEquals("Gold II", resolvedBeta.formattedCareerRank)
    }

    @Test
    fun `4 changing a username or IGN does not create another ranked profile or lose rank`() {
        val permanentUid = "cccccccc-3333-4333-8333-333333333333"
        val initialProfile = PlayerRankedProfileDto(
            userId = permanentUid,
            ign = "OLD_IGN_V1",
            careerRp = 1550,
            seasonalRp = 0,
            currentRank = "Master",
            currentDivision = null,
            updatedAt = "2026-11-14T12:10:00Z"
        )
        SupabaseConfig.registerUserRankedProfile(userId = permanentUid, ign = "OLD_IGN_V1", profile = initialProfile)

        // Lookup by IGN alone without permanent UUID is rejected
        assertNull(SupabaseConfig.getUserRankedProfile(userId = null, ign = "OLD_IGN_V1"))
        assertNull(SupabaseConfig.getUserRankedProfile(userId = "", ign = "NEW_IGN_V2"))

        // Updating IGN or username on the same permanent UUID overwrites in-place and preserves the single profile
        val renamedProfile = initialProfile.copy(ign = "NEW_IGN_V2")
        SupabaseConfig.registerUserRankedProfile(userId = permanentUid, ign = "NEW_IGN_V2", profile = renamedProfile)

        val resolved = SupabaseConfig.getUserRankedProfile(userId = permanentUid, ign = "ANY_OTHER_IGN")
        assertNotNull(resolved)
        assertEquals(permanentUid, resolved!!.userId)
        assertEquals(1550, resolved.careerRp)
        assertEquals("Master", resolved.formattedCareerRank)
    }

    @Test
    fun `5 public profile displays the correct remote rank for another user`() = runBlocking {
        val targetUid = "eeeeeeee-5555-4555-8555-555555555555"

        val targetPublicDto = UserDto(
            id = targetUid,
            username = "rival_captain",
            fullName = "Rival Captain",
            freeFireIgn = "RIVAL_CAP",
            freeFireUid = "500500500",
            careerRp = 760,
            seasonalRp = 0,
            currentRank = "Platinum",
            currentDivision = "II",
            rankedUpdatedAt = "2026-11-14T12:20:00Z"
        )
        val targetRankedDto = PlayerRankedProfileDto(
            userId = targetUid,
            careerRp = 760,
            seasonalRp = 0,
            currentRank = "Platinum",
            currentDivision = "II",
            updatedAt = "2026-11-14T12:20:00Z"
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchPublicPlayerProfileByIdOrIgn(
                idOrIgn: String,
                fallbackIgn: String
            ): Result<UserDto?> = Result.success(if (idOrIgn == targetUid) targetPublicDto else null)

            override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
                Result.success(if (userId == targetUid) targetRankedDto else null)
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        val res = repo.fetchPublicPlayerProfile(targetUid)
        assertTrue(res.isSuccess)
        val fetched = res.getOrNull()
        assertNotNull(fetched)
        assertEquals(targetUid, fetched!!.id)
        assertEquals(760, fetched.careerRp)
        assertEquals("Platinum", fetched.currentRank)
        assertEquals("II", fetched.currentDivision)

        val cached = SupabaseConfig.getUserRankedProfile(userId = targetUid)
        assertNotNull(cached)
        assertEquals("Platinum II", cached!!.formattedCareerRank)
        assertEquals(760, cached.careerRp)
    }

    @Test
    fun `6 Realtime event updates the relevant profile and leaderboard state`() = runBlocking {
        val targetUid = "ffffffff-6666-4666-8666-666666666666"
        val tourId = "99999999-6666-4666-8666-666666666666"
        val now = System.currentTimeMillis()

        val initialRanked = PlayerRankedProfileDto(
            userId = targetUid,
            careerRp = 260,
            seasonalRp = 0,
            currentRank = "Gold",
            currentDivision = "III",
            updatedAt = "2026-11-14T12:00:00Z"
        )
        SupabaseConfig.registerUserRankedProfile(userId = targetUid, profile = initialRanked)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        db.arenaXDao().insertUser(
            UserEntity(
                id = targetUid,
                fullName = "Realtime Hero",
                username = "realtime_hero",
                email = "rt@revora.gg",
                mobileNumber = "9000000006",
                freeFireIgn = "RT_HERO",
                freeFireUid = "600600600",
                isLoggedIn = true
            )
        )

        val tour = TournamentEntity(
            id = tourId,
            name = "Realtime Ranked Cup",
            mode = "SOLO",
            format = "BR Solo",
            mapName = "Prime Arena",
            entryFee = 0.0,
            prizePool = 100.0,
            firstPrize = 100.0,
            secondPrize = 0.0,
            maxSlots = 12,
            registeredSlots = 12,
            status = "COMPLETED",
            matchTimeMillis = now,
            registrationDeadlineMillis = now - 60_000L,
            rules = "Standard"
        )
        val verifiedResult = TournamentResultEntity(
            id = "res_${tourId}_$targetUid",
            tournamentId = tourId,
            rank = 1,
            teamOrPlayerName = "RT_HERO",
            kills = 8,
            placementPoints = 12,
            totalPoints = 20,
            prizeWon = 100.0,
            isBooyah = true,
            verificationStatus = "VERIFIED"
        )

        val rowsBefore = buildLeaderboardRows(
            results = listOf(verifiedResult),
            tournaments = listOf(tour),
            periodFilter = "ALL_TIME"
        )
        assertEquals(1, rowsBefore.size)
        assertEquals("Gold III", rowsBefore[0].rankLabel)
        assertEquals(260, rowsBefore[0].totalRp)

        // Simulate backend Realtime update promoting player to Master (1520 RP)
        repo.handleRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "player_ranked_profiles",
                action = RealtimeActionType.UPDATE,
                record = buildJsonObject {
                    put("user_id", targetUid)
                    put("career_rp", 1520)
                    put("seasonal_rp", 0)
                    put("current_rank", "Master")
                    put("updated_at", "2026-11-14T12:30:00Z")
                }
            )
        )

        assertEquals(1520, repo.currentPlayerRankedProfile.value.careerRp)
        assertEquals("Master", repo.currentPlayerRankedProfile.value.formattedCareerRank)

        val rowsAfter = buildLeaderboardRows(
            results = listOf(verifiedResult),
            tournaments = listOf(tour),
            periodFilter = "ALL_TIME"
        )
        assertEquals(1, rowsAfter.size)
        assertEquals("Master", rowsAfter[0].rankLabel)
        assertEquals(1520, rowsAfter[0].totalRp)
    }

    @Test
    fun `7 account switching clears the previous accounts cached rank state`() = runBlocking {
        val accountAUid = "12121212-1111-4111-8111-111111111111"
        val accountBUid = "34343434-2222-4222-8222-222222222222"

        val accountAProfile = PlayerRankedProfileDto(
            userId = accountAUid,
            careerRp = 2050,
            seasonalRp = 0,
            currentRank = "Legend",
            currentDivision = null,
            updatedAt = "2026-11-14T12:00:00Z"
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<PlayerRankedProfileDto?> =
                Result.success(if (userId == accountAUid) accountAProfile else null)
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        db.arenaXDao().insertUser(
            UserEntity(
                id = accountAUid,
                fullName = "Account A Legend",
                username = "account_a",
                email = "a@revora.gg",
                mobileNumber = "9000000011",
                freeFireIgn = "LEGEND_A",
                freeFireUid = "700700701",
                isLoggedIn = true
            )
        )
        repo.recalculateAndSyncRankedState(accountAUid)
        assertEquals("Legend", repo.currentPlayerRankedProfile.value.formattedCareerRank)
        assertEquals(2050, repo.currentPlayerRankedProfile.value.careerRp)

        // Switch to Account B (who has no ranked profile row in Supabase)
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(
            UserEntity(
                id = accountBUid,
                fullName = "Account B New",
                username = "account_b",
                email = "b@revora.gg",
                mobileNumber = "9000000012",
                freeFireIgn = "NEW_B",
                freeFireUid = "700700702",
                isLoggedIn = true
            )
        )

        repo.recalculateAndSyncRankedState(accountBUid)
        val stateAfterSwitch = repo.currentPlayerRankedProfile.value
        assertTrue(stateAfterSwitch.isUnranked)
        assertEquals("Unranked", stateAfterSwitch.formattedCareerRank)
        assertEquals(0, stateAfterSwitch.careerRp)
        assertNull(SupabaseConfig.getUserRankedProfile(userId = accountBUid))
    }

    @Test
    fun `8 result distribution failure does not call finalize_tournament_ranked_results RPC`() = runBlocking {
        val tourId = "77777777-1111-4111-8111-111111111111"
        val matchId = "77777777-9999-4999-8999-999999999999"
        val playerUid = "77777777-2222-4222-8222-222222222222"
        var finalizeCalled = false

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: JsonArray
            ): Result<JsonObject> {
                return Result.failure(IllegalStateException("Reward distribution failed on server"))
            }

            override suspend fun finalizeTournamentRankedResults(
                tournamentId: String,
                matchId: String
            ): Result<JsonObject> {
                finalizeCalled = true
                return Result.success(buildJsonObject { put("status", "OK") })
            }
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        val res = repo.distributeMatchResultsAndRewards(
            tournamentId = tourId,
            matchId = matchId,
            results = listOf(
                ParticipantResultState(
                    userId = playerUid,
                    registrationId = "reg_1",
                    participantName = "PLAYER_ONE",
                    teamName = "PLAYER_ONE",
                    playerIgn = "PLAYER_ONE",
                    playerUid = "800800800",
                    slotNumber = 1,
                    rank = 1,
                    kills = 5,
                    totalRewardAc = 100
                )
            )
        )

        assertTrue(res.isFailure)
        assertFalse("finalize_tournament_ranked_results must NOT be called when reward distribution fails", finalizeCalled)
    }

    @Test
    fun `9 successful result distribution calls finalize_tournament_ranked_results with actual server UUIDs`() = runBlocking {
        val tourId = "88888888-1111-4111-8111-111111111111"
        val matchId = "88888888-2222-4222-8222-222222222222"
        val playerUid = "88888888-3333-4333-8333-333333333333"

        var capturedTournamentUuid: String? = null
        var capturedMatchUuid: String? = null

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: JsonArray
            ): Result<JsonObject> {
                return Result.success(
                    buildJsonObject {
                        put("status", "COMPLETED")
                        put("tournament_id", tourId)
                        put("match_id", matchId ?: "")
                    }
                )
            }

            override suspend fun finalizeTournamentRankedResults(
                tournamentId: String,
                matchId: String
            ): Result<JsonObject> {
                capturedTournamentUuid = tournamentId
                capturedMatchUuid = matchId
                return Result.success(
                    buildJsonObject {
                        put("status", "FINALIZED")
                        put("processed_players", 1)
                    }
                )
            }

            override suspend fun fetchPlayerRankedProfilesByUserIds(
                userIds: Collection<String>
            ): Result<Map<String, PlayerRankedProfileDto>> {
                return Result.success(
                    if (userIds.contains(playerUid)) {
                        mapOf(
                            playerUid to PlayerRankedProfileDto(
                                userId = playerUid,
                                careerRp = 140,
                                seasonalRp = 0,
                                currentRank = "Silver",
                                currentDivision = "III",
                                updatedAt = "2026-11-14T13:00:00Z"
                            )
                        )
                    } else emptyMap()
                )
            }
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        val now = System.currentTimeMillis()
        db.arenaXDao().insertTournament(
            TournamentEntity(
                id = tourId,
                name = "Official Ranked Cup",
                mode = "SOLO",
                format = "BR Solo",
                mapName = "Prime Arena",
                entryFee = 10.0,
                prizePool = 100.0,
                firstPrize = 100.0,
                secondPrize = 0.0,
                maxSlots = 12,
                registeredSlots = 12,
                status = "ONGOING",
                matchTimeMillis = now,
                registrationDeadlineMillis = now - 60_000L,
                rules = "Standard"
            )
        )
        db.arenaXDao().insertMatch(
            TournamentMatchEntity(
                id = matchId,
                tournamentId = tourId,
                matchNumber = 1,
                roundNumber = 1,
                name = "Match 1",
                mapName = "Prime Arena",
                matchDateMillis = now,
                startTimeMillis = now,
                roomId = "1001",
                roomPassword = "2002",
                status = "FINISHED"
            )
        )
        db.arenaXDao().insertRegistration(
            RegistrationEntity(
                id = "reg_1",
                tournamentId = tourId,
                userId = playerUid,
                teamName = "PLAYER_ONE",
                playerIgn = "PLAYER_ONE",
                playerUid = "800800800",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "PAID",
                transactionRef = "tx_1",
                registeredAt = now,
                status = "CONFIRMED",
                slotNumber = 1
            )
        )

        val res = repo.distributeMatchResultsAndRewards(
            tournamentId = tourId,
            matchId = matchId,
            results = listOf(
                ParticipantResultState(
                    userId = playerUid,
                    registrationId = "reg_1",
                    participantName = "PLAYER_ONE",
                    teamName = "PLAYER_ONE",
                    playerIgn = "PLAYER_ONE",
                    playerUid = "800800800",
                    slotNumber = 1,
                    rank = 1,
                    kills = 5,
                    totalRewardAc = 100
                )
            )
        )

        assertTrue(res.isSuccess)
        assertEquals(tourId, capturedTournamentUuid)
        assertEquals(matchId, capturedMatchUuid)
        val refreshedProfile = SupabaseConfig.getUserRankedProfile(userId = playerUid)
        assertNotNull(refreshedProfile)
        assertEquals(140, refreshedProfile!!.careerRp)
        assertEquals("Silver III", refreshedProfile.formattedCareerRank)
    }

    @Test
    fun `10 finalization failure is reported without falsely showing ranked success`() = runBlocking {
        val tourId = "90909090-1111-4111-8111-111111111111"
        val matchId = "90909090-2222-4222-8222-222222222222"
        val playerUid = "90909090-3333-4333-8333-333333333333"

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: JsonArray
            ): Result<JsonObject> {
                return Result.success(
                    buildJsonObject {
                        put("status", "COMPLETED")
                        put("tournament_id", tourId)
                        put("match_id", matchId ?: "")
                    }
                )
            }

            override suspend fun finalizeTournamentRankedResults(
                tournamentId: String,
                matchId: String
            ): Result<JsonObject> {
                return Result.failure(IllegalStateException("RPC finalize_tournament_ranked_results timeout"))
            }
        }

        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)
        db.arenaXDao().insertTournament(
            TournamentEntity(
                id = tourId,
                name = "Finalization Failure Test Cup",
                mode = "SOLO",
                format = "BR Solo",
                mapName = "Prime Arena",
                entryFee = 10.0,
                prizePool = 100.0,
                firstPrize = 100.0,
                secondPrize = 0.0,
                maxSlots = 12,
                registeredSlots = 12,
                status = "ONGOING",
                matchTimeMillis = System.currentTimeMillis(),
                registrationDeadlineMillis = System.currentTimeMillis() - 60_000L,
                rules = "Standard"
            )
        )

        val res = repo.distributeMatchResultsAndRewards(
            tournamentId = tourId,
            matchId = matchId,
            results = listOf(
                ParticipantResultState(
                    userId = playerUid,
                    registrationId = "reg_1",
                    participantName = "PLAYER_ONE",
                    teamName = "PLAYER_ONE",
                    playerIgn = "PLAYER_ONE",
                    playerUid = "800800800",
                    slotNumber = 1,
                    rank = 1,
                    kills = 5,
                    totalRewardAc = 100
                )
            )
        )

        assertTrue("Result distribution must report failure if ranked finalization fails", res.isFailure)
        val errMsg = res.exceptionOrNull()?.message.orEmpty()
        assertTrue(
            "Error message must clearly report retryable ranked finalization failure, got: $errMsg",
            errMsg.contains("ranked finalization failed", ignoreCase = true)
        )
        assertNull(SupabaseConfig.getUserRankedProfile(userId = playerUid))
    }

    @Test
    fun `11 Android client contains no direct ranked table write or arbitrary RP award path`() {
        val dataSourceMethods = SupabaseDataSource::class.java.declaredMethods.map { it.name }.toSet()
        assertFalse(dataSourceMethods.contains("upsertPlayerRankedProfile"))
        assertFalse(dataSourceMethods.contains("upsertPlayerRpLedgerEntries"))
        assertFalse(dataSourceMethods.contains("upsertPlayerSeasonHistory"))
        assertFalse(dataSourceMethods.contains("syncVerifiedMatchRankedRp"))
        assertTrue(dataSourceMethods.any { it.startsWith("finalizeTournamentRankedResults") })

        val sourceFile = listOf(
            File("src/main/java/com/example/data/remote/supabase/SupabaseDataSource.kt"),
            File("app/src/main/java/com/example/data/remote/supabase/SupabaseDataSource.kt"),
            File("/app/applet/app/src/main/java/com/example/data/remote/supabase/SupabaseDataSource.kt")
        ).firstOrNull { it.exists() }
        assertNotNull("SupabaseDataSource.kt must exist", sourceFile)
        val content = sourceFile!!.readText()
        assertFalse(
            "Android client must never call service-role-only process_completed_tournament_ranked",
            content.contains("process_completed_tournament_ranked")
        )
        assertFalse(
            "Android client must never call deprecated process_verified_match_ranked_rp",
            content.contains("process_verified_match_ranked_rp")
        )
        assertFalse(
            "Android client must never call sync_verified_player_ranked_profile",
            content.contains("sync_verified_player_ranked_profile")
        )
        assertTrue(
            "Android client must invoke finalize_tournament_ranked_results",
            content.contains("finalize_tournament_ranked_results")
        )
    }
}
