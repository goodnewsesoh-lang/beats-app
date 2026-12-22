package com.beats.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.beats.app.AppContainer

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("create", "Create", Icons.Rounded.MusicNote),
    Tab("library", "Library", Icons.Rounded.LibraryMusic),
    Tab("settings", "Settings", Icons.Rounded.Settings),
)

@Composable
fun BeatsRoot(container: AppContainer) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }
    val start = remember { if (container.settings.apiKey.value.isBlank()) "setup" else "create" }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo("create") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(padding)) {
            composable("setup") {
                SetupScreen(container) {
                    nav.navigate("create") { popUpTo("setup") { inclusive = true } }
                }
            }
            composable("create") {
                CreateScreen(
                    container,
                    onOpenSong = { id -> nav.navigate("player/$id") },
                    onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } },
                )
            }
            composable("library") {
                LibraryScreen(
                    container,
                    onOpenSong = { id -> nav.navigate("player/$id") },
                    onCreate = { nav.navigate("create") { launchSingleTop = true } },
                )
            }
            composable("settings") { SettingsScreen(container) }
            composable(
                "player/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                PlayerScreen(
                    container,
                    songId = entry.arguments?.getLong("id") ?: -1L,
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
