package com.threed.app.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.di.AppContainer
import com.threed.app.ui.library.formatSize
import io.github.sceneview.ModelLoadState
import io.github.sceneview.SceneView
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoadState
import io.github.sceneview.rememberModelLoader
import kotlinx.coroutines.launch
import java.io.File

/**
 * Screen 3: Modell-Detail.
 * - 3D-Vorschau (SceneView auf Filament-Basis, Apache 2.0):
 *   Orbit-Kamera, PBR-Materialien, Auto-Rotation, Animation.
 * - Metadaten-Liste aus dem GlbParser.
 * - Aktionen: Exportieren (MediaStore), Öffnen, Löschen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDetailScreen(container: AppContainer, modelId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var model by remember { mutableStateOf<ExtractedModelEntity?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(modelId) {
        model = container.repository.getModel(modelId)
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Modell umbenennen") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        val m = model
                        if (m != null) {
                            scope.launch {
                                val saved = container.repository.rename(m, renameText)
                                model = container.repository.getModel(m.id)
                                showRenameDialog = false
                                snackbar.showSnackbar("Umbenannt in $saved")
                            }
                        } else {
                            showRenameDialog = false
                        }
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    // Löschen ist nicht umkehrbar → Rückfrage statt sofortigem Datenverlust
    if (showDeleteDialog) {
        val m = model
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Modell löschen?") },
            text = {
                Text(
                    "Das Modell wird mit allen Metadaten dauerhaft " +
                        "entfernt. Das lässt sich nicht rückgängig machen."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    m?.let {
                        scope.launch {
                            container.repository.delete(it)
                            onBack()
                        }
                    }
                }) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(model?.name ?: "Modell") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        model?.let { m ->
                            val file = File(m.filePath)
                            val intent = container.fileStore.shareIntent(
                                file = file,
                                format = m.format,
                                subject = m.name
                            )
                            if (intent == null) {
                                scope.launch {
                                    snackbar.showSnackbar("Datei nicht mehr vorhanden")
                                }
                            } else {
                                context.startActivity(
                                    Intent.createChooser(intent, "Modell teilen")
                                )
                            }
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Teilen")
                    }
                    IconButton(onClick = { renameText = model?.name ?: ""; showRenameDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Umbenennen")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Löschen")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val m = model
        if (m == null) {
            Text("Modell wird geladen…", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
        ) {
            // --- 3D-Vorschau (Filament via SceneView) ---
            ModelPreview(filePath = m.filePath)

            Spacer(Modifier.height(8.dp))

            // --- Aktionen ---
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Button(onClick = {
                    scope.launch {
                        val uri = container.repository.export(m)
                        snackbar.showSnackbar(
                            if (uri != null) {
                                "In Download/ThreeD gespeichert ✓"
                            } else {
                                "Export fehlgeschlagen — prüfe den freien Speicherplatz"
                            }
                        )
                    }
                }) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Exportieren")
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                OutlinedButton(onClick = {
                    val file = File(m.filePath)
                    if (!file.exists()) {
                        scope.launch { snackbar.showSnackbar("Datei ist nicht mehr vorhanden") }
                        return@OutlinedButton
                    }
                    val intent = container.fileStore.openIntent(file)
                    if (intent == null) {
                        scope.launch {
                            snackbar.showSnackbar("Keine App zum Öffnen dieses Formats gefunden")
                        }
                    } else {
                        context.startActivity(Intent.createChooser(intent, "Öffnen mit"))
                    }
                }) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Öffnen")
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            // --- Metadaten ---
            MetadataSection(model = m)

            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * 3D-Vorschau mit SceneView (Filament).
 *
 * Wichtig: [rememberModelInstance] mit einem *nackten* Dateipfad behandelt
 * den Pfad als APK-Asset und wirft FileNotFoundException. In SceneView 4.x
 * werden Dateien nur über ein Schema (`file://…`) gelesen. Deshalb wird der
 * Pfad hier immer als file-URI übergeben — sonst bliebe die Vorschau bei
 * jedem aus der Bibliothek gespeicherten Modell leer.
 *
 * Zusätzlich: Lade- und Fehlerzustand werden angezeigt, statt eine stumme
 * schwarze Fläche zu hinterlassen, und ein „Erneut laden"-Knopf erlaubt
 * einen neuen Versuch ohne Zurücknavigieren.
 */
@Composable
private fun ModelPreview(filePath: String) {
    val file = remember(filePath) { File(filePath) }
    val exists = remember(filePath, file) { file.exists() && file.length() > 0 }
    var retryKey by remember(filePath) { mutableIntStateOf(0) }

    Box(
        modifier = Modifier.fillMaxWidth().height(320.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!exists) {
            MissingFileNotice(filePath = filePath)
        } else {
            val uri = remember(filePath) { Uri.fromFile(file).toString() }
            val engine = rememberEngine()
            val modelLoader = rememberModelLoader(engine)
            val loadState = key(retryKey) { rememberModelLoadState(modelLoader, uri) }

            SceneView(
                modifier = Modifier.fillMaxSize(),
                engine = engine,
                modelLoader = modelLoader,
                cameraManipulator = rememberCameraManipulator()
            ) {
                if (loadState is ModelLoadState.Ready) {
                    ModelNode(
                        modelInstance = loadState.instance,
                        scaleToUnits = 1.0f,
                        autoAnimate = true,
                        animationLoop = true
                    )
                }
            }

            when (loadState) {
                is ModelLoadState.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text("Modell wird geladen …", style = MaterialTheme.typography.bodySmall)
                }
                is ModelLoadState.Failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "Vorschau nicht möglich",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Das Modell ist gespeichert und lässt sich exportieren, " +
                            "kann aber nicht angezeigt werden — meist liegt es an " +
                            "einem nicht unterstützten Format oder fehlenden Decodern.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { retryKey++ }) { Text("Erneut versuchen") }
                }
                is ModelLoadState.Ready -> Unit
            }
        }
    }
}

/** Hinweis, wenn die Datei fehlt (z. B. nachdem Android den Speicher geleert hat). */
@Composable
private fun MissingFileNotice(filePath: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(16.dp)
    ) {
        Text("Datei nicht mehr vorhanden", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            filePath,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Der Eintrag kann entfernt werden.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetadataSection(model: ExtractedModelEntity) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text("Metadaten", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        MetadataRow("Format", model.format.uppercase())
        MetadataRow("Größe", formatSize(model.sizeBytes))
        MetadataRow("Quelle", model.sourceUrl)
        MetadataRow("Seite", model.sourcePage)
        MetadataRow("Extraktion", model.extractionSource)
        model.vertexCount?.let { MetadataRow("Vertices", formatNumber(it)) }
        model.triangleCount?.let { MetadataRow("Triangles", formatNumber(it)) }
        model.meshCount?.let { MetadataRow("Meshes", it.toString()) }
        model.nodeCount?.let { MetadataRow("Nodes", it.toString()) }
        model.materialCount?.let { MetadataRow("Materialien", it.toString()) }
        model.textureCount?.let { MetadataRow("Texturen", it.toString()) }
        model.imageCount?.let { MetadataRow("Eingebettete Bilder", it.toString()) }
        model.animationCount?.let { MetadataRow("Animationen", it.toString()) }
        MetadataRow("Skins", if (model.hasSkins) "Ja" else "Nein")
        MetadataRow("Morph Targets", if (model.hasMorphTargets) "Ja" else "Nein")
        MetadataRow(
            "Kompression",
            when {
                model.extractionSource == "decoded" -> "entpackt (unkomprimiert)"
                model.compression == "none" -> "keine"
                else -> "${model.compression} — Original, braucht Decoder"
            }
        )
        MetadataRow("Lichter", if (model.hasLights) "Ja" else "Nein")
        MetadataRow("Kameras", if ((model.cameraCount ?: 0) > 0) "Ja" else "Nein")
        model.gltfVersion?.let { MetadataRow("glTF-Version", it) }
        model.generator?.let { MetadataRow("Generator", it) }
        model.copyright?.let { MetadataRow("Copyright", it) }
        model.extensionsUsed?.takeIf { it.isNotBlank() }?.let {
            MetadataRow("Extensions", it.replace(",", ", "))
        }
        model.generator?.let { MetadataRow("Generator", it) }
        model.copyright?.let { MetadataRow("Copyright", it) }
        model.extensionsUsed?.let { MetadataRow("Extensions", it) }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.6f)
        )
    }
}

private fun formatNumber(n: Long): String =
    "%,d".format(java.util.Locale.GERMANY, n)
