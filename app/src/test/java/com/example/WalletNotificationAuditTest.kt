package com.example

import com.example.service.RevoraFirebaseMessagingService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WalletNotificationAuditTest {

    @Test
    fun testValidDestinationsIncludeAdminRoutes() {
        assertEquals("admin_deposits", RevoraFirebaseMessagingService.sanitizeDestination("admin_deposits"))
        assertEquals("admin_withdrawals", RevoraFirebaseMessagingService.sanitizeDestination("admin_withdrawals"))
        assertEquals("wallet", RevoraFirebaseMessagingService.sanitizeDestination("wallet"))
        assertEquals("tournaments", RevoraFirebaseMessagingService.sanitizeDestination("tournaments"))
        assertEquals("home", RevoraFirebaseMessagingService.sanitizeDestination("unknown_random_destination"))
    }

    @Test
    fun testNotificationDeduplicationProtection() {
        RevoraFirebaseMessagingService.resetDeduplicationCacheForTesting()
        val notifId = "dep_test_unique_id_123"

        // First presentation must succeed
        val firstAttempt = RevoraFirebaseMessagingService.markNotificationDisplayedOnce(notifId)
        assertTrue("First notification arrival must be permitted", firstAttempt)

        // Duplicate presentation with same ID must be blocked
        val duplicateAttempt = RevoraFirebaseMessagingService.markNotificationDisplayedOnce(notifId)
        assertFalse("Duplicate notification presentation must be blocked by deduplication cache", duplicateAttempt)
    }

    @Test
    fun testNotificationSanitizationProtectsSecrets() {
        val rawBody = "Your payout OTP: 984123 for UPI withdrawal"
        val sanitized = RevoraFirebaseMessagingService.sanitizeNotificationText(rawBody)
        assertTrue("Sensitive words must be masked", sanitized.contains("[Hidden for Security]"))
        assertFalse("Raw OTP/secret must not appear in plain text", sanitized.contains("984123"))
    }

    @Test
    fun testDepositAndWithdrawalTriggerMigrationIntegrity() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val migrationFile = File(projectRoot, "supabase/migrations/20261107_revora_deposit_withdrawal_notifications.sql")
        assertTrue("20261107_revora_deposit_withdrawal_notifications.sql must exist", migrationFile.exists())

        val sql = migrationFile.readText()

        // 0. Live production schema & security compatibility checks
        assertFalse("Must not reference nonexistent users.is_banned column", sql.contains("WHERE role = 'ADMIN' AND is_banned"))
        assertTrue("Must query admins using WHERE role = 'ADMIN'", sql.contains("SELECT id FROM public.users WHERE role = 'ADMIN'"))
        assertFalse("Must not reference nonexistent NEW.receiving_upi_id", sql.contains("NEW.receiving_upi_id"))
        assertFalse("Must not leak NEW.upi_id in notification bodies", sql.contains("NEW.upi_id"))
        assertFalse("Must not leak raw NEW.rejection_reason in notification bodies", sql.contains("NEW.rejection_reason"))
        assertFalse("Must not perform unnecessary DROP TRIGGER", sql.contains("DROP TRIGGER"))

        // 1. User Deposit submission notification check
        assertTrue("Must include WALLET_DEPOSIT_SUBMITTED", sql.contains("WALLET_DEPOSIT_SUBMITTED"))
        assertTrue("Must include 'Deposit Request Submitted'", sql.contains("Deposit Request Submitted"))
        assertTrue("Must enqueue with destination 'wallet' for user deposit", sql.contains("p_destination := 'wallet'"))
        assertTrue("Must include deposit_submitted idempotency key", sql.contains("deposit_submitted:' || NEW.id::text"))

        // 2. Admin Deposit pending notification check
        assertTrue("Must include ADMIN_DEPOSIT_PENDING", sql.contains("ADMIN_DEPOSIT_PENDING"))
        assertTrue("Must include 'New Deposit Request Received'", sql.contains("New Deposit Request Received"))
        assertTrue("Must route to 'admin_deposits'", sql.contains("p_destination := 'admin_deposits'"))
        assertTrue("Must include admin_deposit_pending idempotency key", sql.contains("admin_deposit_pending:' || NEW.id::text"))

        // 3. User Withdrawal submission notification check
        assertTrue("Must include WALLET_WITHDRAWAL_SUBMITTED", sql.contains("WALLET_WITHDRAWAL_SUBMITTED"))
        assertTrue("Must include 'Withdrawal Request Submitted'", sql.contains("Withdrawal Request Submitted"))
        assertTrue("Must include withdrawal_submitted idempotency key", sql.contains("withdrawal_submitted:' || NEW.id::text"))

        // 4. Admin Withdrawal pending notification check
        assertTrue("Must include ADMIN_WITHDRAWAL_PENDING", sql.contains("ADMIN_WITHDRAWAL_PENDING"))
        assertTrue("Must include 'New Withdrawal Request Received'", sql.contains("New Withdrawal Request Received"))
        assertTrue("Must route to 'admin_withdrawals'", sql.contains("p_destination := 'admin_withdrawals'"))
        assertTrue("Must include admin_withdrawal_pending idempotency key", sql.contains("admin_withdrawal_pending:' || NEW.id::text"))

        // 5. Admin Action: Approval, Processing, Completion, and Safe Rejection status updates
        assertTrue("Must include WALLET_DEPOSIT_APPROVED", sql.contains("WALLET_DEPOSIT_APPROVED"))
        assertTrue("Must include WALLET_DEPOSIT_REJECTED", sql.contains("WALLET_DEPOSIT_REJECTED"))
        assertTrue("Must include generic safe deposit rejection body", sql.contains("Your deposit request was declined. Open Revora Wallet for details."))
        assertTrue("Must include WALLET_WITHDRAWAL_PROCESSING", sql.contains("WALLET_WITHDRAWAL_PROCESSING"))
        assertTrue("Must include withdrawal_processing idempotency key", sql.contains("withdrawal_processing:' || NEW.id::text"))
        assertTrue("Must include WALLET_WITHDRAWAL_COMPLETED", sql.contains("WALLET_WITHDRAWAL_COMPLETED"))
        assertTrue("Must include WALLET_WITHDRAWAL_REJECTED", sql.contains("WALLET_WITHDRAWAL_REJECTED"))
        assertTrue("Must include generic safe withdrawal rejection body", sql.contains("Your withdrawal request was declined. Open Revora Wallet for details."))
    }
}
