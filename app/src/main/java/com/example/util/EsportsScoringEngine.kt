package com.example.util

import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import java.util.UUID

/**
 * Canonical competitive modes supported across Revora points tables and scoring.
 */
enum class CanonicalEsportsMode(
    val displayLabel: String,
    val isClashSquad: Boolean,
    val isTeamMode: Boolean,
    val teamSize: Int
) {
    BR_SOLO("BR Solo", isClashSquad = false, isTeamMode = false, teamSize = 1),
    BR_DUO("BR Duo", isClashSquad = false, isTeamMode = true, teamSize = 2),
    BR_SQUAD("BR Squad", isClashSquad = false, isTeamMode = true, teamSize = 4),
    CS_SOLO("CS Solo", isClashSquad = true, isTeamMode = false, teamSize = 1),
    CS_DUO("CS Duo", isClashSquad = true, isTeamMode = true, teamSize = 2),
    CS_SQUAD("CS Squad", isClashSquad = true, isTeamMode = true, teamSize = 4)
}

/**
 * Authoritative competitor identity resolved from registration + team records + match mode.
 *
 * - Solo modes (`BR Solo`, `CS Solo`): individual player (IGN + `PLAYER` wallet scope).
 * - Duo / Squad modes (`BR Duo`, `BR Squad`, `CS Duo`, `CS Squad`): registered team
 *   (Team Name primary title + member IGNs subtitle + persistent `teamId` + `TEAM` reward scope).
 */
data class CompetitorIdentity(
    val participantKey: String,
    val userId: String,
    val teamId: String,
    val registrationId: String,
    val displayTitle: String,
    val memberIgns: List<String>,
    val rewardScope: String,
    val slotNumber: Int = 0
) {
    val memberIgnsSubtitle: String
        get() = memberIgns.filter { it.isNotBlank() }.distinct().joinToString(" • ")
}

/**
 * Single row inside the unified Esports Points Table (Overall or per Match 1..N).
 */
data class UnifiedStandingRow(
    val rank: Int,
    val participantKey: String,
    val userId: String,
    val teamId: String,
    val displayTitle: String,
    val memberIgns: List<String>,
    val isTeamMode: Boolean,
    val rewardScope: String,
    val matchesPlayed: Int,
    val booyahWins: Int,
    val totalKills: Int,
    val placementPoints: Int,
    val totalPoints: Int,
    val latestMatchBestRank: Int,
    val totalPrizeWonInr: Double = 0.0,
    val payoutStatus: String = "CALCULATED"
) {
    val memberIgnsSubtitle: String
        get() = memberIgns.filter { it.isNotBlank() }.distinct().joinToString(" • ")
}

/**
 * Unified Esports Scoring, Competitor Identity & Points Table Engine.
 * Works identically across ALL modes (BR Solo/Duo/Squad, CS Solo/Duo/Squad, plus legacy CS 1v1/2v2/4v4)
 * for both standard tournaments and multi-match championships.
 */
object EsportsScoringEngine {

    /**
     * Resolves raw mode/format strings into one of the 6 canonical modes.
     */
    fun resolveCanonicalMode(rawMode: String, rawFormat: String = ""): CanonicalEsportsMode {
        val combined = "$rawMode $rawFormat".trim().uppercase()
        val isCs = combined.contains("CS ") ||
            combined.contains("CLASH") ||
            combined.contains("1V1") ||
            combined.contains("2V2") ||
            combined.contains("4V4") ||
            combined.contains("CS_SOLO") ||
            combined.contains("CS_DUO") ||
            combined.contains("CS_SQUAD") ||
            combined.contains("ONE TAP") ||
            combined.contains("1 TAP") ||
            combined.contains("ONLY UMP")

        val isSolo = combined.contains("SOLO") ||
            combined.contains("1V1") ||
            combined.contains("1 TAP") ||
            combined.contains("HEADSHOT") && !combined.contains("DUO") && !combined.contains("SQUAD") ||
            combined.contains("ONLY UMP")

        val isDuo = !isSolo && (combined.contains("DUO") || combined.contains("2V2"))

        return when {
            isCs && isSolo -> CanonicalEsportsMode.CS_SOLO
            isCs && isDuo -> CanonicalEsportsMode.CS_DUO
            isCs -> CanonicalEsportsMode.CS_SQUAD
            isSolo -> CanonicalEsportsMode.BR_SOLO
            isDuo -> CanonicalEsportsMode.BR_DUO
            else -> CanonicalEsportsMode.BR_SQUAD
        }
    }

    fun isTeamBasedMode(rawMode: String, rawFormat: String = ""): Boolean =
        resolveCanonicalMode(rawMode, rawFormat).isTeamMode

    /**
     * Standard unified placement points table used consistently across all modes and matches:
     * #1 = 12, #2 = 9, #3 = 8, #4 = 7, #5 = 6, #6 = 5, #7 = 4, #8 = 3, #9 = 2, #10 = 1, #11+ = 0.
     */
    fun placementPointsForRank(rank: Int): Int {
        return when (rank) {
            1 -> 12
            2 -> 9
            3 -> 8
            4 -> 7
            5 -> 6
            6 -> 5
            7 -> 4
            8 -> 3
            9 -> 2
            10 -> 1
            else -> 0
        }
    }

    fun killPointsForKills(kills: Int, pointsPerKill: Int = 1): Int =
        maxOf(0, kills) * maxOf(0, pointsPerKill)

    /**
     * Builds a match-scoped deterministic primary key for Room/remote storage so saving Match 2
     * never overwrites Match 1.
     */
    fun buildResultRowId(
        tournamentId: String,
        matchId: String?,
        participantKey: String
    ): String {
        val cleanTour = tournamentId.trim()
        val cleanMatch = matchId?.trim()?.takeIf { it.isNotEmpty() && !it.equals("main", ignoreCase = true) } ?: "main"
        val cleanParticipant = participantKey.trim().ifBlank { "unknown" }
        return "res_${cleanTour}_${cleanMatch}_${cleanParticipant}"
    }

    /**
     * Generates a stable persistent team ID when no explicit remote `teams.id` row is cached locally,
     * ensuring the same team keeps an identical `team_id` across Match 1..N.
     */
    fun resolvePersistentTeamId(
        explicitTeamId: String?,
        registration: RegistrationEntity,
        matchedTeam: TeamEntity?
    ): String {
        val direct = explicitTeamId?.trim()?.takeIf { it.isNotEmpty() }
        if (direct != null) return direct
        val teamEntityId = matchedTeam?.id?.trim()?.takeIf { it.isNotEmpty() }
        if (teamEntityId != null) return teamEntityId
        val seed = listOf(
            registration.userId.trim().lowercase(),
            registration.teamName.trim().lowercase()
        ).joinToString("|")
        return UUID.nameUUIDFromBytes("team_identity_$seed".toByteArray()).toString()
    }

    /**
     * Detects whether a team name looks like the legacy auto-fabricated `"Squad <playerIgn>"` string.
     */
    private fun isLegacyAutoGeneratedTeamName(teamName: String, playerIgn: String): Boolean {
        val cleanTeam = teamName.trim()
        val cleanIgn = playerIgn.trim()
        if (cleanTeam.isBlank()) return true
        if (cleanIgn.isBlank()) return false
        return cleanTeam.equals("Squad $cleanIgn", ignoreCase = true)
    }

    /**
     * Resolves competitor identity strictly according to Solo vs Duo/Squad mode rules.
     */
    fun resolveCompetitorIdentity(
        registration: RegistrationEntity,
        mode: String,
        format: String = "",
        teams: List<TeamEntity> = emptyList(),
        teamMembers: List<TeamMemberEntity> = emptyList(),
        explicitTeamId: String? = null
    ): CompetitorIdentity {
        val canonical = resolveCanonicalMode(mode, format)
        val cleanUserId = registration.userId.trim()
        val cleanIgn = registration.playerIgn.trim()

        if (!canonical.isTeamMode) {
            val soloTitle = cleanIgn.ifBlank {
                "Player #${registration.slotNumber.coerceAtLeast(1)}"
            }
            return CompetitorIdentity(
                participantKey = cleanUserId.ifBlank { registration.id },
                userId = cleanUserId,
                teamId = "",
                registrationId = registration.id,
                displayTitle = soloTitle,
                memberIgns = emptyList(),
                rewardScope = "PLAYER",
                slotNumber = registration.slotNumber
            )
        }

        // Team mode (BR Duo, BR Squad, CS Duo, CS Squad, etc.)
        val rawRegTeamName = registration.teamName.trim()
        val matchedTeam = teams.firstOrNull { t ->
            (explicitTeamId != null && t.id.equals(explicitTeamId.trim(), ignoreCase = true)) ||
                (rawRegTeamName.isNotBlank() &&
                    !isLegacyAutoGeneratedTeamName(rawRegTeamName, cleanIgn) &&
                    t.name.trim().equals(rawRegTeamName, ignoreCase = true)) ||
                (cleanUserId.isNotBlank() && t.leaderUserId.trim().equals(cleanUserId, ignoreCase = true))
        }

        val resolvedTeamName = when {
            rawRegTeamName.isNotBlank() && !isLegacyAutoGeneratedTeamName(rawRegTeamName, cleanIgn) ->
                rawRegTeamName
            matchedTeam != null && matchedTeam.name.trim().isNotBlank() ->
                matchedTeam.name.trim()
            rawRegTeamName.isNotBlank() && !rawRegTeamName.equals(cleanIgn, ignoreCase = true) &&
                !isLegacyAutoGeneratedTeamName(rawRegTeamName, cleanIgn) ->
                rawRegTeamName
            else -> "Team #${registration.slotNumber.coerceAtLeast(1)}"
        }

        val persistentTeamId = resolvePersistentTeamId(
            explicitTeamId = explicitTeamId,
            registration = registration,
            matchedTeam = matchedTeam
        )

        val decodedRoster = RosterCodec.decodeRoster(
            rawContactPhone = registration.teammateIgnList,
            fallbackCaptainIgn = cleanIgn,
            fallbackCaptainUid = registration.playerUid,
            fallbackMode = mode
        )
        val legacySummaryIgns = decodedRoster.legacyTeammatesSummary
            ?.split(",", "•", "|")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() && !it.startsWith("Phone:", ignoreCase = true) }
            .orEmpty()
        val decodedRosterIgns = (decodedRoster.participants.map { it.ign.trim() } + legacySummaryIgns)
            .filter { it.isNotBlank() }

        val fallbackTeamMemberIgns = if (matchedTeam != null) {
            teamMembers
                .filter { it.teamId.equals(matchedTeam.id, ignoreCase = true) }
                .map { it.ign.trim() }
                .filter { it.isNotBlank() }
        } else {
            emptyList()
        }

        val combinedMemberIgns = (decodedRosterIgns + fallbackTeamMemberIgns + listOfNotNull(cleanIgn.takeIf { it.isNotBlank() }))
            .distinctBy { it.lowercase() }
            .take(canonical.teamSize.coerceAtLeast(2))

        return CompetitorIdentity(
            participantKey = persistentTeamId,
            userId = cleanUserId,
            teamId = persistentTeamId,
            registrationId = registration.id,
            displayTitle = resolvedTeamName,
            memberIgns = combinedMemberIgns,
            rewardScope = "TEAM",
            slotNumber = registration.slotNumber
        )
    }

    /**
     * Exact 5-tier tie-breaker comparator required for both Overall and Per-Match standings:
     * 1. Total Points DESC
     * 2. Booyahs / #1 Wins DESC
     * 3. Placement Points DESC
     * 4. Total Kills DESC
     * 5. Latest Match Best Rank ASC (lower rank number wins)
     */
    val standingComparator: Comparator<UnifiedStandingRow> = Comparator { a, b ->
        when {
            a.totalPoints != b.totalPoints -> b.totalPoints.compareTo(a.totalPoints)
            a.booyahWins != b.booyahWins -> b.booyahWins.compareTo(a.booyahWins)
            a.placementPoints != b.placementPoints -> b.placementPoints.compareTo(a.placementPoints)
            a.totalKills != b.totalKills -> b.totalKills.compareTo(a.totalKills)
            a.latestMatchBestRank != b.latestMatchBestRank ->
                a.latestMatchBestRank.compareTo(b.latestMatchBestRank)
            else -> a.displayTitle.lowercase().compareTo(b.displayTitle.lowercase())
        }
    }

    /**
     * Resolves whether a tournament is a multi-match championship (where placement prizes are awarded once
     * on final overall standings after all matches complete, rather than per-match).
     */
    fun isMultiMatchChampionship(
        tournament: TournamentEntity?,
        configuredMatchCount: Int
    ): Boolean {
        if (tournament == null) return configuredMatchCount > 1
        val isChampFormat = tournament.format.contains("CHAMPIONSHIP", ignoreCase = true) ||
            tournament.format.contains("MULTI_STAGE", ignoreCase = true) ||
            tournament.mode.contains("CHAMPIONSHIP", ignoreCase = true) ||
            tournament.rewardNotes.contains("Type: Esports Championship", ignoreCase = true)
        return configuredMatchCount > 1 || (isChampFormat && configuredMatchCount >= 2)
    }

    /**
     * Computes verified per-match standings or overall aggregated standings using
     * authoritative registrations, team metadata, matches, and stored result rows.
     *
     * @param filterMatchId When null, computes Overall standings across all recorded matches.
     *                      When non-null, computes standings strictly for that single match.
     */
    fun computeStandings(
        tournamentMode: String,
        tournamentFormat: String,
        results: List<TournamentResultEntity>,
        matches: List<TournamentMatchEntity> = emptyList(),
        registrations: List<RegistrationEntity> = emptyList(),
        teams: List<TeamEntity> = emptyList(),
        teamMembers: List<TeamMemberEntity> = emptyList(),
        filterMatchId: String? = null
    ): List<UnifiedStandingRow> {
        val canonical = resolveCanonicalMode(tournamentMode, tournamentFormat)
        val confirmedRegs = registrations.filter { !it.status.equals("CANCELLED", ignoreCase = true) }

        val matchNumberById = matches.associate { m -> m.id.trim() to m.matchNumber }

        // Build identity lookup from registrations
        val identitiesByUserId = mutableMapOf<String, CompetitorIdentity>()
        val identitiesByTeamId = mutableMapOf<String, CompetitorIdentity>()
        val identitiesByTitle = mutableMapOf<String, CompetitorIdentity>()

        confirmedRegs.forEach { reg ->
            val identity = resolveCompetitorIdentity(
                registration = reg,
                mode = tournamentMode,
                format = tournamentFormat,
                teams = teams,
                teamMembers = teamMembers
            )
            if (identity.userId.isNotBlank()) {
                identitiesByUserId[identity.userId.lowercase()] = identity
            }
            if (identity.teamId.isNotBlank()) {
                identitiesByTeamId[identity.teamId.lowercase()] = identity
            }
            if (identity.displayTitle.isNotBlank()) {
                identitiesByTitle[identity.displayTitle.lowercase()] = identity
            }
            if (reg.playerIgn.isNotBlank()) {
                identitiesByTitle.putIfAbsent(reg.playerIgn.trim().lowercase(), identity)
            }
        }

        val cleanFilterMatchId = filterMatchId?.trim()?.takeIf { it.isNotEmpty() }
        val filteredResults = results.filter { res ->
            if (res.verificationStatus.equals("DRAFT", ignoreCase = true) && results.any {
                    !it.verificationStatus.equals("DRAFT", ignoreCase = true)
                }) {
                false
            } else if (cleanFilterMatchId == null) {
                true
            } else {
                res.matchId?.trim().equals(cleanFilterMatchId, ignoreCase = true) ||
                    (matches.size <= 1 && res.matchId.isNullOrBlank())
            }
        }

        if (filteredResults.isEmpty()) return emptyList()

        data class MutableAgg(
            val participantKey: String,
            val userId: String,
            val teamId: String,
            val displayTitle: String,
            val memberIgns: List<String>,
            val rewardScope: String,
            val seenMatchKeys: MutableSet<String> = mutableSetOf(),
            var booyahWins: Int = 0,
            var totalKills: Int = 0,
            var placementPoints: Int = 0,
            var totalPoints: Int = 0,
            var latestMatchNum: Int = Int.MIN_VALUE,
            var latestMatchRank: Int = Int.MAX_VALUE,
            var totalPrizeWonInr: Double = 0.0,
            var payoutStatus: String = "CALCULATED"
        )

        val buckets = LinkedHashMap<String, MutableAgg>()

        filteredResults.forEachIndexed { idx, res ->
            val resUserId = res.resolvedUserId.trim()
            val resTeamId = res.teamId.trim()
            val rawName = res.teamOrPlayerName.trim()

            val matchedIdentity = when {
                resTeamId.isNotBlank() && identitiesByTeamId.containsKey(resTeamId.lowercase()) ->
                    identitiesByTeamId[resTeamId.lowercase()]
                resUserId.isNotBlank() && identitiesByUserId.containsKey(resUserId.lowercase()) ->
                    identitiesByUserId[resUserId.lowercase()]
                rawName.isNotBlank() && identitiesByTitle.containsKey(rawName.lowercase()) ->
                    identitiesByTitle[rawName.lowercase()]
                else -> null
            }

            val parsedMemberIgns = res.memberIgns
                .split(",", "•", "|")
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val key = when {
                matchedIdentity != null -> matchedIdentity.participantKey.lowercase()
                canonical.isTeamMode && resTeamId.isNotBlank() -> resTeamId.lowercase()
                resUserId.isNotBlank() -> resUserId.lowercase()
                rawName.isNotBlank() -> rawName.lowercase()
                else -> "row_${res.id}_$idx"
            }

            val displayTitle = when {
                matchedIdentity != null -> matchedIdentity.displayTitle
                rawName.isNotBlank() -> rawName
                else -> if (canonical.isTeamMode) "Team #${res.rank}" else "Player #${res.rank}"
            }

            val memberIgns = when {
                !canonical.isTeamMode -> emptyList()
                matchedIdentity != null && matchedIdentity.memberIgns.isNotEmpty() -> matchedIdentity.memberIgns
                parsedMemberIgns.isNotEmpty() -> parsedMemberIgns
                else -> emptyList()
            }

            val rewardScope = if (canonical.isTeamMode) "TEAM" else "PLAYER"
            val effUserId = matchedIdentity?.userId?.ifBlank { resUserId } ?: resUserId
            val effTeamId = matchedIdentity?.teamId?.ifBlank { resTeamId } ?: resTeamId

            val bucket = buckets.getOrPut(key) {
                MutableAgg(
                    participantKey = matchedIdentity?.participantKey ?: (effTeamId.ifBlank { effUserId.ifBlank { key } }),
                    userId = effUserId,
                    teamId = effTeamId,
                    displayTitle = displayTitle,
                    memberIgns = memberIgns,
                    rewardScope = rewardScope
                )
            }

            val matchKey = res.matchId?.trim()?.takeIf { it.isNotEmpty() } ?: "match_${res.matchNumber}"
            bucket.seenMatchKeys.add(matchKey)

            val placePts = placementPointsForRank(res.rank)
            val killPts = killPointsForKills(res.kills)
            val rowTotalPts = placePts + killPts

            if (res.rank == 1 || res.isBooyah) {
                bucket.booyahWins += 1
            }
            bucket.totalKills += maxOf(0, res.kills)
            bucket.placementPoints += placePts
            bucket.totalPoints += rowTotalPts
            bucket.totalPrizeWonInr += maxOf(0.0, res.prizeWon)

            val resolvedMatchNum = res.matchNumber.takeIf { it > 0 }
                ?: res.matchId?.let { matchNumberById[it.trim()] }
                ?: 1

            if (resolvedMatchNum > bucket.latestMatchNum) {
                bucket.latestMatchNum = resolvedMatchNum
                bucket.latestMatchRank = res.rank.coerceAtLeast(1)
            } else if (resolvedMatchNum == bucket.latestMatchNum) {
                bucket.latestMatchRank = minOf(bucket.latestMatchRank, res.rank.coerceAtLeast(1))
            }

            if (res.payoutStatus.equals("DISTRIBUTED", ignoreCase = true) ||
                res.payoutStatus.equals("PAID", ignoreCase = true) ||
                res.payoutStatus.equals("ALREADY_CREDITED", ignoreCase = true)
            ) {
                bucket.payoutStatus = res.payoutStatus
            }
        }

        val sorted = buckets.values.map { agg ->
            UnifiedStandingRow(
                rank = 1,
                participantKey = agg.participantKey,
                userId = agg.userId,
                teamId = agg.teamId,
                displayTitle = agg.displayTitle,
                memberIgns = agg.memberIgns,
                isTeamMode = canonical.isTeamMode,
                rewardScope = agg.rewardScope,
                matchesPlayed = agg.seenMatchKeys.size.coerceAtLeast(1),
                booyahWins = agg.booyahWins,
                totalKills = agg.totalKills,
                placementPoints = agg.placementPoints,
                totalPoints = agg.totalPoints,
                latestMatchBestRank = agg.latestMatchRank,
                totalPrizeWonInr = agg.totalPrizeWonInr,
                payoutStatus = agg.payoutStatus
            )
        }.sortedWith(standingComparator)

        return sorted.mapIndexed { index, row ->
            row.copy(rank = index + 1)
        }
    }
}
