package com.guitarpractice.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Settings
import com.guitarpractice.app.domain.toScore
import com.guitarpractice.app.ui.App
import com.guitarpractice.app.ui.theme.GuitarPracticeTheme
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Uses the app the way a person would. Screenshots are kept when run with -Pscreenshots=/some/folder. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = TestApp()
    private val repository = app.repository

    private fun launch(settings: Settings? = Settings(onboarded = true)) {
        if (settings != null) runBlocking { repository.updateSettings { settings } }
        compose.setContent { GuitarPracticeTheme { App(app.container) } }
    }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)

    /** Lets the app work between looks, since the test and the app share the main thread. */
    private fun waitUntil(condition: suspend () -> Boolean) = compose.waitUntil(10_000) {
        compose.waitForIdle()
        runBlocking { condition() }
    }

    private fun tap(text: String) {
        waitFor(text)
        compose.onAllNodesWithText(text).onFirst().performClick()
    }

    private fun tapTab(name: String) = compose.onAllNodesWithText(name).onLast().performClick()

    private fun screenshot(name: String) {
        val folder = System.getProperty("screenshots.dir") ?: return
        compose.waitForIdle()
        val view = (compose.onAllNodes(isRoot()).onLast().fetchSemanticsNode().root as ViewRootForTest).view
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(image)) }
        File(folder).mkdirs()
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `first run to first logged exercise`() {
        launch(settings = null)
        waitFor("What do you play?")
        screenshot("01-guitar")
        tap("Electric")
        tap("Next")
        screenshot("02-level")
        tap("Improver")
        tap("Next")
        compose.onNodeWithText("Every week").performClick()
        screenshot("03-schedule")
        tap("Make my plan")

        waitFor("This week's practice")
        compose.onNodeWithText("Start practising").assertIsDisplayed()
        screenshot("04-plan")
        val plan = runBlocking { repository.plan.first()!! }
        assertEquals(GuitarChoice.ELECTRIC, plan.guitar)
        assertEquals(Level.IMPROVER, plan.level)
        assertEquals(7, plan.periodDays)

        tap("Start practising")
        waitFor("How to practise it")
        tap("Finish")
        waitFor("How did it go?")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        tap("Getting there")
        screenshot("06-log")
        tap("Save")

        waitFor("1 of 4 done")
        compose.onNodeWithText("1 day in a row").assertIsDisplayed()
        val entry = runBlocking { repository.entries.first().single() }
        assertEquals(plan.items[0].exerciseId, entry.exerciseId)
        assertEquals(plan.items[0].minutes, entry.minutes)
        assertEquals(Rating.GETTING_THERE, entry.rating)
        screenshot("07-plan-started")
    }

    @Test
    fun `player follows the controls and stops on leaving`() {
        launch(Settings(onboarded = true, guitar = GuitarChoice.ACOUSTIC))
        waitFor("Today's practice")
        tapTab("Library")
        waitFor("Search exercises")
        screenshot("08-library")
        compose.onNode(hasSetTextAction()).performTextInput("rolling")
        tap("Rolling arpeggio in 6/8")
        waitFor("35 bpm")
        compose.onNodeWithContentDescription("Play").performClick()
        val exercise = catalogue["b-picking-rolling-arpeggio"]!!
        assertEquals(exercise.toScore(), app.player.playing)
        assertTrue(app.player.click && app.player.notes)
        compose.onNodeWithContentDescription("Faster").performClick()
        compose.onNodeWithText("Example").performClick()
        assertEquals(36, app.player.bpm)
        assertTrue(app.player.click && !app.player.notes)
        app.player.step.value = 3
        screenshot("05-exercise-tab")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertNull(app.player.playing)
    }

    @Test
    fun `strumming exercise shows arrows and chords`() {
        launch()
        tapLibraryExercise("Down, down-up")
        app.player.step.value = 11
        screenshot("05-exercise-strum")
    }

    private fun tapLibraryExercise(title: String) {
        waitFor("Today's practice")
        tapTab("Library")
        waitFor("Search exercises")
        compose.onNode(hasSetTextAction()).performTextInput(title)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().size >= 2 }
        compose.onAllNodesWithText(title).onLast().performClick()
        waitFor("How to practise it")
    }

    @Test
    fun `swapping and changing settings update the plan`() {
        launch()
        waitFor("Today's practice")
        val before = runBlocking { repository.plan.first()!! }
        val title = catalogue[before.items[0].exerciseId]!!.title
        compose.onNodeWithContentDescription("Swap $title for something else").performClick()
        waitUntil { repository.plan.first()!!.items != before.items }

        tapTab("Settings")
        waitFor("My level")
        screenshot("11-settings")
        compose.onNodeWithText("Advanced").performScrollTo().performClick()
        tapTab("Practice")
        tap("Make a new plan")
        waitUntil { repository.plan.first()!!.level == Level.ADVANCED }
        compose.waitUntilDoesNotExist(hasText("Make a new plan"), 10_000)
    }

    /** Several weeks of history, so that the charts have something to show. */
    private fun practiseForWeeks() = runBlocking {
        repeat(24) { day ->
            if (day % 3 != 2) {
                val nailed = if (day > 10) Rating.NAILED else Rating.GETTING_THERE
                repository.log("b-scales-c-major", 5 + day % 7, 50 + day * 2, nailed, if (day == 22) "Smoother with a lighter touch" else "")
                catalogue.all.filter { it.level == Level.BEGINNER }.drop(day).take(1).forEach {
                    repository.log(it.id, 6 + day % 4, it.tempo?.target, Rating.NAILED, "")
                }
            }
            app.clock.advance(Duration.ofDays(1))
        }
        catalogue.all.filter { it.level == Level.BEGINNER }.take(18).forEach {
            repository.log(it.id, 1, it.tempo?.target, Rating.NAILED, "")
        }
    }

    @Test
    fun `progress shows history, offers the next level and can undo a delete`() {
        practiseForWeeks()
        launch()
        waitFor("Today's practice")
        tapTab("Progress")
        waitFor("You're ready for Improver")
        screenshot("09-progress")
        val count = runBlocking { repository.entries.first().size }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Recent practice"))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Delete entry", substring = true))
        screenshot("10-progress-history")
        compose.onAllNodes(hasContentDescription("Delete entry", substring = true)).onFirst().performClick()
        waitUntil { repository.entries.first().size == count - 1 }
        tap("Undo")
        waitUntil { repository.entries.first().size == count }

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Move up to Improver"))
        tap("Move up to Improver")
        waitUntil { repository.plan.first()!!.level == Level.IMPROVER }
    }

    @Test
    fun `an exercise shows its own history`() {
        practiseForWeeks()
        launch()
        tapLibraryExercise("C major scale")
        waitFor("Your progress")
        compose.onNodeWithText("target 90", substring = true).performScrollTo()
        screenshot("12-exercise-history")
    }

    @Test
    @Config(qualifiers = "+night")
    fun `dark theme`() {
        launch(Settings(onboarded = true, sessionMinutes = 30))
        waitFor("Today's practice")
        screenshot("13-dark-plan")
        tapLibraryExercise("Rolling arpeggio in 6/8")
        app.player.step.value = 2
        screenshot("14-dark-exercise")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f)
    fun `small phone with large text`() {
        launch()
        waitFor("Today's practice")
        screenshot("15-small-plan")
        tapLibraryExercise("Down, down-up")
        screenshot("16-small-exercise")
    }
}
