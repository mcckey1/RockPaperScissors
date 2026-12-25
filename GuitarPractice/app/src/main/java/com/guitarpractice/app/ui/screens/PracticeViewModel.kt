package com.guitarpractice.app.ui.screens

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guitarpractice.app.audio.Player
import com.guitarpractice.app.data.PracticeRepository
import com.guitarpractice.app.domain.Exercise
import com.guitarpractice.app.domain.ExerciseStats
import com.guitarpractice.app.domain.PracticeEntry
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Score
import com.guitarpractice.app.domain.toScore
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerControls(val bpm: Int, val click: Boolean = true, val example: Boolean = false, val playing: Boolean = false)

data class History(val entries: List<PracticeEntry>, val stats: ExerciseStats?)

class PracticeViewModel(
    private val saved: SavedStateHandle,
    private val repository: PracticeRepository,
    private val player: Player,
) : ViewModel() {
    val exercise: Exercise? = saved.get<String>("id")?.let { repository.catalogue[it] }

    /** Minutes suggested for this exercise: from the plan if it was opened there, otherwise its usual length. */
    val plannedMinutes: Int = saved.get<Int>("minutes")?.takeIf { it > 0 } ?: exercise?.minutes ?: 5

    val example: Score? = exercise?.toScore()
    private val score = example ?: Score.click(4)

    val history: StateFlow<History> = repository.entries.map { all ->
        val own = all.filter { it.exerciseId == exercise?.id }.sortedBy { it.loggedAtMillis }
        History(own, exercise?.let { Progress.stats(it, own) })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, History(emptyList(), null))

    private val _controls = MutableStateFlow(
        PlayerControls(saved["bpm"] ?: exercise?.tempo?.start ?: DEFAULT_BPM, example = example != null),
    )
    val controls: StateFlow<PlayerControls> = _controls

    /** Step being played, for highlighting the notation. Null unless there is an example to follow. */
    val step: StateFlow<Int?> = player.step

    // The timer lives in saved state, so it survives rotation and the app being killed in the background.
    private var accumulated: Long
        get() = saved["accumulated"] ?: 0L
        set(value) { saved["accumulated"] = value }
    private val _startedAt = saved.getStateFlow<Long?>("startedAt", null)
    val timerRunning: StateFlow<Boolean> =
        _startedAt.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, _startedAt.value != null)

    init {
        val tempo = exercise?.tempo
        if (tempo != null && saved.get<Int>("bpm") == null) {
            viewModelScope.launch {
                val own = repository.entries.first().filter { it.exerciseId == exercise.id }
                setBpm(Progress.suggestBpm(tempo, Progress.stats(exercise, own)))
            }
        }
    }

    fun elapsedMillis(): Long =
        accumulated + (_startedAt.value?.let { SystemClock.elapsedRealtime() - it } ?: 0L).coerceAtLeast(0)

    fun startTimer() {
        if (_startedAt.value == null) saved["startedAt"] = SystemClock.elapsedRealtime()
    }

    fun pauseTimer() {
        accumulated = elapsedMillis()
        saved["startedAt"] = null as Long?
    }

    fun setBpm(bpm: Int) {
        saved["bpm"] = bpm.coerceIn(Progress.MIN_BPM, Progress.MAX_BPM)
        change { it.copy(bpm = bpm.coerceIn(Progress.MIN_BPM, Progress.MAX_BPM)) }
    }

    fun setClick(on: Boolean) = change { it.copy(click = on) }

    fun setExample(on: Boolean) = change { it.copy(example = on) }

    private fun change(edit: (PlayerControls) -> PlayerControls) {
        _controls.update(edit)
        _controls.value.let { player.update(it.bpm, it.click, it.example) }
    }

    fun togglePlaying() {
        if (_controls.value.playing) {
            stopPlaying()
        } else {
            startTimer()
            _controls.update { it.copy(playing = true) }
            _controls.value.let { player.start(score, it.bpm, it.click, it.example) }
        }
    }

    fun stopPlaying() {
        player.stop()
        _controls.update { it.copy(playing = false) }
    }

    /** Stops everything so that the result can be written down. */
    fun finish() {
        stopPlaying()
        pauseTimer()
    }

    /** Minutes to offer in the log: the time on the clock, or the planned time if the clock wasn't used. */
    fun minutesToLog(): Int {
        val timed = (elapsedMillis() / 60_000.0).roundToInt()
        return if (elapsedMillis() < 10_000) plannedMinutes else timed.coerceIn(LOG_MINUTES)
    }

    fun log(minutes: Int, bpm: Int?, rating: Rating, note: String, onSaved: () -> Unit) {
        val id = exercise?.id ?: return
        viewModelScope.launch {
            repository.log(id, minutes, bpm, rating, note)
            onSaved()
        }
    }

    override fun onCleared() = player.stop()

    companion object {
        val LOG_MINUTES = 1..180
        private const val DEFAULT_BPM = 60
    }
}
