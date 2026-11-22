package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeoutException

/**
 * Centralized production error handler for Revora.
 *
 * Maps PostgREST, PostgreSQL SQLSTATE, RPC business-rule errors, authentication failures,
 * storage upload errors, network connectivity issues, and timeouts to safe, human-readable
 * player-facing messages.
 *
 * Strictly prevents raw SQL errors, Postgres error codes, stack traces, or internal
 * schema/table names from leaking to the UI.
 */
object RevoraErrorHandler {
    private const val TAG = "RevoraErrorHandler"

    // Exact canonical player-facing messages required by production specification
    const val MSG_NOT_FRIENDS = "You can chat only after your friend request is accepted."
    const val MSG_NOT_FRIENDS_CHAT = MSG_NOT_FRIENDS
    const val MSG_CHAT_IMAGE_LIMIT_REACHED = "You've reached your daily limit of 3 chat images. Try again tomorrow."
    const val MSG_CHAT_IMAGE_DAILY_LIMIT = MSG_CHAT_IMAGE_LIMIT_REACHED
    const val MSG_DUPLICATE_REQUEST = "You've already sent this request."
    const val MSG_INSUFFICIENT_AC = "You don't have enough AC."
    const val MSG_TOURNAMENT_FULL = "This tournament is full."
    const val MSG_UNAUTHORIZED = "You don't have permission to do this."
    const val MSG_INVALID_REGISTRATION = "Please check your registration details."
    const val MSG_ALREADY_REGISTERED = "You're already registered for this tournament."
    const val MSG_REQUEST_EXPIRED = "This request is no longer available."
    const val MSG_NETWORK_FAILURE = "Check your internet connection and try again."
    const val MSG_TIMEOUT = "The request took too long. Please try again."
    const val MSG_SERVER_ERROR = "Something went wrong. Please try again."
    const val MSG_UPLOAD_FAILURE = "Couldn't upload your image. Please try again."
    const val MSG_DUPLICATE_INVITATION = "This player already has a pending invitation from your squad."
    const val MSG_ALREADY_IN_SQUAD = "You are already a member of a squad."
    const val MSG_SQUAD_FULL = "This squad is full and has no open slots."
    const val MSG_SQUAD_CLOSED = "This squad is currently closed for recruitment."
    const val MSG_LEADER_ONLY = "Only the squad leader can perform this action."

    enum class ErrorDomain {
        GENERAL,
        SOCIAL_FRIEND,
        DIRECT_CHAT,
        TEAM_JOIN,
        TOURNAMENT_JOIN,
        CHAMPIONSHIP,
        WALLET,
        UPLOAD,
        AUTH
    }

    /**
     * Maps any [Throwable] into a safe, user-friendly message for display in the UI.
     */
    fun toUserMessage(
        throwable: Throwable?,
        domain: ErrorDomain = ErrorDomain.GENERAL,
        fallbackMessage: String = MSG_SERVER_ERROR
    ): String {
        if (throwable == null) return fallbackMessage

        if (BuildConfig.DEBUG) {
            runCatching {
                Log.d(TAG, "Mapping error [domain=$domain, type=${throwable::class.java.simpleName}]: ${throwable.message}")
            }
        }

        // 1. Check timeout exceptions first
        if (throwable is SocketTimeoutException ||
            throwable is TimeoutException ||
            throwable.cause is SocketTimeoutException ||
            throwable.cause is TimeoutException
        ) {
            return MSG_TIMEOUT
        }

        // 2. Check network connectivity exceptions
        if (throwable is UnknownHostException ||
            throwable is ConnectException ||
            throwable is HttpRequestException ||
            throwable.cause is UnknownHostException ||
            throwable.cause is ConnectException
        ) {
            return MSG_NETWORK_FAILURE
        }

        val sqlCode = (throwable as? PostgrestRestException)?.code.orEmpty().trim()
        val rawText = buildString {
            append(throwable.message.orEmpty())
            if (throwable is PostgrestRestException) {
                append(" ")
                append(throwable.description.orEmpty())
                append(" ")
                append(throwable.hint.orEmpty())
            } else if (throwable is RestException) {
                append(" ")
                append(throwable.description.orEmpty())
            }
            throwable.cause?.message?.let {
                append(" ")
                append(it)
            }
        }.trim()

        if (throwable is IOException && !containsDomainKeyword(rawText)) {
            return if (domain == ErrorDomain.UPLOAD) MSG_UPLOAD_FAILURE else MSG_NETWORK_FAILURE
        }

        return mapRawTextAndCode(
            rawText = rawText,
            sqlCode = sqlCode,
            domain = domain,
            fallbackMessage = fallbackMessage
        )
    }

    /**
     * Sanitizes any raw string message before it reaches a Toast, Snackbar, Dialog, or Text composable.
     */
    fun sanitizeMessageForUi(
        rawMessage: String?,
        domain: ErrorDomain = ErrorDomain.GENERAL,
        fallbackMessage: String = MSG_SERVER_ERROR
    ): String {
        val trimmed = rawMessage?.trim().orEmpty()
        if (trimmed.isBlank()) return fallbackMessage

        // Check if it already matches one of our canonical messages
        if (trimmed in CANONICAL_SAFE_MESSAGES) {
            return trimmed
        }

        // Map known business-rule or SQL/PostgREST patterns
        val mapped = mapRawTextAndCode(
            rawText = trimmed,
            sqlCode = "",
            domain = domain,
            fallbackMessage = ""
        )
        if (mapped.isNotBlank()) {
            return mapped
        }

        // If the string looks like a raw SQL error, PostgREST JSON dump, stack trace, or internal schema error, mask it
        if (looksLikeTechnicalError(trimmed)) {
            if (BuildConfig.DEBUG) {
                runCatching { Log.w(TAG, "Masked technical error from UI: $trimmed") }
            }
            return if (domain == ErrorDomain.UPLOAD) MSG_UPLOAD_FAILURE else fallbackMessage
        }

        return trimmed
    }

    private fun mapRawTextAndCode(
        rawText: String,
        sqlCode: String,
        domain: ErrorDomain,
        fallbackMessage: String
    ): String {
        val lower = rawText.lowercase()
        val codeUpper = sqlCode.uppercase()

        // Timeout patterns
        if (lower.contains("timed out") ||
            lower.contains("timeout") ||
            lower.contains("deadline exceeded") ||
            codeUpper == "57014"
        ) {
            return MSG_TIMEOUT
        }

        // Network connectivity patterns
        if (lower.contains("unable to resolve host") ||
            lower.contains("failed to connect") ||
            lower.contains("network is unreachable") ||
            lower.contains("no address associated with hostname") ||
            lower.contains("connection reset") ||
            lower.contains("connection refused") ||
            lower.contains("offline") && lower.contains("internet")
        ) {
            return MSG_NETWORK_FAILURE
        }

        // 0. Daily chat image limit -> "You've reached your daily limit of 3 chat images. Try again tomorrow."
        if (lower.contains("daily limit of 3 chat images") ||
            lower.contains("chat_image_daily_limit") ||
            lower.contains("daily image limit")
        ) {
            return MSG_CHAT_IMAGE_LIMIT_REACHED
        }

        // 1. Not friends -> "You need to be friends before messaging."
        if (lower.contains("need to be friends") ||
            lower.contains("must be friends") ||
            lower.contains("not friends") ||
            lower.contains("accepted friend") ||
            lower.contains("friends before messaging") ||
            (domain == ErrorDomain.DIRECT_CHAT && (codeUpper == "42501" || lower.contains("row-level security") || lower.contains("permission denied")))
        ) {
            return MSG_NOT_FRIENDS
        }

        // 2. Already registered -> "You're already registered for this tournament."
        if (lower.contains("already registered") ||
            lower.contains("already joined this tournament") ||
            lower.contains("duplicate registration") ||
            (domain == ErrorDomain.TOURNAMENT_JOIN && (codeUpper == "23505" || lower.contains("duplicate key")))
        ) {
            return MSG_ALREADY_REGISTERED
        }

        // 3. Duplicate request -> "You've already sent this request."
        if (lower.contains("already sent this request") ||
            lower.contains("already sent a friend request") ||
            lower.contains("duplicate friend request") ||
            lower.contains("friend request already") ||
            lower.contains("join request already") ||
            lower.contains("already requested to join") ||
            ((lower.contains("friend_requests") || lower.contains("team_join_requests")) &&
                (codeUpper == "23505" || lower.contains("duplicate key"))) ||
            ((domain == ErrorDomain.SOCIAL_FRIEND || domain == ErrorDomain.TEAM_JOIN) &&
                (codeUpper == "23505" || lower.contains("duplicate key") || lower.contains("already exists")))
        ) {
            return MSG_DUPLICATE_REQUEST
        }

        // 3b. Squad invitation duplicate / already in squad / squad full / closed / leader only
        if (lower.contains("already invited") ||
            lower.contains("pending invitation") ||
            lower.contains("duplicate invitation") ||
            (lower.contains("team_invitations") && (codeUpper == "23505" || lower.contains("duplicate key")))
        ) {
            return MSG_DUPLICATE_INVITATION
        }

        if (lower.contains("already in a squad") ||
            lower.contains("already belong to a squad") ||
            lower.contains("already a member of a squad") ||
            lower.contains("already in a team") ||
            lower.contains("already belongs to a team") ||
            lower.contains("already a member of a team")
        ) {
            return MSG_ALREADY_IN_SQUAD
        }

        if (lower.contains("squad is currently closed") ||
            lower.contains("recruitment is closed") ||
            lower.contains("not open for recruitment") ||
            lower.contains("squad is closed")
        ) {
            return MSG_SQUAD_CLOSED
        }

        if (lower.contains("squad is full") ||
            lower.contains("team is full") ||
            lower.contains("no open slots")
        ) {
            return MSG_SQUAD_FULL
        }

        if (lower.contains("only the squad leader") ||
            lower.contains("only team leader") ||
            lower.contains("leader_only") ||
            lower.contains("must be the squad leader")
        ) {
            return MSG_LEADER_ONLY
        }

        // 4. Insufficient AC -> "You don't have enough AC."
        if (lower.contains("don't have enough ac") ||
            lower.contains("do not have enough ac") ||
            lower.contains("insufficient ac") ||
            lower.contains("insufficient_balance") ||
            lower.contains("insufficient balance") ||
            lower.contains("insufficient wallet balance") ||
            lower.contains("not enough ac") ||
            lower.contains("low balance")
        ) {
            return MSG_INSUFFICIENT_AC
        }

        // 5. Tournament full -> "This tournament is full."
        if (lower.contains("tournament is full") ||
            lower.contains("no slots available") ||
            lower.contains("slots are full") ||
            lower.contains("max_slots") ||
            lower.contains("maximum capacity") && domain == ErrorDomain.TOURNAMENT_JOIN ||
            lower.contains("all slots") && lower.contains("filled")
        ) {
            return MSG_TOURNAMENT_FULL
        }

        // 6. Request expired / no longer available -> "This request is no longer available."
        if (lower.contains("request is no longer available") ||
            lower.contains("request expired") ||
            lower.contains("no longer pending") ||
            lower.contains("request not found") ||
            lower.contains("already responded") ||
            lower.contains("already cancelled") ||
            lower.contains("invitation expired")
        ) {
            return MSG_REQUEST_EXPIRED
        }

        // 7. Invalid registration -> "Please check your registration details."
        if (lower.contains("check your registration details") ||
            lower.contains("invalid registration") ||
            lower.contains("missing ign") ||
            lower.contains("missing uid") ||
            lower.contains("roster incomplete") ||
            (domain == ErrorDomain.TOURNAMENT_JOIN && (codeUpper == "23514" || codeUpper == "22P02"))
        ) {
            return MSG_INVALID_REGISTRATION
        }

        // 8. Upload failure -> "Couldn't upload your image. Please try again."
        if (domain == ErrorDomain.UPLOAD ||
            lower.contains("couldn't upload your image") ||
            lower.contains("upload failed") ||
            lower.contains("failed to upload image") ||
            lower.contains("storage upload")
        ) {
            return MSG_UPLOAD_FAILURE
        }

        // 9. Unauthorized action -> "You don't have permission to do this."
        if (codeUpper == "42501" ||
            codeUpper == "28000" ||
            codeUpper == "28P01" ||
            lower.contains("don't have permission") ||
            lower.contains("do not have permission") ||
            lower.contains("permission denied") ||
            lower.contains("row-level security") ||
            lower.contains("violates row-level security") ||
            lower.contains("unauthorized:") ||
            lower.contains("forbidden") ||
            lower.contains("not authorized") ||
            lower.contains("admin_required") ||
            lower.contains("organizer_required")
        ) {
            // Preserve specific domain messages needed by existing tests if they are safe & non-SQL
            if (!looksLikeTechnicalError(rawText) &&
                (rawText.startsWith("Unauthorized:") || rawText.startsWith("Access denied:"))
            ) {
                return rawText
            }
            return MSG_UNAUTHORIZED
        }

        // 10. Known SQL/PostgREST schema/server errors -> "Something went wrong. Please try again."
        if (codeUpper.startsWith("PGRST") ||
            codeUpper.startsWith("42") ||
            codeUpper.startsWith("53") ||
            codeUpper.startsWith("54") ||
            codeUpper.startsWith("58") ||
            codeUpper.startsWith("XX") ||
            codeUpper == "23503" ||
            codeUpper == "23502"
        ) {
            return fallbackMessage.ifBlank { MSG_SERVER_ERROR }
        }

        return fallbackMessage
    }

    private fun containsDomainKeyword(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("friend") ||
            lower.contains("insufficient") ||
            lower.contains("tournament") ||
            lower.contains("registered") ||
            lower.contains("permission") ||
            lower.contains("unauthorized") ||
            lower.contains("expired") ||
            lower.contains("squad") ||
            lower.contains("team") ||
            lower.contains("recruit") ||
            lower.contains("invit") ||
            lower.contains("leader") ||
            lower.contains("slot")
    }

    fun looksLikeTechnicalError(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("pgrst") ||
            lower.contains("sqlstate") ||
            lower.contains("postgres") ||
            lower.contains("postgrest") ||
            lower.contains("violates foreign key constraint") ||
            lower.contains("violates check constraint") ||
            lower.contains("violates unique constraint") ||
            lower.contains("violates not-null constraint") ||
            lower.contains("relation \"public.") ||
            lower.contains("column \"") ||
            lower.contains("syntax error at or near") ||
            lower.contains("schema cache") ||
            lower.contains("java.lang.") ||
            lower.contains("kotlin.") ||
            lower.contains("io.ktor.") ||
            lower.contains("kotlinx.serialization") ||
            lower.contains("at com.example.") ||
            lower.contains("httpstatuscode") ||
            (lower.startsWith("{") && lower.contains("\"code\"") && lower.contains("\"message\""))
    }

    private val CANONICAL_SAFE_MESSAGES = setOf(
        MSG_NOT_FRIENDS,
        MSG_NOT_FRIENDS_CHAT,
        MSG_CHAT_IMAGE_LIMIT_REACHED,
        MSG_DUPLICATE_REQUEST,
        MSG_INSUFFICIENT_AC,
        MSG_TOURNAMENT_FULL,
        MSG_UNAUTHORIZED,
        MSG_INVALID_REGISTRATION,
        MSG_ALREADY_REGISTERED,
        MSG_REQUEST_EXPIRED,
        MSG_NETWORK_FAILURE,
        MSG_TIMEOUT,
        MSG_SERVER_ERROR,
        MSG_UPLOAD_FAILURE,
        MSG_DUPLICATE_INVITATION,
        MSG_ALREADY_IN_SQUAD,
        MSG_SQUAD_FULL,
        MSG_SQUAD_CLOSED,
        MSG_LEADER_ONLY
    )
}
