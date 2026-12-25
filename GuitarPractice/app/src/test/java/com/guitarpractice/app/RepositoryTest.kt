package com.guitarpractice.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Settings
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val app = TestApp()
    private val repository = app.repository

    @Test
    fun `settings are remembered`() = runTest {
        val changed = Settings(
            onboarded = true,
            guitar = GuitarChoice.ACOUSTIC,
            level = Level.ADVANCED,
            sessionMinutes = 45,
            periodDays = 14,
            practiceDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.SUNDAY),
            remindersOn = true,
            reminderTime = LocalTime.of(7, 45),
        )
        assertEquals(Settings(), repository.currentSettings())
        repository.updateSettings { changed }
        assertEquals(changed, repository.currentSettings())
    }

    @Test
    fun `a daily plan stays put all day and is replaced the next`() = runTest {
        val monday = repository.ensurePlan()
        app.clock.advance(Duration.ofHours(6)) // 23:00
        assertEquals(monday, repository.ensurePlan())
        app.clock.advance(Duration.ofHours(2)) // 01:00 on Tuesday
        val tuesday = repository.ensurePlan()
        assertNotEquals(monday.id, tuesday.id)
        assertEquals(LocalDate.of(2027, 1, 5), tuesday.start)
        assertEquals(tuesday, repository.plan.first())
    }

    @Test
    fun `a weekly plan lasts the week and keeps its weekday`() = runTest {
        repository.updateSettings { it.copy(periodDays = 7) }
        val first = repository.ensurePlan()
        app.clock.advance(Duration.ofDays(6))
        assertEquals(first, repository.ensurePlan())
        app.clock.advance(Duration.ofDays(3)) // Wednesday of the next week
        assertEquals(LocalDate.of(2027, 1, 11), repository.ensurePlan().start)
    }

    @Test
    fun `swapping changes one exercise`() = runTest {
        val before = repository.ensurePlan()
        assertTrue(repository.swap(1))
        val after = repository.plan.first()!!
        assertNotEquals(before.items[1].exerciseId, after.items[1].exerciseId)
        assertEquals(before.items - before.items[1], after.items - after.items[1])
    }

    @Test
    fun `entries can be deleted and put back`() = runTest {
        repository.log("b-scales-c-major", 6, 72, Rating.GETTING_THERE, "  ring finger lags ")
        val entry = repository.entries.first().single()
        assertEquals("ring finger lags", entry.note)
        assertEquals(LocalDate.of(2027, 1, 4), entry.day)
        repository.delete(entry)
        assertEquals(emptyList<Any>(), repository.entries.first())
        repository.restore(entry)
        assertEquals(listOf(entry), repository.entries.first())
    }
}
