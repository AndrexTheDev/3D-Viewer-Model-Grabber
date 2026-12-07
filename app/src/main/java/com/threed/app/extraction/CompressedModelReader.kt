package com.threed.app.extraction

/**
 * Erkennt und behandelt komprimierte („verschlüsselte") GLB-Dateien.
 *
 * In der Praxis sind 3D-Modelle fast nie wirklich verschlüsselt, sondern
 * **komprimiert**. Ein GLB kann Geometrie und Texturen in drei verbreiteten,
 * offenen Verfahren gepackt haben:
 *
 *  | Erweiterung                  | Was komprimiert wird               | Decoder (frei) |
 *  |------------------------------|------------------------------------|----------------|
 *  | KHR_draco_mesh_compression   | Dreiecksgeometrie                  | Draco (Apache 2.0) |
 *  | EXT_meshopt_compression      | alle Buffer (Geometrie, Animation) | meshoptimizer (MIT) |
 *  | KHR_meshopt_compression      | dito (Release Candidate)           | meshoptimizer (MIT) |
 *  | KHR_texture_basisu           | Texturen als KTX2/Basis            | Basis Universal (Apache 2.0) |
 *
 * Ohne Decoder zeigt ein Viewer entweder nichts oder nur ein graues Modell.
 * Für „saubere" Ergebnisse muss ThreeD diese Verfahren **auflösen** und ein
 * unkomprimiertes GLB schreiben — dieses GLB lädt dann in jedem Programm
 * (Blender, Windows-3D-Viewer, Godot, …).
 *
 * Das Entpacken selbst passiert in JavaScript (Three.js-Loader, siehe
 * assets/js/vendor/three_bundle.js), weil die Decoder dort als WASM
 * vorliegen. Diese Klasse entscheidet nur, was zu tun ist, und liefert
 * die Diagnose für die Oberfläche.
 */
object CompressedModelReader {

    /** Ergebnis der Analyse einer GLB-Datei. */
    data class Analysis(
        val extensionsUsed: List<String> = emptyList(),
        val extensionsRequired: List<String> = emptyList(),
        val compression: Compression = Compression.NONE,
        val needsDecoding: Boolean = false,
        /** Klartext-Beschreibung für die Oberfläche */
        val summary: String = ""
    )

    enum class Compression {
        NONE,
        DRACO,
        MESHOPT,
        KTX2,
        MIXED
    }

    /**
     * Analysiert die Kompression anhand der GLB-Extensions.
     * (Der Aufrufer hat Header/JSON bereits geparst — siehe GlbParser.)
     */
    fun analyze(extensionsUsed: List<String>, extensionsRequired: List<String>): Analysis {
        val all = (extensionsUsed + extensionsRequired).distinct()

        val hasDraco = all.any { it.contains("draco", ignoreCase = true) }
        val hasMeshopt = all.any { it.contains("meshopt", ignoreCase = true) }
        val hasKtx2 = all.any { it.contains("basis", ignoreCase = true) }

        val kinds = listOf(hasDraco, hasMeshopt, hasKtx2).count { it }
        val compression = when {
            kinds > 1 -> Compression.MIXED
            hasDraco -> Compression.DRACO
            hasMeshopt -> Compression.MESHOPT
            hasKtx2 -> Compression.KTX2
            else -> Compression.NONE
        }

        val summary = when (compression) {
            Compression.NONE -> "Nicht komprimiert"
            Compression.DRACO -> "Geometrie mit Draco komprimiert"
            Compression.MESHOPT -> "Buffer mit meshoptimizer komprimiert"
            Compression.KTX2 -> "Texturen als KTX2/Basis komprimiert"
            Compression.MIXED -> "Mehrere Verfahren kombiniert"
        }

        return Analysis(
            extensionsUsed = extensionsUsed,
            extensionsRequired = extensionsRequired,
            compression = compression,
            needsDecoding = compression != Compression.NONE,
            summary = summary
        )
    }

    /**
     * Wie das Modell behandelt werden soll.
     */
    enum class Action {
        /** Direkt speichern — nichts zu entpacken. */
        SAVE_AS_IS,
        /** Im WebView mit Three.js entpacken und unkomprimiert neu schreiben. */
        DECODE_IN_WEBVIEW,
        /** Nur speichern, aber den Nutzer auf fehlende Decoder hinweisen. */
        SAVE_WITH_WARNING
    }

    fun decide(analysis: Analysis, canDecodeInWebView: Boolean): Action = when {
        !analysis.needsDecoding -> Action.SAVE_AS_IS
        canDecodeInWebView -> Action.DECODE_IN_WEBVIEW
        else -> Action.SAVE_WITH_WARNING
    }

    /**
     * Hinweistext für die Oberfläche.
     *
     * Bewusst als reine Funktion, damit sie ohne Android testbar ist.
     */
    fun userHint(analysis: Analysis, action: Action, decoded: Boolean): String = when {
        !analysis.needsDecoding ->
            "Modell gespeichert (nicht komprimiert)."

        action == Action.DECODE_IN_WEBVIEW && decoded ->
            "Modell entpackt und gespeichert — lädt jetzt in jedem 3D-Programm."

        action == Action.DECODE_IN_WEBVIEW && !decoded ->
            "Modell gespeichert, Entpacken war aber nicht möglich. " +
                "Das Original bleibt erhalten; für die Anzeige wird ein " +
                "Programm mit Decoder-Unterstützung benötigt."

        else ->
            "Modell gespeichert (${analysis.summary}). " +
                "Zum Anzeigen wird ein Programm mit Decoder-Unterstützung benötigt."
    }

    /** Dateinamen-Zusatz für entpackte Modelle. */
    fun decodedFileName(original: String): String {
        val base = original.substringBeforeLast('.', original)
        return "$base-decode.glb"
    }
}
