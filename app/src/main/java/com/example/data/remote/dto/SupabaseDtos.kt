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
import com.example.data.local.UserNotificationEntity
import com.example.util.DateTimeUtils
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement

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
    @SerialName("bio") val bio: String? = "",
    @SerialName("career_rp") val careerRp: Int? = null,
    @SerialName("seasonal_rp") val seasonalRp: Int? = null,
    @SerialName("current_rank") val currentRank: String? = null,
    @SerialName("current_division") val currentDivision: String? = null,
    @SerialName("ranked_updated_at") val rankedUpdatedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = "",
    @SerialName("updated_at") val updatedAt: String? = ""
) {
    val hasRankedProfileData: Boolean
        get() = !rankedUpdatedAt.isNullOrBlank() &&
            (careerRp != null || !currentRank.isNullOrBlank()) &&
            !currentRank.equals("Unranked", ignoreCase = true)

    fun toEntity(isLoggedIn: Boolean = false): UserEntity {
        val rawTeam = teamName.orEmpty().trim()
        val sanitizedTeam = if (
            rawTeam.equals("Team Phoenix", ignoreCase = true) ||
            rawTeam.equals("apex eSports", ignoreCase = true) ||
            rawTeam.equals("Team Apex", ignoreCase = true)
        ) "" else rawTeam
        val normalizedAvatar = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(avatarUrl)
            .ifBlank { avatarUrl.orEmpty().trim() }
        com.example.data.remote.SupabaseConfig.registerUserAvatar(id, freeFireIgn.orEmpty(), normalizedAvatar)
        if (!bio.isNullOrBlank()) {
            com.example.data.remote.SupabaseConfig.registerUserBio(id, freeFireIgn.orEmpty(), bio)
        }
        com.example.util.PlayerRankedProfileDto.fromPublicProfileData(this)?.let { rankedProfile ->
            com.example.data.remote.SupabaseConfig.registerUserRankedProfile(id, freeFireIgn, rankedProfile)
        }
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
            walletBalance = (walletBalance ?: 0).toDouble(), // 1 AC = 1 INR
            booyahCount = booyahCount ?: 0,
            totalMatches = totalMatches ?: 0,
            totalKills = totalKills ?: 0,
            avatarUrl = normalizedAvatar,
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
    @SerialName("map") val map: String = "Prime Arena",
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
    @SerialName("organizer_id") val organizerId: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    fun toEntity(): TournamentEntity {
        val matchTime = DateTimeUtils.parseIsoUTC(startTime)
        val rawPrizePoolInr = prizePoolAc.toDouble()
        val rawPerKillInr = perKillAc.toDouble()
        val parsedRewardConfig = com.example.util.MatchRewardCalculator.parseConfigFromRaw(
            rawNotes = rewardNotes,
            prizePoolInr = rawPrizePoolInr,
            firstPrizeInr = rawPrizePoolInr,
            secondPrizeInr = 0.0,
            enablePerKillFallback = perKillAc > 0,
            rewardPerKillInr = rawPerKillInr,
            rewardCapKillsFallback = 20
        )
        val resolvedFirstPrizeInr = if (parsedRewardConfig.enablePlacementRewards) {
            (parsedRewardConfig.placementRewards[1] ?: 0).toDouble()
        } else {
            0.0
        }
        val resolvedSecondPrizeInr = if (parsedRewardConfig.enablePlacementRewards) {
            (parsedRewardConfig.placementRewards[2] ?: 0).toDouble()
        } else {
            0.0
        }
        val configuredPlacementPoolInr = parsedRewardConfig.totalPlacementLiabilityAc.toDouble()
        val resolvedPrizePoolInr = when {
            !parsedRewardConfig.enablePlacementRewards -> 0.0
            rawPrizePoolInr > 0.0 -> rawPrizePoolInr
            else -> configuredPlacementPoolInr
        }
        val resolvedPerKillInr = if (parsedRewardConfig.enablePerKillReward && parsedRewardConfig.perKillAc > 0) {
            parsedRewardConfig.perKillAc.toDouble()
        } else {
            0.0
        }
        val cleanDescription = com.example.util.MatchRewardCalculator.extractCleanNotes(rewardNotes)
        val (resolvedMode, resolvedFormat) = com.example.util.TournamentUtils.resolveEntityModeAndFormat(
            gameMode = gameMode,
            matchType = matchType
        )

        return TournamentEntity(
            id = id,
            name = title,
            game = "Revora Esports",
            mode = resolvedMode,
            mapName = map,
            entryFee = entryFeeAc.toDouble(),
            prizePool = resolvedPrizePoolInr,
            firstPrize = resolvedFirstPrizeInr,
            secondPrize = resolvedSecondPrizeInr,
            perKillPrize = resolvedPerKillInr,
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
            format = resolvedFormat,
            roomId = roomId.ifEmpty { null },
            roomPassword = roomPassword.ifEmpty { null },
            roomReleased = roomReleased,
            organizerName = "Revora Official",
            organizerId = organizerId?.trim()?.takeIf { it.isNotEmpty() } ?: "org_official",
            description = cleanDescription,
            refundPolicy = "Full refund if tournament is cancelled by organizer.",
            bannerUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(bannerUrl),
            enablePerKillReward = parsedRewardConfig.enablePerKillReward && parsedRewardConfig.perKillAc > 0,
            rewardPerKill = resolvedPerKillInr,
            rewardScope = "PLAYER",
            rewardCapKills = parsedRewardConfig.maxEligibleKillsCap,
            rewardNotes = rewardNotes.ifEmpty {
                if (perKillAc > 0) "Earn ₹${com.example.util.MatchRewardCalculator.formatInrAmount(rawPerKillInr)} for every confirmed kill." else ""
            }
        )
    }
}

@Serializable
data class HomeBannerDto(
    @SerialName("id") val id: String,
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("storage_path") val storagePath: String? = "",
    @SerialName("title") val title: String = "",
    @SerialName("destination_type") val destinationType: String? = "NONE",
    @SerialName("destination_value") val destinationValue: String? = "",
    @SerialName("display_order") val displayOrder: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String? = "",
    @SerialName("updated_at") val updatedAt: String? = "",
    // Optional legacy compatibility fields (never sent to deployed PostgREST table)
    @SerialName("subtitle") val subtitle: String = "",
    @SerialName("prize_pool_ac") val prizePoolAc: Int = 0,
    @SerialName("entry_fee_ac") val entryFeeAc: Int = 0,
    @SerialName("target_tournament_id") val targetTournamentId: String? = null,
    @SerialName("action_type") val actionType: String? = null,
    @SerialName("action_url") val actionUrl: String? = null
) {
    fun toEntity(): com.example.data.local.HomeBannerEntity {
        val cleanDestType = when {
            !destinationType.isNullOrBlank() && !destinationType.equals("NONE", ignoreCase = true) ->
                destinationType.trim().uppercase()
            !actionType.isNullOrBlank() -> actionType.trim().uppercase()
            !targetTournamentId.isNullOrBlank() ->
                com.example.data.local.HomeBannerEntity(
                    id = id,
                    imageUrl = imageUrl,
                    title = title,
                    targetTournamentId = targetTournamentId
                ).destinationType
            else -> destinationType?.trim()?.uppercase()?.ifBlank { "NONE" } ?: "NONE"
        }
        val cleanDestVal = when {
            !destinationValue.isNullOrBlank() -> destinationValue.trim()
            !actionUrl.isNullOrBlank() -> actionUrl.trim()
            !targetTournamentId.isNullOrBlank() ->
                com.example.data.local.HomeBannerEntity(
                    id = id,
                    imageUrl = imageUrl,
                    title = title,
                    targetTournamentId = targetTournamentId
                ).destinationValue
            else -> ""
        }
        val resolvedTarget = com.example.data.local.HomeBannerEntity.encodeDestination(cleanDestType, cleanDestVal)
        val rawImgOrPath = imageUrl.ifBlank { storagePath.orEmpty() }
        val resolvedImageUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(rawImgOrPath)
        val resolvedStoragePath = storagePath?.trim()?.takeIf { it.isNotEmpty() }
            ?: com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(resolvedImageUrl)

        return com.example.data.local.HomeBannerEntity(
            id = id,
            imageUrl = resolvedImageUrl,
            title = title,
            storagePath = resolvedStoragePath,
            explicitDestinationType = cleanDestType,
            explicitDestinationValue = cleanDestVal,
            subtitle = subtitle,
            prizePoolAc = prizePoolAc,
            entryFeeAc = entryFeeAc,
            targetTournamentId = resolvedTarget,
            displayOrder = displayOrder,
            isActive = isActive,
            createdBy = createdBy,
            createdAt = createdAt.orEmpty(),
            updatedAt = updatedAt.orEmpty()
        )
    }
}

@Serializable
data class TournamentMatchDto(
    @SerialName("id") val id: String,
    @SerialName("tournament_id") val tournamentId: String,
    @SerialName("match_number") val matchNumber: Int = 1,
    @SerialName("map_name") val mapName: String = "Prime Arena",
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
            teamName = teamName.trim(),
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
    @SerialName("vice_captain_can_review_requests") val viceCaptainCanReviewRequests: Boolean = false,
    @SerialName("recruitment_status") val recruitmentStatus: String = "OPEN",
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(leaderIgn: String = ""): TeamEntity {
        com.example.data.remote.SupabaseConfig.registerTeamLogo(id, name, logoUrl)
        com.example.data.remote.SupabaseConfig.updateSquadRecruitmentStatus(id, recruitmentStatus)
        if (viceCaptainCanReviewRequests) {
            com.example.data.remote.SupabaseConfig.updateSquadExtendedMeta(
                teamId = id,
                viceCaptainCanReviewRequests = true
            )
        }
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
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("deleted_by") val deletedBy: String? = null,
    @SerialName("deleted_by_role") val deletedByRole: String? = null
) {
    fun toEntity(): ChatMessageEntity {
        val effectivelyDeleted = isDeleted ||
            message.equals("This message was deleted by the user.", ignoreCase = true) ||
            message.equals("This message was deleted by the admin.", ignoreCase = true) ||
            com.example.data.remote.SupabaseConfig.isMessagePermanentlyDeleted(id)
        val byAdmin = deletedByRole.equals("ADMIN", ignoreCase = true) ||
            message.equals("This message was deleted by the admin.", ignoreCase = true) ||
            com.example.data.remote.SupabaseConfig.isMessageDeletedByAdmin(id)
        val effectiveMessage = if (effectivelyDeleted) {
            if (byAdmin) "This message was deleted by the admin." else "This message was deleted by the user."
        } else {
            message
        }
        if (effectivelyDeleted) {
            com.example.data.remote.SupabaseConfig.markMessagePermanentlyDeleted(id, byAdmin = byAdmin)
        }
        val parsedTimestamp = createdAt.trim().toLongOrNull()?.takeIf { it > 0L }
            ?: DateTimeUtils.parseIsoUTC(createdAt)
        return ChatMessageEntity(
            id = id,
            channelType = channelType,
            channelId = channelId,
            senderId = senderId,
            senderName = senderName,
            senderRole = senderRole,
            message = effectiveMessage,
            timestamp = parsedTimestamp,
            isSystemMessage = senderRole == "SYSTEM",
            imageUrl = if (effectivelyDeleted) null else imageUrl,
            thumbnailUrl = if (effectivelyDeleted) null else thumbnailUrl,
            isDeleted = effectivelyDeleted,
            deletedAt = deletedAt?.let { it.trim().toLongOrNull() ?: DateTimeUtils.parseIsoUTC(it) },
            deletedBy = deletedBy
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
    @SerialName("match_id") val matchId: String? = null,
    @SerialName("match_number") val matchNumber: Int = 1,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("team_id") val teamId: String? = null,
    @SerialName("member_igns") val memberIgns: String? = null,
    @SerialName("reward_scope") val rewardScope: String? = null,
    @SerialName("winner_team_name") val winnerTeamName: String = "",
    @SerialName("winner_leader_name") val winnerLeaderName: String = "",
    @SerialName("kills") val kills: Int = 0,
    @SerialName("rank") val rank: Int = 1,
    @SerialName("prize_amount_ac") val prizeAmountAc: Int = 0,
    @SerialName("payout_status") val payoutStatus: String = "CALCULATED",
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toEntity(): TournamentResultEntity {
        val cleanUserId = userId?.trim()?.takeIf { it.isNotEmpty() }.orEmpty()
        val cleanTeamId = teamId?.trim()?.takeIf { it.isNotEmpty() }.orEmpty()
        val participantKey = cleanTeamId.ifBlank { cleanUserId.ifBlank { id } }
        val resolvedId = if (!id.startsWith("res_")) {
            com.example.util.EsportsScoringEngine.buildResultRowId(
                tournamentId = tournamentId,
                matchId = matchId,
                participantKey = participantKey
            )
        } else {
            id
        }
        val placePts = com.example.util.EsportsScoringEngine.placementPointsForRank(rank)
        val totalPts = placePts + maxOf(0, kills)
        return TournamentResultEntity(
            id = resolvedId,
            tournamentId = tournamentId,
            matchId = matchId,
            rank = rank,
            teamOrPlayerName = winnerTeamName.ifBlank { winnerLeaderName },
            kills = kills,
            placementPoints = placePts,
            totalPoints = totalPts,
            prizeWon = prizeAmountAc.toDouble(),
            isBooyah = rank == 1,
            eligibleKills = kills,
            perKillRate = 0.0,
            calculatedKillReward = 0.0,
            verificationStatus = "VERIFIED",
            payoutStatus = payoutStatus.ifBlank { "CALCULATED" },
            participantUserId = cleanUserId,
            teamId = cleanTeamId,
            memberIgns = memberIgns.orEmpty().trim(),
            matchNumber = maxOf(1, matchNumber),
            rewardScope = rewardScope?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (cleanTeamId.isNotBlank()) "TEAM" else "PLAYER"
        )
    }
}

@Serializable
data class WalletSettingsDto(
    @SerialName("id") val id: String = "default",
    @SerialName("conversion_rate") val conversionRate: Int = 1,
    @SerialName("min_deposit_inr") val minDepositInr: Int = 10,
    @SerialName("max_deposit_inr") val maxDepositInr: Int = 5000,
    @SerialName("min_withdrawal_ac") val minWithdrawalAc: Int = 10,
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
    @SerialName("support_email") val supportEmail: String = "",
    @SerialName("whatsapp_url") val whatsappUrl: String = "",
    @SerialName("telegram_url") val telegramUrl: String = "",
    @SerialName("instagram_url") val instagramUrl: String = "",
    @SerialName("youtube_url") val youtubeUrl: String = "",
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
            adminUpiQrUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(adminQrCodeUrl),
            paymentInstructions = depositInstructions,
            currencyName = "Revora Coins",
            currencyCode = "AC",
            supportEmail = supportEmail.trim(),
            whatsappUrl = whatsappUrl.trim(),
            telegramUrl = telegramUrl.trim(),
            instagramUrl = instagramUrl.trim(),
            youtubeUrl = youtubeUrl.trim(),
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
            conversionRateSnapshot = if (amountInrPaise > 0) ((coinAmount * 100L) / amountInrPaise).toInt().coerceAtLeast(1) else 1,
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

@Serializable
data class UserNotificationDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("notification_type") val notificationType: String = "GENERAL",
    @SerialName("title") val title: String = "",
    @SerialName("body") val body: String = "",
    @SerialName("destination") val destination: String = "home",
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("idempotency_key") val idempotencyKey: String? = null
) {
    fun toEntity(): UserNotificationEntity {
        return UserNotificationEntity(
            id = id,
            userId = userId,
            notificationType = notificationType,
            title = title,
            body = body,
            destination = destination,
            entityId = entityId,
            isRead = isRead,
            createdAt = DateTimeUtils.parseIsoUTC(createdAt),
            readAt = readAt?.let { DateTimeUtils.parseIsoUTC(it) },
            idempotencyKey = idempotencyKey
        )
    }
}

// ============================================================================
// PART 3–7: LIVE PRODUCTION SCHEMA DTOS (FRIENDS, SQUADS, CHAMPIONSHIPS, MODES)
// ============================================================================

/**
 * Maps to live `public.friend_requests` table (`sender_id`/`recipient_id` or `sender_user_id`/`receiver_user_id`, `status`).
 */
@Serializable
data class FriendRequestDto(
    @SerialName("id") val id: String = "",
    @SerialName("sender_id") val senderId: String = "",
    @SerialName("recipient_id") val recipientId: String = "",
    @SerialName("sender_user_id") val legacySenderUserId: String? = null,
    @SerialName("receiver_user_id") val legacyReceiverUserId: String? = null,
    @SerialName("sender_ign") val senderIgn: String? = null,
    @SerialName("recipient_ign") val recipientIgn: String? = null,
    @SerialName("status") val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    val resolvedSenderId: String
        get() = senderId.ifBlank { legacySenderUserId.orEmpty() }

    val resolvedRecipientId: String
        get() = recipientId.ifBlank { legacyReceiverUserId.orEmpty() }

    val effectiveSenderId: String
        get() = resolvedSenderId

    val effectiveRecipientId: String
        get() = resolvedRecipientId

    val isPending: Boolean
        get() = status.equals("PENDING", ignoreCase = true)

    val isAccepted: Boolean
        get() = status.equals("ACCEPTED", ignoreCase = true)

    val isDeclinedOrRejected: Boolean
        get() = status.equals("DECLINED", ignoreCase = true) ||
            status.equals("REJECTED", ignoreCase = true) ||
            status.equals("CANCELLED", ignoreCase = true)
}

/**
 * Maps to live `public.squad_recruitment_posts` table:
 * (`id`, `team_id`, `leader_user_id`, `team_name`, `team_tag`, `team_logo_url`,
 *  `game_mode`, `team_type`, `required_roles`, `playstyle_tags`, `open_slots`,
 *  `recruitment_status` IN ('OPEN','FULL','CLOSED'), `description`, `created_at`, `updated_at`).
 */
@Serializable
data class SquadRecruitmentPostDto(
    @SerialName("id") val id: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("leader_user_id") val leaderUserId: String = "",
    @SerialName("leader_ign") val leaderIgn: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_tag") val teamTag: String = "",
    @SerialName("team_logo_url") val teamLogoUrl: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("game_mode") val gameMode: String = "BR Squad",
    @SerialName("preferred_mode") val preferredMode: String = "BR Squad",
    @SerialName("team_type") val teamType: String = "Squad",
    @SerialName("required_roles") val requiredRoles: List<String> = emptyList(),
    @SerialName("playstyle_tags") val playstyleTags: List<String> = emptyList(),
    @SerialName("role_needed") val roleNeeded: String = "Assault",
    @SerialName("preferred_rank") val preferredRank: String = "Any",
    @SerialName("min_kd") val minKd: Double = 2.0,
    @SerialName("open_slots") val openSlots: Int = 1,
    @SerialName("max_slots") val maxSlots: Int = 4,
    @SerialName("role_slots") val roleSlots: JsonElement? = null,
    @SerialName("description") val description: String = "",
    @SerialName("recruitment_status") val recruitmentStatus: String = "OPEN",
    @SerialName("is_recruiting") val isRecruiting: Boolean = true,
    @SerialName("is_open") val isOpen: Boolean = true,
    @SerialName("status") val status: String = "OPEN",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    val resolvedLogoUrl: String
        get() = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
            teamLogoUrl?.takeIf { it.isNotBlank() } ?: logoUrl.orEmpty()
        )

    val resolvedRecruitmentStatus: String
        get() {
            val candidate = recruitmentStatus.ifBlank { status }.trim().uppercase()
            return when {
                !isOpen || !isRecruiting || candidate == "CLOSED" -> "CLOSED"
                openSlots <= 0 || candidate == "FULL" -> "FULL"
                else -> "OPEN"
            }
        }

    val resolvedRequiredRoles: List<String>
        get() = if (requiredRoles.isNotEmpty()) {
            requiredRoles.map { normalizeEsportsRole(it) }.distinct()
        } else {
            listOf(normalizeEsportsRole(roleNeeded))
        }

    val neededRolesList: List<String>
        get() = resolvedRequiredRoles

    companion object {
        fun normalizeEsportsRole(rawRole: String): String {
            return when (rawRole.trim().uppercase()) {
                "ASSAULT", "ASSAULTER", "RIFLER", "ENTRY" -> "Assault"
                "RUSH", "RUSHER", "FRAGGER" -> "Rush"
                "SNIPER", "AWP", "MARKSMAN" -> "Sniper"
                "SUPPORT", "SUPPORTER", "MEDIC", "FLANKER" -> "Support"
                "IGL", "LEADER", "CAPTAIN", "SHOTCALLER" -> "IGL"
                else -> "Assault"
            }
        }
    }
}

/**
 * Maps to live `public.player_availability_posts` table:
 * (`id`, `player_id`, `preferred_mode`, `preferred_role`, `play_style`,
 *  `availability`, `description`, `is_active`, `created_at`, `updated_at`).
 */
@Serializable
data class PlayerAvailabilityPostDto(
    @SerialName("id") val id: String = "",
    @SerialName("player_id") val playerId: String = "",
    @SerialName("preferred_mode") val preferredMode: String = "BR Squad",
    @SerialName("preferred_role") val preferredRole: String = "Assault",
    @SerialName("play_style") val playStyle: String = "Balanced",
    @SerialName("availability") val availability: String = "Evening",
    @SerialName("description") val description: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @Transient val playerIgn: String = "",
    @Transient val playerUid: String = "",
    @Transient val avatarUrl: String? = null,
    @Transient val currentRank: String = "Unranked",
    @Transient val matchesPlayed: Int = 0,
    @Transient val totalKills: Int = 0,
    @Transient val currentSquadName: String = "Free Agent"
) {
    val resolvedPrimaryRole: String
        get() = SquadRecruitmentPostDto.normalizeEsportsRole(preferredRole)

    val skillTags: List<String>
        get() = listOfNotNull(
            playStyle.trim().takeIf { it.isNotBlank() },
            availability.trim().takeIf { it.isNotBlank() }
        ).distinct()

    val resolvedAvailabilityStatus: String
        get() {
            if (!isActive || availability.equals("UNAVAILABLE", ignoreCase = true)) return "UNAVAILABLE"
            if (currentSquadName.isNotBlank() && !currentSquadName.equals("Free Agent", ignoreCase = true)) {
                return "IN_SQUAD"
            }
            return "AVAILABLE"
        }
}

/**
 * Maps to live `public.team_join_requests` table:
 * (`id`, `team_id`, `recruitment_post_id`, `player_id`, `requested_role`,
 *  `message`, `status`, `reviewed_by`, `created_at`, `updated_at`).
 */
@Serializable
data class TeamJoinRequestDto(
    @SerialName("id") val id: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("recruitment_post_id") val recruitmentPostId: String? = null,
    @SerialName("player_id") val playerId: String = "",
    @SerialName("requested_role") val requestedRole: String = "Assault",
    @SerialName("message") val message: String = "",
    @SerialName("status") val status: String = "PENDING",
    @SerialName("reviewed_by") val reviewedBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @Transient val applicantIgn: String = "",
    @Transient val applicantUid: String = "",
    @Transient val teamName: String = "",
    @Transient val teamTag: String = ""
) {
    val resolvedPlayerId: String
        get() = playerId.trim()

    val resolvedRole: String
        get() = SquadRecruitmentPostDto.normalizeEsportsRole(requestedRole)

    val effectiveRequestedRole: String
        get() = resolvedRole

    val normalizedStatusLabel: String
        get() = when (status.trim().uppercase()) {
            "ACCEPTED", "APPROVED" -> "Accepted"
            "REJECTED", "DECLINED" -> "Rejected"
            "CANCELLED", "CANCELED" -> "Cancelled"
            else -> "Pending"
        }
}

/**
 * Maps to live `public.team_invitations` table:
 * (`id`, `team_id`, `player_id`, `invited_by`, `message`,
 *  `status` IN ('PENDING','ACCEPTED','REJECTED','CANCELLED'), `created_at`, `updated_at`).
 */
@Serializable
data class TeamInvitationDto(
    @SerialName("id") val id: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("player_id") val playerId: String = "",
    @SerialName("invited_by") val invitedBy: String = "",
    @SerialName("message") val message: String = "",
    @SerialName("status") val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @Transient val teamName: String = "",
    @Transient val teamTag: String = "",
    @Transient val teamLogoUrl: String? = null,
    @Transient val leaderIgn: String = "",
    @Transient val playerIgn: String = "",
    @Transient val playerUid: String = ""
) {
    val isPending: Boolean
        get() = status.equals("PENDING", ignoreCase = true)

    val isAccepted: Boolean
        get() = status.equals("ACCEPTED", ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals("REJECTED", ignoreCase = true) || status.equals("DECLINED", ignoreCase = true)

    val isCancelled: Boolean
        get() = status.equals("CANCELLED", ignoreCase = true) || status.equals("CANCELED", ignoreCase = true)

    val normalizedStatusLabel: String
        get() = when (status.trim().uppercase()) {
            "ACCEPTED" -> "Accepted"
            "REJECTED", "DECLINED" -> "Rejected"
            "CANCELLED", "CANCELED" -> "Cancelled"
            else -> "Pending"
        }
}

/**
 * Maps to live `public.championships` table (`owner_user_id` / `organizer_id`, `name` / `title`, `banner_url` / `cover_image_url`).
 */
@Serializable
data class ChampionshipDto(
    @SerialName("id") val id: String = "",
    @SerialName("tournament_id") val tournamentId: String? = null,
    @SerialName("owner_user_id") val ownerUserId: String = "",
    @SerialName("organizer_id") val legacyOrganizerId: String? = null,
    @SerialName("name") val name: String = "",
    @SerialName("title") val legacyTitle: String? = null,
    @SerialName("subtitle") val subtitle: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("banner_url") val bannerUrl: String? = null,
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("format") val format: String = "MULTI_STAGE",
    @SerialName("game_mode") val gameMode: String = "SQUAD",
    @SerialName("match_type") val matchType: String = "BR Squad",
    @SerialName("map_name") val mapName: String = "Prime Arena",
    @SerialName("entry_fee_ac") val entryFeeAc: Int = 0,
    @SerialName("prize_pool_ac") val prizePoolAc: Int = 0,
    @SerialName("total_prize_pool_inr") val totalPrizePoolInr: Double = 0.0,
    @SerialName("reward_per_kill_ac") val rewardPerKillAc: Int = 0,
    @SerialName("max_teams") val maxTeams: Int = 12,
    @SerialName("stage_count") val stageCount: Int = 3,
    @SerialName("expected_match_count") val expectedMatchCount: Int = 1,
    @SerialName("registered_teams") val registeredTeams: Int = 0,
    @SerialName("status") val status: String = "REGISTRATION_OPEN",
    @SerialName("rules") val rules: String = "",
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
) {
    val resolvedOwnerUserId: String
        get() = ownerUserId.ifBlank { legacyOrganizerId.orEmpty() }

    val effectiveOwnerUserId: String
        get() = resolvedOwnerUserId

    val resolvedName: String
        get() = name.ifBlank { legacyTitle.orEmpty() }

    val resolvedBannerUrl: String
        get() = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
            bannerUrl?.takeIf { it.isNotBlank() } ?: coverImageUrl.orEmpty()
        )

    val resolvedPrizePoolAc: Int
        get() = if (prizePoolAc > 0) prizePoolAc else totalPrizePoolInr.toInt()
}

/**
 * Maps to live `public.championship_stages` table (`name` / `stage_name`, `qualifying_slots` / `advancement_rule`).
 */
@Serializable
data class ChampionshipStageDto(
    @SerialName("id") val id: String = "",
    @SerialName("championship_id") val championshipId: String = "",
    @SerialName("stage_number") val stageNumber: Int = 1,
    @SerialName("name") val name: String = "",
    @SerialName("stage_name") val stageName: String? = null,
    @SerialName("description") val description: String = "",
    @SerialName("advancement_rule") val advancementRule: String = "",
    @SerialName("match_count") val matchCount: Int = 1,
    @SerialName("status") val status: String = "UPCOMING",
    @SerialName("qualifying_slots") val qualifyingSlots: Int = 12,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("created_at") val createdAt: String = ""
) {
    val stageOrder: Int
        get() = stageNumber

    val resolvedStageName: String
        get() = name.ifBlank { stageName?.takeIf { it.isNotBlank() } ?: "Stage $stageNumber" }
}

/**
 * Maps to live `public.championship_participants` table.
 */
@Serializable
data class ChampionshipParticipantDto(
    @SerialName("id") val id: String = "",
    @SerialName("championship_id") val championshipId: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_tag") val teamTag: String = "",
    @SerialName("captain_user_id") val captainUserId: String = "",
    @SerialName("leader_user_id") val leaderUserId: String = "",
    @SerialName("captain_ign") val captainIgn: String = "",
    @SerialName("group_name") val groupName: String = "Group A",
    @SerialName("slot_number") val slotNumber: Int = 1,
    @SerialName("status") val status: String = "CONFIRMED",
    @SerialName("created_at") val createdAt: String = ""
)

/**
 * Maps to live `public.championship_matches` table.
 */
@Serializable
data class ChampionshipMatchDto(
    @SerialName("id") val id: String = "",
    @SerialName("championship_id") val championshipId: String = "",
    @SerialName("stage_id") val stageId: String? = null,
    @SerialName("match_number") val matchNumber: Int = 1,
    @SerialName("name") val name: String = "Match 1",
    @SerialName("map_name") val mapName: String = "Prime Arena",
    @SerialName("status") val status: String = "SCHEDULED",
    @SerialName("room_id") val roomId: String? = null,
    @SerialName("room_password") val roomPassword: String? = null,
    @SerialName("is_room_published") val isRoomPublished: Boolean = false,
    @SerialName("scheduled_at") val scheduledAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

/**
 * Maps to live `public.championship_match_results` table.
 */
@Serializable
data class ChampionshipMatchResultDto(
    @SerialName("id") val id: String = "",
    @SerialName("championship_id") val championshipId: String = "",
    @SerialName("match_id") val matchId: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("rank") val rank: Int = 1,
    @SerialName("kills") val kills: Int = 0,
    @SerialName("placement_points") val placementPoints: Int = 0,
    @SerialName("kill_points") val killPoints: Int = 0,
    @SerialName("total_points") val totalPoints: Int = 0,
    @SerialName("prize_ac") val prizeAc: Int = 0,
    @SerialName("prize_won_ac") val prizeWonAc: Int = 0,
    @SerialName("created_at") val createdAt: String = ""
)

/**
 * Aggregated standings model computed from `public.championship_match_results` and `public.championship_participants`.
 */
@Serializable
data class ChampionshipStandingDto(
    @SerialName("championship_id") val championshipId: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_tag") val teamTag: String = "",
    @SerialName("matches_played") val matchesPlayed: Int = 0,
    @SerialName("wins") val wins: Int = 0,
    @SerialName("total_kills") val totalKills: Int = 0,
    @SerialName("placement_points") val placementPoints: Int = 0,
    @SerialName("kill_points") val killPoints: Int = 0,
    @SerialName("total_points") val totalPoints: Int = 0,
    @SerialName("rank") val rank: Int = 1,
    @SerialName("prize_won_ac") val prizeWonAc: Int = 0,
    @SerialName("total_prize_ac") val totalPrizeAc: Int = 0
)

/**
 * Maps to live `public.match_modes_config` table (`mode_key`, `display_name`, `description`, `image_url`/`thumbnail_url`, `sort_order`/`display_order`, `is_active`/`is_enabled`).
 */
@Serializable
data class MatchModeConfigDto(
    @SerialName("id") val id: String? = null,
    @SerialName("mode_key") val modeKey: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("thumbnail_url") val legacyThumbnailUrl: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("display_order") val legacyDisplayOrder: Int? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
    @SerialName("is_enabled") val legacyIsEnabled: Boolean? = null,
    @SerialName("category") val category: String = "BATTLE_ROYALE"
) {
    val resolvedDisplayName: String
        get() = displayName.ifBlank { modeKey }

    val resolvedImageUrl: String
        get() = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(
            imageUrl?.takeIf { it.isNotBlank() } ?: legacyThumbnailUrl.orEmpty()
        )

    val resolvedSortOrder: Int
        get() = if (sortOrder != 0) sortOrder else (legacyDisplayOrder ?: 0)

    val effectiveSortOrder: Int
        get() = resolvedSortOrder

    val resolvedIsActive: Boolean
        get() = isActive ?: legacyIsEnabled ?: true

    val effectiveIsActive: Boolean
        get() = resolvedIsActive

    companion object {
        val DEFAULT_14_MODES: List<MatchModeConfigDto> = listOf(
            MatchModeConfigDto(id = "mode_br_solo", modeKey = "BR_SOLO", displayName = "BR Solo", description = "Classic Battle Royale Solo survival.", sortOrder = 1, isActive = true),
            MatchModeConfigDto(id = "mode_br_duo", modeKey = "BR_DUO", displayName = "BR Duo", description = "Battle Royale 2-player tactical duo.", sortOrder = 2, isActive = true),
            MatchModeConfigDto(id = "mode_br_squad", modeKey = "BR_SQUAD", displayName = "BR Squad", description = "Full 4-player Battle Royale squad.", sortOrder = 3, isActive = true),
            MatchModeConfigDto(id = "mode_cs_1v1", modeKey = "CS_1V1", displayName = "CS 1v1", description = "Head-to-head Clash Squad duel.", sortOrder = 4, isActive = true),
            MatchModeConfigDto(id = "mode_cs_2v2", modeKey = "CS_2V2", displayName = "CS 2v2", description = "2v2 Clash Squad tactical arena.", sortOrder = 5, isActive = true),
            MatchModeConfigDto(id = "mode_cs_4v4", modeKey = "CS_4V4", displayName = "CS 4v4", description = "Competitive 4v4 Clash Squad.", sortOrder = 6, isActive = true),
            MatchModeConfigDto(id = "mode_lone_wolf_1v1", modeKey = "LONE_WOLF_1V1", displayName = "Lone Wolf 1v1", description = "1v1 cage duel with symmetric loadouts.", sortOrder = 7, isActive = true),
            MatchModeConfigDto(id = "mode_lone_wolf_2v2", modeKey = "LONE_WOLF_2V2", displayName = "Lone Wolf 2v2", description = "2v2 Lone Wolf duo duel.", sortOrder = 8, isActive = true),
            MatchModeConfigDto(id = "mode_custom_room", modeKey = "CUSTOM_ROOM", displayName = "Custom Room", description = "Hosted custom lobby matches.", sortOrder = 9, isActive = true),
            MatchModeConfigDto(id = "mode_free_match", modeKey = "FREE_MATCH", displayName = "Free Entry", description = "Zero entry fee practice & reward lobbies.", sortOrder = 10, isActive = true),
            MatchModeConfigDto(id = "mode_paid_tournament", modeKey = "PAID_TOURNAMENT", displayName = "Pro Prize Pool", description = "High-stakes competitive prize lobbies.", sortOrder = 11, isActive = true),
            MatchModeConfigDto(id = "mode_championship", modeKey = "CHAMPIONSHIP", displayName = "Championship", description = "Multi-stage official esports championship.", sortOrder = 12, isActive = true),
            MatchModeConfigDto(id = "mode_weekend_war", modeKey = "WEEKEND_WAR", displayName = "Weekend War", description = "Special weekend featured finals.", sortOrder = 13, isActive = true),
            MatchModeConfigDto(id = "mode_sniper_only", modeKey = "SNIPER_ONLY", displayName = "Sniper Only", description = "Precision marksman challenge lobbies.", sortOrder = 14, isActive = true)
        )

        fun normalizeModeKey(rawKey: String, fallbackDisplayName: String = ""): String {
            val cleaned = rawKey.trim().uppercase()
                .replace(Regex("[^A-Z0-9]+"), "_")
                .trim('_')
            if (cleaned.isNotBlank()) {
                val defaultByKey = DEFAULT_14_MODES.firstOrNull {
                    it.modeKey.equals(cleaned, ignoreCase = true) ||
                        it.id?.removePrefix("mode_")?.uppercase() == cleaned
                }
                if (defaultByKey != null) return defaultByKey.modeKey
            }
            if (fallbackDisplayName.isNotBlank()) {
                val defaultByName = DEFAULT_14_MODES.firstOrNull {
                    it.displayName.equals(fallbackDisplayName.trim(), ignoreCase = true)
                }
                if (defaultByName != null) return defaultByName.modeKey
            }
            return cleaned
        }

        fun mergeWithDefaults(remoteRows: List<MatchModeConfigDto>): List<MatchModeConfigDto> {
            // Deduplicate remote rows by canonical modeKey, preferring rows that have a custom image or explicit id
            val remoteByKey = LinkedHashMap<String, MatchModeConfigDto>()
            remoteRows.forEach { row ->
                val canonicalKey = normalizeModeKey(row.modeKey, row.displayName)
                if (canonicalKey.isNotBlank()) {
                    val existing = remoteByKey[canonicalKey]
                    val normalizedRow = row.copy(
                        modeKey = canonicalKey,
                        imageUrl = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(row.resolvedImageUrl)
                    )
                    if (existing == null) {
                        remoteByKey[canonicalKey] = normalizedRow
                    } else {
                        // Merge keeping the latest active state while preserving non-blank imageUrl
                        val mergedImg = normalizedRow.resolvedImageUrl.ifBlank { existing.resolvedImageUrl }
                        remoteByKey[canonicalKey] = normalizedRow.copy(
                            id = normalizedRow.id?.takeIf { it.isNotBlank() } ?: existing.id,
                            displayName = normalizedRow.displayName.ifBlank { existing.displayName },
                            description = normalizedRow.description.ifBlank { existing.description },
                            imageUrl = mergedImg,
                            legacyThumbnailUrl = mergedImg
                        )
                    }
                }
            }

            val mergedDefaults = DEFAULT_14_MODES.map { def ->
                val remoteMatch = remoteByKey[def.modeKey.uppercase()]
                if (remoteMatch != null) {
                    val finalImg = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(remoteMatch.resolvedImageUrl)
                    remoteMatch.copy(
                        id = remoteMatch.id?.takeIf { it.isNotBlank() } ?: def.id,
                        modeKey = def.modeKey,
                        displayName = remoteMatch.displayName.ifBlank { def.displayName },
                        description = remoteMatch.description.ifBlank { def.description },
                        imageUrl = finalImg,
                        legacyThumbnailUrl = finalImg,
                        sortOrder = if (remoteMatch.resolvedSortOrder != 0) remoteMatch.resolvedSortOrder else def.resolvedSortOrder,
                        isActive = remoteMatch.resolvedIsActive,
                        legacyIsEnabled = remoteMatch.resolvedIsActive
                    )
                } else {
                    def
                }
            }
            val defaultKeySet = DEFAULT_14_MODES.map { it.modeKey.uppercase() }.toSet()
            val extraRemote = remoteByKey.values.filter { r ->
                val k = normalizeModeKey(r.modeKey, r.displayName)
                k.isNotBlank() && k !in defaultKeySet
            }
            return (mergedDefaults + extraRemote)
                .distinctBy { normalizeModeKey(it.modeKey, it.displayName) }
                .sortedBy { it.resolvedSortOrder }
        }
    }
}

@Serializable
data class ChatReadReceiptDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("channel_key") val channelKey: String = "",
    @SerialName("last_seen_message_id") val lastSeenMessageId: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String = "",
    @SerialName("last_seen_epoch_ms") val lastSeenEpochMs: Long = 0L
)

@Serializable
data class TeamWalletAccountDto(
    @SerialName("id") val id: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("currency_code") val currencyCode: String = "AC",
    @SerialName("available_balance") val availableBalance: Int = 0,
    @SerialName("pending_balance") val pendingBalance: Int = 0,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class TeamRewardLedgerDto(
    @SerialName("id") val id: String = "",
    @SerialName("team_id") val teamId: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("tournament_id") val tournamentId: String? = null,
    @SerialName("championship_id") val championshipId: String? = null,
    @SerialName("reward_scope") val rewardScope: String = "TEAM",
    @SerialName("amount_ac") val amountAc: Int = 0,
    @SerialName("description") val description: String = "",
    @SerialName("idempotency_key") val idempotencyKey: String = "",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class RevoraAiTurnDto(
    @SerialName("role") val role: String = "user",
    @SerialName("content") val content: String = ""
)

@Serializable
data class RevoraAiRequestDto(
    @SerialName("action") val action: String = "chat",
    @SerialName("question") val question: String = "",
    @SerialName("language") val language: String = "auto",
    @SerialName("history") val history: List<RevoraAiTurnDto> = emptyList()
)

@Serializable
data class RevoraAiResponseDto(
    @SerialName("success") val success: Boolean = false,
    @SerialName("status") val status: String = "",
    @SerialName("answer") val answer: String = "",
    @SerialName("language") val language: String = "en",
    @SerialName("read_only") val readOnly: Boolean = true,
    @SerialName("provider_configured") val providerConfigured: Boolean = true,
    @SerialName("mode") val mode: String = "",
    @SerialName("live_tournaments_count") val liveTournamentsCount: Int = 0,
    @SerialName("live_championships_count") val liveChampionshipsCount: Int = 0,
    @SerialName("error_code") val errorCode: String? = null,
    @SerialName("error") val error: String? = null
)
