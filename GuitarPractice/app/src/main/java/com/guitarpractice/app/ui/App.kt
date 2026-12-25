package com.guitarpractice.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.guitarpractice.app.AppContainer
import com.guitarpractice.app.R
import com.guitarpractice.app.ui.components.AppIcon
import com.guitarpractice.app.ui.screens.LibraryScreen
import com.guitarpractice.app.ui.screens.LibraryViewModel
import com.guitarpractice.app.ui.screens.OnboardingScreen
import com.guitarpractice.app.ui.screens.PracticeScreen
import com.guitarpractice.app.ui.screens.PracticeViewModel
import com.guitarpractice.app.ui.screens.ProgressScreen
import com.guitarpractice.app.ui.screens.ProgressViewModel
import com.guitarpractice.app.ui.screens.SettingsScreen
import com.guitarpractice.app.ui.screens.SettingsViewModel
import com.guitarpractice.app.ui.screens.TodayScreen
import com.guitarpractice.app.ui.screens.TodayViewModel

private enum class Destination(val route: String, val label: String, @param:DrawableRes val icon: Int) {
    TODAY("today", "Practice", R.drawable.ic_pick),
    LIBRARY("library", "Library", R.drawable.ic_library),
    PROGRESS("progress", "Progress", R.drawable.ic_progress),
    SETTINGS("settings", "Settings", R.drawable.ic_settings),
}

@Composable
fun App(container: AppContainer) {
    val settingsModel = viewModel { SettingsViewModel(container.repository, container.reminders) }
    // Null until the settings have been read, which takes a frame or two.
    val settings by settingsModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return

    if (current.onboarded) {
        MainNavigation(container, settingsModel)
    } else {
        OnboardingScreen(current, settingsModel::update)
    }
}

@Composable
private fun MainNavigation(container: AppContainer, settingsModel: SettingsViewModel) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(
        bottomBar = {
            if (Destination.entries.any { it.route == route }) {
                NavigationBar {
                    Destination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = route == destination.route,
                            onClick = { nav.switchTo(destination) },
                            icon = { AppIcon(destination.icon, null) },
                            label = { Text(destination.label, maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        val open = { id: String, minutes: Int? -> nav.navigate("exercise/$id?minutes=${minutes ?: 0}") }
        NavHost(
            nav,
            startDestination = Destination.TODAY.route,
            Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding),
        ) {
            composable(Destination.TODAY.route) {
                TodayScreen(viewModel { TodayViewModel(container.repository) }, open)
            }
            composable(Destination.LIBRARY.route) {
                LibraryScreen(viewModel { LibraryViewModel(container.repository) }) { open(it, null) }
            }
            composable(Destination.PROGRESS.route) {
                ProgressScreen(viewModel { ProgressViewModel(container.repository) }) { open(it, null) }
            }
            composable(Destination.SETTINGS.route) { SettingsScreen(settingsModel) }
            composable(
                "exercise/{id}?minutes={minutes}",
                listOf(navArgument("minutes") { type = NavType.IntType; defaultValue = 0 }),
            ) {
                PracticeScreen(
                    viewModel { PracticeViewModel(createSavedStateHandle(), container.repository, container.player) },
                    onClose = { nav.popBackStack() },
                )
            }
        }
    }
}

private fun NavHostController.switchTo(destination: Destination) = navigate(destination.route) {
    popUpTo(Destination.TODAY.route) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
