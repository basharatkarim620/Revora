package com.example

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.ui.screens.SquadAndChatScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.ui.viewmodel.ChatNavigationDestination
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class RevoraChatRedesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: ArenaXDatabase
    private lateinit var fakeRemote: FakeChatRedesignSupabaseDataSource
    private lateinit var repository: ArenaXRepository
    private lateinit var viewModel: ArenaXViewModel

    private val currentUserId = "aaaa1111-1111-4111-8111-111111111111"
    private val currentUserIgn = "RevoraHero"
    private val peerUserId = "bbbb2222-2222-4222-8222-222222222222"
    private val peerUserIgn = "SniperKingFF"
    private val authorizedTeamId = "cccc3333-3333-4333-8333-333333333333"
    private val unauthorizedTeamId = "dddd4444-4444-4444-8444-444444444444"

    private class FakeChatRedesignSupabaseDataSource : SupabaseDataSource() {
        val sentMessages = mutableListOf<ChatMessageDto>()
        val directoryPlayers = mutableListOf<UserDto>()

        override suspend fun hasActiveSession(): Boolean = true

        override suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> {
            sentMessages.add(message)
            return Result.success(message)
        }

        override suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> {
            return sentMessages.filter {
                it.channelType.equals(channelType, ignoreCase = true) && it.channelId == channelId
            }
        }

        override suspend fun getAllDirectMessagesForCurrentUser(): List<ChatMessageDto> {
            return sentMessages.filter { it.channelType.equals("DIRECT", ignoreCase = true) }
        }

        override suspend fun searchPublicPlayers(query: String): List<UserDto> {
            val clean = query.trim()
            if (clean.isEmpty()) return directoryPlayers
            return directoryPlayers.filter {
                it.freeFireIgn.orEmpty().contains(clean, ignoreCase = true) ||
                    it.freeFireUid.orEmpty().contains(clean, ignoreCase = true)
            }
        }
    }

    @Before
    fun setUp() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = androidx.room.Room.inMemoryDatabaseBuilder(app, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dao = db.arenaXDao()
        dao.insertUser(
            UserEntity(
                id = currentUserId,
                fullName = "Revora Hero",
                username = "RevoraHero",
                email = "hero@revora.app",
                freeFireIgn = currentUserIgn,
                freeFireUid = "100200300",
                preferredMode = "SQUAD",
                teamName = "Apex Legends FF",
                role = "PLAYER",
                isLoggedIn = true
            )
        )

        // Authorized team where currentUser is leader/member
        dao.insertTeam(
            TeamEntity(
                id = authorizedTeamId,
                name = "Apex Legends FF",
                tag = "APEX",
                leaderIgn = currentUserIgn,
                leaderUserId = currentUserId,
                createdAt = System.currentTimeMillis()
            )
        )
        dao.insertTeamMember(
            TeamMemberEntity(
                id = "mem-1",
                teamId = authorizedTeamId,
                userId = currentUserId,
                ign = currentUserIgn,
                uid = "100200300",
                role = "LEADER"
            )
        )

        // Unauthorized team belonging to someone else
        dao.insertTeam(
            TeamEntity(
                id = unauthorizedTeamId,
                name = "Other Squad",
                tag = "OTHR",
                leaderIgn = "StrangerLeader",
                leaderUserId = "eeee5555-5555-4555-8555-555555555555",
                createdAt = System.currentTimeMillis()
            )
        )

        // Seed a private 1-to-1 message with SniperKingFF
        val directChannelId = SupabaseConfig.buildDirectChannelId(currentUserIgn, peerUserIgn)
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "msg-dm-1",
                channelType = "DIRECT",
                channelId = directChannelId,
                senderId = peerUserId,
                senderName = peerUserIgn,
                senderRole = "PLAYER",
                message = "Ready for tonight's custom room?",
                timestamp = System.currentTimeMillis() - 60_000L
            )
        )

        // Seed a Global Chat message
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "msg-global-1",
                channelType = "GLOBAL",
                channelId = "global_community",
                senderId = peerUserId,
                senderName = peerUserIgn,
                senderRole = "PLAYER",
                message = "Welcome to Revora Global Chat!",
                timestamp = System.currentTimeMillis() - 120_000L
            )
        )

        // Seed a Squad Chat message
        dao.insertChatMessage(
            ChatMessageEntity(
                id = "msg-squad-1",
                channelType = "TEAM",
                channelId = authorizedTeamId,
                senderId = currentUserId,
                senderName = currentUserIgn,
                senderRole = "LEADER",
                message = "Drop Clock Tower at 8 PM IST",
                timestamp = System.currentTimeMillis() - 30_000L
            )
        )

        fakeRemote = FakeChatRedesignSupabaseDataSource().apply {
            directoryPlayers.add(
                UserDto(
                    id = peerUserId,
                    username = peerUserIgn,
                    fullName = "Sniper King",
                    freeFireIgn = peerUserIgn,
                    freeFireUid = "55667788",
                    preferredMode = "SQUAD",
                    teamName = "Elite Snipers"
                )
            )
            directoryPlayers.add(
                UserDto(
                    id = "ffff6666-6666-4666-8666-666666666666",
                    username = "RusherProFF",
                    fullName = "Rusher Pro",
                    freeFireIgn = "RusherProFF",
                    freeFireUid = "44332211",
                    preferredMode = "DUO",
                    teamName = "Rush Hour"
                )
            )
        }

        repository = ArenaXRepository(
            dao = dao,
            remote = fakeRemote,
            autoInitSync = false
        )
        viewModel = ArenaXViewModel(repository)
        viewModel.selectTab(4) // Open Chat tab
    }

    @Test
    fun `main chat index displays only 3 clean chat option cards without inline message clutter`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Header and 3 primary cards are displayed
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("text_chat_header_title").assertTextContains("Chat")
        composeTestRule.onNodeWithTag("btn_chat_search").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_friend_requests").assertIsDisplayed()

        composeTestRule.onNodeWithTag("card_chat_option_global").assertIsDisplayed()
        composeTestRule.onNodeWithText("Global Chat").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connect with the Revora community").assertIsDisplayed()

        composeTestRule.onNodeWithTag("card_chat_option_personal").assertIsDisplayed()
        composeTestRule.onNodeWithText("Personal Chat").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat privately with your friends").assertIsDisplayed()

        composeTestRule.onNodeWithTag("card_chat_option_squad").assertIsDisplayed()
        composeTestRule.onNodeWithText("Squad Chat").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat with your team members").assertIsDisplayed()

        // No inline message composer or message stream is rendered on the Chat Index screen
        composeTestRule.onAllNodesWithTag("row_team_chat_composer").assertCountEquals(0)
    }

    @Test
    fun `global chat opens full screen and back navigation returns to chat index without jumping to home`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Tap Global Chat card -> opens full-screen Global Chat
        composeTestRule.onNodeWithTag("card_chat_option_global").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.GLOBAL_CHAT, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("global_chat_fullscreen").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("chat_index_screen").assertCountEquals(0)
        composeTestRule.onNodeWithText("Welcome to Revora Global Chat!").assertIsDisplayed()

        // 2. Press Android Back via handleBackNavigation -> returns to Chat Index, stays on Tab 4 (Chat)
        val consumed = viewModel.handleBackNavigation()
        composeTestRule.waitForIdle()

        assertTrue("Back inside Global Chat must be consumed by Chat navigation", consumed)
        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.CHAT_INDEX, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
    }

    @Test
    fun `personal chat list to 1-to-1 conversation full screen and multi-step back navigation chain`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Chat Index -> Tap Personal Chat card -> Personal Chat conversation list
        composeTestRule.onNodeWithTag("card_chat_option_personal").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.PERSONAL_LIST, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("personal_chat_list_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("conversation_row_$peerUserIgn").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ready for tonight's custom room?").assertIsDisplayed()

        // 2. Personal Chat list -> Tap conversation row -> Full-screen 1-to-1 Conversation
        composeTestRule.onNodeWithTag("conversation_row_$peerUserIgn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.PERSONAL_CONVERSATION, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("personal_one_to_one_chat_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("text_personal_chat_peer_name", useUnmergedTree = true).assertTextContains(peerUserIgn)
        composeTestRule.onNodeWithText("Ready for tonight's custom room?").assertIsDisplayed()

        // Send a personal reply
        composeTestRule.onNodeWithTag("input_team_chat").performTextInput("Yes, joining slot 4!")
        composeTestRule.onNodeWithTag("btn_send_team_message").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Yes, joining slot 4!").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Yes, joining slot 4!").assertIsDisplayed()

        // 3. First Back -> returns to Personal Chat conversation list (NOT Home, NOT Chat Index)
        val backFromConversation = viewModel.handleBackNavigation()
        composeTestRule.waitForIdle()

        assertTrue(backFromConversation)
        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.PERSONAL_LIST, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("personal_chat_list_screen").assertIsDisplayed()

        // 4. Second Back -> returns to Chat Index (NOT Home)
        val backFromList = viewModel.handleBackNavigation()
        composeTestRule.waitForIdle()

        assertTrue(backFromList)
        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.CHAT_INDEX, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
    }

    @Test
    fun `squad chat shows only authorized teams and supports full-screen team chat and back navigation`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Chat Index -> Tap Squad Chat card -> Squad Chat list
        composeTestRule.onNodeWithTag("card_chat_option_squad").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.SQUAD_LIST, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("squad_chat_list_screen").assertIsDisplayed()

        // Authorized team is displayed; unauthorized team is NOT displayed
        composeTestRule.onNodeWithTag("squad_chat_row_$authorizedTeamId").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("squad_chat_row_$unauthorizedTeamId").assertCountEquals(0)

        // 2. Tap authorized squad -> opens full-screen Squad Conversation
        composeTestRule.onNodeWithTag("squad_chat_row_$authorizedTeamId").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.SQUAD_CONVERSATION, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("squad_conversation_fullscreen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("text_squad_chat_team_name", useUnmergedTree = true).assertTextContains("Apex Legends FF [APEX]")
        composeTestRule.onNodeWithText("Drop Clock Tower at 8 PM IST").assertIsDisplayed()

        // 3. First Back -> returns to Squad Chat list
        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()
        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.SQUAD_LIST, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("squad_chat_list_screen").assertIsDisplayed()

        // 4. Second Back -> returns to Chat Index
        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()
        assertEquals(4, viewModel.selectedTab.value)
        assertEquals(ChatNavigationDestination.CHAT_INDEX, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("chat_index_screen").assertIsDisplayed()
    }

    @Test
    fun `chat search finds players by IGN and UID and opens personal conversation with proper back stack`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Tap Search button on Chat Index -> opens Full-Screen Chat Search
        composeTestRule.onNodeWithTag("btn_chat_search").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.CHAT_SEARCH, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("chat_search_fullscreen").assertIsDisplayed()

        // 2. Search by Free Fire UID "44332211" -> matches "RusherProFF"
        composeTestRule.onNodeWithTag("input_chat_search").performTextInput("44332211")
        viewModel.executeChatPlayerSearch("44332211")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_player_row_RusherProFF").assertIsDisplayed()

        // 3. Tap Message on RusherProFF -> opens 1-to-1 Personal Conversation
        composeTestRule.onNodeWithTag("btn_message_player_RusherProFF").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ChatNavigationDestination.PERSONAL_CONVERSATION, viewModel.chatDestination.value)
        composeTestRule.onNodeWithTag("personal_one_to_one_chat_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("text_personal_chat_peer_name", useUnmergedTree = true).assertTextContains("RusherProFF")

        // 4. Back -> returns to Search -> Back -> returns to Chat Index
        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()
        assertEquals(ChatNavigationDestination.CHAT_SEARCH, viewModel.chatDestination.value)

        assertTrue(viewModel.handleBackNavigation())
        composeTestRule.waitForIdle()
        assertEquals(ChatNavigationDestination.CHAT_INDEX, viewModel.chatDestination.value)
        assertEquals(4, viewModel.selectedTab.value)
    }
}
