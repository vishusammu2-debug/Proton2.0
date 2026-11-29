package com.example

import com.example.data.local.PayoutVaultCrypto
import com.example.data.marketplace.MarketplaceBackendClient
import com.example.data.marketplace.SimOperatorDetector
import com.example.domain.marketplace.AutoWithdrawalEvaluation
import com.example.domain.marketplace.DataPlanCategory
import com.example.domain.marketplace.DataSaleStatus
import com.example.domain.marketplace.DataSaleTransaction
import com.example.domain.marketplace.DataSellTier
import com.example.domain.marketplace.DestinationVerificationStatus
import com.example.domain.marketplace.LedgerEntry
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.OperatorAuthStatus
import com.example.domain.marketplace.OwnerSettlementConfig
import com.example.domain.marketplace.OwnerSettlementStatus
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SimOperatorId
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.model.LocalUserAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataMarketplaceTest {

    private fun sampleUser(
        premiumActive: Boolean,
        premiumExpiryEpochMs: Long? = System.currentTimeMillis() + 86_400_000L
    ) = LocalUserAccount(
        userId = "usr_test_1",
        fullName = "Test Customer",
        email = "customer@proton.in",
        phone = "+919980536289",
        passwordHash = "hash",
        passwordSalt = "salt",
        emailVerified = true,
        phoneVerified = true,
        verificationStatus = "VERIFIED",
        trialStartEpochMs = System.currentTimeMillis() - 86_400_000L,
        trialExpiryEpochMs = System.currentTimeMillis() + 29L * 86_400_000L,
        premiumActive = premiumActive,
        premiumExpiryEpochMs = premiumExpiryEpochMs,
        createdAtEpochMs = System.currentTimeMillis() - 86_400_000L
    )

    private fun sampleVerifiedDest(
        methodType: PayoutMethodType,
        userId: String = "usr_test_1",
        mobileVerified: Boolean = true
    ) = PayoutDestination(
        destinationId = "DEST-1001",
        userId = userId,
        methodType = methodType,
        accountHolderName = "Test Customer",
        maskedAccountOrUpi = if (methodType == PayoutMethodType.UPI) "cu***@oksbi" else "XXXX-XXXX-4321",
        maskedUpiId = "cu***@oksbi",
        ifscCode = "SBIN0001234",
        maskedMobileNumber = "+91-XXXXXX6289",
        mobileVerified = mobileVerified,
        encryptedPayload = "KS_GCM:mockEncryptedToken",
        kycAttested = true,
        adultOrGuardianConfirmed = true,
        verificationStatus = DestinationVerificationStatus.VERIFIED,
        verificationNote = "Sandbox verified",
        updatedAtEpochMs = System.currentTimeMillis()
    )

    @Test
    fun `premium gate denies guest, trial-only, and expired accounts with zero free trial`() {
        assertTrue(MarketplaceEngine.evaluatePremiumAccess(null) is MarketplaceEngine.PremiumAccessResult.Denied)

        val trialUser = sampleUser(premiumActive = false)
        val trialDenied = MarketplaceEngine.evaluatePremiumAccess(trialUser)
        assertTrue(trialDenied is MarketplaceEngine.PremiumAccessResult.Denied)
        assertTrue((trialDenied as MarketplaceEngine.PremiumAccessResult.Denied).reason.contains("Free trials do not"))

        val expiredPremium = sampleUser(premiumActive = true, premiumExpiryEpochMs = 1_000L)
        assertTrue(
            MarketplaceEngine.evaluatePremiumAccess(expiredPremium, nowMs = 2_000L)
                is MarketplaceEngine.PremiumAccessResult.Denied
        )

        val activePremium = sampleUser(premiumActive = true, premiumExpiryEpochMs = 10_000L)
        assertEquals(
            MarketplaceEngine.PremiumAccessResult.Eligible,
            MarketplaceEngine.evaluatePremiumAccess(activePremium, nowMs = 2_000L)
        )
    }

    @Test
    fun `all Indian telecom operators detect MCC MNC cleanly and disable unauthorized selling`() {
        assertEquals(SimOperatorId.AIRTEL, SimOperatorDetector.resolveIndianOperator("airtel", "40410"))
        assertEquals(SimOperatorId.JIO, SimOperatorDetector.resolveIndianOperator("Jio 5G", "405840"))
        assertEquals(SimOperatorId.VI, SimOperatorDetector.resolveIndianOperator("Vi India", "40411"))
        assertEquals(SimOperatorId.BSNL, SimOperatorDetector.resolveIndianOperator("BSNL Mobile", "40451"))
        assertEquals(SimOperatorId.OTHER, SimOperatorDetector.resolveIndianOperator("Regional Carrier", "40499"))

        // Without backend partner authorization, every operator must report 0 MB and selling disabled
        val unauthCatalog = SimOperatorDetector.buildOperatorCatalog(
            detectedOperator = SimOperatorId.JIO,
            detectedCarrierLabel = "Jio 4G",
            detectedMccMnc = "405840",
            backendAuthorizedOperators = emptyMap()
        )
        assertEquals(5, unauthCatalog.size)
        unauthCatalog.forEach { op ->
            assertFalse("Operator ${op.operatorId} must not allow selling without authorization", op.isSellingEnabled)
            assertEquals(0L, op.transferableDataMb)
        }
        val jioEntry = unauthCatalog.first { it.operatorId == SimOperatorId.JIO }
        assertTrue(jioEntry.detectedOnDevice)
        assertEquals(OperatorAuthStatus.PARTNER_API_UNCONFIGURED, jioEntry.authStatus)

        // With sandbox backend authorization for Airtel only, Airtel enables while Vi/Jio/BSNL/Other remain blocked
        val partialCatalog = SimOperatorDetector.buildOperatorCatalog(
            detectedOperator = SimOperatorId.AIRTEL,
            detectedCarrierLabel = "Airtel",
            detectedMccMnc = "40410",
            backendAuthorizedOperators = mapOf(SimOperatorId.AIRTEL to 1024L)
        )
        assertTrue(partialCatalog.first { it.operatorId == SimOperatorId.AIRTEL }.isSellingEnabled)
        assertFalse(partialCatalog.first { it.operatorId == SimOperatorId.JIO }.isSellingEnabled)
        assertFalse(partialCatalog.first { it.operatorId == SimOperatorId.OTHER }.isSellingEnabled)
    }

    @Test
    fun `75 25 integer paise split has zero rounding errors and exact sum invariant`() {
        // Initial proposed schedule: 100 MB = ₹1, 500 MB = ₹5, 1 GB = ₹10
        val tier100 = MarketplaceEngine.DEFAULT_PRICING_TIERS[0]
        val tier500 = MarketplaceEngine.DEFAULT_PRICING_TIERS[1]
        val tier1gb = MarketplaceEngine.DEFAULT_PRICING_TIERS[2]

        val split100 = MarketplaceEngine.calculate7525Split(tier100.pricePaise) // ₹1.00 = 100 paise
        assertEquals(75L, split100.customerSharePaise)
        assertEquals(25L, split100.platformCommissionPaise)
        assertEquals("₹0.75", MarketplaceEngine.formatPaiseToInr(split100.customerSharePaise))

        val split500 = MarketplaceEngine.calculate7525Split(tier500.pricePaise) // ₹5.00 = 500 paise
        assertEquals(375L, split500.customerSharePaise)
        assertEquals(125L, split500.platformCommissionPaise)

        val split1gb = MarketplaceEngine.calculate7525Split(tier1gb.pricePaise) // ₹10.00 = 1000 paise
        assertEquals(750L, split1gb.customerSharePaise)
        assertEquals(250L, split1gb.platformCommissionPaise)
        assertEquals("₹7.50", MarketplaceEngine.formatPaiseToInr(split1gb.customerSharePaise))
        assertEquals("₹2.50", MarketplaceEngine.formatPaiseToInr(split1gb.platformCommissionPaise))

        // Arbitrary odd amounts must always satisfy customer + platform == gross
        for (paise in listOf(1L, 3L, 99L, 101L, 333L, 9999L)) {
            val s = MarketplaceEngine.calculate7525Split(paise)
            assertEquals(paise, s.customerSharePaise + s.platformCommissionPaise)
        }
    }

    @Test
    fun `never credits unverified transfers and prevents duplicate commission deduction`() {
        val draft = DataSaleTransaction(
            transactionId = "TX-9001",
            idempotencyKey = "IDEM-9001",
            userId = "usr_test_1",
            operatorId = SimOperatorId.AIRTEL,
            dataMb = 1024L,
            grossPaise = 1000L,
            customerSharePaise = 0L,
            platformCommissionPaise = 0L,
            splitApplied = false,
            serverVerified = false,
            operatorRefId = null,
            status = DataSaleStatus.OPERATOR_TRANSFER_PENDING,
            ownerSettlementStatus = OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
            statusNote = "Pending",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L
        )
        val ownerUnverified = OwnerSettlementConfig(upiId = "9980536289-1@naviaxis")

        // Unverified operator transfer must fail
        val unverifiedRes = MarketplaceEngine.applyVerifiedDataSale(
            tx = draft,
            operatorTransferConfirmed = false,
            serverSignatureVerified = true,
            operatorReferenceId = "OP-REF-1",
            ownerConfig = ownerUnverified,
            existingEntries = emptyList()
        )
        assertTrue(unverifiedRes.isFailure)

        // Verified transfer credits 75% customer + holds 25% owner commission when owner unverified
        val ledger = mutableListOf<LedgerEntry>()
        val applied = MarketplaceEngine.applyVerifiedDataSale(
            tx = draft,
            operatorTransferConfirmed = true,
            serverSignatureVerified = true,
            operatorReferenceId = "AIRTEL-OP-7788",
            ownerConfig = ownerUnverified,
            existingEntries = ledger,
            nowMs = 2_000L
        ).getOrThrow()

        val verifiedTx = applied.first
        ledger.addAll(applied.second)
        assertEquals(DataSaleStatus.VERIFIED_SUCCESS, verifiedTx.status)
        assertEquals(750L, verifiedTx.customerSharePaise)
        assertEquals(250L, verifiedTx.platformCommissionPaise)
        assertEquals(OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED, verifiedTx.ownerSettlementStatus)
        assertEquals(0L, MarketplaceEngine.computeLedgerImbalancePaise(ledger))

        // Calling applyVerifiedDataSale a second time MUST fail (never deduct commission twice!)
        val duplicateAttempt = MarketplaceEngine.applyVerifiedDataSale(
            tx = verifiedTx,
            operatorTransferConfirmed = true,
            serverSignatureVerified = true,
            operatorReferenceId = "AIRTEL-OP-7788",
            ownerConfig = ownerUnverified,
            existingEntries = ledger
        )
        assertTrue(duplicateAttempt.isFailure)

        // Reconciliation report reflects held commission for 9980536289-1@naviaxis
        val report = MarketplaceEngine.buildReconciliationReport(ownerUnverified, listOf(verifiedTx), ledger)
        assertEquals("9980536289-1@naviaxis", report.ownerUpiId)
        assertFalse(report.ownerSettlementEligible)
        assertEquals(0L, report.settledCommissionPaise)
        assertEquals(250L, report.heldCommissionPaise)
        assertTrue(report.ledgerBalanced)
    }

    @Test
    fun `sandbox workflow handles delayed UPI and Bank payouts, duplicate callbacks, failures, and reversals accurately`() {
        val user = sampleUser(premiumActive = true)
        val ownerVerified = OwnerSettlementConfig(
            upiId = "9980536289-1@naviaxis",
            ownershipVerified = true,
            accountHolderAuthorized = true,
            providerApproved = true,
            providerName = "Sandbox Approved Gateway"
        )
        val ledger = mutableListOf<LedgerEntry>()

        // Sale 1: ₹1,000.00 -> Customer +₹750.00 (75,000p), Platform +₹250.00 (25,000p)
        val txDraft = DataSaleTransaction(
            transactionId = "TX-1",
            idempotencyKey = "IDEM-TX-1",
            userId = user.userId,
            operatorId = SimOperatorId.JIO,
            dataMb = 51200L,
            grossPaise = 100_000L,
            customerSharePaise = 0L,
            platformCommissionPaise = 0L,
            splitApplied = false,
            serverVerified = false,
            operatorRefId = null,
            status = DataSaleStatus.OPERATOR_TRANSFER_PENDING,
            ownerSettlementStatus = OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
            statusNote = "Pending",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L
        )
        val (verifiedTx, saleEntries) = MarketplaceEngine.applyVerifiedDataSale(
            tx = txDraft,
            operatorTransferConfirmed = true,
            serverSignatureVerified = true,
            operatorReferenceId = "JIO-TX-555",
            ownerConfig = ownerVerified,
            existingEntries = ledger,
            nowMs = 1_100L
        ).getOrThrow()
        ledger.addAll(saleEntries)
        assertEquals(OwnerSettlementStatus.SETTLED, verifiedTx.ownerSettlementStatus)

        val sales = listOf(verifiedTx)
        val withdrawals = mutableListOf<com.example.domain.marketplace.WithdrawalRecord>()
        val summaryBefore = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
        assertEquals(75_000L, summaryBefore.availableBalancePaise)

        // UPI Payout (Delayed: PROCESSING -> PENDING -> SUCCESSFUL)
        val upiDest = sampleVerifiedDest(PayoutMethodType.UPI)
        val (wdr1, reserve1) = MarketplaceEngine.initiateWithdrawal(
            user = user,
            amountPaise = 50_000L,
            destination = upiDest,
            summary = summaryBefore,
            existingWithdrawals = withdrawals,
            idempotencyKey = "WDR-IDEM-1",
            backendConfigured = true,
            nowMs = 2_000L
        ).getOrThrow()
        withdrawals.add(wdr1)
        ledger.addAll(reserve1)

        // Duplicate withdrawal using same idempotencyKey must be rejected
        val dupKeyAttempt = MarketplaceEngine.initiateWithdrawal(
            user = user,
            amountPaise = 20_000L,
            destination = upiDest,
            summary = summaryBefore,
            existingWithdrawals = withdrawals,
            idempotencyKey = "WDR-IDEM-1",
            backendConfigured = true
        )
        assertTrue(dupKeyAttempt.isFailure)

        val callbacks = mutableSetOf<String>()
        val (wdr1Pending, _) = MarketplaceEngine.applyPayoutWebhookCallback(
            record = wdr1,
            callbackEventId = "CB-1",
            processedCallbackIds = callbacks,
            newStatus = WithdrawalStatus.PENDING,
            providerReferenceId = "UTR123456",
            providerMessage = "NPCI switch queued",
            estimatedResolution = "Estimated 5-15 min",
            existingEntries = ledger,
            nowMs = 2_500L
        ).getOrThrow()
        assertEquals(WithdrawalStatus.PENDING, wdr1Pending.status)

        // Duplicate webhook CB-1 must be ignored safely
        assertTrue(
            MarketplaceEngine.applyPayoutWebhookCallback(
                record = wdr1Pending,
                callbackEventId = "CB-1",
                processedCallbackIds = callbacks,
                newStatus = WithdrawalStatus.SUCCESSFUL,
                providerReferenceId = "UTR123456",
                providerMessage = "Duplicate",
                estimatedResolution = "Done",
                existingEntries = ledger
            ).isFailure
        )

        val (wdr1Success, settleEntries) = MarketplaceEngine.applyPayoutWebhookCallback(
            record = wdr1Pending,
            callbackEventId = "CB-2",
            processedCallbackIds = callbacks,
            newStatus = WithdrawalStatus.SUCCESSFUL,
            providerReferenceId = "UTR123456",
            providerMessage = "Settled via UPI",
            estimatedResolution = "Completed",
            existingEntries = ledger,
            nowMs = 3_000L
        ).getOrThrow()
        withdrawals[0] = wdr1Success
        ledger.addAll(settleEntries)

        val summaryMid = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
        assertEquals(25_000L, summaryMid.availableBalancePaise)
        assertEquals(50_000L, summaryMid.completedWithdrawalsPaise)
        assertEquals(0L, MarketplaceEngine.computeLedgerImbalancePaise(ledger))

        // Bank IMPS Payout of remaining ₹250.00 (25,000p) -> Reversed restores balance cleanly
        val bankDest = sampleVerifiedDest(PayoutMethodType.BANK_IMPS)
        val (wdr2, reserve2) = MarketplaceEngine.initiateWithdrawal(
            user = user,
            amountPaise = 25_000L,
            destination = bankDest,
            summary = summaryMid,
            existingWithdrawals = withdrawals,
            idempotencyKey = "WDR-IDEM-2",
            backendConfigured = true,
            nowMs = 4_000L
        ).getOrThrow()
        withdrawals.add(wdr2)
        ledger.addAll(reserve2)

        val (wdr2Reversed, refundEntries) = MarketplaceEngine.applyPayoutWebhookCallback(
            record = wdr2,
            callbackEventId = "CB-3",
            processedCallbackIds = callbacks,
            newStatus = WithdrawalStatus.REVERSED,
            providerReferenceId = "IMPS-REV-99",
            providerMessage = "Beneficiary bank rejected IFSC credit",
            estimatedResolution = "Reversed to wallet",
            existingEntries = ledger,
            nowMs = 5_000L
        ).getOrThrow()
        withdrawals[1] = wdr2Reversed
        ledger.addAll(refundEntries)

        val summaryAfter = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
        assertEquals(25_000L, summaryAfter.availableBalancePaise)
        assertEquals(1, summaryAfter.reversedTransactionsCount)
        assertTrue(summaryAfter.isLedgerBalanced)
        assertEquals(0L, MarketplaceEngine.computeLedgerImbalancePaise(ledger))
    }

    @Test
    fun `crypto validation, masking, and HTTPS backend SSRF protections work properly`() {
        assertTrue(PayoutVaultCrypto.isValidIfsc("HDFC0001234"))
        assertFalse(PayoutVaultCrypto.isValidIfsc("HDFC1001234")) // 5th char must be '0'
        assertTrue(PayoutVaultCrypto.isValidBankAccountNumber("123456789012"))
        assertFalse(PayoutVaultCrypto.isValidBankAccountNumber("12345"))
        assertTrue(PayoutVaultCrypto.isValidUpiVpa("9980536289-1@naviaxis"))
        assertFalse(PayoutVaultCrypto.isValidUpiVpa("invalid-upi"))

        assertEquals("XXXX-XXXX-9012", PayoutVaultCrypto.maskAccountNumber("123456789012"))
        assertEquals("99***@naviaxis", PayoutVaultCrypto.maskUpiId("9980536289-1@naviaxis"))
        assertEquals("+91-XXXXXX6289", PayoutVaultCrypto.maskMobileNumber("+919980536289"))
        assertTrue(PayoutVaultCrypto.isValidMobileNumber("+919980536289"))
        assertFalse(PayoutVaultCrypto.isValidMobileNumber("12345"))
        assertTrue(PayoutVaultCrypto.conflictsWithOwnerSettlement("9980536289-1@naviaxis"))
        assertFalse(PayoutVaultCrypto.conflictsWithOwnerSettlement("customer@oksbi"))

        val encrypted = PayoutVaultCrypto.encryptSensitiveField("123456789012")
        assertFalse(encrypted.contains("123456789012"))

        // Reject payouts to another user's destination or unverified mobile number
        val premiumUser = sampleUser(premiumActive = true)
        val foreignDest = sampleVerifiedDest(PayoutMethodType.UPI, userId = "other_user")
        val unverifiedPhoneDest = sampleVerifiedDest(PayoutMethodType.UPI, mobileVerified = false)
        val validSummary = MarketplaceEngine.computeEarningsSummary(
            sales = listOf(
                DataSaleTransaction(
                    transactionId = "TX-SEP",
                    idempotencyKey = "IDEM-SEP",
                    userId = premiumUser.userId,
                    operatorId = SimOperatorId.AIRTEL,
                    dataMb = 1024L,
                    grossPaise = 1000L,
                    customerSharePaise = 750L,
                    platformCommissionPaise = 250L,
                    splitApplied = true,
                    serverVerified = true,
                    operatorRefId = "OP-SEP",
                    status = DataSaleStatus.VERIFIED_SUCCESS,
                    ownerSettlementStatus = OwnerSettlementStatus.SETTLED,
                    statusNote = "Verified",
                    createdAtEpochMs = 1L,
                    updatedAtEpochMs = 1L
                )
            ),
            withdrawals = emptyList(),
            ledgerEntries = emptyList()
        )
        assertTrue(
            MarketplaceEngine.initiateWithdrawal(
                user = premiumUser,
                amountPaise = 200L,
                destination = foreignDest,
                summary = validSummary,
                existingWithdrawals = emptyList(),
                idempotencyKey = "WDR-FOREIGN",
                backendConfigured = true
            ).isFailure
        )
        assertTrue(
            MarketplaceEngine.initiateWithdrawal(
                user = premiumUser,
                amountPaise = 200L,
                destination = unverifiedPhoneDest,
                summary = validSummary,
                existingWithdrawals = emptyList(),
                idempotencyKey = "WDR-NOPHONE",
                backendConfigured = true
            ).isFailure
        )

        // Reject plaintext HTTP, localhost, and private networks
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("http://api.proton.in"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://localhost:8443"))
        assertFalse(MarketplaceBackendClient.isValidProductionBackendUrl("https://192.168.1.10"))
        assertTrue(MarketplaceBackendClient.isValidProductionBackendUrl("https://api.proton-marketplace.example.com"))

        // Sale precondition blocks unconfigured backend
        val authorizedAirtel = SimOperatorDetector.buildOperatorCatalog(
            detectedOperator = SimOperatorId.AIRTEL,
            detectedCarrierLabel = "Airtel",
            detectedMccMnc = "40410",
            backendAuthorizedOperators = mapOf(SimOperatorId.AIRTEL to 1024L)
        ).first { it.operatorId == SimOperatorId.AIRTEL }

        assertNotNull(
            MarketplaceEngine.validateSalePreconditions(
                user = premiumUser,
                operator = authorizedAirtel,
                tier = MarketplaceEngine.DEFAULT_PRICING_TIERS.first(),
                backendConfigured = false
            )
        )
        assertNull(
            MarketplaceEngine.validateSalePreconditions(
                user = premiumUser,
                operator = authorizedAirtel,
                tier = MarketplaceEngine.DEFAULT_PRICING_TIERS.first(),
                backendConfigured = true
            )
        )
    }

    @Test
    fun `automatic 200 minimum threshold blocks 199 and sweeps full balance for 200, 350, and 850`() {
        val user = sampleUser(premiumActive = true)
        val dest = sampleVerifiedDest(PayoutMethodType.UPI)

        fun summaryWithVerifiedBalance(customerPaise: Long, pendingSalesGrossPaise: Long = 0L): com.example.domain.marketplace.CustomerEarningsSummary {
            val verifiedTx = DataSaleTransaction(
                transactionId = "TX-SWEEP-$customerPaise",
                idempotencyKey = "IDEM-$customerPaise",
                userId = user.userId,
                operatorId = SimOperatorId.AIRTEL,
                dataMb = 2048L,
                grossPaise = (customerPaise * 100L) / 75L,
                customerSharePaise = customerPaise,
                platformCommissionPaise = ((customerPaise * 100L) / 75L) - customerPaise,
                splitApplied = true,
                serverVerified = true,
                operatorRefId = "OP-$customerPaise",
                status = DataSaleStatus.VERIFIED_SUCCESS,
                ownerSettlementStatus = OwnerSettlementStatus.SETTLED,
                statusNote = "Verified",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 1_000L
            )
            val allSales = buildList {
                add(verifiedTx)
                if (pendingSalesGrossPaise > 0L) {
                    add(
                        DataSaleTransaction(
                            transactionId = "TX-PENDING",
                            idempotencyKey = "IDEM-PENDING",
                            userId = user.userId,
                            operatorId = SimOperatorId.JIO,
                            dataMb = 1024L,
                            grossPaise = pendingSalesGrossPaise,
                            customerSharePaise = 0L,
                            platformCommissionPaise = 0L,
                            splitApplied = false,
                            serverVerified = false,
                            operatorRefId = null,
                            status = DataSaleStatus.OPERATOR_TRANSFER_PENDING,
                            ownerSettlementStatus = OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
                            statusNote = "Awaiting carrier confirmation",
                            createdAtEpochMs = 1_500L,
                            updatedAtEpochMs = 1_500L
                        )
                    )
                }
            }
            return MarketplaceEngine.computeEarningsSummary(allSales, emptyList(), emptyList())
        }

        // Case 1: ₹199.00 (19,900 paise) -> Below threshold, even if ₹500 pending exists!
        val summary199 = summaryWithVerifiedBalance(customerPaise = 19_900L, pendingSalesGrossPaise = 50_000L)
        assertEquals(19_900L, summary199.availableBalancePaise)
        assertEquals(37_500L, summary199.pendingOrDisputedSalesPaise)
        val eval199 = MarketplaceEngine.evaluateAutoWithdrawalEligibility(
            user = user,
            destination = dest,
            summary = summary199,
            existingWithdrawals = emptyList(),
            backendConfigured = true
        )
        assertTrue(eval199 is AutoWithdrawalEvaluation.BelowThreshold)
        assertTrue(
            MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
                user = user,
                destination = dest,
                summary = summary199,
                existingWithdrawals = emptyList(),
                idempotencyKey = "SWEEP-199",
                backendConfigured = true
            ).isFailure
        )

        // Case 2: ₹200.00 -> sweeps exact ₹200.00
        val sweep200 = MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
            user = user,
            destination = dest,
            summary = summaryWithVerifiedBalance(20_000L),
            existingWithdrawals = emptyList(),
            idempotencyKey = "SWEEP-200",
            backendConfigured = true
        ).getOrThrow().first
        assertEquals(20_000L, sweep200.amountPaise)

        // Case 3: ₹350.00 -> sweeps full ₹350.00 (never capped to ₹200)
        val sweep350 = MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
            user = user,
            destination = dest,
            summary = summaryWithVerifiedBalance(35_000L),
            existingWithdrawals = emptyList(),
            idempotencyKey = "SWEEP-350",
            backendConfigured = true
        ).getOrThrow().first
        assertEquals(35_000L, sweep350.amountPaise)

        // Case 4: ₹850.00 -> sweeps full ₹850.00
        val sweep850 = MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
            user = user,
            destination = dest,
            summary = summaryWithVerifiedBalance(85_000L),
            existingWithdrawals = emptyList(),
            idempotencyKey = "SWEEP-850",
            backendConfigured = true
        ).getOrThrow().first
        assertEquals(85_000L, sweep850.amountPaise)
    }

    @Test
    fun `ordinary unlimited plans are blocked while partner-authorized unlimited plans are permitted`() {
        val user = sampleUser(premiumActive = true)

        val operatorWithoutUnlimited = SimOperatorDetector.buildOperatorCatalog(
            detectedOperator = SimOperatorId.JIO,
            detectedCarrierLabel = "Jio 5G",
            detectedMccMnc = "405840",
            backendAuthorizedOperators = mapOf(SimOperatorId.JIO to 5120L),
            unlimitedPermittedOperators = emptySet()
        ).first { it.operatorId == SimOperatorId.JIO }

        assertFalse(operatorWithoutUnlimited.isUnlimitedSellingEnabled)
        val blockedMsg = MarketplaceEngine.validateSalePreconditions(
            user = user,
            operator = operatorWithoutUnlimited,
            tier = MarketplaceEngine.UNLIMITED_RETAIL_PLAN_TIER,
            backendConfigured = true
        )
        assertNotNull(blockedMsg)
        assertTrue(blockedMsg!!.contains("unlimited", ignoreCase = true))

        val operatorWithUnlimited = SimOperatorDetector.buildOperatorCatalog(
            detectedOperator = SimOperatorId.AIRTEL,
            detectedCarrierLabel = "Airtel Commercial",
            detectedMccMnc = "40410",
            backendAuthorizedOperators = mapOf(SimOperatorId.AIRTEL to 5120L),
            unlimitedPermittedOperators = setOf(SimOperatorId.AIRTEL)
        ).first { it.operatorId == SimOperatorId.AIRTEL }

        val permittedUnlimitedTier = DataSellTier(
            tierId = "tier_commercial_unlimited",
            dataMb = 2048L,
            label = "Partner Unlimited Pool",
            pricePaise = 2000L,
            updatedByAdminEpochMs = 1L,
            pricingSource = "Commercial Carrier API",
            planCategory = DataPlanCategory.UNLIMITED_PLAN,
            resalePermittedByOperator = true
        )
        assertTrue(operatorWithUnlimited.isUnlimitedSellingEnabled)
        assertNull(
            MarketplaceEngine.validateSalePreconditions(
                user = user,
                operator = operatorWithUnlimited,
                tier = permittedUnlimitedTier,
                backendConfigured = true
            )
        )
    }

    @Test
    fun `failed withdrawal restores balance, supports bounded safe retry, and computes admin metrics accurately`() {
        val user = sampleUser(premiumActive = true)
        val dest = sampleVerifiedDest(PayoutMethodType.BANK_IMPS)
        val ownerVerified = OwnerSettlementConfig(
            upiId = "9980536289-1@naviaxis",
            ownershipVerified = true,
            accountHolderAuthorized = true,
            providerApproved = true,
            providerName = "Sandbox"
        )
        val ledger = mutableListOf<LedgerEntry>()
        val draft = DataSaleTransaction(
            transactionId = "TX-RETRY-SALE",
            idempotencyKey = "IDEM-RETRY-SALE",
            userId = user.userId,
            operatorId = SimOperatorId.VI,
            dataMb = 4096L,
            grossPaise = 40_000L, // ₹400 gross -> ₹300 customer (30,000p), ₹100 commission (10,000p)
            customerSharePaise = 0L,
            platformCommissionPaise = 0L,
            splitApplied = false,
            serverVerified = false,
            operatorRefId = null,
            status = DataSaleStatus.OPERATOR_TRANSFER_PENDING,
            ownerSettlementStatus = OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
            statusNote = "Pending",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L
        )
        val (verifiedSale, saleEntries) = MarketplaceEngine.applyVerifiedDataSale(
            tx = draft,
            operatorTransferConfirmed = true,
            serverSignatureVerified = true,
            operatorReferenceId = "VI-991",
            ownerConfig = ownerVerified,
            existingEntries = ledger
        ).getOrThrow()
        ledger.addAll(saleEntries)

        val sales = listOf(verifiedSale)
        val withdrawals = mutableListOf<com.example.domain.marketplace.WithdrawalRecord>()
        val initialSummary = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
        assertEquals(30_000L, initialSummary.availableBalancePaise)

        // Full-balance sweep of ₹300.00
        val (wdr, reserveEntries) = MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
            user = user,
            destination = dest,
            summary = initialSummary,
            existingWithdrawals = withdrawals,
            idempotencyKey = "WDR-RETRY-KEY",
            backendConfigured = true
        ).getOrThrow()
        withdrawals.add(wdr)
        ledger.addAll(reserveEntries)

        // Temporary NPCI timeout fails retryably -> available balance restored to ₹300.00
        val callbacks = mutableSetOf<String>()
        val (failedWdr, refundEntries) = MarketplaceEngine.applyPayoutWebhookCallback(
            record = wdr,
            callbackEventId = "CB-FAIL-TEMP",
            processedCallbackIds = callbacks,
            newStatus = WithdrawalStatus.FAILED,
            providerReferenceId = null,
            providerMessage = "NPCI switch temporary timeout",
            estimatedResolution = "Retryable",
            existingEntries = ledger,
            retryableFailure = true,
            failureCode = "GATEWAY_TIMEOUT"
        ).getOrThrow()
        withdrawals[0] = failedWdr
        ledger.addAll(refundEntries)

        val summaryAfterFail = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
        assertEquals(30_000L, summaryAfterFail.availableBalancePaise)
        assertEquals(0L, MarketplaceEngine.computeLedgerImbalancePaise(ledger))

        // Safe retry #1 succeeds and creates retry-scoped idempotency key & balanced ledger
        val (retriedWdr, retryReserve) = MarketplaceEngine.prepareSafeRetry(
            failedRecord = failedWdr,
            summary = summaryAfterFail,
            existingWithdrawals = withdrawals,
            backendConfigured = true
        ).getOrThrow()
        assertEquals(1, retriedWdr.retryCount)
        assertEquals("WDR-RETRY-KEY-R1", retriedWdr.idempotencyKey)
        withdrawals[0] = retriedWdr
        ledger.addAll(retryReserve)
        assertEquals(0L, MarketplaceEngine.computeLedgerImbalancePaise(ledger))

        // Permanent failure blocks auto-retry
        val permanentFailed = retriedWdr.copy(
            status = WithdrawalStatus.FAILED,
            retryableFailure = false,
            failureCode = "INVALID_IFSC"
        )
        assertTrue(
            MarketplaceEngine.prepareSafeRetry(
                failedRecord = permanentFailed,
                summary = summaryAfterFail,
                existingWithdrawals = listOf(permanentFailed),
                backendConfigured = true
            ).isFailure
        )

        // Admin metrics roll up cleanly
        val adminMetrics = MarketplaceEngine.computeAdminMetrics(
            sales = sales,
            withdrawals = withdrawals,
            customersCount = 1,
            auditLogsCount = 4,
            sandboxModeActive = true
        )
        assertEquals(1, adminMetrics.totalVerifiedSalesCount)
        assertEquals(40_000L, adminMetrics.totalGrossSalesPaise)
        assertEquals(30_000L, adminMetrics.totalCustomerEarningsPaise)
        assertEquals(10_000L, adminMetrics.totalPlatformCommissionPaise)
        assertEquals(1, adminMetrics.pendingPayoutsCount)
        assertEquals(30_000L, adminMetrics.pendingPayoutsPaise)
        assertTrue(adminMetrics.sandboxModeActive)
    }
}
