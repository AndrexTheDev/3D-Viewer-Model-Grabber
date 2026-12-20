package com.threed.app.ui.i18n

/**
 * Alle sichtbaren Texte der Oberfläche in beiden Sprachen.
 *
 * Aufbau: Eine Schnittstelle pro Bereich, jede mit `en` und `de`. Ein
 * fehlender Text fällt beim Kompilieren auf, nicht erst auf dem Gerät —
 * das ist der Grund für Interfaces statt einer Map mit Zeichenketten-
 * Schlüsseln (dort wäre ein Tippfehler ein leerer Bildschirm).
 *
 * Regeln für die Texte:
 *  - Englisch ist die Hauptsprache: kurze, direkte Sätze.
 *  - Deutsch ist keine wörtliche Übersetzung, sondern gleichwertig
 *    formuliert (kein „Übersetzungsdeutsch").
 *  - Fehlermeldungen nennen immer, was zu tun ist.
 */
interface Strings {

    // --- Navigation ---------------------------------------------------
    val tabBrowser: String
    val tabLibrary: String
    val tabSettings: String
    val tabHelp: String

    // --- Browser ------------------------------------------------------
    val addressLabel: String
    val addressHint: String
    val back: String
    val forward: String
    val reload: String
    val go: String
    val moreActions: String
    val openInBrowser: String
    val clearCookiesSignOut: String
    val goHome: String
    val extract: String
    val extracting: String
    fun modelsDetectedFmt(n: Int): String
    val detectedModelsTitle: String
    fun detectedOnPageFmt(n: Int): String
    val saveAll: String

    /** Anzeige waehrend eines laufenden Speichervorgangs. */
    val saveDetectedModel: String

    /** Zusatz, wenn ein Vorgang laenger dauert als erwartet. */
    val busyStillRunning: String
    val save: String
    val alreadySaved: String
    fun savingFmt(index: Int, total: Int): String
    fun savedCountFmt(n: Int): String
    fun alreadyPresentCountFmt(n: Int): String
    fun failedCountFmt(n: Int): String
    val nothingToSave: String
    val modelSaved: String
    val alreadyInLibrary: String
    /**
     * Ehrlicher Zwischenstand für eine .gltf, deren Buffer und Texturen als
     * Geschwisterdateien geladen werden mussten.
     */
    fun gltfSiblingsSavingFmt(count: Int): String

    /** Die .gltf wurde samt [count] Geschwisterdateien zu einem GLB gepackt. */
    fun gltfPackedFmt(count: Int): String

    /**
     * Die .gltf braucht Geschwisterdateien, die sich nicht laden liessen.
     * [files] nennt sie.
     */
    fun gltfMissingFmt(files: String): String

    /**
     * Zusammenfassung nach „Alle speichern": nennt bei Fehlschlaegen die
     * haeufigste Ursache statt nur deren Anzahl.
     */
    fun saveFailedSummaryFmt(failed: Int, reason: String): String

    /**
     * Eine einzelne fehlgeschlagene Speicherung mit Grund.
     *
     * Kapitel 109: Beim Sammelspeichern stand der Grund schon dabei, beim
     * einzelnen Modell nicht — dort kam `"Fehler: " + e.message` an, also ein
     * deutscher Satz aus der Datenschicht, auch in der englischen Oberflaeche.
     *
     * `detail` ist ein sprachneutraler Zusatz (Groesse, Statuscode, Typ) und
     * darf leer sein; dann bleibt der Satz ohne Klammer.
     */
    fun saveFailedWithReasonFmt(reason: String, detail: String): String

    /** Grund-Text: Datei zu gross. */
    val saveFailedTooLarge: String

    /** Grund-Text: Server-Fehlerstatus. */
    val saveFailedHttp: String

    /** Grund-Text: Antwort war kein Modell. */
    val saveFailedNotAModel: String

    /** Grund-Text: Netzwerk/Timeout. */
    val saveFailedNetwork: String

    /** Grund-Text: glTF braucht Begleitdateien. */
    val saveFailedMissingSiblings: String

    /** Grund-Text: glTF liess sich nicht umpacken. */
    val saveFailedRepack: String

    /** Grund-Text: unbekannt. */
    val saveFailedUnknown: String
    fun compressedNeedsDecoderFmt(summary: String): String

    /**
     * Kapitel 144: Die Datei ist komprimiert, aber der Decoder ist NICHT
     * Pflicht — sie oeffnet ueberall, nur mit weniger Details. Der Satz darf
     * deshalb nicht behaupten, sie brauche einen Decoder.
     */
    fun compressedOptionalFmt(summary: String): String
    fun unpackingFmt(summary: String): String
    val unpackedOk: String
    val unpackFailed: String
    val unpackTimeout: String
    fun savedOriginalFailedFmt(error: String): String
    fun tooLargeToUnpackFmt(mb: Long): String
    val sceneSaved: String
    val openedInBrowser: String
    val signedOut: String
    val noBrowserFound: String
    fun loadFailedFmt(error: String): String
    val loginNeedsRealBrowser: String
    fun formatAndSourceFmt(format: String, source: String): String

    // --- Library ------------------------------------------------------
    fun libraryTitleFmt(n: Int): String
    val search: String
    val favoritesOnly: String
    val allModels: String
    val sort: String
    val sortNewest: String
    val sortOldest: String
    val sortLargest: String
    val sortName: String
    fun storageLineFmt(count: Int, size: String): String
    val emptyLibrary: String
    val emptyFavorites: String
    val noSearchResults: String
    val selectAll: String
    val selected: String
    fun selectedCountFmt(n: Int): String
    fun deleteSelectionQuestionFmt(n: Int): String
    fun deleteSelectionBodyFmt(n: Int): String
    fun deletedCountFmt(n: Int): String
    val addFavorite: String
    val removeFavorite: String
    val favorite: String
    val notSelected: String
    /** Kleingeschrieben, weil mitten in einer Satz-Ansage gebraucht. */
    val selectedSpoken: String
    val toggleSelection: String
    val startSelection: String
    val openModel: String
    val badgeUnpacked: String
    fun badgeCompressedFmt(name: String): String
    val libraryUnreadable: String
    val libraryUnreadableBody: String
    val retry: String
    val resetLibrary: String
    val resetLibraryQuestion: String
    val resetLibraryBody: String
    val reset: String
    val cancel: String

    // --- Detail -------------------------------------------------------
    val model: String
    val loadingModel: String

    /** Der Eintrag existiert nicht (mehr) — Ueberschrift. */
    val modelMissing: String

    /** Derselbe Fall, mit dem Weg zurueck. */
    val modelMissingBody: String
    val previewUnavailable: String
    val previewUnavailableBody: String

    /** Grund der gescheiterten Vorschau: Format kann die Vorschau nicht. */
    fun previewUnsupportedFmt(format: String): String

    /** Grund: eine .gltf ohne ihre Geschwisterdateien. */
    val previewExternalReferences: String

    /** Grund: Datei ist leer. */
    val previewEmptyFile: String
    val tryAgain: String
    val loadingModelText: String
    val fileMissing: String
    val fileMissingBody: String
    val export: String
    val open: String
    val openWith: String
    val share: String
    val rename: String
    val delete: String
    val deleteQuestion: String
    val deleteBody: String
    val renameTitle: String
    val name: String
    val save_ : String
    fun renamedFmt(name: String): String
    val exportedOk: String
    val exportFailed: String
    /** Konkreter Hinweis: was der Nutzer tun kann. */
    val exportFailedHint: String

    /** Der Speicher ist voll — das ist der haeufigste Grund. */
    val exportNoSpace: String
    /** Android hat das Schreiben abgelehnt, ohne dass der Speicher voll ist. */
    val exportRejected: String
    /** Android 8/9: Berechtigung fuer den Download-Ordner fehlt. */
    val exportPermissionNeeded: String
    /** Die Datei in der Bibliothek ist verschwunden. */
    val exportSourceMissing: String
    val fileGone: String
    val noAppToOpen: String
    val metadata: String

    /**
     * Kapitel 150: Label fuer den `extras`-Block im GLB.
     *
     * Der Befund: Die Zeile benutzte [metadata] — dieselbe Zeichenkette wie
     * die Ueberschrift des Abschnitts. Auf dem Schirm stand "Metadaten" als
     * Titel und "Metadaten: Ja" als Zeile darunter, mit zwei verschiedenen
     * Bedeutungen.
     */
    val extrasBlock: String
    val format: String
    val size: String
    val source: String
    val page: String
    val extraction: String
    val vertices: String
    val triangles: String
    val meshes: String

    /** Punktwolken (`mode: 0`) — keine Flaechen. */
    val points: String

    /** Linien (`mode: 1..3`) — Kanten statt Flaechen. */
    val lines: String
    val nodes: String
    val materials: String
    val textures: String
    val embeddedImages: String
    val animations: String
    fun animationCountFmt(count: Int): String
    val animationRigging: String
    val animationRiggedPoseOnly: String
    val animationBlendshapesOnly: String
    val animationStatic: String
    val animationPoseOnly: String
    fun animationPoseOnlyJointsFmt(joints: Int): String
    fun animationBlendshapesCountFmt(count: Int): String
    val animationPathTranslation: String
    val animationPathRotation: String
    val animationPathScale: String
    val animationPathWeights: String
    val animationDuration: String
    val animationPaths: String
    val animationChannels: String
    val animationPlay: String
    val animationStop: String
    /** Kurzhinweis in der Vorschau, wenn nichts abzuspielen ist. */
    val animationPoseOnlyShort: String
    val skins: String
    val morphTargets: String
    val compression: String
    val compressionNone: String
    val compressionUnpacked: String
    fun compressionOriginalFmt(name: String): String
    val lights: String
    val cameras: String
    val gltfVersion: String
    val generator: String
    val copyright: String
    val extensions: String

    /** Erforderliche glTF-Erweiterungen (ohne sie ist das Modell nicht darstellbar). */
    val extensionsRequired: String
    val yes: String
    val no: String

    // --- Settings -----------------------------------------------------
    val settingsTitle: String
    val strategies: String
    val sceneExportLabel: String
    val sceneExportDesc: String
    val webGlLabel: String
    val webGlDesc: String
    val networkLabel: String
    val networkDesc: String
    val jsHookLabel: String
    val jsHookDesc: String
    val decodeLabel: String
    val decodeDesc: String
    val domScanLabel: String
    val domScanDesc: String
    val downloads: String
    val timeoutLabel: String
    val timeoutUnlimited: String
    fun timeoutFmt(seconds: Int): String
    val maxSizeLabel: String
    val maxSizeUnlimited: String
    fun maxSizeFmt(mb: Int): String
    val maxSizeHint: String
    val storage: String
    fun storedFmt(info: String): String
    val refresh: String
    val cleanup: String
    fun cleanupResultFmt(n: Int): String
    val cleanupNothing: String
    val browserStart: String
    val browserStartDesc: String
    val startUrlLabel: String
    val searchEngineLabel: String
    val searchEngineHint: String
    val resetToDefault: String
    val language: String
    val languageDesc: String
    val browserAndLogin: String
    val browserAndLoginBody: String
    val about: String
    val aboutBody: String
    val showIntroAgain: String
    val introReset: String

    // --- Legal notice -------------------------------------------------
    val legalTitle: String
    val legalAccept: String
    val legalBody: String

    // --- Help ---------------------------------------------------------
    val helpTitle: String
    val helpIntro: String
    val helpStartWizard: String
    val helpSearch: String
    val helpNoResults: String
    val helpSectionQuickStart: String
    val helpSectionExtraction: String
    val helpSectionCompressed: String
    val helpSectionLogin: String
    val helpSectionLibrary: String
    val helpSectionSettings: String
    val helpSectionProblems: String
    val helpSectionLegal: String
    val helpSectionGlossary: String
    /** Überschrift, wenn nach einem Bindestrich-Wort gesucht wird */
    val helpSectionShortcuts: String
    val helpBodyShortcuts: String
    val helpBodyQuickStart: String
    val helpBodyExtraction: String
    val helpBodyCompressed: String
    val helpBodyLogin: String
    val helpBodyLibrary: String
    val helpBodySettings: String
    val helpBodyProblems: String
    val helpBodyLegal: String
    val helpBodyGlossary: String

    // --- Wizard -------------------------------------------------------
    val wizardSkip: String
    val wizardBack: String
    val wizardNext: String
    val wizardDone: String
    fun wizardStepFmt(step: Int, total: Int): String
    val wizardWelcomeTitle: String
    val wizardWelcomeBody: String
    val wizardLegalTitle: String
    val wizardLegalBody: String
    val wizardLanguageTitle: String
    val wizardLanguageBody: String
    val wizardBrowserTitle: String
    val wizardBrowserBody: String
    val wizardExtractTitle: String
    val wizardExtractBody: String
    val wizardCompressedTitle: String
    val wizardCompressedBody: String
    val wizardLoginTitle: String
    val wizardLoginBody: String
    val wizardFinishTitle: String
    val wizardFinishBody: String

    // --- Meldungen aus der Extraktionsschicht (siehe BridgeMessages) ---
    // Diese Texte entstehen tief im Code, wo es keine Sprache gibt. Sie
    // werden dort nur als Fall gemeldet und hier formuliert — vorher
    // standen sie als deutsche Literale im Code und blieben auch dann
    // deutsch, wenn die App auf Englisch stand.

    val bridgeNotAModel: String
    val bridgeExportNotGlb: String
    val bridgeExportIncomplete: String
    fun bridgeExportTooLargeFmt(limitMb: String): String
    fun bridgeModelTooLargeFmt(limit: String): String
    val bridgeLoginInBrowser: String
    val bridgeNeedsRealBrowser: String
    val bridgeLoadFailed: String
    fun bridgeLoadFailedFmt(detail: String): String
    fun bridgeInvalidGeometryFmt(count: String): String

    // --- Auffaelligkeiten des Modells (Datenfehler der Quelle) ---
    val warnFixedMatrix: String
    val warnEmptyChannels: String
    fun warnEmptyChannelsCount(count: Int): String

    /** Kapitel 145: Animationskanaele, deren Zielknoten fehlt. */
    val warnMissingTargetNode: String
    fun warnMissingTargetNodeCount(count: Int): String
    val warnSkinNoJoints: String
    val warnSkinMissingJoint: String
    val warnSkinNoBindPose: String

    /** Ueberschrift ueber der Liste der Auffaelligkeiten. */
    val warningsTitle: String


    /** Zuruecksetzen der Bibliothek ist fehlgeschlagen. */
    val resetFailedBody: String

    fun bridgeGltfMissingSiblingsFmt(files: String): String
    fun bridgeSaveFailedFmt(reason: String): String
    val bridgeWebglBuildFailed: String
    fun bridgeWebglFailedFmt(reason: String): String

    /**
     * Eine Exportstufe gibt es auf dieser Seite nicht (Kapitel 104).
     *
     * Der Rat: neu laden. Die Seite hat eine aeltere Fassung des Skripts.
     */
    val bridgeStageUnavailable: String

    /**
     * Rueckmeldung nach einem Export, bei dem etwas fehlt.
     *
     * Der Befund (Kapitel 162): Hier stand "Datei gespeichert, aber ohne
     * Animation: $reason". Der Satz behauptete damit zwei Dinge, die beide
     * nicht stimmen muessen — und einen davon doppelt:
     *
     *   - "ohne Animation" ist falsch, wenn nur Metadaten oder Kameras
     *     fehlen. Der Nutzer sucht dann den Fehler an der falschen Stelle.
     *   - "aber" wiegt den Verlust gegen das Speichern auf. Fehlen nur
     *     Metadaten, ist der Export ansonsten vollstaendig — "aber" klingt
     *     nach einem groesseren Schaden, als es ist.
     *   - Fehlen Animationen, stand der Begriff zweimal im Satz:
     *     "ohne Animation: Animationen und Rigging fehlen im Export".
     *
     * [reason] ist bereits ein vollstaendiger Satz (aus `lostText`), der
     * sagt, WAS fehlt. Der Rahmen davor braucht keine eigene Aussage.
     */
    fun bridgeSavedWithoutAnimationFmt(reason: String): String
    val bridgeExportBusy: String
    val bridgeExportNotStarted: String
    fun bridgeExportChunkFailedFmt(reason: String): String
    val bridgeNoSceneFound: String

    /**
     * Der Recorder hat keinen Puffer gesehen (Kapitel 103).
     *
     * Nicht dasselbe wie "keine Szene": Die Seite zeichnet vielleicht, aber
     * zum Zeitpunkt des Exports lag nichts in den Puffern.
     */
    val bridgeNoBuffers: String

    /**
     * Eine Szene war da, aber ohne Flaechen (Kapitel 97).
     *
     * Getrennt von [bridgeNoSceneFound], weil die beiden eine andere Ursache
     * und einen anderen Rat haben: Bei einer Punktwolke hilft kein Neuladen.
     */
    val bridgeNoSurfacesFound: String

    /**
     * Derselbe Zeichenaufruf mehrfach (Kapitel 98).
     *
     * Getrennt von den Verlustmeldungen: Hier fehlt nichts, es ist zu viel
     * da — deckungsgleiche Flaechen aus Schatten- oder Spiegelpaessen.
     */
    fun bridgeWebglRepeatedDrawsFmt(count: Int): String

    val bridgeLostAnimationAndRigging: String
    val bridgeLostAnimationsOnly: String
    val bridgeLostRiggingOnly: String

    /** Materialien fehlen im Export (Modell kommt grau an). */
    val bridgeLostMaterialsOnly: String

    /** Texturen fehlen im Export (Modell kommt farblos an). */
    val bridgeLostTexturesOnly: String

    /** Morph-Targets/Blendshapes fehlen im Export. */
    val bridgeLostMorphsOnly: String

    /**
     * Lichter fehlen im Export.
     *
     * Der Befund: Der three.js-Export kann `KHR_lights_punctual` schreiben,
     * braucht dafuer aber ein Plugin — und die Pruefung erfasste Lichter
     * gar nicht erst.
     */
    val bridgeLostLightsOnly: String

    /** Kameras fehlen im Export (feste Ansichten gehen verloren). */
    val bridgeLostCamerasOnly: String

    /** Metadaten (`extras`) fehlen im Export. */
    val bridgeLostMetadataOnly: String

    /**
     * Beim Rekonstruieren aus WebGL-Puffern sind Dreiecke weggefallen,
     * weil sie auf nicht vorhandene Vertices zeigten. Platzhalter: Anzahl.
     */
    fun bridgeWebglDroppedTrianglesFmt(count: Int): String

    /** Linien, die auf nicht vorhandene Vertices zeigten (Kapitel 128). */
    fun bridgeWebglDroppedLinesFmt(count: Int): String

    /**
     * Beim Aufzeichnen sind Zeichenaufrufe weggefallen (Limit erreicht).
     * Platzhalter: Anzahl der fehlenden Meshes.
     */
    fun bridgeWebglSkippedMeshesFmt(count: Int): String

    /**
     * Beim Aufzeichnen wurden Linien oder Punkte gezeichnet, die sich nicht
     * als Dreiecke darstellen lassen. Platzhalter: Anzahl der Grundformen.
     */
    fun bridgeWebglSkippedPrimitivesFmt(count: Int): String

    /**
     * Die Aufzeichnung hat die BYTE-Grenze erreicht (24 MB).
     *
     * @param bytes verworfene Menge in Bytes — nicht in Megabytes. Die
     *   Umrechnung gehoert in den Text (Kapitel 100): Die Bruecke rundete
     *   vorher auf ganze MB und machte aus 54 KB "1 MB".
     */
    fun bridgeWebglPayloadTruncatedFmt(bytes: Int): String

    /**
     * Anzahlgrenze statt Bytegrenze.
     *
     * Der Befund: Ein Puffer jenseits von 64 Stueck fiel still weg. Seit dem
     * Fix zaehlt das Skript ihn, aber die MB-Meldung war die falsche Form:
     * 216 Byte wurden zu "Rund 1 MB ... (Grenze 24 MB)" — eine Aussage ueber
     * die Bytegrenze, die hier gar nicht gegriffen hatte.
     */
    /**
     * @param count Puffer jenseits der Anzahlgrenze (64).
     * @param bytes Bytes, die darin steckten (Kapitel 100).
     */
    fun bridgeWebglDroppedBuffersFmt(count: Int, bytes: Int): String

    /**
     * Attribute (UV, Normale, Farbe, Tangente), die im Puffer lagen, aber
     * nicht in die Datei kamen.
     *
     * Der Befund: Die Regel „nur uebernehmen, wenn jede Einheit das
     * Attribut hat" ist richtig, arbeitete aber still. Ein Modell mit
     * Textur kam ohne Texturkoordinaten an, alle Verlustfelder standen
     * auf 0.
     */
    /**
     * Skinning-Attribute (JOINTS_0/WEIGHTS_0), die im Puffer lagen und
     * nicht ins GLB kamen.
     *
     * Eigene Meldung, weil die Ursache eine andere ist als bei
     * [bridgeWebglDroppedAttributesFmt]: Dort fehlte ein Attribut fuer
     * einen Teil der Bauteile, hier ist es absichtlich verworfen worden —
     * ein GLB ohne Skelett kann damit nichts anfangen, und als Farbe
     * geschrieben war es falsch. Gemessen (Kapitel 86): Ein JOINTS_0 zaehlte
     * als "Texturkoordinaten, Normalen oder Farben", obwohl er keins von
     * beidem ist. Der Satz beschrieb damit einen Sachverhalt, der nicht
     * stimmte.
     */
    fun bridgeWebglSkinningDroppedFmt(count: Int): String

    /**
     * Positionswerte, die keine Zahlen waren (NaN/Infinity) und durch 0
     * ersetzt wurden. Platzhalter: Anzahl der Werte.
     *
     * Eigene Meldung, weil die Ursache eine andere ist als bei allen
     * Verlustfeldern davor: Hier ist nichts weggefallen — im Puffer stand
     * eine Zahl, die keine ist. Gemessen (Kapitel 91): Ein Vertex mit NaN
     * landete im Ursprung, ohne Meldung.
     */
    fun bridgeWebglNonFiniteFmt(count: Int): String
    fun bridgeWebglDroppedAttributesFmt(count: Int): String

    /**
     * Die Szene zeichnet Kopien per Instanzierung, der Export enthaelt die
     * Form nur einmal. Platzhalter: Anzahl der Instanzen.
     */
    fun bridgeWebglInstancesFlattenedFmt(count: Int): String

    /**
     * Verworfene Vollbild-Quads (Blit-Schritte). Platzhalter: Anzahl.
     */
    fun bridgeWebglFilteredQuadsFmt(count: Int): String

    /** Die Textur liess sich nicht lesen (CORS-Sperre). */
    val bridgeWebglTextureBlocked: String

    /**
     * Komprimierte Textur-Uploads. Platzhalter: Anzahl.
     */
    fun bridgeWebglCompressedTexturesFmt(count: Int): String

    /** Animationen **und** Materialien fehlen. */
    val bridgeLostAnimationsAndMaterials: String

    /**
     * Kapitel 112: Nullvektoren als Vertexnormale. Platzhalter: Anzahl.
     *
     * Getrennt von allen Verlustzaehlern: Hier ist nichts weggefallen, und
     * reparieren laesst es sich nicht — ein Nullvektor hat keine Richtung.
     * Die Flaechen werden flach beleuchtet.
     */
    fun bridgeWebglZeroNormalsFmt(count: Int): String

    /**
     * Kapitel 114: Vertexfarben ausserhalb [0,1], die begrenzt wurden.
     * Platzhalter: Anzahl der Komponenten.
     */
    fun bridgeWebglClampedColorsFmt(count: Int): String

    /** Kapitel 115: Renderer ist abgestuerzt. */
    fun rendererGoneCrash(): String

    /** Kapitel 115: Renderer wurde wegen Speichermangels beendet. */
    fun rendererGoneMemory(): String

    // --- Kapitel 116: Ladefehler in Faellen statt Fachjargon ---

    /** Kein Netz. */
    fun loadFailureOffline(): String

    /** Name nicht aufloesbar (Tippfehler, DNS). */
    fun loadFailureHostNotFound(): String

    /** Verbindung abgelehnt oder abgebrochen. */
    fun loadFailureConnection(): String

    /** Gegenseite hat nicht geantwortet. */
    fun loadFailureTimeout(): String

    /** Adresse unbrauchbar. */
    fun loadFailureBadUrl(): String

    /** Schema kann die WebView nicht laden. */
    fun loadFailureUnsupportedScheme(): String

    /** Zu viele Weiterleitungen. */
    fun loadFailureRedirectLoop(): String

    /** Anmeldung am Server oder Proxy noetig. */
    fun loadFailureAuthentication(): String

    /** Server hat zu oft geantwortet. */
    fun loadFailureTooManyRequests(): String

    /**
     * Kapitel 117: Exporte brachen ab, weil der Browser verlassen wurde.
     *
     * Der zweite Satz ist der eigentliche Zweck: Die Meldung nennt den
     * Ablageort, damit der Abbruch kuenftig vermeidbar wird.
     */
    fun bridgeExportsAbandonedFmt(count: Int): String
}
