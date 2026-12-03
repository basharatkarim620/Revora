package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testMainActivityComposesAndIdles() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().printToLog("COMPOSE_TREE")
    }

    @Test
    @Config(qualifiers = "xxhdpi")
    fun testMainActivityLaunchOnXxhdpi() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "xxxhdpi")
    fun testMainActivityLaunchOnXxxhdpi() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
    }

    @Test
    fun testDatabaseSelfHealsWhenPhoneHasIncompatibleVersion10Schema() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        runCatching { com.example.data.local.ArenaXDatabase.getInstance(context).close() }
        context.deleteDatabase("arenax_database.db")

        // Simulate a phone with an older v10 SQLite file whose identity hash or table schema does not match
        val rawDbFile = context.getDatabasePath("arenax_database.db")
        rawDbFile.parentFile?.mkdirs()
        val staleV10Db = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(rawDbFile, null)
        staleV10Db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
        staleV10Db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, 'stale_v10_hash_from_old_apk')")
        staleV10Db.execSQL("CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY NOT NULL)")
        staleV10Db.version = 10
        staleV10Db.close()

        val healedDb = com.example.data.local.ArenaXDatabase.getInstance(context)
        assertNotNull(healedDb)
        assertNotNull(healedDb.arenaXDao())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TournamentDetailDialogRobolectricTest {

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun testSmallScreenScreenshotCaseAndBothButtonsVisible() {
        val rawJson = """{
  "enable_placement_rewards": true,
  "placement_rewards": {"1":3000,"2":0,"3":0},
  "enable_per_kill_reward": true,
  "per_kill_ac": 50,
  "per_kill_cap": 40,
  "notes": "Calculated per verified kill up to configured limit. Paid post-match verification."
}"""
        val tournament = com.example.data.remote.dto.TournamentDto(
            id = "tour-ms-s1-duo",
            title = "MS S1 DUO (PRO)",
            gameMode = "DUO",
            map = "BERMUDA",
            entryFeeAc = 300,
            prizePoolAc = 3000,
            perKillAc = 50,
            maxSlots = 24,
            registeredSlots = 1,
            status = "REGISTRATION_OPEN",
            startTime = "2026-11-22T13:30:00Z",
            rules = (1..15).joinToString("\n") { "$it. Official tournament rule line $it for scroll testing." },
            rewardNotes = rawJson
        ).toEntity()

        var joinClicked = false
        var viewCredentialsClicked = false
        val isJoinedState = androidx.compose.runtime.mutableStateOf(false)
        val tourState = androidx.compose.runtime.mutableStateOf(tournament)

        composeRule.setContent {
            com.example.ui.theme.MyApplicationTheme {
                com.example.ui.components.TournamentDetailDialog(
                    tournament = tourState.value,
                    isJoined = isJoinedState.value,
                    onDismiss = {},
                    onJoinClick = { joinClicked = true },
                    onViewRoomClick = { viewCredentialsClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Dynamic prize pool matches organiser configuration (₹3000 1st place, 1 AC = ₹1)
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("text_total_prize_pool"), useUnmergedTree = true)
            .assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Total: ₹3000"), useUnmergedTree = true)
            .assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_1"), useUnmergedTree = true)
            .assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_2"), useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNode(androidx.compose.ui.test.hasText("₹180"), useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNode(androidx.compose.ui.test.hasText("₹75"), useUnmergedTree = true)
            .assertDoesNotExist()

        // 2. Clean human-readable per-kill bounty without raw JSON
        composeRule.onNode(
            androidx.compose.ui.test.hasText("Earn ₹50 for every confirmed kill. Maximum 40 kills."),
            useUnmergedTree = true
        ).assertExists()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("enable_placement_rewards", substring = true),
            useUnmergedTree = true
        ).assertDoesNotExist()

        // 3. Phase 8: Before registration, Join Tournament is visible & clickable; View Credentials is NOT shown before registration
        val joinNode = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_dialog_join_tournament"))
        joinNode.assertIsDisplayed()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_dialog_view_room")).assertDoesNotExist()

        joinNode.performClick()
        org.junit.Assert.assertTrue(joinClicked)

        // 4. Phase 8: After registration before room release -> Waiting for Credentials is shown
        isJoinedState.value = true
        composeRule.waitForIdle()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_dialog_waiting_credentials")).assertIsDisplayed()

        // 5. Phase 8: After room credentials published -> View Credentials is shown & clickable
        tourState.value = tournament.copy(roomReleased = true)
        composeRule.waitForIdle()
        val viewRoomNode = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_dialog_view_room"))
        viewRoomNode.assertIsDisplayed()
        viewRoomNode.performClick()
        org.junit.Assert.assertTrue(viewCredentialsClicked)
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun testLargeScreenMultiRankAndPlacementOnlyConfigurations() {
        val currentTourState = androidx.compose.runtime.mutableStateOf(
            com.example.data.remote.dto.TournamentDto(
                id = "tour-multi",
                title = "Pro Squad Invitational",
                gameMode = "SQUAD",
                map = "PURGATORY",
                entryFeeAc = 500,
                prizePoolAc = 10000,
                perKillAc = 100,
                maxSlots = 12,
                registeredSlots = 4,
                status = "REGISTRATION_OPEN",
                startTime = "2026-11-22T13:30:00Z",
                rewardNotes = com.example.util.TournamentRewardConfig(
                    enablePlacementRewards = true,
                    placementRewards = mapOf(1 to 5000, 2 to 3000, 3 to 2000),
                    enablePerKillReward = true,
                    perKillAc = 100,
                    maxEligibleKillsCap = 25,
                    notes = "Verified customs"
                ).toJsonString()
            ).toEntity()
        )

        composeRule.setContent {
            com.example.ui.theme.MyApplicationTheme {
                com.example.ui.components.TournamentDetailDialog(
                    tournament = currentTourState.value,
                    isJoined = false,
                    onDismiss = {},
                    onJoinClick = {},
                    onViewRoomClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify 1st (₹5000), 2nd (₹3000), 3rd (₹2000) + Per Kill (₹100) + Total (₹10000)
        composeRule.onNode(androidx.compose.ui.test.hasText("Total: ₹10000"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_1"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_2"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_3"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_per_kill"), useUnmergedTree = true).assertExists()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("Earn ₹100 for every confirmed kill. Maximum 25 kills."),
            useUnmergedTree = true
        ).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_dialog_join_tournament")).assertIsDisplayed()

        // Switch to a Placement-Only tournament (no per-kill reward)
        currentTourState.value = com.example.data.remote.dto.TournamentDto(
            id = "tour-placement-only",
            title = "Placement Only Finals",
            gameMode = "SOLO",
            map = "BERMUDA",
            entryFeeAc = 200,
            prizePoolAc = 6000,
            perKillAc = 0,
            maxSlots = 48,
            registeredSlots = 10,
            status = "REGISTRATION_OPEN",
            startTime = "2026-11-22T13:30:00Z",
            rewardNotes = com.example.util.TournamentRewardConfig(
                enablePlacementRewards = true,
                placementRewards = mapOf(1 to 4000, 2 to 2000),
                enablePerKillReward = false,
                perKillAc = 0,
                maxEligibleKillsCap = 0,
                notes = "Placement rewards only"
            ).toJsonString()
        ).toEntity()
        composeRule.waitForIdle()

        composeRule.onNode(androidx.compose.ui.test.hasText("Total: ₹6000"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_1"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_rank_2"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("prize_item_per_kill"), useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("card_per_kill_bounty"), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun testRoomCredentialsSheetSmallScreenJoinButtonAndCopyButtonsVisibleWithoutScrolling() {
        val releasedTour = com.example.data.remote.dto.TournamentDto(
            id = "tour-room-small",
            title = "MS S1 DUO (PRO)",
            gameMode = "DUO",
            map = "BERMUDA",
            entryFeeAc = 300,
            prizePoolAc = 3000,
            perKillAc = 50,
            maxSlots = 24,
            registeredSlots = 12,
            status = "ROOM_RELEASED",
            startTime = "2026-11-22T13:30:00Z",
            roomId = "99887766",
            roomPassword = "7744"
        ).toEntity().copy(roomReleased = true)

        var lastFeedback = ""
        var dismissed = false

        composeRule.setContent {
            com.example.ui.theme.MyApplicationTheme {
                com.example.ui.components.RoomCredentialsSheet(
                    tournament = releasedTour,
                    slotNumber = 7,
                    matchName = "Finals Match 1",
                    onDismiss = { dismissed = true },
                    onCopyFeedback = { lastFeedback = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Verify tournament title, slot, Room ID & Password values exist
        composeRule.onNode(androidx.compose.ui.test.hasText("MS S1 DUO (PRO)"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Slot #7 in Custom Lobby"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("99887766"), useUnmergedTree = true).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("7744"), useUnmergedTree = true).assertExists()

        // Copy buttons and sticky bottom bar buttons (JOIN ROOM & CLOSE) must be visible immediately on small screen
        val copyIdBtn = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_copy_room_id"))
        val copyPassBtn = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_copy_room_pass"))
        val joinRoomBtn = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_join_room_action"))
        val closeBtn = composeRule.onNode(androidx.compose.ui.test.hasTestTag("btn_close_room_dialog"))

        copyIdBtn.assertIsDisplayed()
        copyPassBtn.assertIsDisplayed()
        joinRoomBtn.assertIsDisplayed()
        closeBtn.assertIsDisplayed()

        copyIdBtn.performClick()
        org.junit.Assert.assertTrue(lastFeedback.contains("Room ID copied"))

        copyPassBtn.performClick()
        org.junit.Assert.assertTrue(lastFeedback.contains("Room Password copied"))

        joinRoomBtn.performClick()
        org.junit.Assert.assertTrue(lastFeedback.contains("99887766"))

        closeBtn.performClick()
        org.junit.Assert.assertTrue(dismissed)
    }

    @Test
    fun testTransientNetworkErrorDoesNotInvalidateSession() {
        val timeoutErr = java.net.SocketTimeoutException("Read timed out")
        val unknownHostErr = java.net.UnknownHostException("Unable to resolve host example-project.supabase.co")
        val invalidRefreshErr = IllegalStateException("invalid_grant: Invalid Refresh Token: Refresh Token Not Found")

        org.junit.Assert.assertTrue(com.example.data.remote.SupabaseClientProvider.isTransientNetworkError(timeoutErr))
        org.junit.Assert.assertTrue(com.example.data.remote.SupabaseClientProvider.isTransientNetworkError(unknownHostErr))
        org.junit.Assert.assertFalse(com.example.data.remote.SupabaseClientProvider.isTransientNetworkError(invalidRefreshErr))
        org.junit.Assert.assertTrue(com.example.data.remote.SupabaseClientProvider.isInvalidRefreshTokenError(invalidRefreshErr.message))
    }
}

