package com.threed.app.ui.detail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import com.threed.app.data.ExportResult
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.di.AppContainer
import com.threed.app.extraction.ModelDetector
import com.threed.app.ui.library.formatSize
import com.threed.app.ui.library.localeFor
import com.threed.app.ui.i18n.languageSwitcher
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
    val t = com.threed.app.ui.i18n.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var model by remember { mutableStateOf<ExtractedModelEntity?>(null) }
    // Getrennt von `model`: `null` allein hiess vorher gleichzeitig "laedt
    // noch" und "gibt es nicht". Ohne dieses Flag zeigte der Bildschirm bei
    // einem geloeschten Eintrag fuer immer "Modell wird geladen ...".
    var lookupDone by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    // Auf Android 8/9 braucht der Download-Ordner eine Laufzeit-Berechtigung.
    // Sie stand im Manifest, wurde aber nie angefragt — der Export konnte
    // dort also nie klappen, und die Meldung sprach vom Speicherplatz.
    // Der Launcher gehoert an den Anfang: Innerhalb der scrollenden Liste
    // wuerde er bei jeder Neuzusammensetzung neu registriert.
    val exportPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val m = model ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = container.repository.export(m)
            snackbar.showSnackbar(
                if (!granted && result == ExportResult.PermissionNeeded) {
                    t.exportPermissionNeeded
                } else {
                    exportMessage(result, t)
                }
            )
        }
    }

    LaunchedEffect(modelId) {
        val state = DetailState.of(container.repository.getModel(modelId))
        when (state) {
            is DetailState.Loaded -> model = state.model
            DetailState.Missing -> model = null
            DetailState.Loading -> Unit
        }
        lookupDone = true
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(t.renameTitle) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(t.name) },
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
                                snackbar.showSnackbar(t.renamedFmt(saved))
                            }
                        } else {
                            showRenameDialog = false
                        }
                    }
                ) { Text(t.save_) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(t.cancel) }
            }
        )
    }

    // Löschen ist nicht umkehrbar → Rückfrage statt sofortigem Datenverlust
    if (showDeleteDialog) {
        val m = model
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(t.deleteQuestion) },
            text = {
                Text(
                    t.deleteBody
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
                }) { Text(t.delete) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(t.cancel) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(model?.name ?: t.model) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t.back)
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
                                    snackbar.showSnackbar(t.fileGone)
                                }
                            } else {
                                context.startActivity(
                                    Intent.createChooser(intent, t.share)
                                )
                            }
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = t.share)
                    }
                    IconButton(onClick = { renameText = model?.name ?: ""; showRenameDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = t.rename)
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = t.delete)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val m = model
        if (m == null) {
            // Ein Ladezustand, der nie endet, ist keine Anzeige: Ist die
            // Abfrage fertig und der Eintrag weg, sagt der Bildschirm das —
            // mit dem Weg zurueck statt einer Meldung ohne Handlung.
            if (lookupDone) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(t.modelMissing, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        t.modelMissingBody,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text(t.back) }
                }
            } else {
                Text(t.loadingModel, modifier = Modifier.padding(padding))
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
        ) {
            // --- 3D-Vorschau (Filament via SceneView) ---
            ModelPreview(
                filePath = m.filePath,
                format = m.format,
                // Nur abspielen, wenn es etwas abzuspielen gibt. Bei einem
                // geriggten Modell ohne Animation war "autoAnimate" eine
                // stumme Zusage — jetzt steht dort ein Hinweis.
                canPlay = AnimationSummary.canPlay(m),
                hasRiggingWithoutAnimation =
                    AnimationSummary.kindOf(m) ==
                        com.threed.app.extraction.AnimationStatus.Kind.RIGGED_POSE_ONLY
            )

            Spacer(Modifier.height(8.dp))

            // --- Aktionen ---
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Button(onClick = {
                    val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        context.checkSelfPermission(
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        exportPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        scope.launch {
                            snackbar.showSnackbar(exportMessage(container.repository.export(m), t))
                        }
                    }
                }) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(t.export)
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                OutlinedButton(onClick = {
                    val file = File(m.filePath)
                    if (!file.exists()) {
                        scope.launch { snackbar.showSnackbar(t.fileGone) }
                        return@OutlinedButton
                    }
                    val intent = container.fileStore.openIntent(file, m.format)
                    if (intent == null) {
                        scope.launch {
                            snackbar.showSnackbar(t.noAppToOpen)
                        }
                    } else {
                        context.startActivity(Intent.createChooser(intent, t.openWith))
                    }
                }) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(t.open)
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            // --- Auffaelligkeiten: Datenfehler der Quelle benennen ---
            // Sie wurden bisher berechnet und verworfen. Wer ein Modell mit
            // einem Skin ohne Gelenke vor sich hat, sieht hier jetzt warum —
            // und sucht den Fehler nicht bei der App.
            val warnings = AnimationSummary.warnings(m, animationLabels(t))
            if (warnings.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        t.warningsTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    warnings.forEach { warning ->
                        Text(
                            "• $warning",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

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
private fun ModelPreview(
    filePath: String,
    /**
     * Gespeichertes Format. Wird nur fuer den *Grund* gebraucht, wenn die
     * Vorschau scheitert: „Format kann die Vorschau nicht" ist eine andere
     * Auskunft als „Datei ist defekt" (siehe PreviewDiagnosis).
     */
    format: String = "glb",
    canPlay: Boolean = true,
    hasRiggingWithoutAnimation: Boolean = false
) {
    val t = com.threed.app.ui.i18n.strings
    // Wiedergabe umschaltbar: Bei mehreren Animationen laufen sonst alle
    // gleichzeitig (oder nur die erste), und wer die Ruhepose sehen will,
    // kann sie nicht anhalten.
    var playing by remember(filePath) { mutableStateOf(canPlay) }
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
                        autoAnimate = playing,
                        animationLoop = playing
                    )
                }
            }

            when (loadState) {
                is ModelLoadState.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text(t.loadingModelText, style = MaterialTheme.typography.bodySmall)
                }
                is ModelLoadState.Failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    // Der Grund entscheidet, was der Nutzer tun kann. Vorher
                    // stand hier fuer jeden Fall derselbe Satz.
                    val diagnosis = remember(filePath, format) {
                        PreviewDiagnosis.of(
                            format = format,
                            sizeBytes = file.length(),
                            isGlbHeader = runCatching {
                                file.inputStream().use { stream ->
                                    val head = ByteArray(12)
                                    val read = stream.read(head)
                                    read == 12 && ModelDetector.isGlb(head)
                                }
                            }.getOrDefault(false)
                        )
                    }
                    Text(
                        t.previewUnavailable,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (diagnosis.cause) {
                            PreviewDiagnosis.Cause.UNSUPPORTED_FORMAT ->
                                t.previewUnsupportedFmt(diagnosis.format)
                            PreviewDiagnosis.Cause.EXTERNAL_REFERENCES ->
                                t.previewExternalReferences
                            PreviewDiagnosis.Cause.EMPTY_FILE -> t.previewEmptyFile
                            PreviewDiagnosis.Cause.UNKNOWN -> t.previewUnavailableBody
                        },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { retryKey++ }) { Text(t.tryAgain) }
                }
                is ModelLoadState.Ready -> Unit
            }

            // Steuerung unten in der Vorschau: Wer die Ruhepose sehen will,
            // muss sie anhalten koennen. Vorher lief alles automatisch und
            // in Schleife — bei 12 Animationen unbrauchbar.
            if (loadState is ModelLoadState.Ready && (canPlay || hasRiggingWithoutAnimation)) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    if (canPlay) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { playing = !playing }
                        ) {
                            Text(if (playing) t.animationStop else t.animationPlay)
                        }
                    } else {
                        // Kein Schalter ohne Wirkung: stattdessen der Grund.
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                t.animationPoseOnlyShort,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Hinweis, wenn die Datei fehlt (z. B. nachdem Android den Speicher geleert hat). */
@Composable
private fun MissingFileNotice(filePath: String) {
    val t = com.threed.app.ui.i18n.strings
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(16.dp)
    ) {
        Text(t.fileMissing, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            filePath,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            t.fileMissingBody,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetadataSection(model: ExtractedModelEntity) {
    val t = com.threed.app.ui.i18n.strings
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(t.metadata, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        MetadataRow(t.format, model.format.uppercase())
        MetadataRow(t.size, com.threed.app.ui.library.formatSizeLocalized(model.sizeBytes))
        MetadataRow(t.source, model.sourceUrl)
        MetadataRow(t.page, model.sourcePage)
        MetadataRow(t.extraction, model.extractionSource)
        model.vertexCount?.let { MetadataRow(t.vertices, formatNumber(it)) }
        // Punktwolken und Linien vor den Dreiecken: Sie sind der Grund,
        // warum es keine Dreieckszahl gibt. Wer nur "0 Dreiecke" liest,
        // haelt die Datei fuer kaputt.
        model.pointCount?.let { MetadataRow(t.points, formatNumber(it)) }
        model.lineCount?.let { MetadataRow(t.lines, formatNumber(it)) }
        model.triangleCount?.let { MetadataRow(t.triangles, formatNumber(it)) }
        model.meshCount?.let { MetadataRow(t.meshes, it.toString()) }
        model.nodeCount?.let { MetadataRow(t.nodes, it.toString()) }
        model.materialCount?.let { MetadataRow(t.materials, it.toString()) }
        model.textureCount?.let { MetadataRow(t.textures, it.toString()) }
        model.imageCount?.let { MetadataRow(t.embeddedImages, it.toString()) }
        // Animation und Rigging: eine Aussage statt drei unverbundener Zeilen.
        // "Skins: ja" bei 0 Animationen liest sich wie "animiert", ist aber
        // eine starre Pose — deshalb die Zusammenfassung zuerst.
        if (AnimationSummary.isInteresting(model)) {
            val labels = animationLabels(t)
            MetadataRow(t.animations, AnimationSummary.headline(model, labels))
            AnimationSummary.explanation(model, labels)?.let { sentence ->
                Text(
                    sentence,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            AnimationSummary.durationText(model, localeFor(languageSwitcher.language))
                ?.let { MetadataRow(t.animationDuration, it) }
            AnimationSummary.pathText(model, labels)
                ?.let { MetadataRow(t.animationPaths, it) }
            if (model.animationChannelCount > 0) {
                MetadataRow(t.animationChannels, model.animationChannelCount.toString())
            }
            if (model.hasSkins) {
                // Zahl der Skins, wenn es mehr als einer ist: Mehrere
                // Skelette in einem Modell sind eine eigene Aussage.
                val skinsText = when {
                    (model.skinCount ?: 0) > 1 -> model.skinCount.toString()
                    model.jointCount > 0 -> model.jointCount.toString()
                    else -> t.yes
                }
                MetadataRow(t.skins, skinsText)
            }
            if (model.hasMorphTargets) {
                MetadataRow(
                    t.morphTargets,
                    if (model.morphTargetCount > 0) model.morphTargetCount.toString() else t.yes
                )
            }
        }
        MetadataRow(
            t.compression,
            when {
                model.extractionSource == "decoded" -> t.compressionUnpacked
                model.compression == "none" -> t.compressionNone
                else -> t.compressionOriginalFmt(model.compression)
            }
        )
        MetadataRow(t.lights, if (model.hasLights) t.yes else t.no)
        // Zahl statt "ja": Ein Modell mit vier festgelegten Ansichten ist
        // nicht dasselbe wie eines mit einer.
        MetadataRow(
            t.cameras,
            when {
                (model.cameraCount ?: 0) > 1 -> model.cameraCount.toString()
                (model.cameraCount ?: 0) == 1 -> t.yes
                else -> t.no
            }
        )
        model.gltfVersion?.let { MetadataRow(t.gltfVersion, it) }
        model.generator?.let { MetadataRow(t.generator, it) }
        model.copyright?.let { MetadataRow(t.copyright, it) }
        // Kapitel 150: eigener Text. Vorher stand hier `t.metadata` — dieselbe
        // Zeichenkette wie die Ueberschrift dieses Abschnitts. Auf dem Schirm
        // hiess es dann oben "Metadaten" und in der Liste "Metadaten  Ja".
        if (model.hasExtras) MetadataRow(t.extrasBlock, t.yes)
        model.extensionsUsed?.takeIf { it.isNotBlank() }?.let {
            MetadataRow(t.extensions, it.replace(",", ", "))
        }
        // Getrennt und hervorgehoben: Eine erforderliche Erweiterung, die
        // der Betrachter nicht kennt, macht das Modell unoeffnbar. Wer nur
        // eine gemeinsame Liste sieht, kann das nicht wissen.
        model.extensionsRequired?.takeIf { it.isNotBlank() }?.let {
            MetadataRow(t.extensionsRequired, it.replace(",", ", "))
        }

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

/** Tausendertrennung passend zur App-Sprache (1.234 vs 1,234). */
@Composable
private fun formatNumber(n: Long): String {
    val locale = if (com.threed.app.ui.i18n.LocalLanguage.current == com.threed.app.ui.i18n.Language.GERMAN) {
        java.util.Locale.GERMANY
    } else {
        java.util.Locale.US
    }
    return "%,d".format(locale, n)
}

/**
 * Verbindet die Sprachtexte mit [AnimationSummary.Labels].
 *
 * Die Zusammenfassung kennt keine Sprachressourcen — sie bekommt die Texte
 * hereingereicht, damit sie ohne Compose-Umgebung testbar bleibt.
 */
private fun animationLabels(t: com.threed.app.ui.i18n.Strings): AnimationSummary.Labels =
    object : AnimationSummary.Labels {
        override fun animations(count: Int) = t.animationCountFmt(count)
        override val rigging = t.animationRigging
        override val riggedPoseOnly = t.animationRiggedPoseOnly
        override val blendshapesOnly = t.animationBlendshapesOnly
        override val static = t.animationStatic
        override val poseOnly = t.animationPoseOnly
        override fun poseOnlyWithJoints(joints: Int) = t.animationPoseOnlyJointsFmt(joints)
        override fun blendshapesCount(count: Int) = t.animationBlendshapesCountFmt(count)
        override val pathTranslation = t.animationPathTranslation
        override val pathRotation = t.animationPathRotation
        override val pathScale = t.animationPathScale
        override val pathWeights = t.animationPathWeights
        override val warnFixedMatrix = t.warnFixedMatrix
        override val warnEmptyChannels = t.warnEmptyChannels
        override fun warnEmptyChannelsCount(count: Int) = t.warnEmptyChannelsCount(count)
        override val warnMissingTargetNode = t.warnMissingTargetNode
        override fun warnMissingTargetNodeCount(count: Int) =
            t.warnMissingTargetNodeCount(count)
        override val warnSkinNoJoints = t.warnSkinNoJoints
        override val warnSkinMissingJoint = t.warnSkinMissingJoint
        override val warnSkinNoBindPose = t.warnSkinNoBindPose
    }

/**
 * Text zu einem Exportergebnis.
 *
 * Jeder Fall bekommt seinen eigenen Satz. Vorher lautete jede Fehlermeldung
 * "pruef den freien Speicherplatz" — auch dann, wenn die Datei fehlte oder
 * (auf Android 8/9) die Berechtigung nicht erteilt war. Der Nutzer konnte
 * daraus nichts ableiten.
 */
private fun exportMessage(
    result: ExportResult,
    t: com.threed.app.ui.i18n.Strings
): String = when (result) {
    is ExportResult.Done -> t.exportedOk
    ExportResult.SourceMissing -> t.exportSourceMissing
    ExportResult.PermissionNeeded -> t.exportPermissionNeeded
    ExportResult.NoSpace -> t.exportNoSpace
    is ExportResult.Rejected -> t.exportRejected
}
