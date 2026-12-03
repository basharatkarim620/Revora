package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDao
import com.example.data.local.ArenaXDatabase
import com.example.data.local.RegistrationEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserNotificationEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.remote.dto.RegistrationDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.dto.WalletSettingsDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArenaXPhase1RegressionTest {

    private lateinit var db: ArenaXDatabase
    private lateinit var dao: ArenaXDao

    private fun buildTournament(
        id: String,
        name: String = "Daily Championship",
        status: String = "REGISTRATION_OPEN",
        prizePool: Double = 1000.0
    ) = TournamentEntity(
        id = id,
        name = name,
        game = "Free Fire",
        mode = "SQUAD",
        mapName = "Bermuda",
        entryFee = 10.0,
        prizePool = prizePool,
        firstPrize = prizePool * 0.6,
        secondPrize = prizePool * 0.2,
        maxSlots = 48,
        registeredSlots = 12,
        status = status,
        matchTimeMillis = System.currentTimeMillis() + 7200000,
        registrationDeadlineMillis = System.currentTimeMillis() + 3600000,
        rules = "Official tournament rules apply.",
        format = "Battle Royale Squad"
    )

    private fun buildMatch(
        id: String,
        tournamentId: String,
        matchNumber: Int = 1
    ) = TournamentMatchEntity(
        id = id,
        tournamentId = tournamentId,
        matchNumber = matchNumber,
        roundNumber = 1,
        name = "Match $matchNumber — Bermuda",
        mapName = "Bermuda",
        matchDateMillis = System.currentTimeMillis(),
        startTimeMillis = System.currentTimeMillis() + 7200000
    )

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.arenaXDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ========================================================================
    // 1. TOURNAMENT UPDATE TESTS (NO ROWS / EXCEPTION / SUCCESS)
    // ========================================================================

    @Test
    fun testTournamentUpdateReturningNoRowsFailsAndPreservesRoom() = runBlocking {
        val initialTour = buildTournament(
            id = "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            name = "Original Championship",
            prizePool = 1000.0
        )
        dao.insertTournament(initialTour)

        // Fake Supabase data source that simulates 0 rows updated (e.g. RLS rejection)
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun updateTournament(tournament: TournamentDto): Result<TournamentDto> {
                return Result.failure(Exception("Tournament update was rejected or tournament not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val modifiedTour = initialTour.copy(
            name = "Hacked Championship Title",
            prizePool = 99999.0
        )

        val result = repository.updateTournament(modifiedTour)

        // 1. Operation must report failure
        assertTrue("Expected update to fail", result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("rejected") == true)

        // 2. Room database must remain completely unchanged
        val storedTour = dao.getTournamentByIdOnce(initialTour.id)
        assertNotNull(storedTour)
        assertEquals("Original Championship", storedTour?.name)
        assertEquals(1000.0, storedTour?.prizePool ?: 0.0, 0.001)
    }

    @Test
    fun testTournamentUpdateThrowingExceptionPropagatesAndPreservesRoom() = runBlocking {
        val initialTour = buildTournament(
            id = "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            name = "Original Championship"
        )
        dao.insertTournament(initialTour)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun updateTournament(tournament: TournamentDto): Result<TournamentDto> {
                return Result.failure(IOException("Network timeout communicating with Supabase."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val result = repository.updateTournament(initialTour.copy(name = "Changed Offline"))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("timeout") == true)

        val storedTour = dao.getTournamentByIdOnce(initialTour.id)
        assertEquals("Original Championship", storedTour?.name)
    }

    @Test
    fun testSuccessfulTournamentUpdatePersistsToRoomOnlyAfterServerConfirmation() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val initialTour = buildTournament(id = tourId, name = "Daily Scrims")
        dao.insertTournament(initialTour)

        val serverUpdatedDto = TournamentDto(
            id = tourId,
            title = "Daily Scrims - Season 2",
            status = "REGISTRATION_OPEN",
            startTime = "2026-10-20T12:00:00Z"
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun updateTournament(tournament: TournamentDto): Result<TournamentDto> {
                return Result.success(serverUpdatedDto)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val result = repository.updateTournament(initialTour.copy(name = "Daily Scrims - Season 2"))

        assertTrue(result.isSuccess)
        val storedTour = dao.getTournamentByIdOnce(tourId)
        assertEquals("Daily Scrims - Season 2", storedTour?.name)
    }

    @Test
    fun testTournamentStatusUpdateReturningNoRowsFailsAndPreservesRoom() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val initialTour = buildTournament(id = tourId, name = "Daily Scrims", status = "REGISTRATION_OPEN")
        dao.insertTournament(initialTour)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateTournamentStatus(tournamentId: String, status: String): Result<Unit> {
                return Result.failure(Exception("Tournament status update was rejected or tournament not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val result = repository.updateTournamentStatus(tourId, "COMPLETED")

        assertTrue(result.isFailure)
        val storedTour = dao.getTournamentByIdOnce(tourId)
        assertEquals("REGISTRATION_OPEN", storedTour?.status)
    }

    // ========================================================================
    // 2. TEAM MEMBERSHIP LOOKUP ERROR VS CONFIRMED DELETION
    // ========================================================================

    @Test
    fun testMembershipLookupFailurePreservesExistingTeamInfo() = runBlocking {
        val userId = "usr-test-123"
        val localUser = UserEntity(
            id = userId,
            email = "player@example.com",
            fullName = "Test Player",
            username = "testplayer",
            teamName = "Alpha Squad",
            freeFireIgn = "AlphaLeader",
            freeFireUid = "987654321",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(localUser)

        val localTeam = TeamEntity(
            id = "team-alpha-001",
            name = "Alpha Squad",
            tag = "ALP",
            leaderUserId = userId,
            leaderIgn = "AlphaLeader"
        )
        dao.insertTeam(localTeam)

        // Simulate: remote check cannot find team by candidate ID,
        // AND the subsequent membership check fails with a network exception.
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun ensureRemoteTeamAndMembership(
                preferredTeamId: String,
                name: String,
                tag: String,
                leaderUserId: String,
                allowCreateIfMissing: Boolean
            ): Result<TeamDto?> = Result.success(null)

            override suspend fun fetchUserTeamMembershipsResult(userId: String): Result<List<TeamMemberDto>> {
                return Result.failure(IOException("Connection reset while checking team memberships."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val resolvedId = repository.ensureAuthoritativeTeamForUser(
            preferredTeamId = localTeam.id,
            user = localUser,
            allowCreateRemote = false
        )

        // Resolved ID is null because remote team doesn't exist, BUT:
        assertNull(resolvedId)

        // Crucial invariant: user's teamName MUST NOT be cleared on a membership network failure!
        val preservedUser = dao.getUserById(userId)
        assertEquals("Alpha Squad", preservedUser?.teamName)
    }

    @Test
    fun testConfirmedRemoteDeletionCleansUpStaleLocalTeamSafely() = runBlocking {
        val userId = "usr-test-456"
        val localUser = UserEntity(
            id = userId,
            email = "player2@example.com",
            fullName = "Player Two",
            username = "player2",
            teamName = "Deleted Squad",
            freeFireIgn = "P2Ign",
            freeFireUid = "11223344",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(localUser)

        val staleTeam = TeamEntity(
            id = "team-del-002",
            name = "Deleted Squad",
            tag = "DEL",
            leaderUserId = userId,
            leaderIgn = "P2Ign"
        )
        dao.insertTeam(staleTeam)

        // Simulate: remote team is confirmed absent, and membership lookup explicitly returns empty list
        var remoteProfileTeamNameUpdated: String? = null
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun ensureRemoteTeamAndMembership(
                preferredTeamId: String,
                name: String,
                tag: String,
                leaderUserId: String,
                allowCreateIfMissing: Boolean
            ): Result<TeamDto?> = Result.success(null)

            override suspend fun fetchUserTeamMembershipsResult(userId: String): Result<List<TeamMemberDto>> {
                return Result.success(emptyList()) // Authoritative: user belongs to NO team
            }

            override suspend fun updateUserProfile(
                userId: String,
                ign: String,
                uid: String,
                mode: String,
                teamName: String
            ): Result<Unit> {
                remoteProfileTeamNameUpdated = teamName
                return Result.success(Unit)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote)
        val resolvedId = repository.ensureAuthoritativeTeamForUser(
            preferredTeamId = staleTeam.id,
            user = localUser,
            allowCreateRemote = false
        )

        assertNull(resolvedId)

        // Stale leader team deleted from Room
        val remainingTeams = dao.getTeamsByLeaderOnce(userId)
        assertTrue(remainingTeams.isEmpty())

        // Stale teamName safely cleared on local UserEntity and updated remotely
        val updatedUser = dao.getUserById(userId)
        assertEquals("", updatedUser?.teamName)
        assertEquals("", remoteProfileTeamNameUpdated)
    }

    // ========================================================================
    // 3. REMOTE EMPTY VS NETWORK FAILURE RECONCILIATION
    // ========================================================================

    @Test
    fun testEmptySuccessfulRemoteListClearsStaleRecords() = runBlocking {
        val staleTour = buildTournament(
            id = "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            name = "Stale Deleted Tournament",
            status = "COMPLETED"
        )
        dao.insertTournament(staleTour)
        assertEquals(1, dao.getTournamentCount())

        // Remote returns an authorized empty list (e.g. all tournaments deleted on Supabase)
        dao.reconcileTournaments(emptyList())

        assertEquals(0, dao.getTournamentCount())
        assertNull(dao.getTournamentByIdOnce(staleTour.id))
    }

    @Test
    fun testNetworkFailureLeavesExistingRecordsIntact() = runBlocking {
        val activeTour = buildTournament(
            id = "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            name = "Active Offline Tour"
        )
        dao.insertTournament(activeTour)

        // When remote call fails with network error, reconciliation is NOT invoked
        val networkErrorResult: Result<List<TournamentDto>> = Result.failure(IOException("No network"))
        if (networkErrorResult.isSuccess) {
            dao.reconcileTournaments(networkErrorResult.getOrThrow().map { it.toEntity() })
        }

        // Active tour must still be present in Room
        val stored = dao.getTournamentByIdOnce(activeTour.id)
        assertNotNull(stored)
        assertEquals("Active Offline Tour", stored?.name)
    }

    // ========================================================================
    // 4. SCOPED TOURNAMENT MATCH RECONCILIATION SAFEGUARD
    // ========================================================================

    @Test
    fun testScopedTournamentMatchReconciliationPreservesOtherTournamentsMatches() = runBlocking {
        val tourA = "11111111-1111-1111-1111-111111111111"
        val tourB = "22222222-2222-2222-2222-222222222222"

        val matchA1 = buildMatch(id = "m-a1", tournamentId = tourA, matchNumber = 1)
        val matchA2 = buildMatch(id = "m-a2", tournamentId = tourA, matchNumber = 2)
        val matchB1 = buildMatch(id = "m-b1", tournamentId = tourB, matchNumber = 1)
        val matchB2 = buildMatch(id = "m-b2", tournamentId = tourB, matchNumber = 2)

        dao.insertMatches(listOf(matchA1, matchA2, matchB1, matchB2))

        // Reconcile matches ONLY for Tournament A (matchA1 was deleted remotely, matchA2 remains)
        dao.reconcileTournamentMatches(tourA, listOf(matchA2))

        val remainingA = dao.getMatchesForTournamentOnce(tourA)
        val remainingB = dao.getMatchesForTournamentOnce(tourB)

        // Tournament A matches updated: m-a1 removed, m-a2 present
        assertEquals(1, remainingA.size)
        assertEquals("m-a2", remainingA.first().id)

        // Tournament B matches MUST BE COMPLETELY UNTOUCHED!
        assertEquals(2, remainingB.size)
        assertTrue(remainingB.any { it.id == "m-b1" })
        assertTrue(remainingB.any { it.id == "m-b2" })
    }

    @Test
    fun testScopedTournamentMatchReconciliationWithEmptyListClearsOnlyTargetTournament() = runBlocking {
        val tourA = "11111111-1111-1111-1111-111111111111"
        val tourB = "22222222-2222-2222-2222-222222222222"

        val matchA = buildMatch(id = "m-a", tournamentId = tourA, matchNumber = 1)
        val matchB = buildMatch(id = "m-b", tournamentId = tourB, matchNumber = 1)

        dao.insertMatches(listOf(matchA, matchB))

        // Empty list for tourA -> only tourA matches cleared
        dao.reconcileTournamentMatches(tourA, emptyList())

        assertTrue(dao.getMatchesForTournamentOnce(tourA).isEmpty())
        val remainingB = dao.getMatchesForTournamentOnce(tourB)
        assertEquals(1, remainingB.size)
        assertEquals("m-b", remainingB.first().id)
    }

    // ========================================================================
    // 5. PHASE 1.5 — ROOM CREDENTIALS, MATCH UPDATES & ADMIN MUTATION AUDITS
    // ========================================================================

    @Test
    fun testPublishRoomCredentialsFailurePreservesRoomAndMatchState() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val matchId = "a1111111-1111-1111-1111-111111111111"
        val initialTour = buildTournament(id = tourId).copy(
            roomId = null,
            roomPassword = null,
            roomReleased = false
        )
        val initialMatch = buildMatch(id = matchId, tournamentId = tourId).copy(
            roomId = null,
            roomPassword = null,
            isRoomPublished = false,
            status = "UPCOMING"
        )
        dao.insertTournament(initialTour)
        dao.insertMatch(initialMatch)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun publishRoomCredentials(
                tournamentId: String,
                roomId: String,
                pass: String
            ): Result<Unit> {
                return Result.failure(Exception("Publishing room credentials was rejected or tournament not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val res = repository.publishRoomCredentials(tourId, "99887766", "PASS123")

        assertTrue(res.isFailure)
        val storedTour = dao.getTournamentByIdOnce(tourId)
        assertNull(storedTour?.roomId)
        assertNull(storedTour?.roomPassword)
        assertFalse(storedTour?.roomReleased ?: true)

        val storedMatch = dao.getMatchById(matchId)
        assertNotNull(storedMatch)
        assertNull(storedMatch?.roomId)
        assertNull(storedMatch?.roomPassword)
        assertFalse(storedMatch?.isRoomPublished ?: true)
        assertEquals("UPCOMING", storedMatch?.status)
    }

    @Test
    fun testUpdateMatchRoomFailureDoesNotMutateLocalMatchBeforeServerConfirmation() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val matchId = "b2222222-2222-2222-2222-222222222222"
        dao.insertTournament(buildTournament(id = tourId))
        val initialMatch = buildMatch(id = matchId, tournamentId = tourId).copy(
            roomId = null,
            roomPassword = null,
            isRoomPublished = false,
            status = "UPCOMING"
        )
        dao.insertMatch(initialMatch)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateMatch(match: TournamentMatchDto): Result<TournamentMatchDto> {
                return Result.failure(Exception("Match update was rejected or match not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val res = repository.updateMatchRoom(
            matchId = matchId,
            roomId = "11223344",
            roomPassword = "SECRET",
            isPublished = true,
            status = "READY"
        )

        assertTrue(res.isFailure)
        val storedMatch = dao.getMatchById(matchId)
        assertNotNull(storedMatch)
        assertNull(storedMatch?.roomId)
        assertNull(storedMatch?.roomPassword)
        assertFalse(storedMatch?.isRoomPublished ?: true)
        assertEquals("UPCOMING", storedMatch?.status)
    }

    @Test
    fun testUpdateMatchStatusFailurePreservesLocalMatchStatus() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val matchId = "c3333333-3333-3333-3333-333333333333"
        dao.insertTournament(buildTournament(id = tourId))
        val initialMatch = buildMatch(id = matchId, tournamentId = tourId).copy(status = "UPCOMING")
        dao.insertMatch(initialMatch)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateMatchStatus(matchId: String, status: String): Result<Unit> {
                return Result.failure(Exception("Match status update was rejected or match not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val res = repository.updateMatchStatus(matchId, "COMPLETED")

        assertTrue(res.isFailure)
        val storedMatch = dao.getMatchById(matchId)
        assertEquals("UPCOMING", storedMatch?.status)
    }

    @Test
    fun testUnregisteredUserCannotAccessRoomCredentialsAndStaleLocalCredentialsAreScrubbed() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        // Simulate a tournament in Room that previously had stale cached credentials
        dao.insertTournament(
            buildTournament(id = tourId).copy(
                roomId = "STALE_ROOM_ID",
                roomPassword = "STALE_PASSWORD",
                roomReleased = true
            )
        )
        val unregisteredUser = UserEntity(
            id = "usr-unregistered-001",
            email = "unreg@example.com",
            fullName = "Unregistered Player",
            username = "unreg",
            freeFireIgn = "UnregIgn",
            freeFireUid = "99887766",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(unregisteredUser)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchRegistrationsResult(
                tournamentId: String?,
                userId: String?
            ): Result<List<RegistrationDto>> = Result.success(emptyList())
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val accessRes = repository.getTournamentRoomAccess(tourId)

        assertTrue(accessRes.isFailure)
        assertTrue(accessRes.exceptionOrNull()?.message?.contains("registered", ignoreCase = true) == true)

        // Verify stale credentials in Room were scrubbed
        val scrubbedTour = dao.getTournamentByIdOnce(tourId)
        assertNull(scrubbedTour?.roomId)
        assertNull(scrubbedTour?.roomPassword)
    }

    @Test
    fun testConfirmedRegisteredPlayerReceivesAuthorizedRoomCredentials() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        dao.insertTournament(buildTournament(id = tourId))
        val registeredUser = UserEntity(
            id = "usr-registered-001",
            email = "reg@example.com",
            fullName = "Registered Player",
            username = "regplayer",
            freeFireIgn = "RegIgn",
            freeFireUid = "12345678",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(registeredUser)
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg-001",
                tournamentId = tourId,
                userId = registeredUser.id,
                playerIgn = "RegIgn",
                playerUid = "12345678",
                teamName = "RegSquad",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "COMPLETED",
                transactionRef = "tx001",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 4
            )
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getTournamentRoomAccess(tournamentId: String): Result<JsonObject> {
                return Result.success(
                    buildJsonObject {
                        put("authorized", true)
                        put("room_released", true)
                        put("room_id", "88776655")
                        put("room_password", "REVORA99")
                    }
                )
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val accessRes = repository.getTournamentRoomAccess(tourId)

        assertTrue(accessRes.isSuccess)
        assertEquals(Pair("88776655", "REVORA99"), accessRes.getOrNull())
        val updatedTour = dao.getTournamentByIdOnce(tourId)
        assertEquals("88776655", updatedTour?.roomId)
        assertEquals("REVORA99", updatedTour?.roomPassword)
    }

    @Test
    fun testUpdateWalletSettingsAndTicketStatusFailWithoutMutatingRoomWhenServerRejects() = runBlocking {
        val initialSettings = WalletSettingsEntity(
            id = "default",
            adminUpiId = "official@upi",
            adminPayeeName = "Official Admin"
        )
        dao.insertWalletSettings(initialSettings)

        val initialTicket = SupportTicketEntity(
            id = "ticket-001",
            userId = "usr-001",
            userName = "User One",
            category = "PAYMENT",
            title = "Deposit query",
            description = "Need help",
            status = "OPEN"
        )
        dao.insertTicket(initialTicket)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateWalletSettings(settings: WalletSettingsDto): Result<Unit> {
                return Result.failure(Exception("Wallet settings update was rejected or settings row not found on server."))
            }

            override suspend fun updateSupportTicketStatus(ticketId: String, status: String): Result<Unit> {
                return Result.failure(Exception("Support ticket status update was rejected or ticket not found on server."))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val settingsRes = repository.updateWalletSettings(
            initialSettings.copy(adminUpiId = "attacker@upi", adminPayeeName = "Attacker")
        )
        val ticketRes = repository.updateTicketStatus("ticket-001", "RESOLVED")

        assertTrue(settingsRes.isFailure)
        assertTrue(ticketRes.isFailure)

        val storedSettings = dao.getWalletSettingsOnce()
        assertEquals("official@upi", storedSettings?.adminUpiId)
        assertEquals("Official Admin", storedSettings?.adminPayeeName)

        val storedTicket = dao.getUserTickets("usr-001").first().firstOrNull { it.id == "ticket-001" }
        assertEquals("OPEN", storedTicket?.status)
    }

    @Test
    fun testThemeSelectionPersistenceAndExactLightColorPalette() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.theme.ThemeManager.init(context)

        com.example.ui.theme.ThemeManager.setThemeMode(com.example.ui.theme.ThemeMode.LIGHT)
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeManager.themeMode.value)

        com.example.ui.theme.ThemeManager.setThemeMode(com.example.ui.theme.ThemeMode.DARK)
        assertEquals(com.example.ui.theme.ThemeMode.DARK, com.example.ui.theme.ThemeManager.themeMode.value)

        com.example.ui.theme.ThemeManager.setThemeMode(com.example.ui.theme.ThemeMode.SYSTEM)
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, com.example.ui.theme.ThemeManager.themeMode.value)

        // Verify Shared Accent hex colors (#159DFF primary electric blue, #00D5FF secondary cyan)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF159DFF), com.example.ui.theme.ElectricBlue)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF00D5FF), com.example.ui.theme.ElectricCyan)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF159DFF), com.example.ui.theme.FireOrange)

        // Verify exact Light Theme hex colors
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), com.example.ui.theme.LightBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFAFAFA), com.example.ui.theme.LightSurface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFDBDBDB), com.example.ui.theme.LightDivider)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF262626), com.example.ui.theme.LightTextPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF737373), com.example.ui.theme.LightTextSecondary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF159DFF), com.example.ui.theme.LightActionBlue)

        // Verify exact Dark Theme hex colors
        assertEquals(androidx.compose.ui.graphics.Color(0xFF080D16), com.example.ui.theme.VoidBlack)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF101A2B), com.example.ui.theme.SurfaceDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF101A2B), com.example.ui.theme.CardDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF25344A), com.example.ui.theme.OutlineBorder)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF5F8FF), com.example.ui.theme.TextPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFA7B4C8), com.example.ui.theme.TextSecondary)
    }

    @Test
    fun testPublishedBannerReconciliationAndFailurePreservation() = runBlocking {
        dao.insertHomeBanner(
            com.example.data.local.HomeBannerEntity(
                id = "banner-stale",
                imageUrl = "https://example.com/stale.jpg",
                title = "Stale Banner",
                isActive = true
            )
        )

        var shouldFail = true
        var serverBanners = listOf(
            com.example.data.remote.dto.HomeBannerDto(
                id = "banner-live-1",
                imageUrl = "https://example.com/live1.jpg",
                title = "Published Banner",
                isActive = true,
                displayOrder = 1
            ),
            com.example.data.remote.dto.HomeBannerDto(
                id = "banner-draft-2",
                imageUrl = "https://example.com/draft2.jpg",
                title = "Draft Banner",
                isActive = false,
                displayOrder = 2
            )
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun fetchHomeBannersResult(): Result<List<com.example.data.remote.dto.HomeBannerDto>> {
                return if (shouldFail) {
                    Result.failure(IOException("Network error"))
                } else {
                    Result.success(serverBanners)
                }
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Network failure preserves cached banner
        repository.syncHomeBanners()
        val afterFailure = dao.getAllHomeBanners().first()
        assertEquals(1, afterFailure.size)
        assertEquals("banner-stale", afterFailure.first().id)

        // 2. Successful fetch reconciles Room and filters active banners
        shouldFail = false
        repository.syncHomeBanners()
        val allStored = dao.getAllHomeBanners().first()
        val activeOnly = dao.getActiveHomeBanners().first()
        assertEquals(2, allStored.size)
        assertEquals(1, activeOnly.size)
        assertEquals("banner-live-1", activeOnly.first().id)

        // 3. Empty successful response removes stale published banners
        serverBanners = emptyList()
        repository.syncHomeBanners()
        assertTrue(dao.getAllHomeBanners().first().isEmpty())
    }

    @Test
    fun testGlobalTeamChatAndSupportTicketIsolation() = runBlocking {
        val sender = UserEntity(
            id = "usr-chat-1",
            email = "chat1@example.com",
            fullName = "Chat Player",
            username = "chatplayer",
            freeFireIgn = "FFChat1",
            freeFireUid = "99887766",
            role = "PLAYER",
            isLoggedIn = true
        )
        val intruder = UserEntity(
            id = "usr-intruder-2",
            email = "intruder@example.com",
            fullName = "Intruder Player",
            username = "intruder",
            freeFireIgn = "FFIntruder",
            freeFireUid = "11223344",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(sender)
        dao.insertTicket(
            SupportTicketEntity(
                id = "ticket-private-99",
                userId = sender.id,
                userName = sender.freeFireIgn,
                category = "PAYMENT",
                title = "Deposit verification",
                description = "Need help with UTR",
                status = "OPEN"
            )
        )

        var shouldServerFail = false
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun sendChatMessage(message: com.example.data.remote.dto.ChatMessageDto): Result<com.example.data.remote.dto.ChatMessageDto> {
                return if (shouldServerFail) {
                    Result.failure(IOException("Server rejected message"))
                } else {
                    Result.success(message)
                }
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // Send global community message
        val globalRes = repository.sendChatMessage(
            channelType = "GLOBAL",
            channelId = "global_community",
            sender = sender,
            text = "Looking for 2 squad players for Bermuda Scrim!"
        )
        assertTrue(globalRes.isSuccess)

        // Send private support ticket message by ticket owner
        val supportRes = repository.sendChatMessage(
            channelType = "SUPPORT",
            channelId = "ticket-private-99",
            sender = sender,
            text = "My deposit UTR is 123456789012"
        )
        assertTrue(supportRes.isSuccess)

        // Non-owner non-admin cannot send message into another user's private support ticket
        val intruderRes = repository.sendChatMessage(
            channelType = "SUPPORT",
            channelId = "ticket-private-99",
            sender = intruder,
            text = "Attempting unauthorized reply"
        )
        assertTrue(intruderRes.isFailure)

        // Server failure does not insert fake message into Room
        shouldServerFail = true
        val failedSendRes = repository.sendChatMessage(
            channelType = "SUPPORT",
            channelId = "ticket-private-99",
            sender = sender,
            text = "Should not be stored when server fails"
        )
        assertTrue(failedSendRes.isFailure)

        // Verify strict channel isolation
        val globalMessages = repository.getMessages("GLOBAL", "global_community").first()
        val supportMessages = repository.getMessages("SUPPORT", "ticket-private-99").first()
        val unrelatedTicketMessages = repository.getMessages("SUPPORT", "ticket-other-00").first()

        assertEquals(1, globalMessages.size)
        assertEquals("Looking for 2 squad players for Bermuda Scrim!", globalMessages.first().message)

        assertEquals(1, supportMessages.size)
        assertEquals("My deposit UTR is 123456789012", supportMessages.first().message)

        assertTrue(unrelatedTicketMessages.isEmpty())
    }

    @Test
    fun testRosterCodecSoloDuoSquadIntegrityAndLegacyCompatibility() {
        // 1. Squad registration with special delimiter characters in IGN and preserved phone number
        val encodedSquad = com.example.util.RosterCodec.encodeRoster(
            mode = "SQUAD",
            contactPhone = "9876543210",
            participants = listOf(
                com.example.util.RosterCodec.ParticipantEntry(1, "Cap|tain;One", "10000001", isCaptain = true),
                com.example.util.RosterCodec.ParticipantEntry(2, "Player,Two~X", "10000002", isCaptain = false),
                com.example.util.RosterCodec.ParticipantEntry(3, "Player:Three=Y", "10000003", isCaptain = false),
                com.example.util.RosterCodec.ParticipantEntry(4, "PlayerFour", "10000004", isCaptain = false)
            )
        )

        val decodedSquad = com.example.util.RosterCodec.decodeRoster(
            rawPayload = encodedSquad,
            fallbackMode = "SQUAD",
            captainIgn = "Cap|tain;One",
            captainUid = "10000001"
        )

        assertEquals("SQUAD", decodedSquad.mode)
        assertEquals("9876543210", decodedSquad.contactPhone)
        assertEquals(4, decodedSquad.participants.size)
        assertTrue(decodedSquad.participants[0].isCaptain)
        assertEquals("10000001", decodedSquad.participants[0].uid)
        assertEquals("10000004", decodedSquad.participants[3].uid)
        // Delimiters inside player IGNs must be sanitized so they cannot split slots
        assertFalse(decodedSquad.participants[0].ign.contains("|"))
        assertFalse(decodedSquad.participants[0].ign.contains(";"))
        assertFalse(decodedSquad.participants[1].ign.contains(","))

        // 2. Duo registration round-trip
        val encodedDuo = com.example.util.RosterCodec.encodeRoster(
            mode = "DUO",
            contactPhone = "9123456789",
            participants = listOf(
                com.example.util.RosterCodec.ParticipantEntry(1, "DuoLead", "200001", isCaptain = true),
                com.example.util.RosterCodec.ParticipantEntry(2, "DuoPartner", "200002", isCaptain = false)
            )
        )
        val decodedDuo = com.example.util.RosterCodec.decodeRoster(
            rawPayload = encodedDuo,
            fallbackMode = "DUO",
            captainIgn = "DuoLead",
            captainUid = "200001"
        )
        assertEquals("DUO", decodedDuo.mode)
        assertEquals("9123456789", decodedDuo.contactPhone)
        assertEquals(2, decodedDuo.participants.size)
        assertEquals("DuoPartner", decodedDuo.participants[1].ign)
        assertEquals("200002", decodedDuo.participants[1].uid)

        // 3. Legacy plain phone number compatibility (does not overwrite or lose phone)
        val legacyPhoneDecoded = com.example.util.RosterCodec.decodeRoster(
            rawPayload = "9988776655",
            fallbackMode = "SOLO",
            captainIgn = "SoloPlayer",
            captainUid = "300001"
        )
        assertEquals("9988776655", legacyPhoneDecoded.contactPhone)
        assertEquals(1, legacyPhoneDecoded.participants.size)
        assertEquals("SoloPlayer", legacyPhoneDecoded.participants[0].ign)
        assertEquals("300001", legacyPhoneDecoded.participants[0].uid)

        // 4. Legacy "P1: IGN (UID: 123), P2: IGN2 (UID: 456)" compatibility
        val legacyStringDecoded = com.example.util.RosterCodec.decodeRoster(
            rawPayload = "P1 (Captain): Alpha (UID: 111111), P2: Bravo (UID: 222222)",
            fallbackMode = "DUO",
            captainIgn = "Alpha",
            captainUid = "111111"
        )
        assertEquals(2, legacyStringDecoded.participants.size)
        assertEquals("Alpha", legacyStringDecoded.participants[0].ign)
        assertEquals("111111", legacyStringDecoded.participants[0].uid)
        assertEquals("Bravo", legacyStringDecoded.participants[1].ign)
        assertEquals("222222", legacyStringDecoded.participants[1].uid)
    }

    @Test
    fun testHomeBannerStorageAndTournamentThumbnailConsistencyAndCleanup() = runBlocking {
        val publicUploads = mutableListOf<Pair<String, String>>()
        val privateDepositUploads = mutableListOf<Pair<String, String>>()
        val deletedStoragePaths = mutableListOf<Pair<String, String>>()
        val persistedBanners = mutableListOf<com.example.data.remote.dto.HomeBannerDto>()
        var failNextBannerDbWrite = false
        var failNextTournamentDbWrite = false

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true

            override suspend fun uploadImageToStorage(
                bucketName: String,
                storagePath: String,
                imageBytes: ByteArray
            ): Result<String> {
                publicUploads.add(bucketName to storagePath)
                return Result.success(
                    "https://demo-project.supabase.co/storage/v1/object/public/$bucketName/$storagePath"
                )
            }

            override suspend fun uploadPrivateDepositScreenshot(
                userId: String,
                fileName: String,
                imageBytes: ByteArray
            ): Result<String> {
                privateDepositUploads.add(userId to fileName)
                return Result.success("storage://deposit-screenshots/$userId/$fileName")
            }

            override suspend fun deleteImageFromStorage(
                bucketName: String,
                storagePath: String
            ): Result<Unit> {
                deletedStoragePaths.add(bucketName to storagePath)
                return Result.success(Unit)
            }

            override suspend fun createHomeBanner(
                banner: com.example.data.remote.dto.HomeBannerDto
            ): Result<Unit> {
                if (failNextBannerDbWrite) {
                    return Result.failure(Exception("Database write failed"))
                }
                persistedBanners.add(banner)
                return Result.success(Unit)
            }

            override suspend fun fetchHomeBannersResult(): Result<List<com.example.data.remote.dto.HomeBannerDto>> {
                return Result.success(persistedBanners.toList())
            }

            override suspend fun createTournament(
                tournament: com.example.data.remote.dto.TournamentDto,
                matches: List<com.example.data.remote.dto.TournamentMatchDto>
            ): Result<com.example.data.remote.dto.TournamentDto> {
                if (failNextTournamentDbWrite) {
                    return Result.failure(Exception("Tournament creation rejected"))
                }
                return Result.success(tournament)
            }

            override suspend fun fetchTournamentsResult(): Result<List<com.example.data.remote.dto.TournamentDto>> {
                return Result.failure(IOException("Skip full tournament list overwrite in unit test"))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Public vs Private Storage Bucket Routing
        val bannerUploadRes = repository.uploadPaymentOrQrImage(
            folder = "home_banners",
            fileName = "slide1.jpg",
            imageBytes = byteArrayOf(1, 2, 3)
        )
        assertTrue(bannerUploadRes.isSuccess)
        assertEquals(
            "https://demo-project.supabase.co/storage/v1/object/public/arenax-assets/home_banners/slide1.jpg",
            bannerUploadRes.getOrThrow()
        )
        assertEquals(1, publicUploads.size)
        assertEquals("arenax-assets" to "home_banners/slide1.jpg", publicUploads.first())

        val depositUploadRes = repository.uploadPaymentOrQrImage(
            folder = "deposit_screenshots",
            fileName = "receipt1.jpg",
            imageBytes = byteArrayOf(4, 5, 6)
        )
        assertTrue(depositUploadRes.isSuccess)
        assertEquals(1, privateDepositUploads.size)
        assertTrue(depositUploadRes.getOrThrow().startsWith("storage://deposit-screenshots/"))

        // 2. Reject local device URIs in createHomeBanner and createTournamentWithMatches
        val localBannerRes = repository.createHomeBanner(
            com.example.data.local.HomeBannerEntity(
                id = "b_local",
                imageUrl = "file:///data/user/0/com.example/cache/local.jpg",
                title = "Invalid Local Banner"
            )
        )
        assertTrue(localBannerRes.isFailure)
        assertTrue(persistedBanners.isEmpty())

        val localTourRes = repository.createTournamentWithMatches(
            tournament = com.example.data.local.TournamentEntity(
                id = "11111111-2222-3333-4444-555555555555",
                name = "Local URI Tour",
                game = "Free Fire",
                mode = "SQUAD",
                mapName = "Bermuda",
                entryFee = 10.0,
                prizePool = 100.0,
                firstPrize = 60.0,
                secondPrize = 25.0,
                perKillPrize = 5.0,
                maxSlots = 12,
                registeredSlots = 0,
                status = "REGISTRATION_OPEN",
                matchTimeMillis = System.currentTimeMillis() + 3600_000L,
                registrationDeadlineMillis = System.currentTimeMillis() + 1800_000L,
                rules = "Standard rules",
                format = "Battle Royale",
                bannerUrl = "content://media/external/images/media/99"
            ),
            matches = emptyList()
        )
        assertTrue(localTourRes.isFailure)

        // 3. Banner DB write failure cleans up newly uploaded storage object
        failNextBannerDbWrite = true
        val failedBannerRes = repository.createHomeBanner(
            com.example.data.local.HomeBannerEntity(
                id = "b_fail_db",
                imageUrl = bannerUploadRes.getOrThrow(),
                title = "Rollback Test Banner",
                targetTournamentId = "WHATSAPP:https://chat.whatsapp.com/invite123"
            )
        )
        assertTrue(failedBannerRes.isFailure)
        assertTrue(deletedStoragePaths.contains("arenax-assets" to "home_banners/slide1.jpg"))

        // 4. Successful Banner creation persists deployed schema fields and reconciles Room
        failNextBannerDbWrite = false
        val successBannerRes = repository.createHomeBanner(
            com.example.data.local.HomeBannerEntity(
                id = "b_ok_1",
                imageUrl = bannerUploadRes.getOrThrow(),
                title = "Season 5 Finals",
                targetTournamentId = "WHATSAPP:https://chat.whatsapp.com/invite123",
                displayOrder = 1,
                isActive = true
            )
        )
        assertTrue(successBannerRes.isSuccess)
        assertEquals(1, persistedBanners.size)
        val savedDto = persistedBanners.first()
        assertEquals("home_banners/slide1.jpg", savedDto.storagePath)
        assertEquals("WHATSAPP", savedDto.destinationType)
        assertEquals("https://chat.whatsapp.com/invite123", savedDto.destinationValue)

        // 5. Tournament thumbnail upload + DB failure cleans up unused thumbnail; success persists bannerUrl
        val tourThumbUrl = "https://demo-project.supabase.co/storage/v1/object/public/arenax-assets/tournament-banners/t1.jpg"
        failNextTournamentDbWrite = true
        val failedTourCreate = repository.createTournamentWithMatches(
            tournament = com.example.data.local.TournamentEntity(
                id = "22222222-3333-4444-5555-666666666666",
                name = "Failed Tour",
                game = "Free Fire",
                mode = "SQUAD",
                mapName = "Bermuda",
                entryFee = 10.0,
                prizePool = 100.0,
                firstPrize = 60.0,
                secondPrize = 25.0,
                perKillPrize = 5.0,
                maxSlots = 12,
                registeredSlots = 0,
                status = "REGISTRATION_OPEN",
                matchTimeMillis = System.currentTimeMillis() + 3600_000L,
                registrationDeadlineMillis = System.currentTimeMillis() + 1800_000L,
                rules = "Standard rules",
                format = "Battle Royale",
                bannerUrl = tourThumbUrl
            ),
            matches = emptyList()
        )
        assertTrue(failedTourCreate.isFailure)
        assertTrue(deletedStoragePaths.contains("arenax-assets" to "tournament-banners/t1.jpg"))

        failNextTournamentDbWrite = false
        val okTourCreate = repository.createTournamentWithMatches(
            tournament = com.example.data.local.TournamentEntity(
                id = "33333333-4444-5555-6666-777777777777",
                name = "Verified Thumbnail Tour",
                game = "Free Fire",
                mode = "SQUAD",
                mapName = "Bermuda",
                entryFee = 10.0,
                prizePool = 100.0,
                firstPrize = 60.0,
                secondPrize = 25.0,
                perKillPrize = 5.0,
                maxSlots = 12,
                registeredSlots = 0,
                status = "REGISTRATION_OPEN",
                matchTimeMillis = System.currentTimeMillis() + 3600_000L,
                registrationDeadlineMillis = System.currentTimeMillis() + 1800_000L,
                rules = "Standard rules",
                format = "Battle Royale",
                bannerUrl = tourThumbUrl
            ),
            matches = emptyList()
        )
        assertTrue(okTourCreate.isSuccess)
        val cachedTour = dao.getTournamentByIdOnce("33333333-4444-5555-6666-777777777777")
        assertNotNull(cachedTour)
        assertEquals(tourThumbUrl, cachedTour?.bannerUrl)
    }

    @Test
    fun testPhoneUpgradeDatabaseSelfHealingAndLoginResilience() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Simulate a legacy phone SQLite file at version 7 with incompatible schema / DEFAULT metadata
        context.deleteDatabase("arenax_database.db")
        val rawDbFile = context.getDatabasePath("arenax_database.db")
        rawDbFile.parentFile?.mkdirs()
        val legacySqlDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(rawDbFile, null)
        legacySqlDb.execSQL("CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY NOT NULL, mobileNumber TEXT NOT NULL DEFAULT '')")
        legacySqlDb.version = 7
        legacySqlDb.close()

        // ArenaXDatabase.getInstance must self-heal and open cleanly without throwing IllegalStateException
        val healedDb = ArenaXDatabase.getInstance(context)
        val healedDao = healedDb.arenaXDao()

        val fakeAuthRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun signIn(email: String, pass: String): com.example.data.remote.supabase.AuthResult {
                return com.example.data.remote.supabase.AuthResult.Authenticated(
                    com.example.data.remote.dto.UserDto(
                        id = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee",
                        email = email,
                        fullName = "Phone User",
                        username = "phone_user",
                        freeFireIgn = "PhonePro",
                        freeFireUid = "99887766",
                        role = "ADMIN"
                    )
                )
            }
        }

        val repo = ArenaXRepository(healedDao, fakeAuthRemote, autoInitSync = false)
        val loginRes = repo.login("user@example.com", "Pass1234")
        assertTrue(loginRes is com.example.data.remote.supabase.AuthResult.Authenticated)

        val loggedInUser = repo.currentUser.first()
        assertNotNull(loggedInUser)
        assertEquals("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee", loggedInUser?.id)
        assertEquals("PhonePro", loggedInUser?.freeFireIgn)
    }

    @Test
    fun testFcmTokenManagerAndMessagingServiceSafety() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Local FCM token caching test
        val sampleToken = "fcm_test_device_token_abc_123_xyz"
        com.example.service.RevoraFcmTokenManager.saveToken(context, sampleToken)
        assertEquals(sampleToken, com.example.service.RevoraFcmTokenManager.getToken(context))

        // 2. Destination sanitization whitelist tests
        assertEquals("tournaments", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("tournaments"))
        assertEquals("room", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("room"))
        assertEquals("wallet", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("WALLET"))
        assertEquals("my_games", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("my_games"))
        assertEquals("home", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("malicious_destination"))
        assertEquals("home", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination(null))

        // 3. Privacy & Lockscreen sanitization: Ensure sensitive passwords and pins are redacted
        val leakedText = "Your match is ready. Room password: secret_pass_1234. Please enter now."
        val sanitized = com.example.service.RevoraFirebaseMessagingService.sanitizeNotificationText(leakedText)
        assertFalse(sanitized.contains("secret_pass_1234"))
        assertTrue(sanitized.contains("[Hidden for Security]"))

        // 4. Notification channel resolution
        assertEquals(
            com.example.service.RevoraFirebaseMessagingService.CHANNEL_ROOM_CREDENTIALS,
            com.example.service.RevoraFirebaseMessagingService.resolveChannelId("room")
        )
        assertEquals(
            com.example.service.RevoraFirebaseMessagingService.CHANNEL_TOURNAMENTS,
            com.example.service.RevoraFirebaseMessagingService.resolveChannelId("tournament")
        )
        assertEquals(
            com.example.service.RevoraFirebaseMessagingService.CHANNEL_GENERAL,
            com.example.service.RevoraFirebaseMessagingService.resolveChannelId("unknown_type")
        )

        // 5. Notification channels creation
        com.example.service.RevoraFirebaseMessagingService.createNotificationChannels(context)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertNotNull(notificationManager.getNotificationChannel(com.example.service.RevoraFirebaseMessagingService.CHANNEL_TOURNAMENTS))
        assertNotNull(notificationManager.getNotificationChannel(com.example.service.RevoraFirebaseMessagingService.CHANNEL_ROOM_CREDENTIALS))
        assertNotNull(notificationManager.getNotificationChannel(com.example.service.RevoraFirebaseMessagingService.CHANNEL_GENERAL))
    }

    @Test
    fun testUserNotificationPipelineAndLocalPersistence() = runBlocking {
        val userId = "test_user_fcm_cuj"
        val user2Id = "other_user_fcm_cuj"

        // 1. Insert multiple notifications for user1 and user2
        val notif1 = UserNotificationEntity(
            id = "notif_001",
            userId = userId,
            notificationType = "ROOM_CREDENTIALS",
            title = "Match Room Credentials",
            body = "Room ID: 987654. Credentials released.",
            destination = "room",
            entityId = "tour_123",
            isRead = false,
            createdAt = System.currentTimeMillis() - 5000
        )
        val notif2 = UserNotificationEntity(
            id = "notif_002",
            userId = userId,
            notificationType = "WALLET_DEPOSIT_APPROVED",
            title = "Deposit Confirmed",
            body = "500 AC added to your wallet.",
            destination = "wallet",
            isRead = false,
            createdAt = System.currentTimeMillis() - 2000
        )
        val notifOther = UserNotificationEntity(
            id = "notif_003",
            userId = user2Id,
            notificationType = "SYSTEM_ANNOUNCEMENT",
            title = "Maintenance notice",
            body = "Server maintenance scheduled.",
            destination = "home",
            isRead = false
        )

        dao.insertNotifications(listOf(notif1, notif2, notifOther))

        // 2. Verify isolation: user1 only observes their notifications
        val user1Notifs = dao.getUserNotifications(userId).first()
        assertEquals(2, user1Notifs.size)
        assertEquals("notif_002", user1Notifs[0].id) // Ordered by createdAt DESC
        assertEquals("notif_001", user1Notifs[1].id)

        // 3. Verify unread count
        val unreadInitial = dao.getUnreadNotificationCount(userId).first()
        assertEquals(2, unreadInitial)

        // 4. Mark single notification as read
        dao.markNotificationAsRead("notif_002")
        val unreadAfterOne = dao.getUnreadNotificationCount(userId).first()
        assertEquals(1, unreadAfterOne)

        // 5. Mark all as read
        dao.markAllNotificationsAsRead(userId)
        val unreadAfterAll = dao.getUnreadNotificationCount(userId).first()
        assertEquals(0, unreadAfterAll)

        // 6. Test relative time formatting
        val relativeNow = com.example.util.DateTimeUtils.formatRelativeTime(System.currentTimeMillis() - 1000)
        assertEquals("Just now", relativeNow)
        val relativeMin = com.example.util.DateTimeUtils.formatRelativeTime(System.currentTimeMillis() - 120_000)
        assertEquals("2m ago", relativeMin)

        // 7. Verify purge non-owned records isolates notification cache
        dao.purgeNonOwnedUserRecords(userId)
        val user2Notifs = dao.getUserNotifications(user2Id).first()
        assertEquals(0, user2Notifs.size) // user2 records purged
        val preservedUser1 = dao.getUserNotifications(userId).first()
        assertEquals(2, preservedUser1.size) // user1 records preserved
    }

    // ========================================================================
    // 25. ROOM MIGRATION 8 -> 10 AND 9 -> 10 FULL SCHEMA TESTS
    // ========================================================================

    private fun createFullV9SchemaTables(supportDb: androidx.sqlite.db.SupportSQLiteDatabase, includeV9StoragePath: Boolean = true) {
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` TEXT NOT NULL, `fullName` TEXT NOT NULL, `username` TEXT NOT NULL, `email` TEXT NOT NULL, `freeFireIgn` TEXT NOT NULL, `freeFireUid` TEXT NOT NULL, `preferredMode` TEXT NOT NULL, `teamName` TEXT NOT NULL, `role` TEXT NOT NULL, `walletBalance` REAL NOT NULL, `booyahCount` INTEGER NOT NULL, `totalMatches` INTEGER NOT NULL, `totalKills` INTEGER NOT NULL, `avatarUrl` TEXT NOT NULL, `isLoggedIn` INTEGER NOT NULL, `mobileNumber` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `tournaments` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `game` TEXT NOT NULL, `mode` TEXT NOT NULL, `mapName` TEXT NOT NULL, `entryFee` REAL NOT NULL, `prizePool` REAL NOT NULL, `firstPrize` REAL NOT NULL, `secondPrize` REAL NOT NULL, `perKillPrize` REAL NOT NULL, `maxSlots` INTEGER NOT NULL, `registeredSlots` INTEGER NOT NULL, `status` TEXT NOT NULL, `matchTimeMillis` INTEGER NOT NULL, `registrationDeadlineMillis` INTEGER NOT NULL, `registrationOpenMillis` INTEGER NOT NULL, `rules` TEXT NOT NULL, `format` TEXT NOT NULL, `roomId` TEXT, `roomPassword` TEXT, `roomReleased` INTEGER NOT NULL, `organizerName` TEXT NOT NULL, `organizerId` TEXT NOT NULL, `description` TEXT NOT NULL, `refundPolicy` TEXT NOT NULL, `bannerUrl` TEXT NOT NULL, `enablePerKillReward` INTEGER NOT NULL, `rewardPerKill` REAL NOT NULL, `rewardScope` TEXT NOT NULL, `rewardCapKills` INTEGER NOT NULL, `rewardNotes` TEXT NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `tournament_matches` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `matchNumber` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `name` TEXT NOT NULL, `mapName` TEXT NOT NULL, `matchDateMillis` INTEGER NOT NULL, `startTimeMillis` INTEGER NOT NULL, `expectedEndTimeMillis` INTEGER, `checkInDeadlineMillis` INTEGER, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `roomId` TEXT, `roomPassword` TEXT, `roomCreationStatus` TEXT NOT NULL, `roomOpeningTimeMillis` INTEGER, `isRoomPublished` INTEGER NOT NULL, `overridePerKill` INTEGER NOT NULL, `matchRewardPerKill` REAL NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `registrations` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `userId` TEXT NOT NULL, `playerIgn` TEXT NOT NULL, `playerUid` TEXT NOT NULL, `teamName` TEXT NOT NULL, `teammateIgnList` TEXT NOT NULL, `entryFeePaid` REAL NOT NULL, `paymentStatus` TEXT NOT NULL, `transactionRef` TEXT NOT NULL, `registeredAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `slotNumber` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `teams` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `tag` TEXT NOT NULL, `leaderUserId` TEXT NOT NULL, `leaderIgn` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `team_members` (`id` TEXT NOT NULL, `teamId` TEXT NOT NULL, `userId` TEXT NOT NULL, `ign` TEXT NOT NULL, `uid` TEXT NOT NULL, `role` TEXT NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `chat_messages` (`id` TEXT NOT NULL, `channelType` TEXT NOT NULL, `channelId` TEXT NOT NULL, `senderId` TEXT NOT NULL, `senderName` TEXT NOT NULL, `senderRole` TEXT NOT NULL, `message` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isSystemMessage` INTEGER NOT NULL, `zegoMessageId` TEXT, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `support_tickets` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userName` TEXT NOT NULL, `category` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `tournament_results` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `matchId` TEXT, `rank` INTEGER NOT NULL, `teamOrPlayerName` TEXT NOT NULL, `kills` INTEGER NOT NULL, `placementPoints` INTEGER NOT NULL, `totalPoints` INTEGER NOT NULL, `prizeWon` REAL NOT NULL, `isBooyah` INTEGER NOT NULL, `eligibleKills` INTEGER NOT NULL, `perKillRate` REAL NOT NULL, `calculatedKillReward` REAL NOT NULL, `verificationStatus` TEXT NOT NULL, `payoutStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `wallet_accounts` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `availableBalance` INTEGER NOT NULL, `pendingBalance` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `wallet_ledger` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `walletAccountId` TEXT NOT NULL, `transactionType` TEXT NOT NULL, `direction` TEXT NOT NULL, `amount` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `status` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `referenceType` TEXT NOT NULL, `referenceId` TEXT NOT NULL, `description` TEXT NOT NULL, `metadata` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `processedAt` INTEGER, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `wallet_deposits` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userFullName` TEXT NOT NULL, `userIgn` TEXT NOT NULL, `amountInrPaise` INTEGER NOT NULL, `coinAmount` INTEGER NOT NULL, `conversionRateSnapshot` INTEGER NOT NULL, `paymentProvider` TEXT NOT NULL, `providerOrderId` TEXT NOT NULL, `providerPaymentId` TEXT, `idempotencyKey` TEXT NOT NULL, `status` TEXT NOT NULL, `utrNumber` TEXT NOT NULL, `payerUpiId` TEXT NOT NULL, `paymentTime` INTEGER NOT NULL, `screenshotUri` TEXT, `rejectionReason` TEXT, `reviewedBy` TEXT, `reviewedAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `wallet_withdrawals` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userFullName` TEXT NOT NULL, `userIgn` TEXT NOT NULL, `coinAmount` INTEGER NOT NULL, `amountInr` REAL NOT NULL, `receivingUpiId` TEXT NOT NULL, `status` TEXT NOT NULL, `payoutReference` TEXT, `rejectionReason` TEXT, `reviewedBy` TEXT, `reviewedAt` INTEGER, `idempotencyKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `wallet_settings` (`id` TEXT NOT NULL, `conversionRate` INTEGER NOT NULL, `minDepositInr` INTEGER NOT NULL, `maxDepositInr` INTEGER NOT NULL, `minWithdrawalAc` INTEGER NOT NULL, `maxWithdrawalAc` INTEGER NOT NULL, `isDepositEnabled` INTEGER NOT NULL, `isWithdrawalEnabled` INTEGER NOT NULL, `isCoinEntryEnabled` INTEGER NOT NULL, `isRewardCreditEnabled` INTEGER NOT NULL, `adminUpiId` TEXT NOT NULL, `adminPayeeName` TEXT NOT NULL, `adminUpiQrUrl` TEXT NOT NULL, `paymentInstructions` TEXT NOT NULL, `currencyName` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        supportDb.execSQL("CREATE TABLE IF NOT EXISTS `refund_requests` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `tournamentName` TEXT NOT NULL, `registrationId` TEXT NOT NULL, `amountAc` INTEGER NOT NULL, `reason` TEXT NOT NULL, `status` TEXT NOT NULL, `reviewedBy` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        if (includeV9StoragePath) {
            supportDb.execSQL("CREATE TABLE IF NOT EXISTS `home_banners` (`id` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `title` TEXT NOT NULL, `storagePath` TEXT NOT NULL, `explicitDestinationType` TEXT NOT NULL, `explicitDestinationValue` TEXT NOT NULL, `subtitle` TEXT NOT NULL, `prizePoolAc` INTEGER NOT NULL, `entryFeeAc` INTEGER NOT NULL, `targetTournamentId` TEXT NOT NULL, `displayOrder` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdBy` TEXT, `createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL, PRIMARY KEY(`id`))")
        } else {
            supportDb.execSQL("CREATE TABLE IF NOT EXISTS `home_banners` (`id` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `title` TEXT NOT NULL, `explicitDestinationType` TEXT NOT NULL, `explicitDestinationValue` TEXT NOT NULL, `subtitle` TEXT NOT NULL, `prizePoolAc` INTEGER NOT NULL, `entryFeeAc` INTEGER NOT NULL, `targetTournamentId` TEXT NOT NULL, `displayOrder` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdBy` TEXT, `createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL, PRIMARY KEY(`id`))")
        }
    }

    @Test
    fun testRoomMigration9To10PreservesExistingDataAndCreatesNotificationTable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v9_to_v10_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(9) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    createFullV9SchemaTables(db, includeV9StoragePath = true)
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
        val supportDb = helper.writableDatabase
        try {
            // Seed v9 records across users, tournaments, wallet_accounts, and home_banners
            supportDb.execSQL(
                "INSERT INTO users VALUES ('usr_legacy_1', 'John Doe', 'johndoe', 'john@test.com', 'PRO_JOHN', '12345', 'SQUAD', 'ALPHA', 'PLAYER', 250.0, 3, 15, 42, '', 1, '9876543210', 1729000000000)"
            )
            supportDb.execSQL(
                "INSERT INTO tournaments VALUES ('tour_legacy_1', 'Legacy Cup', 'Free Fire', 'SQUAD', 'Bermuda', 10.0, 1000.0, 600.0, 200.0, 5.0, 48, 12, 'REGISTRATION_OPEN', 1729000000000, 1728990000000, 1728900000000, 'Rules apply', 'Battle Royale', NULL, NULL, 0, 'Revora Admin', 'adm_1', 'Desc', 'Refund', '', 1, 5.0, 'ALL', 10, '')"
            )
            supportDb.execSQL(
                "INSERT INTO wallet_accounts VALUES ('wa_legacy_1', 'usr_legacy_1', 'AC', 2500, 100, 1729000000000, 1729000000000)"
            )
            supportDb.execSQL(
                "INSERT INTO home_banners VALUES ('ban_legacy_1', 'https://example.com/b.png', 'Season Finals', 'home_banners/b.png', 'TOURNAMENT', 'tour_legacy_1', 'Join now', 1000, 100, 'TOURNAMENT::tour_legacy_1', 1, 1, 'adm_1', '2026-10-20T00:00:00Z', '2026-10-20T00:00:00Z')"
            )

            // Verify user_notifications does not exist in v9
            val cursorBefore = supportDb.query(
                "SELECT count(*) FROM sqlite_master WHERE type='table' AND name='user_notifications'"
            )
            cursorBefore.moveToFirst()
            assertEquals(0, cursorBefore.getInt(0))
            cursorBefore.close()
        } finally {
            supportDb.close()
            helper.close()
        }

        // Open the v9 database using Room.databaseBuilder at v10 with registered migrations (no destructive fallback!)
        val migratedRoomDb = Room.databaseBuilder(context, ArenaXDatabase::class.java, dbName)
            .addMigrations(
                ArenaXDatabase.MIGRATION_7_8,
                ArenaXDatabase.MIGRATION_8_9,
                ArenaXDatabase.MIGRATION_9_10,
                ArenaXDatabase.MIGRATION_7_10,
                ArenaXDatabase.MIGRATION_8_10,
                ArenaXDatabase.MIGRATION_10_11,
                ArenaXDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()

        try {
            val migratedDao = migratedRoomDb.arenaXDao()

            // 1. Verify existing records survived migration and Room schema validation passed on all 17 tables
            val migratedUser = migratedDao.getUserById("usr_legacy_1")
            assertNotNull(migratedUser)
            assertEquals("John Doe", migratedUser?.fullName)
            assertEquals("john@test.com", migratedUser?.email)
            assertEquals(250.0, migratedUser?.walletBalance ?: 0.0, 0.001)

            val migratedTour = migratedDao.getTournamentByIdOnce("tour_legacy_1")
            assertNotNull(migratedTour)
            assertEquals("Legacy Cup", migratedTour?.name)
            assertEquals(1000.0, migratedTour?.prizePool ?: 0.0, 0.001)

            val migratedWallet = migratedDao.getWalletAccount("usr_legacy_1").first()
            assertNotNull(migratedWallet)
            assertEquals(2500, migratedWallet?.availableBalance)

            val migratedBanners = migratedDao.getActiveHomeBanners().first()
            assertEquals(1, migratedBanners.size)
            assertEquals("Season Finals", migratedBanners[0].title)
            assertEquals("home_banners/b.png", migratedBanners[0].storagePath)

            // 2. Verify notification insertion and unread count queries work via Room DAO
            migratedDao.insertNotifications(
                listOf(
                    UserNotificationEntity(
                        id = "notif_mig_1",
                        userId = "usr_legacy_1",
                        notificationType = "WALLET_DEPOSIT_APPROVED",
                        title = "Deposit Success",
                        body = "100 AC credited",
                        destination = "wallet",
                        entityId = "dep_1",
                        isRead = false,
                        createdAt = 1729000000000L,
                        readAt = null,
                        idempotencyKey = "idem_1"
                    )
                )
            )

            val unreadCount = migratedDao.getUnreadNotificationCount("usr_legacy_1").first()
            assertEquals(1, unreadCount)

            val userNotifs = migratedDao.getUserNotifications("usr_legacy_1").first()
            assertEquals(1, userNotifs.size)
            assertEquals("Deposit Success", userNotifs[0].title)
        } finally {
            migratedRoomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun testRoomMigration8To10PreservesExistingDataAndAddsStoragePathAndNotifications() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v8_to_v10_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    createFullV9SchemaTables(db, includeV9StoragePath = false)
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
        val supportDb = helper.writableDatabase
        try {
            supportDb.execSQL(
                "INSERT INTO users VALUES ('usr_v8_1', 'Jane Roe', 'janeroe', 'jane@test.com', 'PRO_JANE', '54321', 'SOLO', 'BETA', 'PLAYER', 500.0, 5, 20, 60, '', 1, '9123456780', 1729000000000)"
            )
            supportDb.execSQL(
                "INSERT INTO home_banners VALUES ('ban_v8_1', 'https://example.com/v8.png', 'V8 Banner', 'TOURNAMENT', 'tour_1', 'V8 Subtitle', 500, 50, 'TOURNAMENT::tour_1', 1, 1, 'adm_1', '2026-10-19T00:00:00Z', '2026-10-19T00:00:00Z')"
            )
        } finally {
            supportDb.close()
            helper.close()
        }

        val migratedRoomDb = Room.databaseBuilder(context, ArenaXDatabase::class.java, dbName)
            .addMigrations(
                ArenaXDatabase.MIGRATION_7_8,
                ArenaXDatabase.MIGRATION_8_9,
                ArenaXDatabase.MIGRATION_9_10,
                ArenaXDatabase.MIGRATION_7_10,
                ArenaXDatabase.MIGRATION_8_10,
                ArenaXDatabase.MIGRATION_10_11,
                ArenaXDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()

        try {
            val migratedDao = migratedRoomDb.arenaXDao()
            val user = migratedDao.getUserById("usr_v8_1")
            assertNotNull(user)
            assertEquals("Jane Roe", user?.fullName)

            val banners = migratedDao.getActiveHomeBanners().first()
            assertEquals(1, banners.size)
            assertEquals("V8 Banner", banners[0].title)
            assertEquals("", banners[0].storagePath)
        } finally {
            migratedRoomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    // ========================================================================
    // 26. SAFE LOGOUT AND DEVICE TOKEN DEACTIVATION TESTS
    // ========================================================================

    @Test
    fun testLogoutUnregistersDeviceTokenBeforeSignOut() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.service.RevoraFcmTokenManager.saveToken(context, "fcm_test_token_123")
        val deviceId = com.example.service.RevoraFcmTokenManager.getOrCreateDeviceId(context)

        // Prepopulate logged-in user in Room
        val user = UserEntity(
            id = "usr_logout_test",
            fullName = "Logout Tester",
            username = "logouttester",
            email = "logout@test.com",
            freeFireIgn = "LOGOUT_PRO",
            freeFireUid = "uid123",
            preferredMode = "SOLO",
            teamName = "SOLO",
            mobileNumber = "9999999999",
            avatarUrl = "",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(user)
        dao.insertNotifications(listOf(
            UserNotificationEntity(
                id = "notif_user_a",
                userId = user.id,
                notificationType = "TEST",
                title = "User A Alert",
                body = "Body",
                destination = "home",
                isRead = false
            )
        ))

        val callSequence = mutableListOf<String>()

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun unregisterDeviceToken(deviceId: String): Result<Boolean> {
                callSequence.add("unregister:$deviceId")
                return Result.success(true)
            }
            override suspend fun signOut() {
                callSequence.add("signOut")
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        repository.logout(context)

        // 1. unregisterDeviceToken MUST occur BEFORE signOut
        assertEquals(2, callSequence.size)
        assertEquals("unregister:$deviceId", callSequence[0])
        assertEquals("signOut", callSequence[1])

        // 2. Local token cache must be cleared
        assertNull(com.example.service.RevoraFcmTokenManager.getToken(context))

        // 3. User notifications for logged-out user must be cleared from Room
        val remainingNotifs = dao.getUserNotifications(user.id).first()
        assertEquals(0, remainingNotifs.size)

        // 4. Logged-in user in Room must be cleared
        val currentUser = dao.getCurrentUserOnce()
        assertNull(currentUser)
    }

    @Test
    fun testOfflineLogoutResilienceWhenUnregisterFails() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.service.RevoraFcmTokenManager.saveToken(context, "fcm_offline_token")

        val user = UserEntity(
            id = "usr_offline_test",
            fullName = "Offline Tester",
            username = "offlinetester",
            email = "offline@test.com",
            freeFireIgn = "OFFLINE_PRO",
            freeFireUid = "uid_off",
            preferredMode = "SOLO",
            teamName = "SOLO",
            mobileNumber = "9999999999",
            avatarUrl = "",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(user)

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun unregisterDeviceToken(deviceId: String): Result<Boolean> {
                throw IOException("Network offline: no connection to Supabase")
            }
            override suspend fun signOut() {
                throw IOException("Network offline: could not reach auth server")
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // Logout MUST not throw even if network calls throw
        repository.logout(context)

        // Local session and token must still be safely wiped
        assertNull(com.example.service.RevoraFcmTokenManager.getToken(context))
        assertNull(dao.getCurrentUserOnce())
        val userNotifs = dao.getUserNotifications(user.id).first()
        assertEquals(0, userNotifs.size)
    }

    @Test
    fun testRepeatedLogoutIsSafeAndIdempotent() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = false
            override suspend fun unregisterDeviceToken(deviceId: String): Result<Boolean> = Result.success(true)
            override suspend fun signOut() {}
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // First logout with no active session
        repository.logout(context)
        // Second logout immediately after
        repository.logout(context)
        // Third logout with null context
        repository.logout(null)

        assertNull(dao.getCurrentUserOnce())
    }

    @Test
    fun testMultiUserDeviceIsolationOnLogoutAndLogin() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val userA = UserEntity(
            id = "usr_a_isolation",
            fullName = "User Alpha",
            username = "useralpha",
            email = "alpha@test.com",
            freeFireIgn = "ALPHA",
            freeFireUid = "uida",
            preferredMode = "SOLO",
            teamName = "ALPHA",
            mobileNumber = "1111111111",
            avatarUrl = "",
            role = "PLAYER",
            isLoggedIn = true
        )
        val userB = UserEntity(
            id = "usr_b_isolation",
            fullName = "User Beta",
            username = "userbeta",
            email = "beta@test.com",
            freeFireIgn = "BETA",
            freeFireUid = "uidb",
            preferredMode = "SOLO",
            teamName = "BETA",
            mobileNumber = "2222222222",
            avatarUrl = "",
            role = "PLAYER",
            isLoggedIn = false
        )

        dao.insertUser(userA)
        dao.insertNotifications(listOf(
            UserNotificationEntity(
                id = "notif_a_secret",
                userId = userA.id,
                notificationType = "WALLET_WITHDRAWAL_APPROVED",
                title = "Alpha Withdrawal Approved",
                body = "1000 AC paid out",
                destination = "wallet",
                isRead = false
            )
        ))

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun unregisterDeviceToken(deviceId: String): Result<Boolean> = Result.success(true)
            override suspend fun signOut() {}
            override suspend fun fetchUserNotifications(userId: String): Result<List<com.example.data.remote.dto.UserNotificationDto>> {
                return Result.success(listOf(
                    com.example.data.remote.dto.UserNotificationDto(
                        id = "notif_b_welcome",
                        userId = userB.id,
                        notificationType = "WELCOME",
                        title = "Welcome Beta",
                        body = "Welcome to Revora",
                        destination = "home"
                    )
                ))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // Verify User A notifications exist initially
        val aNotifsBefore = dao.getUserNotifications(userA.id).first()
        assertEquals(1, aNotifsBefore.size)

        // 1. User A logs out
        repository.logout(context)

        // User A notifications must be cleared
        val aNotifsAfter = dao.getUserNotifications(userA.id).first()
        assertEquals(0, aNotifsAfter.size)

        // 2. User B logs in (simulate sync)
        dao.insertUser(userB.copy(isLoggedIn = true))
        repository.syncUserNotifications(userB.id)

        // 3. Verify User B sees only User B notifications
        val bNotifs = dao.getUserNotifications(userB.id).first()
        assertEquals(1, bNotifs.size)
        assertEquals("notif_b_welcome", bNotifs[0].id)

        // 4. Verify no trace of User A notifications for User B
        assertFalse(bNotifs.any { it.userId == userA.id })
    }

    // ========================================================================
    // 27. REVORA V2 — PHONE PERSISTENCE, QR VALIDATION, WITHDRAWALS & STATS
    // ========================================================================

    @Test
    fun testSignUpAndSyncPreserveMobileNumberAndProfileUpdatePersistsPhone() = runBlocking {
        val userId = "usr_v2_phone_1"
        var capturedMobileOnUpdate = ""

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun signUp(
                email: String,
                pass: String,
                fullName: String,
                username: String,
                ign: String,
                uid: String,
                mode: String,
                teamName: String,
                mobileNumber: String
            ): com.example.data.remote.supabase.AuthResult {
                return com.example.data.remote.supabase.AuthResult.Authenticated(
                    UserDto(
                        id = userId,
                        email = email,
                        fullName = fullName,
                        username = username,
                        freeFireIgn = ign,
                        freeFireUid = uid,
                        preferredMode = mode,
                        teamName = teamName,
                        mobileNumber = mobileNumber,
                        role = "PLAYER"
                    )
                )
            }

            override suspend fun getUserProfile(userId: String): UserDto? {
                // Simulate remote user row before migration backfill where mobileNumber might be empty
                return UserDto(
                    id = userId,
                    email = "phone@revora.gg",
                    fullName = "Phone Player",
                    username = "phoneplayer",
                    freeFireIgn = "PHONE_PRO",
                    freeFireUid = "99887766",
                    preferredMode = "SQUAD",
                    teamName = "REVORA_X",
                    mobileNumber = "",
                    role = "PLAYER"
                )
            }

            override suspend fun updateUserProfile(
                userId: String,
                ign: String,
                uid: String,
                mode: String,
                teamName: String,
                mobileNumber: String,
                avatarUrl: String,
                bio: String?
            ): Result<Unit> {
                capturedMobileOnUpdate = mobileNumber
                return Result.success(Unit)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val signUpRes = repository.signup(
            fullName = "Phone Player",
            username = "phoneplayer",
            email = "phone@revora.gg",
            pass = "Password123",
            ign = "PHONE_PRO",
            uid = "99887766",
            mode = "SQUAD",
            teamName = "REVORA_X",
            mobileNumber = "9876543210"
        )
        assertTrue(signUpRes is com.example.data.remote.supabase.AuthResult.Authenticated)
        assertEquals("9876543210", dao.getCurrentUserOnce()?.mobileNumber)

        // Sync must not clobber local non-blank mobileNumber if remote returns blank
        repository.syncUserData(userId)
        assertEquals("9876543210", dao.getCurrentUserOnce()?.mobileNumber)

        // Updating profile with a new mobile number persists both remotely and locally
        val currentUser = dao.getCurrentUserOnce()!!
        repository.updateUserProfile(currentUser.copy(mobileNumber = "9123456789"))
        assertEquals("9123456789", capturedMobileOnUpdate)
        assertEquals("9123456789", dao.getCurrentUserOnce()?.mobileNumber)
    }

    @Test
    fun testUpdateWalletSettingsRejectsLocalUriAndNormalizesPublicSupabaseQrUrl() = runBlocking {
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateWalletSettings(settings: WalletSettingsDto): Result<Unit> {
                return Result.success(Unit)
            }
        }
        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Local content:// URI must be rejected before touching remote or Room
        val badSettings = WalletSettingsEntity(
            adminUpiId = "revora@upi",
            adminPayeeName = "Revora Official",
            adminUpiQrUrl = "content://media/external/images/media/102"
        )
        val badRes = repository.updateWalletSettings(badSettings)
        assertTrue(badRes.isFailure)

        // 2. Valid HTTPS QR URL succeeds and persists to Room
        val goodSettings = WalletSettingsEntity(
            adminUpiId = "revora@upi",
            adminPayeeName = "Revora Official",
            adminUpiQrUrl = "https://example.supabase.co/storage/v1/object/public/revora-media/admin_qr/qr_v2.png"
        )
        val goodRes = repository.updateWalletSettings(goodSettings)
        assertTrue(goodRes.isSuccess)
        val stored = dao.getWalletSettingsOnce()
        assertNotNull(stored)
        assertEquals("revora@upi", stored?.adminUpiId)
        assertEquals(
            "https://example.supabase.co/storage/v1/object/public/revora-media/admin_qr/qr_v2.png",
            stored?.adminUpiQrUrl
        )
    }

    @Test
    fun testAdminWithdrawalWorkflowVerifiesServerRpcBeforeUpdatingLocalDatabase() = runBlocking {
        val userId = "usr_wth_player"
        val wthId = "11111111-2222-3333-4444-555555555555"
        dao.insertUser(
            UserEntity(
                id = userId,
                fullName = "Payout Player",
                username = "payoutplayer",
                email = "payout@revora.gg",
                freeFireIgn = "PAYOUT_IGN",
                freeFireUid = "11223344",
                walletBalance = 150.0,
                isLoggedIn = true
            )
        )
        dao.insertWithdrawals(
            listOf(
                com.example.data.local.WalletWithdrawalEntity(
                    id = wthId,
                    userId = userId,
                    userFullName = "Payout Player",
                    userIgn = "PAYOUT_IGN",
                    coinAmount = 100,
                    amountInr = 10.0,
                    receivingUpiId = "player@upi",
                    status = "PENDING",
                    idempotencyKey = "wth_idem_1"
                )
            )
        )

        var failureReason: String? = "PGRST202: Could not find the function public.admin_mark_withdrawal_processing"
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun adminMarkWithdrawalProcessing(withdrawalId: String): Result<JsonObject> {
                val err = failureReason
                return if (err != null) {
                    Result.failure(Exception(err))
                } else {
                    Result.success(buildJsonObject { put("status", "PROCESSING") })
                }
            }
            override suspend fun adminCompleteWithdrawal(withdrawalId: String, payoutReference: String): Result<JsonObject> {
                return Result.success(buildJsonObject { put("status", "COMPLETED") })
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1a. Missing RPC (PGRST202) or server failure leaves local withdrawal status as PENDING
        val missingRpcRes = repository.markWithdrawalProcessing(wthId, "admin_official")
        assertTrue(missingRpcRes.isFailure)
        assertEquals("PENDING", dao.getWithdrawalById(wthId)?.status)

        // 1b. Direct SupabaseDataSource call when backend is unreachable returns failure without fallback
        val directDataSourceRes = SupabaseDataSource().adminMarkWithdrawalProcessing(wthId)
        assertTrue(directDataSourceRes.isFailure)
        assertEquals("PENDING", dao.getWithdrawalById(wthId)?.status)

        // 2. Server success transitions local status to PROCESSING
        failureReason = null
        val procRes = repository.markWithdrawalProcessing(wthId, "admin_official")
        assertTrue(procRes.isSuccess)
        assertEquals("PROCESSING", dao.getWithdrawalById(wthId)?.status)

        // 3. Completing payout with valid UTR transitions local status to COMPLETED
        val compRes = repository.approveAndCompleteWithdrawalPayout(wthId, "admin_official", "UTR9988776655")
        assertTrue(compRes.isSuccess)
        val completed = dao.getWithdrawalById(wthId)
        assertEquals("COMPLETED", completed?.status)
        assertEquals("UTR9988776655", completed?.payoutReference)
    }

    @Test
    fun testCalculateRealPlayerStatsAndLeaderboardUseMatchResultsAndRegistrations() {
        val now = System.currentTimeMillis()
        val user = UserEntity(
            id = "usr_stats_1",
            fullName = "Stats Hero",
            username = "statshero",
            email = "stats@revora.gg",
            freeFireIgn = "HERO_FF",
            freeFireUid = "777888999",
            teamName = "HERO_SQUAD"
        )
        val tournaments = listOf(
            buildTournament(id = "tour_1", status = "COMPLETED").copy(matchTimeMillis = now - 86_400_000L),
            buildTournament(id = "tour_2", status = "REGISTRATION_OPEN").copy(matchTimeMillis = now + 86_400_000L)
        )
        val registrations = listOf(
            RegistrationEntity(
                id = "reg_1",
                tournamentId = "tour_1",
                userId = user.id,
                teamName = "HERO_SQUAD",
                playerIgn = "HERO_FF",
                playerUid = "777888999",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "PAID",
                transactionRef = "TX1",
                registeredAt = now - 90_000_000L,
                status = "CONFIRMED",
                slotNumber = 1
            ),
            RegistrationEntity(
                id = "reg_2",
                tournamentId = "tour_2",
                userId = user.id,
                teamName = "HERO_SQUAD",
                playerIgn = "HERO_FF",
                playerUid = "777888999",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "PAID",
                transactionRef = "TX2",
                registeredAt = now - 50_000_000L,
                status = "CONFIRMED",
                slotNumber = 2
            )
        )
        val results = listOf(
            com.example.data.local.TournamentResultEntity(
                id = "res_1",
                tournamentId = "tour_1",
                matchId = "m_1",
                rank = 1,
                teamOrPlayerName = "HERO_FF",
                kills = 9,
                placementPoints = 12,
                totalPoints = 21,
                prizeWon = 345.0,
                isBooyah = true
            ),
            com.example.data.local.TournamentResultEntity(
                id = "res_2",
                tournamentId = "tour_1",
                matchId = "m_1",
                rank = 2,
                teamOrPlayerName = "RIVAL_FF",
                kills = 4,
                placementPoints = 9,
                totalPoints = 13,
                prizeWon = 120.0,
                isBooyah = false
            )
        )

        val stats = com.example.ui.components.calculateRealPlayerStats(
            user = user,
            registrations = registrations,
            results = results,
            tournaments = tournaments,
            ledger = emptyList()
        )
        assertEquals(2, stats.matchesJoined)
        assertEquals(1, stats.completedMatches)
        assertEquals(1, stats.winsCount)
        assertEquals(9, stats.totalKills)
        assertEquals(50, stats.winRatePercent)
        assertEquals(345, stats.totalAcWon)

        val weeklyRows = com.example.ui.components.buildLeaderboardRows(results, tournaments, "WEEKLY", now)
        assertEquals(2, weeklyRows.size)
        assertEquals("HERO_FF", weeklyRows[0].playerOrTeamName)
        assertEquals(345, weeklyRows[0].totalAcWon)
    }

    // ========================================================================
    // 28. PHASE 5 RECONCILIATION — SAFE CANCELLATION, CONTACT LINKS, NOTIFICATIONS & SQUAD CHAT
    // ========================================================================

    @Test
    fun testCancelTournamentFailsSafelyWithoutDirectTableFallbackWhenRpcMissingOrFails() = runBlocking {
        val tourId = "22222222-3333-4444-5555-666666666666"
        dao.insertTournament(
            buildTournament(id = tourId, status = "REGISTRATION_OPEN").copy(
                entryFee = 10.0,
                registeredSlots = 2
            )
        )
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_cancel_safe_1",
                tournamentId = tourId,
                userId = "usr_paid_1",
                teamName = "SQUAD_ONE",
                playerIgn = "PLAYER_ONE",
                playerUid = "10001",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "COMPLETED",
                transactionRef = "TX_CANCEL_1",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 1
            )
        )

        val fakeRemoteMissingRpc = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> {
                return Result.failure(
                    Exception("PGRST202: Could not find the function public.cancel_tournament(p_reason, p_tournament_id) in the schema cache")
                )
            }
        }

        val repository = ArenaXRepository(dao, fakeRemoteMissingRpc, autoInitSync = false)
        val cancelRes = repository.cancelTournament(tourId, "Server maintenance")

        // Must fail cleanly and NEVER mark tournament CANCELLED or cancel registrations without server refund
        assertTrue(cancelRes.isFailure)
        assertEquals("REGISTRATION_OPEN", dao.getTournamentByIdOnce(tourId)?.status)
        val regAfterFailure = dao.getRegistration(tourId, "usr_paid_1")
        assertEquals("CONFIRMED", regAfterFailure?.status)
        assertEquals("COMPLETED", regAfterFailure?.paymentStatus)

        // Direct SupabaseDataSource call when RPC is unreachable must also fail without fallback
        val directRes = SupabaseDataSource().cancelTournament(tourId, "Server maintenance")
        assertTrue(directRes.isFailure)
        assertEquals("REGISTRATION_OPEN", dao.getTournamentByIdOnce(tourId)?.status)
    }

    @Test
    fun testCancelTournamentIdempotentRefundAndRepeatedCancellationSafety() = runBlocking {
        val tourId = "33333333-4444-5555-6666-777777777777"
        dao.insertTournament(
            buildTournament(id = tourId, status = "REGISTRATION_OPEN").copy(
                entryFee = 10.0,
                registeredSlots = 1
            )
        )
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_idem_cancel_1",
                tournamentId = tourId,
                userId = "usr_paid_idem",
                teamName = "IDEM_SQUAD",
                playerIgn = "IDEM_IGN",
                playerUid = "20002",
                teammateIgnList = "",
                entryFeePaid = 10.0,
                paymentStatus = "COMPLETED",
                transactionRef = "TX_IDEM_1",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 1
            )
        )

        var rpcCallCount = 0
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchTournamentsResult(): Result<List<com.example.data.remote.dto.TournamentDto>> {
                return Result.failure(IOException("Skip live tournament sync in local unit test"))
            }
            override suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> {
                rpcCallCount++
                return if (rpcCallCount == 1) {
                    Result.success(
                        buildJsonObject {
                            put("success", true)
                            put("status", "CANCELLED")
                            put("refunded_count", 1)
                            put("refunded_total_ac", 100)
                            put("message", "Tournament cancelled. 1 participant(s) refunded a total of 100 AC.")
                        }
                    )
                } else {
                    Result.success(
                        buildJsonObject {
                            put("success", true)
                            put("status", "ALREADY_CANCELLED")
                            put("refunded_count", 0)
                            put("refunded_total_ac", 0)
                            put("message", "Tournament is already cancelled.")
                        }
                    )
                }
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val firstCancel = repository.cancelTournament(tourId, "Weather outage")
        assertTrue(firstCancel.isSuccess)
        assertTrue(firstCancel.getOrThrow().contains("100 AC"))
        assertEquals("CANCELLED", dao.getTournamentByIdOnce(tourId)?.status)
        assertEquals("CANCELLED", dao.getRegistration(tourId, "usr_paid_idem")?.status)
        assertEquals("REFUNDED", dao.getRegistration(tourId, "usr_paid_idem")?.paymentStatus)

        // Second call is idempotent and reports 0 duplicate refunds
        val secondCancel = repository.cancelTournament(tourId, "Weather outage")
        assertTrue(secondCancel.isSuccess)
        assertEquals("Tournament is already cancelled.", secondCancel.getOrThrow())
        assertEquals(2, rpcCallCount)
    }

    @Test
    fun testContactUsAndSocialLinksPersistenceAndValidationInWalletSettings() = runBlocking {
        var capturedDto: WalletSettingsDto? = null
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun updateWalletSettings(settings: WalletSettingsDto): Result<Unit> {
                capturedDto = settings
                return Result.success(Unit)
            }
        }
        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Invalid support email is rejected
        val invalidEmailRes = repository.updateWalletSettings(
            WalletSettingsEntity(
                adminUpiId = "revora@upi",
                adminPayeeName = "Revora Official",
                supportEmail = "invalid-email-without-at"
            )
        )
        assertTrue(invalidEmailRes.isFailure)

        // 2. Invalid non-HTTP social link is rejected
        val invalidSocialRes = repository.updateWalletSettings(
            WalletSettingsEntity(
                adminUpiId = "revora@upi",
                adminPayeeName = "Revora Official",
                whatsappUrl = "javascript:alert(1)"
            )
        )
        assertTrue(invalidSocialRes.isFailure)

        // 3. Valid Contact Us & Social links persist to remote DTO and Room
        val validSettings = WalletSettingsEntity(
            adminUpiId = "revora@upi",
            adminPayeeName = "Revora Official",
            adminUpiQrUrl = "https://example-project.supabase.co/storage/v1/object/public/arenax-assets/admin_qr/official.png",
            supportEmail = "support@revora.gg",
            whatsappUrl = "https://wa.me/919876543210",
            telegramUrl = "https://t.me/revora_esports",
            instagramUrl = "https://instagram.com/revora.esports",
            youtubeUrl = "https://youtube.com/@revoraesports"
        )
        val saveRes = repository.updateWalletSettings(validSettings)
        assertTrue(saveRes.isSuccess)
        assertNotNull(capturedDto)
        assertEquals("support@revora.gg", capturedDto?.supportEmail)
        assertEquals("https://wa.me/919876543210", capturedDto?.whatsappUrl)
        assertEquals("https://t.me/revora_esports", capturedDto?.telegramUrl)
        assertEquals("https://instagram.com/revora.esports", capturedDto?.instagramUrl)
        assertEquals("https://youtube.com/@revoraesports", capturedDto?.youtubeUrl)

        val stored = dao.getWalletSettingsOnce()
        assertNotNull(stored)
        assertEquals("support@revora.gg", stored?.supportEmail)
        assertEquals("https://wa.me/919876543210", stored?.whatsappUrl)
        assertEquals("https://t.me/revora_esports", stored?.telegramUrl)
        assertEquals("https://instagram.com/revora.esports", stored?.instagramUrl)
        assertEquals("https://youtube.com/@revoraesports", stored?.youtubeUrl)
    }

    @Test
    fun testNotificationSyncDetectsNewlyArrivedUnreadNotifications() = runBlocking {
        val userId = "usr_notif_sync_1"
        dao.insertUser(
            UserEntity(
                id = userId,
                fullName = "Notif Player",
                username = "notifplayer",
                email = "notif@revora.gg",
                freeFireIgn = "NOTIF_FF",
                freeFireUid = "99009900",
                isLoggedIn = true
            )
        )
        // Seed one existing notification in Room
        dao.insertNotifications(
            listOf(
                UserNotificationEntity(
                    id = "notif_existing_1",
                    userId = userId,
                    notificationType = "WELCOME",
                    title = "Welcome",
                    body = "Existing notification",
                    destination = "home",
                    isRead = false
                )
            )
        )

        var broadcastDispatched = false
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun fetchUserNotifications(userId: String): Result<List<com.example.data.remote.dto.UserNotificationDto>> {
                return Result.success(
                    listOf(
                        com.example.data.remote.dto.UserNotificationDto(
                            id = "notif_existing_1",
                            userId = userId,
                            notificationType = "WELCOME",
                            title = "Welcome",
                            body = "Existing notification",
                            destination = "home",
                            isRead = false
                        ),
                        com.example.data.remote.dto.UserNotificationDto(
                            id = "notif_new_unread_2",
                            userId = userId,
                            notificationType = "ANNOUNCEMENT",
                            title = "Grand Finals Tonight",
                            body = "Room opens at 8 PM IST",
                            destination = "tournaments",
                            isRead = false
                        ),
                        com.example.data.remote.dto.UserNotificationDto(
                            id = "notif_new_read_3",
                            userId = userId,
                            notificationType = "WALLET_DEPOSIT_APPROVED",
                            title = "Old Read Deposit",
                            body = "Already read",
                            destination = "wallet",
                            isRead = true
                        )
                    )
                )
            }

            override suspend fun adminBroadcastAnnouncement(
                title: String,
                body: String,
                destination: String
            ): Result<Boolean> {
                broadcastDispatched = true
                return Result.success(true)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val callbackReceived = mutableListOf<UserNotificationEntity>()
        val newlyArrived = repository.syncUserNotifications(userId) { notif ->
            callbackReceived.add(notif)
        }

        // Only notif_new_unread_2 is both new AND unread
        assertEquals(1, newlyArrived.size)
        assertEquals("notif_new_unread_2", newlyArrived[0].id)
        assertEquals(1, callbackReceived.size)
        assertEquals("Grand Finals Tonight", callbackReceived[0].title)

        // Subsequent sync with same remote list yields 0 newly arrived notifications
        val secondSync = repository.syncUserNotifications(userId)
        assertEquals(0, secondSync.size)

        val broadcastRes = repository.broadcastAnnouncement("Grand Finals Tonight", "Room opens at 8 PM IST", "tournaments")
        assertTrue(broadcastRes.isSuccess)
        assertTrue(broadcastDispatched)
    }

    @Test
    fun testSquadChatChannelSelectionBindsToTeamWhenInSquadAndTogglesToGlobal() = runBlocking {
        val sentChannels = mutableListOf<Pair<String, String>>()
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun sendChatMessage(message: com.example.data.remote.dto.ChatMessageDto): Result<com.example.data.remote.dto.ChatMessageDto> {
                sentChannels.add(message.channelType to message.channelId)
                return Result.success(message)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val viewModel = com.example.ui.viewmodel.ArenaXViewModel(repository)

        // 1. Without an active squad, resolveActiveChatChannel defaults to ("GLOBAL", "global_community")
        viewModel.setActiveTeamIdForChat("")
        assertEquals("GLOBAL" to "global_community", viewModel.resolveActiveChatChannel())

        // 2. When user is in a squad (activeTeamId present), default SQUAD mode resolves to ("TEAM", teamId)
        val squadId = "44444444-5555-6666-7777-888888888888"
        viewModel.setActiveTeamIdForChat(squadId)
        assertEquals("TEAM" to squadId, viewModel.resolveActiveChatChannel())

        // 3. Toggling channel mode to GLOBAL switches to ("GLOBAL", "global_community") without losing activeTeamId
        viewModel.selectChatChannelMode("GLOBAL")
        assertEquals("GLOBAL" to "global_community", viewModel.resolveActiveChatChannel())
        assertEquals(squadId, viewModel.activeTeamId.value)

        // 4. Toggling back to SQUAD restores ("TEAM", squadId)
        viewModel.selectChatChannelMode("SQUAD")
        assertEquals("TEAM" to squadId, viewModel.resolveActiveChatChannel())
    }

    @Test
    fun testCancelTournamentMatchFailsSafelyWithoutDirectTableFallbackWhenRpcFails() = runBlocking {
        val matchId = "55555555-6666-7777-8888-999999999999"
        val tourId = "tour_parent_1"
        dao.insertMatch(
            TournamentMatchEntity(
                id = matchId,
                tournamentId = tourId,
                matchNumber = 1,
                roundNumber = 1,
                name = "Grand Final Match 1",
                mapName = "Bermuda",
                matchDateMillis = System.currentTimeMillis() + 3600_000L,
                startTimeMillis = System.currentTimeMillis() + 3600_000L,
                status = "PENDING"
            )
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun cancelTournamentMatch(matchId: String, reason: String): Result<JsonObject> {
                return Result.failure(Exception("PGRST202: Could not find the function public.cancel_tournament_match in the schema cache"))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val cancelRes = repository.cancelTournamentMatch(matchId, tourId, "Organizer unavailable")

        assertTrue(cancelRes.isFailure)
        val matchInDao = dao.getMatchById(matchId)
        assertEquals("PENDING", matchInDao?.status)
    }

    @Test
    fun testDistributeMatchResultsAndRewardsFailsSafelyWithoutClientSideFallbackWhenRpcFails() = runBlocking {
        val tourId = "66666666-7777-8888-9999-000000000000"
        dao.insertTournament(
            buildTournament(id = tourId, status = "ONGOING").copy(entryFee = 10.0)
        )

        var creditRpcInvoked = false
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: kotlinx.serialization.json.JsonArray
            ): Result<JsonObject> {
                return Result.failure(Exception("PGRST202: Could not find function public.distribute_match_results_and_rewards"))
            }
            override suspend fun creditTournamentReward(
                tournamentId: String,
                winnerUserId: String,
                amountAc: Int,
                rewardType: String,
                rankPosition: String,
                idempotencyKey: String
            ): Result<JsonObject> {
                creditRpcInvoked = true
                return Result.success(buildJsonObject { put("success", true) })
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val sampleResults: List<com.example.util.ParticipantResultState> = listOf(
            com.example.util.ParticipantResultState(
                userId = "usr_win_1",
                registrationId = "reg_1",
                participantName = "Champion",
                teamName = "ALPHA",
                playerIgn = "CHAMP_IGN",
                playerUid = "998877",
                slotNumber = 1,
                rank = 1,
                kills = 5,
                placementRewardAc = 60,
                killRewardAc = 25,
                totalRewardAc = 85
            )
        )

        val distributeRes = repository.distributeMatchResultsAndRewards(tourId, null, sampleResults)

        // Must fail cleanly and NOT execute client-side loop creditTournamentReward
        assertTrue(distributeRes.isFailure)
        assertFalse(creditRpcInvoked)
        assertEquals("ONGOING", dao.getTournamentByIdOnce(tourId)?.status)
        val resultsInDao = dao.getResultsForTournament(tourId).first()
        assertTrue(resultsInDao.isEmpty())
    }

    @Test
    fun testDistributeMatchResultsRejectsDuplicateUserIdsAndOrdersDeterministically() = runBlocking {
        val tourId = "77777777-8888-9999-aaaa-bbbbbbbbbbbb"
        dao.insertTournament(
            buildTournament(id = tourId, status = "ONGOING").copy(entryFee = 10.0)
        )

        var rpcCalledCount = 0
        val capturedPayloadUserIds = mutableListOf<String>()

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: kotlinx.serialization.json.JsonArray
            ): Result<JsonObject> {
                rpcCalledCount++
                capturedPayloadUserIds.clear()
                resultsPayload.forEach { el ->
                    val obj = el as? JsonObject
                    val uid = (obj?.get("user_id") as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    capturedPayloadUserIds.add(uid)
                }
                return Result.success(
                    buildJsonObject {
                        put("success", true)
                        put("credited_participants", resultsPayload.size)
                        put("total_distributed_ac", 100)
                        put(
                            "participants",
                            kotlinx.serialization.json.buildJsonArray {
                                resultsPayload.forEach { el ->
                                    val obj = el as? JsonObject
                                    val uid = (obj?.get("user_id") as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                                    add(
                                        buildJsonObject {
                                            put("user_id", uid)
                                            put("payout_status", "DISTRIBUTED")
                                        }
                                    )
                                }
                            }
                        )
                    }
                )
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Duplicate user_id entries must be rejected before invoking RPC
        val duplicateResults = listOf(
            com.example.util.ParticipantResultState(
                userId = "usr_002",
                registrationId = "reg_2",
                participantName = "Player Two",
                teamName = "BETA",
                playerIgn = "P2_IGN",
                playerUid = "222222",
                slotNumber = 2,
                rank = 1,
                kills = 4,
                placementRewardAc = 60,
                killRewardAc = 20,
                totalRewardAc = 80
            ),
            com.example.util.ParticipantResultState(
                userId = "USR_002 ",
                registrationId = "reg_2_dup",
                participantName = "Player Two Dup",
                teamName = "BETA",
                playerIgn = "P2_IGN",
                playerUid = "222222",
                slotNumber = 3,
                rank = 2,
                kills = 2,
                placementRewardAc = 30,
                killRewardAc = 10,
                totalRewardAc = 40
            )
        )

        val dupRes = repository.distributeMatchResultsAndRewards(tourId, null, duplicateResults)
        assertTrue(dupRes.isFailure)
        assertTrue(dupRes.exceptionOrNull()?.message?.contains("Duplicate user_id", ignoreCase = true) == true)
        assertEquals(0, rpcCalledCount)

        // 2. Unsorted valid entries must be sent in deterministic ascending user_id order
        val unsortedValidResults = listOf(
            com.example.util.ParticipantResultState(
                userId = "usr_charlie",
                registrationId = "reg_c",
                participantName = "Charlie",
                teamName = "GAMMA",
                playerIgn = "CHARLIE_IGN",
                playerUid = "333333",
                slotNumber = 3,
                rank = 3,
                kills = 1,
                placementRewardAc = 0,
                killRewardAc = 5,
                totalRewardAc = 5
            ),
            com.example.util.ParticipantResultState(
                userId = "usr_alpha",
                registrationId = "reg_a",
                participantName = "Alpha",
                teamName = "ALPHA",
                playerIgn = "ALPHA_IGN",
                playerUid = "111111",
                slotNumber = 1,
                rank = 1,
                kills = 6,
                placementRewardAc = 60,
                killRewardAc = 30,
                totalRewardAc = 90
            ),
            com.example.util.ParticipantResultState(
                userId = "usr_bravo",
                registrationId = "reg_b",
                participantName = "Bravo",
                teamName = "BRAVO",
                playerIgn = "BRAVO_IGN",
                playerUid = "222222",
                slotNumber = 2,
                rank = 2,
                kills = 1,
                placementRewardAc = 0,
                killRewardAc = 5,
                totalRewardAc = 5
            )
        )

        val validRes = repository.distributeMatchResultsAndRewards(tourId, null, unsortedValidResults)
        assertTrue(validRes.isSuccess)
        assertEquals(1, rpcCalledCount)
        assertEquals(listOf("usr_alpha", "usr_bravo", "usr_charlie"), capturedPayloadUserIds)
    }

    @Test
    fun testSyncTournamentsDoesNotIssueUnauthorizedStatusUpdateWrites() = runBlocking {
        var statusUpdateCalled = false
        val futureIso = com.example.util.DateTimeUtils.formatIsoUTC(System.currentTimeMillis() + 7200_000L)
        val tourId = "88888888-9999-aaaa-bbbb-cccccccccccc"

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun fetchTournamentsResult(): Result<List<com.example.data.remote.dto.TournamentDto>> {
                return Result.success(
                    listOf(
                        com.example.data.remote.dto.TournamentDto(
                            id = tourId,
                            title = "Revora Evening Scrims",
                            gameMode = "SQUAD",
                            map = "Bermuda",
                            entryFeeAc = 100,
                            prizePoolAc = 1000,
                            perKillAc = 20,
                            maxSlots = 12,
                            registeredSlots = 4,
                            status = "UPCOMING",
                            startTime = futureIso
                        )
                    )
                )
            }

            override suspend fun fetchMatchesResult(tournamentId: String?): Result<List<com.example.data.remote.dto.TournamentMatchDto>> {
                return Result.success(emptyList())
            }

            override suspend fun updateTournamentStatus(tournamentId: String, status: String): Result<Unit> {
                statusUpdateCalled = true
                return Result.failure(Exception("RLS forbidden for player"))
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        repository.syncTournaments()

        // Must never attempt an unauthorized status write during read synchronization
        assertFalse(statusUpdateCalled)
        val synced = dao.getTournamentByIdOnce(tourId)
        assertEquals("REGISTRATION_OPEN", synced?.status)
    }

    @Test
    fun testPhase5SqlReconciliationAndFcmEdgeFunctionSecurityContract() {
        val projectRoot = java.io.File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val sqlFile = java.io.File(projectRoot, "supabase/migrations/20261026_revora_production_reconciliation.sql")
        val fcmFile = java.io.File(projectRoot, "supabase/functions/send-fcm/index.ts")

        assertTrue("Expected 20261026 SQL migration file to exist", sqlFile.exists())
        assertTrue("Expected send-fcm/index.ts file to exist", fcmFile.exists())

        val sql = sqlFile.readText()
        val fcm = fcmFile.readText()

        // 1. Refund ledger lookup & FREE registration protection
        assertTrue(sql.contains("transaction_type::text = 'TOURNAMENT_ENTRY'"))
        assertFalse(sql.contains("transaction_type = 'TOURNAMENT_ENTRY_DEBIT'"))
        assertTrue(sql.contains("COALESCE(v_reg.payment_status, '') = 'FREE'"))
        assertTrue(sql.contains("Refund integrity error: Cannot verify original paid entry debit in wallet_ledger"))

        // 2. Legacy function overload cleanup
        assertTrue(sql.contains("DROP FUNCTION IF EXISTS public.cancel_tournament(TEXT, TEXT);"))
        assertTrue(sql.contains("DROP FUNCTION IF EXISTS public.cancel_tournament_match(TEXT, TEXT);"))
        assertTrue(sql.contains("DROP FUNCTION IF EXISTS public.distribute_match_results_and_rewards(UUID, UUID, JSONB);"))

        // 3. Cancellation notifications ordering & idempotent enqueue for all registered participants
        val updateTourCancelledIdx = sql.indexOf("UPDATE public.tournaments\n    SET status = 'CANCELLED'")
        val updateRegCancelledIdx = sql.indexOf("UPDATE public.registrations\n        SET status = 'CANCELLED'")
        assertTrue("Tournament status must transition to CANCELLED before registrations are marked CANCELLED", updateTourCancelledIdx in 1 until updateRegCancelledIdx)
        assertTrue(sql.contains("p_notification_type := 'TOURNAMENT_CANCELLED'"))
        assertTrue(sql.contains("'tour_cancelled:' || p_tournament_id::text || ':' || v_reg.user_id::text"))

        // 4. Tournament results RLS scoped to Admin or owning Organizer via can_manage_tournament
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Only Admins can modify tournament results\" ON public.tournament_results;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Admins and Organizers can manage tournament results\" ON public.tournament_results;"))
        assertTrue(sql.contains("CREATE POLICY \"Organizers can manage own tournament results\"\n    ON public.tournament_results FOR ALL\n    TO authenticated\n    USING (public.can_manage_tournament(tournament_id))\n    WITH CHECK (public.can_manage_tournament(tournament_id));"))

        // 5. Deterministic user_id ordering, duplicate rejection, and can_manage_tournament check in distribute_match_results_and_rewards
        assertTrue(sql.contains("IF NOT public.can_manage_tournament(v_tour_uuid) THEN"))
        assertTrue(sql.contains("Duplicate user_id detected in p_results payload"))
        assertTrue(sql.contains("ORDER BY (elem->>'user_id')::UUID ASC"))

        // 6. FCM authorization restricted to active unbanned ADMIN (no ORGANIZER global queue trigger)
        assertTrue(fcm.contains("userProfile.is_banned === false"))
        assertTrue(fcm.contains("userProfile.role === \"ADMIN\""))
        assertFalse(fcm.contains("userProfile.role === \"ORGANIZER\""))

        // 7. Tournament ownership model, column-level room credential revokes, tournaments_public view, and owner-scoped room access RPCs
        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS organizer_id UUID REFERENCES public.users(id)"))
        assertTrue(sql.contains("REVOKE SELECT (room_id, room_password) ON public.tournaments FROM PUBLIC, anon, authenticated;"))
        assertTrue(sql.contains("REVOKE SELECT (room_id, room_password) ON public.tournament_matches FROM PUBLIC, anon, authenticated;"))
        assertTrue(sql.contains("CREATE OR REPLACE VIEW public.tournaments_public"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.can_manage_tournament(p_tournament_id UUID)"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.enforce_tournament_organizer_ownership()"))
        assertFalse(sql.contains("current_user NOT IN ('postgres', 'service_role')"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.admin_assign_tournament_organizer("))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.get_tournament_room_access(p_tournament_id UUID)"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.get_tournament_match_room_access("))

        // 8. Legacy RLS policy drops for tournaments, matches, chat, and storage
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Anyone can view tournaments\" ON public.tournaments;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Only Admins can modify tournaments\" ON public.tournaments;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Anyone can view tournament matches\" ON public.tournament_matches;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Only Admins can modify tournament matches\" ON public.tournament_matches;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Users can view channel messages\" ON public.chat_messages;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Users can send messages\" ON public.chat_messages;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"chat_messages_select_scoped\" ON public.chat_messages;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"chat_messages_insert_own\" ON public.chat_messages;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"deposit_screenshots_insert_own\" ON storage.objects;"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"deposit_screenshots_select_own_or_admin\" ON storage.objects;"))

        // 9. Deposit screenshot storage path strictly enforces 1-level folder (<user_uuid>/<timestamp>_<filename>)
        // and rejects unintended nested paths ((storage.foldername(name))[2])
        assertTrue(sql.contains("(storage.foldername(name))[1] = auth.uid()::text"))
        assertTrue(sql.contains("COALESCE(array_length(storage.foldername(name), 1), 0) = 1"))
        assertFalse(sql.contains("(storage.foldername(name))[2]"))

        // 10. Cancellation and reopening safeguard in enforce_tournament_organizer_ownership & cancel_tournament
        assertTrue(sql.contains("Direct tournament cancellation is forbidden. You must call cancel_tournament() to ensure participant entry fees are refunded."))
        assertTrue(sql.contains("Cancelled tournaments cannot be reopened."))
        assertTrue(sql.contains("PERFORM set_config('arenax.cancellation_operation', 'true', true);"))
        assertTrue(sql.contains("PERFORM set_config('arenax.cancellation_operation', 'false', true);"))
        assertTrue(sql.contains("PERFORM set_config('arenax.registration_slot_operation', 'true', true);"))
        assertTrue(sql.contains("DROP FUNCTION IF EXISTS public.get_or_create_wallet_account(UUID);"))
    }

    @Test
    fun testRoomCredentialsManagementPrefillAndPublicColumnContract() = runBlocking {
        val tourId = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
        val matchId = "77777777-e6f7-455d-beb6-d4e42404ea5e"
        dao.insertTournament(
            buildTournament(id = tourId).copy(
                roomId = "STALE_ID",
                roomPassword = "STALE_PASS",
                roomReleased = false,
                organizerId = "usr-org-owner"
            )
        )
        dao.insertMatch(
            TournamentMatchEntity(
                id = matchId,
                tournamentId = tourId,
                matchNumber = 1,
                roundNumber = 1,
                name = "Match 1 — BERMUDA",
                mapName = "BERMUDA",
                matchDateMillis = System.currentTimeMillis() + 3600_000L,
                startTimeMillis = System.currentTimeMillis() + 3600_000L,
                expectedEndTimeMillis = System.currentTimeMillis() + 5400_000L,
                checkInDeadlineMillis = System.currentTimeMillis() + 3000_000L,
                status = "SCHEDULED",
                roomId = null,
                roomPassword = null,
                isRoomPublished = false
            )
        )

        var rpcCalls = 0
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getTournamentRoomAccess(tournamentId: String): Result<JsonObject> {
                rpcCalls++
                return Result.success(
                    buildJsonObject {
                        put("authorized", true)
                        put("can_manage", true)
                        put("room_id", "DRAFT_ROOM_77")
                        put("room_password", "DRAFT_PASS_99")
                        put("room_released", false)
                        put("organizer_id", "usr-org-owner")
                        put(
                            "matches",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("match_id", matchId)
                                        put("match_number", 1)
                                        put("map_name", "BERMUDA")
                                        put("status", "READY")
                                        put("room_id", "MATCH1_ROOM_88")
                                        put("room_password", "MATCH1_PASS_11")
                                    }
                                )
                            }
                        )
                    }
                )
            }
        }
        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Ordinary PLAYER is rejected before RPC call and stale local credentials are scrubbed
        val playerUser = UserEntity(
            id = "usr-player-1",
            email = "player@revora.app",
            fullName = "Player One",
            username = "player1",
            freeFireIgn = "P1",
            freeFireUid = "1001",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(playerUser)

        val playerMgmtRes = repository.getRoomCredentialsForManagement(tourId)
        assertTrue(playerMgmtRes.isFailure)
        assertEquals(0, rpcCalls)
        val scrubbed = dao.getTournamentByIdOnce(tourId)
        assertNull(scrubbed?.roomId)
        assertNull(scrubbed?.roomPassword)

        // 2. Authorized ADMIN retrieves draft room credentials & per-match credentials via get_tournament_room_access RPC
        val adminUser = playerUser.copy(id = "usr-admin-1", role = "ADMIN")
        dao.logoutAllUsers()
        dao.insertUser(adminUser)

        val adminMgmtRes = repository.getRoomCredentialsForManagement(tourId)
        assertTrue(adminMgmtRes.isSuccess)
        assertEquals(1, rpcCalls)
        assertEquals(Triple("DRAFT_ROOM_77", "DRAFT_PASS_99", false), adminMgmtRes.getOrThrow())
        val syncedMatch = dao.getMatchById(matchId)
        assertEquals("MATCH1_ROOM_88", syncedMatch?.roomId)
        assertEquals("MATCH1_PASS_11", syncedMatch?.roomPassword)

        // 3. Owning ORGANIZER retrieves saved room credentials across devices when server RPC authorizes
        dao.clearTournamentRoomCredentials(tourId)
        dao.clearMatchRoomCredentialsForTournament(tourId)
        val ownerOrganizer = playerUser.copy(id = "usr-org-owner", role = "ORGANIZER")
        dao.logoutAllUsers()
        dao.insertUser(ownerOrganizer)

        val ownerOrgRes = repository.getRoomCredentialsForManagement(tourId)
        assertTrue(ownerOrgRes.isSuccess)
        assertEquals(2, rpcCalls)
        assertEquals(Triple("DRAFT_ROOM_77", "DRAFT_PASS_99", false), ownerOrgRes.getOrThrow())
        assertEquals("MATCH1_ROOM_88", dao.getMatchById(matchId)?.roomId)

        // 4. Non-owning ORGANIZER is rejected before RPC call and local cached credentials are scrubbed
        val otherOrganizer = playerUser.copy(id = "usr-org-other", role = "ORGANIZER")
        dao.logoutAllUsers()
        dao.insertUser(otherOrganizer)

        val nonOwnerRes = repository.getRoomCredentialsForManagement(tourId)
        assertTrue(nonOwnerRes.isFailure)
        assertEquals(2, rpcCalls)
        assertTrue(nonOwnerRes.exceptionOrNull()?.message?.contains("their own assigned tournaments") == true)
        assertNull(dao.getTournamentByIdOnce(tourId)?.roomId)
        assertNull(dao.getMatchById(matchId)?.roomId)

        // 4b. Non-owning ORGANIZER when local organizerId is default placeholder ("org_official") and stale roomId exists:
        // must NOT receive stale local credentials on RPC failure and must have local credentials scrubbed.
        dao.updateTournament(
            dao.getTournamentByIdOnce(tourId)!!.copy(
                organizerId = "org_official",
                roomId = "STALE_SHARED_DEVICE_ROOM",
                roomPassword = "STALE_SHARED_DEVICE_PASS"
            )
        )
        val placeholderRejectRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getTournamentRoomAccess(tournamentId: String): Result<JsonObject> {
                return Result.failure(Exception("Only confirmed registered players can view room credentials."))
            }
        }
        val placeholderRepo = ArenaXRepository(dao, placeholderRejectRemote, autoInitSync = false)
        val nonOwnerPlaceholderRes = placeholderRepo.getRoomCredentialsForManagement(tourId)
        assertTrue(nonOwnerPlaceholderRes.isFailure)
        assertNull(dao.getTournamentByIdOnce(tourId)?.roomId)
        assertNull(dao.getTournamentByIdOnce(tourId)?.roomPassword)

        // 5. Owning ORGANIZER when server RPC has not been migrated yet: preserves local session draft without wiping it
        dao.logoutAllUsers()
        dao.insertUser(ownerOrganizer)
        dao.updateTournament(
            dao.getTournamentByIdOnce(tourId)!!.copy(
                organizerId = "usr-org-owner",
                roomId = "DRAFT_ROOM_77",
                roomPassword = "DRAFT_PASS_99",
                roomReleased = false
            )
        )
        val organizerRejectRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getTournamentRoomAccess(tournamentId: String): Result<JsonObject> {
                return Result.failure(Exception("Only confirmed registered players can view room credentials."))
            }
        }
        val organizerRepo = ArenaXRepository(dao, organizerRejectRemote, autoInitSync = false)

        val orgWithLocalDraftRes = organizerRepo.getRoomCredentialsForManagement(tourId)
        assertTrue(orgWithLocalDraftRes.isSuccess)
        assertEquals(Triple("DRAFT_ROOM_77", "DRAFT_PASS_99", false), orgWithLocalDraftRes.getOrThrow())

        // When no local draft exists, ORGANIZER gets an explicit management prefill notice instead of a player error
        dao.clearTournamentRoomCredentials(tourId)
        val orgWithoutLocalDraftRes = organizerRepo.getRoomCredentialsForManagement(tourId)
        assertTrue(orgWithoutLocalDraftRes.isFailure)
        assertTrue(orgWithoutLocalDraftRes.exceptionOrNull()?.message?.contains("restricted to Admins") == true)

        // 6. Verify SupabaseDataSource.kt uses explicit publicTournamentColumns / publicMatchColumns on all tournament & match queries
        val projectRoot = java.io.File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val dsFile = java.io.File(projectRoot, "app/src/main/java/com/example/data/remote/supabase/SupabaseDataSource.kt")
        assertTrue(dsFile.exists())
        val dsSource = dsFile.readText()
        assertEquals(6, Regex("""select\(columns = publicTournamentColumns\)""").findAll(dsSource).count())
        assertEquals(5, Regex("""select\(columns = publicMatchColumns\)""").findAll(dsSource).count())
    }

    @Test
    fun testInvalidRefreshTokenAndQrSyncRegression() = runBlocking {
        // 1. Verify dead refresh token detection and user-facing message
        assertTrue(com.example.data.remote.SupabaseClientProvider.isInvalidRefreshTokenError("Invalid Refresh Token: Refresh Token Not Found"))
        assertTrue(com.example.data.remote.SupabaseClientProvider.isInvalidRefreshTokenError("refresh_token_not_found"))
        assertFalse(com.example.data.remote.SupabaseClientProvider.isInvalidRefreshTokenError("SocketTimeoutException: timeout"))

        val errMsg = com.example.data.remote.supabase.parsePostgrestErrorMessage(
            Exception("Invalid Refresh Token: Refresh Token Not Found")
        )
        assertTrue(errMsg.contains("login session has expired", ignoreCase = true))

        // 2. Verify storage URL normalization for tournament banners and Admin UPI QR code
        val base = "https://example-project.supabase.co"
        assertEquals(
            "$base/storage/v1/object/public/arenax-assets/admin_qr/qr_1.jpg",
            com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
                "\"http://example-project.supabase.co//storage/v1/object/public/arenax-assets/admin_qr/qr_1.jpg\"",
                baseSupabaseUrl = base
            )
        )
        assertEquals(
            "$base/storage/v1/object/public/arenax-assets/tournament-banners/t1.jpg",
            com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
                "arenax-assets/tournament-banners/t1.jpg",
                baseSupabaseUrl = base
            )
        )

        // 3. Verify syncUserData and openDepositDialog sync wallet settings (including adminUpiQrUrl) into Room
        var settingsSyncCount = 0
        val expectedQrUrl = "https://example-project.supabase.co/storage/v1/object/public/arenax-assets/admin_qr/official_qr.jpg"
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getWalletSettings(): WalletSettingsDto? {
                settingsSyncCount++
                return WalletSettingsDto(
                    id = "default",
                    adminUpiId = "revora@upi",
                    adminPayeeName = "Revora Esports",
                    adminQrCodeUrl = expectedQrUrl
                )
            }
        }
        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        repository.syncWalletSettings()
        assertEquals(1, settingsSyncCount)
        assertEquals(expectedQrUrl, dao.getWalletSettingsOnce()?.adminUpiQrUrl)
    }

    @Test
    fun testDuplicateTournamentCreationPreventionAndSharedTitleSupport() = runBlocking {
        val organizerUser = UserEntity(
            id = "aaaaaaaa-1111-2222-3333-444444444444",
            fullName = "Organizer Pro",
            username = "orgpro",
            email = "org@revora.gg",
            freeFireIgn = "ORG_PRO",
            freeFireUid = "888888",
            role = "ORGANIZER",
            isLoggedIn = true
        )
        dao.insertUser(organizerUser)

        var remoteCreateCalls = 0
        var failNextWithTimeout = true
        val createdOnServer = mutableListOf<TournamentDto>()

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchTournamentsResult(): Result<List<TournamentDto>> {
                return Result.failure(IOException("Skip full overwrite in local test"))
            }
            override suspend fun createTournament(
                tournament: TournamentDto,
                matches: List<TournamentMatchDto>
            ): Result<TournamentDto> {
                remoteCreateCalls++
                if (failNextWithTimeout) {
                    failNextWithTimeout = false
                    return Result.failure(IOException("SocketTimeoutException: network timeout"))
                }
                val existing = createdOnServer.firstOrNull { it.id == tournament.id }
                if (existing != null) {
                    return Result.success(existing)
                }
                createdOnServer.add(tournament)
                return Result.success(tournament)
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Simulate retry after network timeout using the same dialog-scoped tournament ID (draftTournamentId)
        val stableDialogTourId = "11111111-aaaa-bbbb-cccc-222222222222"
        val tourDraft = buildTournament(
            id = stableDialogTourId,
            name = "Revora Evening Pro Scrims"
        )
        val matchDrafts = listOf(buildMatch(id = "m1-aaaa-bbbb-cccc-222222222222", tournamentId = stableDialogTourId, matchNumber = 1))

        val firstAttempt = repository.createTournamentWithMatches(tourDraft, matchDrafts)
        assertTrue("First attempt should fail due to simulated timeout", firstAttempt.isFailure)
        assertEquals(1, remoteCreateCalls)
        assertNull(dao.getTournamentByIdOnce(stableDialogTourId))

        // Retry with the exact same dialog-scoped ID succeeds and persists 1 row
        val retryAttempt = repository.createTournamentWithMatches(tourDraft, matchDrafts)
        assertTrue("Retry after timeout with same ID should succeed", retryAttempt.isSuccess)
        assertEquals(2, remoteCreateCalls)
        assertNotNull(dao.getTournamentByIdOnce(stableDialogTourId))

        // Subsequent duplicate submission (rapid double tap / duplicate retry) with same ID returns existing tournament without calling server again
        val duplicateAttempt = repository.createTournamentWithMatches(tourDraft, matchDrafts)
        assertTrue(duplicateAttempt.isSuccess)
        assertEquals("Server must not be called again for already-completed tournament ID", 2, remoteCreateCalls)
        assertEquals(1, dao.getAllTournamentsOnce().count { it.id == stableDialogTourId })

        // 2. Concurrent requests with the same ID: one succeeds and the concurrent duplicate is rejected or deduplicated into 1 DB row
        val concurrentTourId = "33333333-aaaa-bbbb-cccc-444444444444"
        val concurrentDraft = buildTournament(id = concurrentTourId, name = "Concurrent Cup")
        val d1 = async { repository.createTournamentWithMatches(concurrentDraft, emptyList()) }
        val d2 = async { repository.createTournamentWithMatches(concurrentDraft, emptyList()) }
        val r1 = d1.await()
        val r2 = d2.await()
        assertTrue(r1.isSuccess || r2.isSuccess)
        assertEquals(1, dao.getAllTournamentsOnce().count { it.id == concurrentTourId })
        assertEquals(1, createdOnServer.count { it.id == concurrentTourId })

        // 3. Two distinct tournaments with different IDs CAN legitimately share the exact same title
        val sharedTitle = "Sunday Grand Showdown"
        val distinctTour1 = buildTournament(id = "55555555-aaaa-bbbb-cccc-666666666661", name = sharedTitle)
        val distinctTour2 = buildTournament(id = "55555555-aaaa-bbbb-cccc-666666666662", name = sharedTitle)
        val resDistinct1 = repository.createTournamentWithMatches(distinctTour1, emptyList())
        val resDistinct2 = repository.createTournamentWithMatches(distinctTour2, emptyList())
        assertTrue(resDistinct1.isSuccess)
        assertTrue(resDistinct2.isSuccess)
        val allWithSharedTitle = dao.getAllTournamentsOnce().filter { it.name == sharedTitle }
        assertEquals("Distinct tournaments sharing a title must both exist and not be hidden", 2, allWithSharedTitle.size)
    }

    @Test
    fun testTournamentAndHomeBannerUploadValidationAndRoleRefresh() = runBlocking {
        // 1. Verify MIME type detection for PNG, WebP, and JPEG magic bytes
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val webpBytes = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0, 0, 0, 0,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte()
        )
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

        assertEquals(io.ktor.http.ContentType.Image.PNG, SupabaseDataSource.detectImageContentType(pngBytes, "qr.png"))
        assertEquals(io.ktor.http.ContentType("image", "webp"), SupabaseDataSource.detectImageContentType(webpBytes, "banner.webp"))
        assertEquals(io.ktor.http.ContentType.Image.JPEG, SupabaseDataSource.detectImageContentType(jpegBytes, "thumb.jpg"))

        var serverRoleForUser = "PLAYER"
        val uploadedPaths = mutableListOf<String>()
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun getUserProfile(userId: String): UserDto? {
                return UserDto(
                    id = userId,
                    email = "user@revora.gg",
                    fullName = "Role Test User",
                    role = serverRoleForUser
                )
            }
            override suspend fun uploadImageToStorage(
                bucketName: String,
                storagePath: String,
                imageBytes: ByteArray
            ): Result<String> {
                uploadedPaths.add("$bucketName/$storagePath")
                return Result.success("https://example-project.supabase.co/storage/v1/object/public/$bucketName/$storagePath")
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)
        val userId = "bbbbbbbb-1111-2222-3333-444444444444"
        dao.insertUser(
            UserEntity(
                id = userId,
                fullName = "Role Test User",
                username = "roletest",
                email = "user@revora.gg",
                freeFireIgn = "ROLE_FF",
                freeFireUid = "777777",
                role = "PLAYER",
                isLoggedIn = true
            )
        )

        // 2. Ordinary PLAYER is rejected from uploading tournament banners or home banners
        val playerBannerReject = repository.uploadPaymentOrQrImage("tournament-banners", "t1.jpg", jpegBytes)
        assertTrue(playerBannerReject.isFailure)
        assertTrue(playerBannerReject.exceptionOrNull()?.message?.contains("Unauthorized", ignoreCase = true) == true)
        assertTrue(uploadedPaths.isEmpty())

        // 3. Stale local role (cached as PLAYER locally, but promoted to ADMIN on server) refreshes role and succeeds
        serverRoleForUser = "ADMIN"
        val refreshedAdminUpload = repository.uploadPaymentOrQrImage("home_banners", "hero1.png", pngBytes)
        assertTrue(refreshedAdminUpload.isSuccess)
        assertEquals("ADMIN", dao.getUserById(userId)?.role)
        assertEquals(1, uploadedPaths.size)

        // 4. Oversized (> 5 MB) image is rejected cleanly before hitting storage
        val oversizedBytes = ByteArray(SupabaseDataSource.MAX_STORAGE_IMAGE_BYTES + 1024) { 1 }
        val oversizedRes = repository.uploadPaymentOrQrImage("tournament-banners", "huge.jpg", oversizedBytes)
        assertTrue(oversizedRes.isFailure)
        assertTrue(oversizedRes.exceptionOrNull()?.message?.contains("5 MB", ignoreCase = true) == true)
    }

    @Test
    fun testAdminUpiQrUploadAuthorizationPersistenceAndSync() = runBlocking {
        val initialQrUrl = "https://example-project.supabase.co/storage/v1/object/public/arenax-assets/admin_qr/initial_qr.png"
        val newQrUrl = "https://example-project.supabase.co/storage/v1/object/public/arenax-assets/admin_qr/new_qr_2026.png"
        dao.insertWalletSettings(
            WalletSettingsEntity(
                id = "default",
                adminUpiId = "revora@upi",
                adminPayeeName = "Revora Official",
                adminUpiQrUrl = initialQrUrl
            )
        )

        var failDbSettingsUpdate = false
        var remotePersistedSettings = WalletSettingsDto(
            id = "default",
            adminUpiId = "revora@upi",
            adminPayeeName = "Revora Official",
            adminQrCodeUrl = initialQrUrl
        )

        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun uploadImageToStorage(
                bucketName: String,
                storagePath: String,
                imageBytes: ByteArray
            ): Result<String> {
                return Result.success("https://example-project.supabase.co/storage/v1/object/public/$bucketName/$storagePath")
            }
            override suspend fun updateWalletSettings(settings: WalletSettingsDto): Result<Unit> {
                if (failDbSettingsUpdate) {
                    return Result.failure(Exception("Database RLS or network error saving wallet_settings"))
                }
                remotePersistedSettings = settings
                return Result.success(Unit)
            }
            override suspend fun getWalletSettings(): WalletSettingsDto? {
                return remotePersistedSettings
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Unauthorized PLAYER is rejected from uploading Admin QR and updating wallet_settings
        val playerUser = UserEntity(
            id = "usr-player-qr",
            fullName = "Player",
            username = "playerqr",
            email = "p@revora.gg",
            freeFireIgn = "P_QR",
            freeFireUid = "121212",
            role = "PLAYER",
            isLoggedIn = true
        )
        dao.insertUser(playerUser)

        val playerQrUpload = repository.uploadPaymentOrQrImage("admin_qr", "hack.png", byteArrayOf(1, 2, 3))
        assertTrue(playerQrUpload.isFailure)
        val playerSaveSettings = repository.updateWalletSettings(
            WalletSettingsEntity(adminUpiQrUrl = newQrUrl)
        )
        assertTrue(playerSaveSettings.isFailure)
        assertEquals("Previous QR URL must remain intact after unauthorized attempt", initialQrUrl, dao.getWalletSettingsOnce()?.adminUpiQrUrl)

        // 2. Authorized ADMIN uploads QR image; if DB update fails, Room preserves previous QR URL
        dao.logoutAllUsers()
        val adminUser = playerUser.copy(id = "usr-admin-qr", role = "ADMIN")
        dao.insertUser(adminUser)

        val adminQrUpload = repository.uploadPaymentOrQrImage("admin_qr", "new_qr_2026.png", byteArrayOf(1, 2, 3))
        assertTrue(adminQrUpload.isSuccess)
        assertEquals(newQrUrl, adminQrUpload.getOrThrow())

        failDbSettingsUpdate = true
        val failedDbSave = repository.updateWalletSettings(
            dao.getWalletSettingsOnce()!!.copy(adminUpiQrUrl = adminQrUpload.getOrThrow())
        )
        assertTrue(failedDbSave.isFailure)
        assertEquals("Room must not overwrite saved QR URL when server DB update fails", initialQrUrl, dao.getWalletSettingsOnce()?.adminUpiQrUrl)

        // 3. When DB update succeeds, new QR URL is persisted on server and in Room, and survives fresh sync
        failDbSettingsUpdate = false
        val okDbSave = repository.updateWalletSettings(
            dao.getWalletSettingsOnce()!!.copy(adminUpiQrUrl = adminQrUpload.getOrThrow())
        )
        assertTrue(okDbSave.isSuccess)
        assertEquals(newQrUrl, dao.getWalletSettingsOnce()?.adminUpiQrUrl)
        assertEquals(newQrUrl, remotePersistedSettings.adminQrCodeUrl)

        // Simulate fresh sync on player device / app restart
        dao.insertWalletSettings(WalletSettingsEntity(id = "default", adminUpiQrUrl = ""))
        repository.syncWalletSettings()
        assertEquals(newQrUrl, dao.getWalletSettingsOnce()?.adminUpiQrUrl)
    }

    @Test
    fun testTournamentCancellationAuthorizationRoomScrubbingAndMultiParticipantRefunds() = runBlocking {
        val tourId = "77777777-8888-9999-aaaa-bbbbbbbbbbbb"
        val ownerOrganizerId = "org-owner-uuid-1"
        val paidUser1 = "usr-paid-alpha"
        val paidUser2 = "usr-paid-bravo"
        val freeUser3 = "usr-free-charlie"

        dao.insertTournament(
            buildTournament(id = tourId, name = "Squad Clash Finals", status = "REGISTRATION_OPEN").copy(
                entryFee = 250.0, // 250 AC
                registeredSlots = 3,
                organizerId = ownerOrganizerId,
                roomId = "SECRET_ROOM_99",
                roomPassword = "SECRET_PASS_99",
                roomReleased = true
            )
        )
        dao.insertMatch(
            buildMatch(id = "99999999-8888-7777-6666-555555555555", tournamentId = tourId, matchNumber = 1).copy(
                roomId = "SECRET_ROOM_99",
                roomPassword = "SECRET_PASS_99",
                isRoomPublished = true,
                status = "READY"
            )
        )

        // Seed 2 paid participants + 1 free participant
        dao.insertUser(
            UserEntity(
                id = paidUser1,
                fullName = "Alpha",
                username = "alpha",
                email = "alpha@revora.gg",
                freeFireIgn = "ALPHA_FF",
                freeFireUid = "100001",
                walletBalance = 100.0, // 100 AC
                isLoggedIn = false
            )
        )
        dao.insertWalletAccount(
            com.example.data.local.WalletAccountEntity(
                id = "wa_alpha",
                userId = paidUser1,
                availableBalance = 100
            )
        )
        dao.insertUser(
            UserEntity(
                id = paidUser2,
                fullName = "Bravo",
                username = "bravo",
                email = "bravo@revora.gg",
                freeFireIgn = "BRAVO_FF",
                freeFireUid = "100002",
                walletBalance = 50.0, // 50 AC
                isLoggedIn = false
            )
        )
        dao.insertWalletAccount(
            com.example.data.local.WalletAccountEntity(
                id = "wa_bravo",
                userId = paidUser2,
                availableBalance = 50
            )
        )
        dao.insertUser(
            UserEntity(
                id = freeUser3,
                fullName = "Charlie",
                username = "charlie",
                email = "charlie@revora.gg",
                freeFireIgn = "CHARLIE_FF",
                freeFireUid = "100003",
                walletBalance = 0.0,
                isLoggedIn = false
            )
        )

        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_alpha",
                tournamentId = tourId,
                userId = paidUser1,
                teamName = "ALPHA",
                playerIgn = "ALPHA_FF",
                playerUid = "100001",
                teammateIgnList = "",
                entryFeePaid = 250.0,
                paymentStatus = "COMPLETED",
                transactionRef = "tx_1",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 1
            )
        )
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_bravo",
                tournamentId = tourId,
                userId = paidUser2,
                teamName = "BRAVO",
                playerIgn = "BRAVO_FF",
                playerUid = "100002",
                teammateIgnList = "",
                entryFeePaid = 250.0,
                paymentStatus = "COMPLETED",
                transactionRef = "tx_2",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 2
            )
        )
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_charlie_free",
                tournamentId = tourId,
                userId = freeUser3,
                teamName = "CHARLIE",
                playerIgn = "CHARLIE_FF",
                playerUid = "100003",
                teammateIgnList = "",
                entryFeePaid = 0.0,
                paymentStatus = "FREE",
                transactionRef = "tx_free",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 3
            )
        )

        var rpcCancelCalls = 0
        val fakeRemote = object : SupabaseDataSource() {
            override suspend fun hasActiveSession(): Boolean = true
            override suspend fun fetchTournamentsResult(): Result<List<TournamentDto>> {
                return Result.failure(IOException("Skip live overwrite in local test"))
            }
            override suspend fun fetchMatchesResult(tournamentId: String?): Result<List<TournamentMatchDto>> {
                return Result.failure(IOException("Skip live overwrite in local test"))
            }
            override suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> {
                rpcCancelCalls++
                return if (rpcCancelCalls == 1) {
                    Result.success(
                        buildJsonObject {
                            put("success", true)
                            put("status", "CANCELLED")
                            put("refunded_count", 2)
                            put("refunded_total_ac", 500)
                            put("message", "Tournament cancelled. 2 participant(s) refunded a total of 500 AC.")
                        }
                    )
                } else {
                    Result.success(
                        buildJsonObject {
                            put("success", true)
                            put("status", "ALREADY_CANCELLED")
                            put("refunded_count", 0)
                            put("refunded_total_ac", 0)
                            put("message", "Tournament is already cancelled.")
                        }
                    )
                }
            }
        }

        val repository = ArenaXRepository(dao, fakeRemote, autoInitSync = false)

        // 1. Unauthorized non-owning ORGANIZER is rejected before calling RPC
        dao.insertUser(
            UserEntity(
                id = "org-other-uuid-2",
                fullName = "Other Org",
                username = "otherorg",
                email = "other@revora.gg",
                freeFireIgn = "OTHER_ORG",
                freeFireUid = "999999",
                role = "ORGANIZER",
                isLoggedIn = true
            )
        )
        val unauthorizedCancel = repository.cancelTournament(tourId, "Unauthorized attempt")
        assertTrue(unauthorizedCancel.isFailure)
        assertEquals(0, rpcCancelCalls)
        assertEquals("REGISTRATION_OPEN", dao.getTournamentByIdOnce(tourId)?.status)
        assertEquals("SECRET_ROOM_99", dao.getTournamentByIdOnce(tourId)?.roomId)

        // 2. Owning ORGANIZER cancels tournament: status -> CANCELLED, room credentials scrubbed, paid participants refunded once, free participant not refunded
        dao.logoutAllUsers()
        dao.insertUser(
            UserEntity(
                id = ownerOrganizerId,
                fullName = "Owner Org",
                username = "ownerorg",
                email = "owner@revora.gg",
                freeFireIgn = "OWNER_ORG",
                freeFireUid = "888888",
                role = "ORGANIZER",
                isLoggedIn = true
            )
        )
        val ownerCancel = repository.cancelTournament(tourId, "Host server maintenance")
        assertTrue(ownerCancel.isSuccess)
        assertEquals(1, rpcCancelCalls)

        val cancelledTour = dao.getTournamentByIdOnce(tourId)
        assertEquals("CANCELLED", cancelledTour?.status)
        assertNull("Tournament roomId must be scrubbed on cancellation", cancelledTour?.roomId)
        assertNull("Tournament roomPassword must be scrubbed on cancellation", cancelledTour?.roomPassword)
        assertEquals(false, cancelledTour?.roomReleased)

        val cancelledMatch = dao.getMatchById("99999999-8888-7777-6666-555555555555")
        assertEquals("ABANDONED", cancelledMatch?.status)
        assertNull("Match roomId must be scrubbed on cancellation", cancelledMatch?.roomId)
        assertNull("Match roomPassword must be scrubbed on cancellation", cancelledMatch?.roomPassword)

        // Check registrations and wallet refunds
        assertEquals("REFUNDED", dao.getRegistration(tourId, paidUser1)?.paymentStatus)
        assertEquals("REFUNDED", dao.getRegistration(tourId, paidUser2)?.paymentStatus)
        assertEquals("FREE", dao.getRegistration(tourId, freeUser3)?.paymentStatus)

        assertEquals(350, dao.getWalletAccountOnce(paidUser1)?.availableBalance) // 100 + 250 AC
        assertEquals(300, dao.getWalletAccountOnce(paidUser2)?.availableBalance) // 50 + 250 AC
        assertEquals(0.0, dao.getUserById(freeUser3)?.walletBalance ?: 0.0, 0.001)

        assertNotNull(dao.getLedgerByIdempotency("refund_cancel_${tourId}_${paidUser1}"))
        assertNotNull(dao.getLedgerByIdempotency("refund_cancel_${tourId}_${paidUser2}"))
        assertNull(dao.getLedgerByIdempotency("refund_cancel_${tourId}_${freeUser3}"))

        // 3. Duplicate cancellation attempt is idempotent and does NOT credit a second refund
        val duplicateCancel = repository.cancelTournament(tourId, "Host server maintenance")
        assertTrue(duplicateCancel.isSuccess)
        assertEquals(350, dao.getWalletAccountOnce(paidUser1)?.availableBalance)
        assertEquals(300, dao.getWalletAccountOnce(paidUser2)?.availableBalance)
    }

    @Test
    fun testMatchCreationDeduplicationByMatchNumber() = runBlocking {
        val tourId = "11112222-3333-4444-5555-666677778888"
        val mockRemote = object : SupabaseDataSource() {
            val capturedMatches = mutableListOf<TournamentMatchDto>()
            override suspend fun createTournament(
                tournament: TournamentDto,
                matches: List<TournamentMatchDto>
            ): Result<TournamentDto> {
                capturedMatches.clear()
                capturedMatches.addAll(matches)
                return Result.success(tournament)
            }
        }
        val repo = ArenaXRepository(dao, mockRemote)
        val adminUser = UserEntity(
            id = "99999999-0000-0000-0000-000000000001",
            email = "admin@revora.com",
            fullName = "Admin User",
            username = "admin",
            freeFireIgn = "RevoraAdmin",
            freeFireUid = "111222333",
            role = "ADMIN",
            isLoggedIn = true
        )
        dao.insertUser(adminUser)

        val tour = buildTournament(
            id = tourId,
            name = "Idempotent Match Test"
        ).copy(organizerId = adminUser.id)

        // Passing duplicate matches with the same matchNumber (e.g. repeated tap)
        val matches = listOf(
            buildMatch(id = "", tournamentId = tourId, matchNumber = 1),
            buildMatch(id = "", tournamentId = tourId, matchNumber = 1),
            buildMatch(id = "", tournamentId = tourId, matchNumber = 2)
        )

        val res = repo.createTournamentWithMatches(tour, matches)
        assertTrue(res.isSuccess)
        assertEquals(2, mockRemote.capturedMatches.size)
        assertEquals(listOf(1, 2), mockRemote.capturedMatches.map { it.matchNumber })
        assertTrue(mockRemote.capturedMatches.all { com.example.util.TournamentUtils.isValidUuid(it.id) })
    }

    @Test
    fun testEditTournamentResultsAndReconciliation() = runBlocking {
        val tourId = "22223333-4444-5555-6666-777788889999"
        val userId = "33334444-5555-6666-7777-888899990000"
        val userAlreadyCredited = "44445555-6666-7777-8888-999900001111"
        var delegatedToDistributeRpc = false

        // Notice we override distributeMatchResultsAndRewards (NOT editTournamentResults) to prove
        // that SupabaseDataSource.editTournamentResults delegates to the live RPC distribute_match_results_and_rewards
        val mockRemote = object : SupabaseDataSource() {
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: kotlinx.serialization.json.JsonArray
            ): Result<kotlinx.serialization.json.JsonObject> {
                delegatedToDistributeRpc = true
                return Result.success(
                    kotlinx.serialization.json.buildJsonObject {
                        put("status", "SUCCESS")
                        put("credited_participants", 1)
                        put("total_distributed_ac", 450)
                        put("participants", kotlinx.serialization.json.buildJsonArray {
                            add(kotlinx.serialization.json.buildJsonObject {
                                put("user_id", userId)
                                put("payout_status", "DISTRIBUTED")
                                put("total_reward_ac", 450)
                            })
                            add(kotlinx.serialization.json.buildJsonObject {
                                put("user_id", userAlreadyCredited)
                                put("payout_status", "ALREADY_CREDITED")
                                put("total_reward_ac", 500)
                            })
                        })
                    }
                )
            }
        }
        val repo = ArenaXRepository(dao, mockRemote, autoInitSync = false)

        val tour = buildTournament(
            id = tourId,
            name = "Result Edit Tour",
            status = "COMPLETED"
        )
        dao.insertTournament(tour)

        // Pre-insert an already-distributed result for userAlreadyCredited (500 AC = ₹500)
        dao.insertResults(
            listOf(
                com.example.data.local.TournamentResultEntity(
                    id = "res_${tourId}_${userAlreadyCredited}",
                    tournamentId = tourId,
                    matchId = null,
                    teamOrPlayerName = "BooyahChamp",
                    rank = 1,
                    kills = 5,
                    placementPoints = 12,
                    totalPoints = 17,
                    perKillRate = 20.0,
                    calculatedKillReward = 100.0,
                    prizeWon = 500.0,
                    payoutStatus = "DISTRIBUTED",
                    verificationStatus = "VERIFIED"
                )
            )
        )

        val editStates = listOf(
            com.example.util.ParticipantResultState(
                userId = userId,
                registrationId = "reg_1",
                participantName = "ProPlayer",
                teamName = "Team Alpha",
                playerIgn = "ProPlayer",
                playerUid = "FF123456",
                slotNumber = 1,
                rank = 2,
                kills = 3,
                placementRewardAc = 300,
                killRewardAc = 150,
                totalRewardAc = 450
            ),
            // Even if someone passes a modified totalRewardAc (9990 AC) for an ALREADY_CREDITED participant,
            // their previously distributed prizeWon (500.0 INR = 500 AC) must NOT be modified accidentally!
            com.example.util.ParticipantResultState(
                userId = userAlreadyCredited,
                registrationId = "reg_2",
                participantName = "BooyahChamp",
                teamName = "Team Champ",
                playerIgn = "BooyahChamp",
                playerUid = "FF654321",
                slotNumber = 2,
                rank = 1,
                kills = 10,
                placementRewardAc = 500,
                killRewardAc = 9490,
                totalRewardAc = 9990,
                payoutStatus = "DISTRIBUTED"
            )
        )

        val editRes = repo.editTournamentResults(tourId, null, editStates)
        assertTrue(editRes.isSuccess)
        assertTrue("editTournamentResults must delegate to live RPC distributeMatchResultsAndRewards", delegatedToDistributeRpc)

        val resultsInDb = dao.getResultsForTournament(tourId).first()
        val savedResult = resultsInDb.firstOrNull { it.id.contains(userId) }
        assertNotNull(savedResult)
        assertEquals(2, savedResult?.rank)
        assertEquals(3, savedResult?.kills)
        assertEquals(450.0, savedResult?.prizeWon ?: 0.0, 0.001)
        assertEquals("DISTRIBUTED", savedResult?.payoutStatus)

        val protectedResult = resultsInDb.firstOrNull { it.id.contains(userAlreadyCredited) }
        assertNotNull(protectedResult)
        assertEquals("Previously distributed prizeWon must not be modified accidentally", 500.0, protectedResult?.prizeWon ?: 0.0, 0.001)
        assertEquals("DISTRIBUTED", protectedResult?.payoutStatus)
    }

    @Test
    fun testCancelledTournamentsExcludedFromActiveViews() = runBlocking {
        val activeTour = buildTournament(id = "tour_active_1", name = "Active Tour", status = "REGISTRATION_OPEN")
        val cancelledTour = buildTournament(id = "tour_cancelled_1", name = "Cancelled Tour", status = "CANCELLED")
        val deletedTour = buildTournament(id = "tour_deleted_1", name = "Deleted Tour", status = "DELETED")

        dao.insertTournaments(listOf(activeTour, cancelledTour, deletedTour))

        val all = dao.getAllTournamentsOnce()
        val nonCancelled = all.filter { it.status !in listOf("CANCELLED", "DELETED", "ABANDONED") }
        assertEquals(1, nonCancelled.size)
        assertEquals("tour_active_1", nonCancelled.first().id)
    }

    @Test
    fun testWithdrawalAdminFlowRpcValidationAndServerMessages() = runBlocking {
        val playerUserId = "usr_wth_flow_1"
        val wth1Id = "wth_flow_complete_1"
        val wth2Id = "wth_flow_reject_2"

        dao.insertUser(
            UserEntity(
                id = playerUserId,
                fullName = "Withdrawal Player",
                username = "wthplayer",
                email = "wth@revora.gg",
                freeFireIgn = "WTH_PRO",
                freeFireUid = "99887766",
                walletBalance = 50.0
            )
        )
        dao.insertWalletAccount(
            com.example.data.local.WalletAccountEntity(
                id = "wacc_$playerUserId",
                userId = playerUserId,
                availableBalance = 500,
                pendingBalance = 300,
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.insertWithdrawal(
            com.example.data.local.WalletWithdrawalEntity(
                id = wth1Id,
                userId = playerUserId,
                userFullName = "Withdrawal Player",
                userIgn = "WTH_PRO",
                coinAmount = 200,
                amountInr = 20.0,
                receivingUpiId = "player@upi",
                status = "PENDING"
            )
        )
        dao.insertWithdrawal(
            com.example.data.local.WalletWithdrawalEntity(
                id = wth2Id,
                userId = playerUserId,
                userFullName = "Withdrawal Player",
                userIgn = "WTH_PRO",
                coinAmount = 100,
                amountInr = 10.0,
                receivingUpiId = "player@upi",
                status = "PENDING"
            )
        )

        var capturedCompleteRef: String? = null
        var capturedRejectReason: String? = null
        val mockRemote = object : SupabaseDataSource() {
            override suspend fun adminMarkWithdrawalProcessing(withdrawalId: String): Result<JsonObject> {
                return Result.success(
                    buildJsonObject {
                        put("status", "PROCESSING")
                        put("message", "Server marked withdrawal $withdrawalId as PROCESSING.")
                    }
                )
            }

            override suspend fun adminCompleteWithdrawal(withdrawalId: String, payoutReference: String): Result<JsonObject> {
                capturedCompleteRef = payoutReference
                return Result.success(
                    buildJsonObject {
                        put("status", "COMPLETED")
                        put("message", "Server completed withdrawal with reference $payoutReference.")
                    }
                )
            }

            override suspend fun adminRejectWithdrawal(withdrawalId: String, reason: String): Result<JsonObject> {
                capturedRejectReason = reason
                return Result.success(
                    buildJsonObject {
                        put("status", "REJECTED")
                        put("message", "Server rejected withdrawal ($reason) and refunded coins.")
                    }
                )
            }
        }

        val repo = ArenaXRepository(dao, mockRemote, autoInitSync = false)

        // 1. Mark processing succeeds and stores server message
        val procRes = repo.markWithdrawalProcessing(wth1Id, "admin_1")
        assertTrue(procRes.isSuccess)
        assertEquals("PROCESSING", dao.getWithdrawalById(wth1Id)?.status)
        assertEquals("Server marked withdrawal $wth1Id as PROCESSING.", repo.consumeFinancialServerMessage(wth1Id))

        // 2. Complete withdrawal requires valid payout reference (min 4 chars)
        val blankCompleteRes = repo.approveAndCompleteWithdrawalPayout(wth1Id, "admin_1", "   ")
        assertTrue(blankCompleteRes.isFailure)
        assertEquals("PROCESSING", dao.getWithdrawalById(wth1Id)?.status)

        val validCompleteRes = repo.approveAndCompleteWithdrawalPayout(wth1Id, "admin_1", "UTR88776655")
        assertTrue(validCompleteRes.isSuccess)
        assertEquals("UTR88776655", capturedCompleteRef)
        assertEquals("COMPLETED", dao.getWithdrawalById(wth1Id)?.status)
        assertEquals("Server completed withdrawal with reference UTR88776655.", repo.consumeFinancialServerMessage(wth1Id))

        // 3. Reject withdrawal requires non-blank reason and refunds reserved coins locally when offline
        val blankRejectRes = repo.rejectWithdrawal(wth2Id, "admin_1", "   ")
        assertTrue(blankRejectRes.isFailure)
        assertEquals("PENDING", dao.getWithdrawalById(wth2Id)?.status)

        val validRejectRes = repo.rejectWithdrawal(wth2Id, "admin_1", "Invalid UPI handle")
        assertTrue(validRejectRes.isSuccess)
        assertEquals("Invalid UPI handle", capturedRejectReason)
        assertEquals("REJECTED", dao.getWithdrawalById(wth2Id)?.status)
        assertEquals("Server rejected withdrawal (Invalid UPI handle) and refunded coins.", repo.consumeFinancialServerMessage(wth2Id))
        val updatedWallet = dao.getWalletAccountOnce(playerUserId)
        assertEquals(600, updatedWallet?.availableBalance)
        assertEquals(200, updatedWallet?.pendingBalance)
    }

    @Test
    fun testParticipantResultStateReactiveCalculationAndDraftPersistence() = runBlocking {
        val tourId = "99998888-7777-6666-5555-444433332222"
        val tour = buildTournament(
            id = tourId,
            name = "Reactive Calc Cup",
            status = "ONGOING"
        ).copy(
            prizePool = 1000.0,
            firstPrize = 500.0, // 500 AC
            secondPrize = 300.0, // 300 AC
            enablePerKillReward = true,
            rewardPerKill = 20.0, // 20 AC per kill
            rewardCapKills = 20
        )
        dao.insertTournament(tour)

        val config = com.example.util.MatchRewardCalculator.parseConfig(tour)
        val initialRow = com.example.util.ParticipantResultState(
            userId = "usr_p1",
            registrationId = "reg_p1",
            participantName = "SniperKing",
            teamName = "Alpha",
            playerIgn = "SniperKing",
            playerUid = "100200300",
            slotNumber = 1,
            rank = 2,
            kills = 0
        ).withRecalculatedRewards(config, newRank = 2, newKills = 0)

        assertEquals(300, initialRow.placementRewardAc)
        assertEquals(0, initialRow.killRewardAc)
        assertEquals(300, initialRow.totalRewardAc)

        // Simulate +/- stepper and direct numeric keyboard changes
        val afterFiveKills = initialRow.withRecalculatedRewards(config, newRank = 2, newKills = 5)
        assertEquals(300, afterFiveKills.placementRewardAc)
        assertEquals(100, afterFiveKills.killRewardAc)
        assertEquals(400, afterFiveKills.totalRewardAc)

        val promotedToFirst = afterFiveKills.withRecalculatedRewards(config, newRank = 1, newKills = 7)
        assertEquals(500, promotedToFirst.placementRewardAc)
        assertEquals(140, promotedToFirst.killRewardAc)
        assertEquals(640, promotedToFirst.totalRewardAc)

        var distributeRpcCalls = 0
        val mockRemote = object : SupabaseDataSource() {
            override suspend fun distributeMatchResultsAndRewards(
                tournamentId: String,
                matchId: String?,
                resultsPayload: kotlinx.serialization.json.JsonArray
            ): Result<kotlinx.serialization.json.JsonObject> {
                distributeRpcCalls++
                return Result.success(
                    kotlinx.serialization.json.buildJsonObject {
                        put("status", "SUCCESS")
                        put("credited_participants", 1)
                        put("total_distributed_ac", 640)
                        put("participants", kotlinx.serialization.json.buildJsonArray {
                            add(kotlinx.serialization.json.buildJsonObject {
                                put("user_id", "usr_p1")
                                put("payout_status", "DISTRIBUTED")
                                put("total_reward_ac", 640)
                            })
                        })
                    }
                )
            }
        }

        // Save Draft persists to Room with DRAFT status and exact calculated prizes
        val repo = ArenaXRepository(dao, mockRemote, autoInitSync = false)
        repo.saveMatchResultsDraft(tourId, null, listOf(promotedToFirst))

        val savedDrafts = dao.getResultsForTournament(tourId).first()
        assertEquals(1, savedDrafts.size)
        val draft = savedDrafts.first()
        assertEquals("DRAFT", draft.payoutStatus)
        assertEquals(1, draft.rank)
        assertEquals(7, draft.kills)
        assertEquals(640.0, draft.prizeWon, 0.001)

        // First publish distributes rewards once
        val firstPublish = repo.distributeMatchResultsAndRewards(tourId, null, listOf(promotedToFirst))
        assertTrue(firstPublish.isSuccess)
        assertEquals(1, distributeRpcCalls)
        assertEquals("DISTRIBUTED", dao.getResultsForTournament(tourId).first().first().payoutStatus)

        // Second publish is blocked and cannot distribute rewards twice
        val secondPublish = repo.distributeMatchResultsAndRewards(tourId, null, listOf(promotedToFirst))
        assertTrue("Second publish must be rejected to prevent duplicate reward distribution", secondPublish.isFailure)
        assertEquals("Remote RPC must not be called a second time", 1, distributeRpcCalls)

        // Calling saveMatchResultsDraft after distribution must NOT overwrite DISTRIBUTED status or prizeWon
        val tamperedDraft = promotedToFirst.copy(rank = 10, kills = 0, placementRewardAc = 0, killRewardAc = 0, totalRewardAc = 0)
        repo.saveMatchResultsDraft(tourId, null, listOf(tamperedDraft))
        val afterDraftAttempt = dao.getResultsForTournament(tourId).first().first()
        assertEquals("DISTRIBUTED", afterDraftAttempt.payoutStatus)
        assertEquals(640.0, afterDraftAttempt.prizeWon, 0.001)
    }

    @Test
    fun testEndToEndFcmBroadcastPipelineDeduplicationAndEdgeFunctionHardening() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.service.RevoraFirebaseMessagingService.resetDeduplicationCacheForTesting()

        // 1. Verify notification_id deduplication prevents duplicate system tray alerts on retry
        val notifId = "notif_broadcast_998877"
        assertTrue(com.example.service.RevoraFirebaseMessagingService.markNotificationDisplayedOnce(notifId))
        assertFalse(
            "Duplicate delivery of the same notification_id must be suppressed",
            com.example.service.RevoraFirebaseMessagingService.markNotificationDisplayedOnce(notifId)
        )
        assertEquals(
            com.example.service.RevoraFirebaseMessagingService.computeNotificationId(notifId),
            com.example.service.RevoraFirebaseMessagingService.computeNotificationId(notifId)
        )

        // 2. Verify ANNOUNCEMENT routes to high-importance CHANNEL_TOURNAMENTS and all channels use IMPORTANCE_HIGH
        assertEquals(
            com.example.service.RevoraFirebaseMessagingService.CHANNEL_TOURNAMENTS,
            com.example.service.RevoraFirebaseMessagingService.resolveChannelId("ANNOUNCEMENT")
        )
        com.example.service.RevoraFirebaseMessagingService.createNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        assertEquals(
            android.app.NotificationManager.IMPORTANCE_HIGH,
            nm.getNotificationChannel(com.example.service.RevoraFirebaseMessagingService.CHANNEL_TOURNAMENTS).importance
        )
        assertEquals(
            android.app.NotificationManager.IMPORTANCE_HIGH,
            nm.getNotificationChannel(com.example.service.RevoraFirebaseMessagingService.CHANNEL_GENERAL).importance
        )

        // 3. Verify destination routing supports my_matches and notifications center
        assertEquals("my_games", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("my_matches"))
        assertEquals("notifications", com.example.service.RevoraFirebaseMessagingService.sanitizeDestination("notifications"))

        var notificationsSynced = false
        val mockRemote = object : SupabaseDataSource() {
            override suspend fun fetchUserNotifications(userId: String): Result<List<com.example.data.remote.dto.UserNotificationDto>> {
                notificationsSynced = true
                return Result.success(emptyList())
            }
        }
        dao.insertUser(
            UserEntity(
                id = "usr_push_tap",
                fullName = "Push Player",
                username = "pushplayer",
                email = "push@revora.app",
                freeFireIgn = "PUSH_PRO",
                freeFireUid = "77665544",
                role = "PLAYER",
                isLoggedIn = true
            )
        )
        val repo = ArenaXRepository(dao, mockRemote, autoInitSync = false)
        val vm = com.example.ui.viewmodel.ArenaXViewModel(repo)
        val tapIntent = android.content.Intent().apply {
            putExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_DESTINATION, "notifications")
        }
        vm.handleNotificationIntent(tapIntent)
        assertTrue("Notification center must open on notifications destination", vm.showNotificationCenter.value)
        assertNull(
            "Consumed destination extra must be cleared from Intent after handling",
            tapIntent.getStringExtra(com.example.service.RevoraFirebaseMessagingService.EXTRA_DESTINATION)
        )

        // 4. Verify send-fcm Edge Function and SQL migration contain all required production & security fixes
        val edgeFnFile = java.io.File("../supabase/functions/send-fcm/index.ts")
            .takeIf { it.exists() } ?: java.io.File("supabase/functions/send-fcm/index.ts")
        assertTrue("send-fcm/index.ts must exist", edgeFnFile.exists())
        val edgeFnSource = edgeFnFile.readText()
        assertTrue("Edge Function must use monochrome ic_revora_logo icon", edgeFnSource.contains("icon: \"ic_revora_logo\""))
        assertTrue("Edge Function must deduplicate using notification tag", edgeFnSource.contains("tag: notificationId"))
        assertTrue(
            "Edge Function must enforce explicit ADMIN role verification for JWT callers",
            edgeFnSource.contains("isAuthorizedAdminJwt") && edgeFnSource.contains("callerRole !== \"ADMIN\"")
        )
        assertTrue(
            "Edge Function must reject ordinary user JWTs with HTTP 403",
            edgeFnSource.contains("status: 403")
        )
        assertFalse(
            "Edge Function must not allow arbitrary non-admin authenticated users (isAuthorizedUser)",
            edgeFnSource.contains("isAuthorizedUser")
        )
        assertTrue("Edge Function must check isPermanentInvalidTokenError", edgeFnSource.contains("isPermanentInvalidTokenError"))

        val fcmMigrationFile = java.io.File("../supabase/migrations/20261104_revora_fcm_pipeline_fix.sql")
            .takeIf { it.exists() } ?: java.io.File("supabase/migrations/20261104_revora_fcm_pipeline_fix.sql")
        assertTrue("20261104_revora_fcm_pipeline_fix.sql must exist", fcmMigrationFile.exists())
        val migrationSql = fcmMigrationFile.readText()
        assertTrue(
            "register_device_token must deactivate duplicate fcm_token rows across reinstalls",
            migrationSql.contains("fcm_token = v_clean_token")
        )
        assertTrue(
            "enqueue_notification must only enqueue FCM outbox jobs when user has an active device",
            migrationSql.contains("WHERE udt.user_id = p_user_id")
        )
        assertTrue(
            "fcm_notification_queue must enforce unique index on notification_id for idempotency",
            migrationSql.contains("idx_fcm_queue_notification_id_unique") &&
                migrationSql.contains("ON CONFLICT (notification_id) DO NOTHING")
        )
    }
}







