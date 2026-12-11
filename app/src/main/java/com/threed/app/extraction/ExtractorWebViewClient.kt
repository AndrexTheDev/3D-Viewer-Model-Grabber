package com.threed.app.extraction

import com.threed.app.ui.i18n.BridgeMessages

import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/**
 * Die Byte-Grenze des WebGL-Recorders — Gegenstueck zu `MAX_PAYLOAD_BYTES` in
 * hooks.js (Kapitel 105).
 *
 * Sie stand in Kapitel 103 als Literal `"24"` an der Meldung. Das ist derselbe
 * Fehler wie in Kapitel 96: Eine Zahl, die im Skript definiert ist, wird hier
 * noch einmal getippt. Zwei Konstanten, die auseinanderlaufen koennen, ohne
 * dass es jemand merkt — der Text nennt dann eine Grenze, die nicht mehr gilt.
 *
 * Der Unit-Test `die WebGL-Byte-Grenze steht nur an einer Stelle` prueft, dass
 * der Wert zu hooks.js passt.
 */
internal const val WEBGL_PAYLOAD_LIMIT_MB = 24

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
     * Traegt, ob die Hooks fuer die AKTUELLE Seite schon in der Seite stecken.
     *
     * Kapitel 141: Vorher war das ein blosses Boolean-Feld, das nur gesetzt und
     * nie zurueckgesetzt wurde — nach der ersten injizierten Seite bekam keine
     * folgende Seite ohne Injektion mehr den Nachreich-Fallback. Die
     * Lebensdauer ist jetzt eine eigene, pruefbare Klasse ([HookLifetime]).
     */
    private val hookLifetime = HookLifetime()

    /**
     * Wird bei jedem Seitenwechsel aufgerufen (geladene URL + ob ein
     * Zurück möglich ist). Die Oberfläche spiegelt damit die Adressleiste.
     */
    var onPageChanged: ((url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit)? = null

    /**
     * Kapitel 115: Wird gerufen, wenn der Renderer-Prozess gestorben ist.
     * Die Sitzung muss ihre WebView dann vergessen (siehe BrowserSession).
     */
    var onRendererGone: (() -> Unit)? = null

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
    /**
     * Adapter fuer Engines ohne eigenen Export (PlayCanvas, modell-viewer).
     *
     * Der Befund: Die Exportkette kannte zwei Engines. PlayCanvas — die
     * Engine hinter vielen Produktkonfiguratoren — fiel auf die
     * Puffer-Rekonstruktion zurueck, also Dreiecke ohne Material und ohne
     * Hierarchie. Der Adapter uebertraegt die fremde Szene in Three.js und
     * laesst den mitgelieferten Exporter schreiben.
     */
    private val engineExportJs: String get() =
        assetCache.getOrPut("js/engine_export.js") { readAsset("js/engine_export.js") }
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
        // Nur echte Modellkandidaten melden. Die reine Pfad-Heuristik würde
        // jede Datei unter /assets/ und jedes model-viewer.js einsammeln.
        if (config.networkIntercept && NetworkModelFilter.shouldReport(url)) {
            bridge.onDetectedModel(
                url = url,
                format = ModelDetector.formatFromUrl(url),
                source = "network"
            )
        }

        // --- Strategie C: Main-Frame-HTML abfangen + hooks.js injizieren ---
        // Das Hook-Script läuft dadurch VOR jedem Seitenskript.
        //
        // NUR bei GET: Einen POST-Request nachzuladen und die Antwort
        // zurückzugeben, würde den Request-Body (Formulardaten) verlieren —
        // Anmeldungen und jede andere Formularübermittlung schlügen fehl,
        // weil die Seite ihre Eingaben nie erhielte.
        if (request.isForMainFrame &&
            request.method.equals("GET", ignoreCase = true) &&
            request.url.scheme in listOf("http", "https")
        ) {
            // Injektion nur, wenn mindestens eine JS-Strategie aktiv ist
            if (!config.jsHook && !config.domScan && !config.webGlBuffers) return null
            val fetched = fetchHtml(url, request.requestHeaders) ?: return null
            // Weiterleitungen und Fehlerseiten NICHT abfangen: sonst landet
            // die WebView auf der falschen Adresse und die Adressleiste
            // zeigt eine URL, die gar nicht geladen ist.
            if (fetched.code !in 200..299) return null
            // Komprimierte Antworten nicht anfassen (siehe fetchHtml)
            if (!fetched.isHtml) return null
            val html = fetched.html
            val injected = injectHooks(
                html,
                jsHook = config.jsHook,
                domScan = config.domScan,
                webGl = config.webGlBuffers
            )
            // `placedEarly` ist heute immer wahr — die Methode setzt die
            // Hooks an den Anfang oder gibt eine Fragmentseite mitgesetzt
            // zurueck. Der Wert steht hier trotzdem, damit ein kuenftiger
            // Zweig, der die Hooks spaeter einsetzt, nicht wieder still
            // `true` meldet.
            hookLifetime.markInjected(injected.placedEarly)
            return WebResourceResponse(
                "text/html",
                "UTF-8",
                ByteArrayInputStream(injected.html.toByteArray(Charsets.UTF_8))
            )
        }

        return null // null = WebView lädt normal weiter
    }

    /** Ergebnis des HTML-Abrufs für die Injektion. */
    private class FetchedHtml(
        val code: Int,
        val html: String,
        /** true, wenn der Inhalt einwandfrei als Text vorliegt */
        val isHtml: Boolean
    )

    /**
     * Lädt die HTML selbst nach (mit den Request-Headern der WebView),
     * damit wir sie vor der Auslieferung an die WebView modifizieren können.
     *
     * Wichtig:
     *  - Es wird ausdrücklich um *unkomprimierte* Antworten gebeten.
     *    Andernfalls liefert der Server gzip/br und der Text wäre
     *    Byte-Salat — die Seite blieb dann weiß, und die Fehlerursache
     *    war von außen nicht zu erkennen.
     *  - Weiterleitungen (3xx) werden gemeldet, nicht verfolgt: Die
     *    WebView soll sie selbst ausführen, sonst zeigt die Adressleiste
     *    eine andere URL als die tatsächlich geladene Seite.
     */
    private fun fetchHtml(url: String, headers: Map<String, String>): FetchedHtml? {
        return try {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            headers.forEach { (k, v) ->
                if (!k.equals("Host", ignoreCase = true)) {
                    connection.setRequestProperty(k, v)
                }
            }
            // Unkomprimiert anfordern (überschreibt ein geerbtes Accept-Encoding)
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            // Nutzer-Cookies mitschicken, sonst hängt die Seite in der
            // Anmeldung und liefert die Login-Seite statt des Inhalts.
            try {
                val cookies = android.webkit.CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) connection.setRequestProperty("Cookie", cookies)
            } catch (_: Exception) {
                // Cookie-Abruf ist ein Zusatz, kein Muss
            }

            val code = connection.responseCode
            val encoding = (connection.contentEncoding ?: "").lowercase()
            if (code !in 200..299) return FetchedHtml(code, "", false)
            val contentType = (connection.contentType ?: "").lowercase()
            // Nur HTML anfassen; alles andere (JSON, Bilder, WASM) durchreichen
            if (!contentType.contains("text/html")) {
                return FetchedHtml(code, "", false)
            }

            // Obergrenze: Eine HTML-Seite ohne Grenze landet komplett im
            // Speicher. Schon eine Seite mit eingebetteten Daten-URIs kann
            // hunderte MB haben. Ueberschritten -> WebView laedt selbst
            // (dann ohne Hooks, aber ohne Absturz).
            val declared = connection.contentLengthLong
            if (HtmlLimit.exceedsDeclared(declared)) return FetchedHtml(code, "", false)
            val stream = connection.inputStream
            val bytes = stream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (HtmlLimit.overflows(total)) return FetchedHtml(code, "", false)
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
            val text = if (encoding.contains("gzip") || encoding.contains("br") ||
                encoding.contains("deflate") || encoding.contains("zstd")
            ) {
                // Komprimiert: nicht selbst entpacken (kein Bibliotheks-Zwang),
                // sondern die WebView normal laden lassen.
                return FetchedHtml(code, "", false)
            } else {
                // Zeichensatz aus dem Content-Type beachten
                val charset = contentType.substringAfter("charset=", "")
                    .substringBefore(';').trim().ifBlank { "utf-8" }
                runCatching { bytes.toString(charsetOf(charset)) }.getOrNull()
            }

            if (text == null) FetchedHtml(code, "", false)
            else FetchedHtml(code, text, true)
        } catch (_: Exception) {
            null // Bei Fehler: WebView lädt selbst (Fallback)
        }
    }

    /** Namensauflösung für charsetOf() — unbekannte Namen fallen auf UTF-8 zurück. */
    private fun charsetOf(name: String): java.nio.charset.Charset =
        runCatching { java.nio.charset.Charset.forName(name) }
            .getOrDefault(Charsets.UTF_8)

    /**
     * Setzt die Hook-Skripte in die Seite.
     *
     * Der Befund (Kapitel 118): Geprueft wurde mit `contains(..., ignoreCase =
     * true)`, ersetzt aber mit `replaceFirst(...)` **ohne** diese Angabe. Bei
     * `<HEAD>` fand die Pruefung einen Treffer, das Ersetzen aber keinen — die
     * Seite kam unveraendert zurueck, und `hooksInjectedForCurrentPage` wurde
     * trotzdem auf `true` gesetzt.
     *
     * Die Entscheidung selbst liegt jetzt in [HookPlacement] und ist dort
     * ohne Geraet pruefbar.
     */
    private fun injectHooks(
        html: String,
        jsHook: Boolean,
        domScan: Boolean,
        webGl: Boolean
    ): HookPlacement.Result {
        // Konfiguration an das Hook-Skript übergeben (vor dem Skript gesetzt)
        val configScript = "<script>window.__THREED_CONFIG__=" +
            "{jsHook:$jsHook,domScan:$domScan,webGlBuffers:$webGl};</script>\n"
        val scriptTag = "$configScript<script>\n$hooksJs\n</script>"
        return HookPlacement.place(html, scriptTag)
    }

    /**
     * Liefert eine Decoder-Datei aus den App-Assets als HTTP-Antwort.
     * Pfade: /decoders/draco/... und /decoders/basis/...
     */
    private fun serveDecoderAsset(url: String): WebResourceResponse? {
        // Kapitel 139: Der Weg, den die Seite wirklich nimmt, war ungeschuetzt.
        //
        // Die Herkunftspruefung stand nur an `getDecoderAsset` — der
        // Bruecken-Methode, die das Bundle als Base64 liefert. `decode_glb.js`
        // ruft sie nicht mehr auf; es holt ueber `getDecoderPath` zwei URLs
        // und laedt die Dateien von hier. Gemessen: In dieser Funktion
        // stand weder `mayAccess` noch `BridgeTrust` — die einzige Grenze war
        // die Liste erlaubter Dateinamen gegen Pfad-Ausbruch.
        //
        // Damit konnte jede Seite im WebView (auch per iframe) die ~770 KB
        // Dekoder-Dateien abrufen, sobald ein Entpack-Job lief — und der
        // einzige Zweck von BridgeTrust war, genau das zu verhindern.
        if (!bridge.mayAccessDecoderFiles()) return null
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
                    BridgeMessages.Kind.LOGIN_IN_BROWSER
                )
                return true
            }
        }
        return false
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (!url.startsWith("about:")) {
            onPageChanged?.invoke(url, view.canGoBack(), view.canGoForward())
        }
        // Neue Seite = neue Fundliste. Sonst zeigt das Panel Modelle der
        // vorherigen Seite, die auf der aktuellen gar nicht existieren.
        if (!url.startsWith("about:")) {
            bridge.currentPageUrl = url
            bridge.resetDetected()
            // Kapitel 141: Neue Seite = neue Injektionslage. Ohne diese
            // Zeile blieb die Lage der vorigen Seite stehen (siehe HookLifetime).
            hookLifetime.newPage()
            // Dekoder-Kontingent für die neue Seite erneuern
            bridge.resetDecoderGrant()
            // Kapitel 119: Ein Export auf der alten Seite kann nie mehr
            // fertig werden — seine Stufenkette ist an ein Dokument
            // gebunden, das gerade ersetzt wird. Ohne diese Zeile bliebe die
            // Sperre stehen und der Knopf waere auf der neuen Seite
            // wirkungslos: genau der Preis, den eine Sperre nicht kosten darf.
            exportGate.end()
        }

        // Export-Helfer laden (Szene-Re-Export, Strategie A).
        // evaluateJavascript läuft außerhalb der CSP und ist daher zuverlässig.
        val config = settings.current
        if (config.sceneExport) {
            view.evaluateJavascript(threeExportJs, null)
            view.evaluateJavascript(babylonExportJs, null)
            // Eigenstaendig: braucht weder Three.js noch Babylon auf der
            // Seite, nur das mitgelieferte Bundle.
            if (engineExportJs.isNotBlank()) view.evaluateJavascript(engineExportJs, null)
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
        onPageChanged?.invoke(url, view.canGoBack(), view.canGoForward())

        // Die Injektion greift nur bei GET-Antworten ohne Kompression und
        // ohne Weiterleitung. In allen anderen Fällen (z. B. nach einem
        // Login-Formular) fehlten die Hook-Skripte komplett — die Seite
        // ließ sich dann nicht extrahieren. Deshalb hier nachreichen.
        // Nachteil gegenüber der Injektion: das Skript läuft erst, wenn die
        // Seitenskripte schon gelaufen sind. Es ist ein Fallback, kein Ersatz.
        if (hookLifetime.needsLateInjection(settings.current.jsHook)) {
            if (hooksJs.isNotBlank()) view.evaluateJavascript(hooksJs, null)
        }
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
        // Kapitel 116: Vorher reichte diese Stelle die rohe Beschreibung durch
        // ("net::ERR_NAME_NOT_RESOLVED"). Die ist laut Doku systemseitig
        // lokalisiert und damit in der falschen Sprache, sobald die App ihre
        // eigene Sprachwahl nutzt — und sie sagt nicht, was zu tun ist.
        //
        // Jetzt reist ein Fall. Der rohe Text bleibt als Detail erhalten,
        // aber nur fuer den Fall UNKNOWN, wo die Meldung ihn nicht ersetzen
        // kann. Fuer bekannte Faelle waere er nur Rauschen.
        val fall = LoadFailure.refine(
            LoadFailure.fromErrorCode(error.errorCode),
            WebViewSetup.hasNetwork(appContext)
        )
        bridge.pushError(
            BridgeMessages.Kind.LOAD_FAILURE,
            fall.name + "|" + error.description?.toString().orEmpty()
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
            bridge.pushMessage(BridgeMessages.Kind.NEEDS_REAL_BROWSER)
        }
    }

    /**
     * Kapitel 115: Der Renderer-Prozess ist gestorben.
     *
     * Warum das mehr ist als eine Fehlermeldung: Ab API 26 gilt, dass eine
     * WebView, deren Renderer gestorben ist, **unbenutzbar** wird. Jeder
     * weitere Aufruf (loadUrl, evaluateJavascript, getUrl) wirft eine
     * RuntimeException in genau der Zeile, die ihn ausgeloest hat — der
     * Stacktrace zeigt damit auf den Aufrufer, nicht auf die Ursache. Der
     * Fehler landet also weit weg von seiner Ursache.
     *
     * Fuer diese App ist das kein Randfall: Eine three.js-Szene mit
     * Texturen ist einer der groessten Posten im Arbeitsspeicher des
     * Geraets, und der Renderer laeuft in einem eigenen, knapp bemessenen
     * Prozess. Genau bei den Modellen, fuer die die App gebaut ist, faellt
     * er zuerst.
     *
     * `return true` ist hier die eigentliche Aussage: "Ich habe das
     * behandelt." Bei `false` beendet das System die App.
     *
     * Aufraeumen statt Weiterlaufen: Die tote WebView wird entfernt, damit
     * der Nutzer eine neue Seite laden kann, statt auf einer grauen Flaeche
     * zu tippen, die bei jedem Tippen abstuerzt.
     */
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail
    ): Boolean {
        // Kein SDK_INT-Zweig: Der Callback selbst gibt es erst ab API 26,
        // und minSdk ist 26 — die Pruefung waere nachweislich immer wahr.
        // Die Instanz ist nach diesem Aufruf unbrauchbar: aus der Ansicht
        // entfernen und zerstoeren, damit sie nicht weiter benutzt wird.
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        try {
            view.destroy()
        } catch (_: Exception) {
            // destroy() auf einer toten WebView kann selbst werfen.
        }
        // Reihenfolge: erst die Sitzung vergessen lassen, dann melden. Sonst
        // koennte ein Beobachter der Meldung noch die tote WebView anfassen.
        onRendererGone?.invoke()
        bridge.pushError(
            BridgeMessages.Kind.RENDERER_GONE,
            if (detail.didCrash()) "crash" else "memory"
        )
        return true
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        onPageChanged?.invoke(url, view.canGoBack(), view.canGoForward())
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
    /**
     * Kapitel 119: Sperre gegen zwei gleichzeitige Exporte.
     *
     * Sie liegt hier und nicht nur am Knopf: Ein zweiter Klick waehrend eines
     * laufenden Exports startete eine zweite Stufenkette. Der WebGL-Recorder
     * raeumt seine Aufzeichnung nach dem ersten Export auf, die zweite Kette
     * fand `no-buffers` vor und meldete „Keine exportierbare Szene gefunden" —
     * waehrend das Modell gerade gespeichert worden war.
     */
    private val exportGate = ExportGate()

    fun exportCurrentScene(view: WebView, onFinished: (() -> Unit)? = null) {
        // Abgelehnt heisst: Der laufende Export meldet sich selbst. Ein
        // zweiter Fortschrittsbalken wuerde nur verwirren.
        if (exportGate.begin() == ExportGate.Outcome.ALREADY_RUNNING) {
            onFinished?.invoke()
            return
        }
        val config = settings.current

        // Stufenliste abhängig von den Einstellungen
        val stages = buildList {
            if (config.sceneExport) {
                add("__THREED_exportThreeScene")
                add("__THREED_exportBabylonScene")
                // Fremde Engines (PlayCanvas u. a.). Steht nach den beiden
                // bekannten Engines: Wenn eine Seite Three.js benutzt, ist
                // dessen eigener Export der genauere Weg. Der Adapter
                // meldet 'no-scene' bzw. 'no-geometry', wenn er nicht
                // zustaendig ist, und die Kette laeuft weiter.
                add("__THREED_exportPlayCanvasScene")
            }
            if (config.webGlBuffers) {
                add("__THREED_exportWebGLBuffers")
            }
        }

        if (stages.isEmpty()) {
            exportGate.end()
            onFinished?.invoke()
            return
        }

        runStage(view, stages, 0) {
            // Die Sperre faellt in JEDEM Fall — auch bei Abbruch. Ohne das
            // bliebe der Knopf fuer immer wirkungslos, und das waere der
            // schlimmere Fehler.
            exportGate.end()
            onFinished?.invoke()
        }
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

    /**
     * Wie [decodeCompressedGlb], aber als suspend-Funktion: liefert true,
     * wenn der Entpack-Helfer auf der Seite gestartet ist.
     *
     * Der Umweg über suspend ist nötig, weil evaluateJavascript nur auf dem
     * UI-Thread aufgerufen werden darf, das Ergebnis aber in einer Coroutine
     * gebraucht wird — und weil ein fehlender Helfer (blockiert, nicht
     * injiziert) nicht als Erfolg durchgehen darf.
     */
    suspend fun decodeCompressedGlbAsync(
        view: WebView,
        base64Glb: String,
        jobId: String,
        name: String
    ): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        // CompletableDeferred statt suspendCancellableCoroutine: In dieser
        // Kotlin-Version hat suspendCancellableCoroutine eine zweite
        // Überladung mit onCancellation, wodurch der Lambda-Parameter
        // mehrdeutig wird. Ein Deferred ist hier ohnehin klarer.
        val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
        decodeCompressedGlb(view, base64Glb, jobId, name) { ok ->
            result.complete(ok)
        }
        result.await()
    }

    private fun runStage(
        view: WebView,
        stages: List<String>,
        index: Int,
        onFinished: (() -> Unit)?
    ) {
        if (index >= stages.size) {
            bridge.pushMessage(BridgeMessages.Kind.NO_SCENE_FOUND)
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
            // "no-geometry" heisst NICHT "keine Szene" (Kapitel 97): Der
            // Recorder hat Zeichenaufrufe gesehen und sie verworfen, weil sie
            // keine Flaechen ergaben — etwa ein reines Punktwolken-Modell.
            // Vorher lief die Kette weiter und meldete am Ende "Keine
            // exportierbare Szene gefunden". Das schickt den Nutzer auf die
            // falsche Suche: Die Szene ist da, sie hat nur keine Oberflaeche.
            // Seit Kapitel 101 traegt der Status den Befund mit:
            // "no-geometry:6:0:0" (Punkte, verworfene Dreiecke,
            // Wiederholungen). Vorher wurde er exakt verglichen — mit dem
            // Zusatz waere er in den else-Zweig gefallen, die Kette haette
            // weitergelaufen und am Ende "Keine exportierbare Szene
            // gefunden" gemeldet: die falsche Diagnose aus Kapitel 97,
            // wiederbelebt durch eine Verbesserung.
            val noGeometry = result == "no-geometry" ||
                result.startsWith("no-geometry:")
            if (noGeometry) {
                bridge.pushMessage(BridgeMessages.Kind.NO_SURFACES_FOUND)
                // Und die Zahlen dazu: Sie lagen im Recorder und wurden
                // vorher weggeworfen, weil pushMessages am Payload haengt.
                val teile = result.split(':')
                if (teile.size >= 4) {
                    val punkte = teile[1].toIntOrNull() ?: 0
                    val dreiecke = teile[2].toIntOrNull() ?: 0
                    val wiederholungen = teile[3].toIntOrNull() ?: 0
                    // Kapitel 102: Aufrufe jenseits des 256er-Limits. Sie
                    // entstehen vor dem Lesen — ohne sie verliert ein Modell
                    // ohne Flaechen sie doppelt: keine Datei, keine Meldung.
                    val verschluckt = teile.getOrNull(4)?.toIntOrNull() ?: 0
                    if (punkte > 0) {
                        bridge.pushMessage(
                            BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES,
                            punkte.toString()
                        )
                    }
                    if (dreiecke > 0) {
                        bridge.pushMessage(
                            BridgeMessages.Kind.WEBGL_DROPPED_TRIANGLES,
                            dreiecke.toString()
                        )
                    }
                    if (wiederholungen > 0) {
                        bridge.pushMessage(
                            BridgeMessages.Kind.WEBGL_REPEATED_DRAWS,
                            wiederholungen.toString()
                        )
                    }
                    if (verschluckt > 0) {
                        bridge.pushMessage(
                            BridgeMessages.Kind.WEBGL_SKIPPED_MESHES,
                            verschluckt.toString()
                        )
                    }
                }
                onFinished?.invoke()
            } else if (result == "too-large") {
                // Kapitel 103: Dieser Status war im Skript unerreichbar (die
                // Pruefung auf "keine Puffer" kam zuerst), und hier waere er
                // in den else-Zweig gefallen. Gemessen: ein Puffer mit 28 MB
                // ergab "Keine exportierbare Szene gefunden", obwohl die
                // Szene da war und nur zu gross.
                // Die Grenze als Konstante, nicht als getippte Zahl
                // (Kapitel 105) — siehe WEBGL_PAYLOAD_LIMIT_MB.
                bridge.pushMessage(
                    BridgeMessages.Kind.EXPORT_TOO_LARGE,
                    WEBGL_PAYLOAD_LIMIT_MB.toString()
                )
                onFinished?.invoke()
            } else if (result == "no-buffers") {
                // Ebenfalls Kapitel 103: Die Seite zeichnet, aber nichts kam
                // an. Eigener Rat — "keine Szene" waere die falsche Suche.
                bridge.pushMessage(BridgeMessages.Kind.NO_BUFFERS)
                onFinished?.invoke()
            } else if (result.startsWith("error:") || result == "unavailable") {
                // Kapitel 104: Auch diese beiden Staende fielen in den
                // else-Zweig. Ein Skript, das eine Ausnahme geworfen hat,
                // wurde damit zu "Keine exportierbare Szene gefunden" — die
                // falsche Diagnose, diesmal fuer einen Fehler in unserem
                // eigenen Code. Gemessen: `throw new Error("boom")` im
                // Exporter ergab genau diese Meldung.
                //
                // "unavailable" heisst: Die Funktion gibt es auf dieser Seite
                // nicht (falsche Stufe, aeltere Seite). Auch das ist kein
                // fehlendes Modell.
                if (result == "unavailable") {
                    // Eigener Fall statt eines Grund-Strings: Diese Schicht
                    // kennt keine Sprache (siehe pushMessage).
                    bridge.pushMessage(BridgeMessages.Kind.STAGE_UNAVAILABLE)
                } else {
                    // Der Grund kommt aus dem Skript und ist damit englisch
                    // oder technisch — er bleibt, wie er ist. Die Einordnung
                    // ("fehlgeschlagen") uebersetzt der Fall.
                    bridge.pushMessage(
                        BridgeMessages.Kind.WEBGL_FAILED,
                        result.removePrefix("error:").trim()
                    )
                }
                onFinished?.invoke()
            } else if (started) {
                onFinished?.invoke()
            } else {
                runStage(view, stages, index + 1, onFinished)
            }
        }
    }
}
