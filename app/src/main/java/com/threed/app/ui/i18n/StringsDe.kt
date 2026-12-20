package com.threed.app.ui.i18n

/** Deutsch — gleichwertig zur Hauptsprache, nicht wörtlich übersetzt. */
object StringsDe : Strings {

    override val tabBrowser = "Browser"
    override val tabLibrary = "Bibliothek"
    override val tabSettings = "Einstellungen"
    override val tabHelp = "Hilfe"

    override val addressLabel = "Adresse"
    override val addressHint = "Link zu einem 3D-Viewer einfügen"
    override val back = "Zurück"
    override val forward = "Los"
    override val go = "Öffnen"
    override val reload = "Neu laden"
    override val moreActions = "Mehr"
    override val openInBrowser = "Im Browser öffnen"
    override val clearCookiesSignOut = "Cookies löschen (abmelden)"
    override val goHome = "Startseite"
    override val extract = "Extrahieren"
    override val extracting = "Extrahiere …"
    override fun modelsDetectedFmt(n: Int) = if (n == 1) "1 Modell gefunden" else "$n Modelle gefunden"
    override val detectedModelsTitle = "Auf dieser Seite gefunden"
    override fun detectedOnPageFmt(n: Int) = if (n == 1) "1 Datei" else "$n Dateien"
    override val saveAll = "Alle speichern"
    override val saveDetectedModel = "Modell wird gespeichert"
    override val busyStillRunning = "Das dauert laenger als ueblich — bitte warten"
    override val save = "Speichern"
    override val alreadySaved = "Schon in der Bibliothek"
    override fun savingFmt(index: Int, total: Int) = "Speichere $index von $total …"
    override fun savedCountFmt(n: Int) = if (n == 1) "1 gespeichert" else "$n gespeichert"
    override fun alreadyPresentCountFmt(n: Int) =
        if (n == 1) "1 schon vorhanden" else "$n schon vorhanden"
    override fun failedCountFmt(n: Int) = if (n == 1) "1 fehlgeschlagen" else "$n fehlgeschlagen"
    override val nothingToSave = "Nichts zu speichern"
    override val modelSaved = "In der Bibliothek gespeichert"
    override val alreadyInLibrary = "Ist bereits in deiner Bibliothek"
    override fun gltfSiblingsSavingFmt(count: Int) =
        "glTF erkannt — $count Begleitdateien werden geladen …"

    override fun gltfPackedFmt(count: Int) =
        "Als GLB gespeichert ✓ — $count Begleitdatei(en) eingebettet, jetzt eigenständig nutzbar"

    override fun saveFailedSummaryFmt(failed: Int, reason: String) =
        if (failed == 1) "1 fehlgeschlagen: $reason" else "$failed fehlgeschlagen: $reason"

    override fun saveFailedWithReasonFmt(reason: String, detail: String) =
        if (detail.isBlank()) "Fehler: $reason"
        else "Fehler: $reason ($detail)"

    override val saveFailedTooLarge =
        "die Datei ist größer als das eingestellte Limit"

    override val saveFailedHttp =
        "der Server hat die Datei nicht herausgegeben (Status 403/404)"

    override val saveFailedNotAModel =
        "die Antwort war kein 3D-Modell"

    override val saveFailedNetwork =
        "die Verbindung ist abgebrochen oder hat zu lange gedauert"

    override val saveFailedMissingSiblings =
        "die glTF braucht Buffer- und Texturdateien neben sich"

    override val saveFailedRepack =
        "die glTF ließ sich nicht in ein GLB umpacken"

    override val saveFailedUnknown =
        "die Ursache ist unklar"

    override fun gltfMissingFmt(files: String) =
        "Nicht gespeichert: Diese .gltf braucht $files. Ohne sie wäre die Datei unbrauchbar."

    override fun compressedNeedsDecoderFmt(summary: String) =
        "Gespeichert ($summary). Entpacken ist aus — die Datei braucht zum Öffnen noch einen Decoder."
    override fun compressedOptionalFmt(summary: String) =
        "Gespeichert ($summary). Entpacken ist aus — die Datei öffnet trotzdem, " +
            "nur mit weniger Details."
    override fun unpackingFmt(summary: String) = "Gespeichert ✓ — $summary, wird entpackt …"
    override val unpackedOk = "Entpackt und als zweite Kopie gespeichert ✓"
    override val unpackFailed =
        "Original gespeichert, das Entpacken hat nicht geklappt. Das Original bleibt nutzbar."
    override val unpackTimeout =
        "Original gespeichert. Das Entpacken dauert ungewöhnlich lange — schau später in die Bibliothek."
    override fun tooLargeToUnpackFmt(mb: Long) =
        "Gespeichert. Mit $mb MB ist das Modell zu groß zum Entpacken auf dem Gerät — " +
            "das Original bleibt nutzbar und braucht im 3D-Programm einen Decoder."
    override fun savedOriginalFailedFmt(error: String) =
        "Original gespeichert, Entpacken fehlgeschlagen: $error"
    override val sceneSaved = "Modell extrahiert und in der Bibliothek gespeichert ✓"
    override val openedInBrowser =
        "Im Browser geöffnet — dort anmelden, zurückkehren und neu laden"
    override val signedOut = "Abgemeldet, Cookies gelöscht"
    override val noBrowserFound = "Kein Browser gefunden"
    override fun loadFailedFmt(error: String) =
        if (error.isBlank()) {
            "Seite konnte nicht geladen werden. Prüf deine Verbindung."
        } else {
            "Seite konnte nicht geladen werden: $error"
        }
    override val loginNeedsRealBrowser =
        "Diese Seite verlangt einen echten Browser. Nutze „Im Browser öffnen“ im Menü."
    override fun formatAndSourceFmt(format: String, source: String) = "$format · $source"

    override fun libraryTitleFmt(n: Int) = "Bibliothek ($n)"
    override val search = "Suchen"
    override val favoritesOnly = "Nur Favoriten"
    override val allModels = "Alle anzeigen"
    override val sort = "Sortieren"
    override val sortNewest = "Neueste zuerst"
    override val sortOldest = "Älteste zuerst"
    override val sortLargest = "Größte zuerst"
    override val sortName = "Name (A–Z)"
    override fun storageLineFmt(count: Int, size: String) =
        if (count == 1) "1 Modell · $size belegt" else "$count Modelle · $size belegt"
    override val emptyLibrary =
        "Noch keine Modelle.\nÖffne den Browser und extrahiere dein erstes."
    override val emptyFavorites =
        "Keine Favoriten.\nTippe auf das Herz eines Modells, um es zu markieren."
    override val noSearchResults = "Dazu passt nichts."
    override val selectAll = "Alle auswählen"
    override val selected = "Ausgewählt"
    override fun selectedCountFmt(n: Int) = if (n == 1) "1 ausgewählt" else "$n ausgewählt"
    override fun deleteSelectionQuestionFmt(n: Int) =
        if (n == 1) "1 Modell löschen?" else "$n Modelle löschen?"
    override fun deleteSelectionBodyFmt(n: Int) =
        if (n == 1) {
            "Das Modell und seine Metadaten werden dauerhaft entfernt. " +
                "Das lässt sich nicht rückgängig machen."
        } else {
            "Diese $n Modelle und ihre Metadaten werden dauerhaft entfernt. " +
                "Das lässt sich nicht rückgängig machen."
        }
    override fun deletedCountFmt(n: Int) = if (n == 1) "1 Modell gelöscht" else "$n Modelle gelöscht"
    override val addFavorite = "Zu Favoriten hinzufügen"
    override val removeFavorite = "Aus Favoriten entfernen"
    override val favorite = "Favorit"
    override val notSelected = "nicht ausgewählt"
    override val selectedSpoken = "ausgewählt"
    override val toggleSelection = "Auswählen oder abwählen"
    override val startSelection = "Auswahl starten"
    override val openModel = "Öffnen"
    override val badgeUnpacked = "entpackt"
    override fun badgeCompressedFmt(name: String) = "komprimiert ($name)"
    override val libraryUnreadable = "Bibliothek nicht lesbar"
    override val libraryUnreadableBody =
        "Die Datenbank lässt sich nicht öffnen — meist ist die Datei beschädigt. " +
            "Ein neuer Versuch hilft oft."
    override val retry = "Erneut versuchen"
    override val resetLibrary = "Bibliothek zurücksetzen"
    override val resetLibraryQuestion = "Bibliothek zurücksetzen?"
    override val resetLibraryBody =
        "Alle Bibliothekseinträge werden entfernt. Die Modelldateien bleiben auf dem Gerät, " +
            "erscheinen aber nicht mehr in der App."
    override val reset = "Zurücksetzen"
    override val cancel = "Abbrechen"

    override val model = "Modell"
    override val loadingModel = "Modell wird geladen …"

    override val modelMissing = "Dieses Modell gibt es nicht mehr"

    override val modelMissingBody =
        "Der Eintrag wurde geloescht — entweder hier oder auf einem anderen Weg. " +
            "Zurueck zur Bibliothek zeigt, was noch da ist."
    override val previewUnavailable = "Vorschau nicht möglich"
    override fun previewUnsupportedFmt(format: String) =
        "Das Format ${format.uppercase()} kann die Vorschau nicht laden. " +
            "Die Datei ist in Ordnung — exportiere sie und öffne sie in einem 3D-Programm."

    override val previewExternalReferences =
        "Diese glTF verweist auf Buffer und Texturen, die neben ihr liegen. " +
            "Im Speicher der App sind sie nicht enthalten — exportiere die Datei nur, " +
            "wenn du ihre Begleitdateien hast, oder lade die Seite erneut."

    override val previewEmptyFile =
        "Die Datei ist leer. Der Download wurde vermutlich abgebrochen — bitte erneut speichern."

    override val previewUnavailableBody =
        "Das Modell ist gespeichert und lässt sich exportieren, kann aber nicht angezeigt " +
            "werden — meist ein nicht unterstütztes Format oder ein fehlender Decoder."
    override val tryAgain = "Erneut versuchen"
    override val loadingModelText = "Modell wird geladen …"
    override val fileMissing = "Datei nicht mehr vorhanden"
    override val fileMissingBody = "Der Eintrag kann entfernt werden."
    override val export = "Exportieren"
    override val openWith = "Öffnen mit"
    override val open = "Öffnen"
    override val share = "Teilen"
    override val rename = "Umbenennen"
    override val delete = "Löschen"
    override val deleteQuestion = "Modell löschen?"
    override val deleteBody =
        "Das Modell und seine Metadaten werden dauerhaft entfernt. Das lässt sich nicht " +
            "rückgängig machen."
    override val renameTitle = "Modell umbenennen"
    override val name = "Name"
    override val save_ = "Speichern"
    override fun renamedFmt(name: String) = "Umbenannt in $name"
    override val exportedOk = "In Download/ThreeD gespeichert ✓"
    override val exportFailed = "Export fehlgeschlagen — prüf den freien Speicherplatz"
    override val exportFailedHint =
        "Kein freier Platz, oder Android hat das Schreiben abgelehnt. Speicher freigeben und erneut versuchen."
    override val exportNoSpace =
        "Export fehlgeschlagen: Der Speicher ist voll. Platz freigeben und erneut versuchen."
    override val exportRejected =
        "Export fehlgeschlagen: Android hat das Schreiben in Download/ThreeD abgelehnt. " +
            "Hat eine andere App die Datei gerade offen?"
    override val exportPermissionNeeded =
        "Für den Download-Ordner braucht Android 8 und 9 eine Berechtigung. " +
            "Ohne sie lässt sich hier nicht speichern."
    override val exportSourceMissing =
        "Die Modelldatei ist nicht mehr vorhanden — sie wurde wohl außerhalb der App gelöscht."
    override val fileGone = "Die Datei ist nicht mehr vorhanden"
    override val noAppToOpen = "Keine App gefunden, die dieses Format öffnen kann"
    override val metadata = "Metadaten"
    override val extrasBlock = "Zusatzangaben (extras)"
    override val format = "Format"
    override val size = "Größe"
    override val source = "Quelle"
    override val page = "Seite"
    override val extraction = "Extraktion"
    override val vertices = "Vertices"
    override val triangles = "Dreiecke"
    override val meshes = "Meshes"
    override val points = "Punkte"
    override val lines = "Linien"
    override val nodes = "Knoten"
    override val materials = "Materialien"
    override val textures = "Texturen"
    override val embeddedImages = "Eingebettete Bilder"
    override val animations = "Animationen"
    override fun animationCountFmt(count: Int) =
        if (count == 1) "1 Animation" else "$count Animationen"
    override val animationRigging = "Rigging"
    override val animationRiggedPoseOnly = "Geriggt, aber nicht animiert (starre Pose)"
    override val animationBlendshapesOnly = "Blendshapes ohne Animation"
    override val animationStatic = "Statisch"
    override val animationPoseOnly = "Das Modell ist geriggt, enthaelt aber keine Animation."
    override fun animationPoseOnlyJointsFmt(joints: Int) =
        "Das Modell ist geriggt ($joints Gelenke), enthaelt aber keine Animation — " +
            "die gezeigte Pose ist die Ruhepose."
    override fun animationBlendshapesCountFmt(count: Int) =
        if (count == 1) "1 Blendshape ist von Hand regelbar, aber nicht animiert."
        else "$count Blendshapes sind von Hand regelbar, aber nicht animiert."
    override val animationPathTranslation = "Position"
    override val animationPathRotation = "Rotation"
    override val animationPathScale = "Groesse"
    override val animationPathWeights = "Gewichte"
    override val animationDuration = "Animationsdauer"
    override val animationPaths = "Animierte Eigenschaften"
    override val animationChannels = "Animationskanaele"
    override val animationPlay = "Abspielen"
    override val animationStop = "Anhalten"
    override val animationPoseOnlyShort = "Nur Ruhepose — keine Animation"
    override val skins = "Skins"
    override val morphTargets = "Morph Targets"
    override val compression = "Kompression"
    override val compressionNone = "keine"
    override val compressionUnpacked = "entpackt (unkomprimiert)"
    override fun compressionOriginalFmt(name: String) =
        "$name — Original, braucht zum Öffnen einen Decoder"
    override val lights = "Lichter"
    override val cameras = "Kameras"
    override val gltfVersion = "glTF-Version"
    override val generator = "Erzeugt mit"
    override val copyright = "Copyright"
    override val extensions = "Erweiterungen"
    override val extensionsRequired = "Erforderliche Erweiterungen"
    override val yes = "Ja"
    override val no = "Nein"

    override val settingsTitle = "Einstellungen"
    override val strategies = "Extraktions-Strategien"
    override val sceneExportLabel = "Szene-Re-Export (Three.js / Babylon)"
    override val sceneExportDesc =
        "Höchste Qualität: exportiert die ganze Szene mit Materialien, Animationen und Texturen."
    override val webGlLabel = "WebGL-Puffer aufzeichnen"
    override val webGlDesc =
        "Rekonstruiert Geometrie aus dem Grafikkontext, wenn eine Seite keinen Exporter anbietet."
    override val networkLabel = "Netzwerkverkehr beobachten"
    override val networkDesc =
        "Erkennt Modelldateien beim Laden der Seite (.glb, .gltf, .fbx, .obj, .usdz, …)."
    override val jsHookLabel = "JavaScript-Laden abfangen"
    override val jsHookDesc = "Fängt Modelldaten ab, die die Seite per JavaScript nachlädt."
    override val decodeLabel = "Komprimierte Modelle entpacken"
    override val decodeDesc =
        "Draco, meshopt und KTX2 werden beim Speichern aufgelöst (die Decoder sind in der App). " +
            "Das Ergebnis lädt in jedem 3D-Programm."
    override val domScanLabel = "Seitenquelltext durchsuchen"
    override val domScanDesc =
        "Sucht Modell-Verweise in der Seite (model-viewer, Datenattribute, JSON in Skripten)."
    override val downloads = "Downloads"
    override val timeoutLabel = "Zeitlimit pro Download"
    override val timeoutUnlimited = "unbegrenzt"
    override fun timeoutFmt(seconds: Int) = "$seconds s"
    override val maxSizeLabel = "Maximale Modellgröße"
    override val maxSizeUnlimited = "unbegrenzt"
    override fun maxSizeFmt(mb: Int) = "$mb MB"
    override val maxSizeHint =
        "0 MB bedeutet unbegrenzt. Sehr große Modelle können den Gerätespeicher füllen — " +
            "ein Limit schützt davor."
    override val storage = "Speicher"
    override fun storedFmt(info: String) = "Gespeichert: $info"
    override val refresh = "Aktualisieren"
    override val cleanup = "Aufräumen"
    override fun cleanupResultFmt(n: Int) = "$n fehlende Datei(en) entfernt"
    override val cleanupNothing = "Alles in Ordnung — nichts fehlt"
    override val browserStart = "Startseite und Suche"
    override val browserStartDesc =
        "Die Seite, die beim Start und über \"Startseite\" geladen wird. Jeder " +
            "Viewer eignet sich — dort anmelden, extrahieren, fertig."
    override val startUrlLabel = "Startseite (leer = eingebautes Beispiel)"
    override val searchEngineLabel = "Suchmaschine"
    override val searchEngineHint = "{q} wird durch den Suchbegriff ersetzt"
    override val resetToDefault = "Zurücksetzen"
    override val language = "Sprache"
    override val languageDesc = "Wirkt sofort. Englisch ist die Hauptsprache."
    override val browserAndLogin = "Browser & Anmeldung"
    override val browserAndLoginBody =
        "ThreeD meldet sich als normaler Chrome (ohne den WebView-Zusatz „; wv“), damit Seiten " +
            "keine Browser- oder Versionsfehler zeigen. Anmeldeschaltflächen, die eingebettete " +
            "Browser grundsätzlich blockieren (Google, Apple, Microsoft), öffnet die App in " +
            "deinem echten Browser; danach zurückkehren und neu laden — du bleibst angemeldet."
    override val about = "Über ThreeD"
    override val aboutBody =
        "ThreeD 1.0.0\n" +
            "3D-Modelle aus Online-Viewern extrahieren.\n" +
            "Nur freie/Open-Source-Komponenten:\n" +
            "Kotlin, Jetpack Compose, Material 3, Room, Coil, HttpURLConnection,\n" +
            "SceneView/Filament, Three.js, Babylon.js, Draco,\n" +
            "meshoptimizer, KTX-Software, gltf-transform.\n\n" +
            "Bitte nur Modelle extrahieren, an denen du Nutzungsrechte hast. " +
            "Keine Umgehung von DRM oder Bezahlschranken."
    override val showIntroAgain = "Einführung erneut zeigen"
    override val introReset = "Die Einführung erscheint beim nächsten Start"

    override val legalTitle = "Bevor du loslegst"
    override val legalAccept = "Verstanden"
    override val legalBody =
        "ThreeD speichert 3D-Modelle, die von dir geöffnete Webseiten ohnehin an dein Gerät " +
            "übertragen. Wie du sie verwendest, liegt in deiner Verantwortung.\n\n" +
            "• Prüfe, ob du die Rechte am Modell hast (Urheberrecht, Lizenz, AGB der Seite).\n" +
            "• Halte Lizenzhinweise ein — CC-BY verlangt zum Beispiel die Nennung des Urhebers.\n" +
            "• Nutze ThreeD nicht, um Bezahlschranken, Zugangskontrollen oder Kopierschutz zu " +
            "umgehen. Die App entschlüsselt nichts und umgeht kein DRM.\n" +
            "• Melde dich nur auf Seiten an, denen du vertraust; deine Zugangsdaten gehen an die " +
            "Seite, die du geöffnet hast, und nirgendwo anders hin.\n\n" +
            "Alle Modelle bleiben auf deinem Gerät. Kein Tracking, keine Analyse, keine Werbung.\n\n" +
            "Mitgelieferte Open-Source-Komponenten: Kotlin, Jetpack Compose, Material 3, Room, " +
            "Coil (Apache 2.0), SceneView und Filament (Apache 2.0), Three.js (MIT), " +
            "Babylon.js (Apache 2.0), Draco und Basis Universal (Apache 2.0), " +
            "meshoptimizer (MIT)."

    override val helpTitle = "Hilfe"
    override val helpIntro =
        "Alles, was ThreeD kann — in der Reihenfolge, in der du es brauchst. Lies die " +
            "Abschnitte oder mach die kurze Einführung."
    override val helpStartWizard = "Einführung starten"
    override val helpSearch = "Hilfe durchsuchen"
    override val helpNoResults = "Dazu passt kein Abschnitt."
    override val helpSectionQuickStart = "Schnellstart"
    override val helpSectionExtraction = "So funktioniert die Extraktion"
    override val helpSectionCompressed = "Komprimierte Modelle"
    override val helpSectionLogin = "Anmelden"
    override val helpSectionLibrary = "Bibliothek und Vorschau"
    override val helpSectionSettings = "Einstellungen erklärt"
    override val helpSectionProblems = "Wenn etwas nicht klappt"
    override val helpSectionLegal = "Rechte und Verantwortung"
    override val helpSectionGlossary = "Glossar"
    override val helpSectionShortcuts = "Knöpfe und Symbole"
    override val helpBodyShortcuts =
        "**Runder Knopf unten rechts** — Extrahieren. Probiert alle Wege auf der aktuellen Seite.\n\n" +
            "**Plakette oben** — zeigt, wie viele Dateien entdeckt wurden. Öffnet die Liste.\n\n" +
            "**Pfeil nach unten** neben einer Datei — speichert genau diese.\n\n" +
            "**Häkchen** neben einer Datei — liegt schon in deiner Bibliothek.\n\n" +
            "**Herz in der Bibliotheksleiste** — nur Favoriten.\n\n" +
            "**Sortierknopf in der Bibliotheksleiste** — neueste, älteste, größte, Name.\n\n" +
            "**Menü (⋮) im Browser** — im echten Browser öffnen, Cookies löschen, Startseite.\n\n" +
            "In der Detailansicht: **Pfeil nach unten** exportiert nach Download/ThreeD, **Kette** " +
            "öffnet die Datei in einer anderen App, **Teilen** gibt sie weiter, **Stift** benennt " +
            "um, **Papierkorb** löscht nach Rückfrage.\n\n" +
            "**Der Sprachknopf in der Kopfzeile** wechselt jederzeit zwischen Englisch und " +
            "Deutsch — nichts geht verloren, die offene Seite bleibt."

    override val helpBodyQuickStart =
        "1. Geh in den Tab **Browser** und tippe oder füge die Adresse einer Seite ein, die ein 3D-Modell zeigt.\n" +
            "2. Warte, bis das Modell auf dem Bildschirm erscheint. Die meisten Viewer laden die Datei erst, wenn sie sie brauchen.\n" +
            "3. Tippe auf den runden Knopf **Extrahieren**. ThreeD versucht zuerst, die laufende Szene zu exportieren, und zeichnet sonst die Grafikpuffer auf.\n" +
            "4. Findet das nichts, tippe oben auf die Plakette **„… Modelle gefunden“**. Sie listet jede Datei, die die Seite geladen hat — tippe auf das Download-Symbol daneben oder auf **Alle speichern**.\n" +
            "5. Öffne den Tab **Bibliothek**. Dein Modell liegt dort, mit Vorschau und allen Metadaten.\n\n" +
            "Das erste Modell dauert meist am längsten. Danach weißt du, wo du schauen musst."

    override val helpBodyExtraction =
        "ThreeD versucht fünf Wege, nach Qualität geordnet:\n\n" +
            "**1. Szene-Re-Export (Three.js)** — Nutzt die Seite three.js, wird der laufende Szenengraph an den offiziellen Exporter übergeben. Materialien, Texturen, Animationen, Skinning und Morph Targets bleiben erhalten. Mehr geht nicht.\n\n" +
            "**2. Szene-Re-Export (Babylon.js)** — Dasselbe für Babylon-Seiten, über Babylons glTF-Exporter.\n\n" +
            "**3. JavaScript-Laden abfangen** — Die `fetch`- und `XMLHttpRequest`-Aufrufe der Seite werden beobachtet. Geht eine Modelldatei vorbei, werden die Bytes kopiert. Das erwischt auch Dateien, die nur im Speicher entstehen und nie eine URL hatten.\n\n" +
            "**4. Netzwerk beobachten** — Jede Anfrage der Seite wird auf Modelldateitypen geprüft. Dateien, die nur per URL referenziert sind, werden anschließend heruntergeladen — mit deinen Cookies, damit angemeldete Inhalte funktionieren.\n\n" +
            "**5. WebGL-Puffer rekonstruieren** — Letzte Stufe. Die Rohdaten, die an den Grafikchip gehen, werden aufgezeichnet und zu Geometrie zusammengesetzt. Du bekommst die Form, aber keine Materialien und keine Texturen. Genug, um selbst zu texturieren — mehr nicht.\n\n" +
            "Jeden Weg kannst du in den Einstellungen abschalten. Lass alle an, solange eine Seite sich nicht seltsam verhält."

    override val helpBodyCompressed =
        "„Verschlüsselte“ Modelle sind fast nie verschlüsselt. In der Praxis gibt es vier Ursachen:\n\n" +
            "**Kompression (der Normalfall).** Draco, meshopt und KTX2 verkleinern Geometrie und Texturen. Die Datei ist völlig in Ordnung — sie braucht nur einen Decoder. In Blender, im Windows-3D-Viewer oder in Godot bleibt sie grau oder öffnet gar nicht. ThreeD bringt die offiziellen Decoder mit und entpackt für dich: Du bekommst einen zweiten Eintrag mit der Markierung **entpackt**, der überall aufgeht. Das Original bleibt unangetastet.\n\n" +
            "**Es wird nichts geladen.** Manche Viewer bauen die Geometrie direkt im Grafikspeicher auf. Es gibt keine Datei zum Herunterladen; nur die WebGL-Aufzeichnung führt weiter (siehe „So funktioniert die Extraktion“).\n\n" +
            "**Ein signierter Link.** Was nach Schutz aussieht, ist oft eine zeitlich begrenzte URL. ThreeD schickt deine Cookies und die Herkunftsseite mit — das reicht meistens.\n\n" +
            "**Echte Verschlüsselung oder DRM.** Inhalt, der wirklich verschlüsselt ist, lässt sich ohne Schlüssel nicht lesen. ThreeD bricht das nicht auf und versucht es nicht.\n\n" +
            "Entpacken ist standardmäßig an. Du kannst es in den Einstellungen abschalten, wenn du nur die Originaldatei willst."

    override val helpBodyLogin =
        "Manche Seiten zeigen Modelle erst nach einer Anmeldung. Zwei Dinge stehen dabei im Weg:\n\n" +
            "**„Browser nicht unterstützt“.** Der eingebaute Browser von Android weist sich mit einer Kennung (`; wv`) aus, die viele Seiten für veraltet halten. ThreeD entfernt diese Kennung und meldet seine echte Chrome-Version — nichts wird vorgetäuscht, und die Meldungen hören auf.\n\n" +
            "**Google, Apple und Microsoft lehnen eingebettete Browser ab.** Seit 2021 blockiert Google die Anmeldung im Browser einer fremden App — mit Absicht: Die App könnte mitlesen, was du eintippst. Daran führt kein Weg vorbei, und so zu tun als ob, wäre unsicher. Erkennt ThreeD eine solche Seite, öffnet es deinen echten Browser. Melde dich dort an, geh zurück und lade die Seite neu — du bleibst angemeldet.\n\n" +
            "Du kannst das jederzeit selbst auslösen: Menü (⋮) → **Im Browser öffnen**.\n\n" +
            "**Cookies löschen (abmelden)** im selben Menü entfernt die gespeicherte Sitzung, wenn du das Gerät weitergegeben hast."

    override val helpBodyLibrary =
        "Die Bibliothek listet alles, was du gespeichert hast — das Neueste zuerst.\n\n" +
            "**Finden.** Die Suche prüft Namen, Quelladressen und Formate. Das Herz in der Kopfzeile zeigt nur Favoriten; der Sortierknopf ordnet nach Datum, Größe oder Namen. Die Zeile unter dem Suchfeld sagt dir, wie viel Platz deine Modelle belegen.\n\n" +
            "**Markierungen.** *entpackt* heißt: Die Datei braucht keinen Decoder. *komprimiert* heißt: Es ist das unveränderte Original — nutzbar, aber nur mit Decoder.\n\n" +
            "**Die Detailansicht** zeigt eine echte 3D-Vorschau, die du mit einem Finger drehst und mit zwei zoombst. Darunter steht jedes Detail, das ThreeD aus der Datei lesen konnte — Vertices, Dreiecke, Materialien, Texturen, Animationen, das Programm, mit dem sie erzeugt wurde, und die Lizenz, falls die Datei eine mitbringt.\n\n" +
            "**Exportieren** schreibt die Datei nach `Download/ThreeD` und behält Endung und Typ. **Teilen** gibt sie an eine andere App weiter. **Umbenennen** ist wichtiger, als es klingt: Viele Server benennen Dateien nach einer internen Kennung, sodass Einträge „7f3a“ heißen.\n\n" +
            "Ist eine Datei verschwunden (Android räumt den App-Speicher auf, wenn es eng wird), sagt der Eintrag das, und die Bibliothek bietet an aufzuräumen."

    override val helpBodySettings =
        "**Extraktions-Strategien** — die fünf Wege einzeln an- oder abschalten. Alle an ist die richtige Voreinstellung.\n\n" +
            "**Komprimierte Modelle entpacken** — löst Draco, meshopt und KTX2 beim Speichern auf. Standardmäßig an; ausschalten, wenn du nur das Original willst.\n\n" +
            "**Zeitlimit pro Download** — wie lange eine einzelne Datei dauern darf. Langsame Verbindungen brauchen mehr; 120 Sekunden passen für die meisten.\n\n" +
            "**Maximale Modellgröße** — ein Schutz davor, dass eine einzelne riesige Datei deinen Speicher füllt. 0 bedeutet unbegrenzt.\n\n" +
            "**Speicher** — zeigt, was deine Modelle belegen. *Aufräumen* entfernt Einträge, deren Datei fehlt. *Bibliothek zurücksetzen* ist für eine beschädigte Datenbank und löscht nur die Liste, nie die Dateien.\n\n" +
            "**Sprache** — Englisch oder Deutsch, wirkt sofort.\n\n" +
            "**Einführung erneut zeigen** — holt die Tour und den Verantwortungshinweis zurück."

    override val helpBodyProblems =
        "**Auf der Seite wird nichts gefunden.** Bedien die Seite etwas: dreh das Modell, wechsle die Ansicht, öffne die Galerie. Viewer laden die Datei oft erst, wenn sie sie brauchen. Dann noch mal Extrahieren — oder schau in die Liste „… Modelle gefunden“.\n\n" +
            "**Das Modell wird gefunden, aber der Download scheitert.** Entweder ist der Link abgelaufen (Seite neu laden und erneut extrahieren), oder du bist abgemeldet. Schau auf die Format-Spalte — ein Eintrag `html` heißt, der Server hat eine Fehlerseite statt eines Modells geschickt.\n\n" +
            "**Die Vorschau bleibt schwarz.** Die Datei ist gespeichert, aber Filament kann sie nicht darstellen. Komprimierte Originale verhalten sich so; prüf, ob es auch einen Eintrag mit *entpackt* gibt. Wenn nicht: Entpacken einschalten und noch mal speichern.\n\n" +
            "**Das Modell sieht in einem anderen Programm falsch aus.** Das ist die WebGL-Notlösung: nur Geometrie, keine Materialien. Versuch auf derselben Seite noch einmal zu extrahieren — jetzt, wo das Modell ganz geladen ist, klappt vielleicht der Szenen-Export.\n\n" +
            "**Die Anmeldung springt zur Login-Seite zurück.** Einige Seiten binden die Sitzung an den Browser, in dem sie begonnen hat. Öffne die Seite im echten Browser, melde dich dort an und nutze ThreeD für Seiten, die ohne Anmeldung auskommen."

    override val helpBodyLegal =
        "ThreeD speichert, was eine von dir geöffnete Seite ohnehin an dein Gerät schickt. Damit gehört dir noch lange nicht jedes Modell.\n\n" +
            "**Prüf die Lizenz.** Viele Modelle sind CC0 (frei) oder CC-BY (frei mit Namensnennung). Kommerzielle Modelle sind meist an ein Konto und einen Zweck gebunden. Es entscheidet das Kleingedruckte der Seite, nicht die Tatsache, dass die Datei auf deinem Gerät gelandet ist.\n\n" +
            "**Kein Umgehen.** ThreeD entschlüsselt nichts, bricht kein DRM und kommt nicht an Bezahlschranken oder Zugangskontrollen vorbei. Was gesperrt ist, bleibt gesperrt.\n\n" +
            "**Deine Zugangsdaten** gehen an die Seite, die du geöffnet hast — ThreeD liest nichts aus Formularen und speichert keine Passwörter.\n\n" +
            "**Alles bleibt lokal.** Kein Konto, kein Upload, keine Analyse. Löschst du ein Modell, ist die Datei weg."

    override val helpBodyGlossary =
        "**GLB** — ein 3D-Format in einer einzigen Datei. Geometrie, Materialien und Texturen zusammen. Das speichert ThreeD.\n\n" +
            "**glTF** — dasselbe Format als Text plus separate Dateien. GLB ist die verpackte Form.\n\n" +
            "**Draco / meshopt** — Kompression für Geometrie. Verkleinert das Netz, braucht zum Lesen einen Decoder.\n\n" +
            "**KTX2 / Basis Universal** — Kompression für Texturen. Braucht einen Transcoder.\n\n" +
            "**WebGL** — die Schnittstelle, mit der Seiten 3D zeichnen. ThreeD kann aufzeichnen, was durch sie läuft.\n\n" +
            "**Szenengraph** — die laufende Struktur, die eine 3D-Engine im Speicher hält. Ihn zu exportieren ergibt das beste Ergebnis.\n\n" +
            "**Custom Tab** — ein echtes Browserfenster, das aus einer App heraus geöffnet wird, mit sichtbarer Adresszeile.\n\n" +
            "**User-Agent** — die Zeile, mit der sich ein Browser ausweist. Seiten entscheiden daran, was sie zeigen."

    override val wizardSkip = "Überspringen"
    override val wizardBack = "Zurück"
    override val wizardNext = "Weiter"
    override val wizardDone = "ThreeD benutzen"
    override fun wizardStepFmt(step: Int, total: Int) = "Schritt $step von $total"
    override val wizardWelcomeTitle = "Willkommen bei ThreeD"
    override val wizardWelcomeBody =
        "ThreeD speichert 3D-Modelle aus Webseiten als GLB-Datei — das ganze Modell, mit " +
            "Texturen und Materialien, soweit die Seite sie hergibt.\n\n" +
            "Die kurze Einführung dauert etwa eine Minute. Du kannst sie überspringen und " +
            "alles später unter Hilfe nachlesen."
    override val wizardLegalTitle = "Deine Verantwortung"
    override val wizardLegalBody =
        "ThreeD speichert, was eine Seite ohnehin an dein Gerät schickt. Ob du ein Modell " +
            "behalten und verwenden darfst, entscheiden seine Lizenz und die Bedingungen der " +
            "Seite — bitte prüf das, bevor du etwas veröffentlichst.\n\n" +
            "ThreeD entschlüsselt keine Inhalte und kommt nicht an Bezahlschranken, " +
            "Zugangskontrollen oder DRM vorbei. Alles bleibt auf deinem Gerät."
    override val wizardLanguageTitle = "Sprache"
    override val wizardLanguageBody =
        "Englisch ist die Hauptsprache. Du kannst jederzeit auf Deutsch wechseln — hier oder " +
            "später in den Einstellungen."
    override val wizardBrowserTitle = "Der Browser"
    override val wizardBrowserBody =
        "Tipp oben eine Adresse ein. Die Leiste zeigt immer, wo du bist; der Pfeil links geht " +
            "zurück.\n\n" +
            "Im Menü (⋮) findest du „Im Browser öffnen“ für Anmeldungen und „Cookies löschen“ " +
            "zum Abmelden."
    override val wizardExtractTitle = "Extrahieren"
    override val wizardExtractBody =
        "Lass das Modell erst auf dem Bildschirm erscheinen, dann tippe auf den runden Knopf " +
            "**Extrahieren**.\n\n" +
            "Findet das nichts, tipp oben auf die Plakette, die zeigt, wie viele Dateien entdeckt " +
            "wurden. Sie listet jedes Modell der Seite — speichere eines oder alle."
    override val wizardCompressedTitle = "Komprimierte Modelle"
    override val wizardCompressedBody =
        "Viele Modelle sind komprimiert (Draco, meshopt, KTX2). Im Netz sehen sie gut aus, " +
            "anderswo öffnen sie grau.\n\n" +
            "ThreeD entpackt sie automatisch und behält beides: das Original und eine " +
            "*entpackte* Kopie, die in Blender, Godot oder jedem anderen Programm aufgeht."
    override val wizardLoginTitle = "Anmelden"
    override val wizardLoginBody =
        "Seiten mit Konto funktionieren normal. Google, Apple und Microsoft blockieren die " +
            "Anmeldung im Browser einer App — absichtlich. ThreeD öffnet solche Seiten in " +
            "deinem echten Browser.\n\n" +
            "Komm danach zurück und lade die Seite neu; du bleibst angemeldet."
    override val wizardFinishTitle = "Fertig"
    override val wizardFinishBody =
        "Alles, was du gerade gelesen hast, steht auch unter **Hilfe** — zusammen mit einer " +
            "Fehlersuche und einem Glossar.\n\n" +
            "Eine gute erste Seite ist threejs.org/examples — sie ist im Browser-Tab schon " +
            "geladen."

    // --- Meldungen aus der Extraktionsschicht ---
    override val bridgeNotAModel = "Übersprungen: kein 3D-Modell"
    override val bridgeExportNotGlb = "Export ist kein gültiges GLB"
    override val bridgeExportIncomplete = "Szene-Export unvollständig"
    override fun bridgeExportTooLargeFmt(limitMb: String) =
        "Export zu groß (Grenze $limitMb MB)"
    override fun bridgeModelTooLargeFmt(limit: String) =
        "Modell überschreitet das eingestellte Größenlimit ($limit)"
    override val bridgeLoginInBrowser =
        "Anmeldung wurde im Browser geöffnet. Kehre nach dem Login zu ThreeD " +
            "zurück und lade die Seite neu."
    override val bridgeNeedsRealBrowser =
        "Diese Seite verlangt einen echten Browser. Öffne sie über \"Im Browser öffnen\" " +
            "im Menü."
    override val bridgeLoadFailed = "Seite konnte nicht geladen werden"
    override fun bridgeLoadFailedFmt(detail: String) =
        "Seite konnte nicht geladen werden: $detail"
    override fun bridgeInvalidGeometryFmt(count: String) =
        "Ungültige Geometrie: $count Vertices"

    // --- Auffaelligkeiten des Modells ---
    override val warnFixedMatrix =
        "Ein animierter Knoten hat eine feste Matrix statt Position/Rotation/Skalierung — " +
            "die Animation wirkt dort nicht."
    override val warnEmptyChannels = "Eine Animation enthält keine Kanäle"
    override fun warnEmptyChannelsCount(count: Int) =
        "$count Animationen enthalten keine Kanäle"
    override val warnMissingTargetNode =
        "Ein Animationskanal zeigt auf einen Knoten, den es nicht gibt"
    override fun warnMissingTargetNodeCount(count: Int) =
        "$count Animationskanäle zeigen auf Knoten, die es nicht gibt"
    override val warnSkinNoJoints = "Ein Skin hat keine Gelenke"
    override val warnSkinMissingJoint =
        "Ein Skin verweist auf ein Gelenk, das es nicht gibt"
    override val warnSkinNoBindPose =
        "Ein Skin hat keine Bind-Pose-Matrizen — die Gelenke stehen in Ruhepose"
    override val warningsTitle = "Auffälligkeiten"
    override val resetFailedBody =
        "Zurücksetzen hat nicht geklappt — die Datenbank ist noch geöffnet. " +
            "Beende die App und starte sie neu."

    override fun bridgeGltfMissingSiblingsFmt(files: String) =
        "glTF braucht Begleitdateien, die nicht geladen werden konnten: $files"
    override fun bridgeSaveFailedFmt(reason: String) = "Speichern fehlgeschlagen: $reason"
    override val bridgeWebglBuildFailed =
        "Aus den WebGL-Puffern ließ sich kein gültiges GLB bauen"
    override fun bridgeWebglFailedFmt(reason: String) = "WebGL-Export fehlgeschlagen: $reason"
    override val bridgeStageUnavailable =
        "Diese Seite hat eine aeltere Fassung des Export-Skripts. Lade die " +
            "Seite neu und starte den Export erneut."

    override fun bridgeSavedWithoutAnimationFmt(reason: String) =
        // Kapitel 162: Vorher "Datei gespeichert, aber ohne Animation: $reason".
        // Das behauptete einen Animationsverlust auch dann, wenn nur Metadaten
        // fehlten, und dopelte den Begriff, wenn Animationen wirklich fehlten.
        "Datei gespeichert. Fehlt im Export: $reason"
    override val bridgeExportBusy = "Zu viele gleichzeitige Exporte — bitte kurz warten"
    override val bridgeExportNotStarted = "Export konnte nicht gestartet werden"
    override fun bridgeExportChunkFailedFmt(reason: String) =
        "Übertragung des Exports fehlgeschlagen: $reason"
    override val bridgeNoBuffers =
        "Es wurde noch keine Geometrie aufgezeichnet. Lade die Seite neu und " +
            "drehe das Modell einmal im Betrachter, damit es zeichnet — dann " +
            "starte den Export erneut."
    override val bridgeNoSceneFound =
        "Keine exportierbare Szene gefunden. Lade die Seite neu oder nutze die Liste " +
            "der erkannten Modelle."

    override fun bridgeWebglRepeatedDrawsFmt(count: Int) =
        if (count == 1) {
            // Kein Verlust — das Gegenteil. Der Text muss das sagen, sonst
            // sucht der Nutzer ein fehlendes Teil, das es nie gab.
            "Ein Bauteil wurde doppelt gezeichnet (Schatten- oder " +
                "Spiegel-Durchgang). Beide Kopien liegen deckungsgleich " +
                "uebereinander: Die Datei ist dadurch groesser als noetig, " +
                "und in der Vorschau kann die Flaeche flimmern. Es fehlt " +
                "nichts."
        } else {
            "$count Bauteile wurden doppelt gezeichnet (Schatten- oder " +
                "Spiegel-Durchgaenge). Die Kopien liegen deckungsgleich " +
                "uebereinander: Die Datei ist dadurch groesser als noetig, " +
                "und in der Vorschau kann es flimmern. Es fehlt nichts."
        }

    override val bridgeNoSurfacesFound =
        "Die Ansicht zeichnet nur Punkte, keine Flaechen. Punkte lassen sich " +
            "nicht als Dreiecksnetz speichern — das Modell selbst ist da, es " +
            "hat nur keine Oberflaeche. Ein Punktwolken-Export waere eine " +
            "eigene Funktion."

    override val bridgeLostAnimationAndRigging = "Animationen und Rigging fehlen im Export"
    override val bridgeLostAnimationsOnly =
        "Animationen fehlen im Export (Rigging ist erhalten)"
    override val bridgeLostRiggingOnly =
        "Rigging fehlt im Export (Animationen sind erhalten)"
    override val bridgeLostMaterialsOnly =
        "Materialien fehlen im Export — das Modell kommt grau an"
    override val bridgeLostTexturesOnly =
        "Texturen fehlen im Export — das Modell kommt farblos an"
    override val bridgeLostMorphsOnly =
        "Blendshapes (Morph-Targets) fehlen im Export"
    override val bridgeLostLightsOnly =
        "Lichter fehlen im Export — die Szene kommt ohne Beleuchtung an"
    override val bridgeLostCamerasOnly =
        "Kameras fehlen im Export — feste Ansichten gehen verloren"
    override val bridgeLostMetadataOnly =
        "Metadaten (extras) fehlen im Export — Quellenangaben und Zusatzangaben gehen verloren"
    override fun bridgeWebglDroppedTrianglesFmt(count: Int) =
        "${count} Dreiecke fehlen: Sie zeigten auf Vertices, die im Puffer " +
            "nicht existieren. Der Rest ist vollstaendig."
    override fun bridgeWebglDroppedLinesFmt(count: Int) =
        "${count} Linien fehlen: Sie zeigten auf Vertices, die im Puffer " +
            "nicht existieren. Das uebrige Drahtgitter ist vollstaendig."
    override fun bridgeWebglSkippedMeshesFmt(count: Int) =
        "${count} Bauteile fehlen: Die Szene hat mehr Meshes, als in einem " +
            "Durchgang aufgezeichnet werden koennen. Lade die Seite neu und " +
            "exportiere erneut — oder sichere das Modell ueber die Netzwerk-Sicherung."
    override fun bridgeWebglSkippedPrimitivesFmt(count: Int) =
        // Der Zaehler zaehlt VERTICES, nicht Linien und nicht Punkte
        // (Kapitel 97). Vorher nannte der Text zwei Einheiten, die beide
        // nicht stimmten: Sechs Punkte ergaben "6 Linien oder Punkte",
        // obwohl es sechs PUNKTE waren — und im Rueckfallweg dieselben
        // sechs Punkte nur 3, weil dort durch zwei geteilt wurde.
        "${count} Punkte aus der Ansicht fehlen: Sie bestehen aus je einem " +
            "Vertex und lassen sich nicht als Flaechen darstellen. Linien " +
            "werden uebernommen, Punkte nicht. Moeglicherweise ist das " +
            "Modell als Punktwolke dargestellt."
    override fun bridgeWebglNonFiniteFmt(count: Int) =
        if (count == 1) {
            // "Eckpunkt" waere hier falsch: Der Zaehler zaehlt WERTE, und
            // ein Eckpunkt hat drei. Bei einem einzelnen Wert ist der
            // Eckpunkt nur in einer Achse verschoben (Kapitel 92).
            // Seit Kapitel 94 zaehlen alle Attribute mit, nicht nur die
            // Positionen. "Positionswert" waere damit wieder zu eng — und
            // genau dieser Fehler (ein Text, der weniger sagt als der
            // Zaehler) war das Thema von Kapitel 92.
            "Ein Wert im Modell war keine gueltige Zahl (unendlich oder " +
                "nicht darstellbar) und wurde auf 0 gesetzt. Das Modell kann " +
                "dadurch verbogen, falsch beleuchtet oder falsch texturiert " +
                "aussehen."
        } else {
            "$count Werte im Modell waren keine gueltigen Zahlen (unendlich " +
                "oder nicht darstellbar) und wurden auf 0 gesetzt. Das Modell " +
                "kann dadurch verbogen, falsch beleuchtet oder falsch " +
                "texturiert aussehen."
        }
    override fun bridgeWebglSkinningDroppedFmt(count: Int) =
        if (count == 1) {
            "Das Modell war fuer eine Knochenanimation vorbereitet: Seine " +
                "Knochenzuordnung (JOINTS_0) und/oder seine Gewichte " +
                "(WEIGHTS_0) lagen im Puffer, konnten aber nicht uebernommen " +
                "werden — ohne Skelett haette eine halbe Zuordnung falsch " +
                "gewirkt. Gespeichert ist die starre Pose."
        } else {
            // Der Zaehler zaehlt ATTRIBUTE, nicht Bauteile (Kapitel 96).
            // Gemessen: EIN Bauteil mit getrennter Knochenzuordnung und
            // getrennten Gewichten ergab `skinningDropped` 2 — der Text
            // behauptete daraufhin "2 Bauteile", und der Nutzer suchte ein
            // zweites Mesh, das es nicht gab.
            "$count Knochen-Angaben (Knochenzuordnung und/oder Gewichte) " +
                "konnten nicht uebernommen werden, weil der Export kein " +
                "Skelett enthaelt. Ohne Skelett haette eine halbe Zuordnung " +
                "falsch gewirkt. Gespeichert ist die starre Pose."
        }
    override fun bridgeWebglDroppedAttributesFmt(count: Int) =
        if (count == 1) {
            // Der Zaehler nennt ARTEN, nicht Vorkommnisse (Kapitel 95) — und
            // die Aufzaehlung muss vollstaendig sein: Der Recorder verwirft
            // auch Tangenten und die zweite UV-Ebene, nicht nur die drei
            // hier. Vorher behauptete der Text, es gaebe nur diese drei.
            "Eine Zusatzangabe des Modells (Texturkoordinaten, Normalen, " +
                "Farben, Tangenten oder eine zweite UV-Ebene) fehlt: Sie lag " +
                "nicht fuer alle Bauteile vor, und eine halb gefuellte Ebene " +
                "waere falsch. Das Modell ist an dieser Stelle schlichter als " +
                "das Original."
        } else {
            "$count Arten von Zusatzangaben (Texturkoordinaten, Normalen, " +
                "Farben, Tangenten, zweite UV-Ebene) lagen nicht fuer alle " +
                "Bauteile vor und fehlen. Eine halb gefuellte Ebene waere " +
                "falsch gewesen. Das Modell ist an diesen Stellen schlichter " +
                "als das Original."
        }
    override fun bridgeWebglDroppedBuffersFmt(count: Int, bytes: Int) =
        // Die Menge in einer Einheit, die zur Groesse passt (Kapitel 100).
        //
        // Der Befund: Von derselben Zahl hing die MB-Meldung ab, und aus
        // 54 KB wurden "Rund 1 MB ... (Grenze 24 MB)" — eine Ursache, die
        // hier nie gegriffen hatte. Jetzt steht die Menge HIER, in Bytes
        // oder Kilobytes, und die 24-MB-Meldung bleibt der Byte-Grenze.
        "Das Modell ist unvollstaendig: ${count} Puffer wurden nicht mehr " +
            "aufgezeichnet (Grenze 64 je Durchgang), darin " +
            (if (bytes >= 1048576) "${bytes / 1048576} MB"
             else if (bytes >= 1024) "${bytes / 1024} KB"
             else "$bytes Byte") +
            ". Das Uebrige ist gespeichert."
    override fun bridgeWebglPayloadTruncatedFmt(bytes: Int) =
        "Das Modell ist unvollstaendig: " +
            (if (bytes >= 1048576) "${bytes / 1048576} MB"
             else if (bytes >= 1024) "${bytes / 1024} KB"
             else "$bytes Byte") +
            " Geometrie passten nicht in einen Durchgang (Grenze 24 MB). " +
            "Das Uebrige ist gespeichert."
    override fun bridgeWebglInstancesFlattenedFmt(count: Int) =
        if (count == 1) {
            // Der Zaehler summiert INSTANZEN, nicht Aufrufe (Kapitel 99).
            // Bei einem Aufruf mit zwei Instanzen ist eine Kopie zu viel.
            "Ein Bauteil wurde mehrfach gezeichnet (per Instanzierung), " +
                "gespeichert ist nur eine Fassung: Wie der Shader die " +
                "Kopien platziert, steht nicht in den Puffern."
        } else {
            "$count Kopien von Bauteilen wurden gezeichnet, gespeichert ist " +
                "je Bauteil nur eine Fassung: Wie der Shader die Kopien " +
                "platziert, steht nicht in den Puffern."
        }
    override fun bridgeWebglFilteredQuadsFmt(count: Int) =
        "${count} Vollbild-Flaechen wurden verworfen: Sie sind Bildschirm-" +
            "Schritte, keine Bauteile. Ein flaches Modell mit vier Vertices " +
            "haette genauso ausgesehen."
    override val bridgeWebglTextureBlocked =
        "Die Textur liess sich nicht auslesen: Sie stammt von einer fremden " +
            "Adresse und der Browser sperrt die Pixel. Das Modell ist ohne " +
            "Bild gespeichert."
    override fun bridgeWebglCompressedTexturesFmt(count: Int) =
        "${count} Texturen liegen als GPU-Format vor (ASTC, ETC2 oder S3TC). " +
            "Sie lassen sich ohne Dekodierer nicht als Bild speichern; das " +
            "Modell ist ohne sie gespeichert."
    override val bridgeLostAnimationsAndMaterials =
        "Animationen und Materialien fehlen im Export"
    override fun bridgeWebglZeroNormalsFmt(count: Int) =
        if (count == 1) {
            "Eine Flächennormale war ein Nullvektor und hat keine Richtung — " +
                "die betroffene Stelle wird flach beleuchtet."
        } else {
            "$count Flächennormalen waren Nullvektoren und haben keine " +
                "Richtung — die betroffenen Stellen werden flach beleuchtet."
        }
    override fun bridgeWebglClampedColorsFmt(count: Int) =
        if (count == 1) {
            "Ein Farbwert lag ausserhalb von 0 bis 1 und wurde begrenzt. " +
                "Die Farben stimmen jetzt, können aber kräftiger sein als im Original."
        } else {
            "$count Farbwerte lagen ausserhalb von 0 bis 1 und wurden begrenzt. " +
                "Die Farben stimmen jetzt, können aber kräftiger sein als im Original."
        }
    override fun rendererGoneCrash() =
        "Die Seite wurde vom System beendet. Das passiert bei sehr großen " +
            "3D-Seiten — bitte erneut laden."
    override fun rendererGoneMemory() =
        "Der Speicher war voll, deshalb hat das System die Seite beendet. " +
            "Schließe andere Apps und lade erneut."

    override fun loadFailureOffline() =
        "Keine Internetverbindung. Prüfe WLAN oder mobile Daten und lade erneut."
    override fun loadFailureHostNotFound() =
        "Die Adresse führt zu keiner Seite. Prüfe die Schreibweise."
    override fun loadFailureConnection() =
        "Die Verbindung wurde abgelehnt. Manchmal blockiert ein Filter im Netz " +
            "die Seite — versuche es später noch einmal."
    override fun loadFailureTimeout() =
        "Die Seite hat zu lange nicht geantwortet. Versuche es erneut."
    override fun loadFailureBadUrl() =
        "Die Adresse ist ungültig. Prüfe die Schreibweise."
    override fun loadFailureUnsupportedScheme() =
        "Die Adresse kann diese App nicht laden — sie beginnt nicht mit https."
    override fun loadFailureRedirectLoop() =
        "Die Seite leitet endlos weiter. Öffne sie im Browser, um die richtige " +
            "Adresse zu finden."
    override fun loadFailureAuthentication() =
        "Die Seite verlangt eine Anmeldung, die hier nicht möglich ist. " +
            "Öffne sie im Browser."
    override fun loadFailureTooManyRequests() =
        "Der Server hat zu viele Anfragen abgelehnt. Warte kurz und lade erneut."

    override fun bridgeExportsAbandonedFmt(count: Int) =
        if (count == 1) {
            "Der laufende Export wurde abgebrochen, als du den Browser verlassen hast. " +
                "Bleib auf der Seite, bis das Modell in der Bibliothek steht."
        } else {
            "$count Exporte wurden abgebrochen, als du den Browser verlassen hast. " +
                "Bleib auf der Seite, bis die Modelle in der Bibliothek stehen."
        }
}
