package com.threed.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Betatest: Prueft die **ausgelieferten Artefakte**, nicht die Logik.
 *
 * Die Unit-Tests sagen, dass die Funktionen tun, was sie sollen. Sie sagen
 * nicht, ob die Dateien, aus denen die APK gebaut wird, noch zusammenpassen.
 * Genau dort lagen in frueheren Runden Fehler, die auf dem Geraet sichtbar
 * wurden und in keinem Unit-Test auffielen:
 *
 *  - Ein `@JavascriptInterface` fehlte in den ProGuard-Regeln → im
 *    Release-Build hiess die Methode nach dem Obfuskieren anders, und die
 *    JS-Bruecke rief ins Leere. Der Debug-Build lief einwandfrei.
 *  - Das FileProvider-Manifest und die Pfade in `file_paths.xml` passten
 *    nicht zusammen → "In anderer App oeffnen" scheiterte nur im Release
 *    (die applicationId hat dort ein anderes Paket).
 *  - Eine JS-Datei wurde umbenannt, der Asset-Name im Kotlin-Code blieb →
 *    die Extraktion war still abgeschaltet, ohne Fehlermeldung.
 *
 * Diese Klasse liest deshalb die Quelldateien der ausgelieferten Artefakte.
 * Sie braucht kein Android und laeuft in derselben CI wie die Unit-Tests.
 */
class ReleaseArtifactsTest {

    // --- Dateizugriff ---------------------------------------------------

    /**
     * Findet eine Datei relativ zum Projekt — egal, ob Gradle im
     * Projektwurzel- oder im Modulverzeichnis arbeitet.
     */
    private fun projectFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("app/../$path")
        )
        return candidates.firstOrNull { it.exists() }
            ?: throw AssertionError(
                "Datei nicht gefunden: $path (cwd=${File(".").absolutePath})"
            )
    }

    private fun read(path: String): String = projectFile(path).readText()

    // --- ProGuard / R8 --------------------------------------------------

    @Test
    fun `js bridge methods survive obfuscation`() {
        // Ohne diese Regel ruft die Seite im Release-Build eine Methode auf,
        // die es unter diesem Namen nicht mehr gibt. addJavascriptInterface
        // meldet das nicht — der Aufruf landet einfach nirgends.
        val rules = read("app/proguard-rules.pro")
        assertTrue(
            "JsBridge nicht von ProGuard ausgenommen",
            rules.contains("com.threed.app.extraction.JsBridge")
        )
        assertTrue(
            "JavascriptInterface-Methoden nicht geschuetzt",
            rules.contains("@android.webkit.JavascriptInterface")
        )
    }

    @Test
    fun `every class reached only by name is kept`() {
        // Dieselbe Fehlerklasse wie oben, nur breiter: Alles, was R8 nicht
        // ueber einen direkten Aufruf sieht, muss ausgenommen sein. Diese
        // Liste ist die Absicherung gegen "hat im Debug funktioniert".
        val rules = read("app/proguard-rules.pro")
        val keepFor = mapOf(
            "Kotlin-Serialisierung" to "kotlinx.serialization.KSerializer",
            "Filament (JNI)" to "com.google.android.filament",
            "SceneView" to "io.github.sceneview",
            "native Methoden" to "native <methods>"
        )
        keepFor.forEach { (label, needle) ->
            assertTrue("$label nicht ausgenommen", rules.contains(needle))
        }
    }

    @Test
    fun `bridge keep covers the whole class`() {
        // Die alte Regel schuetzte nur die Methoden. Der Klassenname selbst
        // steht im injizierten JS ("ThreeDBridge"), und R8 benennt ihn um,
        // wenn er nicht ausgenommen ist.
        val rules = read("app/proguard-rules.pro")
        assertTrue(
            "JsBridge-Klasse nicht vollstaendig ausgenommen",
            Regex("""-keep\s+class\s+com\.threed\.app\.extraction\.JsBridge""")
                .containsMatchIn(rules)
        )
    }

    @Test
    fun `room classes are kept`() {
        val rules = read("app/proguard-rules.pro")
        assertTrue("RoomDatabase nicht geschuetzt", rules.contains("androidx.room.RoomDatabase"))
    }

    @Test
    fun `release build keeps shrinking enabled`() {
        // Die Regeln oben sind nur dann wirksam, wenn R8 laeuft. Wer das
        // abschaltet, merkt einen Fehler in den Regeln nie.
        val gradle = read("app/build.gradle.kts")
        assertTrue("Minify im Release aus", gradle.contains("isMinifyEnabled = true"))
        assertTrue("Resource-Shrinking aus", gradle.contains("isShrinkResources = true"))
    }

    @Test
    fun `release signing reads the keystore from the environment`() {
        // Ein eingecheckter Keystore mit Passwort waere ein
        // Sicherheitsproblem, ein hart kodierter Pfad ein Fehlschlag fuer
        // jeden anderen. Deshalb: Umgebungsvariable, und ohne sie eine
        // unsignierte APK statt eines Build-Abbruchs.
        val gradle = read("app/build.gradle.kts")
        assertTrue("Keystore nicht aus der Umgebung", gradle.contains("THREED_KEYSTORE"))
        assertTrue(
            "Passwort nicht aus der Umgebung",
            gradle.contains("THREED_KEYSTORE_PASSWORD")
        )
        listOf(".jks", ".keystore").forEach { suffix ->
            assertFalse(
                "Keystore-Datei im Repository ($suffix)",
                projectFile("app").walkTopDown().any { it.name.endsWith(suffix) }
            )
        }
        // Und: die Zuweisung steht unter einer Bedingung — ohne Keystore
        // darf sie nicht ausgefuehrt werden, sonst bricht jeder Build.
        val assignment = gradle.indexOf("signingConfig = signingConfigs.getByName")
        assertTrue("Signing-Zuweisung fehlt", assignment >= 0)
        val guard = gradle.lastIndexOf("if (releaseKeystore != null)", assignment)
        assertTrue("Signing ohne Keystore-Bedingung", guard >= 0)
        // Die Bedingung muss zur Zuweisung gehoeren, nicht zu einem
        // frueheren Block: dazwischen darf kein weiteres "buildTypes {" liegen.
        assertFalse(
            "Signing-Zuweisung ausserhalb der Bedingung",
            gradle.substring(guard, assignment).contains("buildTypes {")
        )
    }

    // --- Manifest und FileProvider -------------------------------------

    @Test
    fun `file provider authority matches the code`() {
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(
            "FileProvider nicht im Manifest",
            manifest.contains("androidx.core.content.FileProvider")
        )
        // Der Code baut die Authority aus der applicationId.
        val store = read("app/src/main/java/com/threed/app/data/ModelFileStore.kt")
        assertTrue(
            "Authority im Code passt nicht zum Manifest-Platzhalter",
            store.contains("\${appContext.packageName}.fileprovider") ||
                store.contains("\$packageName.fileprovider")
        )
        assertTrue(manifest.contains("\${applicationId}.fileprovider"))
    }

    @Test
    fun `file provider paths cover models and thumbnails`() {
        // Beide Verzeichnisse werden exportiert/geoeffnet. Fehlt eins,
        // scheitert der Intent mit "Failed to find configured root".
        val paths = read("app/src/main/res/xml/file_paths.xml")
        assertTrue("models fehlt", paths.contains("models"))
        assertTrue("thumbs fehlt", paths.contains("thumbs"))
    }

    @Test
    fun `storage permission is capped at the legacy range`() {
        // Ab Android 10 laeuft der Export ueber MediaStore. Eine
        // unbeschraenkte WRITE_EXTERNAL_STORAGE waere eine unnoetige
        // Berechtigung — und ein Grund, die App nicht zu installieren.
        val manifest = read("app/src/main/AndroidManifest.xml")
        // Das Attribut steht im selben Element, aber nicht zwingend in
        // derselben Zeile — das mehrzeilige <uses-permission> reicht vom
        // Namen bis zum schliessenden "/>".
        val start = manifest.indexOf("WRITE_EXTERNAL_STORAGE")
        assertTrue("Berechtigung nicht gefunden", start >= 0)
        // Grenze am naechsten schliessenden "/>" — nicht am ersten, das
        // koennte in einem Kommentar davor stehen.
        val rest = manifest.substring(maxOf(0, manifest.lastIndexOf('<', start)))
        val element = rest.substringBefore("/>")
        assertTrue("maxSdkVersion fehlt im Element: $element", element.contains("maxSdkVersion"))
        assertTrue("maxSdkVersion zu hoch: $element", element.contains("28"))
    }

    @Test
    fun `newer manifest attributes declare the api they need`() {
        // dataExtractionRules gibt es erst ab API 31. Ohne tools:targetApi
        // warnt Lint, und die Warnung faellt beim naechsten Mal niemandem
        // mehr auf.
        val manifest = read("app/src/main/AndroidManifest.xml")
        if (manifest.contains("dataExtractionRules")) {
            val sdk = Regex("""tools:targetApi="(\d+)"""")
                .find(manifest)?.groupValues?.get(1)?.toIntOrNull()
            assertNotNull("tools:targetApi fehlt", sdk)
            assertTrue("tools:targetApi zu niedrig: $sdk", sdk!! >= 31)
        }
    }

    @Test
    fun `backup rules only use valid domains`() {
        // Lint hat genau das gefunden: <exclude domain="cache"> ist ungueltig
        // (erlaubt sind file, database, sharedpref, external und die
        // device_-Varianten). Cache sichert Android ohnehin nicht.
        // Der Fehler kostete zwei CI-Laeufe, weil Lint nur den ersten von
        // drei meldet — deshalb steht die Pruefung jetzt hier, wo sie im
        // Klartext mit dem Dateinamen erscheint.
        val valid = setOf(
            "file", "database", "sharedpref", "external", "root",
            "device_file", "device_database", "device_sharedpref", "device_root"
        )
        listOf("backup_rules.xml", "data_extraction_rules.xml").forEach { name ->
            val xml = read("app/src/main/res/xml/$name")
            Regex("""domain="([a-z_]+)"""")
                .findAll(xml)
                .map { it.groupValues[1] }
                .forEach { domain ->
                    assertTrue(
                        "$name: ungueltige Domain '$domain' (erlaubt: $valid)",
                        domain in valid
                    )
                }
        }
    }

    @Test
    fun `res xml files are well formed`() {
        // Ein zerbrochenes XML faellt sonst erst im Resource-Merge auf —
        // mit einer Meldung, die die eigentliche Datei nicht nennt.
        val dir = projectFile("app/src/main/res/xml")
        dir.listFiles()?.filter { it.extension == "xml" }?.forEach { file ->
            val text = file.readText()
            assertTrue("${file.name}: kein XML-Kopf", text.contains("<?xml"))
            val (opened, closed) = tagStructure(text)
            assertEquals(
                "${file.name}: Tags unausgeglichen " +
                    "(geoeffnet=$opened, geschlossen=$closed)",
                opened.sorted(),
                closed.sorted()
            )
        }
    }

    @Test
    fun `tag structure check ignores comments and self-closing tags`() {
        // Der Selbsttest: Genau daran ist die erste Fassung gescheitert.
        // `<exclude ... />` ist ein vollstaendiges Element und darf nicht
        // als offen zaehlen; Beispiele in Kommentaren erst recht nicht.
        val (opened, closed) = tagStructure(
            """
            <?xml version="1.0"?>
            <!-- Beispiel: <exclude domain="file" path="x/" /> -->
            <root>
                <child domain="a" />
                <child2 />
            </root>
            """.trimIndent()
        )
        assertEquals(listOf("root"), opened)
        assertEquals(listOf("root"), closed)
    }

    /**
     * Oeffnende und schliessende Tags eines XML-Dokuments.
     *
     * Kommentare fliegen zuerst raus (dort stehen in diesen Dateien
     * Beispiele), dann die selbstschliessenden Tags — die sind vollstaendig
     * und duerfen nicht als offen zaehlen.
     */
    private fun tagStructure(text: String): Pair<List<String>, List<String>> {
        val withoutComments = text.replace(
            Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL),
            ""
        )
        val withoutSelfClosing = withoutComments.replace(
            Regex("""<[a-zA-Z-][^>]*/>"""),
            ""
        )
        val opened = Regex("""<([a-zA-Z-]+)[^>]*>""")
            .findAll(withoutSelfClosing)
            .map { it.groupValues[1] }
            .filter { it != "?xml" && !it.startsWith("?") }
            .toList()
        val closed = Regex("""</([a-zA-Z-]+)>""")
            .findAll(withoutSelfClosing)
            .map { it.groupValues[1] }
            .toList()
        return opened to closed
    }

    @Test
    fun `legacy storage permission is actually requested at runtime`() {
        // Der eigentliche Befund dieser Runde: WRITE_EXTERNAL_STORAGE stand
        // im Manifest, aber der Code fragte sie nie an. Auf Android 8/9 ist
        // sie eine *Laufzeit*-Berechtigung — ohne Anfrage scheitert jeder
        // Export, und die Meldung sprach vom freien Speicherplatz.
        //
        // Ein Manifest ohne Anfrage ist eine Berechtigung, die nichts
        // bewirkt; eine Anfrage ohne Manifest-Eintrag wird sofort
        // abgelehnt. Beides muss zusammenpassen.
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(
            "WRITE_EXTERNAL_STORAGE fehlt im Manifest",
            manifest.contains("WRITE_EXTERNAL_STORAGE")
        )

        val detail = read("app/src/main/java/com/threed/app/ui/detail/ModelDetailScreen.kt")
        assertTrue(
            "Berechtigung wird nie angefragt",
            detail.contains("RequestPermission()")
        )
        assertTrue(
            "Anfrage betrifft nicht die Speicher-Berechtigung",
            detail.contains("Manifest.permission.WRITE_EXTERNAL_STORAGE")
        )
        // Und: nicht blind anfragen, wo sie gar nicht noetig ist (ab API 29).
        assertTrue(
            "keine Versionspruefung vor der Anfrage",
            detail.contains("Build.VERSION_CODES.Q")
        )
    }

    @Test
    fun `every permission in the manifest has a purpose`() {
        // Drei Berechtigungen sind vertretbar; jede weitere muesste hier
        // bewusst ergaenzt werden. So faellt eine versehentlich
        // hinzugefuegte Berechtigung auf, bevor sie jemand bemerkt.
        val manifest = read("app/src/main/AndroidManifest.xml")
        val permissions = Regex("""android\.permission\.([A-Z_]+)""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
        val allowed = setOf("INTERNET", "ACCESS_NETWORK_STATE", "WRITE_EXTERNAL_STORAGE")
        assertEquals(
            "Unerwartete Berechtigung im Manifest: ${permissions - allowed}",
            allowed,
            permissions
        )
    }

    @Test
    fun `cleartext traffic stays disabled`() {
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
    }

    @Test
    fun `only internet permissions are requested`() {
        val manifest = read("app/src/main/AndroidManifest.xml")
        val permissions = Regex("""android:name="android\.permission\.([A-Z_]+)"""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(
            "Unerwartete Berechtigung angefordert",
            setOf("INTERNET", "ACCESS_NETWORK_STATE", "WRITE_EXTERNAL_STORAGE"),
            permissions
        )
    }

    @Test
    fun `custom tabs service is declared`() {
        // Ohne die Service-Deklaration findet PackageManager keinen
        // Custom-Tabs-Browser und der Login landet im WebView (dort scheitert
        // er bei Google).
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(
            manifest.contains("androidx.browser.customtabs.CustomTabsService")
        )
        assertTrue(manifest.contains("customtabs.action.CustomTabsService"))
    }

    @Test
    fun `backup is not silently carrying the library`() {
        // Die Bibliothek kann hunderte MB enthalten. Ein automatisches
        // Backup laedt das in die Cloud — ohne dass der Nutzer es weiss.
        val manifest = read("app/src/main/AndroidManifest.xml")
        val line = manifest.lines().first { it.contains("android:allowBackup") }
        // Entweder aus, oder es gibt eine Regel — beides ist vertretbar,
        // aber nicht "an ohne Regel".
        val hasRules = manifest.contains("fullBackupContent") ||
            manifest.contains("dataExtractionRules")
        assertTrue(
            "allowBackup ist an, aber es gibt keine Backup-Regel: $line",
            line.contains("false") || hasRules
        )

        // Wenn Regeln da sind, muessen sie die Modelldateien ausnehmen —
        // sonst landet die ganze Bibliothek in der Cloud.
        if (hasRules) {
            listOf("backup_rules.xml", "data_extraction_rules.xml").forEach { name ->
                val rules = read("app/src/main/res/xml/$name")
                assertTrue(
                    "$name nimmt models/ nicht aus",
                    rules.contains("path=\"models/\"")
                )
            }
        }
    }

    // --- Assets und die Namen, unter denen sie geladen werden -----------

    @Test
    fun `every asset the app loads exists`() {
        // Ein Tippfehler im Asset-Namen schaltet eine Strategie still ab:
        // readAsset() faengt die Ausnahme und liefert "". Die App laeuft
        // weiter, nur eben ohne Hooks.
        val client = read("app/src/main/java/com/threed/app/extraction/ExtractorWebViewClient.kt")
        val names = Regex("""readAsset\("([^"]+)"\)""").findAll(client)
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("Keine Asset-Aufrufe gefunden", names.isNotEmpty())
        names.forEach { name ->
            assertTrue(
                "Asset fehlt: $name",
                projectFile("app/src/main/assets/$name").exists()
            )
        }
    }

    @Test
    fun `the injected scripts are syntactically intact`() {
        // Ein Syntaxfehler in hooks.js macht die Seite nicht kaputt — der
        // Browser ueberspringt das Skript still. Die App sieht dann einfach
        // keine Modelle. Deshalb hier eine grobe Strukturpruefung, die ohne
        // JavaScript-Engine auskommt.
        listOf(
            "hooks.js", "three_export.js", "babylon_export.js",
            "decode_glb.js", "engine_export.js"
        )
            .forEach { name ->
                val js = read("app/src/main/assets/js/$name")
                assertTrue("$name ist leer", js.isNotBlank())
                // Klammerbilanz ausserhalb von Strings und Kommentaren.
                assertEquals(
                    "$name: Klammern unausgeglichen",
                    0,
                    bracketBalance(js)
                )
            }
    }

    /**
     * Klammerbilanz eines JS-Dokuments.
     *
     * Muss Strings, Template-Strings, Zeilen- und Blockkommentare **und
     * Regex-Literale** ignorieren. Ohne die Regex-Behandlung meldet die
     * Pruefung bei `/(model|mesh)/i` eine unausgeglichene Klammer — ein
     * Fehlalarm, der den Test wertlos macht (und beim ersten Lauf genau so
     * aufgetreten ist).
     *
     * Ein Regex-Literal beginnt mit `/` nur dort, wo ein Ausdruck beginnen
     * kann: nach einem Operator, einer oeffnenden Klammer oder am Anfang.
     * Nach einem Bezeichner oder `)` ist `/` eine Division.
     */
    private fun bracketBalance(js: String): Int {
        var balance = 0
        var i = 0
        // Letztes bedeutungsvolles Zeichen — entscheidet, ob "/" Regex oder
        // Division ist.
        var prev = ' '

        fun regexMayStart(): Boolean =
            prev == ' ' || "(,=:[!&|?{};+-*%~^<>".indexOf(prev) >= 0

        while (i < js.length) {
            val c = js[i]
            when {
                c == '/' && i + 1 < js.length && js[i + 1] == '/' -> {
                    while (i < js.length && js[i] != '\n') i++
                    prev = ' '
                }

                c == '/' && i + 1 < js.length && js[i + 1] == '*' -> {
                    i += 2
                    while (i + 1 < js.length && !(js[i] == '*' && js[i + 1] == '/')) i++
                    i++
                    prev = ' '
                }

                c == '\'' || c == '"' -> {
                    val quote = c
                    i++
                    while (i < js.length && js[i] != quote) {
                        if (js[i] == '\\') i++
                        i++
                    }
                    prev = 's'
                }

                c == '`' -> {
                    i++
                    while (i < js.length && js[i] != '`') {
                        if (js[i] == '\\') i++
                        i++
                    }
                    prev = 's'
                }

                c == '/' && regexMayStart() -> {
                    i++
                    var inClass = false
                    while (i < js.length) {
                        val ch = js[i]
                        if (ch == '\\') {
                            i += 2
                            continue
                        }
                        if (ch == '[') inClass = true
                        else if (ch == ']') inClass = false
                        else if (ch == '/' && !inClass) break
                        else if (ch == '\n') break
                        i++
                    }
                    prev = 's'
                }

                c == '{' || c == '(' || c == '[' -> {
                    balance++
                    prev = c
                }

                c == '}' || c == ')' || c == ']' -> {
                    balance--
                    prev = c
                }

                !c.isWhitespace() -> prev = c
            }
            i++
        }
        return balance
    }

    // --- Selbsttest der Pruefung ---------------------------------------
    // Der Klammerzaehler hat beim ersten Lauf einen Fehlalarm gemeldet:
    // `/(model|mesh)/i` enthaelt eine Klammer, aber keine Unausgeglichenheit.
    // Ein Werkzeug, das falsch warnt, wird beim naechsten Mal ignoriert —
    // deshalb wird es hier selbst geprueft.

    @Test
    fun `bracket check accepts a regex with parentheses`() {
        assertEquals(0, bracketBalance("var re = /(model|mesh)/i;"))
    }

    @Test
    fun `bracket check accepts a character class with brackets`() {
        assertEquals(0, bracketBalance("var re = /[}{]+/g;"))
    }

    @Test
    fun `bracket check still finds real imbalance`() {
        assertEquals(1, bracketBalance("function f() {"))
        assertEquals(-1, bracketBalance("}"))
        assertEquals(1, bracketBalance("if (a) { return [1, 2]; "))
        // Vollstaendig geschlossener Code ist ausgeglichen — die Gegenprobe.
        assertEquals(0, bracketBalance("if (a) { return [1, 2]; }"))
    }

    @Test
    fun `bracket check ignores strings and comments`() {
        assertEquals(0, bracketBalance("var s = '{ nicht zaehlen';"))
        assertEquals(0, bracketBalance("// { nur im Kommentar\nvar x = 1;"))
        assertEquals(0, bracketBalance("/* { auch hier */ var y = 2;"))
    }

    @Test
    fun `bracket check ignores template strings`() {
        assertEquals(0, bracketBalance("var t = `a { b } c`;"))
    }

    @Test
    fun `decoders are shipped for the compressed formats the app advertises`() {
        // Die App wirbt mit Draco, meshopt und KTX2. Fehlt ein Decoder,
        // scheitert das Entpacken genau bei den Modellen, fuer die es
        // gedacht ist — und der Nutzer sieht nur "hat nicht geklappt".
        val assets = projectFile("app/src/main/assets")
        val decoders = File(assets, "decoders")
        if (!decoders.exists()) return // Decoder werden per Skript nachgeladen

        val all = decoders.walkTopDown().filter { it.isFile }.map { it.name }.toList()
        // Draco und KTX2 liegen als eigene Dateien im Decoder-Ordner. meshopt
        // ist reines JavaScript und steckt im Three.js-Bundle — dort geprueft.
        val needed = mapOf(
            "Draco" to "draco_decoder",
            "KTX2/Basis" to "basis_transcoder"
        )
        needed.forEach { (label, needle) ->
            assertTrue(
                "$label-Decoder fehlt in assets/decoders ($needle)",
                all.any { it.contains(needle, ignoreCase = true) }
            )
        }

        val bundle = projectFile("app/src/main/assets/js/vendor/three_bundle.js")
        if (bundle.exists()) {
            assertTrue(
                "meshopt-Decoder fehlt im Bundle",
                bundle.readText().contains("meshopt", ignoreCase = true)
            )
        }
    }

    // --- Version und Migrationsverhalten -------------------------------

    @Test
    fun `database version is not silently changed without a migration path`() {
        // fallbackToDestructiveMigration bedeutet: Eine Versionserhoehung
        // loescht die Bibliothek des Nutzers. Das ist eine bewusste
        // Entscheidung (die Daten sind reproduzierbar), aber sie muss
        // dokumentiert sein — sonst wundert sich beim naechsten Update
        // jemand, warum alles weg ist.
        val db = read("app/src/main/java/com/threed/app/data/db/AppDatabase.kt")
        val version = Regex("""version\s*=\s*(\d+)""").find(db)
            ?.groupValues?.get(1)?.toIntOrNull()
        assertNotNull("Keine Datenbankversion gefunden", version)
        assertTrue("Version unplausibel: $version", version!! >= 1)

        val container = read("app/src/main/java/com/threed/app/di/AppContainer.kt")
        assertTrue(
            "Datenbank ohne definiertes Verhalten bei Versionswechsel",
            container.contains("fallbackToDestructiveMigration")
        )
    }

    @Test
    fun `version name and code are set`() {
        val gradle = read("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = "))
        assertTrue(gradle.contains("versionName = "))
        assertFalse(
            "Versionsname ist noch der Platzhalter",
            gradle.contains("versionName = \"\"")
        )
    }

    @Test
    fun `min sdk matches what the code assumes`() {
        // Der Code nutzt java.util.Base64 (ab API 26) und MediaStore.Downloads
        // (ab API 29, per Versionsabfrage geschuetzt). Ein niedrigeres minSdk
        // wuerde beim ersten Aufruf abstuerzen.
        val gradle = read("app/build.gradle.kts")
        val minSdk = Regex("""minSdk\s*=\s*(\d+)""").find(gradle)
            ?.groupValues?.get(1)?.toIntOrNull()
        assertNotNull("minSdk fehlt", minSdk)
        assertTrue("minSdk zu niedrig fuer java.util.Base64: $minSdk", minSdk!! >= 26)
    }
}
