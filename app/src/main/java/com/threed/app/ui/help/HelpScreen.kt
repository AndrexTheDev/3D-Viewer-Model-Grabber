package com.threed.app.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.threed.app.ui.i18n.Strings
import com.threed.app.ui.i18n.strings

/**
 * Hilfe-Bildschirm.
 *
 * Aufbau: Suchfeld, Aufruf der Einführung, dann ausklappbare Abschnitte.
 * Gesucht wird über Titel UND Text — wer „draco" eintippt, landet im
 * Abschnitt über Kompression, ohne die Überschrift zu kennen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onStartWizard: () -> Unit) {
    val t = strings

    // Welche Abschnitte sind offen? Standardmäßig keiner — die Liste bleibt
    // so übersichtlich, und der erste Abschnitt ist einen Tipp entfernt.
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var query by rememberSaveable { mutableStateOf("") }

    val topics = remember(t) { helpTopics(t) }
    val visible = remember(topics, query) {
        val needle = query.trim()
        if (needle.isEmpty()) topics
        else topics.filter { topic ->
            topic.title.contains(needle, ignoreCase = true) ||
                // Kapitel 158: Gegen den SICHTBAREN Text suchen, nicht gegen
                // den rohen.
                //
                // Der Befund: Hier stand `topic.body.contains(needle)`. Der
                // Body enthaelt Markdown-Marker (`**Browser**`), gerendert
                // wird er ohne sie (siehe `formatHelpText`). Wer „Tab
                // Browser" eingibt — genau das, was auf dem Bildschirm
                // steht — fand nichts, weil im Rohtext `Tab **Browser**`
                // steht. Die Suche sah Zeichen, die der Nutzer nie sieht.
                HelpSearch.visibleText(topic.body).contains(needle, ignoreCase = true)
        }
    }

    // Bei aktiver Suche alles aufklappen — sonst sieht man nur Überschriften,
    // die den Suchbegriff nicht enthalten.
    val searching = query.isNotBlank()

    Scaffold(
        topBar = { TopAppBar(title = { Text(t.helpTitle) }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Text(t.helpIntro, style = MaterialTheme.typography.bodyMedium) }

            item {
                Button(
                    onClick = onStartWizard,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(t.helpStartWizard) }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(t.helpSearch) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = t.cancel)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (visible.isEmpty()) {
                item {
                    Text(
                        t.helpNoResults,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(visible, key = { it.id }) { topic ->
                HelpSection(
                    topic = topic,
                    expanded = searching || expanded[topic.id] == true,
                    onToggle = { expanded[topic.id] = !(expanded[topic.id] ?: false) }
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** Ein Abschnitt der Hilfe. */
data class HelpTopic(
    val id: String,
    val title: String,
    val body: String
)

@Composable
private fun HelpSection(topic: HelpTopic, expanded: Boolean, onToggle: () -> Unit) {
    Card(
        onClick = onToggle,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    topic.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = formatHelpText(topic.body),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/**
 * Wandelt die Hilfetexte in formatierten Text.
 *
 * Absichtlich nur zwei Auszeichnungen — `**fett**` und `*kursiv*` —, weil
 * ein vollständiger Markdown-Parser eine zusätzliche Abhängigkeit wäre und
 * die Texte ohnehin von uns stammen. Aufzählungspunkte und Nummerierung
 * stehen als Zeichen im Text.
 */
fun formatHelpText(raw: String): AnnotatedString = buildAnnotatedString {
    var index = 0
    while (index < raw.length) {
        val boldStart = raw.indexOf("**", index)
        if (boldStart < 0) {
            append(raw.substring(index))
            break
        }
        append(raw.substring(index, boldStart))
        val boldEnd = raw.indexOf("**", boldStart + 2)
        if (boldEnd < 0) {
            // Kein Gegenstück — den Rest unverändert lassen, statt ihn zu
            // verschlucken. Ein Tippfehler im Text darf keine Zeile kosten.
            append(raw.substring(boldStart))
            break
        }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
            append(raw.substring(boldStart + 2, boldEnd))
        }
        index = boldEnd + 2
    }
}

/** Reihenfolge und Inhalt der Abschnitte. */
private fun helpTopics(t: Strings): List<HelpTopic> = listOf(
    HelpTopic("quick", t.helpSectionQuickStart, t.helpBodyQuickStart),
    HelpTopic("extraction", t.helpSectionExtraction, t.helpBodyExtraction),
    HelpTopic("compressed", t.helpSectionCompressed, t.helpBodyCompressed),
    HelpTopic("login", t.helpSectionLogin, t.helpBodyLogin),
    HelpTopic("library", t.helpSectionLibrary, t.helpBodyLibrary),
    HelpTopic("settings", t.helpSectionSettings, t.helpBodySettings),
    HelpTopic("shortcuts", t.helpSectionShortcuts, t.helpBodyShortcuts),
    HelpTopic("problems", t.helpSectionProblems, t.helpBodyProblems),
    HelpTopic("legal", t.helpSectionLegal, t.helpBodyLegal),
    HelpTopic("glossary", t.helpSectionGlossary, t.helpBodyGlossary)
)

/**
 * Kapitel 158: Die Hilfe-Suche fand nicht, was auf dem Bildschirm stand.
 *
 * `formatHelpText` entfernt die `**`-Marker beim Rendern — die Suche lief
 * aber gegen den rohen Text. Wer „Tab Browser" eingab (so steht es auf dem
 * Bildschirm), traf auf `Tab **Browser**` und fand nichts.
 *
 * Fuer den Nutzer ist das nicht unterscheidbar von „dazu gibt es keinen
 * Abschnitt". Der Text war da, die Suche sah ihn nur anders.
 */
object HelpSearch {

    /**
     * Der Text, den `formatHelpText` anzeigen wuerde — ohne Marker.
     *
     * Bewusst dieselbe Regel: `**` verschwindet paarweise. Ein einzelnes
     * `**` ohne Gegenstueck bleibt stehen (so rendert `formatHelpText` es
     * auch) — die Suche soll nicht mehr verstecken als die Anzeige.
     */
    fun visibleText(raw: String): String {
        // `substring` statt `append(raw, start, end)`: Letzteres haengt an
        // der Ueberladung `append(CharSequence, Int, Int)` und ist je nach
        // Kotlin-Version mehrdeutig. `substring` ist eindeutig.
        val aus = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val start = raw.indexOf("**", i)
            if (start < 0) {
                aus.append(raw.substring(i))
                break
            }
            aus.append(raw.substring(i, start))
            val ende = raw.indexOf("**", start + 2)
            if (ende < 0) {
                // Kein Gegenstueck: unveraendert uebernehmen, wie beim Rendern.
                aus.append(raw.substring(start))
                break
            }
            aus.append(raw.substring(start + 2, ende))
            i = ende + 2
        }
        return aus.toString()
    }
}
