package com.example.data.remote.supabase

import android.util.Log
import com.example.data.remote.SupabaseClientProvider
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.RefundRequestDto
import com.example.data.remote.dto.RegistrationDto
import com.example.data.remote.dto.SupportTicketDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.TournamentResultDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.dto.WalletAccountDto
import com.example.data.remote.dto.WalletDepositDto
import com.example.data.remote.dto.WalletLedgerDto
import com.example.data.remote.dto.WalletSettingsDto
import com.example.data.remote.dto.WalletWithdrawalDto
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

import android.content.Intent
import com.example.data.remote.SupabaseConfig
import com.example.util.TournamentUtils
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.parseSessionFromFragment
import io.github.jan.supabase.exceptions.RestException
import java.net.URLDecoder
import java.util.Locale

sealed class AuthResult {
    data class Authenticated(val user: UserDto) : AuthResult()
    data class ConfirmationEmailSent(val email: String, val message: String) : AuthResult()
    data class Error(val message: String, val cause: Throwable? = null) : AuthResult()
}

fun maskEmail(email: String): String {
    val trimmed = email.trim()
    val at = trimmed.indexOf('@')
    if (at <= 1) return "***@***"
    val name = trimmed.substring(0, at)
    val domain = trimmed.substring(at)
    return "${name.first()}***${name.last()}$domain"
}

fun parseAuthErrorMessage(e: Throwable): String {
    if (e is RestException) {
        val error = e.error.lowercase().trim()
        val desc = (e.description ?: "").lowercase().trim()
        when {
            error == "invalid_grant" || "invalid login credentials" in desc || "invalid_credentials" in error ->
                return "Invalid email or password. If you don't have an account yet, please tap 'CREATE ACCOUNT' above."
            error == "email_not_confirmed" || "email not confirmed" in desc ->
                return "Your email has not been verified yet. Please check your email inbox and click the confirmation link before logging in."
            error == "user_already_exists" || "already registered" in desc || "already exists" in desc ->
                return "An account with this email address already exists. Please switch to 'LOG IN'."
            error == "weak_password" || "weak_password" in desc || "password should be" in desc || "password should contain" in desc || "password is too short" in desc ->
                return "Password must be at least 6 characters and include at least one uppercase letter (A-Z), one lowercase letter (a-z), and one number (0-9)."
            "rate_limit" in error || "rate limit" in desc || "over_email_send_rate_limit" in error ->
                return "Too many requests. Please wait a moment before trying again."
            "signup_disabled" in error ->
                return "User registration is currently disabled by the server administrator."
            ("invalid" in error && "email" in error) || ("email" in desc && "invalid" in desc) ->
                return "Please enter a valid email address."
            !e.description.isNullOrBlank() ->
                return e.description!!
            e.error.isNotBlank() ->
                return e.error.replace('_', ' ')
        }
    }
    val raw = e.message.orEmpty()
    val lower = raw.lowercase()
    return when {
        "invalid_grant" in lower || "invalid login credentials" in lower || "invalid_credentials" in lower ->
            "Invalid email or password. If you don't have an account yet, please tap 'CREATE ACCOUNT' above."
        "email not confirmed" in lower || "email_not_confirmed" in lower ->
            "Your email has not been verified yet. Please check your email inbox and click the confirmation link before logging in."
        "user already registered" in lower || "user_already_exists" in lower || "already registered" in lower ->
            "An account with this email address already exists. Please switch to 'LOG IN'."
        "password should be at least" in lower || "password should contain" in lower || "password is too short" in lower || "weak_password" in lower ->
            "Password must be at least 6 characters and include at least one uppercase letter (A-Z), one lowercase letter (a-z), and one number (0-9)."
        "rate limit" in lower || "over_email_send_rate_limit" in lower ->
            "Too many requests sent. Please wait a few minutes before trying again."
        "unable to resolve host" in lower || "connectexception" in lower || "failed to connect" in lower || "timeout" in lower || "unknownhostexception" in lower ->
            "Network connection error. Please check your internet connection."
        else -> "Authentication failed. Please check your credentials and try again."
    }
}

fun parsePostgrestErrorMessage(e: Throwable): String {
    val raw = e.message.orEmpty()
    if (e is RestException) {
        val desc = e.description?.trim().orEmpty()
        if (desc.isNotBlank()) {
            if ("invalid input syntax for type uuid" in desc) {
                return "Invalid tournament format. Please refresh the tournament list."
            }
            return desc
        }
        val err = e.error.trim()
        if (err.isNotBlank()) return err.replace('_', ' ')
    }
    if ("invalid input syntax for type uuid" in raw) {
        return "Invalid tournament format. Please refresh the tournament list."
    }
    return if (raw.isNotBlank()) raw else "Operation failed. Please try again."
}

open class SupabaseDataSource {

    private val client = SupabaseClientProvider.client
    private val tag = "ArenaX_Auth"

    // ========================================================================
    // AUTHENTICATION
    // ========================================================================

    suspend fun signUp(
        email: String,
        pass: String,
        fullName: String,
        username: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String = ""
    ): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val masked = maskEmail(cleanEmail)
        Log.d(tag, "Signup requested for email: $masked")

        if (cleanEmail.isBlank() || pass.isBlank()) {
            return@withContext AuthResult.Error("Email and password are required.")
        }
        val hasMinLength = pass.length >= 6
        val hasUpperCase = pass.any { it.isUpperCase() }
        val hasLowerCase = pass.any { it.isLowerCase() }
        val hasDigit = pass.any { it.isDigit() }
        if (!hasMinLength || !hasUpperCase || !hasLowerCase || !hasDigit) {
            return@withContext AuthResult.Error(
                "Password must be at least 6 characters and include at least one uppercase letter (A-Z), one lowercase letter (a-z), and one number (0-9)."
            )
        }
        if (ign.isBlank() || uid.isBlank()) {
            return@withContext AuthResult.Error("Free Fire IGN and UID are required.")
        }

        if (!SupabaseConfig.isLiveConfigured) {
            Log.w(tag, "Supabase credentials are not configured in BuildConfig")
            return@withContext AuthResult.Error(
                "Supabase backend credentials are not configured. Please check SUPABASE_URL and SUPABASE_ANON_KEY in project secrets."
            )
        }

        try {
            Log.d(tag, "Starting Supabase Auth signUpWith request for $masked")
            val userInfo = client.auth.signUpWith(
                provider = Email,
                redirectUrl = SupabaseConfig.AUTH_REDIRECT_URL
            ) {
                this.email = cleanEmail
                this.password = pass
                this.data = buildJsonObject {
                    put("full_name", fullName.trim().ifBlank { "Revora Player" })
                    put("username", username.trim().ifBlank { cleanEmail.substringBefore('@') })
                    put("free_fire_ign", ign.trim())
                    put("free_fire_uid", uid.trim())
                    put("preferred_mode", mode.trim())
                    put("team_name", teamName.trim())
                    put("mobile_number", mobileNumber.trim())
                }
            }
            val createdUserId = userInfo?.id ?: client.auth.currentUserOrNull()?.id ?: UUID.randomUUID().toString()
            Log.d(tag, "Supabase Auth signUpWith succeeded. User ID: $createdUserId")

            // Check if identities is empty (Supabase returns empty identities when email already registered and enumeration protection is active)
            if (userInfo?.identities?.isEmpty() == true) {
                Log.w(tag, "Signup returned empty identities: email already registered")
                return@withContext AuthResult.Error(
                    "An account with this email address already exists. Please tap 'LOG IN' above."
                )
            }

            // Check if active session was established (e.g. email confirmation disabled or auto-confirmed)
            val session = client.auth.currentSessionOrNull()
            if (session != null) {
                Log.d(tag, "Active session detected immediately after signup")
                val profile = getUserProfile(createdUserId) ?: UserDto(
                    id = createdUserId,
                    email = cleanEmail,
                    fullName = fullName.trim().ifBlank { "Revora Player" },
                    username = username.trim().ifBlank { cleanEmail.substringBefore('@') },
                    freeFireIgn = ign.trim(),
                    freeFireUid = uid.trim(),
                    preferredMode = mode.trim(),
                    teamName = teamName.trim(),
                    mobileNumber = mobileNumber.trim(),
                    role = "PLAYER"
                )
                AuthResult.Authenticated(profile)
            } else {
                Log.d(tag, "No active session detected - confirmation email required")
                AuthResult.ConfirmationEmailSent(
                    email = cleanEmail,
                    message = "Account created! A verification link has been sent to $cleanEmail. Please verify your email, then log in."
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Supabase Auth signup failed: ${e.message}", e)
            AuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    suspend fun signIn(email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val masked = maskEmail(cleanEmail)
        Log.d(tag, "Login requested for email: $masked")

        if (cleanEmail.isBlank() || pass.isBlank()) {
            return@withContext AuthResult.Error("Email and password are required.")
        }

        if (!SupabaseConfig.isLiveConfigured) {
            Log.w(tag, "Supabase credentials are not configured in BuildConfig")
            return@withContext AuthResult.Error(
                "Supabase backend credentials are not configured. Please check SUPABASE_URL and SUPABASE_ANON_KEY in project secrets."
            )
        }

        try {
            Log.d(tag, "Starting Supabase Auth signInWith request for $masked")
            client.auth.signInWith(Email) {
                this.email = cleanEmail
                this.password = pass
            }
            val authUser = client.auth.currentUserOrNull()
            val session = client.auth.currentSessionOrNull()
            if (authUser != null && session != null) {
                Log.d(tag, "Supabase Auth login succeeded for user ID: ${authUser.id}")
                val profile = getUserProfile(authUser.id) ?: UserDto(
                    id = authUser.id,
                    email = authUser.email ?: cleanEmail,
                    fullName = authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull ?: "",
                    username = authUser.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull ?: (authUser.email ?: cleanEmail).substringBefore('@'),
                    freeFireIgn = authUser.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull ?: "",
                    freeFireUid = authUser.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull ?: "",
                    preferredMode = authUser.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull ?: "SQUAD",
                    teamName = authUser.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull ?: "",
                    mobileNumber = authUser.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull ?: "",
                    role = "PLAYER"
                )
                AuthResult.Authenticated(profile)
            } else {
                Log.w(tag, "Supabase Auth login completed but session is missing")
                AuthResult.Error("Login completed but no session was established. If email confirmation is required, please verify your email first.")
            }
        } catch (e: Exception) {
            Log.e(tag, "Supabase Auth login failed: ${e.message}", e)
            AuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        try {
            Log.d(tag, "Signout requested")
            client.auth.signOut()
            Log.d(tag, "Signout completed")
        } catch (e: Exception) {
            Log.w(tag, "Signout warning: ${e.message}")
        }
    }

    fun getCurrentUserId(): String? {
        return client.auth.currentUserOrNull()?.id
    }

    open suspend fun hasActiveSession(): Boolean = withContext(Dispatchers.IO) {
        try {
            client.auth.awaitInitialization()
            client.auth.currentSessionOrNull() != null
        } catch (_: Exception) {
            client.auth.currentSessionOrNull() != null
        }
    }

    open suspend fun restoreSession(): UserDto? = withContext(Dispatchers.IO) {
        try {
            Log.d(tag, "Checking for existing session to restore...")
            client.auth.awaitInitialization()
            val session = client.auth.currentSessionOrNull()
            val user = client.auth.currentUserOrNull()
            if (session != null && user != null) {
                Log.d(tag, "Existing session detected for user ID: ${user.id}")
                getUserProfile(user.id) ?: UserDto(
                    id = user.id,
                    email = user.email ?: "",
                    fullName = user.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull ?: "",
                    username = user.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull ?: (user.email ?: "").substringBefore('@'),
                    freeFireIgn = user.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull ?: "",
                    freeFireUid = user.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull ?: "",
                    preferredMode = user.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull ?: "SQUAD",
                    teamName = user.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull ?: "",
                    mobileNumber = user.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull ?: "",
                    role = "PLAYER"
                )
            } else {
                Log.d(tag, "No active session detected during restore")
                null
            }
        } catch (e: Exception) {
            Log.w(tag, "Restore session error: ${e.message}")
            null
        }
    }

    fun isAuthCallbackIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        return uri.scheme == SupabaseConfig.AUTH_REDIRECT_SCHEME &&
                uri.host == SupabaseConfig.AUTH_REDIRECT_HOST
    }

    suspend fun handleAuthDeepLink(intent: Intent): AuthResult = withContext(Dispatchers.IO) {
        val uri = intent.data ?: return@withContext AuthResult.Error("Invalid confirmation link.")
        if (uri.scheme != SupabaseConfig.AUTH_REDIRECT_SCHEME || uri.host != SupabaseConfig.AUTH_REDIRECT_HOST) {
            return@withContext AuthResult.Error("Unrecognized callback URL.")
        }

        try {
            client.auth.awaitInitialization()

            val fragmentParams = parseUrlEncodedMap(uri.encodedFragment)
            val errorParam = uri.getQueryParameter("error") ?: fragmentParams["error"]
            val errorDescription = uri.getQueryParameter("error_description") ?: fragmentParams["error_description"]
            val errorCode = uri.getQueryParameter("error_code") ?: fragmentParams["error_code"]

            if (!errorParam.isNullOrBlank() || !errorDescription.isNullOrBlank()) {
                val cleanDesc = errorDescription?.replace('+', ' ')?.trim().orEmpty()
                val msg = when {
                    errorCode == "otp_expired" || "expired" in cleanDesc.lowercase() ->
                        "Verification link has expired. Please sign in or request a new confirmation email."
                    cleanDesc.isNotBlank() -> cleanDesc
                    else -> "Email verification failed ($errorParam)."
                }
                Log.w(tag, "Auth callback contained error: code=$errorCode, desc=$cleanDesc")
                return@withContext AuthResult.Error(msg)
            }

            val code = uri.getQueryParameter("code")
            val tokenHash = uri.getQueryParameter("token_hash")
            val otpTypeStr = uri.getQueryParameter("type")
            val fragment = uri.fragment

            when {
                !code.isNullOrBlank() -> {
                    Log.d(tag, "Exchanging PKCE auth code from callback URI")
                    client.auth.exchangeCodeForSession(code)
                }
                !tokenHash.isNullOrBlank() -> {
                    val emailOtpType = when (otpTypeStr?.lowercase(Locale.ROOT)) {
                        "magiclink" -> OtpType.Email.MAGIC_LINK
                        "recovery" -> OtpType.Email.RECOVERY
                        "invite" -> OtpType.Email.INVITE
                        "email_change" -> OtpType.Email.EMAIL_CHANGE
                        "email" -> OtpType.Email.EMAIL
                        else -> OtpType.Email.SIGNUP
                    }
                    Log.d(tag, "Verifying email OTP token_hash (type=$emailOtpType) from callback URI")
                    client.auth.verifyEmailOtp(type = emailOtpType, tokenHash = tokenHash)
                }
                !fragment.isNullOrBlank() && "access_token=" in fragment -> {
                    Log.d(tag, "Importing session from callback URI fragment")
                    val parsedSession = client.auth.parseSessionFromFragment(fragment)
                    client.auth.importSession(parsedSession)
                }
                else -> {
                    Log.w(tag, "Callback URI missing recognizable auth credentials")
                    return@withContext AuthResult.Error(
                        "Email confirmation link did not include session credentials. Please log in with your email and password."
                    )
                }
            }

            val session = client.auth.currentSessionOrNull()
            val authUser = client.auth.currentUserOrNull() ?: session?.user
            if (session != null && authUser != null) {
                Log.d(tag, "Email confirmation callback established active session for user ID: ${authUser.id}")
                val profile = getUserProfile(authUser.id) ?: UserDto(
                    id = authUser.id,
                    email = authUser.email ?: "",
                    fullName = authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull ?: "",
                    username = authUser.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull
                        ?: (authUser.email ?: "").substringBefore('@'),
                    freeFireIgn = authUser.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull ?: "",
                    freeFireUid = authUser.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull ?: "",
                    preferredMode = authUser.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull ?: "SQUAD",
                    teamName = authUser.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull ?: "",
                    mobileNumber = authUser.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull ?: "",
                    role = "PLAYER"
                )
                AuthResult.Authenticated(profile)
            } else {
                Log.w(tag, "Auth callback processed but no active session is present")
                AuthResult.Error(
                    "Email verified, but no active session was established. Please log in with your email and password."
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to process auth callback deep link: ${e.message}", e)
            AuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    private fun parseUrlEncodedMap(encoded: String?): Map<String, String> {
        if (encoded.isNullOrBlank()) return emptyMap()
        return encoded.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                k to v
            }
        }.toMap()
    }

    // ========================================================================
    // USER PROFILES
    // ========================================================================

    suspend fun getUserProfile(userId: String): UserDto? = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext null
        }
        try {
            client.from("users")
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeSingleOrNull<UserDto>()
        } catch (e: Exception) {
            Log.e(tag, "Error fetching user profile for $userId: ${e.message}")
            null
        }
    }

    suspend fun fetchUsersByIds(userIds: Collection<String>): Result<Map<String, UserDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        val cleanIds = userIds.map { it.trim() }.filter { TournamentUtils.isValidUuid(it) }.distinct()
        if (cleanIds.isEmpty()) {
            return@withContext Result.success(emptyMap())
        }
        try {
            val users = client.from("users")
                .select {
                    filter {
                        isIn("id", cleanIds)
                    }
                }
                .decodeList<UserDto>()
            Result.success(users.associateBy { it.id })
        } catch (e: Exception) {
            Log.w(tag, "Error fetching users by IDs from users table, falling back to public_player_profiles: ${e.message}")
            fetchPublicPlayerProfilesByIds(cleanIds)
        }
    }

    suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        val cleanIds = userIds.map { it.trim() }.filter { TournamentUtils.isValidUuid(it) }.distinct()
        if (cleanIds.isEmpty()) {
            return@withContext Result.success(emptyMap())
        }
        try {
            val profiles = client.from("public_player_profiles")
                .select {
                    filter {
                        isIn("id", cleanIds)
                    }
                }
                .decodeList<UserDto>()
            Result.success(profiles.associateBy { it.id })
        } catch (e: Exception) {
            Log.w(tag, "Error fetching public player profiles by IDs: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun updateUserProfile(
        userId: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val updates = buildJsonObject {
                put("free_fire_ign", ign)
                put("free_fire_uid", uid)
                put("preferred_mode", mode)
                put("team_name", teamName)
            }
            client.from("users")
                .update(updates) {
                    filter {
                        eq("id", userId)
                    }
                }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(tag, "Error updating user profile: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ========================================================================
    // TOURNAMENTS & MATCHES
    // ========================================================================

    private val publicTournamentColumns = Columns.list(
        "id",
        "title",
        "game_mode",
        "map",
        "match_type",
        "entry_fee_ac",
        "prize_pool_ac",
        "per_kill_ac",
        "max_slots",
        "registered_slots",
        "status",
        "start_time",
        "room_released",
        "rules",
        "banner_url",
        "reward_notes",
        "created_at",
        "updated_at"
    )

    private val publicMatchColumns = Columns.list(
        "id",
        "tournament_id",
        "match_number",
        "map_name",
        "status",
        "start_time",
        "created_at"
    )

    open suspend fun fetchTournamentsResult(): Result<List<TournamentDto>> = withContext(Dispatchers.IO) {
        try {
            val list = try {
                client.from("tournaments")
                    .select(columns = publicTournamentColumns) {
                        order("start_time", Order.ASCENDING)
                    }
                    .decodeList<TournamentDto>()
            } catch (_: Exception) {
                client.from("tournaments")
                    .select {
                        order("start_time", Order.ASCENDING)
                    }
                    .decodeList<TournamentDto>()
            }
            Result.success(list.map { it.copy(roomId = "", roomPassword = "") })
        } catch (e: Exception) {
            Log.e(tag, "Error fetching tournaments: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getTournaments(): List<TournamentDto> =
        fetchTournamentsResult().getOrDefault(emptyList())

    open suspend fun getTournament(id: String): TournamentDto? = withContext(Dispatchers.IO) {
        try {
            val dto = try {
                client.from("tournaments")
                    .select(columns = publicTournamentColumns) {
                        filter {
                            eq("id", id)
                        }
                    }
                    .decodeSingleOrNull<TournamentDto>()
            } catch (_: Exception) {
                client.from("tournaments")
                    .select {
                        filter {
                            eq("id", id)
                        }
                    }
                    .decodeSingleOrNull<TournamentDto>()
            }
            dto?.copy(roomId = "", roomPassword = "")
        } catch (e: Exception) {
            Log.e(tag, "Error fetching tournament $id: ${e.message}")
            null
        }
    }

    suspend fun createTournament(
        tournament: TournamentDto,
        matches: List<TournamentMatchDto>
    ): Result<TournamentDto> = withContext(Dispatchers.IO) {
        try {
            client.from("tournaments").insert(tournament)
            if (matches.isNotEmpty()) {
                client.from("tournament_matches").insert(matches)
            }
            Result.success(tournament)
        } catch (e: Exception) {
            Log.e(tag, "Error creating tournament: ${e.message}", e)
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun updateTournament(tournament: TournamentDto): Result<TournamentDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update tournament."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournament.id)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID: $resolvedTourId"))
            }
            val updates = buildJsonObject {
                put("title", tournament.title)
                put("game_mode", tournament.gameMode)
                put("map", tournament.map)
                put("match_type", tournament.matchType)
                put("entry_fee_ac", tournament.entryFeeAc)
                put("prize_pool_ac", tournament.prizePoolAc)
                put("per_kill_ac", tournament.perKillAc)
                put("max_slots", tournament.maxSlots)
                put("registered_slots", tournament.registeredSlots)
                put("status", tournament.status)
                put("start_time", tournament.startTime)
                put("room_id", tournament.roomId ?: "")
                put("room_password", tournament.roomPassword ?: "")
                put("room_released", tournament.roomReleased)
                put("rules", tournament.rules ?: "")
                put("banner_url", tournament.bannerUrl ?: "")
                put("reward_notes", tournament.rewardNotes ?: "")
            }
            val updatedRows = client.from("tournaments")
                .update(updates) {
                    select()
                    filter { eq("id", resolvedTourId) }
                }
                .decodeList<TournamentDto>()

            val updatedDto = updatedRows.firstOrNull { it.id == resolvedTourId }
                ?: return@withContext Result.failure(
                    Exception("Tournament update was rejected or tournament not found on server.")
                )
            Result.success(updatedDto)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating tournament ${tournament.id}: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun updateTournamentStatus(tournamentId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update tournament status."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID: $resolvedTourId"))
            }
            val updatedRows = client.from("tournaments")
                .update(buildJsonObject { put("status", status) }) {
                    select()
                    filter { eq("id", resolvedTourId) }
                }
                .decodeList<TournamentDto>()

            if (updatedRows.none { it.id == resolvedTourId }) {
                return@withContext Result.failure(
                    Exception("Tournament status update was rejected or tournament not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating tournament status: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_reason", reason.trim().ifBlank { "Cancelled by tournament organizer" })
            }
            val res = client.postgrest.rpc("cancel_tournament", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Tournament cancellation failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.w(tag, "cancel_tournament RPC rejected or not deployed: ${e.message}")
            if (e.message?.contains("not found", ignoreCase = true) == true ||
                e.message?.contains("function", ignoreCase = true) == true
            ) {
                // Fallback direct table update if RPC hasn't been executed on Supabase yet
                try {
                    val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
                    val updatedRows = client.from("tournaments").update(buildJsonObject {
                        put("status", "CANCELLED")
                        put("reward_notes", reason.trim().ifBlank { "Cancelled by organizer" })
                    }) {
                        select()
                        filter { eq("id", resolvedTourId) }
                    }.decodeList<TournamentDto>()

                    if (updatedRows.none { it.id == resolvedTourId }) {
                        return@withContext Result.failure(
                            Exception("Tournament cancellation was rejected or tournament not found on server.")
                        )
                    }
                    Result.success(buildJsonObject {
                        put("success", true)
                        put("status", "CANCELLED")
                        put("message", "Tournament status updated to CANCELLED")
                    })
                } catch (fallbackEx: Exception) {
                    Result.failure(fallbackEx)
                }
            } else {
                Result.failure(Exception(userMsg, e))
            }
        }
    }

    open suspend fun cancelTournamentMatch(matchId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_match_id", matchId)
                put("p_reason", reason.trim().ifBlank { "Match cancelled by organizer" })
            }
            val res = client.postgrest.rpc("cancel_tournament_match", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Match cancellation failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.w(tag, "cancel_tournament_match RPC rejected or not deployed: ${e.message}")
            if (e.message?.contains("not found", ignoreCase = true) == true ||
                e.message?.contains("function", ignoreCase = true) == true
            ) {
                try {
                    val updatedRows = client.from("tournament_matches").update(buildJsonObject {
                        put("status", "ABANDONED")
                    }) {
                        select()
                        filter { eq("id", matchId) }
                    }.decodeList<TournamentMatchDto>()

                    if (updatedRows.none { it.id == matchId }) {
                        return@withContext Result.failure(
                            Exception("Match cancellation was rejected or match not found on server.")
                        )
                    }
                    Result.success(buildJsonObject {
                        put("success", true)
                        put("status", "ABANDONED")
                        put("message", "Match marked CANCELLED")
                    })
                } catch (fallbackEx: Exception) {
                    Result.failure(fallbackEx)
                }
            } else {
                Result.failure(Exception(userMsg, e))
            }
        }
    }

    open suspend fun publishRoomCredentials(tournamentId: String, roomId: String, pass: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to publish room credentials."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID: $resolvedTourId"))
            }
            val updates = buildJsonObject {
                put("room_id", roomId)
                put("room_password", pass)
                put("room_released", true)
            }
            val updatedRows = client.from("tournaments")
                .update(updates) {
                    select()
                    filter { eq("id", resolvedTourId) }
                }
                .decodeList<TournamentDto>()

            if (updatedRows.none { it.id == resolvedTourId }) {
                return@withContext Result.failure(
                    Exception("Publishing room credentials was rejected or tournament not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error publishing room credentials: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun fetchMatchesResult(tournamentId: String? = null): Result<List<TournamentMatchDto>> = withContext(Dispatchers.IO) {
        try {
            val resolvedId = tournamentId?.let { TournamentUtils.resolveTournamentId(it) }
            val list = try {
                client.from("tournament_matches")
                    .select(columns = publicMatchColumns) {
                        if (resolvedId != null) {
                            filter { eq("tournament_id", resolvedId) }
                        }
                        order("match_number", Order.ASCENDING)
                    }
                    .decodeList<TournamentMatchDto>()
            } catch (_: Exception) {
                client.from("tournament_matches")
                    .select {
                        if (resolvedId != null) {
                            filter { eq("tournament_id", resolvedId) }
                        }
                        order("match_number", Order.ASCENDING)
                    }
                    .decodeList<TournamentMatchDto>()
            }
            Result.success(list.map { it.copy(roomId = "", roomPassword = "") })
        } catch (e: Exception) {
            Log.e(tag, "Error fetching matches: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getMatches(tournamentId: String? = null): List<TournamentMatchDto> =
        fetchMatchesResult(tournamentId).getOrDefault(emptyList())

    open suspend fun addMatch(match: TournamentMatchDto): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to add match."))
        }
        try {
            val insertedRows = client.from("tournament_matches")
                .insert(match) {
                    select()
                }
                .decodeList<TournamentMatchDto>()
            if (insertedRows.isEmpty()) {
                return@withContext Result.failure(
                    Exception("Match creation was rejected by server permissions.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(tag, "Error adding match: ${e.message}", e)
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun updateMatch(match: TournamentMatchDto): Result<TournamentMatchDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update match."))
        }
        if (match.id.isBlank()) {
            return@withContext Result.failure(Exception("Match ID cannot be blank."))
        }
        try {
            val updates = buildJsonObject {
                put("tournament_id", TournamentUtils.resolveTournamentId(match.tournamentId))
                put("match_number", match.matchNumber)
                put("map_name", match.mapName)
                put("status", match.status)
                put("room_id", match.roomId)
                put("room_password", match.roomPassword)
                put("start_time", match.startTime)
            }
            val updatedRows = client.from("tournament_matches")
                .update(updates) {
                    select()
                    filter { eq("id", match.id) }
                }
                .decodeList<TournamentMatchDto>()

            val updatedDto = updatedRows.firstOrNull { it.id == match.id }
                ?: return@withContext Result.failure(
                    Exception("Match update was rejected or match not found on server.")
                )
            Result.success(updatedDto)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating match: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun updateMatchStatus(matchId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update match status."))
        }
        if (matchId.isBlank()) {
            return@withContext Result.failure(Exception("Match ID cannot be blank."))
        }
        try {
            val updatedRows = client.from("tournament_matches")
                .update(buildJsonObject { put("status", status) }) {
                    select()
                    filter { eq("id", matchId) }
                }
                .decodeList<TournamentMatchDto>()

            if (updatedRows.none { it.id == matchId }) {
                return@withContext Result.failure(
                    Exception("Match status update was rejected or match not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating match status: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun deleteMatch(matchId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to delete match."))
        }
        if (matchId.isBlank()) {
            return@withContext Result.failure(Exception("Match ID cannot be blank."))
        }
        try {
            val deletedRows = client.from("tournament_matches")
                .delete {
                    select()
                    filter { eq("id", matchId) }
                }
                .decodeList<TournamentMatchDto>()

            if (deletedRows.none { it.id == matchId }) {
                return@withContext Result.failure(
                    Exception("Match deletion was rejected or match not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error deleting match: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    // ========================================================================
    // REGISTRATIONS
    // ========================================================================

    open suspend fun fetchRegistrationsResult(
        tournamentId: String? = null,
        userId: String? = null
    ): Result<List<RegistrationDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val resolvedId = tournamentId?.let { TournamentUtils.resolveTournamentId(it) }
            val list = client.from("registrations")
                .select {
                    if (resolvedId != null) {
                        filter { eq("tournament_id", resolvedId) }
                    }
                    if (userId != null) {
                        filter { eq("user_id", userId) }
                    }
                    order("slot_number", Order.ASCENDING)
                }
                .decodeList<RegistrationDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching registrations: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getRegistrations(tournamentId: String? = null, userId: String? = null): List<RegistrationDto> =
        fetchRegistrationsResult(tournamentId, userId).getOrDefault(emptyList())

    // ========================================================================
    // TEAMS & MEMBERS
    // ========================================================================

    suspend fun fetchTeamsResult(): Result<List<TeamDto>> = withContext(Dispatchers.IO) {
        try {
            val list = client.from("teams")
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching teams: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getTeams(): List<TeamDto> =
        fetchTeamsResult().getOrDefault(emptyList())

    suspend fun fetchTeamsByLeaderResult(leaderUserId: String): Result<List<TeamDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("teams")
                .select {
                    filter { eq("leader_user_id", leaderUserId) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching teams by leader $leaderUserId: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchUserTeamMembershipsResult(userId: String): Result<List<TeamMemberDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("team_members")
                .select {
                    filter { eq("user_id", userId) }
                }
                .decodeList<TeamMemberDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching team memberships for user $userId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchTeamByIdResult(teamId: String): Result<TeamDto?> = withContext(Dispatchers.IO) {
        if (!TournamentUtils.isValidUuid(teamId)) {
            return@withContext Result.success(null)
        }
        try {
            val team = client.from("teams")
                .select {
                    filter { eq("id", teamId) }
                }
                .decodeSingleOrNull<TeamDto>()
            Result.success(team)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching team $teamId: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun ensureRemoteTeamAndMembership(
        preferredTeamId: String,
        name: String,
        tag: String,
        leaderUserId: String,
        allowCreateIfMissing: Boolean = false
    ): Result<TeamDto?> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id ?: leaderUserId
            val existingByLeader = client.from("teams")
                .select {
                    filter { eq("leader_user_id", authUid) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamDto>()

            val authoritativeTeam: TeamDto? = when {
                existingByLeader.isNotEmpty() -> existingByLeader.first()
                preferredTeamId.isNotBlank() && TournamentUtils.isValidUuid(preferredTeamId) -> {
                    // Check if user is an existing member of preferredTeamId on Supabase
                    val memberships = client.from("team_members")
                        .select {
                            filter {
                                eq("team_id", preferredTeamId)
                                eq("user_id", authUid)
                            }
                        }
                        .decodeList<TeamMemberDto>()
                    if (memberships.isNotEmpty()) {
                        client.from("teams")
                            .select {
                                filter { eq("id", preferredTeamId) }
                            }
                            .decodeSingleOrNull<TeamDto>()
                    } else if (allowCreateIfMissing) {
                        val newTeam = TeamDto(
                            id = preferredTeamId,
                            name = name.trim().ifBlank { "Revora Squad" },
                            tag = tag.trim().ifBlank { "RV" },
                            leaderUserId = authUid
                        )
                        val teamPayload = buildJsonObject {
                            put("id", newTeam.id)
                            put("name", newTeam.name)
                            put("tag", newTeam.tag)
                            put("leader_user_id", newTeam.leaderUserId)
                        }
                        client.from("teams").insert(teamPayload)
                        newTeam
                    } else {
                        null
                    }
                }
                allowCreateIfMissing -> {
                    val validId = UUID.randomUUID().toString()
                    val newTeam = TeamDto(
                        id = validId,
                        name = name.trim().ifBlank { "Revora Squad" },
                        tag = tag.trim().ifBlank { "RV" },
                        leaderUserId = authUid
                    )
                    val teamPayload = buildJsonObject {
                        put("id", newTeam.id)
                        put("name", newTeam.name)
                        put("tag", newTeam.tag)
                        put("leader_user_id", newTeam.leaderUserId)
                    }
                    client.from("teams").insert(teamPayload)
                    newTeam
                }
                else -> null
            }

            if (authoritativeTeam == null) {
                return@withContext Result.success(null)
            }

            // If user is the leader of this authoritative team, ensure leader row exists in public.team_members
            if (authoritativeTeam.leaderUserId == authUid) {
                val existingLeaderMembers = runCatching {
                    client.from("team_members")
                        .select {
                            filter {
                                eq("team_id", authoritativeTeam.id)
                                eq("user_id", authUid)
                            }
                        }
                        .decodeList<TeamMemberDto>()
                }.getOrDefault(emptyList())

                if (existingLeaderMembers.isEmpty()) {
                    val leaderMemberPayload = buildJsonObject {
                        put("id", UUID.randomUUID().toString())
                        put("team_id", authoritativeTeam.id)
                        put("user_id", authUid)
                        put("role", "LEADER")
                    }
                    runCatching {
                        client.from("team_members").insert(leaderMemberPayload)
                    }
                }
            }

            Result.success(authoritativeTeam)
        } catch (e: Exception) {
            Log.w(tag, "Could not sync remote team for leader: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun createTeam(
        name: String,
        tag: String,
        leaderUserId: String,
        preferredTeamId: String = UUID.randomUUID().toString()
    ): Result<TeamDto> {
        return ensureRemoteTeamAndMembership(
            preferredTeamId = preferredTeamId,
            name = name,
            tag = tag,
            leaderUserId = leaderUserId,
            allowCreateIfMissing = true
        ).mapCatching { team ->
            team ?: throw Exception("Failed to create remote squad.")
        }
    }

    suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> = withContext(Dispatchers.IO) {
        if (!TournamentUtils.isValidUuid(teamId)) {
            return@withContext Result.success(emptyList())
        }
        try {
            val list = client.from("team_members")
                .select {
                    filter { eq("team_id", teamId) }
                }
                .decodeList<TeamMemberDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching team members: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getTeamMembers(teamId: String): List<TeamMemberDto> =
        fetchTeamMembersResult(teamId).getOrDefault(emptyList())

    suspend fun findPlayerProfileByIgnOrUid(ign: String, uid: String): UserDto? = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext null
        val cleanUid = uid.trim()
        val cleanIgn = ign.trim()
        try {
            if (cleanUid.isNotEmpty()) {
                val byUid = runCatching {
                    client.from("public_player_profiles")
                        .select {
                            filter { eq("free_fire_uid", cleanUid) }
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
                if (byUid.isNotEmpty()) return@withContext byUid.first()
            }
            if (cleanIgn.isNotEmpty()) {
                val byIgn = runCatching {
                    client.from("public_player_profiles")
                        .select {
                            filter { eq("free_fire_ign", cleanIgn) }
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
                if (byIgn.isNotEmpty()) return@withContext byIgn.first()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun addTeamMember(teamId: String, userId: String, role: String = "MEMBER"): Result<TeamMemberDto> = withContext(Dispatchers.IO) {
        try {
            val member = TeamMemberDto(
                id = UUID.randomUUID().toString(),
                teamId = teamId,
                userId = userId,
                role = role
            )
            val payload = buildJsonObject {
                put("id", member.id)
                put("team_id", member.teamId)
                put("user_id", member.userId)
                put("role", member.role)
            }
            client.from("team_members").insert(payload)
            Result.success(member)
        } catch (e: Exception) {
            Log.w(tag, "Skipping remote team_members insert: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun addTeamMemberByIgnOrUid(
        teamId: String,
        ign: String,
        uid: String,
        role: String = "MEMBER"
    ): Result<TeamMemberDto?> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.success(null)
        try {
            val matchedProfile = findPlayerProfileByIgnOrUid(ign, uid)
            if (matchedProfile == null || !TournamentUtils.isValidUuid(matchedProfile.id)) {
                // Player has not registered an ArenaX account yet; keep in local squad roster without violating user_id FK/RLS
                return@withContext Result.success(null)
            }
            val existing = runCatching {
                client.from("team_members")
                    .select {
                        filter {
                            eq("team_id", teamId)
                            eq("user_id", matchedProfile.id)
                        }
                    }
                    .decodeList<TeamMemberDto>()
            }.getOrDefault(emptyList())

            if (existing.isNotEmpty()) {
                return@withContext Result.success(existing.first())
            }

            addTeamMember(teamId, matchedProfile.id, role).map { it }
        } catch (e: Exception) {
            Log.w(tag, "Could not sync roster member by IGN/UID to remote: ${e.message}")
            Result.success(null)
        }
    }

    suspend fun removeTeamMember(memberId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            client.from("team_members").delete {
                filter { eq("id", memberId) }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error removing team member: ${e.message}")
            Result.failure(e)
        }
    }

    // ========================================================================
    // CHAT MESSAGES
    // ========================================================================

    open suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext emptyList()
        }
        try {
            client.from("chat_messages")
                .select {
                    filter {
                        eq("channel_type", channelType)
                        eq("channel_id", channelId)
                    }
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<ChatMessageDto>()
        } catch (e: Exception) {
            Log.w(tag, "Error fetching chat messages: ${e.message}")
            emptyList()
        }
    }

    open suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Not authenticated"))
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id ?: message.senderId
            val payload = buildJsonObject {
                put("id", message.id)
                put("sender_id", authUid)
                put("channel_type", message.channelType)
                put("channel_id", message.channelId)
                put("sender_name", message.senderName)
                put("sender_role", message.senderRole)
                put("message", message.message)
            }
            client.from("chat_messages").insert(payload)
            Result.success(message.copy(senderId = authUid))
        } catch (e: Exception) {
            Log.w(tag, "Remote chat message sync deferred: ${e.message}")
            Result.failure(e)
        }
    }

    // ========================================================================
    // SUPPORT TICKETS
    // ========================================================================

    open suspend fun fetchSupportTicketsResult(userId: String? = null): Result<List<SupportTicketDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("support_tickets")
                .select {
                    if (userId != null) {
                        filter { eq("user_id", userId) }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<SupportTicketDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching support tickets: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getSupportTickets(userId: String? = null): List<SupportTicketDto> =
        fetchSupportTicketsResult(userId).getOrDefault(emptyList())

    open suspend fun createSupportTicket(ticket: SupportTicketDto): Result<SupportTicketDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to create support ticket."))
        }
        try {
            val inserted = client.from("support_tickets")
                .insert(ticket) {
                    select()
                }
                .decodeList<SupportTicketDto>()
            val confirmed = inserted.firstOrNull { it.id == ticket.id } ?: inserted.firstOrNull()
                ?: return@withContext Result.failure(
                    Exception("Support ticket creation was rejected by server permissions.")
                )
            Result.success(confirmed)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error creating support ticket: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun updateSupportTicketStatus(ticketId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update support ticket status."))
        }
        if (ticketId.isBlank()) {
            return@withContext Result.failure(Exception("Ticket ID cannot be blank."))
        }
        try {
            val updatedRows = client.from("support_tickets")
                .update(buildJsonObject { put("status", status) }) {
                    select()
                    filter { eq("id", ticketId) }
                }
                .decodeList<SupportTicketDto>()

            if (updatedRows.none { it.id == ticketId }) {
                return@withContext Result.failure(
                    Exception("Support ticket status update was rejected or ticket not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating ticket status: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    // ========================================================================
    // TOURNAMENT RESULTS
    // ========================================================================

    suspend fun fetchTournamentResultsResult(tournamentId: String? = null): Result<List<TournamentResultDto>> = withContext(Dispatchers.IO) {
        try {
            val resolvedId = tournamentId?.let { TournamentUtils.resolveTournamentId(it) }
            val list = client.from("tournament_results")
                .select {
                    if (resolvedId != null) {
                        filter { eq("tournament_id", resolvedId) }
                    }
                    order("rank", Order.ASCENDING)
                }
                .decodeList<TournamentResultDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching tournament results: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getTournamentResults(tournamentId: String? = null): List<TournamentResultDto> =
        fetchTournamentResultsResult(tournamentId).getOrDefault(emptyList())

    suspend fun recordTournamentResults(results: List<TournamentResultDto>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            client.from("tournament_results").insert(results)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(tag, "Error recording tournament results: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ========================================================================
    // WALLET DATA & SETTINGS
    // ========================================================================

    suspend fun getWalletSettings(): WalletSettingsDto? = withContext(Dispatchers.IO) {
        try {
            client.from("wallet_settings")
                .select {
                    filter { eq("id", "default") }
                }
                .decodeSingleOrNull<WalletSettingsDto>()
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet settings: ${e.message}", e)
            null
        }
    }

    open suspend fun updateWalletSettings(settings: WalletSettingsDto): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update wallet settings."))
        }
        if (settings.id.isBlank()) {
            return@withContext Result.failure(Exception("Wallet settings ID cannot be blank."))
        }
        try {
            val updatedRows = client.from("wallet_settings")
                .update(settings) {
                    select()
                    filter { eq("id", settings.id) }
                }
                .decodeList<WalletSettingsDto>()

            if (updatedRows.none { it.id == settings.id }) {
                return@withContext Result.failure(
                    Exception("Wallet settings update was rejected or settings row not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating wallet settings: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun getWalletAccount(userId: String): WalletAccountDto? = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext null
        }
        try {
            client.from("wallet_accounts")
                .select {
                    filter {
                        eq("user_id", userId)
                        eq("currency_code", "AC")
                    }
                }
                .decodeSingleOrNull<WalletAccountDto>()
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet account for $userId: ${e.message}", e)
            null
        }
    }

    suspend fun fetchWalletLedgerResult(userId: String? = null): Result<List<WalletLedgerDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("wallet_ledger")
                .select {
                    if (userId != null) {
                        filter { eq("user_id", userId) }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<WalletLedgerDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet ledger: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getWalletLedger(userId: String? = null): List<WalletLedgerDto> =
        fetchWalletLedgerResult(userId).getOrDefault(emptyList())

    suspend fun fetchWalletDepositsResult(
        userId: String? = null,
        status: String? = null
    ): Result<List<WalletDepositDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("wallet_deposits")
                .select {
                    if (userId != null || status != null) {
                        filter {
                            if (userId != null) {
                                eq("user_id", userId)
                            }
                            if (status != null) {
                                eq("status", status)
                            }
                        }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<WalletDepositDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet deposits: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getWalletDeposits(userId: String? = null): List<WalletDepositDto> =
        fetchWalletDepositsResult(userId = userId).getOrDefault(emptyList())

    suspend fun fetchAdminReviewDepositsResult(): Result<List<WalletDepositDto>> =
        fetchWalletDepositsResult(userId = null, status = null)

    suspend fun fetchWalletWithdrawalsResult(
        userId: String? = null,
        status: String? = null
    ): Result<List<WalletWithdrawalDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("wallet_withdrawals")
                .select {
                    if (userId != null || status != null) {
                        filter {
                            if (userId != null) {
                                eq("user_id", userId)
                            }
                            if (status != null) {
                                eq("status", status)
                            }
                        }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<WalletWithdrawalDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet withdrawals: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getWalletWithdrawals(userId: String? = null): List<WalletWithdrawalDto> =
        fetchWalletWithdrawalsResult(userId = userId).getOrDefault(emptyList())

    suspend fun fetchAdminReviewWithdrawalsResult(): Result<List<WalletWithdrawalDto>> =
        fetchWalletWithdrawalsResult(userId = null, status = null)

    suspend fun fetchRefundRequestsResult(userId: String? = null): Result<List<RefundRequestDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        try {
            val list = client.from("refund_requests")
                .select {
                    if (userId != null) {
                        filter { eq("user_id", userId) }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<RefundRequestDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.e(tag, "Error fetching refund requests: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getRefundRequests(userId: String? = null): List<RefundRequestDto> =
        fetchRefundRequestsResult(userId = userId).getOrDefault(emptyList())

    suspend fun requestRefund(
        userId: String,
        tournamentId: String,
        registrationId: String,
        amountAc: Int,
        reason: String
    ): Result<RefundRequestDto> = withContext(Dispatchers.IO) {
        try {
            val req = RefundRequestDto(
                id = UUID.randomUUID().toString(),
                userId = userId,
                tournamentId = tournamentId.ifEmpty { null },
                registrationId = registrationId.ifEmpty { null },
                amountAc = amountAc,
                reason = reason,
                status = "PENDING"
            )
            client.from("refund_requests").insert(req)
            Result.success(req)
        } catch (e: Exception) {
            Log.e(tag, "Error requesting refund: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ========================================================================
    // POSTGRESQL RPC MUTATION PROCEDURES (Strict Server Authorization)
    // ========================================================================

    suspend fun submitManualDeposit(
        amountInr: Int,
        utrNumber: String,
        payerUpiId: String,
        screenshotUri: String?,
        idempotencyKey: String
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_amount_inr_paise", amountInr * 100L)
                put("p_utr_number", utrNumber.trim())
                put("p_payer_upi_id", payerUpiId.trim())
                put("p_screenshot_uri", screenshotUri ?: "")
                put("p_idempotency_key", idempotencyKey)
            }
            val res = client.postgrest.rpc("submit_manual_deposit", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Deposit submission failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            Log.e(tag, "Error calling submit_manual_deposit RPC: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun requestWithdrawal(
        amountAc: Int,
        receivingUpiId: String,
        idempotencyKey: String
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_coin_amount", amountAc)
                put("p_upi_id", receivingUpiId.trim())
                put("p_idempotency_key", idempotencyKey)
            }
            val res = client.postgrest.rpc("request_withdrawal", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Withdrawal request failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling request_withdrawal RPC: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun deductTournamentEntryFee(
        tournamentId: String,
        playerIgn: String,
        playerUid: String,
        teamName: String,
        contactPhone: String,
        idempotencyKey: String
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Tournament reference is invalid. Please refresh the tournament list."))
            }
            // Attempt to transition UPCOMING -> REGISTRATION_OPEN on server if caller has permission
            runCatching {
                client.from("tournaments")
                    .update(buildJsonObject { put("status", "REGISTRATION_OPEN") }) {
                        filter {
                            eq("id", resolvedTourId)
                            eq("status", "UPCOMING")
                        }
                    }
            }
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_ign", playerIgn.trim())
                put("p_game_uid", playerUid.trim())
                put("p_team_name", teamName.trim())
                put("p_contact_phone", contactPhone.trim())
                put("p_idempotency_key", idempotencyKey)
            }
            val res = client.postgrest.rpc("deduct_tournament_entry_fee", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Registration failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.w(tag, "deduct_tournament_entry_fee RPC rejected: $userMsg")
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun getTournamentRoomAccess(tournamentId: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to view room credentials."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID."))
            }
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
            }
            val res = client.postgrest.rpc("get_tournament_room_access", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            val authorized = res["authorized"]?.jsonPrimitive?.booleanOrNull
            if (status.equals("error", ignoreCase = true) || authorized == false) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull
                    ?: "Only confirmed registered players can view room credentials."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling get_tournament_room_access RPC: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    // --- Admin RPCs (Authorized via server-side is_admin()) ---

    suspend fun adminApproveDeposit(depositId: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_deposit_id", depositId)
            }
            val res = client.postgrest.rpc("admin_approve_deposit", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Deposit approval failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_approve_deposit: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun adminRejectDeposit(depositId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_deposit_id", depositId)
                put("p_reason", reason)
            }
            val res = client.postgrest.rpc("admin_reject_deposit", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Deposit rejection failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_reject_deposit: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun adminCompleteWithdrawal(withdrawalId: String, payoutReference: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_withdrawal_id", withdrawalId)
                put("p_payout_reference", payoutReference.trim())
            }
            val res = client.postgrest.rpc("admin_complete_withdrawal", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Withdrawal payout completion failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_complete_withdrawal: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun adminRejectWithdrawal(withdrawalId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_withdrawal_id", withdrawalId)
                put("p_reason", reason)
            }
            val res = client.postgrest.rpc("admin_reject_withdrawal", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Withdrawal rejection failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_reject_withdrawal: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun adminProcessRefundRequest(requestId: String, approve: Boolean, reason: String = ""): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_request_id", requestId)
                put("p_approve", approve)
                put("p_admin_note", reason)
            }
            val res = client.postgrest.rpc("admin_process_refund_request", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Refund processing failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_process_refund_request: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun adminAssignRole(targetUserId: String, newRole: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_target_user_id", targetUserId)
                put("p_new_role", newRole)
            }
            val res = client.postgrest.rpc("admin_assign_role", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            if (status == "error") {
                val msg = res["message"]?.jsonPrimitive?.content ?: "Role assignment failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            Log.e(tag, "Error calling admin_assign_role: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ========================================================================
    // 10. SUPABASE STORAGE (QR Codes & Payment Screenshots)
    // ========================================================================

    suspend fun uploadImageToStorage(
        bucketName: String = "arenax-assets",
        storagePath: String,
        imageBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bucket = client.storage.from(bucketName)
            bucket.upload(storagePath, imageBytes) {
                upsert = true
                contentType = ContentType.Image.JPEG
            }
            val publicUrl = bucket.publicUrl(storagePath)
            Log.d(tag, "Uploaded image to Supabase Storage: $publicUrl")
            Result.success(publicUrl)
        } catch (e: Exception) {
            Log.w(tag, "Supabase Storage upload failed for $storagePath: ${e.message}")
            Result.failure(e)
        }
    }

    // ========================================================================
    // 11. HOME BANNERS PERSISTENCE
    // ========================================================================

    open suspend fun fetchHomeBannersResult(): Result<List<com.example.data.remote.dto.HomeBannerDto>> = withContext(Dispatchers.IO) {
        try {
            val list = client.from("home_banners")
                .select {
                    order("display_order", Order.ASCENDING)
                }
                .decodeList<com.example.data.remote.dto.HomeBannerDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching home_banners from Supabase: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getHomeBanners(): List<com.example.data.remote.dto.HomeBannerDto> =
        fetchHomeBannersResult().getOrDefault(emptyList())

    open suspend fun createHomeBanner(banner: com.example.data.remote.dto.HomeBannerDto): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to create home banner."))
        }
        try {
            val payload = buildJsonObject {
                put("id", banner.id)
                put("image_url", banner.imageUrl)
                put("title", banner.title)
                put("subtitle", banner.subtitle)
                put("prize_pool_ac", banner.prizePoolAc)
                put("entry_fee_ac", banner.entryFeeAc)
                put("target_tournament_id", banner.targetTournamentId ?: "")
                put("display_order", banner.displayOrder)
                put("is_active", banner.isActive)
            }
            val inserted = client.from("home_banners")
                .insert(payload) {
                    select()
                }
                .decodeList<com.example.data.remote.dto.HomeBannerDto>()
            if (inserted.none { it.id == banner.id }) {
                return@withContext Result.failure(
                    Exception("Home banner creation was rejected or not persisted on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error creating home banner in Supabase: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun updateHomeBanner(banner: com.example.data.remote.dto.HomeBannerDto): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update home banner."))
        }
        if (banner.id.isBlank()) {
            return@withContext Result.failure(Exception("Banner ID cannot be blank."))
        }
        try {
            val payload = buildJsonObject {
                put("image_url", banner.imageUrl)
                put("title", banner.title)
                put("subtitle", banner.subtitle)
                put("prize_pool_ac", banner.prizePoolAc)
                put("entry_fee_ac", banner.entryFeeAc)
                put("target_tournament_id", banner.targetTournamentId ?: "")
                put("display_order", banner.displayOrder)
                put("is_active", banner.isActive)
            }
            val updatedRows = client.from("home_banners").update(payload) {
                select()
                filter { eq("id", banner.id) }
            }.decodeList<com.example.data.remote.dto.HomeBannerDto>()

            if (updatedRows.none { it.id == banner.id }) {
                return@withContext Result.failure(
                    Exception("Home banner update was rejected or banner not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating home banner in Supabase: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun deleteHomeBanner(bannerId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to delete home banner."))
        }
        if (bannerId.isBlank()) {
            return@withContext Result.failure(Exception("Banner ID cannot be blank."))
        }
        try {
            val deletedRows = client.from("home_banners").delete {
                select()
                filter { eq("id", bannerId) }
            }.decodeList<com.example.data.remote.dto.HomeBannerDto>()

            if (deletedRows.none { it.id == bannerId }) {
                return@withContext Result.failure(
                    Exception("Home banner deletion was rejected or banner not found on server.")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error deleting home banner in Supabase: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun creditTournamentReward(
        tournamentId: String,
        winnerUserId: String,
        amountAc: Int,
        rewardType: String = "TOURNAMENT_REWARD",
        rankPosition: String = "1",
        idempotencyKey: String
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_winner_user_id", winnerUserId)
                put("p_amount_ac", amountAc)
                put("p_reward_type", rewardType)
                put("p_rank_position", rankPosition)
                put("p_idempotency_key", idempotencyKey)
            }
            val res = client.postgrest.rpc("credit_tournament_reward", params).decodeAs<JsonObject>()
            Result.success(res)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "credit_tournament_reward error: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        resultsPayload: kotlinx.serialization.json.JsonArray
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
        try {
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                if (matchId != null && matchId.isNotBlank() && matchId != "main") {
                    put("p_match_id", matchId)
                }
                put("p_results", resultsPayload)
            }
            val res = client.postgrest.rpc("distribute_match_results_and_rewards", params).decodeAs<JsonObject>()
            Result.success(res)
        } catch (e: Exception) {
            Log.w(tag, "distribute_match_results_and_rewards RPC error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }
}


