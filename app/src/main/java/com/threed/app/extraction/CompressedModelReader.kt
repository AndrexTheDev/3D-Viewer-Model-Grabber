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
        /**
         * Kapitel 144: Braucht die Datei wirklich einen Decoder zum Oeffnen?
         *
         * Nur eine Erweiterung in `extensionsRequired` heisst das. Steht sie
         * bloss in `extensionsUsed`, darf ein Leser sie ignorieren — die
         * Datei oeffnet dann ueberall, nur mit weniger Details.
         *
         * Der Unterschied ist in [GlbParser] dokumentiert, ging hier aber
         * verloren: [needsDecoding] mischt beide Listen. Die Oberflaeche
         * meldete deshalb auch fuer eine Datei, die in jedem Viewer oeffnet,
         * "die Datei braucht zum Oeffnen noch einen Decoder".
         */
        val decoderRequired: Boolean = false,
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

        val hasDraco = all.any { isDraco(it) }
        val hasMeshopt = all.any { isMeshopt(it) }
        val hasKtx2 = all.any { isKtx2(it) }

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
            decoderRequired = isDecoderRequired(extensionsRequired),
            summary = summary
        )
    }

    /*
     * Kapitel 144: Die drei Erkenner stehen einmal da und werden von beiden
     * Seiten benutzt — von der Einordnung der Kompression und von der Frage,
     * ob ein Decoder Pflicht ist. Vorher haette jede Aenderung an der Liste
     * der Namen an zwei Stellen nachgezogen werden muessen.
     */
    private fun isDraco(name: String) = name.contains("draco", ignoreCase = true)

    private fun isMeshopt(name: String) = name.contains("meshopt", ignoreCase = true)

    private fun isKtx2(name: String) =
        name.contains("basis", ignoreCase = true) || name.contains("ktx2", ignoreCase = true)

    /**
     * Steht eine Kompressions-Erweiterung in `extensionsRequired`?
     *
     * Kapitel 144: `extensionsRequired` ist die einzige Liste, die einen
     * Leser bindet. Was nur in `extensionsUsed` steht, darf ignoriert
     * werden — so steht es in der glTF-Spezifikation und so ist es in
     * [GlbParser] beschrieben.
     */
    private fun isDecoderRequired(required: List<String>): Boolean =
        required.any { isDraco(it) || isMeshopt(it) || isKtx2(it) }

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
     * Einordnung fuer die Oberflaeche: muss ueberhaupt entpackt werden?
     *
     * Frueher standen hier fertige deutsche Saetze, und in BridgeMessages
     * lagen dazu fuenf Meldungsarten (DECODED_OK, DECODE_FAILED,
     * NEEDS_DECODER, EMPTY_ANIMATION_CHANNELS, TOO_LARGE). Keine davon wurde
     * je gesendet: Der Entpack-Lauf meldet sein Ergebnis ueber den Wartenden
     * in [JsBridge.awaitDecodeResult] und die Oberflaeche uebersetzt ihn
     * selbst (Kapitel 109). Die Saetze und die Meldungsarten sind entfernt;
     * was bleibt, ist diese Einordnung.
     */
    fun needsDecodingHint(analysis: Analysis): Boolean = analysis.needsDecoding

    /** Dateinamen-Zusatz für entpackte Modelle. */
    fun decodedFileName(original: String): String {
        val base = original.substringBeforeLast('.', original)
        return "$base-decode.glb"
    }
}
