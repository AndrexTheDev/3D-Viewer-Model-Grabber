package com.threed.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
    val models by container.repository.observeModels().collectAsState(initial = emptyList())
    var search by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val filtered = remember(models, search) {
        if (search.isBlank()) models
        else models.filter {
            it.name.contains(search, ignoreCase = true) ||
                it.sourceUrl.contains(search, ignoreCase = true) ||
                it.format.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Bibliothek (${models.size})") }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Suchen") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(8.dp)
            )

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Noch keine Modelle.\nÖffne den Browser und extrahiere dein erstes Modell.",
                        style = MaterialTheme.typography.bodyLarge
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
                    Text(
                        model.format.uppercase(),
                        style = MaterialTheme.typography.headlineMedium
                    )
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
                    style = MaterialTheme.typography.bodySmall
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
