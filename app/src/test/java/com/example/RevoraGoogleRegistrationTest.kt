package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.remote.auth.DefaultGoogleCredentialAuthenticator
import com.example.data.remote.auth.GoogleCredentialAuthenticator
import com.example.data.remote.auth.GoogleCredentialResult
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.AuthResult
import com.example.data.remote.supabase.GoogleAuthResult
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.data.repository.GoogleRegistrationStepResult
import com.example.ui.ArenaXApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraGoogleRegistrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: ArenaXDatabase
    private lateinit var fakeCredentialAuth: FakeGoogleCredentialAuthenticator
    private lateinit var fakeRemote: FakeGoogleSupabaseDataSource
    private lateinit var repo: ArenaXRepository
    private lateinit var viewModel: ArenaXViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeCredentialAuth = FakeGoogleCredentialAuthenticator()
        fakeRemote = FakeGoogleSupabaseDataSource()
        repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false,
            googleCredentialAuthenticator = fakeCredentialAuth
        )
        viewModel = ArenaXViewModel(repo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // 1. New Google user: Two-step flow (Google Auth -> Player Details -> Home)
    // -------------------------------------------------------------------------
    @Test
    fun test01_newGoogleAccount_twoStepRegistrationCompletesProfileAndEntersHome() {
        val newGoogleUuid = "11111111-2222-4333-8444-555555555555"
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "mock-google-id-token",
            rawNonce = "mock-raw-nonce",
            email = "Rookie.Player@gmail.com",
            displayName = "Rookie Gamer",
            avatarUrl = "https://lh3.googleusercontent.com/a/avatar"
        )
        fakeRemote.seedAuthAccount(
            userId = newGoogleUuid,
            email = "rookie.player@gmail.com",
            profile = UserDto(
                id = newGoogleUuid,
                email = "rookie.player@gmail.com",
                fullName = "Rookie Gamer",
                username = "player_11111111", // handle_new_auth_user() stub
                freeFireIgn = "Survivor",
                freeFireUid = "",
                mobileNumber = "",
                role = "PLAYER",
                walletBalance = 0
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        // Switch to CREATE ACCOUNT tab
        composeRule.onNodeWithTag("tab_signup").performClick()
        composeRule.waitForIdle()

        // Manual email & password registration inputs must NOT exist
        assertTrue(composeRule.onAllNodesWithTag("input_signup_email").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("input_signup_password").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("btn_google_signup").performScrollTo().assertIsDisplayed()

        // Step 1: Tap Continue with Google -> opens Step 2 form
        composeRule.onNodeWithTag("btn_google_signup").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.pendingGoogleRegistration.value != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("card_google_verified_account").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("text_google_verified_email", useUnmergedTree = true)
            .assertTextContains("rookie.player@gmail.com")

        // Fill remaining esports player details (Full Name & Username are already prefilled)
        composeRule.onNodeWithTag("input_signup_ign").performScrollTo().performTextInput("RVX_ROOKIE")
        composeRule.onNodeWithTag("input_signup_uid").performScrollTo().performTextInput("987654321")
        composeRule.onNodeWithTag("input_signup_mobile").performScrollTo().performTextInput("9876543210")
        composeRule.onNodeWithTag("input_signup_team").performScrollTo().performTextInput("Delta Squad")

        // Submit registration -> transitions directly to Home (bottom_nav_bar)
        composeRule.onNodeWithTag("btn_submit_signup").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.currentUser.value != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        val savedUser = viewModel.currentUser.value!!
        assertEquals(newGoogleUuid, savedUser.id)
        assertEquals("rookie.player@gmail.com", savedUser.email)
        assertEquals("RVX_ROOKIE", savedUser.freeFireIgn)
        assertEquals("987654321", savedUser.freeFireUid)
        assertEquals("9876543210", savedUser.mobileNumber)
        assertEquals("Delta Squad", savedUser.teamName)
        assertNull(viewModel.pendingGoogleRegistration.value)
    }

    // -------------------------------------------------------------------------
    // 2. Returning Google user: Goes straight to Home without overwriting profile
    // -------------------------------------------------------------------------
    @Test
    fun test02_loginTabGoogleButton_logsInReturningGoogleAccount() {
        val existingUuid = "22222222-3333-4444-8555-666666666666"
        val existingProfile = UserDto(
            id = existingUuid,
            email = "veteran@gmail.com",
            fullName = "Veteran Pro",
            username = "vet_pro",
            freeFireIgn = "RVX_VETERAN",
            freeFireUid = "777888999",
            preferredMode = "SQUAD",
            teamName = "Apex Wolves",
            mobileNumber = "9123456789",
            role = "PLAYER",
            walletBalance = 2500
        )
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "returning-login-token",
            rawNonce = "returning-login-nonce",
            email = "veteran@gmail.com"
        )
        fakeRemote.seedAuthAccount(existingUuid, "veteran@gmail.com", existingProfile)

        composeRule.setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_google_login")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.currentUser.value?.id == existingUuid
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        assertEquals(existingUuid, viewModel.currentUser.value?.id)
        assertNull(viewModel.pendingGoogleRegistration.value)
    }

    @Test
    fun test02_returningGoogleUser_logsInDirectlyWithoutReRegisteringOrOverwriting() = runBlocking {
        val existingUuid = "22222222-3333-4444-8555-666666666666"
        val existingProfile = UserDto(
            id = existingUuid,
            email = "veteran@gmail.com",
            fullName = "Veteran Pro",
            username = "vet_pro",
            freeFireIgn = "RVX_VETERAN",
            freeFireUid = "777888999",
            preferredMode = "SQUAD",
            teamName = "Apex Wolves",
            mobileNumber = "9123456789",
            role = "PLAYER",
            walletBalance = 2500, // 250.0 INR
            totalMatches = 42,
            totalKills = 188,
            booyahCount = 11
        )
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "returning-token",
            rawNonce = "returning-nonce",
            email = "veteran@gmail.com",
            displayName = "Changed Google Name",
            avatarUrl = "https://lh3.googleusercontent.com/new-avatar"
        )
        fakeRemote.seedAuthAccount(existingUuid, "veteran@gmail.com", existingProfile)

        val stepRes = repo.initiateGoogleRegistration(context)
        assertTrue(stepRes is GoogleRegistrationStepResult.ReturningUserLoggedIn)
        assertNull(repo.pendingGoogleRegistration.value)

        val loggedIn = repo.sessionUser.value!!
        assertEquals(existingUuid, loggedIn.id)
        assertEquals("RVX_VETERAN", loggedIn.freeFireIgn)
        assertEquals("777888999", loggedIn.freeFireUid)
        assertEquals(250.0, loggedIn.walletBalance, 0.001)
        assertEquals(42, loggedIn.totalMatches)
        assertEquals(0, fakeRemote.profileCompletionCallCount)
    }

    // -------------------------------------------------------------------------
    // 3. Registration form validation (Username, IGN/UID, 10-digit Mobile)
    // -------------------------------------------------------------------------
    @Test
    fun test03_registrationValidation_enforcesRequiredFieldsAndFormats() = runBlocking {
        val uid = "33333333-4444-4555-8666-777777777777"
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "tok-3",
            rawNonce = "nonce-3",
            email = "validator@gmail.com",
            displayName = "Val User"
        )
        fakeRemote.seedAuthAccount(
            uid,
            "validator@gmail.com",
            UserDto(
                id = uid,
                email = "validator@gmail.com",
                fullName = "Val User",
                username = "player_33333333",
                freeFireIgn = "Survivor",
                freeFireUid = ""
            )
        )
        repo.initiateGoogleRegistration(context)

        // Blank fullName
        val blankName = repo.completeGoogleRegistration("", "val_user", "IGN1", "112233", "SQUAD", "", "9876543210")
        assertTrue(blankName is AuthResult.Error)
        assertTrue((blankName as AuthResult.Error).message.contains("Full Name"))

        // Too short username
        val shortUser = repo.completeGoogleRegistration("Val User", "ab", "IGN1", "112233", "SQUAD", "", "9876543210")
        assertTrue(shortUser is AuthResult.Error)
        assertTrue((shortUser as AuthResult.Error).message.contains("3-24"))

        // Invalid mobile
        val badMobile = repo.completeGoogleRegistration("Val User", "val_user", "IGN1", "112233", "SQUAD", "", "12345")
        assertTrue(badMobile is AuthResult.Error)
        assertTrue((badMobile as AuthResult.Error).message.contains("10-digit"))

        // Valid +91 prefixed mobile normalizes cleanly
        val valid = repo.completeGoogleRegistration("Val User", "val_user", "IGN1", "112233", "SQUAD", "", "+91 98765-43210")
        assertTrue(valid is AuthResult.Authenticated)
        assertEquals("9876543210", repo.sessionUser.value?.mobileNumber)
    }

    // -------------------------------------------------------------------------
    // 4. Duplicate username rejection & existing profile overwrite protection
    // -------------------------------------------------------------------------
    @Test
    fun test04_duplicateUsernameRejectedAndExistingProfileProtectedFromOverwrite() = runBlocking {
        val takenUid = "44444444-1111-4111-8111-111111111111"
        val newUid = "44444444-2222-4222-8222-222222222222"
        fakeRemote.seedExistingUsername(takenUid, "taken_legend")

        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "tok-4",
            rawNonce = "nonce-4",
            email = "newplayer4@gmail.com",
            displayName = "New Player"
        )
        fakeRemote.seedAuthAccount(
            newUid,
            "newplayer4@gmail.com",
            UserDto(
                id = newUid,
                email = "newplayer4@gmail.com",
                fullName = "New Player",
                username = "player_44444444",
                freeFireIgn = "Survivor",
                freeFireUid = ""
            )
        )
        repo.initiateGoogleRegistration(context)

        val dupRes = repo.completeGoogleRegistration(
            fullName = "New Player",
            username = "TAKEN_LEGEND",
            ign = "RVX_FOUR",
            uid = "445566",
            mode = "SQUAD",
            teamName = "",
            mobileNumber = "9988776655"
        )
        assertTrue(dupRes is AuthResult.Error)
        assertTrue((dupRes as AuthResult.Error).message.contains("already taken"))
        assertNotNull("Candidate must remain active for username correction", repo.pendingGoogleRegistration.value)

        // Succeed with unique username
        val okRes = repo.completeGoogleRegistration(
            fullName = "New Player",
            username = "unique_legend_04",
            ign = "RVX_FOUR",
            uid = "445566",
            mode = "SQUAD",
            teamName = "Alpha",
            mobileNumber = "9988776655"
        )
        assertTrue(okRes is AuthResult.Authenticated)

        // Calling completeGoogleRegistration again for already completed profile must NOT overwrite original fields
        val secondAttempt = fakeRemote.completeGoogleRegistrationProfile(
            userId = newUid,
            fullName = "Hijack Name",
            username = "hijack_user",
            ign = "HIJACK_IGN",
            uid = "000000",
            mode = "SOLO",
            teamName = "Hijack Team",
            mobileNumber = "9000000000"
        )
        assertTrue(secondAttempt is AuthResult.Authenticated)
        assertEquals("RVX_FOUR", (secondAttempt as AuthResult.Authenticated).user.freeFireIgn)
        assertEquals("unique_legend_04", secondAttempt.user.username)
    }

    // -------------------------------------------------------------------------
    // 5. Email/Password collision protection (no silent auto-merge)
    // -------------------------------------------------------------------------
    @Test
    fun test05_existingEmailPasswordCollision_blocksMergeAndSwitchesToLoginWithEmailPrefilled() {
        val collisionEmail = "legacy.email@gmail.com"
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success(
            idToken = "tok-collision",
            rawNonce = "nonce-collision",
            email = collisionEmail,
            displayName = "Legacy User"
        )
        fakeRemote.seedEmailPasswordCollision(
            email = collisionEmail,
            message = "An account with $collisionEmail is already registered with Email & Password. Please switch to 'LOG IN' and sign in with your password."
        )

        composeRule.setContent {
            MyApplicationTheme {
                AuthScreen(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_signup").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_google_signup").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.googleCollisionEmail.value == collisionEmail
        }
        composeRule.waitForIdle()

        assertNull(viewModel.currentUser.value)
        assertNull(viewModel.pendingGoogleRegistration.value)
        assertTrue("Credential state should be cleared on collision", fakeCredentialAuth.clearCalls > 0)
        assertTrue(viewModel.authError.value.orEmpty().contains("LOG IN"))

        // Clicking shortcut switches back to LOG IN and prefills the email field
        composeRule.onNodeWithTag("btn_switch_to_login_on_collision").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_login_email").assertIsDisplayed()
        composeRule.onNodeWithTag("input_login_email").assertTextContains(collisionEmail)
    }

    // -------------------------------------------------------------------------
    // 6. Existing Email/Password login and Forgot Password recovery remain unchanged
    // -------------------------------------------------------------------------
    @Test
    fun test06_existingEmailPasswordLoginAndPasswordRecovery_remainIntact() {
        val emailUserUuid = "66666666-6666-4666-8666-666666666666"
        fakeRemote.seedEmailLoginAccount(
            email = "classic@revora.gg",
            password = "Password123",
            profile = UserDto(
                id = emailUserUuid,
                email = "classic@revora.gg",
                fullName = "Classic Player",
                username = "classic_pro",
                freeFireIgn = "RVX_CLASSIC",
                freeFireUid = "600600",
                mobileNumber = "9111111111"
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        // Forgot password flow still works untouched
        composeRule.onNodeWithTag("input_login_email").performTextInput("classic@revora.gg")
        composeRule.onNodeWithText("Forgot Password?").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.authSuccessMessage.value != null
        }
        assertEquals("classic@revora.gg", fakeRemote.lastPasswordResetEmail)

        // Email & password login still works untouched
        composeRule.onNodeWithTag("input_login_password").performTextInput("Password123")
        composeRule.onNodeWithTag("btn_submit_login").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            viewModel.currentUser.value != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        assertEquals(emailUserUuid, viewModel.currentUser.value?.id)
    }

    // -------------------------------------------------------------------------
    // 7. Logout, app restart, complete restore & incomplete registration resume
    // -------------------------------------------------------------------------
    @Test
    fun test07_restartResumesIncompleteGoogleRegistration_andLogoutClearsCredentialState() = runBlocking {
        val incompleteUid = "77777777-7777-4777-8777-777777777777"
        val stubProfile = UserDto(
            id = incompleteUid,
            email = "halffinished@gmail.com",
            fullName = "Half Finished",
            username = "player_77777777",
            freeFireIgn = "Survivor",
            freeFireUid = "",
            mobileNumber = ""
        )
        fakeRemote.seedActiveRestorableSession(stubProfile)

        // Simulate app restart with active Supabase session but incomplete profile
        repo.restoreSession()

        assertNull("Incomplete Google user must NOT enter Home", repo.sessionUser.value)
        assertNull("Room must not hold logged-in user for incomplete Google profile", db.arenaXDao().getCurrentUserOnce())
        val resumed = repo.pendingGoogleRegistration.value
        assertNotNull("Incomplete Google session must auto-resume Step 2", resumed)
        assertTrue(resumed!!.isResumedSession)
        assertEquals("halffinished@gmail.com", resumed.verifiedEmail)

        // Render AuthScreen -> should automatically open CREATE ACCOUNT Step 2
        composeRule.setContent {
            MyApplicationTheme {
                AuthScreen(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_google_verified_account").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("text_google_verified_email", useUnmergedTree = true)
            .assertTextContains("halffinished@gmail.com")

        // Complete Step 2 -> logged in; then verify complete session restores on restart
        val completed = repo.completeGoogleRegistration(
            fullName = "Half Finished",
            username = "finished_pro",
            ign = "RVX_DONE",
            uid = "707070",
            mode = "SQUAD",
            teamName = "",
            mobileNumber = "9777777777"
        )
        assertTrue(completed is AuthResult.Authenticated)

        val repoAfterRestart = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false,
            googleCredentialAuthenticator = fakeCredentialAuth
        )
        repoAfterRestart.restoreSession()
        assertNotNull(repoAfterRestart.sessionUser.value)
        assertNull(repoAfterRestart.pendingGoogleRegistration.value)

        // Logout clears session, pending state, and Credential Manager state
        repoAfterRestart.logout(context)
        assertNull(repoAfterRestart.sessionUser.value)
        assertNull(repoAfterRestart.pendingGoogleRegistration.value)
        assertNull(db.arenaXDao().getCurrentUserOnce())
        assertTrue(fakeRemote.signOutCalls > 0)
        assertTrue(fakeCredentialAuth.clearCalls > 0)
    }

    // -------------------------------------------------------------------------
    // 8. Cancelled Google auth prompt handled gracefully without error noise
    // -------------------------------------------------------------------------
    @Test
    fun test08_cancelledGoogleAuth_resetsLoadingWithoutErrorMessage() {
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Cancelled

        composeRule.setContent {
            MyApplicationTheme {
                AuthScreen(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_signup").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_google_signup").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            ShadowLooper.idleMainLooper()
            !viewModel.isAuthLoading.value && fakeCredentialAuth.requestCalls > 0
        }
        composeRule.waitForIdle()

        assertNull(viewModel.authError.value)
        assertNull(viewModel.pendingGoogleRegistration.value)
        assertNull(viewModel.currentUser.value)
    }

    // -------------------------------------------------------------------------
    // 9. Network failure, placeholder client ID & SHA-256 nonce generation
    // -------------------------------------------------------------------------
    @Test
    fun test09_networkFailuresPreservedStateAndCryptographicNonceGeneration(): Unit = runBlocking {
        // Unconfigured/placeholder GOOGLE_WEB_CLIENT_ID fails cleanly without crashing
        val unconfiguredAuthenticator = DefaultGoogleCredentialAuthenticator(
            webClientIdProvider = { "your-google-web-client-id.apps.googleusercontent.com" },
            isConfiguredProvider = { false }
        )
        val unconfiguredRes = unconfiguredAuthenticator.requestGoogleIdToken(context)
        assertTrue(unconfiguredRes is GoogleCredentialResult.Error)
        assertTrue((unconfiguredRes as GoogleCredentialResult.Error).message.contains("GOOGLE_WEB_CLIENT_ID"))

        // Nonce generation produces cryptographically matched raw + SHA-256 hex digest
        val (raw1, hash1) = DefaultGoogleCredentialAuthenticator.generateNoncePair()
        val (raw2, _) = DefaultGoogleCredentialAuthenticator.generateNoncePair()
        assertNotEquals(raw1, raw2)
        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(raw1.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expectedHash, hash1)

        // Network failure during Supabase ID token exchange
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success("tok", "nonce", "netfail@gmail.com")
        fakeRemote.nextGoogleAuthError = "Network connection error. Please check your internet connection."
        val netErr = repo.initiateGoogleRegistration(context)
        assertTrue(netErr is GoogleRegistrationStepResult.Error)
        assertTrue((netErr as GoogleRegistrationStepResult.Error).message.contains("Network"))

        // Network failure during Step 2 submission preserves pendingGoogleRegistration so user doesn't lose progress
        fakeRemote.nextGoogleAuthError = null
        val uid = "99999999-9999-4999-8999-999999999999"
        fakeRemote.seedAuthAccount(
            uid,
            "netfail@gmail.com",
            UserDto(id = uid, email = "netfail@gmail.com", freeFireIgn = "Survivor", freeFireUid = "")
        )
        repo.initiateGoogleRegistration(context)
        fakeRemote.nextProfileCompletionNetworkError =
            "Network connection error while saving your registration. Please check your internet and try again."

        val step2Err = repo.completeGoogleRegistration(
            fullName = "Net Player",
            username = "net_player",
            ign = "RVX_NET",
            uid = "909090",
            mode = "SQUAD",
            teamName = "",
            mobileNumber = "9898989898"
        )
        assertTrue(step2Err is AuthResult.Error)
        assertNotNull(repo.pendingGoogleRegistration.value)
        Unit
    }

    // -------------------------------------------------------------------------
    // 10. Switching Google account clears temporary auth session cleanly
    // -------------------------------------------------------------------------
    @Test
    fun test10_switchGoogleAccount_returnsToStep1AndClearsTempSession() = runBlocking {
        val uid = "10101010-1010-4010-8010-101010101010"
        fakeCredentialAuth.nextResult = GoogleCredentialResult.Success("tok-10", "nonce-10", "first@gmail.com")
        fakeRemote.seedAuthAccount(
            uid,
            "first@gmail.com",
            UserDto(id = uid, email = "first@gmail.com", freeFireIgn = "Survivor", freeFireUid = "")
        )

        repo.initiateGoogleRegistration(context)
        assertNotNull(repo.pendingGoogleRegistration.value)

        repo.switchGoogleAccountForRegistration(context)
        assertNull(repo.pendingGoogleRegistration.value)
        assertTrue(fakeRemote.signOutCalls > 0)
        assertTrue(fakeCredentialAuth.clearCalls > 0)
    }

    // =========================================================================
    // Test Doubles
    // =========================================================================
    private class FakeGoogleCredentialAuthenticator : GoogleCredentialAuthenticator {
        var nextResult: GoogleCredentialResult = GoogleCredentialResult.Cancelled
        var requestCalls: Int = 0
        var clearCalls: Int = 0

        override suspend fun requestGoogleIdToken(context: Context): GoogleCredentialResult {
            requestCalls++
            return nextResult
        }

        override suspend fun clearCredentialState(context: Context) {
            clearCalls++
        }
    }

    private class FakeGoogleSupabaseDataSource : SupabaseDataSource() {
        private val accountsByEmail = mutableMapOf<String, UserDto>()
        private val accountsById = mutableMapOf<String, UserDto>()
        private val emailPasswords = mutableMapOf<String, Pair<String, UserDto>>()
        private val collisions = mutableMapOf<String, String>()
        private val existingUsernames = mutableMapOf<String, String>() // lowerUsername -> ownerId
        private var currentSessionUserId: String? = null

        var nextGoogleAuthError: String? = null
        var nextProfileCompletionNetworkError: String? = null
        var profileCompletionCallCount: Int = 0
        var signOutCalls: Int = 0
        var lastPasswordResetEmail: String? = null

        fun seedAuthAccount(userId: String, email: String, profile: UserDto) {
            val lower = email.lowercase()
            accountsByEmail[lower] = profile
            accountsById[userId] = profile
            profile.username?.takeIf { it.isNotBlank() }?.let {
                existingUsernames[it.lowercase()] = userId
            }
        }

        fun seedEmailPasswordCollision(email: String, message: String) {
            collisions[email.lowercase()] = message
        }

        fun seedEmailLoginAccount(email: String, password: String, profile: UserDto) {
            emailPasswords[email.lowercase()] = password to profile
            accountsById[profile.id] = profile
        }

        fun seedExistingUsername(ownerId: String, username: String) {
            existingUsernames[username.lowercase()] = ownerId
        }

        fun seedActiveRestorableSession(profile: UserDto) {
            accountsById[profile.id] = profile
            accountsByEmail[profile.email.lowercase()] = profile
            currentSessionUserId = profile.id
        }

        override suspend fun hasActiveSession(): Boolean = currentSessionUserId != null

        override suspend fun restoreSession(): UserDto? =
            currentSessionUserId?.let { accountsById[it] }

        override suspend fun getUserProfile(userId: String): UserDto? = accountsById[userId]

        override suspend fun signOut() {
            signOutCalls++
            currentSessionUserId = null
        }

        override suspend fun signIn(email: String, pass: String): AuthResult {
            val pair = emailPasswords[email.trim().lowercase()]
                ?: return AuthResult.Error("Invalid email or password.")
            if (pair.first != pass) return AuthResult.Error("Invalid email or password.")
            currentSessionUserId = pair.second.id
            return AuthResult.Authenticated(pair.second)
        }

        override suspend fun sendPasswordResetEmail(email: String): Result<String> {
            lastPasswordResetEmail = email.trim().lowercase()
            return Result.success("Password reset link sent to $lastPasswordResetEmail.")
        }

        override suspend fun signInWithGoogleIdToken(
            idToken: String,
            rawNonce: String,
            fallbackEmail: String,
            fallbackName: String,
            fallbackAvatarUrl: String
        ): GoogleAuthResult {
            nextGoogleAuthError?.let { return GoogleAuthResult.Error(it) }
            val cleanEmail = fallbackEmail.trim().lowercase()
            collisions[cleanEmail]?.let { msg ->
                currentSessionUserId = null
                return GoogleAuthResult.EmailAccountCollision(cleanEmail, msg)
            }
            val existing = accountsByEmail[cleanEmail]
                ?: return GoogleAuthResult.Error("Unexpected test account not seeded: $cleanEmail")
            currentSessionUserId = existing.id
            if (isUserProfileRegistrationComplete(existing)) {
                return GoogleAuthResult.ReturningUser(existing)
            }
            return GoogleAuthResult.NeedsProfileCompletion(
                buildPendingGoogleCandidate(existing, isResumedSession = false)
            )
        }

        override suspend fun isUsernameAvailableForUser(
            username: String,
            currentUserId: String
        ): Result<Boolean> {
            val owner = existingUsernames[username.trim().lowercase()]
            return Result.success(owner == null || owner == currentUserId)
        }

        override suspend fun completeGoogleRegistrationProfile(
            userId: String,
            fullName: String,
            username: String,
            ign: String,
            uid: String,
            mode: String,
            teamName: String,
            mobileNumber: String,
            avatarUrl: String
        ): AuthResult {
            profileCompletionCallCount++
            nextProfileCompletionNetworkError?.let { return AuthResult.Error(it) }
            val cleanFullName = fullName.trim()
            val cleanUsername = username.trim()
            val cleanIgn = ign.trim()
            val cleanUid = uid.trim()
            val digits = mobileNumber.filter { it.isDigit() }
            val finalMobile = if (digits.length == 12 && digits.startsWith("91")) digits.substring(2) else digits

            if (cleanFullName.isBlank()) return AuthResult.Error("Full Name is required.")
            if (cleanUsername.length < 3 || !cleanUsername.matches(Regex("^[a-zA-Z0-9_-]{3,24}$"))) {
                return AuthResult.Error("Revora Username must be 3-24 characters using only letters, numbers, underscores (_), or hyphens (-).")
            }
            if (cleanIgn.isBlank() || cleanUid.isBlank()) {
                return AuthResult.Error("Player IGN and Game UID are required.")
            }
            if (finalMobile.length != 10) {
                return AuthResult.Error("Please enter a valid 10-digit mobile number.")
            }

            val existing = accountsById[userId]
                ?: return AuthResult.Error("Your Google verification session expired. Please verify with Google again.")
            if (isUserProfileRegistrationComplete(existing)) {
                return AuthResult.Authenticated(existing)
            }

            val available = isUsernameAvailableForUser(cleanUsername, userId).getOrDefault(true)
            if (!available) {
                return AuthResult.Error("Username '$cleanUsername' is already taken. Please choose a different Revora username.")
            }

            val updated = existing.copy(
                fullName = cleanFullName,
                username = cleanUsername,
                freeFireIgn = cleanIgn,
                freeFireUid = cleanUid,
                preferredMode = mode.trim().ifBlank { "SQUAD" },
                teamName = teamName.trim(),
                mobileNumber = finalMobile,
                avatarUrl = existing.avatarUrl.orEmpty().ifBlank { avatarUrl }
            )
            accountsById[userId] = updated
            accountsByEmail[updated.email.lowercase()] = updated
            existingUsernames[cleanUsername.lowercase()] = userId
            return AuthResult.Authenticated(updated)
        }
    }
}
