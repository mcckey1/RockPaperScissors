package com.guitarpractice.app.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Schedule
import com.guitarpractice.app.domain.Settings
import com.guitarpractice.app.ui.components.SectionTitle
import com.guitarpractice.app.ui.components.Stepper
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** The preference controls, shared by the welcome screens and Settings. */

typealias UpdateSettings = ((Settings) -> Settings) -> Unit

@Composable
fun GuitarPreference(settings: Settings, update: UpdateSettings) = OptionList(
    GuitarChoice.entries, settings.guitar, GuitarChoice::label, GuitarChoice::description,
) { choice -> update { it.copy(guitar = choice) } }

@Composable
fun LevelPreference(settings: Settings, update: UpdateSettings) = OptionList(
    Level.entries, settings.level, Level::label, Level::description,
) { choice -> update { it.copy(level = choice) } }

@Composable
internal fun <T> OptionList(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    description: (T) -> String,
    onSelect: (T) -> Unit,
) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
        val chosen = option == selected
        val shape = RoundedCornerShape(12.dp)
        Surface(
            Modifier.fillMaxWidth().clip(shape).selectable(chosen, role = Role.RadioButton) { onSelect(option) },
            shape = shape,
            color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                if (chosen) 2.dp else 1.dp,
                if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(chosen, onClick = null)
                Column {
                    Text(label(option), style = MaterialTheme.typography.titleMedium)
                    Text(description(option), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private val CommonPeriods = listOf(1, 3, 7, 14)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanPreference(settings: Settings, update: UpdateSettings) {
    var custom by rememberSaveable { mutableStateOf(settings.periodDays !in CommonPeriods) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("New exercises")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommonPeriods.forEach { days ->
                FilterChip(
                    !custom && settings.periodDays == days,
                    {
                        custom = false
                        update { it.copy(periodDays = days) }
                    },
                    { Text(Schedule.describePeriod(days)) },
                )
            }
            FilterChip(custom, { custom = true }, { Text("Custom") })
        }
        if (custom) {
            Stepper(
                "Days between plans", settings.periodDays, Settings.PERIOD_DAYS,
                { days -> update { it.copy(periodDays = days) } },
            )
        }
        Text(
            if (settings.periodDays == 1) {
                "You get a fresh set of exercises each day."
            } else {
                "You get one set of exercises and repeat it on your practice days until the next set arrives."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.padding(top = 8.dp)) {
            SectionTitle("Time per session", Modifier.weight(1f))
            Text("${settings.sessionMinutes} min", style = MaterialTheme.typography.titleMedium)
        }
        val range = Settings.SESSION_MINUTES
        Slider(
            settings.sessionMinutes.toFloat(),
            { value -> update { it.copy(sessionMinutes = (value / 5).roundToInt() * 5) } },
            Modifier.semantics { contentDescription = "Minutes per session" },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / 5 - 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeDaysPreference(settings: Settings, update: UpdateSettings) {
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Practice days")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (0L..6L).map(firstDay::plus).forEach { day: DayOfWeek ->
                val chosen = day in settings.practiceDays
                FilterChip(
                    chosen,
                    {
                        update {
                            val days = if (day in it.practiceDays) it.practiceDays - day else it.practiceDays + day
                            // At least one day has to stay selected.
                            if (days.isEmpty()) it else it.copy(practiceDays = days)
                        }
                    },
                    { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                )
            }
        }
        Text(
            "Days off don't break your run of days in a row.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderPreference(settings: Settings, onToggle: (Boolean) -> Unit, update: UpdateSettings) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val time = settings.reminderTime.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().toggleable(settings.remindersOn, role = Role.Switch, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Remind me to practise", style = MaterialTheme.typography.titleMedium)
                Text(
                    "On practice days, unless you've already played.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(settings.remindersOn, onCheckedChange = null)
        }
        if (settings.remindersOn) OutlinedButton({ picking = true }) { Text("Remind me at $time") }
    }
    if (picking) {
        val picker = rememberTimePickerState(settings.reminderTime.hour, settings.reminderTime.minute, is24Hour)
        AlertDialog(
            onDismissRequest = { picking = false },
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton({
                    update { it.copy(reminderTime = LocalTime.of(picker.hour, picker.minute)) }
                    picking = false
                }) { Text("Set time") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
        )
    }
}
