package com.threed.app.data

import com.threed.app.data.db.ExtractedModelEntity
import java.io.File

/**
 * Eine Datenbankzeile beschreibt nur dann ein gespeichertes Modell, wenn ihr
 * Pfad auf eine Datei zeigt. Die Datenbank kann nach externem Dateiverlust
 * (oder einem abgebrochenen Aufraeumlauf) noch einen alten Verweis enthalten.
 */
internal object ModelFilePresence {

    /**
     * Eine Zeile ohne Datei darf in keiner aus der Bibliothek abgeleiteten
     * Anzeige als gespeichert gelten.
     */
    fun existing(
        models: List<ExtractedModelEntity>,
        isFile: (String) -> Boolean = { File(it).isFile }
    ): List<ExtractedModelEntity> = models.filter { isFile(it.filePath) }

    fun isPresent(path: String, isFile: (String) -> Boolean = { File(it).isFile }): Boolean =
        isFile(path)
}
