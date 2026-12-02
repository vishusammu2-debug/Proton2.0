package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProtonDao {

    // Chat
    @Query("SELECT * FROM chat_messages ORDER BY timestampMs ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE isSavedOffline = 1 ORDER BY timestampMs DESC")
    fun observeSavedOfflineMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET isSavedOffline = :saved WHERE id = :id")
    suspend fun setMessageSavedOffline(id: Long, saved: Boolean)

    @Query("DELETE FROM chat_messages WHERE isSavedOffline = 0")
    suspend fun clearUnsavedMessages()

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    // Saved Notes
    @Query("SELECT * FROM saved_notes ORDER BY timestampMs DESC")
    fun observeSavedNotes(): Flow<List<SavedNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: SavedNoteEntity)

    @Query("DELETE FROM saved_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // Watchlist
    @Query("SELECT * FROM watchlist_symbols ORDER BY addedAtMs ASC")
    fun observeWatchlist(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlist(item: WatchlistEntity)

    @Query("DELETE FROM watchlist_symbols WHERE symbol = :symbol")
    suspend fun removeWatchlist(symbol: String)

    // Paper Trading
    @Query("SELECT * FROM paper_positions ORDER BY symbol ASC")
    fun observePaperPositions(): Flow<List<PaperPositionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPaperPosition(position: PaperPositionEntity)

    @Query("DELETE FROM paper_positions WHERE symbol = :symbol")
    suspend fun deletePaperPosition(symbol: String)

    @Query("SELECT * FROM paper_orders ORDER BY timestampMs DESC")
    fun observePaperOrders(): Flow<List<PaperOrderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPaperOrder(order: PaperOrderEntity)

    @Query("DELETE FROM paper_positions")
    suspend fun clearPaperPositions()

    @Query("DELETE FROM paper_orders")
    suspend fun clearPaperOrders()

    // Reels
    @Query("SELECT * FROM reels_items")
    fun observeReels(): Flow<List<ReelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReel(reel: ReelEntity)

    @Query("UPDATE reels_items SET isSavedOffline = :saved WHERE id = :id")
    suspend fun setReelSavedOffline(id: String, saved: Boolean)

    @Query("DELETE FROM reels_items WHERE id = :id")
    suspend fun deleteReel(id: String)

    // Users
    @Query("SELECT * FROM local_users WHERE userId = :userId LIMIT 1")
    fun observeUser(userId: String): Flow<LocalUserEntity?>

    @Query("SELECT * FROM local_users WHERE email = :email LIMIT 1")
    suspend fun findUserByEmail(email: String): LocalUserEntity?

    @Query("SELECT * FROM local_users WHERE userId = :userId LIMIT 1")
    suspend fun getUserById(userId: String): LocalUserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: LocalUserEntity)

    @Query("DELETE FROM local_users WHERE userId = :userId")
    suspend fun deleteUser(userId: String)

    // UPI Orders
    @Query("SELECT * FROM upi_orders ORDER BY createdAtEpochMs DESC")
    fun observeUpiOrders(): Flow<List<UpiOrderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUpiOrder(order: UpiOrderEntity)

    @Query("DELETE FROM upi_orders")
    suspend fun clearUpiOrders()

    // Data Marketplace Sales
    @Query("SELECT * FROM data_sale_transactions ORDER BY createdAtEpochMs DESC")
    fun observeDataSales(): Flow<List<DataSaleTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDataSale(tx: DataSaleTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDataSale(tx: DataSaleTransactionEntity)

    // Payout Destinations (Encrypted & Masked)
    @Query("SELECT * FROM payout_destinations ORDER BY updatedAtEpochMs DESC")
    fun observePayoutDestinations(): Flow<List<PayoutDestinationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayoutDestination(dest: PayoutDestinationEntity)

    @Query("DELETE FROM payout_destinations WHERE destinationId = :destinationId")
    suspend fun deletePayoutDestination(destinationId: String)

    @Query("DELETE FROM payout_destinations")
    suspend fun clearPayoutDestinations()

    // Withdrawals
    @Query("SELECT * FROM withdrawal_requests ORDER BY createdAtEpochMs DESC")
    fun observeWithdrawals(): Flow<List<WithdrawalRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWithdrawal(withdrawal: WithdrawalRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWithdrawal(withdrawal: WithdrawalRequestEntity)

    // Double-Entry Ledger
    @Query("SELECT * FROM double_entry_ledger ORDER BY createdAtEpochMs DESC")
    fun observeLedgerEntries(): Flow<List<DoubleEntryLedgerEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntries(entries: List<DoubleEntryLedgerEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLedgerEntriesIgnoreConflicts(entries: List<DoubleEntryLedgerEntity>)

    // Support & Complaints
    @Query("SELECT * FROM support_complaints ORDER BY createdAtEpochMs DESC")
    fun observeSupportTickets(): Flow<List<SupportComplaintEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTicket(ticket: SupportComplaintEntity)

    // Immutable Financial & Security Audit Trail (append-only)
    @Query("SELECT * FROM audit_logs ORDER BY createdAtEpochMs DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLogs(logs: List<AuditLogEntity>)

    // PROTON AI Data Rewards — Survey & Research Submissions
    @Query("SELECT * FROM reward_submissions ORDER BY createdAtEpochMs DESC")
    fun observeRewardSubmissions(): Flow<List<RewardSubmissionEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRewardSubmission(sub: RewardSubmissionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRewardSubmission(sub: RewardSubmissionEntity)

    // PROTON AI Data Rewards — Consented Voluntary Information
    @Query("SELECT * FROM personal_consents ORDER BY updatedAtEpochMs DESC")
    fun observePersonalConsents(): Flow<List<PersonalConsentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonalConsent(consent: PersonalConsentEntity)

    @Query("DELETE FROM personal_consents WHERE consentId = :consentId")
    suspend fun deletePersonalConsent(consentId: String)
}
