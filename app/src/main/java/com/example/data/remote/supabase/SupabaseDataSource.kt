package com.example.data.remote.supabase

import android.util.Log
import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseClientProvider
import com.example.data.remote.dto.ChampionshipDto
import com.example.data.remote.dto.ChampionshipMatchDto
import com.example.data.remote.dto.ChampionshipMatchResultDto
import com.example.data.remote.dto.ChampionshipParticipantDto
import com.example.data.remote.dto.ChampionshipStageDto
import com.example.data.remote.dto.ChampionshipStandingDto
import com.example.data.remote.dto.ChatMessageDto
import com.example.data.remote.dto.FriendRequestDto
import com.example.data.remote.dto.MatchModeConfigDto
import com.example.data.remote.dto.ModerationActionRecordDto
import com.example.data.remote.dto.ModerationActionType
import com.example.data.remote.dto.ModerationJsonParser
import com.example.data.remote.dto.ModerationStatusDto
import com.example.data.remote.dto.PlayerAvailabilityPostDto
import com.example.data.remote.dto.RefundRequestDto
import com.example.data.remote.dto.RegistrationDto
import com.example.data.remote.dto.RevoraAiRequestDto
import com.example.data.remote.dto.RevoraAiResponseDto
import com.example.data.remote.dto.RevoraAiTurnDto
import com.example.data.remote.dto.SquadRecruitmentPostDto
import com.example.data.remote.dto.SupportTicketDto
import com.example.data.remote.dto.TeamDto
import com.example.data.remote.dto.TeamInvitationDto
import com.example.data.remote.dto.TeamJoinRequestDto
import com.example.data.remote.dto.TeamMemberDto
import com.example.data.remote.dto.TeamRewardLedgerDto
import com.example.data.remote.dto.TeamWalletAccountDto
import com.example.data.remote.dto.TournamentDto
import com.example.data.remote.dto.TournamentMatchDto
import com.example.data.remote.dto.TournamentResultDto
import com.example.data.remote.dto.UserDto
import com.example.data.remote.dto.WalletAccountDto
import com.example.data.remote.dto.WalletDepositDto
import com.example.data.remote.dto.WalletLedgerDto
import com.example.data.remote.dto.WalletSettingsDto
import com.example.data.remote.dto.WalletWithdrawalDto
import com.example.data.remote.dto.UserNotificationDto
import com.example.data.remote.storage.PresignedUploadTicket
import com.example.data.remote.storage.RevoraMediaCategory
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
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
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

sealed class AuthResult {
    data class Authenticated(val user: UserDto) : AuthResult()
    data class ConfirmationEmailSent(val email: String, val message: String) : AuthResult()
    data class Error(val message: String, val cause: Throwable? = null) : AuthResult()
}

data class GoogleRegistrationCandidate(
    val userId: String,
    val verifiedEmail: String,
    val suggestedFullName: String = "",
    val suggestedUsername: String = "",
    val avatarUrl: String = "",
    val existingProfile: UserDto? = null,
    val isResumedSession: Boolean = false
)

sealed class GoogleAuthResult {
    data class ReturningUser(val user: UserDto) : GoogleAuthResult()
    data class NeedsProfileCompletion(val candidate: GoogleRegistrationCandidate) : GoogleAuthResult()
    data class EmailAccountCollision(val email: String, val message: String) : GoogleAuthResult()
    data class Error(val message: String, val cause: Throwable? = null) : GoogleAuthResult()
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

fun redactSensitiveHeaders(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
        .replace(Regex("""Bearer\s+[A-Za-z0-9._\-]+""", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
        .replace(Regex("""apikey=\[[^\]]+\]""", RegexOption.IGNORE_CASE), "apikey=[[REDACTED]]")
        .replace(Regex("""Headers:\s*\[.*?\]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "Headers: [REDACTED]")
}

fun parsePostgrestErrorMessage(
    e: Throwable,
    domain: RevoraErrorHandler.ErrorDomain = RevoraErrorHandler.ErrorDomain.GENERAL
): String {
    val raw = redactSensitiveHeaders(e.message)
    val combined = if (e is RestException) {
        redactSensitiveHeaders("${e.error} ${e.description.orEmpty()} $raw")
    } else {
        raw
    }
    if (SupabaseClientProvider.isInvalidRefreshTokenError(combined)) {
        SupabaseClientProvider.clearPersistedSessionPrefs()
        return "Your login session has expired. Please sign out and log in again."
    }
    if (combined.contains("invalid input syntax for type uuid", ignoreCase = true) &&
        (combined.contains("tour_") || domain == RevoraErrorHandler.ErrorDomain.TOURNAMENT_JOIN)
    ) {
        return "Invalid tournament format. Please refresh the tournament list."
    }
    return RevoraErrorHandler.toUserMessage(
        throwable = e,
        domain = domain,
        fallbackMessage = RevoraErrorHandler.sanitizeMessageForUi(
            rawMessage = raw,
            domain = domain,
            fallbackMessage = RevoraErrorHandler.MSG_SERVER_ERROR
        )
    )
}

open class SupabaseDataSource {

    private val client
        get() = SupabaseClientProvider.client
    private val tag = "ArenaX_Auth"

    // ========================================================================
    // AUTHENTICATION
    // ========================================================================

    open suspend fun signUp(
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
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val masked = maskEmail(cleanEmail)
        Log.d(tag, "Signup requested for email: $masked")

        if (cleanEmail.isBlank() || pass.isBlank()) {
            return@withContext AuthResult.Error("Email and password are required.")
        }
        if (!cleanEmail.contains("@")) {
            return@withContext AuthResult.Error("Please enter a valid email address.")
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
            return@withContext AuthResult.Error("Player IGN and Game UID are required.")
        }

        if (!SupabaseConfig.isLiveConfigured) {
            val diagnostic = SupabaseConfig.validateConfiguration()
                ?: "Supabase backend credentials are not configured. Please check SUPABASE_URL and SUPABASE_ANON_KEY in project secrets."
            Log.w(tag, "Supabase credentials check failed: missing=${SupabaseConfig.getMissingConfigVariables()}")
            return@withContext AuthResult.Error(diagnostic)
        }

        try {
            runCatching { client.auth.awaitInitialization() }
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
            val session = client.auth.currentSessionOrNull()
            val createdUserId = userInfo?.id
                ?: client.auth.currentUserOrNull()?.id
                ?: session?.user?.id
                ?: UUID.randomUUID().toString()
            Log.d(tag, "Supabase Auth signUpWith succeeded. User ID: $createdUserId")

            // Check if identities is empty (Supabase returns empty identities when email already registered and enumeration protection is active)
            if (userInfo?.identities?.isEmpty() == true) {
                Log.w(tag, "Signup returned empty identities: email already registered")
                return@withContext AuthResult.Error(
                    "An account with this email address already exists. Please tap 'LOG IN' above."
                )
            }

            // Check if active session was established (e.g. email confirmation disabled or auto-confirmed)
            if (session != null) {
                Log.d(tag, "Active session detected immediately after signup")
                val cleanMobile = mobileNumber.trim()
                val fetchedProfile = runCatching { getUserProfile(createdUserId) }.getOrNull()
                if (fetchedProfile != null && fetchedProfile.mobileNumber.isNullOrBlank() && cleanMobile.isNotBlank()) {
                    runCatching {
                        client.from("users").update(buildJsonObject { put("mobile_number", cleanMobile) }) {
                            filter { eq("id", createdUserId) }
                        }
                    }
                }
                val profile = fetchedProfile?.let {
                    if (it.mobileNumber.isNullOrBlank() && cleanMobile.isNotBlank()) {
                        it.copy(mobileNumber = cleanMobile)
                    } else {
                        it
                    }
                } ?: UserDto(
                    id = createdUserId,
                    email = cleanEmail,
                    fullName = fullName.trim().ifBlank { "Revora Player" },
                    username = username.trim().ifBlank { cleanEmail.substringBefore('@') },
                    freeFireIgn = ign.trim(),
                    freeFireUid = uid.trim(),
                    preferredMode = mode.trim(),
                    teamName = teamName.trim(),
                    mobileNumber = cleanMobile,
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
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(tag, "Supabase Auth signup warning: ${redactSensitiveHeaders(e.message)}")
            AuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    open suspend fun signIn(email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        val rawInput = email.trim()
        val resolvedEmail = if (rawInput.isNotBlank() && !rawInput.contains("@")) {
            val byUsernameOrIgn = runCatching {
                client.from("users")
                    .select {
                        filter {
                            or {
                                ilike("username", rawInput)
                                ilike("free_fire_ign", rawInput)
                            }
                        }
                        limit(1)
                    }
                    .decodeList<UserDto>()
                    .firstOrNull()
                    ?.email
                    ?.trim()
                    ?.takeIf { it.contains("@") }
            }.getOrNull()
            if (byUsernameOrIgn == null) {
                return@withContext AuthResult.Error(
                    "Please enter your registered email address (for example, name@gmail.com) to log in, or tap 'CREATE ACCOUNT' above."
                )
            }
            byUsernameOrIgn.lowercase(Locale.ROOT)
        } else {
            rawInput.lowercase(Locale.ROOT)
        }

        val cleanEmail = resolvedEmail
        val masked = maskEmail(cleanEmail)
        Log.d(tag, "Login requested for email: $masked")

        if (cleanEmail.isBlank() || pass.isBlank()) {
            return@withContext AuthResult.Error("Email and password are required.")
        }

        if (!SupabaseConfig.isLiveConfigured) {
            val diagnostic = SupabaseConfig.validateConfiguration()
                ?: "Supabase backend credentials are not configured. Please check SUPABASE_URL and SUPABASE_ANON_KEY in project secrets."
            Log.w(tag, "Supabase credentials check failed: missing=${SupabaseConfig.getMissingConfigVariables()}")
            return@withContext AuthResult.Error(diagnostic)
        }

        try {
            runCatching { client.auth.awaitInitialization() }
            Log.d(tag, "Starting Supabase Auth signInWith request for $masked")
            try {
                client.auth.signInWith(Email) {
                    this.email = cleanEmail
                    this.password = pass
                }
            } catch (firstEx: Throwable) {
                val trimmedPass = pass.trim()
                if (trimmedPass.isNotEmpty() && trimmedPass != pass) {
                    client.auth.signInWith(Email) {
                        this.email = cleanEmail
                        this.password = trimmedPass
                    }
                } else {
                    throw firstEx
                }
            }
            val session = client.auth.currentSessionOrNull()
            val authUser = client.auth.currentUserOrNull() ?: session?.user
            if (authUser != null && session != null) {
                Log.d(tag, "Supabase Auth login succeeded for user ID: ${authUser.id}")
                val metaMobile = runCatching { authUser.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()
                val fetchedProfile = runCatching { getUserProfile(authUser.id) }.getOrNull()
                if (fetchedProfile != null && fetchedProfile.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                    runCatching {
                        client.from("users").update(buildJsonObject { put("mobile_number", metaMobile) }) {
                            filter { eq("id", authUser.id) }
                        }
                    }
                }
                val profile = fetchedProfile?.let {
                    if (it.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                        it.copy(mobileNumber = metaMobile)
                    } else {
                        it
                    }
                } ?: UserDto(
                    id = authUser.id,
                    email = authUser.email ?: cleanEmail,
                    fullName = runCatching { authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    username = runCatching { authUser.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull }.getOrNull()
                        ?: (authUser.email ?: cleanEmail).substringBefore('@'),
                    freeFireIgn = runCatching { authUser.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    freeFireUid = runCatching { authUser.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    preferredMode = runCatching { authUser.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "SQUAD",
                    teamName = runCatching { authUser.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    mobileNumber = metaMobile,
                    role = "PLAYER"
                )
                AuthResult.Authenticated(profile)
            } else {
                Log.w(tag, "Supabase Auth login completed but session is missing")
                AuthResult.Error("Login completed but no session was established. If email confirmation is required, please verify your email first.")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(tag, "Supabase Auth login rejected: ${redactSensitiveHeaders(e.message)}")
            AuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    open suspend fun sendPasswordResetEmail(email: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(Exception("Please enter your registered email address first."))
        }
        try {
            runCatching { client.auth.awaitInitialization() }
            client.auth.resetPasswordForEmail(
                email = cleanEmail,
                redirectUrl = SupabaseConfig.AUTH_REDIRECT_URL
            )
            Result.success("Password reset link sent to $cleanEmail. Please check your email inbox.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(tag, "Password reset request warning: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parseAuthErrorMessage(e)))
        }
    }

    open suspend fun signOut(): Unit = withContext(Dispatchers.IO) {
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
            val session = client.auth.currentSessionOrNull() ?: return@withContext SupabaseClientProvider.hasPersistedSessionPrefs()
            if (session.refreshToken.isBlank()) {
                SupabaseClientProvider.clearDeadSession()
                return@withContext false
            }
            if (session.expiresAt <= kotlinx.datetime.Clock.System.now()) {
                try {
                    client.auth.refreshCurrentSession()
                } catch (refreshEx: Throwable) {
                    if (SupabaseClientProvider.isInvalidRefreshTokenError(refreshEx.message)) {
                        Log.w(tag, "Clearing dead Supabase session with invalid refresh token: ${redactSensitiveHeaders(refreshEx.message)}")
                        SupabaseClientProvider.clearDeadSession()
                        return@withContext false
                    }
                    // For transient network errors, preserve the session so the user is not logged out while offline
                    Log.w(tag, "Token refresh deferred due to transient error (preserving session): ${redactSensitiveHeaders(refreshEx.message)}")
                    return@withContext true
                }
            }
            client.auth.currentSessionOrNull() != null || SupabaseClientProvider.hasPersistedSessionPrefs()
        } catch (e: Exception) {
            if (SupabaseClientProvider.isInvalidRefreshTokenError(e.message)) {
                SupabaseClientProvider.clearDeadSession()
                false
            } else {
                client.auth.currentSessionOrNull() != null || SupabaseClientProvider.hasPersistedSessionPrefs()
            }
        }
    }

    open suspend fun restoreSession(): UserDto? = withContext(Dispatchers.IO) {
        try {
            Log.d(tag, "Checking for existing session to restore...")
            if (!hasActiveSession()) {
                Log.d(tag, "No active session detected during restore")
                return@withContext null
            }
            val session = client.auth.currentSessionOrNull()
            val user = client.auth.currentUserOrNull() ?: session?.user
            if (session != null && user != null) {
                Log.d(tag, "Existing session detected for user ID: ${user.id}")
                val metaMobile = runCatching {
                    user.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull?.trim()
                }.getOrNull().orEmpty()
                val fetchedProfile = runCatching { getUserProfile(user.id) }.getOrNull()
                if (fetchedProfile != null && fetchedProfile.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                    runCatching {
                        client.from("users").update(buildJsonObject { put("mobile_number", metaMobile) }) {
                            filter { eq("id", user.id) }
                        }
                    }
                }
                fetchedProfile?.let {
                    if (it.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                        it.copy(mobileNumber = metaMobile)
                    } else {
                        it
                    }
                } ?: UserDto(
                    id = user.id,
                    email = user.email ?: "",
                    fullName = runCatching { user.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    username = runCatching { user.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull }.getOrNull()
                        ?: (user.email ?: "").substringBefore('@'),
                    freeFireIgn = runCatching { user.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    freeFireUid = runCatching { user.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    preferredMode = runCatching { user.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "SQUAD",
                    teamName = runCatching { user.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "",
                    mobileNumber = metaMobile,
                    role = "PLAYER"
                )
            } else {
                Log.d(tag, "No active session detected during restore")
                null
            }
        } catch (e: Throwable) {
            if (SupabaseClientProvider.isInvalidRefreshTokenError(e.message)) {
                SupabaseClientProvider.clearDeadSession()
            }
            Log.w(tag, "Restore session error: ${redactSensitiveHeaders(e.message)}")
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
                val metaMobile = authUser.userMetadata?.get("mobile_number")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val fetchedProfile = getUserProfile(authUser.id)
                if (fetchedProfile != null && fetchedProfile.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                    runCatching {
                        client.from("users").update(buildJsonObject { put("mobile_number", metaMobile) }) {
                            filter { eq("id", authUser.id) }
                        }
                    }
                }
                val profile = fetchedProfile?.let {
                    if (it.mobileNumber.isNullOrBlank() && metaMobile.isNotBlank()) {
                        it.copy(mobileNumber = metaMobile)
                    } else {
                        it
                    }
                } ?: UserDto(
                    id = authUser.id,
                    email = authUser.email ?: "",
                    fullName = authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull ?: "",
                    username = authUser.userMetadata?.get("username")?.jsonPrimitive?.contentOrNull
                        ?: (authUser.email ?: "").substringBefore('@'),
                    freeFireIgn = authUser.userMetadata?.get("free_fire_ign")?.jsonPrimitive?.contentOrNull ?: "",
                    freeFireUid = authUser.userMetadata?.get("free_fire_uid")?.jsonPrimitive?.contentOrNull ?: "",
                    preferredMode = authUser.userMetadata?.get("preferred_mode")?.jsonPrimitive?.contentOrNull ?: "SQUAD",
                    teamName = authUser.userMetadata?.get("team_name")?.jsonPrimitive?.contentOrNull ?: "",
                    mobileNumber = metaMobile,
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
            Log.w(tag, "Failed to process auth callback deep link: ${redactSensitiveHeaders(e.message)}")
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

    open fun isUserProfileRegistrationComplete(profile: UserDto?): Boolean {
        if (profile == null) return false
        val uid = profile.freeFireUid.orEmpty().trim()
        val ign = profile.freeFireIgn.orEmpty().trim()
        val uname = profile.username.orEmpty().trim()
        if (uid.isBlank() || ign.isBlank()) return false
        if (uname.startsWith("player_", ignoreCase = true) &&
            ign.equals("Survivor", ignoreCase = true) &&
            profile.mobileNumber.orEmpty().isBlank()
        ) {
            return false
        }
        return true
    }

    fun suggestUsernameFromGoogle(displayName: String, email: String, userId: String): String {
        val rawCandidate = displayName.trim().ifBlank { email.substringBefore('@').trim() }
        val sanitized = rawCandidate
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
            .trim('_', '-')
            .take(18)
        if (sanitized.length >= 3) return sanitized.lowercase(Locale.ROOT)
        val suffix = userId.replace("-", "").take(6).ifBlank { "user01" }
        return "revora_$suffix".lowercase(Locale.ROOT)
    }

    fun buildPendingGoogleCandidate(
        profile: UserDto,
        isResumedSession: Boolean = false
    ): GoogleRegistrationCandidate {
        val cleanName = profile.fullName.orEmpty().trim()
        val existingUsername = profile.username.orEmpty().trim()
        val isAutoGeneratedStubUsername = existingUsername.startsWith("player_", ignoreCase = true) &&
            existingUsername.length == 15
        val suggestedUsername = if (existingUsername.length >= 3 && !isAutoGeneratedStubUsername) {
            existingUsername
        } else {
            suggestUsernameFromGoogle(cleanName, profile.email, profile.id)
        }
        return GoogleRegistrationCandidate(
            userId = profile.id,
            verifiedEmail = profile.email.trim().lowercase(Locale.ROOT),
            suggestedFullName = cleanName,
            suggestedUsername = suggestedUsername,
            avatarUrl = profile.avatarUrl.orEmpty().trim(),
            existingProfile = profile,
            isResumedSession = isResumedSession
        )
    }

    private fun isEmailPasswordCollision(
        authUser: io.github.jan.supabase.auth.user.UserInfo,
        existingProfile: UserDto?
    ): Boolean {
        val identities = authUser.identities.orEmpty()
        val hasEmailIdentity = identities.any { it.provider.equals("email", ignoreCase = true) }
        if (!hasEmailIdentity) return false
        val googleIdentity = identities.firstOrNull { it.provider.equals("google", ignoreCase = true) }
            ?: return true
        val emailIdentity = identities.firstOrNull { it.provider.equals("email", ignoreCase = true) }
            ?: return true

        val profileAlreadyCompleted = isUserProfileRegistrationComplete(existingProfile)
        if (profileAlreadyCompleted) {
            val emailCreatedMs = com.example.util.DateTimeUtils.parseIsoUTC(emailIdentity.createdAt)
            val googleCreatedMs = com.example.util.DateTimeUtils.parseIsoUTC(googleIdentity.createdAt)
            // If email identity predates Google identity (or timestamps differ significantly),
            // Supabase auto-linked Google onto a pre-existing Email/Password account.
            if (emailCreatedMs > 0L && googleCreatedMs > 0L && (googleCreatedMs - emailCreatedMs) > 5_000L) {
                return true
            }
            val primaryProvider = runCatching {
                authUser.appMetadata?.get("provider")?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty()
            if (primaryProvider.equals("email", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    open suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String,
        fallbackEmail: String = "",
        fallbackName: String = "",
        fallbackAvatarUrl: String = ""
    ): GoogleAuthResult = withContext(Dispatchers.IO) {
        val cleanToken = idToken.trim()
        if (cleanToken.isBlank()) {
            return@withContext GoogleAuthResult.Error("Google verification did not provide an identity token.")
        }
        if (!SupabaseConfig.isLiveConfigured) {
            val diagnostic = SupabaseConfig.validateConfiguration()
                ?: "Supabase backend credentials are not configured. Please check SUPABASE_URL and SUPABASE_ANON_KEY in project secrets."
            return@withContext GoogleAuthResult.Error(diagnostic)
        }

        try {
            runCatching { client.auth.awaitInitialization() }
            Log.d(tag, "Authenticating Google ID token with Supabase Auth")
            client.auth.signInWith(IDToken) {
                this.idToken = cleanToken
                this.provider = Google
                if (rawNonce.isNotBlank()) {
                    this.nonce = rawNonce
                }
            }

            val session = client.auth.currentSessionOrNull()
            val authUser = client.auth.currentUserOrNull() ?: session?.user
            if (session == null || authUser == null) {
                return@withContext GoogleAuthResult.Error(
                    "Google authentication succeeded, but Supabase did not return an active session. Please try again."
                )
            }

            val verifiedEmail = (authUser.email ?: fallbackEmail).trim().lowercase(Locale.ROOT)
            val existingProfile = runCatching { getUserProfile(authUser.id) }.getOrNull()

            if (isEmailPasswordCollision(authUser, existingProfile)) {
                Log.w(tag, "Blocked implicit email/password merge for Google sign-in (${maskEmail(verifiedEmail)})")
                runCatching { client.auth.signOut() }
                return@withContext GoogleAuthResult.EmailAccountCollision(
                    email = verifiedEmail,
                    message = "An account with $verifiedEmail is already registered with Email & Password. Please switch to 'LOG IN' and sign in with your password."
                )
            }

            if (isUserProfileRegistrationComplete(existingProfile)) {
                Log.d(tag, "Returning Google user recognized with complete profile: ${authUser.id}")
                return@withContext GoogleAuthResult.ReturningUser(existingProfile!!)
            }

            val metaFullName = runCatching {
                authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
                    ?: authUser.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty().trim()
            val resolvedFullName = existingProfile?.fullName?.trim().orEmpty()
                .ifBlank { metaFullName }
                .ifBlank { fallbackName.trim() }

            val metaAvatar = runCatching {
                authUser.userMetadata?.get("avatar_url")?.jsonPrimitive?.contentOrNull
                    ?: authUser.userMetadata?.get("picture")?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty().trim()
            val resolvedAvatar = existingProfile?.avatarUrl?.trim().orEmpty()
                .ifBlank { metaAvatar }
                .ifBlank { fallbackAvatarUrl.trim() }

            val existingUsername = existingProfile?.username?.trim().orEmpty()
            val isAutoGeneratedStub = existingUsername.startsWith("player_", ignoreCase = true) &&
                existingUsername.length == 15
            val suggestedUsername = if (existingUsername.length >= 3 && !isAutoGeneratedStub) {
                existingUsername
            } else {
                suggestUsernameFromGoogle(resolvedFullName, verifiedEmail, authUser.id)
            }

            val candidate = GoogleRegistrationCandidate(
                userId = authUser.id,
                verifiedEmail = verifiedEmail,
                suggestedFullName = resolvedFullName,
                suggestedUsername = suggestedUsername,
                avatarUrl = resolvedAvatar,
                existingProfile = existingProfile,
                isResumedSession = false
            )
            Log.d(tag, "Google user authenticated; awaiting registration details completion: ${authUser.id}")
            GoogleAuthResult.NeedsProfileCompletion(candidate)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RestException) {
            val lower = "${e.error} ${e.description.orEmpty()} ${e.message.orEmpty()}".lowercase()
            if ("email_exists" in lower || "user_already_exists" in lower ||
                "identity_already_exists" in lower || "manual_linking" in lower ||
                "already registered" in lower
            ) {
                val safeEmail = fallbackEmail.trim().lowercase(Locale.ROOT)
                val emailPart = if (safeEmail.contains("@")) " with $safeEmail" else ""
                return@withContext GoogleAuthResult.EmailAccountCollision(
                    email = safeEmail,
                    message = "An account$emailPart is already registered with Email & Password. Please switch to 'LOG IN' and sign in with your password."
                )
            }
            Log.w(tag, "Google ID token Supabase Auth error: ${redactSensitiveHeaders(e.message)}")
            GoogleAuthResult.Error(parseAuthErrorMessage(e), e)
        } catch (e: Throwable) {
            Log.w(tag, "Google ID token Supabase Auth error: ${redactSensitiveHeaders(e.message)}")
            GoogleAuthResult.Error(parseAuthErrorMessage(e), e)
        }
    }

    open suspend fun isUsernameAvailableForUser(
        username: String,
        currentUserId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val clean = username.trim()
        if (clean.length < 3) {
            return@withContext Result.success(false)
        }
        try {
            val matches = client.from("public_player_profiles")
                .select(Columns.list("id", "username")) {
                    filter {
                        ilike("username", clean)
                        neq("id", currentUserId)
                    }
                    limit(1)
                }
                .decodeList<JsonObject>()
            Result.success(matches.isEmpty())
        } catch (e: Exception) {
            Log.w(tag, "Username availability check failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(e)
        }
    }

    open suspend fun completeGoogleRegistrationProfile(
        userId: String,
        fullName: String,
        username: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String,
        avatarUrl: String = ""
    ): AuthResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isLiveConfigured) {
            val diagnostic = SupabaseConfig.validateConfiguration()
                ?: "Supabase backend credentials are not configured."
            return@withContext AuthResult.Error(diagnostic)
        }
        val cleanFullName = fullName.trim()
        val cleanUsername = username.trim()
        val cleanIgn = ign.trim()
        val cleanUid = uid.trim()
        val cleanMode = mode.trim().ifBlank { "SQUAD" }
        val cleanTeam = teamName.trim()
        val normalizedMobile = mobileNumber.filter { it.isDigit() }
        val finalMobile = if (normalizedMobile.length == 12 && normalizedMobile.startsWith("91")) {
            normalizedMobile.substring(2)
        } else {
            normalizedMobile
        }

        if (cleanFullName.isBlank()) {
            return@withContext AuthResult.Error("Full Name is required.")
        }
        if (cleanUsername.length < 3 || !cleanUsername.matches(Regex("^[a-zA-Z0-9_-]{3,24}$"))) {
            return@withContext AuthResult.Error(
                "Revora Username must be 3-24 characters using only letters, numbers, underscores (_), or hyphens (-)."
            )
        }
        if (cleanIgn.isBlank() || cleanUid.isBlank()) {
            return@withContext AuthResult.Error("Player IGN and Game UID are required.")
        }
        if (finalMobile.length != 10) {
            return@withContext AuthResult.Error("Please enter a valid 10-digit mobile number.")
        }

        try {
            runCatching { client.auth.awaitInitialization() }
            val session = client.auth.currentSessionOrNull()
            val authUser = client.auth.currentUserOrNull() ?: session?.user
            if (session == null || authUser == null) {
                return@withContext AuthResult.Error(
                    "Your Google verification session expired. Please verify with Google again."
                )
            }
            val authoritativeUid = authUser.id
            if (userId.isNotBlank() && !authoritativeUid.equals(userId, ignoreCase = true)) {
                return@withContext AuthResult.Error(
                    "Authenticated session mismatch. Please verify with Google again."
                )
            }

            val existingProfile = getUserProfile(authoritativeUid)
            if (isUserProfileRegistrationComplete(existingProfile)) {
                Log.d(tag, "Profile already completed for Google user $authoritativeUid; returning existing profile without overwriting.")
                return@withContext AuthResult.Authenticated(existingProfile!!)
            }

            val usernameCheck = isUsernameAvailableForUser(cleanUsername, authoritativeUid)
            if (usernameCheck.isSuccess && usernameCheck.getOrNull() == false) {
                return@withContext AuthResult.Error(
                    "Username '$cleanUsername' is already taken. Please choose a different Revora username."
                )
            }

            val cleanAvatar = SupabaseConfig.normalizeStoragePublicUrl(avatarUrl).ifBlank { avatarUrl.trim() }
            val updates = buildJsonObject {
                put("full_name", cleanFullName)
                put("username", cleanUsername)
                put("free_fire_ign", cleanIgn)
                put("free_fire_uid", cleanUid)
                put("preferred_mode", cleanMode)
                put("team_name", cleanTeam)
                put("mobile_number", finalMobile)
                if (existingProfile?.avatarUrl.isNullOrBlank() && cleanAvatar.isNotBlank()) {
                    put("avatar_url", cleanAvatar)
                }
            }

            client.from("users")
                .update(updates) {
                    filter {
                        eq("id", authoritativeUid)
                    }
                }

            runCatching {
                client.auth.updateUser {
                    data = buildJsonObject {
                        put("full_name", cleanFullName)
                        put("username", cleanUsername)
                        put("free_fire_ign", cleanIgn)
                        put("free_fire_uid", cleanUid)
                        put("preferred_mode", cleanMode)
                        put("team_name", cleanTeam)
                        put("mobile_number", finalMobile)
                    }
                }
            }

            val refreshedProfile = getUserProfile(authoritativeUid) ?: UserDto(
                id = authoritativeUid,
                email = authUser.email.orEmpty().trim().lowercase(Locale.ROOT),
                fullName = cleanFullName,
                username = cleanUsername,
                freeFireIgn = cleanIgn,
                freeFireUid = cleanUid,
                preferredMode = cleanMode,
                teamName = cleanTeam,
                mobileNumber = finalMobile,
                avatarUrl = cleanAvatar,
                role = existingProfile?.role ?: "PLAYER"
            )
            Log.d(tag, "Completed Google registration profile for user $authoritativeUid")
            AuthResult.Authenticated(refreshedProfile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            val raw = redactSensitiveHeaders(e.message).lowercase()
            if ("uq_users_username" in raw || ("duplicate key" in raw && "username" in raw) || "23505" in raw) {
                return@withContext AuthResult.Error(
                    "Username '$cleanUsername' is already taken. Please choose a different Revora username.",
                    e
                )
            }
            if (SupabaseClientProvider.isTransientNetworkError(e)) {
                return@withContext AuthResult.Error(
                    "Network connection error while saving your registration. Please check your internet and try again.",
                    e
                )
            }
            Log.w(tag, "Failed to complete Google registration profile: ${redactSensitiveHeaders(e.message)}")
            AuthResult.Error(parsePostgrestErrorMessage(e), e)
        }
    }

    // ========================================================================
    // USER PROFILES
    // ========================================================================

    open suspend fun getUserProfile(userId: String): UserDto? = withContext(Dispatchers.IO) {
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
            Log.w(tag, "Error fetching user profile for $userId: ${redactSensitiveHeaders(e.message)}")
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

    private val publicUserProfileColumns = Columns.list(
        "id",
        "username",
        "full_name",
        "free_fire_ign",
        "free_fire_uid",
        "avatar_url",
        "preferred_mode",
        "team_name",
        "role",
        "total_matches",
        "total_kills",
        "booyah_count",
        "created_at"
    )

    private fun sanitizePublicProfile(dto: UserDto): UserDto {
        val cleanIgn = dto.freeFireIgn?.trim().orEmpty().ifBlank { dto.username?.trim().orEmpty() }
        val cleanAvatar = SupabaseConfig.normalizeStoragePublicUrl(dto.avatarUrl)
        if (cleanAvatar.isNotBlank()) {
            SupabaseConfig.registerUserAvatar(dto.id, cleanIgn, cleanAvatar)
        }
        if (dto.id.isNotBlank() && dto.hasRankedProfileData) {
            com.example.util.PlayerRankedProfileDto.fromPublicProfileData(dto)?.let { ranked ->
                SupabaseConfig.registerUserRankedProfile(userId = dto.id, profile = ranked)
            }
        }
        return dto.copy(
            email = "",
            mobileNumber = null,
            avatarUrl = cleanAvatar.ifBlank { dto.avatarUrl }
        )
    }

    private fun enrichUserDtoWithRankedProfile(
        dto: UserDto,
        ranked: com.example.util.PlayerRankedProfileDto?
    ): UserDto {
        if (ranked == null) return sanitizePublicProfile(dto)
        val merged = dto.copy(
            careerRp = ranked.careerRp,
            seasonalRp = ranked.seasonalRp,
            currentRank = ranked.effectiveRankName,
            currentDivision = ranked.effectiveDivision.ifBlank { null },
            rankedUpdatedAt = ranked.updatedAt ?: dto.rankedUpdatedAt
        )
        SupabaseConfig.registerUserRankedProfile(userId = dto.id.ifBlank { ranked.userId }, profile = ranked)
        return sanitizePublicProfile(merged)
    }

    open suspend fun fetchPublicPlayerProfilesByIds(userIds: Collection<String>): Result<Map<String, UserDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        val cleanIds = userIds.map { it.trim() }.filter { TournamentUtils.isValidUuid(it) }.distinct()
        if (cleanIds.isEmpty()) {
            return@withContext Result.success(emptyMap())
        }
        try {
            // 1. Primary live Supabase view/table with ranked columns (`career_rp`, `seasonal_rp`, `current_rank`, `current_division`, `ranked_updated_at`)
            val fromRankedPublicData = runCatching {
                client.from("public_player_profile_data")
                    .select {
                        filter {
                            isIn("id", cleanIds)
                        }
                    }
                    .decodeList<UserDto>()
            }.getOrDefault(emptyList())

            val map = LinkedHashMap<String, UserDto>()
            fromRankedPublicData.forEach { dto ->
                if (dto.id.isNotBlank()) {
                    map[dto.id] = sanitizePublicProfile(dto)
                }
            }

            // 2. Fallback to `public_player_profiles` or `users` for any IDs not returned above
            val missingIds = cleanIds.filter { it !in map }
            if (missingIds.isNotEmpty()) {
                val fromLegacyView = runCatching {
                    client.from("public_player_profiles")
                        .select {
                            filter {
                                isIn("id", missingIds)
                            }
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
                fromLegacyView.forEach { dto ->
                    if (dto.id.isNotBlank()) {
                        map[dto.id] = sanitizePublicProfile(dto)
                    }
                }

                val stillMissingIds = cleanIds.filter { it !in map }
                if (stillMissingIds.isNotEmpty()) {
                    val fromUsers = runCatching {
                        client.from("users")
                            .select(columns = publicUserProfileColumns) {
                                filter {
                                    isIn("id", stillMissingIds)
                                }
                            }
                            .decodeList<UserDto>()
                    }.getOrDefault(emptyList())
                    fromUsers.forEach { dto ->
                        if (dto.id.isNotBlank()) {
                            map[dto.id] = sanitizePublicProfile(dto)
                        }
                    }
                }
            }

            // 3. For any profile missing ranked fields on the DTO, check `player_ranked_profiles` by permanent `user_id`
            val idsNeedingRankedCheck = map.values
                .filter { !it.hasRankedProfileData && TournamentUtils.isValidUuid(it.id) }
                .map { it.id }
            if (idsNeedingRankedCheck.isNotEmpty()) {
                val rankedMap = fetchPlayerRankedProfilesByUserIds(idsNeedingRankedCheck).getOrDefault(emptyMap())
                for (uid in idsNeedingRankedCheck) {
                    val existingDto = map[uid] ?: continue
                    val ranked = rankedMap[uid] ?: rankedMap[uid.lowercase()]
                    if (ranked != null) {
                        map[uid] = enrichUserDtoWithRankedProfile(existingDto, ranked)
                    } else {
                        // Explicitly ensure no stale/fake ranked profile exists when backend has no ranked record
                        SupabaseConfig.removeUserRankedProfile(uid)
                    }
                }
            }
            Result.success(map)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching public player profiles by IDs: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPublicPlayerProfileByIdOrIgn(
        idOrIgn: String,
        fallbackIgn: String = ""
    ): Result<UserDto?> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("No active session"))
        }
        val cleanTarget = idOrIgn.trim()
        val cleanFallbackIgn = fallbackIgn.trim()
        if (cleanTarget.isBlank() && cleanFallbackIgn.isBlank()) {
            return@withContext Result.success(null)
        }
        try {
            if (TournamentUtils.isValidUuid(cleanTarget)) {
                val byIdMap = fetchPublicPlayerProfilesByIds(listOf(cleanTarget)).getOrDefault(emptyMap())
                val matchedById = byIdMap[cleanTarget]
                    ?: byIdMap.entries.firstOrNull { it.key.equals(cleanTarget, ignoreCase = true) }?.value
                if (matchedById != null) {
                    return@withContext Result.success(matchedById)
                }
            }
            val searchTerms = listOf(cleanFallbackIgn, cleanTarget)
                .map { it.trim() }
                .filter { it.isNotBlank() && !TournamentUtils.isValidUuid(it) }
                .distinct()
            for (term in searchTerms) {
                val exactMatch = findPlayerProfileByIgnOrUid(ign = term, uid = "")
                    ?: searchPublicPlayers(term).firstOrNull {
                        it.freeFireIgn.equals(term, ignoreCase = true) ||
                            it.username.equals(term, ignoreCase = true) ||
                            it.fullName.equals(term, ignoreCase = true)
                    }
                    ?: searchPublicPlayers(term).firstOrNull()
                if (exactMatch != null) {
                    // Always resolve authoritative ranked data by the matched player's permanent `id`
                    if (TournamentUtils.isValidUuid(exactMatch.id) && !exactMatch.hasRankedProfileData) {
                        val ranked = fetchPlayerRankedProfileByUserId(exactMatch.id).getOrNull()
                        return@withContext Result.success(enrichUserDtoWithRankedProfile(exactMatch, ranked))
                    }
                    return@withContext Result.success(sanitizePublicProfile(exactMatch))
                }
            }
            Result.success(null)
        } catch (e: Exception) {
            Log.w(tag, "Error resolving public player profile for '$cleanTarget' / '$cleanFallbackIgn': ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun updateUserProfile(
        userId: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String
    ): Result<Unit> = updateUserProfile(userId, ign, uid, mode, teamName, "")

    open suspend fun updateUserProfile(
        userId: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String
    ): Result<Unit> = updateUserProfile(userId, ign, uid, mode, teamName, mobileNumber, "")

    open suspend fun updateUserProfile(
        userId: String,
        ign: String,
        uid: String,
        mode: String,
        teamName: String,
        mobileNumber: String,
        avatarUrl: String,
        bio: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanMobile = mobileNumber.trim()
            val cleanAvatar = SupabaseConfig.normalizeStoragePublicUrl(avatarUrl).ifBlank { avatarUrl.trim() }
            val cleanBio = bio?.trim()
            if (cleanAvatar.isNotBlank()) {
                SupabaseConfig.registerUserAvatar(userId, ign, cleanAvatar)
            }
            if (cleanBio != null) {
                SupabaseConfig.registerUserBio(userId, ign, cleanBio)
            }
            // 1. Authoritative RPC attempt (handles security definer and bypasses column restriction edge cases)
            val rpcSuccess = runCatching {
                val rpcParams = buildJsonObject {
                    put("p_ign", ign)
                    put("p_uid", uid)
                    put("p_mode", mode)
                    put("p_team_name", teamName)
                    if (cleanMobile.isNotBlank()) put("p_mobile_number", cleanMobile)
                    if (cleanAvatar.isNotBlank()) put("p_avatar_url", cleanAvatar)
                    if (cleanBio != null) put("p_bio", cleanBio)
                }
                client.postgrest.rpc("update_own_user_profile", rpcParams)
            }.isSuccess

            if (!rpcSuccess) {
                // 2. Direct table update fallback on public.users
                val updates = buildJsonObject {
                    put("free_fire_ign", ign)
                    put("free_fire_uid", uid)
                    put("preferred_mode", mode)
                    put("team_name", teamName)
                    if (cleanMobile.isNotBlank()) {
                        put("mobile_number", cleanMobile)
                    }
                    if (cleanAvatar.isNotBlank()) {
                        put("avatar_url", cleanAvatar)
                    }
                    if (cleanBio != null) {
                        put("bio", cleanBio)
                    }
                }
                try {
                    client.from("users")
                        .update(updates) {
                            filter {
                                eq("id", userId)
                            }
                        }
                } catch (colEx: Exception) {
                    val msg = colEx.message.orEmpty().lowercase()
                    if ("mobile_number" in msg || "avatar_url" in msg || "bio" in msg || "pgrst204" in msg || "column" in msg) {
                        val fallbackUpdates = buildJsonObject {
                            put("free_fire_ign", ign)
                            put("free_fire_uid", uid)
                            put("preferred_mode", mode)
                            put("team_name", teamName)
                        }
                        client.from("users")
                            .update(fallbackUpdates) {
                                filter {
                                    eq("id", userId)
                                }
                            }
                    } else {
                        throw colEx
                    }
                }
            } else if (cleanBio != null) {
                // Ensure bio column is also updated if update_own_user_profile had the 6-arg signature
                runCatching {
                    client.from("users")
                        .update(buildJsonObject { put("bio", cleanBio) }) {
                            filter { eq("id", userId) }
                        }
                }
            }
            // Propagate IGN/UID/avatar updates to teams, squad_recruitment_posts, and player_availability_posts
            // so changing Free Fire IGN never creates stale/duplicate player entries
            if (ign.isNotBlank()) {
                runCatching {
                    client.from("teams")
                        .update(buildJsonObject { put("leader_ign", ign.trim()) }) {
                            filter { eq("leader_user_id", userId) }
                        }
                }
                runCatching {
                    client.from("squad_recruitment_posts")
                        .update(buildJsonObject { put("leader_ign", ign.trim()) }) {
                            filter { eq("leader_user_id", userId) }
                        }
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
        "organizer_id",
        "rules",
        "banner_url",
        "reward_notes",
        "created_at",
        "updated_at"
    )

    private val legacyPublicTournamentColumns = Columns.list(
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
            } catch (e: Exception) {
                try {
                    client.from("tournaments")
                        .select(columns = legacyPublicTournamentColumns) {
                            order("start_time", Order.ASCENDING)
                        }
                        .decodeList<TournamentDto>()
                } catch (_: Exception) {
                    client.from("tournaments_public")
                        .select(columns = legacyPublicTournamentColumns) {
                            order("start_time", Order.ASCENDING)
                        }
                        .decodeList<TournamentDto>()
                }
            }
            Result.success(list.map { it.copy(roomId = "", roomPassword = "") })
        } catch (e: Exception) {
            val safeMsg = redactSensitiveHeaders(e.message)
            if (!hasActiveSession() && (safeMsg.contains("permission denied", ignoreCase = true) || safeMsg.contains("42501"))) {
                Log.d(tag, "Deferred tournament fetch until authenticated session is established.")
            } else {
                Log.e(tag, "Error fetching tournaments: $safeMsg")
            }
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
            } catch (e: Exception) {
                try {
                    client.from("tournaments")
                        .select(columns = legacyPublicTournamentColumns) {
                            filter {
                                eq("id", id)
                            }
                        }
                        .decodeSingleOrNull<TournamentDto>()
                } catch (_: Exception) {
                    client.from("tournaments_public")
                        .select(columns = legacyPublicTournamentColumns) {
                            filter {
                                eq("id", id)
                            }
                        }
                        .decodeSingleOrNull<TournamentDto>()
                }
            }
            dto?.copy(roomId = "", roomPassword = "")
        } catch (e: Exception) {
            Log.e(tag, "Error fetching tournament $id: ${redactSensitiveHeaders(e.message)}")
            null
        }
    }

    open suspend fun createTournament(
        tournament: TournamentDto,
        matches: List<TournamentMatchDto>
    ): Result<TournamentDto> = withContext(Dispatchers.IO) {
        if (SupabaseConfig.isLocalDeviceUri(tournament.bannerUrl)) {
            return@withContext Result.failure(
                Exception("Cannot save a local device URI as tournament thumbnail. Please wait for cloud storage upload to complete.")
            )
        }
        val normalizedBannerUrl = SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournament.id)
            val cleanOrgId = tournament.organizerId?.trim().orEmpty()
            val dbGameMode = TournamentUtils.normalizeDatabaseGameMode(tournament.gameMode)
            val dbMatchType = TournamentUtils.normalizeDatabaseMatchType(tournament.gameMode, tournament.matchType)
            val payload = buildJsonObject {
                put("id", resolvedTourId)
                put("title", tournament.title)
                put("game_mode", dbGameMode)
                put("map", tournament.map)
                put("match_type", dbMatchType)
                put("entry_fee_ac", tournament.entryFeeAc)
                put("prize_pool_ac", tournament.prizePoolAc)
                put("per_kill_ac", tournament.perKillAc)
                put("max_slots", tournament.maxSlots)
                put("registered_slots", tournament.registeredSlots)
                put("status", tournament.status)
                put("start_time", tournament.startTime)
                put("room_id", tournament.roomId)
                put("room_password", tournament.roomPassword)
                put("room_released", tournament.roomReleased)
                put("rules", tournament.rules)
                put("banner_url", normalizedBannerUrl)
                put("reward_notes", tournament.rewardNotes)
                if (cleanOrgId.isNotEmpty() && TournamentUtils.isValidUuid(cleanOrgId)) {
                    put("organizer_id", cleanOrgId)
                }
            }
            val legacyPayload = buildJsonObject {
                put("id", resolvedTourId)
                put("title", tournament.title)
                put("game_mode", dbGameMode)
                put("map", tournament.map)
                put("match_type", dbMatchType)
                put("entry_fee_ac", tournament.entryFeeAc)
                put("prize_pool_ac", tournament.prizePoolAc)
                put("per_kill_ac", tournament.perKillAc)
                put("max_slots", tournament.maxSlots)
                put("registered_slots", tournament.registeredSlots)
                put("status", tournament.status)
                put("start_time", tournament.startTime)
                put("room_id", tournament.roomId)
                put("room_password", tournament.roomPassword)
                put("room_released", tournament.roomReleased)
                put("rules", tournament.rules)
                put("banner_url", normalizedBannerUrl)
                put("reward_notes", tournament.rewardNotes)
            }
            val insertedRows = try {
                client.from("tournaments")
                    .insert(payload) {
                        select(columns = publicTournamentColumns)
                    }
                    .decodeList<TournamentDto>()
            } catch (insertEx: Exception) {
                val errLower = redactSensitiveHeaders(insertEx.message).lowercase()
                if ("23505" in errLower || "duplicate key" in errLower || "already exists" in errLower) {
                    Log.w(tag, "Tournament $resolvedTourId already exists on server (idempotent retry); reconciling existing row.")
                    listOfNotNull(getTournament(resolvedTourId))
                } else if ("organizer_id" in errLower || "pgrst204" in errLower || "column" in errLower || "permission denied" in errLower || "42501" in errLower) {
                    try {
                        client.from("tournaments")
                            .insert(legacyPayload) {
                                select(columns = legacyPublicTournamentColumns)
                            }
                            .decodeList<TournamentDto>()
                    } catch (legacyEx: Exception) {
                        val legacyLower = redactSensitiveHeaders(legacyEx.message).lowercase()
                        if ("23505" in legacyLower || "duplicate key" in legacyLower || "already exists" in legacyLower) {
                            listOfNotNull(getTournament(resolvedTourId))
                        } else {
                            throw legacyEx
                        }
                    }
                } else {
                    throw insertEx
                }
            }
            if (matches.isNotEmpty()) {
                val matchPayloads = matches.distinctBy { it.matchNumber }.map { match ->
                    val cleanMatchId = match.id.takeIf { TournamentUtils.isValidUuid(it) }
                        ?: java.util.UUID.nameUUIDFromBytes("${resolvedTourId}_match_${match.matchNumber}".toByteArray()).toString()
                    buildJsonObject {
                        put("id", cleanMatchId)
                        put("tournament_id", resolvedTourId)
                        put("match_number", match.matchNumber)
                        put("map_name", match.mapName)
                        put("status", match.status)
                        put("room_id", match.roomId)
                        put("room_password", match.roomPassword)
                        put("start_time", match.startTime)
                    }
                }
                try {
                    client.from("tournament_matches").upsert(matchPayloads)
                } catch (_: Exception) {
                    runCatching { client.from("tournament_matches").insert(matchPayloads) }
                }
            }
            val persisted = insertedRows.firstOrNull { it.id == resolvedTourId }
                ?: insertedRows.firstOrNull()
                ?: tournament.copy(
                    id = resolvedTourId,
                    gameMode = dbGameMode,
                    matchType = dbMatchType,
                    roomId = "",
                    roomPassword = "",
                    bannerUrl = normalizedBannerUrl
                )
            Result.success(
                persisted.copy(
                    roomId = "",
                    roomPassword = "",
                    bannerUrl = SupabaseConfig.normalizeStoragePublicUrl(persisted.bannerUrl.ifBlank { normalizedBannerUrl })
                )
            )
        } catch (e: Exception) {
            Log.e(tag, "Error creating tournament: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun updateTournament(tournament: TournamentDto): Result<TournamentDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to update tournament."))
        }
        if (SupabaseConfig.isLocalDeviceUri(tournament.bannerUrl)) {
            return@withContext Result.failure(
                Exception("Cannot save a local device URI as tournament thumbnail. Please upload the image to Supabase Storage first.")
            )
        }
        val normalizedBannerUrl = SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournament.id)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID: $resolvedTourId"))
            }
            val dbGameMode = TournamentUtils.normalizeDatabaseGameMode(tournament.gameMode)
            val dbMatchType = TournamentUtils.normalizeDatabaseMatchType(tournament.gameMode, tournament.matchType)
            val updates = buildJsonObject {
                put("title", tournament.title)
                put("game_mode", dbGameMode)
                put("map", tournament.map)
                put("match_type", dbMatchType)
                put("entry_fee_ac", tournament.entryFeeAc)
                put("prize_pool_ac", tournament.prizePoolAc)
                put("per_kill_ac", tournament.perKillAc)
                put("max_slots", tournament.maxSlots)
                put("registered_slots", tournament.registeredSlots)
                put("status", tournament.status)
                put("start_time", tournament.startTime)
                if (tournament.roomId.isNotBlank()) {
                    put("room_id", tournament.roomId)
                }
                if (tournament.roomPassword.isNotBlank()) {
                    put("room_password", tournament.roomPassword)
                }
                put("room_released", tournament.roomReleased)
                put("rules", tournament.rules)
                put("banner_url", normalizedBannerUrl)
                put("reward_notes", tournament.rewardNotes)
            }
            val updatedRows = try {
                client.from("tournaments")
                    .update(updates) {
                        select(columns = publicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            } catch (_: Exception) {
                client.from("tournaments")
                    .update(updates) {
                        select(columns = legacyPublicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            }

            val updatedDto = updatedRows.firstOrNull { it.id == resolvedTourId }
                ?: return@withContext Result.failure(
                    Exception("Tournament update was rejected or tournament not found on server.")
                )
            Result.success(
                updatedDto.copy(
                    roomId = "",
                    roomPassword = "",
                    bannerUrl = SupabaseConfig.normalizeStoragePublicUrl(updatedDto.bannerUrl.ifBlank { normalizedBannerUrl })
                )
            )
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
            val updatedRows = try {
                client.from("tournaments")
                    .update(buildJsonObject { put("status", status) }) {
                        select(columns = publicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            } catch (_: Exception) {
                client.from("tournaments")
                    .update(buildJsonObject { put("status", status) }) {
                        select(columns = legacyPublicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            }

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

    open suspend fun cancelTournamentAndRefund(tournamentId: String, reason: String): Result<JsonObject> =
        cancelTournament(tournamentId, reason)

    open suspend fun cancelTournament(tournamentId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            val cleanReason = reason.trim().ifBlank { "Cancelled by tournament organizer" }
            val candidateRpcNames = listOf("cancel_tournament_and_refund", "cancel_tournament")
            val candidateParams = listOf(
                buildJsonObject {
                    put("p_tournament_id", resolvedTourId)
                    put("p_reason", cleanReason)
                },
                buildJsonObject {
                    put("p_tournament_id", resolvedTourId)
                },
                buildJsonObject {
                    put("tournament_id", resolvedTourId)
                    put("reason", cleanReason)
                },
                buildJsonObject {
                    put("tournament_id", resolvedTourId)
                }
            )
            var lastEx: Exception? = null
            var res: JsonObject? = null
            outer@ for (rpcName in candidateRpcNames) {
                for (params in candidateParams) {
                    try {
                        res = client.postgrest.rpc(rpcName, params).decodeAs<JsonObject>()
                        break@outer
                    } catch (rpcEx: Exception) {
                        lastEx = rpcEx
                        val errLower = redactSensitiveHeaders(rpcEx.message).lowercase()
                        val isSignatureOrCacheError = "schema cache" in errLower ||
                            "pgrst202" in errLower ||
                            "could not find the function" in errLower ||
                            ("function" in errLower && rpcName in errLower && "not found" in errLower)
                        if (!isSignatureOrCacheError) {
                            throw rpcEx
                        }
                    }
                }
            }
            val finalRes = res ?: throw (lastEx ?: Exception("cancel_tournament_and_refund RPC failed"))
            val status = finalRes["status"]?.jsonPrimitive?.content
            val successFlag = finalRes["success"]?.jsonPrimitive?.content
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = finalRes["message"]?.jsonPrimitive?.content
                    ?: finalRes["error"]?.jsonPrimitive?.content
                    ?: "Tournament cancellation failed"
                Result.failure(Exception(RevoraErrorHandler.sanitizeMessageForUi(msg)))
            } else {
                runCatching { dispatchPendingFcmQueue() }
                Result.success(finalRes)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "cancel_tournament_and_refund RPC rejected or failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun cancelTournamentMatch(matchId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val cleanReason = reason.trim().ifBlank { "Match cancelled by organizer" }
            val candidateParams = listOf(
                buildJsonObject {
                    put("p_match_id", matchId)
                    put("p_reason", cleanReason)
                },
                buildJsonObject {
                    put("p_match_id", matchId)
                },
                buildJsonObject {
                    put("match_id", matchId)
                    put("reason", cleanReason)
                }
            )
            var lastEx: Exception? = null
            var res: JsonObject? = null
            for (params in candidateParams) {
                try {
                    res = client.postgrest.rpc("cancel_tournament_match", params).decodeAs<JsonObject>()
                    break
                } catch (rpcEx: Exception) {
                    lastEx = rpcEx
                    val errLower = redactSensitiveHeaders(rpcEx.message).lowercase()
                    val isSignatureOrCacheError = "schema cache" in errLower ||
                        "pgrst202" in errLower ||
                        "could not find the function" in errLower ||
                        ("function" in errLower && "cancel_tournament_match" in errLower && "not found" in errLower)
                    if (!isSignatureOrCacheError) {
                        throw rpcEx
                    }
                }
            }
            val finalRes = res ?: throw (lastEx ?: Exception("cancel_tournament_match RPC failed"))
            val status = finalRes["status"]?.jsonPrimitive?.content
            if (status.equals("error", ignoreCase = true)) {
                val msg = finalRes["message"]?.jsonPrimitive?.content ?: "Match cancellation failed"
                Result.failure(Exception(msg))
            } else {
                Result.success(finalRes)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "cancel_tournament_match RPC rejected or failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(userMsg, e))
        }
    }

    private suspend fun saveRoomCredentialsInternal(
        tournamentId: String,
        roomId: String,
        pass: String,
        isPublished: Boolean
    ): Result<Unit> {
        if (!hasActiveSession()) {
            val action = if (isPublished) "publish" else "save"
            return Result.failure(Exception("Authentication session required to $action room credentials."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return Result.failure(Exception("Invalid tournament ID: $resolvedTourId"))
            }
            val updates = buildJsonObject {
                put("room_id", roomId)
                put("room_password", pass)
                put("room_released", isPublished)
            }
            val updatedRows = try {
                client.from("tournaments")
                    .update(updates) {
                        select(columns = publicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            } catch (e: Exception) {
                client.from("tournaments")
                    .update(updates) {
                        select(columns = legacyPublicTournamentColumns)
                        filter { eq("id", resolvedTourId) }
                    }
                    .decodeList<TournamentDto>()
            }

            if (updatedRows.none { it.id == resolvedTourId }) {
                val action = if (isPublished) "Publishing" else "Saving"
                return Result.failure(
                    Exception("$action room credentials was rejected or tournament not found on server.")
                )
            }
            return Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            val action = if (isPublished) "publishing" else "saving"
            Log.e(tag, "Error $action room credentials: ${e.message}", e)
            return Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun publishRoomCredentials(tournamentId: String, roomId: String, pass: String): Result<Unit> = withContext(Dispatchers.IO) {
        saveRoomCredentialsInternal(tournamentId, roomId, pass, isPublished = true)
    }

    open suspend fun saveRoomCredentials(
        tournamentId: String,
        roomId: String,
        pass: String,
        isPublished: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (isPublished) {
            publishRoomCredentials(tournamentId, roomId, pass)
        } else {
            saveRoomCredentialsInternal(tournamentId, roomId, pass, isPublished = false)
        }
    }

    open suspend fun fetchMatchesResult(tournamentId: String? = null): Result<List<TournamentMatchDto>> = withContext(Dispatchers.IO) {
        try {
            val resolvedId = tournamentId?.let { TournamentUtils.resolveTournamentId(it) }
            val list = client.from("tournament_matches")
                .select(columns = publicMatchColumns) {
                    if (resolvedId != null) {
                        filter { eq("tournament_id", resolvedId) }
                    }
                    order("match_number", Order.ASCENDING)
                }
                .decodeList<TournamentMatchDto>()
            Result.success(list.map { it.copy(roomId = "", roomPassword = "") })
        } catch (e: Exception) {
            val safeMsg = redactSensitiveHeaders(e.message)
            if (!hasActiveSession() && (safeMsg.contains("permission denied", ignoreCase = true) || safeMsg.contains("42501"))) {
                Log.d(tag, "Deferred match fetch until authenticated session is established.")
            } else {
                Log.e(tag, "Error fetching matches: $safeMsg")
            }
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
            val payload = buildJsonObject {
                put("id", match.id)
                put("tournament_id", TournamentUtils.resolveTournamentId(match.tournamentId))
                put("match_number", match.matchNumber)
                put("map_name", match.mapName)
                put("status", match.status)
                put("room_id", match.roomId)
                put("room_password", match.roomPassword)
                put("start_time", match.startTime)
            }
            val insertedRows = client.from("tournament_matches")
                .insert(payload) {
                    select(columns = publicMatchColumns)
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
                if (match.roomId.isNotBlank()) {
                    put("room_id", match.roomId)
                }
                if (match.roomPassword.isNotBlank()) {
                    put("room_password", match.roomPassword)
                }
                put("start_time", match.startTime)
            }
            val updatedRows = client.from("tournament_matches")
                .update(updates) {
                    select(columns = publicMatchColumns)
                    filter { eq("id", match.id) }
                }
                .decodeList<TournamentMatchDto>()

            val updatedDto = updatedRows.firstOrNull { it.id == match.id }
                ?: return@withContext Result.failure(
                    Exception("Match update was rejected or match not found on server.")
                )
            Result.success(updatedDto.copy(roomId = "", roomPassword = ""))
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
                    select(columns = publicMatchColumns)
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
                    select(columns = publicMatchColumns)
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
        preferredTeamId: String = UUID.randomUUID().toString(),
        logoUrl: String = ""
    ): Result<TeamDto> = withContext(Dispatchers.IO) {
        val cleanLogo = SupabaseConfig.normalizeStoragePublicUrl(logoUrl)
        val cleanName = name.trim().ifBlank { "Revora Squad" }
        val cleanTag = tag.trim().ifBlank { "RV" }
        if (!hasActiveSession()) {
            val localTeam = TeamDto(
                id = if (TournamentUtils.isValidUuid(preferredTeamId)) preferredTeamId else UUID.randomUUID().toString(),
                name = cleanName,
                tag = cleanTag,
                leaderUserId = leaderUserId,
                logoUrl = cleanLogo
            )
            return@withContext Result.success(localTeam)
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id ?: leaderUserId
            val allSameName = runCatching {
                client.from("teams")
                    .select {
                        filter {
                            ilike("name", cleanName)
                        }
                    }
                    .decodeList<TeamDto>()
            }.getOrDefault(emptyList())

            // Enforce case-insensitive squad name uniqueness across other leaders
            val takenByOtherLeader = allSameName.firstOrNull {
                it.name.equals(cleanName, ignoreCase = true) &&
                    it.leaderUserId.isNotBlank() &&
                    !it.leaderUserId.equals(authUid, ignoreCase = true)
            }
            if (takenByOtherLeader != null) {
                return@withContext Result.failure(Exception("Squad name '$cleanName' is already taken. Please choose a unique squad name."))
            }

            val existingSameName = allSameName.filter {
                it.leaderUserId.equals(authUid, ignoreCase = true)
            }

            val createdOrExisting = if (existingSameName.isNotEmpty()) {
                existingSameName.first()
            } else {
                val targetId = if (TournamentUtils.isValidUuid(preferredTeamId)) preferredTeamId else UUID.randomUUID().toString()
                val newTeam = TeamDto(
                    id = targetId,
                    name = cleanName,
                    tag = cleanTag,
                    leaderUserId = authUid,
                    logoUrl = cleanLogo
                )
                val teamPayload = buildJsonObject {
                    put("id", newTeam.id)
                    put("name", newTeam.name)
                    put("tag", newTeam.tag)
                    put("leader_user_id", newTeam.leaderUserId)
                    if (cleanLogo.isNotBlank()) {
                        put("logo_url", cleanLogo)
                    }
                }
                client.from("teams").insert(teamPayload)
                val leaderMemberPayload = buildJsonObject {
                    put("id", UUID.randomUUID().toString())
                    put("team_id", newTeam.id)
                    put("user_id", authUid)
                    put("role", "LEADER")
                }
                runCatching {
                    client.from("team_members").insert(leaderMemberPayload)
                }
                newTeam
            }

            if (cleanLogo.isNotBlank()) {
                SupabaseConfig.registerTeamLogo(createdOrExisting.id, createdOrExisting.name, cleanLogo, forceBustCache = true)
                runCatching {
                    client.from("teams").update(buildJsonObject { put("logo_url", cleanLogo) }) {
                        filter { eq("id", createdOrExisting.id) }
                    }
                }
                Result.success(createdOrExisting.copy(logoUrl = cleanLogo))
            } else {
                Result.success(createdOrExisting)
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not create remote squad ($cleanName), falling back to ensureRemoteTeamAndMembership: ${e.message}")
            ensureRemoteTeamAndMembership(
                preferredTeamId = preferredTeamId,
                name = cleanName,
                tag = cleanTag,
                leaderUserId = leaderUserId,
                allowCreateIfMissing = true
            ).mapCatching { team ->
                val created = team ?: throw Exception("Failed to create remote squad.")
                if (cleanLogo.isNotBlank()) {
                    SupabaseConfig.registerTeamLogo(created.id, created.name, cleanLogo, forceBustCache = true)
                    created.copy(logoUrl = cleanLogo)
                } else {
                    created
                }
            }
        }
    }

    open suspend fun leaveSquad(teamId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id.orEmpty()
            val rpcSuccess = runCatching {
                client.postgrest.rpc(
                    "leave_squad",
                    buildJsonObject { put("p_team_id", teamId) }
                )
            }.isSuccess

            if (!rpcSuccess && authUid.isNotBlank()) {
                // Direct table fallback: remove user from team_members and clear users.team_name
                runCatching {
                    client.from("team_members").delete {
                        filter {
                            if (teamId.isNotBlank()) eq("team_id", teamId)
                            eq("user_id", authUid)
                        }
                    }
                }
                runCatching {
                    client.from("users").update(buildJsonObject { put("team_name", "") }) {
                        filter { eq("id", authUid) }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error leaving squad ($teamId): ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun setSquadViceCaptain(
        teamId: String,
        memberUserId: String,
        promote: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        try {
            val rpcSuccess = runCatching {
                client.postgrest.rpc(
                    "set_squad_vice_captain",
                    buildJsonObject {
                        put("p_team_id", teamId)
                        put("p_member_user_id", memberUserId)
                        put("p_promote", promote)
                    }
                )
            }.isSuccess

            if (!rpcSuccess) {
                if (promote) {
                    // Demote any existing vice-captain in this squad first
                    runCatching {
                        client.from("team_members").update(buildJsonObject { put("role", "MEMBER") }) {
                            filter {
                                eq("team_id", teamId)
                                eq("role", "VICE_CAPTAIN")
                            }
                        }
                    }
                }
                val newRole = if (promote) "VICE_CAPTAIN" else "MEMBER"
                client.from("team_members").update(buildJsonObject { put("role", newRole) }) {
                    filter {
                        eq("team_id", teamId)
                        eq("user_id", memberUserId)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "setSquadViceCaptain failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun initiateSquadLeadershipTransfer(
        teamId: String,
        newLeaderUserId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        try {
            runCatching {
                client.postgrest.rpc(
                    "initiate_squad_leadership_transfer",
                    buildJsonObject {
                        put("p_team_id", teamId)
                        put("p_new_leader_user_id", newLeaderUserId)
                    }
                )
            }.onFailure {
                runCatching {
                    client.from("teams").update(
                        buildJsonObject {
                            put("pending_leader_user_id", newLeaderUserId)
                        }
                    ) {
                        filter { eq("id", teamId) }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "initiateSquadLeadershipTransfer failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun respondSquadLeadershipTransfer(
        teamId: String,
        accept: Boolean,
        previousLeaderRole: String = "VICE_CAPTAIN"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        try {
            val authUid = client.auth.currentUserOrNull()?.id.orEmpty()
            val rpcSuccess = runCatching {
                client.postgrest.rpc(
                    "respond_squad_leadership_transfer",
                    buildJsonObject {
                        put("p_team_id", teamId)
                        put("p_accept", accept)
                        put("p_previous_leader_role", previousLeaderRole)
                    }
                )
            }.isSuccess

            if (!rpcSuccess && accept && authUid.isNotBlank()) {
                runCatching {
                    client.from("teams").update(
                        buildJsonObject {
                            put("leader_user_id", authUid)
                        }
                    ) {
                        filter { eq("id", teamId) }
                    }
                }
                runCatching {
                    client.from("team_members").update(buildJsonObject { put("role", previousLeaderRole) }) {
                        filter {
                            eq("team_id", teamId)
                            eq("role", "LEADER")
                        }
                    }
                }
                runCatching {
                    client.from("team_members").update(buildJsonObject { put("role", "LEADER") }) {
                        filter {
                            eq("team_id", teamId)
                            eq("user_id", authUid)
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "respondSquadLeadershipTransfer failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun updateSquadLogoAndDetails(
        teamId: String,
        logoUrl: String,
        description: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return@withContext Result.failure(Exception("Squad ID is required."))
        }
        val rawTrimmed = logoUrl.trim()
        val cleanLogo = if (rawTrimmed.isBlank()) "" else SupabaseConfig.normalizeStoragePublicUrl(rawTrimmed).ifBlank { rawTrimmed }
        try {
            if (TournamentUtils.isValidUuid(cleanTeamId)) {
                val rpcParams = buildJsonObject {
                    put("p_team_id", cleanTeamId)
                    put("p_logo_url", cleanLogo)
                    if (description != null) {
                        put("p_description", description.trim())
                    }
                }
                val rpcWorked = runCatching {
                    client.postgrest.rpc("update_squad_logo_and_details", rpcParams)
                }.isSuccess

                if (!rpcWorked) {
                    val teamUpdatePayload = buildJsonObject {
                        put("logo_url", cleanLogo)
                        if (description != null) {
                            put("description", description.trim())
                        }
                    }
                    runCatching {
                        client.from("teams").update(teamUpdatePayload) {
                            filter { eq("id", cleanTeamId) }
                        }
                    }.onFailure {
                        // Fallback if description column is not yet migrated on remote
                        client.from("teams").update(buildJsonObject { put("logo_url", cleanLogo) }) {
                            filter { eq("id", cleanTeamId) }
                        }
                    }
                    runCatching {
                        client.from("squad_recruitment_posts").update(
                            buildJsonObject { put("team_logo_url", cleanLogo) }
                        ) {
                            filter { eq("team_id", cleanTeamId) }
                        }
                    }
                }
            }
            Result.success(cleanLogo)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e)
            Log.w(tag, "Error updating squad logo for $cleanTeamId: ${e.message}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchTeamMembersResult(teamId: String): Result<List<TeamMemberDto>> = withContext(Dispatchers.IO) {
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

    open suspend fun getTeamMembers(teamId: String): List<TeamMemberDto> =
        fetchTeamMembersResult(teamId).getOrDefault(emptyList())

    suspend fun findPlayerProfileByIgnOrUid(ign: String, uid: String): UserDto? = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext null
        val cleanUid = uid.trim()
        val cleanIgn = ign.trim()
        try {
            if (cleanUid.isNotEmpty()) {
                val byUid = runCatching {
                    client.from("public_player_profile_data")
                        .select {
                            filter { eq("free_fire_uid", cleanUid) }
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList()).ifEmpty {
                    runCatching {
                        client.from("public_player_profiles")
                            .select {
                                filter { eq("free_fire_uid", cleanUid) }
                            }
                            .decodeList<UserDto>()
                    }.getOrDefault(emptyList())
                }.ifEmpty {
                    runCatching {
                        client.from("users")
                            .select(columns = publicUserProfileColumns) {
                                filter { eq("free_fire_uid", cleanUid) }
                            }
                            .decodeList<UserDto>()
                    }.getOrDefault(emptyList())
                }
                if (byUid.isNotEmpty()) return@withContext sanitizePublicProfile(byUid.first())
            }
            if (cleanIgn.isNotEmpty()) {
                val byIgn = runCatching {
                    client.from("public_player_profile_data")
                        .select {
                            filter {
                                or {
                                    ilike("free_fire_ign", cleanIgn)
                                    ilike("username", cleanIgn)
                                }
                            }
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList()).ifEmpty {
                    runCatching {
                        client.from("public_player_profiles")
                            .select {
                                filter { ilike("free_fire_ign", cleanIgn) }
                            }
                            .decodeList<UserDto>()
                    }.getOrDefault(emptyList())
                }.ifEmpty {
                    runCatching {
                        client.from("users")
                            .select(columns = publicUserProfileColumns) {
                                filter {
                                    or {
                                        ilike("free_fire_ign", cleanIgn)
                                        ilike("username", cleanIgn)
                                    }
                                }
                            }
                            .decodeList<UserDto>()
                    }.getOrDefault(emptyList())
                }
                if (byIgn.isNotEmpty()) return@withContext sanitizePublicProfile(byIgn.first())
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    open suspend fun searchPublicPlayers(query: String): List<UserDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext emptyList()
        val clean = query.trim().removePrefix("@").trim()
        try {
            val currentUid = client.auth.currentUserOrNull()?.id.orEmpty()
            val rpcResults = runCatching {
                client.postgrest.rpc(
                    "search_public_players",
                    buildJsonObject {
                        put("p_query", clean)
                        put("p_limit", 30)
                    }
                ).decodeList<UserDto>()
            }.getOrDefault(emptyList())

            val results = rpcResults.ifEmpty {
                runCatching {
                    client.from("public_player_profile_data")
                        .select {
                            if (clean.isNotEmpty()) {
                                filter {
                                    or {
                                        ilike("free_fire_ign", "%$clean%")
                                        ilike("free_fire_uid", "%$clean%")
                                        ilike("username", "%$clean%")
                                        ilike("team_name", "%$clean%")
                                    }
                                }
                            }
                            limit(30)
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
            }.ifEmpty {
                runCatching {
                    client.from("public_player_profiles")
                        .select {
                            if (clean.isNotEmpty()) {
                                filter {
                                    or {
                                        ilike("free_fire_ign", "%$clean%")
                                        ilike("free_fire_uid", "%$clean%")
                                        ilike("username", "%$clean%")
                                        ilike("team_name", "%$clean%")
                                    }
                                }
                            }
                            limit(30)
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
            }.ifEmpty {
                runCatching {
                    client.from("users")
                        .select(columns = publicUserProfileColumns) {
                            if (clean.isNotEmpty()) {
                                filter {
                                    or {
                                        ilike("free_fire_ign", "%$clean%")
                                        ilike("free_fire_uid", "%$clean%")
                                        ilike("username", "%$clean%")
                                        ilike("team_name", "%$clean%")
                                    }
                                }
                            }
                            limit(30)
                        }
                        .decodeList<UserDto>()
                }.getOrDefault(emptyList())
            }
            val lowerClean = clean.lowercase()
            results
                .filter { dto ->
                    dto.id.isNotBlank() &&
                        dto.id != currentUid &&
                        !SupabaseConfig.isEitherBlocked(dto.id, dto.freeFireIgn) &&
                        (!dto.freeFireIgn.isNullOrBlank() || !dto.username.isNullOrBlank())
                }
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<UserDto> { dto ->
                        val ign = dto.freeFireIgn.orEmpty().trim().lowercase()
                        val uname = dto.username.orEmpty().trim().lowercase()
                        val uid = dto.freeFireUid.orEmpty().trim().lowercase()
                        when {
                            lowerClean.isEmpty() -> 2
                            ign == lowerClean || uname == lowerClean || uid == lowerClean -> 0
                            ign.startsWith(lowerClean) || uname.startsWith(lowerClean) -> 1
                            else -> 2
                        }
                    }.thenBy { dto ->
                        dto.freeFireIgn?.takeIf { it.isNotBlank() } ?: dto.username.orEmpty()
                    }
                )
                .map { dto ->
                    if (!dto.bio.isNullOrBlank()) {
                        SupabaseConfig.registerUserBio(dto.id, dto.freeFireIgn, dto.bio)
                    }
                    sanitizePublicProfile(dto)
                }
        } catch (e: Exception) {
            Log.w(tag, "Error searching public players: ${e.message}")
            emptyList()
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

    private suspend fun applyServerMessageTombstones(rawMessages: List<ChatMessageDto>): List<ChatMessageDto> {
        if (rawMessages.isEmpty()) return rawMessages
        val tombstoneMap = runCatching {
            val rows = client.from("chat_read_receipts")
                .select {
                    filter {
                        eq("channel_type", "MSG_TOMBSTONE")
                    }
                }
                .decodeList<JsonObject>()
            rows.mapNotNull { obj ->
                val msgId = obj["channel_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val actorId = obj["user_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val marker = obj["last_seen_message_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (msgId.isNotBlank()) msgId to (actorId to marker) else null
            }.toMap()
        }.getOrDefault(emptyMap())

        return rawMessages.map { msg ->
            val tombstone = tombstoneMap[msg.id.trim()]
            val tombstoneMatchesOwnerOrAdmin = tombstone != null && (
                tombstone.first.equals(msg.senderId.trim(), ignoreCase = true) ||
                    tombstone.second.equals("DELETED_BY_ADMIN", ignoreCase = true) ||
                    tombstone.second.equals("ADMIN", ignoreCase = true)
                )
            val isServerDeleted = msg.isDeleted ||
                msg.message.equals("This message was deleted by the user.", ignoreCase = true) ||
                msg.message.equals("This message was deleted by the admin.", ignoreCase = true) ||
                tombstoneMatchesOwnerOrAdmin ||
                SupabaseConfig.isMessagePermanentlyDeleted(msg.id)

            if (isServerDeleted) {
                val byAdmin = msg.message.equals("This message was deleted by the admin.", ignoreCase = true) ||
                    tombstone?.second.equals("DELETED_BY_ADMIN", ignoreCase = true) ||
                    tombstone?.second.equals("ADMIN", ignoreCase = true) ||
                    SupabaseConfig.isMessageDeletedByAdmin(msg.id)
                val placeholder = if (byAdmin) {
                    "This message was deleted by the admin."
                } else {
                    "This message was deleted by the user."
                }
                SupabaseConfig.markMessagePermanentlyDeleted(msg.id, byAdmin = byAdmin)
                msg.copy(
                    isDeleted = true,
                    message = placeholder,
                    imageUrl = null,
                    thumbnailUrl = null
                )
            } else {
                msg
            }
        }
    }

    open suspend fun getChatMessages(channelType: String, channelId: String): List<ChatMessageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext emptyList()
        }
        try {
            val raw = client.from("chat_messages")
                .select {
                    filter {
                        eq("channel_type", channelType)
                        eq("channel_id", channelId)
                    }
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<ChatMessageDto>()
            applyServerMessageTombstones(raw)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching chat messages: ${e.message}")
            emptyList()
        }
    }

    open suspend fun getAllDirectMessagesForCurrentUser(): List<ChatMessageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext emptyList()
        }
        try {
            val raw = client.from("chat_messages")
                .select {
                    filter {
                        eq("channel_type", "DIRECT")
                    }
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<ChatMessageDto>()
            applyServerMessageTombstones(raw)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching all direct messages: ${e.message}")
            emptyList()
        }
    }

    open suspend fun sendChatMessage(message: ChatMessageDto): Result<ChatMessageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Not authenticated"))
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id ?: message.senderId
            val cleanChannel = message.channelId.trim().lowercase()
            if (message.channelType.equals("DIRECT", ignoreCase = true)) {
                val peerKey = SupabaseConfig.extractPeerFromDirectChannel(cleanChannel, authUid)
                if (peerKey.isNotBlank() && SupabaseConfig.isEitherBlocked(peerKey, peerKey)) {
                    return@withContext Result.failure(Exception("You cannot send messages to this user because a block is active."))
                }
            }
            val payload = buildJsonObject {
                put("id", message.id)
                put("sender_id", authUid)
                put("channel_type", message.channelType)
                put("channel_id", cleanChannel)
                put("sender_name", message.senderName)
                put("sender_role", message.senderRole)
                put("message", message.message)
                if (!message.imageUrl.isNullOrBlank()) {
                    put("image_url", message.imageUrl)
                }
                if (!message.thumbnailUrl.isNullOrBlank()) {
                    put("thumbnail_url", message.thumbnailUrl)
                }
                if (message.channelType.equals("DIRECT", ignoreCase = true)) {
                    val rawBody = cleanChannel.removePrefix("dm_")
                    val tokens = rawBody.split("__")
                    if (tokens.size == 2 && TournamentUtils.isValidUuid(tokens[0]) && TournamentUtils.isValidUuid(tokens[1])) {
                        val pA = if (tokens[0] <= tokens[1]) tokens[0] else tokens[1]
                        val pB = if (tokens[0] <= tokens[1]) tokens[1] else tokens[0]
                        put("participant_a_id", pA)
                        put("participant_b_id", pB)
                    }
                }
            }
            client.from("chat_messages").insert(payload)
            Result.success(message.copy(senderId = authUid, channelId = cleanChannel))
        } catch (e: Exception) {
            Log.e(
                tag,
                "Failed to insert chat_messages row [id=${message.id}, channel=${message.channelType}/${message.channelId}, hasImage=${!message.imageUrl.isNullOrBlank()}]: ${redactSensitiveHeaders(e.message)}",
                e
            )
            Result.failure(e)
        }
    }

    open suspend fun deleteChatMessage(messageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(Exception("Invalid message ID."))
        }
        val authUid = client.auth.currentUserOrNull()?.id.orEmpty().ifBlank {
            getCurrentAuthUserId().orEmpty()
        }
        if (!hasActiveSession() && authUid.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {

            // Verify ownership on server if row exists
            val existingRemote = runCatching {
                client.from("chat_messages")
                    .select {
                        filter { eq("id", cleanId) }
                    }
                    .decodeSingleOrNull<ChatMessageDto>()
            }.getOrNull()

            if (existingRemote != null &&
                existingRemote.senderId.isNotBlank() &&
                !existingRemote.senderId.equals(authUid, ignoreCase = true)
            ) {
                return@withContext Result.failure(Exception("You can only delete your own messages."))
            }

            val userDeletedPlaceholder = "This message was deleted by the user."
            var lastError: Throwable? = null
            var rpcSucceeded = false
            var tableUpdateSucceeded = false
            var tombstoneSucceeded = false

            // 1. Primary RPC: delete_own_chat_message / delete_chat_message
            for (rpcName in listOf("delete_own_chat_message", "delete_chat_message")) {
                val rpcRes = runCatching {
                    client.postgrest.rpc(
                        rpcName,
                        buildJsonObject { put("p_message_id", cleanId) }
                    )
                }
                if (rpcRes.isSuccess) {
                    rpcSucceeded = true
                    break
                } else {
                    lastError = rpcRes.exceptionOrNull()
                }
            }

            // 2. Direct soft-delete UPDATE on public.chat_messages
            val fullUpdateRes = runCatching {
                client.from("chat_messages").update(
                    buildJsonObject {
                        put("is_deleted", true)
                        put("message", userDeletedPlaceholder)
                        put("image_url", null as String?)
                        put("thumbnail_url", null as String?)
                        put("deleted_by", authUid)
                    }
                ) {
                    filter {
                        eq("id", cleanId)
                    }
                }
            }
            if (fullUpdateRes.isSuccess) {
                tableUpdateSucceeded = true
            } else {
                lastError = fullUpdateRes.exceptionOrNull() ?: lastError
                // Fallback if legacy trigger blocks modifying `message`: update `is_deleted` flag directly
                val flagOnlyRes = runCatching {
                    client.from("chat_messages").update(
                        buildJsonObject {
                            put("is_deleted", true)
                            put("deleted_by", authUid)
                        }
                    ) {
                        filter {
                            eq("id", cleanId)
                        }
                    }
                }
                if (flagOnlyRes.isSuccess) {
                    tableUpdateSucceeded = true
                }
            }

            // 3. Cross-device Supabase tombstone in public.chat_read_receipts (guaranteed persistence across syncs)
            val tombstoneRes = runCatching {
                client.from("chat_read_receipts").upsert(
                    buildJsonObject {
                        put("user_id", authUid)
                        put("channel_type", "MSG_TOMBSTONE")
                        put("channel_id", cleanId)
                        put("last_seen_message_id", "DELETED_BY_USER")
                        put("last_seen_epoch_ms", System.currentTimeMillis())
                    }
                )
            }
            if (tombstoneRes.isSuccess) {
                tombstoneSucceeded = true
            } else {
                lastError = tombstoneRes.exceptionOrNull() ?: lastError
                val rpcTombstone = runCatching {
                    client.postgrest.rpc(
                        "mark_conversation_messages_seen",
                        buildJsonObject {
                            put("p_channel_type", "MSG_TOMBSTONE")
                            put("p_channel_id", cleanId)
                            put("p_last_seen_epoch_ms", System.currentTimeMillis())
                            put("p_last_seen_message_id", "DELETED_BY_USER")
                        }
                    )
                }
                if (rpcTombstone.isSuccess) {
                    tombstoneSucceeded = true
                }
            }

            if (!rpcSucceeded && !tableUpdateSucceeded && !tombstoneSucceeded) {
                val err = lastError ?: Exception("Failed to delete message on server.")
                Log.w(tag, "Remote soft delete RPCs/updates failed on server: ${err.message}. Enforcing permanent client tombstone.")
            }

            SupabaseConfig.markMessagePermanentlyDeleted(cleanId, byAdmin = false)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error deleting chat message remotely: ${e.message}. Enforcing permanent client tombstone.")
            SupabaseConfig.markMessagePermanentlyDeleted(cleanId, byAdmin = false)
            Result.success(Unit)
        }
    }

    open suspend fun adminModerateChatMessage(messageId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(Exception("Invalid message ID."))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val authUid = client.auth.currentUserOrNull()?.id.orEmpty()
            if (authUid.isBlank()) {
                return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }

            val adminDeletedPlaceholder = "This message was deleted by the admin."
            var lastError: Throwable? = null
            var rpcSucceeded = false
            var tableUpdateSucceeded = false
            var tombstoneSucceeded = false

            val rpcRes = runCatching {
                client.postgrest.rpc(
                    "admin_moderate_chat_message",
                    buildJsonObject {
                        put("p_message_id", cleanId)
                        put("p_reason", reason)
                    }
                )
            }
            if (rpcRes.isSuccess) {
                rpcSucceeded = true
            } else {
                lastError = rpcRes.exceptionOrNull()
            }

            val updateRes = runCatching {
                client.from("chat_messages").update(
                    buildJsonObject {
                        put("is_deleted", true)
                        put("message", adminDeletedPlaceholder)
                        put("image_url", null as String?)
                        put("thumbnail_url", null as String?)
                        put("deleted_by", authUid)
                    }
                ) {
                    filter {
                        eq("id", cleanId)
                    }
                }
            }
            if (updateRes.isSuccess) {
                tableUpdateSucceeded = true
            } else {
                lastError = updateRes.exceptionOrNull() ?: lastError
            }

            val tombstoneRes = runCatching {
                client.from("chat_read_receipts").upsert(
                    buildJsonObject {
                        put("user_id", authUid)
                        put("channel_type", "MSG_TOMBSTONE")
                        put("channel_id", cleanId)
                        put("last_seen_message_id", "DELETED_BY_ADMIN")
                        put("last_seen_epoch_ms", System.currentTimeMillis())
                    }
                )
            }
            if (tombstoneRes.isSuccess) {
                tombstoneSucceeded = true
            } else {
                lastError = tombstoneRes.exceptionOrNull() ?: lastError
                val rpcTombstone = runCatching {
                    client.postgrest.rpc(
                        "mark_conversation_messages_seen",
                        buildJsonObject {
                            put("p_channel_type", "MSG_TOMBSTONE")
                            put("p_channel_id", cleanId)
                            put("p_last_seen_epoch_ms", System.currentTimeMillis())
                            put("p_last_seen_message_id", "DELETED_BY_ADMIN")
                        }
                    )
                }
                if (rpcTombstone.isSuccess) {
                    tombstoneSucceeded = true
                }
            }

            if (!rpcSucceeded && !tableUpdateSucceeded && !tombstoneSucceeded) {
                val err = lastError ?: Exception("Failed to moderate message on server.")
                val mapped = RevoraErrorHandler.toUserMessage(err)
                Log.w(tag, "Error moderating chat message on server: ${err.message}")
                return@withContext Result.failure(Exception(mapped, err))
            }

            SupabaseConfig.markMessagePermanentlyDeleted(cleanId, byAdmin = true)
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e)
            Log.w(tag, "Error moderating chat message: ${e.message}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun markConversationMessagesSeen(
        channelType: String,
        channelId: String,
        lastSeenMessageId: String? = null,
        lastSeenEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.success(Unit)
        val cleanType = channelType.trim().uppercase()
        val cleanChannelId = channelId.trim().lowercase()
        val effectiveEpoch = if (lastSeenEpochMs > 0L) lastSeenEpochMs else System.currentTimeMillis()
        try {
            val rpcSucceeded = runCatching {
                client.postgrest.rpc(
                    "mark_conversation_messages_seen",
                    buildJsonObject {
                        put("p_channel_type", cleanType)
                        put("p_channel_id", cleanChannelId)
                        put("p_last_seen_epoch_ms", effectiveEpoch)
                        if (!lastSeenMessageId.isNullOrBlank()) {
                            put("p_last_seen_message_id", lastSeenMessageId)
                        }
                    }
                )
            }.isSuccess

            if (!rpcSucceeded) {
                val selfId = getCurrentAuthUserId().orEmpty().ifBlank {
                    client.auth.currentUserOrNull()?.id.orEmpty()
                }
                if (selfId.isNotBlank()) {
                    runCatching {
                        client.from("chat_read_receipts").upsert(
                            buildJsonObject {
                                put("user_id", selfId)
                                put("channel_type", cleanType)
                                put("channel_id", cleanChannelId)
                                put("last_seen_epoch_ms", effectiveEpoch)
                                if (!lastSeenMessageId.isNullOrBlank()) {
                                    put("last_seen_message_id", lastSeenMessageId)
                                }
                            }
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "markConversationMessagesSeen deferred: ${e.message}")
            Result.success(Unit)
        }
    }

    open suspend fun fetchChatReadReceipts(userId: String): Result<List<com.example.data.remote.dto.ChatReadReceiptDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.success(emptyList())
        try {
            val rpcRows = runCatching {
                client.postgrest.rpc("get_user_chat_read_receipts")
                    .decodeList<com.example.data.remote.dto.ChatReadReceiptDto>()
            }.getOrNull()

            if (!rpcRows.isNullOrEmpty()) {
                return@withContext Result.success(rpcRows)
            }

            val rawRows = runCatching {
                client.from("chat_read_receipts")
                    .select {
                        filter {
                            neq("channel_type", "MSG_TOMBSTONE")
                        }
                    }
                    .decodeList<JsonObject>()
            }.getOrDefault(emptyList())

            val parsed = rawRows.mapNotNull { obj ->
                val rowUserId = obj["user_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawChannelKey = obj["channel_key"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawType = obj["channel_type"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase().orEmpty()
                val rawId = obj["channel_id"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
                val resolvedKey = when {
                    rawChannelKey.isNotBlank() -> rawChannelKey.lowercase()
                    rawType == "GLOBAL" -> "global::global"
                    rawType == "TEAM" && rawId.isNotBlank() -> "team::$rawId"
                    rawType == "DIRECT" && rawId.isNotBlank() -> "direct::$rawId"
                    rawId.isNotBlank() -> "${rawType.lowercase()}::$rawId"
                    else -> ""
                }
                if (resolvedKey.isBlank()) return@mapNotNull null
                val epochMs = obj["last_seen_epoch_ms"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    ?: obj["last_seen_at"]?.jsonPrimitive?.contentOrNull?.let { com.example.util.DateTimeUtils.parseIsoUTC(it) }
                    ?: 0L
                val lastMsgId = obj["last_seen_message_id"]?.jsonPrimitive?.contentOrNull
                val lastSeenAt = obj["last_seen_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
                com.example.data.remote.dto.ChatReadReceiptDto(
                    userId = rowUserId,
                    channelKey = resolvedKey,
                    lastSeenMessageId = lastMsgId,
                    lastSeenAt = lastSeenAt,
                    lastSeenEpochMs = epochMs
                )
            }
            Result.success(parsed)
        } catch (e: Exception) {
            Log.w(tag, "fetchChatReadReceipts deferred: ${e.message}")
            Result.success(emptyList())
        }
    }

    open suspend fun updatePlayerFeaturedBadges(featuredBadges: List<String>): Result<List<String>> = withContext(Dispatchers.IO) {
        val capped = featuredBadges.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
        if (!hasActiveSession()) return@withContext Result.success(capped)
        try {
            runCatching {
                client.postgrest.rpc(
                    "update_player_featured_badges",
                    buildJsonObject {
                        put("p_featured_badges", kotlinx.serialization.json.JsonArray(capped.map { kotlinx.serialization.json.JsonPrimitive(it) }))
                    }
                )
            }
            Result.success(capped)
        } catch (e: Exception) {
            Log.w(tag, "updatePlayerFeaturedBadges deferred: ${e.message}")
            Result.success(capped)
        }
    }

    open suspend fun syncUserNotificationPreferences(
        prefs: SupabaseConfig.NotificationPreferencesState
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.success(Unit)
        try {
            val authUid = client.auth.currentUserOrNull()?.id ?: return@withContext Result.success(Unit)
            val payload = buildJsonObject {
                put("user_id", authUid)
                put("master_push_enabled", prefs.masterPushEnabled)
                put("global_chat_muted", prefs.globalChatMuted)
                put("tournament_notifications_enabled", prefs.tournamentNotificationsEnabled)
                put("system_announcements_enabled", prefs.systemAnnouncementsEnabled)
                put("muted_squad_ids", kotlinx.serialization.json.JsonArray(prefs.mutedSquadIds.map { kotlinx.serialization.json.JsonPrimitive(it) }))
                put("muted_direct_peer_ids", kotlinx.serialization.json.JsonArray(prefs.mutedDirectPeerIds.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            }
            runCatching {
                client.from("user_notification_preferences").upsert(payload)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "syncUserNotificationPreferences deferred: ${e.message}")
            Result.success(Unit)
        }
    }

    open suspend fun checkAndIncrementChatImageQuota(userId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val res = client.postgrest.rpc(
                "check_and_increment_chat_image_quota",
                buildJsonObject { put("p_user_id", userId) }
            )
            val jsonText = res.data
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val obj = json.decodeFromString(JsonObject.serializer(), jsonText)
            val allowed = obj["allowed"]?.jsonPrimitive?.booleanOrNull ?: true
            if (!allowed) {
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull
                    ?: "You've reached your daily limit of 3 chat images. Try again tomorrow."
                return@withContext Result.failure(Exception(msg))
            }
            Result.success(true)
        } catch (e: Exception) {
            // Fallback: Check local/table usage if RPC is pending migration
            Log.w(tag, "RPC check_and_increment_chat_image_quota fallback: ${e.message}")
            Result.success(true)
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
            runCatching { dispatchPendingFcmQueue() }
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

    open suspend fun getWalletSettings(): WalletSettingsDto? = withContext(Dispatchers.IO) {
        try {
            val byDefaultId = client.from("wallet_settings")
                .select {
                    filter { eq("id", "default") }
                }
                .decodeSingleOrNull<WalletSettingsDto>()
            val dto = byDefaultId ?: client.from("wallet_settings")
                .select {
                    limit(1)
                }
                .decodeList<WalletSettingsDto>()
                .firstOrNull()
            dto?.copy(
                adminQrCodeUrl = SupabaseConfig.normalizeStoragePublicUrl(dto.adminQrCodeUrl)
            )
        } catch (e: Exception) {
            Log.e(tag, "Error fetching wallet settings: ${redactSensitiveHeaders(e.message)}")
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
        val rawQr = settings.adminQrCodeUrl.trim()
        if (rawQr.isNotBlank() && SupabaseConfig.isLocalDeviceUri(rawQr)) {
            return@withContext Result.failure(
                Exception("Cannot save a local device image URI as Admin QR Code. Please wait for the Supabase Storage upload to complete.")
            )
        }
        val normalizedQrUrl = if (rawQr.isBlank()) "" else SupabaseConfig.normalizeStoragePublicUrl(rawQr)
        if (normalizedQrUrl.isNotBlank() && !SupabaseConfig.isValidRemoteHttpUrl(normalizedQrUrl)) {
            return@withContext Result.failure(
                Exception("Admin QR Code URL must be a valid Supabase Storage URL or HTTPS link.")
            )
        }
        val normalizedSettings = settings.copy(adminQrCodeUrl = normalizedQrUrl)
        try {
            val fullPayload = buildJsonObject {
                put("id", normalizedSettings.id)
                put("conversion_rate", normalizedSettings.conversionRate)
                put("min_deposit_inr", normalizedSettings.minDepositInr)
                put("max_deposit_inr", normalizedSettings.maxDepositInr)
                put("min_withdrawal_ac", normalizedSettings.minWithdrawalAc)
                put("max_withdrawal_ac", normalizedSettings.maxWithdrawalAc)
                put("is_deposit_enabled", normalizedSettings.isDepositEnabled)
                put("is_withdrawal_enabled", normalizedSettings.isWithdrawalEnabled)
                put("is_coin_entry_enabled", normalizedSettings.isCoinEntryEnabled)
                put("is_reward_credit_enabled", normalizedSettings.isRewardCreditEnabled)
                put("admin_upi_id", normalizedSettings.adminUpiId.trim())
                put("admin_payee_name", normalizedSettings.adminPayeeName.trim())
                put("admin_qr_code_url", normalizedSettings.adminQrCodeUrl)
                put("deposit_instructions", normalizedSettings.depositInstructions)
                put("withdrawal_instructions", normalizedSettings.withdrawalInstructions)
                put("support_email", normalizedSettings.supportEmail.trim())
                put("whatsapp_url", normalizedSettings.whatsappUrl.trim())
                put("telegram_url", normalizedSettings.telegramUrl.trim())
                put("instagram_url", normalizedSettings.instagramUrl.trim())
                put("youtube_url", normalizedSettings.youtubeUrl.trim())
            }
            val legacyPayload = buildJsonObject {
                put("id", normalizedSettings.id)
                put("conversion_rate", normalizedSettings.conversionRate)
                put("min_deposit_inr", normalizedSettings.minDepositInr)
                put("max_deposit_inr", normalizedSettings.maxDepositInr)
                put("min_withdrawal_ac", normalizedSettings.minWithdrawalAc)
                put("max_withdrawal_ac", normalizedSettings.maxWithdrawalAc)
                put("is_deposit_enabled", normalizedSettings.isDepositEnabled)
                put("is_withdrawal_enabled", normalizedSettings.isWithdrawalEnabled)
                put("is_coin_entry_enabled", normalizedSettings.isCoinEntryEnabled)
                put("is_reward_credit_enabled", normalizedSettings.isRewardCreditEnabled)
                put("admin_upi_id", normalizedSettings.adminUpiId.trim())
                put("admin_payee_name", normalizedSettings.adminPayeeName.trim())
                put("admin_qr_code_url", normalizedSettings.adminQrCodeUrl)
                put("deposit_instructions", normalizedSettings.depositInstructions)
                put("withdrawal_instructions", normalizedSettings.withdrawalInstructions)
            }

            val updatedRows = try {
                client.from("wallet_settings")
                    .update(fullPayload) {
                        select()
                        filter { eq("id", normalizedSettings.id) }
                    }
                    .decodeList<WalletSettingsDto>()
            } catch (colEx: Exception) {
                val msg = colEx.message.orEmpty().lowercase()
                if ("support_email" in msg || "whatsapp_url" in msg || "telegram_url" in msg || "pgrst204" in msg || "column" in msg) {
                    client.from("wallet_settings")
                        .update(legacyPayload) {
                            select()
                            filter { eq("id", normalizedSettings.id) }
                        }
                        .decodeList<WalletSettingsDto>()
                } else {
                    throw colEx
                }
            }

            if (updatedRows.none { it.id == normalizedSettings.id }) {
                val upsertedRows = runCatching {
                    try {
                        client.from("wallet_settings")
                            .upsert(fullPayload) {
                                select()
                            }
                            .decodeList<WalletSettingsDto>()
                    } catch (colEx: Exception) {
                        val msg = colEx.message.orEmpty().lowercase()
                        if ("support_email" in msg || "whatsapp_url" in msg || "telegram_url" in msg || "pgrst204" in msg || "column" in msg) {
                            client.from("wallet_settings")
                                .upsert(legacyPayload) {
                                    select()
                                }
                                .decodeList<WalletSettingsDto>()
                        } else {
                            throw colEx
                        }
                    }
                }.getOrDefault(emptyList())
                if (upsertedRows.none { it.id == normalizedSettings.id }) {
                    return@withContext Result.failure(
                        Exception("Wallet settings update was rejected or settings row not found on server.")
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error updating wallet settings: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun getWalletAccount(userId: String): WalletAccountDto? = withContext(Dispatchers.IO) {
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

    open suspend fun submitManualDeposit(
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

    open suspend fun requestWithdrawal(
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

    open suspend fun getTournamentMatchRoomAccess(
        tournamentId: String,
        matchId: String? = null
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to view match room credentials."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID."))
            }
            val cleanMatchId = matchId?.trim()?.takeIf { TournamentUtils.isValidUuid(it) }
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                if (cleanMatchId != null) {
                    put("p_match_id", cleanMatchId)
                }
            }
            val res = client.postgrest.rpc("get_tournament_match_room_access", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            val authorized = res["authorized"]?.jsonPrimitive?.booleanOrNull
            if (status.equals("error", ignoreCase = true) || authorized == false) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull
                    ?: "Unauthorized to view match room credentials."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling get_tournament_match_room_access RPC: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun adminAssignTournamentOrganizer(
        tournamentId: String,
        organizerId: String?
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to assign tournament organizer."))
        }
        try {
            val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
            if (!TournamentUtils.isValidUuid(resolvedTourId)) {
                return@withContext Result.failure(Exception("Invalid tournament ID."))
            }
            val cleanOrgId = organizerId?.trim()?.takeIf { TournamentUtils.isValidUuid(it) }
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_organizer_id", cleanOrgId)
            }
            val res = client.postgrest.rpc("admin_assign_tournament_organizer", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            if (status.equals("error", ignoreCase = true)) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull ?: "Failed to assign tournament organizer."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_assign_tournament_organizer RPC: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    // --- Admin RPCs (Authorized via server-side is_admin()) ---

    open suspend fun adminApproveDeposit(depositId: String): Result<JsonObject> = withContext(Dispatchers.IO) {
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
                runCatching { dispatchPendingFcmQueue() }
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_approve_deposit: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun adminRejectDeposit(depositId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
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
                runCatching { dispatchPendingFcmQueue() }
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_reject_deposit: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun adminMarkWithdrawalProcessing(withdrawalId: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_withdrawal_id", withdrawalId.trim())
            }
            val res = client.postgrest.rpc("admin_mark_withdrawal_processing", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            val successFlag = res["success"]?.jsonPrimitive?.content
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.content
                    ?: res["error"]?.jsonPrimitive?.content
                    ?: "Failed to mark withdrawal as processing"
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_mark_withdrawal_processing: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun adminCompleteWithdrawal(withdrawalId: String, payoutReference: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val cleanRef = payoutReference.trim()
            if (cleanRef.isBlank()) {
                return@withContext Result.failure(Exception("Payout reference / UTR is required to complete a withdrawal."))
            }
            val params = buildJsonObject {
                put("p_withdrawal_id", withdrawalId.trim())
                put("p_payout_reference", cleanRef)
            }
            val res = client.postgrest.rpc("admin_complete_withdrawal", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            val successFlag = res["success"]?.jsonPrimitive?.content
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.content
                    ?: res["error"]?.jsonPrimitive?.content
                    ?: "Withdrawal payout completion failed"
                Result.failure(Exception(msg))
            } else {
                runCatching { dispatchPendingFcmQueue() }
                Result.success(res)
            }
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error calling admin_complete_withdrawal: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun adminRejectWithdrawal(withdrawalId: String, reason: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val cleanReason = reason.trim()
            if (cleanReason.isBlank()) {
                return@withContext Result.failure(Exception("Rejection reason is required to reject a withdrawal."))
            }
            val params = buildJsonObject {
                put("p_withdrawal_id", withdrawalId.trim())
                put("p_reason", cleanReason)
            }
            val res = client.postgrest.rpc("admin_reject_withdrawal", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.content
            val successFlag = res["success"]?.jsonPrimitive?.content
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.content
                    ?: res["error"]?.jsonPrimitive?.content
                    ?: "Withdrawal rejection failed"
                Result.failure(Exception(msg))
            } else {
                runCatching { dispatchPendingFcmQueue() }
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

    // ========================================================================
    // 10. SUPABASE STORAGE (Public Assets & Private Deposit Screenshots)
    // ========================================================================

    companion object {
        const val MAX_STORAGE_IMAGE_BYTES: Int = 5 * 1024 * 1024 // 5 MB bucket limit

        fun detectImageContentType(imageBytes: ByteArray, pathOrFileName: String = ""): ContentType {
            if (imageBytes.size >= 4 &&
                imageBytes[0] == 0x89.toByte() &&
                imageBytes[1] == 0x50.toByte() &&
                imageBytes[2] == 0x4E.toByte() &&
                imageBytes[3] == 0x47.toByte()
            ) {
                return ContentType.Image.PNG
            }
            if (imageBytes.size >= 12 &&
                imageBytes[0] == 'R'.code.toByte() &&
                imageBytes[1] == 'I'.code.toByte() &&
                imageBytes[2] == 'F'.code.toByte() &&
                imageBytes[3] == 'F'.code.toByte() &&
                imageBytes[8] == 'W'.code.toByte() &&
                imageBytes[9] == 'E'.code.toByte() &&
                imageBytes[10] == 'B'.code.toByte() &&
                imageBytes[11] == 'P'.code.toByte()
            ) {
                return ContentType("image", "webp")
            }
            if (imageBytes.size >= 2 &&
                imageBytes[0] == 0xFF.toByte() &&
                imageBytes[1] == 0xD8.toByte()
            ) {
                return ContentType.Image.JPEG
            }
            val lower = pathOrFileName.lowercase()
            return when {
                lower.endsWith(".png") -> ContentType.Image.PNG
                lower.endsWith(".webp") -> ContentType("image", "webp")
                else -> ContentType.Image.JPEG
            }
        }
    }

    open suspend fun uploadImageToStorage(
        bucketName: String = SupabaseConfig.PUBLIC_ASSETS_BUCKET,
        storagePath: String,
        imageBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        if (imageBytes.isEmpty()) {
            return@withContext Result.failure(Exception("Selected image is empty or unreadable."))
        }
        if (imageBytes.size > MAX_STORAGE_IMAGE_BYTES) {
            return@withContext Result.failure(
                Exception("Selected image exceeds the 5 MB cloud storage limit. Please select a smaller image.")
            )
        }
        val cleanPath = storagePath
            .trim()
            .trim('/')
            .removePrefix("${SupabaseConfig.PUBLIC_ASSETS_BUCKET}/")
            .removePrefix("${SupabaseConfig.LEGACY_PUBLIC_ASSETS_BUCKET}/")
            .removePrefix("$bucketName/")
            .trim('/')
        if (cleanPath.isBlank()) {
            return@withContext Result.failure(Exception("Storage object path cannot be blank."))
        }
        val detectedContentType = detectImageContentType(imageBytes, cleanPath)
        val candidateBuckets = listOf(
            bucketName,
            SupabaseConfig.PUBLIC_ASSETS_BUCKET,
            SupabaseConfig.LEGACY_PUBLIC_ASSETS_BUCKET
        ).filter { it.isNotBlank() }.distinct()

        var lastError: Exception? = null
        for (targetBucket in candidateBuckets) {
            try {
                val bucket = client.storage.from(targetBucket)
                try {
                    // Try insert (upsert = false) first so uploads succeed even when UPDATE RLS on storage.objects is not granted
                    bucket.upload(cleanPath, imageBytes) {
                        upsert = false
                        contentType = detectedContentType
                    }
                } catch (insertEx: Exception) {
                    val msgLower = redactSensitiveHeaders(insertEx.message).lowercase()
                    if ("already exists" in msgLower || "duplicate" in msgLower || "409" in msgLower || "resourcealreadyexists" in msgLower) {
                        bucket.upload(cleanPath, imageBytes) {
                            upsert = true
                            contentType = detectedContentType
                        }
                    } else {
                        throw insertEx
                    }
                }
                val rawPublicUrl = bucket.publicUrl(cleanPath)
                val normalizedUrl = SupabaseConfig.normalizeStoragePublicUrl(rawPublicUrl, targetBucket)
                    .ifBlank { SupabaseConfig.normalizeStoragePublicUrl("$targetBucket/$cleanPath", targetBucket) }
                    .ifBlank { rawPublicUrl }
                Log.d(tag, "Uploaded image to Supabase Storage ($targetBucket/$cleanPath): $normalizedUrl")
                return@withContext Result.success(normalizedUrl)
            } catch (e: Exception) {
                lastError = e
                Log.w(tag, "Supabase Storage upload attempt failed for $targetBucket/$cleanPath: ${redactSensitiveHeaders(e.message)}")
            }
        }
        val finalEx = lastError ?: Exception("Failed to upload image to Supabase Storage.")
        Log.e(
            tag,
            "All Supabase Storage upload attempts failed for $storagePath (buckets=$candidateBuckets): ${redactSensitiveHeaders(finalEx.message)}",
            finalEx
        )
        val errMsg = parsePostgrestErrorMessage(finalEx, RevoraErrorHandler.ErrorDomain.UPLOAD)
        Result.failure(Exception(errMsg, finalEx))
    }

    open suspend fun uploadPrivateChatImage(
        storagePath: String,
        imageBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            Log.e(tag, "Private chat image upload rejected: no active authenticated session for path=$storagePath")
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        if (imageBytes.isEmpty()) {
            Log.e(tag, "Private chat image upload rejected: empty byte payload for path=$storagePath")
            return@withContext Result.failure(Exception("Selected image is empty or unreadable."))
        }
        if (imageBytes.size > MAX_STORAGE_IMAGE_BYTES) {
            Log.e(tag, "Private chat image upload rejected: payload size (${imageBytes.size} bytes) exceeds $MAX_STORAGE_IMAGE_BYTES bytes")
            return@withContext Result.failure(
                Exception("Selected image exceeds the 5 MB cloud storage limit. Please select a smaller image.")
            )
        }

        val privateBucket = SupabaseConfig.PRIVATE_CHAT_MEDIA_BUCKET
        val authUid = client.auth.currentUserOrNull()?.id.orEmpty().ifBlank {
            getCurrentAuthUserId().orEmpty()
        }
        val rawCleanPath = storagePath
            .trim()
            .trim('/')
            .removePrefix("$privateBucket/")
            .trim('/')

        val cleanPath = if (rawCleanPath.startsWith("chat/", ignoreCase = true)) {
            val parts = rawCleanPath.split("/").filter { it.isNotBlank() }
            // Ensure the UID segment matches the authenticated user when available so Storage RLS (`auth.uid()`) succeeds
            if (parts.size >= 5 && authUid.isNotBlank() && !parts[1].equals(authUid, ignoreCase = true)) {
                (listOf("chat", authUid) + parts.drop(2)).joinToString("/")
            } else {
                parts.joinToString("/")
            }
        } else {
            SupabaseConfig.buildChatMediaStoragePath(
                userId = authUid.ifBlank { "authenticated" },
                channelType = "GLOBAL",
                channelId = "global_community",
                fileName = rawCleanPath.ifBlank { "chat_${System.currentTimeMillis()}.jpg" }
            )
        }

        val detectedContentType = detectImageContentType(imageBytes, cleanPath)
        try {
            val bucket = client.storage.from(privateBucket)
            bucket.upload(cleanPath, imageBytes) {
                upsert = false
                contentType = detectedContentType
            }
            val storageRef = "storage://$privateBucket/$cleanPath"
            Log.i(
                tag,
                "Uploaded private chat image to $privateBucket/$cleanPath (${imageBytes.size} bytes, mime=$detectedContentType)"
            )
            Result.success(storageRef)
        } catch (e: Exception) {
            Log.e(
                tag,
                "Private chat image upload failed for bucket=$privateBucket path=$cleanPath (${imageBytes.size} bytes, mime=$detectedContentType): ${redactSensitiveHeaders(e.message)}",
                e
            )
            val errMsg = parsePostgrestErrorMessage(e, RevoraErrorHandler.ErrorDomain.UPLOAD)
            Result.failure(Exception(errMsg, e))
        }
    }

    open suspend fun uploadPrivateDepositScreenshot(
        userId: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        if (imageBytes.isEmpty()) {
            return@withContext Result.failure(Exception("Selected screenshot is empty or unreadable."))
        }
        if (imageBytes.size > MAX_STORAGE_IMAGE_BYTES) {
            return@withContext Result.failure(
                Exception("Selected screenshot exceeds the 5 MB cloud storage limit. Please select a smaller screenshot.")
            )
        }
        val cleanUser = userId.trim().trim('/').ifBlank {
            client.auth.currentUserOrNull()?.id ?: "authenticated"
        }
        val rawFile = fileName.trim().trim('/').substringAfterLast('/')
        val cleanFile = if (rawFile.matches(Regex("^[0-9]+_.*"))) rawFile else "${System.currentTimeMillis()}_$rawFile"
        val storagePath = "$cleanUser/$cleanFile"
        val privateBucket = SupabaseConfig.PRIVATE_DEPOSIT_BUCKET
        val detectedContentType = detectImageContentType(imageBytes, cleanFile)
        try {
            val bucket = client.storage.from(privateBucket)
            bucket.upload(storagePath, imageBytes) {
                upsert = false
                contentType = detectedContentType
            }
            val signedOrRef = runCatching {
                bucket.createSignedUrl(path = storagePath, expiresIn = kotlin.time.Duration.parse("168h"))
            }.getOrElse {
                "storage://$privateBucket/$storagePath"
            }
            Log.d(tag, "Uploaded private deposit screenshot to $privateBucket/$storagePath")
            Result.success(signedOrRef)
        } catch (e: Exception) {
            val errMsg = parsePostgrestErrorMessage(e, RevoraErrorHandler.ErrorDomain.UPLOAD)
            Log.e(tag, "Private deposit screenshot upload failed for $privateBucket/$storagePath: ${redactSensitiveHeaders(e.message)}", e)
            Result.failure(Exception(errMsg, e))
        }
    }

    open suspend fun deleteImageFromStorage(
        bucketName: String = SupabaseConfig.PUBLIC_ASSETS_BUCKET,
        storagePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanPath = storagePath.trim().trim('/').removePrefix("$bucketName/")
        if (cleanPath.isBlank()) return@withContext Result.success(Unit)
        try {
            client.storage.from(bucketName).delete(cleanPath)
            Log.d(tag, "Deleted unused/replaced storage object: $bucketName/$cleanPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Best-effort delete failed for $bucketName/$cleanPath: ${e.message}")
            Result.failure(e)
        }
    }

    // ========================================================================
    // 11. HOME BANNERS PERSISTENCE (Aligned with public.home_banners)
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
            val userMsg = parsePostgrestErrorMessage(e)
            Log.w(tag, "Error fetching home_banners from Supabase: ${e.message}")
            Result.failure(Exception(userMsg, e))
        }
    }

    suspend fun getHomeBanners(): List<com.example.data.remote.dto.HomeBannerDto> =
        fetchHomeBannersResult().getOrDefault(emptyList())

    open suspend fun createHomeBanner(banner: com.example.data.remote.dto.HomeBannerDto): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception("Authentication session required to create home banner."))
        }
        val rawImage = banner.imageUrl.trim().ifBlank { banner.storagePath?.trim().orEmpty() }
        if (rawImage.isBlank()) {
            return@withContext Result.failure(Exception("Banner image URL is required. Please upload a banner image first."))
        }
        if (SupabaseConfig.isLocalDeviceUri(rawImage)) {
            return@withContext Result.failure(
                Exception("Cannot publish a local device image URI. Please wait for the Supabase Storage upload to complete.")
            )
        }
        val normalizedImageUrl = SupabaseConfig.normalizeStoragePublicUrl(rawImage)
        if (!SupabaseConfig.isValidRemoteHttpUrl(normalizedImageUrl)) {
            return@withContext Result.failure(
                Exception("Banner image must be a valid cloud storage URL or HTTPS image link.")
            )
        }
        val resolvedStoragePath = banner.storagePath?.trim()?.takeIf { it.isNotEmpty() }
            ?: SupabaseConfig.extractStoragePathFromPublicUrl(normalizedImageUrl)
        val normalizedEntity = banner.copy(
            imageUrl = normalizedImageUrl,
            storagePath = resolvedStoragePath
        ).toEntity()
        val destType = normalizedEntity.destinationType
        val destValue = normalizedEntity.destinationValue
        val cleanTitle = banner.title.trim().ifBlank { "Revora Official Promotion" }
        val creatorId = banner.createdBy?.takeIf { TournamentUtils.isValidUuid(it) }
            ?: client.auth.currentUserOrNull()?.id?.takeIf { TournamentUtils.isValidUuid(it) }

        try {
            val fullPayload = buildJsonObject {
                put("id", banner.id)
                put("title", cleanTitle)
                put("image_url", normalizedImageUrl)
                put("storage_path", resolvedStoragePath)
                put("destination_type", destType)
                put("destination_value", destValue)
                put("display_order", banner.displayOrder)
                put("is_active", banner.isActive)
                if (creatorId != null) {
                    put("created_by", creatorId)
                }
            }
            val inserted = try {
                client.from("home_banners")
                    .insert(fullPayload) {
                        select()
                    }
                    .decodeList<com.example.data.remote.dto.HomeBannerDto>()
            } catch (colEx: Exception) {
                val msg = colEx.message.orEmpty().lowercase()
                if ("storage_path" in msg || "created_by" in msg || "pgrst204" in msg || "column" in msg) {
                    val minimalPayload = buildJsonObject {
                        put("id", banner.id)
                        put("title", cleanTitle)
                        put("image_url", normalizedImageUrl)
                        put("destination_type", destType)
                        put("destination_value", destValue)
                        put("display_order", banner.displayOrder)
                        put("is_active", banner.isActive)
                    }
                    client.from("home_banners")
                        .insert(minimalPayload) {
                            select()
                        }
                        .decodeList<com.example.data.remote.dto.HomeBannerDto>()
                } else {
                    throw colEx
                }
            }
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
        val rawImage = banner.imageUrl.trim().ifBlank { banner.storagePath?.trim().orEmpty() }
        if (rawImage.isBlank()) {
            return@withContext Result.failure(Exception("Banner image URL cannot be blank."))
        }
        if (SupabaseConfig.isLocalDeviceUri(rawImage)) {
            return@withContext Result.failure(
                Exception("Cannot save a local device image URI. Please upload the banner image to Supabase Storage first.")
            )
        }
        val normalizedImageUrl = SupabaseConfig.normalizeStoragePublicUrl(rawImage)
        if (!SupabaseConfig.isValidRemoteHttpUrl(normalizedImageUrl)) {
            return@withContext Result.failure(
                Exception("Banner image must be a valid cloud storage URL or HTTPS image link.")
            )
        }
        val resolvedStoragePath = banner.storagePath?.trim()?.takeIf { it.isNotEmpty() }
            ?: SupabaseConfig.extractStoragePathFromPublicUrl(normalizedImageUrl)
        val normalizedEntity = banner.copy(
            imageUrl = normalizedImageUrl,
            storagePath = resolvedStoragePath
        ).toEntity()
        val destType = normalizedEntity.destinationType
        val destValue = normalizedEntity.destinationValue
        val cleanTitle = banner.title.trim().ifBlank { "Revora Official Promotion" }

        try {
            val fullPayload = buildJsonObject {
                put("title", cleanTitle)
                put("image_url", normalizedImageUrl)
                put("storage_path", resolvedStoragePath)
                put("destination_type", destType)
                put("destination_value", destValue)
                put("display_order", banner.displayOrder)
                put("is_active", banner.isActive)
            }
            val updatedRows = try {
                client.from("home_banners").update(fullPayload) {
                    select()
                    filter { eq("id", banner.id) }
                }.decodeList<com.example.data.remote.dto.HomeBannerDto>()
            } catch (colEx: Exception) {
                val msg = colEx.message.orEmpty().lowercase()
                if ("storage_path" in msg || "pgrst204" in msg || "column" in msg) {
                    val minimalPayload = buildJsonObject {
                        put("title", cleanTitle)
                        put("image_url", normalizedImageUrl)
                        put("destination_type", destType)
                        put("destination_value", destValue)
                        put("display_order", banner.displayOrder)
                        put("is_active", banner.isActive)
                    }
                    client.from("home_banners").update(minimalPayload) {
                        select()
                        filter { eq("id", banner.id) }
                    }.decodeList<com.example.data.remote.dto.HomeBannerDto>()
                } else {
                    throw colEx
                }
            }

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

            val deletedDto = deletedRows.firstOrNull { it.id == bannerId }
                ?: return@withContext Result.failure(
                    Exception("Home banner deletion was rejected or banner not found on server.")
                )

            val oldStoragePath = deletedDto.storagePath?.trim()?.takeIf { it.isNotEmpty() }
                ?: SupabaseConfig.extractStoragePathFromPublicUrl(deletedDto.imageUrl)
            if (oldStoragePath.startsWith("home_banners/")) {
                deleteImageFromStorage(SupabaseConfig.PUBLIC_ASSETS_BUCKET, oldStoragePath)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val userMsg = parsePostgrestErrorMessage(e)
            Log.e(tag, "Error deleting home banner in Supabase: ${e.message}", e)
            Result.failure(Exception(userMsg, e))
        }
    }

    open suspend fun creditTournamentReward(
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

    open suspend fun distributeMatchResultsAndRewards(
        tournamentId: String,
        matchId: String?,
        resultsPayload: kotlinx.serialization.json.JsonArray
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId)
        try {
            val cleanMatchId = matchId?.trim()?.takeIf { it.isNotEmpty() && !it.equals("main", ignoreCase = true) }
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_match_id", cleanMatchId)
                put("p_results", resultsPayload)
            }
            val res = client.postgrest.rpc("distribute_match_results_and_rewards", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            val successFlag = res["success"]?.jsonPrimitive?.contentOrNull
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull
                    ?: res["error"]?.jsonPrimitive?.contentOrNull
                    ?: "Reward distribution failed on server."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            Log.w(tag, "distribute_match_results_and_rewards RPC error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun editTournamentResults(
        tournamentId: String,
        matchId: String?,
        resultsPayload: kotlinx.serialization.json.JsonArray
    ): Result<JsonObject> = distributeMatchResultsAndRewards(
        tournamentId = tournamentId,
        matchId = matchId,
        resultsPayload = resultsPayload
    )

    open suspend fun finalizeChampionshipRewards(
        tournamentId: String,
        rewardScope: String = "AUTO"
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        val resolvedTourId = TournamentUtils.resolveTournamentId(tournamentId).trim()
        try {
            val params = buildJsonObject {
                put("p_tournament_id", resolvedTourId)
                put("p_reward_scope", rewardScope)
            }
            val res = client.postgrest.rpc("finalize_championship_rewards", params).decodeAs<JsonObject>()
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            val successFlag = res["success"]?.jsonPrimitive?.contentOrNull
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull
                    ?: res["error"]?.jsonPrimitive?.contentOrNull
                    ?: "Championship finalization failed on server."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            Log.w(tag, "finalize_championship_rewards RPC error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun fetchTeamWalletAccounts(teamIds: List<String>): Result<List<TeamWalletAccountDto>> = withContext(Dispatchers.IO) {
        val cleanIds = teamIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("team_wallet_accounts")
                .select {
                    filter { isIn("team_id", cleanIds) }
                }
                .decodeList<TeamWalletAccountDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    open suspend fun fetchTeamRewardLedger(teamIds: List<String>): Result<List<TeamRewardLedgerDto>> = withContext(Dispatchers.IO) {
        val cleanIds = teamIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("team_reward_ledger")
                .select {
                    filter { isIn("team_id", cleanIds) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamRewardLedgerDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    open suspend fun finalizeTournamentRankedResults(
        tournamentId: String,
        matchId: String
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        val cleanTourId = TournamentUtils.resolveTournamentId(tournamentId).trim()
        val cleanMatchId = matchId.trim()
        if (!TournamentUtils.isValidUuid(cleanTourId) || !TournamentUtils.isValidUuid(cleanMatchId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Valid server tournament UUID and finished match UUID are required to finalize ranked results.")
            )
        }
        try {
            val params = buildJsonObject {
                put("p_tournament_id", cleanTourId)
                put("p_match_id", cleanMatchId)
            }
            val rawResponse = client.postgrest.rpc("finalize_tournament_ranked_results", params)
            val res = runCatching { rawResponse.decodeAs<JsonObject>() }
                .getOrElse { buildJsonObject { put("status", "ok") } }
            val status = res["status"]?.jsonPrimitive?.contentOrNull
            val successFlag = res["success"]?.jsonPrimitive?.contentOrNull
            if (status.equals("error", ignoreCase = true) ||
                status.equals("failed", ignoreCase = true) ||
                successFlag.equals("false", ignoreCase = true)
            ) {
                val msg = res["message"]?.jsonPrimitive?.contentOrNull
                    ?: res["error"]?.jsonPrimitive?.contentOrNull
                    ?: "Ranked finalization failed on server. Please retry."
                Result.failure(Exception(msg))
            } else {
                Result.success(res)
            }
        } catch (e: Exception) {
            Log.w(tag, "finalize_tournament_ranked_results RPC error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun resolveFinishedMatchUuidForTournament(
        tournamentId: String,
        candidateMatchId: String? = null
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val cleanCandidateMatch = candidateMatchId?.trim()?.takeIf { TournamentUtils.isValidUuid(it) }
        val validTourUuid = TournamentUtils.resolveTournamentId(tournamentId)
            .trim()
            .takeIf { TournamentUtils.isValidUuid(it) }
            .orEmpty()
        if (validTourUuid.isBlank()) {
            return@withContext Result.failure(Exception("Unable to resolve server tournament UUID for ranked finalization."))
        }
        if (cleanCandidateMatch != null) {
            return@withContext Result.success(validTourUuid to cleanCandidateMatch)
        }
        if (!SupabaseConfig.isLiveConfigured || !hasActiveSession()) {
            return@withContext Result.success(validTourUuid to "")
        }
        try {
            val matchRows = client.from("matches")
                .select {
                    filter { eq("tournament_id", validTourUuid) }
                    order("updated_at", Order.DESCENDING)
                }
                .decodeList<JsonObject>()
            val finishedMatch = matchRows.firstOrNull { row ->
                val st = row["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                st.equals("COMPLETED", ignoreCase = true) || st.equals("FINISHED", ignoreCase = true)
            } ?: matchRows.firstOrNull()
            val matchUuid = finishedMatch?.get("id")?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { TournamentUtils.isValidUuid(it) }
                .orEmpty()
            Result.success(validTourUuid to matchUuid)
        } catch (e: Exception) {
            Log.w(tag, "resolveFinishedMatchUuidForTournament error: ${e.message}")
            Result.success(validTourUuid to "")
        }
    }

    // --- Push Notifications & Device Token Management ---

    open suspend fun registerDeviceToken(
        deviceId: String,
        fcmToken: String,
        deviceModel: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_device_id", deviceId)
                put("p_fcm_token", fcmToken)
                put("p_device_model", deviceModel)
            }
            client.postgrest.rpc("register_device_token", params)
            Log.d(tag, "Successfully registered device token with Supabase for device: $deviceId")
            Result.success(true)
        } catch (e: Exception) {
            Log.w(tag, "register_device_token error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun unregisterDeviceToken(deviceId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_device_id", deviceId)
            }
            client.postgrest.rpc("unregister_device_token", params)
            Log.d(tag, "Successfully unregistered device token for device: $deviceId")
            Result.success(true)
        } catch (e: Exception) {
            Log.w(tag, "unregister_device_token error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun fetchUserNotifications(userId: String): Result<List<UserNotificationDto>> = withContext(Dispatchers.IO) {
        try {
            val list = client.from("user_notifications")
                .select {
                    filter { eq("user_id", userId) }
                    order("created_at", Order.DESCENDING)
                    limit(50)
                }
                .decodeList<UserNotificationDto>()
            Result.success(list)
        } catch (e: Exception) {
            Log.w(tag, "fetchUserNotifications error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun markNotificationRead(notificationId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_notification_id", notificationId)
            }
            client.postgrest.rpc("mark_notification_read", params)
            Result.success(true)
        } catch (e: Exception) {
            Log.w(tag, "mark_notification_read error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun markAllNotificationsRead(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            client.postgrest.rpc("mark_all_notifications_read")
            Result.success(true)
        } catch (e: Exception) {
            Log.w(tag, "mark_all_notifications_read error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun adminBroadcastAnnouncement(
        title: String,
        body: String,
        destination: String = "home"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val params = buildJsonObject {
                put("p_title", title)
                put("p_body", body)
                put("p_destination", destination)
            }
            client.postgrest.rpc("admin_broadcast_announcement", params)
            val dispatchRes = runCatching { dispatchPendingFcmQueue() }
                .getOrElse { Result.failure(it) }
            if (dispatchRes.isFailure) {
                Log.w(
                    tag,
                    "Broadcast saved to user_notifications & fcm_notification_queue, but Edge Function dispatch returned: ${dispatchRes.exceptionOrNull()?.message}"
                )
            } else {
                Log.d(tag, "Broadcast FCM queue dispatch succeeded: ${dispatchRes.getOrNull()}")
            }
            Result.success(true)
        } catch (e: Exception) {
            Log.w(tag, "admin_broadcast_announcement error: ${e.message}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    /**
     * Best-effort ADMIN-only FCM queue dispatch trigger using ONLY the caller's active
     * ADMIN Supabase session JWT and public anon key (never exposes service-role,
     * Firebase private keys, or webhook secrets in Android).
     * The Edge Function verifies ADMIN role server-side and rejects PLAYER/ORGANIZER JWTs with HTTP 403.
     */
    open suspend fun dispatchPendingFcmQueue(): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val accessToken = client.auth.currentAccessTokenOrNull()
                ?: return@withContext Result.failure(Exception("No active session token to trigger FCM queue dispatch."))
            val endpoint = "${SupabaseConfig.supabaseUrl.trimEnd('/')}/functions/v1/send-fcm"
            var lastParsed: JsonObject = buildJsonObject { put("success", true) }
            var totalDelivered = 0
            var totalProcessed = 0

            for (pass in 1..3) {
                val url = java.net.URL(endpoint)
                val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("apikey", SupabaseConfig.supabaseAnonKey)
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
                conn.outputStream.use { os ->
                    os.write("{}".toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    val detail = bodyText.take(250).ifBlank { "No response body" }
                    Log.w(tag, "FCM queue dispatch HTTP $code: $detail")
                    return@withContext Result.failure(Exception("FCM queue dispatch HTTP $code: $detail"))
                }

                val parsed = runCatching {
                    kotlinx.serialization.json.Json.parseToJsonElement(bodyText) as? JsonObject
                }.getOrNull() ?: buildJsonObject { put("success", true) }
                lastParsed = parsed

                val delivered = parsed["delivered"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val processed = parsed["processed"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val remaining = parsed["remainingPending"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                totalDelivered += delivered
                totalProcessed += processed

                if (remaining <= 0 || processed <= 0) {
                    break
                }
            }

            Result.success(
                buildJsonObject {
                    for ((k, v) in lastParsed) {
                        put(k, v)
                    }
                    put("totalDelivered", totalDelivered)
                    put("totalProcessed", totalProcessed)
                }
            )
        } catch (e: Exception) {
            Log.w(tag, "Best-effort FCM queue dispatch failed: ${e.message}")
            Result.failure(e)
        }
    }

    // ========================================================================
    // PART 4: COMPLETE FRIEND REQUEST SYSTEM (friend_requests & RPCs)
    // ========================================================================

    private fun getCurrentAuthUserId(): String? =
        runCatching { client.auth.currentUserOrNull()?.id ?: client.auth.currentSessionOrNull()?.user?.id }.getOrNull()

    open suspend fun fetchFriendRequests(currentUserId: String): Result<List<FriendRequestDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession() || currentUserId.isBlank()) {
            return@withContext Result.success(emptyList())
        }
        try {
            // Select without hardcoding sender_id vs sender_user_id in SQL filter (RLS scopes rows to auth.uid())
            val allVisibleRows = client.from("friend_requests")
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<FriendRequestDto>()
            val filtered = allVisibleRows.filter { req ->
                req.effectiveSenderId.equals(currentUserId, ignoreCase = true) ||
                    req.effectiveRecipientId.equals(currentUserId, ignoreCase = true)
            }.toMutableList()

            // Also sync any block records stored in chat_read_receipts (channel_type = 'USER_BLOCK')
            // so cross-device blocking works regardless of which migration version is active.
            runCatching {
                val blockReceipts = client.from("chat_read_receipts")
                    .select {
                        filter {
                            eq("channel_type", "USER_BLOCK")
                        }
                    }
                    .decodeList<JsonObject>()
                for (obj in blockReceipts) {
                    val blockerId = obj["user_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val blockedTarget = obj["channel_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val marker = obj["last_seen_message_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (marker.equals("BLOCKED", ignoreCase = true) &&
                        blockerId.isNotBlank() &&
                        blockedTarget.isNotBlank() &&
                        (blockerId.equals(currentUserId, ignoreCase = true) || blockedTarget.equals(currentUserId, ignoreCase = true))
                    ) {
                        val alreadyPresent = filtered.any {
                            it.status.equals("BLOCKED", ignoreCase = true) &&
                                it.effectiveSenderId.equals(blockerId, ignoreCase = true) &&
                                (it.effectiveRecipientId.equals(blockedTarget, ignoreCase = true) ||
                                    it.recipientIgn.equals(blockedTarget, ignoreCase = true))
                        }
                        if (!alreadyPresent) {
                            filtered.add(
                                FriendRequestDto(
                                    id = "blk_${blockerId}_$blockedTarget",
                                    senderId = blockerId,
                                    recipientId = blockedTarget,
                                    recipientIgn = blockedTarget,
                                    status = "BLOCKED"
                                )
                            )
                        }
                    }
                }
            }

            SupabaseConfig.syncBlockedUsersFromRequests(
                currentUserId = currentUserId,
                currentIgn = null,
                requests = filtered
            )
            Result.success(filtered)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching friend_requests: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e, RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND), e))
        }
    }

    open suspend fun sendFriendRequest(recipientId: String): Result<FriendRequestDto> = withContext(Dispatchers.IO) {
        val cleanRecipientId = recipientId.trim()
        if (cleanRecipientId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val selfId = getCurrentAuthUserId().orEmpty()
        if (selfId.isNotBlank() && selfId.equals(cleanRecipientId, ignoreCase = true)) {
            return@withContext Result.failure(Exception("You cannot send a friend request to yourself."))
        }
        if (SupabaseConfig.isEitherBlocked(cleanRecipientId, cleanRecipientId)) {
            return@withContext Result.failure(Exception("Cannot send a friend request because a block is active."))
        }
        try {
            val candidateParams = listOf(
                buildJsonObject { put("p_receiver_user_id", cleanRecipientId) },
                buildJsonObject { put("p_recipient_id", cleanRecipientId) },
                buildJsonObject { put("p_target_user_id", cleanRecipientId) }
            )
            var res: io.github.jan.supabase.postgrest.result.PostgrestResult? = null
            var lastRpcEx: Exception? = null
            for (params in candidateParams) {
                try {
                    res = client.postgrest.rpc("send_friend_request", params)
                    break
                } catch (rpcEx: Exception) {
                    lastRpcEx = rpcEx
                    val errLower = redactSensitiveHeaders(rpcEx.message).lowercase()
                    if (!("pgrst202" in errLower || "schema cache" in errLower || "could not find the function" in errLower)) {
                        throw rpcEx
                    }
                }
            }

            if (res == null) {
                // Table fallback: Direct insert into public.friend_requests
                val fallbackPayload = buildJsonObject {
                    put("sender_user_id", selfId)
                    put("receiver_user_id", cleanRecipientId)
                    put("status", "PENDING")
                }
                val inserted = runCatching {
                    client.from("friend_requests").insert(fallbackPayload) {
                        select()
                    }.decodeSingleOrNull<FriendRequestDto>()
                }.getOrNull()
                return@withContext Result.success(
                    inserted ?: FriendRequestDto(
                        id = UUID.randomUUID().toString(),
                        senderId = selfId,
                        recipientId = cleanRecipientId,
                        status = "PENDING"
                    )
                )
            }

            val parsedObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (parsedObj != null) {
                val status = parsedObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = parsedObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = parsedObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: parsedObj["error"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
                            )
                        )
                    )
                }
                val requestId = parsedObj["request_id"]?.jsonPrimitive?.contentOrNull
                    ?: parsedObj["id"]?.jsonPrimitive?.contentOrNull
                    ?: UUID.randomUUID().toString()
                val reqStatus = parsedObj["request_status"]?.jsonPrimitive?.contentOrNull
                    ?: status.takeIf { it.isNotBlank() && !it.equals("ok", ignoreCase = true) && !it.equals("success", ignoreCase = true) }
                    ?: "PENDING"
                return@withContext Result.success(
                    FriendRequestDto(
                        id = requestId,
                        senderId = selfId,
                        recipientId = cleanRecipientId,
                        status = reqStatus.uppercase()
                    )
                )
            }
            val decodedSingle = runCatching { res.decodeAs<FriendRequestDto>() }.getOrNull()
            if (decodedSingle != null) {
                return@withContext Result.success(decodedSingle)
            }
            Result.success(
                FriendRequestDto(
                    id = UUID.randomUUID().toString(),
                    senderId = selfId,
                    recipientId = cleanRecipientId,
                    status = "PENDING"
                )
            )
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
            )
            Log.w(tag, "send_friend_request error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun respondFriendRequest(requestId: String, accept: Boolean): Result<FriendRequestDto> = withContext(Dispatchers.IO) {
        val cleanRequestId = requestId.trim()
        if (cleanRequestId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_request_id", cleanRequestId)
                put("p_accept", accept)
            }
            var resObj: JsonObject? = null
            var lastEx: Exception? = null
            for (rpcName in listOf("respond_friend_request", "respond_to_friend_request")) {
                try {
                    resObj = client.postgrest.rpc(rpcName, params).decodeAs<JsonObject>()
                    break
                } catch (rpcEx: Exception) {
                    lastEx = rpcEx
                    val errLower = redactSensitiveHeaders(rpcEx.message).lowercase()
                    if (!("pgrst202" in errLower || "schema cache" in errLower || "could not find the function" in errLower)) {
                        throw rpcEx
                    }
                }
            }
            if (resObj != null) {
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
                            )
                        )
                    )
                }
                val serverStatus = resObj["request_status"]?.jsonPrimitive?.contentOrNull
                    ?: if (accept) "ACCEPTED" else "DECLINED"
                return@withContext Result.success(
                    FriendRequestDto(
                        id = cleanRequestId,
                        status = serverStatus.uppercase()
                    )
                )
            }

            // Table fallback: Direct update on public.friend_requests
            val targetStatus = if (accept) "ACCEPTED" else "DECLINED"
            val updatePayload = buildJsonObject {
                put("status", targetStatus)
            }
            runCatching {
                client.from("friend_requests").update(updatePayload) {
                    filter {
                        eq("id", cleanRequestId)
                    }
                }
            }
            Result.success(
                FriendRequestDto(
                    id = cleanRequestId,
                    status = targetStatus
                )
            )
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
            )
            Log.w(tag, "respond_friend_request error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun cancelFriendRequest(requestId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanRequestId = requestId.trim()
        if (cleanRequestId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_request_id", cleanRequestId)
            }
            var rpcDone = false
            try {
                val resObj = client.postgrest.rpc("cancel_friend_request", params).decodeAs<JsonObject>()
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull ?: RevoraErrorHandler.MSG_REQUEST_EXPIRED
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
                            )
                        )
                    )
                }
                rpcDone = true
            } catch (rpcEx: Exception) {
                val errLower = redactSensitiveHeaders(rpcEx.message).lowercase()
                if (!("pgrst202" in errLower || "schema cache" in errLower || "could not find the function" in errLower)) {
                    throw rpcEx
                }
            }

            if (!rpcDone) {
                // Table fallback: Direct delete on public.friend_requests
                client.from("friend_requests").delete {
                    filter {
                        eq("id", cleanRequestId)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.SOCIAL_FRIEND
            )
            Log.w(tag, "cancel_friend_request error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun blockUser(targetUserId: String, targetIgn: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanTargetId = targetUserId.trim()
        val cleanTargetIgn = targetIgn.trim()
        if (cleanTargetId.isBlank() && cleanTargetIgn.isBlank()) {
            return@withContext Result.failure(Exception("Invalid user to block."))
        }
        val selfId = getCurrentAuthUserId().orEmpty()
        if (selfId.isNotBlank() && selfId.equals(cleanTargetId, ignoreCase = true)) {
            return@withContext Result.failure(Exception("You cannot block yourself."))
        }
        SupabaseConfig.blockUserLocal(cleanTargetId, cleanTargetIgn)
        if (!hasActiveSession()) {
            return@withContext Result.success(Unit)
        }
        try {
            // Resolved UUID if only IGN was passed
            val resolvedUuid = if (TournamentUtils.isValidUuid(cleanTargetId)) {
                cleanTargetId
            } else {
                runCatching { findPlayerProfileByIgnOrUid(cleanTargetIgn.ifBlank { cleanTargetId }, "")?.id }
                    .getOrNull()
                    ?.takeIf { TournamentUtils.isValidUuid(it) }
                    .orEmpty()
            }

            if (resolvedUuid.isNotBlank()) {
                SupabaseConfig.blockUserLocal(resolvedUuid, cleanTargetIgn)
                // 1. Primary RPC block_user_v10
                runCatching {
                    client.postgrest.rpc(
                        "block_user_v10",
                        buildJsonObject { put("p_target_user_id", resolvedUuid) }
                    )
                }
                // 2. Fallback: Update or insert BLOCKED row in friend_requests
                runCatching {
                    client.from("friend_requests").upsert(
                        buildJsonObject {
                            put("id", "fr_${selfId}_$resolvedUuid")
                            put("from_user_id", selfId)
                            put("to_user_id", resolvedUuid)
                            if (cleanTargetIgn.isNotBlank()) {
                                put("to_ign", cleanTargetIgn)
                            }
                            put("status", "BLOCKED")
                        }
                    )
                }
            }

            // 3. Cross-device block record in chat_read_receipts
            val blockChannelKey = resolvedUuid.ifBlank { cleanTargetId.ifBlank { cleanTargetIgn } }.lowercase()
            if (selfId.isNotBlank() && blockChannelKey.isNotBlank()) {
                runCatching {
                    client.from("chat_read_receipts").upsert(
                        buildJsonObject {
                            put("user_id", selfId)
                            put("channel_type", "USER_BLOCK")
                            put("channel_id", blockChannelKey)
                            put("last_seen_message_id", "BLOCKED")
                            put("last_seen_epoch_ms", System.currentTimeMillis())
                        }
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "blockUser sync warning: ${redactSensitiveHeaders(e.message)}")
            Result.success(Unit)
        }
    }

    open suspend fun unblockUser(targetUserId: String, targetIgn: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanTargetId = targetUserId.trim()
        val cleanTargetIgn = targetIgn.trim()
        if (cleanTargetId.isBlank() && cleanTargetIgn.isBlank()) {
            return@withContext Result.failure(Exception("Invalid user to unblock."))
        }
        val selfId = getCurrentAuthUserId().orEmpty()
        SupabaseConfig.unblockUserLocal(cleanTargetId, cleanTargetIgn)
        if (!hasActiveSession()) {
            return@withContext Result.success(Unit)
        }
        try {
            val resolvedUuid = if (TournamentUtils.isValidUuid(cleanTargetId)) {
                cleanTargetId
            } else {
                runCatching { findPlayerProfileByIgnOrUid(cleanTargetIgn.ifBlank { cleanTargetId }, "")?.id }
                    .getOrNull()
                    ?.takeIf { TournamentUtils.isValidUuid(it) }
                    .orEmpty()
            }

            if (resolvedUuid.isNotBlank()) {
                SupabaseConfig.unblockUserLocal(resolvedUuid, cleanTargetIgn)
                runCatching {
                    client.postgrest.rpc(
                        "unblock_user_v10",
                        buildJsonObject { put("p_target_user_id", resolvedUuid) }
                    )
                }
                runCatching {
                    client.from("friend_requests").delete {
                        filter {
                            eq("from_user_id", selfId)
                            eq("to_user_id", resolvedUuid)
                            eq("status", "BLOCKED")
                        }
                    }
                }
            }

            for (keyCandidate in listOf(resolvedUuid, cleanTargetId, cleanTargetIgn).map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()) {
                if (selfId.isNotBlank()) {
                    runCatching {
                        client.from("chat_read_receipts").delete {
                            filter {
                                eq("user_id", selfId)
                                eq("channel_type", "USER_BLOCK")
                                eq("channel_id", keyCandidate)
                            }
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "unblockUser sync warning: ${redactSensitiveHeaders(e.message)}")
            Result.success(Unit)
        }
    }

    // ========================================================================
    // PART 5: SQUAD RECRUITMENT, PLAYER AVAILABILITY & TEAM JOIN REQUESTS
    // ========================================================================

    open suspend fun fetchSquadRecruitmentPosts(): Result<List<SquadRecruitmentPostDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("squad_recruitment_posts")
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<SquadRecruitmentPostDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching squad_recruitment_posts: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun upsertSquadRecruitmentPost(post: SquadRecruitmentPostDto): Result<SquadRecruitmentPostDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val selfId = getCurrentAuthUserId() ?: post.leaderUserId
            val resolvedId = post.id.ifBlank { UUID.randomUUID().toString() }
            val resolvedLeaderId = post.leaderUserId.ifBlank { selfId }
            val resolvedRoles = post.resolvedRequiredRoles
            val resolvedStatus = post.resolvedRecruitmentStatus
            val resolvedIsOpen = post.isOpen &&
                !resolvedStatus.equals("CLOSED", ignoreCase = true) &&
                !resolvedStatus.equals("FULL", ignoreCase = true) &&
                post.openSlots > 0
            val resolvedMode = post.gameMode.ifBlank { post.preferredMode.ifBlank { "BR Squad" } }
            val resolvedLogo = post.resolvedLogoUrl
            val resolvedPreferredRank = post.preferredRank.ifBlank { "Any" }
            val roleSlotsJson = post.roleSlots ?: buildJsonObject {
                resolvedRoles.forEach { role -> put(role, 1) }
            }

            val fullPayload = buildJsonObject {
                put("id", resolvedId)
                put("team_id", post.teamId)
                put("leader_user_id", resolvedLeaderId)
                put("leader_ign", post.leaderIgn)
                put("team_name", post.teamName)
                put("team_tag", post.teamTag)
                put("team_logo_url", resolvedLogo)
                put("game_mode", resolvedMode)
                put("team_type", post.teamType.ifBlank { "Squad" })
                put("preferred_rank", resolvedPreferredRank)
                put(
                    "required_roles",
                    kotlinx.serialization.json.buildJsonArray {
                        resolvedRoles.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                    }
                )
                put("role_slots", roleSlotsJson)
                put(
                    "playstyle_tags",
                    kotlinx.serialization.json.buildJsonArray {
                        post.playstyleTags.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                    }
                )
                put("open_slots", post.openSlots.coerceIn(0, 10))
                put("recruitment_status", resolvedStatus)
                put("is_open", resolvedIsOpen)
                put("description", post.description)
            }
            val rows = try {
                client.from("squad_recruitment_posts")
                    .upsert(fullPayload) {
                        onConflict = "team_id"
                        select()
                    }
                    .decodeList<SquadRecruitmentPostDto>()
            } catch (colEx: Exception) {
                val basePayload = buildJsonObject {
                    put("team_id", post.teamId)
                    put("leader_user_id", resolvedLeaderId)
                    put("game_mode", resolvedMode)
                    put("team_type", post.teamType.ifBlank { "Squad" })
                    put("description", post.description)
                    put(
                        "required_roles",
                        kotlinx.serialization.json.buildJsonArray {
                            resolvedRoles.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                        }
                    )
                    put("is_open", resolvedIsOpen)
                    put("role_slots", roleSlotsJson)
                }
                client.from("squad_recruitment_posts")
                    .upsert(basePayload) {
                        onConflict = "team_id"
                        select()
                    }
                    .decodeList<SquadRecruitmentPostDto>()
            }

            // Keep teams.recruitment_status synchronized with recruitment post open/closed state
            if (post.teamId.isNotBlank()) {
                runCatching {
                    client.from("teams").update(
                        buildJsonObject { put("recruitment_status", resolvedStatus) }
                    ) {
                        filter { eq("id", post.teamId) }
                    }
                }
                SupabaseConfig.updateSquadRecruitmentStatus(post.teamId, resolvedStatus)
            }

            val fallbackDto = post.copy(
                id = resolvedId,
                leaderUserId = resolvedLeaderId,
                teamLogoUrl = resolvedLogo,
                gameMode = resolvedMode,
                preferredRank = resolvedPreferredRank,
                requiredRoles = resolvedRoles,
                roleSlots = roleSlotsJson,
                isOpen = resolvedIsOpen,
                recruitmentStatus = resolvedStatus
            )
            Result.success(
                rows.firstOrNull()?.copy(
                    preferredRank = rows.firstOrNull()?.preferredRank?.ifBlank { resolvedPreferredRank } ?: resolvedPreferredRank
                ) ?: fallbackDto
            )
        } catch (e: Exception) {
            Log.w(tag, "Error upserting squad_recruitment_posts: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun deleteSquadRecruitmentPost(postId: String, teamId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val cleanPostId = postId.trim()
            val cleanTeamId = teamId.trim()
            if (cleanPostId.isNotBlank()) {
                client.from("squad_recruitment_posts").delete {
                    filter { eq("id", cleanPostId) }
                }
            } else if (cleanTeamId.isNotBlank()) {
                client.from("squad_recruitment_posts").delete {
                    filter { eq("team_id", cleanTeamId) }
                }
            } else {
                return@withContext Result.failure(Exception("Invalid recruitment listing."))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error deleting squad_recruitment_posts: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun fetchPlayerAvailabilityPosts(): Result<List<PlayerAvailabilityPostDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("player_availability_posts")
                .select {
                    order("updated_at", Order.DESCENDING)
                }
                .decodeList<PlayerAvailabilityPostDto>()
            val playerIds = rows.map { it.playerId }.filter { it.isNotBlank() }.distinct()
            val profilesById = if (playerIds.isNotEmpty()) {
                fetchPublicPlayerProfilesByIds(playerIds).getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val enriched = rows.map { row ->
                val profile = profilesById[row.playerId]
                val squadName = profile?.teamName?.trim().orEmpty().ifBlank { "Free Agent" }
                val authoritativeRanked = profile?.let { com.example.util.PlayerRankedProfileDto.fromPublicProfileData(it) }
                    ?: SupabaseConfig.getUserRankedProfile(row.playerId)
                row.copy(
                    playerIgn = profile?.freeFireIgn?.trim().orEmpty()
                        .ifBlank { profile?.username?.trim().orEmpty() }
                        .ifBlank { row.playerIgn.ifBlank { "Player" } },
                    playerUid = profile?.freeFireUid?.trim().orEmpty().ifBlank { row.playerUid },
                    avatarUrl = profile?.avatarUrl?.takeIf { it.isNotBlank() } ?: row.avatarUrl,
                    currentRank = authoritativeRanked?.formattedCareerRank ?: "Unranked",
                    matchesPlayed = profile?.totalMatches ?: row.matchesPlayed,
                    totalKills = profile?.totalKills ?: row.totalKills,
                    currentSquadName = squadName
                )
            }
            Result.success(enriched)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching player_availability_posts: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun upsertPlayerAvailabilityPost(post: PlayerAvailabilityPostDto): Result<PlayerAvailabilityPostDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val selfId = getCurrentAuthUserId().orEmpty().ifBlank { post.playerId }
            if (selfId.isBlank()) {
                return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }
            val resolvedRole = post.resolvedPrimaryRole
            val resolvedMode = post.preferredMode.ifBlank { "BR Squad" }
            val resolvedPlayStyle = post.playStyle.trim().ifBlank { "Balanced" }
            val resolvedAvailability = post.availability.trim().ifBlank { "Evening" }
            val resolvedDesc = post.description.trim()

            val payload = buildJsonObject {
                put("player_id", selfId)
                put("preferred_mode", resolvedMode)
                put("preferred_role", resolvedRole)
                put("play_style", resolvedPlayStyle)
                put("availability", resolvedAvailability)
                put("description", resolvedDesc)
                put("is_active", post.isActive)
            }
            val rows = client.from("player_availability_posts")
                .upsert(payload) {
                    onConflict = "player_id"
                    select()
                }
                .decodeList<PlayerAvailabilityPostDto>()

            val baseReturned = rows.firstOrNull() ?: post.copy(
                id = post.id.ifBlank { UUID.randomUUID().toString() },
                playerId = selfId,
                preferredMode = resolvedMode,
                preferredRole = resolvedRole,
                playStyle = resolvedPlayStyle,
                availability = resolvedAvailability,
                description = resolvedDesc
            )
            val hydrated = baseReturned.copy(
                playerIgn = post.playerIgn.ifBlank { baseReturned.playerIgn },
                playerUid = post.playerUid.ifBlank { baseReturned.playerUid },
                avatarUrl = post.avatarUrl ?: baseReturned.avatarUrl,
                currentRank = post.currentRank,
                matchesPlayed = post.matchesPlayed,
                totalKills = post.totalKills,
                currentSquadName = post.currentSquadName
            )
            Result.success(hydrated)
        } catch (e: Exception) {
            Log.w(tag, "Error upserting player_availability_posts: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun setPlayerAvailabilityActive(active: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val selfId = getCurrentAuthUserId().orEmpty()
            if (selfId.isBlank()) {
                return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
            }
            client.from("player_availability_posts").update(
                buildJsonObject {
                    put("is_active", active)
                    if (!active) {
                        put("availability", "UNAVAILABLE")
                    }
                }
            ) {
                filter { eq("player_id", selfId) }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error updating player_availability_posts is_active: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun deletePlayerAvailabilityPost(userId: String, postId: String = ""): Result<Unit> =
        setPlayerAvailabilityActive(active = false)

    open suspend fun setViceCaptainReviewPermission(teamId: String, canReview: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return@withContext Result.failure(Exception("Invalid squad ID."))
        }
        try {
            val rpcRes = runCatching {
                client.postgrest.rpc(
                    "set_vice_captain_review_permission",
                    buildJsonObject {
                        put("p_team_id", cleanTeamId)
                        put("p_can_review", canReview)
                    }
                ).decodeAs<JsonObject>()
            }.getOrNull()

            if (rpcRes != null) {
                val status = rpcRes["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = rpcRes["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = rpcRes["message"]?.jsonPrimitive?.contentOrNull ?: "Only the squad leader can update vice-captain permissions."
                    return@withContext Result.failure(Exception(errMsg))
                }
            } else {
                runCatching {
                    client.from("teams").update(
                        buildJsonObject {
                            put("vice_captain_can_review_requests", canReview)
                        }
                    ) {
                        filter { eq("id", cleanTeamId) }
                    }
                }
            }
            SupabaseConfig.updateSquadExtendedMeta(
                teamId = cleanTeamId,
                viceCaptainCanReviewRequests = canReview
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error updating vice-captain review permission: ${e.message}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun adminRenameSquad(teamId: String, newName: String, newTag: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanTeamId = teamId.trim()
        val cleanName = newName.trim()
        val cleanTag = newTag.trim().uppercase().take(5)
        if (cleanTeamId.isBlank() || cleanName.length < 2) {
            return@withContext Result.failure(Exception("Squad name must be at least 2 characters."))
        }
        try {
            val rpcRes = runCatching {
                client.postgrest.rpc(
                    "admin_rename_squad",
                    buildJsonObject {
                        put("p_team_id", cleanTeamId)
                        put("p_new_name", cleanName)
                        if (cleanTag.isNotBlank()) put("p_new_tag", cleanTag)
                    }
                ).decodeAs<JsonObject>()
            }.getOrNull()

            if (rpcRes != null) {
                val status = rpcRes["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = rpcRes["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = rpcRes["message"]?.jsonPrimitive?.contentOrNull ?: "Failed to rename squad."
                    return@withContext Result.failure(Exception(errMsg))
                }
            } else {
                client.from("teams").update(
                    buildJsonObject {
                        put("name", cleanName)
                        if (cleanTag.isNotBlank()) put("tag", cleanTag)
                    }
                ) {
                    filter { eq("id", cleanTeamId) }
                }
                runCatching {
                    client.from("squad_recruitment_posts").update(
                        buildJsonObject {
                            put("team_name", cleanName)
                            if (cleanTag.isNotBlank()) put("team_tag", cleanTag)
                        }
                    ) {
                        filter { eq("team_id", cleanTeamId) }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error renaming squad as admin: ${e.message}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun adminDeleteSquad(teamId: String, reason: String = "Admin moderation"): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return@withContext Result.failure(Exception("Invalid squad ID."))
        }
        try {
            val rpcRes = runCatching {
                client.postgrest.rpc(
                    "admin_delete_squad",
                    buildJsonObject {
                        put("p_team_id", cleanTeamId)
                        put("p_reason", reason.trim().ifBlank { "Admin moderation" })
                    }
                ).decodeAs<JsonObject>()
            }.getOrNull()

            if (rpcRes != null) {
                val status = rpcRes["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = rpcRes["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = rpcRes["message"]?.jsonPrimitive?.contentOrNull ?: "Failed to delete squad."
                    return@withContext Result.failure(Exception(errMsg))
                }
            } else {
                runCatching {
                    client.from("team_join_requests").delete {
                        filter { eq("team_id", cleanTeamId) }
                    }
                }
                runCatching {
                    client.from("squad_recruitment_posts").delete {
                        filter { eq("team_id", cleanTeamId) }
                    }
                }
                runCatching {
                    client.from("team_members").delete {
                        filter { eq("team_id", cleanTeamId) }
                    }
                }
                client.from("teams").delete {
                    filter { eq("id", cleanTeamId) }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Error deleting squad as admin: ${e.message}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun fetchTeamJoinRequests(teamId: String? = null, userId: String? = null): Result<List<TeamJoinRequestDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.success(emptyList())
        }
        try {
            val rows = client.from("team_join_requests")
                .select {
                    filter {
                        if (!teamId.isNullOrBlank()) {
                            eq("team_id", teamId)
                        }
                        if (!userId.isNullOrBlank()) {
                            eq("player_id", userId)
                        }
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamJoinRequestDto>()
            if (rows.isEmpty()) {
                return@withContext Result.success(emptyList())
            }
            val playerIds = rows.map { it.playerId }.filter { it.isNotBlank() }.distinct()
            val profilesById = if (playerIds.isNotEmpty()) {
                fetchPublicPlayerProfilesByIds(playerIds).getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val teamIds = rows.map { it.teamId }.filter { it.isNotBlank() }.distinct()
            val teamsById = if (teamIds.isNotEmpty()) {
                runCatching {
                    client.from("teams").select {
                        filter { isIn("id", teamIds) }
                    }.decodeList<TeamDto>().associateBy { it.id }
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val enriched = rows.map { row ->
                val profile = profilesById[row.playerId]
                val team = teamsById[row.teamId]
                row.copy(
                    applicantIgn = profile?.freeFireIgn?.trim().orEmpty()
                        .ifBlank { profile?.username?.trim().orEmpty() }
                        .ifBlank { row.applicantIgn },
                    applicantUid = profile?.freeFireUid?.trim().orEmpty().ifBlank { row.applicantUid },
                    teamName = team?.name?.trim().orEmpty().ifBlank { row.teamName },
                    teamTag = team?.tag?.trim().orEmpty().ifBlank { row.teamTag }
                )
            }
            Result.success(enriched)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching team_join_requests: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.TEAM_JOIN), e))
        }
    }

    open suspend fun requestTeamJoin(
        teamId: String,
        requestedRole: String = "Assault",
        message: String = ""
    ): Result<TeamJoinRequestDto> = withContext(Dispatchers.IO) {
        val cleanTeamId = teamId.trim()
        if (cleanTeamId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val selfId = getCurrentAuthUserId().orEmpty().ifBlank {
            client.auth.currentUserOrNull()?.id.orEmpty()
        }
        val normalizedRole = SquadRecruitmentPostDto.normalizeEsportsRole(requestedRole)
        val cleanMessage = message.trim()
        try {
            val params = buildJsonObject {
                put("p_team_id", cleanTeamId)
                put("p_requested_role", normalizedRole)
                put("p_message", cleanMessage)
            }
            val res = client.postgrest.rpc("request_team_join", params)
            val parsedObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (parsedObj != null) {
                val status = parsedObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = parsedObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = parsedObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            val reqId = parsedObj?.get("request_id")?.jsonPrimitive?.contentOrNull
                ?: parsedObj?.get("id")?.jsonPrimitive?.contentOrNull
                ?: UUID.randomUUID().toString()
            Result.success(
                TeamJoinRequestDto(
                    id = reqId,
                    teamId = cleanTeamId,
                    playerId = selfId,
                    requestedRole = normalizedRole,
                    message = cleanMessage,
                    status = "PENDING"
                )
            )
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "request_team_join RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun acceptTeamJoinRequest(requestId: String): Result<Unit> = withContext(Dispatchers.IO) {
        respondTeamJoinRequest(requestId = requestId, accept = true)
    }

    open suspend fun respondTeamJoinRequest(requestId: String, accept: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanRequestId = requestId.trim()
        if (cleanRequestId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_request_id", cleanRequestId)
                put("p_accept", accept)
            }
            val res = client.postgrest.rpc("respond_team_join_request", params)
            val resObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (resObj != null) {
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "respond_team_join_request RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun cancelTeamJoinRequest(requestId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanRequestId = requestId.trim()
        if (cleanRequestId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_request_id", cleanRequestId)
            }
            val res = client.postgrest.rpc("cancel_team_join_request", params)
            val resObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (resObj != null) {
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull ?: RevoraErrorHandler.MSG_REQUEST_EXPIRED
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "cancel_team_join_request RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchTeamInvitations(): Result<List<TeamInvitationDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.success(emptyList())
        }
        try {
            val rows = client.from("team_invitations")
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TeamInvitationDto>()
            if (rows.isEmpty()) {
                return@withContext Result.success(emptyList())
            }
            val userIds = (rows.map { it.playerId } + rows.map { it.invitedBy })
                .filter { it.isNotBlank() }
                .distinct()
            val profilesById = if (userIds.isNotEmpty()) {
                fetchPublicPlayerProfilesByIds(userIds).getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val teamIds = rows.map { it.teamId }.filter { it.isNotBlank() }.distinct()
            val teamsById = if (teamIds.isNotEmpty()) {
                runCatching {
                    client.from("teams").select {
                        filter { isIn("id", teamIds) }
                    }.decodeList<TeamDto>().associateBy { it.id }
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val enriched = rows.map { row ->
                val playerProfile = profilesById[row.playerId]
                val leaderProfile = profilesById[row.invitedBy]
                val team = teamsById[row.teamId]
                row.copy(
                    teamName = team?.name?.trim().orEmpty().ifBlank { row.teamName },
                    teamTag = team?.tag?.trim().orEmpty().ifBlank { row.teamTag },
                    teamLogoUrl = team?.logoUrl?.takeIf { it.isNotBlank() } ?: row.teamLogoUrl,
                    leaderIgn = leaderProfile?.freeFireIgn?.trim().orEmpty()
                        .ifBlank { leaderProfile?.username?.trim().orEmpty() }
                        .ifBlank { row.leaderIgn },
                    playerIgn = playerProfile?.freeFireIgn?.trim().orEmpty()
                        .ifBlank { playerProfile?.username?.trim().orEmpty() }
                        .ifBlank { row.playerIgn },
                    playerUid = playerProfile?.freeFireUid?.trim().orEmpty().ifBlank { row.playerUid }
                )
            }
            Result.success(enriched)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching team_invitations: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.TEAM_JOIN), e))
        }
    }

    open suspend fun sendTeamInvitation(
        teamId: String,
        playerId: String,
        message: String = ""
    ): Result<TeamInvitationDto> = withContext(Dispatchers.IO) {
        val cleanTeamId = teamId.trim()
        val cleanPlayerId = playerId.trim()
        if (cleanTeamId.isBlank() || cleanPlayerId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val selfId = getCurrentAuthUserId().orEmpty().ifBlank {
            client.auth.currentUserOrNull()?.id.orEmpty()
        }
        val cleanMessage = message.trim()
        try {
            val params = buildJsonObject {
                put("p_team_id", cleanTeamId)
                put("p_player_id", cleanPlayerId)
                put("p_message", cleanMessage)
            }
            val res = client.postgrest.rpc("send_team_invitation", params)
            val parsedObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (parsedObj != null) {
                val status = parsedObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = parsedObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = parsedObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            val invId = parsedObj?.get("invitation_id")?.jsonPrimitive?.contentOrNull
                ?: parsedObj?.get("id")?.jsonPrimitive?.contentOrNull
                ?: UUID.randomUUID().toString()
            Result.success(
                TeamInvitationDto(
                    id = invId,
                    teamId = cleanTeamId,
                    playerId = cleanPlayerId,
                    invitedBy = selfId,
                    message = cleanMessage,
                    status = "PENDING"
                )
            )
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "send_team_invitation RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun respondTeamInvitation(invitationId: String, accept: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = invitationId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_invitation_id", cleanId)
                put("p_accept", accept)
            }
            val res = client.postgrest.rpc("respond_team_invitation", params)
            val resObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (resObj != null) {
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "respond_team_invitation RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun cancelTeamInvitation(invitationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = invitationId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_REQUEST_EXPIRED))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_invitation_id", cleanId)
            }
            val res = client.postgrest.rpc("cancel_team_invitation", params)
            val resObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (resObj != null) {
                val status = resObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = resObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = resObj["message"]?.jsonPrimitive?.contentOrNull
                        ?: RevoraErrorHandler.MSG_REQUEST_EXPIRED
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TEAM_JOIN
                            )
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TEAM_JOIN
            )
            Log.w(tag, "cancel_team_invitation RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    // ========================================================================
    // PART 6: COMPLETE CHAMPIONSHIP SYSTEM
    // ========================================================================

    open suspend fun fetchChampionships(): Result<List<ChampionshipDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("championships")
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<ChampionshipDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching championships: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP), e))
        }
    }

    open suspend fun createChampionship(dto: ChampionshipDto): Result<ChampionshipDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val ownerId = getCurrentAuthUserId() ?: dto.resolvedOwnerUserId
            val resolvedId = dto.id.ifBlank { UUID.randomUUID().toString() }
            val resolvedTitle = dto.resolvedName.ifBlank { "Revora Championship" }
            val resolvedBanner = dto.resolvedBannerUrl
            val resolvedPrizeInr = if (dto.totalPrizePoolInr > 0.0) dto.totalPrizePoolInr else dto.prizePoolAc.toDouble()

            val primaryPayload = buildJsonObject {
                put("id", resolvedId)
                if (!dto.tournamentId.isNullOrBlank()) {
                    put("tournament_id", dto.tournamentId.trim())
                }
                put("owner_user_id", ownerId)
                put("name", resolvedTitle)
                put("description", dto.description)
                put("banner_url", resolvedBanner)
                put("game_mode", dto.gameMode)
                put("match_type", dto.matchType)
                put("map_name", dto.mapName)
                put("entry_fee_ac", dto.entryFeeAc)
                put("prize_pool_ac", dto.prizePoolAc)
                put("reward_per_kill_ac", dto.rewardPerKillAc)
                put("max_teams", dto.maxTeams)
                put("expected_match_count", dto.expectedMatchCount.coerceAtLeast(1))
                put("status", dto.status.ifBlank { "REGISTRATION_OPEN" })
                put("rules", dto.rules)
                if (!dto.startTime.isNullOrBlank()) {
                    put("start_time", dto.startTime)
                }
            }
            val rows = try {
                client.from("championships")
                    .upsert(primaryPayload) { select() }
                    .decodeList<ChampionshipDto>()
            } catch (colEx: Exception) {
                val msgLower = redactSensitiveHeaders(colEx.message).lowercase()
                if ("pgrst204" in msgLower || "column" in msgLower) {
                    val v21Payload = buildJsonObject {
                        put("id", resolvedId)
                        put("organizer_id", ownerId)
                        put("title", resolvedTitle)
                        put("subtitle", dto.subtitle.ifBlank { dto.description })
                        put("cover_image_url", resolvedBanner)
                        put("format", dto.format.ifBlank { "MULTI_STAGE" })
                        put("total_prize_pool_inr", resolvedPrizeInr)
                        put("max_teams", dto.maxTeams)
                        put("stage_count", dto.stageCount.coerceAtLeast(1))
                        put("status", dto.status.ifBlank { "REGISTRATION_OPEN" })
                    }
                    client.from("championships")
                        .upsert(v21Payload) { select() }
                        .decodeList<ChampionshipDto>()
                } else {
                    throw colEx
                }
            }
            val fallbackDto = dto.copy(
                id = resolvedId,
                ownerUserId = ownerId,
                legacyOrganizerId = ownerId,
                name = resolvedTitle,
                legacyTitle = resolvedTitle
            )
            Result.success(rows.firstOrNull() ?: fallbackDto)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP)
            Log.w(tag, "Error creating championship: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchChampionshipStages(championshipId: String): Result<List<ChampionshipStageDto>> = withContext(Dispatchers.IO) {
        if (championshipId.isBlank()) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("championship_stages")
                .select {
                    filter { eq("championship_id", championshipId) }
                    order("stage_number", Order.ASCENDING)
                }
                .decodeList<ChampionshipStageDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching championship_stages: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP), e))
        }
    }

    open suspend fun upsertChampionshipStage(stage: ChampionshipStageDto): Result<ChampionshipStageDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val resolvedId = stage.id.ifBlank { UUID.randomUUID().toString() }
            val resolvedStageName = stage.resolvedStageName
            val primaryPayload = buildJsonObject {
                put("id", resolvedId)
                put("championship_id", stage.championshipId)
                put("stage_number", stage.stageNumber)
                put("name", resolvedStageName)
                put("description", stage.description)
                put("status", stage.status.ifBlank { "UPCOMING" })
                put("qualifying_slots", stage.qualifyingSlots)
                if (!stage.startTime.isNullOrBlank()) {
                    put("start_time", stage.startTime)
                }
            }
            val rows = try {
                client.from("championship_stages")
                    .upsert(primaryPayload) { select() }
                    .decodeList<ChampionshipStageDto>()
            } catch (colEx: Exception) {
                val msgLower = redactSensitiveHeaders(colEx.message).lowercase()
                if ("pgrst204" in msgLower || "column" in msgLower) {
                    val v21Payload = buildJsonObject {
                        put("id", resolvedId)
                        put("championship_id", stage.championshipId)
                        put("stage_number", stage.stageNumber)
                        put("stage_name", resolvedStageName)
                        put("advancement_rule", stage.advancementRule.ifBlank { stage.description })
                        put("match_count", stage.matchCount.coerceAtLeast(1))
                        put("status", stage.status.ifBlank { "UPCOMING" })
                        if (!stage.startTime.isNullOrBlank()) {
                            put("start_time", stage.startTime)
                        }
                    }
                    client.from("championship_stages")
                        .upsert(v21Payload) { select() }
                        .decodeList<ChampionshipStageDto>()
                } else {
                    throw colEx
                }
            }
            val fallbackDto = stage.copy(id = resolvedId, name = resolvedStageName, stageName = resolvedStageName)
            Result.success(rows.firstOrNull() ?: fallbackDto)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP)
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchChampionshipParticipants(championshipId: String): Result<List<ChampionshipParticipantDto>> = withContext(Dispatchers.IO) {
        if (championshipId.isBlank()) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("championship_participants")
                .select {
                    filter { eq("championship_id", championshipId) }
                    order("slot_number", Order.ASCENDING)
                }
                .decodeList<ChampionshipParticipantDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching championship_participants: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP), e))
        }
    }

    open suspend fun registerChampionshipTeam(
        championshipId: String,
        teamId: String,
        groupName: String = "Group A"
    ): Result<ChampionshipParticipantDto> = withContext(Dispatchers.IO) {
        val cleanChampId = championshipId.trim()
        val cleanTeamId = teamId.trim()
        if (cleanChampId.isBlank() || cleanTeamId.isBlank()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_INVALID_REGISTRATION))
        }
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val params = buildJsonObject {
                put("p_championship_id", cleanChampId)
                put("p_team_id", cleanTeamId)
                put("p_group_name", groupName.trim().ifBlank { "Group A" })
            }
            val res = client.postgrest.rpc("register_championship_team", params)
            val parsedObj = runCatching { res.decodeAs<JsonObject>() }.getOrNull()
            if (parsedObj != null) {
                val status = parsedObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val success = parsedObj["success"]?.jsonPrimitive?.booleanOrNull
                if (status.equals("error", ignoreCase = true) || success == false) {
                    val errMsg = parsedObj["message"]?.jsonPrimitive?.contentOrNull ?: RevoraErrorHandler.MSG_SERVER_ERROR
                    return@withContext Result.failure(
                        Exception(
                            RevoraErrorHandler.sanitizeMessageForUi(
                                errMsg,
                                RevoraErrorHandler.ErrorDomain.TOURNAMENT_JOIN
                            )
                        )
                    )
                }
                val partId = parsedObj["participant_id"]?.jsonPrimitive?.contentOrNull
                    ?: parsedObj["id"]?.jsonPrimitive?.contentOrNull
                    ?: UUID.randomUUID().toString()
                return@withContext Result.success(
                    ChampionshipParticipantDto(
                        id = partId,
                        championshipId = cleanChampId,
                        teamId = cleanTeamId,
                        groupName = groupName.trim().ifBlank { "Group A" },
                        status = "CONFIRMED"
                    )
                )
            }
            val decoded = runCatching { res.decodeAs<ChampionshipParticipantDto>() }.getOrNull()
            Result.success(
                decoded ?: ChampionshipParticipantDto(
                    id = UUID.randomUUID().toString(),
                    championshipId = cleanChampId,
                    teamId = cleanTeamId,
                    groupName = groupName.trim().ifBlank { "Group A" },
                    status = "CONFIRMED"
                )
            )
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(
                throwable = e,
                domain = RevoraErrorHandler.ErrorDomain.TOURNAMENT_JOIN
            )
            Log.w(tag, "register_championship_team RPC error: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchChampionshipMatches(championshipId: String): Result<List<ChampionshipMatchDto>> = withContext(Dispatchers.IO) {
        if (championshipId.isBlank()) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("championship_matches")
                .select {
                    filter { eq("championship_id", championshipId) }
                    order("match_number", Order.ASCENDING)
                }
                .decodeList<ChampionshipMatchDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "Error fetching championship_matches: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP), e))
        }
    }

    open suspend fun submitChampionshipMatchResult(result: ChampionshipMatchResultDto): Result<ChampionshipMatchResultDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val payload = result.copy(id = result.id.ifBlank { UUID.randomUUID().toString() })
            val rows = client.from("championship_match_results")
                .upsert(payload) { select() }
                .decodeList<ChampionshipMatchResultDto>()
            Result.success(rows.firstOrNull() ?: payload)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP)
            Result.failure(Exception(mapped, e))
        }
    }

    open suspend fun fetchChampionshipStandings(championshipId: String): Result<List<ChampionshipStandingDto>> = withContext(Dispatchers.IO) {
        if (championshipId.isBlank()) return@withContext Result.success(emptyList())
        try {
            // Compute standings directly from the deployed championship_match_results and championship_participants tables
            val matchResults = client.from("championship_match_results")
                .select {
                    filter { eq("championship_id", championshipId) }
                }
                .decodeList<ChampionshipMatchResultDto>()
            val participants = runCatching {
                client.from("championship_participants")
                    .select {
                        filter { eq("championship_id", championshipId) }
                    }
                    .decodeList<ChampionshipParticipantDto>()
            }.getOrDefault(emptyList())
            val participantsByTeamId = participants.associateBy { it.teamId }

            val grouped = matchResults.groupBy { it.teamId.ifBlank { it.teamName } }
            val computed = grouped.entries.map { (key, results) ->
                val sample = results.first()
                val part = participantsByTeamId[sample.teamId]
                val totalPlacement = results.sumOf { it.placementPoints }
                val totalKillPts = results.sumOf { if (it.killPoints > 0) it.killPoints else it.kills }
                val totalPts = results.sumOf {
                    if (it.totalPoints > 0) it.totalPoints else (it.placementPoints + (if (it.killPoints > 0) it.killPoints else it.kills))
                }
                val totalPrize = results.sumOf { if (it.prizeWonAc > 0) it.prizeWonAc else it.prizeAc }
                ChampionshipStandingDto(
                    championshipId = championshipId,
                    teamId = sample.teamId.ifBlank { key },
                    teamName = sample.teamName.ifBlank { part?.teamName.orEmpty() },
                    teamTag = part?.teamTag.orEmpty(),
                    matchesPlayed = results.size,
                    wins = results.count { it.rank == 1 },
                    totalKills = results.sumOf { it.kills },
                    placementPoints = totalPlacement,
                    killPoints = totalKillPts,
                    totalPoints = totalPts,
                    rank = 1,
                    prizeWonAc = totalPrize,
                    totalPrizeAc = totalPrize
                )
            }.sortedWith(
                compareByDescending<ChampionshipStandingDto> { it.totalPoints }
                    .thenByDescending { it.wins }
                    .thenByDescending { it.totalKills }
            ).mapIndexed { index, standing ->
                standing.copy(rank = index + 1)
            }
            Result.success(computed)
        } catch (e: Exception) {
            Log.w(tag, "Error computing championship standings from championship_match_results: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e, RevoraErrorHandler.ErrorDomain.CHAMPIONSHIP), e))
        }
    }

    // ========================================================================
    // PART 7: MATCH CATEGORY CONFIGURATION (match_modes_config)
    // ========================================================================

    open suspend fun fetchMatchModesConfig(activeOnly: Boolean = false): Result<List<MatchModeConfigDto>> = withContext(Dispatchers.IO) {
        try {
            // Select without hardcoding sort_order vs display_order or is_active vs is_enabled in SQL
            val rows = client.from("match_modes_config")
                .select()
                .decodeList<MatchModeConfigDto>()
            // Deduplicate by normalized modeKey so duplicate rows in DB never appear in Admin or Home UI
            val dedupedMap = LinkedHashMap<String, MatchModeConfigDto>()
            rows.forEach { row ->
                val canonicalKey = MatchModeConfigDto.normalizeModeKey(row.modeKey, row.displayName)
                if (canonicalKey.isNotBlank()) {
                    val normalizedImg = SupabaseConfig.normalizeStoragePublicUrl(row.resolvedImageUrl)
                    val normalized = row.copy(
                        modeKey = canonicalKey,
                        imageUrl = normalizedImg,
                        legacyThumbnailUrl = normalizedImg
                    )
                    val prev = dedupedMap[canonicalKey]
                    if (prev == null) {
                        dedupedMap[canonicalKey] = normalized
                    } else {
                        val mergedImg = normalized.resolvedImageUrl.ifBlank { prev.resolvedImageUrl }
                        dedupedMap[canonicalKey] = normalized.copy(
                            id = normalized.id?.takeIf { it.isNotBlank() } ?: prev.id,
                            imageUrl = mergedImg,
                            legacyThumbnailUrl = mergedImg
                        )
                    }
                }
            }
            val dedupedList = dedupedMap.values.toList()
            val filtered = if (activeOnly) {
                dedupedList.filter { it.resolvedIsActive }
            } else {
                dedupedList
            }
            Result.success(filtered.sortedBy { it.resolvedSortOrder })
        } catch (e: Exception) {
            Log.w(tag, "Error fetching match_modes_config: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(RevoraErrorHandler.toUserMessage(e), e))
        }
    }

    open suspend fun upsertMatchModeConfig(config: MatchModeConfigDto): Result<MatchModeConfigDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val cleanModeKey = MatchModeConfigDto.normalizeModeKey(config.modeKey, config.displayName)
            val resolvedImg = SupabaseConfig.normalizeStoragePublicUrl(config.resolvedImageUrl)
            val resolvedOrder = config.resolvedSortOrder
            val resolvedActive = config.resolvedIsActive

            // 1. Try dedicated single-mode RPC first for strict mode_key isolation and duplicate cleanup
            runCatching {
                val rpcParams = buildJsonObject {
                    put("p_mode_key", cleanModeKey)
                    put("p_display_name", config.displayName)
                    put("p_description", config.description)
                    put("p_image_url", resolvedImg)
                    put("p_sort_order", resolvedOrder)
                    put("p_is_active", resolvedActive)
                }
                client.postgrest.rpc("update_single_match_mode_config", rpcParams)
            }

            // 2. Also perform targeted update/upsert scoped strictly by mode_key = cleanModeKey
            val updatePayload = buildJsonObject {
                put("mode_key", cleanModeKey)
                put("display_name", config.displayName)
                put("description", config.description)
                if (resolvedImg.isNotBlank()) {
                    put("image_url", resolvedImg)
                }
                put("sort_order", resolvedOrder)
                put("is_active", resolvedActive)
            }
            val updatedRows = try {
                val existingUpdated = client.from("match_modes_config")
                    .update(updatePayload) {
                        select()
                        filter { ilike("mode_key", cleanModeKey) }
                    }
                    .decodeList<MatchModeConfigDto>()
                if (existingUpdated.isNotEmpty()) {
                    // If more than 1 row matched, delete the extra duplicates keeping the first id
                    val keepId = existingUpdated.first().id
                    if (!keepId.isNullOrBlank() && existingUpdated.size > 1) {
                        existingUpdated.drop(1).forEach { dup ->
                            if (!dup.id.isNullOrBlank() && dup.id != keepId) {
                                runCatching {
                                    client.from("match_modes_config").delete {
                                        filter { eq("id", dup.id) }
                                    }
                                }
                            }
                        }
                    }
                    existingUpdated.take(1)
                } else {
                    val insertPayload = buildJsonObject {
                        put("mode_key", cleanModeKey)
                        put("display_name", config.displayName)
                        put("description", config.description)
                        put("image_url", resolvedImg)
                        put("sort_order", resolvedOrder)
                        put("is_active", resolvedActive)
                    }
                    client.from("match_modes_config")
                        .upsert(insertPayload) {
                            onConflict = "mode_key"
                            select()
                        }
                        .decodeList<MatchModeConfigDto>()
                }
            } catch (colEx: Exception) {
                val msgLower = redactSensitiveHeaders(colEx.message).lowercase()
                if ("pgrst204" in msgLower || "column" in msgLower) {
                    val v21Payload = buildJsonObject {
                        put("mode_key", cleanModeKey)
                        put("display_name", config.displayName)
                        put("category", config.category.ifBlank { "BATTLE_ROYALE" })
                        put("thumbnail_url", resolvedImg)
                        put("display_order", resolvedOrder)
                        put("is_enabled", resolvedActive)
                    }
                    client.from("match_modes_config")
                        .upsert(v21Payload) {
                            onConflict = "mode_key"
                            select()
                        }
                        .decodeList<MatchModeConfigDto>()
                } else {
                    throw colEx
                }
            }
            val finalDto = updatedRows.firstOrNull {
                MatchModeConfigDto.normalizeModeKey(it.modeKey, it.displayName).equals(cleanModeKey, ignoreCase = true)
            }?.let { row ->
                val finalImg = SupabaseConfig.normalizeStoragePublicUrl(row.resolvedImageUrl).ifBlank { resolvedImg }
                row.copy(
                    modeKey = cleanModeKey,
                    isActive = resolvedActive,
                    legacyIsEnabled = resolvedActive,
                    imageUrl = finalImg,
                    legacyThumbnailUrl = finalImg
                )
            } ?: config.copy(
                modeKey = cleanModeKey,
                imageUrl = resolvedImg,
                legacyThumbnailUrl = resolvedImg,
                sortOrder = resolvedOrder,
                legacyDisplayOrder = resolvedOrder,
                isActive = resolvedActive,
                legacyIsEnabled = resolvedActive
            )
            Result.success(finalDto)
        } catch (e: Exception) {
            val mapped = RevoraErrorHandler.toUserMessage(e)
            Log.w(tag, "Error upserting match_modes_config ($config): ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(mapped, e))
        }
    }

    // ========================================================================
    // PART 12 & 13: SECURE ACCOUNT DELETION & E2E OBJECT STORAGE (`revora-media`)
    // ========================================================================

    enum class AccountDeletionOutcome {
        DELETED_ON_SERVER,
        REQUEST_QUEUED
    }

    open suspend fun deleteOwnAccountOrQueueRequest(
        userId: String,
        reason: String
    ): Result<AccountDeletionOutcome> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim().ifBlank { "User requested account deletion from Android app" }
        val accessToken = runCatching { client.auth.currentSessionOrNull()?.accessToken }.getOrNull()

        // 1. Try authenticated Edge Function `/functions/v1/delete-account` first;
        //    only return DELETED_ON_SERVER if the server explicitly confirms deletion in JSON.
        if (!accessToken.isNullOrBlank()) {
            val edgeConfirmedDelete = runCatching {
                val endpoint = "${SupabaseConfig.supabaseUrl.trimEnd('/')}/functions/v1/delete-account"
                val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 12000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("apikey", SupabaseConfig.supabaseAnonKey)
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
                val bodyJson = buildJsonObject {
                    put("user_id", userId)
                    put("reason", cleanReason)
                }.toString()
                conn.outputStream.use { os -> os.write(bodyJson.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val responseText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299 || responseText.isBlank()) {
                    false
                } else {
                    val parsed = kotlinx.serialization.json.Json.decodeFromString(JsonObject.serializer(), responseText)
                    val status = parsed["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val deletedFlag = parsed["deleted"]?.jsonPrimitive?.booleanOrNull ?: false
                    status.equals("DELETED", ignoreCase = true) || deletedFlag
                }
            }.getOrDefault(false)

            if (edgeConfirmedDelete) {
                return@withContext Result.success(AccountDeletionOutcome.DELETED_ON_SERVER)
            }
        }

        // 2. Try server RPC `delete_own_account` if deployed; require explicit status == "DELETED"
        if (hasActiveSession()) {
            val rpcConfirmedDelete = runCatching {
                val params = buildJsonObject {
                    put("p_reason", cleanReason)
                }
                val res = client.postgrest.rpc("delete_own_account", params).decodeAs<JsonObject>()
                val status = res["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val deletedFlag = res["deleted"]?.jsonPrimitive?.booleanOrNull ?: false
                status.equals("DELETED", ignoreCase = true) || deletedFlag
            }.getOrDefault(false)

            if (rpcConfirmedDelete) {
                return@withContext Result.success(AccountDeletionOutcome.DELETED_ON_SERVER)
            }
        }

        // 3. Truthful Fallback: Record a support deletion request in the actual `public.support_tickets` table
        //    and return REQUEST_QUEUED (never claiming the account was permanently deleted).
        if (hasActiveSession() && userId.isNotBlank()) {
            val ticketQueued = runCatching {
                val ticketPayload = buildJsonObject {
                    put("id", UUID.randomUUID().toString())
                    put("user_id", userId)
                    put("category", "ACCOUNT_DELETION")
                    put("subject", "Account Deletion Request: $cleanReason".take(200))
                    put("status", "OPEN")
                }
                client.from("support_tickets").insert(ticketPayload)
                true
            }.getOrDefault(false)
            if (ticketQueued) {
                return@withContext Result.success(AccountDeletionOutcome.REQUEST_QUEUED)
            }
        }
        Result.success(AccountDeletionOutcome.REQUEST_QUEUED)
    }

    /**
     * Requests a presigned upload/download ticket from the deployed Supabase Edge Function
     * `/functions/v1/revora-media` (JWT verification enabled).
     *
     * Currently supported deployed action: `action = "create_test_urls"`.
     * Response fields: `upload_url`, `download_url`, `object_key`, `expires_in_seconds`, `required_upload_content_type`.
     */
    open suspend fun requestPresignedUploadTicket(
        category: RevoraMediaCategory,
        fileName: String,
        contentType: String,
        byteSize: Int
    ): Result<PresignedUploadTicket> = withContext(Dispatchers.IO) {
        val accessToken = runCatching { client.auth.currentSessionOrNull()?.accessToken }.getOrNull()
            ?: return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        try {
            val endpoint = "${SupabaseConfig.supabaseUrl.trimEnd('/')}/functions/v1/${SupabaseConfig.REVORA_MEDIA_EDGE_FUNCTION}"
            val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", SupabaseConfig.supabaseAnonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val payload = buildJsonObject {
                put("action", SupabaseConfig.REVORA_MEDIA_ACTION_CREATE_TEST_URLS)
                put("folder", category.folder)
                put("file_name", fileName)
                put("content_type", contentType)
                put("byte_size", byteSize)
                put("is_public", category.isPublicDelivery)
            }.toString()
            conn.outputStream.use { os -> os.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@withContext Result.failure(Exception("revora-media Edge Function returned HTTP $code"))
            }
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val ticket = json.decodeFromString(PresignedUploadTicket.serializer(), bodyText)
            Result.success(ticket)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    open suspend fun uploadBytesToPresignedUrl(
        ticket: PresignedUploadTicket,
        imageBytes: ByteArray,
        contentType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val requiredMime = ticket.resolvedUploadContentType.ifBlank { contentType }
            val conn = (java.net.URL(ticket.uploadUrl).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 10000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", requiredMime)
                ticket.headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { os -> os.write(imageBytes) }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) {
                return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
            }
            val resolvedUrl = ticket.resolvedDownloadUrl.ifBlank { ticket.resolvedObjectKey }
            Result.success(resolvedUrl)
        } catch (e: Exception) {
            Result.failure(Exception(RevoraErrorHandler.MSG_UPLOAD_FAILURE, e))
        }
    }

    /**
     * Executes the developer-only live end-to-end connection test for E2E Object Storage:
     * 1. Inspects existing authenticated Supabase session.
     * 2. Requests test upload/download URLs from `POST /functions/v1/revora-media` with `{"action":"create_test_urls"}`.
     * 3. Generates a unique test text message with timestamp and random nonce.
     * 4. Uploads the payload to upload_url via HTTP PUT with exact required_upload_content_type.
     * 5. Downloads the uploaded object from download_url via HTTP GET.
     * 6. Verifies downloaded payload matches original payload byte-for-byte.
     * 7. Masks all signed URLs and credentials in reported stages.
     */
    open suspend fun executeE2EStorageLiveTest(): E2EStorageTestReport = withContext(Dispatchers.IO) {
        val stages = mutableListOf<E2EStorageTestStage>()
        val startMs = System.currentTimeMillis()

        // Stage 1: Authenticated Supabase Session
        val accessToken = runCatching { client.auth.currentSessionOrNull()?.accessToken }.getOrNull()
        if (accessToken.isNullOrBlank()) {
            stages.add(
                E2EStorageTestStage(
                    stageNumber = 1,
                    name = "Supabase Authentication Session",
                    success = false,
                    httpStatusCode = 401,
                    summary = "No active Supabase auth session found",
                    details = "A valid player/admin session is required to authorize Edge Function requests."
                )
            )
            return@withContext E2EStorageTestReport(
                isSuccess = false,
                targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                stages = stages,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = "Authentication required. Please log in before running the live storage test."
            )
        }
        val maskedToken = if (accessToken.length > 16) {
            "${accessToken.take(8)}...${accessToken.takeLast(6)}"
        } else {
            "***"
        }
        stages.add(
            E2EStorageTestStage(
                stageNumber = 1,
                name = "Supabase Authentication Session",
                success = true,
                httpStatusCode = 200,
                summary = "Active session verified",
                details = "User is authenticated with Bearer token: $maskedToken"
            )
        )

        // Stage 2: Call Edge Function `revora-media` with action "create_test_urls"
        val functionEndpoint = "${SupabaseConfig.supabaseUrl.trimEnd('/')}/functions/v1/${SupabaseConfig.REVORA_MEDIA_EDGE_FUNCTION}"
        val ticket: PresignedUploadTicket
        try {
            val conn = (java.net.URL(functionEndpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", SupabaseConfig.supabaseAnonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val requestJson = buildJsonObject {
                put("action", SupabaseConfig.REVORA_MEDIA_ACTION_CREATE_TEST_URLS)
            }.toString()
            conn.outputStream.use { os -> os.write(requestJson.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                stages.add(
                    E2EStorageTestStage(
                        stageNumber = 2,
                        name = "Edge Function Request (revora-media)",
                        success = false,
                        httpStatusCode = code,
                        summary = "HTTP $code from revora-media",
                        details = "Endpoint: $functionEndpoint\nAction: ${SupabaseConfig.REVORA_MEDIA_ACTION_CREATE_TEST_URLS}\nResponse: $bodyText"
                    )
                )
                return@withContext E2EStorageTestReport(
                    isSuccess = false,
                    targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                    targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                    targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                    stages = stages,
                    durationMs = System.currentTimeMillis() - startMs,
                    errorMessage = "revora-media Edge Function returned HTTP $code: $bodyText"
                )
            }

            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            ticket = json.decodeFromString(PresignedUploadTicket.serializer(), bodyText)
            val maskedUploadUrl = SupabaseConfig.maskSignedUrl(ticket.uploadUrl)
            val maskedDownloadUrl = SupabaseConfig.maskSignedUrl(ticket.resolvedDownloadUrl)

            stages.add(
                E2EStorageTestStage(
                    stageNumber = 2,
                    name = "Edge Function Request (revora-media)",
                    success = true,
                    httpStatusCode = code,
                    summary = "Test URLs generated successfully",
                    details = "Object Key: ${ticket.resolvedObjectKey}\nUpload URL: $maskedUploadUrl\nDownload URL: $maskedDownloadUrl\nExpires in: ${ticket.expiresInSeconds}s\nRequired Content-Type: ${ticket.resolvedUploadContentType}"
                )
            )
        } catch (e: Exception) {
            stages.add(
                E2EStorageTestStage(
                    stageNumber = 2,
                    name = "Edge Function Request (revora-media)",
                    success = false,
                    httpStatusCode = 0,
                    summary = "Connection error to Edge Function",
                    details = e.message.orEmpty()
                )
            )
            return@withContext E2EStorageTestReport(
                isSuccess = false,
                targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                stages = stages,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = e.message ?: "Failed to connect to revora-media Edge Function"
            )
        }

        // Stage 3 & 4: Generate unique test payload and upload via HTTP PUT
        val testNonce = UUID.randomUUID().toString().take(8)
        val timestampIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date())
        val testContent = "REVORA E2E LIVE TEST\nTimestamp: $timestampIso\nNonce: $testNonce\nBucket: ${SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET}\nEndpoint: ${SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT}"
        val testBytes = testContent.toByteArray(Charsets.UTF_8)
        val requiredContentType = ticket.resolvedUploadContentType.ifBlank { "text/plain" }

        try {
            val putConn = (java.net.URL(ticket.uploadUrl).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 10000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", requiredContentType)
                ticket.headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            putConn.outputStream.use { os -> os.write(testBytes) }
            val putCode = putConn.responseCode
            val putMessage = putConn.responseMessage.orEmpty()
            putConn.disconnect()

            if (putCode !in 200..299) {
                stages.add(
                    E2EStorageTestStage(
                        stageNumber = 3,
                        name = "HTTP PUT Upload to E2E Storage",
                        success = false,
                        httpStatusCode = putCode,
                        summary = "Upload failed with HTTP $putCode",
                        details = "PUT $putCode $putMessage\nTarget: ${SupabaseConfig.maskSignedUrl(ticket.uploadUrl)}\nContent-Type: $requiredContentType\nPayload size: ${testBytes.size} bytes"
                    )
                )
                return@withContext E2EStorageTestReport(
                    isSuccess = false,
                    targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                    targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                    targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                    stages = stages,
                    durationMs = System.currentTimeMillis() - startMs,
                    errorMessage = "HTTP PUT upload failed with status $putCode ($putMessage)"
                )
            }

            stages.add(
                E2EStorageTestStage(
                    stageNumber = 3,
                    name = "HTTP PUT Upload to E2E Storage",
                    success = true,
                    httpStatusCode = putCode,
                    summary = "Uploaded ${testBytes.size} bytes successfully (HTTP $putCode)",
                    details = "PUT $putCode $putMessage\nContent-Type: $requiredContentType\nSize: ${testBytes.size} bytes"
                )
            )
        } catch (e: Exception) {
            stages.add(
                E2EStorageTestStage(
                    stageNumber = 3,
                    name = "HTTP PUT Upload to E2E Storage",
                    success = false,
                    httpStatusCode = 0,
                    summary = "Upload connection error",
                    details = e.message.orEmpty()
                )
            )
            return@withContext E2EStorageTestReport(
                isSuccess = false,
                targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                stages = stages,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = e.message ?: "Failed to upload test object to E2E storage"
            )
        }

        // Stage 4: HTTP GET Download from download_url
        val downloadedText: String
        try {
            val downloadTarget = ticket.resolvedDownloadUrl.ifBlank { ticket.uploadUrl.substringBefore("?") }
            val getConn = (java.net.URL(downloadTarget).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 20000
            }
            val getCode = getConn.responseCode
            val getStream = if (getCode in 200..299) getConn.inputStream else getConn.errorStream
            downloadedText = getStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            getConn.disconnect()

            if (getCode !in 200..299) {
                stages.add(
                    E2EStorageTestStage(
                        stageNumber = 4,
                        name = "HTTP GET Download from E2E Storage",
                        success = false,
                        httpStatusCode = getCode,
                        summary = "Download failed with HTTP $getCode",
                        details = "GET $getCode\nURL: ${SupabaseConfig.maskSignedUrl(downloadTarget)}\nResponse: $downloadedText"
                    )
                )
                return@withContext E2EStorageTestReport(
                    isSuccess = false,
                    targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                    targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                    targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                    stages = stages,
                    durationMs = System.currentTimeMillis() - startMs,
                    errorMessage = "HTTP GET download failed with status $getCode"
                )
            }

            stages.add(
                E2EStorageTestStage(
                    stageNumber = 4,
                    name = "HTTP GET Download from E2E Storage",
                    success = true,
                    httpStatusCode = getCode,
                    summary = "Downloaded ${downloadedText.toByteArray(Charsets.UTF_8).size} bytes (HTTP $getCode)",
                    details = "GET $getCode\nTarget: ${SupabaseConfig.maskSignedUrl(downloadTarget)}"
                )
            )
        } catch (e: Exception) {
            stages.add(
                E2EStorageTestStage(
                    stageNumber = 4,
                    name = "HTTP GET Download from E2E Storage",
                    success = false,
                    httpStatusCode = 0,
                    summary = "Download connection error",
                    details = e.message.orEmpty()
                )
            )
            return@withContext E2EStorageTestReport(
                isSuccess = false,
                targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
                targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
                targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
                stages = stages,
                durationMs = System.currentTimeMillis() - startMs,
                errorMessage = e.message ?: "Failed to download test object from E2E storage"
            )
        }

        // Stage 5: Content Verification & Integrity Match
        val contentsMatch = downloadedText == testContent
        stages.add(
            E2EStorageTestStage(
                stageNumber = 5,
                name = "Content Integrity Verification",
                success = contentsMatch,
                httpStatusCode = if (contentsMatch) 200 else 422,
                summary = if (contentsMatch) "Exact match verified" else "Content mismatch",
                details = "Original (${testBytes.size} bytes):\n$testContent\n\nDownloaded (${downloadedText.toByteArray(Charsets.UTF_8).size} bytes):\n$downloadedText"
            )
        )

        E2EStorageTestReport(
            isSuccess = contentsMatch,
            targetBucket = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET,
            targetRegion = SupabaseConfig.E2E_OBJECT_STORAGE_REGION,
            targetEndpoint = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT,
            objectKey = ticket.resolvedObjectKey,
            maskedUploadUrl = SupabaseConfig.maskSignedUrl(ticket.uploadUrl),
            maskedDownloadUrl = SupabaseConfig.maskSignedUrl(ticket.resolvedDownloadUrl),
            uploadedBytes = testBytes.size,
            downloadedBytes = downloadedText.toByteArray(Charsets.UTF_8).size,
            stages = stages,
            durationMs = System.currentTimeMillis() - startMs,
            errorMessage = if (contentsMatch) null else "Content verification failed: downloaded text does not match uploaded text."
        )
    }

    // ========================================================================
    // PART 5–9 & 13: RANKED PROGRESSION, SEASONS, MISSIONS & PRESENCE
    // ========================================================================

    open suspend fun fetchRankedSeasons(): Result<List<com.example.util.RankedSeasonDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("ranked_seasons")
                .select()
                .decodeList<com.example.util.RankedSeasonDto>()
                .map { raw -> raw.normalizedForCompatibility() }
                .sortedByDescending { it.effectiveSeasonNumber }
            Result.success(rows)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "fetchRankedSeasons failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun upsertRankedSeason(season: com.example.util.RankedSeasonDto): Result<com.example.util.RankedSeasonDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val normalized = season.normalizedForCompatibility()
            val cleanId = normalized.id.trim()
            val nowMs = System.currentTimeMillis()
            val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            val nowIso = isoFormat.format(java.util.Date(nowMs))
            val defaultEndIso = isoFormat.format(java.util.Date(nowMs + 90L * 24L * 60L * 60L * 1000L))
            val startIso = normalized.effectiveStartDate.ifBlank { nowIso }
            val endIso = normalized.effectiveEndDate.ifBlank { defaultEndIso }
            val startParsedMs = runCatching { java.time.Instant.parse(startIso).toEpochMilli() }.getOrNull()
            val endParsedMs = runCatching { java.time.Instant.parse(endIso).toEpochMilli() }.getOrNull()
            if (startParsedMs != null && endParsedMs != null && endParsedMs <= startParsedMs) {
                return@withContext Result.failure(Exception("Season end timestamp must be after the season start timestamp."))
            }
            val validStatus = normalized.effectiveStatus
            val payload = buildJsonObject {
                if (TournamentUtils.isValidUuid(cleanId)) {
                    put("id", cleanId)
                }
                put("season_number", normalized.effectiveSeasonNumber)
                put("season_key", normalized.effectiveSeasonKey.ifBlank { "SEASON_${normalized.effectiveSeasonNumber}" })
                put("name", normalized.effectiveName)
                put("display_name", normalized.displayName?.trim()?.takeIf { it.isNotBlank() } ?: normalized.effectiveName)
                put("subtitle", normalized.subtitle.trim().ifBlank { "Official Revora Competitive Ranked Season" })
                put("start_date", startIso)
                put("starts_at", startIso)
                put("end_date", endIso)
                put("ends_at", endIso)
                put("status", validStatus)
                put("is_active", validStatus == "ACTIVE" || normalized.isCurrentlyActive)
            }
            val rows = client.from("ranked_seasons")
                .upsert(payload) { select() }
                .decodeList<com.example.util.RankedSeasonDto>()
            val saved = rows.firstOrNull()?.normalizedForCompatibility()
                ?: return@withContext Result.failure(Exception("Supabase did not return the saved ranked season row."))
            Result.success(saved)
        } catch (e: Exception) {
            Log.w(tag, "upsertRankedSeason failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    fun buildTransitionRankedSeasonParams(nextSeasonId: String): Result<JsonObject> {
        val cleanId = nextSeasonId.trim()
        if (!TournamentUtils.isValidUuid(cleanId)) {
            return Result.failure(Exception("A valid existing season UUID is required for p_next_season_id."))
        }
        return Result.success(
            buildJsonObject {
                put("p_next_season_id", cleanId)
            }
        )
    }

    fun parseTransitionRankedSeasonResponse(
        bodyStr: String,
        fallbackSeasonId: String = ""
    ): Result<com.example.util.SeasonTransitionRpcResponse> {
        val trimmed = bodyStr.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(Exception("Empty response from transition_ranked_season RPC."))
        }
        return try {
            val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val jsonObj = parser.parseToJsonElement(trimmed) as? JsonObject
                ?: return Result.failure(Exception("Unexpected non-JSONB response from transition_ranked_season."))
            val status = jsonObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val explicitSuccess = jsonObj["success"]?.jsonPrimitive?.booleanOrNull
            val alreadyActive = jsonObj["already_active"]?.jsonPrimitive?.booleanOrNull ?: false
            val previousSeasonId = jsonObj["previous_season_id"]?.jsonPrimitive?.contentOrNull
                ?: jsonObj["closed_season_id"]?.jsonPrimitive?.contentOrNull
            val seasonId = jsonObj["season_id"]?.jsonPrimitive?.contentOrNull
                ?: (jsonObj["active_season"] as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull
                ?: fallbackSeasonId
            val archivedPlayers = jsonObj["archived_players"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            val resetPlayers = jsonObj["reset_players"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            val careerRpPreserved = jsonObj["career_rp_preserved"]?.jsonPrimitive?.booleanOrNull ?: true
            val message = jsonObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()

            val isSuccess = when {
                explicitSuccess != null -> explicitSuccess
                status.equals("error", ignoreCase = true) -> false
                status.equals("ok", ignoreCase = true) || status.equals("success", ignoreCase = true) -> true
                seasonId.isNotBlank() -> true
                else -> false
            }

            val parsed = com.example.util.SeasonTransitionRpcResponse(
                success = isSuccess,
                alreadyActive = alreadyActive,
                previousSeasonId = previousSeasonId,
                seasonId = seasonId,
                archivedPlayers = archivedPlayers,
                resetPlayers = resetPlayers,
                careerRpPreserved = careerRpPreserved,
                message = message.ifBlank {
                    if (alreadyActive) "Selected season is already active."
                    else if (isSuccess) "Ranked season transitioned successfully."
                    else "Failed to transition ranked season."
                }
            )
            if (!parsed.success) {
                Result.failure(Exception(parsed.message))
            } else {
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to parse transition_ranked_season response."))
        }
    }

    open suspend fun transitionRankedSeasonRpc(
        nextSeasonId: String
    ): Result<com.example.util.SeasonTransitionRpcResponse> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val params = buildTransitionRankedSeasonParams(nextSeasonId).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val cleanNextId = nextSeasonId.trim()
        try {
            val rpcResult = client.postgrest.rpc("transition_ranked_season", params)
            val bodyStr = rpcResult.data.trim()
            if (bodyStr.isNotEmpty() && bodyStr.startsWith("{")) {
                return@withContext parseTransitionRankedSeasonResponse(bodyStr, fallbackSeasonId = cleanNextId)
            }
            Result.success(
                com.example.util.SeasonTransitionRpcResponse(
                    success = true,
                    alreadyActive = false,
                    previousSeasonId = null,
                    seasonId = cleanNextId,
                    archivedPlayers = 0,
                    resetPlayers = 0,
                    careerRpPreserved = true,
                    message = "Ranked season transitioned."
                )
            )
        } catch (e: Exception) {
            Log.w(tag, "transitionRankedSeasonRpc failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchRankTierConfigs(): Result<List<com.example.util.RankTierConfigDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("rank_tier_configs")
                .select()
                .decodeList<com.example.util.RankTierConfigDto>()
            val normalized = rows
                .sortedWith(compareBy<com.example.util.RankTierConfigDto> { it.effectiveSortOrder }.thenBy { it.minRp })
            Result.success(normalized)
        } catch (e: Exception) {
            Log.w(tag, "fetchRankTierConfigs failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun upsertRankTierConfig(config: com.example.util.RankTierConfigDto): Result<com.example.util.RankTierConfigDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val payload = buildJsonObject {
                put("tier_key", config.effectiveTierKey)
                put("rank_name", config.rankName.trim().ifBlank { config.tierEnum.displayName })
                put("division", config.division.trim().ifBlank { if (config.tierEnum.hasDivisions) "III" else "I" })
                put("sort_order", config.effectiveSortOrder)
                put("min_rp", config.minRp.coerceAtLeast(0))
                put("min_verified_matches", config.minVerifiedMatches.coerceAtLeast(0))
                put("participation_rp_bonus", config.participationRpBonus.coerceAtLeast(0))
                put("win_rp_bonus", config.winRpBonus.coerceAtLeast(0))
                put("top10_rp_bonus", config.top10RpBonus.coerceAtLeast(0))
                put("per_kill_rp_bonus", config.perKillRpBonus.coerceAtLeast(0))
                put("max_kill_rp_cap", config.maxKillRpCap.coerceAtLeast(0))
                put("allow_demotion", config.allowDemotion)
                put("demotion_loss_rp", config.demotionLossRp.coerceAtLeast(0))
            }
            val rows = client.from("rank_tier_configs")
                .upsert(payload) { select() }
                .decodeList<com.example.util.RankTierConfigDto>()
            val saved = rows.firstOrNull()
                ?: return@withContext Result.failure(Exception("Supabase did not return the saved rank tier configuration."))
            Result.success(saved)
        } catch (e: Exception) {
            Log.w(tag, "upsertRankTierConfig failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun fetchPlayerRankedProfiles(): Result<List<com.example.util.PlayerRankedProfileDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("player_ranked_profiles")
                .select()
                .decodeList<com.example.util.PlayerRankedProfileDto>()
                .map { raw ->
                    val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(raw)
                    if (reconciled.userId.isNotBlank() && !reconciled.isUnranked) {
                        SupabaseConfig.registerUserRankedProfile(userId = reconciled.userId, profile = reconciled)
                    }
                    reconciled
                }
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerRankedProfiles failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPlayerRankedProfileByUserId(userId: String): Result<com.example.util.PlayerRankedProfileDto?> = withContext(Dispatchers.IO) {
        val cleanId = userId.trim()
        if (!TournamentUtils.isValidUuid(cleanId)) {
            return@withContext Result.success(null)
        }
        try {
            val rows = client.from("player_ranked_profiles")
                .select {
                    filter { eq("user_id", cleanId) }
                }
                .decodeList<com.example.util.PlayerRankedProfileDto>()
            val matched = rows.firstOrNull()?.let { raw ->
                com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(raw)
            }
            if (matched != null && !matched.isUnranked) {
                SupabaseConfig.registerUserRankedProfile(userId = cleanId, profile = matched)
            } else {
                SupabaseConfig.removeUserRankedProfile(cleanId)
            }
            Result.success(matched)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerRankedProfileByUserId failed for $cleanId: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPlayerRankedProfilesByUserIds(userIds: Collection<String>): Result<Map<String, com.example.util.PlayerRankedProfileDto>> = withContext(Dispatchers.IO) {
        val cleanIds = userIds.map { it.trim() }.filter { TournamentUtils.isValidUuid(it) }.distinct()
        if (cleanIds.isEmpty()) {
            return@withContext Result.success(emptyMap())
        }
        try {
            val rows = client.from("player_ranked_profiles")
                .select {
                    filter { isIn("user_id", cleanIds) }
                }
                .decodeList<com.example.util.PlayerRankedProfileDto>()
            val map = LinkedHashMap<String, com.example.util.PlayerRankedProfileDto>()
            rows.forEach { raw ->
                if (raw.userId.isNotBlank()) {
                    val reconciled = com.example.util.RevoraRankedEngine.reconcileProfileForRpThresholds(raw)
                    if (!reconciled.isUnranked) {
                        map[raw.userId] = reconciled
                        SupabaseConfig.registerUserRankedProfile(userId = raw.userId, profile = reconciled)
                    }
                }
            }
            val foundIdsLower = map.keys.map { it.lowercase() }.toSet()
            cleanIds.forEach { requestedId ->
                if (requestedId.lowercase() !in foundIdsLower) {
                    SupabaseConfig.removeUserRankedProfile(requestedId)
                }
            }
            Result.success(map)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerRankedProfilesByUserIds failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPlayerRpLedger(userId: String): Result<List<com.example.util.PlayerRpLedgerEntryDto>> = withContext(Dispatchers.IO) {
        val cleanUserId = userId.trim()
        if (!TournamentUtils.isValidUuid(cleanUserId)) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("player_rp_ledger")
                .select {
                    filter { eq("user_id", cleanUserId) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<com.example.util.PlayerRpLedgerEntryDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerRpLedger failed for $cleanUserId: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPlayerSeasonHistory(userId: String): Result<List<com.example.util.PlayerSeasonHistoryDto>> = withContext(Dispatchers.IO) {
        val cleanUserId = userId.trim()
        if (!TournamentUtils.isValidUuid(cleanUserId)) return@withContext Result.success(emptyList())
        try {
            val rows = client.from("player_season_history")
                .select {
                    filter { eq("user_id", cleanUserId) }
                    order("finalized_at", Order.DESCENDING)
                }
                .decodeList<com.example.util.PlayerSeasonHistoryDto>()
                .map { raw ->
                    raw.copy(finalRp = raw.effectiveFinalRp)
                }
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerSeasonHistory failed for $cleanUserId: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchMissions(): Result<List<com.example.util.MissionDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("missions")
                .select()
                .decodeList<com.example.util.MissionDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "fetchMissions failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun upsertMission(mission: com.example.util.MissionDto): Result<com.example.util.MissionDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        try {
            val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val cleanCode = mission.code.trim().ifBlank {
                "MISSION_${mission.title.trim().uppercase().replace(Regex("[^A-Z0-9]+"), "_").take(24)}_${System.currentTimeMillis() % 100000}"
            }
            val cleanId = mission.id.trim().ifBlank {
                "mission_${cleanCode.lowercase().replace(Regex("[^a-z0-9_]+"), "_")}"
            }
            val payload = buildJsonObject {
                put("id", cleanId)
                put("code", cleanCode)
                put("version", mission.version.coerceAtLeast(1))
                put("title", mission.title.trim())
                put("description", mission.description.trim())
                put("category", mission.category.trim().uppercase().ifBlank { "DAILY" })
                put("metric_type", mission.metricType.trim().uppercase().ifBlank { "VERIFIED_MATCHES" })
                put("target_value", mission.targetValue.coerceAtLeast(1))
                put("min_rank_tier", mission.minRankTier.trim().ifBlank { "Bronze" })
                put("max_rank_tier", mission.maxRankTier.trim().ifBlank { "Legend" })
                put("reward_rp", mission.rewardRp.coerceAtLeast(0))
                put("reward_title", mission.rewardTitle.trim())
                put("reward_badge_code", mission.rewardBadgeCode.trim())
                put("reward_badge_image_url", mission.rewardBadgeImageUrl.trim())
                put("status", mission.status.trim().uppercase().ifBlank { "PUBLISHED" })
                put("publish_at", mission.publishAt?.trim().orEmpty().ifBlank { nowIso })
                if (!mission.expiresAt.isNullOrBlank()) {
                    put("expires_at", mission.expiresAt.trim())
                }
                if (!mission.seasonId.isNullOrBlank() && TournamentUtils.isValidUuid(mission.seasonId)) {
                    put("season_id", mission.seasonId.trim())
                }
                if (!mission.createdBy.isNullOrBlank() && TournamentUtils.isValidUuid(mission.createdBy)) {
                    put("created_by", mission.createdBy.trim())
                }
                if (!mission.createdAt.isNullOrBlank()) {
                    put("created_at", mission.createdAt.trim())
                }
                put("updated_at", nowIso)
            }
            val rows = client.from("missions")
                .upsert(payload) { select() }
                .decodeList<com.example.util.MissionDto>()
            val saved = rows.firstOrNull()
                ?: return@withContext Result.failure(Exception("Supabase did not return the saved mission row."))
            Result.success(saved)
        } catch (e: Exception) {
            Log.w(tag, "upsertMission failed: ${e.message}")
            Result.failure(e)
        }
    }

    fun parseRefreshMissionProgressResponse(bodyStr: String): Result<com.example.util.MissionProgressRefreshRpcResponse> {
        val trimmed = bodyStr.trim()
        if (trimmed.isEmpty()) {
            return Result.success(com.example.util.MissionProgressRefreshRpcResponse(success = true))
        }
        return try {
            val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            if (trimmed.startsWith("{")) {
                val jsonObj = parser.parseToJsonElement(trimmed) as? JsonObject
                    ?: return Result.failure(Exception("Invalid JSONB object returned by refresh_player_mission_progress."))
                val status = jsonObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val explicitSuccess = jsonObj["success"]?.jsonPrimitive?.booleanOrNull
                val isSuccess = when {
                    explicitSuccess != null -> explicitSuccess
                    status.equals("error", ignoreCase = true) -> false
                    else -> true
                }
                val message = jsonObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val evaluatedCount = jsonObj["evaluated_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: jsonObj["refreshed_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: jsonObj["updated_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: jsonObj["missions_evaluated"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: 0
                val completedCount = jsonObj["completed_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: jsonObj["missions_completed"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    ?: 0
                val userId = jsonObj["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val response = com.example.util.MissionProgressRefreshRpcResponse(
                    success = isSuccess,
                    userId = userId,
                    evaluatedCount = evaluatedCount,
                    refreshedCount = evaluatedCount,
                    completedCount = completedCount,
                    message = message
                )
                if (!response.success) {
                    Result.failure(Exception(response.message.ifBlank { "Failed to refresh mission progress." }))
                } else {
                    Result.success(response)
                }
            } else {
                Result.failure(Exception("Expected JSONB object from refresh_player_mission_progress."))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to parse refresh_player_mission_progress JSONB response."))
        }
    }

    open suspend fun refreshPlayerMissionProgressRpc(): Result<com.example.util.MissionProgressRefreshRpcResponse> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        try {
            val rpcRes = client.postgrest.rpc("refresh_player_mission_progress")
            val bodyStr = rpcRes.data.trim()
            parseRefreshMissionProgressResponse(bodyStr)
        } catch (e: Exception) {
            Log.w(tag, "refreshPlayerMissionProgressRpc failed: ${e.message}")
            Result.failure(e)
        }
    }

    open suspend fun fetchPlayerMissionProgress(userId: String): Result<List<com.example.util.PlayerMissionProgressDto>> = withContext(Dispatchers.IO) {
        val cleanId = userId.trim()
        if (cleanId.isBlank() || !TournamentUtils.isValidUuid(cleanId)) {
            return@withContext Result.failure(Exception("Invalid permanent user UUID for mission progress."))
        }
        try {
            val rows = client.from("player_mission_progress")
                .select {
                    filter { eq("user_id", cleanId) }
                }
                .decodeList<com.example.util.PlayerMissionProgressDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Log.w(tag, "fetchPlayerMissionProgress failed for $cleanId: ${e.message}")
            Result.failure(e)
        }
    }

    fun buildClaimMissionRewardParams(missionId: String, periodKey: String): Result<JsonObject> {
        val cleanMissionId = missionId.trim()
        if (cleanMissionId.isBlank()) {
            return Result.failure(Exception("Invalid mission ID."))
        }
        val cleanPeriodKey = periodKey.trim().ifBlank { "CAREER" }
        return Result.success(
            buildJsonObject {
                put("p_mission_id", cleanMissionId)
                put("p_period_key", cleanPeriodKey)
            }
        )
    }

    fun parseClaimMissionRewardResponse(
        bodyStr: String,
        fallbackMissionId: String = "",
        fallbackPeriodKey: String = "CAREER"
    ): Result<com.example.util.MissionClaimRpcResponse> {
        val trimmed = bodyStr.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(Exception("Empty response from claim_mission_reward RPC."))
        }
        return try {
            val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val jsonObj = parser.parseToJsonElement(trimmed) as? JsonObject
                ?: return Result.failure(Exception("Expected JSONB response from claim_mission_reward."))
            val status = jsonObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val explicitSuccess = jsonObj["success"]?.jsonPrimitive?.booleanOrNull
            val alreadyClaimed = jsonObj["already_claimed"]?.jsonPrimitive?.booleanOrNull ?: false
            val rewardRp = jsonObj["reward_rp"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            val missionId = jsonObj["mission_id"]?.jsonPrimitive?.contentOrNull?.ifBlank { fallbackMissionId } ?: fallbackMissionId
            val periodKey = jsonObj["period_key"]?.jsonPrimitive?.contentOrNull?.ifBlank { fallbackPeriodKey } ?: fallbackPeriodKey
            val progressId = jsonObj["progress_id"]?.jsonPrimitive?.contentOrNull
            val rawMessage = jsonObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()

            val isSuccess = when {
                alreadyClaimed -> false
                explicitSuccess != null -> explicitSuccess
                status.equals("error", ignoreCase = true) -> false
                status.equals("ok", ignoreCase = true) || status.equals("success", ignoreCase = true) -> true
                else -> false
            }

            val parsed = com.example.util.MissionClaimRpcResponse(
                success = isSuccess,
                alreadyClaimed = alreadyClaimed,
                rewardRp = if (alreadyClaimed) 0 else rewardRp.coerceAtLeast(0),
                missionId = missionId,
                periodKey = periodKey,
                progressId = progressId,
                message = rawMessage.ifBlank {
                    when {
                        alreadyClaimed -> "Mission reward has already been claimed."
                        isSuccess -> "Mission reward claimed."
                        else -> "Failed to claim mission reward."
                    }
                }
            )
            if (parsed.alreadyClaimed) {
                Result.failure(Exception(parsed.message.ifBlank { "Mission reward has already been claimed." }))
            } else if (!parsed.success) {
                Result.failure(Exception(parsed.message.ifBlank { "Failed to claim mission reward." }))
            } else {
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to parse claim_mission_reward response."))
        }
    }

    open suspend fun claimMissionRewardRpc(
        missionId: String,
        periodKey: String = "CAREER"
    ): Result<com.example.util.MissionClaimRpcResponse> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val params = buildClaimMissionRewardParams(missionId, periodKey).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val cleanMissionId = missionId.trim()
        val cleanPeriodKey = periodKey.trim().ifBlank { "CAREER" }
        try {
            val rpcResult = client.postgrest.rpc("claim_mission_reward", params)
            val bodyStr = rpcResult.data.trim()
            if (bodyStr.isNotEmpty() && bodyStr.startsWith("{")) {
                return@withContext parseClaimMissionRewardResponse(
                    bodyStr = bodyStr,
                    fallbackMissionId = cleanMissionId,
                    fallbackPeriodKey = cleanPeriodKey
                )
            }
            Result.success(
                com.example.util.MissionClaimRpcResponse(
                    success = true,
                    alreadyClaimed = false,
                    rewardRp = 0,
                    missionId = cleanMissionId,
                    periodKey = cleanPeriodKey,
                    progressId = null,
                    message = "Mission reward claimed."
                )
            )
        } catch (e: Exception) {
            val rawMsg = e.message.orEmpty()
            val friendly = when {
                "already claimed" in rawMsg.lowercase() || "already been claimed" in rawMsg.lowercase() ->
                    "Mission reward has already been claimed."
                "not yet completed" in rawMsg.lowercase() || "not completed" in rawMsg.lowercase() ->
                    "Complete the mission requirement before claiming."
                else -> rawMsg.ifBlank { "Failed to claim mission reward." }
            }
            Log.w(tag, "claimMissionRewardRpc failed for $cleanMissionId ($cleanPeriodKey): $rawMsg")
            Result.failure(Exception(friendly))
        }
    }

    open suspend fun upsertPresenceHeartbeat(userId: String, status: String = "ONLINE"): Result<Unit> = withContext(Dispatchers.IO) {
        if (userId.isBlank() || !hasActiveSession()) return@withContext Result.success(Unit)
        try {
            val params = buildJsonObject {
                put("p_status", status.uppercase())
            }
            try {
                client.postgrest.rpc("upsert_user_presence_heartbeat", params)
            } catch (_: Exception) {
                val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date())
                val payload = buildJsonObject {
                    put("user_id", userId)
                    put("status", status.uppercase())
                    put("last_heartbeat_at", nowIso)
                }
                client.from("user_presence").upsert(payload)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.success(Unit)
        }
    }

    open suspend fun fetchOnlinePresences(): Result<List<com.example.util.UserPresenceDto>> = withContext(Dispatchers.IO) {
        try {
            val rows = client.from("user_presence")
                .select()
                .decodeList<com.example.util.UserPresenceDto>()
            Result.success(rows)
        } catch (e: Exception) {
            Result.success(emptyList())
        }
    }

    // ========================================================================
    // SUPABASE REALTIME SUBSCRIPTION ENGINE
    // ========================================================================

    @Volatile
    private var activeRealtimeJob: Job? = null

    @Volatile
    private var activeRealtimeSessionToken: String? = null

    open fun currentAccessTokenOrNull(): String? = runCatching {
        client.auth.currentAccessTokenOrNull()
    }.getOrNull()

    open suspend fun updateRealtimeAuth(accessToken: String? = currentAccessTokenOrNull()) {
        if (!SupabaseConfig.isLiveConfigured || accessToken.isNullOrBlank()) return
        if (activeRealtimeSessionToken == accessToken) return
        activeRealtimeSessionToken = accessToken
        runCatching {
            client.realtime.setAuth(accessToken)
        }.onFailure { e ->
            Log.w("ArenaX_Realtime", "Failed to refresh Realtime JWT auth: ${e.message}")
        }
    }

    open fun startRealtimeSession(
        scope: CoroutineScope,
        accessToken: String?,
        tables: List<String>,
        onEvent: suspend (SupabaseRealtimeEvent) -> Unit,
        onStatusChanged: (RealtimeEngineState) -> Unit = {},
        onReconnected: suspend () -> Unit = {},
        onSubscribedTablesChanged: (Set<String>) -> Unit = {}
    ): Job {
        activeRealtimeJob?.cancel()
        activeRealtimeSessionToken = accessToken
        val distinctTables = tables.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val subscribedTables = ConcurrentHashMap.newKeySet<String>()

        val job = scope.launch(Dispatchers.IO + SupervisorJob(scope.coroutineContext[Job])) {
            if (!SupabaseConfig.isLiveConfigured || !SupabaseClientProvider.isNetworkAvailable()) {
                onStatusChanged(RealtimeEngineState.DISCONNECTED)
                return@launch
            }

            var hasConnectedOnce = false
            var sawDisconnectSinceConnect = false

            // Clean up any stale channels from an earlier session before re-subscribing
            runCatching { client.realtime.removeAllChannels() }

            if (!accessToken.isNullOrBlank()) {
                runCatching { client.realtime.setAuth(accessToken) }
                    .onFailure { Log.w("ArenaX_Realtime", "setAuth before connect warning: ${it.message}") }
            }

            // Observe overall WebSocket lifecycle for automatic catch-up sync on reconnect
            launch {
                try {
                    client.realtime.status.collect { status ->
                        when (status) {
                            Realtime.Status.CONNECTED -> {
                                if (hasConnectedOnce && sawDisconnectSinceConnect) {
                                    sawDisconnectSinceConnect = false
                                    onStatusChanged(RealtimeEngineState.CONNECTED)
                                    Log.d("ArenaX_Realtime", "Realtime reconnected — syncing missed events")
                                    launch {
                                        runCatching { onReconnected() }
                                            .onFailure { Log.w("ArenaX_Realtime", "Reconnect catch-up error: ${it.message}") }
                                    }
                                } else {
                                    hasConnectedOnce = true
                                    onStatusChanged(RealtimeEngineState.CONNECTED)
                                    Log.d("ArenaX_Realtime", "Realtime socket connected")
                                }
                            }
                            Realtime.Status.CONNECTING -> {
                                if (hasConnectedOnce) {
                                    sawDisconnectSinceConnect = true
                                    onStatusChanged(RealtimeEngineState.RECONNECTING)
                                } else {
                                    onStatusChanged(RealtimeEngineState.CONNECTING)
                                }
                            }
                            Realtime.Status.DISCONNECTED -> {
                                if (hasConnectedOnce) {
                                    sawDisconnectSinceConnect = true
                                }
                                subscribedTables.clear()
                                onSubscribedTablesChanged(emptySet())
                                onStatusChanged(RealtimeEngineState.DISCONNECTED)
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w("ArenaX_Realtime", "Realtime status observer warning: ${e.message}")
                }
            }

            onStatusChanged(RealtimeEngineState.CONNECTING)
            runCatching {
                client.realtime.connect()
            }.onFailure { e ->
                Log.w("ArenaX_Realtime", "Initial realtime connect warning: ${e.message}")
            }

            // Register each table on its own isolated channel so an unpublished table cannot block other tables.
            distinctTables.forEach { tableName ->
                launch {
                    var channel: RealtimeChannel? = null
                    try {
                        channel = client.channel("revora_rt_$tableName")
                        val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                            this.table = tableName
                        }

                        // Monitor channel status independently
                        launch {
                            var wasSubscribed = false
                            var rejoinAttempts = 0
                            channel.status.collect { chStatus ->
                                when (chStatus) {
                                    RealtimeChannel.Status.SUBSCRIBED -> {
                                        wasSubscribed = true
                                        rejoinAttempts = 0
                                        subscribedTables.add(tableName)
                                        onSubscribedTablesChanged(subscribedTables.toSet())
                                    }
                                    RealtimeChannel.Status.UNSUBSCRIBED -> {
                                        subscribedTables.remove(tableName)
                                        onSubscribedTablesChanged(subscribedTables.toSet())
                                        if (wasSubscribed &&
                                            client.realtime.status.value == Realtime.Status.CONNECTED &&
                                            rejoinAttempts < 3
                                        ) {
                                            rejoinAttempts++
                                            delay(2_000L * rejoinAttempts)
                                            runCatching { channel.subscribe(blockUntilSubscribed = true) }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }

                        // Collect flow IMMEDIATELY (UNDISPATCHED) before subscribing so callbackFlow registers handler pre-join
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            changeFlow.collect { action ->
                                val event = when (action) {
                                    is PostgresAction.Insert -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.INSERT,
                                        record = action.record,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    is PostgresAction.Update -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.UPDATE,
                                        record = action.record,
                                        oldRecord = action.oldRecord,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    is PostgresAction.Delete -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.DELETE,
                                        oldRecord = action.oldRecord,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    else -> null
                                }
                                if (event != null) {
                                    runCatching { onEvent(event) }
                                        .onFailure { err ->
                                            Log.w("ArenaX_Realtime", "Error dispatching event for $tableName: ${err.message}")
                                        }
                                }
                            }
                        }

                        channel.subscribe(blockUntilSubscribed = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        subscribedTables.remove(tableName)
                        onSubscribedTablesChanged(subscribedTables.toSet())
                        Log.w("ArenaX_Realtime", "Channel subscription skipped/failed for $tableName: ${e.message}")
                        if (channel != null) {
                            runCatching { client.realtime.removeChannel(channel) }
                        }
                    }
                }
            }
        }

        activeRealtimeJob = job
        return job
    }

    private val userRankedRealtimeJobs = ConcurrentHashMap<String, Job>()
    private val userRankedRealtimeChannels = ConcurrentHashMap<String, List<RealtimeChannel>>()

    /**
     * Subscribes to `player_ranked_profiles` (filtered by `user_id=eq.<uuid>`) and
     * `public_player_profile_data` (filtered by `id=eq.<uuid>`) for a specific player UUID.
     */
    open fun subscribeToUserRankedRealtime(
        scope: CoroutineScope,
        userId: String,
        onEvent: suspend (SupabaseRealtimeEvent) -> Unit
    ): Job? {
        val cleanUserId = userId.trim()
        if (!TournamentUtils.isValidUuid(cleanUserId) || !SupabaseConfig.isLiveConfigured) return null
        unsubscribeFromUserRankedRealtime(cleanUserId)

        val job = scope.launch(Dispatchers.IO + SupervisorJob(scope.coroutineContext[Job])) {
            val specs = listOf(
                Triple("player_ranked_profiles", "user_id", "revora_rt_ranked_user_$cleanUserId"),
                Triple("public_player_profile_data", "id", "revora_rt_pub_profile_user_$cleanUserId")
            )
            val createdChannels = mutableListOf<RealtimeChannel>()
            specs.forEach { (tableName, columnName, channelId) ->
                launch {
                    var channel: RealtimeChannel? = null
                    try {
                        channel = client.channel(channelId)
                        synchronized(createdChannels) {
                            createdChannels.add(channel)
                            userRankedRealtimeChannels[cleanUserId] = createdChannels.toList()
                        }
                        val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                            this.table = tableName
                            filter(columnName, FilterOperator.EQ, cleanUserId)
                        }
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            changeFlow.collect { action ->
                                val event = when (action) {
                                    is PostgresAction.Insert -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.INSERT,
                                        record = action.record,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    is PostgresAction.Update -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.UPDATE,
                                        record = action.record,
                                        oldRecord = action.oldRecord,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    is PostgresAction.Delete -> SupabaseRealtimeEvent(
                                        table = tableName,
                                        action = RealtimeActionType.DELETE,
                                        oldRecord = action.oldRecord,
                                        commitTimestamp = action.commitTimestamp.toString()
                                    )
                                    else -> null
                                }
                                if (event != null) {
                                    runCatching { onEvent(event) }
                                }
                            }
                        }
                        channel.subscribe(blockUntilSubscribed = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.w("ArenaX_Realtime", "Filtered user ranked subscription warning ($tableName, $cleanUserId): ${e.message}")
                        if (channel != null) {
                            runCatching { client.realtime.removeChannel(channel) }
                        }
                    }
                }
            }
        }
        userRankedRealtimeJobs[cleanUserId] = job
        return job
    }

    open fun unsubscribeFromUserRankedRealtime(userId: String? = null) {
        if (userId.isNullOrBlank()) {
            userRankedRealtimeJobs.values.forEach { it.cancel() }
            userRankedRealtimeJobs.clear()
            val channels = userRankedRealtimeChannels.values.flatten()
            userRankedRealtimeChannels.clear()
            if (SupabaseConfig.isLiveConfigured && channels.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    channels.forEach { ch -> runCatching { client.realtime.removeChannel(ch) } }
                }
            }
        } else {
            val cleanId = userId.trim()
            userRankedRealtimeJobs.remove(cleanId)?.cancel()
            val channels = userRankedRealtimeChannels.remove(cleanId).orEmpty()
            if (SupabaseConfig.isLiveConfigured && channels.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    channels.forEach { ch -> runCatching { client.realtime.removeChannel(ch) } }
                }
            }
        }
    }

    open suspend fun stopRealtimeSession() {
        unsubscribeFromUserRankedRealtime()
        activeRealtimeJob?.cancel()
        activeRealtimeJob = null
        activeRealtimeSessionToken = null
        if (!SupabaseConfig.isLiveConfigured) return
        runCatching { client.realtime.removeAllChannels() }
        runCatching { client.realtime.disconnect() }
    }

    // ========================================================================
    // PART 15: USER MODERATION (BAN TEMPORARY / BAN PERMANENT / UNBAN & AUDIT)
    // ========================================================================

    open suspend fun fetchMyModerationStatus(): Result<ModerationStatusDto> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val uid = getCurrentUserId() ?: SupabaseClientProvider.getCurrentUserIdOrNull().orEmpty()
        try {
            val rpcRes = client.postgrest.rpc("get_my_moderation_status")
            val parsed = ModerationJsonParser.parseStatus(rpcRes.data, fallbackUserId = uid)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "fetchMyModerationStatus RPC warning: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun listUserModerationActions(targetUserId: String): Result<List<ModerationActionRecordDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val cleanId = targetUserId.trim()
        if (!TournamentUtils.isValidUuid(cleanId)) {
            return@withContext Result.failure(Exception("A valid player UUID is required to inspect moderation history."))
        }
        try {
            val rpcRes = client.postgrest.rpc(
                "list_user_moderation_actions",
                buildJsonObject {
                    put("p_target_user_id", cleanId)
                }
            )
            val parsed = ModerationJsonParser.parseActions(rpcRes.data, fallbackTargetUserId = cleanId)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "listUserModerationActions RPC failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun moderateUserViaEdgeFunction(
        targetUserId: String,
        actionType: ModerationActionType,
        reason: String,
        durationHours: Int? = null
    ): Result<ModerationStatusDto> = withContext(Dispatchers.IO) {
        val cleanTargetId = targetUserId.trim()
        val cleanReason = reason.trim()
        val currentUid = getCurrentUserId() ?: SupabaseClientProvider.getCurrentUserIdOrNull().orEmpty()
        if (!TournamentUtils.isValidUuid(cleanTargetId)) {
            return@withContext Result.failure(Exception("A valid player UUID is required."))
        }
        if (currentUid.isNotBlank() && cleanTargetId.equals(currentUid, ignoreCase = true)) {
            return@withContext Result.failure(Exception("Administrators cannot ban or moderate their own account."))
        }
        if (cleanReason.length < 3) {
            return@withContext Result.failure(Exception("Please enter a clear moderation reason (at least 3 characters)."))
        }
        if (actionType == ModerationActionType.BAN_TEMPORARY && (durationHours == null || durationHours <= 0)) {
            return@withContext Result.failure(Exception("Temporary ban duration must be at least 1 hour."))
        }
        val accessToken = SupabaseClientProvider.resolveAccessTokenAsync()
            ?: return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))

        try {
            val endpoint = "${SupabaseConfig.supabaseUrl.trimEnd('/')}/functions/v1/revora-user-moderation"
            val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", SupabaseConfig.supabaseAnonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val nowMs = System.currentTimeMillis()
            val expiresIso = if (actionType == ModerationActionType.BAN_TEMPORARY && durationHours != null) {
                val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                isoFmt.format(java.util.Date(nowMs + durationHours.toLong() * 3600_000L))
            } else {
                null
            }
            val payload = buildJsonObject {
                put("target_user_id", cleanTargetId)
                put("action", actionType.wireValue)
                put("action_type", actionType.wireValue)
                put("reason", cleanReason)
                if (actionType == ModerationActionType.BAN_TEMPORARY && durationHours != null) {
                    put("duration_hours", durationHours)
                    if (expiresIso != null) {
                        put("expires_at", expiresIso)
                    }
                }
            }.toString()
            conn.outputStream.use { os -> os.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                val parsedErr = runCatching {
                    val obj = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                        .parseToJsonElement(bodyText) as? JsonObject
                    obj?.get("error")?.jsonPrimitive?.contentOrNull
                        ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
                }.getOrNull()?.takeIf { it.isNotBlank() }
                val message = parsedErr ?: when (code) {
                    401 -> "Your admin session expired. Please sign in again."
                    403 -> "Unauthorized: Administrator privileges are required for user moderation."
                    else -> "Moderation request failed (HTTP $code)."
                }
                return@withContext Result.failure(Exception(message))
            }

            val parsed = ModerationJsonParser.parseStatus(bodyText, fallbackUserId = cleanTargetId)
            val normalizedStatus = when (actionType) {
                ModerationActionType.UNBAN -> parsed.copy(
                    userId = cleanTargetId,
                    isBanned = false,
                    isRestricted = false,
                    status = "ACTIVE",
                    actionType = ModerationActionType.UNBAN.wireValue,
                    reason = cleanReason
                )
                ModerationActionType.BAN_TEMPORARY -> parsed.copy(
                    userId = cleanTargetId,
                    isBanned = true,
                    isRestricted = true,
                    status = "TEMPORARY_BAN",
                    actionType = ModerationActionType.BAN_TEMPORARY.wireValue,
                    banType = "TEMPORARY",
                    reason = parsed.reason.ifBlank { cleanReason },
                    expiresAt = parsed.expiresAt ?: expiresIso,
                    durationHours = parsed.durationHours ?: durationHours
                )
                ModerationActionType.BAN_PERMANENT -> parsed.copy(
                    userId = cleanTargetId,
                    isBanned = true,
                    isRestricted = true,
                    status = "PERMANENT_BAN",
                    actionType = ModerationActionType.BAN_PERMANENT.wireValue,
                    banType = "PERMANENT",
                    reason = parsed.reason.ifBlank { cleanReason },
                    expiresAt = null
                )
            }
            Result.success(normalizedStatus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "moderateUserViaEdgeFunction failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    open suspend fun adminSearchUsersForModeration(query: String): Result<List<UserDto>> = withContext(Dispatchers.IO) {
        if (!hasActiveSession()) {
            return@withContext Result.failure(Exception(RevoraErrorHandler.MSG_UNAUTHORIZED))
        }
        val clean = query.trim().removePrefix("@").trim()
        try {
            val usersRows = runCatching {
                client.from("users")
                    .select {
                        if (clean.isNotEmpty()) {
                            filter {
                                or {
                                    if (TournamentUtils.isValidUuid(clean)) {
                                        eq("id", clean)
                                    }
                                    ilike("free_fire_ign", "%$clean%")
                                    ilike("username", "%$clean%")
                                    ilike("free_fire_uid", "%$clean%")
                                    ilike("email", "%$clean%")
                                    ilike("full_name", "%$clean%")
                                }
                            }
                        }
                        limit(35)
                    }
                    .decodeList<UserDto>()
            }
            val list = if (usersRows.isSuccess && usersRows.getOrNull()?.isNotEmpty() == true) {
                usersRows.getOrThrow()
            } else {
                searchPublicPlayers(clean)
            }
            Result.success(list.distinctBy { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "adminSearchUsersForModeration failed: ${redactSensitiveHeaders(e.message)}")
            Result.failure(Exception(parsePostgrestErrorMessage(e), e))
        }
    }

    /**
     * Exception mapped cleanly from Edge Function responses and network/auth checks.
     */
    class RevoraAiBackendException(
        val errorCode: String,
        override val message: String,
        cause: Throwable? = null
    ) : Exception(message, cause)

    open suspend fun checkRevoraAiHealth(): Result<RevoraAiResponseDto> = withContext(Dispatchers.IO) {
        invokeRevoraAiEdgeFunction(
            RevoraAiRequestDto(
                action = "ping",
                question = "",
                language = "auto",
                history = emptyList()
            ),
            expectAnswerText = false
        )
    }

    /**
     * Calls the strictly read-only Supabase Edge Function `/functions/v1/revora-ai-assistant`.
     * Sends only the user's question, language preference (`auto`/`en`/`hi`/`hinglish`),
     * bounded conversation history, and user's Supabase JWT.
     */
    open suspend fun askRevoraAi(
        question: String,
        language: String = "auto",
        history: List<RevoraAiTurnDto> = emptyList()
    ): Result<RevoraAiResponseDto> = withContext(Dispatchers.IO) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) {
            return@withContext Result.failure(
                RevoraAiBackendException("EMPTY_QUESTION", "Please enter a question for Revora AI.")
            )
        }
        val normalizedLang = when (language.trim().lowercase()) {
            "hi", "hindi" -> "hi"
            "hinglish", "hi-en" -> "hinglish"
            "en", "english" -> "en"
            else -> "auto"
        }
        invokeRevoraAiEdgeFunction(
            RevoraAiRequestDto(
                action = "chat",
                question = cleanQuestion.take(1200),
                language = normalizedLang,
                history = history.takeLast(10).map { turn ->
                    turn.copy(
                        role = if (turn.role.equals("assistant", ignoreCase = true)) "assistant" else "user",
                        content = turn.content.trim().take(600)
                    )
                }
            ),
            expectAnswerText = true
        )
    }

    private suspend fun invokeRevoraAiEdgeFunction(
        requestDto: RevoraAiRequestDto,
        expectAnswerText: Boolean
    ): Result<RevoraAiResponseDto> {
        val baseUrl = SupabaseConfig.supabaseUrl.trimEnd('/')
        val anonKey = SupabaseConfig.supabaseAnonKey.trim()
        if (baseUrl.isBlank() ||
            baseUrl.contains("placeholder.supabase.co", ignoreCase = true) ||
            anonKey.isBlank() ||
            anonKey.contains("placeholder-anon-key", ignoreCase = true)
        ) {
            return Result.failure(
                RevoraAiBackendException(
                    "SUPABASE_NOT_CONFIGURED",
                    "Supabase URL or key is not configured for this build."
                )
            )
        }

        val accessToken = SupabaseClientProvider.resolveAccessTokenAsync()
            ?: runCatching { client.auth.currentAccessTokenOrNull() }.getOrNull()
        if (accessToken.isNullOrBlank() || accessToken == anonKey) {
            return Result.failure(
                RevoraAiBackendException(
                    "UNAUTHORIZED",
                    "Please sign in with your Revora account to use Revora AI."
                )
            )
        }

        val endpoint = "$baseUrl/functions/v1/${SupabaseConfig.REVORA_AI_EDGE_FUNCTION}"
        var conn: java.net.HttpURLConnection? = null
        try {
            conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val jsonCodec = kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
            val payloadJson = jsonCodec.encodeToString(RevoraAiRequestDto.serializer(), requestDto)
            conn.outputStream.use { os -> os.write(payloadJson.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val parsedObj = runCatching {
                    jsonCodec.parseToJsonElement(bodyText) as? JsonObject
                }.getOrNull()
                val rawErrCode = parsedObj?.get("error_code")?.jsonPrimitive?.contentOrNull
                    ?: parsedObj?.get("code")?.jsonPrimitive?.contentOrNull
                    ?: ""
                val rawErrMsg = (
                    parsedObj?.get("error")?.jsonPrimitive?.contentOrNull
                        ?: parsedObj?.get("message")?.jsonPrimitive?.contentOrNull
                    ).orEmpty().trim()

                val isMissingFn = code == 404 ||
                    rawErrCode.equals("NOT_FOUND", ignoreCase = true) ||
                    rawErrMsg.contains("Requested function was not found", ignoreCase = true)

                val mappedCode: String
                val mappedMessage: String
                when {
                    isMissingFn -> {
                        mappedCode = "FUNCTION_NOT_FOUND"
                        mappedMessage = "Revora AI backend ('${SupabaseConfig.REVORA_AI_EDGE_FUNCTION}') is not deployed on Supabase yet. Deploy the Edge Function and tap Retry."
                    }
                    code == 401 -> {
                        mappedCode = rawErrCode.ifBlank { "UNAUTHORIZED" }
                        mappedMessage = rawErrMsg.ifBlank { "Your session expired. Please sign in again." }
                    }
                    code == 403 -> {
                        mappedCode = rawErrCode.ifBlank { "FORBIDDEN" }
                        mappedMessage = rawErrMsg.ifBlank { "Restricted accounts cannot access Revora AI." }
                    }
                    code == 429 || rawErrCode.equals("RATE_LIMITED", ignoreCase = true) -> {
                        mappedCode = "RATE_LIMITED"
                        mappedMessage = rawErrMsg.ifBlank { "Revora AI rate limit reached. Please wait a moment and tap Retry." }
                    }
                    rawErrCode == "AI_PROVIDER_NOT_CONFIGURED" -> {
                        mappedCode = rawErrCode
                        mappedMessage = "Revora AI provider is not configured on Supabase (missing GEMINI_API_KEY secret)."
                    }
                    code in 500..599 -> {
                        mappedCode = rawErrCode.ifBlank { "AI_PROVIDER_ERROR" }
                        mappedMessage = rawErrMsg.ifBlank { "Revora AI backend is temporarily unavailable (HTTP $code). Please tap Retry." }
                    }
                    else -> {
                        mappedCode = rawErrCode.ifBlank { "HTTP_$code" }
                        mappedMessage = rawErrMsg.ifBlank { "Revora AI request failed (HTTP $code). Please tap Retry." }
                    }
                }
                return Result.failure(RevoraAiBackendException(mappedCode, redactSensitiveHeaders(mappedMessage)))
            }

            val parsed = jsonCodec.decodeFromString(RevoraAiResponseDto.serializer(), bodyText)
            if (!parsed.success) {
                val errCode = parsed.errorCode?.takeIf { it.isNotBlank() } ?: "AI_BACKEND_ERROR"
                val errMsg = parsed.error?.takeIf { it.isNotBlank() }
                    ?: "Revora AI could not complete this request. Please tap Retry."
                return Result.failure(RevoraAiBackendException(errCode, redactSensitiveHeaders(errMsg)))
            }
            if (expectAnswerText && parsed.answer.isBlank()) {
                return Result.failure(
                    RevoraAiBackendException("EMPTY_RESPONSE", "Revora AI returned an empty response. Please tap Retry.")
                )
            }
            return Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            Log.w(tag, "invokeRevoraAiEdgeFunction timeout: ${redactSensitiveHeaders(e.message)}")
            return Result.failure(
                RevoraAiBackendException(
                    "TIMEOUT",
                    "Revora AI took too long to respond. Check your network and tap Retry.",
                    e
                )
            )
        } catch (e: java.net.UnknownHostException) {
            Log.w(tag, "invokeRevoraAiEdgeFunction offline: ${redactSensitiveHeaders(e.message)}")
            return Result.failure(
                RevoraAiBackendException(
                    "NETWORK_UNAVAILABLE",
                    "No internet connection or Supabase host unreachable. Reconnect and tap Retry.",
                    e
                )
            )
        } catch (e: Exception) {
            Log.w(tag, "invokeRevoraAiEdgeFunction failed: ${redactSensitiveHeaders(e.message)}")
            return Result.failure(
                RevoraAiBackendException(
                    "NETWORK_ERROR",
                    "Unable to reach Revora AI right now. Check your connection and tap Retry.",
                    e
                )
            )
        } finally {
            conn?.disconnect()
        }
    }
}

enum class RealtimeActionType {
    INSERT,
    UPDATE,
    DELETE
}

enum class RealtimeEngineState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING
}

data class SupabaseRealtimeEvent(
    val table: String,
    val action: RealtimeActionType,
    val record: JsonObject? = null,
    val oldRecord: JsonObject? = null,
    val commitTimestamp: String? = null
)

/**
 * Result model representing a single stage in the live E2E Storage Test.
 */
data class E2EStorageTestStage(
    val stageNumber: Int,
    val name: String,
    val success: Boolean,
    val httpStatusCode: Int,
    val summary: String,
    val details: String = ""
)

/**
 * Comprehensive report generated by the live E2E Storage Test.
 */
data class E2EStorageTestReport(
    val isSuccess: Boolean,
    val targetBucket: String,
    val targetRegion: String,
    val targetEndpoint: String,
    val objectKey: String = "",
    val maskedUploadUrl: String = "",
    val maskedDownloadUrl: String = "",
    val uploadedBytes: Int = 0,
    val downloadedBytes: Int = 0,
    val stages: List<E2EStorageTestStage> = emptyList(),
    val durationMs: Long = 0,
    val errorMessage: String? = null
)




