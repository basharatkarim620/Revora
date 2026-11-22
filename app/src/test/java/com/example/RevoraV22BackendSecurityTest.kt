package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDao
import com.example.data.local.ArenaXDatabase
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Comprehensive Backend Security & Database Integrity Test Suite for Revora v2.2.
 * Verifies all 6 mandatory security domains from the V2.2 Backend Security Master Task:
 * 1. Direct Personal Chat Security (A-B privacy, User C denial, sender impersonation, channel ID manipulation, block check)
 * 2. Global Chat Security (authenticated access, sender match, strict isolation from DIRECT & TEAM messages)
 * 3. Squad / Team Chat Security (member access, non-member denial, immediate access revocation upon removal)
 * 4. Friend Request Security (self-request guard, reverse-pair duplicate guard, receiver-only accept/decline, participant privacy)
 * 5. Team Recruitment & Join Request Security (team ownership check, non-leader denial, max capacity 4 check, duplicate member prevention)
 * 6. Championships, Championship Stages, Audit Logs, App Configurations, & Live SQL Migration Compatibility Audit
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraV22BackendSecurityTest {

    private lateinit var db: ArenaXDatabase
    private lateinit var dao: ArenaXDao
    private lateinit var fakeRemote: InMemorySecureSupabaseDataSource
    private lateinit var repository: ArenaXRepository

    private val userA = UserEntity(
        id = "11111111-1111-4111-8111-111111111111",
        fullName = "Player Alpha",
        username = "alpha",
        email = "alpha@revora.gg",
        freeFireIgn = "Alpha_IGL",
        freeFireUid = "10000001",
        role = "PLAYER",
        isLoggedIn = true
    )

    private val userB = UserEntity(
        id = "22222222-2222-4222-8222-222222222222",
        fullName = "Player Bravo",
        username = "bravo",
        email = "bravo@revora.gg",
        freeFireIgn = "Bravo_Sniper",
        freeFireUid = "10000002",
        role = "PLAYER",
        isLoggedIn = false
    )

    private val userC = UserEntity(
        id = "33333333-3333-4333-8333-333333333333",
        fullName = "Player Charlie",
        username = "charlie",
        email = "charlie@revora.gg",
        freeFireIgn = "Charlie_Rush",
        freeFireUid = "10000003",
        role = "PLAYER",
        isLoggedIn = false
    )

    private val organizerA = UserEntity(
        id = "44444444-4444-4444-8444-444444444444",
        fullName = "Organizer One",
        username = "org_one",
        email = "org1@revora.gg",
        freeFireIgn = "Org_One",
        freeFireUid = "10000004",
        role = "ORGANIZER",
        isLoggedIn = false
    )

    private val organizerB = UserEntity(
        id = "55555555-5555-4555-8555-555555555555",
        fullName = "Organizer Two",
        username = "org_two",
        email = "org2@revora.gg",
        freeFireIgn = "Org_Two",
        freeFireUid = "10000005",
        role = "ORGANIZER",
        isLoggedIn = false
    )

    private val adminUser = UserEntity(
        id = "99999999-9999-4999-8999-999999999999",
        fullName = "Revora Admin",
        username = "admin",
        email = "admin@revora.gg",
        freeFireIgn = "Revora_Admin",
        freeFireUid = "99999999",
        role = "ADMIN",
        isLoggedIn = false
    )

    class InMemorySecureSupabaseDataSource : SupabaseDataSource() {
        var activeUserId: String? = null
        val remoteMessages = mutableListOf<ChatMessageDto>()
        val remoteTeams = mutableMapOf<String, TeamDto>()
        val remoteTeamMembers = mutableListOf<TeamMemberDto>()

        override suspend fun hasActiveSession(): Boolean = !activeUserId.isNullOrBlank()

        override suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> {
            val authUid = activeUserId ?: return Result.failure(Exception("Not authenticated"))
            if (!authUid.equals(message.senderId, ignoreCase = true)) {
                return Result.failure(Exception("RLS Violation: sender_id must match auth.uid()"))
            }
            val saved = message.copy(createdAt = "2026-11-09T10:00:00Z")
            remoteMessages.add(saved)
            return Result.success(saved)
        }

        override suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> {
            if (!hasActiveSession()) return emptyList()
            return remoteMessages.filter {
                it.channelType.equals(channelType, ignoreCase = true) && it.channelId == channelId
            }
        }

        override suspend fun ensureRemoteTeamAndMembership(
            preferredTeamId: String,
            name: String,
            tag: String,
            leaderUserId: String,
            allowCreateIfMissing: Boolean
        ): Result<TeamDto?> {
            val authUid = activeUserId ?: leaderUserId
            val team = remoteTeams[preferredTeamId]
                ?: remoteTeams.values.firstOrNull { it.leaderUserId == authUid }
            if (team != null) {
                val isLeader = team.leaderUserId == authUid
                val isMember = remoteTeamMembers.any { it.teamId == team.id && it.userId == authUid }
                if (isLeader || isMember) {
                    return Result.success(team)
                }
            }
            return Result.success(null)
        }

        override suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> {
            return Result.success(remoteTeamMembers.filter { it.teamId == teamId })
        }
    }

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.arenaXDao()
        fakeRemote = InMemorySecureSupabaseDataSource()
        repository = ArenaXRepository(dao = dao, remote = fakeRemote, autoInitSync = false)

        dao.insertUser(userA)
        dao.insertUser(userB)
        dao.insertUser(userC)
        dao.insertUser(organizerA)
        dao.insertUser(organizerB)
        dao.insertUser(adminUser)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun switchActiveUser(user: UserEntity) {
        dao.logoutAllUsers()
        dao.insertUser(user.copy(isLoggedIn = true))
        dao.loginUser(user.id)
        fakeRemote.activeUserId = user.id
    }

    // =========================================================================
    // 1. DIRECT PERSONAL CHAT SECURITY (6 Required Scenarios)
    // =========================================================================

    @Test
    fun testDirectChat_ParticipantsCanSendAndRead_ThirdPartyAndImpersonationBlocked() = runBlocking {
        val channelAB = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        val channelBA = SupabaseConfig.buildDirectChannelId(userB.id, userA.id)
        assertEquals("Deterministic channel ID must be identical for both participants", channelAB, channelBA)
        assertTrue(SupabaseConfig.isValidDirectChannelFormat(channelAB))

        // 1. User A sends message to User B
        switchActiveUser(userA)
        val sendResA = repository.sendChatMessage("DIRECT", channelAB, userA, "Hey Bravo, ready for scrims?")
        assertTrue("User A should be able to send message in A-B conversation", sendResA.isSuccess)

        // 2. User B syncs, reads, and replies to User A
        switchActiveUser(userB)
        val syncResB = repository.syncChatMessages("DIRECT", channelAB)
        assertTrue("User B should be able to read A-B conversation", syncResB.isSuccess)
        assertEquals(1, syncResB.getOrThrow().size)
        assertEquals("Hey Bravo, ready for scrims?", syncResB.getOrThrow().first().message)

        val replyResB = repository.sendChatMessage("DIRECT", channelAB, userB, "Yes Alpha, joining lobby now!")
        assertTrue("User B should be able to reply in A-B conversation", replyResB.isSuccess)

        // 3. User C cannot read or send messages in A-B conversation
        switchActiveUser(userC)
        val syncResC = repository.syncChatMessages("DIRECT", channelAB)
        assertTrue("User C must be blocked from reading A-B conversation", syncResC.isFailure)

        val sendResC = repository.sendChatMessage("DIRECT", channelAB, userC, "Snooping on A and B")
        assertTrue("User C must be blocked from sending to A-B conversation", sendResC.isFailure)

        // 4. User A cannot impersonate User B as sender while authenticated as User A
        switchActiveUser(userA)
        val impersonateRes = repository.sendChatMessage("DIRECT", channelAB, userB, "Fake message pretending to be B")
        assertTrue("User A must not be able to impersonate User B as sender", impersonateRes.isFailure)
    }

    @Test
    fun testDirectChat_ChannelIdManipulationAndBlockedConnectionRejected() {
        val knownUsers = setOf(userA.id, userB.id, userC.id, userA.freeFireIgn, userB.freeFireIgn, userC.freeFireIgn)

        // 5. Channel ID manipulation checks
        val reversedUnsorted = "dm_${userB.id.lowercase()}__${userA.id.lowercase()}"
        assertFalse("Unsorted channel_id must be rejected", SupabaseConfig.isValidDirectChannelFormat(reversedUnsorted))
        assertFalse(SupabaseConfig.isAuthorizedForDirectChannel(reversedUnsorted, userA.id, userA.freeFireIgn))

        val selfChat = "dm_${userA.id.lowercase()}__${userA.id.lowercase()}"
        assertFalse("Self-chat channel_id must be rejected", SupabaseConfig.isValidDirectChannelFormat(selfChat))

        val wildcardInjection = "dm_%__${userB.id.lowercase()}"
        assertFalse("Wildcard pattern injection must be rejected", SupabaseConfig.isValidDirectChannelFormat(wildcardInjection))

        val fakeUserChannel = SupabaseConfig.buildDirectChannelId(userA.id, "nonexistent_ghost_user")
        assertFalse(
            "Channel referencing a nonexistent user must be rejected when validated against known users",
            SupabaseConfig.isAuthorizedForDirectChannel(
                channelId = fakeUserChannel,
                userId = userA.id,
                userIgn = userA.freeFireIgn,
                knownValidUserKeys = knownUsers
            )
        )

        // 6. Blocked user connection fails
        val validChannelAB = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        assertFalse(
            "Direct messaging must be rejected when peer is blocked",
            SupabaseConfig.canSendDirectMessage(
                channelId = validChannelAB,
                authenticatedUserId = userA.id,
                messageSenderId = userA.id,
                senderIgn = userA.freeFireIgn,
                knownValidUserKeys = knownUsers,
                blockedPeerKeys = setOf(userB.id)
            )
        )
    }

    // =========================================================================
    // 2. GLOBAL CHAT SECURITY (3 Required Scenarios)
    // =========================================================================

    @Test
    fun testGlobalChat_AuthenticatedAccess_SenderValidation_AndStrictChannelIsolation() = runBlocking {
        // 1. Authenticated users can send and read Global Chat messages
        switchActiveUser(userA)
        val globalSendA = repository.sendChatMessage("GLOBAL", "global_community", userA, "GG everyone in Global Chat!")
        assertTrue("Authenticated user A should send Global Chat message", globalSendA.isSuccess)

        // Sending a Direct Chat message between A and B
        val directChannelAB = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        val directSendA = repository.sendChatMessage("DIRECT", directChannelAB, userA, "Private secret strategy for B")
        assertTrue(directSendA.isSuccess)

        // 2. Sender ID must match authenticated user in Global Chat
        val forgedGlobalSend = repository.sendChatMessage("GLOBAL", "global_community", userC, "Forged sender in Global")
        assertTrue("Global Chat must reject messages where sender != authenticated user", forgedGlobalSend.isFailure)

        // Invalid channel_id for GLOBAL chat is rejected
        val invalidGlobalChannel = repository.sendChatMessage("GLOBAL", directChannelAB, userA, "Trying to write GLOBAL into DM channel")
        assertTrue("Global Chat must reject non-global_community channel_id", invalidGlobalChannel.isFailure)

        // 3. Global Chat never leaks Direct Chat or Squad Chat messages
        switchActiveUser(userC)
        val syncedGlobal = repository.syncChatMessages("GLOBAL", "global_community")
        assertTrue(syncedGlobal.isSuccess)
        val globalMessages = dao.getMessages("GLOBAL", "global_community").first()
        assertEquals(1, globalMessages.size)
        assertEquals("GG everyone in Global Chat!", globalMessages.first().message)
        assertFalse(
            "Global Chat must never contain private DIRECT messages",
            globalMessages.any { it.message.contains("Private secret strategy") || it.channelType == "DIRECT" }
        )
    }

    // =========================================================================
    // 3. SQUAD / TEAM CHAT SECURITY (3 Required Scenarios)
    // =========================================================================

    @Test
    fun testSquadChat_MembersAllowed_NonMembersBlocked_RemovedMembersLoseAccessImmediately() = runBlocking {
        val teamId = "77777777-7777-4777-8777-777777777777"
        val teamEntity = TeamEntity(
            id = teamId,
            name = "Revora Elite",
            tag = "RVE",
            leaderUserId = userA.id,
            leaderIgn = userA.freeFireIgn
        )
        dao.insertTeam(teamEntity)
        fakeRemote.remoteTeams[teamId] = TeamDto(
            id = teamId,
            name = "Revora Elite",
            tag = "RVE",
            leaderUserId = userA.id
        )

        val leaderMember = TeamMemberEntity(
            id = "mem_leader_a",
            teamId = teamId,
            userId = userA.id,
            ign = userA.freeFireIgn,
            uid = userA.freeFireUid,
            role = "LEADER"
        )
        val memberB = TeamMemberEntity(
            id = "mem_player_b",
            teamId = teamId,
            userId = userB.id,
            ign = userB.freeFireIgn,
            uid = userB.freeFireUid,
            role = "MEMBER"
        )
        dao.insertTeamMember(leaderMember)
        dao.insertTeamMember(memberB)
        fakeRemote.remoteTeamMembers.add(TeamMemberDto(id = leaderMember.id, teamId = teamId, userId = userA.id, role = "LEADER"))
        fakeRemote.remoteTeamMembers.add(TeamMemberDto(id = memberB.id, teamId = teamId, userId = userB.id, role = "MEMBER"))

        // 1. Team leader (User A) and team member (User B) can send and read messages in their team channel
        switchActiveUser(userA)
        val leaderSend = repository.sendChatMessage("TEAM", teamId, userA, "Drop Clock Tower at 20:00 IST")
        assertTrue("Team leader A should send squad message", leaderSend.isSuccess)

        switchActiveUser(userB)
        val memberSync = repository.syncChatMessages("TEAM", teamId)
        assertTrue("Team member B should read squad messages", memberSync.isSuccess)
        assertEquals(1, memberSync.getOrThrow().size)

        val memberSend = repository.sendChatMessage("TEAM", teamId, userB, "Copy that leader!")
        assertTrue("Team member B should send squad message", memberSend.isSuccess)

        // 2. Non-member (User C) cannot read or send messages in that team channel
        switchActiveUser(userC)
        val nonMemberRead = repository.syncChatMessages("TEAM", teamId)
        assertTrue("Non-member C must be blocked from reading squad chat", nonMemberRead.isFailure)

        val nonMemberSend = repository.sendChatMessage("TEAM", teamId, userC, "Infiltrating squad chat")
        assertTrue("Non-member C must be blocked from sending to squad chat", nonMemberSend.isFailure)

        // 3. Removed member (User B) loses access immediately upon removal from team_members
        dao.removeTeamMember(memberB.id)
        fakeRemote.remoteTeamMembers.removeAll { it.id == memberB.id }

        switchActiveUser(userB)
        val removedMemberRead = repository.syncChatMessages("TEAM", teamId)
        assertTrue("Removed member B must immediately lose read access to squad chat", removedMemberRead.isFailure)

        val removedMemberSend = repository.sendChatMessage("TEAM", teamId, userB, "Still trying to chat after removal")
        assertTrue("Removed member B must immediately lose send access to squad chat", removedMemberSend.isFailure)
    }

    // =========================================================================
    // 4. FRIEND REQUEST SECURITY (6 Required Scenarios)
    // =========================================================================

    @Test
    fun testFriendRequestSecurity_AllSixScenarios() {
        val existingPairs = mutableMapOf<Pair<String, String>, String>()

        // 1. User A sends request to User B -> succeeds
        val sendAB = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userA.id,
            senderUserId = userA.id,
            receiverUserId = userB.id,
            currentStatus = null,
            targetStatus = "PENDING",
            existingPairStatuses = existingPairs
        )
        assertTrue("User A should be able to send friend request to User B", sendAB.isSuccess)
        val canonicalAB = userA.id.lowercase() to userB.id.lowercase()
        existingPairs[canonicalAB] = "PENDING"

        // 2. User A cannot accept their own friend request
        val senderSelfAccept = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userA.id,
            senderUserId = userA.id,
            receiverUserId = userB.id,
            currentStatus = "PENDING",
            targetStatus = "ACCEPTED",
            existingPairStatuses = existingPairs
        )
        assertTrue("Sender A must NOT be allowed to accept their own friend request", senderSelfAccept.isFailure)

        // 3. User B (receiver) can accept or decline the request
        val receiverAccept = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userB.id,
            senderUserId = userA.id,
            receiverUserId = userB.id,
            currentStatus = "PENDING",
            targetStatus = "ACCEPTED",
            existingPairStatuses = existingPairs
        )
        assertTrue("Receiver B must be allowed to accept the pending request", receiverAccept.isSuccess)

        val receiverDecline = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userB.id,
            senderUserId = userA.id,
            receiverUserId = userB.id,
            currentStatus = "PENDING",
            targetStatus = "DECLINED",
            existingPairStatuses = existingPairs
        )
        assertTrue("Receiver B must be allowed to decline the pending request", receiverDecline.isSuccess)

        // 4. User C (third party) cannot update the request
        val thirdPartyUpdate = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userC.id,
            senderUserId = userA.id,
            receiverUserId = userB.id,
            currentStatus = "PENDING",
            targetStatus = "ACCEPTED",
            existingPairStatuses = existingPairs
        )
        assertTrue("Third-party User C must NOT be allowed to update A-B friend request", thirdPartyUpdate.isFailure)

        // 5. Self-request fails (User A -> User A)
        val selfRequest = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userA.id,
            senderUserId = userA.id,
            receiverUserId = userA.id,
            currentStatus = null,
            targetStatus = "PENDING",
            existingPairStatuses = existingPairs
        )
        assertTrue("Self friend request must be rejected", selfRequest.isFailure)

        // 6. Duplicate and reverse-direction request (User B -> User A when A -> B already exists) fails
        val duplicateReverse = SupabaseConfig.validateFriendRequestAction(
            actorUserId = userB.id,
            senderUserId = userB.id,
            receiverUserId = userA.id,
            currentStatus = null,
            targetStatus = "PENDING",
            existingPairStatuses = existingPairs
        )
        assertTrue("Reverse-direction duplicate friend request must be rejected", duplicateReverse.isFailure)
    }

    // =========================================================================
    // 5. TEAM RECRUITMENT & JOIN REQUEST SECURITY (4 Required Scenarios)
    // =========================================================================

    @Test
    fun testTeamRecruitmentSecurity_LeaderOwnership_NonLeaderBlocked_AndCapacityEnforced() {
        val teamId = "88888888-8888-4888-8888-888888888888"

        // 1. Team leader can create/update their own recruitment post
        val validLeaderPost = SupabaseConfig.validateSquadRecruitmentManage(
            actorUserId = userA.id,
            actorRole = userA.role,
            postLeaderUserId = userA.id,
            postTeamId = teamId,
            actualTeamLeaderUserId = userA.id,
            currentRosterCount = 2,
            requestedOpenSlots = 2
        )
        assertTrue("Verified team leader A should manage recruitment post", validLeaderPost.isSuccess)
        assertEquals(2, validLeaderPost.getOrThrow())

        // 2. Non-leader (User B) cannot modify another team's recruitment post or spoof team_id
        val nonLeaderAttempt = SupabaseConfig.validateSquadRecruitmentManage(
            actorUserId = userB.id,
            actorRole = userB.role,
            postLeaderUserId = userB.id,
            postTeamId = teamId,
            actualTeamLeaderUserId = userA.id,
            currentRosterCount = 2,
            requestedOpenSlots = 2
        )
        assertTrue("Non-leader B must be blocked from posting recruitment for team owned by A", nonLeaderAttempt.isFailure)

        // 3. Accepting a player or opening slots on a full squad (4/4 members) fails
        val fullSquadAttempt = SupabaseConfig.validateSquadRecruitmentManage(
            actorUserId = userA.id,
            actorRole = userA.role,
            postLeaderUserId = userA.id,
            postTeamId = teamId,
            actualTeamLeaderUserId = userA.id,
            currentRosterCount = 4,
            requestedOpenSlots = 1
        )
        assertTrue("Full squad (4/4 members) must reject opening recruitment slots", fullSquadAttempt.isFailure)

        // 4. Open slots are clamped to remaining capacity (e.g., 3 members -> max 1 open slot)
        val clampedSlots = SupabaseConfig.validateSquadRecruitmentManage(
            actorUserId = userA.id,
            actorRole = userA.role,
            postLeaderUserId = userA.id,
            postTeamId = teamId,
            actualTeamLeaderUserId = userA.id,
            currentRosterCount = 3,
            requestedOpenSlots = 3
        )
        assertTrue(clampedSlots.isSuccess)
        assertEquals(1, clampedSlots.getOrThrow())
    }

    // =========================================================================
    // 6. CHAMPIONSHIPS, STAGES, AUDIT LOGS, APP CONFIGS & SQL MIGRATION AUDIT
    // =========================================================================

    @Test
    fun testChampionshipAndStageAuthorization_AdminAndOwnerOnly() {
        // 1. Admin can create/update/delete any championship and its stages
        assertTrue(
            SupabaseConfig.canManageChampionshipOrStage(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                championshipOrganizerId = organizerA.id
            )
        )

        // 2. Organizer A can manage their own championship and its stages
        assertTrue(
            SupabaseConfig.canManageChampionshipOrStage(
                actorUserId = organizerA.id,
                actorRole = organizerA.role,
                championshipOrganizerId = organizerA.id
            )
        )

        // 3. Organizer B cannot modify Organizer A's championship or stages
        assertFalse(
            SupabaseConfig.canManageChampionshipOrStage(
                actorUserId = organizerB.id,
                actorRole = organizerB.role,
                championshipOrganizerId = organizerA.id
            )
        )

        // Organizer A cannot transfer ownership of their championship to Organizer B
        assertFalse(
            SupabaseConfig.canManageChampionshipOrStage(
                actorUserId = organizerA.id,
                actorRole = organizerA.role,
                championshipOrganizerId = organizerA.id,
                targetOrganizerIdOnWrite = organizerB.id
            )
        )

        // 4. Regular player cannot create, update, or delete championships or stages
        assertFalse(
            SupabaseConfig.canManageChampionshipOrStage(
                actorUserId = userA.id,
                actorRole = userA.role,
                championshipOrganizerId = userA.id
            )
        )
    }

    @Test
    fun testAdminAuditLogsAndAppConfigurationSecurity() {
        // Admin can insert audit log with their own actorUserId
        assertTrue(
            SupabaseConfig.validateAuditLogWrite(
                authenticatedUserId = adminUser.id,
                authenticatedRole = adminUser.role,
                actorUserIdInPayload = adminUser.id,
                actionType = "WALLET_SETTINGS_UPDATED"
            ).isSuccess
        )

        // Actor spoofing (actorUserId != authenticatedUserId) is rejected
        assertTrue(
            SupabaseConfig.validateAuditLogWrite(
                authenticatedUserId = organizerA.id,
                authenticatedRole = organizerA.role,
                actorUserIdInPayload = adminUser.id,
                actionType = "TOURNAMENT_CREATED"
            ).isFailure
        )

        // Organizer forging an Admin-only wallet/config audit action is rejected
        assertTrue(
            SupabaseConfig.validateAuditLogWrite(
                authenticatedUserId = organizerA.id,
                authenticatedRole = organizerA.role,
                actorUserIdInPayload = organizerA.id,
                actionType = "DEPOSIT_APPROVED"
            ).isFailure
        )

        // Regular player cannot write audit logs
        assertTrue(
            SupabaseConfig.validateAuditLogWrite(
                authenticatedUserId = userA.id,
                authenticatedRole = userA.role,
                actorUserIdInPayload = userA.id,
                actionType = "TOURNAMENT_CREATED"
            ).isFailure
        )

        // UPDATE and DELETE on audit logs are blocked
        assertTrue(
            SupabaseConfig.validateAuditLogWrite(
                authenticatedUserId = adminUser.id,
                authenticatedRole = adminUser.role,
                actorUserIdInPayload = adminUser.id,
                actionType = "WALLET_SETTINGS_UPDATED",
                operation = "DELETE"
            ).isFailure
        )

        // App configuration writes are restricted strictly to Admin
        assertTrue(SupabaseConfig.canModifyAppConfiguration(adminUser.id, adminUser.role))
        assertFalse(SupabaseConfig.canModifyAppConfiguration(organizerA.id, organizerA.role))
        assertFalse(SupabaseConfig.canModifyAppConfiguration(userA.id, userA.role))
    }

    @Test
    fun testSqlMigration20261109_CompletenessAndLiveSchemaCompatibility() {
        val migrationFile = listOf(
            File("../supabase/migrations/20261109_revora_v2_2_backend_security_correction.sql"),
            File("supabase/migrations/20261109_revora_v2_2_backend_security_correction.sql")
        ).firstOrNull { it.exists() }

        assertNotNull("Corrective SQL migration 20261109 must exist", migrationFile)
        val sql = migrationFile!!.readText()

        // 1. Must NOT reference nonexistent users.is_banned column
        assertFalse(
            "SQL migration must not reference nonexistent users.is_banned column",
            sql.contains("is_banned", ignoreCase = true)
        )

        // 2. Must expand chat_messages_channel_type_check to include 'DIRECT'
        assertTrue(sql.contains("chat_messages_channel_type_check"))
        assertTrue(sql.contains("'DIRECT'"))

        // 3. Must drop all conflicting permissive policies on chat_messages
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Users can view global and their team/support messages\" ON public.chat_messages"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"Authenticated users can send messages\" ON public.chat_messages"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"chat_messages_strict_channel_visibility\" ON public.chat_messages"))
        assertTrue(sql.contains("DROP POLICY IF EXISTS \"chat_messages_strict_channel_insert\" ON public.chat_messages"))

        // 4. Must enforce participant_a_id and participant_b_id for DIRECT chat and team membership for TEAM chat
        assertTrue(sql.contains("participant_a_id"))
        assertTrue(sql.contains("participant_b_id"))
        assertTrue(sql.contains("public.is_team_member_or_leader(channel_id, auth.uid())"))

        // 5. Must enforce friend_requests_no_self_request and uq_friend_requests_canonical_pair
        assertTrue(sql.contains("friend_requests_no_self_request"))
        assertTrue(sql.contains("uq_friend_requests_canonical_pair"))
        assertTrue(sql.contains("trg_enforce_friend_request_security"))

        // 6. Must enforce team ownership on squad_recruitment_posts and provide atomic accept_team_join_request RPC
        assertTrue(sql.contains("trg_enforce_squad_recruitment_security"))
        assertTrue(sql.contains("public.accept_team_join_request"))

        // 7. Must enforce championship and championship_stages ownership
        assertTrue(sql.contains("public.can_manage_championship(championship_id)"))
        assertTrue(sql.contains("championship_stages_insert_v22"))
        assertTrue(sql.contains("championship_stages_update_v22"))
        assertTrue(sql.contains("championship_stages_delete_v22"))

        // 8. Must enforce append-only admin_audit_logs and preserve 4 Find Your Squad app_configurations keys
        assertTrue(sql.contains("trg_enforce_admin_audit_log_integrity"))
        assertTrue(sql.contains("find_a_team_card_image_url"))
        assertTrue(sql.contains("find_a_team_card_active"))
        assertTrue(sql.contains("recruit_players_card_image_url"))
        assertTrue(sql.contains("recruit_players_card_active"))
    }
}
