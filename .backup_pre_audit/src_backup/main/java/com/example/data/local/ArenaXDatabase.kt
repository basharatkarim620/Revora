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
        HomeBannerEntity::class
    ],
    version = 7,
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

        fun getInstance(context: Context): ArenaXDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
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
                        MIGRATION_5_7
                    )
                    .fallbackToDestructiveMigration(true)
                    .fallbackToDestructiveMigrationOnDowngrade(true)
                    .addCallback(DatabaseCallback())
                    .build()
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
                                if (dao.getWalletSettingsOnce() == null) {
                                    dao.insertWalletSettings(
                                        WalletSettingsEntity(
                                            id = "default",
                                            conversionRate = 10,
                                            minDepositInr = 10,
                                            maxDepositInr = 5000,
                                            minWithdrawalAc = 100,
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
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("ArenaXDatabase", "Error initializing database safely", e)
                        }
                    }
                }
            }
        }
    }
}
