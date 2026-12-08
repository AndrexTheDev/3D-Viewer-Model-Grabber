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

    /**
     * Merkt die Erwartung fuer [jobId].
     *
     * [hadMaterials], [hadTextures] und [hadMorphTargets] sind optional
     * (`null` = die Seite hat es nicht gemeldet). Nur Three.js und Babylon
     * koennen diese Angaben liefern; der PlayCanvas-Adapter nicht.
     */
    fun register(
        jobId: String,
        hadAnimations: Boolean,
        hadSkins: Boolean,
        now: Long,
        hadMaterials: Boolean? = null,
        hadTextures: Boolean? = null,
        hadMorphTargets: Boolean? = null
    ) {
        if (jobId.isBlank()) return
        val anything =
            hadAnimations || hadSkins ||
                hadMaterials == true || hadTextures == true || hadMorphTargets == true
        if (!anything) {
            // Nichts zu erwarten — dann auch keine Erwartung. Sonst muesste
            // jeder Export durch die Pruefung.
            entries.remove(jobId)
            return
        }
        entries[jobId] = Entry(
            ExportFidelity.Expected(
                hadAnimations = hadAnimations,
                hadSkins = hadSkins,
                hadMaterials = hadMaterials,
                hadTextures = hadTextures,
                hadMorphTargets = hadMorphTargets
            ),
            expiresAt = now + TTL_MS
        )
    }

    /**
     * Ergänzt eine bestehende Erwartung um Material, Texturen und Morphs.
     *
     * Wird als eigene Meldung geschickt (`setExportContent`), weil die
     * Seite diese Angaben erst beim Durchlaufen der Szene kennt — die
     * Erwartung fuer Animation und Rigging wird frueher angemeldet.
     *
     * Gibt es keine Erwartung (weil die Seite keine Animation und kein
     * Rigging hatte), wird **keine** angelegt: Die Pruefung waere dann
     * leer und wuerde bei jedem Export mit 0 Materialien anschlagen.
     * Materialverlust ohne Animation ist der Fall, den die Oberflaeche
     * spaeter an der Datei selbst erkennt (siehe PreviewDiagnosis).
     */
    fun augment(
        jobId: String,
        hadMaterials: Boolean,
        hadTextures: Boolean,
        hadMorphTargets: Boolean
    ): Boolean {
        // compute statt lesen-setzen: setExportContent und
        // setExportSceneContent kommen als zwei dicht aufeinander folgende
        // Brueckenaufrufe. Jeder schreibt das ganze Expected-Objekt; ohne
        // gemeinsamen Lock ueberschreibt der zweite die Felder des ersten,
        // und die Treuepruefung hat fuer diese Felder nichts mehr zu
        // vergleichen.
        var found = false
        entries.compute(jobId) { _, existing ->
            if (existing == null) return@compute null
            found = true
            existing.copy(
                expected = existing.expected.copy(
                    hadMaterials = hadMaterials,
                    hadTextures = hadTextures,
                    hadMorphTargets = hadMorphTargets
                )
            )
        }
        return found
    }

    /**
     * Ergaenzt Lichter, Kameras und Metadaten.
     *
     * Eigene Meldung (`setExportSceneContent`) aus demselben Grund wie
     * [augment]: Eine aeltere Bruecke kennt die Methode nicht, und eine
     * fehlende Selbstauskunft darf den Export nicht verhindern. Wie bei
     * [augment] wird **keine** Erwartung angelegt, wenn keine existiert —
     * sonst schluege die Pruefung bei jedem Export ohne Animationen an.
     */
    fun augmentScene(
        jobId: String,
        hadLights: Boolean,
        hadCameras: Boolean,
        hadMetadata: Boolean
    ): Boolean {
        var found = false
        entries.compute(jobId) { _, existing ->
            if (existing == null) return@compute null
            found = true
            existing.copy(
                expected = existing.expected.copy(
                    hadLights = hadLights,
                    hadCameras = hadCameras,
                    hadMetadata = hadMetadata
                )
            )
        }
        return found
    }

    /** Holt und entfernt die Erwartung — ein Export wird nur einmal geprueft. */
    fun take(jobId: String): ExportFidelity.Expected? = entries.remove(jobId)?.expected

    /**
     * Raeumt abgelaufene Eintraege weg.
     *
     * @return Anzahl der entfernten Eintraege
     */
    fun prune(now: Long): Int {
        var removed = 0
        // Atomar je Eintrag: Der Schnappschuss aus filterValues kann einen
        // Eintrag nennen, den take() inzwischen geholt hat — remove() auf
        // einen frisch erneuerten Eintrag wuerde dann eine gueltige
        // Erwartung loeschen.
        entries.forEach { (key, entry) ->
            if (entry.expiresAt <= now && entries.remove(key, entry)) removed++
        }
        return removed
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
