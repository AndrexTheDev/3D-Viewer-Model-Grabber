package com.threed.app.ui.i18n

/**
 * Fehlertexte aus der Extraktionsschicht, uebersetzt.
 *
 * Warum das nicht direkt in [Strings] steht: Die Meldungen entstehen weit
 * unterhalb der Oberflaeche (in `JsBridge`, `ExtractorWebViewClient`,
 * `CompressedModelReader`, `GlbBuilder`), wo es kein `Strings`-Objekt gibt
 * und auch keins hingehört — diese Schichten kennen keine Sprache. Sie
 * kannten bisher aber *nur Deutsch*: Die Meldung stand als deutsches
 * Literal im Code, wurde an die Oberflaeche gereicht und dort unveraendert
 * angezeigt. Wer die App auf Englisch gestellt hatte, bekam an dieser
 * Stelle weiter Deutsch.
 *
 * Der Weg ist deshalb: Die Schicht meldet, **was** passiert ist (ein
 * [Kind]), die Oberflaeche entscheidet, **wie** sie es sagt. Details
 * (Grenzwerte, Dateinamen, Zahlen) reisen als Argumente mit und werden
 * erst in der Sprache zusammengesetzt.
 *
 * Geprüft wird die Vollstaendigkeit in `StringsParityTest`: Ein neuer Fall
 * ohne Text in beiden Sprachen laesst den Test fallen.
 */
object BridgeMessages {

    /** Was in der Extraktionsschicht passiert ist. */
    enum class Kind {
        /** Antwort ohne verwertbares Modell (kein 3D-Inhalt). */
        NOT_A_MODEL,

        /** Der Szene-Export ist kein gueltiges GLB. */
        EXPORT_NOT_GLB,

        /** Der Szene-Export wurde nicht abgeschlossen. */
        EXPORT_INCOMPLETE,

        /** Exportgroesse ueberschritten. */
        EXPORT_TOO_LARGE,

        /** Eingestelltes Modellgroessenlimit ueberschritten. */
        MODEL_TOO_LARGE,

        /** Seite eines Login-Anbieters wurde im echten Browser geoeffnet. */
        LOGIN_IN_BROWSER,

        /** Seite verlangt einen echten Browser (403 / disallowed_useragent). */
        NEEDS_REAL_BROWSER,

        /** Netzwerkfehler beim Laden der Seite. */
        PAGE_LOAD_FAILED,

        /** Ungueltige Geometrie im Hook-Payload. */
        INVALID_GEOMETRY,

        /** glTF braucht Begleitdateien (.bin, Texturen), die nicht kamen. */
        GLTF_MISSING_SIBLINGS,

        /** Speichern ist gescheitert (mit Ursache). */
        SAVE_FAILED,

        /** WebGL-Puffer ergaben kein gueltiges GLB. */
        WEBGL_BUILD_FAILED,

        /** WebGL-Export ist gescheitert (mit Ursache). */
        WEBGL_FAILED,

        /**
         * Eine Exportstufe gibt es auf dieser Seite nicht (Kapitel 104).
         *
         * Gemessen: `unavailable` fiel in den else-Zweig der Stufenkette, die
         * weiterlief und am Ende "Keine exportierbare Szene gefunden" meldete
         * — obwohl die Seite nur eine aeltere Fassung des Skripts hatte.
         *
         * Eigener Fall statt WEBGL_FAILED mit Text: Diese Schicht kennt
         * keine Sprache (siehe pushMessage), ein Grund-String waere wieder
         * eine deutsche Zeile mitten in der Uebersetzung.
         */
        STAGE_UNAVAILABLE,

        /** Datei gespeichert, aber Animationen fehlen. */
        SAVED_WITHOUT_ANIMATION,

        /** Zu viele gleichzeitige Szene-Exporte. */
        EXPORT_BUSY,

        /** Export konnte nicht begonnen werden. */
        EXPORT_NOT_STARTED,

        /** Uebertragung eines Export-Chunks ist gescheitert. */
        EXPORT_CHUNK_FAILED,

        /** Keine exportierbare Szene auf der Seite. */
        NO_SCENE_FOUND,

        /**
         * Der WebGL-Recorder hat keinen einzigen Puffer gesehen (Kapitel 103).
         *
         * Eigene Meldung, weil der Rat ein anderer ist als bei NO_SCENE_FOUND:
         * Die Seite zeichnet, aber die Aufzeichnung hat nichts mitbekommen —
         * das passiert, bevor das Modell geladen ist, oder wenn der Viewer
         * seine Puffer in einem iframe anlegt.
         */
        NO_BUFFERS,

        /**
         * Derselbe Zeichenaufruf mehrfach (Kapitel 98).
         *
         * Ein Schattenpass zeichnet jedes Mesh ein zweites Mal. Der Recorder
         * fasst die Aufrufe zusammen und haengt die Indizes doppelt an — die
         * Datei enthaelt deckungsgleiche Flaechen. Sie ist nicht kaputt, aber
         * groesser als noetig und in der Vorschau flimmernd.
         */
        WEBGL_REPEATED_DRAWS,

        /**
         * Eine Szene war da, aber ohne Flaechen (Kapitel 97).
         *
         * Der Befund: Der Recorder liefert fuer ein reines Punktwolken-Modell
         * `no-geometry` — korrekt, Punkte lassen sich nicht als Dreiecke
         * schreiben. Die Stufenkette wertete das aber wie "keine Szene" und
         * meldete am Ende "Keine exportierbare Szene gefunden". Das ist eine
         * falsche Diagnose: Die Szene existiert, sie besteht nur aus Punkten.
         * Wer danach die Seite neu laedt, sucht an der falschen Stelle.
         */
        NO_SURFACES_FOUND,

        /** glTF mit Begleitdateien wurde zu einem GLB gepackt. */
        GLTF_PACKED,

        /**
         * Beim Zusammenfuehren der WebGL-Puffer sind Dreiecke weggefallen,
         * weil sie auf nicht vorhandene Vertices zeigten. Detail: Anzahl.
         */
        WEBGL_DROPPED_TRIANGLES,

        /**
         * Linien, die auf nicht vorhandene Vertices zeigten und beim Bauen
         * der GLB entfernt wurden. Detail: Anzahl.
         *
         * Der Befund (Kapitel 128): Kapitel 127 hatte die Pruefung fuer
         * Linien-Indizes eingebaut und das Ergebnis in
         * `HookResult.invalidIndexLines` gelegt — gelesen hat es niemand.
         * Dieselbe Luecke, die Kapitel 127 bei den Dreiecken geschlossen
         * hatte, nur eine Ebene hoeher: Der Wert entstand und versickerte.
         * Ein Drahtgitter mit fehlenden Linien sah damit vollstaendig aus.
         */
        WEBGL_DROPPED_LINES,

        /**
         * Beim Aufzeichnen der WebGL-Puffer sind Zeichenaufrufe
         * weggefallen, weil das Limit erreicht war. Jeder entspricht einem
         * Mesh, das in der Datei fehlt. Detail: Anzahl.
         *
         * Der Befund: Der Zaehler war im Skript vorhanden, wurde aber nie
         * uebertragen — ein Export mit 256 statt 300 Meshes sah wie ein
         * vollstaendiger aus.
         */
        WEBGL_SKIPPED_MESHES,

        /**
         * Gezeichnete Linien und Punkte, die nicht zu Dreiecken wurden.
         * Detail: Anzahl.
         *
         * Der Befund: Der Zaehler lief im Skript mit, erreichte den Payload
         * aber nie. Ein Liniennetz ergab eine leere Datei ohne Erklaerung.
         */
        WEBGL_SKIPPED_PRIMITIVES,

        /**
         * Die Aufzeichnung hat die Groessengrenze erreicht; ein Teil des
         * Modells fehlt. Detail: verworfene Megabytes.
         *
         * Der Befund: Bei teilweiser Ueberschreitung schwieg der Export —
         * ein unvollstaendiges Modell sah vollstaendig aus.
         */
        WEBGL_PAYLOAD_TRUNCATED,

        /**
         * Die Szene zeichnet Kopien per Instanzierung; der Export enthaelt
         * die Form nur einmal. Detail: Anzahl der Instanzen.
         *
         * Der Befund: `instanceCount` stand im Payload, wurde aber nie
         * gelesen — ein instanzierter Aufruf mit 2 Instanzen ergab ein
         * Modell mit einer.
         */
        WEBGL_INSTANCES_FLATTENED,

        /**
         * Vollbild-Quads, die als Blit-Schritt erkannt und verworfen
         * wurden. Detail: Anzahl.
         *
         * Der Befund: Der Filter lief, der Zaehler kam aber nie an. Nach
         * der Maximalfidelity-Vorgabe muss ein Filter sichtbar sein.
         */
        WEBGL_FILTERED_QUADS,

        /** Die Textur liess sich nicht lesen (CORS-Sperre des Canvas). */
        WEBGL_TEXTURE_BLOCKED,

        /**
         * Komprimierte Textur-Uploads (ETC2, ASTC, S3TC). Detail: Anzahl.
         *
         * Der Befund: `compressedTexImage2D` war nicht angehaengt, die
         * Dokumentation behauptete eine Meldung, die es nicht gab.
         */
        WEBGL_COMPRESSED_TEXTURES,

        /** Anzahlgrenze: Puffer, die nicht mehr aufgezeichnet wurden. */
        WEBGL_DROPPED_BUFFERS,

        /** Attribute, die nur ein Teil der Einheiten hatte. */
        WEBGL_DROPPED_ATTRIBUTES,

        /**
         * JOINTS_0/WEIGHTS_0 lagen im Puffer und kamen nicht ins GLB.
         * Getrennt von [WEBGL_DROPPED_ATTRIBUTES], weil die Ursache eine
         * andere ist (Kapitel 86).
         */
        WEBGL_SKINNING_DROPPED,

        /**
         * Positionswerte, die keine Zahlen waren (NaN/Infinity) und durch 0
         * ersetzt wurden. Getrennt von allen Verlustfeldern, weil hier
         * nichts weggefallen ist — die Zahl war schon vorher keine.
         */
        WEBGL_NON_FINITE,

        /**
         * Kapitel 112: Normale, die ein Nullvektor war. Nicht reparierbar —
         * ein Nullvektor hat keine Richtung. Getrennt von
         * [WEBGL_NON_FINITE], weil die Quelle eine andere ist: Die Zahl war
         * gueltig, nur die Richtung fehlt.
         */
        WEBGL_ZERO_NORMALS,

        /**
         * Kapitel 114: Vertexfarben ausserhalb [0,1], die beim Export
         * begrenzt wurden. glTF verlangt den Bereich ("MUST be clamped");
         * ein Wert wie 255 erscheint sonst je nach Betrachter weiss.
         */
        WEBGL_CLAMPED_COLORS,

        /**
         * Kapitel 115: Der Renderer-Prozess der WebView ist gestorben.
         * Wert: "crash" oder "memory" — die Unterscheidung ist fuer den
         * Nutzer relevant ("Absturz" vs. "zu wenig Speicher").
         */
        RENDERER_GONE,

        /**
         * Kapitel 116: Die Seite wurde nicht geladen. Wert: der Fall aus
         * [com.threed.app.extraction.LoadFailure] plus optionaler Fachjargon.
         * Eigener Kind statt PAGE_LOAD_FAILED, weil der bisherige Weg genau
         * die rohe, systemsprachliche Beschreibung durchreichte.
         */
        LOAD_FAILURE,

        /**
         * Kapitel 117: Exporte wurden abgebrochen, weil der Nutzer den
         * Browser verlassen hat. Wert: Anzahl der abgebrochenen Exporte.
         */
        EXPORTS_ABANDONED
    }

    /** Praefix, mit dem die Extraktionsschicht einen Fall kodiert. */
    const val PREFIX = "bridge:"

    /**
     * Kodiert einen Fall fuer die Uebergabe an die Oberflaeche.
     *
     * Die Extraktionsschicht hat kein `Strings`-Objekt (und soll keins
     * haben — sie kennt keine Sprache). Sie reicht deshalb nur den Fall
     * weiter.
     */
    fun encode(kind: Kind, value: String = ""): String = "$PREFIX${kind.name}:$value"

    /**
     * Loest eine Meldung in Text auf.
     *
     * Unbekannte Texte (z. B. von der Seite selbst) bleiben unveraendert:
     * Sie stammen nicht von der App und werden nicht uebersetzt.
     *
     * @param message kodierter Fall oder beliebiger Text
     */
    fun localize(message: String, t: Strings): String {
        if (message.startsWith(PAGE_LOAD_FAILED_PREFIX)) {
            return text(
                Kind.PAGE_LOAD_FAILED,
                value = message.removePrefix(PAGE_LOAD_FAILED_PREFIX),
                t = t
            )
        }
        if (!message.startsWith(PREFIX)) return message
        val rest = message.removePrefix(PREFIX)
        val name = rest.substringBefore(':')
        val value = rest.substringAfter(':', "")
        val kind = runCatching { Kind.valueOf(name) }.getOrNull() ?: return message
        return text(kind, value, t)
    }

    /** Eigener Praefix, weil hier nur ein Detail und kein Fall reist. */
    private const val PAGE_LOAD_FAILED_PREFIX = "page-load-failed:"

    /** Kodiert einen Seitenladefehler samt Detail. */
    fun encodePageLoadFailed(detail: String): String = "$PAGE_LOAD_FAILED_PREFIX$detail"

    /**
     * Kapitel 116: Kodiert einen Ladefall samt optionalem Fachjargon.
     *
     * Das Detail landet nur bei [Kind.LOAD_FAILURE] mit Fall `UNKNOWN` im
     * Text — bei allen anderen Faellen weiss die Meldung schon, was zu tun
     * ist, und der Jargon wuerde nur stoeren.
     */
    fun encodeLoadFailure(failure: String, detail: String): String =
        encode(Kind.LOAD_FAILURE, failure + "|" + detail)

    /**
     * Was beim Export verloren ging, in Worten.
     *
     * [ExportFidelity] liefert nur die Kennung — es weiss nicht, in welcher
     * Sprache die Oberflaeche steht.
     */
    fun lostText(what: String, t: Strings): String = when (what) {
        "ANIMATIONS_AND_RIGGING" -> t.bridgeLostAnimationAndRigging
        "ANIMATIONS_ONLY" -> t.bridgeLostAnimationsOnly
        "RIGGING_ONLY" -> t.bridgeLostRiggingOnly
        "MATERIALS_ONLY" -> t.bridgeLostMaterialsOnly
        "TEXTURES_ONLY" -> t.bridgeLostTexturesOnly
        "MORPHS_ONLY" -> t.bridgeLostMorphsOnly
        "LIGHTS_ONLY" -> t.bridgeLostLightsOnly
        "CAMERAS_ONLY" -> t.bridgeLostCamerasOnly
        "METADATA_ONLY" -> t.bridgeLostMetadataOnly
        "ANIMATIONS_AND_MATERIALS" -> t.bridgeLostAnimationsAndMaterials
        else -> what
    }

    /** Trenner, mit dem mehrere Verlust-Kennungen in einem Wert reisen. */
    const val LOST_SEPARATOR = "|"

    /**
     * Mehrere Verlust-Kennungen als EIN Satz — in der Reihenfolge, in der sie
     * kommen (die schwersten zuerst, so liefert es [ExportFidelity]).
     *
     * Der Befund (Kapitel 161): Die Extraktionsschicht schickte je Verlust
     * eine eigene Meldung. Die Oberflaeche zeigt aber immer nur die letzte —
     * und das war der unwichtigste Verlust. Gemessen an
     * `ExportFidelity.check` sind acht gleichzeitig moeglich; von fuenf
     * gemeldeten kam also der falsche an, die uebrigen drei fielen ganz weg.
     *
     * Ein einzelner Wert bleibt unveraendert: `lostText` faellt dafuer durch.
     */
    fun lostTextOf(value: String, t: Strings): String =
        value.split(LOST_SEPARATOR)
            .filter { it.isNotBlank() }
            .joinToString(", ") { lostText(it.trim(), t) }

    /**
     * Uebersetzte Meldung.
     *
     * @param kind was passiert ist
     * @param value Detail: Grenzwert in MB, Dateiname, Anzahl — was der Fall braucht
     * @param format Dateiendung (bei [Kind.NOT_A_MODEL] ungenutzt)
     */
    fun text(kind: Kind, value: String = "", t: Strings = StringsEn): String =
        when (kind) {
            Kind.NOT_A_MODEL -> t.bridgeNotAModel
            Kind.EXPORT_NOT_GLB -> t.bridgeExportNotGlb
            Kind.EXPORT_INCOMPLETE -> t.bridgeExportIncomplete
            Kind.EXPORT_TOO_LARGE -> t.bridgeExportTooLargeFmt(value)
            Kind.MODEL_TOO_LARGE -> t.bridgeModelTooLargeFmt(value)
            Kind.LOGIN_IN_BROWSER -> t.bridgeLoginInBrowser
            Kind.NEEDS_REAL_BROWSER -> t.bridgeNeedsRealBrowser
            Kind.PAGE_LOAD_FAILED ->
                if (value.isBlank()) t.bridgeLoadFailed else t.bridgeLoadFailedFmt(value)
            Kind.INVALID_GEOMETRY -> t.bridgeInvalidGeometryFmt(value)
            Kind.GLTF_MISSING_SIBLINGS -> t.bridgeGltfMissingSiblingsFmt(value)
            Kind.SAVE_FAILED -> t.bridgeSaveFailedFmt(value)
            Kind.WEBGL_BUILD_FAILED -> t.bridgeWebglBuildFailed
            Kind.WEBGL_FAILED -> t.bridgeWebglFailedFmt(value)
            Kind.STAGE_UNAVAILABLE -> t.bridgeStageUnavailable
            Kind.SAVED_WITHOUT_ANIMATION ->
                t.bridgeSavedWithoutAnimationFmt(lostTextOf(value, t))
            Kind.EXPORT_BUSY -> t.bridgeExportBusy
            Kind.EXPORT_NOT_STARTED -> t.bridgeExportNotStarted
            Kind.EXPORT_CHUNK_FAILED -> t.bridgeExportChunkFailedFmt(value)
            Kind.NO_SCENE_FOUND -> t.bridgeNoSceneFound
            Kind.NO_BUFFERS -> t.bridgeNoBuffers
            Kind.NO_SURFACES_FOUND -> t.bridgeNoSurfacesFound
            Kind.WEBGL_REPEATED_DRAWS -> t.bridgeWebglRepeatedDrawsFmt(value.toIntOrNull() ?: 0)
            Kind.GLTF_PACKED -> t.gltfPackedFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_DROPPED_TRIANGLES ->
                t.bridgeWebglDroppedTrianglesFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_DROPPED_LINES ->
                t.bridgeWebglDroppedLinesFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_SKIPPED_MESHES ->
                t.bridgeWebglSkippedMeshesFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_SKIPPED_PRIMITIVES ->
                t.bridgeWebglSkippedPrimitivesFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_PAYLOAD_TRUNCATED ->
                // Wert ist die Menge in BYTES; die Einheit waehlt der Text
                // (Kapitel 100). Vorher rundete die Bruecke auf ganze MB und
                // machte aus 54 KB "1 MB".
                t.bridgeWebglPayloadTruncatedFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_INSTANCES_FLATTENED ->
                t.bridgeWebglInstancesFlattenedFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_FILTERED_QUADS ->
                t.bridgeWebglFilteredQuadsFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_TEXTURE_BLOCKED -> t.bridgeWebglTextureBlocked
            Kind.WEBGL_DROPPED_BUFFERS ->
                // Zwei Zahlen in einem Wert, durch '|' getrennt: Puffer und
                // Bytes. Der Wert kommt von der Bruecke, nicht vom Nutzer.
                t.bridgeWebglDroppedBuffersFmt(
                    value.substringBefore('|').toIntOrNull() ?: 0,
                    value.substringAfter('|', "0").toIntOrNull() ?: 0
                )
            Kind.WEBGL_DROPPED_ATTRIBUTES ->
                t.bridgeWebglDroppedAttributesFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_SKINNING_DROPPED ->
                t.bridgeWebglSkinningDroppedFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_NON_FINITE ->
                t.bridgeWebglNonFiniteFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_ZERO_NORMALS ->
                t.bridgeWebglZeroNormalsFmt(value.toIntOrNull() ?: 0)
            Kind.WEBGL_CLAMPED_COLORS ->
                t.bridgeWebglClampedColorsFmt(value.toIntOrNull() ?: 0)
            Kind.RENDERER_GONE ->
                if (value == "memory") t.rendererGoneMemory()
                else t.rendererGoneCrash()
            Kind.EXPORTS_ABANDONED ->
                t.bridgeExportsAbandonedFmt(value.toIntOrNull() ?: 0)
            Kind.LOAD_FAILURE -> {
                // Der Wert reist als "FALL|detail" — das Detail ist der rohe
                // WebView-Text und wird nur bei UNKNOWN angehaengt.
                val fall = value.substringBefore('|')
                val detail = value.substringAfter('|', "").trim()
                when (fall) {
                    "OFFLINE" -> t.loadFailureOffline()
                    "HOST_NOT_FOUND" -> t.loadFailureHostNotFound()
                    "CONNECTION" -> t.loadFailureConnection()
                    "TIMEOUT" -> t.loadFailureTimeout()
                    "BAD_URL" -> t.loadFailureBadUrl()
                    "UNSUPPORTED_SCHEME" -> t.loadFailureUnsupportedScheme()
                    "REDIRECT_LOOP" -> t.loadFailureRedirectLoop()
                    "AUTHENTICATION" -> t.loadFailureAuthentication()
                    "TOO_MANY_REQUESTS" -> t.loadFailureTooManyRequests()
                    else ->
                        if (detail.isBlank()) t.bridgeLoadFailed
                        else t.bridgeLoadFailedFmt(detail)
                }
            }
            Kind.WEBGL_COMPRESSED_TEXTURES ->
                t.bridgeWebglCompressedTexturesFmt(value.toIntOrNull() ?: 0)
        }
}
