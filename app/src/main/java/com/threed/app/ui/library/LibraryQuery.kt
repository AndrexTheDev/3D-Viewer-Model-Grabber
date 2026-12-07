package com.threed.app.ui.library

import com.threed.app.data.db.ExtractedModelEntity

/** Sortierung der Bibliothek. Die Beschriftung liefert [com.threed.app.ui.i18n.Strings]. */
enum class SortMode {
    NEWEST, OLDEST, LARGEST, NAME
}

/**
 * Suche und Sortierung der Bibliothek.
 *
 * Vorher stand das als Kette direkt im Screen. Dabei war die Suche nach
 * „komprimiert" **verkehrt herum**: geprüft wurde
 * `"komprimiert".contains(suchbegriff)` — also ob der *Suchbegriff* das
 * Wort enthält, statt ob das *Modell* es ist. Ergebnis: „komprimiert" fand
 * nichts, dafür fand jeder Suchbegriff wie „komp" oder „iert" alle
 * komprimierten Modelle.
 *
 * Ausserdem sucht die Suche jetzt in allen sichtbaren Feldern: Name,
 * Quell-URL, Seiten-URL, Format und — über Schlüsselwörter in beiden
 * Sprachen — der Entpack-Zustand.
 */
object LibraryQuery {

    /**
     * Suchbegriffe, die auf komprimierte Modelle zeigen. Bewusst in beiden
     * Sprachen, weil die Oberfläche umschaltbar ist und ein Nutzer den
     * Begriff aus der jeweils anderen Fassung kennt.
     */
    private val COMPRESSED_TERMS = listOf(
        "komprimiert", "komprimierte", "kompression", "entpackt", "entpacken",
        "draco", "meshopt", "ktx2", "basis",
        "compressed", "compression", "unpacked", "unpack", "decoded"
    )

    private val UNCOMPRESSED_TERMS = listOf(
        "unkomprimiert", "nicht komprimiert", "uncompressed", "plain"
    )

    /** True, wenn [model] zur Sucheingabe passt. */
    fun matches(model: ExtractedModelEntity, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true

        // Direkte Treffer in den sichtbaren Feldern
        if (model.name.contains(needle, ignoreCase = true)) return true
        if (model.sourceUrl.contains(needle, ignoreCase = true)) return true
        if (model.sourcePage.contains(needle, ignoreCase = true)) return true
        if (model.format.contains(needle, ignoreCase = true)) return true
        if (model.extractionSource.contains(needle, ignoreCase = true)) return true
        if (model.generator?.contains(needle, ignoreCase = true) == true) return true
        if (model.compression.contains(needle, ignoreCase = true)) return true

        // Zustands-Schlüsselwörter: die Frage ist, ob das MODELL gemeint ist,
        // nicht ob der Suchbegriff das Wort enthält.
        val lower = needle.lowercase()

        // „unkomprimiert" zuerst prüfen — sonst würde es von
        // „komprimiert" mitgefangen, weil das ein Teilstring ist.
        if (UNCOMPRESSED_TERMS.any { lower.contains(it) }) {
            return model.compression.equals("none", ignoreCase = true) &&
                model.extractionSource != "decoded"
        }
        if (COMPRESSED_TERMS.any { lower.contains(it) }) {
            val compressed = !model.compression.equals("none", ignoreCase = true)
            val unpacked = model.extractionSource == "decoded"
            return compressed || unpacked
        }

        return false
    }

    /** Filtert nach Favoriten und Suche. */
    fun filter(
        models: List<ExtractedModelEntity>,
        query: String,
        favoritesOnly: Boolean
    ): List<ExtractedModelEntity> = models.filter { model ->
        (!favoritesOnly || model.isFavorite) && matches(model, query)
    }

    /** Sortiert eine Liste. [NAME] vergleicht ohne Rücksicht auf Groß-/Kleinschreibung. */
    fun sort(models: List<ExtractedModelEntity>, mode: SortMode): List<ExtractedModelEntity> =
        when (mode) {
            SortMode.NEWEST -> models.sortedByDescending { it.extractedAt }
            SortMode.OLDEST -> models.sortedBy { it.extractedAt }
            SortMode.LARGEST -> models.sortedByDescending { it.sizeBytes }
            SortMode.NAME -> models.sortedBy { it.name.lowercase() }
        }

    /** Vollständiger Durchlauf: filtern, dann sortieren. */
    fun apply(
        models: List<ExtractedModelEntity>,
        query: String,
        favoritesOnly: Boolean,
        mode: SortMode
    ): List<ExtractedModelEntity> = sort(filter(models, query, favoritesOnly), mode)

    /** Summe der Dateigrößen — für die Kopfzeile. */
    fun totalSize(models: List<ExtractedModelEntity>): Long = models.sumOf { it.sizeBytes }
}
