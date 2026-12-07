package com.threed.app.ui.browser

/**
 * Entscheidet, welche Rueckmeldung als naechste gezeigt wird.
 *
 * Der Fehler, der das noetig machte: Fehler und Hinweise liegen als Liste vor
 * (die letzten fuenf). Die Oberflaeche zeigte `errors.lastOrNull()` in einem
 * `LaunchedEffect(error)` — der Effekt laeuft also nur, wenn sich der **Text**
 * aendert. Tritt zweimal hintereinander derselbe Fehler auf (typisch:
 * „Entpacken fehlgeschlagen" bei zwei Modellen), bleibt der Text gleich und
 * die zweite Meldung erscheint nie. Der Nutzer sieht einen Fehler, obwohl
 * zwei Vorgaenge gescheitert sind.
 *
 * Ein Zaehler loest das: Jede neue Meldung erhoeht ihn, auch bei gleichem
 * Text. Diese Klasse haelt den Vergleichsstand und ist ohne Compose testbar.
 */
class MessageDelivery {

    /** Stand der zuletzt gezeigten Meldung. */
    data class Shown(val text: String, val count: Int)

    private var last: Shown? = null

    /** Setzt den Stand zurueck (z. B. beim Verlassen des Bildschirms). */
    fun reset() {
        last = null
    }

    /**
     * Was soll jetzt gezeigt werden?
     *
     * @param list aktuelle Liste der Meldungen
     * @param total wie viele Meldungen insgesamt eingegangen sind
     * @return der anzuzeigende Text, oder null wenn nichts Neues da ist
     */
    fun next(list: List<String>, total: Int): String? {
        if (list.isEmpty()) return null
        val text = list.last()

        // Gleicher Stand: nichts zu tun.
        if (last?.text == text && last?.count == total) return null

        // Neuer Stand — auch wenn der Text derselbe geblieben ist.
        last = Shown(text, total)
        return text
    }

    /**
     * Wie viele Meldungen insgesamt? Die Aufrufer erhoehen diesen Zaehler bei
     * jeder Meldung; so laesst sich auch ein wiederholter Text unterscheiden.
     */
    companion object {
        /** Anfangswert, damit ein leerer Verlauf nicht als „neu" gilt. */
        const val INITIAL = 0
    }
}
