package io.github.tobiwan88.velopace.storage.session

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RideSample
import kotlinx.coroutines.flow.Flow

data class AddedRide(val sessionId: Long, val isNew: Boolean)

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Insert
    suspend fun insert(sample: SampleEntity)

    @Insert
    suspend fun insert(samples: List<SampleEntity>)

    @Insert
    suspend fun insert(event: RideEventEntity)

    /**
     * A finished ride that shares more than half of the shorter one's time with the given span.
     * Nobody rides twice at once, so it is the same ride.
     */
    @Query(
        "SELECT id FROM sessions WHERE ended_at_ms IS NOT NULL AND " +
            "2 * (MIN(ended_at_ms, :endedAtMs) - MAX(started_at_ms, :startedAtMs)) > " +
            "MIN(ended_at_ms - started_at_ms, :endedAtMs - :startedAtMs) LIMIT 1",
    )
    suspend fun findSameRide(startedAtMs: Long, endedAtMs: Long): Long?

    /** A finished ride began within a minute of this. */
    @Query(
        "SELECT EXISTS (SELECT 1 FROM sessions WHERE ended_at_ms IS NOT NULL " +
            "AND started_at_ms BETWEEN :startedAtMs - 60000 AND :startedAtMs + 60000)",
    )
    suspend fun hasRideStartingAt(startedAtMs: Long): Boolean

    /** Stores a finished ride as a whole, or nothing if it is already there. */
    @Transaction
    suspend fun addUnlessPresent(session: SessionEntity, samples: List<RideSample>): AddedRide {
        findSameRide(session.startedAtMs, requireNotNull(session.endedAtMs))?.let { return AddedRide(it, isNew = false) }
        val sessionId = insert(session)
        insert(samples.map { it.toEntity(sessionId) })
        return AddedRide(sessionId, isNew = true)
    }

    /** Ends every open session at its last sample. */
    @Transaction
    suspend fun closeOpenSessions() {
        deleteOpenWithoutSamples()
        endOpenAtLastSample()
    }

    /** Closes the rides the app was killed in, and notes that on each. */
    @Transaction
    suspend fun recoverOpenSessions() {
        deleteOpenWithoutSamples()
        noteOpenAsNotEndedCleanly()
        endOpenAtLastSample()
    }

    @Query(
        "INSERT INTO ride_events (session_id, recorded_at_ms, type) " +
            "SELECT id, (SELECT MAX(recorded_at_ms) FROM samples WHERE session_id = sessions.id), 'NOT_ENDED_CLEANLY' " +
            "FROM sessions WHERE ended_at_ms IS NULL",
    )
    suspend fun noteOpenAsNotEndedCleanly()

    @Query("DELETE FROM sessions WHERE ended_at_ms IS NULL AND NOT EXISTS (SELECT 1 FROM samples WHERE session_id = sessions.id)")
    suspend fun deleteOpenWithoutSamples()

    @Query(
        "UPDATE sessions SET ended_at_ms = " +
            "(SELECT MAX(recorded_at_ms) FROM samples WHERE session_id = sessions.id) WHERE ended_at_ms IS NULL",
    )
    suspend fun endOpenAtLastSample()

    @Query(
        "SELECT id, title, started_at_ms, ended_at_ms, profile FROM sessions " +
            "LEFT JOIN ride_stats ON session_id = id WHERE ended_at_ms IS NOT NULL ORDER BY started_at_ms DESC",
    )
    fun observeFinished(): Flow<List<HistoryRow>>

    /** Finished real rides long enough to count as training. Until its stats are computed, pauses count too. */
    @Query(
        "SELECT title, started_at_ms, effort, ftp_test, IFNULL(hard_seconds, 0) AS hard_seconds, " +
            "hard_planned_ms, hard_ridden_ms, hard_erg_off_ms FROM sessions " +
            "LEFT JOIN ride_stats ON ride_stats.session_id = id " +
            "LEFT JOIN workout_outcomes ON workout_outcomes.session_id = id " +
            "WHERE ended_at_ms IS NOT NULL AND IFNULL(riding_ms, ended_at_ms - started_at_ms) >= :minimumMs " +
            "AND simulated = 0",
    )
    fun observeRides(minimumMs: Long): Flow<List<RideRow>>

    /** Of real rides, as are the best efforts. */
    @Query("SELECT started_at_ms, riding_ms FROM sessions JOIN ride_stats ON session_id = id WHERE simulated = 0")
    fun observeRidingTimes(): Flow<List<RidingTimeRow>>

    @Query(
        "SELECT seconds, MAX(watts) AS watts FROM best_efforts JOIN sessions ON id = session_id " +
            "WHERE simulated = 0 GROUP BY seconds",
    )
    fun observeBestEfforts(): Flow<List<BestEffortRow>>

    @Query(
        "SELECT COUNT(*) FROM sessions WHERE ended_at_ms IS NOT NULL " +
            "AND id NOT IN (SELECT session_id FROM ride_stats)",
    )
    fun observeUnsummarizedCount(): Flow<Int>

    /** The newest first, because the next suggestion depends on them. */
    @Query(
        "SELECT id, ftp_watts FROM sessions WHERE ended_at_ms IS NOT NULL " +
            "AND id NOT IN (SELECT session_id FROM ride_stats) ORDER BY started_at_ms DESC LIMIT :limit",
    )
    suspend fun unsummarized(limit: Int): List<UnsummarizedRide>

    @Insert
    suspend fun insert(stats: RideStatsEntity)

    @Insert
    suspend fun insertEfforts(efforts: List<BestEffortEntity>)

    /** Skips rides deleted while their stats were computed. */
    @Transaction
    suspend fun save(summaries: List<Pair<RideStatsEntity, List<BestEffortEntity>>>) {
        summaries.forEach { (stats, efforts) ->
            if (find(stats.sessionId) != null) {
                insert(stats)
                insertEfforts(efforts)
            }
        }
    }

    /** Skips a ride that was dropped because nothing of it was recorded. */
    @Transaction
    suspend fun saveOutcome(outcome: WorkoutOutcomeEntity) {
        if (find(outcome.sessionId) != null) insert(outcome)
    }

    @Insert
    suspend fun insert(outcome: WorkoutOutcomeEntity)

    @Query(
        "SELECT id, title, started_at_ms, effort, ftp_test, imported, riding_ms, training_load, start_intensity_percent, " +
            "difficulty, limiter, hard_planned_ms, hard_ridden_ms, hard_erg_off_ms, intensity_drop_percent, ftp_test_completed, " +
            "(SELECT MIN(recorded_at_ms) FROM ride_events WHERE ride_events.session_id = sessions.id AND type = 'TEST_EFFORT_ENDED') " +
            "AS test_ended_at_ms FROM sessions " +
            "JOIN ride_stats ON ride_stats.session_id = id " +
            "LEFT JOIN workout_outcomes ON workout_outcomes.session_id = id " +
            "WHERE started_at_ms >= :sinceMs AND simulated = 0",
    )
    fun observeRecordRows(sinceMs: Long): Flow<List<RecordRow>>

    @Query(
        "SELECT session_id, seconds, watts FROM best_efforts JOIN sessions ON id = session_id " +
            "WHERE started_at_ms >= :sinceMs AND simulated = 0",
    )
    fun observeRecordEfforts(sinceMs: Long): Flow<List<RideEffortRow>>

    /** Oldest first. */
    @Query("SELECT * FROM sessions WHERE ended_at_ms IS NOT NULL ORDER BY started_at_ms, id")
    suspend fun finished(): List<SessionEntity>

    @Query("SELECT * FROM workout_outcomes WHERE session_id = :sessionId")
    suspend fun outcome(sessionId: Long): WorkoutOutcomeEntity?

    @Query("UPDATE sessions SET ftp_test_completed = 1 WHERE id = :sessionId")
    suspend fun completeFtpTest(sessionId: Long)

    @Query("UPDATE sessions SET difficulty = :difficulty WHERE id = :sessionId")
    suspend fun setDifficulty(sessionId: Long, difficulty: RideDifficulty?)

    @Query("UPDATE sessions SET limiter = :limiter WHERE id = :sessionId")
    suspend fun setLimiter(sessionId: Long, limiter: RideLimiter?)

    @Query("UPDATE sessions SET effort = :effort WHERE id = :sessionId")
    suspend fun rate(sessionId: Long, effort: Int)

    @Query("UPDATE sessions SET note = :note WHERE id = :sessionId")
    suspend fun saveNote(sessionId: Long, note: String?)

    /**
     * Built-ins have no workout id. Check the original percentage targets of all common steps
     * as well as identity, so FTP changes and early stops are fine but edited targets are not.
     */
    @Query(
        """
        SELECT p.id, p.started_at_ms AS startedAtMs, p.ftp_watts AS ftpWatts, p.effort
        FROM sessions AS s JOIN sessions AS p ON p.started_at_ms < s.started_at_ms
        JOIN ride_events AS old ON old.session_id = p.id AND old.type = 'STEP_STARTED'
        JOIN ride_events AS cur ON cur.session_id = s.id AND cur.type = 'STEP_STARTED' AND cur.step = old.step
        WHERE s.id = :sessionId AND s.simulated = 0 AND p.simulated = 0
          AND s.ended_at_ms IS NOT NULL AND p.ended_at_ms IS NOT NULL
          AND p.workout_id IS s.workout_id AND (s.workout_id IS NOT NULL OR p.title = s.title)
        GROUP BY p.id
        HAVING MAX(old.target_start_percent IS NOT cur.target_start_percent
                OR old.target_end_percent IS NOT cur.target_end_percent) = 0
        ORDER BY p.started_at_ms DESC, p.id DESC
        """,
    )
    suspend fun previousWorkouts(sessionId: Long): List<PreviousWorkout>

    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun find(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM samples WHERE session_id = :sessionId ORDER BY recorded_at_ms")
    suspend fun samples(sessionId: Long): List<SampleEntity>

    @Query("SELECT * FROM ride_events WHERE session_id = :sessionId ORDER BY id")
    suspend fun events(sessionId: Long): List<RideEventEntity>

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun delete(sessionId: Long)
}
