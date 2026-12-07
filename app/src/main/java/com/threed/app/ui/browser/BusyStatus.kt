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
         * Soll der Vorgang abgebrochen werden koennen?
         *
         * Beim Entpacken ja: Der Nutzer wartet bis zu drei Minuten auf ein
         * Ergebnis, das er vielleicht gar nicht braucht. Beim Speichern nicht:
         * Das laeuft hoechstens ein paar Sekunden, ein Abbrechen waere mehr
         * Aufwand als Nutzen — und hinterliesse eine halbe Datei.
         */
        fun canCancel(kind: Kind): Boolean = when (kind) {
            Kind.UNPACKING -> true
            Kind.SCENE_EXPORT -> true
            Kind.SAVING -> false
        }
    }
}
