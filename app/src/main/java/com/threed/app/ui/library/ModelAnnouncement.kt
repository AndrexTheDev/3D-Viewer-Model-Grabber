package com.threed.app.ui.library

import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.ui.i18n.Strings

/**
 * Text, den ein Screenreader für eine Modellkarte vorliest.
 *
 * Warum das eine eigene, getestete Funktion ist: Eine Karte besteht aus
 * Vorschaubild, Name, Format, Größe, Kompressions-Kennzeichen und
 * Favoriten-Stern. Ohne Zusammenfassung liest TalkBack diese Teile als
 * vier oder fünf Elemente vor — und der Auswahlzustand ist gar nicht
 * hörbar, weil er nur über eine Farbe transportiert wird.
 *
 * Aufbau der Ansage: Name, Format, Größe, Zustand, Markierungen. Die
 * Reihenfolge ist bewusst so: das Wichtigste (welches Modell?) zuerst.
 */
object ModelAnnouncement {

    /**
     * Baut die Ansage.
     *
     * @param selectionMode läuft gerade eine Mehrfachauswahl?
     * @param selected ist dieses Modell markiert?
     * @param sizeText bereits formatierte Größe (sprachabhängig)
     */
    fun describe(
        model: ExtractedModelEntity,
        t: Strings,
        sizeText: String,
        selectionMode: Boolean,
        selected: Boolean
    ): String = buildList {
        add(model.name)
        add(model.format.uppercase())
        add(sizeText)

        if (model.compression != "none") {
            add(t.badgeCompressedFmt(model.compression))
        }
        if (model.extractionSource == "decoded") {
            add(t.badgeUnpacked)
        }
        if (model.isFavorite) {
            add(t.favorite)
        }
        if (selectionMode) {
            add(if (selected) t.selectedSpoken else t.notSelected)
        }
    }.joinToString(", ")
}
