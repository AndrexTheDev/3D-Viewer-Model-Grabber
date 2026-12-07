package com.threed.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

    // Persistente Einstellungen (SharedPreferences) — wirken sofort
    val settings = container.settings
    val values by settings.values.collectAsState()

    var storageInfo by remember { mutableStateOf("…") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Einstellungen") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("Extraktions-Strategien", style = MaterialTheme.typography.titleMedium)
            SettingSwitch(
                label = "Szene-Re-Export (Three.js/Babylon)",
                description = "Höchste Qualität: exportiert die komplette Szene " +
                    "inklusive Materialien, Animationen und Texturen.",
                checked = values.sceneExport,
                onChange = settings::setSceneExport
            )
            SettingSwitch(
                label = "WebGL-Puffer aufzeichnen",
                description = "Rekonstruiert Geometrie direkt aus dem Grafikkontext, " +
                    "wenn die Seite keinen Exporter anbietet.",
                checked = values.webGlBuffers,
                onChange = settings::setWebGlBuffers
            )
            SettingSwitch(
                label = "Netzwerk-Interception",
                description = "Erkennt Modell-Dateien beim Laden der Seite " +
                    "(.glb, .gltf, .fbx, .obj, .usdz, …).",
                checked = values.networkIntercept,
                onChange = settings::setNetworkIntercept
            )
            SettingSwitch(
                label = "JS-Hooking (fetch/XHR/blob)",
                description = "Fängt Modell-Daten ab, die per JavaScript nachgeladen werden.",
                checked = values.jsHook,
                onChange = settings::setJsHook
            )
            SettingSwitch(
                label = "Komprimierte Modelle entpacken",
                description = "Draco, meshopt und KTX2 werden beim Speichern " +
                    "aufgelöst (Three.js-Decoder sind in der App enthalten). " +
                    "Das Ergebnis lädt in jedem 3D-Programm.",
                checked = values.decodeCompressed,
                onChange = settings::setDecodeCompressed
            )
            SettingSwitch(
                label = "DOM-Scanning",
                description = "Sucht Modell-Verweise im Seitenquelltext " +
                    "(model-viewer, data-Attribute, Skript-JSON).",
                checked = values.domScan,
                onChange = settings::setDomScan
            )

            Text(
                "Downloads",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            // Grenzen wirken sofort beim nächsten Download
            SettingSlider(
                label = "Zeitlimit pro Download",
                valueLabel = if (values.downloadTimeoutSeconds <= 0) {
                    "unbegrenzt"
                } else {
                    "${values.downloadTimeoutSeconds} s"
                },
                value = values.downloadTimeoutSeconds.toFloat(),
                range = 30f..600f,
                steps = 0,
                onChange = { settings.setTimeoutSeconds(it.toInt()) }
            )
            SettingSlider(
                label = "Maximale Modellgröße",
                valueLabel = if (values.maxModelSizeMb <= 0) {
                    "unbegrenzt"
                } else {
                    "${values.maxModelSizeMb} MB"
                },
                value = values.maxModelSizeMb.toFloat(),
                range = 0f..500f,
                steps = 0,
                onChange = { settings.setMaxModelSizeMb(it.toInt()) }
            )
            Text(
                "0 MB bedeutet unbegrenzt. Sehr große Modelle können den " +
                    "Gerätespeicher füllen — ein Limit schützt davor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                "Speicher",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text("Gespeichert: $storageInfo")
            Row(modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            storageInfo = "${container.repository.count()} Modelle · " +
                                formatSize(container.repository.totalSizeBytes())
                        }
                    }
                ) {
                    Text("Aktualisieren")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            // Verweise auf gelöschte Dateien entfernen
                            val removed = container.repository.pruneMissingFiles()
                            storageInfo = if (removed > 0) {
                                "$removed fehlende Datei(en) entfernt"
                            } else {
                                "Alles in Ordnung — keine fehlenden Dateien"
                            }
                        }
                    },
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text("Aufräumen")
                }
            }

            Text(
                "Browser & Anmeldung",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                "ThreeD meldet sich als normaler Chrome (ohne den WebView-Zusatz " +
                    "\"; wv\"), damit Seiten keine Versions- oder Browserfehler melden. " +
                    "Anmeldeschaltflächen, die in eingebetteten Browsern grundsätzlich " +
                    "blockiert werden (z. B. Google), öffnet die App in deinem echten " +
                    "Browser; danach zurückkehren und die Seite neu laden — die " +
                    "Anmeldung bleibt erhalten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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

/** Schieberegler für numerische Einstellungen (Timeout, Größenlimit). */
@Composable
private fun SettingSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f))
            Text(
                valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps
        )
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    description: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
