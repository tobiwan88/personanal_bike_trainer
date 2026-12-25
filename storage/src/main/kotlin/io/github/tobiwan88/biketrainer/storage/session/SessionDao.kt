package io.github.tobiwan88.biketrainer.storage.session

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Insert
    suspend fun insert(sample: SampleEntity)

    @Query("UPDATE sessions SET ended_at_ms = :endedAtMs WHERE id = :sessionId")
    suspend fun finish(sessionId: Long, endedAtMs: Long)

    @Query("SELECT * FROM sessions WHERE ended_at_ms IS NOT NULL ORDER BY started_at_ms DESC")
    fun observeFinished(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE ended_at_ms IS NULL ORDER BY started_at_ms DESC")
    suspend fun findUnfinished(): List<SessionEntity>

    @Query("SELECT * FROM samples WHERE session_id = :sessionId ORDER BY recorded_at_ms")
    suspend fun samples(sessionId: Long): List<SampleEntity>

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun delete(sessionId: Long)
}
