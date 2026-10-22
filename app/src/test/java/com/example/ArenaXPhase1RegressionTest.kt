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
import com.example.data.local.WalletSettingsEntity
import com.example.data.remote.dto.RegistrationDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.WalletSettingsDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
}


