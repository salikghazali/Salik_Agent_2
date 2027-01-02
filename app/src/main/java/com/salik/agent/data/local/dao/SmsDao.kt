package com.salik.agent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.salik.agent.data.local.entity.SmsMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(list: List<SmsMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SmsMessageEntity)

    @Query("SELECT * FROM sms_messages ORDER BY timestamp DESC LIMIT 1000")
    fun observeAll(): Flow<List<SmsMessageEntity>>

    @Query("SELECT * FROM sms_messages WHERE category = :category ORDER BY timestamp DESC LIMIT 500")
    fun observeByCategory(category: String): Flow<List<SmsMessageEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE body LIKE '%' || :q || '%'
           OR sender LIKE '%' || :q || '%'
           OR summaryUr LIKE '%' || :q || '%'
           OR summaryEn LIKE '%' || :q || '%'
           OR bankOrWallet LIKE '%' || :q || '%'
           OR billerName LIKE '%' || :q || '%'
           OR pnrOrTicket LIKE '%' || :q || '%'
        ORDER BY timestamp DESC
        LIMIT 200
        """
    )
    fun search(q: String): Flow<List<SmsMessageEntity>>

    @Query("SELECT * FROM sms_messages WHERE bodyHash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): SmsMessageEntity?

    @Query("SELECT * FROM sms_messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): SmsMessageEntity?

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE category = 'BILL_REMINDER' AND isPaid = 0 AND billDueDate IS NOT NULL
        ORDER BY billDueDate ASC
        """
    )
    fun observeUpcomingBills(): Flow<List<SmsMessageEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE category = 'TRAVEL'
        ORDER BY COALESCE(departureDatetime, checkinDatetime) ASC
        """
    )
    fun observeTravels(): Flow<List<SmsMessageEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE category = 'TRANSACTION' AND timestamp >= :from AND timestamp <= :to
        ORDER BY timestamp DESC
        """
    )
    fun observeTransactionsBetween(from: Long, to: Long): Flow<List<SmsMessageEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM sms_messages
        WHERE category = 'BILL_REMINDER'
          AND COALESCE(billerName, '') = :biller
          AND COALESCE(billAccountNo, '') = :accountNo
          AND COALESCE(billDueDate, '') = :dueDate
          AND COALESCE(amount, -1.0) = :amount
        """
    )
    suspend fun countMatchingBills(
        biller: String,
        accountNo: String,
        dueDate: String,
        amount: Double
    ): Int

    @Query("UPDATE sms_messages SET calendarEventId = :eventId WHERE id = :id")
    suspend fun updateCalendarEventId(id: String, eventId: Long)

    @Query("UPDATE sms_messages SET category = 'SPAM', isSpamOrPhishing = 1 WHERE id = :id")
    suspend fun markSpam(id: String)

    @Query("UPDATE sms_messages SET isPaid = :paid WHERE id = :id")
    suspend fun markPaid(id: String, paid: Boolean = true)

    @Query("DELETE FROM sms_messages WHERE id = :id")
    suspend fun deleteById(id: String)
}
