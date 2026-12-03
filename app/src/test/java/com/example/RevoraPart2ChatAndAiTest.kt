package com.example

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.ModerationStatusDto
import com.example.data.remote.dto.RevoraAiResponseDto
import com.example.data.remote.dto.RevoraAiTurnDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.ui.screens.SquadAndChatScreen
import com.example.ui.theme.MyApplicationTheme
import androidx.lifecycle.viewModelScope
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.ui.viewmodel.ChatNavigationDestination
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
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
class RevoraPart2ChatAndAiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: ArenaXDatabase
    private lateinit var fakeRemote: FakePart2SupabaseDataSource
    private lateinit var repository: ArenaXRepository
    private lateinit var viewModel: ArenaXViewModel

    private val currentUserId = "1111aaaa-1111-4111-8111-111111111111"
    private val currentUserIgn = "BlazeIGL"
    private val adminUserId = "2222bbbb-2222-4222-8222-222222222222"
    private val peerUserId = "3333cccc-3333-4333-8333-333333333333"
    private val peerUserIgn = "ViperSniper"
    private val squadId = "4444dddd-4444-4444-8444-444444444444"

    private class FakePart2SupabaseDataSource : SupabaseDataSource() {
        data class CapturedAiCall(
            val question: String,
            val language: String,
            val history: List<RevoraAiTurnDto>
        )

        val aiCalls = mutableListOf<CapturedAiCall>()
        val sentMessages = mutableListOf<ChatMessageDto>()
        var failNextAiCall: Boolean = false
        var nextAiFailureException: Throwable? = null
        var deferredAiGate: CompletableDeferred<Unit>? = null
        var healthResult: Result<RevoraAiResponseDto> = Result.success(
            RevoraAiResponseDto(
                success = true,
                status = "ok",
                readOnly = true,
                providerConfigured = true,
                liveTournamentsCount = 2,
                liveChampionshipsCount = 1
            )
        )

        override suspend fun hasActiveSession(): Boolean = true

        override suspend fun fetchMyModerationStatus(): Result<ModerationStatusDto> =
            Result.success(ModerationStatusDto.active("1111aaaa-1111-4111-8111-111111111111"))

        override suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> {
            sentMessages.add(message)
            return Result.success(message)
        }

        override suspend fun checkRevoraAiHealth(): Result<RevoraAiResponseDto> = healthResult

        override suspend fun askRevoraAi(
            question: String,
            language: String,
            history: List<RevoraAiTurnDto>
        ): Result<RevoraAiResponseDto> {
            aiCalls.add(CapturedAiCall(question = question, language = language, history = history))
            deferredAiGate?.await()
            nextAiFailureException?.let { err ->
                nextAiFailureException = null
                return Result.failure(err)
            }
            if (failNextAiCall) {
                failNextAiCall = false
                return Result.failure(Exception("Temporary AI network timeout"))
            }
            val normalizedLang = language.trim().lowercase()
            val resolvedLang = when (normalizedLang) {
                "hi" -> "hi"
                "hinglish" -> "hinglish"
                "auto" -> if (question.contains("kab", ignoreCase = true) || question.contains("kya", ignoreCase = true)) "hinglish" else "en"
                else -> "en"
            }
            val answer = when (resolvedLang) {
                "hi" -> "लाइव अपडेट: 2 BR Squad टूर्नामेंट ओपन हैं। Rusher + IGL तालमेल बनाए रखें।"
                "hinglish" -> "Live Update: Aapka next match 8:00 PM IST par hai. Rusher aur Support utility sync rakho."
                else -> "Live Revora Status: 2 BR Squad tournaments open. Sync Rusher entry with Support utility."
            }
            return Result.success(
                RevoraAiResponseDto(
                    success = true,
                    status = "ok",
                    answer = answer,
                    language = resolvedLang,
                    readOnly = true,
                    providerConfigured = true,
                    mode = "gemini_live_context",
                    liveTournamentsCount = 2,
                    liveChampionshipsCount = 1
                )
            )
        }
    }

    @Before
    fun setUp() = runBlocking {
        SupabaseConfig.clearConversationSeenForTesting()
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = androidx.room.Room.inMemoryDatabaseBuilder(app, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dao = db.arenaXDao()
        dao.insertUser(
            UserEntity(
                id = currentUserId,
                fullName = "Blaze Leader",
                username = "blaze_igl",
                email = "blaze@revora.app",
                freeFireIgn = currentUserIgn,
                freeFireUid = "90011223",
                preferredMode = "BR Squad",
                teamName = "Inferno Esport",
                role = "PLAYER",
                isLoggedIn = true
            )
        )

        dao.insertTeam(
            TeamEntity(
                id = squadId,
                name = "Inferno Esport",
                tag = "INF",
                leaderIgn = currentUserIgn,
                leaderUserId = currentUserId,
                createdAt = System.currentTimeMillis()
            )
        )
        dao.insertTeamMember(
            TeamMemberEntity(
                id = "tm-part2-1",
                teamId = squadId,
                userId = currentUserId,
                ign = currentUserIgn,
                uid = "90011223",
                role = "LEADER"
            )
        )

        // Global chat: admin announcement + own message to verify ADMIN badge and Sent status
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "global-admin-1",
                channelType = "GLOBAL",
                channelId = "global_community",
                senderId = adminUserId,
                senderName = "RevoraMarshal",
                senderRole = "admin",
                message = "Check-in opens 15 minutes before BR Squad Finals.",
                timestamp = System.currentTimeMillis() - 90_000L
            )
        )
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "global-own-1",
                channelType = "GLOBAL",
                channelId = "global_community",
                senderId = currentUserId,
                senderName = currentUserIgn,
                senderRole = "PLAYER",
                message = "Squad INF ready for lobby!",
                timestamp = System.currentTimeMillis() - 30_000L
            )
        )

        // Personal chat message
        val dmChannel = SupabaseConfig.buildDirectChannelId(currentUserIgn, peerUserIgn)
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "dm-part2-1",
                channelType = "DIRECT",
                channelId = dmChannel,
                senderId = peerUserId,
                senderName = peerUserIgn,
                senderRole = "PLAYER",
                message = "Rotate via Pochinok ridge?",
                timestamp = System.currentTimeMillis() - 50_000L
            )
        )

        // Squad chat message
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "team-part2-1",
                channelType = "TEAM",
                channelId = squadId,
                senderId = currentUserId,
                senderName = currentUserIgn,
                senderRole = "LEADER",
                message = "Hold Peak compound after Zone 2.",
                timestamp = System.currentTimeMillis() - 20_000L
            )
        )

        fakeRemote = FakePart2SupabaseDataSource()
        repository = ArenaXRepository(
            dao = dao,
            remote = fakeRemote,
            autoInitSync = false
        )
        viewModel = ArenaXViewModel(repository)
        viewModel.selectTab(4)
    }

    @After
    fun tearDown() {
        runCatching { viewModel.viewModelScope.cancel() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        SupabaseConfig.clearConversationSeenForTesting()
        db.close()
    }

    @Test
    fun `chat index shows Revora AI card with Revora logo and navigates cleanly with back support`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_chat_option_revora_ai").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Revora AI").assertIsDisplayed()
        assertTrue(
            "Revora AI card must render RevoraLogoMark",
            composeTestRule.onAllNodesWithContentDescription("Revora Logo", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        composeTestRule.onNodeWithTag("card_chat_option_revora_ai").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.REVORA_AI, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("revora_ai_chat_fullscreen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chip_revora_ai_suggestion_0").assertIsDisplayed()
        assertTrue(
            "Revora AI chat screen must display Revora Logo",
            composeTestRule.onAllNodesWithContentDescription("Revora Logo", useUnmergedTree = true)
                .fetchSemanticsNodes().size >= 2
        )

        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()

        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.CHAT_INDEX, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
    }

    @Test
    fun `revora ai connection banner never claims connected on 404 FUNCTION_NOT_FOUND and updates when verified`() {
        fakeRemote.healthResult = Result.failure(
            SupabaseDataSource.RevoraAiBackendException(
                errorCode = "FUNCTION_NOT_FOUND",
                message = "Revora AI backend function (revora-ai-assistant) is not deployed yet on Supabase."
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_chat_option_revora_ai").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("btn_revora_ai_verify_retry").fetchSemanticsNodes().isNotEmpty()
        }

        // Must NOT claim live connection when backend returned 404
        composeTestRule.onAllNodesWithText("Connected to live Revora tournament data • Read-only")
            .assertCountEquals(0)
        composeTestRule.onNodeWithTag("btn_revora_ai_verify_retry").assertIsDisplayed()

        // Once backend responds healthy, Retry verifies and updates banner honestly
        fakeRemote.healthResult = Result.success(
            RevoraAiResponseDto(
                success = true,
                status = "ok",
                readOnly = true,
                providerConfigured = true,
                liveTournamentsCount = 2,
                liveChampionshipsCount = 1
            )
        )
        composeTestRule.onNodeWithTag("btn_revora_ai_verify_retry").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Connected to live Revora tournament data • Read-only")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Connected to live Revora tournament data • Read-only").assertIsDisplayed()
    }

    @Test
    fun `revora ai supports Auto EN Hinglish and Hindi toggle, preserves history, and clears cleanly`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_chat_option_revora_ai").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("AUTO", viewModel.revoraAiLanguage.value)

        // Switch to Hinglish and verify Hinglish suggestion chip
        composeTestRule.onNodeWithTag("btn_revora_ai_lang_hinglish").performClick()
        composeTestRule.waitForIdle()
        assertEquals("HINGLISH", viewModel.revoraAiLanguage.value)
        composeTestRule.onNodeWithText("Mera next match kab hai?").assertIsDisplayed()

        // Tap Hinglish suggestion chip
        composeTestRule.onNodeWithTag("chip_revora_ai_suggestion_0").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            fakeRemote.aiCalls.size == 1 && !viewModel.isRevoraAiLoading.value
        }
        composeTestRule.waitForIdle()
        assertEquals("hinglish", fakeRemote.aiCalls[0].language)
        composeTestRule.onNodeWithText("Live Update: Aapka next match 8:00 PM IST par hai. Rusher aur Support utility sync rakho.")
            .assertIsDisplayed()

        // Switch to Hindi and ensure previous Hinglish conversation remains intact
        composeTestRule.onNodeWithTag("btn_revora_ai_lang_hi").performClick()
        composeTestRule.waitForIdle()
        assertEquals("HI", viewModel.revoraAiLanguage.value)
        assertEquals(2, viewModel.revoraAiMessages.value.size)

        // Clear conversation -> brings back Hindi welcome & suggestions
        composeTestRule.onNodeWithTag("btn_revora_ai_clear").performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.revoraAiMessages.value.isEmpty())
        composeTestRule.onNodeWithText("अभी कौन से Revora टूर्नामेंट लाइव हैं?").assertIsDisplayed()

        // Tap Hindi suggestion chip -> sends HI query
        composeTestRule.onNodeWithTag("chip_revora_ai_suggestion_0").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            fakeRemote.aiCalls.size == 2 && !viewModel.isRevoraAiLoading.value
        }
        composeTestRule.waitForIdle()
        assertEquals("hi", fakeRemote.aiCalls[1].language)
        assertTrue(fakeRemote.aiCalls[1].history.isEmpty())
        composeTestRule.onNodeWithText("लाइव अपडेट: 2 BR Squad टूर्नामेंट ओपन हैं। Rusher + IGL तालमेल बनाए रखें।")
            .assertIsDisplayed()

        // Switch to EN and send follow-up via composer -> verifies conversation history forwarding
        composeTestRule.onNodeWithTag("btn_revora_ai_lang_en").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_revora_ai").performTextInput("Best Clash Squad 4v4 rusher loadout?")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_send_revora_ai").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            fakeRemote.aiCalls.size == 3 && !viewModel.isRevoraAiLoading.value
        }
        composeTestRule.waitForIdle()
        assertEquals("en", fakeRemote.aiCalls[2].language)
        assertEquals(2, fakeRemote.aiCalls[2].history.size)
        assertEquals("user", fakeRemote.aiCalls[2].history[0].role)
        assertEquals("assistant", fakeRemote.aiCalls[2].history[1].role)
        composeTestRule.onNodeWithText("Live Revora Status: 2 BR Squad tournaments open. Sync Rusher entry with Support utility.")
            .assertIsDisplayed()
    }

    @Test
    fun `revora ai shows loading indicator, error card, and retries without duplicating user message`() {
        val gate = CompletableDeferred<Unit>()
        fakeRemote.deferredAiGate = gate
        fakeRemote.failNextAiCall = true

        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card_chat_option_revora_ai").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("input_revora_ai").performTextInput("How do tie-breakers work?")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_send_revora_ai").performClick()
        composeTestRule.waitForIdle()

        // While suspended, loading indicator is shown
        composeTestRule.onNodeWithTag("revora_ai_loading_indicator").assertIsDisplayed()

        // Release gate -> triggers failure -> shows error card + Retry button
        fakeRemote.deferredAiGate = null
        gate.complete(Unit)

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("revora_ai_error_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("btn_revora_ai_retry").assertIsDisplayed()
        assertEquals(1, viewModel.revoraAiMessages.value.count { it.isUser })

        // Retry succeeds cleanly and keeps only 1 user message bubble
        composeTestRule.onNodeWithTag("btn_revora_ai_retry").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            fakeRemote.aiCalls.size == 2 &&
                composeTestRule.onAllNodesWithTag("revora_ai_error_card").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, viewModel.revoraAiMessages.value.count { it.isUser })
        assertEquals(1, viewModel.revoraAiMessages.value.count { !it.isUser })
    }

    @Test
    fun `global personal and squad chat screens preserve core flows, render normalized ADMIN badge and Sent status`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Global chat renders ADMIN badge (case-insensitive) and "Sent" (not misleading "Seen")
        composeTestRule.onNodeWithTag("card_chat_option_global").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("global_chat_fullscreen").assertIsDisplayed()
        composeTestRule.onNodeWithText("ADMIN", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Sent", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Seen", useUnmergedTree = true).assertCountEquals(0)

        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()

        // 2. Personal chat opens and preserves direct message thread
        composeTestRule.onNodeWithTag("card_chat_option_personal").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("conversation_row_$peerUserIgn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("personal_one_to_one_chat_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rotate via Pochinok ridge?").assertIsDisplayed()

        assertTrue(viewModel.handleBackNavigation())
        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()

        // 3. Squad chat opens and preserves squad message stream
        composeTestRule.onNodeWithTag("card_chat_option_squad").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("squad_chat_row_$squadId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("squad_conversation_fullscreen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hold Peak compound after Zone 2.").assertIsDisplayed()
    }

    @Test
    fun `backend edge function, part 2 sql migration, branding, and version config satisfy v1_2_6 rules`() {
        assertEquals("revora-ai-assistant", SupabaseConfig.REVORA_AI_EDGE_FUNCTION)

        val edgeFnFile = listOf(
            File("supabase/functions/revora-ai-assistant/index.ts"),
            File("../supabase/functions/revora-ai-assistant/index.ts")
        ).firstOrNull { it.exists() }
        assertNotNull("revora-ai-assistant Edge Function must exist", edgeFnFile)
        val ts = edgeFnFile!!.readText()

        // Strictly read-only DB access & server-side secrets only
        assertFalse("Edge Function must not perform DB inserts", ts.contains(".insert("))
        assertFalse("Edge Function must not perform DB updates", ts.contains(".update("))
        assertFalse("Edge Function must not perform DB deletes", ts.contains(".delete("))
        assertFalse("Edge Function must not perform DB upserts", ts.contains(".upsert("))
        assertFalse("Edge Function must never query room_id", ts.contains("room_id"))
        assertFalse("Edge Function must never query room_password", ts.contains("room_password"))
        assertTrue("Edge Function must require user auth.getUser", ts.contains("auth.getUser("))
        assertTrue("Edge Function must read GEMINI_API_KEY only server-side", ts.contains("Deno.env.get(\"GEMINI_API_KEY\")"))
        assertTrue("Edge Function must support health ping", ts.contains("action === \"ping\""))
        assertTrue("Edge Function must support Hinglish", ts.contains("hinglish"))
        assertTrue("Edge Function must return 503 when GEMINI_API_KEY missing", ts.contains("AI_PROVIDER_NOT_CONFIGURED"))
        assertTrue("Edge Function must handle rate limiting", ts.contains("RATE_LIMITED"))

        val sqlFile = listOf(
            File("supabase/migrations/20261202_revora_v1_2_6_part2_revora_ai.sql"),
            File("../supabase/migrations/20261202_revora_v1_2_6_part2_revora_ai.sql")
        ).firstOrNull { it.exists() }
        assertNotNull("Part 2 SQL migration must exist", sqlFile)
        val sql = sqlFile!!.readText()
        val sqlWithoutComments = sql.lines()
            .filterNot { it.trimStart().startsWith("--") }
            .joinToString("\n")
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.get_revora_ai_public_snapshot()"))
        assertTrue(sql.contains("STABLE"))
        assertTrue(sql.contains("SECURITY INVOKER"))
        assertFalse(sqlWithoutComments.contains("room_id"))
        assertFalse(sqlWithoutComments.contains("room_password"))

        // Verify HomeScreen has NO Revora AI UI
        val homeScreenFile = listOf(
            File("app/src/main/java/com/example/ui/screens/HomeScreen.kt"),
            File("../app/src/main/java/com/example/ui/screens/HomeScreen.kt")
        ).firstOrNull { it.exists() }
        assertNotNull("HomeScreen.kt must exist", homeScreenFile)
        val homeKt = homeScreenFile!!.readText()
        assertFalse("HomeScreen must not contain Revora AI entry points", homeKt.contains("RevoraAi", ignoreCase = true))
        assertFalse("HomeScreen must not contain Revora AI testTags", homeKt.contains("revora_ai", ignoreCase = true))

        // Verify SquadAndChatScreen uses RevoraLogoMark and no AutoAwesome generic icon
        val chatScreenFile = listOf(
            File("app/src/main/java/com/example/ui/screens/SquadAndChatScreen.kt"),
            File("../app/src/main/java/com/example/ui/screens/SquadAndChatScreen.kt")
        ).firstOrNull { it.exists() }
        assertNotNull("SquadAndChatScreen.kt must exist", chatScreenFile)
        val chatKt = chatScreenFile!!.readText()
        assertTrue("SquadAndChatScreen must use RevoraLogoMark", chatKt.contains("RevoraLogoMark"))
        assertFalse("SquadAndChatScreen must not use AutoAwesome generic AI icon", chatKt.contains("AutoAwesome"))

        // Verify version bump 1.2.6 / 15 in app/build.gradle.kts
        val appGradleFile = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File("build.gradle.kts")
        ).firstOrNull { it.exists() && it.readText().contains("applicationId") }
        assertNotNull("app/build.gradle.kts must exist", appGradleFile)
        val gradleTxt = appGradleFile!!.readText()
        assertTrue(gradleTxt.contains("versionCode = 15"))
        assertTrue(gradleTxt.contains("versionName = \"1.2.6\""))
        assertTrue(gradleTxt.contains("com.aistudio.revora.tqrvsm"))
    }
}
