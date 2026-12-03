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
 * Immutable so replacements inside Compose SnapshotStateList immediately trigger recomposition.
 */
data class ParticipantResultState(
    val userId: String,
    val registrationId: String,
    val participantName: String,
    val teamName: String,
    val playerIgn: String,
    val playerUid: String,
    val slotNumber: Int,
    val rank: Int,
    val kills: Int,
    val placementRewardAc: Int = 0,
    val killRewardAc: Int = 0,
    val totalRewardAc: Int = 0,
    val payoutStatus: String = "PENDING", // PENDING, DRAFT, DISTRIBUTED, SKIPPED_ZERO, FAILED
    val statusNote: String = "",
    val teamId: String = "",
    val memberIgns: List<String> = emptyList(),
    val rewardScope: String = "PLAYER" // PLAYER or TEAM
) {
    fun withRecalculatedRewards(
        config: TournamentRewardConfig,
        newRank: Int = rank,
        newKills: Int = kills
    ): ParticipantResultState {
        val safeRank = maxOf(1, newRank)
        val safeKills = maxOf(0, newKills)
        val breakdown = MatchRewardCalculator.calculate(config, safeRank, safeKills)
        return copy(
            rank = safeRank,
            kills = safeKills,
            placementRewardAc = breakdown.placementRewardAc,
            killRewardAc = breakdown.killRewardAc,
            totalRewardAc = breakdown.totalRewardAc
        )
    }
}

/**
 * Represents a single configured placement reward entry for player-facing UI.
 */
data class PlacementPrizeDisplayItem(
    val rank: Int,
    val label: String,
    val amountAc: Int,
    val amountInr: Double,
    val formattedInr: String
)

/**
 * Clean, player-facing prize pool & per-kill bounty preview derived from the saved tournament configuration.
 * Never exposes internal JSON or raw database metadata.
 */
data class TournamentPrizePreview(
    val totalPrizePoolInr: Double,
    val formattedTotalPrizePool: String,
    val enablePlacementRewards: Boolean,
    val placementItems: List<PlacementPrizeDisplayItem>,
    val enablePerKillReward: Boolean,
    val perKillAc: Int,
    val perKillInr: Double,
    val formattedPerKill: String,
    val killCap: Int,
    val rewardScope: String,
    val perKillSummaryText: String,
    val cleanNotes: String
)

object MatchRewardCalculator {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val internalJsonKeyMarkers = listOf(
        "enable_placement_rewards",
        "placement_rewards",
        "enable_per_kill_reward",
        "per_kill_ac",
        "per_kill_cap"
    )

    /**
     * Formats an INR value cleanly without trailing ".0" (e.g., 300.0 -> "300", 12.5 -> "12.5").
     */
    fun formatInrAmount(amountInr: Double): String {
        val safe = maxOf(0.0, amountInr)
        val roundedInt = kotlin.math.round(safe).toLong()
        return if (kotlin.math.abs(safe - roundedInt.toDouble()) < 0.005) {
            roundedInt.toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", safe).removeSuffix(".0")
        }
    }

    /**
     * Converts a 1-indexed numeric rank into a human-readable placement label ("1st Place", "2nd Place", etc.).
     */
    fun formatOrdinalRankLabel(rank: Int): String {
        val mod100 = rank % 100
        val suffix = if (mod100 in 11..13) {
            "th"
        } else {
            when (rank % 10) {
                1 -> "st"
                2 -> "nd"
                3 -> "rd"
                else -> "th"
            }
        }
        return "${rank}${suffix} Place"
    }

    /**
     * Extracts a JSON object substring `{...}` from a string if present, or null if none exists.
     */
    private fun extractEmbeddedJsonObject(raw: String): String? {
        val trimmed = raw.trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1)
        }
        return null
    }

    /**
     * Extracts human-readable reward notes while stripping any raw JSON configuration objects
     * or internal database key-value metadata.
     */
    fun extractCleanNotes(rawNotes: String): String {
        val trimmed = rawNotes.trim()
        if (trimmed.isEmpty()) return ""

        val jsonCandidate = extractEmbeddedJsonObject(trimmed)
        if (jsonCandidate != null) {
            try {
                val obj = jsonParser.parseToJsonElement(jsonCandidate).jsonObject
                val innerNotes = obj["notes"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (innerNotes.isNotEmpty() && !innerNotes.startsWith("{") &&
                    internalJsonKeyMarkers.none { innerNotes.contains(it, ignoreCase = true) }
                ) {
                    return innerNotes
                }
                val prefix = trimmed.substring(0, trimmed.indexOf('{')).trim()
                if (prefix.isNotEmpty() && internalJsonKeyMarkers.none { prefix.contains(it, ignoreCase = true) }) {
                    return prefix
                }
                return ""
            } catch (_: Exception) {
                // If malformed JSON, strip from '{' onwards so raw JSON never leaks to UI
                val beforeBrace = trimmed.substringBefore('{').trim()
                return if (internalJsonKeyMarkers.none { beforeBrace.contains(it, ignoreCase = true) }) {
                    beforeBrace
                } else {
                    ""
                }
            }
        }

        if (internalJsonKeyMarkers.any { trimmed.contains(it, ignoreCase = true) }) {
            return ""
        }
        return trimmed
    }

    /**
     * Parses structured JSON or fallback fields into an authoritative [TournamentRewardConfig].
     */
    fun parseConfigFromRaw(
        rawNotes: String,
        prizePoolInr: Double,
        firstPrizeInr: Double,
        secondPrizeInr: Double,
        enablePerKillFallback: Boolean,
        rewardPerKillInr: Double,
        rewardCapKillsFallback: Int
    ): TournamentRewardConfig {
        val jsonCandidate = extractEmbeddedJsonObject(rawNotes)
        if (jsonCandidate != null) {
            try {
                val element = jsonParser.parseToJsonElement(jsonCandidate).jsonObject
                val enablePlacement = element["enable_placement_rewards"]?.jsonPrimitive?.booleanOrNull
                    ?: (prizePoolInr > 0.0)
                val enablePerKill = element["enable_per_kill_reward"]?.jsonPrimitive?.booleanOrNull
                    ?: enablePerKillFallback
                val perKillAc = element["per_kill_ac"]?.jsonPrimitive?.intOrNull
                    ?: kotlin.math.round(rewardPerKillInr).toInt()
                val perKillCap = element["per_kill_cap"]?.jsonPrimitive?.intOrNull
                    ?: rewardCapKillsFallback
                val cleanNotes = extractCleanNotes(rawNotes)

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
                } else if (enablePlacement) {
                    val p1 = kotlin.math.round(firstPrizeInr).toInt()
                    val p2 = kotlin.math.round(secondPrizeInr).toInt()
                    if (p1 > 0) placementsMap[1] = p1
                    if (p2 > 0) placementsMap[2] = p2
                }

                return TournamentRewardConfig(
                    enablePlacementRewards = enablePlacement,
                    placementRewards = if (enablePlacement) placementsMap else emptyMap(),
                    enablePerKillReward = enablePerKill && perKillAc > 0,
                    perKillAc = if (enablePerKill) maxOf(0, perKillAc) else 0,
                    maxEligibleKillsCap = maxOf(0, perKillCap),
                    notes = cleanNotes
                )
            } catch (_: Exception) {
                // Fall back to entity properties below
            }
        }

        val legacyPlacements = mutableMapOf<Int, Int>()
        val p1 = kotlin.math.round(firstPrizeInr).toInt()
        val p2 = kotlin.math.round(secondPrizeInr).toInt()
        if (p1 > 0) legacyPlacements[1] = p1
        if (p2 > 0) legacyPlacements[2] = p2
        if (legacyPlacements.isEmpty() && prizePoolInr > 0.0) {
            legacyPlacements[1] = kotlin.math.round(prizePoolInr).toInt()
        }

        val perKillAc = kotlin.math.round(rewardPerKillInr).toInt()
        val hasPlacement = prizePoolInr > 0.0 || legacyPlacements.values.any { it > 0 }
        val hasPerKill = enablePerKillFallback && perKillAc > 0

        return TournamentRewardConfig(
            enablePlacementRewards = hasPlacement,
            placementRewards = if (hasPlacement) legacyPlacements else emptyMap(),
            enablePerKillReward = hasPerKill,
            perKillAc = if (hasPerKill) maxOf(0, perKillAc) else 0,
            maxEligibleKillsCap = maxOf(0, rewardCapKillsFallback),
            notes = extractCleanNotes(rawNotes)
        )
    }

    /**
     * Parses the tournament reward configuration from the tournament entity.
     * Inspects `rewardNotes` for structured JSON, falling back gracefully to legacy fields.
     */
    fun parseConfig(tournament: TournamentEntity): TournamentRewardConfig {
        return parseConfigFromRaw(
            rawNotes = tournament.rewardNotes,
            prizePoolInr = tournament.prizePool,
            firstPrizeInr = tournament.firstPrize,
            secondPrizeInr = tournament.secondPrize,
            enablePerKillFallback = tournament.enablePerKillReward,
            rewardPerKillInr = if (tournament.rewardPerKill > 0.0) tournament.rewardPerKill else tournament.perKillPrize,
            rewardCapKillsFallback = tournament.rewardCapKills
        )
    }

    /**
     * Builds a clean, human-readable [TournamentPrizePreview] for player-facing UI.
     * Matches the organiser's saved reward configuration and backend payout calculation.
     */
    fun buildPrizePreview(tournament: TournamentEntity): TournamentPrizePreview {
        val config = parseConfig(tournament)
        val placementItems = if (config.enablePlacementRewards) {
            config.placementRewards.entries
                .filter { it.key > 0 && it.value > 0 }
                .sortedBy { it.key }
                .map { (rank, ac) ->
                    val inr = ac.toDouble()
                    PlacementPrizeDisplayItem(
                        rank = rank,
                        label = formatOrdinalRankLabel(rank),
                        amountAc = ac,
                        amountInr = inr,
                        formattedInr = "₹${formatInrAmount(inr)}"
                    )
                }
        } else {
            emptyList()
        }

        val configuredPlacementSumInr = config.totalPlacementLiabilityAc.toDouble()
        val hasStructuredJson = extractEmbeddedJsonObject(tournament.rewardNotes) != null
        val totalPrizePoolInr = when {
            !config.enablePlacementRewards -> 0.0
            hasStructuredJson && configuredPlacementSumInr > 0.0 -> configuredPlacementSumInr
            tournament.prizePool > 0.0 -> tournament.prizePool
            else -> configuredPlacementSumInr
        }

        val hasPerKill = config.enablePerKillReward && config.perKillAc > 0
        val perKillInr = if (hasPerKill) config.perKillAc.toDouble() else 0.0
        val killCap = if (hasPerKill) maxOf(0, config.maxEligibleKillsCap) else 0
        val cleanScope = tournament.rewardScope.trim().uppercase().ifBlank { "PLAYER" }

        val perKillSummary = if (hasPerKill) {
            buildString {
                append("Earn ₹${formatInrAmount(perKillInr)} for every confirmed kill.")
                if (killCap > 0) {
                    append(" Maximum $killCap kills.")
                }
                if (cleanScope == "TEAM" || cleanScope == "SQUAD") {
                    append(" Credited per team.")
                }
            }
        } else {
            ""
        }

        val defaultBoilerplatePrefix = "Earn ${config.perKillAc} AC per verified kill"
        val cleanNotes = config.notes.trim().takeIf { note ->
            note.isNotEmpty() &&
                !note.startsWith(defaultBoilerplatePrefix, ignoreCase = true) &&
                !note.equals(perKillSummary, ignoreCase = true)
        }.orEmpty()

        return TournamentPrizePreview(
            totalPrizePoolInr = totalPrizePoolInr,
            formattedTotalPrizePool = "₹${formatInrAmount(totalPrizePoolInr)}",
            enablePlacementRewards = config.enablePlacementRewards && placementItems.isNotEmpty(),
            placementItems = placementItems,
            enablePerKillReward = hasPerKill,
            perKillAc = if (hasPerKill) config.perKillAc else 0,
            perKillInr = perKillInr,
            formattedPerKill = if (hasPerKill) "₹${formatInrAmount(perKillInr)}" else "None",
            killCap = killCap,
            rewardScope = cleanScope,
            perKillSummaryText = perKillSummary,
            cleanNotes = cleanNotes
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
