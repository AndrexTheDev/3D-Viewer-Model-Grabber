package com.threed.app.ui.browser

/**
 * Laufender Status fuer lange Vorgaenge im Browser.
 *
 * Warum das noetig ist: Das Entpacken komprimierter Modelle dauert auf einem
 * Geraet leicht eine Minute, das Zeitlimit liegt bei drei. Die Rueckmeldung
 * lief bisher ausschliesslich ueber eine Snackbar — und die verschwindet nach
 * rund vier Sekunden. Der Nutzer sah also „wird entpackt…", dann minutenlang
 * nichts, und konnte nicht unterscheiden, ob die App arbeitet oder haengt.
 * Genau in dieser Zeit tippt man auf „Speichern" oder verlaesst die Seite.
 *
 * Diese Klasse haelt nur den Zustand und die Regeln, wann er endet — keine
 * Compose-Abhaengigkeit, damit die Regeln testbar sind.
 */
class BusyStatus {

    /** Was gerade laeuft. */
    enum class Kind {
        /** Modell wird heruntergeladen und geprueft. */
        SAVING,

        /** Komprimiertes Modell wird im WebView entpackt. */
        UNPACKING,

        /** Szene wird exportiert (mehrere Objekte). */
        SCENE_EXPORT
    }

    data class State(
        val kind: Kind,
        /** Text fuer die Oberflaeche (sprachabhaengig, vom Aufrufer gesetzt). */
        val label: String,
        /** Millisekunden seit dem Start — fuer „dauert laenger als erwartet". */
        val elapsedMs: Long = 0L,
        /** Ab dieser Dauer wird ein Hinweis gezeigt. */
        val slowAfterMs: Long = DEFAULT_SLOW_AFTER_MS
    ) {
        val isSlow: Boolean get() = elapsedMs >= slowAfterMs
    }

    companion object {
        /**
         * Ab wann ein Vorgang als langsam gilt.
         *
         * 20 Sekunden ist die Grenze, ab der ein Nutzer ohne Rueckmeldung
         * sicher denkt, es haenge. Kuerzere Vorgaenge brauchen keinen
         * zusaetzlichen Hinweis — der waere nur Unruhe.
         */
        const val DEFAULT_SLOW_AFTER_MS = 20_000L

        /**
         * Die Dauer, die fuer diese Art von Vorgang zu erwarten ist.
         *
         * Der Befund: Der Bildschirm zeigte fuer **jeden** Vorgang die Schwelle
         * von 20 Sekunden — auch fuer das Entpacken, das bis zu drei Minuten
         * dauern darf. Folge: Nach 20 Sekunden stand dort „dauert laenger als
         * ueblich", und zwar bei einem voellig normalen Ablauf. Ein Hinweis, der
         * immer kommt, informiert nicht — er macht den Nutzer unruhig und
         * entwertet sich selbst, weil er beim naechsten Mal nichts mehr bedeutet.
         *
         * Der Wert ist bewusst je Art verschieden: Ein Download mit 120 Sekunden
         * Zeitlimit ist nach 20 Sekunden wirklich langsam, ein Entpacken mit 180
         * Sekunden Limit nicht.
         */
        fun slowAfterMs(kind: Kind): Long = when (kind) {
            // Download + Pruefung: Sekunden bis wenige Sekunden.
            Kind.SAVING -> 20_000L

            // Entpacken im WebView: Zeitlimit 180 s (DECODE_TIMEOUT_MS). Erst
            // danach ist der Vorgang ungewoehnlich; bei 90 s ist die Haelfte
            // des Budgets erreicht.
            Kind.UNPACKING -> 90_000L

            // Szene-Export: mehrere Objekte, je nach Szene deutlich laenger als
            // ein einzelner Download.
            Kind.SCENE_EXPORT -> 60_000L
        }

        /**
         * Ist dieser Vorgang abbrechbar?
         *
         * Der Befund (Kapitel 124): Hier stand eine ausgearbeitete Antwort —
         * „beim Entpacken ja, beim Speichern nicht" —, und sie wurde
         * **nirgends gefragt**. `BusyBanner` hatte keinen Knopf, der
         * Bildschirm keine Aktion. Die Funktion war getestet, dokumentiert
         * und tot.
         *
         * Eine Zusage ohne Weg ist schlimmer als keine Zusage: Wer im Code
         * liest „das kann man abbrechen", sucht den Knopf, findet ihn nicht
         * und haelt die Anzeige fuer kaputt.
         *
         * Bis es einen echten Abbruchweg gibt (der Eingriff reicht bis in den
         * WebView-Auftrag, siehe Kapitelnotiz), gilt fuer alle Arten: nein.
         * Sobald der Weg existiert, gehoert die Antwort wieder hierher — dann
         * mit einer Aufrufstelle, nicht nur mit einem Test.
         */
        fun canCancel(kind: Kind): Boolean = false
    }
}
