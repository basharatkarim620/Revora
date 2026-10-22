package com.example.util

import com.example.data.local.TournamentEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Authoritative reward configuration for a Revora tournament.
 */
@Serializable
data class TournamentRewardConfig(
    val enablePlacementRewards: Boolean = true,
    val placementRewards: Map<Int, Int> = mapOf(1 to 500, 2 to 0, 3 to 100),
    val enablePerKillReward: Boolean = true,
    val perKillAc: Int = 20,
    val maxEligibleKillsCap: Int = 20,
    val notes: String = "Calculated per verified kill up to configured limit."
) {
    /**
     * Serializes this configuration into a JSON string suitable for storage in reward_notes / Supabase.
     */
    fun toJsonString(): String {
        val placementEntries = placementRewards.entries
            .sortedBy { it.key }
            .joinToString(",") { "\"${it.key}\":${maxOf(0, it.value)}" }

        return """{
  "enable_placement_rewards": $enablePlacementRewards,
  "placement_rewards": {$placementEntries},
  "enable_per_kill_reward": $enablePerKillReward,
  "per_kill_ac": ${maxOf(0, perKillAc)},
  "per_kill_cap": ${maxOf(0, maxEligibleKillsCap)},
  "notes": "${notes.replace("\"", "\\\"")}"
}""".trimIndent()
    }

    /**
     * Total placement reward liability (sum of all positive placement awards).
     */
    val totalPlacementLiabilityAc: Int
        get() = if (enablePlacementRewards) placementRewards.values.sumOf { maxOf(0, it) } else 0
}

/**
 * Breakdown of placement and per-kill reward for a single participant.
 */
data class RewardBreakdown(
    val rank: Int,
    val kills: Int,
    val cappedKills: Int,
    val placementRewardAc: Int,
    val killRewardAc: Int,
    val totalRewardAc: Int,
    val isBooyah: Boolean
)

/**
 * Verified result item for a match participant.
 */
data class ParticipantResultState(
    val userId: String,
    val registrationId: String,
    val participantName: String,
    val teamName: String,
    val playerIgn: String,
    val playerUid: String,
    val slotNumber: Int,
    var rank: Int,
    var kills: Int,
    var placementRewardAc: Int = 0,
    var killRewardAc: Int = 0,
    var totalRewardAc: Int = 0,
    var payoutStatus: String = "PENDING", // PENDING, DISTRIBUTED, SKIPPED_ZERO, FAILED
    var statusNote: String = ""
)

object MatchRewardCalculator {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Parses the tournament reward configuration from the tournament entity.
     * Inspects `rewardNotes` for structured JSON, falling back gracefully to legacy fields.
     */
    fun parseConfig(tournament: TournamentEntity): TournamentRewardConfig {
        val raw = tournament.rewardNotes.trim()
        if (raw.startsWith("{") && raw.endsWith("}")) {
            try {
                val element = jsonParser.parseToJsonElement(raw).jsonObject
                val enablePlacement = element["enable_placement_rewards"]?.jsonPrimitive?.booleanOrNull
                    ?: (tournament.prizePool > 0)
                val enablePerKill = element["enable_per_kill_reward"]?.jsonPrimitive?.booleanOrNull
                    ?: tournament.enablePerKillReward
                val perKillAc = element["per_kill_ac"]?.jsonPrimitive?.intOrNull
                    ?: (tournament.rewardPerKill * 10).toInt()
                val perKillCap = element["per_kill_cap"]?.jsonPrimitive?.intOrNull
                    ?: tournament.rewardCapKills
                val notes = element["notes"]?.jsonPrimitive?.content ?: tournament.rewardNotes

                val placementsMap = mutableMapOf<Int, Int>()
                val placementsObj = element["placement_rewards"]?.jsonObject
                if (placementsObj != null) {
                    for ((k, v) in placementsObj) {
                        val rankKey = k.toIntOrNull()
                        val rewardVal = v.jsonPrimitive.intOrNull
                        if (rankKey != null && rewardVal != null) {
                            placementsMap[rankKey] = maxOf(0, rewardVal)
                        }
                    }
                }

                // If JSON had no placement rewards, populate from first/second prize
                if (placementsMap.isEmpty()) {
                    val p1 = (tournament.firstPrize * 10).toInt()
                    val p2 = (tournament.secondPrize * 10).toInt()
                    if (p1 > 0) placementsMap[1] = p1
                    if (p2 > 0) placementsMap[2] = p2
                }

                return TournamentRewardConfig(
                    enablePlacementRewards = enablePlacement,
                    placementRewards = placementsMap,
                    enablePerKillReward = enablePerKill,
                    perKillAc = maxOf(0, perKillAc),
                    maxEligibleKillsCap = maxOf(1, perKillCap),
                    notes = notes
                )
            } catch (_: Exception) {
                // Fall back to entity properties below
            }
        }

        // Default / legacy parsing from tournament properties
        val legacyPlacements = mutableMapOf<Int, Int>()
        val p1 = (tournament.firstPrize * 10).toInt()
        val p2 = (tournament.secondPrize * 10).toInt()
        if (p1 > 0) legacyPlacements[1] = p1
        if (p2 > 0) legacyPlacements[2] = p2

        val perKillAc = (tournament.rewardPerKill * 10).toInt()

        return TournamentRewardConfig(
            enablePlacementRewards = tournament.prizePool > 0,
            placementRewards = legacyPlacements,
            enablePerKillReward = tournament.enablePerKillReward,
            perKillAc = maxOf(0, perKillAc),
            maxEligibleKillsCap = maxOf(1, tournament.rewardCapKills),
            notes = tournament.rewardNotes.ifBlank { "Earn ${perKillAc} AC per verified kill." }
        )
    }

    /**
     * Calculates the placement reward, kill reward, and total AC reward for a participant.
     *
     * Rules:
     * - Placement Reward: Configured AC reward for eligible rank, or 0 if disabled / unrewarded rank.
     * - Kill Reward: Validated non-negative kills (capped at maxEligibleKillsCap) * perKillAc.
     * - Total Reward = Placement Reward + Kill Reward.
     * - Critical rule: A player eliminated first or with 0 placement reward STILL receives full kill reward.
     * - Critical rule: If a rank has a configured reward of 0, participant receives only their kill reward.
     */
    fun calculate(
        config: TournamentRewardConfig,
        rank: Int,
        rawKills: Int
    ): RewardBreakdown {
        val validKills = maxOf(0, rawKills)
        val cappedKills = if (config.maxEligibleKillsCap > 0) minOf(validKills, config.maxEligibleKillsCap) else validKills

        val placementRewardAc = if (config.enablePlacementRewards && rank > 0) {
            maxOf(0, config.placementRewards[rank] ?: 0)
        } else {
            0
        }

        val killRewardAc = if (config.enablePerKillReward && validKills > 0) {
            maxOf(0, cappedKills * maxOf(0, config.perKillAc))
        } else {
            0
        }

        val totalRewardAc = placementRewardAc + killRewardAc

        return RewardBreakdown(
            rank = rank,
            kills = validKills,
            cappedKills = cappedKills,
            placementRewardAc = placementRewardAc,
            killRewardAc = killRewardAc,
            totalRewardAc = totalRewardAc,
            isBooyah = rank == 1
        )
    }

    /**
     * Generates a unique, deterministic idempotency key for crediting a participant's reward.
     */
    fun makeIdempotencyKey(
        tournamentId: String,
        matchId: String?,
        userId: String
    ): String {
        val cleanMatchId = matchId?.ifBlank { null } ?: "main"
        return "reward_${tournamentId}_${cleanMatchId}_$userId"
    }
}
