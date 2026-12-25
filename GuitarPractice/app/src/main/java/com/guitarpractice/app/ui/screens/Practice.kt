package com.guitarpractice.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guitarpractice.app.R
import com.guitarpractice.app.domain.ChordLibrary
import com.guitarpractice.app.domain.Exercise
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Theory
import com.guitarpractice.app.domain.Tuning
import com.guitarpractice.app.ui.components.AppIcon
import com.guitarpractice.app.ui.components.ChordDiagram
import com.guitarpractice.app.ui.components.EmptyMessage
import com.guitarpractice.app.ui.components.GuitarTag
import com.guitarpractice.app.ui.components.MaxContentWidth
import com.guitarpractice.app.ui.components.Panel
import com.guitarpractice.app.ui.components.SectionTitle
import com.guitarpractice.app.ui.components.Stepper
import com.guitarpractice.app.ui.components.StrumView
import com.guitarpractice.app.ui.components.TabView
import com.guitarpractice.app.ui.components.Tag
import com.guitarpractice.app.ui.components.TempoChart
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(model: PracticeViewModel, onClose: () -> Unit) {
    val exercise = model.exercise
    val controls by model.controls.collectAsStateWithLifecycle()
    val step by model.step.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val timing by model.timerRunning.collectAsStateWithLifecycle()
    var logging by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stopPlaying() }
    KeepScreenOn(timing || controls.playing)

    if (logging && exercise != null) {
        LogScreen(
            exercise = exercise,
            minutes = remember { model.minutesToLog() },
            bpm = controls.bpm,
            onBack = { logging = false },
            onSave = { minutes, bpm, rating, note -> model.log(minutes, bpm, rating, note, onClose) },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exercise?.title.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClose) { AppIcon(R.drawable.ic_back, "Back") } },
            )
        },
        bottomBar = {
            if (exercise != null) {
                PracticeBar(
                    model = model,
                    controls = controls,
                    timing = timing,
                    target = exercise.tempo?.target,
                    hasPlayer = exercise.tempo != null || model.example != null,
                    onFinish = {
                        model.finish()
                        logging = true
                    },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (exercise == null) {
                EmptyMessage("This exercise is no longer available", "Go back and choose another one.")
            } else {
                Column(
                    Modifier.widthIn(max = MaxContentWidth).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExerciseBody(exercise, step.takeIf { model.example != null })
                    HistoryPanel(exercise, history)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseBody(exercise: Exercise, step: Int?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag(exercise.level.label)
        Tag(exercise.skill.label)
        GuitarTag(exercise)
    }
    Text(exercise.goal, style = MaterialTheme.typography.titleMedium)

    if (exercise.tab != null || exercise.strum != null) {
        Panel {
            exercise.tab?.let { tab ->
                if (tab.tuning != Tuning.STANDARD) Text("Tuning: ${tab.tuning.label}", style = MaterialTheme.typography.titleSmall)
                TabView(tab, step)
            }
            exercise.strum?.let { StrumView(it, step) }
            exercise.scale?.let {
                Text(
                    "$it: ${Theory.scaleNotes(it).joinToString(" ")}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    if (exercise.chords.isNotEmpty()) {
        Panel {
            SectionTitle("Chords")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                exercise.chords.forEach { ChordDiagram(ChordLibrary.get(it)) }
            }
        }
    }
    Panel {
        SectionTitle("How to practise it")
        exercise.steps.forEachIndexed { i, text ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(24.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", style = MaterialTheme.typography.labelMedium) }
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle("Tip")
            Text(exercise.tip, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun HistoryPanel(exercise: Exercise, history: History) {
    val stats = history.stats ?: return
    Panel {
        SectionTitle("Your progress")
        Text("${stats.status.label}. Practised ${if (stats.timesPractised == 1) "once" else "${stats.timesPractised} times"}.")
        exercise.tempo?.let { tempo ->
            val speeds = history.entries.mapNotNull { it.bpm }
            if (speeds.size >= 2) TempoChart(speeds, tempo.target)
            Text(
                listOfNotNull(
                    stats.lastBpm?.let { "Last time $it bpm" },
                    stats.bestBpm?.let { "best $it" },
                    "target ${tempo.target}",
                ).joinToString(", ").replaceFirstChar(Char::uppercase),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        history.entries.lastOrNull { it.note.isNotEmpty() }?.let { Text("Last note: ${it.note}") }
    }
}

/** Metronome, example playback, timer and the button that ends the exercise. */
@Composable
private fun PracticeBar(
    model: PracticeViewModel,
    controls: PlayerControls,
    timing: Boolean,
    target: Int?,
    hasPlayer: Boolean,
    onFinish: () -> Unit,
) {
    // With large text or on a narrow screen the switches need a row of their own.
    val compact = LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 340 }
    val switches = @Composable {
        FilterChip(controls.click, { model.setClick(!controls.click) }, { Text("Click") })
        if (model.example != null) {
            FilterChip(controls.example, { model.setExample(!controls.example) }, { Text("Example") })
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = MaxContentWidth).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hasPlayer) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledIconButton(model::togglePlaying, Modifier.size(52.dp)) {
                            if (controls.playing) AppIcon(R.drawable.ic_stop, "Stop") else AppIcon(R.drawable.ic_play, "Play")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${controls.bpm} bpm", style = MaterialTheme.typography.titleLarge)
                            if (target != null) {
                                Text(
                                    "Target $target",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        if (!compact) switches()
                    }
                    if (compact) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { switches() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ model.setBpm(controls.bpm - 1) }) { AppIcon(R.drawable.ic_minus, "Slower") }
                        Slider(
                            value = controls.bpm.toFloat(),
                            onValueChange = { model.setBpm(it.toInt()) },
                            valueRange = Progress.MIN_BPM.toFloat()..Progress.MAX_BPM.toFloat(),
                            modifier = Modifier.weight(1f).semantics { contentDescription = "Speed" },
                        )
                        IconButton({ model.setBpm(controls.bpm + 1) }) { AppIcon(R.drawable.ic_plus, "Faster") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Timer(model, timing, Modifier.weight(1f))
                    OutlinedButton({ if (timing) model.pauseTimer() else model.startTimer() }) {
                        Text(if (timing) "Pause" else if (compact) "Start" else "Start timer")
                    }
                    Button(onFinish) { Text("Finish") }
                }
            }
        }
    }
}

@Composable
private fun Timer(model: PracticeViewModel, running: Boolean, modifier: Modifier = Modifier) {
    var elapsed by remember { mutableLongStateOf(model.elapsedMillis()) }
    LaunchedEffect(running) {
        elapsed = model.elapsedMillis()
        while (running) {
            delay(250)
            elapsed = model.elapsedMillis()
        }
    }
    val seconds = elapsed / 1000
    Column(modifier) {
        Text(
            String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "/ ${model.plannedMinutes} min",
            maxLines = 1,
            softWrap = false,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Where a finished exercise is written down. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogScreen(
    exercise: Exercise,
    minutes: Int,
    bpm: Int,
    onBack: () -> Unit,
    onSave: (minutes: Int, bpm: Int?, rating: Rating, note: String) -> Unit,
) {
    var rating by rememberSaveable { mutableStateOf<Rating?>(null) }
    var loggedMinutes by rememberSaveable { mutableIntStateOf(minutes) }
    var loggedBpm by rememberSaveable { mutableIntStateOf(bpm) }
    var note by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("How did it go?") },
                navigationIcon = { IconButton(onBack) { AppIcon(R.drawable.ic_back, "Back to the exercise") } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = MaxContentWidth).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(exercise.title, style = MaterialTheme.typography.titleMedium)
                OptionList(Rating.entries, rating, Rating::label, Rating::description) { rating = it }
                Panel {
                    Stepper("Minutes", loggedMinutes, PracticeViewModel.LOG_MINUTES, { loggedMinutes = it })
                    exercise.tempo?.let { tempo ->
                        Stepper("Speed (bpm)", loggedBpm, Progress.MIN_BPM..Progress.MAX_BPM, { loggedBpm = it })
                        Text(
                            "To master this, nail it at ${tempo.target} bpm. Next time the metronome adjusts to how this went.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") })
                Button(
                    {
                        rating?.let {
                            saving = true
                            onSave(loggedMinutes, loggedBpm.takeIf { exercise.tempo != null }, it, note)
                        }
                    },
                    Modifier.fillMaxWidth(),
                    enabled = rating != null && !saving,
                ) { Text("Save") }
            }
        }
    }
}
