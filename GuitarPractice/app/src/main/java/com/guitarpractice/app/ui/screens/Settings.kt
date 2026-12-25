package com.guitarpractice.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.guitarpractice.app.data.PracticeRepository
import com.guitarpractice.app.domain.Settings
import com.guitarpractice.app.reminder.ReminderScheduler
import com.guitarpractice.app.ui.components.MaxContentWidth
import com.guitarpractice.app.ui.components.Panel
import com.guitarpractice.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: PracticeRepository,
    private val reminders: ReminderScheduler,
) : ViewModel() {
    val settings: StateFlow<Settings?> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch {
            repository.updateSettings(change)
            reminders.schedule(repository.currentSettings())
        }
    }
}

@Composable
fun SettingsScreen(model: SettingsViewModel) {
    val settings = model.settings.collectAsStateWithLifecycle().value ?: return
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = MaxContentWidth).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            SectionTitle("My guitar")
            GuitarPreference(settings, model::update)
            SectionTitle("My level")
            LevelPreference(settings, model::update)
            Panel { PlanPreference(settings, model::update) }
            Panel {
                PracticeDaysPreference(settings, model::update)
                Reminders(settings, model::update)
            }
        }
    }
}

/** The reminder switch plus everything needed to get, or recover, permission to show notifications. */
@Composable
fun Reminders(settings: Settings, update: UpdateSettings) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = canNotify(context)
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(RequestPermission()) { allowed = canNotify(context) }
    ReminderPreference(
        settings,
        onToggle = { on ->
            update { it.copy(remindersOn = on) }
            if (on && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        update = update,
    )
    if (settings.remindersOn && !allowed) {
        Text("Notifications are turned off for this app, so reminders can't be shown.", color = MaterialTheme.colorScheme.error)
        OutlinedButton({
            context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))
        }) { Text("Open notification settings") }
    }
}

private fun canNotify(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()
