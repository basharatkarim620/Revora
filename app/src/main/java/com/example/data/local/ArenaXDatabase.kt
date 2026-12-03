package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        UserEntity::class,
        TournamentEntity::class,
        TournamentMatchEntity::class,
        RegistrationEntity::class,
        TeamEntity::class,
        TeamMemberEntity::class,
        ChatMessageEntity::class,
        SupportTicketEntity::class,
        TournamentResultEntity::class,
        WalletAccountEntity::class,
        WalletLedgerEntity::class,
        WalletDepositEntity::class,
        WalletWithdrawalEntity::class,
        WalletSettingsEntity::class,
        RefundRequestEntity::class,
        HomeBannerEntity::class,
        UserNotificationEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class ArenaXDatabase : RoomDatabase() {

    abstract fun arenaXDao(): ArenaXDao

    companion object {
        @Volatile
        private var INSTANCE: ArenaXDatabase? = null
        private val seedMutex = Mutex()

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Safe migration from 1 to 2
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Safe migration from 2 to 3
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Recreate wallet_settings with exact Room schema
                db.execSQL("DROP TABLE IF EXISTS `wallet_settings`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wallet_settings` (
                        `id` TEXT NOT NULL,
                        `conversionRate` INTEGER NOT NULL,
                        `minDepositInr` INTEGER NOT NULL,
                        `maxDepositInr` INTEGER NOT NULL,
                        `minWithdrawalAc` INTEGER NOT NULL,
                        `maxWithdrawalAc` INTEGER NOT NULL,
                        `isDepositEnabled` INTEGER NOT NULL,
                        `isWithdrawalEnabled` INTEGER NOT NULL,
                        `isCoinEntryEnabled` INTEGER NOT NULL,
                        `isRewardCreditEnabled` INTEGER NOT NULL,
                        `adminUpiId` TEXT NOT NULL,
                        `adminPayeeName` TEXT NOT NULL,
                        `adminUpiQrUrl` TEXT NOT NULL,
                        `paymentInstructions` TEXT NOT NULL,
                        `currencyName` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `wallet_settings` (
                        `id`, `conversionRate`, `minDepositInr`, `maxDepositInr`,
                        `minWithdrawalAc`, `maxWithdrawalAc`, `isDepositEnabled`,
                        `isWithdrawalEnabled`, `isCoinEntryEnabled`, `isRewardCreditEnabled`,
                        `adminUpiId`, `adminPayeeName`, `adminUpiQrUrl`,
                        `paymentInstructions`, `currencyName`, `currencyCode`, `updatedAt`
                    ) VALUES (
                        'default', 10, 10, 5000, 100, 10000, 1, 1, 1, 1,
                        'revora.esports@upi', 'Revora Official', '',
                        '1. Open any UPI App (GPay, PhonePe, Paytm, BHIM).\n2. Transfer exact INR amount to the Official Revora UPI ID.\n3. Copy the 12-digit UTR / UPI Ref ID from your payment app.\n4. Enter the UTR number and submit for verification.',
                        'Revora Coins', 'AC', 1728888000000
                    )
                    """.trimIndent()
                )

                // 2. Create wallet_withdrawals table with exact Room schema
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wallet_withdrawals` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userIgn` TEXT NOT NULL,
                        `coinAmount` INTEGER NOT NULL,
                        `amountInr` REAL NOT NULL,
                        `receivingUpiId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `payoutReference` TEXT,
                        `rejectionReason` TEXT,
                        `reviewedBy` TEXT,
                        `reviewedAt` INTEGER,
                        `idempotencyKey` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                // 3. Migrate wallet_deposits safely with exact Room schema
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wallet_deposits_new` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userIgn` TEXT NOT NULL,
                        `amountInrPaise` INTEGER NOT NULL,
                        `coinAmount` INTEGER NOT NULL,
                        `conversionRateSnapshot` INTEGER NOT NULL,
                        `paymentProvider` TEXT NOT NULL,
                        `providerOrderId` TEXT NOT NULL,
                        `providerPaymentId` TEXT,
                        `idempotencyKey` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `utrNumber` TEXT NOT NULL,
                        `payerUpiId` TEXT NOT NULL,
                        `paymentTime` INTEGER NOT NULL,
                        `screenshotUri` TEXT,
                        `rejectionReason` TEXT,
                        `reviewedBy` TEXT,
                        `reviewedAt` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                try {
                    db.execSQL(
                        """
                        INSERT INTO `wallet_deposits_new` (
                            `id`, `userId`, `userFullName`, `userIgn`, `amountInrPaise`,
                            `coinAmount`, `conversionRateSnapshot`, `paymentProvider`,
                            `providerOrderId`, `providerPaymentId`, `idempotencyKey`,
                            `status`, `utrNumber`, `payerUpiId`, `paymentTime`,
                            `screenshotUri`, `rejectionReason`, `reviewedBy`,
                            `reviewedAt`, `createdAt`, `updatedAt`
                        )
                        SELECT
                            `id`, `userId`, '', '', `amountInrPaise`, `coinAmount`,
                            `conversionRateSnapshot`, `paymentProvider`, `providerOrderId`,
                            `providerPaymentId`, `idempotencyKey`, `status`, '', '',
                            `createdAt`, NULL, NULL, NULL, NULL, `createdAt`, `createdAt`
                        FROM `wallet_deposits`
                        """.trimIndent()
                    )
                    db.execSQL("DROP TABLE `wallet_deposits`")
                    db.execSQL("ALTER TABLE `wallet_deposits_new` RENAME TO `wallet_deposits`")
                } catch (e: Exception) {
                    db.execSQL("DROP TABLE IF EXISTS `wallet_deposits`")
                    db.execSQL("ALTER TABLE `wallet_deposits_new` RENAME TO `wallet_deposits`")
                }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Delete legacy non-UUID tournaments and matches
                db.execSQL("DELETE FROM tournaments WHERE id LIKE 'tour_%' OR id NOT LIKE '%-%-%-%-%'")
                db.execSQL("DELETE FROM tournament_matches WHERE id LIKE 'match_%' OR tournamentId LIKE 'tour_%' OR tournamentId NOT LIKE '%-%-%-%-%'")

                // Remap legacy IDs in registrations
                db.execSQL("UPDATE registrations SET tournamentId = '4da1837c-e6f7-455d-beb6-d4e42404ea5e' WHERE tournamentId = 'tour_daily_booyah_cup'")
                db.execSQL("UPDATE registrations SET tournamentId = '89748b90-0108-4053-b4d3-a6055e4d5e4c' WHERE tournamentId = 'tour_ff_scrims_s4'")
                db.execSQL("UPDATE registrations SET tournamentId = 'eece486b-33d5-4940-9b1e-d7371d68037c' WHERE tournamentId = 'tour_lone_wolf_duo'")
                db.execSQL("UPDATE registrations SET tournamentId = '95cab462-4555-43c0-8d37-8b6838f0444e' WHERE tournamentId = 'tour_midnight_solo_snipers'")
                db.execSQL("DELETE FROM registrations WHERE tournamentId LIKE 'tour_%' OR tournamentId NOT LIKE '%-%-%-%-%'")
            }
        }

        private fun migrateToVersion7(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `mobileNumber` TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) { }
            try {
                db.execSQL("ALTER TABLE `tournaments` ADD COLUMN `bannerUrl` TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) { }
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `home_banners_new` (
                        `id` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `prizePoolAc` INTEGER NOT NULL,
                        `entryFeeAc` INTEGER NOT NULL,
                        `targetTournamentId` TEXT NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                try {
                    db.execSQL(
                        """
                        INSERT OR REPLACE INTO `home_banners_new` (
                            `id`, `imageUrl`, `title`, `subtitle`, `prizePoolAc`,
                            `entryFeeAc`, `targetTournamentId`, `displayOrder`, `isActive`
                        )
                        SELECT
                            `id`, `imageUrl`, `title`, `subtitle`, `prizePoolAc`,
                            `entryFeeAc`, `targetTournamentId`, `displayOrder`, `isActive`
                        FROM `home_banners`
                        WHERE `id` NOT IN ('banner_01', 'banner_02', 'banner_03')
                        """.trimIndent()
                    )
                } catch (_: Exception) { }
                db.execSQL("DROP TABLE IF EXISTS `home_banners`")
                db.execSQL("ALTER TABLE `home_banners_new` RENAME TO `home_banners`")
            } catch (_: Exception) { }
            try {
                // Purge any legacy seeded demo users, squads, players, or placeholder banners while preserving real user records
                db.execSQL("DELETE FROM `users` WHERE `id` IN ('usr_main_player', 'usr_admin')")
                db.execSQL("DELETE FROM `teams` WHERE `id` = 'team_01' OR `leaderUserId` IN ('usr_main_player', 'usr_admin')")
                db.execSQL("DELETE FROM `team_members` WHERE `teamId` = 'team_01' OR `id` IN ('m1', 'm2', 'm3', 'm4')")
                db.execSQL("UPDATE `users` SET `teamName` = '' WHERE LOWER(TRIM(`teamName`)) IN ('team phoenix', 'team phoenix esports', 'apex esports', 'team apex') AND `id` NOT IN (SELECT `leaderUserId` FROM `teams`)")
                db.execSQL("DELETE FROM `home_banners` WHERE `id` IN ('banner_01', 'banner_02', 'banner_03')")
            } catch (_: Exception) { }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion7(db)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion7(db)
            }
        }

        val MIGRATION_5_7 = object : Migration(5, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion7(db)
            }
        }

        private fun hasColumn(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
            val cursor = db.query("PRAGMA table_info(`$tableName`)")
            cursor.use {
                val nameIdx = it.getColumnIndex("name")
                while (it.moveToNext()) {
                    if (nameIdx >= 0 && it.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun hasDefaultValueDifference(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
            val cursor = db.query("PRAGMA table_info(`$tableName`)")
            cursor.use {
                val nameIdx = it.getColumnIndex("name")
                val dfltIdx = it.getColumnIndex("dflt_value")
                while (it.moveToNext()) {
                    if (nameIdx >= 0 && it.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                        return dfltIdx >= 0 && !it.isNull(dfltIdx)
                    }
                }
            }
            return false
        }

        private fun ensureAllV9TablesExist(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` TEXT NOT NULL, `fullName` TEXT NOT NULL, `username` TEXT NOT NULL, `email` TEXT NOT NULL, `freeFireIgn` TEXT NOT NULL, `freeFireUid` TEXT NOT NULL, `preferredMode` TEXT NOT NULL, `teamName` TEXT NOT NULL, `role` TEXT NOT NULL, `walletBalance` REAL NOT NULL, `booyahCount` INTEGER NOT NULL, `totalMatches` INTEGER NOT NULL, `totalKills` INTEGER NOT NULL, `avatarUrl` TEXT NOT NULL, `isLoggedIn` INTEGER NOT NULL, `mobileNumber` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `tournaments` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `game` TEXT NOT NULL, `mode` TEXT NOT NULL, `mapName` TEXT NOT NULL, `entryFee` REAL NOT NULL, `prizePool` REAL NOT NULL, `firstPrize` REAL NOT NULL, `secondPrize` REAL NOT NULL, `perKillPrize` REAL NOT NULL, `maxSlots` INTEGER NOT NULL, `registeredSlots` INTEGER NOT NULL, `status` TEXT NOT NULL, `matchTimeMillis` INTEGER NOT NULL, `registrationDeadlineMillis` INTEGER NOT NULL, `registrationOpenMillis` INTEGER NOT NULL, `rules` TEXT NOT NULL, `format` TEXT NOT NULL, `roomId` TEXT, `roomPassword` TEXT, `roomReleased` INTEGER NOT NULL, `organizerName` TEXT NOT NULL, `organizerId` TEXT NOT NULL, `description` TEXT NOT NULL, `refundPolicy` TEXT NOT NULL, `bannerUrl` TEXT NOT NULL, `enablePerKillReward` INTEGER NOT NULL, `rewardPerKill` REAL NOT NULL, `rewardScope` TEXT NOT NULL, `rewardCapKills` INTEGER NOT NULL, `rewardNotes` TEXT NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `tournament_matches` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `matchNumber` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `name` TEXT NOT NULL, `mapName` TEXT NOT NULL, `matchDateMillis` INTEGER NOT NULL, `startTimeMillis` INTEGER NOT NULL, `expectedEndTimeMillis` INTEGER, `checkInDeadlineMillis` INTEGER, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `roomId` TEXT, `roomPassword` TEXT, `roomCreationStatus` TEXT NOT NULL, `roomOpeningTimeMillis` INTEGER, `isRoomPublished` INTEGER NOT NULL, `overridePerKill` INTEGER NOT NULL, `matchRewardPerKill` REAL NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `registrations` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `userId` TEXT NOT NULL, `playerIgn` TEXT NOT NULL, `playerUid` TEXT NOT NULL, `teamName` TEXT NOT NULL, `teammateIgnList` TEXT NOT NULL, `entryFeePaid` REAL NOT NULL, `paymentStatus` TEXT NOT NULL, `transactionRef` TEXT NOT NULL, `registeredAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `slotNumber` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `teams` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `tag` TEXT NOT NULL, `leaderUserId` TEXT NOT NULL, `leaderIgn` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `team_members` (`id` TEXT NOT NULL, `teamId` TEXT NOT NULL, `userId` TEXT NOT NULL, `ign` TEXT NOT NULL, `uid` TEXT NOT NULL, `role` TEXT NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `chat_messages` (`id` TEXT NOT NULL, `channelType` TEXT NOT NULL, `channelId` TEXT NOT NULL, `senderId` TEXT NOT NULL, `senderName` TEXT NOT NULL, `senderRole` TEXT NOT NULL, `message` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isSystemMessage` INTEGER NOT NULL, `zegoMessageId` TEXT, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `support_tickets` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userName` TEXT NOT NULL, `category` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `tournament_results` (`id` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `matchId` TEXT, `rank` INTEGER NOT NULL, `teamOrPlayerName` TEXT NOT NULL, `kills` INTEGER NOT NULL, `placementPoints` INTEGER NOT NULL, `totalPoints` INTEGER NOT NULL, `prizeWon` REAL NOT NULL, `isBooyah` INTEGER NOT NULL, `eligibleKills` INTEGER NOT NULL, `perKillRate` REAL NOT NULL, `calculatedKillReward` REAL NOT NULL, `verificationStatus` TEXT NOT NULL, `payoutStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_accounts` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `availableBalance` INTEGER NOT NULL, `pendingBalance` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_ledger` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `walletAccountId` TEXT NOT NULL, `transactionType` TEXT NOT NULL, `direction` TEXT NOT NULL, `amount` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `status` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `referenceType` TEXT NOT NULL, `referenceId` TEXT NOT NULL, `description` TEXT NOT NULL, `metadata` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `processedAt` INTEGER, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_deposits` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userFullName` TEXT NOT NULL, `userIgn` TEXT NOT NULL, `amountInrPaise` INTEGER NOT NULL, `coinAmount` INTEGER NOT NULL, `conversionRateSnapshot` INTEGER NOT NULL, `paymentProvider` TEXT NOT NULL, `providerOrderId` TEXT NOT NULL, `providerPaymentId` TEXT, `idempotencyKey` TEXT NOT NULL, `status` TEXT NOT NULL, `utrNumber` TEXT NOT NULL, `payerUpiId` TEXT NOT NULL, `paymentTime` INTEGER NOT NULL, `screenshotUri` TEXT, `rejectionReason` TEXT, `reviewedBy` TEXT, `reviewedAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_withdrawals` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userFullName` TEXT NOT NULL, `userIgn` TEXT NOT NULL, `coinAmount` INTEGER NOT NULL, `amountInr` REAL NOT NULL, `receivingUpiId` TEXT NOT NULL, `status` TEXT NOT NULL, `payoutReference` TEXT, `rejectionReason` TEXT, `reviewedBy` TEXT, `reviewedAt` INTEGER, `idempotencyKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_settings` (`id` TEXT NOT NULL, `conversionRate` INTEGER NOT NULL, `minDepositInr` INTEGER NOT NULL, `maxDepositInr` INTEGER NOT NULL, `minWithdrawalAc` INTEGER NOT NULL, `maxWithdrawalAc` INTEGER NOT NULL, `isDepositEnabled` INTEGER NOT NULL, `isWithdrawalEnabled` INTEGER NOT NULL, `isCoinEntryEnabled` INTEGER NOT NULL, `isRewardCreditEnabled` INTEGER NOT NULL, `adminUpiId` TEXT NOT NULL, `adminPayeeName` TEXT NOT NULL, `adminUpiQrUrl` TEXT NOT NULL, `paymentInstructions` TEXT NOT NULL, `currencyName` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `refund_requests` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `tournamentId` TEXT NOT NULL, `tournamentName` TEXT NOT NULL, `registrationId` TEXT NOT NULL, `amountAc` INTEGER NOT NULL, `reason` TEXT NOT NULL, `status` TEXT NOT NULL, `reviewedBy` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `home_banners` (`id` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `title` TEXT NOT NULL, `storagePath` TEXT NOT NULL, `explicitDestinationType` TEXT NOT NULL, `explicitDestinationValue` TEXT NOT NULL, `subtitle` TEXT NOT NULL, `prizePoolAc` INTEGER NOT NULL, `entryFeeAc` INTEGER NOT NULL, `targetTournamentId` TEXT NOT NULL, `displayOrder` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdBy` TEXT, `createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL, PRIMARY KEY(`id`))")
        }

        private fun migrateToVersion9(db: SupportSQLiteDatabase) {
            ensureAllV9TablesExist(db)

            // 1. Normalize `users` if missing full columns or if legacy v7 ALTER TABLE left a DEFAULT value on mobileNumber
            if (!hasColumn(db, "users", "fullName") || !hasColumn(db, "users", "mobileNumber") || hasDefaultValueDifference(db, "users", "mobileNumber")) {
                val hasFullColumns = hasColumn(db, "users", "fullName") && hasColumn(db, "users", "walletBalance")
                val hasMobile = hasColumn(db, "users", "mobileNumber")
                db.execSQL("CREATE TABLE IF NOT EXISTS `users_v9_mig` (`id` TEXT NOT NULL, `fullName` TEXT NOT NULL, `username` TEXT NOT NULL, `email` TEXT NOT NULL, `freeFireIgn` TEXT NOT NULL, `freeFireUid` TEXT NOT NULL, `preferredMode` TEXT NOT NULL, `teamName` TEXT NOT NULL, `role` TEXT NOT NULL, `walletBalance` REAL NOT NULL, `booyahCount` INTEGER NOT NULL, `totalMatches` INTEGER NOT NULL, `totalKills` INTEGER NOT NULL, `avatarUrl` TEXT NOT NULL, `isLoggedIn` INTEGER NOT NULL, `mobileNumber` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                try {
                    if (hasFullColumns) {
                        val mobileExpr = if (hasMobile) "`mobileNumber`" else "''"
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO `users_v9_mig` (
                                `id`, `fullName`, `username`, `email`, `freeFireIgn`, `freeFireUid`,
                                `preferredMode`, `teamName`, `role`, `walletBalance`, `booyahCount`,
                                `totalMatches`, `totalKills`, `avatarUrl`, `isLoggedIn`, `mobileNumber`, `createdAt`
                            )
                            SELECT
                                `id`, `fullName`, `username`, `email`, `freeFireIgn`, `freeFireUid`,
                                `preferredMode`, `teamName`, `role`, `walletBalance`, `booyahCount`,
                                `totalMatches`, `totalKills`, `avatarUrl`, `isLoggedIn`, $mobileExpr, `createdAt`
                            FROM `users`
                            """.trimIndent()
                        )
                    } else if (hasMobile) {
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO `users_v9_mig` (
                                `id`, `fullName`, `username`, `email`, `freeFireIgn`, `freeFireUid`,
                                `preferredMode`, `teamName`, `role`, `walletBalance`, `booyahCount`,
                                `totalMatches`, `totalKills`, `avatarUrl`, `isLoggedIn`, `mobileNumber`, `createdAt`
                            )
                            SELECT
                                `id`, '', '', '', '', '', 'SQUAD', '', 'PLAYER', 0.0, 0, 0, 0, '', 0, `mobileNumber`, 0
                            FROM `users`
                            """.trimIndent()
                        )
                    }
                } catch (_: Exception) { }
                db.execSQL("DROP TABLE IF EXISTS `users`")
                db.execSQL("ALTER TABLE `users_v9_mig` RENAME TO `users`")
            }

            // 2. Normalize `tournaments` if missing bannerUrl or if legacy v7 ALTER TABLE left a DEFAULT value on bannerUrl
            if (!hasColumn(db, "tournaments", "bannerUrl") || hasDefaultValueDifference(db, "tournaments", "bannerUrl")) {
                val hasBanner = hasColumn(db, "tournaments", "bannerUrl")
                val bannerExpr = if (hasBanner) "`bannerUrl`" else "''"
                db.execSQL("CREATE TABLE IF NOT EXISTS `tournaments_v9_mig` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `game` TEXT NOT NULL, `mode` TEXT NOT NULL, `mapName` TEXT NOT NULL, `entryFee` REAL NOT NULL, `prizePool` REAL NOT NULL, `firstPrize` REAL NOT NULL, `secondPrize` REAL NOT NULL, `perKillPrize` REAL NOT NULL, `maxSlots` INTEGER NOT NULL, `registeredSlots` INTEGER NOT NULL, `status` TEXT NOT NULL, `matchTimeMillis` INTEGER NOT NULL, `registrationDeadlineMillis` INTEGER NOT NULL, `registrationOpenMillis` INTEGER NOT NULL, `rules` TEXT NOT NULL, `format` TEXT NOT NULL, `roomId` TEXT, `roomPassword` TEXT, `roomReleased` INTEGER NOT NULL, `organizerName` TEXT NOT NULL, `organizerId` TEXT NOT NULL, `description` TEXT NOT NULL, `refundPolicy` TEXT NOT NULL, `bannerUrl` TEXT NOT NULL, `enablePerKillReward` INTEGER NOT NULL, `rewardPerKill` REAL NOT NULL, `rewardScope` TEXT NOT NULL, `rewardCapKills` INTEGER NOT NULL, `rewardNotes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                try {
                    db.execSQL(
                        """
                        INSERT OR REPLACE INTO `tournaments_v9_mig` (
                            `id`, `name`, `game`, `mode`, `mapName`, `entryFee`, `prizePool`,
                            `firstPrize`, `secondPrize`, `perKillPrize`, `maxSlots`, `registeredSlots`,
                            `status`, `matchTimeMillis`, `registrationDeadlineMillis`, `registrationOpenMillis`,
                            `rules`, `format`, `roomId`, `roomPassword`, `roomReleased`,
                            `organizerName`, `organizerId`, `description`, `refundPolicy`, `bannerUrl`,
                            `enablePerKillReward`, `rewardPerKill`, `rewardScope`, `rewardCapKills`, `rewardNotes`
                        )
                        SELECT
                            `id`, `name`, `game`, `mode`, `mapName`, `entryFee`, `prizePool`,
                            `firstPrize`, `secondPrize`, `perKillPrize`, `maxSlots`, `registeredSlots`,
                            `status`, `matchTimeMillis`, `registrationDeadlineMillis`, `registrationOpenMillis`,
                            `rules`, `format`, `roomId`, `roomPassword`, `roomReleased`,
                            `organizerName`, `organizerId`, `description`, `refundPolicy`, $bannerExpr,
                            `enablePerKillReward`, `rewardPerKill`, `rewardScope`, `rewardCapKills`, `rewardNotes`
                        FROM `tournaments`
                        """.trimIndent()
                    )
                } catch (_: Exception) { }
                db.execSQL("DROP TABLE IF EXISTS `tournaments`")
                db.execSQL("ALTER TABLE `tournaments_v9_mig` RENAME TO `tournaments`")
            }

            // 3. Normalize `home_banners` if missing v9 storagePath or v8 explicitDestinationType columns
            if (!hasColumn(db, "home_banners", "storagePath")) {
                val hasExplicitDest = hasColumn(db, "home_banners", "explicitDestinationType")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `home_banners_v9` (
                        `id` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `storagePath` TEXT NOT NULL,
                        `explicitDestinationType` TEXT NOT NULL,
                        `explicitDestinationValue` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `prizePoolAc` INTEGER NOT NULL,
                        `entryFeeAc` INTEGER NOT NULL,
                        `targetTournamentId` TEXT NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdBy` TEXT,
                        `createdAt` TEXT NOT NULL,
                        `updatedAt` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                try {
                    if (hasExplicitDest) {
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO `home_banners_v9` (
                                `id`, `imageUrl`, `title`, `storagePath`,
                                `explicitDestinationType`, `explicitDestinationValue`,
                                `subtitle`, `prizePoolAc`, `entryFeeAc`,
                                `targetTournamentId`, `displayOrder`, `isActive`,
                                `createdBy`, `createdAt`, `updatedAt`
                            )
                            SELECT
                                `id`, `imageUrl`, `title`, '',
                                `explicitDestinationType`, `explicitDestinationValue`,
                                `subtitle`, `prizePoolAc`, `entryFeeAc`,
                                `targetTournamentId`, `displayOrder`, `isActive`,
                                `createdBy`, `createdAt`, `updatedAt`
                            FROM `home_banners`
                            """.trimIndent()
                        )
                    } else {
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO `home_banners_v9` (
                                `id`, `imageUrl`, `title`, `storagePath`,
                                `explicitDestinationType`, `explicitDestinationValue`,
                                `subtitle`, `prizePoolAc`, `entryFeeAc`,
                                `targetTournamentId`, `displayOrder`, `isActive`,
                                `createdBy`, `createdAt`, `updatedAt`
                            )
                            SELECT
                                `id`, `imageUrl`, `title`, '',
                                'NONE', '',
                                `subtitle`, `prizePoolAc`, `entryFeeAc`,
                                `targetTournamentId`, `displayOrder`, `isActive`,
                                NULL, '', ''
                            FROM `home_banners`
                            """.trimIndent()
                        )
                    }
                } catch (_: Exception) { }
                db.execSQL("DROP TABLE IF EXISTS `home_banners`")
                db.execSQL("ALTER TABLE `home_banners_v9` RENAME TO `home_banners`")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion9(db)
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion9(db)
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion9(db)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_notifications` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `notificationType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `destination` TEXT NOT NULL,
                        `entityId` TEXT,
                        `isRead` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `readAt` INTEGER,
                        `idempotencyKey` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                if (!hasColumn(db, "wallet_settings", "supportEmail") ||
                    hasDefaultValueDifference(db, "wallet_settings", "supportEmail")
                ) {
                    val hasSupportEmail = hasColumn(db, "wallet_settings", "supportEmail")
                    val hasWhatsapp = hasColumn(db, "wallet_settings", "whatsappUrl")
                    val hasTelegram = hasColumn(db, "wallet_settings", "telegramUrl")
                    val hasInstagram = hasColumn(db, "wallet_settings", "instagramUrl")
                    val hasYoutube = hasColumn(db, "wallet_settings", "youtubeUrl")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `wallet_settings_v10` (
                            `id` TEXT NOT NULL,
                            `conversionRate` INTEGER NOT NULL,
                            `minDepositInr` INTEGER NOT NULL,
                            `maxDepositInr` INTEGER NOT NULL,
                            `minWithdrawalAc` INTEGER NOT NULL,
                            `maxWithdrawalAc` INTEGER NOT NULL,
                            `isDepositEnabled` INTEGER NOT NULL,
                            `isWithdrawalEnabled` INTEGER NOT NULL,
                            `isCoinEntryEnabled` INTEGER NOT NULL,
                            `isRewardCreditEnabled` INTEGER NOT NULL,
                            `adminUpiId` TEXT NOT NULL,
                            `adminPayeeName` TEXT NOT NULL,
                            `adminUpiQrUrl` TEXT NOT NULL,
                            `paymentInstructions` TEXT NOT NULL,
                            `currencyName` TEXT NOT NULL,
                            `currencyCode` TEXT NOT NULL,
                            `supportEmail` TEXT NOT NULL,
                            `whatsappUrl` TEXT NOT NULL,
                            `telegramUrl` TEXT NOT NULL,
                            `instagramUrl` TEXT NOT NULL,
                            `youtubeUrl` TEXT NOT NULL,
                            `updatedAt` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    try {
                        val emailExpr = if (hasSupportEmail) "`supportEmail`" else "''"
                        val waExpr = if (hasWhatsapp) "`whatsappUrl`" else "''"
                        val tgExpr = if (hasTelegram) "`telegramUrl`" else "''"
                        val igExpr = if (hasInstagram) "`instagramUrl`" else "''"
                        val ytExpr = if (hasYoutube) "`youtubeUrl`" else "''"
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO `wallet_settings_v10` (
                                `id`, `conversionRate`, `minDepositInr`, `maxDepositInr`,
                                `minWithdrawalAc`, `maxWithdrawalAc`, `isDepositEnabled`,
                                `isWithdrawalEnabled`, `isCoinEntryEnabled`, `isRewardCreditEnabled`,
                                `adminUpiId`, `adminPayeeName`, `adminUpiQrUrl`, `paymentInstructions`,
                                `currencyName`, `currencyCode`,
                                `supportEmail`, `whatsappUrl`, `telegramUrl`, `instagramUrl`, `youtubeUrl`,
                                `updatedAt`
                            )
                            SELECT
                                `id`, `conversionRate`, `minDepositInr`, `maxDepositInr`,
                                `minWithdrawalAc`, `maxWithdrawalAc`, `isDepositEnabled`,
                                `isWithdrawalEnabled`, `isCoinEntryEnabled`, `isRewardCreditEnabled`,
                                `adminUpiId`, `adminPayeeName`, `adminUpiQrUrl`, `paymentInstructions`,
                                `currencyName`, `currencyCode`,
                                $emailExpr, $waExpr, $tgExpr, $igExpr, $ytExpr,
                                `updatedAt`
                            FROM `wallet_settings`
                            """.trimIndent()
                        )
                    } catch (_: Exception) { }
                    db.execSQL("DROP TABLE IF EXISTS `wallet_settings`")
                    db.execSQL("ALTER TABLE `wallet_settings_v10` RENAME TO `wallet_settings`")
                }
            }
        }

        val MIGRATION_7_10 = object : Migration(7, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion9(db)
                MIGRATION_9_10.migrate(db)
            }
        }

        val MIGRATION_8_10 = object : Migration(8, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateToVersion9(db)
                MIGRATION_9_10.migrate(db)
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `imageUrl` TEXT DEFAULT NULL")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `thumbnailUrl` TEXT DEFAULT NULL")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `deletedAt` INTEGER DEFAULT NULL")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `deletedBy` TEXT DEFAULT NULL")
                } catch (_: Exception) { }
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `tournament_results` ADD COLUMN `participantUserId` TEXT NOT NULL DEFAULT ''")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `tournament_results` ADD COLUMN `teamId` TEXT NOT NULL DEFAULT ''")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `tournament_results` ADD COLUMN `memberIgns` TEXT NOT NULL DEFAULT ''")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `tournament_results` ADD COLUMN `matchNumber` INTEGER NOT NULL DEFAULT 1")
                } catch (_: Exception) { }
                try {
                    db.execSQL("ALTER TABLE `tournament_results` ADD COLUMN `rewardScope` TEXT NOT NULL DEFAULT 'PLAYER'")
                } catch (_: Exception) { }
            }
        }

        private fun buildDatabase(appContext: Context): ArenaXDatabase {
            return Room.databaseBuilder(
                appContext,
                ArenaXDatabase::class.java,
                "arenax_database.db"
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_5_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_7_10,
                    MIGRATION_8_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12
                )
                .addCallback(DatabaseCallback())
                .build()
        }

        fun getInstance(context: Context): ArenaXDatabase {
            val current = INSTANCE
            if (current != null && current.isOpen) {
                return current
            }
            return synchronized(this) {
                val existing = INSTANCE
                if (existing != null && existing.isOpen) {
                    return@synchronized existing
                }
                val appContext = context.applicationContext
                val instance = buildDatabase(appContext)
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            initializeAndCleanDatabase()
        }

        override fun onDestructiveMigration(db: SupportSQLiteDatabase) {
            super.onDestructiveMigration(db)
            initializeAndCleanDatabase()
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            initializeAndCleanDatabase()
        }

        private fun initializeAndCleanDatabase() {
            INSTANCE?.let { database ->
                CoroutineScope(Dispatchers.IO).launch {
                    seedMutex.withLock {
                        try {
                            database.withTransaction {
                                val dao = database.arenaXDao()
                                dao.purgeLegacyTournamentData()
                                val existingSettings = dao.getWalletSettingsOnce()
                                if (existingSettings == null) {
                                    dao.insertWalletSettings(
                                        WalletSettingsEntity(
                                            id = "default",
                                            conversionRate = 1,
                                            minDepositInr = 10,
                                            maxDepositInr = 5000,
                                            minWithdrawalAc = 10,
                                            maxWithdrawalAc = 10000,
                                            isDepositEnabled = true,
                                            isWithdrawalEnabled = true,
                                            isCoinEntryEnabled = true,
                                            isRewardCreditEnabled = true,
                                            adminUpiId = "revora.esports@upi",
                                            adminPayeeName = "Revora Official",
                                            adminUpiQrUrl = "",
                                            paymentInstructions = "1. Open any UPI App (GPay, PhonePe, Paytm, BHIM).\n2. Transfer exact INR amount to the Official Revora UPI ID.\n3. Copy the 12-digit UTR / UPI Ref ID from your payment app.\n4. Enter the UTR number and submit for verification."
                                        )
                                    )
                                } else if (existingSettings.conversionRate == 10) {
                                    dao.insertWalletSettings(
                                        existingSettings.copy(
                                            conversionRate = 1,
                                            minWithdrawalAc = if (existingSettings.minWithdrawalAc == 100) 10 else existingSettings.minWithdrawalAc,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        } catch (e: Throwable) {
                            android.util.Log.e("ArenaXDatabase", "Error initializing database safely", e)
                        }
                    }
                }
            }
        }
    }
}
