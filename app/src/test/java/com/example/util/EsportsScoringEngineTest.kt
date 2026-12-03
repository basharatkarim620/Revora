package com.example.util

import com.example.data.local.RegistrationEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.ui.screens.categorizeTournamentStatusV21
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EsportsScoringEngineTest {

    @Test
    fun resolveCanonicalMode_handlesAllSixCanonicalAndLegacyModes() {
        assertEquals(CanonicalEsportsMode.BR_SOLO, EsportsScoringEngine.resolveCanonicalMode("BR Solo"))
        assertEquals(CanonicalEsportsMode.BR_DUO, EsportsScoringEngine.resolveCanonicalMode("BR Duo"))
        assertEquals(CanonicalEsportsMode.BR_SQUAD, EsportsScoringEngine.resolveCanonicalMode("BR Squad"))
        assertEquals(CanonicalEsportsMode.CS_SOLO, EsportsScoringEngine.resolveCanonicalMode("CS Solo"))
        assertEquals(CanonicalEsportsMode.CS_DUO, EsportsScoringEngine.resolveCanonicalMode("CS Duo"))
        assertEquals(CanonicalEsportsMode.CS_SQUAD, EsportsScoringEngine.resolveCanonicalMode("CS Squad"))

        // Legacy compatibility
        assertEquals(CanonicalEsportsMode.CS_SOLO, EsportsScoringEngine.resolveCanonicalMode("CS 1v1"))
        assertEquals(CanonicalEsportsMode.CS_DUO, EsportsScoringEngine.resolveCanonicalMode("CS 2v2"))
        assertEquals(CanonicalEsportsMode.CS_SQUAD, EsportsScoringEngine.resolveCanonicalMode("CS 4v4"))
        assertEquals(CanonicalEsportsMode.BR_SOLO, EsportsScoringEngine.resolveCanonicalMode("SOLO"))
        assertEquals(CanonicalEsportsMode.BR_DUO, EsportsScoringEngine.resolveCanonicalMode("DUO"))
        assertEquals(CanonicalEsportsMode.BR_SQUAD, EsportsScoringEngine.resolveCanonicalMode("SQUAD"))
    }

    @Test
    fun resolveCompetitorIdentity_separatesSoloIgnFromTeamRosterAndIgnoresFabricatedSquadName() {
        val reg = RegistrationEntity(
            id = "reg_1",
            tournamentId = "tour_1",
            userId = "user_alpha",
            playerIgn = "AlphaCaptain",
            playerUid = "12345678",
            teamName = "Squad AlphaCaptain", // Legacy auto-fabricated name must be ignored
            teammateIgnList = "AlphaCaptain, BravoFragger, CharlieSniper, DeltaSupport",
            entryFeePaid = 50.0,
            paymentStatus = "PAID",
            transactionRef = "tx_1",
            registeredAt = 1000L,
            status = "CONFIRMED",
            slotNumber = 3
        )
        val realTeam = TeamEntity(
            id = "team_nova",
            name = "Team Nova",
            tag = "NOV",
            leaderUserId = "user_alpha",
            leaderIgn = "AlphaCaptain"
        )
        val members = listOf(
            TeamMemberEntity("m1", "team_nova", "user_alpha", "AlphaCaptain", "12345678", "LEADER"),
            TeamMemberEntity("m2", "team_nova", "user_bravo", "BravoFragger", "23456789", "MEMBER")
        )

        // Solo mode: uses IGN + PLAYER wallet scope
        val soloIdentity = EsportsScoringEngine.resolveCompetitorIdentity(
            registration = reg,
            mode = "CS Solo",
            teams = listOf(realTeam),
            teamMembers = members
        )
        assertEquals("AlphaCaptain", soloIdentity.displayTitle)
        assertEquals("PLAYER", soloIdentity.rewardScope)
        assertEquals("", soloIdentity.teamId)
        assertTrue(soloIdentity.memberIgns.isEmpty())

        // Team mode: uses registered Team Name + member IGNs + persistent teamId + TEAM scope
        val squadIdentity = EsportsScoringEngine.resolveCompetitorIdentity(
            registration = reg,
            mode = "BR Squad",
            teams = listOf(realTeam),
            teamMembers = members
        )
        assertEquals("Team Nova", squadIdentity.displayTitle)
        assertEquals("TEAM", squadIdentity.rewardScope)
        assertEquals("team_nova", squadIdentity.teamId)
        assertTrue(squadIdentity.memberIgns.containsAll(listOf("AlphaCaptain", "BravoFragger", "CharlieSniper", "DeltaSupport")))
        assertFalse(squadIdentity.displayTitle.startsWith("Squad AlphaCaptain"))
    }

    @Test
    fun computeStandings_appliesExactFiveTierTieBreakerAcrossMultiMatchSeries() {
        val matches = listOf(
            TournamentMatchEntity(id = "m1", tournamentId = "champ_1", matchNumber = 1, roundNumber = 1, name = "Match 1", mapName = "Prime Arena", matchDateMillis = 1000L, startTimeMillis = 1000L, status = "FINISHED"),
            TournamentMatchEntity(id = "m2", tournamentId = "champ_1", matchNumber = 2, roundNumber = 2, name = "Match 2", mapName = "Citadel", matchDateMillis = 2000L, startTimeMillis = 2000L, status = "FINISHED")
        )

        // Team A & Team B both end with 20 Total Points, 1 Booyah, 12 Placement Points, 8 Kills
        // Wait: #1 = 12 place pts, #11+ = 0 place pts.
        // Team A: Match 1 rank #1 (12 + 4 = 16), Match 2 rank #11 (0 + 4 = 4) -> Total 20, Booyahs 1, Place 12, Kills 8, Latest Rank = 11
        // Team B: Match 1 rank #11 (0 + 4 = 4), Match 2 rank #1 (12 + 4 = 16) -> Total 20, Booyahs 1, Place 12, Kills 8, Latest Rank = 1 (WINS tie!)
        // Team C: Match 1 rank #2 (9 + 6 = 15), Match 2 rank #6 (5 + 0 = 5) -> Total 20, Booyahs 0 (loses on Booyahs to A & B, beats Team D)
        // Team D: Match 1 rank #2 (9 + 2 = 11), Match 2 rank #4 (7 + 2 = 9) -> Total 20, Booyahs 0, Place 16 (beats C on Placement Pts! Wait: 16 > 14!)
        val results = listOf(
            TournamentResultEntity(id = "res_champ_1_m1_tA", tournamentId = "champ_1", matchId = "m1", rank = 1, teamOrPlayerName = "Team Alpha", teamId = "tA", kills = 4, placementPoints = 12, totalPoints = 16, prizeWon = 0.0, isBooyah = true, matchNumber = 1),
            TournamentResultEntity(id = "res_champ_1_m2_tA", tournamentId = "champ_1", matchId = "m2", rank = 11, teamOrPlayerName = "Team Alpha", teamId = "tA", kills = 4, placementPoints = 0, totalPoints = 4, prizeWon = 0.0, isBooyah = false, matchNumber = 2),

            TournamentResultEntity(id = "res_champ_1_m1_tB", tournamentId = "champ_1", matchId = "m1", rank = 11, teamOrPlayerName = "Team Bravo", teamId = "tB", kills = 4, placementPoints = 0, totalPoints = 4, prizeWon = 0.0, isBooyah = false, matchNumber = 1),
            TournamentResultEntity(id = "res_champ_1_m2_tB", tournamentId = "champ_1", matchId = "m2", rank = 1, teamOrPlayerName = "Team Bravo", teamId = "tB", kills = 4, placementPoints = 12, totalPoints = 16, prizeWon = 0.0, isBooyah = true, matchNumber = 2),

            TournamentResultEntity(id = "res_champ_1_m1_tC", tournamentId = "champ_1", matchId = "m1", rank = 2, teamOrPlayerName = "Team Charlie", teamId = "tC", kills = 6, placementPoints = 9, totalPoints = 15, prizeWon = 0.0, isBooyah = false, matchNumber = 1),
            TournamentResultEntity(id = "res_champ_1_m2_tC", tournamentId = "champ_1", matchId = "m2", rank = 6, teamOrPlayerName = "Team Charlie", teamId = "tC", kills = 0, placementPoints = 5, totalPoints = 5, prizeWon = 0.0, isBooyah = false, matchNumber = 2),

            TournamentResultEntity(id = "res_champ_1_m1_tD", tournamentId = "champ_1", matchId = "m1", rank = 2, teamOrPlayerName = "Team Delta", teamId = "tD", kills = 2, placementPoints = 9, totalPoints = 11, prizeWon = 0.0, isBooyah = false, matchNumber = 1),
            TournamentResultEntity(id = "res_champ_1_m2_tD", tournamentId = "champ_1", matchId = "m2", rank = 4, teamOrPlayerName = "Team Delta", teamId = "tD", kills = 2, placementPoints = 7, totalPoints = 9, prizeWon = 0.0, isBooyah = false, matchNumber = 2)
        )

        val overall = EsportsScoringEngine.computeStandings(
            tournamentMode = "CS Squad",
            tournamentFormat = "CHAMPIONSHIP — MULTI_STAGE",
            results = results,
            matches = matches,
            filterMatchId = null
        )

        assertEquals(4, overall.size)
        // #1 Team Bravo (wins 5th tier: latestMatchBestRank 1 vs 11)
        assertEquals("Team Bravo", overall[0].displayTitle)
        assertEquals(1, overall[0].rank)
        // #2 Team Alpha
        assertEquals("Team Alpha", overall[1].displayTitle)
        assertEquals(2, overall[1].rank)
        // #3 Team Delta (0 Booyahs, 16 Placement Pts > Team Charlie's 14 Placement Pts)
        assertEquals("Team Delta", overall[2].displayTitle)
        assertEquals(3, overall[2].rank)
        // #4 Team Charlie
        assertEquals("Team Charlie", overall[3].displayTitle)
        assertEquals(4, overall[3].rank)

        // Match 2 isolated filter shows Team Bravo #1, Team Delta #4 -> #2 in M2
        val match2 = EsportsScoringEngine.computeStandings(
            tournamentMode = "CS Squad",
            tournamentFormat = "CHAMPIONSHIP — MULTI_STAGE",
            results = results,
            matches = matches,
            filterMatchId = "m2"
        )
        assertEquals("Team Bravo", match2[0].displayTitle)
        assertEquals(1, match2[0].matchesPlayed)
    }

    @Test
    fun buildResultRowId_andMultiMatchDetection_preventCrossMatchOverwrite() {
        val m1Row = EsportsScoringEngine.buildResultRowId("t1", "match_1", "team_a")
        val m2Row = EsportsScoringEngine.buildResultRowId("t1", "match_2", "team_a")
        assertNotEquals(m1Row, m2Row)

        val champTour = TournamentEntity(
            id = "t1",
            name = "Revora Grand Series",
            mode = "BR Squad",
            mapName = "Prime Arena",
            entryFee = 0.0,
            prizePool = 1000.0,
            firstPrize = 500.0,
            secondPrize = 300.0,
            maxSlots = 12,
            registeredSlots = 8,
            status = "ONGOING",
            matchTimeMillis = 1000L,
            registrationDeadlineMillis = 500L,
            rules = "Standard",
            format = "Championship — BR Squad"
        )
        assertTrue(EsportsScoringEngine.isMultiMatchChampionship(champTour, configuredMatchCount = 3))
        assertFalse(EsportsScoringEngine.isMultiMatchChampionship(champTour, configuredMatchCount = 1))
    }

    @Test
    fun championshipVisibility_excludesDraftAndCancelledButIncludesPublishedSeries() {
        assertEquals("DRAFT", categorizeTournamentStatusV21("DRAFT"))
        assertEquals("CANCELLED", categorizeTournamentStatusV21("CANCELLED"))
        assertEquals("UPCOMING", categorizeTournamentStatusV21("REGISTRATION_OPEN"))
        assertEquals("CURRENT_LIVE", categorizeTournamentStatusV21("ONGOING"))
        assertEquals("COMPLETED", categorizeTournamentStatusV21("COMPLETED"))

        val draftChamp = TournamentEntity(
            id = "c_draft",
            name = "Draft Series",
            mode = "BR Squad",
            mapName = "Prime Arena",
            entryFee = 0.0,
            prizePool = 500.0,
            firstPrize = 300.0,
            secondPrize = 200.0,
            maxSlots = 12,
            registeredSlots = 0,
            status = "DRAFT",
            matchTimeMillis = 1000L,
            registrationDeadlineMillis = 500L,
            rules = "",
            format = "Championship — BR Squad"
        )
        val liveChamp = draftChamp.copy(id = "c_live", name = "Live Series", status = "REGISTRATION_OPEN")

        assertFalse(
            RevoraRankedEngine.isDedicatedEsportsChampionship(
                tournament = draftChamp,
                championshipTournamentIds = emptySet(),
                championshipIds = emptySet()
            )
        )
        assertTrue(
            RevoraRankedEngine.isDedicatedEsportsChampionship(
                tournament = liveChamp,
                championshipTournamentIds = emptySet(),
                championshipIds = emptySet()
            )
        )
    }
}
