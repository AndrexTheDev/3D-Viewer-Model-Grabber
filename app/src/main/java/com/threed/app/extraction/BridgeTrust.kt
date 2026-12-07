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
     * Zählt ein Kontingent herunter und sagt, ob der Zugriff noch erlaubt
     * ist. Getrennt von [mayAccessAppAssets], damit die Rückstellung
     * (Seitenwechsel) und die Zählung nachvollziehbar bleiben.
     *
     * @return true, wenn der Zugriff gewährt wird (Kontingent wird erhöht)
     */
    fun consumeGrant(used: Int, limit: Int): Boolean = used < limit
}
