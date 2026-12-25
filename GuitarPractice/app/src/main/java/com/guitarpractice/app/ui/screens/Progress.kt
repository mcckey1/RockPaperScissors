package com.guitarpractice.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.guitarpractice.app.R
import com.guitarpractice.app.data.PracticeRepository
import com.guitarpractice.app.domain.Exercise
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.PracticeEntry
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.SkillProgress
import com.guitarpractice.app.domain.WeekMinutes
import com.guitarpractice.app.ui.components.AppIcon
import com.guitarpractice.app.ui.components.EmptyMessage
import com.guitarpractice.app.ui.components.MaxContentWidth
import com.guitarpractice.app.ui.components.Meter
import com.guitarpractice.app.ui.components.Panel
import com.guitarpractice.app.ui.components.SectionTitle
import com.guitarpractice.app.ui.components.WeeklyMinutesChart
import com.guitarpractice.app.ui.components.formatMinutes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProgressState(
    val today: LocalDate,
    val level: Level,
    val streak: Int,
    val daysPractised: Int,
    val totalMinutes: Int,
    val weeks: List<WeekMinutes>,
    val skills: List<SkillProgress>,
    val nextLevel: Level?,
    val recent: List<Pair<PracticeEntry, Exercise?>>,
)

class ProgressViewModel(private val repository: PracticeRepository) : ViewModel() {
    private val today = MutableStateFlow(repository.today())

    val state: StateFlow<ProgressState?> = combine(
        repository.entries,
        repository.settings,
        today,
    ) { entries, settings, today ->
        val all = repository.catalogue.all
        val skills = Progress.bySkill(all, Progress.allStats(all, entries), settings.level, settings.guitar)
        val days = entries.map { it.day }.toSet()
        ProgressState(
            today = today,
            level = settings.level,
            streak = Progress.streak(days, settings.practiceDays, today),
            daysPractised = days.size,
            totalMinutes = entries.sumOf { it.minutes },
            weeks = Progress.minutesByWeek(entries, today, 8, WeekFields.of(Locale.getDefault()).firstDayOfWeek),
            skills = skills,
            nextLevel = Progress.suggestedLevel(settings.level, skills),
            recent = entries.map { it to repository.catalogue[it.exerciseId] },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() {
        today.value = repository.today()
    }

    fun moveUp(level: Level) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(level = level) }
            repository.rebuildPlan()
        }
    }

    fun delete(entry: PracticeEntry) {
        viewModelScope.launch { repository.delete(entry) }
    }

    fun restore(entry: PracticeEntry) {
        viewModelScope.launch { repository.restore(entry) }
    }
}

private val DateFormat = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
fun ProgressScreen(model: ProgressViewModel, onOpen: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            state?.let { current ->
                ProgressContent(
                    current,
                    onMoveUp = { level ->
                        model.moveUp(level)
                        scope.launch { snackbar.showSnackbar("You're now on ${level.label}. A new plan is ready.") }
                    },
                    onDelete = { entry ->
                        model.delete(entry)
                        scope.launch {
                            val result = snackbar.showSnackbar("Entry deleted", "Undo", duration = SnackbarDuration.Long)
                            if (result == SnackbarResult.ActionPerformed) model.restore(entry)
                        }
                    },
                    onOpen = onOpen,
                )
            }
        }
    }
}

@Composable
private fun ProgressContent(
    state: ProgressState,
    onMoveUp: (Level) -> Unit,
    onDelete: (PracticeEntry) -> Unit,
    onOpen: (String) -> Unit,
) = LazyColumn(
    Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    item { Text("Progress", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium) }
    state.nextLevel?.let { next ->
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.tertiaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("You're ready for ${next.label}", style = MaterialTheme.typography.titleLarge)
                    Text("You've mastered most of the ${state.level.label.lowercase()} material.")
                    Button({ onMoveUp(next) }) { Text("Move up to ${next.label}") }
                }
            }
        }
    }
    item {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Days in a row", "${state.streak}", Modifier.weight(1f))
            Stat("Days practised", "${state.daysPractised}", Modifier.weight(1f))
            Stat("Total time", state.totalMinutes.let { if (it < 60) "${it}m" else "${it / 60}h ${it % 60}m" }, Modifier.weight(1f))
        }
    }
    item {
        Panel {
            SectionTitle("Practice time")
            WeeklyMinutesChart(state.weeks)
        }
    }
    item {
        Panel {
            SectionTitle("${state.level.label} skills mastered")
            state.skills.forEach { Meter(it.skill.label, it.mastered, it.total) }
        }
    }
    item { SectionTitle("Recent practice", Modifier.padding(top = 8.dp)) }
    if (state.recent.isEmpty()) {
        item { EmptyMessage("Nothing here yet", "Finish an exercise and it will show up here.") }
    }
    items(state.recent, key = { it.first.id }) { (entry, exercise) ->
        EntryRow(state.today, entry, exercise, onDelete) { exercise?.let { onOpen(it.id) } }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) = Card(
    modifier.fillMaxHeight(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Column(Modifier.padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EntryRow(
    today: LocalDate,
    entry: PracticeEntry,
    exercise: Exercise?,
    onDelete: (PracticeEntry) -> Unit,
    onOpen: () -> Unit,
) {
    val title = exercise?.title ?: "Removed exercise"
    Card(
        onOpen,
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        when (entry.day) {
                            today -> "Today"
                            today.minusDays(1) -> "Yesterday"
                            else -> entry.day.format(DateFormat)
                        },
                        formatMinutes(entry.minutes),
                        entry.bpm?.let { "$it bpm" },
                        entry.rating.label.lowercase(),
                    ).joinToString(", "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (entry.note.isNotEmpty()) Text(entry.note, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton({ onDelete(entry) }) {
                AppIcon(R.drawable.ic_delete, "Delete entry for $title", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
