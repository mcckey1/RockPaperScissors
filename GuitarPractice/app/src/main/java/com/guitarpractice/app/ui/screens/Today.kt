package com.guitarpractice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.guitarpractice.app.domain.ExerciseStats
import com.guitarpractice.app.domain.Plan
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Schedule
import com.guitarpractice.app.domain.Status
import com.guitarpractice.app.ui.components.AppIcon
import com.guitarpractice.app.ui.components.GuitarTag
import com.guitarpractice.app.ui.components.MaxContentWidth
import com.guitarpractice.app.ui.components.Panel
import com.guitarpractice.app.ui.components.Tag
import com.guitarpractice.app.ui.components.plural
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodayItem(
    /** Position in the stored plan, which is what a swap refers to. */
    val index: Int,
    val exercise: Exercise,
    val minutes: Int,
    val stats: ExerciseStats?,
    val doneToday: Boolean,
    val daysThisPlan: Int,
)

data class TodayState(
    val today: LocalDate,
    val plan: Plan,
    val items: List<TodayItem>,
    val streak: Int,
    val settingsChanged: Boolean,
) {
    val done: Int get() = items.count { it.doneToday }
    val next: TodayItem? get() = items.firstOrNull { !it.doneToday }
}

class TodayViewModel(private val repository: PracticeRepository) : ViewModel() {
    private val today = MutableStateFlow(repository.today())
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val state: StateFlow<TodayState?> = combine(
        repository.plan,
        repository.entries,
        repository.settings,
        today,
    ) { plan, entries, settings, today ->
        // An expired plan is about to be replaced by refresh(), so don't show it.
        if (plan == null || Schedule.isOver(plan, today)) return@combine null
        TodayState(
            today = today,
            plan = plan,
            items = plan.items.mapIndexedNotNull { index, item ->
                val exercise = repository.catalogue[item.exerciseId] ?: return@mapIndexedNotNull null
                val days = entries.filter { it.exerciseId == exercise.id && it.day >= plan.start }.map { it.day }.toSet()
                TodayItem(
                    index, exercise, item.minutes, Progress.stats(exercise, entries),
                    doneToday = today in days,
                    daysThisPlan = days.size,
                )
            },
            streak = Progress.streak(entries.map { it.day }.toSet(), settings.practiceDays, today),
            settingsChanged = !settings.matches(plan),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Called whenever the screen comes back into view, as the day may have changed since. */
    fun refresh() {
        viewModelScope.launch {
            repository.ensurePlan()
            today.value = repository.today()
        }
    }

    fun rebuild() {
        viewModelScope.launch { repository.rebuildPlan() }
    }

    fun swap(item: TodayItem) {
        viewModelScope.launch {
            if (!repository.swap(item.index)) _messages.send("There's nothing else to swap this for right now.")
        }
    }
}

private val DayAndDate = DateTimeFormatter.ofPattern("EEEE d MMMM")

@Composable
fun TodayScreen(model: TodayViewModel, onOpen: (id: String, minutes: Int) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(model) { model.messages.collect { snackbar.showSnackbar(it) } }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            state?.let { TodayContent(it, model::swap, model::rebuild, onOpen) }
        }
    }
}

@Composable
private fun TodayContent(
    state: TodayState,
    onSwap: (TodayItem) -> Unit,
    onRebuild: () -> Unit,
    onOpen: (String, Int) -> Unit,
) {
    LazyColumn(
        Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") { Header(state) }
        if (state.settingsChanged) {
            item(key = "changed") {
                Panel {
                    Text("Your settings have changed since this plan was made.", style = MaterialTheme.typography.bodyLarge)
                    Button(onRebuild) { Text("Make a new plan") }
                }
            }
        }
        item(key = "start") {
            val next = state.next
            if (next == null) {
                Panel {
                    Text("That's today's practice done", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (state.plan.periodDays == 1) {
                            "New exercises arrive tomorrow. Browse the library if you want to keep playing."
                        } else {
                            "Come back to the same plan on your next practice day. Repeating it is how it sticks."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Button(
                    { onOpen(next.exercise.id, next.minutes) },
                    Modifier.fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    Text(
                        if (state.done == 0) "Start practising" else "Next: ${next.exercise.title}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        itemsIndexed(state.items, key = { _, item -> item.exercise.id }) { number, item ->
            PlanCard(number + 1, item, state.plan.periodDays > 1, onSwap) { onOpen(item.exercise.id, item.minutes) }
        }
        if (!state.settingsChanged) {
            item(key = "rebuild") {
                TextButton(onRebuild, Modifier.fillMaxWidth()) { Text("Give me a different plan") }
            }
        }
    }
}

@Composable
private fun Header(state: TodayState) {
    val plan = state.plan
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
        Text(
            when (plan.periodDays) {
                1 -> "Today's practice"
                7 -> "This week's practice"
                else -> "Your practice plan"
            },
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            buildString {
                append(state.today.format(DayAndDate))
                if (plan.periodDays > 1) append(". New plan on ${plan.end.format(DayAndDate)}.")
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LinearProgressIndicator(
                progress = { if (state.items.isEmpty()) 0f else state.done.toFloat() / state.items.size },
                modifier = Modifier.weight(1f),
            )
            Text("${state.done} of ${state.items.size} done", style = MaterialTheme.typography.labelLarge)
        }
        if (state.streak > 0) {
            Tag(
                "${plural(state.streak, "day")} in a row",
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun PlanCard(
    number: Int,
    item: TodayItem,
    repeats: Boolean,
    onSwap: (TodayItem) -> Unit,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        onOpen,
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(32.dp).background(if (item.doneToday) colors.primary else colors.surfaceContainerHighest, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (item.doneToday) {
                    AppIcon(R.drawable.ic_check, "Done today", Modifier.size(20.dp), colors.onPrimary)
                } else {
                    Text("$number", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${item.exercise.skill.label}, ${item.minutes} min",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(item.exercise.title, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GuitarTag(item.exercise)
                    Tag((item.stats?.status ?: Status.NEW).label)
                    if (repeats && item.daysThisPlan > 0) Tag("Done on ${plural(item.daysThisPlan, "day")}")
                }
            }
            if (!item.doneToday) {
                IconButton({ onSwap(item) }) {
                    AppIcon(R.drawable.ic_swap, "Swap ${item.exercise.title} for something else", tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}
