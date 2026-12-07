package com.threed.app.extraction

import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/**
 * Das Herzstück der Extraktion. Kombiniert vier Strategien:
 *
 *  B) Netzwerk-Interception — shouldInterceptRequest erkennt Modell-URLs
 *     und meldet sie an die JsBridge (Nachladen per HttpURLConnection).
 *  C) JS-Hooking — hooks.js wird in die Main-Frame-HTML injiziert,
 *     BEVOR die Seitenskripte laufen (fetch/XHR/blob-Abfang).
 *  D) DOM-Scanning — hooks.js scannt nach Modell-Referenzen.
 *  A) Szene-Re-Export — three_export.js / babylon_export.js werden
 *     geladen; der Export wird per evaluateJavascript ausgelöst.
 *
 * Hinweis: shouldInterceptRequest läuft auf einem Hintergrund-Thread —
 * hier kein UI-Zugriff, nur Erkennung + Queue.
 */
class ExtractorWebViewClient(
    context: Context,
    private val bridge: JsBridge,
    private val settings: com.threed.app.data.ExtractionSettings
) : WebViewClient() {

    private val appContext: Context = context.applicationContext

    /**
     * Wird bei jedem Seitenwechsel aufgerufen (geladene URL + ob ein
     * Zurück möglich ist). Die Oberfläche spiegelt damit die Adressleiste.
     */
    var onPageChanged: ((url: String, canGoBack: Boolean) -> Unit)? = null

    // Assets werden pro Klasse nur EINMAL von der Platte gelesen.
    // Vorher las jede Instanz (pro Seitenaufruf) u. a. das 900-KB-Bundle
    // neu — auf einem Gerät spürbar verzögert.
    private val hooksJs: String get() = assetCache.getOrPut("js/hooks.js") { readAsset("js/hooks.js") }
    private val threeExportJs: String get() =
        assetCache.getOrPut("js/three_export.js") { readAsset("js/three_export.js") }
    private val babylonExportJs: String get() =
        assetCache.getOrPut("js/babylon_export.js") { readAsset("js/babylon_export.js") }
    private val decodeGlbJs: String get() =
        assetCache.getOrPut("js/decode_glb.js") { readAsset("js/decode_glb.js") }
    private val threeBundleJs: String get() =
        assetCache.getOrPut("js/vendor/three_bundle.js") { readAsset("js/vendor/three_bundle.js") }

    companion object {
        /** Gemeinsamer Asset-Cache über alle Instanzen (JS-Dateien, ~1,4 MB). */
        private val assetCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    }

    private fun readAsset(path: String): String {
        return try {
            appContext.assets.open(path).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val url = request.url.toString()

        // --- Decoder-Dateien für das Three.js-Bundle ausliefern ---
        // Die Seite fordert sie unter https://threed.local/decoders/... an.
        // So funktioniert das Entpacken ohne Netzwerk und ohne CORS-Probleme.
        if (url.startsWith(JsBridge.DECODER_BASE_URL)) {
            serveDecoderAsset(url)?.let { return it }
        }

        val config = settings.current

        // --- Strategie B: Modell-URL im Netzwerkverkehr erkennen ---
        if (config.networkIntercept && ModelDetector.isModelUrl(url)) {
            bridge.onDetectedModel(
                url = url,
                format = ModelDetector.formatFromUrl(url),
                source = "network"
            )
        }

        // --- Strategie C: Main-Frame-HTML abfangen + hooks.js injizieren ---
        // Das Hook-Script läuft dadurch VOR jedem Seitenskript.
        if (request.isForMainFrame && request.url.scheme in listOf("http", "https")) {
            // Injektion nur, wenn mindestens eine JS-Strategie aktiv ist
            if (!config.jsHook && !config.domScan && !config.webGlBuffers) return null
            val html = fetchHtml(url, request.requestHeaders) ?: return null
            val injected = injectHooks(
                html,
                jsHook = config.jsHook,
                domScan = config.domScan,
                webGl = config.webGlBuffers
            )
            return WebResourceResponse(
                "text/html",
                "UTF-8",
                ByteArrayInputStream(injected.toByteArray(Charsets.UTF_8))
            )
        }

        return null // null = WebView lädt normal weiter
    }

    /**
     * Lädt die HTML selbst nach (mit den Request-Headern der WebView),
     * damit wir sie vor der Auslieferung an die WebView modifizieren können.
     */
    private fun fetchHtml(url: String, headers: Map<String, String>): String? {
        return try {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            headers.forEach { (k, v) ->
                if (!k.equals("Host", ignoreCase = true)) connection.setRequestProperty(k, v)
            }
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null // Bei Fehler: WebView lädt selbst (Fallback)
        }
    }

    private fun injectHooks(
        html: String,
        jsHook: Boolean,
        domScan: Boolean,
        webGl: Boolean
    ): String {
        // Konfiguration an das Hook-Skript übergeben (vor dem Skript gesetzt)
        val configScript = "<script>window.__THREED_CONFIG__=" +
            "{jsHook:$jsHook,domScan:$domScan,webGlBuffers:$webGl};</script>\n"
        val scriptTag = "$configScript<script>\n$hooksJs\n</script>"
        return when {
            html.contains("<head>", ignoreCase = true) ->
                html.replaceFirst("<head>", "<head>\n$scriptTag")
            html.contains("<html", ignoreCase = true) ->
                html.replaceFirst("<html", "<html>\n$scriptTag")
            else -> scriptTag + html
        }
    }

    /**
     * Liefert eine Decoder-Datei aus den App-Assets als HTTP-Antwort.
     * Pfade: /decoders/draco/... und /decoders/basis/...
     */
    private fun serveDecoderAsset(url: String): WebResourceResponse? {
        val path = url.removePrefix(JsBridge.DECODER_BASE_URL).trimStart('/').substringBefore('?')
        // Nur erlaubte Dateinamen ausliefern (kein Pfad-Ausbruch)
        val file = path.substringAfterLast('/')
        val allowedDraco = setOf(
            "draco_decoder.js", "draco_decoder.wasm", "draco_wasm_wrapper.js"
        )
        val allowedBasis = setOf("basis_transcoder.js", "basis_transcoder.wasm")
        val assetPath = when {
            path.contains("/draco/") && allowedDraco.contains(file) -> "decoders/draco/$file"
            path.contains("/basis/") && allowedBasis.contains(file) -> "decoders/basis/$file"
            else -> return null
        }
        return try {
            val stream = appContext.assets.open(assetPath)
            val mime = when {
                assetPath.endsWith(".js") -> "application/javascript"
                assetPath.endsWith(".wasm") -> "application/wasm"
                else -> "application/octet-stream"
            }
            val headers = mapOf(
                "Access-Control-Allow-Origin" to "*",
                "Cache-Control" to "public, max-age=86400"
            )
            WebResourceResponse(mime, null, 200, "OK", headers, stream)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fängt Navigationen ab.
     *
     * Wichtig für Anmeldungen: Seiten wie Google blockieren Login in
     * eingebetteten WebViews grundsätzlich (403 disallowed_useragent).
     * Solche Ziele werden in einem echten Browser (Custom Tab) geöffnet.
     * Nach dem Login kehrt der Nutzer zurück; die Cookies liegen im
     * gemeinsamen Cookie-Store.
     *
     * @return true, wenn ThreeD die Navigation selbst übernommen hat
     */
    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest
    ): Boolean {
        val url = request.url.toString()
        val scheme = request.url.scheme?.lowercase()

        // Fremde Schemata (mailto:, tel:, intent:, market:, app-spezifische
        // Rückkehr-URLs nach dem Login) kann der WebView nicht laden — ohne
        // Weitergabe an Android passiert schlicht nichts. Nach der Übergabe
        // darf die Seite stehen bleiben, wo sie ist.
        if (scheme != null && scheme !in setOf("http", "https", "about", "data", "blob")) {
            return try {
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    request.url
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                true
            } catch (_: Exception) {
                false // Keine passende App — WebView versucht es selbst
            }
        }

        if (LoginDomains.requiresRealBrowser(url)) {
            val opened = LoginBrowser.open(appContext, url)
            if (opened) {
                bridge.pushMessage(
                    "Anmeldung wurde im Browser geöffnet. Kehre nach dem Login " +
                        "zu ThreeD zurück und lade die Seite neu."
                )
                return true
            }
        }
        return false
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (!url.startsWith("about:")) {
            onPageChanged?.invoke(url, view.canGoBack())
        }
        // Neue Seite = neue Fundliste. Sonst zeigt das Panel Modelle der
        // vorherigen Seite, die auf der aktuellen gar nicht existieren.
        if (!url.startsWith("about:")) {
            bridge.currentPageUrl = url
            bridge.resetDetected()
        }

        // Export-Helfer laden (Szene-Re-Export, Strategie A).
        // evaluateJavascript läuft außerhalb der CSP und ist daher zuverlässig.
        val config = settings.current
        if (config.sceneExport) {
            view.evaluateJavascript(threeExportJs, null)
            view.evaluateJavascript(babylonExportJs, null)
        }
        // Entpack-Helfer (Three.js-Bundle + Decoder) bereitstellen
        if (config.decodeCompressed) {
            if (threeBundleJs.isNotBlank()) view.evaluateJavascript(threeBundleJs, null)
            view.evaluateJavascript(decodeGlbJs, null)
        }
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        bridge.currentPageUrl = url
        onPageChanged?.invoke(url, view.canGoBack())
    }

    /**
     * Netzwerk- und Ladefehler sichtbar machen. Vorher blieb bei fehlender
     * Verbindung eine leere weiße Fläche stehen — der Nutzer dachte, die
     * App sei hängen geblieben.
     */
    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: android.webkit.WebResourceError
    ) {
        super.onReceivedError(view, request, error)
        // Nur Hauptdokument-Fehler sind für den Nutzer relevant
        if (!request.isForMainFrame) return
        val text = error.description?.toString().orEmpty()
        bridge.pushError(
            "Seite konnte nicht geladen werden" +
                if (text.isNotBlank()) ": $text" else " (Netzwerk prüfen)"
        )
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (!request.isForMainFrame) return
        val code = errorResponse.statusCode
        // 403 auf Login-Seiten ist der bekannte disallowed_useragent-Fall
        if (code == 403 && LoginDomains.requiresRealBrowser(request.url.toString())) {
            bridge.pushMessage(
                "Diese Seite verlangt einen echten Browser. Öffne sie über " +
                    "\"Im Browser öffnen\" in der Adressleiste."
            )
        }
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        onPageChanged?.invoke(url, view.canGoBack())
    }

    /**
     * Löst die Extraktion aus (FAB „Extrahieren").
     *
     * Reihenfolge nach Detailtreue:
     *  1. Three.js-Szene über GLTFExporter
     *  2. Babylon.js-Szene über GLBAsync
     *  3. Rekonstruktion aus aufgezeichneten WebGL-Puffern
     *
     * Jede Stufe meldet zurück, ob sie einen Export gestartet hat
     * ("exporting"). Die erste erfolgreiche Stufe gewinnt; danach wird
     * nichts weiter versucht. [onFinished] wird in jedem Fall aufgerufen,
     * damit die UI ihren Fortschritt zurücksetzen kann.
     */
    fun exportCurrentScene(view: WebView, onFinished: (() -> Unit)? = null) {
        val config = settings.current

        // Stufenliste abhängig von den Einstellungen
        val stages = buildList {
            if (config.sceneExport) {
                add("__THREED_exportThreeScene")
                add("__THREED_exportBabylonScene")
            }
            if (config.webGlBuffers) {
                add("__THREED_exportWebGLBuffers")
            }
        }

        if (stages.isEmpty()) {
            onFinished?.invoke()
            return
        }

        runStage(view, stages, 0, onFinished)
    }

    /**
     * Startet das Entpacken eines komprimierten GLB im WebView.
     *
     * @param base64Glb Quelldaten (Base64)
     * @param jobId Kennung für den Chunk-Rückkanal
     * @param name Anzeigename des Modells
     * @param onResult Rückmeldung (true = Entpacken gestartet)
     */
    fun decodeCompressedGlb(
        view: WebView,
        base64Glb: String,
        jobId: String,
        name: String,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val script = "(function(){try{" +
            "if (!window.__THREED_decodeGlb) return 'no-helper';" +
            "return String(window.__THREED_decodeGlb(" +
            org.json.JSONObject.quote(base64Glb) + "," +
            org.json.JSONObject.quote(jobId) + "," +
            org.json.JSONObject.quote(name) +
            "));}catch(e){return 'error: ' + e.message;}})()"

        view.evaluateJavascript(script) { raw ->
            val result = raw?.trim()?.trim('"') ?: ""
            onResult?.invoke(result == "decoding")
        }
    }

    private fun runStage(
        view: WebView,
        stages: List<String>,
        index: Int,
        onFinished: (() -> Unit)?
    ) {
        if (index >= stages.size) {
            bridge.pushMessage(
                "Keine exportierbare Szene gefunden. Versuche 'Neu laden' oder nutze " +
                    "das Panel der erkannten Modelle."
            )
            onFinished?.invoke()
            return
        }

        val fn = stages[index]
        val script = "(function(){try{" +
            "var f = window.$fn;" +
            "if (typeof f !== 'function') return 'unavailable';" +
            "return String(f());" +
            "}catch(e){return 'error: ' + e.message;}})()"

        view.evaluateJavascript(script) { raw ->
            // evaluateJavascript liefert den String JSON-kodiert (mit Anführungszeichen)
            val result = raw?.trim()?.trim('"') ?: ""
            // "exporting" = Szene-Exporter läuft asynchron weiter.
            // "payload-sent" = WebGL-Puffer wurden bereits an die Brücke
            // geschickt. Beides ist ein Erfolg — vorher wurde "payload-sent"
            // nicht erkannt und dem Nutzer fälschlich „Keine exportierbare
            // Szene gefunden" gemeldet, obwohl das Modell gespeichert wurde.
            val started = result.startsWith("exporting") || result == "payload-sent"
            if (started) {
                onFinished?.invoke()
            } else {
                runStage(view, stages, index + 1, onFinished)
            }
        }
    }
}
