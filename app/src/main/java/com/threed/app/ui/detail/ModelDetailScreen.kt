package com.threed.app.ui.detail

import android.content.Intent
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
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.di.AppContainer
import com.threed.app.ui.library.formatSize
import io.github.sceneview.SceneView
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberModelInstance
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

    LaunchedEffect(modelId) {
        model = container.repository.getModel(modelId)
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
                        model?.let {
                            scope.launch {
                                container.repository.delete(it)
                                onBack()
                            }
                        }
                    }) {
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
                            if (uri != null) "Als GLB exportiert ✓" else "Export fehlgeschlagen"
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
                    container.fileStore.openIntent(file)?.let { intent ->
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
        }
    }
}

/**
 * 3D-Vorschau mit SceneView (Filament).
 * Lädt das GLB aus dem internen Speicher, Orbit-Kamera + Auto-Rotation.
 * Hinweis: rememberModelInstance erwartet einen Modell-Pfad; für Dateien
 * aus dem internen Speicher ggf. auf eine file://-URI umstellen.
 */
@Composable
private fun ModelPreview(filePath: String) {
    SceneView(
        modifier = Modifier.fillMaxWidth().height(320.dp)
    ) {
        // modelLoader wird vom SceneView-Scope bereitgestellt
        val instance = rememberModelInstance(modelLoader, filePath)
        instance?.let {
            ModelNode(
                modelInstance = it,
                scaleToUnits = 1.0f,
                autoAnimate = true,
                animationLoop = true
            )
        }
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
