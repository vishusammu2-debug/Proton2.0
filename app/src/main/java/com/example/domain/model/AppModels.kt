package com.example.domain.model

data class ChatMessage(
    val id: Long = 0L,
    val conversationId: String = "default",
    val role: String, // "user" or "assistant"
    val content: String,
    val detectedLanguage: SupportedLanguage,
    val secondaryLanguage: SupportedLanguage? = null,
    val isMixedLanguage: Boolean = false,
    val confidence: Float = 1f,
    val needsClarification: Boolean = false,
    val actionNote: String? = null,
    val isSavedOffline: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SavedNote(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val languageId: String,
    val category: String, // "AI" or "TRADING"
    val timestampMs: Long = System.currentTimeMillis()
)

data class OhlcvCandle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class TechnicalAnalysisSummary(
    val rsi14: Double?,
    val macdLine: Double?,
    val macdSignal: Double?,
    val macdHistogram: Double?,
    val ema9: Double?,
    val ema21: Double?,
    val sma20: Double?,
    val sma50: Double?,
    val atr14: Double?,
    val avgVolume20: Double?,
    val latestVolume: Long?,
    val support1: Double?,
    val resistance1: Double?,
    val pivot: Double?,
    val rsiSeries: List<Double?> = emptyList(),
    val sma20Series: List<Double?> = emptyList(),
    val ema9Series: List<Double?> = emptyList()
)

data class StockQuoteResult(
    val symbol: String,
    val exchange: String,
    val companyName: String,
    val price: Double,
    val previousClose: Double,
    val changePercent: Double,
    val currency: String,
    val providerName: String,
    val isDelayed: Boolean,
    val delayNote: String,
    val lastUpdatedEpochMs: Long,
    val candles: List<OhlcvCandle>,
    val indicators: TechnicalAnalysisSummary
)

data class PaperPosition(
    val symbol: String,
    val exchange: String,
    val quantity: Int,
    val avgBuyPrice: Double
)

data class PaperOrder(
    val id: Long = 0L,
    val symbol: String,
    val side: String, // "BUY" or "SELL"
    val quantity: Int,
    val executionPrice: Double,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ReelItem(
    val id: String,
    val title: String,
    val description: String,
    val sourceLabel: String,
    val videoUri: String,
    val isUserImported: Boolean,
    val isSavedOffline: Boolean,
    val durationLabel: String
)

enum class VerificationStatus(val label: String) {
    UNVERIFIED_BACKEND_REQUIRED("UNVERIFIED // BACKEND AUTH REQUIRED"),
    EMAIL_OTP_PENDING("EMAIL OTP PENDING"),
    PHONE_OTP_PENDING("PHONE OTP PENDING")
}

data class LocalUserAccount(
    val userId: String,
    val fullName: String,
    val email: String,
    val phone: String,
    val passwordHash: String,
    val passwordSalt: String,
    val emailVerified: Boolean,
    val phoneVerified: Boolean,
    val verificationStatus: String,
    val trialStartEpochMs: Long,
    val trialExpiryEpochMs: Long,
    val premiumActive: Boolean,
    val premiumExpiryEpochMs: Long?,
    val createdAtEpochMs: Long
)

enum class PaymentOrderStatus(val label: String) {
    MERCHANT_VERIFICATION_REQUIRED("SETUP WARNING // MERCHANT UNVERIFIED"),
    PENDING_SERVER_VERIFICATION("PENDING SERVER VERIFICATION"),
    CONFIRMED("CONFIRMED"),
    FAILED("FAILED")
}

data class UpiPaymentOrder(
    val orderId: String,
    val beneficiaryUpiId: String,
    val amountInr: Int,
    val durationMonths: Int,
    val status: PaymentOrderStatus,
    val note: String,
    val createdAtEpochMs: Long
)
