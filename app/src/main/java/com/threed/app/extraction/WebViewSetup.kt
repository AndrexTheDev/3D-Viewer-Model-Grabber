package com.threed.app.extraction

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewDatabase

/**
 * Zentrale WebView-Konfiguration für ThreeD.
 *
 * Ziel: Der eingebaute Browser muss sich wie ein echter Browser verhalten,
 * damit Anmeldungen (Google, GitHub, Sketchfab, …) und 3D-Viewer
 * funktionieren — und damit keine Fehlermeldungen wie
 * „Diese Version von Chrome wird nicht unterstützt“ erscheinen.
 *
 * Wichtige Punkte:
 *
 * 1. **User-Agent ohne `wv`-Token.** WebViews senden standardmäßig
 *    "…; wv) AppleWebKit/… Version/4.0 Chrome/…". Zwei Probleme daraus:
 *    - Viele Seiten liefern WebViews eine abgespeckte oder gar keine
 *      Funktionalität ("Browser nicht unterstützt").
 *    - Google blockiert seine OAuth-Endpunkte in eingebetteten
 *      WebViews (HTTP 403 `disallowed_useragent`).
 *    ThreeD entfernt deshalb das `wv`-Token und die `Version/4.0`-Angabe
 *    nicht-destruktiv aus dem *echten* User-Agent — Version und Gerät
 *    bleiben korrekt, es gibt also keine „falsche Chrome-Version“.
 *
 * 2. **Cookies von Drittanbietern + persistenter Cookie-Store.**
 *    Login-Redirects laufen regelmäßig über Drittanbieter-Domains.
 *    Ohne Third-Party-Cookies und ohne `flush()` gehen Sitzungen
 *    beim App-Neustart verloren.
 *
 * 3. **Mehrere Fenster (target=_blank).** Ohne
 *    `setSupportMultipleWindows` öffnen Login-Popups nichts.
 *
 * 4. **DOM-Storage, Datenbank, Formulardaten.** Werden von
 *    Login-Formularen und Viewern benötigt.
 *
 * 5. **Mixed Content / sichere Herkunft.** `MIXED_CONTENT_COMPATIBILITY_MODE`
 *    verhindert, dass einzelne http-Ressourcen (z. B. Texturen) die
 *    ganze Seite blockieren.
 *
 * Rechtlicher Hinweis: Das Anpassen des User-Agent ist eine technische
 * Maßnahme, damit der Nutzer die von ihm aufgerufene Seite wie in einem
 * normalen Browser bedienen kann. Die Verantwortung für die Nutzung
 * (Zugangsdaten, Nutzungsrechte, AGB der Seiten) liegt beim Nutzer.
 */
object WebViewSetup {

    /**
     * Entfernt die WebView-Marker aus einem User-Agent-String.
     *
     * Beispiel (Android 14):
     *   vorher:  Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A; wv)
     *            AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0
     *            Chrome/126.0.6478.122 Mobile Safari/537.36
     *   nachher: Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A)
     *            AppleWebKit/537.36 (KHTML, like Gecko)
     *            Chrome/126.0.6478.122 Mobile Safari/537.36
     *
     * Die Chrome-Version bleibt unverändert — dadurch meldet sich die App
     * mit der tatsächlich installierten WebView-Version, nicht mit einer
     * erfundenen.
     */
    fun sanitizeUserAgent(userAgent: String): String {
        if (userAgent.isBlank()) return userAgent
        var ua = userAgent

        // 1. "; wv" aus der Klammergruppe entfernen — genau das Token, an dem
        //    Seiten (und Google) einen eingebetteten Browser erkennen.
        //    Beispiele: "(Linux; Android 14; wv)" -> "(Linux; Android 14)"
        //               "(Linux; Android 14; Pixel 8 Build/X; wv)" -> ohne "wv"
        ua = ua.replace(Regex(""";\s*wv(?=[;)])"""), "")

        // 2. "Version/4.0" (alte WebView-Kennung) samt Folgeleerzeichen entfernen
        ua = ua.replace(Regex("""\s*Version/4\.0\b"""), "")

        // 3. Doppelte Leerzeichen zusammenfassen
        ua = ua.replace(Regex("""\s{2,}"""), " ").trim()

        // 4. Kein "Chrome/" vorhanden (sehr alte WebView): echte Version ergänzen.
        //    Bewusst KEINE erfundene Version — nur die tatsächlich installierte.
        if (!ua.contains("Chrome/")) {
            val chromeMajor = detectWebViewMajor()
            if (ua.contains("AppleWebKit/537.36 (KHTML, like Gecko)")) {
                ua = ua.replace(
                    "AppleWebKit/537.36 (KHTML, like Gecko)",
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeMajor.0.0.0"
                )
            }
        }

        // 5. Nach der Bereinigung dürfen keine Reste bleiben
        ua = ua.replace(Regex("""\s+([;)])"""), "$1")
        return ua.trim()
    }

    /** Grobe Hauptversion der System-WebView (nur als Fallback). */
    private fun detectWebViewMajor(): String {
        return try {
            val pm = Class.forName("android.webkit.WebView")
            val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WebView.getCurrentWebViewPackage()?.versionName
            } else {
                null
            }
            pkg?.substringBefore('.') ?: "120"
        } catch (_: Exception) {
            "120"
        }
    }

    /**
     * Prüft, ob ein User-Agent noch als eingebettete WebView erkennbar ist.
     * Nützlich für Tests und für die Diagnose in den Einstellungen.
     */
    fun looksLikeWebView(userAgent: String): Boolean {
        val ua = userAgent.lowercase()
        return ua.contains("; wv") ||
            ua.contains("version/4.0") ||
            ua.contains(";wv")
    }

    /**
     * Wendet die vollständige Konfiguration auf eine WebView an.
     * @return der tatsächlich gesetzte User-Agent
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun configure(context: Context, webView: WebView): String {
        val settings: WebSettings = webView.settings

        // --- JavaScript & Speicher ---
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)

        // --- Anzeige / Medien ---
        settings.mediaPlaybackRequiresUserGesture = false
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.textZoom = 100
        settings.setSupportZoom(true)

        // --- Mixed Content: einzelne http-Ressourcen nicht blockieren ---
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }

        // --- Sicherheit: kein lokaler Dateizugriff ---
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.setGeolocationEnabled(false)

        // --- Cache: Modelle werden oft nachgeladen ---
        settings.cacheMode = WebSettings.LOAD_DEFAULT

        // --- Cookies: Drittanbieter + persistent ---
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookieManager.setAcceptThirdPartyCookies(webView, true)
        }

        // --- Gespeicherte Formulardaten (Autofill der Login-Felder) ---
        try {
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        } catch (_: Exception) {
            // Nicht kritisch
        }

        // --- User-Agent ---
        val defaultUa = settings.userAgentString ?: ""
        val cleaned = sanitizeUserAgent(defaultUa)
        if (cleaned.isNotBlank()) {
            settings.userAgentString = cleaned
        }

        // Debugging nur in Debug-Builds (sonst Angriffsfläche)
        if (isDebugBuild(context)) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        return settings.userAgentString ?: cleaned
    }

    private fun isDebugBuild(context: Context): Boolean {
        return (context.applicationInfo.flags and
            android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Kapitel 116: Gibt es ueberhaupt ein Netz?
     *
     * Nur der Fehlercode reicht nicht: Im Flugmodus meldet die WebView
     * denselben Fehler wie bei einem Tippfehler in der Adresse. Der
     * Unterschied ist nur von aussen zu sehen.
     *
     * `ACCESS_NETWORK_STATE` ist bereits im Manifest deklariert — die Abfrage
     * braucht keine Berechtigung zur Laufzeit.
     *
     * Fehler werden als "Netz vorhanden" gewertet: Lieber ein Rat zu viel als
     * faelschlich "kein Internet" behaupten, waehrend der Nutzer online ist.
     */
    fun hasNetwork(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return true
            val netz = manager.activeNetwork ?: return false
            val faehigkeiten = manager.getNetworkCapabilities(netz) ?: return false
            faehigkeiten.hasCapability(
                android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET
            )
        } catch (_: Exception) {
            true
        }
    }

    /** Schreibt die Cookies dauerhaft auf die Platte. */
    fun persistCookies() {
        try {
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
            // flush() ist ab API 21 vorhanden; Fehler sind unkritisch
        }
    }
}
