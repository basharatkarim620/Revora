package com.example

import com.example.util.MatchRewardCalculator
import com.example.util.TournamentRewardConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchRewardCalculatorUnitTest {

    @Test
    fun testExampleSpecificationRewardBreakdowns() {
        // Example configuration from prompt:
        // 1st place: 500 AC
        // 2nd place: 0 AC
        // 3rd place: 100 AC
        // Per kill: 20 AC
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 500, 2 to 0, 3 to 100),
            enablePerKillReward = true,
            perKillAc = 20,
            maxEligibleKillsCap = 20
        )

        // Participant A: 1st place, 4 kills -> 500 AC placement + 80 AC kills = 580 AC
        val playerA = MatchRewardCalculator.calculate(config, rank = 1, rawKills = 4)
        assertEquals(500, playerA.placementRewardAc)
        assertEquals(80, playerA.killRewardAc)
        assertEquals(580, playerA.totalRewardAc)
        assertTrue(playerA.isBooyah)

        // Participant B: 2nd place, 5 kills -> 0 AC placement + 100 AC kills = 100 AC
        val playerB = MatchRewardCalculator.calculate(config, rank = 2, rawKills = 5)
        assertEquals(0, playerB.placementRewardAc)
        assertEquals(100, playerB.killRewardAc)
        assertEquals(100, playerB.totalRewardAc)
        assertFalse(playerB.isBooyah)

        // Participant C: 3rd place, 2 kills -> 100 AC placement + 40 AC kills = 140 AC
        val playerC = MatchRewardCalculator.calculate(config, rank = 3, rawKills = 2)
        assertEquals(100, playerC.placementRewardAc)
        assertEquals(40, playerC.killRewardAc)
        assertEquals(140, playerC.totalRewardAc)

        // Participant D: 48th place (eliminated first), 1 kill -> 0 AC placement + 20 AC kills = 20 AC
        // Critical rule test!
        val playerD = MatchRewardCalculator.calculate(config, rank = 48, rawKills = 1)
        assertEquals(0, playerD.placementRewardAc)
        assertEquals(20, playerD.killRewardAc)
        assertEquals(20, playerD.totalRewardAc)

        // Participant E: 48th place, 0 kills -> 0 AC placement + 0 AC kills = 0 AC
        val playerE = MatchRewardCalculator.calculate(config, rank = 48, rawKills = 0)
        assertEquals(0, playerE.placementRewardAc)
        assertEquals(0, playerE.killRewardAc)
        assertEquals(0, playerE.totalRewardAc)
    }

    @Test
    fun testDisabledPlacementRewards() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = false,
            placementRewards = mapOf(1 to 500, 2 to 250),
            enablePerKillReward = true,
            perKillAc = 25
        )

        val winner = MatchRewardCalculator.calculate(config, rank = 1, rawKills = 6)
        assertEquals(0, winner.placementRewardAc)
        assertEquals(150, winner.killRewardAc)
        assertEquals(150, winner.totalRewardAc)
    }

    @Test
    fun testDisabledKillRewards() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 1000, 2 to 500),
            enablePerKillReward = false,
            perKillAc = 50
        )

        val winner = MatchRewardCalculator.calculate(config, rank = 1, rawKills = 10)
        assertEquals(1000, winner.placementRewardAc)
        assertEquals(0, winner.killRewardAc)
        assertEquals(1000, winner.totalRewardAc)
    }

    @Test
    fun testKillCapConstraint() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = false,
            enablePerKillReward = true,
            perKillAc = 10,
            maxEligibleKillsCap = 5
        )

        val heavyKiller = MatchRewardCalculator.calculate(config, rank = 10, rawKills = 15)
        assertEquals(5, heavyKiller.cappedKills)
        assertEquals(50, heavyKiller.killRewardAc)
    }

    @Test
    fun testConfigSerializationAndParsing() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 600, 2 to 0, 3 to 150, 4 to 50),
            enablePerKillReward = true,
            perKillAc = 30,
            maxEligibleKillsCap = 15,
            notes = "Special Weekend Scrims"
        )

        val jsonStr = config.toJsonString()
        assertTrue(jsonStr.contains("\"enable_placement_rewards\": true"))
        assertTrue(jsonStr.contains("\"1\":600"))
        assertTrue(jsonStr.contains("\"per_kill_ac\": 30"))

        assertEquals(800, config.totalPlacementLiabilityAc)
    }

    @Test
    fun testDeterministicIdempotencyKey() {
        val key1 = MatchRewardCalculator.makeIdempotencyKey("tour-123", "match-1", "user-456")
        val key2 = MatchRewardCalculator.makeIdempotencyKey("tour-123", "match-1", "user-456")
        assertEquals("reward_tour-123_match-1_user-456", key1)
        assertEquals(key1, key2)

        val keyMain = MatchRewardCalculator.makeIdempotencyKey("tour-123", null, "user-456")
        assertEquals("reward_tour-123_main_user-456", keyMain)
    }
}
