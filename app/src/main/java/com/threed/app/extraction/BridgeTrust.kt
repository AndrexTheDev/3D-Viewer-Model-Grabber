package com.threed.app.extraction

/**
 * Entscheidet, ob die aktuell geladene Seite die **App-eigenen**
 * Ressourcen (Dekoder-Dateien) bekommen darf.
 *
 * Das Problem: `addJavascriptInterface` gilt für *jede* Seite im WebView —
 * auch für eine fremde Anzeige im iframe oder für eine Seite, zu der ein
 * Link geführt hat. Vorher hätte jede Seite die ~770 KB Dekoder-Dateien
 * auslesen können (nur durch ein Kontingent von 8 Aufrufen begrenzt).
 *
 * Lösung: Die Decoder werden **nur** an Seiten ausgeliefert, die im
 * selben Aufruf eine Entpack-Anfrage ausgelöst haben — und das geht nur
 * über den von der App selbst gestarteten Entpack-Job. Zusätzlich muss
 * die Seite eine echte http(s)-Seite sein.
 *
 * Wichtig für die Praxis: Die Unterseite einer Anmeldung (z. B. ein
 * OAuth-Rücksprung) braucht keine Dekoder. Wer die App für das Entpacken
 * benutzt, hat den Entpack-Job selbst gestartet.
 */
object BridgeTrust {

    /**
     * Prüft die Herkunft einer Anfrage auf die Dekoder-Dateien.
     *
     * @param pageUrl aktuell geladene Seite (kann leer sein)
     * @param grantOffen ob in diesem Seitenaufruf eine App-eigene
     *   Entpack-Anfrage läuft
     */
    fun mayAccessAppAssets(pageUrl: String, grantOffen: Boolean): Boolean {
        if (!grantOffen) return false
        return NetworkModelFilter.isWebUrl(pageUrl)
    }

    /**
     * Zaehlt ein Kontingent herunter und sagt, ob der Zugriff erlaubt war —
     * Pruefung und Erhoehung in einem Schritt.
     *
     * Der Befund: Die Pruefung stand als eigenes `used < limit` da; erhoeht wurde danach separat
     * mit `incrementAndGet()`. Zwischen beiden Schritten liegt ein Fenster:
     * `shouldInterceptRequest` darf die Dekoder-Dateien aus mehreren
     * Threads gleichzeitig anfordern, und alle sahen dasselbe
     * `used < limit`. Das Kontingent von acht wurde damit ueberschritten —
     * belegt mit zwoelf Anfragen und demselben Lesewert: alle zwoelf
     * wurden erlaubt.
     *
     * `getAndIncrement` gibt den alten Wert zurueck und erhoeht atomar;
     * die Entscheidung faellt damit auf einem Wert, den kein anderer
     * Thread mehr aendern kann.
     *
     * @return true, wenn der Zugriff gewaehrt wird (das Kontingent ist
     *         dabei bereits verbraucht)
     */
    fun takeGrant(counter: java.util.concurrent.atomic.AtomicInteger, limit: Int): Boolean =
        counter.getAndIncrement() < limit
}
