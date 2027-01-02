package com.salik.agent.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Local Room entity storing past voice commands and agent execution outcomes
 * for instant offline search and replay.
 */
@Entity(
    tableName = "voice_command_history",
    indices = [
        Index(value = ["createdAtMs"]),
        Index(value = ["localeTag"])
    ]
)
data class VoiceCommandHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transcript: String,
    val intentType: String,
    val localeTag: String,
    val executionResult: String,
    val succeeded: Boolean,
    val source: String = "speech_recognizer",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface VoiceCommandHistoryDao {
    @Query("SELECT * FROM voice_command_history ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeAll(limit: Int = 200): Flow<List<VoiceCommandHistoryEntity>>

    @Query(
        """
        SELECT * FROM voice_command_history
        WHERE transcript LIKE '%' || :query || '%'
           OR executionResult LIKE '%' || :query || '%'
           OR intentType LIKE '%' || :query || '%'
        ORDER BY createdAtMs DESC
        LIMIT :limit
        """
    )
    fun search(query: String, limit: Int = 200): Flow<List<VoiceCommandHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: VoiceCommandHistoryEntity): Long

    @Query("DELETE FROM voice_command_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM voice_command_history")
    suspend fun clearAll()
}

/**
 * Repository wrapping [VoiceCommandHistoryDao] so ViewModels/UI never touch the DAO directly.
 */
class VoiceCommandHistoryRepository(
    private val dao: VoiceCommandHistoryDao
) {
    fun observeHistory(query: String = "", limit: Int = 200): Flow<List<VoiceCommandHistoryEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) dao.observeAll(limit) else dao.search(trimmed, limit)
    }

    suspend fun record(
        transcript: String,
        intentType: String,
        localeTag: String,
        executionResult: String,
        succeeded: Boolean = true,
        source: String = "speech_recognizer",
        createdAtMs: Long = System.currentTimeMillis()
    ): Long {
        val cleanTranscript = transcript.trim()
        if (cleanTranscript.isEmpty()) return -1L
        return dao.insert(
            VoiceCommandHistoryEntity(
                transcript = cleanTranscript,
                intentType = intentType.ifBlank { "GeneralQuery" },
                localeTag = localeTag.ifBlank { "en-US" },
                executionResult = executionResult.trim(),
                succeeded = succeeded,
                source = source,
                createdAtMs = createdAtMs
            )
        )
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

/**
 * Strictly additive Room migration from v7 to v8 adding `voice_command_history`.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `voice_command_history` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `transcript` TEXT NOT NULL,
                `intentType` TEXT NOT NULL,
                `localeTag` TEXT NOT NULL,
                `executionResult` TEXT NOT NULL,
                `succeeded` INTEGER NOT NULL,
                `source` TEXT NOT NULL,
                `createdAtMs` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_voice_command_history_createdAtMs` ON `voice_command_history` (`createdAtMs`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_voice_command_history_localeTag` ON `voice_command_history` (`localeTag`)"
        )
    }
}
