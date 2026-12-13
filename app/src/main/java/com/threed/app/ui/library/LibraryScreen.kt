package com.threed.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Card
import androidx.activity.compose.BackHandler
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.di.AppContainer
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screen 2: Bibliothek.
 * Raster aller gespeicherten Modelle mit Thumbnail, Name, Format, Größe.
 * Suche + Favoriten-Toggle. Klick → Detail-Screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(container: AppContainer, onModelClick: (Long) -> Unit) {
    val t = com.threed.app.ui.i18n.strings
    // Kapitel 157: rememberSaveable statt remember.
    //
    // Die Navigation verspricht Wiederherstellung:
    //
    //     navController.navigate(tab.route) {
    //         popUpTo(Routes.BROWSER) { saveState = true }
    //         launchSingleTop = true
    //         restoreState = true
    //     }
    //
    // `restoreState` stellt den Zustand eines Ziels wieder her — aber nur
    // das, was Compose sichern kann. Ein `remember` ist es nicht: Es
    // ueberlebt Neuzusammensetzungen, nicht das Verlassen des Ziels.
    //
    // Folge: Wer in der Bibliothek sucht, zu den Einstellungen wechselt und
    // zurueckkommt, findet eine leere Suche und die Standardsortierung vor.
    // Ebenso nach dem Oeffnen eines Details. Der Code an der Navigation
    // sieht so aus, als wuerde er das verhindern; er kann es nicht.
    //
    // `SetupWizard` und `HelpScreen` machen es bereits richtig
    // (rememberSaveable) — die Bibliothek war die Ausnahme.
    var search by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    // Saver ueber den NAMEN, nicht ueber ordinal: Wird die Reihenfolge der
    // Eintraege je umgestellt, zeigt ein gespeicherter ordinal auf den
    // falschen Modus — still und ohne Fehler.
    // `stateSaver` erwartet einen Saver, der nie `null` liefert: Der Wert
    // landet direkt im MutableState. Der Saver unten faengt den unbekannten
    // Namen deshalb mit einem Rueckfall ab, statt `null` zurueckzugeben.
    var sortMode by rememberSaveable(stateSaver = SortModeSaver) {
        mutableStateOf(SortMode.NEWEST)
    }
    // `showSortMenu` bleibt `remember`: Ein Menue, das nach der Rueckkehr
    // unerwartet offen steht, waere kein wiederhergestellter Zustand,
    // sondern ein Ueberrest.
    var showSortMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Mehrfachauswahl: Antippen wählt aus, solange der Auswahlmodus läuft.
    // Ohne ihn öffnet ein Tipp wie bisher die Detailansicht.
    val selection = rememberSelectionState()
    var showDeleteSelection by remember { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }

    // Datenbankfehler abfangen: Eine beschädigte SQLite-Datei würde sonst
    // die Coroutine der Bibliothek beenden und eine leere, «hängende»
    // Ansicht hinterlassen — ohne Hinweis, was zu tun ist.
    var dbError by remember { mutableStateOf(false) }
    // Eigener Zustand fuer "Zuruecksetzen hat nicht geklappt": Sonst saehe
    // der Nutzer denselben Fehlerbildschirm wie vorher und wuesste nicht,
    // ob der Knopf ueberhaupt etwas getan hat.
    var resetFailed by remember { mutableStateOf(false) }
    var retryDb by remember { mutableIntStateOf(0) }

    val modelsFlow = remember(retryDb) { container.repository.observeModels() }
    val models by modelsFlow.collectAsState(initial = emptyList())

    LaunchedEffect(retryDb) {
        try {
            container.repository.pruneMissingFiles()
            dbError = false
        } catch (_: Exception) {
            dbError = true
        }
    }

    // Filtern und Sortieren liegt in LibraryQuery — dort getestet. Die
    // Suche nach „komprimiert" war hier vorher verkehrt herum.
    val filtered = remember(models, search, favoritesOnly, sortMode) {
        LibraryQuery.apply(models, search, favoritesOnly, sortMode)
    }

    // Gelöschte oder herausgefilterte Modelle dürfen nicht ausgewählt
    // bleiben — sonst löscht ein späterer Klick auf „Löschen" Modelle, die
    // der Nutzer gar nicht mehr sieht.
    LaunchedEffect(models) {
        selection.retain(models.map { it.id })
    }

    // Auswahlmodus beenden, wenn nichts mehr ausgewählt ist oder der
    // Nutzer die Bibliothek verlässt.
    BackHandler(enabled = selection.active) { selection.clear() }

    if (showDeleteSelection) {
        val chosen = models.filter { selection.contains(it.id) }
        AlertDialog(
            onDismissRequest = { showDeleteSelection = false },
            title = { Text(t.deleteSelectionQuestionFmt(chosen.size)) },
            text = { Text(t.deleteSelectionBodyFmt(chosen.size)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteSelection = false
                    val toDelete = chosen
                    selection.clear()
                    scope.launch {
                        var removed = 0
                        toDelete.forEach {
                            runCatching { container.repository.delete(it) }
                                .onSuccess { removed++ }
                        }
                        snackbarHost.showSnackbar(t.deletedCountFmt(removed))
                    }
                }) { Text(t.delete) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelection = false }) { Text(t.cancel) }
            }
        )
    }

    if (dbError) {
        DatabaseErrorView(
            resetFailed = resetFailed,
            onRetry = { retryDb++ },
            onReset = {
                // Rueckgabe auswerten: Schlaegt das Loeschen fehl (z. B. weil
                // eine andere Verbindung die Datei noch haelt), waere
                // "dbError = false" eine Luege — der Fehlerbildschirm
                // verschwaende, und der naechste Zugriff scheiterte wieder.
                if (container.resetDatabase()) {
                    dbError = false
                    retryDb++
                } else {
                    resetFailed = true
                }
            }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = {
                    // Im Auswahlmodus zeigt die Kopfzeile die Anzahl statt
                    // der Gesamtzahl — sonst weiß man nicht, was markiert ist.
                    Text(
                        if (selection.active) {
                            t.selectedCountFmt(selection.count)
                        } else {
                            t.libraryTitleFmt(models.size)
                        }
                    )
                },
                actions = {
                    if (selection.active) {
                        // Auswahlmodus: nur die sinnvollen Aktionen zeigen
                        IconButton(onClick = { selection.toggleAll(filtered.map { it.id }) }) {
                            Icon(
                                Icons.Filled.SelectAll,
                                contentDescription = t.selectAll
                            )
                        }
                        IconButton(onClick = { showDeleteSelection = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = t.delete)
                        }
                        IconButton(onClick = { selection.clear() }) {
                            Icon(Icons.Filled.Close, contentDescription = t.cancel)
                        }
                    } else {
                    IconButton(onClick = { favoritesOnly = !favoritesOnly }) {
                        Icon(
                            if (favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (favoritesOnly) t.allModels else t.favoritesOnly,
                            tint = if (favoritesOnly) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                LocalContentColor.current
                            }
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = t.sort)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(sortLabel(mode, t)) },
                                    onClick = {
                                        sortMode = mode
                                        showSortMenu = false
                                    },
                                    trailingIcon = {
                                        if (sortMode == mode) {
                                            Icon(Icons.Filled.Check, contentDescription = null)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    } // Ende des else-Zweigs (normaler Modus)
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(t.search) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(8.dp)
            )

            // Belegter Speicher — Modelle können groß sein, das ist relevant
            if (models.isNotEmpty()) {
                val total = remember(models) { LibraryQuery.totalSize(models) }
                Text(
                    t.storageLineFmt(models.size, formatSizeLocalized(total)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            models.isEmpty() ->
                                t.emptyLibrary
                            favoritesOnly && search.isBlank() ->
                                t.emptyFavorites
                            else -> t.noSearchResults
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { model ->
                        ModelCard(
                            model = model,
                            selected = selection.contains(model.id),
                            selectionMode = selection.active,
                            onClick = {
                                if (selection.active) {
                                    selection.toggle(model.id)
                                } else {
                                    onModelClick(model.id)
                                }
                            },
                            // Langes Drücken startet die Auswahl — so bleibt
                            // das Antippen für „öffnen" frei.
                            onLongClick = { selection.toggle(model.id) },
                            onFavorite = {
                                scope.launch {
                                    container.repository.setFavorite(model.id, !model.isFavorite)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Beschriftung einer Sortierart in der aktuellen Sprache. */
private fun sortLabel(mode: SortMode, t: com.threed.app.ui.i18n.Strings): String = when (mode) {
    SortMode.NEWEST -> t.sortNewest
    SortMode.OLDEST -> t.sortOldest
    SortMode.LARGEST -> t.sortLargest
    SortMode.NAME -> t.sortName
}

@Composable
private fun ModelCard(
    model: ExtractedModelEntity,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavorite: () -> Unit
) {
    val t = com.threed.app.ui.i18n.strings

    // Ansage für TalkBack: eine zusammenhängende Beschreibung statt
    // vier Einzelstücke. Die Texterzeugung liegt in ModelAnnouncement —
    // dort getestet, weil der Auswahlzustand sonst unhörbar bliebe (er
    // wird nur über eine Farbe gezeigt).
    val spokenState = ModelAnnouncement.describe(
        model = model,
        t = t,
        sizeText = formatSizeLocalized(model.sizeBytes),
        selectionMode = selectionMode,
        selected = selected
    )

    Card(
        modifier = Modifier
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = if (selectionMode) t.toggleSelection else t.openModel,
                onLongClickLabel = t.startSelection
            )
            .semantics { contentDescription = spokenState },
        colors = if (selected) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Column {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                val thumb = model.thumbnailPath?.let { File(it) }
                if (thumb != null && thumb.exists()) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = model.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            model.format.uppercase(),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                }
                // Im Auswahlmodus hat der Favoriten-Stern nichts zu suchen:
                // zwei überlappende Tippziele sind unbedienbar, besonders
                // mit TalkBack.
                if (!selectionMode) {
                    IconButton(
                        onClick = onFavorite,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            if (model.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (model.isFavorite) {
                                t.removeFavorite
                            } else {
                                t.addFavorite
                            }
                        )
                    }
                }
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = t.selected,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(model.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                // Zustand: entpackt (unkomprimiert) oder noch komprimiert
                val badge = when {
                    model.extractionSource == "decoded" -> t.badgeUnpacked
                    model.compression != "none" -> t.badgeCompressedFmt(model.compression)
                    else -> null
                }
                if (badge != null) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (model.extractionSource == "decoded") {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                }
                Text(
                    "${model.format.uppercase()} · ${formatSizeLocalized(model.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY)
                        .format(Date(model.extractedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun formatSize(bytes: Long, locale: java.util.Locale = java.util.Locale.US): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(locale, bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(locale, bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(locale, bytes / (1024.0 * 1024 * 1024))
    }
}

/** Locale zur App-Sprache — bewusst ohne Compose, damit auch Coroutinen sie nutzen können. */
fun localeFor(language: com.threed.app.ui.i18n.Language): java.util.Locale =
    if (language == com.threed.app.ui.i18n.Language.GERMAN) {
        java.util.Locale.GERMANY
    } else {
        java.util.Locale.US
    }

/** Passende Schreibweise (1.5 MB vs 1,5 MB) für die aktuelle App-Sprache. */
@Composable
fun formatSizeLocalized(bytes: Long): String =
    formatSize(bytes, localeFor(com.threed.app.ui.i18n.LocalLanguage.current))

/**
 * Hinweis, wenn die Bibliotheksdatenbank nicht lesbar ist.
 * Ohne diesen Bildschirm bliebe die App bei einer beschädigten
 * SQLite-Datei stumm leer.
 */
@Composable
private fun DatabaseErrorView(
    onRetry: () -> Unit,
    onReset: () -> Unit,
    resetFailed: Boolean = false
) {
    val t = com.threed.app.ui.i18n.strings
    var confirmReset by remember { mutableStateOf(false) }

    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(t.resetLibraryQuestion) },
            text = {
                Text(
                    t.resetLibraryBody
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmReset = false
                    onReset()
                }) { Text(t.reset) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) {
                    Text(t.cancel)
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(t.libraryUnreadable, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            t.libraryUnreadableBody,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        if (resetFailed) {
            Spacer(Modifier.height(12.dp))
            Text(
                t.resetFailedBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(16.dp))
        androidx.compose.material3.Button(onClick = onRetry) { Text(t.retry) }
        Spacer(Modifier.height(4.dp))
        androidx.compose.material3.TextButton(onClick = { confirmReset = true }) {
            Text(t.resetLibrary)
        }
    }
}

/**
 * Saver fuer [SortMode] ueber den Namen des Eintrags.
 *
 * `rememberSaveable` kann einen Enum nicht von sich aus sichern. Der naheliegende
 * Weg waere `ordinal` — dann haenge der gespeicherte Wert an der Reihenfolge
 * der Eintraege, und ein spaeteres Umsortieren aendert stillschweigend die
 * Bedeutung. Der Name ist stabil.
 */
private val SortModeSaver = androidx.compose.runtime.saveable.Saver<SortMode, String>(
    save = { it.name },
    // Rueckfall statt `null`: `stateSaver` verlangt einen Wert. Ein
    // unbekannter Name kann nur aus einer aelteren Version stammen, in der
    // ein Modus hiess, den es heute nicht mehr gibt — dann ist die
    // Standardsortierung die richtige Antwort, kein Absturz.
    restore = { name -> runCatching { SortMode.valueOf(name) }.getOrDefault(SortMode.NEWEST) }
)
