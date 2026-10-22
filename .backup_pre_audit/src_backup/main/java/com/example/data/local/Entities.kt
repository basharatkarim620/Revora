package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val username: String,
    val email: String,
    val freeFireIgn: String, // Free Fire In-Game Name
    val freeFireUid: String, // Free Fire UID
    val preferredMode: String = "SQUAD", // SOLO, DUO, SQUAD
    val teamName: String = "",
    val role: String = "PLAYER", // Server-enforced role: PLAYER, ORGANIZER, ADMIN
    val walletBalance: Double = 0.0,
    val booyahCount: Int = 0,
    val totalMatches: Int = 0,
    val totalKills: Int = 0,
    val avatarUrl: String = "",
    val isLoggedIn: Boolean = true,
    val mobileNumber: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tournaments")
data class TournamentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val game: String = "Free Fire",
    val mode: String, // SOLO, DUO, SQUAD
    val mapName: String, // Bermuda, Purgatory, Kalahari, Alpine, NexTerra
    val entryFee: Double, // 0.0 for Free
    val prizePool: Double,
    val firstPrize: Double,
    val secondPrize: Double,
    val perKillPrize: Double = 0.0, // Legacy display alias
    val maxSlots: Int,
    val registeredSlots: Int,
    val status: String, // DRAFT, REGISTRATION_OPEN, REGISTRATION_CLOSED, ONGOING, COMPLETED, CANCELLED
    val matchTimeMillis: Long,
    val registrationDeadlineMillis: Long,
    val registrationOpenMillis: Long = System.currentTimeMillis(),
    val rules: String,
    val format: String,
    val roomId: String? = null,
    val roomPassword: String? = null,
    val roomReleased: Boolean = false,
    val organizerName: String = "Revora Official",
    val organizerId: String = "org_official",
    val description: String = "",
    val refundPolicy: String = "Full refund if tournament is cancelled by organizer.",
    val bannerUrl: String = "",
    // Section 3: Per-Kill Reward Configuration
    val enablePerKillReward: Boolean = false,
    val rewardPerKill: Double = 0.0, // Numeric amount in INR
    val rewardScope: String = "PLAYER", // PLAYER or TEAM
    val rewardCapKills: Int = 20, // Max eligible kills cap
    val rewardNotes: String = "Potential reward calculated per verified kill up to cap."
)

@Entity(tableName = "home_banners")
data class HomeBannerEntity(
    @PrimaryKey val id: String,
    val imageUrl: String,
    val title: String,
    val subtitle: String = "",
    val prizePoolAc: Int = 0,
    val entryFeeAc: Int = 0,
    val targetTournamentId: String = "",
    val displayOrder: Int = 0,
    val isActive: Boolean = true
) {
    val destinationType: String
        get() {
            val raw = targetTournamentId.trim()
            return when {
                raw.startsWith("WHATSAPP:", ignoreCase = true) -> "WHATSAPP"
                raw.startsWith("TELEGRAM:", ignoreCase = true) -> "TELEGRAM"
                raw.startsWith("YOUTUBE:", ignoreCase = true) -> "YOUTUBE"
                raw.startsWith("HTTPS:", ignoreCase = true) -> "HTTPS"
                raw.startsWith("TOURNAMENT:", ignoreCase = true) -> "TOURNAMENT"
                raw.contains("wa.me", ignoreCase = true) || raw.contains("whatsapp.com", ignoreCase = true) -> "WHATSAPP"
                raw.contains("t.me", ignoreCase = true) || raw.contains("telegram.", ignoreCase = true) -> "TELEGRAM"
                raw.contains("youtube.com", ignoreCase = true) || raw.contains("youtu.be", ignoreCase = true) -> "YOUTUBE"
                raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true) -> "HTTPS"
                raw.isNotBlank() -> "TOURNAMENT"
                else -> "NONE"
            }
        }

    val destinationValue: String
        get() {
            val raw = targetTournamentId.trim()
            val prefixes = listOf("WHATSAPP:", "TELEGRAM:", "YOUTUBE:", "HTTPS:", "TOURNAMENT:")
            for (prefix in prefixes) {
                if (raw.startsWith(prefix, ignoreCase = true)) {
                    return raw.substring(prefix.length).trim()
                }
            }
            return raw
        }

    companion object {
        fun encodeDestination(type: String, value: String): String {
            val cleanVal = value.trim()
            if (cleanVal.isEmpty()) return ""
            return when (type.uppercase()) {
                "WHATSAPP" -> "WHATSAPP:$cleanVal"
                "TELEGRAM" -> "TELEGRAM:$cleanVal"
                "YOUTUBE" -> "YOUTUBE:$cleanVal"
                "HTTPS", "URL" -> "HTTPS:$cleanVal"
                "TOURNAMENT" -> cleanVal
                else -> cleanVal
            }
        }
    }
}

@Entity(tableName = "tournament_matches")
data class TournamentMatchEntity(
    @PrimaryKey val id: String,
    val tournamentId: String,
    val matchNumber: Int,
    val roundNumber: Int,
    val name: String, // e.g. "Match 1 — Bermuda Scrim"
    val mapName: String,
    val matchDateMillis: Long,
    val startTimeMillis: Long,
    val expectedEndTimeMillis: Long? = null,
    val checkInDeadlineMillis: Long? = null,
    val status: String = "SCHEDULED", // SCHEDULED, LIVE, COMPLETED, CANCELLED, RESCHEDULED
    val notes: String = "",
    // Custom Room Management for this match
    val roomId: String? = null,
    val roomPassword: String? = null,
    val roomCreationStatus: String = "PENDING", // PENDING, CREATED, READY, CLOSED
    val roomOpeningTimeMillis: Long? = null,
    val isRoomPublished: Boolean = false,
    // Per-match per-kill override
    val overridePerKill: Boolean = false,
    val matchRewardPerKill: Double = 0.0
)

@Entity(tableName = "registrations")
data class RegistrationEntity(
    @PrimaryKey val id: String,
    val tournamentId: String,
    val userId: String,
    val playerIgn: String,
    val playerUid: String,
    val teamName: String,
    val teammateIgnList: String, // Comma-separated
    val entryFeePaid: Double,
    val paymentStatus: String, // FREE, PAID, PENDING, FAILED
    val transactionRef: String,
    val registeredAt: Long,
    val status: String = "CONFIRMED",
    val slotNumber: Int
)

@Entity(tableName = "teams")
data class TeamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val tag: String,
    val leaderUserId: String,
    val leaderIgn: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "team_members")
data class TeamMemberEntity(
    @PrimaryKey val id: String,
    val teamId: String,
    val userId: String,
    val ign: String,
    val uid: String,
    val role: String = "MEMBER" // LEADER, MEMBER
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val channelType: String, // TEAM, SUPPORT
    val channelId: String, // teamId or ticketId
    val senderId: String,
    val senderName: String,
    val senderRole: String, // PLAYER, ORGANIZER, ADMIN
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSystemMessage: Boolean = false,
    val zegoMessageId: String? = null
)

@Entity(tableName = "support_tickets")
data class SupportTicketEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val userName: String,
    val category: String, // Tournament Registration, Payment Problem, Match Schedule, Room Dispute, Other
    val title: String,
    val description: String,
    val status: String = "OPEN", // OPEN, IN_PROGRESS, RESOLVED
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tournament_results")
data class TournamentResultEntity(
    @PrimaryKey val id: String,
    val tournamentId: String,
    val matchId: String? = null,
    val rank: Int,
    val teamOrPlayerName: String,
    val kills: Int,
    val placementPoints: Int,
    val totalPoints: Int,
    val prizeWon: Double,
    val isBooyah: Boolean = false,
    // Per-kill reward results
    val eligibleKills: Int = 0,
    val perKillRate: Double = 0.0,
    val calculatedKillReward: Double = 0.0,
    val verificationStatus: String = "VERIFIED", // PENDING_REVIEW, VERIFIED, DISPUTED
    val payoutStatus: String = "CALCULATED" // CALCULATED, APPROVED, PAID
)

// ============================================================================
// WALLET AND VIRTUAL COIN ECONOMY (Revora Coins — AC)
// ============================================================================

@Entity(tableName = "wallet_accounts")
data class WalletAccountEntity(
    @PrimaryKey val id: String, // UUID
    val userId: String,
    val currencyCode: String = "AC",
    val availableBalance: Int = 0, // In Revora Coins (AC)
    val pendingBalance: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallet_ledger")
data class WalletLedgerEntity(
    @PrimaryKey val id: String, // UUID
    val userId: String,
    val walletAccountId: String,
    val transactionType: String, // DEPOSIT, DEPOSIT_COIN_CREDIT, TOURNAMENT_ENTRY, TOURNAMENT_PRIZE, PER_KILL_REWARD, REFUND, ADMIN_CREDIT, ADMIN_DEBIT, REVERSAL, FAILED
    val direction: String, // CREDIT, DEBIT
    val amount: Int, // Strictly positive integer Revora Coins
    val currencyCode: String = "AC",
    val status: String = "COMPLETED", // PENDING, COMPLETED, FAILED, REVERSED
    val idempotencyKey: String,
    val referenceType: String, // DEPOSIT, REGISTRATION, TOURNAMENT_RESULT, REFUND, ADMIN
    val referenceId: String,
    val description: String,
    val metadata: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val processedAt: Long? = System.currentTimeMillis()
)

@Entity(tableName = "wallet_deposits")
data class WalletDepositEntity(
    @PrimaryKey val id: String, // UUID or DEP-xxx
    val userId: String,
    val userFullName: String = "",
    val userIgn: String = "",
    val amountInrPaise: Long, // Exact integer INR amount in paise (e.g. 5000 = ₹50)
    val coinAmount: Int, // e.g. 500 AC
    val conversionRateSnapshot: Int = 10, // 1 INR = 10 AC
    val paymentProvider: String = "MANUAL_UPI",
    val providerOrderId: String = "",
    val providerPaymentId: String? = null,
    val idempotencyKey: String,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val utrNumber: String = "", // 12-digit UPI reference number
    val payerUpiId: String = "", // Payer's UPI ID (optional)
    val paymentTime: Long = System.currentTimeMillis(),
    val screenshotUri: String? = null,
    val rejectionReason: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallet_withdrawals")
data class WalletWithdrawalEntity(
    @PrimaryKey val id: String, // WTH-xxx
    val userId: String,
    val userFullName: String = "",
    val userIgn: String = "",
    val coinAmount: Int, // e.g. 500 AC
    val amountInr: Double, // e.g. 50.0
    val receivingUpiId: String, // Player's receiving UPI ID
    val status: String = "PENDING", // PENDING, PROCESSING, COMPLETED, REJECTED
    val payoutReference: String? = null, // Admin UPI UTR upon payment
    val rejectionReason: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Long? = null,
    val idempotencyKey: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallet_settings")
data class WalletSettingsEntity(
    @PrimaryKey val id: String = "default",
    val conversionRate: Int = 10, // 1 INR = 10 AC
    val minDepositInr: Int = 10,
    val maxDepositInr: Int = 5000,
    val minWithdrawalAc: Int = 100, // 100 AC = ₹10
    val maxWithdrawalAc: Int = 10000, // 10000 AC = ₹1000
    val isDepositEnabled: Boolean = true,
    val isWithdrawalEnabled: Boolean = true,
    val isCoinEntryEnabled: Boolean = true,
    val isRewardCreditEnabled: Boolean = true,
    val adminUpiId: String = "revora.esports@upi",
    val adminPayeeName: String = "Revora Esports Gaming Private Limited",
    val adminUpiQrUrl: String = "",
    val paymentInstructions: String = "1. Open any UPI App (GPay, PhonePe, Paytm, BHIM, Cred).\n2. Send the exact deposit amount to the Admin UPI ID or scan QR.\n3. Note down the 12-digit UTR / UPI Transaction Reference Number.\n4. Enter the UTR number and submit for verification.",
    val currencyName: String = "Revora Coins",
    val currencyCode: String = "AC",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "refund_requests")
data class RefundRequestEntity(
    @PrimaryKey val id: String, // UUID
    val userId: String,
    val tournamentId: String,
    val tournamentName: String,
    val registrationId: String,
    val amountAc: Int,
    val reason: String,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED, REFUNDED
    val reviewedBy: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)


