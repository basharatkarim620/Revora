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

    @Test
    fun testScreenshotCaseFirstPlaceOnlyPlusPerKillWithCapAndNoRawJson() {
        // Exact configuration from the reported MS S1 DUO (PRO) screenshot:
        // placement_rewards: {"1":3000,"2":0,"3":0}, per_kill_ac: 50, per_kill_cap: 40, prize_pool_ac: 3000
        val rawJson = """{
  "enable_placement_rewards": true,
  "placement_rewards": {"1":3000,"2":0,"3":0},
  "enable_per_kill_reward": true,
  "per_kill_ac": 50,
  "per_kill_cap": 40,
  "notes": "Calculated per verified kill up to configured limit. Paid post-match verification."
}"""
        val dto = com.example.data.remote.dto.TournamentDto(
            id = "tour-ms-s1-duo",
            title = "MS S1 DUO (PRO)",
            gameMode = "DUO",
            map = "BERMUDA",
            entryFeeAc = 300,
            prizePoolAc = 3000,
            perKillAc = 50,
            maxSlots = 24,
            registeredSlots = 1,
            status = "REGISTRATION_OPEN",
            startTime = "2026-11-22T13:30:00Z",
            rewardNotes = rawJson
        )

        val entity = dto.toEntity()
        // Must NOT hardcode 60% or 25% or cap=20; 1 AC = ₹1
        assertEquals(3000.0, entity.prizePool, 0.001)
        assertEquals(3000.0, entity.firstPrize, 0.001)
        assertEquals(0.0, entity.secondPrize, 0.001)
        assertEquals(50.0, entity.rewardPerKill, 0.001)
        assertEquals(40, entity.rewardCapKills)
        assertFalse("Entity description must never contain raw JSON", entity.description.contains("{"))
        assertFalse("Entity description must never contain placement_rewards key", entity.description.contains("placement_rewards"))

        val preview = MatchRewardCalculator.buildPrizePreview(entity)
        assertEquals("₹3000", preview.formattedTotalPrizePool)
        assertEquals(1, preview.placementItems.size)
        assertEquals("1st Place", preview.placementItems[0].label)
        assertEquals("₹3000", preview.placementItems[0].formattedInr)
        assertTrue(preview.enablePerKillReward)
        assertEquals("₹50", preview.formattedPerKill)
        assertEquals(40, preview.killCap)
        assertEquals("Earn ₹50 for every confirmed kill. Maximum 40 kills.", preview.perKillSummaryText)
        assertFalse("Summary must never contain raw JSON", preview.perKillSummaryText.contains("{"))
        assertFalse("Clean notes must never contain raw JSON", preview.cleanNotes.contains("{"))
    }

    @Test
    fun testFirstAndSecondPrizePlusPerKillPreview() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 5000, 2 to 3000, 3 to 0),
            enablePerKillReward = true,
            perKillAc = 100,
            maxEligibleKillsCap = 20,
            notes = "Verified customs"
        )
        val dto = com.example.data.remote.dto.TournamentDto(
            id = "tour-1st-2nd-kill",
            title = "Duo Showdown",
            entryFeeAc = 500,
            prizePoolAc = 8000,
            perKillAc = 100,
            startTime = "2026-11-22T13:30:00Z",
            rewardNotes = config.toJsonString()
        )
        val preview = MatchRewardCalculator.buildPrizePreview(dto.toEntity())
        assertEquals("₹8000", preview.formattedTotalPrizePool)
        assertEquals(2, preview.placementItems.size)
        assertEquals("1st Place", preview.placementItems[0].label)
        assertEquals("₹5000", preview.placementItems[0].formattedInr)
        assertEquals("2nd Place", preview.placementItems[1].label)
        assertEquals("₹3000", preview.placementItems[1].formattedInr)
        assertTrue(preview.enablePerKillReward)
        assertEquals("₹100", preview.formattedPerKill)
        assertEquals("Earn ₹100 for every confirmed kill. Maximum 20 kills.", preview.perKillSummaryText)
    }

    @Test
    fun testPlacementOnlyTournamentPreview() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 6000, 2 to 4000),
            enablePerKillReward = false,
            perKillAc = 0,
            maxEligibleKillsCap = 0,
            notes = "Placement rewards only"
        )
        val dto = com.example.data.remote.dto.TournamentDto(
            id = "tour-placement-only",
            title = "Pure Placement Finals",
            entryFeeAc = 400,
            prizePoolAc = 10000,
            perKillAc = 0,
            startTime = "2026-11-22T13:30:00Z",
            rewardNotes = config.toJsonString()
        )
        val preview = MatchRewardCalculator.buildPrizePreview(dto.toEntity())
        assertEquals("₹10000", preview.formattedTotalPrizePool)
        assertEquals(2, preview.placementItems.size)
        assertEquals("₹6000", preview.placementItems[0].formattedInr)
        assertEquals("₹4000", preview.placementItems[1].formattedInr)
        assertFalse(preview.enablePerKillReward)
        assertEquals("None", preview.formattedPerKill)
        assertEquals("", preview.perKillSummaryText)
    }

    @Test
    fun testMultiPlacementOrganiserCustomAmountsPreview() {
        val config = TournamentRewardConfig(
            enablePlacementRewards = true,
            placementRewards = mapOf(1 to 5000, 2 to 3000, 3 to 1500, 4 to 500),
            enablePerKillReward = true,
            perKillAc = 50,
            maxEligibleKillsCap = 15,
            notes = "Top 4 squads paid + per-kill bounty"
        )
        val dto = com.example.data.remote.dto.TournamentDto(
            id = "tour-multi-rank",
            title = "Grand Series",
            entryFeeAc = 500,
            prizePoolAc = 10000,
            perKillAc = 50,
            startTime = "2026-11-22T13:30:00Z",
            rewardNotes = config.toJsonString()
        )
        val preview = MatchRewardCalculator.buildPrizePreview(dto.toEntity())
        // Total prize pool must equal the configured placement pool (₹10000) and never add per-kill rewards to it
        assertEquals("₹10000", preview.formattedTotalPrizePool)
        assertEquals(4, preview.placementItems.size)
        assertEquals("1st Place" to "₹5000", preview.placementItems[0].label to preview.placementItems[0].formattedInr)
        assertEquals("2nd Place" to "₹3000", preview.placementItems[1].label to preview.placementItems[1].formattedInr)
        assertEquals("3rd Place" to "₹1500", preview.placementItems[2].label to preview.placementItems[2].formattedInr)
        assertEquals("4th Place" to "₹500", preview.placementItems[3].label to preview.placementItems[3].formattedInr)
        assertEquals("₹50", preview.formattedPerKill)
        assertEquals("Earn ₹50 for every confirmed kill. Maximum 15 kills.", preview.perKillSummaryText)
    }
}
