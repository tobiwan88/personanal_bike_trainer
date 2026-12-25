package io.github.tobiwan88.biketrainer.storage.adaptation

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Comeback
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Entity(tableName = "adaptation")
data class AdaptationEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    @ColumnInfo("intensity_percent") val intensityPercent: Int,
    @ColumnInfo("intensity_since_day") val intensitySinceDay: Long?,
    @ColumnInfo("comeback_day") val comebackDay: Long?,
    @ColumnInfo("comeback_percent") val comebackPercent: Int?,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}

@Entity(tableName = "answered_proposals")
data class AnsweredProposalEntity(
    @PrimaryKey val kind: String,
    @ColumnInfo("epoch_day") val epochDay: Long,
)

@Dao
interface AdaptationDao {
    @Query("SELECT * FROM adaptation")
    fun observeState(): Flow<AdaptationEntity?>

    @Query("SELECT * FROM answered_proposals")
    fun observeAnswers(): Flow<List<AnsweredProposalEntity>>

    @Upsert
    suspend fun save(state: AdaptationEntity)

    @Upsert
    suspend fun save(answer: AnsweredProposalEntity)
}

fun AdaptationDao.observeAdaptation(): Flow<Adaptation> = combine(observeState(), observeAnswers()) { row, answers ->
    val comeback = row?.comebackDay?.let { day ->
        row.comebackPercent?.let { Comeback(LocalDate.ofEpochDay(day), it) }
    }
    Adaptation(
        intensityPercent = row?.intensityPercent ?: 100,
        intensitySince = row?.intensitySinceDay?.let(LocalDate::ofEpochDay),
        comeback = comeback,
        answered = answers.mapNotNull { entry ->
            // A backup of a newer version may name a kind this one does not know.
            ProposalKind.entries.firstOrNull { it.name == entry.kind }?.let { it to LocalDate.ofEpochDay(entry.epochDay) }
        }.toMap(),
    )
}

/** Everything but the answers, which are saved by [answer]. */
suspend fun AdaptationDao.saveAdaptation(adaptation: Adaptation) = save(
    AdaptationEntity(
        intensityPercent = adaptation.intensityPercent,
        intensitySinceDay = adaptation.intensitySince?.toEpochDay(),
        comebackDay = adaptation.comeback?.since?.toEpochDay(),
        comebackPercent = adaptation.comeback?.percent,
    ),
)

suspend fun AdaptationDao.answer(kind: ProposalKind, day: LocalDate) =
    save(AnsweredProposalEntity(kind.name, day.toEpochDay()))
