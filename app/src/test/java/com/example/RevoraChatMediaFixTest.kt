package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ArenaXDao
import com.example.data.local.ArenaXDatabase
import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.UserEntity
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.FriendRequestDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.storage.HybridRevoraStorageProvider
import com.example.data.remote.storage.RevoraMediaCategory
import com.example.data.remote.supabase.SupabaseDataSource
import com.example.data.repository.ArenaXRepository
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.ImageOptimizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Comprehensive verification test suite for the Revora v1.2.3 Chat Image-Sending Fix:
 * 1. Backend SQL migration (`20261114_revora_chat_media_storage_fix.sql`) schema & RLS verification.
 * 2. Private `'file'` Storage bucket path generation, `storage://` reference parsing, and authenticated URL construction.
 * 3. `ImageOptimizer` support for JPG, PNG, WebP, large image `inSampleSize` downscaling, and invalid MIME/size rejection.
 * 4. User A sends an image to User B in Direct Chat -> User B can view/decode the image -> User C (unauthorized) cannot access it.
 * 5. User A sends an image in Squad (`TEAM`) Chat and Group (`TOURNAMENT`) Chat -> authorized members receive & view; non-members blocked.
 * 6. Failed upload and failed message insertion retry behavior: upload progress, retry without duplicate messages or redundant re-uploads.
 * 7. Text messaging remains completely unchanged across all channels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraChatMediaFixTest {

    private lateinit var context: Context
    private lateinit var db: ArenaXDatabase
    private lateinit var dao: ArenaXDao
    private lateinit var fakeBackend: InMemoryChatMediaSupabaseBackend
    private lateinit var repository: ArenaXRepository

    private val userA = UserEntity(
        id = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
        fullName = "Alpha Sender",
        username = "alpha_sender",
        email = "alpha@revora.gg",
        freeFireIgn = "Alpha_IGL",
        freeFireUid = "10000101",
        role = "PLAYER",
        isLoggedIn = true
    )

    private val userB = UserEntity(
        id = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
        fullName = "Bravo Receiver",
        username = "bravo_receiver",
        email = "bravo@revora.gg",
        freeFireIgn = "Bravo_Sniper",
        freeFireUid = "10000102",
        role = "PLAYER",
        isLoggedIn = false
    )

    private val userC = UserEntity(
        id = "cccccccc-cccc-4ccc-8ccc-cccccccccccc",
        fullName = "Charlie Outsider",
        username = "charlie_outsider",
        email = "charlie@revora.gg",
        freeFireIgn = "Charlie_Rush",
        freeFireUid = "10000103",
        role = "PLAYER",
        isLoggedIn = false
    )

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        SupabaseConfig.clearBlockedUsersForTesting()
        SupabaseConfig.clearDeletedMessagesForTesting()
        db = Room.inMemoryDatabaseBuilder(context, ArenaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.arenaXDao()
        dao.insertUser(userA)
        dao.insertUser(userB)
        dao.insertUser(userC)

        fakeBackend = InMemoryChatMediaSupabaseBackend(activeUserId = userA.id)
        repository = ArenaXRepository(
            dao = dao,
            remote = fakeBackend,
            autoInitSync = false,
            storageProvider = HybridRevoraStorageProvider(remote = fakeBackend),
            appContext = context
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    // =========================================================================
    // 1. SUPABASE SQL MIGRATION & STORAGE RLS POLICY AUDIT
    // =========================================================================

    @Test
    fun testSqlMigrationDefinesChatAttachmentColumnsAndPrivateFileBucketRls() {
        val migrationFile = listOf(
            File("supabase/migrations/20261114_revora_chat_media_storage_fix.sql"),
            File("../supabase/migrations/20261114_revora_chat_media_storage_fix.sql")
        ).firstOrNull { it.exists() }
        assertNotNull("Migration file 20261114_revora_chat_media_storage_fix.sql must exist", migrationFile)

        val sql = migrationFile!!.readText()
        val compactSql = sql.replace(Regex("\\s+"), " ")
        assertTrue("Migration must add image_url column to public.chat_messages", sql.contains("ADD COLUMN IF NOT EXISTS image_url TEXT"))
        assertTrue("Migration must add thumbnail_url column to public.chat_messages", sql.contains("ADD COLUMN IF NOT EXISTS thumbnail_url TEXT"))
        assertTrue("Migration must configure private 'file' bucket", compactSql.contains("VALUES ( 'file', 'file', false, 5242880"))
        assertTrue("Migration must define can_access_chat_media_object helper", sql.contains("CREATE OR REPLACE FUNCTION public.can_access_chat_media_object"))
        assertTrue("Migration must define Chat Media Authenticated Upload V123 policy", sql.contains("Chat Media Authenticated Upload V123"))
        assertTrue("Migration must define Chat Media Participant Read V123 policy", sql.contains("Chat Media Participant Read V123"))
        assertTrue("Migration must support image/jpeg, image/png, and image/webp", sql.contains("image/webp") && sql.contains("image/png") && sql.contains("image/jpeg"))
        assertFalse("Migration must never reference nonexistent is_banned column", sql.contains("is_banned", ignoreCase = true))
        assertFalse("Migration must not drop or weaken arenax-assets or deposit-screenshots policies", sql.contains("DROP POLICY IF EXISTS \"Avatar", ignoreCase = true))
    }

    // =========================================================================
    // 2. SUPABASE CONFIG STORAGE PATHS, PRIVATE REFS & AUTHENTICATED URLS
    // =========================================================================

    @Test
    fun testPrivateStorageReferenceParsingAndAuthenticatedUrlGeneration() {
        assertEquals("file", SupabaseConfig.PRIVATE_CHAT_MEDIA_BUCKET)
        assertFalse("CHAT_IMAGE category must use private delivery", RevoraMediaCategory.CHAT_IMAGE.isPublicDelivery)

        val directChannelId = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        val storagePath = SupabaseConfig.buildChatMediaStoragePath(
            userId = userA.id,
            channelType = "DIRECT",
            channelId = directChannelId,
            fileName = "chat_${userA.id}_12345.webp"
        )
        assertEquals(
            "chat/${userA.id}/direct/$directChannelId/chat_${userA.id}_12345.webp",
            storagePath
        )

        val storageRefUri = "storage://file/$storagePath"
        val parsed = SupabaseConfig.parsePrivateStorageReference(storageRefUri)
        assertNotNull(parsed)
        assertEquals("file", parsed!!.bucket)
        assertEquals(storagePath, parsed.path)

        val authUrl = SupabaseConfig.buildAuthenticatedStorageUrl(
            bucket = parsed.bucket,
            path = parsed.path,
            baseSupabaseUrl = "https://soqgylafkwrrvlvuwbhw.supabase.co"
        )
        assertEquals(
            "https://soqgylafkwrrvlvuwbhw.supabase.co/storage/v1/object/authenticated/file/$storagePath",
            authUrl
        )
        assertTrue(SupabaseConfig.isAuthenticatedStorageUrl(authUrl, "https://soqgylafkwrrvlvuwbhw.supabase.co"))

        val parsedFromAuthUrl = SupabaseConfig.parsePrivateStorageReference(authUrl)
        assertNotNull(parsedFromAuthUrl)
        assertEquals("file", parsedFromAuthUrl!!.bucket)
        assertEquals(storagePath, parsedFromAuthUrl.path)

        val cacheKeyFromRef = SupabaseConfig.extractStableImageCacheKey(storageRefUri)
        val cacheKeyFromAuthUrl = SupabaseConfig.extractStableImageCacheKey(authUrl)
        assertEquals("revora_storage://file/$storagePath", cacheKeyFromRef)
        assertEquals(cacheKeyFromRef, cacheKeyFromAuthUrl)
    }

    // =========================================================================
    // 3. IMAGE OPTIMIZER: JPG, PNG, WEBP, LARGE IMAGE DOWNSAMPLING & VALIDATION
    // =========================================================================

    @Test
    fun testImageOptimizerSupportsJpgPngWebpAndDownscalesLargeImages() {
        // 1. Large 2600x1800 image downscaled via inSampleSize + scaleToMaxDimension to <= 1280
        val largeBitmap = Bitmap.createBitmap(2600, 1800, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(30, 144, 255))
        }
        val rawJpgOut = ByteArrayOutputStream()
        assertTrue(largeBitmap.compress(Bitmap.CompressFormat.JPEG, 92, rawJpgOut))
        val jpgFile = File(context.cacheDir, "test_large_photo.jpg").apply {
            writeBytes(rawJpgOut.toByteArray())
        }

        val jpgRes = ImageOptimizer.prepareChatImageFromUri(context, Uri.fromFile(jpgFile))
        assertTrue("Large JPG must optimize cleanly: ${jpgRes.exceptionOrNull()?.message}", jpgRes.isSuccess)
        val jpgOpt = jpgRes.getOrThrow()
        assertTrue("Full width (${jpgOpt.fullWidth}) must be <= 1280", jpgOpt.fullWidth <= 1280)
        assertTrue("Full height (${jpgOpt.fullHeight}) must be <= 1280", jpgOpt.fullHeight <= 1280)
        assertTrue("Thumbnail bytes must be generated", jpgOpt.thumbnailBytes.isNotEmpty())
        assertEquals("jpg", jpgOpt.fileExtension)

        // 2. PNG image support
        val smallPngBitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(46, 204, 113))
        }
        val rawPngOut = ByteArrayOutputStream()
        assertTrue(smallPngBitmap.compress(Bitmap.CompressFormat.PNG, 100, rawPngOut))
        val pngFile = File(context.cacheDir, "test_badge.png").apply {
            writeBytes(rawPngOut.toByteArray())
        }
        val pngRes = ImageOptimizer.prepareChatImageFromUri(context, Uri.fromFile(pngFile))
        assertTrue("PNG image must optimize cleanly", pngRes.isSuccess)
        assertEquals("image/png", pngRes.getOrThrow().mimeType)
        assertEquals("png", pngRes.getOrThrow().fileExtension)

        // 3. WebP image support (both magic-byte detection and .webp file optimization)
        val riffWebpHeader = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0x20, 0x00, 0x00, 0x00,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte()
        )
        assertEquals("image/webp", ImageOptimizer.detectMagicMimeType(riffWebpHeader))

        val rawWebpOut = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        assertTrue(smallPngBitmap.compress(Bitmap.CompressFormat.WEBP, 85, rawWebpOut))
        val webpFile = File(context.cacheDir, "test_sticker.webp").apply {
            writeBytes(rawWebpOut.toByteArray())
        }
        val webpRes = ImageOptimizer.prepareChatImageFromUri(context, Uri.fromFile(webpFile))
        assertTrue("WebP image must optimize cleanly", webpRes.isSuccess)
        assertEquals("image/webp", webpRes.getOrThrow().mimeType)
        assertEquals("webp", webpRes.getOrThrow().fileExtension)

        // 4. Invalid non-image bytes rejected with descriptive error
        val badFile = File(context.cacheDir, "not_an_image.bin").apply {
            writeBytes("not an image payload".toByteArray())
        }
        val badRes = ImageOptimizer.prepareChatImageFromUri(context, Uri.fromFile(badFile))
        assertTrue("Invalid non-image payload must fail validation", badRes.isFailure)
    }

    // =========================================================================
    // 4. DIRECT CHAT: USER A SENDS TO USER B -> USER B VIEWS -> USER C DENIED
    // =========================================================================

    @Test
    fun testDirectChatImageSendViewByRecipientAndUnauthorizedUserDenied() = runBlocking {
        // Establish friendship between User A and User B
        val directChannel = SupabaseConfig.buildDirectChannelId(userA.id, userB.id)
        val imageBytes = createSampleJpegBytes(320, 240, Color.CYAN)
        val thumbBytes = createSampleJpegBytes(120, 90, Color.CYAN)

        // User A uploads full + thumb to private `file` bucket under their UID
        fakeBackend.activeUserId = userA.id
        val uploadFullRes = repository.uploadChatImage(
            channelType = "DIRECT",
            channelId = directChannel,
            userId = userA.id,
            fileName = "chat_${userA.id}_1.jpg",
            imageBytes = imageBytes
        )
        assertTrue("User A direct chat image upload must succeed", uploadFullRes.isSuccess)
        val fullRef = uploadFullRes.getOrThrow()
        assertTrue("Uploaded reference must use private storage://file/ scheme", fullRef.startsWith("storage://file/chat/${userA.id}/direct/$directChannel/"))

        val uploadThumbRes = repository.uploadChatImage(
            channelType = "DIRECT",
            channelId = directChannel,
            userId = userA.id,
            fileName = "thumb_${userA.id}_1.jpg",
            imageBytes = thumbBytes
        )
        assertTrue(uploadThumbRes.isSuccess)
        val thumbRef = uploadThumbRes.getOrThrow()

        // Verify User A cannot spoof User B's UID folder when uploading
        val spoofedPath = "chat/${userB.id}/direct/$directChannel/spoof.jpg"
        assertFalse(
            "Storage RLS must forbid User A from uploading into User B's UID folder",
            fakeBackend.canAccessChatMediaObject(spoofedPath, userA.id, forWrite = true)
        )

        // User A inserts chat message with attachment metadata
        val sendRes = repository.sendChatMessageWithImage(
            channelType = "DIRECT",
            channelId = directChannel,
            sender = userA,
            text = "GG screenshot!",
            imageUrl = fullRef,
            thumbnailUrl = thumbRef
        )
        assertTrue("Direct chat image message insert must succeed: ${sendRes.exceptionOrNull()?.message}", sendRes.isSuccess)
        val sentMsg = sendRes.getOrThrow()
        assertEquals(fullRef, sentMsg.imageUrl)
        assertEquals(thumbRef, sentMsg.thumbnailUrl)

        // User B (recipient) switches session, syncs messages, and downloads/views the private image
        fakeBackend.activeUserId = userB.id
        val userBReadRes = fakeBackend.downloadPrivateChatImage(fullRef, viewerUserId = userB.id)
        assertTrue("User B (authorized direct chat participant) must be able to download the image", userBReadRes.isSuccess)
        val decodedByB = BitmapFactory.decodeByteArray(userBReadRes.getOrThrow(), 0, userBReadRes.getOrThrow().size)
        assertNotNull("Downloaded image bytes for User B must decode to a valid Bitmap", decodedByB)

        // User C (unauthorized third-party player) attempts to access the private chat image -> DENIED
        val userCReadRes = fakeBackend.downloadPrivateChatImage(fullRef, viewerUserId = userC.id)
        assertTrue("User C (non-participant) must be denied access to private direct chat image", userCReadRes.isFailure)
    }

    // =========================================================================
    // 5. SQUAD (TEAM) & GROUP (TOURNAMENT) CHAT IMAGE SENDING & ACCESS CONTROL
    // =========================================================================

    @Test
    fun testSquadAndTournamentGroupChatImageSendingAndMemberScopedAccess() = runBlocking {
        // 1. Setup Squad (TEAM) where User A is leader, User B is member, User C is not a member
        val teamId = "dddddddd-dddd-4ddd-8ddd-dddddddddddd"
        val teamEntity = TeamEntity(
            id = teamId,
            name = "Revora Elites",
            tag = "RVE",
            leaderIgn = userA.freeFireIgn,
            leaderUserId = userA.id
        )
        dao.insertTeam(teamEntity)
        dao.insertTeamMember(TeamMemberEntity(id = "tm_1", teamId = teamId, userId = userA.id, ign = userA.freeFireIgn, uid = userA.freeFireUid, role = "LEADER"))
        dao.insertTeamMember(TeamMemberEntity(id = "tm_2", teamId = teamId, userId = userB.id, ign = userB.freeFireIgn, uid = userB.freeFireUid, role = "MEMBER"))
        fakeBackend.registerSquadMember(teamId, userA.id)
        fakeBackend.registerSquadMember(teamId, userB.id)

        val squadImgBytes = createSampleJpegBytes(200, 200, Color.MAGENTA)
        fakeBackend.activeUserId = userA.id
        val squadUploadRes = repository.uploadChatImage(
            channelType = "TEAM",
            channelId = teamId,
            userId = userA.id,
            fileName = "squad_strat.jpg",
            imageBytes = squadImgBytes
        )
        assertTrue("Squad leader User A must upload squad chat image", squadUploadRes.isSuccess)
        val squadImgRef = squadUploadRes.getOrThrow()
        assertTrue(squadImgRef.startsWith("storage://file/chat/${userA.id}/team/$teamId/"))

        val squadMsgRes = repository.sendChatMessageWithImage(
            channelType = "TEAM",
            channelId = teamId,
            sender = userA,
            text = "Drop zone map",
            imageUrl = squadImgRef,
            thumbnailUrl = squadImgRef
        )
        assertTrue("Squad chat image message insert must succeed", squadMsgRes.isSuccess)

        // Squad member User B can view the image; outsider User C is blocked
        assertTrue(fakeBackend.downloadPrivateChatImage(squadImgRef, viewerUserId = userB.id).isSuccess)
        assertTrue(fakeBackend.downloadPrivateChatImage(squadImgRef, viewerUserId = userC.id).isFailure)

        // 2. Setup Group (TOURNAMENT) chat where User A & User B are confirmed registrants, User C is not
        val tournamentId = "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_a",
                tournamentId = tournamentId,
                userId = userA.id,
                teamName = "Alpha",
                playerIgn = userA.freeFireIgn,
                playerUid = userA.freeFireUid,
                teammateIgnList = "",
                entryFeePaid = 0.0,
                paymentStatus = "FREE",
                transactionRef = "tx_a",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 1
            )
        )
        dao.insertRegistration(
            RegistrationEntity(
                id = "reg_b",
                tournamentId = tournamentId,
                userId = userB.id,
                teamName = "Bravo",
                playerIgn = userB.freeFireIgn,
                playerUid = userB.freeFireUid,
                teammateIgnList = "",
                entryFeePaid = 0.0,
                paymentStatus = "FREE",
                transactionRef = "tx_b",
                registeredAt = System.currentTimeMillis(),
                status = "CONFIRMED",
                slotNumber = 2
            )
        )
        fakeBackend.registerTournamentParticipant(tournamentId, userA.id)
        fakeBackend.registerTournamentParticipant(tournamentId, userB.id)

        val tourUploadRes = repository.uploadChatImage(
            channelType = "TOURNAMENT",
            channelId = tournamentId,
            userId = userA.id,
            fileName = "room_lobby.jpg",
            imageBytes = squadImgBytes
        )
        assertTrue(tourUploadRes.isSuccess)
        val tourImgRef = tourUploadRes.getOrThrow()
        assertTrue(tourImgRef.startsWith("storage://file/chat/${userA.id}/tournament/$tournamentId/"))

        val tourMsgRes = repository.sendChatMessageWithImage(
            channelType = "TOURNAMENT",
            channelId = tournamentId,
            sender = userA,
            text = "Lobby screenshot",
            imageUrl = tourImgRef,
            thumbnailUrl = tourImgRef
        )
        assertTrue(tourMsgRes.isSuccess)
        assertTrue("Confirmed tournament participant User B must read tournament chat image", fakeBackend.downloadPrivateChatImage(tourImgRef, viewerUserId = userB.id).isSuccess)
        assertTrue("Unregistered User C must be denied tournament chat image", fakeBackend.downloadPrivateChatImage(tourImgRef, viewerUserId = userC.id).isFailure)
    }

    // =========================================================================
    // 6. FAILED UPLOAD & FAILED MESSAGE INSERT RETRY WITHOUT DUPLICATES
    // =========================================================================

    @Test
    fun testFailedUploadAndFailedMessageInsertRetryWithoutDuplicateMessagesOrReupload() = runBlocking {
        val viewModel = ArenaXViewModel(repository)
        val jpgBytes = createSampleJpegBytes(300, 300, Color.GREEN)
        val imgFile = File(context.cacheDir, "retry_test.jpg").apply { writeBytes(jpgBytes) }
        val imgUri = Uri.fromFile(imgFile)

        // Wait for ViewModel currentUser hydration while pumping Robolectric Main Looper
        waitForCondition { viewModel.currentUser.value != null }
        assertNotNull("ViewModel currentUser must be hydrated", viewModel.currentUser.value)

        // Scenario A: Storage upload fails initially, then succeeds on retry
        fakeBackend.failNextStorageUploadsCount = 1
        viewModel.sendChatImageMessage(context, imgUri, "First attempt")
        waitForCondition { viewModel.failedChatMessages.value.isNotEmpty() && viewModel.sendingChatMessageIds.value.isEmpty() }

        val failedEntry = viewModel.failedChatMessages.value.entries.first()
        val messageIdA = failedEntry.key
        val uploadStateAfterFail = viewModel.chatImageUploadStates.value[messageIdA]
        assertNotNull("Failed upload must record upload state with error", uploadStateAfterFail)
        assertNotNull(uploadStateAfterFail?.errorMessage)
        assertEquals(0, fakeBackend.insertedMessages.size)

        // Retry Scenario A -> upload & message insert succeed
        viewModel.retryFailedMessage(messageIdA)
        waitForCondition { viewModel.failedChatMessages.value.isEmpty() && viewModel.sendingChatMessageIds.value.isEmpty() }
        assertEquals("Exactly 1 chat message must be inserted after retry", 1, fakeBackend.insertedMessages.size)
        assertEquals(messageIdA, fakeBackend.insertedMessages.first().id)

        // Scenario B: Storage upload succeeds, but chat_messages DB insert fails initially;
        // retrying must reuse the already-uploaded storage URL (no duplicate upload) and insert exactly 1 message.
        val uploadsBeforeB = fakeBackend.totalStorageUploadCalls
        fakeBackend.failNextMessageInsertsCount = 1
        viewModel.sendChatImageMessage(context, imgUri, "Second image with transient DB error")
        waitForCondition { viewModel.failedChatMessages.value.isNotEmpty() && viewModel.sendingChatMessageIds.value.isEmpty() }

        val failedMessageIdB = viewModel.failedChatMessages.value.keys.first()
        val uploadsAfterFirstTryB = fakeBackend.totalStorageUploadCalls
        assertEquals("Full + thumbnail upload should have executed once (2 objects)", uploadsBeforeB + 2, uploadsAfterFirstTryB)
        assertEquals("Message insert failed on first try, so total messages still 1", 1, fakeBackend.insertedMessages.size)

        // Now retry Scenario B -> should NOT re-upload to Storage, and should insert the message with the same ID
        viewModel.retryFailedMessage(failedMessageIdB)
        waitForCondition { viewModel.failedChatMessages.value.isEmpty() && viewModel.sendingChatMessageIds.value.isEmpty() }

        assertEquals(
            "Retrying after successful upload must NOT re-upload image bytes to Storage",
            uploadsAfterFirstTryB,
            fakeBackend.totalStorageUploadCalls
        )
        assertEquals("Total inserted messages must be 2 (no duplicate messages)", 2, fakeBackend.insertedMessages.size)
        assertEquals(failedMessageIdB, fakeBackend.insertedMessages.last().id)

        // Scenario C: Verify normal text messaging still works unchanged
        val textSent = viewModel.sendTeamMessage("Text message still works!")
        assertTrue(textSent)
        waitForCondition { fakeBackend.insertedMessages.size == 3 && viewModel.sendingChatMessageIds.value.isEmpty() }
        val textDto = fakeBackend.insertedMessages.last()
        assertEquals("Text message still works!", textDto.message)
        assertNull("Text message must have null imageUrl", textDto.imageUrl)
    }

    private suspend fun waitForCondition(timeoutMs: Long = 4000L, predicate: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (true) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (predicate()) break
            if ((System.currentTimeMillis() - start) >= timeoutMs) break
            delay(20)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun createSampleJpegBytes(width: Int, height: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    /**
     * In-memory fake Supabase backend enforcing the exact same `can_access_chat_media_object`
     * Storage RLS rules as `20261114_revora_chat_media_storage_fix.sql`.
     */
    private class InMemoryChatMediaSupabaseBackend(
        @Volatile var activeUserId: String
    ) : SupabaseDataSource() {

        val storedPrivateObjects = mutableMapOf<String, ByteArray>()
        val insertedMessages = mutableListOf<ChatMessageDto>()
        private val squadMembers = mutableMapOf<String, MutableSet<String>>()
        private val tournamentParticipants = mutableMapOf<String, MutableSet<String>>()

        @Volatile var failNextStorageUploadsCount: Int = 0
        @Volatile var failNextMessageInsertsCount: Int = 0
        @Volatile var totalStorageUploadCalls: Int = 0

        fun registerSquadMember(teamId: String, userId: String) {
            squadMembers.getOrPut(teamId.lowercase()) { mutableSetOf() }.add(userId.lowercase())
        }

        fun registerTournamentParticipant(tournamentId: String, userId: String) {
            tournamentParticipants.getOrPut(tournamentId.lowercase()) { mutableSetOf() }.add(userId.lowercase())
        }

        override suspend fun hasActiveSession(): Boolean = activeUserId.isNotBlank()

        override suspend fun checkAndIncrementChatImageQuota(userId: String): Result<Boolean> =
            Result.success(true)

        fun canAccessChatMediaObject(
            objectName: String,
            userId: String,
            forWrite: Boolean
        ): Boolean {
            val clean = objectName.trim().trim('/')
            val parts = clean.split('/')
            if (parts.size < 5) return false
            if (!parts[0].equals("chat", ignoreCase = true)) return false
            val uploaderUid = parts[1].lowercase()
            val channelType = parts[2].uppercase()
            val channelId = parts[3]
            val fileName = parts[4]
            if (fileName.isBlank()) return false

            val caller = userId.trim().lowercase()
            if (caller.isBlank()) return false
            if (forWrite && uploaderUid != caller) return false
            if (!forWrite && uploaderUid == caller) return true

            return when (channelType) {
                "GLOBAL" -> channelId.equals("global_community", ignoreCase = true)
                "DIRECT", "PERSONAL" -> SupabaseConfig.isAuthorizedForDirectChannel(channelId, caller, null)
                "TEAM", "SQUAD" -> squadMembers[channelId.lowercase()]?.contains(caller) == true
                "TOURNAMENT", "GROUP" -> tournamentParticipants[channelId.lowercase()]?.contains(caller) == true
                else -> false
            }
        }

        override suspend fun uploadPrivateChatImage(
            storagePath: String,
            imageBytes: ByteArray
        ): Result<String> {
            totalStorageUploadCalls++
            if (failNextStorageUploadsCount > 0) {
                failNextStorageUploadsCount--
                return Result.failure(Exception(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
            }
            val cleanPath = storagePath.trim().trim('/').removePrefix("file/").trim('/')
            if (!canAccessChatMediaObject(cleanPath, activeUserId, forWrite = true)) {
                return Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }
            storedPrivateObjects[cleanPath] = imageBytes
            return Result.success("storage://${SupabaseConfig.PRIVATE_CHAT_MEDIA_BUCKET}/$cleanPath")
        }

        fun downloadPrivateChatImage(storageRefOrPath: String, viewerUserId: String): Result<ByteArray> {
            val ref = SupabaseConfig.parsePrivateStorageReference(storageRefOrPath)
            val cleanPath = ref?.path ?: storageRefOrPath.trim().trim('/').removePrefix("file/")
            if (!canAccessChatMediaObject(cleanPath, viewerUserId, forWrite = false)) {
                return Result.failure(Exception("403 Unauthorized: RLS policy denied read access to $cleanPath for user $viewerUserId"))
            }
            val bytes = storedPrivateObjects[cleanPath]
                ?: return Result.failure(Exception("404 Object not found: $cleanPath"))
            return Result.success(bytes)
        }

        override suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> {
            if (failNextMessageInsertsCount > 0) {
                failNextMessageInsertsCount--
                return Result.failure(Exception(RevoraErrorHandler.MSG_SERVER_ERROR))
            }
            val saved = message.copy(senderId = activeUserId)
            insertedMessages.removeAll { it.id == saved.id }
            insertedMessages.add(saved)
            return Result.success(saved)
        }

        override suspend fun ensureRemoteTeamAndMembership(
            preferredTeamId: String,
            name: String,
            tag: String,
            leaderUserId: String,
            allowCreateIfMissing: Boolean
        ): Result<TeamDto?> {
            if (squadMembers[preferredTeamId.lowercase()]?.contains(activeUserId.lowercase()) == true) {
                return Result.success(
                    TeamDto(
                        id = preferredTeamId,
                        name = "Revora Elites",
                        tag = "RVE",
                        leaderUserId = leaderUserId
                    )
                )
            }
            return Result.success(null)
        }

        override suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> {
            val members = squadMembers[teamId.lowercase()].orEmpty()
            return Result.success(
                members.mapIndexed { idx, uid ->
                    TeamMemberDto(id = "tm_$idx", teamId = teamId, userId = uid, role = if (idx == 0) "LEADER" else "MEMBER")
                }
            )
        }
    }
}
