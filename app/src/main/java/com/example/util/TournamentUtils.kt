package com.example.util

/**
 * Central tournament ID resolution and normalization utility.
 * Guarantees that any legacy string IDs (e.g. from prior Room caches)
 * are mapped to their authoritative Supabase UUIDs before hitting the network or DAO.
 */
object TournamentUtils {

    const val ID_BOOYAH_CUP = "4da1837c-e6f7-455d-beb6-d4e42404ea5e"
    const val ID_FF_SCRIMS_S4 = "89748b90-0108-4053-b4d3-a6055e4d5e4c"
    const val ID_LONE_WOLF = "eece486b-33d5-4940-9b1e-d7371d68037c"
    const val ID_MIDNIGHT_SNIPERS = "95cab462-4555-43c0-8d37-8b6838f0444e"

    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    fun resolveTournamentId(rawId: String): String {
        val trimmed = rawId.trim()
        return when (trimmed) {
            "tour_daily_booyah_cup" -> ID_BOOYAH_CUP
            "tour_ff_scrims_s4" -> ID_FF_SCRIMS_S4
            "tour_lone_wolf_duo" -> ID_LONE_WOLF
            "tour_midnight_solo_snipers" -> ID_MIDNIGHT_SNIPERS
            else -> trimmed
        }
    }

    fun isValidUuid(id: String): Boolean {
        return id.matches(UUID_REGEX)
    }

    /**
     * Authoritative PostgreSQL `tournaments_game_mode_check` constraint normalizer.
     * Production database strictly enforces: `CHECK (game_mode IN ('SOLO', 'DUO', 'SQUAD'))`.
     * Maps any UI match mode or team size to 'SOLO', 'DUO', or 'SQUAD'.
     */
    fun normalizeDatabaseGameMode(rawMode: String, teamSize: Int = 0): String {
        val upper = rawMode.trim().uppercase()
        if (upper == "SOLO" || upper == "DUO" || upper == "SQUAD") {
            return upper
        }
        if (teamSize == 1) return "SOLO"
        if (teamSize == 2) return "DUO"
        if (teamSize >= 4) return "SQUAD"

        return when {
            upper.contains("1V1") ||
                upper.contains("SOLO") ||
                upper.contains("1 TAP") ||
                upper.contains("HEADSHOT") ||
                upper.contains("ONLY UMP") ||
                upper.contains("SMG") ||
                upper == "LONE WOLF" -> "SOLO"
            upper.contains("2V2") ||
                upper.contains("DUO") -> "DUO"
            else -> "SQUAD"
        }
    }

    /**
     * Encodes the specific UI match mode and series format into the unconstrained `match_type` TEXT column
     * in `public.tournaments` while keeping `game_mode` strictly within ('SOLO', 'DUO', 'SQUAD').
     */
    fun normalizeDatabaseMatchType(rawMode: String, rawFormat: String = ""): String {
        val cleanMode = rawMode.trim()
        val cleanFormat = rawFormat.trim()

        if (cleanFormat.contains("|")) {
            return cleanFormat
        }

        val isGenericCategory = cleanMode.uppercase() in setOf("", "SOLO", "DUO", "SQUAD", "BATTLE_ROYALE")
        val effectiveMode = if (isGenericCategory) {
            if (cleanFormat.isNotEmpty() && !cleanFormat.equals("BATTLE_ROYALE", ignoreCase = true)) {
                return cleanFormat
            }
            return "BATTLE_ROYALE"
        } else {
            cleanMode
        }

        return if (cleanFormat.isNotEmpty() &&
            !cleanFormat.equals("BATTLE_ROYALE", ignoreCase = true) &&
            !cleanFormat.equals(effectiveMode, ignoreCase = true)
        ) {
            "$effectiveMode | $cleanFormat"
        } else {
            effectiveMode
        }
    }

    /**
     * Reconstructs the entity `mode` and `format` from the database `game_mode` ('SOLO'|'DUO'|'SQUAD')
     * and `match_type` columns.
     */
    fun resolveEntityModeAndFormat(gameMode: String, matchType: String): Pair<String, String> {
        val cleanGameMode = normalizeDatabaseGameMode(gameMode)
        val cleanMatchType = matchType.trim()

        if (cleanMatchType.isEmpty() || cleanMatchType.equals("BATTLE_ROYALE", ignoreCase = true)) {
            return cleanGameMode to "Single Match / Battle Royale"
        }

        if (cleanMatchType.contains("|")) {
            val parts = cleanMatchType.split("|", limit = 2).map { it.trim() }
            val specificMode = parts.getOrNull(0).orEmpty().ifEmpty { cleanGameMode }
            val specificFormat = parts.getOrNull(1).orEmpty().ifEmpty { "Single Match / Battle Royale" }
            return specificMode to specificFormat
        }

        return cleanMatchType to cleanMatchType
    }
}
