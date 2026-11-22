package com.example

import com.example.data.remote.SupabaseConfig
import com.example.data.remote.supabase.maskEmail
import com.example.data.remote.supabase.parseAuthErrorMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaXAuthUnitTest {

    @Test
    fun testCleanUrlVariants() {
        assertEquals(
            "https://example-project.supabase.co",
            SupabaseConfig.cleanUrl("https://example-project.supabase.co/rest/v1/")
        )
        assertEquals(
            "https://example-project.supabase.co",
            SupabaseConfig.cleanUrl("https://example-project.supabase.co/rest/v1")
        )
        assertEquals(
            "https://example-project.supabase.co",
            SupabaseConfig.cleanUrl("https://example-project.supabase.co/")
        )
        assertEquals(
            "https://example-project.supabase.co",
            SupabaseConfig.cleanUrl("https://example-project.supabase.co/auth/v1/")
        )
        assertEquals(
            "https://example-project.supabase.co",
            SupabaseConfig.cleanUrl("  https://example-project.supabase.co/rest/v1/  ")
        )
    }

    @Test
    fun testMaskEmail() {
        assertEquals("t***t@example.com", maskEmail("test@example.com"))
        assertEquals("p***r@arenax.in", maskEmail("player@arenax.in"))
        assertEquals("***@***", maskEmail("a@b.com"))
    }

    @Test
    fun testParseAuthErrorMessageForInvalidCredentials() {
        val ex = Exception("invalid_grant: Invalid login credentials")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("Invalid email or password"))
        assertFalse(msg.contains("http"))
        assertFalse(msg.contains("Bearer"))
    }

    @Test
    fun testParseAuthErrorMessageForEmailNotConfirmed() {
        val ex = Exception("email_not_confirmed: Email not confirmed")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("Your email has not been verified yet"))
    }

    @Test
    fun testParseAuthErrorMessageForUserAlreadyExists() {
        val ex = Exception("user_already_exists: User already registered")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("An account with this email address already exists"))
    }

    @Test
    fun testParseAuthErrorMessageForWeakPassword() {
        val ex = Exception("weak_password: Password should contain at least one character of each: abcdefghijklmnopqrstuvwxyz, ABCDEFGHIJKLMNOPQRSTUVWXYZ, 0123456789.: weak_password")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("Password must be at least 6 characters"))
        assertTrue(msg.contains("uppercase"))
        assertTrue(msg.contains("lowercase"))
        assertTrue(msg.contains("number"))
    }

    @Test
    fun testParseAuthErrorMessageForRateLimit() {
        val ex = Exception("over_email_send_rate_limit: Rate limit exceeded")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("Too many requests"))
    }

    @Test
    fun testParseAuthErrorMessageForNetworkFailure() {
        val ex = java.net.UnknownHostException("Unable to resolve host \"example-project.supabase.co\": No address associated with hostname")
        val msg = parseAuthErrorMessage(ex)
        assertTrue(msg.contains("Network connection error"))
        assertFalse(msg.contains("example-project"))
    }

    @Test
    fun testParsePostgrestErrorMessageForInvalidUuid() {
        val ex = Exception("invalid input syntax for type uuid: \"tour_daily_booyah_cup\"")
        val msg = com.example.data.remote.supabase.parsePostgrestErrorMessage(ex)
        assertTrue(msg.contains("Invalid tournament format"))
    }

    @Test
    fun testTournamentIdResolution() {
        assertEquals(
            "4da1837c-e6f7-455d-beb6-d4e42404ea5e",
            com.example.util.TournamentUtils.resolveTournamentId("tour_daily_booyah_cup")
        )
        assertEquals(
            "89748b90-0108-4053-b4d3-a6055e4d5e4c",
            com.example.util.TournamentUtils.resolveTournamentId("tour_ff_scrims_s4")
        )
        assertEquals(
            "eece486b-33d5-4940-9b1e-d7371d68037c",
            com.example.util.TournamentUtils.resolveTournamentId("tour_lone_wolf_duo")
        )
        assertEquals(
            "95cab462-4555-43c0-8d37-8b6838f0444e",
            com.example.util.TournamentUtils.resolveTournamentId("tour_midnight_solo_snipers")
        )
        val validUuid = "12345678-1234-1234-1234-123456789abc"
        assertEquals(validUuid, com.example.util.TournamentUtils.resolveTournamentId(validUuid))
        assertTrue(com.example.util.TournamentUtils.isValidUuid(validUuid))
        assertFalse(com.example.util.TournamentUtils.isValidUuid("tour_daily_booyah_cup"))
    }

    @Test
    fun testSupabaseConfigLiveCredentialsPresent() {
        assertTrue("SUPABASE_URL must be configured in BuildConfig", SupabaseConfig.isUrlConfigured)
        assertTrue("SUPABASE_ANON_KEY must be configured in BuildConfig", SupabaseConfig.isAnonKeyConfigured)
        assertTrue("SupabaseConfig.isLiveConfigured must be true", SupabaseConfig.isLiveConfigured)
        assertTrue(
            "No Supabase config variables should be missing, found: ${SupabaseConfig.getMissingConfigVariables()}",
            SupabaseConfig.getMissingConfigVariables().isEmpty()
        )
    }
}

