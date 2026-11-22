package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.PlayerAvailabilityPostDto
import com.example.data.remote.dto.SquadRecruitmentPostDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamInvitationDto
import com.example.data.remote.dto.TeamJoinRequestDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.service.RevoraFirebaseMessagingService
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

/**
 * End-to-end unit & Robolectric contract tests for:
 * **Revora v1.2 - Squad Recruitment & Invitation Hotfix**
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraSquadRecruitmentHotfixTest {

    private lateinit var context: Context
    private lateinit var db: ArenaXDatabase
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // =========================================================================
    // 1. LIVE SUPABASE SCHEMA JSON CONTRACT VERIFICATION
    // =========================================================================

    @Test
    fun recruitmentAndInvitationDtos_matchLiveSupabaseSchemaColumns() {
        val joinReq = TeamJoinRequestDto(
            id = "req_1",
            teamId = "team_alpha",
            recruitmentPostId = "post_alpha",
            playerId = "player_123",
            requestedRole = "Rush",
            message = "Active daily",
            status = "PENDING"
        )
        val joinJson = json.encodeToString(joinReq)
        assertTrue(joinJson.contains("\"player_id\":\"player_123\""))
        assertTrue(joinJson.contains("\"requested_role\":\"Rush\""))
        assertFalse(joinJson.contains("applicant_user_id"))
        assertFalse(joinJson.contains("p_preferred_role"))

        val avail = PlayerAvailabilityPostDto(
            id = "avail_1",
            playerId = "player_123",
            preferredMode = "CS 4v4",
            preferredRole = "Sniper",
            playStyle = "Tactical",
            availability = "Evening",
            description = "Looking for tournament roster",
            isActive = true
        )
        val availJson = json.encodeToString(avail)
        assertTrue(availJson.contains("\"player_id\":\"player_123\""))
        assertTrue(availJson.contains("\"preferred_mode\":\"CS 4v4\""))
        assertTrue(availJson.contains("\"preferred_role\":\"Sniper\""))
        assertTrue(availJson.contains("\"play_style\":\"Tactical\""))
        assertTrue(availJson.contains("\"availability\":\"Evening\""))
        assertTrue(availJson.contains("\"description\":\"Looking for tournament roster\""))
        assertTrue(availJson.contains("\"is_active\":true"))
        assertFalse(availJson.contains("\"user_id\""))

        val invitation = TeamInvitationDto(
            id = "inv_1",
            teamId = "team_alpha",
            playerId = "player_123",
            invitedBy = "leader_1",
            message = "Join Alpha",
            status = "PENDING"
        )
        val invJson = json.encodeToString(invitation)
        assertTrue(invJson.contains("\"team_id\":\"team_alpha\""))
        assertTrue(invJson.contains("\"player_id\":\"player_123\""))
        assertTrue(invJson.contains("\"invited_by\":\"leader_1\""))
        assertTrue(invitation.isPending)
        assertEquals("Pending", invitation.normalizedStatusLabel)

        val roleSlots = buildJsonObject {
            put("Rush", 1)
            put("Sniper", 1)
        }
        val squadPost = SquadRecruitmentPostDto(
            id = "post_alpha",
            teamId = "team_alpha",
            roleSlots = roleSlots,
            recruitmentStatus = "CLOSED",
            isOpen = false
        )
        val squadPostJson = json.encodeToString(squadPost)
        assertTrue(squadPostJson.contains("\"role_slots\""))
        assertTrue(squadPostJson.contains("\"is_open\":false"))

        val teamDto = TeamDto(
            id = "team_alpha",
            name = "Alpha",
            tag = "ALP",
            leaderUserId = "leader_1",
            recruitmentStatus = "CLOSED"
        )
        teamDto.toEntity()
        assertEquals("CLOSED", SupabaseConfig.getSquadRecruitmentStatus("team_alpha"))
        SupabaseConfig.updateSquadRecruitmentStatus("team_alpha", "OPEN")
    }

    // =========================================================================
    // 2. FIND A TEAM FLOW: REQUEST -> LEADER ACCEPT/REJECT -> APPLICANT CANCEL
    // =========================================================================

    @Test
    fun findATeamFlow_supportsPendingAcceptRejectCancel_andBlocksViceCaptainOrNonLeader() = runBlocking {
        val fakeRemote = HotfixFakeSupabaseDataSource()
        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)

        val leader = makeUser("leader_1", "CAPTAIN_RVX", "100001")
        val viceCaptain = makeUser("vc_1", "VC_RVX", "100002")
        val applicant = makeUser("player_1", "RUSHER_RVX", "100003", loggedIn = true)
        val applicantTwo = makeUser("player_2", "SNIPER_RVX", "100004")

        listOf(leader, viceCaptain, applicant, applicantTwo).forEach { u ->
            fakeRemote.publicProfiles[u.id] = UserDto(
                id = u.id,
                username = u.username,
                freeFireIgn = u.freeFireIgn,
                freeFireUid = u.freeFireUid
            )
        }

        val team = TeamEntity(
            id = "team_vanguard",
            name = "Vanguard",
            tag = "VGD",
            leaderUserId = leader.id,
            leaderIgn = leader.freeFireIgn
        )
        db.arenaXDao().insertTeam(team)
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_leader", teamId = team.id, userId = leader.id, ign = leader.freeFireIgn, uid = leader.freeFireUid, role = "LEADER")
        )
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_vc", teamId = team.id, userId = viceCaptain.id, ign = viceCaptain.freeFireIgn, uid = viceCaptain.freeFireUid, role = "VICE_CAPTAIN")
        )
        fakeRemote.remoteTeams.add(
            TeamDto(id = team.id, name = team.name, tag = team.tag, leaderUserId = leader.id, recruitmentStatus = "OPEN")
        )
        fakeRemote.remoteTeamMembers[team.id] = mutableListOf(
            TeamMemberDto(id = "tm_leader", teamId = team.id, userId = leader.id, role = "LEADER"),
            TeamMemberDto(id = "tm_vc", teamId = team.id, userId = viceCaptain.id, role = "VICE_CAPTAIN")
        )

        // 1. Applicant sends join request
        db.arenaXDao().insertUser(applicant)
        fakeRemote.activeUserId = applicant.id
        val reqRes = repo.requestTeamJoin(team.id, "Rush", "Ready for scrims")
        assertTrue(reqRes.isSuccess)
        val req1 = reqRes.getOrThrow()
        assertEquals("PENDING", req1.status)
        assertEquals(applicant.id, req1.playerId)
        assertEquals("Rush", req1.requestedRole)

        // 2. Applicant cancels own pending request -> CANCELLED
        val cancelRes = repo.cancelTeamJoinRequest(req1.id)
        assertTrue(cancelRes.isSuccess)
        assertEquals("CANCELLED", repo.teamJoinRequests.value.first { it.id == req1.id }.status)
        assertEquals("Cancelled", repo.teamJoinRequests.value.first { it.id == req1.id }.normalizedStatusLabel)

        // 3. Applicant sends a fresh request
        val reqRes2 = repo.requestTeamJoin(team.id, "Rush", "Second request after withdrawal")
        assertTrue(reqRes2.isSuccess)
        val req2 = reqRes2.getOrThrow()

        // 4. Vice-Captain CANNOT accept join requests (strict Squad Leader only)
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(viceCaptain.copy(isLoggedIn = true))
        fakeRemote.activeUserId = viceCaptain.id
        val vcAttempt = repo.respondTeamJoinRequest(req2.id, accept = true)
        assertTrue(vcAttempt.isFailure)
        assertEquals(RevoraErrorHandler.MSG_LEADER_ONLY, vcAttempt.exceptionOrNull()?.message)
        assertEquals("PENDING", repo.teamJoinRequests.value.first { it.id == req2.id }.status)

        // 5. Squad Leader accepts -> ACCEPTED + remote team_members synced to Room
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader.copy(isLoggedIn = true))
        fakeRemote.activeUserId = leader.id
        val acceptRes = repo.respondTeamJoinRequest(req2.id, accept = true)
        assertTrue(acceptRes.isSuccess)
        assertEquals("ACCEPTED", repo.teamJoinRequests.value.first { it.id == req2.id }.status)
        val membersAfterAccept = db.arenaXDao().getTeamMembersOnce(team.id)
        assertTrue(membersAfterAccept.any { it.userId == applicant.id })

        // 6. ApplicantTwo sends join request -> Leader rejects -> REJECTED & not added to squad
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(applicantTwo.copy(isLoggedIn = true))
        fakeRemote.activeUserId = applicantTwo.id
        val reqRes3 = repo.requestTeamJoin(team.id, "Sniper", "Need sniper slot")
        assertTrue(reqRes3.isSuccess)
        val req3 = reqRes3.getOrThrow()

        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader.copy(isLoggedIn = true))
        fakeRemote.activeUserId = leader.id
        val rejectRes = repo.respondTeamJoinRequest(req3.id, accept = false)
        assertTrue(rejectRes.isSuccess)
        assertEquals("REJECTED", repo.teamJoinRequests.value.first { it.id == req3.id }.status)
        val membersAfterReject = db.arenaXDao().getTeamMembersOnce(team.id)
        assertFalse(membersAfterReject.any { it.userId == applicantTwo.id })
    }

    @Test
    fun findATeam_blocksClosedFullAndAlreadyInSquadPlayers_andPropagatesRpcFailure() = runBlocking {
        val fakeRemote = HotfixFakeSupabaseDataSource()
        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)

        val player = makeUser("free_player", "FREE_ONE", "200001", loggedIn = true)
        db.arenaXDao().insertUser(player)
        fakeRemote.activeUserId = player.id

        // Closed squad rejected
        SupabaseConfig.updateSquadRecruitmentStatus("team_closed", "CLOSED")
        val closedRes = repo.requestTeamJoin("team_closed", "Assault", "Hello")
        assertTrue(closedRes.isFailure)
        assertEquals(RevoraErrorHandler.MSG_SQUAD_CLOSED, closedRes.exceptionOrNull()?.message)
        SupabaseConfig.updateSquadRecruitmentStatus("team_closed", "OPEN")

        // Full squad (5 members) rejected
        db.arenaXDao().insertTeam(
            TeamEntity(id = "team_full", name = "Full Squad", tag = "FUL", leaderUserId = "ldr_f", leaderIgn = "LDR_F")
        )
        for (i in 1..5) {
            db.arenaXDao().insertTeamMember(
                TeamMemberEntity(id = "tm_f_$i", teamId = "team_full", userId = "mem_$i", ign = "MEM_$i", uid = "9000$i")
            )
        }
        val fullRes = repo.requestTeamJoin("team_full", "Support", "Let me in")
        assertTrue(fullRes.isFailure)
        assertEquals(RevoraErrorHandler.MSG_SQUAD_FULL, fullRes.exceptionOrNull()?.message)

        // Player already in a squad cannot join another squad
        db.arenaXDao().insertTeam(
            TeamEntity(id = "team_existing", name = "Existing Squad", tag = "EXS", leaderUserId = "ldr_ex", leaderIgn = "LDR_EX")
        )
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_own", teamId = "team_existing", userId = player.id, ign = player.freeFireIgn, uid = player.freeFireUid)
        )
        val inSquadRes = repo.requestTeamJoin("team_open", "Rush", "Join second squad")
        assertTrue(inSquadRes.isFailure)
        assertTrue(
            inSquadRes.exceptionOrNull()?.message?.contains("already in squad", ignoreCase = true) == true
        )

        // Free agent encounters backend RPC error -> failure propagated cleanly, never silent success
        db.arenaXDao().deleteTeamMembersByTeamId("team_existing")
        fakeRemote.failNextJoinRpc = true
        val rpcFailRes = repo.requestTeamJoin("team_open", "Rush", "Hi")
        assertTrue(rpcFailRes.isFailure)
        assertEquals(0, repo.teamJoinRequests.value.size)
    }

    // =========================================================================
    // 3. RECRUIT PLAYERS FLOW: PLAYER_ID UPSERT & UNPUBLISH PRESERVES HISTORY
    // =========================================================================

    @Test
    fun recruitPlayers_unpublishDeactivatesWithoutDeletingAccountOrSquadHistory() = runBlocking {
        val fakeRemote = HotfixFakeSupabaseDataSource()
        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)

        val player = makeUser("recruitee_1", "RECRUIT_STAR", "300001", loggedIn = true)
        db.arenaXDao().insertUser(player)
        db.arenaXDao().insertTeam(
            TeamEntity(id = "hist_team", name = "Past Roster", tag = "PST", leaderUserId = player.id, leaderIgn = player.freeFireIgn)
        )
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_hist", teamId = "hist_team", userId = player.id, ign = player.freeFireIgn, uid = player.freeFireUid, role = "LEADER")
        )
        fakeRemote.activeUserId = player.id

        // Publish availability profile using player_id upsert
        val publishRes = repo.upsertPlayerAvailabilityPost(
            PlayerAvailabilityPostDto(
                playerId = player.id,
                preferredMode = "BR Squad",
                preferredRole = "IGL",
                playStyle = "Tactical",
                availability = "Evening",
                description = "Experienced scrim IGL",
                isActive = true
            )
        )
        assertTrue(publishRes.isSuccess)
        assertEquals(1, repo.playerAvailabilityPosts.value.size)
        assertTrue(repo.playerAvailabilityPosts.value.first().isActive)

        // Upsert updates same player_id row cleanly instead of duplicating
        val updateRes = repo.upsertPlayerAvailabilityPost(
            PlayerAvailabilityPostDto(
                playerId = player.id,
                preferredMode = "CS 4v4",
                preferredRole = "Sniper",
                playStyle = "Balanced",
                availability = "Weekend",
                description = "Updated recruitment profile",
                isActive = true
            )
        )
        assertTrue(updateRes.isSuccess)
        assertEquals(1, fakeRemote.availabilityPosts.size)
        assertEquals("Sniper", fakeRemote.availabilityPosts.first().preferredRole)

        // Unpublish sets is_active = false and keeps user account + squad records untouched
        val unpublishRes = repo.setPlayerAvailabilityActive(false)
        assertTrue(unpublishRes.isSuccess)
        assertTrue(repo.playerAvailabilityPosts.value.none { it.playerId == player.id && it.isActive })
        assertFalse(fakeRemote.availabilityPosts.first { it.playerId == player.id }.isActive)

        assertNotNull(db.arenaXDao().getUserById(player.id))
        assertNotNull(db.arenaXDao().getTeamByIdOnce("hist_team"))
        assertEquals(1, db.arenaXDao().getTeamMembersOnce("hist_team").size)
    }

    // =========================================================================
    // 4. SQUAD INVITATIONS: SEND, DUPLICATE GUARD, ACCEPT, REJECT, CANCEL
    // =========================================================================

    @Test
    fun squadInvitationsFlow_endToEndLeaderInvitePlayerAcceptRejectAndLeaderCancel() = runBlocking {
        val fakeRemote = HotfixFakeSupabaseDataSource()
        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeRemote, autoInitSync = false)

        val leader = makeUser("inv_leader", "INV_CAPTAIN", "400001", loggedIn = true)
        val member = makeUser("inv_member", "INV_MEMBER", "400002")
        val targetOne = makeUser("inv_target_1", "INV_TARGET_1", "400003")
        val targetTwo = makeUser("inv_target_2", "INV_TARGET_2", "400004")

        val team = TeamEntity(
            id = "team_inv_1",
            name = "Apex Titans",
            tag = "APT",
            leaderUserId = leader.id,
            leaderIgn = leader.freeFireIgn
        )
        db.arenaXDao().insertTeam(team)
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_inv_l", teamId = team.id, userId = leader.id, ign = leader.freeFireIgn, uid = leader.freeFireUid, role = "LEADER")
        )
        db.arenaXDao().insertTeamMember(
            TeamMemberEntity(id = "tm_inv_m", teamId = team.id, userId = member.id, ign = member.freeFireIgn, uid = member.freeFireUid, role = "VICE_CAPTAIN")
        )
        fakeRemote.remoteTeams.add(
            TeamDto(id = team.id, name = team.name, tag = team.tag, leaderUserId = leader.id)
        )
        fakeRemote.remoteTeamMembers[team.id] = mutableListOf(
            TeamMemberDto(id = "tm_inv_l", teamId = team.id, userId = leader.id, role = "LEADER"),
            TeamMemberDto(id = "tm_inv_m", teamId = team.id, userId = member.id, role = "VICE_CAPTAIN")
        )

        // 1. Non-leader cannot send squad invitation
        db.arenaXDao().insertUser(member.copy(isLoggedIn = true))
        fakeRemote.activeUserId = member.id
        val nonLeaderInvite = repo.sendTeamInvitation(team.id, targetOne.id, "Come join")
        assertTrue(nonLeaderInvite.isFailure)
        assertEquals(RevoraErrorHandler.MSG_LEADER_ONLY, nonLeaderInvite.exceptionOrNull()?.message)

        // 2. Leader sends squad invitation -> PENDING
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader)
        fakeRemote.activeUserId = leader.id
        val inviteRes1 = repo.sendTeamInvitation(team.id, targetOne.id, "Join as Rusher")
        assertTrue(inviteRes1.isSuccess)
        val inv1 = inviteRes1.getOrThrow()
        assertEquals("PENDING", inv1.status)

        // 3. Duplicate pending invitation blocked
        val dupInvite = repo.sendTeamInvitation(team.id, targetOne.id, "Second invite")
        assertTrue(dupInvite.isFailure)
        assertEquals(RevoraErrorHandler.MSG_DUPLICATE_INVITATION, dupInvite.exceptionOrNull()?.message)

        // 4. Leader sends second invitation to targetTwo and cancels it -> CANCELLED
        val inviteRes2 = repo.sendTeamInvitation(team.id, targetTwo.id, "Join as Sniper")
        assertTrue(inviteRes2.isSuccess)
        val inv2 = inviteRes2.getOrThrow()
        val cancelInvRes = repo.cancelTeamInvitation(inv2.id)
        assertTrue(cancelInvRes.isSuccess)
        assertEquals("CANCELLED", repo.teamInvitations.value.first { it.id == inv2.id }.status)

        // 5. TargetOne accepts invitation -> ACCEPTED + joins squad via remote member sync
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(targetOne.copy(isLoggedIn = true))
        fakeRemote.activeUserId = targetOne.id
        val acceptInvRes = repo.respondTeamInvitation(inv1.id, accept = true)
        assertTrue(acceptInvRes.isSuccess)
        assertEquals("ACCEPTED", repo.teamInvitations.value.first { it.id == inv1.id }.status)
        assertTrue(db.arenaXDao().getTeamMembersOnce(team.id).any { it.userId == targetOne.id })

        // 6. Player already in squad cannot accept another invitation
        val anotherInv = TeamInvitationDto(
            id = "inv_other_squad",
            teamId = "team_other",
            playerId = targetOne.id,
            invitedBy = "other_ldr",
            message = "Switch squads",
            status = "PENDING"
        )
        fakeRemote.invitations.add(anotherInv)
        repo.syncSquadRecruitmentData(targetOne.id)
        val acceptWhileInSquad = repo.respondTeamInvitation(anotherInv.id, accept = true)
        assertTrue(acceptWhileInSquad.isFailure)
        assertEquals(RevoraErrorHandler.MSG_ALREADY_IN_SQUAD, acceptWhileInSquad.exceptionOrNull()?.message)

        // 7. TargetTwo rejects a fresh invitation -> REJECTED without joining
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader)
        fakeRemote.activeUserId = leader.id
        val inviteRes3 = repo.sendTeamInvitation(team.id, targetTwo.id, "Try again")
        assertTrue(inviteRes3.isSuccess)
        val inv3 = inviteRes3.getOrThrow()

        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(targetTwo.copy(isLoggedIn = true))
        fakeRemote.activeUserId = targetTwo.id
        val rejectInvRes = repo.respondTeamInvitation(inv3.id, accept = false)
        assertTrue(rejectInvRes.isSuccess)
        assertEquals("REJECTED", repo.teamInvitations.value.first { it.id == inv3.id }.status)
        assertFalse(db.arenaXDao().getTeamMembersOnce(team.id).any { it.userId == targetTwo.id })
    }

    // =========================================================================
    // 5. NOTIFICATION DEEP LINK SANITIZATION
    // =========================================================================

    @Test
    fun notificationDeepLinks_routeSquadFinderJoinRequestsAndInvitationsProperly() {
        assertEquals("squad_invitations", RevoraFirebaseMessagingService.sanitizeDestination("squad_invitations"))
        assertEquals("squad_invitations", RevoraFirebaseMessagingService.sanitizeDestination("team_invitation"))
        assertEquals("squad_join_requests", RevoraFirebaseMessagingService.sanitizeDestination("squad_join_requests"))
        assertEquals("squad_join_requests", RevoraFirebaseMessagingService.sanitizeDestination("team_join_request"))
        assertEquals("squad_finder", RevoraFirebaseMessagingService.sanitizeDestination("squad_finder"))
        assertEquals("squad_finder", RevoraFirebaseMessagingService.sanitizeDestination("find_squad"))
        assertEquals("find_team", RevoraFirebaseMessagingService.sanitizeDestination("find_team"))
        assertEquals("recruit_players", RevoraFirebaseMessagingService.sanitizeDestination("recruit_players"))
    }

    private fun makeUser(id: String, ign: String, uid: String, loggedIn: Boolean = false): UserEntity {
        return UserEntity(
            id = id,
            fullName = ign,
            username = ign.lowercase(),
            email = "${ign.lowercase()}@revora.gg",
            mobileNumber = "9000000000",
            freeFireIgn = ign,
            freeFireUid = uid,
            role = "PLAYER",
            isLoggedIn = loggedIn
        )
    }
}

private class HotfixFakeSupabaseDataSource : SupabaseDataSource() {
    var activeUserId: String = ""
    var failNextJoinRpc: Boolean = false

    val publicProfiles = mutableMapOf<String, UserDto>()
    val remoteTeams = mutableListOf<TeamDto>()
    val remoteTeamMembers = mutableMapOf<String, MutableList<TeamMemberDto>>()
    val availabilityPosts = mutableListOf<PlayerAvailabilityPostDto>()
    val joinReqs = mutableListOf<TeamJoinRequestDto>()
    val invitations = mutableListOf<TeamInvitationDto>()

    override suspend fun hasActiveSession(): Boolean = activeUserId.isNotBlank()

    override suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> {
        val map = userIds.mapNotNull { id ->
            publicProfiles[id]?.let { id to it.copy(email = "", mobileNumber = "") }
        }.toMap()
        return Result.success(map)
    }

    override suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> =
        Result.success(remoteTeamMembers[teamId]?.toList().orEmpty())

    override suspend fun getTeamMembers(teamId: String): List<TeamMemberDto> =
        remoteTeamMembers[teamId]?.toList().orEmpty()

    override suspend fun fetchSquadRecruitmentPosts(): Result<List<SquadRecruitmentPostDto>> =
        Result.success(emptyList())

    override suspend fun fetchPlayerAvailabilityPosts(): Result<List<PlayerAvailabilityPostDto>> =
        Result.success(availabilityPosts.filter { it.isActive })

    override suspend fun upsertPlayerAvailabilityPost(post: PlayerAvailabilityPostDto): Result<PlayerAvailabilityPostDto> {
        val ownerId = post.playerId.ifBlank { activeUserId }
        val normalized = post.copy(playerId = ownerId)
        availabilityPosts.removeAll { it.playerId == ownerId }
        availabilityPosts.add(normalized)
        return Result.success(normalized)
    }

    override suspend fun setPlayerAvailabilityActive(active: Boolean): Result<Unit> {
        availabilityPosts.replaceAll {
            if (it.playerId == activeUserId) it.copy(isActive = active) else it
        }
        return Result.success(Unit)
    }

    override suspend fun fetchTeamJoinRequests(teamId: String?, userId: String?): Result<List<TeamJoinRequestDto>> {
        return Result.success(
            joinReqs.filter {
                (teamId == null || it.teamId == teamId) &&
                    (userId == null || it.playerId == userId)
            }
        )
    }

    override suspend fun requestTeamJoin(
        teamId: String,
        requestedRole: String,
        message: String
    ): Result<TeamJoinRequestDto> {
        if (failNextJoinRpc) {
            failNextJoinRpc = false
            return Result.failure(IllegalStateException("P0001: backend unavailable"))
        }
        if (joinReqs.any { it.teamId == teamId && it.playerId == activeUserId && it.status == "PENDING" }) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_DUPLICATE_REQUEST))
        }
        val dto = TeamJoinRequestDto(
            id = "tjr_${joinReqs.size + 1}",
            teamId = teamId,
            playerId = activeUserId,
            requestedRole = requestedRole,
            message = message,
            status = "PENDING"
        )
        joinReqs.add(dto)
        return Result.success(dto)
    }

    override suspend fun respondTeamJoinRequest(requestId: String, accept: Boolean): Result<Unit> {
        val idx = joinReqs.indexOfFirst { it.id == requestId }
        if (idx < 0) return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        val existing = joinReqs[idx]
        if (existing.playerId == activeUserId) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        joinReqs[idx] = existing.copy(
            status = if (accept) "ACCEPTED" else "REJECTED",
            reviewedBy = activeUserId
        )
        if (accept) {
            val members = remoteTeamMembers.getOrPut(existing.teamId) { mutableListOf() }
            if (members.none { it.userId == existing.playerId }) {
                members.add(
                    TeamMemberDto(
                        id = "tm_${existing.playerId}",
                        teamId = existing.teamId,
                        userId = existing.playerId,
                        role = existing.effectiveRequestedRole
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    override suspend fun cancelTeamJoinRequest(requestId: String): Result<Unit> {
        val idx = joinReqs.indexOfFirst { it.id == requestId }
        if (idx < 0) return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        val existing = joinReqs[idx]
        if (existing.playerId != activeUserId) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        joinReqs[idx] = existing.copy(status = "CANCELLED")
        return Result.success(Unit)
    }

    override suspend fun fetchTeamInvitations(): Result<List<TeamInvitationDto>> {
        return Result.success(
            invitations.filter { it.playerId == activeUserId || it.invitedBy == activeUserId }
        )
    }

    override suspend fun sendTeamInvitation(
        teamId: String,
        playerId: String,
        message: String
    ): Result<TeamInvitationDto> {
        if (invitations.any { it.teamId == teamId && it.playerId == playerId && it.isPending }) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_DUPLICATE_INVITATION))
        }
        val dto = TeamInvitationDto(
            id = "tinv_${invitations.size + 1}",
            teamId = teamId,
            playerId = playerId,
            invitedBy = activeUserId,
            message = message,
            status = "PENDING"
        )
        invitations.add(dto)
        return Result.success(dto)
    }

    override suspend fun respondTeamInvitation(invitationId: String, accept: Boolean): Result<Unit> {
        val idx = invitations.indexOfFirst { it.id == invitationId }
        if (idx < 0) return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        val existing = invitations[idx]
        if (existing.playerId != activeUserId) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        invitations[idx] = existing.copy(status = if (accept) "ACCEPTED" else "REJECTED")
        if (accept) {
            val members = remoteTeamMembers.getOrPut(existing.teamId) { mutableListOf() }
            if (members.none { it.userId == existing.playerId }) {
                members.add(
                    TeamMemberDto(
                        id = "tm_${existing.playerId}",
                        teamId = existing.teamId,
                        userId = existing.playerId,
                        role = "MEMBER"
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    override suspend fun cancelTeamInvitation(invitationId: String): Result<Unit> {
        val idx = invitations.indexOfFirst { it.id == invitationId }
        if (idx < 0) return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        val existing = invitations[idx]
        if (existing.invitedBy != activeUserId) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_LEADER_ONLY))
        }
        invitations[idx] = existing.copy(status = "CANCELLED")
        return Result.success(Unit)
    }
}
