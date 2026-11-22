package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateTimeUtils {

    val IST_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private val dateTimeFormatIST: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM yyyy, hh:mm a 'IST'", Locale.ENGLISH).apply {
            timeZone = IST_TIME_ZONE
        }

    private val timeFormatIST: SimpleDateFormat
        get() = SimpleDateFormat("hh:mm a 'IST'", Locale.ENGLISH).apply {
            timeZone = IST_TIME_ZONE
        }

    private val shortDateFormatIST: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
            timeZone = IST_TIME_ZONE
        }

    private val isoFormatUTC: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun formatDateTimeIST(millis: Long): String {
        return dateTimeFormatIST.format(Date(millis))
    }

    fun formatTimeIST(millis: Long): String {
        return timeFormatIST.format(Date(millis))
    }

    fun formatDateIST(millis: Long): String {
        return shortDateFormatIST.format(Date(millis))
    }

    fun formatIsoUTC(millis: Long): String {
        return isoFormatUTC.format(Date(millis))
    }

    fun parseDateAndTimeToMillis(dateStr: String, timeStr: String): Long? {
        return try {
            // e.g. "15 Oct 2026" + " " + "07:00 PM"
            val combined = "$dateStr $timeStr"
            val sdf = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.ENGLISH).apply {
                timeZone = IST_TIME_ZONE
            }
            sdf.parse(combined)?.time
        } catch (e: Exception) {
            null
        }
    }

    fun parseIsoUTC(isoString: String?): Long {
        if (isoString.isNullOrBlank()) return System.currentTimeMillis()
        val cleaned = isoString.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return System.currentTimeMillis()
    }

    fun formatRelativeTime(millis: Long): String {
        val now = System.currentTimeMillis()
        val diff = (now - millis).coerceAtLeast(0)
        if (diff < 60_000L) return "Just now"
        val minutes = diff / 60_000L
        if (minutes < 60) return "${minutes}m ago"
        val hours = minutes / 60
        if (hours < 24) return "${hours}h ago"
        val days = hours / 24
        if (days < 7) return "${days}d ago"
        return formatDateIST(millis)
    }
}

