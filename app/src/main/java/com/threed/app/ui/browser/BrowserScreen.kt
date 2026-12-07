package com.threed.app.ui.browser

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.threed.app.di.AppContainer
import com.threed.app.extraction.DetectedModel
import com.threed.app.extraction.ExtractorWebViewClient
import com.threed.app.extraction.JsBridge
import com.threed.app.extraction.LoginBrowser
import com.threed.app.extraction.LoginDomains
import com.threed.app.extraction.WebViewSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext

/**
 * Screen 1: Browser.
 * - URL-Leiste oben, WebView darunter (füllt den Screen).
 * - FAB "Extrahieren" löst den Szene-Re-Export aus (Strategie A).
 * - Erkannt-Panel (Bottom Sheet) listet alle Funde mit Quelle/Format
 *   und "Speichern"-Button (Strategien B/C/D).
 */
/**
 * Registriert die JS-Brücke. Alle exponierten Methoden in [JsBridge] tragen
 * @JavascriptInterface; Lint kann die Annotation bei Kotlin-Klassen in dieser
 * Konstellation nicht auflösen ("methods ... (T)"), daher die Unterdrückung.
 */
@SuppressLint("JavascriptInterface")
private fun attachJsBridge(view: WebView, jsBridge: JsBridge) {
    view.addJavascriptInterface(jsBridge, "ThreeDBridge")
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val bridge = remember {
        JsBridge(container.repository, CoroutineScope(Dispatchers.Main), context.applicationContext)
    }
    val detected by bridge.detected.collectAsState()
    val savedCount by bridge.savedCount.collectAsState()
    val errors by bridge.errors.collectAsState()
    val messages by bridge.messages.collectAsState()

    var urlText by remember { mutableStateOf("https://threejs.org/examples/webgl_loader_gltf.html") }
    var showSheet by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var savedBefore by remember { mutableStateOf(0) }

    val webViewClient = remember {
        ExtractorWebViewClient(context, bridge, container.settings)
    }

    val webView = remember {
        WebView(context).apply {
            // Zentrale, login-taugliche Konfiguration (User-Agent ohne "wv",
            // Drittanbieter-Cookies, Multi-Window, Mixed-Content, Storage).
            WebViewSetup.configure(context, this)
            this.webViewClient = webViewClient
            loadUrl(urlText)
        }
    }

    // Cookies beim Verlassen der App dauerhaft sichern (Login bleibt erhalten).
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            WebViewSetup.persistCookies()
        }
    }

    // Die Brücke erst nach der Konstruktion registrieren (explizite Typen).
    LaunchedEffect(webView, bridge) {
        attachJsBridge(webView, bridge)
    }

    // Login-Popups (target=_blank): im WebView öffnen, statt zu verwerfen.
    // Ohne diese Fensterverwaltung bleiben "Mit Google anmelden"-Popups leer.
    webView.webChromeClient = remember {
        object : android.webkit.WebChromeClient() {
            override fun onCreateWindow(
                view: android.webkit.WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                // Ein temporäres Fenster fängt das Popup-Ziel ab und lädt es
                // im Hauptfenster — das erhält Sitzung und Cookies.
                val popup = android.webkit.WebView(view.context)
                popup.webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: android.webkit.WebView,
                        request: android.webkit.WebResourceRequest
                    ): Boolean {
                        val target = request.url.toString()
                        if (LoginDomains.requiresRealBrowser(target)) {
                            LoginBrowser.open(view.context, target)
                        } else {
                            view.loadUrl(target)
                        }
                        popup.destroy()
                        return true
                    }
                }
                val transport = resultMsg.obj as android.webkit.WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ThreeD — Browser") },
                actions = {
                    IconButton(onClick = { webView.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Neu laden")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    isExtracting = true
                    webViewClient.exportCurrentScene(webView) {
                        isExtracting = false
                    }
                },
                icon = {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null)
                    }
                },
                text = { Text(if (isExtracting) "Extrahiere …" else "Extrahieren") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // URL-Leiste
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text("URL eines 3D-Viewers") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { webView.loadUrl(urlText) }) {
                    Text("Los")
                }
            }

            // WebView
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )

                // Badge: Anzahl erkannter Modelle
                if (detected.isNotEmpty()) {
                    AssistChip(
                        onClick = { showSheet = true },
                        label = { Text("${detected.size} Modell(e) erkannt") },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    // Erkannt-Panel
    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Erkannte Modelle", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${detected.size} Fund(e) auf dieser Seite",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (detected.isNotEmpty()) {
                    TextButton(
                        enabled = !isSaving,
                        onClick = {
                            isSaving = true
                            scope.launch(Dispatchers.IO) {
                                var ok = 0
                                detected.forEach { model ->
                                    try {
                                        container.repository.downloadFromUrl(
                                            url = model.url,
                                            sourcePage = bridge.currentPageUrl,
                                            extractionSource = model.source
                                        )
                                        ok++
                                    } catch (_: Exception) { /* einzeln weiter */ }
                                }
                                withContext(Dispatchers.Main) {
                                    snackbar.showSnackbar("$ok von ${detected.size} gespeichert")
                                    isSaving = false
                                }
                            }
                        }
                    ) {
                        Text("Alle speichern")
                    }
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(detected) { model ->
                    DetectedModelRow(
                        model = model,
                        isSaving = isSaving,
                        onSave = {
                            isSaving = true
                            scope.launch {
                                try {
                                    saveDetectedModel(
                                        model = model,
                                        container = container,
                                        webView = webView,
                                        webViewClient = webViewClient,
                                        onMessage = { msg -> withContext(Dispatchers.Main) { snackbar.showSnackbar(msg) } }
                                    )
                                } catch (e: Exception) {
                                    snackbar.showSnackbar("Fehler: ${e.message}")
                                } finally {
                                    isSaving = false
                                }
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // Rueckmeldung: hat der Szene-Export etwas gespeichert?
    LaunchedEffect(savedCount) {
        if (savedCount > savedBefore) {
            savedBefore = savedCount
            snackbar.showSnackbar("Modell extrahiert und in der Bibliothek gespeichert ✓")
            captureThumbnail(webView, container, scope)
        } else if (savedCount < savedBefore) {
            savedBefore = savedCount
        }
    }

    // Hinweis-Snackbar (z. B. "keine Szene gefunden")
    messages.lastOrNull()?.let { message ->
        LaunchedEffect(message) {
            snackbar.showSnackbar(message)
        }
    }

    // Fehler-Snackbar
    errors.lastOrNull()?.let { error ->
        LaunchedEffect(error) {
            snackbar.showSnackbar(error)
        }
    }
}

/**
 * Nimmt einen stillen Screenshot des aktuell dargestellten Viewers auf und
 * legt ihn als Vorschaubild zum zuletzt gespeicherten Modell ab.
 * Schlägt das fehl (z. B. keine Zeichenfläche), bleibt das Modell ohne Bild.
 */
@SuppressLint("WrongThread")
private fun captureThumbnail(
    webView: WebView,
    container: AppContainer,
    scope: kotlinx.coroutines.CoroutineScope
) {
    val modelId = container.repository.lastSavedModelId ?: return
    try {
        // Skalierter Screenshot (Breite max. 512 px) für kleine Dateien
        val contentWidth = webView.width.takeIf { it > 0 } ?: 1080
        val targetWidth = minOf(contentWidth, 512)
        val ratio = targetWidth.toFloat() / contentWidth
        val targetHeight = (webView.height * ratio).toInt().coerceAtLeast(1)
        val bitmap = android.graphics.Bitmap.createBitmap(
            targetWidth,
            targetHeight,
            android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(ratio, ratio)
        webView.draw(canvas)

        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, out)
        bitmap.recycle()

        scope.launch(Dispatchers.IO) {
            try {
                container.repository.setThumbnail(modelId, out.toByteArray())
            } catch (_: Exception) {
                // Vorschaubild ist optional
            }
        }
    } catch (_: Exception) {
        // Kein Screenshot möglich (z. B. Oberfläche gerade nicht sichtbar)
    }
}

@Composable
private fun DetectedModelRow(model: DetectedModel, isSaving: Boolean, onSave: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(model.url.substringAfterLast('/').take(40))
            Text(
                "Format: ${model.format} · Quelle: ${model.source}",
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
            )
        }
        if (isSaving) {
            androidx.compose.material3.CircularProgressIndicator()
        } else {
            IconButton(onClick = onSave) {
                Icon(Icons.Filled.Download, contentDescription = "Speichern")
            }
        }
    }
}

/**
 * Lädt ein erkanntes Modell, prüft auf Kompression und entpackt es bei
 * Bedarf im WebView (Three.js + Draco/meshopt/KTX2).
 *
 * Ablauf:
 *   1. Download über die WebView-Cookies (Strategie B/C).
 *   2. GLB-Metadaten lesen (GlbParser) → Kompression erkannt?
 *   3. Wenn komprimiert und Entpacken aktiviert: Originaldatei in die
 *      Bibliothek übernehmen (bleibt erhalten), dann im WebView
 *      entpacken und als zusätzliche, unkomprimierte Datei speichern.
 *   4. Rückmeldung an den Nutzer.
 *
 * Scheitert das Entpacken, bleibt das Original nutzbar — es wird nur
 * ein Hinweis angezeigt. Verantwortung für die Nutzung liegt beim Nutzer.
 */
private suspend fun saveDetectedModel(
    model: DetectedModel,
    container: AppContainer,
    webView: WebView,
    webViewClient: ExtractorWebViewClient,
    onMessage: suspend (String) -> Unit
) {
    val saved = container.repository.downloadFromUrl(
        url = model.url,
        sourcePage = "",
        extractionSource = model.source
    )

    // Analyse: ist das gespeicherte Modell komprimiert?
    val analysis = try {
        val file = java.io.File(saved.filePath)
        val bytes = file.readBytes()
        val stats = com.threed.app.extraction.GlbParser.parse(bytes)
        com.threed.app.extraction.CompressedModelReader.analyze(
            stats.extensionsUsed ?: emptyList(),
            stats.extensionsRequired ?: emptyList()
        )
    } catch (_: Exception) {
        null
    }

    if (analysis == null || !analysis.needsDecoding) {
        onMessage("Modell gespeichert ✓")
        return
    }

    if (!container.settings.current.decodeCompressed) {
        onMessage(
            "Gespeichert (${analysis.summary}). Entpacken ist deaktiviert — " +
                "die Datei braucht einen Decoder zum Anzeigen."
        )
        return
    }

    onMessage("Gespeichert ✓ — ${analysis.summary}, wird entpackt …")

    // Entpacken im WebView: Datei als Base64 übergeben, Ergebnis kommt
    // gechunkt über die Brücke zurück und wird als zweites Modell abgelegt.
    try {
        val bytes = java.io.File(saved.filePath).readBytes()
        val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        val jobId = "decode-${System.currentTimeMillis()}"
        val started = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
            webView.post {
                webViewClient.decodeCompressedGlb(
                    view = webView,
                    base64Glb = base64,
                    jobId = jobId,
                    name = saved.name
                ) { ok -> cont.resume(ok) }
            }
        }
        if (!started) {
            onMessage(
                "Original gespeichert, Entpacken nicht möglich " +
                    "(Three.js-Helfer auf dieser Seite nicht verfügbar)."
            )
        }
    } catch (e: Exception) {
        onMessage("Original gespeichert, Entpacken fehlgeschlagen: ${e.message}")
    }
}
