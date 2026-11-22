package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.getPresetForMatchMode
import com.example.ui.screens.APPROVED_SQUAD_ROLES
import com.example.ui.screens.APPROVED_V21_MATCH_MODES
import com.example.ui.screens.ControlCenterSection
import com.example.ui.screens.categorizeTournamentStatusV21
import com.example.ui.theme.RevoraIcons
import com.example.ui.theme.V2DarkBackground
import com.example.ui.theme.V2DarkDivider
import com.example.ui.theme.V2DarkPlaceholder
import com.example.ui.theme.V2DarkPrimaryBlue
import com.example.ui.theme.V2DarkSurface
import com.example.ui.theme.V2DarkTextPrimary
import com.example.ui.theme.V2DarkTextSecondary
import com.example.ui.theme.V2LightBackground
import com.example.ui.theme.V2LightButtonText
import com.example.ui.theme.V2LightDivider
import com.example.ui.theme.V2LightPlaceholder
import com.example.ui.theme.V2LightPrimaryBlue
import com.example.ui.theme.V2LightSurface
import com.example.ui.theme.V2LightTextPrimary
import com.example.ui.theme.V2LightTextSecondary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RevoraV21UpgradeTest {

    @Test
    fun testV21DesignSystemColorTokensExactMatch() {
        // Light Mode Tokens
        assertEquals(Color(0xFFFFFFFF), V2LightBackground)
        assertEquals(Color(0xFFFAFAFA), V2LightSurface)
        assertEquals(Color(0xFF262626), V2LightTextPrimary)
        assertEquals(Color(0xFF595959), V2LightTextSecondary)
        assertEquals(Color(0xFF737373), V2LightPlaceholder)
        assertEquals(Color(0xFFDBDBDB), V2LightDivider)
        assertEquals(Color(0xFF0095F6), V2LightPrimaryBlue)
        assertEquals(Color(0xFFFFFFFF), V2LightButtonText)

        // Dark Mode Tokens
        assertEquals(Color(0xFF121212), V2DarkBackground)
        assertEquals(Color(0xFF1E1E1E), V2DarkSurface)
        assertEquals(Color(0xFFFFFFFF), V2DarkTextPrimary)
        assertEquals(Color(0xFFD0D0D0), V2DarkTextSecondary)
        assertEquals(Color(0xFFA3A3A3), V2DarkPlaceholder)
        assertEquals(Color(0xFF383838), V2DarkDivider)
        assertEquals(Color(0xFF168FF0), V2DarkPrimaryBlue)
    }

    @Test
    fun testApproved14MatchModesExcludeBrSurvival2() {
        assertEquals(14, APPROVED_V21_MATCH_MODES.size)
        assertFalse(APPROVED_V21_MATCH_MODES.any { it.equals("BR Survival 2", ignoreCase = true) })

        val expectedModes = listOf(
            "BR Full Map",
            "BR Survival",
            "BR Rush",
            "Only UMP",
            "Free Match",
            "CS 1v1",
            "CS 2v2",
            "CS 4v4",
            "CS 1 Tap",
            "CS Match",
            "Lone Wolf 1v1",
            "Lone Wolf 2v2",
            "Lone Wolf Duos",
            "Lone Wolf Headshot"
        )
        assertEquals(expectedModes, APPROVED_V21_MATCH_MODES)

        APPROVED_V21_MATCH_MODES.forEach { mode ->
            assertNotNull(RevoraIcons.iconForMatchMode(mode))
        }
    }

    @Test
    fun testTournamentStatusCategorizationStrictSeparation() {
        assertEquals("CURRENT_LIVE", categorizeTournamentStatusV21("ONGOING"))
        assertEquals("CURRENT_LIVE", categorizeTournamentStatusV21("LIVE"))
        assertEquals("UPCOMING", categorizeTournamentStatusV21("REGISTRATION_OPEN"))
        assertEquals("UPCOMING", categorizeTournamentStatusV21("UPCOMING"))
        assertEquals("COMPLETED", categorizeTournamentStatusV21("COMPLETED"))
        assertEquals("COMPLETED", categorizeTournamentStatusV21("FINISHED"))
        assertEquals("CANCELLED", categorizeTournamentStatusV21("CANCELLED"))
        assertEquals("CANCELLED", categorizeTournamentStatusV21("ABANDONED"))
        assertEquals("CANCELLED", categorizeTournamentStatusV21("DELETED"))
    }

    @Test
    fun testSquadRolesAndControlCenterRolePermissions() {
        val roles = listOf("Assault", "Rush", "Sniper", "Support", "IGL")
        roles.forEach { role ->
            assertTrue(APPROVED_SQUAD_ROLES.contains(role))
            assertNotNull(RevoraIcons.iconForPlayerRole(role))
        }

        val organizerSections = ControlCenterSection.entries.filter { !it.adminOnly }
        assertTrue(organizerSections.contains(ControlCenterSection.TOURNAMENTS))
        assertTrue(organizerSections.contains(ControlCenterSection.CHAMPIONSHIPS))
        assertTrue(organizerSections.contains(ControlCenterSection.RESULTS))
        assertFalse(organizerSections.contains(ControlCenterSection.WALLET))
        assertFalse(organizerSections.contains(ControlCenterSection.AUDIT))
    }

    @Test
    fun testGlobalImageNormalizationAndRuntimeRegistries() {
        // Relative paths normalize to public Supabase storage URLs with encoded spaces
        val normalizedBanner = SupabaseConfig.normalizeStoragePublicUrl("banners/revora championship 1.png")
        assertTrue(normalizedBanner.startsWith("https://"))
        assertTrue(normalizedBanner.contains("/storage/v1/object/public/arenax-assets/banners/revora%20championship%201.png"))

        // Local device URIs are rejected by normalizeStoragePublicUrl
        assertEquals("", SupabaseConfig.normalizeStoragePublicUrl("content://media/external/images/media/42"))

        // Runtime User Avatar & Team Logo registries resolve by ID and name
        SupabaseConfig.registerUserAvatar("user-99", "ALPHA_IGL", "avatars/alpha_dp.png")
        val resolvedAvatar = SupabaseConfig.getUserAvatar("user-99", null)
        assertTrue(resolvedAvatar.contains("avatars/alpha_dp.png"))
        assertEquals(resolvedAvatar, SupabaseConfig.getUserAvatar(null, "alpha_igl"))

        SupabaseConfig.registerTeamLogo("team-77", "Revora Titans", "team-logos/titans.png")
        val resolvedLogo = SupabaseConfig.getTeamLogo("team-77", null)
        assertTrue(resolvedLogo.contains("team-logos/titans.png"))
        assertEquals(resolvedLogo, SupabaseConfig.getTeamLogo(null, "revora titans"))
    }

    @Test
    fun testModeSpecificTournamentConfigurationPresets() {
        val cs1TapPreset = getPresetForMatchMode("CS 1 Tap")
        assertEquals("CS 1 Tap", cs1TapPreset.canonicalMode)
        assertTrue(cs1TapPreset.headShotOnly)
        assertTrue(cs1TapPreset.unlimitedAmmo)

        val loneWolfHsPreset = getPresetForMatchMode("Lone Wolf Headshot")
        assertEquals("Lone Wolf Headshot", loneWolfHsPreset.canonicalMode)
        assertEquals("Iron Cage", loneWolfHsPreset.defaultMap)
        assertTrue(loneWolfHsPreset.headShotOnly)

        val onlyUmpPreset = getPresetForMatchMode("Only UMP")
        assertEquals("Only UMP", onlyUmpPreset.canonicalMode)
        assertTrue(onlyUmpPreset.restrictedWeapon.contains("UMP", ignoreCase = true))

        val brSquadPreset = getPresetForMatchMode("BR Squad")
        assertEquals(4, brSquadPreset.defaultTeamSize)
        assertEquals(12, brSquadPreset.defaultMaxSlots)
    }

    @Test
    fun testV22PersonalChatPrivacyAndDeterministicChannelId() {
        // Symmetry: User A -> User B produces the exact same private channel ID as User B -> User A
        val channelAB = SupabaseConfig.buildDirectChannelId("Alpha_IGL", "Bravo_Sniper")
        val channelBA = SupabaseConfig.buildDirectChannelId("Bravo_Sniper", "Alpha_IGL")
        assertEquals("dm_alpha_igl__bravo_sniper", channelAB)
        assertEquals(channelAB, channelBA)

        // Participant authorization: Only Alpha_IGL and Bravo_Sniper can access this channel
        assertTrue(SupabaseConfig.isAuthorizedForDirectChannel(channelAB, "user-alpha", "Alpha_IGL"))
        assertTrue(SupabaseConfig.isAuthorizedForDirectChannel(channelAB, "user-bravo", "Bravo_Sniper"))

        // Third user Charlie is strictly blocked from reading or sending to Alpha & Bravo's private channel
        assertFalse(SupabaseConfig.isAuthorizedForDirectChannel(channelAB, "user-charlie", "Charlie_Rush"))

        // Peer extraction resolves the other participant accurately
        assertEquals(
            "bravo_sniper",
            SupabaseConfig.extractPeerFromDirectChannel(channelAB, "user-alpha", "Alpha_IGL")
        )
        assertEquals(
            "alpha_igl",
            SupabaseConfig.extractPeerFromDirectChannel(channelAB, "user-bravo", "Bravo_Sniper")
        )
    }

    @Test
    fun testV22FindYourSquadIndependentSquareCardConfigsAndPairedNavIcons() {
        SupabaseConfig.updateFindATeamCardConfig("squad_cards/find_team_square.png", true)
        SupabaseConfig.updateRecruitPlayersCardConfig("squad_cards/recruit_players_square.png", true)

        assertTrue(SupabaseConfig.findATeamCardImageUrl.value.contains("squad_cards/find_team_square.png"))
        assertTrue(SupabaseConfig.findATeamCardActive.value)
        assertTrue(SupabaseConfig.recruitPlayersCardImageUrl.value.contains("squad_cards/recruit_players_square.png"))
        assertTrue(SupabaseConfig.recruitPlayersCardActive.value)

        // Paired Outlined (inactive) and Filled (active) 5-destination navigation icons exist
        assertNotNull(RevoraIcons.Home)
        assertNotNull(RevoraIcons.HomeOutlined)
        assertNotNull(RevoraIcons.Matches)
        assertNotNull(RevoraIcons.MatchesOutlined)
        assertNotNull(RevoraIcons.Chat)
        assertNotNull(RevoraIcons.ChatOutlined)
        assertNotNull(RevoraIcons.Wallet)
        assertNotNull(RevoraIcons.WalletOutlined)
        assertNotNull(RevoraIcons.Profile)
        assertNotNull(RevoraIcons.ProfileOutlined)
    }
}

