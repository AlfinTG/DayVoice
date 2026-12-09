package com.dayvoice.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dayvoice.ui.calendar.CalendarScreen
import com.dayvoice.ui.editor.EditorScreen
import com.dayvoice.ui.home.HomeScreen
import com.dayvoice.ui.journal.JournalScreen
import com.dayvoice.ui.record.RecordScreen
import com.dayvoice.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val JOURNAL = "journal"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val RECORD = "record"
    const val EDITOR = "editor/{entryId}"
    fun editor(entryId: Long) = "editor/$entryId"
}

private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val destinations = listOf(
    Destination(Routes.HOME, "Home", Icons.Filled.Home),
    Destination(Routes.JOURNAL, "Journal", Icons.Filled.MenuBook),
    Destination(Routes.CALENDAR, "Calendar", Icons.Filled.CalendarMonth),
    Destination(Routes.SETTINGS, "Settings", Icons.Filled.Settings)
)

@Composable
fun AppRoot(viewModel: AppViewModel) {
    val locked by viewModel.locked.collectAsStateWithLifecycle()

    if (locked) {
        LockScreen(
            onUnlock = { viewModel.unlock() },
            onDisableLockWithoutAuth = { viewModel.unlock() }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = destinations.any { it.route == currentRoute }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    destinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onRecord = { navController.navigate(Routes.RECORD) },
                    onOpenEntry = { id -> navController.navigate(Routes.editor(id)) },
                    onOpenCalendar = { navController.navigate(Routes.CALENDAR) },
                    onOpenJournal = { navController.navigate(Routes.JOURNAL) },
                    onContinueDraft = { navController.navigate(Routes.editor(-1L)) }
                )
            }
            composable(Routes.JOURNAL) {
                JournalScreen(
                    onOpenEntry = { id -> navController.navigate(Routes.editor(id)) },
                    onRecord = { navController.navigate(Routes.RECORD) }
                )
            }
            composable(Routes.CALENDAR) {
                CalendarScreen(
                    onOpenEntry = { id -> navController.navigate(Routes.editor(id)) },
                    onRecord = { navController.navigate(Routes.RECORD) }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.RECORD) {
                RecordScreen(
                    onClose = { navController.popBackStack() },
                    onSaved = {
                        navController.popBackStack(Routes.HOME, inclusive = false)
                    },
                    onEditDraft = {
                        navController.navigate(Routes.editor(-1L)) {
                            popUpTo(Routes.RECORD) { inclusive = true }
                        }
                    }
                )
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(navArgument("entryId") { type = NavType.LongType })
            ) {
                EditorScreen(onClose = { navController.popBackStack() })
            }
        }
    }
}
