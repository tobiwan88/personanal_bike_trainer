package io.github.tobiwan88.biketrainer.storage.session

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Insert
    suspend fun insert(sample: SampleEntity)

    /** Ends every open session at its last sample; also recovers rides after the app was killed. */
    @Transaction
    suspend fun closeOpenSessions() {
        deleteOpenWithoutSamples()
        endOpenAtLastSample()
    }

    @Query("DELETE FROM sessions WHERE ended_at_ms IS NULL AND id NOT IN (SELECT session_id FROM samples)")
    suspend fun deleteOpenWithoutSamples()

    @Query(
        "UPDATE sessions SET ended_at_ms = " +
            "(SELECT MAX(recorded_at_ms) FROM samples WHERE session_id = sessions.id) WHERE ended_at_ms IS NULL",
    )
    suspend fun endOpenAtLastSample()

    @Query("SELECT * FROM sessions WHERE ended_at_ms IS NOT NULL ORDER BY started_at_ms DESC")
    fun observeFinished(): Flow<List<SessionEntity>>

    /** Finished rides long enough to count as training. */
    @Query(
        "SELECT started_at_ms, effort, (SELECT COUNT(*) FROM samples WHERE session_id = sessions.id " +
            "AND power_watts >= sessions.ftp_watts * :hardFtpShare) AS hard_seconds FROM sessions " +
            "WHERE ended_at_ms - started_at_ms >= :minimumMs",
    )
    fun observeRides(hardFtpShare: Double, minimumMs: Long): Flow<List<RideRow>>

    @Query("UPDATE sessions SET effort = :effort WHERE id = :sessionId")
    suspend fun rate(sessionId: Long, effort: Int)

    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun find(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM samples WHERE session_id = :sessionId ORDER BY recorded_at_ms")
    suspend fun samples(sessionId: Long): List<SampleEntity>

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun delete(sessionId: Long)
}
