package com.threed.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

/** Sortierung der Bibliothek. */
enum class SortMode(val label: String) {
    NEWEST("Neueste zuerst"),
    OLDEST("Älteste zuerst"),
    LARGEST("Größte zuerst"),
    NAME("Name (A–Z)")
}

/**
 * Screen 2: Bibliothek.
 * Raster aller gespeicherten Modelle mit Thumbnail, Name, Format, Größe.
 * Suche + Favoriten-Toggle. Klick → Detail-Screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(container: AppContainer, onModelClick: (Long) -> Unit) {
    var search by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(SortMode.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Datenbankfehler abfangen: Eine beschädigte SQLite-Datei würde sonst
    // die Coroutine der Bibliothek beenden und eine leere, «hängende»
    // Ansicht hinterlassen — ohne Hinweis, was zu tun ist.
    var dbError by remember { mutableStateOf(false) }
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

    val filtered = remember(models, search, favoritesOnly, sortMode) {
        models.asSequence()
            .filter { !favoritesOnly || it.isFavorite }
            .filter {
                search.isBlank() ||
                    it.name.contains(search, ignoreCase = true) ||
                    it.sourceUrl.contains(search, ignoreCase = true) ||
                    it.format.contains(search, ignoreCase = true) ||
                    (it.compression != "none" && "komprimiert".contains(search, ignoreCase = true))
            }
            .let { seq ->
                when (sortMode) {
                    SortMode.NEWEST -> seq.sortedByDescending { it.extractedAt }
                    SortMode.OLDEST -> seq.sortedBy { it.extractedAt }
                    SortMode.LARGEST -> seq.sortedByDescending { it.sizeBytes }
                    SortMode.NAME -> seq.sortedBy { it.name.lowercase() }
                }
            }
            .toList()
    }

    if (dbError) {
        DatabaseErrorView(
            onRetry = { retryDb++ },
            onReset = {
                container.resetDatabase()
                dbError = false
                retryDb++
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bibliothek (${models.size})") },
                actions = {
                    IconButton(onClick = { favoritesOnly = !favoritesOnly }) {
                        Icon(
                            if (favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (favoritesOnly) {
                                "Alle anzeigen"
                            } else {
                                "Nur Favoriten"
                            },
                            tint = if (favoritesOnly) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                LocalContentColor.current
                            }
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sortieren")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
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
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Suchen") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(8.dp)
            )

            // Belegter Speicher — Modelle können groß sein, das ist relevant
            if (models.isNotEmpty()) {
                val total = remember(models) { models.sumOf { it.sizeBytes } }
                Text(
                    "${models.size} Modell(e) · ${formatSize(total)} belegt",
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
                                "Noch keine Modelle.\nÖffne den Browser und extrahiere dein erstes Modell."
                            favoritesOnly && search.isBlank() ->
                                "Keine Favoriten vorhanden.\nTippe auf das Herz, um Modelle zu markieren."
                            else -> "Keine Treffer für diesen Suchbegriff."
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
                    items(filtered) { model ->
                        ModelCard(
                            model = model,
                            onClick = { onModelClick(model.id) },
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

@Composable
private fun ModelCard(model: ExtractedModelEntity, onClick: () -> Unit, onFavorite: () -> Unit) {
    Card(modifier = Modifier.clickable(onClick = onClick)) {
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
                IconButton(
                    onClick = onFavorite,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        if (model.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorit"
                    )
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(model.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                // Zustand: entpackt (unkomprimiert) oder noch komprimiert
                val badge = when {
                    model.extractionSource == "decoded" -> "entpackt"
                    model.compression != "none" -> "komprimiert (${model.compression})"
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
                    "${model.format.uppercase()} · ${formatSize(model.sizeBytes)}",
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

fun formatSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }
}

/**
 * Hinweis, wenn die Bibliotheksdatenbank nicht lesbar ist.
 * Ohne diesen Bildschirm bliebe die App bei einer beschädigten
 * SQLite-Datei stumm leer.
 */
@Composable
private fun DatabaseErrorView(onRetry: () -> Unit, onReset: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }

    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Bibliothek zurücksetzen?") },
            text = {
                Text(
                    "Alle Bibliothekseinträge werden entfernt. Die Modelldateien " +
                        "bleiben auf dem Gerät gespeichert, erscheinen aber nicht " +
                        "mehr in der App."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmReset = false
                    onReset()
                }) { Text("Zurücksetzen") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) {
                    Text("Abbrechen")
                }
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
                "beschädigt. Ein neuer Versuch hilft oft.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        androidx.compose.material3.Button(onClick = onRetry) { Text("Erneut versuchen") }
        Spacer(Modifier.height(4.dp))
        androidx.compose.material3.TextButton(onClick = { confirmReset = true }) {
            Text("Bibliothek zurücksetzen")
        }
    }
}
