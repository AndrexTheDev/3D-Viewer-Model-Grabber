package com.threed.app.extraction

/**
 * Haelt fest, was die Seite **vor** dem Export an Animation und Rigging hatte.
 *
 * Warum das eine eigene, testbare Stelle braucht: Die Treuepruefung
 * ([ExportFidelity]) kann nur vergleichen, wenn sie beide Seiten kennt. Die
 * Erwartung kommt als eigene Meldung aus dem JS (`setExportExpectation`) und
 * muss die passende `jobId` **ueberleben**. Genau da lagen zwei Fehler:
 *
 *  1. Der Weg ohne Chunk-Uebertragung (`onSceneExported`) erzeugte gar keine
 *     `jobId` — die Erwartung lief nie auf und wurde nie wieder abgeholt.
 *  2. Sie wurde auch dann nicht entfernt, wenn der Export abbrach. Ueber eine
 *     lange Sitzung sammelte sich so ein Eintrag pro Fehlversuch.
 *
 * Diese Klasse ist reine Logik ohne Android und ohne Zeitabhaengigkeit —
 * die Uhr wird hereingereicht, damit die Tests nicht schlafen muessen.
 */
class ExportExpectations {

    private val entries =
        java.util.concurrent.ConcurrentHashMap<String, Entry>()

    /** Erwartung plus Ablaufzeitpunkt (damit ein Abbruch nicht ewig bleibt). */
    private data class Entry(val expected: ExportFidelity.Expected, val expiresAt: Long)

    /** Merkt die Erwartung fuer [jobId]. Ohne Animation und Rigging unnoetig. */
    fun register(jobId: String, hadAnimations: Boolean, hadSkins: Boolean, now: Long) {
        if (jobId.isBlank()) return
        if (!hadAnimations && !hadSkins) {
            // Nichts zu erwarten — dann auch keine Erwartung. Sonst muesste
            // jeder Export mit 0/0 durch die Pruefung.
            entries.remove(jobId)
            return
        }
        entries[jobId] = Entry(
            ExportFidelity.Expected(hadAnimations = hadAnimations, hadSkins = hadSkins),
            expiresAt = now + TTL_MS
        )
    }

    /** Holt und entfernt die Erwartung — ein Export wird nur einmal geprueft. */
    fun take(jobId: String): ExportFidelity.Expected? = entries.remove(jobId)?.expected

    /**
     * Raeumt abgelaufene Eintraege weg.
     *
     * @return Anzahl der entfernten Eintraege
     */
    fun prune(now: Long): Int {
        val expired = entries.filterValues { it.expiresAt <= now }.keys
        expired.forEach { entries.remove(it) }
        return expired.size
    }

    /** Nur fuer Tests und Diagnose. */
    fun size(): Int = entries.size

    companion object {
        /**
         * Grosszuegig: Chunk-Uebertragung und Nachbearbeitung eines grossen
         * Exports dauern, und eine zu kurze Frist wuerde die Pruefung
         * abschalten statt sie wirken zu lassen.
         */
        const val TTL_MS = 10 * 60 * 1000L
    }
}
