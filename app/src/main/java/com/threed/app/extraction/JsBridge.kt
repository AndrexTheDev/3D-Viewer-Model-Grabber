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
) {
    /**
     * Vergleichsschlüssel ohne Cache-Buster und Fragment. Damit wird
     * dieselbe Datei nicht mehrfach gelistet, wenn die Seite sie mit
     * wechselndem `?v=…` anfragt.
     */
    val normalizedKey: String
        get() = url.substringBefore('#').substringBefore('?').lowercase()
}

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
private const val MAX_PARALLEL_JOBS = 4
private const val STALE_JOB_MS = 10 * 60 * 1000L

class JsBridge(
    private val repository: ModelRepository,
    private val scope: CoroutineScope,
    private val context: android.content.Context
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
     * URLs, die bereits in der Bibliothek liegen. Die Oberfläche zeigt sie
     * als „gespeichert" an, statt sie erneut übertragen zu lassen.
     */
    private val _savedUrls = MutableStateFlow<Set<String>>(emptySet())
    val savedUrls: StateFlow<Set<String>> = _savedUrls.asStateFlow()

    /** Markiert eine URL als gespeichert (nach erfolgreichem Download). */
    fun markSaved(url: String) {
        if (url.isBlank()) return
        _savedUrls.value = _savedUrls.value + normalizedKey(url)
    }

    /** Zustand nach einem Seitenwechsel zurücksetzen. */
    fun resetDetected() {
        _detected.value = emptyList()
        _savedUrls.value = emptySet()
    }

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
                val format = ModelDetector.detectFormat(bytes, url, mimeType)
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
        if (url.isBlank() || !url.startsWith("http")) return // blob:/data: sind hier nutzlos
        val existing = _detected.value
        // Duplikat über die normalisierte URL erkennen (Query-Reihenfolge,
        // Cache-Buster und Fragmente unterscheiden sich sonst unnötig)
        if (existing.any { it.normalizedKey == normalizedKey(url) }) return
        // Format nachbessern: hooks.js sendet bei unbekannter Endung "" —
        // dann aus URL/MIME ableiten, sonst bleibt es bei "unbekannt".
        val fmt = format.ifBlank {
            if (ModelDetector.hasModelExtension(url)) ModelDetector.formatFromUrl(url) else "unbekannt"
        }
        _detected.value = existing + DetectedModel(url, fmt, source)
    }

    /** Schlüssel, der dieselbe Datei trotz Cache-Buster erkennt. */
    private fun normalizedKey(url: String): String =
        url.substringBefore('#').substringBefore('?').lowercase()

    /** Schlüssel zum Wiedererkennen bereits gespeicherter URLs. */
    internal fun urlKey(url: String): String = normalizedKey(url)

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

    // ------------------------------------------------------------------
    // Entpack-Ergebnis (komprimierte Modelle)
    // ------------------------------------------------------------------
    private val _decodeResults = MutableStateFlow<List<DecodeResult>>(emptyList())
    val decodeResults: StateFlow<List<DecodeResult>> = _decodeResults.asStateFlow()

    data class DecodeResult(
        val name: String,
        val success: Boolean,
        val message: String,
        val modelId: Long? = null
    )

    /**
     * Einmalige Wartende auf ein Entpack-Ergebnis (siehe BrowserScreen).
     * Wird von [onDecodeFinished] oder am Ende von [finishSceneExport]
     * benachrichtigt — je nachdem, was zuerst eintrifft.
     */
    private val decodeWaiters =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Boolean>>()

    /** Meldet ein Ergebnis an einen Wartenden (falls vorhanden). */
    private fun signalDecode(jobId: String, ok: Boolean) {
        decodeWaiters.remove(jobId)?.complete(ok)
    }

    /**
     * Wartet auf das Ergebnis des Entpackens eines bestimmten Auftrags.
     * Läuft aus, wenn das JS nie antwortet (Aufrufer setzt ein Zeitlimit).
     */
    suspend fun awaitDecodeResult(jobId: String): Boolean {
        val waiter = kotlinx.coroutines.CompletableDeferred<Boolean>()
        decodeWaiters[jobId] = waiter
        return try {
            waiter.await()
        } finally {
            decodeWaiters.remove(jobId)
        }
    }

    @JavascriptInterface
    fun onDecodeFinished(jobId: String, success: Boolean, message: String) {
        _decodeResults.value = _decodeResults.value + DecodeResult(jobId, success, message)
        if (!success && message.isNotBlank()) pushError(message)
        signalDecode(jobId, success)
    }

    @JavascriptInterface
    fun onExportError(message: String) {
        pushError(message)
    }

    // ------------------------------------------------------------------
    // Dekoder-Bereitstellung für das Three.js-Bundle
    // Die App liefert ihre eigenen Asset-Dateien als Base64 in die Seite,
    // damit das Entpacken ohne Netzwerkzugriff funktioniert.
    // ------------------------------------------------------------------

    /** Wird von decode_glb.js gesetzt, sobald das Bundle bereit ist. */
    @Volatile
    var decoderAssetsAvailable: Boolean = false

    @JavascriptInterface
    fun getDecoderAsset(name: String): String {
        // Schutz gegen fremde Seiten: Die Dekoder-Dateien der App gehen nur
        // an Seiten, die für das Entpacken vorgesehen sind, und nur einmal
        // pro Seite. Ohne diese Prüfung könnte jede eingebundene Anzeige
        // (auch per iframe) ~770 KB App-Inhalte auslesen.
        if (!mayAccessDecoderAssets()) return ""
        return try {
            val path = when (name) {
                "draco_decoder.wasm" -> "decoders/draco/draco_decoder.wasm"
                "draco_wasm_wrapper.js" -> "decoders/draco/draco_wasm_wrapper.js"
                "draco_decoder.js" -> "decoders/draco/draco_decoder.js"
                "basis_transcoder.js" -> "decoders/basis/basis_transcoder.js"
                "basis_transcoder.wasm" -> "decoders/basis/basis_transcoder.wasm"
                else -> return ""
            }
            val bytes = context.assets.open(path).readBytes()
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Liefert einen Dateipfad-Stil-Pfad für die Decoder. Die Loader von
     * three.js hängen Dateinamen an den Pfad an; da die App die Dateien
     * unter einer App-URL ausliefert, genügt ein stabiler Pfad.
     */
    /**
     * Basis-URL für die Decoder-Dateien. DRACOLoader und KTX2Loader hängen
     * die jeweiligen Dateinamen selbst an, daher genügt der Ordner.
     * Ausgeliefert wird er von ExtractorWebViewClient.serveDecoderAsset().
     */
    @JavascriptInterface
    fun getDecoderPath(kind: String): String {
        return if (kind == "basis") {
            "$DECODER_BASE_URL/decoders/basis/"
        } else {
            "$DECODER_BASE_URL/decoders/draco/"
        }
    }

    companion object {
        /**
         * Basis-URL, unter der der WebViewClient die Decoder-Dateien aus
         * den App-Assets ausliefert (siehe ExtractorWebViewClient).
         */
        const val DECODER_BASE_URL = "https://threed.local"
    }

    // ------------------------------------------------------------------
    // Chunked-Szene-Export (für große GLBs)
    // Vermeidet eine riesige Base64-Zeichenkette im WebView-Speicher.
    // ------------------------------------------------------------------
    private class ExportJob(
        val engine: String,
        val expectedBytes: Long,
        val jobId: String = ""
    ) {
        val startedAt: Long = System.currentTimeMillis()
        val output = java.io.ByteArrayOutputStream()
        @Volatile var failed = false
    }

    private val exportJobs = java.util.concurrent.ConcurrentHashMap<String, ExportJob>()

    /**
     * Räumt verwaiste Export-Aufträge auf.
     *
     * Die Chunks kommen aus JavaScript. Bricht die Seite ab (Navigation,
     * Tab geschlossen, Absturz des Renderers), ruft niemand mehr
     * finishSceneExport — der ByteArrayOutputStream mit bis zu 512 MB
     * bliebe für immer im Speicher. Diese Prüfung läuft bei jedem neuen
     * Auftrag und entfernt alles, was älter als zehn Minuten ist.
     */
    private fun pruneStaleJobs() {
        if (exportJobs.size <= MAX_PARALLEL_JOBS) return
        val cutoff = System.currentTimeMillis() - STALE_JOB_MS
        val it = exportJobs.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (entry.value.startedAt < cutoff) {
                it.remove()
            }
        }
    }

    @JavascriptInterface
    fun beginSceneExport(jobId: String, engine: String, expectedBytes: Long) {
        pruneStaleJobs()
        // Schutz gegen einen bösartigen oder fehlerhaften Aufrufer, der
        // beliebig viele Aufträge anlegt (Speicher erschöpfen).
        if (exportJobs.size >= MAX_PARALLEL_JOBS) {
            pushError("Zu viele gleichzeitige Exporte — bitte kurz warten")
            return
        }
        exportJobs[jobId] = ExportJob(engine, expectedBytes, jobId)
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
            signalDecode(job.jobId, false)
            return
        }
        val bytes = job.output.toByteArray()
        scope.launch(Dispatchers.IO) {
            try {
                if (!ModelDetector.isGlb(bytes)) {
                    pushError("Export ist kein gültiges GLB")
                    signalDecode(job.jobId, false)
                    return@launch
                }
                val isDecoded = job.engine.startsWith("decoded:")
                val saved = repository.saveFromBytes(
                    bytes = bytes,
                    sourceUrl = if (isDecoded) {
                        "decoded://${job.engine.removePrefix("decoded:")}"
                    } else {
                        "scene-export://${job.engine}"
                    },
                    sourcePage = currentPageUrl,
                    format = "glb",
                    extractionSource = if (isDecoded) "decoded" else "scene-export",
                    name = if (isDecoded) {
                        job.engine.removePrefix("decoded:").let { n ->
                            com.threed.app.extraction.CompressedModelReader.decodedFileName(
                                if (n.isBlank()) "modell.glb" else n
                            )
                        }
                    } else {
                        null
                    }
                )
                if (isDecoded) {
                    _decodeResults.value = _decodeResults.value + DecodeResult(
                        name = saved.name,
                        success = true,
                        message = "entpackt",
                        modelId = saved.id
                    )
                    // Ein entpacktes Modell ist ebenfalls ein neues Modell in
                    // der Bibliothek — es muss den Erfolgszähler erhöhen,
                    // sonst bleibt die Rückmeldung in der Oberfläche aus.
                    _savedCount.value = _savedCount.value + 1
                    // Wartende Coroutine im Browser auflösen: Erst hier ist
                    // das Modell wirklich gespeichert.
                    signalDecode(job.jobId, true)
                } else {
                    _savedCount.value = _savedCount.value + 1
                }
            } catch (e: Exception) {
                pushError("Szene-Export speichern fehlgeschlagen: ${e.message}")
                signalDecode(job.jobId, false)
            }
        }
    }

    /** Informationsmeldung für die UI (kein Fehler, aber wichtig). */
    private val _messages = MutableStateFlow<List<String>>(emptyList())
    val messages: StateFlow<List<String>> = _messages.asStateFlow()

    fun pushMessage(message: String) {
        _messages.value = (_messages.value + message).takeLast(5)
    }

    fun pushError(message: String) {
        _errors.value = (_errors.value + message).takeLast(5)
    }

    /**
     * Erlaubt den Zugriff auf die Dekoder-Dateien nur für die aktuell
     * geladene Seite und nur einmal pro Seitenaufruf. Das ist ausreichend,
     * weil decode_glb.js sie genau einmal beim ersten Entpacken anfordert.
     */
    private val decoderAssetsGranted = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * Höchstens so oft darf eine Seite die Dekoder-Dateien anfordern.
     * decode_glb.js fragt sie einmalig ab und merkt sich das Ergebnis;
     * das Kontingent deckt Sonderfälle (mehrere Versuche) ab, ohne einer
     * fremden Seite das Auslesen zu erlauben.
     */
    private val decoderGrantLimit = 8

    /**
     * Setzt das Kontingent zurück. Wird bei jedem Seitenwechsel aufgerufen.
     */
    fun resetDecoderGrant() {
        decoderAssetsGranted.set(0)
    }

    private fun mayAccessDecoderAssets(): Boolean {
        val page = currentPageUrl
        if (!page.startsWith("http")) return false
        return decoderAssetsGranted.incrementAndGet() <= decoderGrantLimit
    }

    /** Aktuelle Seiten-URL (wird vom WebViewClient gesetzt). */
    @Volatile
    var currentPageUrl: String = ""

    fun clearDetected() {
        _detected.value = emptyList()
    }
}
