package com.guitarpractice.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.guitarpractice.app.R
import com.guitarpractice.app.data.PracticeRepository
import com.guitarpractice.app.domain.Exercise
import com.guitarpractice.app.domain.Guitar
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Skill
import com.guitarpractice.app.domain.Status
import com.guitarpractice.app.ui.components.AppIcon
import com.guitarpractice.app.ui.components.EmptyMessage
import com.guitarpractice.app.ui.components.GuitarTag
import com.guitarpractice.app.ui.components.MaxContentWidth
import com.guitarpractice.app.ui.components.SectionTitle
import com.guitarpractice.app.ui.components.Tag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Null means "any". */
data class LibraryFilter(
    val query: String = "",
    val level: Level? = null,
    val skill: Skill? = null,
    val guitar: Guitar? = null,
) {
    fun accepts(exercise: Exercise): Boolean {
        val words = query.trim().split(' ').filter { it.isNotEmpty() }
        val text = "${exercise.title} ${exercise.goal} ${exercise.skill.label} ${exercise.scale.orEmpty()}"
        return (level == null || exercise.level == level) &&
            (skill == null || exercise.skill == skill) &&
            (guitar == null || guitar in exercise.guitars) &&
            words.all { text.contains(it, ignoreCase = true) }
    }
}

data class LibraryState(val filter: LibraryFilter, val groups: Map<Skill, List<Pair<Exercise, Status>>>)

class LibraryViewModel(repository: PracticeRepository) : ViewModel() {
    private val filter = MutableStateFlow<LibraryFilter?>(null)

    val state: StateFlow<LibraryState?> = combine(filter, repository.entries) { filter, entries ->
        if (filter == null) return@combine null
        val stats = Progress.allStats(repository.catalogue.all, entries)
        LibraryState(
            filter,
            repository.catalogue.all.filter(filter::accepts)
                .groupBy({ it.skill }) { it to (stats[it.id]?.status ?: Status.NEW) }
                .toSortedMap(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Open on what suits the player. Every filter can be cleared from there.
        viewModelScope.launch {
            val settings = repository.settings.first()
            filter.value = LibraryFilter(level = settings.level, guitar = settings.guitar.guitars.singleOrNull())
        }
    }

    fun update(change: (LibraryFilter) -> LibraryFilter) = filter.update { it?.let(change) }
}

@Composable
fun LibraryScreen(model: LibraryViewModel, onOpen: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val current = state ?: return
    val filter = current.filter
    // The field keeps its own text: results arrive a moment later, which would make fast typing skip.
    var query by rememberSaveable { mutableStateOf(filter.query) }
    val search = { text: String ->
        query = text
        model.update { it.copy(query = text) }
    }
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = MaxContentWidth)) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Library", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(
                    query,
                    search,
                    Modifier.fillMaxWidth(),
                    placeholder = { Text("Search exercises") },
                    leadingIcon = { AppIcon(R.drawable.ic_search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton({ search("") }) { AppIcon(R.drawable.ic_close, "Clear search") }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterMenu("Any level", filter.level, Level.entries, Level::label) { choice ->
                        model.update { it.copy(level = choice) }
                    }
                    FilterMenu("Any guitar", filter.guitar, Guitar.entries, Guitar::label) { choice ->
                        model.update { it.copy(guitar = choice) }
                    }
                    FilterMenu("Any skill", filter.skill, Skill.entries, Skill::label) { choice ->
                        model.update { it.copy(skill = choice) }
                    }
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current.groups.isEmpty()) {
                    item { EmptyMessage("Nothing matches", "Try another word or clear a filter.") }
                }
                current.groups.forEach { (skill, exercises) ->
                    item(key = skill) { SectionTitle(skill.label, Modifier.padding(top = 10.dp, bottom = 2.dp)) }
                    items(exercises, key = { it.first.id }) { (exercise, status) ->
                        ExerciseCard(exercise, status, showLevel = filter.level == null) { onOpen(exercise.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> FilterMenu(anyLabel: String, selected: T?, options: List<T>, label: (T) -> String, onSelect: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected != null, { open = true }, { Text(selected?.let(label) ?: anyLabel) })
        DropdownMenu(open, { open = false }) {
            (listOf(null) + options).forEach { option ->
                DropdownMenuItem(
                    text = { Text(option?.let(label) ?: anyLabel) },
                    onClick = {
                        onSelect(option)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ExerciseCard(exercise: Exercise, status: Status, showLevel: Boolean, onOpen: () -> Unit) = Card(
    onOpen,
    Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(exercise.title, style = MaterialTheme.typography.titleMedium)
        Text(
            exercise.goal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showLevel) Tag(exercise.level.label)
            GuitarTag(exercise)
            if (status != Status.NEW) Tag(status.label)
        }
    }
}
