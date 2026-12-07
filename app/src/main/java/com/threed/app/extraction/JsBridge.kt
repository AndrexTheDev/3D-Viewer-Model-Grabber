package com.threed.app.extraction

import android.util.Base64
import android.webkit.JavascriptInterface
import com.threed.app.data.ModelRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ein im Browser erkanntes Modell (noch nicht gespeichert). */
data class DetectedModel(
    val url: String,
    val format: String,
    val source: String, // fetch, xhr, blob-url, network, dom-scan, scene-export
    val sizeBytes: Long? = null,
    val detectedAt: Long = System.currentTimeMillis()
)

/** Ergebnis eines Szene-Exports. */
data class SceneExportResult(
    val base64: String,
    val engine: String // threejs, babylonjs
)

/**
 * Native Seite der JS-Injektion (hooks.js / three_export.js / babylon_export.js).
 * Wird als "ThreeDBridge" in der WebView registriert.
 *
 * Alle Methoden laufen auf dem WebView-Thread — deshalb schwere Arbeit
 * (Base64-Decode, Datei-IO) in Coroutines auslagern.
 *
 * Sicherheit: Nur diese Klasse ist als JavascriptInterface exponiert,
 * keine generischen Interfaces. Die WebView lädt ausschließlich
 * https-Seiten (cleartextTraffic=false im Manifest).
 */
class JsBridge(
    private val repository: ModelRepository,
    private val scope: CoroutineScope
) {

    private val _detected = MutableStateFlow<List<DetectedModel>>(emptyList())
    val detected: StateFlow<List<DetectedModel>> = _detected.asStateFlow()

    private val _sceneExports = MutableStateFlow<List<SceneExportResult>>(emptyList())
    val sceneExports: StateFlow<List<SceneExportResult>> = _sceneExports.asStateFlow()

    private val _errors = MutableStateFlow<List<String>>(emptyList())
    val errors: StateFlow<List<String>> = _errors.asStateFlow()

    private val _savedCount = MutableStateFlow(0)
    val savedCount: StateFlow<Int> = _savedCount.asStateFlow()

    /**
     * hooks.js sendet gefangene Modell-Bytes (Base64) hierher.
     * @param url Quell-URL (kann blob: sein)
     * @param base64 Modell-Daten als Base64
     * @param mimeType Content-Type der Antwort
     * @param source fetch / xhr / blob-url
     */
    @JavascriptInterface
    fun onModelData(url: String, base64: String, mimeType: String, source: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val format = when {
                    ModelDetector.isGlb(bytes) -> "glb"
                    ModelDetector.hasModelExtension(url) -> ModelDetector.formatFromUrl(url)
                    ModelDetector.isModelMime(mimeType) -> "glb"
                    else -> "glb"
                }
                repository.saveFromBytes(
                    bytes = bytes,
                    sourceUrl = url,
                    sourcePage = currentPageUrl,
                    format = format,
                    extractionSource = source
                )
                _savedCount.value = _savedCount.value + 1
            } catch (e: Exception) {
                pushError("Speichern fehlgeschlagen: ${e.message}")
            }
        }
    }

    /**
     * Szene-Re-Export (three_export.js / babylon_export.js) — GLB als Base64.
     */
    @JavascriptInterface
    fun onSceneExported(base64: String, engine: String) {
        _sceneExports.value = _sceneExports.value + SceneExportResult(base64, engine)
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                if (!ModelDetector.isGlb(bytes)) {
                    pushError("Export ist kein gültiges GLB")
                    return@launch
                }
                repository.saveFromBytes(
                    bytes = bytes,
                    sourceUrl = "scene-export://$engine",
                    sourcePage = currentPageUrl,
                    format = "glb",
                    extractionSource = "scene-export"
                )
                _savedCount.value = _savedCount.value + 1
            } catch (e: Exception) {
                pushError("Szene-Export speichern fehlgeschlagen: ${e.message}")
            }
        }
    }

    /**
     * Ein Modell wurde erkannt (Netzwerk / DOM-Scan), aber die Bytes
     * liegen noch nicht vor — die App lädt sie per HttpURLConnection nach.
     */
    @JavascriptInterface
    fun onDetectedModel(url: String, format: String, source: String) {
        val existing = _detected.value
        if (existing.any { it.url == url }) return // Duplikat ignorieren
        _detected.value = existing + DetectedModel(url, format, source)
    }

    /**
     * Strategie E: Das Hook-Skript hat WebGL-Puffer aufgezeichnet und
     * rekonstruiert. Die App baut daraus mit dem GlbBuilder ein GLB.
     * @param payloadJson JSON mit positions/indices/uvs/colors (siehe hooks.js)
     */
    @JavascriptInterface
    fun onGeometryPayload(payloadJson: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val glb = GlbBuilder.fromHookPayload(payloadJson, currentPageUrl)
                if (glb == null) {
                    pushError("WebGL-Puffer konnten nicht in ein GLB umgewandelt werden")
                    return@launch
                }
                repository.saveFromBytes(
                    bytes = glb,
                    sourceUrl = "webgl-buffer://${currentPageUrl}",
                    sourcePage = currentPageUrl,
                    format = "glb",
                    extractionSource = "webgl-buffer"
                )
                _savedCount.value = _savedCount.value + 1
            } catch (e: Exception) {
                pushError("WebGL-Export fehlgeschlagen: ${e.message}")
            }
        }
    }

    /** Anzahl der per Szene-Export/WebGL erzeugten und gespeicherten Modelle. */
    fun resetCounters() {
        _savedCount.value = 0
    }

    @JavascriptInterface
    fun onExportError(message: String) {
        pushError(message)
    }

    // ------------------------------------------------------------------
    // Chunked-Szene-Export (für große GLBs)
    // Vermeidet eine riesige Base64-Zeichenkette im WebView-Speicher.
    // ------------------------------------------------------------------
    private class ExportJob(val engine: String, val expectedBytes: Long) {
        val output = java.io.ByteArrayOutputStream()
        @Volatile var failed = false
    }

    private val exportJobs = java.util.concurrent.ConcurrentHashMap<String, ExportJob>()

    @JavascriptInterface
    fun beginSceneExport(jobId: String, engine: String, expectedBytes: Long) {
        exportJobs[jobId] = ExportJob(engine, expectedBytes)
    }

    @JavascriptInterface
    fun appendSceneExportChunk(jobId: String, base64Chunk: String) {
        val job = exportJobs[jobId] ?: return
        try {
            job.output.write(android.util.Base64.decode(base64Chunk, android.util.Base64.DEFAULT))
        } catch (e: Exception) {
            job.failed = true
            pushError("Chunk-Transfer fehlgeschlagen: ${e.message}")
        }
        // Schutz gegen unbegrenztes Wachstum (512 MB)
        if (job.output.size() > 512L * 1024 * 1024) {
            exportJobs.remove(jobId)
            pushError("Export zu groß (>512 MB)")
        }
    }

    @JavascriptInterface
    fun finishSceneExport(jobId: String) {
        val job = exportJobs.remove(jobId) ?: return
        if (job.failed) {
            pushError("Szene-Export unvollständig")
            return
        }
        val bytes = job.output.toByteArray()
        scope.launch(Dispatchers.IO) {
            try {
                if (!ModelDetector.isGlb(bytes)) {
                    pushError("Export ist kein gültiges GLB")
                    return@launch
                }
                repository.saveFromBytes(
                    bytes = bytes,
                    sourceUrl = "scene-export://${job.engine}",
                    sourcePage = currentPageUrl,
                    format = "glb",
                    extractionSource = "scene-export"
                )
                _savedCount.value = _savedCount.value + 1
            } catch (e: Exception) {
                pushError("Szene-Export speichern fehlgeschlagen: ${e.message}")
            }
        }
    }

    /** Informationsmeldung für die UI (kein Fehler, aber wichtig). */
    private val _messages = MutableStateFlow<List<String>>(emptyList())
    val messages: StateFlow<List<String>> = _messages.asStateFlow()

    fun pushMessage(message: String) {
        _messages.value = (_messages.value + message).takeLast(5)
    }

    private fun pushError(message: String) {
        _errors.value = (_errors.value + message).takeLast(5)
    }

    /** Aktuelle Seiten-URL (wird vom WebViewClient gesetzt). */
    @Volatile
    var currentPageUrl: String = ""

    fun clearDetected() {
        _detected.value = emptyList()
    }
}
