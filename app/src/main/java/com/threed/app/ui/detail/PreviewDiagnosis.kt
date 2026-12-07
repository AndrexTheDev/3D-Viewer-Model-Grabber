package com.threed.app.ui.detail

/**
 * Warum die Vorschau nicht geht.
 *
 * Vorher stand bei jedem Fehlschlag derselbe Satz („Vorschau nicht möglich")
 * mit demselben allgemeinen Hinweis. Fuer den Nutzer ist das der Unterschied
 * zwischen „das Programm kann dieses Format nicht" und „die Datei ist kaputt"
 * — im ersten Fall hilft Exportieren und in einem 3D-Programm oeffnen, im
 * zweiten gar nichts. Diese Stelle benennt die Ursache, so weit sie ohne
 * Laden der Datei feststellbar ist.
 */
object PreviewDiagnosis {

    enum class Cause {
        /** Format, das die Vorschau (Filament/SceneView) nicht laden kann. */
        UNSUPPORTED_FORMAT,

        /**
         * Eine `.gltf`, die auf Buffer und Texturen **neben** sich verweist.
         * Filament laedt nur die JSON und findet die Dateien nicht.
         */
        EXTERNAL_REFERENCES,

        /** Datei ohne Inhalt — Download abgebrochen oder Speicher geleert. */
        EMPTY_FILE,

        /** GLB/glTF, das nach dem, was wir wissen, in Ordnung aussieht. */
        UNKNOWN
    }

    data class Diagnosis(
        val cause: Cause,
        /** Dateiendung des Formats („obj"), fuer die Meldung. */
        val format: String
    )

    /** Formate, die die Vorschau laden kann. */
    val PREVIEWABLE = setOf("glb", "gltf")

    /**
     * @param format gespeichertes Format (`glb`, `gltf`, `obj`, …)
     * @param sizeBytes Groesse der Datei
     * @param isGlbHeader ob die Bytes mit dem GLB-Magic beginnen
     */
    fun of(format: String, sizeBytes: Long, isGlbHeader: Boolean): Diagnosis {
        val clean = format.lowercase().ifBlank { "unbekannt" }
        return when {
            sizeBytes <= 0 -> Diagnosis(Cause.EMPTY_FILE, clean)
            // Ein als "gltf" gespeicherter Eintrag, dessen Bytes kein GLB sind,
            // ist genau der Fall aus der Extraktion: die JSON ohne ihre
            // Geschwisterdateien.
            clean == "gltf" && !isGlbHeader -> Diagnosis(Cause.EXTERNAL_REFERENCES, clean)
            clean !in PREVIEWABLE -> Diagnosis(Cause.UNSUPPORTED_FORMAT, clean)
            else -> Diagnosis(Cause.UNKNOWN, clean)
        }
    }
}
