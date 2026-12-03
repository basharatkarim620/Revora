package com.example

import com.example.data.local.TournamentEntity
import com.example.data.remote.dto.TournamentDto
import com.example.ui.components.getPresetForMatchMode
import com.example.ui.screens.APPROVED_V21_MATCH_MODES
import com.example.util.MatchRewardCalculator
import com.example.util.TournamentRewardConfig
import com.example.util.TournamentUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RevoraPublishingReadinessTest {

    private val allowedDbGameModes = setOf("SOLO", "DUO", "SQUAD")

    @Test
    fun `every match mode normalizes strictly to SOLO DUO or SQUAD for tournaments_game_mode_check constraint`() {
        val allTestableModes = APPROVED_V21_MATCH_MODES + listOf(
            "SOLO", "DUO", "SQUAD",
            "BR Squad", "BR Duo", "BR Solo",
            "Battle Royale", "Custom Room"
        )

        for (rawMode in allTestableModes) {
            val preset = getPresetForMatchMode(rawMode)
            val normalizedByMode = TournamentUtils.normalizeDatabaseGameMode(rawMode)
            val normalizedWithTeamSize = TournamentUtils.normalizeDatabaseGameMode(rawMode, preset.defaultTeamSize)

            assertTrue(
                "Mode '$rawMode' normalized to '$normalizedByMode' which violates CHECK (game_mode IN ('SOLO', 'DUO', 'SQUAD'))",
                normalizedByMode in allowedDbGameModes
            )
            assertTrue(
                "Mode '$rawMode' with teamSize=${preset.defaultTeamSize} normalized to '$normalizedWithTeamSize'",
                normalizedWithTeamSize in allowedDbGameModes
            )
        }

        // Verify exact category mappings
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("BR Solo"))
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("CS 1v1"))
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("CS 1 Tap"))
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("Lone Wolf 1v1"))
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("Lone Wolf Headshot"))
        assertEquals("SOLO", TournamentUtils.normalizeDatabaseGameMode("Only UMP"))

        assertEquals("DUO", TournamentUtils.normalizeDatabaseGameMode("BR Duo"))
        assertEquals("DUO", TournamentUtils.normalizeDatabaseGameMode("CS 2v2"))
        assertEquals("DUO", TournamentUtils.normalizeDatabaseGameMode("Lone Wolf 2v2"))
        assertEquals("DUO", TournamentUtils.normalizeDatabaseGameMode("Lone Wolf Duos"))

        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode("BR Squad"))
        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode("CS 4v4"))
        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode("CS Match"))
        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode("Free Match"))
        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode("BR Full Map"))
    }

    @Test
    fun `TournamentDto round-trips specific match mode and format while keeping database game_mode valid`() {
        val dbGameMode = TournamentUtils.normalizeDatabaseGameMode("CS 4v4", teamSize = 4)
        val dbMatchType = TournamentUtils.normalizeDatabaseMatchType("CS 4v4", "Best of 3 Series")

        assertEquals("SQUAD", dbGameMode)
        assertEquals("CS 4v4 | Best of 3 Series", dbMatchType)

        val dto = TournamentDto(
            id = "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            title = "Revora Pro Tactical Cup",
            gameMode = dbGameMode,
            matchType = dbMatchType,
            entryFeeAc = 500,
            prizePoolAc = 5000,
            perKillAc = 20,
            startTime = "2026-11-10T14:00:00Z"
        )

        val entity = dto.toEntity()
        assertEquals("Revora Esports", entity.game)
        assertEquals("Prime Arena", entity.mapName)
        assertEquals("CS 4v4", entity.mode)
        assertEquals("Best of 3 Series", entity.format)
        assertEquals("SQUAD", TournamentUtils.normalizeDatabaseGameMode(entity.mode))
        assertEquals(500.0, entity.entryFee, 0.001)
        assertEquals(5000.0, entity.prizePool, 0.001)
        assertEquals(20.0, entity.rewardPerKill, 0.001)
    }

    @Test
    fun `Revora AC economy preserves 1 INR to 1 AC conversion and independent placement plus per-kill rewards`() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 500, 2 to 300, 3 to 150),
            enablePerKillReward = true,
            perKillAc = 20,
            maxEligibleKillsCap = 15,
            notes = "Official AC economy test"
        )

        assertEquals(950, config.totalPlacementLiabilityAc)

        val rank1With5Kills = MatchRewardCalculator.calculate(
            config = config,
            rank = 1,
            rawKills = 5
        )
        assertEquals(500, rank1With5Kills.placementRewardAc)
        assertEquals(100, rank1With5Kills.killRewardAc)
        assertEquals(600, rank1With5Kills.totalRewardAc)
        assertTrue(rank1With5Kills.isBooyah)

        val rank8With4Kills = MatchRewardCalculator.calculate(
            config = config,
            rank = 8,
            rawKills = 4
        )
        assertEquals(0, rank8With4Kills.placementRewardAc)
        assertEquals(80, rank8With4Kills.killRewardAc)
        assertEquals(80, rank8With4Kills.totalRewardAc)
        assertFalse(rank8With4Kills.isBooyah)
    }

    @Test
    fun `default tournament entities and presets use original Revora Esports branding`() {
        val sampleEntity = TournamentEntity(
            id = "89748b90-0108-4053-b4d3-a6055e4d5e4c",
            name = "Revora Championship",
            mode = "SQUAD",
            mapName = "Prime Arena",
            entryFee = 10.0,
            prizePool = 100.0,
            firstPrize = 60.0,
            secondPrize = 40.0,
            maxSlots = 12,
            registeredSlots = 0,
            status = "REGISTRATION_OPEN",
            matchTimeMillis = System.currentTimeMillis() + 3600_000L,
            registrationDeadlineMillis = System.currentTimeMillis() + 1800_000L,
            rules = "Standard competitive rules",
            format = "Single Match"
        )
        assertEquals("Revora Esports", sampleEntity.game)
        assertFalse(sampleEntity.game.contains("Free Fire", ignoreCase = true))

        val brSquadPreset = getPresetForMatchMode("BR Squad")
        assertEquals("Prime Arena", brSquadPreset.defaultMap)
        assertFalse(brSquadPreset.defaultMap.contains("Bermuda", ignoreCase = true))
    }
}
