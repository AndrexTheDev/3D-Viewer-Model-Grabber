package com.threed.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.threed.app.di.AppContainer
import com.threed.app.ui.browser.BrowserScreen
import com.threed.app.ui.detail.ModelDetailScreen
import com.threed.app.ui.library.LibraryScreen
import com.threed.app.ui.settings.SettingsScreen

/** Navigations-Ziele der App. */
object Routes {
    const val BROWSER = "browser"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{modelId}"
    fun detail(modelId: Long) = "detail/$modelId"
}

private data class Tab(val route: String, val label: String, val icon: @Composable () -> Unit)

private val tabs = listOf(
    Tab(Routes.BROWSER, "Browser") { Icon(Icons.Filled.Home, contentDescription = "Browser") },
    Tab(Routes.LIBRARY, "Bibliothek") { Icon(Icons.Filled.List, contentDescription = "Bibliothek") },
    Tab(Routes.SETTINGS, "Einstellungen") { Icon(Icons.Filled.Build, contentDescription = "Einstellungen") }
)

/**
 * Haupt-Navigation: Bottom Navigation mit drei Tabs
 * (Browser / Bibliothek / Einstellungen) + Detail-Screen.
 */
@Composable
fun ThreeDNavHost(container: AppContainer) {
    val navController = rememberNavController()

    // Einmaliger Hinweis: Verantwortung liegt beim Nutzer
    val context = androidx.compose.ui.platform.LocalContext.current
    val (showLegal, acceptLegal) = rememberLegalNoticeState(context)
    LegalNoticeDialog(
        show = showLegal,
        onAccept = acceptLegal,
        onDismiss = acceptLegal
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Bottom Bar nur auf den drei Haupt-Tabs anzeigen
    val showBottomBar = currentRoute in listOf(Routes.BROWSER, Routes.LIBRARY, Routes.SETTINGS)

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(Routes.BROWSER) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = tab.icon,
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.BROWSER,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.BROWSER) {
                BrowserScreen(container = container)
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    container = container,
                    onModelClick = { id -> navController.navigate(Routes.detail(id)) }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(container = container)
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("modelId") { type = NavType.LongType })
            ) { backStackEntry ->
                val modelId = backStackEntry.arguments?.getLong("modelId") ?: 0L
                ModelDetailScreen(
                    container = container,
                    modelId = modelId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
