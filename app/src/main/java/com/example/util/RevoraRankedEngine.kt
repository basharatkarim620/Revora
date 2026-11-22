package com.example.util

import com.example.data.local.RegistrationEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Official 7-rank competitive hierarchy for Revora.
 */
enum class RevoraRankTier(
    val displayName: String,
    val orderIndex: Int,
    val hasDivisions: Boolean
) {
    BRONZE("Bronze", 1, true),
    SILVER("Silver", 2, true),
    GOLD("Gold", 3, true),
    PLATINUM("Platinum", 4, true),
    DIAMOND("Diamond", 5, true),
    MASTER("Master", 6, false),
    LEGEND("Legend", 7, false);

    val hasSpecialUsernameEffect: Boolean
        get() = this == MASTER || this == LEGEND

    companion object {
        fun fromName(raw: String?): RevoraRankTier {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                clean.startsWith(it.displayName, ignoreCase = true) ||
                    clean.equals(it.name, ignoreCase = true)
            } ?: BRONZE
        }

        fun fromNameOrNull(raw: String?): RevoraRankTier? {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return null
            return entries.firstOrNull {
                clean.startsWith(it.displayName, ignoreCase = true) ||
                    clean.equals(it.name, ignoreCase = true)
            }
        }
    }
}

@Serializable
data class RankTierConfigDto(
    @SerialName("tier_key") val tierKey: String = "BRONZE_III",
    @SerialName("rank_name") val rankName: String = "Bronze",
    @SerialName("division") val division: String = "III",
    @SerialName("sort_order") val sortOrder: Int = 1,
    @SerialName("min_rp") val minRp: Int = 0,
    @SerialName("min_verified_matches") val minVerifiedMatches: Int = 0,
    @SerialName("participation_rp_bonus") val participationRpBonus: Int = 100,
    @SerialName("win_rp_bonus") val winRpBonus: Int = 60,
    @SerialName("top10_rp_bonus") val top10RpBonus: Int = 30,
    @SerialName("per_kill_rp_bonus") val perKillRpBonus: Int = 10,
    @SerialName("max_kill_rp_cap") val maxKillRpCap: Int = 100,
    @SerialName("allow_demotion") val allowDemotion: Boolean = false,
    @SerialName("demotion_loss_rp") val demotionLossRp: Int = 0,
    @SerialName("id") val id: String? = null,
    @SerialName("display_order") val displayOrder: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    val tierEnum: RevoraRankTier
        get() = RevoraRankTier.fromName(rankName)

    val effectiveRankName: String
        get() = rankName

    val effectiveDivision: String
        get() = if (tierEnum.hasDivisions) division else ""

    val effectiveSortOrder: Int
        get() = displayOrder?.takeIf { it > 0 } ?: sortOrder

    val effectiveTierKey: String
        get() {
            val explicit = tierKey.trim()
            if (explicit.isNotBlank() && !(explicit == "BRONZE_III" && !rankName.equals("Bronze", ignoreCase = true))) {
                return explicit
            }
            return if (tierEnum.hasDivisions && division.isNotBlank()) {
                "${tierEnum.name}_${division.trim().uppercase()}"
            } else {
                tierEnum.name
            }
        }

    val formattedLabel: String
        get() = if (tierEnum.hasDivisions && division.isNotBlank()) {
            "$rankName $division"
        } else {
            rankName
        }
}

@Serializable
data class RankedSeasonDto(
    @SerialName("id") val id: String = "",
    @SerialName("season_key") val seasonKey: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("season_number") val seasonNumber: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("subtitle") val subtitle: String = "Official Revora Competitive Ranked Season",
    @SerialName("start_date") val startDate: String = "",
    @SerialName("end_date") val endDate: String = "",
    @SerialName("status") val status: String = "INACTIVE"
) {
    val effectiveSeasonNumber: Int
        get() {
            if (seasonNumber > 0) return seasonNumber
            val keyDigits = seasonKey?.filter { it.isDigit() }?.toIntOrNull()
            return keyDigits?.takeIf { it > 0 } ?: 1
        }

    val effectiveSeasonKey: String
        get() = seasonKey?.trim()?.takeIf { it.isNotBlank() }
            ?: if (seasonNumber > 0) "SEASON_$seasonNumber" else id

    val effectiveName: String
        get() = displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: name.trim().takeIf { it.isNotBlank() }
            ?: effectiveSeasonKey.ifBlank { "No Active Season" }

    val effectiveStartDate: String
        get() = startsAt?.trim()?.takeIf { it.isNotBlank() } ?: startDate.trim()

    val effectiveEndDate: String
        get() = endsAt?.trim()?.takeIf { it.isNotBlank() } ?: endDate.trim()

    val isCurrentlyActive: Boolean
        get() = isActive ?: status.equals("ACTIVE", ignoreCase = true)

    val effectiveStatus: String
        get() = when {
            isCurrentlyActive -> "ACTIVE"
            status.equals("UPCOMING", ignoreCase = true) || status.equals("SCHEDULED", ignoreCase = true) -> "SCHEDULED"
            status.equals("DRAFT", ignoreCase = true) -> "DRAFT"
            else -> "CLOSED"
        }

    fun normalizedForCompatibility(): RankedSeasonDto {
        val resolvedActive = isActive ?: status.equals("ACTIVE", ignoreCase = true)
        val resolvedStatus = when {
            status.equals("ACTIVE", ignoreCase = true) || isActive == true -> "ACTIVE"
            status.equals("UPCOMING", ignoreCase = true) || status.equals("SCHEDULED", ignoreCase = true) -> "SCHEDULED"
            status.equals("DRAFT", ignoreCase = true) -> "DRAFT"
            else -> if (resolvedActive) "ACTIVE" else "CLOSED"
        }
        val resolvedNum = effectiveSeasonNumber
        val resolvedKey = seasonKey?.trim()?.takeIf { it.isNotBlank() } ?: "SEASON_$resolvedNum"
        val resolvedTitle = name.trim().takeIf { it.isNotBlank() }
            ?: displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: "Season $resolvedNum"
        val resolvedStart = startDate.trim().takeIf { it.isNotBlank() }
            ?: startsAt?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        val resolvedEnd = endDate.trim().takeIf { it.isNotBlank() }
            ?: endsAt?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        return copy(
            seasonNumber = resolvedNum,
            seasonKey = resolvedKey,
            name = resolvedTitle,
            displayName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: resolvedTitle,
            subtitle = subtitle.trim().ifBlank { "Official Revora Competitive Ranked Season" },
            startDate = resolvedStart,
            startsAt = startsAt?.trim()?.takeIf { it.isNotBlank() } ?: resolvedStart.ifBlank { null },
            endDate = resolvedEnd,
            endsAt = endsAt?.trim()?.takeIf { it.isNotBlank() } ?: resolvedEnd.ifBlank { null },
            status = resolvedStatus,
            isActive = resolvedStatus.equals("ACTIVE", ignoreCase = true)
        )
    }

    fun includesMatchTimestamp(matchTimeMillis: Long): Boolean {
        if (!isCurrentlyActive || matchTimeMillis <= 0L) return false
        val startMillis = DateTimeUtils.parseIsoUTC(effectiveStartDate)
        val endMillis = DateTimeUtils.parseIsoUTC(effectiveEndDate)
        if (startMillis > 0L && matchTimeMillis < startMillis) return false
        if (endMillis > 0L && matchTimeMillis > endMillis) return false
        return true
    }
}

@Serializable
data class PlayerRankedProfileDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("career_rp") val careerRp: Int = 0,
    @SerialName("seasonal_rp") val seasonalRp: Int = 0,
    @SerialName("season_id") val seasonId: String? = null,
    @SerialName("current_rank") val currentRank: String? = null,
    @SerialName("current_division") val currentDivision: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @kotlinx.serialization.Transient val ign: String = "",
    @kotlinx.serialization.Transient val careerRank: String = "Bronze",
    @kotlinx.serialization.Transient val careerDivision: String = "III",
    @kotlinx.serialization.Transient val peakCareerRank: String = "Bronze III",
    @kotlinx.serialization.Transient val seasonalRank: String = "Unranked",
    @kotlinx.serialization.Transient val seasonalDivision: String = "",
    @kotlinx.serialization.Transient val peakSeasonalRank: String = "Unranked",
    @kotlinx.serialization.Transient val verifiedMatchesCompleted: Int = 0,
    @kotlinx.serialization.Transient val verifiedTournamentsCompleted: Int = 0,
    @kotlinx.serialization.Transient val verifiedWins: Int = 0,
    @kotlinx.serialization.Transient val verifiedTopPlacements: Int = 0,
    @kotlinx.serialization.Transient val verifiedKills: Int = 0,
    @kotlinx.serialization.Transient val equippedTitle: String = "Competitor",
    @kotlinx.serialization.Transient val equippedBadges: List<String> = emptyList(),
    @kotlinx.serialization.Transient val earnedBadges: List<String> = emptyList(),
    @kotlinx.serialization.Transient val featuredBadges: List<String> = emptyList(),
    // Computed UI progression fields (RP-exclusive)
    @kotlinx.serialization.Transient val nextTierLabel: String = "Bronze II",
    @kotlinx.serialization.Transient val rpRequiredForNext: Int = 25,
    @kotlinx.serialization.Transient val currentTierFloorRp: Int = 0,
    @kotlinx.serialization.Transient val matchesRequiredForNext: Int = 0,
    @kotlinx.serialization.Transient val progressFraction: Float = 0f,
    @kotlinx.serialization.Transient val isAuthoritative: Boolean = true
) {
    val isUnranked: Boolean
        get() = !isAuthoritative ||
            effectiveRankName.equals("Unranked", ignoreCase = true) ||
            effectiveRankName.isBlank()

    val effectiveRankName: String
        get() = currentRank?.trim()?.takeIf { it.isNotBlank() } ?: careerRank

    val effectiveCareerRankName: String
        get() = if (isUnranked) "Unranked" else effectiveRankName

    val effectiveDivision: String
        get() {
            if (isUnranked) return ""
            val tier = RevoraRankTier.fromName(effectiveRankName)
            if (!tier.hasDivisions) return ""
            return currentDivision?.trim()?.takeIf { it.isNotBlank() } ?: careerDivision
        }

    val effectiveCareerDivision: String
        get() = effectiveDivision

    val seasonalTier: String
        get() = seasonalRank

    val effectiveUpdatedAt: String
        get() = updatedAt?.trim().orEmpty()

    val careerTierEnum: RevoraRankTier
        get() = RevoraRankTier.fromName(effectiveRankName)

    val seasonalTierEnum: RevoraRankTier
        get() = RevoraRankTier.fromName(seasonalRank)

    val formattedCareerRank: String
        get() = when {
            isUnranked -> "Unranked"
            careerTierEnum.hasDivisions && effectiveDivision.isNotBlank() -> "$effectiveRankName $effectiveDivision"
            else -> effectiveRankName
        }

    val formattedSeasonalRank: String
        get() = when {
            isUnranked || (seasonalRank.equals("Unranked", ignoreCase = true) && seasonalRp <= 0) -> "Unranked"
            seasonalTierEnum.hasDivisions && seasonalDivision.isNotBlank() -> "$seasonalRank $seasonalDivision"
            else -> seasonalRank
        }

    val allEarnedBadges: List<String>
        get() = (earnedBadges + equippedBadges).map { it.trim() }.filter { it.isNotBlank() }.distinct()

    /**
     * ISSUE 7 — Public Player Profile displays a maximum of 2 featured badges.
     */
    val effectiveFeaturedBadges: List<String>
        get() {
            val earnedSet = allEarnedBadges.toSet()
            val explicit = featuredBadges.map { it.trim() }.filter { it.isNotBlank() && (earnedSet.isEmpty() || it in earnedSet) }.distinct()
            return if (explicit.isNotEmpty()) {
                explicit.take(2)
            } else {
                allEarnedBadges.take(2)
            }
        }

    companion object {
        fun unranked(userId: String = ""): PlayerRankedProfileDto = PlayerRankedProfileDto(
            userId = userId.trim(),
            careerRp = 0,
            seasonalRp = 0,
            seasonId = null,
            currentRank = "Unranked",
            currentDivision = null,
            updatedAt = null,
            careerRank = "Unranked",
            careerDivision = "",
            peakCareerRank = "Unranked",
            seasonalRank = "Unranked",
            seasonalDivision = "",
            peakSeasonalRank = "Unranked",
            nextTierLabel = "Bronze III",
            rpRequiredForNext = 0,
            currentTierFloorRp = 0,
            matchesRequiredForNext = 0,
            progressFraction = 0f,
            isAuthoritative = false
        )

        /**
         * Builds a reconciled [PlayerRankedProfileDto] from `public_player_profile_data` columns on [com.example.data.remote.dto.UserDto].
         * Returns `null` if the user row has no synced ranked profile data or when `ranked_updated_at` is null,
         * so missing ranked profiles are never silently defaulted to Bronze.
         */
        fun fromPublicProfileData(
            userDto: com.example.data.remote.dto.UserDto,
            configs: List<RankTierConfigDto> = RevoraRankedEngine.DEFAULT_TIER_CONFIGS
        ): PlayerRankedProfileDto? {
            if (userDto.id.isBlank() || !userDto.hasRankedProfileData || userDto.rankedUpdatedAt.isNullOrBlank()) return null
            val safeCareerRp = (userDto.careerRp ?: 0).coerceAtLeast(0)
            val safeSeasonalRp = (userDto.seasonalRp ?: 0).coerceAtLeast(0)
            val resolvedCareerTier = RevoraRankedEngine.resolveTierForStats(safeCareerRp, 0, configs)
            val resolvedSeasonalTier = RevoraRankedEngine.resolveTierForStats(safeSeasonalRp, 0, configs)
            val rankName = userDto.currentRank?.trim()?.takeIf { it.isNotBlank() } ?: resolvedCareerTier.rankName
            if (rankName.equals("Unranked", ignoreCase = true)) return null
            val tierEnum = RevoraRankTier.fromName(rankName)
            val division = if (tierEnum.hasDivisions) {
                userDto.currentDivision?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (resolvedCareerTier.tierEnum == tierEnum) resolvedCareerTier.division else "III"
            } else {
                ""
            }
            val raw = PlayerRankedProfileDto(
                userId = userDto.id,
                careerRp = safeCareerRp,
                careerRank = rankName,
                careerDivision = division,
                peakCareerRank = if (tierEnum.hasDivisions && division.isNotBlank()) "$rankName $division" else rankName,
                seasonalRp = safeSeasonalRp,
                seasonalRank = if (safeSeasonalRp > 0) resolvedSeasonalTier.rankName else "Unranked",
                seasonalDivision = if (safeSeasonalRp > 0 && resolvedSeasonalTier.tierEnum.hasDivisions) resolvedSeasonalTier.division else "",
                peakSeasonalRank = if (safeSeasonalRp > 0) resolvedSeasonalTier.formattedLabel else "Unranked",
                currentRank = rankName,
                currentDivision = division.ifBlank { null },
                updatedAt = userDto.rankedUpdatedAt,
                isAuthoritative = true
            )
            return RevoraRankedEngine.reconcileProfileForRpThresholds(raw, configs)
        }
    }
}

@Serializable
data class RevoraBadgeDefinition(
    val code: String,
    val name: String,
    val category: String, // COMPETITIVE_RANK, SEASONAL_ACHIEVEMENT, TOURNAMENT_PODIUM, SPECIAL_MILESTONE, LIMITED_RARE
    val description: String,
    val rankTierKey: String = "BRONZE",
    val isRare: Boolean = false
)

@Serializable
data class PlayerRpLedgerEntryDto(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("season_id") val seasonId: String? = null,
    @SerialName("rp_delta") val rpDelta: Int = 0,
    @SerialName("rp_type") val rpType: String = "CAREER",
    @SerialName("source_type") val sourceType: String = "VERIFIED_MATCH",
    @SerialName("source_id") val sourceId: String = "",
    @SerialName("idempotency_key") val idempotencyKey: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @kotlinx.serialization.Transient val tournamentId: String = "",
    @kotlinx.serialization.Transient val careerRpAfter: Int = 0,
    @kotlinx.serialization.Transient val seasonalRpAfter: Int = 0,
    @kotlinx.serialization.Transient val rankBefore: String = "Unranked",
    @kotlinx.serialization.Transient val rankAfter: String = "Unranked",
    @kotlinx.serialization.Transient val reason: String = ""
) {
    val effectiveSourceType: String
        get() = sourceType.trim().ifBlank { "VERIFIED_MATCH" }

    val effectiveSourceId: String
        get() = sourceId.trim().ifBlank { tournamentId.trim() }

    val displayReason: String
        get() = reason.trim().ifBlank {
            val cleanSource = effectiveSourceType.replace("_", " ").lowercase()
                .replaceFirstChar { it.uppercase() }
            if (effectiveSourceId.isNotBlank()) "$cleanSource (${rpType.uppercase()})" else cleanSource
        }
}

@Serializable
data class PlayerSeasonHistoryDto(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("season_id") val seasonId: String = "",
    @SerialName("final_seasonal_rp") val finalSeasonalRp: Int = 0,
    @SerialName("final_rank") val finalRank: String = "Unranked",
    @SerialName("final_division") val finalDivision: String? = null,
    @SerialName("career_rp_at_close") val careerRpAtClose: Int = 0,
    @SerialName("finalized_at") val finalizedAt: String = "",
    @kotlinx.serialization.Transient val seasonNumber: Int = 1,
    @kotlinx.serialization.Transient val seasonName: String = "",
    @kotlinx.serialization.Transient val startDate: String = "",
    @kotlinx.serialization.Transient val endDate: String = "",
    @kotlinx.serialization.Transient val finalRp: Int = 0,
    @kotlinx.serialization.Transient val peakRank: String = "Unranked",
    @kotlinx.serialization.Transient val rankEmblem: String = "BRONZE",
    @kotlinx.serialization.Transient val isVerified: Boolean = true,
    @kotlinx.serialization.Transient val matchesPlayed: Int = 0,
    @kotlinx.serialization.Transient val wins: Int = 0,
    @kotlinx.serialization.Transient val kills: Int = 0,
    @kotlinx.serialization.Transient val recordedAt: String = ""
) {
    val effectiveFinalRp: Int
        get() = if (finalSeasonalRp != 0) finalSeasonalRp else finalRp

    val effectiveRecordedAt: String
        get() = finalizedAt.trim().ifBlank { recordedAt.trim() }

    val formattedFinalRank: String
        get() {
            if (finalRank.equals("Unranked", ignoreCase = true) || finalRank.isBlank()) return "Unranked"
            val tier = RevoraRankTier.fromName(finalRank)
            val div = finalDivision?.trim().orEmpty()
            return if (tier.hasDivisions && div.isNotBlank() && !finalRank.endsWith(div)) {
                "$finalRank $div"
            } else {
                finalRank
            }
        }
}

@Serializable
data class MissionDto(
    @SerialName("id") val id: String = "",
    @SerialName("code") val code: String = "",
    @SerialName("version") val version: Int = 1,
    @SerialName("title") val title: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("category") val category: String = "DAILY", // DAILY, WEEKLY, RANK, SEASONAL
    @SerialName("metric_type") val metricType: String = "VERIFIED_MATCHES",
    @SerialName("target_value") val targetValue: Int = 1,
    @SerialName("min_rank_tier") val minRankTier: String = "Bronze",
    @SerialName("max_rank_tier") val maxRankTier: String = "Legend",
    @SerialName("reward_rp") val rewardRp: Int = 0,
    @SerialName("reward_title") val rewardTitle: String = "",
    @SerialName("reward_badge_code") val rewardBadgeCode: String = "",
    @SerialName("reward_badge_image_url") val rewardBadgeImageUrl: String = "",
    @SerialName("status") val status: String = "PUBLISHED", // DRAFT, SCHEDULED, PUBLISHED, PAUSED, ARCHIVED
    @SerialName("publish_at") val publishAt: String = "",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("season_id") val seasonId: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class PlayerMissionProgressDto(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("mission_id") val missionId: String = "",
    @SerialName("mission_version") val missionVersion: Int = 1,
    @SerialName("period_key") val periodKey: String = "CAREER",
    @SerialName("current_value") val currentValue: Int = 0,
    @SerialName("target_value_snapshot") val targetValueSnapshot: Int = 1,
    @SerialName("reward_rp_snapshot") val rewardRpSnapshot: Int = 0,
    @SerialName("reward_title_snapshot") val rewardTitleSnapshot: String = "",
    @SerialName("reward_badge_snapshot") val rewardBadgeSnapshot: String = "",
    @SerialName("status") val status: String = "IN_PROGRESS", // AVAILABLE, IN_PROGRESS, COMPLETED, CLAIMED, EXPIRED
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("claimed_at") val claimedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
) {
    val isClaimable: Boolean
        get() = !isClaimed &&
            !status.equals("EXPIRED", ignoreCase = true) &&
            (status.equals("COMPLETED", ignoreCase = true) ||
                currentValue >= targetValueSnapshot.coerceAtLeast(1))

    val isClaimed: Boolean
        get() = status.equals("CLAIMED", ignoreCase = true) || !claimedAt.isNullOrBlank()

    val isExpired: Boolean
        get() = status.equals("EXPIRED", ignoreCase = true)

    val progressFraction: Float
        get() = (currentValue.toFloat() / targetValueSnapshot.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

@Serializable
data class MissionClaimRpcResponse(
    @SerialName("success") val success: Boolean = false,
    @SerialName("already_claimed") val alreadyClaimed: Boolean = false,
    @SerialName("reward_rp") val rewardRp: Int = 0,
    @SerialName("mission_id") val missionId: String = "",
    @SerialName("period_key") val periodKey: String = "",
    @SerialName("progress_id") val progressId: String? = null,
    @SerialName("message") val message: String = "",
    @SerialName("status") val status: String = ""
)

@Serializable
data class MissionProgressRefreshRpcResponse(
    @SerialName("success") val success: Boolean = true,
    @SerialName("user_id") val userId: String = "",
    @SerialName("season_id") val seasonId: String? = null,
    @SerialName("evaluated_count") val evaluatedCount: Int = 0,
    @SerialName("refreshed_count") val refreshedCount: Int = 0,
    @SerialName("completed_count") val completedCount: Int = 0,
    @SerialName("message") val message: String = "",
    @SerialName("status") val status: String = ""
)

@Serializable
data class SeasonTransitionRpcResponse(
    @SerialName("success") val success: Boolean = false,
    @SerialName("already_active") val alreadyActive: Boolean = false,
    @SerialName("previous_season_id") val previousSeasonId: String? = null,
    @SerialName("season_id") val seasonId: String = "",
    @SerialName("archived_players") val archivedPlayers: Int = 0,
    @SerialName("reset_players") val resetPlayers: Int = 0,
    @SerialName("career_rp_preserved") val careerRpPreserved: Boolean = true,
    @SerialName("message") val message: String = "",
    @SerialName("status") val status: String = ""
)

@Serializable
data class UserPresenceDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("status") val status: String = "OFFLINE",
    @SerialName("last_heartbeat_at") val lastHeartbeatAt: String = ""
) {
    fun isCurrentlyOnline(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!status.equals("ONLINE", ignoreCase = true)) return false
        val hbMillis = DateTimeUtils.parseIsoUTC(lastHeartbeatAt)
        if (hbMillis <= 0L) return false
        // Heartbeat expires after 90 seconds of inactivity / disconnect
        return (nowMillis - hbMillis) <= 90_000L
    }
}

/**
 * Server-compatible Ranked & Mission Calculation Engine.
 *
 * Enforces:
 * 1. Only legitimate completed matches count (status == "COMPLETED" AND verified result row exists).
 *    Registrations alone, cancelled tournaments, no-shows, or duplicate result rows never award RP.
 * 2. Permanent player UID (`users.id`) is the sole identity for ranked profiles and ledger entries.
 * 3. Thresholds are resolved from `rank_tier_configs` (falling back to `DEFAULT_TIER_CONFIGS` only when offline).
 * 4. Career rank and Seasonal rank tracked independently so season transitions never erase career rank,
 *    and historical tournament results outside the active season window are never counted in `seasonal_rp`.
 * 5. Mission progress updated automatically from verified stats, with revision-safe snapshots and
 *    idempotent one-time reward claims.
 */
object RevoraRankedEngine {

    val DEFAULT_TIER_CONFIGS: List<RankTierConfigDto> = listOf(
        // 1. Bronze: Extremely easy (0 - 99 RP)
        RankTierConfigDto("BRONZE_III", "Bronze", "III", 1, 0, 0, 100, 60, 30, 10, 100, false, 0),
        RankTierConfigDto("BRONZE_II", "Bronze", "II", 2, 25, 0, 100, 60, 30, 10, 100, false, 0),
        RankTierConfigDto("BRONZE_I", "Bronze", "I", 3, 50, 0, 100, 60, 30, 10, 100, false, 0),
        // 2. Silver: Extremely easy (100 - 249 RP)
        RankTierConfigDto("SILVER_III", "Silver", "III", 4, 100, 0, 100, 60, 30, 10, 100, false, 0),
        RankTierConfigDto("SILVER_II", "Silver", "II", 5, 150, 0, 100, 60, 30, 10, 100, false, 0),
        RankTierConfigDto("SILVER_I", "Silver", "I", 6, 200, 0, 100, 60, 30, 10, 100, false, 0),
        // 3. Gold: Very easy (250 - 549 RP)
        RankTierConfigDto("GOLD_III", "Gold", "III", 7, 250, 0, 50, 65, 30, 10, 100, false, 0),
        RankTierConfigDto("GOLD_II", "Gold", "II", 8, 350, 0, 50, 65, 30, 10, 100, false, 0),
        RankTierConfigDto("GOLD_I", "Gold", "I", 9, 450, 0, 50, 65, 30, 10, 100, false, 0),
        // 4. Platinum: Easy (550 - 949 RP)
        RankTierConfigDto("PLATINUM_III", "Platinum", "III", 10, 550, 0, 45, 70, 35, 10, 100, false, 0),
        RankTierConfigDto("PLATINUM_II", "Platinum", "II", 11, 680, 0, 45, 70, 35, 10, 100, false, 0),
        RankTierConfigDto("PLATINUM_I", "Platinum", "I", 12, 810, 0, 45, 70, 35, 10, 100, false, 0),
        // 5. Diamond: Easy with consistent participation (950 - 1449 RP)
        RankTierConfigDto("DIAMOND_III", "Diamond", "III", 13, 950, 0, 35, 75, 35, 12, 120, true, 5),
        RankTierConfigDto("DIAMOND_II", "Diamond", "II", 14, 1100, 0, 35, 75, 35, 12, 120, true, 5),
        RankTierConfigDto("DIAMOND_I", "Diamond", "I", 15, 1250, 0, 35, 75, 35, 12, 120, true, 5),
        // 6. Master: Achievable without excessive grinding (1450 - 1999 RP)
        RankTierConfigDto("MASTER", "Master", "I", 16, 1450, 0, 30, 85, 40, 14, 140, true, 10),
        // 7. Legend: Moderate effort while remaining rewarding (2000+ RP)
        RankTierConfigDto("LEGEND", "Legend", "I", 17, 2000, 0, 25, 100, 45, 15, 150, true, 15)
    )

    val DEFAULT_MISSIONS: List<MissionDto> = listOf(
        MissionDto(
            id = "mission_daily_login_earn",
            code = "DAILY_LOGIN_EARN",
            version = 1,
            title = "Daily Login & Earn",
            description = "Log in or open Revora today to claim your daily RP reward.",
            category = "DAILY",
            metricType = "DAILY_LOGIN",
            targetValue = 1,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 15,
            rewardTitle = "",
            rewardBadgeCode = "",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_daily_warmup",
            code = "DAILY_PLAY_1_MATCH",
            version = 1,
            title = "Daily Warmup",
            description = "Complete 1 verified tournament match today.",
            category = "DAILY",
            metricType = "VERIFIED_MATCHES",
            targetValue = 1,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 25,
            rewardTitle = "Active Contender",
            rewardBadgeCode = "BADGE_DAILY_WARMUP",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_daily_kills",
            code = "DAILY_SCORE_3_KILLS",
            version = 1,
            title = "Sharp Shooter",
            description = "Secure 3 verified eliminations across completed matches.",
            category = "DAILY",
            metricType = "VERIFIED_KILLS",
            targetValue = 3,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 30,
            rewardTitle = "Marksman",
            rewardBadgeCode = "BADGE_SHARP_SHOOTER",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_weekly_5_matches",
            code = "WEEKLY_PLAY_5_MATCHES",
            version = 1,
            title = "Weekly Competitor",
            description = "Complete 5 verified tournament matches this week.",
            category = "WEEKLY",
            metricType = "VERIFIED_MATCHES",
            targetValue = 5,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 80,
            rewardTitle = "Arena Regular",
            rewardBadgeCode = "BADGE_WEEKLY_5",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_weekly_top_10",
            code = "WEEKLY_TOP_10_FINISH",
            version = 1,
            title = "Top Contender",
            description = "Achieve 3 Top-10 placements in verified tournaments.",
            category = "WEEKLY",
            metricType = "TOP_10_PLACEMENTS",
            targetValue = 3,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 90,
            rewardTitle = "Top Finisher",
            rewardBadgeCode = "BADGE_TOP_10",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_rank_bronze_silver",
            code = "RANK_BRONZE_TO_SILVER",
            version = 1,
            title = "Silver Promotion Trial",
            description = "Complete 1 genuinely played, verified match to unlock Silver rank.",
            category = "RANK",
            metricType = "VERIFIED_MATCHES",
            targetValue = 1,
            minRankTier = "Bronze",
            maxRankTier = "Bronze",
            rewardRp = 0,
            rewardTitle = "Silver Vanguard",
            rewardBadgeCode = "BADGE_SILVER_ASCENT",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_rank_silver_gold",
            code = "RANK_SILVER_TO_GOLD",
            version = 1,
            title = "Gold Promotion Trial",
            description = "Complete 2 additional verified matches (3 total) to advance from Silver to Gold.",
            category = "RANK",
            metricType = "VERIFIED_MATCHES",
            targetValue = 3,
            minRankTier = "Bronze",
            maxRankTier = "Silver",
            rewardRp = 0,
            rewardTitle = "Gold Striker",
            rewardBadgeCode = "BADGE_GOLD_ASCENT",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_rank_gold_platinum",
            code = "RANK_GOLD_TO_PLATINUM",
            version = 1,
            title = "Platinum Mastery",
            description = "Reach 550 RP to ascend to Platinum.",
            category = "RANK",
            metricType = "REACH_RANK_RP",
            targetValue = 550,
            minRankTier = "Silver",
            maxRankTier = "Gold",
            rewardRp = 0,
            rewardTitle = "Platinum Tactician",
            rewardBadgeCode = "BADGE_PLATINUM_ASCENT",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_rank_platinum_diamond",
            code = "RANK_PLATINUM_TO_DIAMOND",
            version = 1,
            title = "Diamond Precision",
            description = "Secure 15 verified eliminations across completed tournaments.",
            category = "RANK",
            metricType = "VERIFIED_KILLS",
            targetValue = 15,
            minRankTier = "Gold",
            maxRankTier = "Diamond",
            rewardRp = 0,
            rewardTitle = "Diamond Executioner",
            rewardBadgeCode = "BADGE_DIAMOND_ASCENT",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_seasonal_10_matches",
            code = "SEASONAL_10_MATCHES",
            version = 1,
            title = "Genesis Season Veteran",
            description = "Complete 10 verified matches during Season 1: Genesis Ascent.",
            category = "SEASONAL",
            metricType = "VERIFIED_MATCHES",
            targetValue = 10,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 0,
            rewardTitle = "Genesis Veteran",
            rewardBadgeCode = "BADGE_S1_VETERAN",
            status = "PUBLISHED"
        ),
        MissionDto(
            id = "mission_seasonal_win",
            code = "SEASONAL_CHAMPION_WIN",
            version = 1,
            title = "Arena Victor",
            description = "Win #1 place in any verified tournament during the active season.",
            category = "SEASONAL",
            metricType = "WINS",
            targetValue = 1,
            minRankTier = "Bronze",
            maxRankTier = "Legend",
            rewardRp = 0,
            rewardTitle = "Grand Champion",
            rewardBadgeCode = "BADGE_S1_VICTOR",
            status = "PUBLISHED"
        )
    )

    private fun normalizeAndSortTierConfigs(configs: List<RankTierConfigDto>): List<RankTierConfigDto> {
        val base = configs.ifEmpty { DEFAULT_TIER_CONFIGS }
        val defaultsByRankDiv = DEFAULT_TIER_CONFIGS.associateBy {
            val divKey = if (it.tierEnum.hasDivisions) it.division.trim().uppercase() else ""
            "${it.tierEnum.name}_$divKey"
        }
        return base.map { cfg ->
            val divKey = if (cfg.tierEnum.hasDivisions) cfg.division.trim().uppercase() else ""
            val fallback = defaultsByRankDiv["${cfg.tierEnum.name}_$divKey"]
            if (fallback != null && cfg.displayOrder != null) {
                cfg.copy(
                    tierKey = cfg.effectiveTierKey,
                    sortOrder = cfg.effectiveSortOrder,
                    participationRpBonus = fallback.participationRpBonus,
                    winRpBonus = fallback.winRpBonus,
                    top10RpBonus = fallback.top10RpBonus,
                    perKillRpBonus = fallback.perKillRpBonus,
                    maxKillRpCap = fallback.maxKillRpCap,
                    allowDemotion = fallback.allowDemotion,
                    demotionLossRp = fallback.demotionLossRp
                )
            } else {
                cfg.copy(
                    tierKey = cfg.effectiveTierKey,
                    sortOrder = cfg.effectiveSortOrder
                )
            }
        }.sortedWith(compareBy<RankTierConfigDto> { it.effectiveSortOrder }.thenBy { it.minRp })
    }

    /**
     * Resolves the highest eligible [RankTierConfigDto] for a given [rp] using `rank_tier_configs` exclusively.
     */
    fun resolveTierForStats(
        rp: Int,
        verifiedMatchesCompleted: Int = 0,
        configs: List<RankTierConfigDto> = DEFAULT_TIER_CONFIGS
    ): RankTierConfigDto {
        val sorted = normalizeAndSortTierConfigs(configs)
        var matched = sorted.first()
        for (tier in sorted) {
            if (rp >= tier.minRp) {
                matched = tier
            } else {
                break
            }
        }
        return matched
    }

    /**
     * Reconciles an existing [PlayerRankedProfileDto] against the active `rank_tier_configs` RP thresholds
     * while preserving server-authoritative rank/division when present and never converting an Unranked profile into Bronze.
     */
    fun reconcileProfileForRpThresholds(
        profile: PlayerRankedProfileDto,
        configs: List<RankTierConfigDto> = DEFAULT_TIER_CONFIGS
    ): PlayerRankedProfileDto {
        if (profile.isUnranked) {
            return PlayerRankedProfileDto.unranked(profile.userId)
        }
        val sorted = normalizeAndSortTierConfigs(configs)
        val safeCareerRp = profile.careerRp.coerceAtLeast(0)
        val safeSeasonalRp = profile.seasonalRp.coerceAtLeast(0)
        val rpMatchedCareerTier = resolveTierForStats(safeCareerRp, profile.verifiedMatchesCompleted, sorted)
        val rpMatchedSeasonalTier = resolveTierForStats(safeSeasonalRp, profile.verifiedMatchesCompleted, sorted)

        val remoteRank = profile.currentRank?.trim()?.takeIf { it.isNotBlank() && !it.equals("Unranked", ignoreCase = true) }
        val authoritativeRankName = remoteRank ?: rpMatchedCareerTier.rankName
        val authoritativeTierEnum = RevoraRankTier.fromName(authoritativeRankName)
        val authoritativeDivision = if (!authoritativeTierEnum.hasDivisions) {
            ""
        } else {
            profile.currentDivision?.trim()?.takeIf { it.isNotBlank() }
                ?: if (remoteRank == null || authoritativeTierEnum == rpMatchedCareerTier.tierEnum) {
                    rpMatchedCareerTier.division
                } else {
                    profile.careerDivision.trim().ifBlank { "III" }
                }
        }
        val activeCareerTierConfig = sorted.firstOrNull {
            it.tierEnum == authoritativeTierEnum &&
                (!authoritativeTierEnum.hasDivisions || it.division.equals(authoritativeDivision, ignoreCase = true))
        } ?: rpMatchedCareerTier

        val nextTier = sorted.firstOrNull { it.effectiveSortOrder > activeCareerTierConfig.effectiveSortOrder }
        val rpSpan = if (nextTier != null) (nextTier.minRp - activeCareerTierConfig.minRp).coerceAtLeast(1) else 1
        val rpProgress = if (nextTier != null) {
            ((safeCareerRp - activeCareerTierConfig.minRp).toFloat() / rpSpan.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val currentFormattedCareer = if (authoritativeTierEnum.hasDivisions && authoritativeDivision.isNotBlank()) {
            "$authoritativeRankName $authoritativeDivision"
        } else {
            authoritativeRankName
        }
        val peakCareer = selectHigherRankLabel(
            profile.peakCareerRank.takeIf { !it.equals("Unranked", ignoreCase = true) } ?: currentFormattedCareer,
            currentFormattedCareer,
            sorted
        )
        val hasSeasonalActivity = safeSeasonalRp > 0 || !profile.seasonId.isNullOrBlank()
        val resolvedSeasonalRank = if (hasSeasonalActivity) rpMatchedSeasonalTier.rankName else "Unranked"
        val resolvedSeasonalDivision = if (hasSeasonalActivity && rpMatchedSeasonalTier.tierEnum.hasDivisions) rpMatchedSeasonalTier.division else ""
        val peakSeasonal = if (hasSeasonalActivity) {
            selectHigherRankLabel(
                profile.peakSeasonalRank.takeIf { !it.equals("Unranked", ignoreCase = true) } ?: rpMatchedSeasonalTier.formattedLabel,
                rpMatchedSeasonalTier.formattedLabel,
                sorted
            )
        } else {
            "Unranked"
        }
        return profile.copy(
            careerRp = safeCareerRp,
            careerRank = authoritativeRankName,
            careerDivision = authoritativeDivision,
            peakCareerRank = peakCareer,
            seasonalRp = safeSeasonalRp,
            seasonalRank = resolvedSeasonalRank,
            seasonalDivision = resolvedSeasonalDivision,
            peakSeasonalRank = peakSeasonal,
            currentRank = authoritativeRankName,
            currentDivision = authoritativeDivision.ifBlank { null },
            nextTierLabel = nextTier?.formattedLabel ?: "Max Rank (Legend)",
            rpRequiredForNext = nextTier?.minRp ?: safeCareerRp,
            currentTierFloorRp = activeCareerTierConfig.minRp,
            matchesRequiredForNext = 0,
            progressFraction = rpProgress,
            isAuthoritative = true
        )
    }

    /**
     * Computes RP earned from a single verified completed match result.
     */
    fun calculateVerifiedMatchRpDelta(
        currentTier: RankTierConfigDto,
        placementRank: Int,
        verifiedKills: Int
    ): Int {
        val safeKills = verifiedKills.coerceAtLeast(0)
        val killBonus = (safeKills * currentTier.perKillRpBonus).coerceAtMost(currentTier.maxKillRpCap)
        val placementBonus = when {
            placementRank == 1 -> currentTier.winRpBonus
            placementRank in 2..3 -> (currentTier.winRpBonus * 0.65).toInt()
            placementRank in 4..10 -> currentTier.top10RpBonus
            else -> 0
        }
        val baseParticipation = currentTier.participationRpBonus
        val rawDelta = baseParticipation + placementBonus + killBonus

        return if (!currentTier.allowDemotion || currentTier.tierEnum in listOf(
                RevoraRankTier.BRONZE,
                RevoraRankTier.SILVER,
                RevoraRankTier.GOLD,
                RevoraRankTier.PLATINUM
            )
        ) {
            rawDelta.coerceAtLeast(baseParticipation.coerceAtLeast(15))
        } else {
            // Higher ranks (Diamond+): poor placement with 0 kills may apply mild demotion penalty if configured
            if (placementRank > 16 && safeKills == 0 && currentTier.demotionLossRp > 0) {
                -currentTier.demotionLossRp
            } else {
                rawDelta
            }
        }
    }

    val DEFAULT_BADGE_CATALOG: List<RevoraBadgeDefinition> = listOf(
        // 1. Competitive Rank Badges
        RevoraBadgeDefinition("BADGE_RANK_BRONZE", "Bronze Competitor", "COMPETITIVE_RANK", "Verified entry into Revora Ranked Ladder.", "BRONZE"),
        RevoraBadgeDefinition("BADGE_SILVER_ASCENT", "Silver Vanguard", "COMPETITIVE_RANK", "Earned by ascending to Silver Rank in verified matches.", "SILVER"),
        RevoraBadgeDefinition("BADGE_GOLD_ASCENT", "Gold Striker", "COMPETITIVE_RANK", "Earned by ascending to Gold Rank in verified matches.", "GOLD"),
        RevoraBadgeDefinition("BADGE_PLATINUM_ASCENT", "Platinum Tactician", "COMPETITIVE_RANK", "Earned by ascending to Platinum Rank.", "PLATINUM"),
        RevoraBadgeDefinition("BADGE_DIAMOND_ASCENT", "Diamond Executioner", "COMPETITIVE_RANK", "Earned by ascending to Diamond Rank.", "DIAMOND"),
        RevoraBadgeDefinition("BADGE_MASTER_ASCENT", "Master Commander", "COMPETITIVE_RANK", "Earned by ascending to Master Rank.", "MASTER", isRare = true),
        RevoraBadgeDefinition("BADGE_LEGEND_ASCENT", "Apex Legend", "COMPETITIVE_RANK", "Reached the pinnacle Legend Rank of Revora.", "LEGEND", isRare = true),
        // 2. Seasonal Achievement Badges
        RevoraBadgeDefinition("BADGE_S1_VETERAN", "Season 1 Veteran", "SEASONAL_ACHIEVEMENT", "Completed 10+ verified matches during Season 1: Genesis Ascent.", "GOLD"),
        RevoraBadgeDefinition("BADGE_S1_VICTOR", "Season 1 Champion", "SEASONAL_ACHIEVEMENT", "Won #1 in a verified tournament during Season 1.", "MASTER", isRare = true),
        // 3. Tournament Winner & Runner-Up Badges
        RevoraBadgeDefinition("BADGE_TOURNAMENT_WINNER", "Tournament Winner", "TOURNAMENT_PODIUM", "Secured #1st Place Booyah in a verified Revora tournament.", "LEGEND", isRare = true),
        RevoraBadgeDefinition("BADGE_TOURNAMENT_RUNNER_UP", "Tournament Runner-Up", "TOURNAMENT_PODIUM", "Finished #2nd or #3rd Podium in a verified Revora tournament.", "DIAMOND"),
        // 4. Special Milestone Badges
        RevoraBadgeDefinition("BADGE_FIRST_VERIFIED_MATCH", "First Drop Verified", "SPECIAL_MILESTONE", "Completed your first verified tournament match on Revora.", "SILVER"),
        RevoraBadgeDefinition("BADGE_15_ELIMINATIONS", "Sharpshooter XV", "SPECIAL_MILESTONE", "Accumulated 15+ verified eliminations across completed matches.", "PLATINUM"),
        RevoraBadgeDefinition("BADGE_25_MATCHES", "Arena Ironman", "SPECIAL_MILESTONE", "Completed 25+ verified tournament matches.", "DIAMOND"),
        // 5. Limited-Season / Rare Badges
        RevoraBadgeDefinition("BADGE_GENESIS_FOUNDER", "Genesis Founder", "LIMITED_RARE", "Limited-edition badge for verified Season 1 competitors.", "MASTER", isRare = true),
        RevoraBadgeDefinition("BADGE_CHAMPIONSHIP_FINALIST", "Grand Finals Contender", "LIMITED_RARE", "Competed in a verified multi-stage Championship event.", "LEGEND", isRare = true)
    )

    fun getBadgeDefinition(code: String): RevoraBadgeDefinition {
        val clean = code.trim().uppercase()
        return DEFAULT_BADGE_CATALOG.firstOrNull { it.code.equals(clean, ignoreCase = true) }
            ?: RevoraBadgeDefinition(
                code = clean,
                name = clean.removePrefix("BADGE_").replace("_", " "),
                category = "SPECIAL_MILESTONE",
                description = "Verified Revora Competitive Achievement Badge.",
                rankTierKey = "GOLD"
            )
    }

    fun evaluateVerifiedEarnedBadges(
        careerTier: RevoraRankTier,
        verifiedMatches: Int,
        verifiedWins: Int,
        verifiedRunnerUps: Int,
        verifiedKills: Int,
        priorBadges: List<String> = emptyList()
    ): List<String> {
        val earned = mutableSetOf<String>()
        earned.addAll(priorBadges.map { it.trim() }.filter { it.isNotBlank() })
        earned.add("BADGE_RANK_BRONZE")
        if (verifiedMatches >= 1) {
            earned.add("BADGE_FIRST_VERIFIED_MATCH")
            earned.add("BADGE_GENESIS_FOUNDER")
        }
        if (careerTier.orderIndex >= RevoraRankTier.SILVER.orderIndex) earned.add("BADGE_SILVER_ASCENT")
        if (careerTier.orderIndex >= RevoraRankTier.GOLD.orderIndex) earned.add("BADGE_GOLD_ASCENT")
        if (careerTier.orderIndex >= RevoraRankTier.PLATINUM.orderIndex) earned.add("BADGE_PLATINUM_ASCENT")
        if (careerTier.orderIndex >= RevoraRankTier.DIAMOND.orderIndex) earned.add("BADGE_DIAMOND_ASCENT")
        if (careerTier.orderIndex >= RevoraRankTier.MASTER.orderIndex) earned.add("BADGE_MASTER_ASCENT")
        if (careerTier.orderIndex >= RevoraRankTier.LEGEND.orderIndex) earned.add("BADGE_LEGEND_ASCENT")
        if (verifiedMatches >= 10) earned.add("BADGE_S1_VETERAN")
        if (verifiedMatches >= 25) earned.add("BADGE_25_MATCHES")
        if (verifiedKills >= 15) earned.add("BADGE_15_ELIMINATIONS")
        if (verifiedWins >= 1) {
            earned.add("BADGE_TOURNAMENT_WINNER")
            earned.add("BADGE_S1_VICTOR")
        }
        if (verifiedRunnerUps >= 1) {
            earned.add("BADGE_TOURNAMENT_RUNNER_UP")
        }
        return earned.toList()
    }

    /**
     * Evaluates a player's verified completed matches from real [TournamentEntity],
     * [RegistrationEntity], and [TournamentResultEntity] records.
     *
     * Strictly enforces:
     * - Registrations where the tournament is NOT COMPLETED are excluded.
     * - Cancelled tournaments (`status == "CANCELLED"`) are excluded.
     * - Unverified results (`verificationStatus != "VERIFIED"`) are excluded.
     * - Registrations without a verified result row (no-shows) are excluded.
     * - Duplicate result rows for the same `(tournamentId, userId)` are deduplicated.
     * - Season separation: historical tournament results outside [activeSeason]'s time window
     *   count toward Career RP only and never toward Seasonal RP.
     */
    fun computeAuthoritativeRankedState(
        user: UserEntity,
        tournaments: List<TournamentEntity>,
        registrations: List<RegistrationEntity>,
        results: List<TournamentResultEntity>,
        tierConfigs: List<RankTierConfigDto> = DEFAULT_TIER_CONFIGS,
        activeSeason: RankedSeasonDto = RankedSeasonDto(),
        priorCareerRpFloor: Int = 0,
        priorSeasonalRpFloor: Int = 0,
        additiveBonusRp: Int = 0,
        priorPeakCareerRank: String = "Bronze III",
        equippedTitle: String = "Competitor",
        equippedBadges: List<String> = emptyList(),
        priorFeaturedBadges: List<String> = emptyList(),
        strictUidIdentity: Boolean = false
    ): Pair<PlayerRankedProfileDto, List<PlayerRpLedgerEntryDto>> {
        val completedTournamentMap = tournaments
            .filter { it.status.equals("COMPLETED", ignoreCase = true) }
            .associateBy { it.id }

        val validCancelledTournamentIds = tournaments
            .filter { it.status.equals("CANCELLED", ignoreCase = true) }
            .map { it.id }
            .toSet()

        val userIgnClean = user.freeFireIgn.trim()
        val userNameClean = user.fullName.trim()
        val userTeamClean = user.teamName.trim()

        // Match verified result rows belonging to this player in COMPLETED (non-cancelled) tournaments
        val verifiedPlayerResults = results
            .filter { res ->
                res.tournamentId !in validCancelledTournamentIds &&
                    completedTournamentMap.containsKey(res.tournamentId) &&
                    res.verificationStatus.equals("VERIFIED", ignoreCase = true) &&
                    matchesPlayerResult(
                        res = res,
                        userId = user.id,
                        userIgn = userIgnClean,
                        userFullName = userNameClean,
                        userTeamName = userTeamClean,
                        registrations = registrations,
                        strictUidIdentity = strictUidIdentity
                    )
            }
            // Deduplicate by tournamentId so duplicate result submissions never grant double RP
            .distinctBy { it.tournamentId }
            .sortedBy { completedTournamentMap[it.tournamentId]?.matchTimeMillis ?: 0L }

        val sortedConfigs = normalizeAndSortTierConfigs(tierConfigs)
        val safeBonus = additiveBonusRp.coerceAtLeast(0)
        var computedCareerRpFromMatches = 0
        var computedSeasonalRpFromMatches = 0
        var verifiedMatchesCount = 0
        var verifiedWins = 0
        var verifiedRunnerUps = 0
        var verifiedTop10 = 0
        var verifiedKills = 0
        val ledger = mutableListOf<PlayerRpLedgerEntryDto>()

        for (res in verifiedPlayerResults) {
            val tour = completedTournamentMap[res.tournamentId] ?: continue
            val isInActiveSeason = activeSeason.includesMatchTimestamp(tour.matchTimeMillis)
            val idempotencyKey = "verified_match_${user.id}_${res.tournamentId}"
            val currentBaseCareerRp = maxOf(priorCareerRpFloor.coerceAtLeast(0), computedCareerRpFromMatches + safeBonus)
            val tierBefore = resolveTierForStats(currentBaseCareerRp, verifiedMatchesCount, sortedConfigs)
            val rpDelta = calculateVerifiedMatchRpDelta(
                currentTier = tierBefore,
                placementRank = res.rank,
                verifiedKills = res.kills
            )

            verifiedMatchesCount += 1
            if (res.rank == 1) verifiedWins += 1
            if (res.rank in 2..3) verifiedRunnerUps += 1
            if (res.rank in 1..10) verifiedTop10 += 1
            verifiedKills += res.kills.coerceAtLeast(0)

            computedCareerRpFromMatches = (computedCareerRpFromMatches + rpDelta).coerceAtLeast(0)
            if (isInActiveSeason) {
                computedSeasonalRpFromMatches = (computedSeasonalRpFromMatches + rpDelta).coerceAtLeast(0)
            }

            val effectiveCareerNow = maxOf(priorCareerRpFloor.coerceAtLeast(0), computedCareerRpFromMatches + safeBonus)
            val effectiveSeasonalNow = if (isInActiveSeason) {
                maxOf(priorSeasonalRpFloor.coerceAtLeast(0), computedSeasonalRpFromMatches + safeBonus)
            } else {
                computedSeasonalRpFromMatches
            }
            val tierAfter = resolveTierForStats(effectiveCareerNow, verifiedMatchesCount, sortedConfigs)
            ledger.add(
                PlayerRpLedgerEntryDto(
                    id = "rp_${res.tournamentId}_${user.id.take(6)}",
                    userId = user.id,
                    seasonId = if (isInActiveSeason) activeSeason.id.ifBlank { null } else null,
                    tournamentId = res.tournamentId,
                    rpDelta = rpDelta,
                    rpType = if (isInActiveSeason) "SEASONAL" else "CAREER",
                    careerRpAfter = effectiveCareerNow,
                    seasonalRpAfter = effectiveSeasonalNow,
                    rankBefore = tierBefore.formattedLabel,
                    rankAfter = tierAfter.formattedLabel,
                    reason = "${tour.name}: Rank #${res.rank} (${res.kills} Kills)",
                    idempotencyKey = idempotencyKey,
                    createdAt = DateTimeUtils.formatDateTimeIST(tour.matchTimeMillis),
                    sourceType = "VERIFIED_MATCH",
                    sourceId = res.tournamentId
                )
            )
        }

        // Preserve existing Career RP and Seasonal RP floors so existing progress is never reset or overwritten with lower values
        val finalCareerRp = maxOf(priorCareerRpFloor.coerceAtLeast(0), computedCareerRpFromMatches + safeBonus)
        val hasActiveSeason = activeSeason.isCurrentlyActive && activeSeason.id.isNotBlank()
        val finalSeasonalRp = if (hasActiveSeason) {
            maxOf(priorSeasonalRpFloor.coerceAtLeast(0), computedSeasonalRpFromMatches + safeBonus)
        } else {
            0
        }

        val currentCareerTier = resolveTierForStats(finalCareerRp, verifiedMatchesCount, sortedConfigs)
        val currentSeasonalTier = resolveTierForStats(finalSeasonalRp, verifiedMatchesCount, sortedConfigs)
        val nextTier = sortedConfigs.firstOrNull { it.effectiveSortOrder > currentCareerTier.effectiveSortOrder }

        val rpSpan = if (nextTier != null) {
            (nextTier.minRp - currentCareerTier.minRp).coerceAtLeast(1)
        } else {
            1
        }
        val rpProgress = if (nextTier != null) {
            ((finalCareerRp - currentCareerTier.minRp).toFloat() / rpSpan.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }

        val highestCareerLabel = selectHigherRankLabel(priorPeakCareerRank, currentCareerTier.formattedLabel, sortedConfigs)
        val verifiedEarnedBadges = evaluateVerifiedEarnedBadges(
            careerTier = currentCareerTier.tierEnum,
            verifiedMatches = verifiedMatchesCount,
            verifiedWins = verifiedWins,
            verifiedRunnerUps = verifiedRunnerUps,
            verifiedKills = verifiedKills,
            priorBadges = equippedBadges
        )
        val normalizedFeatured = priorFeaturedBadges
            .map { it.trim() }
            .filter { it.isNotBlank() && it in verifiedEarnedBadges }
            .distinct()
            .take(2)
            .ifEmpty { verifiedEarnedBadges.take(2) }

        val resolvedCareerDivision = if (currentCareerTier.tierEnum.hasDivisions) currentCareerTier.division else ""
        val resolvedSeasonalDivision = if (hasActiveSeason && currentSeasonalTier.tierEnum.hasDivisions) currentSeasonalTier.division else ""

        val profile = PlayerRankedProfileDto(
            userId = user.id,
            careerRp = finalCareerRp,
            careerRank = currentCareerTier.rankName,
            careerDivision = resolvedCareerDivision,
            peakCareerRank = highestCareerLabel,
            seasonId = activeSeason.id.ifBlank { null },
            seasonalRp = finalSeasonalRp,
            seasonalRank = if (hasActiveSeason) currentSeasonalTier.rankName else "Unranked",
            seasonalDivision = resolvedSeasonalDivision,
            peakSeasonalRank = if (hasActiveSeason) currentSeasonalTier.formattedLabel else "Unranked",
            verifiedMatchesCompleted = verifiedMatchesCount,
            verifiedTournamentsCompleted = verifiedMatchesCount,
            verifiedWins = verifiedWins,
            verifiedTopPlacements = verifiedTop10,
            verifiedKills = verifiedKills,
            equippedTitle = equippedTitle,
            equippedBadges = verifiedEarnedBadges,
            earnedBadges = verifiedEarnedBadges,
            featuredBadges = normalizedFeatured,
            currentRank = currentCareerTier.rankName,
            currentDivision = resolvedCareerDivision.ifBlank { null },
            nextTierLabel = nextTier?.formattedLabel ?: "Max Rank (Legend)",
            rpRequiredForNext = nextTier?.minRp ?: finalCareerRp,
            currentTierFloorRp = currentCareerTier.minRp,
            matchesRequiredForNext = 0,
            progressFraction = rpProgress,
            isAuthoritative = true
        )

        return profile to ledger.reversed()
    }

    private fun selectHigherRankLabel(
        labelA: String,
        labelB: String,
        configs: List<RankTierConfigDto>
    ): String {
        val orderA = configs.firstOrNull { it.formattedLabel.equals(labelA, ignoreCase = true) }?.effectiveSortOrder ?: 1
        val orderB = configs.firstOrNull { it.formattedLabel.equals(labelB, ignoreCase = true) }?.effectiveSortOrder ?: 1
        return if (orderB >= orderA) labelB else labelA
    }

    private fun matchesPlayerResult(
        res: TournamentResultEntity,
        userId: String,
        userIgn: String,
        userFullName: String,
        userTeamName: String,
        registrations: List<RegistrationEntity>,
        strictUidIdentity: Boolean = false
    ): Boolean {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) return false

        // 1. Canonical permanent UID embedded in TournamentResultEntity (`res_<tournamentId>_<userId>`)
        val explicitResultUid = res.resolvedUserId
        if (explicitResultUid.isNotBlank()) {
            return explicitResultUid.equals(cleanUid, ignoreCase = true)
        }

        // 2. Confirmed registration for this tournament owned by permanent `userId`
        val regsForTour = registrations.filter {
            it.tournamentId == res.tournamentId && !it.status.equals("CANCELLED", ignoreCase = true)
        }
        val uidRegistration = regsForTour.firstOrNull { it.userId.equals(cleanUid, ignoreCase = true) }
        val resultName = res.teamOrPlayerName.trim()
        if (uidRegistration != null) {
            if (resultName.isBlank()) return true
            if (uidRegistration.playerIgn.isNotBlank() && resultName.equals(uidRegistration.playerIgn.trim(), ignoreCase = true)) return true
            if (uidRegistration.teamName.isNotBlank() && resultName.equals(uidRegistration.teamName.trim(), ignoreCase = true)) return true
            if (userIgn.isNotBlank() && resultName.equals(userIgn, ignoreCase = true)) return true
            if (userFullName.isNotBlank() && resultName.equals(userFullName, ignoreCase = true)) return true
            if (userTeamName.isNotBlank() && resultName.equals(userTeamName, ignoreCase = true)) return true
        }

        // If another user's registration explicitly owns this result name in this tournament, never attribute it to `userId`
        val ownedByAnotherUid = regsForTour.any { reg ->
            reg.userId.isNotBlank() &&
                !reg.userId.equals(cleanUid, ignoreCase = true) &&
                ((reg.playerIgn.isNotBlank() && resultName.equals(reg.playerIgn.trim(), ignoreCase = true)) ||
                    (reg.teamName.isNotBlank() && resultName.equals(reg.teamName.trim(), ignoreCase = true)))
        }
        if (ownedByAnotherUid || strictUidIdentity) return false

        // Legacy fallback only when result ID has no embedded UID and no conflicting UID registration exists
        if (resultName.isBlank()) return false
        if (userIgn.isNotBlank() && resultName.equals(userIgn, ignoreCase = true)) return true
        if (userFullName.isNotBlank() && resultName.equals(userFullName, ignoreCase = true)) return true
        return false
    }

    /**
     * Pairs published [MissionDto] definitions with their authoritative server [PlayerMissionProgressDto]
     * rows from `player_mission_progress`. Preserves exact `period_key`, snapshots, and all statuses
     * (`AVAILABLE`, `IN_PROGRESS`, `COMPLETED`, `CLAIMED`, `EXPIRED`).
     */
    fun evaluateMissionsForPlayer(
        profile: PlayerRankedProfileDto,
        allMissions: List<MissionDto>,
        existingProgress: Map<String, PlayerMissionProgressDto>,
        claimedMissionIds: Set<String>
    ): List<Pair<MissionDto, PlayerMissionProgressDto>> {
        val todayDateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val todayPeriodKey = "DAILY_$todayDateStr"

        return allMissions
            .filter { m ->
                m.status.equals("PUBLISHED", ignoreCase = true) ||
                    m.status.equals("ACTIVE", ignoreCase = true) ||
                    m.status.isBlank()
            }
            .map { mission ->
                val prior = existingProgress[mission.id]
                if (prior != null) {
                    val normalizedStatus = when {
                        prior.status.equals("EXPIRED", ignoreCase = true) -> "EXPIRED"
                        prior.isClaimed || mission.id in claimedMissionIds -> "CLAIMED"
                        prior.status.equals("COMPLETED", ignoreCase = true) ||
                            prior.currentValue >= prior.targetValueSnapshot.coerceAtLeast(1) -> "COMPLETED"
                        prior.status.equals("IN_PROGRESS", ignoreCase = true) || prior.currentValue > 0 -> "IN_PROGRESS"
                        else -> prior.status.ifBlank { "AVAILABLE" }.uppercase()
                    }
                    val preserved = prior.copy(
                        periodKey = prior.periodKey.ifBlank {
                            when (mission.category.uppercase()) {
                                "DAILY" -> todayPeriodKey
                                "WEEKLY" -> "WEEKLY"
                                "SEASONAL" -> profile.seasonId?.takeIf { it.isNotBlank() }?.let { "SEASON_$it" } ?: "ALL_TIME"
                                else -> "ALL_TIME"
                            }
                        },
                        targetValueSnapshot = prior.targetValueSnapshot.takeIf { it > 0 } ?: mission.targetValue.coerceAtLeast(1),
                        rewardRpSnapshot = if (prior.rewardRpSnapshot > 0 || mission.rewardRp == 0) prior.rewardRpSnapshot else mission.rewardRp,
                        rewardTitleSnapshot = prior.rewardTitleSnapshot.ifBlank { mission.rewardTitle },
                        rewardBadgeSnapshot = prior.rewardBadgeSnapshot.ifBlank { mission.rewardBadgeCode },
                        status = normalizedStatus
                    )
                    mission to preserved
                } else {
                    val alreadyClaimed = mission.id in claimedMissionIds
                    val defaultPeriodKey = when (mission.category.uppercase()) {
                        "DAILY" -> todayPeriodKey
                        "WEEKLY" -> "WEEKLY"
                        "SEASONAL" -> profile.seasonId?.takeIf { it.isNotBlank() }?.let { "SEASON_$it" } ?: "ALL_TIME"
                        else -> "ALL_TIME"
                    }
                    // Verified tournament-result-based progress calculation (never uses unverified match statistics)
                    val verifiedRawValue = when (mission.metricType.uppercase()) {
                        "VERIFIED_MATCHES", "MATCHES_PLAYED" -> profile.verifiedMatchesCompleted
                        "VERIFIED_TOURNAMENTS" -> profile.verifiedTournamentsCompleted
                        "VERIFIED_KILLS", "KILLS" -> profile.verifiedKills
                        "WINS", "VERIFIED_WINS" -> profile.verifiedWins
                        "TOP_10_PLACEMENTS", "TOP10" -> profile.verifiedTopPlacements
                        "REACH_RANK_RP", "CAREER_RP" -> if (profile.verifiedMatchesCompleted > 0 || !profile.isUnranked) profile.careerRp else 0
                        else -> 0
                    }.coerceAtLeast(0)
                    val targetSnap = mission.targetValue.coerceAtLeast(1)
                    val clampedVal = verifiedRawValue.coerceAtMost(targetSnap)
                    val evaluatedStatus = when {
                        alreadyClaimed -> "CLAIMED"
                        clampedVal >= targetSnap -> "COMPLETED"
                        clampedVal > 0 -> "IN_PROGRESS"
                        else -> "AVAILABLE"
                    }
                    val progress = PlayerMissionProgressDto(
                        id = "prog_${profile.userId}_${mission.id}",
                        userId = profile.userId,
                        missionId = mission.id,
                        missionVersion = mission.version,
                        periodKey = defaultPeriodKey,
                        currentValue = clampedVal,
                        targetValueSnapshot = targetSnap,
                        rewardRpSnapshot = mission.rewardRp,
                        rewardTitleSnapshot = mission.rewardTitle,
                        rewardBadgeSnapshot = mission.rewardBadgeCode,
                        status = evaluatedStatus,
                        completedAt = null,
                        claimedAt = null
                    )
                    mission to progress
                }
            }
    }

    private fun isMissionRelevantForRank(mission: MissionDto, playerTierOrder: Int): Boolean {
        val minOrder = RevoraRankTier.fromName(mission.minRankTier).orderIndex
        val maxOrder = RevoraRankTier.fromName(mission.maxRankTier).orderIndex
        // Show rank missions within 1 tier of the player's current rank so beginners aren't overwhelmed
        return playerTierOrder in (minOrder - 1)..(maxOrder + 1)
    }

    /**
     * Determines whether a [TournamentEntity] is a dedicated Esports Championship
     * (rather than a regular tournament created by an admin or organizer).
     *
     * Used by HomeScreen so that regular tournaments appear in the Tournament Hub and Match Modes,
     * while Home Section 4 displays ONLY dedicated Esports Championships without creating duplicates.
     */
    fun isDedicatedEsportsChampionship(
        tournament: TournamentEntity,
        championshipTournamentIds: Set<String>,
        championshipIds: Set<String>
    ): Boolean {
        if (tournament.id in championshipTournamentIds || tournament.id in championshipIds) {
            return true
        }
        val fmt = tournament.format.trim().uppercase()
        val mode = tournament.mode.trim().uppercase()
        if (fmt == "MULTI_STAGE" || fmt == "MULTI_STAGE_POINTS" || fmt == "CHAMPIONSHIP") {
            return true
        }
        if (mode == "CHAMPIONSHIP" || mode == "ESPORTS_CHAMPIONSHIP") {
            return true
        }
        return false
    }
}
