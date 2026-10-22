package com.example.data.remote.dto

import com.example.data.local.ChatMessageEntity
import com.example.data.local.RefundRequestEntity
import com.example.data.local.RegistrationEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.TeamEntity
import com.example.data.local.TeamMemberEntity
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletAccountEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletLedgerEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.util.DateTimeUtils
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    @SerialName("id") val id: String,
    @SerialName("email") val email: String = "",
    @SerialName("full_name") val fullName: String? = "",
    @SerialName("username") val username: String? = "",
    @SerialName("free_fire_ign") val freeFireIgn: String? = "",
    @SerialName("free_fire_uid") val freeFireUid: String? = "",
    @SerialName("preferred_mode") val preferredMode: String? = "SQUAD",
    @SerialName("team_name") val teamName: String? = "",
    @SerialName("role") val role: String? = "PLAYER",
    @SerialName("wallet_balance") val walletBalance: Int? = 0,
    @SerialName("booyah_count") val booyahCount: Int? = 0,
    @SerialName("total_matches") val totalMatches: Int? = 0,
    @SerialName("total_kills") val totalKills: Int? = 0,
    @SerialName("avatar_url") val avatarUrl: String? = "",
    @SerialName("mobile_number") val mobileNumber: String? = "",
    @SerialName("created_at") val createdAt: String? = "",
    @SerialName("updated_at") val updatedAt: String? = ""
) {
    fun toEntity(isLoggedIn: Boolean = false): UserEntity {
        val rawTeam = teamName.orEmpty().trim()
        val sanitizedTeam = if (
            rawTeam.equals("Team Phoenix", ignoreCase = true) ||
            rawTeam.equals("apex eSports", ignoreCase = true) ||
            rawTeam.equals("Team Apex", ignoreCase = true)
        ) "" else rawTeam
        return UserEntity(
            id = id,
            fullName = fullName.orEmpty(),
            username = username.orEmpty().ifBlank { email.substringBefore('@') },
            email = email,
            freeFireIgn = freeFireIgn.orEmpty(),
            freeFireUid = freeFireUid.orEmpty(),
            preferredMode = preferredMode ?: "SQUAD",
            teamName = sanitizedTeam,
            role = role ?: "PLAYER",
            walletBalance = ((walletBalance ?: 0).toDouble() / 10.0), // 10 AC = 1 INR
            booyahCount = booyahCount ?: 0,
            totalMatches = totalMatches ?: 0,
            totalKills = totalKills ?: 0,
            avatarUrl = avatarUrl.orEmpty(),
            isLoggedIn = isLoggedIn,
            mobileNumber = mobileNumber.orEmpty(),
            createdAt = DateTimeUtils.parseIsoUTC(createdAt)
        )
    }
}

@Serializable
data class TournamentDto(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("game_mode") val gameMode: String = "SQUAD",
    @SerialName("map") val map: String = "BERMUDA",
    @SerialName("match_type") val matchType: String = "BATTLE_ROYALE",
    @SerialName("entry_fee_ac") val entryFeeAc: Int = 0,
    @SerialName("prize_pool_ac") val prizePoolAc: Int = 0,
    @SerialName("per_kill_ac") val perKillAc: Int = 0,
    @SerialName("max_slots") val maxSlots: Int = 48,
    @SerialName("registered_slots") val registeredSlots: Int = 0,
    @SerialName("status") val status: String = "UPCOMING",
    @SerialName("start_time") val startTime: String,
    @SerialName("room_id") val roomId: String = "",
    @SerialName("room_password") val roomPassword: String = "",
    @SerialName("room_released") val roomReleased: Boolean = false,
    @SerialName("rules") val rules: String = "",
    @SerialName("banner_url") val bannerUrl: String = "",
    @SerialName("reward_notes") val rewardNotes: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(): TournamentEntity {
        val matchTime = DateTimeUtils.parseIsoUTC(startTime)
        return TournamentEntity(
            id = id,
            name = title,
            game = "Free Fire",
            mode = gameMode,
            mapName = map,
            entryFee = (entryFeeAc.toDouble() / 10.0),
            prizePool = (prizePoolAc.toDouble() / 10.0),
            firstPrize = (prizePoolAc.toDouble() / 10.0) * 0.6,
            secondPrize = (prizePoolAc.toDouble() / 10.0) * 0.25,
            perKillPrize = (perKillAc.toDouble() / 10.0),
            maxSlots = maxSlots,
            registeredSlots = registeredSlots,
            status = when (status) {
                "UPCOMING" -> "REGISTRATION_OPEN"
                else -> status
            },
            matchTimeMillis = matchTime,
            registrationDeadlineMillis = maxOf(0L, matchTime - 15 * 60 * 1000L),
            registrationOpenMillis = DateTimeUtils.parseIsoUTC(createdAt),
            rules = rules.ifEmpty { "1. Emulators are strictly prohibited.\n2. Hacks or scripts result in immediate ban.\n3. Be in custom room 10 mins before match." },
            format = "Single Match / Battle Royale",
            roomId = roomId.ifEmpty { null },
            roomPassword = roomPassword.ifEmpty { null },
            roomReleased = roomReleased,
            organizerName = "Revora Official",
            organizerId = "org_official",
            description = rewardNotes,
            refundPolicy = "Full refund if tournament is cancelled by organizer.",
            bannerUrl = bannerUrl,
            enablePerKillReward = perKillAc > 0,
            rewardPerKill = (perKillAc.toDouble() / 10.0),
            rewardScope = "PLAYER",
            rewardCapKills = 20,
            rewardNotes = rewardNotes.ifEmpty { "Earn ${perKillAc} AC per verified kill." }
        )
    }
}

@Serializable
data class HomeBannerDto(
    @SerialName("id") val id: String,
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("subtitle") val subtitle: String = "",
    @SerialName("prize_pool_ac") val prizePoolAc: Int = 0,
    @SerialName("entry_fee_ac") val entryFeeAc: Int = 0,
    @SerialName("target_tournament_id") val targetTournamentId: String? = null,
    @SerialName("action_type") val actionType: String? = null,
    @SerialName("action_url") val actionUrl: String? = null,
    @SerialName("display_order") val displayOrder: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true
) {
    fun toEntity(): com.example.data.local.HomeBannerEntity {
        val resolvedTarget = when {
            !actionType.isNullOrBlank() && !actionUrl.isNullOrBlank() ->
                com.example.data.local.HomeBannerEntity.encodeDestination(actionType, actionUrl)
            !targetTournamentId.isNullOrBlank() -> targetTournamentId
            !actionUrl.isNullOrBlank() -> actionUrl
            else -> ""
        }
        return com.example.data.local.HomeBannerEntity(
            id = id,
            imageUrl = imageUrl,
            title = title,
            subtitle = subtitle,
            prizePoolAc = prizePoolAc,
            entryFeeAc = entryFeeAc,
            targetTournamentId = resolvedTarget,
            displayOrder = displayOrder,
            isActive = isActive
        )
    }
}

@Serializable
data class TournamentMatchDto(
    @SerialName("id") val id: String,
    @SerialName("tournament_id") val tournamentId: String,
    @SerialName("match_number") val matchNumber: Int = 1,
    @SerialName("map_name") val mapName: String = "BERMUDA",
    @SerialName("status") val status: String = "PENDING",
    @SerialName("room_id") val roomId: String = "",
    @SerialName("room_password") val roomPassword: String = "",
    @SerialName("start_time") val startTime: String,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): TournamentMatchEntity {
        val startMillis = DateTimeUtils.parseIsoUTC(startTime)
        return TournamentMatchEntity(
            id = id,
            tournamentId = tournamentId,
            matchNumber = matchNumber,
            roundNumber = 1,
            name = "Match $matchNumber — $mapName",
            mapName = mapName,
            matchDateMillis = startMillis,
            startTimeMillis = startMillis,
            expectedEndTimeMillis = startMillis + 25 * 60 * 1000L,
            checkInDeadlineMillis = maxOf(0L, startMillis - 10 * 60 * 1000L),
            status = when (status) {
                "PENDING" -> "SCHEDULED"
                "FINISHED" -> "COMPLETED"
                "ABANDONED" -> "CANCELLED"
                else -> status
            },
            notes = "",
            roomId = roomId.ifEmpty { null },
            roomPassword = roomPassword.ifEmpty { null },
            roomCreationStatus = if (roomId.isNotEmpty()) "READY" else "PENDING",
            roomOpeningTimeMillis = maxOf(0L, startMillis - 15 * 60 * 1000L),
            isRoomPublished = roomId.isNotEmpty()
        )
    }
}

@Serializable
data class RegistrationDto(
    @SerialName("id") val id: String,
    @SerialName("tournament_id") val tournamentId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("team_name") val teamName: String = "",
    @SerialName("ign") val ign: String = "",
    @SerialName("game_uid") val gameUid: String = "",
    @SerialName("contact_phone") val contactPhone: String = "",
    @SerialName("slot_number") val slotNumber: Int = 1,
    @SerialName("status") val status: String = "CONFIRMED",
    @SerialName("payment_status") val paymentStatus: String = "COMPLETED",
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): RegistrationEntity {
        return RegistrationEntity(
            id = id,
            tournamentId = tournamentId,
            userId = userId,
            playerIgn = ign,
            playerUid = gameUid,
            teamName = teamName.ifEmpty { "Squad $ign" },
            teammateIgnList = contactPhone,
            entryFeePaid = 0.0,
            paymentStatus = paymentStatus,
            transactionRef = id.take(8),
            registeredAt = DateTimeUtils.parseIsoUTC(createdAt),
            status = status,
            slotNumber = slotNumber
        )
    }
}

@Serializable
data class TeamDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("tag") val tag: String = "",
    @SerialName("logo_url") val logoUrl: String = "",
    @SerialName("leader_user_id") val leaderUserId: String,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(leaderIgn: String = ""): TeamEntity {
        return TeamEntity(
            id = id,
            name = name,
            tag = tag,
            leaderUserId = leaderUserId,
            leaderIgn = leaderIgn,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt)
        )
    }
}

@Serializable
data class TeamMemberDto(
    @SerialName("id") val id: String,
    @SerialName("team_id") val teamId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("role") val role: String = "MEMBER",
    @SerialName("joined_at") val joinedAt: String = ""
) {
    fun toEntity(ign: String = "", uid: String = ""): TeamMemberEntity {
        return TeamMemberEntity(
            id = id,
            teamId = teamId,
            userId = userId,
            ign = ign,
            uid = uid,
            role = role
        )
    }
}

@Serializable
data class ChatMessageDto(
    @SerialName("id") val id: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("channel_type") val channelType: String,
    @SerialName("channel_id") val channelId: String,
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("sender_role") val senderRole: String = "PLAYER",
    @SerialName("message") val message: String,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): ChatMessageEntity {
        return ChatMessageEntity(
            id = id,
            channelType = channelType,
            channelId = channelId,
            senderId = senderId,
            senderName = senderName,
            senderRole = senderRole,
            message = message,
            timestamp = DateTimeUtils.parseIsoUTC(createdAt),
            isSystemMessage = senderRole == "SYSTEM"
        )
    }
}

@Serializable
data class SupportTicketDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("subject") val subject: String,
    @SerialName("category") val category: String = "WALLET",
    @SerialName("description") val description: String,
    @SerialName("status") val status: String = "OPEN",
    @SerialName("priority") val priority: String = "NORMAL",
    @SerialName("admin_reply") val adminReply: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(userName: String = ""): SupportTicketEntity {
        return SupportTicketEntity(
            id = id,
            userId = userId,
            userName = userName.ifEmpty { "Player" },
            category = category,
            title = subject,
            description = if (adminReply.isNullOrBlank()) description else "$description\n\n[Admin Reply]: $adminReply",
            status = when (status) {
                "CLOSED" -> "RESOLVED"
                else -> status
            },
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}

@Serializable
data class TournamentResultDto(
    @SerialName("id") val id: String,
    @SerialName("tournament_id") val tournamentId: String,
    @SerialName("winner_team_name") val winnerTeamName: String = "",
    @SerialName("winner_leader_name") val winnerLeaderName: String = "",
    @SerialName("kills") val kills: Int = 0,
    @SerialName("rank") val rank: Int = 1,
    @SerialName("prize_amount_ac") val prizeAmountAc: Int = 0,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): TournamentResultEntity {
        return TournamentResultEntity(
            id = id,
            tournamentId = tournamentId,
            rank = rank,
            teamOrPlayerName = winnerTeamName.ifEmpty { winnerLeaderName },
            kills = kills,
            placementPoints = when (rank) {
                1 -> 12
                2 -> 9
                3 -> 8
                else -> maxOf(1, 10 - rank)
            },
            totalPoints = kills + (when (rank) { 1 -> 12; 2 -> 9; 3 -> 8; else -> maxOf(1, 10 - rank) }),
            prizeWon = (prizeAmountAc.toDouble() / 10.0),
            isBooyah = rank == 1,
            eligibleKills = kills,
            perKillRate = 0.0,
            calculatedKillReward = 0.0
        )
    }
}

@Serializable
data class WalletSettingsDto(
    @SerialName("id") val id: String = "default",
    @SerialName("conversion_rate") val conversionRate: Int = 10,
    @SerialName("min_deposit_inr") val minDepositInr: Int = 10,
    @SerialName("max_deposit_inr") val maxDepositInr: Int = 5000,
    @SerialName("min_withdrawal_ac") val minWithdrawalAc: Int = 100,
    @SerialName("max_withdrawal_ac") val maxWithdrawalAc: Int = 10000,
    @SerialName("is_deposit_enabled") val isDepositEnabled: Boolean = true,
    @SerialName("is_withdrawal_enabled") val isWithdrawalEnabled: Boolean = true,
    @SerialName("is_coin_entry_enabled") val isCoinEntryEnabled: Boolean = true,
    @SerialName("is_reward_credit_enabled") val isRewardCreditEnabled: Boolean = true,
    @SerialName("admin_upi_id") val adminUpiId: String = "revora.esports@upi",
    @SerialName("admin_payee_name") val adminPayeeName: String = "Revora Official",
    @SerialName("admin_qr_code_url") val adminQrCodeUrl: String = "",
    @SerialName("deposit_instructions") val depositInstructions: String = "",
    @SerialName("withdrawal_instructions") val withdrawalInstructions: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(): WalletSettingsEntity {
        return WalletSettingsEntity(
            id = id,
            conversionRate = conversionRate,
            minDepositInr = minDepositInr,
            maxDepositInr = maxDepositInr,
            minWithdrawalAc = minWithdrawalAc,
            maxWithdrawalAc = maxWithdrawalAc,
            isDepositEnabled = isDepositEnabled,
            isWithdrawalEnabled = isWithdrawalEnabled,
            isCoinEntryEnabled = isCoinEntryEnabled,
            isRewardCreditEnabled = isRewardCreditEnabled,
            adminUpiId = adminUpiId,
            adminPayeeName = adminPayeeName,
            adminUpiQrUrl = adminQrCodeUrl,
            paymentInstructions = depositInstructions,
            currencyName = "Revora Coins",
            currencyCode = "AC",
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}

@Serializable
data class WalletAccountDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("currency_code") val currencyCode: String = "AC",
    @SerialName("available_balance") val availableBalance: Int = 0,
    @SerialName("pending_balance") val pendingBalance: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(): WalletAccountEntity {
        return WalletAccountEntity(
            id = id,
            userId = userId,
            currencyCode = currencyCode,
            availableBalance = availableBalance,
            pendingBalance = pendingBalance,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}

@Serializable
data class WalletLedgerDto(
    @SerialName("id") val id: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("transaction_type") val transactionType: String,
    @SerialName("direction") val direction: String,
    @SerialName("amount") val amount: Int,
    @SerialName("balance_before") val balanceBefore: Int,
    @SerialName("balance_after") val balanceAfter: Int,
    @SerialName("description") val description: String = "",
    @SerialName("reference_id") val referenceId: String? = null,
    @SerialName("idempotency_key") val idempotencyKey: String? = null,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): WalletLedgerEntity {
        return WalletLedgerEntity(
            id = id,
            userId = userId,
            walletAccountId = accountId,
            transactionType = transactionType,
            direction = direction,
            amount = amount,
            currencyCode = "AC",
            status = "COMPLETED",
            idempotencyKey = idempotencyKey ?: id,
            referenceType = transactionType,
            referenceId = referenceId ?: "",
            description = description,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            processedAt = DateTimeUtils.parseIsoUTC(createdAt)
        )
    }
}

@Serializable
data class WalletDepositDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_inr_paise") val amountInrPaise: Long,
    @SerialName("coin_amount") val coinAmount: Int,
    @SerialName("utr_number") val utrNumber: String,
    @SerialName("payer_upi_id") val payerUpiId: String = "",
    @SerialName("screenshot_uri") val screenshotUri: String? = null,
    @SerialName("status") val status: String = "PENDING",
    @SerialName("admin_payee_upi_id") val adminPayeeUpiId: String = "",
    @SerialName("admin_notes") val adminNotes: String = "",
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("idempotency_key") val idempotencyKey: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(userFullName: String = "", userIgn: String = ""): WalletDepositEntity {
        return WalletDepositEntity(
            id = id,
            userId = userId,
            userFullName = userFullName,
            userIgn = userIgn,
            amountInrPaise = amountInrPaise,
            coinAmount = coinAmount,
            conversionRateSnapshot = 10,
            paymentProvider = "MANUAL_UPI",
            providerOrderId = "",
            idempotencyKey = idempotencyKey ?: id,
            status = status,
            utrNumber = utrNumber,
            payerUpiId = payerUpiId,
            paymentTime = DateTimeUtils.parseIsoUTC(createdAt),
            screenshotUri = screenshotUri,
            rejectionReason = rejectionReason,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}

@Serializable
data class WalletWithdrawalDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("coin_amount") val coinAmount: Int,
    @SerialName("amount_inr_paise") val amountInrPaise: Long,
    @SerialName("payout_mode") val payoutMode: String = "UPI",
    @SerialName("upi_id") val upiId: String,
    @SerialName("status") val status: String = "PENDING",
    @SerialName("payout_reference") val payoutReference: String? = null,
    @SerialName("admin_notes") val adminNotes: String = "",
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("idempotency_key") val idempotencyKey: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(userFullName: String = "", userIgn: String = ""): WalletWithdrawalEntity {
        return WalletWithdrawalEntity(
            id = id,
            userId = userId,
            userFullName = userFullName,
            userIgn = userIgn,
            coinAmount = coinAmount,
            amountInr = (amountInrPaise.toDouble() / 100.0),
            receivingUpiId = upiId,
            status = status,
            payoutReference = payoutReference,
            rejectionReason = rejectionReason,
            idempotencyKey = idempotencyKey ?: id,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}

@Serializable
data class RefundRequestDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("tournament_id") val tournamentId: String? = null,
    @SerialName("registration_id") val registrationId: String? = null,
    @SerialName("amount_ac") val amountAc: Int,
    @SerialName("reason") val reason: String,
    @SerialName("status") val status: String = "PENDING",
    @SerialName("admin_note") val adminNote: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(tournamentName: String = ""): RefundRequestEntity {
        return RefundRequestEntity(
            id = id,
            userId = userId,
            tournamentId = tournamentId ?: "",
            tournamentName = tournamentName,
            registrationId = registrationId ?: "",
            amountAc = amountAc,
            reason = reason,
            status = status,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            updatedAt = DateTimeUtils.parseIsoUTC(updatedAt)
        )
    }
}
