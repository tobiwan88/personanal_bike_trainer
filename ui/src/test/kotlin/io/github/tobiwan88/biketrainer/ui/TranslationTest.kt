package io.github.tobiwan88.biketrainer.ui

import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.ui.component.explain
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.home.toDecimalOrNull
import io.github.tobiwan88.biketrainer.ui.home.toInput
import io.github.tobiwan88.biketrainer.workout.FreeRide
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TranslationTest {
    private val resources = RuntimeEnvironment.getApplication().resources

    @Test
    fun `every built-in title reads German`() {
        val tests = FtpTest.entries.map { WorkoutCatalogue.ftpTest(it).name }
        val titles = WorkoutCatalogue.workouts.map { it.workout.name } + tests + FreeRide.TITLE
        val unchanged = titles.filter { resources.workoutTitle(it) == it }

        assertEquals(emptyList(), unchanged.filterNot { it.startsWith("Tempo") || it.startsWith("VO₂max") })
        assertEquals("Grundlage 45", resources.workoutTitle("Endurance 45"))
        assertEquals("30/15 × 2 Sätze", resources.workoutTitle("30/15 × 2 sets"))
        assertEquals("Sweetspot 2 × 20", resources.workoutTitle("Sweet spot 2 × 20"))
    }

    @Test
    fun `the rider's own titles stay as typed`() {
        assertEquals("Endurance around the lake", resources.workoutTitle("Endurance around the lake"))
    }

    @Test
    fun `problems read German, also those the system words in English`() {
        val unsupported = InputException(Problem.FILE_TYPE_UNSUPPORTED, "Unsupported file type: a.txt", "a.txt")
        val outOfRange = InputException(Problem.MAX_GRADE_OUT_OF_RANGE, "Maximum grade must be between 0 and 40 %")

        assertEquals("Dateityp wird nicht unterstützt: a.txt", resources.explain(unsupported, R.string.problem_invalid_file))
        assertEquals("Die maximale Steigung muss zwischen 0 und 40 % liegen", resources.explain(outOfRange, R.string.problem_invalid_file))
        assertEquals("Dateizugriff fehlgeschlagen", resources.explain(IOException("EACCES"), R.string.problem_file_access))
    }

    @Test
    fun `decimals are typed and shown with a comma`() {
        assertEquals("72,5", 72.5.toInput())
        assertEquals("75", 75.0.toInput())
        assertEquals(72.5, "72,5".toDecimalOrNull())
    }
}
