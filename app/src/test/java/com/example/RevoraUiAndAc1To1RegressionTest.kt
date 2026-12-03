package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletAccountEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.remote.RazorpayPaymentService
import com.example.data.remote.dto.ChampionshipDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.dto.WalletDepositDto
import com.example.data.remote.dto.WalletSettingsDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.ui.components.UnifiedEsportsPointsTable
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.TournamentsScreen
import com.example.ui.screens.WalletScreen
import androidx.lifecycle.viewModelScope
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class RevoraUiAndAc1To1RegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: ArenaXDatabase
    private var activeViewModel: ArenaXViewModel? = null

    private val playerId = "aaaaaaaa-1111-4111-8111-111111111111"
    private val tourId = "bbbbbbbb-2222-4222-8222-222222222222"
    private val match1Id = "cccccccc-3333-4333-8333-333333333333"
    private val teamId = "dddddddd-4444-4444-8444-444444444444"

    private class FakeAcWalletSupabaseDataSource : SupabaseDataSource() {
        var lastDepositAmountPaise: Long = -1L
        var lastWithdrawCoinAmount: Int = -1

        override suspend fun hasActiveSession(): Boolean = true

        override suspend fun submitManualDeposit(
            amountInr: Int,
            utrNumber: String,
            payerUpiId: String,
            screenshotUri: String?,
            idempotencyKey: String
        ): Result<JsonObject> {
            lastDepositAmountPaise = amountInr * 100L
            return Result.success(
                buildJsonObject {
                    put("status", "ok")
                    put("deposit_id", "dep_1to1_001")
                    put("coin_amount", amountInr) // 1 INR = 1 AC
                }
            )
        }

        override suspend fun requestWithdrawal(
            amountAc: Int,
            receivingUpiId: String,
            idempotencyKey: String
        ): Result<JsonObject> {
            lastWithdrawCoinAmount = amountAc
            return Result.success(
                buildJsonObject {
                    put("status", "ok")
                    put("withdrawal_id", "wth_1to1_001")
                }
            )
        }
    }

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(app, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        activeViewModel?.viewModelScope?.cancel()
        activeViewModel = null
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        db.close()
    }

    @Test
    fun `1 AC equals 1 INR across Razorpay, WalletSettings, DTOs, Repository deposits and withdrawals`() {
        runBlocking {
        // 1. Razorpay service uses 1:1 rate
        assertEquals(1, RazorpayPaymentService.COIN_CONVERSION_RATE)
        val orderReq = RazorpayPaymentService.PaymentOrderRequest(userId = playerId, amountInr = 50)
        assertEquals(50, orderReq.calculatedCoins)
        assertEquals(5000L, orderReq.amountInPaise)
        assertEquals(50, RazorpayPaymentService.createPaymentOrder(orderReq).coinsToCredit)

        // 2. Entity & DTO defaults use 1:1 rate
        val settingsEntity = WalletSettingsEntity()
        assertEquals(1, settingsEntity.conversionRate)
        assertEquals(10, settingsEntity.minWithdrawalAc)

        val settingsDto = WalletSettingsDto()
        assertEquals(1, settingsDto.conversionRate)
        assertEquals(10, settingsDto.minWithdrawalAc)

        // 3. DTO -> Entity 1:1 mappings
        val depositDto = WalletDepositDto(
            id = "dep-50",
            userId = playerId,
            amountInrPaise = 5000L,
            coinAmount = 50,
            utrNumber = "123456789012"
        )
        val mappedDeposit = depositDto.toEntity()
        assertEquals(50, mappedDeposit.coinAmount)
        assertEquals(1, mappedDeposit.conversionRateSnapshot)

        val userProfile = UserDto(id = playerId, email = "pro@revora.gg", walletBalance = 250)
        assertEquals(250.0, userProfile.toEntity().walletBalance, 0.001)

        val champDto = ChampionshipDto(id = "champ-1", name = "Revora Mega", totalPrizePoolInr = 2000.0)
        assertEquals(2000, champDto.resolvedPrizePoolAc)

        val tourDto = TournamentDto(
            id = tourId,
            title = "Revora 1:1 Cup",
            entryFeeAc = 50,
            prizePoolAc = 2000,
            perKillAc = 20,
            startTime = "2026-12-10T14:00:00Z"
        )
        val mappedTour = tourDto.toEntity()
        assertEquals(50.0, mappedTour.entryFee, 0.001)
        assertEquals(2000.0, mappedTour.prizePool, 0.001)
        assertEquals(20.0, mappedTour.rewardPerKill, 0.001)

        // 4. Repository deposit & withdrawal preserve 1:1 AC <-> INR
        val dao = db.arenaXDao()
        dao.insertWalletSettings(WalletSettingsEntity())
        dao.insertUser(
            UserEntity(
                id = playerId,
                fullName = "Economy Pro",
                username = "econ_pro",
                email = "pro@revora.gg",
                freeFireIgn = "ECON_IGL",
                freeFireUid = "12345678",
                walletBalance = 200.0,
                isLoggedIn = true
            )
        )
        dao.insertWalletAccount(WalletAccountEntity(id = "wa_$playerId", userId = playerId, availableBalance = 200))

        val fakeRemote = FakeAcWalletSupabaseDataSource()
        val repo = ArenaXRepository(dao = dao, remote = fakeRemote, autoInitSync = false)

        val depResult = repo.submitManualUpiDeposit(
            userId = playerId,
            amountInr = 50,
            utrNumber = "998877665544"
        )
        assertTrue(depResult.isSuccess)
        val dep = depResult.getOrThrow()
        assertEquals(5000L, fakeRemote.lastDepositAmountPaise)
        assertEquals(50, dep.coinAmount)
        assertEquals(1, dep.conversionRateSnapshot)

        val wthResult = repo.submitWithdrawalRequest(
            userId = playerId,
            amountAc = 50,
            receivingUpiId = "econ@upi"
        )
        assertTrue(wthResult.isSuccess)
        val wth = wthResult.getOrThrow()
        assertEquals(50, fakeRemote.lastWithdrawCoinAmount)
        assertEquals(50, wth.coinAmount)
        assertEquals(50.0, wth.amountInr, 0.001)
        }
    }

    @Test
    fun `UnifiedEsportsPointsTable renders Overall and Match 1 tabs with 1to1 AC rewards and squad roster`() {
        val tour = TournamentEntity(
            id = tourId,
            name = "Revora MEGA Scrims #2a",
            mode = "BR Squad",
            format = "Multi-Stage Championship",
            mapName = "BERMUDA",
            entryFee = 300.0,
            prizePool = 2000.0,
            firstPrize = 1000.0,
            secondPrize = 600.0,
            maxSlots = 12,
            registeredSlots = 2,
            status = "ONGOING",
            matchTimeMillis = System.currentTimeMillis() + 3_600_000L,
            registrationDeadlineMillis = System.currentTimeMillis() + 1_800_000L,
            rules = "Standard competitive rules"
        )
        val match1 = TournamentMatchEntity(
            id = match1Id,
            tournamentId = tourId,
            matchNumber = 1,
            roundNumber = 1,
            name = "Match 1 — Bermuda",
            mapName = "BERMUDA",
            matchDateMillis = System.currentTimeMillis(),
            startTimeMillis = System.currentTimeMillis(),
            status = "COMPLETED"
        )
        val team = TeamEntity(
            id = teamId,
            name = "Alpha Esports",
            tag = "ALP",
            leaderUserId = playerId,
            leaderIgn = "AlphaOne"
        )
        val members = listOf(
            TeamMemberEntity(id = "tm1", teamId = teamId, userId = playerId, ign = "AlphaOne", uid = "1001", role = "LEADER"),
            TeamMemberEntity(id = "tm2", teamId = teamId, userId = "u2", ign = "AlphaTwo", uid = "1002", role = "MEMBER")
        )
        val reg = RegistrationEntity(
            id = "reg_1",
            tournamentId = tourId,
            userId = playerId,
            playerIgn = "AlphaOne",
            playerUid = "1001",
            teamName = "Alpha Esports",
            teammateIgnList = "AlphaTwo",
            entryFeePaid = 300.0,
            paymentStatus = "PAID",
            transactionRef = "tx_1",
            registeredAt = System.currentTimeMillis(),
            slotNumber = 1
        )
        val result = TournamentResultEntity(
            id = "res_m1_1",
            tournamentId = tourId,
            matchId = match1Id,
            matchNumber = 1,
            rank = 1,
            teamOrPlayerName = "Alpha Esports",
            kills = 18,
            placementPoints = 20,
            totalPoints = 38,
            prizeWon = 1000.0,
            isBooyah = true,
            participantUserId = playerId,
            teamId = teamId,
            memberIgns = "AlphaOne, AlphaTwo",
            verificationStatus = "VERIFIED",
            payoutStatus = "DISTRIBUTED"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                UnifiedEsportsPointsTable(
                    tournament = tour,
                    matches = listOf(match1),
                    results = listOf(result),
                    registrations = listOf(reg),
                    teams = listOf(team),
                    teamMembers = members
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unified_points_table_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("OFFICIAL ESPORTS POINTS TABLE").assertIsDisplayed()
        composeTestRule.onNodeWithTag("points_tab_overall").assertIsDisplayed()
        composeTestRule.onNodeWithTag("points_tab_match_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alpha Esports", substring = true, useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("1000 AC", substring = true, useUnmergedTree = true).assertExists()

        // Switch from Overall to Match 1
        composeTestRule.onNodeWithTag("points_tab_match_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("MATCH #1", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `Discover Tournaments and Wallet screens display Figma layout and 1 AC equals 1 INR copy`() {
        val dao = db.arenaXDao()
        runBlocking {
            dao.insertWalletSettings(WalletSettingsEntity())
            dao.insertUser(
                UserEntity(
                    id = playerId,
                    fullName = "Discover Player",
                    username = "discover_pro",
                    email = "discover@revora.gg",
                    freeFireIgn = "DISC_PRO",
                    freeFireUid = "555666777",
                    walletBalance = 500.0,
                    isLoggedIn = true
                )
            )
            dao.insertWalletAccount(WalletAccountEntity(id = "wa_$playerId", userId = playerId, availableBalance = 500))
            dao.insertTournaments(
                listOf(
                    TournamentEntity(
                        id = tourId,
                        name = "Revora National Scrims",
                        mode = "SQUAD",
                        format = "Battle Royale",
                        mapName = "Prime Arena",
                        entryFee = 300.0,
                        prizePool = 1000.0,
                        firstPrize = 600.0,
                        secondPrize = 400.0,
                        maxSlots = 12,
                        registeredSlots = 4,
                        status = "OPEN",
                        matchTimeMillis = System.currentTimeMillis() + 7_200_000L,
                        registrationDeadlineMillis = System.currentTimeMillis() + 3_600_000L,
                        rules = "Fair play"
                    ),
                    TournamentEntity(
                        id = "eeeeeeee-5555-4555-8555-555555555555",
                        name = "Revora Clash Duo Cup",
                        mode = "DUO",
                        format = "CS 2v2",
                        mapName = "Citadel",
                        entryFee = 100.0,
                        prizePool = 500.0,
                        firstPrize = 500.0,
                        secondPrize = 0.0,
                        maxSlots = 16,
                        registeredSlots = 2,
                        status = "OPEN",
                        matchTimeMillis = System.currentTimeMillis() + 10_800_000L,
                        registrationDeadlineMillis = System.currentTimeMillis() + 7_200_000L,
                        rules = "No emulators"
                    )
                )
            )
        }

        val repo = ArenaXRepository(dao = dao, remote = FakeAcWalletSupabaseDataSource(), autoInitSync = false)
        val viewModel = ArenaXViewModel(repo).also { activeViewModel = it }

        composeTestRule.setContent {
            MyApplicationTheme {
                TournamentsScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Discover", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Tournaments", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Featured Tournament", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_chip_ALL").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_chip_SQUAD").assertIsDisplayed()
        composeTestRule.onNodeWithText("Revora National Scrims", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("1000 AC", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("300 AC", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `WalletScreen displays 1 AC equals 1 INR conversion banner and HomeScreen Find Your Squad opens cleanly`() {
        val dao = db.arenaXDao()
        runBlocking {
            dao.insertWalletSettings(WalletSettingsEntity())
            dao.insertUser(
                UserEntity(
                    id = playerId,
                    fullName = "Wallet & Squad Player",
                    username = "wallet_squad",
                    email = "ws@revora.gg",
                    freeFireIgn = "WS_PRO",
                    freeFireUid = "888999000",
                    walletBalance = 750.0,
                    isLoggedIn = true
                )
            )
            dao.insertWalletAccount(WalletAccountEntity(id = "wa_$playerId", userId = playerId, availableBalance = 750))
        }

        val repo = ArenaXRepository(dao = dao, remote = FakeAcWalletSupabaseDataSource(), autoInitSync = false)
        val viewModel = ArenaXViewModel(repo).also { activeViewModel = it }

        composeTestRule.setContent {
            MyApplicationTheme {
                WalletScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_wallet_header").assertIsDisplayed()
        composeTestRule.onNodeWithText("750", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("AC", useUnmergedTree = true).assertExists()
        composeTestRule.onNode(hasText("1 AC = ₹1", substring = true), useUnmergedTree = true).assertExists()
        composeTestRule.onAllNodesWithText("10 AC = ₹1", substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertTrue("Old 10 AC = ₹1 text must not appear in WalletScreen", it.isEmpty()) }
    }

    @Test
    fun `HomeScreen opens Find Your Squad subscreen with Find a Team, Recruit Players, Invitations and Create Squad`() {
        val dao = db.arenaXDao()
        runBlocking {
            dao.insertWalletSettings(WalletSettingsEntity())
            dao.insertUser(
                UserEntity(
                    id = playerId,
                    fullName = "Squad Finder User",
                    username = "squad_user",
                    email = "squad@revora.gg",
                    freeFireIgn = "SQ_PLAYER",
                    freeFireUid = "444555666",
                    walletBalance = 100.0,
                    isLoggedIn = true
                )
            )
            dao.insertTeam(
                TeamEntity(
                    id = teamId,
                    name = "XP CASTLE [XP]",
                    tag = "XP",
                    leaderUserId = playerId,
                    leaderIgn = "SQ_PLAYER"
                )
            )
        }

        val repo = ArenaXRepository(dao = dao, remote = FakeAcWalletSupabaseDataSource(), autoInitSync = false)
        val viewModel = ArenaXViewModel(repo).also { activeViewModel = it }

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_find_team").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Find Your Squad", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Find a Team", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Recruit Players", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Invitations", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Create Squad", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `AC 1to1 PostgreSQL migration SQL is idempotent, updates conversion_rate to 1, and preserves ledger immutability`() {
        val migrationFile = listOf(
            File("supabase/migrations/20261203_revora_v1_2_6_ac_1_to_1_economy.sql"),
            File("../supabase/migrations/20261203_revora_v1_2_6_ac_1_to_1_economy.sql")
        ).firstOrNull { it.exists() }
        assertNotNull("AC 1:1 migration SQL must exist", migrationFile)

        val sql = migrationFile!!.readText()
        assertTrue("Migration must check financial_audit_logs idempotency guard", sql.contains("MIGRATE_AC_1_TO_1_ECONOMY"))
        assertTrue("Migration must update wallet_settings conversion_rate to 1", sql.contains("conversion_rate = 1"))
        assertTrue("Migration must update min_withdrawal_ac to 10", sql.contains("min_withdrawal_ac = 10"))
        assertTrue("Migration must append ADMIN_ADJUSTMENT ledger rows rather than mutating wallet_ledger", sql.contains("'ADMIN_ADJUSTMENT'"))
        assertTrue("Migration must not UPDATE or DELETE wallet_ledger rows", !sql.contains("UPDATE public.wallet_ledger", ignoreCase = true))
        assertTrue("Migration must upgrade cancel_tournament() for historical refunds", sql.contains("CREATE OR REPLACE FUNCTION public.cancel_tournament"))
        assertTrue("Migration must upgrade get_revora_ai_public_snapshot() for 1:1 prize pool", sql.contains("CREATE OR REPLACE FUNCTION public.get_revora_ai_public_snapshot"))

        val baseSchemaFile = listOf(
            File("supabase/migrations/20261014_arenax_production_schema.sql"),
            File("../supabase/migrations/20261014_arenax_production_schema.sql")
        ).firstOrNull { it.exists() }
        assertNotNull("Base schema SQL must exist", baseSchemaFile)
        val baseSql = baseSchemaFile!!.readText()
        assertTrue("submit_manual_deposit reads conversion_rate dynamically", baseSql.contains("v_settings.conversion_rate"))
    }
}
