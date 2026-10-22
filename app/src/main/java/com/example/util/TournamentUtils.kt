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
}
