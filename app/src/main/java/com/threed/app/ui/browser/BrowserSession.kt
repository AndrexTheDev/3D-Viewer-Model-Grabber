package com.threed.app.ui.browser

import android.content.Context
import android.webkit.WebView
import com.threed.app.data.ExtractionSettings
import com.threed.app.data.ModelRepository
import com.threed.app.extraction.ExtractorWebViewClient
import com.threed.app.extraction.JsBridge
import com.threed.app.extraction.WebViewSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * Hält WebView, Bridge und Client über Tab-Wechsel hinweg am Leben.
 *
 * Das Problem vorher: `remember { WebView(context) }` lag **im** Browser-
 * Screen. Sobald der Nutzer auf „Bibliothek" oder „Einstellungen" wechselte,
 * verließ der Screen die Komposition, `remember` wurde verworfen und die
 * WebView mit ihm. Beim Zurückkehren lud eine **neue** WebView die
 * Startseite — die geöffnete Seite, eine laufende Anmeldung und die Liste
 * der erkannten Modelle waren weg. Genau das ist der Ablauf, für den die
 * App gebaut ist: erst stöbern, dann in der Bibliothek nachsehen.
 *
 * Die Sitzung lebt deshalb im [com.threed.app.di.AppContainer] und
 * überdauert die Navigation. Sie wird erst zerstört, wenn die Activity
 * wirklich endet (siehe [destroy]).
 *
 * Wichtig: `destroy()` darf nur **einmal** aufgerufen werden und erst,
 * wenn die WebView aus der Ansicht entfernt ist. [release] entfernt sie
 * aus ihrem Elternteil, behält sie aber am Leben.
 */
class BrowserSession {

    /** Die eine WebView dieser Sitzung (null, bis der Browser sie braucht). */
    var webView: WebView? = null
        private set

    var client: ExtractorWebViewClient? = null
        private set

    var bridge: JsBridge? = null
        private set

    /** Die Seite, die die Sitzung zuletzt geladen hat. */
    var startUrl: String = DEFAULT_START_URL

    /**
     * Liefert die vorhandene WebView oder baut sie einmalig auf.
     *
     * @param context Activity-Kontext beim ersten Aufbau (für Theme/Insets)
     */
    fun obtain(
        context: Context,
        repository: ModelRepository,
        settings: ExtractionSettings,
        startUrl: String
    ): WebView {
        webView?.let { return it }

        this.startUrl = startUrl
        val newBridge = JsBridge(
            repository = repository,
            scope = CoroutineScope(Dispatchers.Main),
            context = context.applicationContext
        )
        val newClient = ExtractorWebViewClient(context, newBridge, settings)
        val view = WebView(context).apply {
            WebViewSetup.configure(context, this)
            this.webViewClient = newClient
            loadUrl(startUrl)
        }
        bridge = newBridge
        client = newClient
        webView = view
        return view
    }

    /**
     * Merkt sich, ob die JS-Bruecke an der AKTUELLEN WebView haengt.
     *
     * Die Buchfuehrung liegt in [BridgeGate], weil sie an zwei Stellen
     * zurueckgesetzt werden muss — [onRendererGone] und [destroy]. Vorher
     * fehlte der zweite Fall: Nach einer Drehung (Activity neu, Sitzung
     * dieselbe) stand hier noch "haengt dran", `obtain()` baute eine frische
     * WebView, und die Bruecke wurde nie angehaengt. Die Seite war dann
     * stumm — kein Modell erkannt, keine Meldung, nichts.
     */
    private val bridgeGate = BridgeGate()

    /**
     * Hängt die JS-Brücke genau einmal an.
     * @return true, wenn sie in diesem Aufruf neu angehängt wurde
     */
    fun attachBridgeOnce(action: () -> Unit): Boolean = bridgeGate.attach(action)

    /**
     * Entfernt die WebView aus der Ansicht, ohne sie zu zerstören.
     *
     * `AndroidView` hängt die Ansicht beim Verlassen der Komposition ab;
     * ohne das Entfernen aus dem Elternteil kommt es beim nächsten
     * `addView` zu „The specified child already has a parent".
     */
    /**
     * Kapitel 115: Die WebView wurde vom System unbrauchbar gemacht
     * (Renderer-Prozess tot). Die Sitzung muss vergessen, dass sie eine hat,
     * sonst liefert [obtain] fuer immer die tote Instanz.
     *
     * Ohne das war der naechste Browser-Aufruf ein garantiertes
     * `RuntimeException: WebView.destroy() called ...` — die App haette den
     * Fehler genau dort gemeldet, wo er nicht entstanden ist.
     */
    fun onRendererGone() {
        webView = null
        client = null
        bridge = null
        bridgeGate.forget()
        // lastUrl bleibt stehen: Nach einem Renderer-Absturz soll "erneut
        // laden" dieselbe Seite treffen, nicht die Startseite.
    }

    fun release() {
        val view = webView ?: return
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        WebViewSetup.persistCookies()
    }

    /**
     * Die Seite, die der Nutzer zuletzt offen hatte.
     *
     * Wird vor dem Prozess-Ende gemerkt, damit die Sitzung nach einem
     * Neustart dort weitermacht. Ohne das landete der Nutzer nach dem
     * Zurueckkommen aus einer anderen App wieder auf der Startseite —
     * mitten in einer Anmeldung ist das ein Bruch.
     */
    @Volatile
    private var lastUrl: String? = null

    /** Merkt sich die aktuelle Seite (wird bei jedem Seitenwechsel aufgerufen). */
    fun rememberPage(url: String?) {
        if (!url.isNullOrBlank() && !url.startsWith("about:")) lastUrl = url
    }

    /**
     * Bereitet die Sitzung auf ein moegliches Prozess-Ende vor.
     *
     * Diese Aktivitaet kann sterben, waehrend der Nutzer sie nur verlaesst
     * (Zurueck-Taste, andere App, Anruf) — dann ist `isFinishing` false.
     * Die WebView mit ihrem Renderer-Prozess laeuft trotzdem weiter, bis
     * Android den Arbeitsspeicher braucht. Das ist teuer: eine geladene
     * WebView samt drei.js-Seite ist einer der groessten Posten im
     * Arbeitsspeicher dieser App.
     *
     * Deshalb wird die Ansicht hier aus der Oberflaeche genommen und
     * zerstoert, die zuletzt geladene Adresse aber gemerkt. Beim naechsten
     * Start baut [obtain] eine frische WebView — mit derselben Seite und
     * denselben Cookies (die liegen auf der Platte).
     */
    fun releaseForProcessEnd() {
        if (webView == null) return
        lastUrl = webView?.url?.takeIf { it.isNotBlank() } ?: lastUrl
        destroy()
    }

    /** Seite, bei der eine neue Sitzung beginnen soll. */
    fun resumeUrl(fallback: String): String = lastUrl ?: fallback

    /**
     * Endgültig aufräumen — nur beim Beenden der Activity aufrufen.
     * Danach ist die Sitzung nicht mehr benutzbar.
     */
    fun destroy() {
        val view = webView ?: return
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        bridge?.abortAllExports()
        WebViewSetup.persistCookies()
        try {
            view.destroy()
        } catch (_: Exception) {
            // destroy() wirft gelegentlich, wenn die Ansicht schon weg ist
        }
        webView = null
        client = null
        bridge = null
        // Der WebView ist zerstoert, die Bruecke mit ihm. Ohne dieses
        // Zuruecksetzen blieb sie fuer die naechste WebView "schon
        // angehaengt" — nach jeder Drehung eine stumme Seite.
        bridgeGate.forget()
    }
}
