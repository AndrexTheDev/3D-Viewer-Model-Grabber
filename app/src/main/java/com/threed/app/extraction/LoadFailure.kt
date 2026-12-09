package com.threed.app.extraction

import android.webkit.WebViewClient

/**
 * Kapitel 116: Warum eine Seite nicht geladen wurde, in Fällen statt in
 * Fachjargon.
 *
 * Der bisherige Zustand: `onReceivedError` reichte
 * `WebResourceError.getDescription()` unverändert an die Oberfläche weiter.
 * Die Doku beschreibt die Beschreibung als systemseitig lokalisiert ("can be
 * used for communicating the problem to the user") — sie kommt also in der
 * *Systemsprache* und im Ton der WebView:
 *
 *   "net::ERR_NAME_NOT_RESOLVED"
 *   "Webseite nicht verfügbar"
 *
 * Die App hat ihre eigene Sprache (siehe LanguageStore): Wer sie auf Englisch
 * stellt, bekommt an dieser einen Stelle trotzdem Deutsch. Und wer den
 * Fachjargon liest, erfährt nicht, was er tun kann.
 *
 * Deshalb reist ab hier nur noch ein Fall.
 *
 * Bewusst ohne Android-Typen in der Signatur, damit es prüfbar ist: Der
 * `errorCode` der WebView ist genau `WebViewClient.ERROR_*`, und die
 * Zuordnung darunter nutzt die Konstanten beim Namen (compile-geprüft).
 * Eine vertauschte Zahl fiele hier also nicht auf — ein vertauschter Name
 * sofort.
 */
enum class LoadFailure {
    /** Keine Verbindung: falsches WLAN, Flugmodus, Mobilfunk aus. */
    OFFLINE,

    /** Der Name liess sich nicht aufloesen: Tippfehler oder DNS-Problem. */
    HOST_NOT_FOUND,

    /** Verbindung abgelehnt oder abgebrochen — haeufig ein Filter im Netz. */
    CONNECTION,

    /** Die Gegenseite hat zu lange nicht geantwortet. */
    TIMEOUT,

    /** Die Adresse ist unbrauchbar (Tippfehler, kaputtes Schema). */
    BAD_URL,

    /** Das Schema kann die WebView nicht laden. */
    UNSUPPORTED_SCHEME,

    /** Zu viele Weiterleitungen. */
    REDIRECT_LOOP,

    /** Anmeldung am Server oder Proxy noetig, aber nicht moeglich. */
    AUTHENTICATION,

    /** Der Server hat zu oft geantwortet — meist ein Schutz gegen Anfragen. */
    TOO_MANY_REQUESTS,

    /** Alles andere. Der Fachjargon bleibt dann als Detail stehen. */
    UNKNOWN;

    companion object {

        /**
         * Ordnet einen `WebViewClient.ERROR_*`-Code zu.
         *
         * `ERROR_UNKNOWN` bedeutet bei der WebView "alles andere" — dann
         * bleibt der Fachjargon als Detail sichtbar, statt ihn zu erfinden.
         */
        fun fromErrorCode(errorCode: Int): LoadFailure = when (errorCode) {
            WebViewClient.ERROR_HOST_LOOKUP -> HOST_NOT_FOUND
            WebViewClient.ERROR_CONNECT,
            WebViewClient.ERROR_IO -> CONNECTION
            WebViewClient.ERROR_TIMEOUT -> TIMEOUT
            WebViewClient.ERROR_BAD_URL -> BAD_URL
            WebViewClient.ERROR_UNSUPPORTED_SCHEME -> UNSUPPORTED_SCHEME
            WebViewClient.ERROR_REDIRECT_LOOP -> REDIRECT_LOOP
            WebViewClient.ERROR_AUTHENTICATION,
            WebViewClient.ERROR_PROXY_AUTHENTICATION -> AUTHENTICATION
            WebViewClient.ERROR_TOO_MANY_REQUESTS -> TOO_MANY_REQUESTS
            else -> UNKNOWN
        }

        /**
         * Zusaetzlich der Fall "gar kein Netz".
         *
         * `ERROR_HOST_LOOKUP` und `ERROR_CONNECT` sehen im Flugmodus genauso
         * aus wie bei einem Tippfehler in der Adresse. Der Unterschied ist nur
         * von aussen zu sehen — deshalb kommt er als eigener Parameter herein
         * und nicht aus dem Fehlercode.
         */
        fun refine(failure: LoadFailure, hasNetwork: Boolean): LoadFailure =
            if (!hasNetwork && (failure == HOST_NOT_FOUND || failure == CONNECTION)) {
                OFFLINE
            } else {
                failure
            }
    }
}
