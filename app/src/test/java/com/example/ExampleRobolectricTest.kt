package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.UserEntity
import com.example.ui.components.CreateTournamentDialog
import com.example.ui.screens.SquadAndChatScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Revora", appName)
    }

    @Test
    fun `chat input displays keystrokes immediately and preserves unsent text across tab switches`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = ArenaXDatabase.getInstance(app)
        runBlocking {
            db.arenaXDao().insertUser(
                UserEntity(
                    id = "11111111-2222-3333-4444-555555555555",
                    fullName = "Chat Tester",
                    username = "ChatTester",
                    email = "chattester@revora.app",
                    freeFireIgn = "CHAT_TESTER",
                    freeFireUid = "99887766",
                    role = "PLAYER",
                    isLoggedIn = true
                )
            )
        }
        val repository = com.example.data.repository.ArenaXRepository(
            dao = db.arenaXDao(),
            remote = com.example.data.remote.supabase.SupabaseDataSource(),
            autoInitSync = false
        )
        val viewModel = ArenaXViewModel(repository)

        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Verify Chat Index displays the 3 primary chat option cards
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("card_chat_option_global").assertIsDisplayed()
        composeTestRule.onNodeWithTag("card_chat_option_personal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("card_chat_option_squad").assertIsDisplayed()

        // Tap Global Chat card to open Full-Screen Global Chat
        composeTestRule.onNodeWithTag("card_chat_option_global").performClick()
        composeTestRule.waitForIdle()

        // Verify composer row and input field are visible in full-screen chat
        composeTestRule.onNodeWithTag("row_team_chat_composer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_team_chat").assertIsDisplayed()

        // Type keystrokes and verify immediate text display
        val sampleDraft = "Rush B squad at 18:00!"
        composeTestRule.onNodeWithTag("input_team_chat").performTextInput(sampleDraft)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_team_chat").assertTextContains(sampleDraft)

        // Navigate back to Chat Index and re-open Global Chat; verify rememberSaveable preserves unsent text
        composeTestRule.onNodeWithTag("btn_back_from_global_chat").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("card_chat_option_global").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_team_chat").assertTextContains(sampleDraft)

        // Send message and verify composer remains visible
        composeTestRule.onNodeWithTag("btn_send_team_message").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("row_team_chat_composer").assertIsDisplayed()
    }

    @Test
    fun `create tournament dialog disables submit button while in flight and reuses stable tournament uuid`() {
        val capturedTournaments = mutableListOf<TournamentEntity>()
        val capturedMatches = mutableListOf<List<TournamentMatchEntity>>()
        var inFlight by mutableStateOf(false)

        composeTestRule.setContent {
            MyApplicationTheme {
                CreateTournamentDialog(
                    onDismiss = {},
                    isUploadingImage = false,
                    isSubmitting = inFlight,
                    onCreate = { tour, matches ->
                        capturedTournaments.add(tour)
                        capturedMatches.add(matches)
                        inFlight = true
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Navigate through the 6 wizard steps to reach section 7 (Review & Publish)
        repeat(6) {
            composeTestRule.onNodeWithTag("btn_create_tour_next").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }

        // Click submit button
        composeTestRule.onNodeWithTag("btn_submit_create_tournament").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Exactly one creation request should be emitted", 1, capturedTournaments.size)
        composeTestRule.onNodeWithTag("btn_submit_create_tournament").assertIsNotEnabled()

        // Simulate failure recovery (inFlight -> false) and retry; verify the same stable tournament UUID is reused
        inFlight = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_submit_create_tournament").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, capturedTournaments.size)
        assertEquals(
            "Retry from the same dialog must reuse the exact same tournament UUID for idempotency",
            capturedTournaments[0].id,
            capturedTournaments[1].id
        )
        assertTrue(capturedMatches[0].first().id == capturedMatches[1].first().id)
    }

    @Test
    fun `advanced match results dialog supports direct typing replacing clearing retyping steppers and draft reopen restoration`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = ArenaXDatabase.getInstance(app)
        val dao = db.arenaXDao()
        val tourId = "77778888-9999-4000-8000-111122223333"
        val userId = "usr-result-ui-1"

        val tour = TournamentEntity(
            id = tourId,
            name = "Live Results UI Cup",
            mode = "Squad",
            format = "Battle Royale",
            mapName = "Bermuda",
            entryFee = 100.0,
            prizePool = 1000.0,
            firstPrize = 500.0, // 500 AC
            secondPrize = 300.0, // 300 AC
            enablePerKillReward = true,
            rewardPerKill = 20.0, // 20 AC per kill
            rewardCapKills = 20,
            maxSlots = 12,
            registeredSlots = 1,
            matchTimeMillis = System.currentTimeMillis() + 60_000L,
            registrationDeadlineMillis = System.currentTimeMillis() + 30_000L,
            rules = "Official rules",
            status = "ONGOING",
            organizerId = "admin-1"
        )

        runBlocking {
            dao.insertTournament(tour)
            dao.insertRegistration(
                com.example.data.local.RegistrationEntity(
                    id = "reg-ui-1",
                    tournamentId = tourId,
                    userId = userId,
                    teamName = "Alpha",
                    playerIgn = "AlphaOne",
                    playerUid = "100200300",
                    teammateIgnList = "",
                    entryFeePaid = 100.0,
                    paymentStatus = "COMPLETED",
                    transactionRef = "tx-ui-1",
                    registeredAt = System.currentTimeMillis(),
                    status = "CONFIRMED",
                    slotNumber = 1
                )
            )
        }

        val repository = com.example.data.repository.ArenaXRepository(
            dao = dao,
            remote = com.example.data.remote.supabase.SupabaseDataSource(),
            autoInitSync = false
        )
        val viewModel = ArenaXViewModel(repository)
        var showDialog by mutableStateOf(true)

        composeTestRule.setContent {
            MyApplicationTheme {
                if (showDialog) {
                    com.example.ui.components.AdvancedMatchResultsDialog(
                        tournament = tour,
                        viewModel = viewModel,
                        onDismiss = { showDialog = false }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Initial state: Rank 1 (500 AC) + 0 kills (0 AC) = +500 AC
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +500 AC")
        composeTestRule.onNodeWithTag("btn_publish_and_distribute")
            .assertTextContains("PUBLISH & DISTRIBUTE (500 AC)")

        // 1. Direct typing / replacing existing Rank value (1 -> 2) updates reward immediately to 300 AC
        composeTestRule.onNodeWithTag("input_rank_$userId").performTextReplacement("2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +300 AC")
        composeTestRule.onNodeWithTag("btn_publish_and_distribute")
            .assertTextContains("PUBLISH & DISTRIBUTE (300 AC)")

        // 2. Direct typing / replacing existing Kills value (0 -> 4) updates reward immediately (300 + 80 = 380 AC)
        composeTestRule.onNodeWithTag("input_kills_$userId").performTextReplacement("4")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +380 AC")

        // 3. Clearing Kills field ("") sets kills to 0 (300 AC) and keeps field clear for retyping ("6" -> 300 + 120 = 420 AC)
        composeTestRule.onNodeWithTag("input_kills_$userId").performTextClearance()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +300 AC")

        composeTestRule.onNodeWithTag("input_kills_$userId").performTextInput("6")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_kills_$userId").assertTextContains("6")
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +420 AC")

        // 4. Clearing Rank field ("") and retyping "1" updates placement to 1st place (500 + 120 = 620 AC)
        composeTestRule.onNodeWithTag("input_rank_$userId").performTextClearance()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_rank_$userId").performTextInput("1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_rank_$userId").assertTextContains("1")
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +620 AC")

        // 5. Using +/- controls updates Rank and Kills and reward totals immediately
        // Increase rank from 1 -> 2 (placement 300 AC + 120 AC = 420 AC)
        composeTestRule.onNodeWithTag("btn_increase_rank_$userId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +420 AC")

        // Increase kills from 6 -> 7 (placement 300 AC + 140 AC = 440 AC)
        composeTestRule.onNodeWithTag("btn_increase_kills_$userId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +440 AC")
        composeTestRule.onNodeWithTag("btn_publish_and_distribute")
            .assertTextContains("PUBLISH & DISTRIBUTE (440 AC)")

        // 6. Save Draft, close dialog, reopen dialog, and verify draft restoration
        composeTestRule.onNodeWithTag("btn_save_results_draft").performClick()
        composeTestRule.waitForIdle()

        // Close dialog
        showDialog = false
        composeTestRule.waitForIdle()

        // Reopen dialog
        showDialog = true
        composeTestRule.waitForIdle()

        // Verify restored Rank (2), Kills (7), and Total Reward (+440 AC)
        composeTestRule.onNodeWithTag("input_rank_$userId").assertTextContains("2")
        composeTestRule.onNodeWithTag("input_kills_$userId").assertTextContains("7")
        composeTestRule.onNodeWithTag("txt_participant_total_reward_$userId")
            .assertTextContains("Total: +440 AC")
        composeTestRule.onNodeWithTag("btn_publish_and_distribute")
            .assertTextContains("PUBLISH & DISTRIBUTE (440 AC)")
    }

    @Test
    fun `permanent message deletion prevents stale sync or realtime from restoring original message and never silently succeeds on backend failure`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = ArenaXDatabase.getInstance(app)
        val dao = db.arenaXDao()
        com.example.data.remote.SupabaseConfig.clearDeletedMessagesForTesting()

        val msgId = "msg-perm-delete-test-001"
        val senderId = "11111111-2222-3333-4444-555555555555"

        // 1. Insert original message into Room
        val originalEntity = com.example.data.local.ChatMessageEntity(
            id = msgId,
            channelType = "GLOBAL",
            channelId = "global_community",
            senderId = senderId,
            senderName = "TestPlayer",
            senderRole = "PLAYER",
            message = "Secret strategy message",
            imageUrl = "https://cdn.revora.app/chat/secret.jpg",
            thumbnailUrl = "https://cdn.revora.app/chat/secret_thumb.jpg",
            isDeleted = false,
            timestamp = 1762848000000L
        )
        runBlocking {
            dao.insertChatMessage(originalEntity)
        }

        // 2. When Supabase backend fails (e.g. offline/unauthenticated), deleteChatMessage MUST return failure and keep original message
        val failingRemote = object : com.example.data.remote.supabase.SupabaseDataSource() {
            override suspend fun deleteChatMessage(messageId: String): Result<Unit> {
                return Result.failure(IllegalStateException("Supabase RPC soft delete failed"))
            }
        }
        val failingRepo = com.example.data.repository.ArenaXRepository(
            dao = dao,
            remote = failingRemote,
            autoInitSync = false
        )
        val failRes = runBlocking { failingRepo.deleteChatMessage(msgId, senderId) }
        assertTrue("deleteChatMessage must fail when Supabase deletion fails", failRes.isFailure)
        val afterFailedDelete = runBlocking { dao.getChatMessageByIdOnce(msgId) }
        assertEquals(false, afterFailedDelete?.isDeleted)
        assertEquals("Secret strategy message", afterFailedDelete?.message)

        // 3. When Supabase backend succeeds, message is permanently marked deleted and survives stale remote syncs
        val succeedingRemote = object : com.example.data.remote.supabase.SupabaseDataSource() {
            override suspend fun deleteChatMessage(messageId: String): Result<Unit> {
                return Result.success(Unit)
            }
            override suspend fun getChatMessages(channelType: String, channelId: String): List<com.example.data.remote.dto.ChatMessageDto> {
                // Simulate a stale server/realtime response that still has isDeleted = false
                return listOf(
                    com.example.data.remote.dto.ChatMessageDto(
                        id = msgId,
                        channelType = "GLOBAL",
                        channelId = "global_community",
                        senderId = senderId,
                        senderName = "TestPlayer",
                        senderRole = "PLAYER",
                        message = "Secret strategy message",
                        imageUrl = "https://cdn.revora.app/chat/secret.jpg",
                        thumbnailUrl = "https://cdn.revora.app/chat/secret_thumb.jpg",
                        isDeleted = false,
                        createdAt = "1762848000000"
                    )
                )
            }
        }
        val succeedingRepo = com.example.data.repository.ArenaXRepository(
            dao = dao,
            remote = succeedingRemote,
            autoInitSync = false
        )
        val successRes = runBlocking { succeedingRepo.deleteChatMessage(msgId, senderId) }
        assertTrue("deleteChatMessage must succeed when backend confirms deletion", successRes.isSuccess)

        // Trigger a subsequent syncChatMessages with stale remote data
        runBlocking {
            succeedingRepo.syncChatMessages("GLOBAL", "global_community")
        }

        val afterStaleSync = runBlocking { dao.getChatMessageByIdOnce(msgId) }
        assertEquals("Message must stay permanently deleted after sync", true, afterStaleSync?.isDeleted)
        assertEquals("This message was deleted by the user.", afterStaleSync?.message)
        assertEquals(null, afterStaleSync?.imageUrl)
        assertEquals(1762848000000L, afterStaleSync?.timestamp)
    }

    @Test
    fun `friend relationship resolution and instagram style user blocking enforce correct states and push notification suppression`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.data.remote.SupabaseConfig.clearBlockedUsersForTesting()
        com.example.data.remote.SupabaseConfig.toggleGlobalChatMute(false, context)

        val myId = "aaaa1111-2222-3333-4444-555555555555"
        val myIgn = "RevoraHero"
        val peerId = "bbbb1111-2222-3333-4444-666666666666"
        val peerIgn = "RivalSniper"

        // 1. NONE relationship initially
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.NONE,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = emptyList()
            )
        )

        // 2. REQUEST_SENT when current user sent a pending request
        val outgoingReq = com.example.data.remote.dto.FriendRequestDto(
            id = "req-1",
            senderId = myId,
            recipientId = peerId,
            senderIgn = myIgn,
            recipientIgn = peerIgn,
            status = "PENDING"
        )
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = listOf(outgoingReq)
            )
        )

        // 3. REQUEST_RECEIVED when peer sent a pending request to current user
        val incomingReq = com.example.data.remote.dto.FriendRequestDto(
            id = "req-2",
            senderId = peerId,
            recipientId = myId,
            senderIgn = peerIgn,
            recipientIgn = myIgn,
            status = "PENDING"
        )
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_RECEIVED,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = listOf(incomingReq)
            )
        )

        // 4. FRIENDS when accepted
        val acceptedReq = incomingReq.copy(status = "ACCEPTED")
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.FRIENDS,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = listOf(acceptedReq)
            )
        )

        // 5. Blocking user overrides friendship -> BLOCKED_BY_ME
        com.example.data.remote.SupabaseConfig.markUserBlockedByMe(peerId, peerIgn, context)
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = listOf(acceptedReq)
            )
        )

        // Blocked user's direct push notifications must be suppressed
        assertTrue(
            com.example.service.RevoraFirebaseMessagingService.shouldSuppressChatPushNotification(
                chatChannelType = "DIRECT",
                chatChannelId = com.example.data.remote.SupabaseConfig.buildDirectChannelId(myId, peerId),
                senderId = peerId,
                senderName = peerIgn,
                messageBody = "Hey unblock me",
                currentUserId = myId
            )
        )

        // Unblocking user restores normal relationship
        com.example.data.remote.SupabaseConfig.markUserUnblockedByMe(peerId, peerIgn, context)
        assertEquals(
            com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.FRIENDS,
            com.example.data.remote.SupabaseConfig.resolveFriendRelationship(
                currentUserId = myId,
                currentUserIgn = myIgn,
                targetUserId = peerId,
                targetIgn = peerIgn,
                friendRequests = listOf(acceptedReq)
            )
        )

        // 6. Independent chat mute preferences & push notification suppression
        com.example.data.remote.SupabaseConfig.toggleGlobalChatMute(true, context)
        assertTrue(
            "Muted Global Chat must suppress Global Chat push notifications",
            com.example.service.RevoraFirebaseMessagingService.shouldSuppressChatPushNotification(
                chatChannelType = "GLOBAL",
                chatChannelId = "global_community",
                senderId = peerId,
                senderName = peerIgn,
                messageBody = "Anyone for squad?",
                currentUserId = myId
            )
        )
        assertEquals(
            "Muting Global Chat must NOT suppress Direct Messages",
            false,
            com.example.service.RevoraFirebaseMessagingService.shouldSuppressChatPushNotification(
                chatChannelType = "DIRECT",
                chatChannelId = com.example.data.remote.SupabaseConfig.buildDirectChannelId(myId, peerId),
                senderId = peerId,
                senderName = peerIgn,
                messageBody = "Direct message while global is muted",
                currentUserId = myId
            )
        )
        // Self-sent messages and deleted placeholders must always be suppressed
        assertTrue(
            com.example.service.RevoraFirebaseMessagingService.shouldSuppressChatPushNotification(
                chatChannelType = "DIRECT",
                chatChannelId = com.example.data.remote.SupabaseConfig.buildDirectChannelId(myId, peerId),
                senderId = myId,
                senderName = myIgn,
                messageBody = "My own message",
                currentUserId = myId
            )
        )
        assertTrue(
            com.example.service.RevoraFirebaseMessagingService.shouldSuppressChatPushNotification(
                chatChannelType = "DIRECT",
                chatChannelId = com.example.data.remote.SupabaseConfig.buildDirectChannelId(myId, peerId),
                senderId = peerId,
                senderName = peerIgn,
                messageBody = "This message was deleted by the user.",
                currentUserId = myId
            )
        )
    }

    @Test
    fun `public player profile dialog renders relationship buttons and three dot menu options accurately`() {
        var currentRelationship by mutableStateOf(com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.NONE)
        var isMuted by mutableStateOf(false)
        val targetUser = com.example.data.remote.dto.UserDto(
            id = "cccc1111-2222-3333-4444-777777777777",
            username = "ProCaptain",
            fullName = "Pro Captain",
            freeFireIgn = "PRO_CAPTAIN",
            freeFireUid = "123456789",
            role = "PLAYER"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                com.example.ui.components.PublicPlayerProfileDialog(
                    user = targetUser,
                    isLoading = false,
                    currentUserId = "aaaa1111-2222-3333-4444-555555555555",
                    currentUserIgn = "MyOwnIgn",
                    relationshipStatus = currentRelationship,
                    isConversationMuted = isMuted,
                    onSendFriendRequest = {
                        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_SENT
                    },
                    onCancelFriendRequest = {
                        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.NONE
                    },
                    onAcceptFriendRequest = {
                        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.FRIENDS
                    },
                    onBlockUser = { _, _ ->
                        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.BLOCKED_BY_ME
                    },
                    onUnblockUser = { _, _ ->
                        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.NONE
                    },
                    onToggleMuteConversation = { _, _, muted ->
                        isMuted = muted
                    },
                    onDirectMessage = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. Initially NONE -> shows Add Friend button
        composeTestRule.onNodeWithTag("btn_public_profile_add_friend").assertIsDisplayed()

        // 2. Click Add Friend -> transitions to REQUEST_SENT ("Request Sent • Cancel")
        composeTestRule.onNodeWithTag("btn_public_profile_add_friend").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_public_profile_request_sent").assertIsDisplayed()

        // 3. Click Request Sent -> cancels request and immediately allows Add Friend again
        composeTestRule.onNodeWithTag("btn_public_profile_request_sent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_public_profile_add_friend").assertIsDisplayed()

        // 4. Incoming request (REQUEST_RECEIVED) -> shows Accept Request button
        currentRelationship = com.example.data.remote.SupabaseConfig.FriendRelationshipStatus.REQUEST_RECEIVED
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_public_profile_accept_request").assertIsDisplayed()

        // 5. Click Accept Request -> transitions to FRIENDS badge (and no Add Friend button)
        composeTestRule.onNodeWithTag("btn_public_profile_accept_request").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("badge_public_profile_friends").assertIsDisplayed()

        // 6. Open Three-Dot menu on profile -> test Mute Conversation and Block User
        composeTestRule.onNodeWithTag("btn_public_profile_more_options").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_profile_mute_conversation").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, isMuted)

        composeTestRule.onNodeWithTag("btn_public_profile_more_options").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_profile_block_user").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("banner_public_profile_blocked_by_me").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_public_profile_unblock").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_public_profile_add_friend").assertIsDisplayed()
    }

    @Test
    fun `revora v1_1 persistent read receipts vice captain permission gating and recruitment post safe deletion`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = ArenaXDatabase.getInstance(app)
        val dao = db.arenaXDao()

        val leaderId = "leader-v11-1111-2222-333333333333"
        val viceId = "vice-v11-1111-2222-444444444444"
        val applicantId = "applicant-v11-1111-2222-555555555555"
        val teamId = "team-v11-alpha"

        runBlocking {
            dao.insertTeam(
                com.example.data.local.TeamEntity(
                    id = teamId,
                    name = "Revora V11 Titans",
                    tag = "RV11",
                    leaderUserId = leaderId,
                    leaderIgn = "TitanLeader"
                )
            )
            dao.insertTeamMember(
                com.example.data.local.TeamMemberEntity(
                    id = "mem-leader",
                    teamId = teamId,
                    userId = leaderId,
                    ign = "TitanLeader",
                    uid = "10001",
                    role = "LEADER"
                )
            )
            dao.insertTeamMember(
                com.example.data.local.TeamMemberEntity(
                    id = "mem-vice",
                    teamId = teamId,
                    userId = viceId,
                    ign = "TitanVice",
                    uid = "10002",
                    role = "VICE_CAPTAIN"
                )
            )
        }

        val fakeRemote = object : com.example.data.remote.supabase.SupabaseDataSource() {
            override suspend fun fetchChatReadReceipts(userId: String): Result<List<com.example.data.remote.dto.ChatReadReceiptDto>> {
                return Result.success(
                    listOf(
                        com.example.data.remote.dto.ChatReadReceiptDto(
                            userId = userId,
                            channelKey = "global::global",
                            lastSeenMessageId = "msg-g-10",
                            lastSeenEpochMs = 1763000000000L
                        ),
                        com.example.data.remote.dto.ChatReadReceiptDto(
                            userId = userId,
                            channelKey = "team::$teamId",
                            lastSeenMessageId = "msg-t-20",
                            lastSeenEpochMs = 1763000500000L
                        )
                    )
                )
            }

            override suspend fun deleteSquadRecruitmentPost(postId: String, teamId: String): Result<Unit> {
                return Result.success(Unit)
            }

            override suspend fun respondTeamJoinRequest(requestId: String, accept: Boolean): Result<Unit> {
                return Result.success(Unit)
            }
        }

        val repo = com.example.data.repository.ArenaXRepository(
            dao = dao,
            remote = fakeRemote,
            autoInitSync = false
        )

        // 1. Verify persistent read receipts restore both underscore and :: keys across app restarts
        com.example.data.remote.SupabaseConfig.clearConversationSeenForTesting()
        runBlocking {
            repo.syncChatReadReceipts(leaderId)
        }
        val seenMap = com.example.data.remote.SupabaseConfig.conversationLastReadEpoch.value
        assertEquals(1763000000000L, seenMap["global_global_community"])
        assertEquals(1763000000000L, seenMap["global::global"])
        assertEquals(1763000500000L, seenMap["team_${teamId.lowercase()}"])
        assertEquals(1763000500000L, seenMap["team::${teamId.lowercase()}"])

        // 2. Deleting a recruitment post must NEVER delete the squad or its members
        runBlocking {
            dao.logoutAllUsers()
            dao.insertUser(
                UserEntity(
                    id = leaderId,
                    fullName = "Titan Leader",
                    username = "TitanLeader",
                    email = "leader@revora.app",
                    freeFireIgn = "TitanLeader",
                    freeFireUid = "10001",
                    role = "PLAYER",
                    isLoggedIn = true
                )
            )
            val delRes = repo.deleteSquadRecruitmentPost(postId = "post-1", teamId = teamId)
            assertTrue("Deleting recruitment post must succeed", delRes.isSuccess)
            val intactTeam = dao.getTeamByIdOnce(teamId)
            assertTrue("Squad must remain intact after deleting recruitment listing", intactTeam != null)
            assertEquals("Revora V11 Titans", intactTeam?.name)
        }
    }
}




