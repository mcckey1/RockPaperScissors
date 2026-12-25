package com.guitarpractice.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.guitarpractice.app.domain.Settings
import com.guitarpractice.app.ui.components.MaxContentWidth

private const val LAST_PAGE = 2

/** Three questions asked the first time the app is opened. Answers are saved as they are given. */
@Composable
fun OnboardingScreen(settings: Settings, update: UpdateSettings) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    Scaffold(
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (page > 0) TextButton({ page-- }) { Text("Back") } else Text("")
                    Text("${page + 1} of ${LAST_PAGE + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button({ if (page < LAST_PAGE) page++ else update { it.copy(onboarded = true) } }) {
                        Text(if (page < LAST_PAGE) "Next" else "Make my plan")
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            // A fresh scroll position for each page.
            key(page) {
                Column(
                    Modifier.widthIn(max = MaxContentWidth).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (page) {
                        0 -> {
                            Title("What do you play?", "You can change any of this later in Settings.")
                            GuitarPreference(settings, update)
                        }
                        1 -> {
                            Title("Where are you now?", "Pick the closest match. If in doubt, choose the easier one.")
                            LevelPreference(settings, update)
                        }
                        else -> {
                            Title("When will you practise?", "Little and often works best.")
                            PlanPreference(settings, update)
                            PracticeDaysPreference(settings, update)
                            Reminders(settings, update)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(title: String, subtitle: String) = Column(Modifier.padding(top = 16.dp)) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}
