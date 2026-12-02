package com.example

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DoubleEntryLedgerEntity
import com.example.data.local.PayoutVaultCrypto
import com.example.data.local.ProtonDatabase
import com.example.data.local.ProtonPreferences
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.marketplace.MarketplaceBackendClient
import com.example.data.remote.GoogleAuthManager
import com.example.data.repository.ProtonRepository
import com.example.domain.marketplace.CustomerEarningsSummary
import com.example.domain.marketplace.LedgerEntrySide
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class BugFixAndSecurityAuditTest {

    private lateinit var context: Context
    private lateinit var db: ProtonDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ProtonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `google auth manager resolves missing web client id safely without crash`() {
        val clientId = GoogleAuthManager.resolveWebClientId(context)
        // Missing google-services.json returns null gracefully instead of throwing Resources.NotFoundException
        assertNull(clientId)
        assertFalse(GoogleAuthManager.isVerifiedAdmin(null))
    }

    @Test
    fun `launcher and monochrome notification resources load cleanly`() {
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_proton_notification))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
    }

    @Test
    fun `withdrawal retry upserts existing withdrawalId atomically without SQLiteConstraintException`() = runBlocking {
        val dao = db.protonDao()
        val now = 1_750_000_000_000L
        val original = WithdrawalRequestEntity(
            withdrawalId = "WDR-RETRY-001",
            idempotencyKey = "IDEM-WDR-001",
            userId = "usr_audit_1",
            destinationId = "DEST-1",
            methodType = PayoutMethodType.UPI.name,
            maskedDestination = "cu***@oksbi",
            amountPaise = 25_000L,
            workflowStep = 9,
            status = WithdrawalStatus.FAILED.name,
            providerStatusMessage = "Gateway timeout",
            estimatedResolutionText = "Retry available",
            providerReferenceId = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            retryCount = 0,
            maxRetries = 3,
            retryableFailure = true,
            failureCode = "GATEWAY_TIMEOUT"
        )
        dao.insertWithdrawal(original)

        val failedDomain = WithdrawalRecord(
            withdrawalId = original.withdrawalId,
            idempotencyKey = original.idempotencyKey,
            userId = original.userId,
            destinationId = original.destinationId,
            methodType = PayoutMethodType.UPI,
            maskedDestination = original.maskedDestination,
            amountPaise = original.amountPaise,
            workflowStep = original.workflowStep,
            status = WithdrawalStatus.FAILED,
            providerStatusMessage = original.providerStatusMessage,
            estimatedResolutionText = original.estimatedResolutionText,
            providerReferenceId = null,
            createdAtEpochMs = original.createdAtEpochMs,
            updatedAtEpochMs = original.updatedAtEpochMs,
            retryCount = 0,
            maxRetries = 3,
            retryableFailure = true,
            failureCode = "GATEWAY_TIMEOUT"
        )
        val summary = CustomerEarningsSummary(
            totalDataSoldMb = 0L,
            totalGrossSalePaise = 50_000L,
            totalCustomerEarningsPaise = 50_000L,
            totalPlatformCommissionPaise = 0L,
            availableBalancePaise = 50_000L,
            pendingWithdrawalsPaise = 0L,
            completedWithdrawalsPaise = 0L,
            failedTransactionsCount = 1,
            reversedTransactionsCount = 0,
            isLedgerBalanced = true,
            pendingOrDisputedSalesPaise = 0L
        )
        val retryPrepared = MarketplaceEngine.prepareSafeRetry(
            failedRecord = failedDomain,
            summary = summary,
            existingWithdrawals = listOf(failedDomain),
            backendConfigured = true,
            nowMs = now + 5_000L
        ).getOrThrow()

        val (retryRecord, reserveEntries) = retryPrepared
        val ledgerEntities = reserveEntries.map {
            DoubleEntryLedgerEntity(
                entryId = it.entryId,
                transactionRefId = it.transactionRefId,
                accountCode = it.accountCode,
                side = it.side.name,
                amountPaise = it.amountPaise,
                currency = it.currency,
                description = it.description,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }

        // Previously threw SQLiteConstraintException when using OnConflictStrategy.ABORT insertWithdrawal
        db.withTransaction {
            dao.upsertWithdrawal(
                original.copy(
                    idempotencyKey = retryRecord.idempotencyKey,
                    workflowStep = retryRecord.workflowStep,
                    status = retryRecord.status.name,
                    retryCount = retryRecord.retryCount,
                    retryableFailure = retryRecord.retryableFailure,
                    updatedAtEpochMs = retryRecord.updatedAtEpochMs
                )
            )
            dao.insertLedgerEntriesIgnoreConflicts(ledgerEntities)
            // Duplicate ledger insert must be safely ignored without failing transaction
            dao.insertLedgerEntriesIgnoreConflicts(ledgerEntities)
        }

        val persistedWithdrawals = dao.observeWithdrawals().first()
        assertEquals(1, persistedWithdrawals.size)
        assertEquals("WDR-RETRY-001", persistedWithdrawals.first().withdrawalId)
        assertEquals(WithdrawalStatus.PROCESSING.name, persistedWithdrawals.first().status)
        assertEquals(1, persistedWithdrawals.first().retryCount)

        val persistedLedger = dao.observeLedgerEntries().first()
        assertEquals(2, persistedLedger.size)
        val debits = persistedLedger.filter { it.side == LedgerEntrySide.DEBIT.name }.sumOf { it.amountPaise }
        val credits = persistedLedger.filter { it.side == LedgerEntrySide.CREDIT.name }.sumOf { it.amountPaise }
        assertEquals(25_000L, debits)
        assertEquals(25_000L, credits)
    }

    @Test
    fun `paper trading mutex prevents concurrent overdraft and rejects non-finite prices`() = runBlocking {
        val prefs = ProtonPreferences(context)
        val repo = ProtonRepository(db.protonDao(), prefs)
        repo.resetPaperPortfolio()

        // Validation guards
        assertTrue(repo.executePaperTrade("TCS.NS", "NSE", "BUY", 1, Double.NaN).isFailure)
        assertTrue(repo.executePaperTrade("TCS.NS", "NSE", "BUY", 1, Double.POSITIVE_INFINITY).isFailure)
        assertTrue(repo.executePaperTrade("TCS.NS", "NSE", "BUY", 0, 100.0).isFailure)
        assertTrue(repo.executePaperTrade("TCS.NS", "NSE", "SHORT", 1, 100.0).isFailure)

        // Fire 10 concurrent BUY orders of ₹40,000 each against ₹100,000 virtual cash
        val results = coroutineScope {
            (1..10).map {
                async {
                    repo.executePaperTrade("TCS.NS", "NSE", "BUY", 10, 4_000.0)
                }
            }.awaitAll()
        }

        val successes = results.count { it.isSuccess }
        assertEquals(2, successes)

        val finalCash = prefs.settings.first().paperCashBalance
        assertEquals(20_000.0, finalCash, 0.01)

        val positions = db.protonDao().observePaperPositions().first()
        assertEquals(1, positions.size)
        assertEquals(20, positions.first().quantity)
    }

    @Test
    fun `marketplace backend url validator blocks SSRF and cleartext schemes`() {
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl(""))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("http://api.protonassistant.in/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://localhost:8443/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://127.0.0.1/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://10.0.0.5/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://192.168.1.10/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://172.16.0.5/v1"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://169.254.169.254/latest/meta-data"))
        assertTrue(MarketplaceBackendClient.isValidProductionBackendUrl("https://api.protonassistant.in/v1"))

        assertFalse(MarketplaceBackendClient.isValidResourceId("../admin"))
        assertFalse(MarketplaceBackendClient.isValidResourceId("tx/123"))
        assertTrue(MarketplaceBackendClient.isValidResourceId("WDR-123_abc"))
    }

    @Test
    fun `payout vault detects owner UPI collision and never stores plaintext account`() {
        assertTrue(PayoutVaultCrypto.conflictsWithOwnerSettlement("9980536289-1@naviaxis"))
        assertFalse(PayoutVaultCrypto.conflictsWithOwnerSettlement("customer@oksbi"))

        val sensitive = "123456789012"
        val encrypted = PayoutVaultCrypto.encryptSensitiveField(sensitive)
        assertFalse(encrypted.contains(sensitive))
        assertTrue(encrypted.startsWith("KS_GCM:") || encrypted.startsWith("SHA256_TOKEN:"))
    }
}
