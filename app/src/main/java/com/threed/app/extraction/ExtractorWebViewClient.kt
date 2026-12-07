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

    private val hooksJs: String by lazy {
        readAsset("js/hooks.js")
    }
    private val threeExportJs: String by lazy {
        readAsset("js/three_export.js")
    }
    private val babylonExportJs: String by lazy {
        readAsset("js/babylon_export.js")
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

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        bridge.currentPageUrl = url

        // Export-Helfer laden (Szene-Re-Export, Strategie A).
        // evaluateJavascript läuft außerhalb der CSP und ist daher zuverlässig.
        val config = settings.current
        if (config.sceneExport) {
            view.evaluateJavascript(threeExportJs, null)
            view.evaluateJavascript(babylonExportJs, null)
        }
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        bridge.currentPageUrl = url
    }

    /**
     * Löst den Szene-Re-Export aus (FAB "Extrahieren" in der UI).
     * Versucht Three.js, dann Babylon.js. Das Ergebnis kommt über
     * JsBridge.onSceneExported() zurück.
     */
    fun exportCurrentScene(view: WebView, onFinished: (() -> Unit)? = null) {
        val config = settings.current
        if (!config.sceneExport && !config.webGlBuffers) {
            onFinished?.invoke()
            return
        }
        // 1) Three.js-Szene (höchste Fidelity)
        view.evaluateJavascript(
            "(function(){try{return (window.__THREED_exportThreeScene && __THREED_exportThreeScene()) || 'unavailable';}catch(e){return 'error: '+e.message;}})()"
        ) { threeResult ->
            // 2) Nur wenn Three.js nichts liefern konnte: Babylon.js versuchen
            if (threeResult == null || !threeResult.contains("exporting")) {
                view.evaluateJavascript(
                    "(function(){try{return (window.__THREED_exportBabylonScene && __THREED_exportBabylonScene()) || 'unavailable';}catch(e){return 'error: '+e.message;}})()"
                ) { babylonResult ->
                    // 3) Fallback: aus aufgezeichneten WebGL-Puffern rekonstruieren
                    if (babylonResult == null || !babylonResult.contains("exporting")) {
                        view.evaluateJavascript(
                            "(function(){try{return (window.__THREED_exportWebGLBuffers && __THREED_exportWebGLBuffers()) || 'unavailable';}catch(e){return 'error: '+e.message;}})()"
                        ) { _ -> onFinished?.invoke() }
                    } else {
                        onFinished?.invoke()
                    }
                }
            }
        }
    }
}
