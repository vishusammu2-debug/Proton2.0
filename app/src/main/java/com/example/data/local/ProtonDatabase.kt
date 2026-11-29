package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        SavedNoteEntity::class,
        WatchlistEntity::class,
        PaperPositionEntity::class,
        PaperOrderEntity::class,
        ReelEntity::class,
        LocalUserEntity::class,
        UpiOrderEntity::class,
        DataSaleTransactionEntity::class,
        PayoutDestinationEntity::class,
        WithdrawalRequestEntity::class,
        DoubleEntryLedgerEntity::class,
        SupportComplaintEntity::class,
        AuditLogEntity::class,
        RewardSubmissionEntity::class,
        PersonalConsentEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class ProtonDatabase : RoomDatabase() {
    abstract fun protonDao(): ProtonDao

    companion object {
        @Volatile
        private var INSTANCE: ProtonDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `data_sale_transactions` (
                        `transactionId` TEXT NOT NULL PRIMARY KEY,
                        `idempotencyKey` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `operatorId` TEXT NOT NULL,
                        `dataMb` INTEGER NOT NULL,
                        `grossPaise` INTEGER NOT NULL,
                        `customerSharePaise` INTEGER NOT NULL,
                        `platformCommissionPaise` INTEGER NOT NULL,
                        `splitApplied` INTEGER NOT NULL,
                        `serverVerified` INTEGER NOT NULL,
                        `operatorRefId` TEXT,
                        `status` TEXT NOT NULL,
                        `ownerSettlementStatus` TEXT NOT NULL,
                        `statusNote` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_data_sale_transactions_idempotencyKey` ON `data_sale_transactions` (`idempotencyKey`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payout_destinations` (
                        `destinationId` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `methodType` TEXT NOT NULL,
                        `accountHolderName` TEXT NOT NULL,
                        `maskedAccountOrUpi` TEXT NOT NULL,
                        `ifscCode` TEXT,
                        `encryptedPayload` TEXT NOT NULL,
                        `kycAttested` INTEGER NOT NULL,
                        `adultOrGuardianConfirmed` INTEGER NOT NULL,
                        `verificationStatus` TEXT NOT NULL,
                        `verificationNote` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `withdrawal_requests` (
                        `withdrawalId` TEXT NOT NULL PRIMARY KEY,
                        `idempotencyKey` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `destinationId` TEXT NOT NULL,
                        `methodType` TEXT NOT NULL,
                        `maskedDestination` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `workflowStep` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `providerStatusMessage` TEXT NOT NULL,
                        `estimatedResolutionText` TEXT NOT NULL,
                        `providerReferenceId` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_withdrawal_requests_idempotencyKey` ON `withdrawal_requests` (`idempotencyKey`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `double_entry_ledger` (
                        `entryId` TEXT NOT NULL PRIMARY KEY,
                        `transactionRefId` TEXT NOT NULL,
                        `accountCode` TEXT NOT NULL,
                        `side` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `support_complaints` (
                        `ticketId` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `relatedTxId` TEXT,
                        `subject` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `payout_destinations` ADD COLUMN `maskedUpiId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `payout_destinations` ADD COLUMN `maskedMobileNumber` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `payout_destinations` ADD COLUMN `mobileVerified` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `data_sale_transactions` ADD COLUMN `planCategory` TEXT NOT NULL DEFAULT 'FIXED_QUOTA'")
                db.execSQL("ALTER TABLE `withdrawal_requests` ADD COLUMN `retryCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `withdrawal_requests` ADD COLUMN `maxRetries` INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE `withdrawal_requests` ADD COLUMN `retryableFailure` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `withdrawal_requests` ADD COLUMN `failureCode` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audit_logs` (
                        `logId` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `actorUid` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `beforeState` TEXT,
                        `afterState` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reward_submissions` (
                        `submissionId` TEXT NOT NULL PRIMARY KEY,
                        `idempotencyKey` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `campaignId` TEXT NOT NULL,
                        `campaignTitle` TEXT NOT NULL,
                        `providerName` TEXT NOT NULL,
                        `tierLabel` TEXT NOT NULL,
                        `estimatedPaise` INTEGER NOT NULL,
                        `verifiedFundedPaise` INTEGER NOT NULL,
                        `verificationState` TEXT NOT NULL,
                        `answersSummary` TEXT NOT NULL,
                        `qualityScore` INTEGER NOT NULL,
                        `statusNote` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_reward_submissions_idempotencyKey` ON `reward_submissions` (`idempotencyKey`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `personal_consents` (
                        `consentId` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `fieldType` TEXT NOT NULL,
                        `providedValue` TEXT NOT NULL,
                        `purposeExplanation` TEXT NOT NULL,
                        `accessScope` TEXT NOT NULL,
                        `isAdultOrGuardianConfirmed` INTEGER NOT NULL,
                        `consentGranted` INTEGER NOT NULL,
                        `anonymizationHash` TEXT NOT NULL,
                        `qualityScore` INTEGER NOT NULL,
                        `qualityFeedback` TEXT NOT NULL,
                        `withdrawnAtEpochMs` INTEGER,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ProtonDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ProtonDatabase::class.java,
                    "proton_local_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
