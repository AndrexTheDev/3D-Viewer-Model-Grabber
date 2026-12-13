package com.threed.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.threed.app.di.AppContainer
import kotlinx.coroutines.launch

/**
 * Screen 4: Einstellungen.
 * - Extraktions-Strategien ein/aus (Szene-Export, Netzwerk, JS-Hook, DOM).
 * - Speicherverwaltung.
 * - Über ThreeD (Version, Open-Source-Lizenzen).
 */
/** „12 · 340.5 MB" — Anzahl und belegter Speicher in einer Zeile. */
private suspend fun storageSummary(container: AppContainer, locale: java.util.Locale): String =
    container.repository.count().toString() + " · " +
        com.threed.app.ui.library.formatSize(
            container.repository.totalSizeBytes(),
            locale
        )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer, onShowIntro: () -> Unit = {}) {
    val t = com.threed.app.ui.i18n.strings
    val languageState = com.threed.app.ui.i18n.languageSwitcher
    val scope = rememberCoroutineScope()

    // Persistente Einstellungen (SharedPreferences) — wirken sofort
    val settings = container.settings
    val values by settings.values.collectAsState()

    // Belegter Speicher: erst beim Öffnen ermitteln, nicht beim Aufbau der
    // Ansicht — sonst steht dort kurz ein Platzhalter.
    var storageInfo by remember { mutableStateOf<String?>(null) }

    // Kapitel 148: Rueckmeldung und Kennzahl sind zwei Dinge.
    //
    // Der Befund: "Aufraeumen" schrieb sein Ergebnis nach `storageInfo`, also
    // in dasselbe Feld wie die Speicherangabe. Gerendert wird das mit
    // `t.storedFmt`, und daraus wurde:
    //     "Gespeichert: 3 fehlende Datei(en) entfernt"
    //     "Gespeichert: Alles in Ordnung — nichts fehlt"
    // Ausserdem war die Zahl der Modelle danach weg, bis jemand
    // "Aktualisieren" drueckte.
    var storageNotice by remember { mutableStateOf<String?>(null) }
    val locale = com.threed.app.ui.library.localeFor(
        com.threed.app.ui.i18n.LocalLanguage.current
    )
    LaunchedEffect(Unit) {
        storageInfo = runCatching { storageSummary(container, locale) }.getOrNull()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(t.settingsTitle) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(t.strategies, style = MaterialTheme.typography.titleMedium)
            SettingSwitch(
                label = t.sceneExportLabel,
                description = t.sceneExportDesc,
                checked = values.sceneExport,
                onChange = settings::setSceneExport
            )
            SettingSwitch(
                label = t.webGlLabel,
                description = t.webGlDesc,
                checked = values.webGlBuffers,
                onChange = settings::setWebGlBuffers
            )
            SettingSwitch(
                label = t.networkLabel,
                description = t.networkDesc,
                checked = values.networkIntercept,
                onChange = settings::setNetworkIntercept
            )
            SettingSwitch(
                label = t.jsHookLabel,
                description = t.jsHookDesc,
                checked = values.jsHook,
                onChange = settings::setJsHook
            )
            SettingSwitch(
                label = t.decodeLabel,
                description = t.decodeDesc,
                checked = values.decodeCompressed,
                onChange = settings::setDecodeCompressed
            )
            SettingSwitch(
                label = t.domScanLabel,
                description = t.domScanDesc,
                checked = values.domScan,
                onChange = settings::setDomScan
            )

            Text(
                t.downloads,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            // Grenzen wirken sofort beim nächsten Download
            SettingSlider(
                label = t.timeoutLabel,
                valueLabel = if (values.downloadTimeoutSeconds <= 0) {
                    t.timeoutUnlimited
                } else {
                    t.timeoutFmt(values.downloadTimeoutSeconds)
                },
                value = values.downloadTimeoutSeconds.toFloat(),
                // Kapitel 148: Die Grenzen kommen aus der Datenquelle, nicht
                // aus einer zweiten Liste in der Oberflaeche.
                //
                // Der Befund: Hier stand `30f..600f`, waehrend
                // ExtractionSettings unten 10..600 erlaubt. Wer 10 oder 20
                // Sekunden wollte, konnte sie nicht einstellen — und ein
                // gespeicherter Wert unter 30 lag ausserhalb des Sliders,
                // dessen Griff dann am Rand klebte.
                range = com.threed.app.data.ExtractionSettings.MIN_TIMEOUT.toFloat()..
                    com.threed.app.data.ExtractionSettings.MAX_TIMEOUT.toFloat(),
                steps = 0,
                onChange = { settings.setTimeoutSeconds(it.toInt()) }
            )
            SettingSlider(
                label = t.maxSizeLabel,
                valueLabel = if (values.maxModelSizeMb <= 0) {
                    t.maxSizeUnlimited
                } else {
                    t.maxSizeFmt(values.maxModelSizeMb)
                },
                value = values.maxModelSizeMb.toFloat(),
                // Kapitel 148: Derselbe Befund, groesser.
                //
                // Hier stand `0f..500f`, waehrend normalizedMaxSize bis
                // MAX_MAX_SIZE = 2048 erlaubt. 1548 MB des erlaubten
                // Bereichs waren ueber die Oberflaeche nicht erreichbar, und
                // ein gespeicherter Wert ueber 500 liess den Griff am Anschlag
                // stehen — beim naechsten Ziehen fiel er auf 500 zurueck.
                range = 0f..
                    com.threed.app.data.ExtractionSettings.MAX_MAX_SIZE.toFloat(),
                steps = 0,
                onChange = { settings.setMaxModelSizeMb(it.toInt()) }
            )
            Text(
                t.maxSizeHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Startseite und Suche
            Text(
                t.browserStart,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                t.browserStartDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            var startUrlInput by remember(values.startUrl) {
                mutableStateOf(values.startUrl)
            }
            OutlinedTextField(
                value = startUrlInput,
                onValueChange = { startUrlInput = it },
                label = { Text(t.startUrlLabel) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            Row(modifier = Modifier.padding(top = 4.dp)) {
                OutlinedButton(
                    onClick = { settings.setStartUrl(startUrlInput) }
                ) { Text(t.save_) }
                Spacer(Modifier.padding(horizontal = 4.dp))
                TextButton(
                    onClick = {
                        startUrlInput = ""
                        settings.setStartUrl("")
                    }
                ) { Text(t.resetToDefault) }
            }
            var searchInput by remember(values.searchTemplate) {
                mutableStateOf(values.searchTemplate)
            }
            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                label = { Text(t.searchEngineLabel) },
                supportingText = { Text(t.searchEngineHint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedButton(
                onClick = { settings.setSearchTemplate(searchInput) },
                modifier = Modifier.padding(top = 4.dp)
            ) { Text(t.save_) }

            // Sprache: Englisch ist die Hauptsprache, Deutsch umschaltbar
            Text(
                t.language,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                t.languageDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.padding(top = 4.dp)) {
                com.threed.app.ui.i18n.Language.entries.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        RadioButton(
                            selected = languageState.language == option,
                            onClick = { languageState.set(option) }
                        )
                        Text(option.label)
                    }
                }
            }

            Text(
                t.storage,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(t.storedFmt(storageInfo ?: "…"))
            // Kapitel 148: Die Rueckmeldung steht als eigener Satz da, nicht
            // hinter "Gespeichert: ".
            storageNotice?.let { notice ->
                Text(
                    notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Row(modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            storageInfo = storageSummary(container, locale)
                            // Eine alte Meldung neben einer frischen Zahl ist
                            // irrefuehrend — sie gehoert zum letzten Lauf.
                            storageNotice = null
                        }
                    }
                ) {
                    Text(t.refresh)
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            // Verweise auf gelöschte Dateien entfernen
                            val removed = container.repository.pruneMissingFiles()
                            storageNotice = if (removed > 0) {
                                t.cleanupResultFmt(removed)
                            } else {
                                t.cleanupNothing
                            }
                            // Kapitel 148: Die Kennzahl wird neu gelesen, nicht
                            // ueberschrieben. Nach dem Aufraeumen kann sie sich
                            // geaendert haben, und der Nutzer soll das sehen.
                            storageInfo = runCatching {
                                storageSummary(container, locale)
                            }.getOrNull()
                        }
                    },
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(t.cleanup)
                }
            }

            Text(
                t.browserAndLogin,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                t.browserAndLoginBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                t.about,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                t.aboutBody,
                style = MaterialTheme.typography.bodySmall
            )

            // Einführung erneut anzeigen — sonst kommt man nie wieder an die
            // Einweisung, wenn man sie beim ersten Start übersprungen hat.
            OutlinedButton(
                onClick = onShowIntro,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(t.showIntroAgain)
            }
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
