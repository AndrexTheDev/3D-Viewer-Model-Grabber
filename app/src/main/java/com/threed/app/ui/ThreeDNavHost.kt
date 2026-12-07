package com.threed.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

    // Schutz gegen eine beschädigte Datenbank: Ohne diesen Fallback bliebe
    // die Bibliothek dauerhaft leer bzw. die App stürbe beim ersten Zugriff.
    var databaseBroken by remember {
        mutableStateOf(false)
    }
    if (databaseBroken) {
        DatabaseErrorScreen(
            onRetry = { databaseBroken = false },
            onReset = { container.resetDatabase(); databaseBroken = false }
        )
        return
    }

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
                // Ein DB-Fehler darf die App nicht beenden: einmal neu bauen,
                // bei erneutem Fehler den Hinweisbildschirm zeigen.
                val failed = runCatching {
                    LibraryScreen(
                        container = container,
                        onModelClick = { id -> navController.navigate(Routes.detail(id)) }
                    )
                }.isFailure
                if (failed) databaseBroken = true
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

/**
 * Wird angezeigt, wenn die Datenbank nicht geöffnet werden kann
 * (beschädigte SQLite-Datei). Bietet einen erneuten Versuch und —
 * nach ausdrücklicher Bestätigung — das Zurücksetzen.
 */
@Composable
private fun DatabaseErrorScreen(onRetry: () -> Unit, onReset: () -> Unit) {
    var confirmReset by remember {
        mutableStateOf(false)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Datenbank zurücksetzen?") },
            text = {
                Text(
                    "Alle Bibliothekseinträge werden entfernt. Gespeicherte " +
                        "Modelldateien auf dem Gerät bleiben erhalten, sind aber " +
                        "nicht mehr in der App gelistet."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onReset()
                }) { Text("Zurücksetzen") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Abbrechen") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Bibliothek nicht lesbar", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Die Datenbank lässt sich nicht öffnen — meist ist die Datei " +
                "beschädigt. Ein erneuter Versuch hilft oft schon.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Erneut versuchen") }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { confirmReset = true }) {
            Text("Bibliothek zurücksetzen")
        }
    }
}
