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

    /** Wurde die JS-Brücke an die WebView gehängt? */
    private var bridgeAttached = false

    /**
     * Hängt die JS-Brücke genau einmal an.
     * @return true, wenn sie in diesem Aufruf neu angehängt wurde
     */
    fun attachBridgeOnce(action: () -> Unit): Boolean {
        if (bridgeAttached) return false
        action()
        bridgeAttached = true
        return true
    }

    /**
     * Entfernt die WebView aus der Ansicht, ohne sie zu zerstören.
     *
     * `AndroidView` hängt die Ansicht beim Verlassen der Komposition ab;
     * ohne das Entfernen aus dem Elternteil kommt es beim nächsten
     * `addView` zu „The specified child already has a parent".
     */
    fun release() {
        val view = webView ?: return
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        WebViewSetup.persistCookies()
    }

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
    }
}
