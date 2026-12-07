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
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.threed.app.ui.browser.BrowserScreen
import com.threed.app.ui.help.HelpScreen
import com.threed.app.ui.help.rememberIntroState
import com.threed.app.ui.help.SetupWizard
import com.threed.app.ui.i18n.LanguageState
import com.threed.app.ui.i18n.Strings
import com.threed.app.ui.i18n.ProvideStrings
import com.threed.app.ui.i18n.rememberLanguageState
import com.threed.app.ui.i18n.strings
import com.threed.app.ui.detail.ModelDetailScreen
import com.threed.app.ui.library.LibraryScreen
import com.threed.app.ui.settings.SettingsScreen

/** Navigations-Ziele der App. */
object Routes {
    const val BROWSER = "browser"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val HELP = "help"
    const val DETAIL = "detail/{modelId}"
    fun detail(modelId: Long) = "detail/$modelId"
}

private data class Tab(
    val route: String,
    val label: (Strings) -> String,
    val icon: @Composable () -> Unit
)

/** Tabs; die Beschriftung kommt aus den Texten der aktuellen Sprache. */
private val tabs = listOf(
    Tab(Routes.BROWSER, { it.tabBrowser }) {
        Icon(Icons.Filled.Home, contentDescription = null)
    },
    Tab(Routes.LIBRARY, { it.tabLibrary }) {
        Icon(Icons.Filled.List, contentDescription = null)
    },
    Tab(Routes.SETTINGS, { it.tabSettings }) {
        Icon(Icons.Filled.Build, contentDescription = null)
    },
    Tab(Routes.HELP, { it.tabHelp }) {
        Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null)
    }
)

/**
 * Haupt-Navigation: Bottom Navigation mit vier Tabs
 * (Browser / Bibliothek / Einstellungen / Hilfe) + Detail-Screen.
 *
 * Beim allerersten Start (oder auf Wunsch aus den Einstellungen bzw. aus der
 * Hilfe) liegt die Einführung als eigene Fläche über allem. Sie ist
 * überspringbar; der Verantwortungshinweis bleibt dabei gültig.
 */
@Composable
fun ThreeDNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Sprache: Englisch ist die Hauptsprache, Deutsch ist umschaltbar.
    // Der Zustand liegt über dem gesamten Baum, damit ein Wechsel sofort
    // überall greift — ohne Neustart und ohne die WebView zu verlieren.
    val languageState = rememberLanguageState(context)
    ProvideStrings(languageState) {
        NavHostContent(container, navController, languageState, context)
    }
}

@Composable
private fun NavHostContent(
    container: AppContainer,
    navController: androidx.navigation.NavHostController,
    languageState: LanguageState,
    context: android.content.Context
) {
    val texts = strings

    // Einführung (optional, einmalig) — enthält den Verantwortungshinweis
    // als eigenen Schritt.
    val intro = rememberIntroState(context)

    // Der Hinweis wird separat geführt: Wer die Einführung überspringt, hat
    // ihn damit NICHT angenommen. Ohne diese Nachfrage würde „Überspringen"
    // die Einwilligung umgehen — der frühere Dialog ist entfallen, seit der
    // Wizard den Text zeigt.
    var legalPending by remember { mutableStateOf(!LegalNotice.hasAccepted(context)) }

    if (intro.visible) {
        androidx.compose.material3.Surface(
            color = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) {
            SetupWizard(
                language = languageState,
                onLegalAccepted = {
                    LegalNotice.accept(context)
                    legalPending = false
                },
                onFinish = { intro.finish() }
            )
        }
        return
    }

    if (legalPending) {
        LegalNoticeGate(
            onAccept = {
                LegalNotice.accept(context)
                legalPending = false
            }
        )
        return
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Bottom Bar nur auf den Haupt-Tabs anzeigen
    val showBottomBar = currentRoute in listOf(
        Routes.BROWSER, Routes.LIBRARY, Routes.SETTINGS, Routes.HELP
    )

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
                            label = { Text(tab.label(texts)) }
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
                SettingsScreen(
                    container = container,
                    onShowIntro = { intro.show() }
                )
            }
            composable(Routes.HELP) {
                HelpScreen(onStartWizard = { intro.show() })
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

