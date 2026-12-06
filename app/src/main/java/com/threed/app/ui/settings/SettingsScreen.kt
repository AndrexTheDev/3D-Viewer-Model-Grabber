package com.threed.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.threed.app.di.AppContainer
import com.threed.app.ui.library.formatSize
import kotlinx.coroutines.launch

/**
 * Screen 4: Einstellungen.
 * - Extraktions-Strategien ein/aus (Szene-Export, Netzwerk, JS-Hook, DOM).
 * - Speicherverwaltung.
 * - Über ThreeD (Version, Open-Source-Lizenzen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer) {
    val scope = rememberCoroutineScope()

    var sceneExport by remember { mutableStateOf(true) }
    var networkIntercept by remember { mutableStateOf(true) }
    var jsHook by remember { mutableStateOf(true) }
    var domScan by remember { mutableStateOf(true) }
    var optimizeModels by remember { mutableStateOf(false) }

    var storageInfo by remember { mutableStateOf("…") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Einstellungen") }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text("Extraktions-Strategien", style = MaterialTheme.typography.titleMedium)
            SettingSwitch("Szene-Re-Export (Three.js/Babylon)", sceneExport) { sceneExport = it }
            SettingSwitch("Netzwerk-Interception", networkIntercept) { networkIntercept = it }
            SettingSwitch("JS-Hooking (fetch/XHR/blob)", jsHook) { jsHook = it }
            SettingSwitch("DOM-Scanning", domScan) { domScan = it }

            Text(
                "Optimierung",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            SettingSwitch("Modelle optimieren (Draco/meshopt entpacken)", optimizeModels) {
                optimizeModels = it
            }

            Text(
                "Speicher",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text("Gespeichert: $storageInfo")
            OutlinedButton(
                onClick = {
                    scope.launch {
                        storageInfo = "${container.repository.count()} Modelle · " +
                            formatSize(container.repository.totalSizeBytes())
                    }
                },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text("Speicher aktualisieren")
            }

            Text(
                "Über ThreeD",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                "ThreeD 1.0.0\n" +
                    "3D-Modelle aus Online-Viewern extrahieren.\n" +
                    "Nur freie/Open-Source-Komponenten:\n" +
                    "Kotlin, Jetpack Compose, Material 3, Room, Coil, HttpURLConnection,\n" +
                    "SceneView/Filament, Three.js, Babylon.js, Draco,\n" +
                    "meshoptimizer, KTX-Software, gltf-transform.\n\n" +
                    "Bitte nur Modelle extrahieren, an denen du Nutzungsrechte hast. " +
                    "Keine Umgehung von DRM oder Paywalls.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
