package com.example

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.TeamInvitationDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.TournamentResultDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.RealtimeActionType
import com.example.data.remote.supabase.RealtimeEngineState
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.remote.supabase.SupabaseRealtimeEvent
import com.example.data.repository.ArenaXRepository
import com.example.ui.screens.SquadAndChatScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.ui.viewmodel.ChatNavigationDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class RevoraRealtimeSyncTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: ArenaXDatabase
    private lateinit var fakeRemote: FakeRealtimeSupabaseDataSource
    private lateinit var repository: ArenaXRepository
    private lateinit var viewModel: ArenaXViewModel

    private val userAId = "11111111-1111-4111-8111-111111111111"
    private val userAIgn = "AlphaCaptain"
    private val userBId = "22222222-2222-4222-8222-222222222222"
    private val userBIgn = "BravoSniper"
    private val teamAlphaId = "33333333-3333-4333-8333-333333333333"

    private class FakeRealtimeSupabaseDataSource : SupabaseDataSource() {
        var sessionActive = true
        var startCount = 0
        var stopCount = 0
        var lastTables: List<String> = emptyList()

        private var onEventCallback: (suspend (SupabaseRealtimeEvent) -> Unit)? = null
        private var onStatusCallback: ((RealtimeEngineState) -> Unit)? = null
        private var onReconnectedCallback: (suspend () -> Unit)? = null

        val remoteProfiles = mutableMapOf<String, UserDto>()
        val remoteTeamMembers = mutableMapOf<String, MutableList<TeamMemberDto>>()
        val remoteInvitations = mutableListOf<TeamInvitationDto>()
        val remoteResults = mutableListOf<TournamentResultDto>()
        val remoteDirectMessages = mutableListOf<ChatMessageDto>()
        val remoteGlobalMessages = mutableListOf<ChatMessageDto>()
        var fetchChatCallCount = 0
        var fetchInvitationsCallCount = 0

        override fun currentAccessTokenOrNull(): String? = if (sessionActive) "test_jwt_token" else null
        override suspend fun hasActiveSession(): Boolean = sessionActive

        override fun startRealtimeSession(
            scope: CoroutineScope,
            accessToken: String?,
            tables: List<String>,
            onEvent: suspend (SupabaseRealtimeEvent) -> Unit,
            onStatusChanged: (RealtimeEngineState) -> Unit,
            onReconnected: suspend () -> Unit,
            onSubscribedTablesChanged: (Set<String>) -> Unit
        ): Job {
            startCount++
            lastTables = tables
            onEventCallback = onEvent
            onStatusCallback = onStatusChanged
            onReconnectedCallback = onReconnected
            onStatusChanged(RealtimeEngineState.CONNECTED)
            onSubscribedTablesChanged(tables.toSet())
            return Job(scope.coroutineContext[Job])
        }

        override suspend fun stopRealtimeSession() {
            stopCount++
            onStatusCallback?.invoke(RealtimeEngineState.DISCONNECTED)
            onEventCallback = null
            onReconnectedCallback = null
        }

        suspend fun emitRealtimeEvent(event: SupabaseRealtimeEvent) {
            onEventCallback?.invoke(event)
        }

        suspend fun simulateReconnect() {
            onStatusCallback?.invoke(RealtimeEngineState.RECONNECTING)
            onStatusCallback?.invoke(RealtimeEngineState.CONNECTED)
            onReconnectedCallback?.invoke()
        }

        override suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> {
            return Result.success(remoteProfiles.filterKeys { it in userIds })
        }

        override suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> {
            return Result.success(remoteTeamMembers[teamId].orEmpty())
        }

        override suspend fun fetchTeamInvitations(): Result<List<TeamInvitationDto>> {
            fetchInvitationsCallCount++
            return Result.success(remoteInvitations.toList())
        }

        override suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> {
            fetchChatCallCount++
            return when (channelType.uppercase()) {
                "GLOBAL" -> remoteGlobalMessages.toList()
                "DIRECT" -> remoteDirectMessages.filter { it.channelId == channelId }
                else -> emptyList()
            }
        }

        override suspend fun getAllDirectMessagesForCurrentUser(): List<ChatMessageDto> {
            return remoteDirectMessages.toList()
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeRemote = FakeRealtimeSupabaseDataSource().apply {
            remoteProfiles[userAId] = UserDto(
                id = userAId,
                fullName = "Alpha Captain",
                username = "alpha",
                freeFireIgn = userAIgn,
                freeFireUid = "10001001"
            )
            remoteProfiles[userBId] = UserDto(
                id = userBId,
                fullName = "Bravo Sniper",
                username = "bravo",
                freeFireIgn = userBIgn,
                freeFireUid = "20002002"
            )
        }
        repository = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false,
            appContext = context
        )
        runBlocking {
            val userA = UserEntity(
                id = userAId,
                fullName = "Alpha Captain",
                username = "alpha",
                email = "alpha@revora.gg",
                freeFireIgn = userAIgn,
                freeFireUid = "10001001",
                preferredMode = "SQUAD",
                teamName = "Alpha Squad",
                role = "PLAYER",
                walletBalance = 50.0,
                isLoggedIn = true
            )
            db.arenaXDao().insertUser(userA)
            db.arenaXDao().loginUser(userAId)
            db.arenaXDao().insertTeam(
                TeamEntity(
                    id = teamAlphaId,
                    name = "Alpha Squad",
                    tag = "ALP",
                    leaderUserId = userAId,
                    leaderIgn = userAIgn
                )
            )
            db.arenaXDao().insertTeamMember(
                TeamMemberEntity(
                    id = "tm_leader",
                    teamId = teamAlphaId,
                    userId = userAId,
                    ign = userAIgn,
                    uid = "10001001",
                    role = "LEADER"
                )
            )
            repository.restoreSession()
        }
        viewModel = ArenaXViewModel(repository)
    }

    @After
    fun tearDown() {
        runBlocking { repository.stopRealtimeSync() }
        db.close()
    }

    @Test
    fun lifecycle_startsOnAuth_syncsMissedEventsOnReconnect_andStopsOnLogout() = runBlocking {
        repository.startRealtimeSyncIfAuthenticated(userAId)
        assertEquals(RealtimeEngineState.CONNECTED, repository.realtimeState.value)
        assertTrue(fakeRemote.startCount >= 1)
        assertTrue(
            fakeRemote.lastTables.containsAll(
                listOf(
                    "chat_messages",
                    "squad_recruitment_posts",
                    "friend_requests",
                    "team_invitations",
                    "tournament_results"
                )
            )
        )

        // Simulate disconnect + missed global chat message written on server while offline
        fakeRemote.remoteGlobalMessages.add(
            ChatMessageDto(
                id = "msg_missed_1",
                senderId = userBId,
                channelType = "GLOBAL",
                channelId = "global_community",
                senderName = userBIgn,
                senderRole = "PLAYER",
                message = "Catchup message while reconnecting",
                createdAt = "2026-11-13T10:00:00Z"
            )
        )
        fakeRemote.simulateReconnect()

        val afterReconnect = db.arenaXDao().getChatMessageByIdOnce("msg_missed_1")
        assertNotNull("Reconnect catch-up sync must pull missed global message", afterReconnect)
        assertEquals("Catchup message while reconnecting", afterReconnect?.message)

        // Foreground hook triggers debounced catch-up
        fakeRemote.remoteInvitations.add(
            TeamInvitationDto(
                id = "inv_fg_1",
                teamId = teamAlphaId,
                playerId = userAId,
                invitedBy = userBId,
                message = "Foreground invite",
                status = "PENDING"
            )
        )
        repository.onAppForegrounded(forceSync = true)
        assertTrue(fakeRemote.fetchChatCallCount >= 1)

        // Logout stops Realtime session cleanly
        fakeRemote.sessionActive = false
        repository.logout()
        assertEquals(1, fakeRemote.stopCount)
        assertEquals(RealtimeEngineState.DISCONNECTED, repository.realtimeState.value)
    }

    @Test
    fun realtimeChatMessages_insertSoftDeleteTombstone_hardDelete_andDeduplication() = runBlocking {
        repository.startRealtimeSyncIfAuthenticated(userAId)

        // 1. Insert new Global message from User B
        val insertEvent = SupabaseRealtimeEvent(
            table = "chat_messages",
            action = RealtimeActionType.INSERT,
            commitTimestamp = "2026-11-13T10:01:00Z",
            record = buildJsonObject {
                put("id", "msg_live_1")
                put("sender_id", userBId)
                put("channel_type", "GLOBAL")
                put("channel_id", "global_community")
                put("sender_name", userBIgn)
                put("sender_role", "PLAYER")
                put("message", "Live squad scrim at 9 PM!")
                put("created_at", "2026-11-13T10:01:00Z")
                put("is_deleted", false)
            }
        )
        fakeRemote.emitRealtimeEvent(insertEvent)
        // Duplicate exact event should be safely ignored
        fakeRemote.emitRealtimeEvent(insertEvent)

        val inserted = db.arenaXDao().getChatMessageByIdOnce("msg_live_1")
        assertNotNull(inserted)
        assertEquals("Live squad scrim at 9 PM!", inserted?.message)
        assertFalse(inserted?.isDeleted ?: true)

        // 2. Soft-delete UPDATE -> renders deleted tombstone immediately
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "chat_messages",
                action = RealtimeActionType.UPDATE,
                commitTimestamp = "2026-11-13T10:02:00Z",
                record = buildJsonObject {
                    put("id", "msg_live_1")
                    put("sender_id", userBId)
                    put("channel_type", "GLOBAL")
                    put("channel_id", "global_community")
                    put("sender_name", userBIgn)
                    put("sender_role", "PLAYER")
                    put("message", "This message was deleted by the user.")
                    put("created_at", "2026-11-13T10:01:00Z")
                    put("is_deleted", true)
                    put("deleted_by", userBId)
                }
            )
        )
        val softDeleted = db.arenaXDao().getChatMessageByIdOnce("msg_live_1")
        assertNotNull(softDeleted)
        assertTrue(softDeleted?.isDeleted == true)
        assertEquals("This message was deleted by the user.", softDeleted?.message)

        // 3. Unauthorized DIRECT chat for two other players is ignored by security guard
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "chat_messages",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "msg_unauth_direct")
                    put("sender_id", userBId)
                    put("channel_type", "DIRECT")
                    put("channel_id", "dm_22222222-2222-4222-8222-222222222222__99999999-9999-4999-8999-999999999999")
                    put("sender_name", userBIgn)
                    put("message", "Private message not for User A")
                    put("created_at", "2026-11-13T10:02:30Z")
                }
            )
        )
        assertNull(db.arenaXDao().getChatMessageByIdOnce("msg_unauth_direct"))

        // 4. Hard DELETE removes non-tombstoned message cleanly
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "chat_messages",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "msg_hard_del_1")
                    put("sender_id", userBId)
                    put("channel_type", "GLOBAL")
                    put("channel_id", "global_community")
                    put("sender_name", userBIgn)
                    put("message", "Temporary msg")
                    put("created_at", "2026-11-13T10:03:00Z")
                }
            )
        )
        assertNotNull(db.arenaXDao().getChatMessageByIdOnce("msg_hard_del_1"))
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "chat_messages",
                action = RealtimeActionType.DELETE,
                oldRecord = buildJsonObject { put("id", "msg_hard_del_1") }
            )
        )
        assertNull(db.arenaXDao().getChatMessageByIdOnce("msg_hard_del_1"))
    }

    @Test
    fun realtimeRecruitmentJoinRequestsInvitesAndNotifications_propagateImmediately() = runBlocking {
        repository.startRealtimeSyncIfAuthenticated(userAId)

        // 1. Squad Recruitment Post INSERT -> UPDATE -> DELETE
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "squad_recruitment_posts",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "post_rt_1")
                    put("team_id", teamAlphaId)
                    put("leader_user_id", userAId)
                    put("team_name", "Alpha Squad")
                    put("team_tag", "ALP")
                    put("game_mode", "BR Squad")
                    put("role_needed", "Sniper")
                    put("open_slots", 2)
                    put("recruitment_status", "OPEN")
                    put("is_open", true)
                    put("description", "Need tournament sniper")
                }
            )
        )
        assertEquals(1, repository.squadRecruitmentPosts.value.size)
        assertEquals("Sniper", repository.squadRecruitmentPosts.value.first().roleNeeded)

        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "squad_recruitment_posts",
                action = RealtimeActionType.UPDATE,
                record = buildJsonObject {
                    put("id", "post_rt_1")
                    put("team_id", teamAlphaId)
                    put("leader_user_id", userAId)
                    put("team_name", "Alpha Squad")
                    put("team_tag", "ALP")
                    put("open_slots", 0)
                    put("recruitment_status", "FULL")
                    put("is_open", false)
                }
            )
        )
        assertEquals("CLOSED", repository.squadRecruitmentPosts.value.first().resolvedRecruitmentStatus)

        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "squad_recruitment_posts",
                action = RealtimeActionType.DELETE,
                oldRecord = buildJsonObject { put("id", "post_rt_1") }
            )
        )
        assertTrue(repository.squadRecruitmentPosts.value.isEmpty())

        // 2. Player Availability Post INSERT + enrichment -> UPDATE -> DELETE
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "player_availability_posts",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "avail_rt_1")
                    put("player_id", userBId)
                    put("preferred_mode", "CS 4v4")
                    put("preferred_role", "Sniper")
                    put("play_style", "Aggressive")
                    put("availability", "Evening")
                    put("description", "Live LFT sniper")
                    put("is_active", true)
                }
            )
        )
        val avail = repository.playerAvailabilityPosts.value.firstOrNull { it.id == "avail_rt_1" }
        assertNotNull(avail)
        assertEquals(userBIgn, avail?.playerIgn)
        assertEquals(true, avail?.isActive)

        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "player_availability_posts",
                action = RealtimeActionType.UPDATE,
                record = buildJsonObject {
                    put("id", "avail_rt_1")
                    put("player_id", userBId)
                    put("is_active", false)
                    put("availability", "UNAVAILABLE")
                }
            )
        )
        assertFalse(repository.playerAvailabilityPosts.value.first().isActive)

        // 3. Team Join Request INSERT -> ACCEPTED updates squad roster
        fakeRemote.remoteTeamMembers[teamAlphaId] = mutableListOf(
            TeamMemberDto(id = "tm_leader", teamId = teamAlphaId, userId = userAId, role = "LEADER"),
            TeamMemberDto(id = "tm_bravo", teamId = teamAlphaId, userId = userBId, role = "MEMBER")
        )
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "team_join_requests",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "join_rt_1")
                    put("team_id", teamAlphaId)
                    put("player_id", userBId)
                    put("requested_role", "Sniper")
                    put("message", "Pick me up!")
                    put("status", "PENDING")
                }
            )
        )
        val pendingReq = repository.teamJoinRequests.value.firstOrNull { it.id == "join_rt_1" }
        assertNotNull(pendingReq)
        assertEquals(userBIgn, pendingReq?.applicantIgn)

        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "team_join_requests",
                action = RealtimeActionType.UPDATE,
                record = buildJsonObject {
                    put("id", "join_rt_1")
                    put("team_id", teamAlphaId)
                    put("player_id", userBId)
                    put("requested_role", "Sniper")
                    put("status", "ACCEPTED")
                }
            )
        )
        assertEquals("ACCEPTED", repository.teamJoinRequests.value.first().status)
        val roster = db.arenaXDao().getTeamMembersOnce(teamAlphaId)
        assertTrue(roster.any { it.userId == userBId })

        // 4. User Notification for squad invitation triggers invitation refresh automatically
        fakeRemote.remoteInvitations.add(
            TeamInvitationDto(
                id = "inv_rt_cross_1",
                teamId = teamAlphaId,
                playerId = userAId,
                invitedBy = userBId,
                message = "Come join!",
                status = "PENDING"
            )
        )
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "user_notifications",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "notif_inv_1")
                    put("user_id", userAId)
                    put("notification_type", "SQUAD_INVITATION")
                    put("title", "Squad Invite")
                    put("body", "You received a squad invitation")
                    put("destination", "squad_finder")
                    put("is_read", false)
                }
            )
        )
        assertTrue(repository.teamInvitations.value.any { it.id == "inv_rt_cross_1" })
        assertTrue(db.arenaXDao().getUserNotificationsOnce(userAId).any { it.id == "notif_inv_1" })

        // 5. Wallet account UPDATE updates Room wallet + sessionUser balance live
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "wallet_accounts",
                action = RealtimeActionType.UPDATE,
                record = buildJsonObject {
                    put("id", "wa_1")
                    put("user_id", userAId)
                    put("currency_code", "AC")
                    put("available_balance", 1250)
                    put("pending_balance", 0)
                }
            )
        )
        assertEquals(1250, db.arenaXDao().getWalletAccountOnce(userAId)?.availableBalance)
        assertEquals(1250.0, repository.sessionUser.value?.walletBalance ?: 0.0, 0.01)

        // 6. Direct team_invitations Realtime INSERT -> UPDATE -> DELETE
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "team_invitations",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "inv_direct_rt_1")
                    put("team_id", teamAlphaId)
                    put("player_id", userBId)
                    put("invited_by", userAId)
                    put("message", "Direct realtime invite!")
                    put("status", "PENDING")
                }
            )
        )
        assertTrue(repository.teamInvitations.value.any { it.id == "inv_direct_rt_1" && it.status == "PENDING" })

        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "team_invitations",
                action = RealtimeActionType.DELETE,
                oldRecord = buildJsonObject { put("id", "inv_direct_rt_1") }
            )
        )
        assertFalse(repository.teamInvitations.value.any { it.id == "inv_direct_rt_1" })

        // 7. Direct tournament_results Realtime INSERT -> Room immediate update
        fakeRemote.emitRealtimeEvent(
            SupabaseRealtimeEvent(
                table = "tournament_results",
                action = RealtimeActionType.INSERT,
                record = buildJsonObject {
                    put("id", "res_direct_rt_1")
                    put("tournament_id", "tour_rt_1")
                    put("user_id", userAId)
                    put("team_name", "Alpha Squad")
                    put("rank", 1)
                    put("kills", 12)
                    put("points", 30)
                    put("prize_amount", 500)
                }
            )
        )
        assertTrue(db.arenaXDao().getAllResultsOnce().any { it.id == "res_direct_rt_1" && it.rank == 1 && it.kills == 12 })
    }

    @Test
    fun activeComposeChatScreen_updatesImmediatelyOnRealtimeInsertAndDeleteWithoutRestart() {
        runBlocking {
            repository.startRealtimeSyncIfAuthenticated(userAId)
        }
        viewModel.openGlobalChat()
        assertEquals(ChatNavigationDestination.GLOBAL_CHAT, viewModel.chatDestination.value)

        composeTestRule.setContent {
            MyApplicationTheme {
                SquadAndChatScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Emit a real-time message from User B while User A stays on active GLOBAL_CHAT screen
        runBlocking {
            fakeRemote.emitRealtimeEvent(
                SupabaseRealtimeEvent(
                    table = "chat_messages",
                    action = RealtimeActionType.INSERT,
                    commitTimestamp = "2026-11-13T11:00:00Z",
                    record = buildJsonObject {
                        put("id", "msg_ui_rt_1")
                        put("sender_id", userBId)
                        put("channel_type", "GLOBAL")
                        put("channel_id", "global_community")
                        put("sender_name", userBIgn)
                        put("sender_role", "PLAYER")
                        put("message", "Instant live realtime hello!")
                        put("created_at", "2026-11-13T11:00:00Z")
                    }
                )
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithText("Instant live realtime hello!", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Instant live realtime hello!", substring = true)
            .assertIsDisplayed()

        // Now User B deletes the message -> active UI immediately replaces text with deleted tombstone
        runBlocking {
            fakeRemote.emitRealtimeEvent(
                SupabaseRealtimeEvent(
                    table = "chat_messages",
                    action = RealtimeActionType.UPDATE,
                    commitTimestamp = "2026-11-13T11:01:00Z",
                    record = buildJsonObject {
                        put("id", "msg_ui_rt_1")
                        put("sender_id", userBId)
                        put("channel_type", "GLOBAL")
                        put("channel_id", "global_community")
                        put("sender_name", userBIgn)
                        put("sender_role", "PLAYER")
                        put("message", "This message was deleted by the user.")
                        put("created_at", "2026-11-13T11:00:00Z")
                        put("is_deleted", true)
                    }
                )
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithText("This message was deleted by the user.", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("This message was deleted by the user.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun activeComposeSquadModalAndFriendState_updateImmediatelyOnRealtimeEvents() {
        runBlocking {
            repository.startRealtimeSyncIfAuthenticated(userAId)
        }
        viewModel.openSquadDetails(teamAlphaId)

        composeTestRule.setContent {
            val inspected by viewModel.inspectedSquadForDetails.collectAsState()
            MyApplicationTheme {
                androidx.compose.material3.Text(text = inspected?.name.orEmpty())
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithText("Alpha Squad").fetchSemanticsNodes().isNotEmpty()
        }

        // Update squad name via Realtime event while inspected modal flow is observed
        runBlocking {
            fakeRemote.emitRealtimeEvent(
                SupabaseRealtimeEvent(
                    table = "teams",
                    action = RealtimeActionType.UPDATE,
                    commitTimestamp = "2026-11-13T11:05:00Z",
                    record = buildJsonObject {
                        put("id", teamAlphaId)
                        put("name", "Alpha Esports Pro")
                        put("tag", "AEP")
                        put("leader_user_id", userAId)
                        put("recruitment_status", "OPEN")
                    }
                )
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithText("Alpha Esports Pro").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Alpha Esports Pro").assertIsDisplayed()
    }
}
