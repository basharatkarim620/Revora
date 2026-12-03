package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.local.RegistrationEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletAccountEntity
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.*
import com.example.data.remote.storage.HybridRevoraStorageProvider
import com.example.data.remote.storage.PresignedUploadTicket
import com.example.data.remote.storage.RevoraMediaCategory
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive verification suite for:
 * # REVORA — COMPLETE BACKEND INTEGRATION AND PRODUCTION READINESS
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraBackendIntegrationReadinessTest {

    private lateinit var context: Context
    private lateinit var db: ArenaXDatabase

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
    // 1. CENTRALIZED ERROR HANDLER (Part 11)
    // =========================================================================

    @Test
    fun revoraErrorHandler_mapsAllTwelveCanonicalMessages_andMasksRawSqlErrors() {
        assertEquals(
            "You can chat only after your friend request is accepted.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("Direct chat blocked: friendship required (not friends)"))
        )
        assertEquals(
            "You've already sent this request.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("ERROR: duplicate key value violates unique constraint \"friend_requests_sender_recipient_idx\""))
        )
        assertEquals(
            "You don't have enough AC.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("P0001: insufficient wallet balance for tournament entry"))
        )
        assertEquals(
            "This tournament is full.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("Tournament capacity reached: max_slots full"))
        )
        assertEquals(
            "You don't have permission to do this.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("42501: new row violates row-level security policy for table \"championships\""))
        )
        assertEquals(
            "Please check your registration details.",
            RevoraErrorHandler.toUserMessage(IllegalArgumentException("Invalid registration or missing IGN"))
        )
        assertEquals(
            "You're already registered for this tournament.",
            RevoraErrorHandler.toUserMessage(
                IllegalStateException("duplicate key value violates unique constraint \"tournament_registrations_user_tour_key\""),
                RevoraErrorHandler.ErrorDomain.TOURNAMENT_JOIN
            )
        )
        assertEquals(
            "This request is no longer available.",
            RevoraErrorHandler.toUserMessage(IllegalStateException("Friend request expired or no longer pending"))
        )
        assertEquals(
            "Check your internet connection and try again.",
            RevoraErrorHandler.toUserMessage(java.net.UnknownHostException("soqgylafkwrrvlvuwbhw.supabase.co"))
        )
        assertEquals(
            "The request took too long. Please try again.",
            RevoraErrorHandler.toUserMessage(java.net.SocketTimeoutException("Read timed out"))
        )
        assertEquals(
            "Something went wrong. Please try again.",
            RevoraErrorHandler.toUserMessage(RuntimeException("POSTGREST 500: syntax error at or near SELECT FROM pg_catalog"))
        )
        assertEquals(
            "Couldn't upload your image. Please try again.",
            RevoraErrorHandler.toUserMessage(RuntimeException("Storage upload failed: S3 bucket rejected object"))
        )

        // Ensure raw SQL / stack trace strings passed to sanitizeMessageForUi are never leaked
        val sanitized = RevoraErrorHandler.sanitizeMessageForUi(
            "org.postgresql.util.PSQLException: ERROR: relation \"public.secret_table\" does not exist"
        )
        assertEquals("Something went wrong. Please try again.", sanitized)
        assertFalse(sanitized.contains("PSQLException"))
        assertFalse(sanitized.contains("secret_table"))
    }

    // =========================================================================
    // 2. SOCIAL: FRIEND REQUESTS & FRIENDSHIP GATE FOR DIRECT CHAT (Part 4)
    // =========================================================================

    @Test
    fun friendRequests_andDirectChatFriendshipGate_enforcedEndToEnd() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val alice = UserEntity(
            id = "11111111-1111-4111-8111-111111111111",
            fullName = "Alice",
            username = "alice_pro",
            email = "alice@revora.gg",
            mobileNumber = "9000000001",
            freeFireIgn = "RVX_ALICE",
            freeFireUid = "10000001",
            role = "PLAYER",
            isLoggedIn = true
        )
        val bob = UserEntity(
            id = "22222222-2222-4222-8222-222222222222",
            fullName = "Bob",
            username = "bob_sniper",
            email = "bob@revora.gg",
            mobileNumber = "9000000002",
            freeFireIgn = "RVX_BOB",
            freeFireUid = "10000002",
            role = "PLAYER",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(alice)
        db.arenaXDao().insertUser(bob)
        fakeRemote.activeUserId = alice.id

        // 1. Before friendship is accepted, with friendship gate enabled, direct chat is blocked
        repo.enforceFriendshipForDirectChat = true
        val directChannelId = SupabaseConfig.buildDirectChannelId(alice.id, bob.id)
        val blockedChatAttempt = repo.sendChatMessage(
            channelType = "DIRECT",
            channelId = directChannelId,
            sender = alice,
            text = "Hey Bob, can we duo?"
        )
        assertTrue(blockedChatAttempt.isFailure)
        assertEquals(
            "You can chat only after your friend request is accepted.",
            blockedChatAttempt.exceptionOrNull()?.message
        )

        // 2. Alice sends a friend request to Bob via send_friend_request(p_recipient_id)
        val sendRes = repo.sendFriendRequest(bob.id)
        assertTrue(sendRes.isSuccess)
        val createdRequest = sendRes.getOrThrow()
        assertEquals(alice.id, createdRequest.effectiveSenderId)
        assertEquals(bob.id, createdRequest.effectiveRecipientId)
        assertEquals("PENDING", createdRequest.status)

        // 3. Duplicate friend request is rejected with "You've already sent this request."
        val duplicateRes = repo.sendFriendRequest(bob.id)
        assertTrue(duplicateRes.isFailure)
        assertEquals("You've already sent this request.", duplicateRes.exceptionOrNull()?.message)

        // 4. While request is still PENDING, direct chat remains blocked
        val pendingChatAttempt = repo.sendChatMessage(
            channelType = "DIRECT",
            channelId = directChannelId,
            sender = alice,
            text = "Still pending..."
        )
        assertTrue(pendingChatAttempt.isFailure)
        assertEquals("You can chat only after your friend request is accepted.", pendingChatAttempt.exceptionOrNull()?.message)

        // 5. Bob accepts the friend request via respond_friend_request(p_request_id, true)
        val acceptRes = repo.respondFriendRequest(createdRequest.id, accept = true)
        assertTrue(acceptRes.isSuccess)
        assertTrue(repo.isAcceptedFriend(bob.id, alice.id, alice.freeFireIgn))

        // 6. Now Alice and Bob can send Direct Chat messages
        val allowedChatAttempt = repo.sendChatMessage(
            channelType = "DIRECT",
            channelId = directChannelId,
            sender = alice,
            text = "Awesome, let's play BR Duo!"
        )
        assertTrue(allowedChatAttempt.isSuccess)
    }

    // =========================================================================
    // 3. TEAMS: RECRUITMENT POSTS, AVAILABILITY & TEAM JOIN REQUESTS (Part 5)
    // =========================================================================

    @Test
    fun squadRecruitment_andTeamJoinRequests_workWithLiveSchemaRpcs() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val applicant = UserEntity(
            id = "33333333-3333-4333-8333-333333333333",
            fullName = "Rusher",
            username = "rusher_rvx",
            email = "rusher@revora.gg",
            mobileNumber = "9000000011",
            freeFireIgn = "RVX_RUSHER",
            freeFireUid = "20000002",
            role = "PLAYER",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(applicant)
        fakeRemote.activeUserId = applicant.id

        val teamId = "44444444-4444-4444-8444-444444444444"

        // Create squad recruitment post
        val postRes = repo.upsertSquadRecruitmentPost(
            SquadRecruitmentPostDto(
                id = "post_1",
                teamId = teamId,
                teamName = "Apex Predators",
                teamTag = "APX",
                leaderUserId = "leader_1",
                leaderIgn = "RVX_CAPTAIN",
                gameMode = "BR Squad",
                requiredRoles = listOf("Rush", "Sniper"),
                openSlots = 2,
                description = "Need active scrim players"
            )
        )
        assertTrue(postRes.isSuccess)
        assertEquals(1, repo.squadRecruitmentPosts.value.size)

        // Create player availability post
        val availRes = repo.upsertPlayerAvailabilityPost(
            PlayerAvailabilityPostDto(
                id = "avail_1",
                playerId = applicant.id,
                playerIgn = applicant.freeFireIgn,
                playerUid = applicant.freeFireUid,
                preferredRole = "Rush",
                preferredMode = "BR Squad",
                playStyle = "Aggressive",
                availability = "Evening",
                description = "Ready for daily scrims",
                isActive = true
            )
        )
        assertTrue(availRes.isSuccess)
        assertEquals(1, repo.playerAvailabilityPosts.value.size)

        // Applicant sends join request
        val joinReqRes = repo.requestTeamJoin(
            teamId = teamId,
            requestedRole = "Rush",
            message = "Let me join APX"
        )
        assertTrue(joinReqRes.isSuccess)
        val joinReq = joinReqRes.getOrThrow()
        assertEquals("PENDING", joinReq.status)

        // Duplicate join request is blocked
        val dupJoinRes = repo.requestTeamJoin(
            teamId = teamId,
            requestedRole = "Rush",
            message = "Duplicate request"
        )
        assertTrue(dupJoinRes.isFailure)
        assertEquals("You've already sent this request.", dupJoinRes.exceptionOrNull()?.message)

        // Captain accepts the join request (switch active user to the squad leader)
        val captain = applicant.copy(
            id = "leader_1",
            username = "captain_rvx",
            freeFireIgn = "RVX_CAPTAIN",
            isLoggedIn = true
        )
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(captain)
        db.arenaXDao().insertTeam(
            com.example.data.local.TeamEntity(
                id = teamId,
                name = "Apex Predators",
                tag = "APX",
                leaderUserId = captain.id,
                leaderIgn = captain.freeFireIgn
            )
        )
        fakeRemote.activeUserId = captain.id
        val acceptRes = repo.acceptTeamJoinRequest(joinReq.id)
        assertTrue(acceptRes.isSuccess)
        assertEquals("ACCEPTED", repo.teamJoinRequests.value.first { it.id == joinReq.id }.status)
    }

    // =========================================================================
    // 4. CHAMPIONSHIPS: OWNER_USER_ID, REGISTRATION & STANDINGS (Part 6)
    // =========================================================================

    @Test
    fun championshipSystem_respectsOwnerUserId_andRegistersTeamsViaRpc() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val organizer = UserEntity(
            id = "55555555-5555-4555-8555-555555555555",
            fullName = "Organizer",
            username = "organizer_rvx",
            email = "org@revora.gg",
            mobileNumber = "9000000020",
            freeFireIgn = "RVX_ORG",
            freeFireUid = "30000001",
            role = "ORGANIZER",
            isLoggedIn = true
        )
        val regularPlayer = organizer.copy(
            id = "66666666-6666-4666-8666-666666666666",
            role = "PLAYER",
            isLoggedIn = false
        )
        val adminUser = organizer.copy(
            id = "77777777-7777-4777-8777-777777777777",
            role = "ADMIN",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(organizer)

        val createChampRes = repo.createChampionship(
            ChampionshipDto(
                id = "champ_winter_1",
                ownerUserId = organizer.id,
                name = "Revora Winter Pro Series",
                description = "3-Stage Squad Championship",
                gameMode = "SQUAD",
                prizePoolAc = 50000,
                entryFeeAc = 500,
                maxTeams = 24
            )
        )
        assertTrue(createChampRes.isSuccess)
        val champ = createChampRes.getOrThrow()
        assertEquals(organizer.id, champ.effectiveOwnerUserId)

        // Verify ownership check uses owner_user_id (or ADMIN role)
        assertTrue(repo.canUserManageChampionship(organizer, champ))
        assertFalse(repo.canUserManageChampionship(regularPlayer, champ))
        assertTrue(repo.canUserManageChampionship(adminUser, champ))

        // Register team via register_championship_team
        val regRes = repo.registerChampionshipTeam(champ.id, "team_alpha", "Group A")
        assertTrue(regRes.isSuccess)

        // Duplicate registration returns "You're already registered for this tournament."
        val dupRegRes = repo.registerChampionshipTeam(champ.id, "team_alpha", "Group A")
        assertTrue(dupRegRes.isFailure)
        assertEquals("You're already registered for this tournament.", dupRegRes.exceptionOrNull()?.message)

        // Submit match result and load standings
        val submitRes = repo.submitChampionshipMatchResult(
            ChampionshipMatchResultDto(
                id = "cmr_1",
                championshipId = champ.id,
                matchId = "match_1",
                teamId = "team_alpha",
                teamName = "Alpha Squad",
                rank = 1,
                kills = 12,
                placementPoints = 12,
                killPoints = 12,
                totalPoints = 24,
                prizeWonAc = 5000
            )
        )
        assertTrue(submitRes.isSuccess)
        assertEquals(1, repo.championshipStandings.value[champ.id].orEmpty().size)
        assertEquals(24, repo.championshipStandings.value[champ.id]!!.first().totalPoints)
    }

    // =========================================================================
    // 5. TOURNAMENT CANCELLATION & WALLET REFUND IDEMPOTENCY (Part 8 & Part 9)
    // =========================================================================

    @Test
    fun cancelTournament_usesCancelTournamentAndRefundRpc_andNeverDoubleCreditsLocalWallet() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val player = UserEntity(
            id = "88888888-8888-4888-8888-888888888888",
            fullName = "Refund Tester",
            username = "refund_tester",
            email = "refund@revora.gg",
            mobileNumber = "9000000099",
            freeFireIgn = "RVX_REFUND",
            freeFireUid = "90000099",
            role = "ADMIN",
            walletBalance = 800.0, // 800 AC remaining after paying 200 AC entry fee
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(player)
        db.arenaXDao().insertWalletAccount(
            WalletAccountEntity(
                id = "wa_${player.id}",
                userId = player.id,
                availableBalance = 800,
                pendingBalance = 0
            )
        )
        fakeRemote.wallets[player.id] = WalletAccountDto(
            id = "wa_${player.id}",
            userId = player.id,
            availableBalance = 800,
            pendingBalance = 0
        )

        // Create tournament with 200 INR (200 AC) entry fee
        val tourId = "99999999-9999-4999-8999-999999999999"
        val now = System.currentTimeMillis()
        db.arenaXDao().insertTournament(
            TournamentEntity(
                id = tourId,
                name = "Evening BR Solo",
                mode = "SOLO",
                format = "BR Solo",
                mapName = "Prime Arena",
                entryFee = 200.0,
                prizePool = 2000.0,
                firstPrize = 1000.0,
                secondPrize = 600.0,
                rewardPerKill = 50.0,
                maxSlots = 48,
                registeredSlots = 1,
                matchTimeMillis = now + 3_600_000L,
                registrationDeadlineMillis = now + 1_800_000L,
                rules = "Fair play",
                status = "UPCOMING"
            )
        )
        db.arenaXDao().insertRegistration(
            RegistrationEntity(
                id = "reg_1",
                tournamentId = tourId,
                userId = player.id,
                teamName = "",
                playerIgn = player.freeFireIgn,
                playerUid = player.freeFireUid,
                teammateIgnList = "",
                slotNumber = 1,
                entryFeePaid = 200.0,
                paymentStatus = "PAID",
                status = "CONFIRMED",
                transactionRef = "tx_join_1",
                registeredAt = now
            )
        )

        // Simulate server-side authoritative refund in fakeRemote.cancelTournamentAndRefund
        val cancelRes = repo.cancelTournament(
            tournamentId = tourId,
            reason = "Server maintenance"
        )
        assertTrue(cancelRes.isSuccess)
        assertTrue(fakeRemote.cancelTournamentAndRefundCalled)

        // Wallet must be back at exactly 1,000 AC (NOT 1,200 AC from a double local refund!)
        val walletAfterCancel = db.arenaXDao().getWalletAccountOnce(player.id)
        assertNotNull(walletAfterCancel)
        assertEquals(1000, walletAfterCancel!!.availableBalance)
        assertEquals(1000.0, db.arenaXDao().getUserById(player.id)!!.walletBalance, 0.01)
    }

    // =========================================================================
    // 6. STORAGE ARCHITECTURE & VALIDATION (Part 13)
    // =========================================================================

    @Test
    fun hybridStorageProvider_usesPresignedUrlWhenIssued_andValidatesMimeAndSize() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        var uploadedBytesCount = 0
        val storageProvider = HybridRevoraStorageProvider(
            remote = fakeRemote,
            customPresignedUploader = { ticket, bytes, _ ->
                uploadedBytesCount = bytes.size
                Result.success(ticket.publicUrl)
            }
        )

        val validPngBytes = ByteArray(1024) { 1 }.apply {
            this[0] = 0x89.toByte()
            this[1] = 0x50.toByte()
            this[2] = 0x4E.toByte()
            this[3] = 0x47.toByte()
        }
        val uploadRes = storageProvider.uploadMedia(
            category = RevoraMediaCategory.AVATAR,
            fileName = "user_alice.png",
            imageBytes = validPngBytes,
            userId = "user_alice"
        )
        assertTrue(uploadRes.isSuccess)
        assertEquals(1024, uploadedBytesCount)
        assertEquals("https://cdn.revora.gg/public/avatars/user_alice.png", uploadRes.getOrThrow())

        // Oversized file is rejected with "Couldn't upload your image. Please try again."
        val oversizedBytes = ByteArray(6 * 1024 * 1024)
        val oversizedRes = storageProvider.uploadMedia(
            category = RevoraMediaCategory.AVATAR,
            fileName = "huge.png",
            imageBytes = oversizedBytes,
            userId = "user_alice"
        )
        assertTrue(oversizedRes.isFailure)
        assertEquals("Couldn't upload your image. Please try again.", oversizedRes.exceptionOrNull()?.message)
    }

    @Test
    fun revoraMediaEdgeFunctionContract_deserializesE2EObjectStorageFields_andPreservesE2EUrls() = runBlocking {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val revoraMediaResponseJson = """
            {
                "upload_url": "https://objectstore.e2enetworks.net/revora-production-media/test/1731150000_sample.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Expires=900",
                "download_url": "https://objectstore.e2enetworks.net/revora-production-media/test/1731150000_sample.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Expires=3600",
                "object_key": "test/1731150000_sample.jpg",
                "expires_in_seconds": 900,
                "required_upload_content_type": "image/jpeg"
            }
        """.trimIndent()

        val ticket = json.decodeFromString(PresignedUploadTicket.serializer(), revoraMediaResponseJson)
        assertEquals(
            "https://objectstore.e2enetworks.net/revora-production-media/test/1731150000_sample.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Expires=900",
            ticket.uploadUrl
        )
        assertEquals(
            "https://objectstore.e2enetworks.net/revora-production-media/test/1731150000_sample.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Expires=3600",
            ticket.resolvedDownloadUrl
        )
        assertEquals("test/1731150000_sample.jpg", ticket.resolvedObjectKey)
        assertEquals(900, ticket.expiresInSeconds)
        assertEquals("image/jpeg", ticket.resolvedUploadContentType)

        // Verify E2E Object Storage URLs are preserved by normalizeStoragePublicUrl
        val normalized = SupabaseConfig.normalizeStoragePublicUrl(ticket.downloadUrl)
        assertEquals(ticket.downloadUrl, normalized)
        assertEquals(
            "test/1731150000_sample.jpg",
            SupabaseConfig.extractStoragePathFromPublicUrl(ticket.downloadUrl)
        )

        // Verify HybridRevoraStorageProvider enforces required_upload_content_type on PUT
        var capturedContentType = ""
        val provider = HybridRevoraStorageProvider(
            presignedTicketProvider = { _, _, _, _ -> Result.success(ticket) },
            presignedPutUploader = { t, _, mime ->
                capturedContentType = mime
                Result.success(t.resolvedDownloadUrl)
            },
            supabasePublicUploader = { _, _, _ -> Result.failure(Exception("Should not fallback")) },
            supabasePrivateUploader = { _, _, _ -> Result.failure(Exception("Should not fallback")) },
            usePresignedForProductionUploads = true
        )

        val validJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val uploadResult = provider.uploadMedia(
            category = RevoraMediaCategory.TOURNAMENT_BANNER,
            fileName = "banner.jpg",
            imageBytes = validJpegBytes,
            userId = "user_1"
        )
        assertTrue(uploadResult.isSuccess)
        assertEquals("image/jpeg", capturedContentType)
        assertEquals(ticket.downloadUrl, uploadResult.getOrThrow())
    }

    @Test
    fun dtoRoleAndStatusNormalization_andTruthfulAccountDeletion_verified() = runBlocking {
        // 1. Role and status normalization for check constraints
        assertEquals("Rush", SquadRecruitmentPostDto.normalizeEsportsRole("RUSHER"))
        assertEquals("Assault", SquadRecruitmentPostDto.normalizeEsportsRole("ASSAULTER"))
        assertEquals("Sniper", SquadRecruitmentPostDto.normalizeEsportsRole("SNIPER"))
        assertEquals("Support", SquadRecruitmentPostDto.normalizeEsportsRole("SUPPORT"))
        assertEquals("IGL", SquadRecruitmentPostDto.normalizeEsportsRole("IGL"))

        val availDto = PlayerAvailabilityPostDto(
            playerId = "user_norm_1",
            preferredRole = "RUSHER",
            availability = "Evening",
            isActive = true
        )
        assertEquals("Rush", availDto.resolvedPrimaryRole)
        assertEquals("AVAILABLE", availDto.resolvedAvailabilityStatus)

        val joinDto = TeamJoinRequestDto(
            playerId = "user_norm_1",
            requestedRole = "RUSHER"
        )
        assertEquals("Rush", joinDto.resolvedRole)

        val declinedFr = FriendRequestDto(status = "DECLINED")
        val rejectedFr = FriendRequestDto(status = "REJECTED")
        assertTrue(declinedFr.isDeclinedOrRejected)
        assertTrue(rejectedFr.isDeclinedOrRejected)

        // 2. Account deletion truthfulness: when server delete endpoint is not available,
        //    REQUEST_QUEUED is returned and a local support ticket is recorded.
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )
        val user = UserEntity(
            id = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            fullName = "Delete Tester",
            username = "del_tester",
            email = "del@revora.gg",
            mobileNumber = "9000000088",
            freeFireIgn = "RVX_DEL",
            freeFireUid = "80000088",
            role = "PLAYER",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(user)
        fakeRemote.activeUserId = user.id

        val delRes = repo.deleteAccountOrRequestDeletion("Testing queued deletion request")
        assertTrue(delRes.isSuccess)
        assertEquals(
            SupabaseDataSource.AccountDeletionOutcome.REQUEST_QUEUED,
            delRes.getOrThrow()
        )
    }

    // =========================================================================
    // 13. E2E OBJECT STORAGE LIVE CONNECTION TEST & URL MASKING (Part 13)
    // =========================================================================

    @Test
    fun e2eObjectStorageLiveConnectionTest_stagesAndSignatureMaskingVerified() = runBlocking {
        // 1. Verify E2E storage constants
        assertEquals("revora-production-media", SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET)
        assertEquals("Delhi-NCR", SupabaseConfig.E2E_OBJECT_STORAGE_REGION)
        assertEquals("https://objectstore.e2enetworks.net", SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT)
        assertEquals("revora-media", SupabaseConfig.REVORA_MEDIA_EDGE_FUNCTION)
        assertEquals("create_test_urls", SupabaseConfig.REVORA_MEDIA_ACTION_CREATE_TEST_URLS)

        // 2. Verify signature and secret credential masking
        val rawSignedUploadUrl = "https://objectstore.e2enetworks.net/revora-production-media/test/file.txt?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Credential=E2E123%2F20261109%2Fdelhi%2Fs3%2Faws4_request&X-Amz-Date=20261109T180000Z&X-Amz-Signature=abcd1234secretkey999"
        val masked = SupabaseConfig.maskSignedUrl(rawSignedUploadUrl)
        assertTrue(masked.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"))
        assertTrue(masked.contains("X-Amz-Signature=***REDACTED***"))
        assertTrue(masked.contains("X-Amz-Credential=***REDACTED***"))
        assertFalse(masked.contains("abcd1234secretkey999"))

        // 3. Verify unauthenticated test failure reporting
        val unauthenticatedRemote = SupabaseDataSource()
        val unauthReport = unauthenticatedRemote.executeE2EStorageLiveTest()
        assertFalse(unauthReport.isSuccess)
        assertEquals(1, unauthReport.stages.size)
        assertEquals(1, unauthReport.stages.first().stageNumber)
        assertFalse(unauthReport.stages.first().success)
        assertEquals(401, unauthReport.stages.first().httpStatusCode)

        // 4. Verify mock fake test execution through repository
        val fakeDataSource = ProductionReadinessFakeSupabaseDataSource()
        fakeDataSource.customTestReport = com.example.data.remote.supabase.E2EStorageTestReport(
            isSuccess = true,
            targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
            targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
            targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
            objectKey = "test-uploads/test_123.txt",
            maskedUploadUrl = "https://objectstore.e2enetworks.net/revora-production-media/test_123.txt?X-Amz-Signature=***REDACTED***",
            maskedDownloadUrl = "https://objectstore.e2enetworks.net/revora-production-media/test_123.txt",
            uploadedBytes = 128,
            downloadedBytes = 128,
            durationMs = 450,
            stages = listOf(
                com.example.data.remote.supabase.E2EStorageTestStage(
                    stageNumber = 1,
                    name = "Supabase Authentication Session",
                    success = true,
                    httpStatusCode = 200,
                    summary = "Active session verified"
                ),
                com.example.data.remote.supabase.E2EStorageTestStage(
                    stageNumber = 2,
                    name = "Edge Function Request (revora-media)",
                    success = true,
                    httpStatusCode = 200,
                    summary = "Test URLs generated successfully"
                ),
                com.example.data.remote.supabase.E2EStorageTestStage(
                    stageNumber = 3,
                    name = "HTTP PUT Upload to E2E Storage",
                    success = true,
                    httpStatusCode = 200,
                    summary = "Uploaded 128 bytes successfully"
                ),
                com.example.data.remote.supabase.E2EStorageTestStage(
                    stageNumber = 4,
                    name = "HTTP GET Download from E2E Storage",
                    success = true,
                    httpStatusCode = 200,
                    summary = "Downloaded 128 bytes"
                ),
                com.example.data.remote.supabase.E2EStorageTestStage(
                    stageNumber = 5,
                    name = "Content Integrity Verification",
                    success = true,
                    httpStatusCode = 200,
                    summary = "Exact match verified"
                )
            )
        )
        val repo = ArenaXRepository(dao = db.arenaXDao(), remote = fakeDataSource, autoInitSync = false)
        val report = repo.runE2EStorageLiveTest()
        assertTrue(report.isSuccess)
        assertEquals(5, report.stages.size)
        assertTrue(report.stages.all { it.success })
        assertEquals("revora-production-media", report.targetBucket)
        assertEquals("Delhi-NCR", report.targetRegion)
        assertEquals(128, report.uploadedBytes)
        assertEquals(128, report.downloadedBytes)
    }

    // =========================================================================
    // 10. CHAT IMAGE DAILY QUOTA (MAX 3 PER DAY), TEXT UNRESTRICTED, ADMIN EXEMPT
    // =========================================================================

    @Test
    fun chatImageDailyQuota_allows3Images_blocks4thWithFriendlyMessage_andAllowsUnlimitedText() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val player = UserEntity(
            id = "55555555-5555-4555-8555-555555555555",
            fullName = "Sniper",
            username = "sniper_rvx",
            email = "sniper@revora.gg",
            mobileNumber = "9000000055",
            freeFireIgn = "RVX_SNIPER",
            freeFireUid = "50000005",
            role = "PLAYER",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(player)
        fakeRemote.activeUserId = player.id

        // Send 3 image messages in Global Chat -> all 3 succeed
        for (i in 1..3) {
            val res = repo.sendChatMessageWithImage(
                channelType = "GLOBAL",
                channelId = "global_community",
                sender = player,
                text = "Check out my Booyah #$i!",
                imageUrl = "https://objectstore.e2enetworks.net/revora-production-media/chat-images/full_$i.jpg",
                thumbnailUrl = "https://objectstore.e2enetworks.net/revora-production-media/chat-images/thumb_$i.jpg"
            )
            assertTrue("Image #$i should succeed", res.isSuccess)
        }

        // 4th image message on the same day -> rejected with exact required friendly message
        val fourthImageRes = repo.sendChatMessageWithImage(
            channelType = "GLOBAL",
            channelId = "global_community",
            sender = player,
            text = "4th image attempt",
            imageUrl = "https://objectstore.e2enetworks.net/revora-production-media/chat-images/full_4.jpg",
            thumbnailUrl = "https://objectstore.e2enetworks.net/revora-production-media/chat-images/thumb_4.jpg"
        )
        assertTrue(fourthImageRes.isFailure)
        assertEquals(
            "You've reached your daily limit of 3 chat images. Try again tomorrow.",
            fourthImageRes.exceptionOrNull()?.message
        )

        // Text-only messages continue to work normally after image limit is reached
        val textAfterLimit = repo.sendChatMessage(
            channelType = "GLOBAL",
            channelId = "global_community",
            sender = player,
            text = "GG everyone, text still works!"
        )
        assertTrue(textAfterLimit.isSuccess)
    }

    // =========================================================================
    // 11. MESSAGE DELETION (USER OWN) & ADMIN MODERATION
    // =========================================================================

    @Test
    fun chatMessageDeletion_andAdminModeration_softDeleteAndAuditCorrectly() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val player = UserEntity(
            id = "66666666-6666-4666-8666-666666666666",
            fullName = "PlayerSix",
            username = "p6",
            email = "p6@revora.gg",
            mobileNumber = "9000000066",
            freeFireIgn = "RVX_P6",
            freeFireUid = "60000006",
            role = "PLAYER",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(player)
        fakeRemote.activeUserId = player.id

        // Send a message
        val sendRes = repo.sendChatMessage(
            channelType = "GLOBAL",
            channelId = "global_community",
            sender = player,
            text = "Message to delete"
        )
        assertTrue(sendRes.isSuccess)
        val msgId = sendRes.getOrThrow().id

        // Delete own message
        val delRes = repo.deleteChatMessage(msgId, player.id)
        assertTrue(delRes.isSuccess)
        assertTrue(fakeRemote.deletedMessageIds.contains(msgId))

        // Admin moderates another message
        val sendRes2 = repo.sendChatMessage(
            channelType = "GLOBAL",
            channelId = "global_community",
            sender = player,
            text = "Spam message"
        )
        val msgId2 = sendRes2.getOrThrow().id
        val modRes = repo.adminModerateChatMessage(msgId2, "Spam link", "admin_id_1")
        assertTrue(modRes.isSuccess)
        assertEquals("Spam link", fakeRemote.moderatedReasons[msgId2])
    }

    // =========================================================================
    // 12. IMAGE OPTIMIZER PRESETS & COMPRESSION
    // =========================================================================

    @Test
    fun imageOptimizer_resizesAndGeneratesThumbnail_withinTargetDimensions() {
        val sourceBitmap = android.graphics.Bitmap.createBitmap(2000, 1000, android.graphics.Bitmap.Config.ARGB_8888)
        val scaled = com.example.util.ImageOptimizer.scaleDownPreservingAspectRatio(
            source = sourceBitmap,
            maxWidth = com.example.util.ImageOptimizer.Preset.CHAT_IMAGE.maxWidth,
            maxHeight = com.example.util.ImageOptimizer.Preset.CHAT_IMAGE.maxHeight
        )
        assertEquals(1280, scaled.width)
        assertEquals(640, scaled.height)

        val optimized = com.example.util.ImageOptimizer.optimizeBitmap(
            source = sourceBitmap,
            preset = com.example.util.ImageOptimizer.Preset.CHAT_IMAGE
        )
        assertEquals(1280, optimized.width)
        assertEquals(640, optimized.height)
        assertTrue(optimized.fullImageBytes.isNotEmpty())
        assertNotNull(optimized.thumbnailBytes)
        assertTrue(optimized.thumbnailBytes!!.isNotEmpty())
    }

    // =========================================================================
    // 14. HOME SCREEN CHAMPIONSHIP FILTERING (Part 2)
    // =========================================================================

    @Test
    fun homeScreenFiltering_showsOnlyDedicatedEsportsChampionships_andExcludesRegularTournaments() {
        val now = System.currentTimeMillis()
        val baseTour = TournamentEntity(
            id = "tour_reg_1",
            name = "Evening BR Squad Scrim #42",
            mode = "SQUAD",
            format = "BR Squad",
            mapName = "Prime Arena",
            entryFee = 10.0,
            prizePool = 100.0,
            firstPrize = 50.0,
            secondPrize = 30.0,
            rewardPerKill = 5.0,
            maxSlots = 48,
            registeredSlots = 12,
            matchTimeMillis = now + 3600_000L,
            registrationDeadlineMillis = now + 1800_000L,
            rules = "Standard BR rules, no emulators.",
            status = "UPCOMING"
        )
        val championshipTourIds = setOf("tour_champ_linked_1")
        val championshipIds = setOf("champ_winter_series_1")

        // Regular admin/organizer tournament (e.g. BR Squad, Clash Squad 4v4)
        val regularBrSquad = com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
            tournament = baseTour,
            championshipTournamentIds = championshipTourIds,
            championshipIds = championshipIds
        )
        assertFalse("Regular BR Squad tournament must NOT appear in Esports Championships", regularBrSquad)

        val regularClashSquad = com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
            tournament = baseTour.copy(id = "tour_cs_1", name = "Daily Clash Squad 4v4 Cup", format = "Clash Squad 4v4"),
            championshipTournamentIds = championshipTourIds,
            championshipIds = championshipIds
        )
        assertFalse("Regular Clash Squad tournament must NOT appear in Esports Championships", regularClashSquad)

        // Dedicated Esports Championship (linked to championships table or explicit MULTI_STAGE format)
        val linkedChampionship = com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
            tournament = baseTour.copy(id = "tour_champ_linked_1", name = "Revora Winter Pro Series"),
            championshipTournamentIds = championshipTourIds,
            championshipIds = championshipIds
        )
        assertTrue("Dedicated Championship must appear in Esports Championships", linkedChampionship)

        val multiStageChampionship = com.example.util.RevoraRankedEngine.isDedicatedEsportsChampionship(
            tournament = baseTour.copy(id = "tour_grand_finals", name = "Revora Grand Finals Stage 3", format = "MULTI_STAGE"),
            championshipTournamentIds = championshipTourIds,
            championshipIds = championshipIds
        )
        assertTrue("Explicitly tagged MULTI_STAGE Championship must appear in Esports Championships", multiStageChampionship)
    }

    // =========================================================================
    // 15. REVORA RANKED PROGRESSION & ANTI-EXPLOIT VERIFICATION (Part 5, 6, 7)
    // =========================================================================

    @Test
    fun rankedProgression_enforcesBronzeToSilverIn1Match_SilverToGoldIn3Matches_andBlocksUnplayedOrDuplicateMatches() {
        val userId = "player_ranked_1"
        val user = UserEntity(
            id = userId,
            fullName = "Ranked Competitor",
            username = "ranked_comp",
            email = "ranked@revora.gg",
            mobileNumber = "9000000101",
            freeFireIgn = "RVX_COMPETITOR",
            freeFireUid = "70000101",
            role = "PLAYER",
            isLoggedIn = true
        )
        val now = System.currentTimeMillis()
        val season = com.example.util.RankedSeasonDto()
        val configs = com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS

        // 1. Registration alone (UPCOMING tournament, no completed match result) -> 0 RP, stays Bronze III
        val upcomingTour = TournamentEntity(
            id = "tour_upcoming",
            name = "Upcoming Scrim",
            mode = "SOLO",
            format = "BR Solo",
            mapName = "Prime Arena",
            entryFee = 10.0,
            prizePool = 100.0,
            firstPrize = 50.0,
            secondPrize = 30.0,
            rewardPerKill = 5.0,
            maxSlots = 48,
            registeredSlots = 10,
            matchTimeMillis = now + 3600_000L,
            registrationDeadlineMillis = now + 1800_000L,
            rules = "Standard",
            status = "UPCOMING"
        )
        val regOnly = RegistrationEntity(
            id = "reg_up_1",
            tournamentId = upcomingTour.id,
            userId = userId,
            teamName = "",
            playerIgn = user.freeFireIgn,
            playerUid = user.freeFireUid,
            teammateIgnList = "",
            slotNumber = 1,
            entryFeePaid = 10.0,
            paymentStatus = "PAID",
            status = "CONFIRMED",
            transactionRef = "tx_1",
            registeredAt = now
        )
        val (profileAfterRegOnly, _) = com.example.util.RevoraRankedEngine.computeAuthoritativeRankedState(
            user = user,
            tournaments = listOf(upcomingTour),
            registrations = listOf(regOnly),
            results = emptyList(),
            tierConfigs = configs,
            activeSeason = season
        )
        assertEquals(0, profileAfterRegOnly.verifiedMatchesCompleted)
        assertEquals(0, profileAfterRegOnly.careerRp)
        assertEquals("Bronze", profileAfterRegOnly.careerRank)
        assertEquals("III", profileAfterRegOnly.careerDivision)

        // 2. Cancelled tournament -> 0 RP, stays Bronze III
        val cancelledTour = upcomingTour.copy(id = "tour_cancelled", status = "CANCELLED")
        val regCancelled = regOnly.copy(id = "reg_canc_1", tournamentId = cancelledTour.id)
        val (profileAfterCancelled, _) = com.example.util.RevoraRankedEngine.computeAuthoritativeRankedState(
            user = user,
            tournaments = listOf(cancelledTour),
            registrations = listOf(regCancelled),
            results = listOf(
                com.example.data.local.TournamentResultEntity(
                    id = "res_canc",
                    tournamentId = cancelledTour.id,
                    teamOrPlayerName = user.freeFireIgn,
                    rank = 1,
                    kills = 5,
                    placementPoints = 12,
                    totalPoints = 17,
                    prizeWon = 50.0
                )
            ),
            tierConfigs = configs,
            activeSeason = season
        )
        assertEquals(0, profileAfterCancelled.verifiedMatchesCompleted)
        assertEquals(0, profileAfterCancelled.careerRp)
        assertEquals("Bronze", profileAfterCancelled.careerRank)

        // 3. Complete 1 genuinely played, verified match -> promotes Bronze -> Silver (Silver III, >= 100 RP)
        val completedTour1 = upcomingTour.copy(id = "tour_comp_1", status = "COMPLETED", matchTimeMillis = now - 7200_000L)
        val result1 = com.example.data.local.TournamentResultEntity(
            id = "res_comp_1",
            tournamentId = completedTour1.id,
            teamOrPlayerName = user.freeFireIgn,
            rank = 5,
            kills = 2,
            placementPoints = 6,
            totalPoints = 8,
            prizeWon = 10.0
        )
        // Also pass a duplicate result row for the same tournament to verify deduplication
        val duplicateResult1 = result1.copy(id = "res_comp_1_dup")

        val (profileAfter1Match, _) = com.example.util.RevoraRankedEngine.computeAuthoritativeRankedState(
            user = user,
            tournaments = listOf(completedTour1),
            registrations = emptyList(),
            results = listOf(result1, duplicateResult1),
            tierConfigs = configs,
            activeSeason = season
        )
        assertEquals("Duplicate result rows for the same tournament must be deduplicated", 1, profileAfter1Match.verifiedMatchesCompleted)
        assertTrue("1 verified match must grant at least 100 RP", profileAfter1Match.careerRp >= 100)
        assertEquals("1 verified match must promote player from Bronze to Silver", "Silver", profileAfter1Match.careerRank)

        // 4. Complete 2 additional genuinely played, verified matches (3 total) -> promotes Silver -> Gold
        val completedTour2 = upcomingTour.copy(id = "tour_comp_2", status = "COMPLETED", matchTimeMillis = now - 5400_000L)
        val completedTour3 = upcomingTour.copy(id = "tour_comp_3", status = "COMPLETED", matchTimeMillis = now - 3600_000L)
        val result2 = com.example.data.local.TournamentResultEntity(
            id = "res_comp_2",
            tournamentId = completedTour2.id,
            teamOrPlayerName = user.freeFireIgn,
            rank = 3,
            kills = 3,
            placementPoints = 8,
            totalPoints = 11,
            prizeWon = 20.0
        )
        val result3 = com.example.data.local.TournamentResultEntity(
            id = "res_comp_3",
            tournamentId = completedTour3.id,
            teamOrPlayerName = user.freeFireIgn,
            rank = 1,
            kills = 4,
            placementPoints = 12,
            totalPoints = 16,
            prizeWon = 50.0
        )

        val (profileAfter3Matches, _) = com.example.util.RevoraRankedEngine.computeAuthoritativeRankedState(
            user = user,
            tournaments = listOf(completedTour1, completedTour2, completedTour3),
            registrations = emptyList(),
            results = listOf(result1, result2, result3),
            tierConfigs = configs,
            activeSeason = season
        )
        assertEquals(3, profileAfter3Matches.verifiedMatchesCompleted)
        assertTrue("3 verified matches must grant at least 300 RP", profileAfter3Matches.careerRp >= 300)
        assertEquals("3 verified matches must promote player from Silver to Gold", "Gold", profileAfter3Matches.careerRank)

        // 5. Verify Master & Legend username effect flags
        assertFalse(com.example.util.RevoraRankTier.GOLD.hasSpecialUsernameEffect)
        assertTrue(com.example.util.RevoraRankTier.MASTER.hasSpecialUsernameEffect)
        assertTrue(com.example.util.RevoraRankTier.LEGEND.hasSpecialUsernameEffect)
    }

    @Test
    fun rpOnlyRankProgression_verifiesAllSevenRanksThresholdsPromotionsAndLeaderboards() {
        // 1. Verify exactly the 7 official ranks exist in order
        val allRanks = com.example.util.RevoraRankTier.entries.map { it.displayName }
        assertEquals(
            listOf("Bronze", "Silver", "Gold", "Platinum", "Diamond", "Master", "Legend"),
            allRanks
        )

        // 2. Verify every single RP threshold and boundary using RP exclusively (0 verifiedMatches requirement)
        val expectedThresholds = listOf(
            0 to "Bronze III",
            24 to "Bronze III",
            25 to "Bronze II",
            49 to "Bronze II",
            50 to "Bronze I",
            99 to "Bronze I",
            100 to "Silver III",
            149 to "Silver III",
            150 to "Silver II",
            199 to "Silver II",
            200 to "Silver I",
            249 to "Silver I",
            250 to "Gold III",
            349 to "Gold III",
            350 to "Gold II",
            449 to "Gold II",
            450 to "Gold I",
            549 to "Gold I",
            550 to "Platinum III",
            679 to "Platinum III",
            680 to "Platinum II",
            809 to "Platinum II",
            810 to "Platinum I",
            949 to "Platinum I",
            950 to "Diamond III",
            1099 to "Diamond III",
            1100 to "Diamond II",
            1249 to "Diamond II",
            1250 to "Diamond I",
            1449 to "Diamond I",
            1450 to "Master",
            1999 to "Master",
            2000 to "Legend",
            2600 to "Legend"
        )
        for ((rp, expectedLabel) in expectedThresholds) {
            val resolved = com.example.util.RevoraRankedEngine.resolveTierForStats(rp = rp, verifiedMatchesCompleted = 0)
            assertEquals("Unexpected rank at $rp RP", expectedLabel, resolved.formattedLabel)
            assertEquals("minVerifiedMatches must be 0 for RP-only progression", 0, resolved.minVerifiedMatches)
        }

        // 3. Verify demotion protection in Bronze, Silver, Gold, and Platinum (even on #24 place with 0 kills)
        for (protectedRank in listOf("Bronze III", "Silver III", "Gold III", "Platinum III")) {
            val cfg = com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS.first { it.formattedLabel == protectedRank }
            val delta = com.example.util.RevoraRankedEngine.calculateVerifiedMatchRpDelta(cfg, placementRank = 24, verifiedKills = 0)
            assertTrue("$protectedRank must never lose RP on poor placement", delta > 0)
        }

        // 4. Verify preserving existing players' RP and season data while upgrading their rank tier
        val existingPlayer = com.example.util.PlayerRankedProfileDto(
            userId = "existing_p1",
            careerRp = 1500,
            careerRank = "Platinum",
            careerDivision = "I",
            peakCareerRank = "Platinum I",
            seasonId = "season_1_genesis",
            seasonalRp = 600,
            seasonalRank = "Gold",
            seasonalDivision = "II",
            peakSeasonalRank = "Gold II",
            verifiedMatchesCompleted = 8
        )
        val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(existingPlayer)
        assertEquals(1500, reconciled.careerRp)
        assertEquals(600, reconciled.seasonalRp)
        assertEquals("season_1_genesis", reconciled.seasonId)
        assertEquals("Master", reconciled.formattedCareerRank)
        assertEquals("Master", reconciled.peakCareerRank)
        assertEquals("Platinum III", reconciled.formattedSeasonalRank)
        assertEquals(2000, reconciled.rpRequiredForNext)
        assertEquals(0, reconciled.matchesRequiredForNext)
    }

    // =========================================================================
    // 16. INTERACTIVE MISSIONS, IDEMPOTENT REWARD CLAIM & REVISION SAFETY (Part 8 & 9)
    // =========================================================================

    @Test
    fun missionsSystem_tracksProgress_preventsDuplicateRewardClaims_andPreservesSeasonCareerRank() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val player = UserEntity(
            id = "player_mission_1",
            fullName = "Mission Player",
            username = "mission_player",
            email = "mission@revora.gg",
            mobileNumber = "9000000102",
            freeFireIgn = "RVX_MISSION",
            freeFireUid = "70000102",
            role = "ADMIN",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(player)
        fakeRemote.activeUserId = player.id

        val now = System.currentTimeMillis()
        val completedTour = TournamentEntity(
            id = "tour_mission_1",
            name = "Verified Match 1",
            mode = "SOLO",
            format = "BR Solo",
            mapName = "Prime Arena",
            entryFee = 10.0,
            prizePool = 100.0,
            firstPrize = 50.0,
            secondPrize = 30.0,
            rewardPerKill = 5.0,
            maxSlots = 48,
            registeredSlots = 12,
            matchTimeMillis = now - 10000L,
            registrationDeadlineMillis = now - 20000L,
            rules = "Standard",
            status = "COMPLETED"
        )
        db.arenaXDao().insertTournament(completedTour)
        db.arenaXDao().insertResults(
            listOf(
                com.example.data.local.TournamentResultEntity(
                    id = "res_m_1",
                    tournamentId = completedTour.id,
                    teamOrPlayerName = player.freeFireIgn,
                    rank = 1,
                    kills = 6,
                    placementPoints = 12,
                    totalPoints = 18,
                    prizeWon = 50.0
                )
            )
        )

        SupabaseConfig.registerUserRankedProfile(
            userId = player.id,
            profile = com.example.util.PlayerRankedProfileDto(
                userId = player.id,
                careerRp = 120,
                currentRank = "Silver",
                currentDivision = "III",
                seasonalRp = 120,
                updatedAt = "2026-11-14T10:00:00Z"
            )
        )
        repo.recalculateAndSyncRankedState(player.id)

        // Verify "First Steps into Silver" / "Silver Promotion Trial" (mission_rank_bronze_silver) or daily match mission is COMPLETED (1/1 verified match)
        val progressBeforeClaim = repo.playerMissionProgress.value["mission_daily_warmup"]
        assertNotNull(progressBeforeClaim)
        assertEquals("COMPLETED", progressBeforeClaim!!.status)
        assertEquals(1, progressBeforeClaim.currentValue)

        val rpBeforeClaim = repo.currentPlayerRankedProfile.value.careerRp

        // Claim mission reward -> succeeds once and increments RP (+25 RP)
        val firstClaim = repo.claimMissionReward("mission_daily_warmup")
        assertTrue(firstClaim.isSuccess)
        val rpAfterClaim = repo.currentPlayerRankedProfile.value.careerRp
        assertEquals(rpBeforeClaim + 25, rpAfterClaim)

        // Duplicate claim attempt -> rejected idempotently
        val secondClaim = repo.claimMissionReward("mission_daily_warmup")
        assertTrue(secondClaim.isFailure)
        assertEquals(rpAfterClaim, repo.currentPlayerRankedProfile.value.careerRp)

        // Admin edits published mission target -> version increments, existing player's claimed progress snapshot is preserved
        val missionToEdit = repo.missions.value.first { it.id == "mission_daily_warmup" }
        val editRes = repo.upsertMission(missionToEdit.copy(targetValue = 2))
        assertTrue(editRes.isSuccess)
        assertEquals(missionToEdit.version + 1, editRes.getOrThrow().version)
        val progressAfterAdminEdit = repo.playerMissionProgress.value["mission_daily_warmup"]!!
        assertEquals("CLAIMED", progressAfterAdminEdit.status)
        assertEquals(1, progressAfterAdminEdit.targetValueSnapshot)

        // Admin closes current season and starts Season 2 -> Career Rank & Career RP are preserved while Seasonal Rank resets
        val currentSeason = repo.activeSeason.value
        val nextSeasonUuid = "00000000-0000-4000-8000-000000000002"
        val nextSeason = com.example.util.RankedSeasonDto(
            id = nextSeasonUuid,
            seasonNumber = 2,
            name = "Season 2: Apex Rising",
            status = "ACTIVE"
        )
        val closeRes = repo.closeSeasonAndStartNext(currentSeason, nextSeason)
        assertTrue(closeRes.isSuccess)
        assertEquals(nextSeasonUuid, repo.activeSeason.value.id)
        assertTrue("Career RP must never be wiped on season reset", repo.currentPlayerRankedProfile.value.careerRp >= rpAfterClaim)
        assertEquals("Silver", repo.currentPlayerRankedProfile.value.careerRank)
        assertEquals(1, repo.currentPlayerSeasonHistory.value.size)
    }

    // =========================================================================
    // 17. SQUAD JOIN-REQUEST SECURITY FIX & SELF-APPROVAL BLOCK (Part 11)
    // =========================================================================

    @Test
    fun squadJoinRequestSecurity_blocksApplicantFromAcceptingOwnRequest_andAllowsOnlySquadLeader() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val leader = UserEntity(
            id = "leader_uid_100",
            fullName = "Squad Captain",
            username = "captain_rvx",
            email = "captain@revora.gg",
            mobileNumber = "9000000201",
            freeFireIgn = "RVX_LEADER",
            freeFireUid = "80000201",
            role = "PLAYER",
            isLoggedIn = false
        )
        val applicant = UserEntity(
            id = "applicant_uid_200",
            fullName = "Applicant Player",
            username = "applicant_rvx",
            email = "applicant@revora.gg",
            mobileNumber = "9000000202",
            freeFireIgn = "RVX_APPLICANT",
            freeFireUid = "80000202",
            role = "PLAYER",
            isLoggedIn = true // Logged in as the applicant initially!
        )
        db.arenaXDao().insertUser(leader)
        db.arenaXDao().insertUser(applicant)
        fakeRemote.activeUserId = applicant.id

        val teamId = "team_vanguard_1"
        db.arenaXDao().insertTeam(
            com.example.data.local.TeamEntity(
                id = teamId,
                name = "Vanguard Esports",
                tag = "VGD",
                leaderUserId = leader.id,
                leaderIgn = leader.freeFireIgn
            )
        )

        // Applicant sends join request
        val reqRes = repo.requestTeamJoin(teamId = teamId, requestedRole = "Rush", message = "I want to join Vanguard")
        assertTrue(reqRes.isSuccess)
        val joinRequest = reqRes.getOrThrow()

        // CRITICAL TEST: Applicant tries to accept their OWN join request -> MUST FAIL with MSG_UNAUTHORIZED
        val selfApproveAttempt = repo.respondTeamJoinRequest(joinRequest.id, accept = true)
        assertTrue("Requesting player must NEVER be able to accept their own join request", selfApproveAttempt.isFailure)
        assertEquals(RevoraErrorHandler.MSG_UNAUTHORIZED, selfApproveAttempt.exceptionOrNull()?.message)
        assertEquals("PENDING", repo.teamJoinRequests.value.first { it.id == joinRequest.id }.status)

        // Now switch logged-in user to the verified Squad Leader
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader.copy(isLoggedIn = true))
        fakeRemote.activeUserId = leader.id

        // Squad Leader accepts the join request -> SUCCEEDS and adds applicant to squad members
        val leaderApproveAttempt = repo.respondTeamJoinRequest(joinRequest.id, accept = true)
        assertTrue("Squad Leader must be able to accept join request", leaderApproveAttempt.isSuccess)
        assertEquals("ACCEPTED", repo.teamJoinRequests.value.first { it.id == joinRequest.id }.status)

        val updatedMembers = db.arenaXDao().getTeamMembersOnce(teamId)
        assertTrue(updatedMembers.any { it.userId == applicant.id })
    }

    // =========================================================================
    // 18. ONLINE PRESENCE HEARTBEAT & AVATAR CACHE INVALIDATION (Part 4 & Part 13)
    // =========================================================================

    @Test
    fun onlinePresenceExpiration_andAvatarCacheBusting_workDeterministically() {
        val now = com.example.util.DateTimeUtils.parseIsoUTC("2026-11-10T10:00:00Z")
        val userId = "user_presence_test_1"

        // 1. Online heartbeat within 90s window -> online is true
        SupabaseConfig.registerUserPresence(
            userId = userId,
            presence = com.example.util.UserPresenceDto(
                userId = userId,
                status = "ONLINE",
                lastHeartbeatAt = "2026-11-10T09:59:30Z"
            )
        )
        assertTrue(SupabaseConfig.isUserOnline(userId, nowMillis = now))

        // 2. Stale heartbeat (> 90s old) -> automatically treated as offline (no false online dot)
        SupabaseConfig.registerUserPresence(
            userId = userId,
            presence = com.example.util.UserPresenceDto(
                userId = userId,
                status = "ONLINE",
                lastHeartbeatAt = "2026-11-10T09:58:00Z"
            )
        )
        assertFalse(SupabaseConfig.isUserOnline(userId, nowMillis = now))

        // 3. Explicit offline status -> offline immediately
        SupabaseConfig.registerUserPresence(
            userId = userId,
            presence = com.example.util.UserPresenceDto(
                userId = userId,
                status = "OFFLINE",
                lastHeartbeatAt = "2026-11-10T10:00:00Z"
            )
        )
        assertFalse(SupabaseConfig.isUserOnline(userId, nowMillis = now))

        // 4. Avatar cache invalidation appends ?v= timestamp when forceBustCache = true
        val versionBefore = SupabaseConfig.avatarCacheVersion.value
        SupabaseConfig.registerUserAvatar(
            userId = userId,
            ign = "RVX_TESTER",
            rawAvatarUrl = "https://objectstore.e2enetworks.net/revora-production-media/avatars/u1.jpg",
            forceBustCache = true
        )
        val versionAfter = SupabaseConfig.avatarCacheVersion.value
        assertTrue(versionAfter >= versionBefore)
        val resolvedUrl = SupabaseConfig.getUserAvatar(userId, "RVX_TESTER")
        assertTrue("Updated avatar URL must include cache-busting query param", resolvedUrl.contains("?v="))
    }

    // =========================================================================
    // 19. REVORA V3.1 — SQUAD DETAILS, SQUAD PROFILE IMAGES & PERSONAL CHAT PROFILES
    // =========================================================================

    @Test
    fun squadDetails_andSquadProfileImage_allowLeaderUploadReplaceRemove_blockNonLeader_andRefreshMembers() = runBlocking {
        SupabaseConfig.clearTeamLogoCacheForTesting()
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val leader = UserEntity(
            id = "leader_v31_1",
            fullName = "Apex Captain",
            username = "apex_cap",
            email = "cap@revora.gg",
            mobileNumber = "9000000301",
            freeFireIgn = "RVX_CAPTAIN",
            freeFireUid = "90000301",
            role = "PLAYER",
            isLoggedIn = true
        )
        val regularMember = UserEntity(
            id = "member_v31_2",
            fullName = "Apex Fragger",
            username = "apex_frag",
            email = "frag@revora.gg",
            mobileNumber = "9000000302",
            freeFireIgn = "RVX_FRAGGER",
            freeFireUid = "90000302",
            role = "PLAYER",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(leader)
        db.arenaXDao().insertUser(regularMember)
        fakeRemote.activeUserId = leader.id

        val squadId = "team_apex_v31"
        val squad = com.example.data.local.TeamEntity(
            id = squadId,
            name = "Apex Legends RVX",
            tag = "APX",
            leaderUserId = leader.id,
            leaderIgn = leader.freeFireIgn
        )
        db.arenaXDao().insertTeam(squad)
        fakeRemote.remoteTeamMembers[squadId] = listOf(
            com.example.data.remote.dto.TeamMemberDto(
                id = "tm_1",
                teamId = squadId,
                userId = leader.id,
                role = "LEADER"
            ),
            com.example.data.remote.dto.TeamMemberDto(
                id = "tm_2",
                teamId = squadId,
                userId = regularMember.id,
                role = "MEMBER"
            ),
            // Duplicate row to verify deduplication
            com.example.data.remote.dto.TeamMemberDto(
                id = "tm_2_dup",
                teamId = squadId,
                userId = regularMember.id,
                role = "MEMBER"
            )
        )

        // 1. Refresh Squad Details -> returns deduplicated members including Leader and Member
        val refreshRes = repo.refreshSquadDetails(squadId)
        assertTrue(refreshRes.isSuccess)
        val members = refreshRes.getOrThrow()
        assertEquals("Duplicate team_members rows must be deduplicated", 2, members.size)
        assertTrue(members.any { it.userId == leader.id && it.role == "LEADER" })
        assertTrue(members.any { it.userId == regularMember.id })

        // 2. Squad Leader uploads initial squad profile image -> succeeds & busts cache
        val logoVersionBefore = SupabaseConfig.teamLogoCacheVersion.value
        val firstLogoUrl = "https://objectstore.e2enetworks.net/revora-production-media/team_logos/apex_v1.jpg"
        val uploadRes = repo.updateSquadProfileImage(squadId, firstLogoUrl)
        assertTrue("Squad Leader must be able to upload squad image", uploadRes.isSuccess)
        val cachedLogo1 = SupabaseConfig.getTeamLogo(squadId, squad.name)
        assertNotNull(cachedLogo1)
        assertTrue(cachedLogo1!!.startsWith(firstLogoUrl))
        assertTrue(cachedLogo1.contains("?v="))
        assertTrue(SupabaseConfig.teamLogoCacheVersion.value > logoVersionBefore)

        // 3. Squad Leader replaces squad profile image -> immediately updates cached URL with new cache-busting param
        val secondLogoUrl = "https://objectstore.e2enetworks.net/revora-production-media/team_logos/apex_v2.jpg"
        val replaceRes = repo.updateSquadProfileImage(squadId, secondLogoUrl)
        assertTrue(replaceRes.isSuccess)
        val cachedLogo2 = SupabaseConfig.getTeamLogo(squadId, squad.name)
        assertNotNull(cachedLogo2)
        assertTrue("Replaced squad image must immediately point to new URL", cachedLogo2!!.startsWith(secondLogoUrl))

        // 4. Non-leader regular squad member attempts to change or remove squad image -> BLOCKED with MSG_UNAUTHORIZED
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(regularMember.copy(isLoggedIn = true))
        fakeRemote.activeUserId = regularMember.id

        val unauthorizedUpload = repo.updateSquadProfileImage(
            squadId,
            "https://objectstore.e2enetworks.net/revora-production-media/team_logos/hacked.jpg"
        )
        assertTrue("Non-leader member must not be able to update squad image", unauthorizedUpload.isFailure)
        assertEquals(RevoraErrorHandler.MSG_UNAUTHORIZED, unauthorizedUpload.exceptionOrNull()?.message)

        val unauthorizedRemove = repo.removeSquadProfileImage(squadId)
        assertTrue("Non-leader member must not be able to remove squad image", unauthorizedRemove.isFailure)
        assertEquals(RevoraErrorHandler.MSG_UNAUTHORIZED, unauthorizedRemove.exceptionOrNull()?.message)

        // 5. Switch back to Squad Leader and remove squad image -> clears cached logo
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(leader.copy(isLoggedIn = true))
        fakeRemote.activeUserId = leader.id

        val removeRes = repo.removeSquadProfileImage(squadId)
        assertTrue(removeRes.isSuccess)
        assertTrue("Removed squad logo must clear to blank for default fallback", SupabaseConfig.getTeamLogo(squadId, squad.name).isBlank())
    }

    @Test
    fun personalChat_resolvesOtherParticipantDeterministically_UserAOpensUserB_andUserBOpensUserA_withoutPrivateFields() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val userA = UserEntity(
            id = "aaaa1111-1111-4111-8111-111111111111",
            fullName = "Alpha Player",
            username = "alpha_rvx",
            email = "alpha_secret@revora.gg",
            mobileNumber = "9111111111",
            freeFireIgn = "RVX_ALPHA",
            freeFireUid = "10000001",
            role = "PLAYER",
            walletBalance = 500.0,
            totalMatches = 12,
            booyahCount = 4,
            totalKills = 38,
            teamName = "Alpha Squad",
            isLoggedIn = true
        )
        val userB = UserEntity(
            id = "bbbb2222-2222-4222-8222-222222222222",
            fullName = "Bravo Player",
            username = "bravo_rvx",
            email = "bravo_secret@revora.gg",
            mobileNumber = "9222222222",
            freeFireIgn = "RVX_BRAVO",
            freeFireUid = "20000002",
            role = "PLAYER",
            walletBalance = 950.0,
            totalMatches = 20,
            booyahCount = 7,
            totalKills = 64,
            teamName = "Bravo Squad",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(userA)
        db.arenaXDao().insertUser(userB)
        fakeRemote.publicProfiles[userA.id] = com.example.data.remote.dto.UserDto(
            id = userA.id,
            fullName = userA.fullName,
            username = userA.username,
            email = userA.email,
            mobileNumber = userA.mobileNumber,
            freeFireIgn = userA.freeFireIgn,
            freeFireUid = userA.freeFireUid,
            totalMatches = userA.totalMatches,
            booyahCount = userA.booyahCount,
            totalKills = userA.totalKills,
            teamName = userA.teamName
        )
        fakeRemote.publicProfiles[userB.id] = com.example.data.remote.dto.UserDto(
            id = userB.id,
            fullName = userB.fullName,
            username = userB.username,
            email = userB.email,
            mobileNumber = userB.mobileNumber,
            freeFireIgn = userB.freeFireIgn,
            freeFireUid = userB.freeFireUid,
            totalMatches = userB.totalMatches,
            booyahCount = userB.booyahCount,
            totalKills = userB.totalKills,
            teamName = userB.teamName
        )

        val directChannelId = "dm_rvx_alpha__rvx_bravo"

        // 1. When logged in as User A: resolveOtherDirectParticipant ALWAYS resolves User B (even if User A's own ID was accidentally passed)
        val (peerIdForA, peerIgnForA) = SupabaseConfig.resolveOtherDirectParticipant(
            currentUserId = userA.id,
            currentUserIgn = userA.freeFireIgn,
            candidatePeerUserId = userA.id, // Simulate accidental self-ID in header
            candidatePeerIgn = userB.freeFireIgn,
            channelId = directChannelId
        )
        assertNotEquals("User A must never resolve to User A's own ID", userA.id, peerIdForA)
        assertEquals(userB.freeFireIgn, peerIgnForA)

        val profileOpenedByA = repo.fetchPublicPlayerProfile(
            userId = peerIdForA.ifBlank { peerIgnForA },
            fallbackIgn = peerIgnForA
        ).getOrThrow()!!
        assertEquals("User A tapping Personal Chat header must open User B's profile", userB.id, profileOpenedByA.id)
        assertEquals("RVX_BRAVO", profileOpenedByA.freeFireIgn)
        assertEquals("Private email must never be exposed in public profile", "", profileOpenedByA.email.orEmpty())
        assertEquals("Private mobile number must never be exposed in public profile", "", profileOpenedByA.mobileNumber.orEmpty())

        // 2. When logged in as User B: resolveOtherDirectParticipant ALWAYS resolves User A
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(userB.copy(isLoggedIn = true))
        fakeRemote.activeUserId = userB.id

        val (peerIdForB, peerIgnForB) = SupabaseConfig.resolveOtherDirectParticipant(
            currentUserId = userB.id,
            currentUserIgn = userB.freeFireIgn,
            candidatePeerUserId = userA.id,
            candidatePeerIgn = userA.freeFireIgn,
            channelId = directChannelId
        )
        assertEquals(userA.id, peerIdForB)
        assertEquals(userA.freeFireIgn, peerIgnForB)

        val profileOpenedByB = repo.fetchPublicPlayerProfile(
            userId = peerIdForB,
            fallbackIgn = peerIgnForB
        ).getOrThrow()!!
        assertEquals("User B tapping Personal Chat header must open User A's profile", userA.id, profileOpenedByB.id)
        assertEquals("RVX_ALPHA", profileOpenedByB.freeFireIgn)
        assertEquals("", profileOpenedByB.email.orEmpty())
        assertEquals("", profileOpenedByB.mobileNumber.orEmpty())
    }

    // =========================================================================
    // 20. REVORA V3.1 BUG FIX VERIFICATION: AVATAR, FRIEND REQUESTS & DIRECT CHAT
    // =========================================================================

    @Test
    fun profilePictureUpload_allowsRegularPlayerToUploadAvatarAndRefreshesCache() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        // Regular player (role = PLAYER, non-admin, non-organizer)
        val regularPlayer = UserEntity(
            id = "99998888-7777-6666-5555-444433332222",
            fullName = "Casual Player",
            username = "casual_pro",
            email = "casual@revora.gg",
            mobileNumber = "9876543210",
            freeFireIgn = "CASUAL_PRO",
            freeFireUid = "99988877",
            role = "PLAYER",
            walletBalance = 100.0,
            avatarUrl = "",
            isLoggedIn = true
        )
        db.arenaXDao().insertUser(regularPlayer)
        fakeRemote.activeUserId = regularPlayer.id

        // Create dummy JPEG image bytes (FF D8 FF)
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val randomSuffix = "abc123"
        val fileName = "${regularPlayer.id}_${System.currentTimeMillis()}_$randomSuffix.jpg"

        val uploadRes = repo.uploadPaymentOrQrImage(
            folder = "avatars",
            fileName = fileName,
            imageBytes = jpegBytes
        )
        assertTrue("Regular player must be authorized to upload own avatar to avatars folder", uploadRes.isSuccess)
        val uploadedUrl = uploadRes.getOrThrow()
        assertTrue("Uploaded avatar URL must be in avatars path", uploadedUrl.contains("avatars"))

        // Update profile with uploaded avatar URL
        val updatedUser = regularPlayer.copy(avatarUrl = uploadedUrl)
        repo.updateUserProfile(updatedUser)

        val cachedAvatar = SupabaseConfig.getUserAvatar(regularPlayer.id, regularPlayer.freeFireIgn)
        assertTrue("Cached avatar URL must start with uploaded avatar URL", cachedAvatar.startsWith(uploadedUrl))
        val storedUser = db.arenaXDao().getCurrentUserOnce()
        assertTrue("Stored user avatar URL must start with uploaded avatar URL", storedUser?.avatarUrl?.startsWith(uploadedUrl) == true)
    }

    @Test
    fun friendRequests_sendingAndAccepting_synchronizesBothUsersAndEnrichesIgn() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val userA = UserEntity(
            id = "1111aaaa-1111-4111-8111-111111111111",
            fullName = "Alice Gamer",
            username = "alice_gamer",
            email = "alice@revora.gg",
            freeFireIgn = "ALICE_FF",
            freeFireUid = "11110000",
            role = "PLAYER",
            isLoggedIn = true
        )
        val userB = UserEntity(
            id = "2222bbbb-2222-4222-8222-222222222222",
            fullName = "Bob Gamer",
            username = "bob_gamer",
            email = "bob@revora.gg",
            freeFireIgn = "BOB_FF",
            freeFireUid = "22220000",
            role = "PLAYER",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(userA)
        db.arenaXDao().insertUser(userB)

        // Seed public profiles into remote for IGN lookup
        fakeRemote.publicProfiles[userA.id] = UserDto(
            id = userA.id,
            email = userA.email,
            username = userA.username,
            fullName = userA.fullName,
            freeFireIgn = userA.freeFireIgn,
            freeFireUid = userA.freeFireUid
        )
        fakeRemote.publicProfiles[userB.id] = UserDto(
            id = userB.id,
            email = userB.email,
            username = userB.username,
            fullName = userB.fullName,
            freeFireIgn = userB.freeFireIgn,
            freeFireUid = userB.freeFireUid
        )

        // User A logs in and sends friend request to User B
        fakeRemote.activeUserId = userA.id
        val sendRes = repo.sendFriendRequest(userB.id)
        assertTrue("Sending friend request to User B must succeed", sendRes.isSuccess)
        val createdReq = sendRes.getOrThrow()
        assertEquals("PENDING", createdReq.status)

        // User B logs in and accepts the friend request
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(userB.copy(isLoggedIn = true))
        fakeRemote.activeUserId = userB.id

        val respondRes = repo.respondFriendRequest(createdReq.id, accept = true)
        assertTrue("Accepting friend request must succeed", respondRes.isSuccess)

        // Sync friend requests as User B
        repo.syncFriendRequests(userB.id)
        assertTrue("User B must recognize User A as an accepted friend by UUID", repo.isAcceptedFriend(userA.id))
        assertTrue("User B must recognize User A as an accepted friend by IGN", repo.isAcceptedFriend(userA.freeFireIgn))

        // User A logs back in and syncs
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(userA.copy(isLoggedIn = true))
        fakeRemote.activeUserId = userA.id

        repo.syncFriendRequests(userA.id)
        assertTrue("User A must recognize User B as an accepted friend by UUID", repo.isAcceptedFriend(userB.id))
        assertTrue("User A must recognize User B as an accepted friend by IGN", repo.isAcceptedFriend(userB.freeFireIgn))
    }

    @Test
    fun personalChat_afterAcceptingFriendRequest_allowsBidirectionalMessagingUnderDeterministicUuidChannel() = runBlocking {
        val fakeRemote = ProductionReadinessFakeSupabaseDataSource()
        val repo = ArenaXRepository(
            dao = db.arenaXDao(),
            remote = fakeRemote,
            autoInitSync = false
        )

        val userA = UserEntity(
            id = "1111aaaa-1111-4111-8111-111111111111",
            fullName = "Alice Gamer",
            username = "alice_gamer",
            email = "alice@revora.gg",
            freeFireIgn = "ALICE_FF",
            freeFireUid = "11110000",
            role = "PLAYER",
            isLoggedIn = true
        )
        val userB = UserEntity(
            id = "2222bbbb-2222-4222-8222-222222222222",
            fullName = "Bob Gamer",
            username = "bob_gamer",
            email = "bob@revora.gg",
            freeFireIgn = "BOB_FF",
            freeFireUid = "22220000",
            role = "PLAYER",
            isLoggedIn = false
        )
        db.arenaXDao().insertUser(userA)
        db.arenaXDao().insertUser(userB)

        // Seed mutual accepted friendship in friend_requests
        val acceptedFriendship = FriendRequestDto(
            id = "fr_accepted_ab",
            senderId = userA.id,
            recipientId = userB.id,
            senderIgn = userA.freeFireIgn,
            recipientIgn = userB.freeFireIgn,
            status = "ACCEPTED"
        )
        fakeRemote.friendReqs.add(acceptedFriendship)
        repo.syncFriendRequests(userA.id)

        // Deterministic channel ID between User A and User B
        val canonicalChannelId = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        assertTrue("Deterministic direct channel must start with dm_", canonicalChannelId.startsWith("dm_"))
        assertEquals(
            "User A and User B must compute identical direct channel ID regardless of order",
            canonicalChannelId,
            SupabaseConfig.buildDirectChannelId(userB.id, userA.id)
        )

        // 1. User A sends message to User B
        fakeRemote.activeUserId = userA.id
        val sendFromARes = repo.sendChatMessage(
            channelType = "DIRECT",
            channelId = canonicalChannelId,
            sender = userA,
            text = "Hey Bob! Ready for the tournament?"
        )
        assertTrue("User A must be authorized to send direct message to accepted friend User B", sendFromARes.isSuccess)

        // 2. User B logs in and reads the message
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(userB.copy(isLoggedIn = true))
        fakeRemote.activeUserId = userB.id
        repo.syncFriendRequests(userB.id)

        val syncForBRes = repo.syncAllDirectMessages()
        assertTrue("User B syncing direct messages must succeed", syncForBRes.isSuccess)
        val messagesForB = syncForBRes.getOrThrow()
        assertTrue("User B must receive User A's message", messagesForB.any { it.message.contains("Hey Bob!") })

        // 3. User B replies to User A in the exact same channel
        val sendFromBRes = repo.sendChatMessage(
            channelType = "DIRECT",
            channelId = canonicalChannelId,
            sender = userB,
            text = "Yes Alice, squad is assembled!"
        )
        assertTrue("User B must be authorized to reply to User A", sendFromBRes.isSuccess)

        // 4. Verify User A receives User B's reply
        db.arenaXDao().logoutAllUsers()
        db.arenaXDao().insertUser(userA.copy(isLoggedIn = true))
        fakeRemote.activeUserId = userA.id

        val syncForARes = repo.syncAllDirectMessages()
        assertTrue("User A syncing direct messages must succeed", syncForARes.isSuccess)
        val messagesForA = syncForARes.getOrThrow()
        assertTrue("User A must receive User B's reply", messagesForA.any { it.message.contains("squad is assembled!") })
    }
}

private class ProductionReadinessFakeSupabaseDataSource : SupabaseDataSource() {
    var activeUserId: String = "11111111-1111-4111-8111-111111111111"

    val friendReqs = mutableListOf<FriendRequestDto>()
    val squadPosts = mutableListOf<SquadRecruitmentPostDto>()
    val availabilityPosts = mutableListOf<PlayerAvailabilityPostDto>()
    val joinReqs = mutableListOf<TeamJoinRequestDto>()
    val invitations = mutableListOf<com.example.data.remote.dto.TeamInvitationDto>()
    val champs = mutableListOf<ChampionshipDto>()
    val champParticipants = mutableListOf<ChampionshipParticipantDto>()
    val champResults = mutableListOf<ChampionshipMatchResultDto>()
    val wallets = mutableMapOf<String, WalletAccountDto>()
    val dailyImageCounts = mutableMapOf<String, Int>()
    val deletedMessageIds = mutableSetOf<String>()
    val moderatedReasons = mutableMapOf<String, String>()
    val remoteTeamMembers = mutableMapOf<String, List<com.example.data.remote.dto.TeamMemberDto>>()
    val publicProfiles = mutableMapOf<String, com.example.data.remote.dto.UserDto>()
    val updatedSquadLogos = mutableMapOf<String, String>()
    var cancelTournamentAndRefundCalled = false
    var customTestReport: com.example.data.remote.supabase.E2EStorageTestReport? = null

    override suspend fun fetchTeamMembersResult(teamId: String): Result<List<com.example.data.remote.dto.TeamMemberDto>> {
        return Result.success(remoteTeamMembers[teamId].orEmpty())
    }

    override suspend fun getTeamMembers(teamId: String): List<com.example.data.remote.dto.TeamMemberDto> {
        return remoteTeamMembers[teamId].orEmpty()
    }

    override suspend fun updateSquadLogoAndDetails(
        teamId: String,
        logoUrl: String,
        description: String?
    ): Result<String> {
        updatedSquadLogos[teamId] = logoUrl
        return Result.success(logoUrl)
    }

    override suspend fun fetchPublicPlayerProfileByIdOrIgn(
        idOrIgn: String,
        fallbackIgn: String
    ): Result<com.example.data.remote.dto.UserDto?> {
        val clean = idOrIgn.trim()
        val found = publicProfiles[clean]
            ?: publicProfiles.values.firstOrNull {
                it.freeFireIgn.equals(clean, ignoreCase = true) ||
                    it.username.equals(clean, ignoreCase = true) ||
                    (fallbackIgn.isNotBlank() && it.freeFireIgn.equals(fallbackIgn, ignoreCase = true))
            }
        return Result.success(found?.copy(email = "", mobileNumber = ""))
    }

    override suspend fun checkAndIncrementChatImageQuota(userId: String): Result<Boolean> {
        val used = dailyImageCounts[userId] ?: 0
        if (used >= 3) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_CHAT_IMAGE_LIMIT_REACHED))
        }
        dailyImageCounts[userId] = used + 1
        return Result.success(true)
    }

    override suspend fun deleteChatMessage(messageId: String): Result<Unit> {
        deletedMessageIds.add(messageId)
        return Result.success(Unit)
    }

    override suspend fun adminModerateChatMessage(messageId: String, reason: String): Result<Unit> {
        deletedMessageIds.add(messageId)
        moderatedReasons[messageId] = reason
        return Result.success(Unit)
    }

    override suspend fun executeE2EStorageLiveTest(): com.example.data.remote.supabase.E2EStorageTestReport {
        return customTestReport ?: super.executeE2EStorageLiveTest()
    }

    override suspend fun hasActiveSession(): Boolean = activeUserId.isNotBlank()

    override suspend fun fetchFriendRequests(currentUserId: String): Result<List<FriendRequestDto>> {
        return Result.success(
            friendReqs.filter { it.effectiveSenderId == currentUserId || it.effectiveRecipientId == currentUserId }
        )
    }

    override suspend fun sendFriendRequest(recipientId: String): Result<FriendRequestDto> {
        val existing = friendReqs.firstOrNull {
            ((it.effectiveSenderId == activeUserId && it.effectiveRecipientId == recipientId) ||
                (it.effectiveSenderId == recipientId && it.effectiveRecipientId == activeUserId)) &&
                it.status.uppercase() in setOf("PENDING", "ACCEPTED")
        }
        if (existing != null) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_DUPLICATE_REQUEST))
        }
        val dto = FriendRequestDto(
            id = "fr_${friendReqs.size + 1}",
            senderId = activeUserId,
            recipientId = recipientId,
            status = "PENDING"
        )
        friendReqs.add(dto)
        return Result.success(dto)
    }

    override suspend fun respondFriendRequest(requestId: String, accept: Boolean): Result<FriendRequestDto> {
        val idx = friendReqs.indexOfFirst { it.id == requestId }
        if (idx < 0) return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        val updated = friendReqs[idx].copy(status = if (accept) "ACCEPTED" else "REJECTED")
        friendReqs[idx] = updated
        return Result.success(updated)
    }

    val remoteChatMessages = mutableListOf<ChatMessageDto>()
    val uploadedImages = mutableMapOf<String, ByteArray>()

    override suspend fun uploadImageToStorage(
        bucketName: String,
        storagePath: String,
        imageBytes: ByteArray
    ): Result<String> {
        uploadedImages["$bucketName/$storagePath"] = imageBytes
        val publicUrl = "https://cdn.revora.gg/$bucketName/$storagePath"
        return Result.success(publicUrl)
    }

    override suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> {
        val cleanChannel = message.channelId.trim().lowercase()
        val withTimestamp = message.copy(
            channelId = cleanChannel,
            createdAt = "2026-11-10T10:00:00Z"
        )
        remoteChatMessages.add(withTimestamp)
        return Result.success(withTimestamp)
    }

    override suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> {
        return remoteChatMessages.filter {
            it.channelType.equals(channelType, ignoreCase = true) &&
                it.channelId.equals(channelId, ignoreCase = true)
        }
    }

    override suspend fun getAllDirectMessagesForCurrentUser(): List<ChatMessageDto> {
        return remoteChatMessages.filter { it.channelType.equals("DIRECT", ignoreCase = true) }
    }

    override suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> {
        val map = userIds.mapNotNull { id ->
            publicProfiles[id]?.let { id to it.copy(email = "", mobileNumber = "") }
        }.toMap()
        return Result.success(map)
    }

    override suspend fun fetchSquadRecruitmentPosts(): Result<List<SquadRecruitmentPostDto>> =
        Result.success(squadPosts.toList())

    override suspend fun upsertSquadRecruitmentPost(post: SquadRecruitmentPostDto): Result<SquadRecruitmentPostDto> {
        squadPosts.removeAll { it.id == post.id }
        squadPosts.add(post)
        return Result.success(post)
    }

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
        val updated = existing.copy(status = if (accept) "ACCEPTED" else "REJECTED", reviewedBy = activeUserId)
        joinReqs[idx] = updated
        if (accept && existing.teamId.isNotBlank() && existing.playerId.isNotBlank()) {
            val existingMembers = remoteTeamMembers[existing.teamId].orEmpty().toMutableList()
            if (existingMembers.none { it.userId == existing.playerId }) {
                existingMembers.add(
                    com.example.data.remote.dto.TeamMemberDto(
                        id = "tm_${existing.playerId}",
                        teamId = existing.teamId,
                        userId = existing.playerId,
                        role = existing.effectiveRequestedRole
                    )
                )
                remoteTeamMembers[existing.teamId] = existingMembers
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

    override suspend fun acceptTeamJoinRequest(requestId: String): Result<Unit> =
        respondTeamJoinRequest(requestId = requestId, accept = true)

    override suspend fun fetchTeamInvitations(): Result<List<com.example.data.remote.dto.TeamInvitationDto>> {
        return Result.success(
            invitations.filter { it.playerId == activeUserId || it.invitedBy == activeUserId }
        )
    }

    override suspend fun sendTeamInvitation(
        teamId: String,
        playerId: String,
        message: String
    ): Result<com.example.data.remote.dto.TeamInvitationDto> {
        if (invitations.any { it.teamId == teamId && it.playerId == playerId && it.isPending }) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_DUPLICATE_INVITATION))
        }
        val dto = com.example.data.remote.dto.TeamInvitationDto(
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
            val existingMembers = remoteTeamMembers[existing.teamId].orEmpty().toMutableList()
            if (existingMembers.none { it.userId == existing.playerId }) {
                existingMembers.add(
                    com.example.data.remote.dto.TeamMemberDto(
                        id = "tm_${existing.playerId}",
                        teamId = existing.teamId,
                        userId = existing.playerId,
                        role = "MEMBER"
                    )
                )
                remoteTeamMembers[existing.teamId] = existingMembers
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

    override suspend fun fetchChampionships(): Result<List<ChampionshipDto>> =
        Result.success(champs.toList())

    override suspend fun createChampionship(dto: ChampionshipDto): Result<ChampionshipDto> {
        champs.add(dto)
        return Result.success(dto)
    }

    override suspend fun fetchChampionshipStages(championshipId: String): Result<List<ChampionshipStageDto>> =
        Result.success(emptyList())

    override suspend fun fetchChampionshipMatches(championshipId: String): Result<List<ChampionshipMatchDto>> =
        Result.success(emptyList())

    override suspend fun fetchChampionshipParticipants(championshipId: String): Result<List<ChampionshipParticipantDto>> {
        return Result.success(champParticipants.filter { it.championshipId == championshipId })
    }

    override suspend fun registerChampionshipTeam(
        championshipId: String,
        teamId: String,
        groupName: String
    ): Result<ChampionshipParticipantDto> {
        if (champParticipants.any { it.championshipId == championshipId && it.teamId == teamId }) {
            return Result.failure(IllegalStateException(RevoraErrorHandler.MSG_ALREADY_REGISTERED))
        }
        val dto = ChampionshipParticipantDto(
            id = "cp_${champParticipants.size + 1}",
            championshipId = championshipId,
            teamId = teamId,
            groupName = groupName,
            slotNumber = champParticipants.size + 1,
            status = "CONFIRMED"
        )
        champParticipants.add(dto)
        return Result.success(dto)
    }

    override suspend fun submitChampionshipMatchResult(result: ChampionshipMatchResultDto): Result<ChampionshipMatchResultDto> {
        champResults.add(result)
        return Result.success(result)
    }

    override suspend fun fetchChampionshipStandings(championshipId: String): Result<List<ChampionshipStandingDto>> {
        val list = champResults.filter { it.championshipId == championshipId }
            .groupBy { it.teamId }
            .map { (teamId, items) ->
                ChampionshipStandingDto(
                    championshipId = championshipId,
                    teamId = teamId,
                    teamName = items.first().teamName,
                    matchesPlayed = items.size,
                    totalKills = items.sumOf { it.kills },
                    placementPoints = items.sumOf { it.placementPoints },
                    killPoints = items.sumOf { it.killPoints },
                    totalPoints = items.sumOf { it.totalPoints },
                    prizeWonAc = items.sumOf { it.prizeWonAc },
                    totalPrizeAc = items.sumOf { it.prizeWonAc }
                )
            }
        return Result.success(list)
    }

    override suspend fun getWalletAccount(userId: String): WalletAccountDto? = wallets[userId]

    override suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> {
        return cancelTournamentAndRefund(tournamentId, reason)
    }

    override suspend fun cancelTournamentAndRefund(tournamentId: String, reason: String): Result<JsonObject> {
        cancelTournamentAndRefundCalled = true
        // Server atomically refunds the 200 AC entry fee back to the player's wallet
        wallets.keys.toList().forEach { uid ->
            val current = wallets[uid] ?: return@forEach
            wallets[uid] = current.copy(availableBalance = current.availableBalance + 200)
        }
        return Result.success(
            buildJsonObject {
                put("status", "CANCELLED")
                put("refunded_count", 1)
                put("refunded_total_ac", 200)
            }
        )
    }

    val serverSeasons = mutableListOf(
        com.example.util.RankedSeasonDto(
            id = "00000000-0000-4000-8000-000000000001",
            seasonNumber = 1,
            name = "Season 1: Genesis Ascent",
            status = "ACTIVE",
            isActive = true
        ).normalizedForCompatibility()
    )
    val serverTierConfigs = com.example.util.RevoraRankedEngine.DEFAULT_TIER_CONFIGS.toMutableList()
    val serverMissions = com.example.util.RevoraRankedEngine.DEFAULT_MISSIONS.toMutableList()
    val serverMissionProgress = mutableMapOf<String, MutableMap<String, com.example.util.PlayerMissionProgressDto>>()
    val serverRankedProfiles = mutableMapOf<String, com.example.util.PlayerRankedProfileDto>()
    val serverRpLedgers = mutableMapOf<String, MutableList<com.example.util.PlayerRpLedgerEntryDto>>()
    val serverSeasonHistories = mutableMapOf<String, MutableList<com.example.util.PlayerSeasonHistoryDto>>()

    override suspend fun fetchRankedSeasons(): Result<List<com.example.util.RankedSeasonDto>> {
        return Result.success(serverSeasons.toList())
    }

    override suspend fun upsertRankedSeason(season: com.example.util.RankedSeasonDto): Result<com.example.util.RankedSeasonDto> {
        val normalized = season.normalizedForCompatibility()
        if (normalized.isCurrentlyActive) {
            for (i in serverSeasons.indices) {
                if (serverSeasons[i].id != normalized.id && serverSeasons[i].isCurrentlyActive) {
                    serverSeasons[i] = serverSeasons[i].copy(isActive = false, status = "COMPLETED").normalizedForCompatibility()
                }
            }
        }
        val idx = serverSeasons.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) serverSeasons[idx] = normalized else serverSeasons.add(0, normalized)
        return Result.success(normalized)
    }

    override suspend fun transitionRankedSeasonRpc(
        nextSeasonId: String
    ): Result<com.example.util.SeasonTransitionRpcResponse> {
        val cleanNextId = nextSeasonId.trim()
        val oldSeason: com.example.util.RankedSeasonDto =
            serverSeasons.firstOrNull { it.isCurrentlyActive } ?: serverSeasons.first()
        val existingNext = serverSeasons.firstOrNull { it.id.equals(cleanNextId, ignoreCase = true) }
            ?: return Result.failure(IllegalStateException("Target season UUID $cleanNextId not found in ranked_seasons"))
        if (existingNext.isCurrentlyActive && existingNext.id == oldSeason.id) {
            return Result.success(
                com.example.util.SeasonTransitionRpcResponse(
                    success = true,
                    alreadyActive = true,
                    previousSeasonId = oldSeason.id,
                    seasonId = existingNext.id,
                    archivedPlayers = 0,
                    resetPlayers = 0,
                    careerRpPreserved = true,
                    message = "Season is already active."
                )
            )
        }
        val normalizedNext = existingNext.copy(isActive = true, status = "ACTIVE").normalizedForCompatibility()
        upsertRankedSeason(oldSeason.copy(isActive = false, status = "CLOSED"))
        upsertRankedSeason(normalizedNext)

        val allUserIds = (serverRankedProfiles.keys + listOf(activeUserId)).filter { it.isNotBlank() }.toSet()
        allUserIds.forEach { uid ->
            val current = serverRankedProfiles[uid]
                ?: SupabaseConfig.getUserRankedProfile(uid)
                ?: com.example.util.PlayerRankedProfileDto(userId = uid)
            val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(current, serverTierConfigs)
            val list = serverSeasonHistories.getOrPut(uid) { mutableListOf() }
            if (list.none { it.seasonId == oldSeason.id }) {
                list.add(
                    0,
                    com.example.util.PlayerSeasonHistoryDto(
                        id = "${uid}_${oldSeason.id}",
                        userId = uid,
                        seasonId = oldSeason.id,
                        seasonNumber = oldSeason.effectiveSeasonNumber,
                        seasonName = oldSeason.effectiveName,
                        finalSeasonalRp = reconciled.seasonalRp,
                        finalRank = reconciled.seasonalRank,
                        finalDivision = reconciled.seasonalDivision,
                        careerRpAtClose = reconciled.careerRp,
                        matchesPlayed = reconciled.verifiedMatchesCompleted,
                        wins = reconciled.verifiedWins,
                        kills = reconciled.verifiedKills
                    )
                )
            }
            val resetProfile = reconciled.copy(
                seasonId = normalizedNext.id,
                seasonalRp = 0,
                seasonalRank = "Unranked",
                seasonalDivision = "",
                peakSeasonalRank = "Unranked"
            )
            serverRankedProfiles[uid] = resetProfile
            SupabaseConfig.registerUserRankedProfile(userId = uid, profile = resetProfile)
        }
        return Result.success(
            com.example.util.SeasonTransitionRpcResponse(
                success = true,
                alreadyActive = false,
                previousSeasonId = oldSeason.id,
                seasonId = normalizedNext.id,
                archivedPlayers = allUserIds.size,
                resetPlayers = allUserIds.size,
                careerRpPreserved = true,
                message = "Ranked season transitioned successfully."
            )
        )
    }

    override suspend fun fetchRankTierConfigs(): Result<List<com.example.util.RankTierConfigDto>> {
        return Result.success(serverTierConfigs.sortedBy { it.effectiveSortOrder })
    }

    override suspend fun upsertRankTierConfig(config: com.example.util.RankTierConfigDto): Result<com.example.util.RankTierConfigDto> {
        val idx = serverTierConfigs.indexOfFirst { it.effectiveTierKey.equals(config.effectiveTierKey, ignoreCase = true) }
        if (idx >= 0) serverTierConfigs[idx] = config else serverTierConfigs.add(config)
        return Result.success(config)
    }

    override suspend fun fetchPlayerRankedProfiles(): Result<List<com.example.util.PlayerRankedProfileDto>> {
        return Result.success(serverRankedProfiles.values.toList())
    }

    override suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<com.example.util.PlayerRankedProfileDto?> {
        val found = serverRankedProfiles[userId] ?: SupabaseConfig.getUserRankedProfile(userId)?.also { serverRankedProfiles[userId] = it }
        return Result.success(found)
    }

    override suspend fun fetchPlayerRpLedger(userId: String): Result<List<com.example.util.PlayerRpLedgerEntryDto>> {
        return Result.success(serverRpLedgers[userId].orEmpty())
    }

    override suspend fun fetchPlayerSeasonHistory(userId: String): Result<List<com.example.util.PlayerSeasonHistoryDto>> {
        return Result.success(serverSeasonHistories[userId].orEmpty())
    }

    override suspend fun fetchMissions(): Result<List<com.example.util.MissionDto>> {
        return Result.success(serverMissions.toList())
    }

    override suspend fun upsertMission(mission: com.example.util.MissionDto): Result<com.example.util.MissionDto> {
        val idx = serverMissions.indexOfFirst { it.id == mission.id }
        if (idx >= 0) serverMissions[idx] = mission else serverMissions.add(mission)
        return Result.success(mission)
    }

    override suspend fun refreshPlayerMissionProgressRpc(): Result<com.example.util.MissionProgressRefreshRpcResponse> {
        val uid = activeUserId
        if (uid.isBlank()) {
            return Result.success(com.example.util.MissionProgressRefreshRpcResponse(success = true))
        }
        val activeSeason: com.example.util.RankedSeasonDto =
            serverSeasons.firstOrNull { it.isCurrentlyActive } ?: serverSeasons.first()
        val currentProfile = serverRankedProfiles[uid]
            ?: SupabaseConfig.getUserRankedProfile(uid)
            ?: com.example.util.PlayerRankedProfileDto(userId = uid, seasonId = activeSeason.id)
        val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
            currentProfile.copy(
                verifiedMatchesCompleted = maxOf(currentProfile.verifiedMatchesCompleted, 1),
                verifiedTournamentsCompleted = maxOf(currentProfile.verifiedTournamentsCompleted, 1),
                verifiedWins = maxOf(currentProfile.verifiedWins, 1),
                verifiedTopPlacements = maxOf(currentProfile.verifiedTopPlacements, 1),
                verifiedKills = maxOf(currentProfile.verifiedKills, 6)
            ),
            serverTierConfigs
        )
        serverRankedProfiles[uid] = reconciled
        SupabaseConfig.registerUserRankedProfile(userId = uid, profile = reconciled)

        val userProgress = serverMissionProgress.getOrPut(uid) { mutableMapOf() }
        var completedCount = 0
        serverMissions.forEach { mission ->
            val prior = userProgress[mission.id]
            if (prior != null && prior.isClaimed) {
                return@forEach
            }
            val metricVal = when (mission.metricType.uppercase()) {
                "DAILY_LOGIN" -> 1
                "VERIFIED_MATCHES", "MATCHES_PLAYED" -> reconciled.verifiedMatchesCompleted
                "VERIFIED_KILLS", "KILLS" -> reconciled.verifiedKills
                "WINS", "VERIFIED_WINS" -> reconciled.verifiedWins
                "TOP_10_PLACEMENTS", "TOP10" -> reconciled.verifiedTopPlacements
                "REACH_RANK_RP", "CAREER_RP" -> reconciled.careerRp
                else -> reconciled.verifiedMatchesCompleted
            }
            val targetSnap = prior?.targetValueSnapshot?.takeIf { it > 0 } ?: mission.targetValue.coerceAtLeast(1)
            val rewardSnap = prior?.rewardRpSnapshot?.takeIf { it > 0 } ?: mission.rewardRp
            val status = when {
                metricVal >= targetSnap -> {
                    completedCount++
                    "COMPLETED"
                }
                metricVal > 0 -> "IN_PROGRESS"
                else -> "AVAILABLE"
            }
            userProgress[mission.id] = com.example.util.PlayerMissionProgressDto(
                id = prior?.id ?: "prog_${uid}_${mission.id}",
                userId = uid,
                missionId = mission.id,
                missionVersion = prior?.missionVersion ?: mission.version,
                periodKey = prior?.periodKey?.ifBlank { "DAILY_2026-11-16" } ?: "DAILY_2026-11-16",
                currentValue = metricVal.coerceAtMost(targetSnap),
                targetValueSnapshot = targetSnap,
                rewardRpSnapshot = rewardSnap,
                rewardTitleSnapshot = prior?.rewardTitleSnapshot?.ifBlank { mission.rewardTitle } ?: mission.rewardTitle,
                rewardBadgeSnapshot = prior?.rewardBadgeSnapshot?.ifBlank { mission.rewardBadgeCode } ?: mission.rewardBadgeCode,
                status = status
            )
        }
        return Result.success(
            com.example.util.MissionProgressRefreshRpcResponse(
                success = true,
                userId = uid,
                evaluatedCount = userProgress.size,
                completedCount = completedCount,
                message = "Mission progress refreshed."
            )
        )
    }

    override suspend fun fetchPlayerMissionProgress(userId: String): Result<List<com.example.util.PlayerMissionProgressDto>> {
        val map = serverMissionProgress[userId].orEmpty()
        return Result.success(map.values.toList())
    }

    override suspend fun claimMissionRewardRpc(
        missionId: String,
        periodKey: String
    ): Result<com.example.util.MissionClaimRpcResponse> {
        val uid = activeUserId
        val userProgress = serverMissionProgress.getOrPut(uid) { mutableMapOf() }
        val existing = userProgress[missionId]
            ?: return Result.failure(IllegalStateException("Mission not completed yet"))
        if (existing.status.equals("CLAIMED", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Mission reward has already been claimed."))
        }
        if (!existing.status.equals("COMPLETED", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Mission is not ready to claim"))
        }
        val mission = serverMissions.firstOrNull { it.id == missionId }
        val rewardRp = existing.rewardRpSnapshot.takeIf { it > 0 } ?: (mission?.rewardRp ?: 0)
        val claimed = existing.copy(
            status = "CLAIMED",
            claimedAt = "2026-11-16T10:00:00Z"
        )
        userProgress[missionId] = claimed

        if (rewardRp > 0) {
            val activeSeasonId = serverSeasons.firstOrNull { it.isCurrentlyActive }?.id ?: "00000000-0000-4000-8000-000000000001"
            val currentProfile = serverRankedProfiles[uid]
                ?: SupabaseConfig.getUserRankedProfile(uid)
                ?: com.example.util.PlayerRankedProfileDto(userId = uid, seasonId = activeSeasonId)
            val updatedProfile = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(
                currentProfile.copy(
                    careerRp = currentProfile.careerRp + rewardRp,
                    seasonalRp = currentProfile.seasonalRp + rewardRp
                ),
                serverTierConfigs
            )
            serverRankedProfiles[uid] = updatedProfile
            SupabaseConfig.registerUserRankedProfile(userId = uid, profile = updatedProfile)
            val ledger = serverRpLedgers.getOrPut(uid) { mutableListOf() }
            ledger.add(
                0,
                com.example.util.PlayerRpLedgerEntryDto(
                    id = "ledger_${ledger.size + 1}",
                    userId = uid,
                    seasonId = activeSeasonId,
                    sourceType = "MISSION_REWARD",
                    sourceId = missionId,
                    rpDelta = rewardRp,
                    rpType = "BOTH",
                    careerRpAfter = updatedProfile.careerRp,
                    seasonalRpAfter = updatedProfile.seasonalRp,
                    reason = "Mission Claimed: ${mission?.title ?: missionId}",
                    idempotencyKey = "mission_claim_${uid}_${missionId}_${periodKey.ifBlank { existing.periodKey }}"
                )
            )
        }
        return Result.success(
            com.example.util.MissionClaimRpcResponse(
                success = true,
                alreadyClaimed = false,
                rewardRp = rewardRp,
                missionId = missionId,
                periodKey = periodKey,
                progressId = claimed.id,
                message = "Mission reward claimed."
            )
        )
    }

    override suspend fun requestPresignedUploadTicket(
        category: RevoraMediaCategory,
        fileName: String,
        contentType: String,
        byteSize: Int
    ): Result<PresignedUploadTicket> {
        return Result.success(
            PresignedUploadTicket(
                uploadUrl = "https://s3.ap-south-1.amazonaws.com/revora-public-media/avatars/$fileName?sig=123",
                publicUrl = "https://cdn.revora.gg/public/avatars/$fileName",
                storageKey = "avatars/$fileName",
                contentType = contentType,
                isPrivate = category.isPrivate
            )
        )
    }
}

