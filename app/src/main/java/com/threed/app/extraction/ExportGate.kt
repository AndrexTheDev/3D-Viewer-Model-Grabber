package com.threed.app.extraction

/**
 * Kapitel 119: Nur ein Export zur Zeit.
 *
 * Der Befund: Der Knopf „Extrahieren" bleibt klickbar, während ein Export
 * läuft — er zeigt einen Fortschrittskreis, aber `enabled` ist nicht gesetzt.
 * Ein zweiter Klick startet eine **zweite** Stufenkette, parallel zur ersten.
 *
 * Was dann passiert, ist nicht nur doppelte Arbeit:
 *
 * Der WebGL-Recorder räumt seine Aufzeichnung nach dem ersten Export auf
 * (`resetRecording()` in `sendPayload`). Die zweite Kette findet danach
 * `no-buffers` vor — und meldet am Ende „Keine exportierbare Szene gefunden",
 * obwohl das Modell gerade **erfolgreich** gespeichert wurde. Der Nutzer sieht
 * eine Erfolgsmeldung und eine Fehlermeldung zur selben Sache.
 *
 * Die drei Engine-Exporter (Three.js, Babylon, PlayCanvas) haben dasselbe
 * Problem in anderer Form: Sie exportieren asynchron über einen Rückruf
 * (`exporting`), und ein zweiter Aufruf startet einen zweiten Export auf
 * derselben Szene. Bei Three.js ist das ein zweiter `GLTFExporter.parse` —
 * teuer, und das Ergebnis ist eine Dublette in der Bibliothek.
 *
 * Warum die Sperre hier und nicht nur in der Oberfläche: Ein `enabled` am
 * Knopf verhindert den zweiten Klick nicht, wenn der erste über eine
 * programmatische Stelle läuft (Wiederholung nach Timeout, künftiger Aufruf
 * aus einem Dienst). Die Sperre gehört an die Stelle, die den Export
 * tatsächlich startet.
 *
 * Eine eigene, Android-freie Klasse, damit die Entscheidung prüfbar ist —
 * und damit der Fehler nicht wieder in einem Compose-Lambda verschwindet.
 */
class ExportGate {

    /** Was mit einer Anfrage geschehen ist. */
    enum class Outcome {
        /** Der Export darf starten. */
        STARTED,

        /** Es läuft schon einer — dieser Aufruf wurde abgelehnt. */
        ALREADY_RUNNING
    }

    @Volatile
    private var running = false

    /** Läuft gerade ein Export? */
    val isRunning: Boolean get() = running

    /**
     * Meldet einen Export an.
     *
     * @return [Outcome.STARTED], wenn der Aufrufer den Export starten darf
     */
    @Synchronized
    fun begin(): Outcome {
        if (running) return Outcome.ALREADY_RUNNING
        running = true
        return Outcome.STARTED
    }

    /**
     * Meldet das Ende — **muss** in jedem Fall gerufen werden, auch bei
     * Abbruch.
     *
     * Ohne diesen Aufruf bleibt die Sperre stehen und der Knopf reagiert nie
     * wieder. Das ist der Preis einer Sperre, und er ist höher als der
     * Fehler, den sie behebt: Ein Export, der nie wieder geht, ist schlimmer
     * als zwei, die gleichzeitig laufen.
     */
    @Synchronized
    fun end() {
        running = false
    }
}
