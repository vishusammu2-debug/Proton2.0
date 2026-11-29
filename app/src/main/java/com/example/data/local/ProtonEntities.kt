package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: String,
    val role: String,
    val content: String,
    val detectedLanguageId: String,
    val secondaryLanguageId: String?,
    val isMixedLanguage: Boolean,
    val confidence: Float,
    val needsClarification: Boolean,
    val actionNote: String?,
    val isSavedOffline: Boolean,
    val timestampMs: Long
)

@Entity(tableName = "saved_notes")
data class SavedNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String,
    val languageId: String,
    val category: String,
    val timestampMs: Long
)

@Entity(tableName = "watchlist_symbols")
data class WatchlistEntity(
    @PrimaryKey val symbol: String,
    val displayName: String,
    val exchange: String,
    val addedAtMs: Long
)

@Entity(tableName = "paper_positions")
data class PaperPositionEntity(
    @PrimaryKey val symbol: String,
    val exchange: String,
    val quantity: Int,
    val avgBuyPrice: Double
)

@Entity(tableName = "paper_orders")
data class PaperOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val side: String,
    val quantity: Int,
    val executionPrice: Double,
    val timestampMs: Long
)

@Entity(tableName = "reels_items")
data class ReelEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val sourceLabel: String,
    val videoUri: String,
    val isUserImported: Boolean,
    val isSavedOffline: Boolean,
    val durationLabel: String
)

@Entity(tableName = "local_users")
data class LocalUserEntity(
    @PrimaryKey val userId: String,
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

@Entity(tableName = "upi_orders")
data class UpiOrderEntity(
    @PrimaryKey val orderId: String,
    val beneficiaryUpiId: String,
    val amountInr: Int,
    val durationMonths: Int,
    val status: String,
    val note: String,
    val createdAtEpochMs: Long
)
