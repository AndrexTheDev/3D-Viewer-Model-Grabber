package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Jedes Feld, das der Parser ausliest, muss bis zur Anzeige kommen.
 *
 * Der Befund dieser Runde kam aus einer Matrix, nicht aus einem Fehler:
 * `GlbParser` liest 25 Angaben aus dem GLB. Fuer vier davon endete der Weg
 * unterwegs — `cameraCount` wurde im Repository auf `1`/`0` zusammengelegt,
 * `extensionsRequired` nie gespeichert, `primitiveCount` nie angezeigt.
 *
 * Ein Feld, das gelesen und dann verworfen wird, ist eine Arbeit ohne
 * Ergebnis. Dieser Test haelt den Weg fest: Parser → Entity → Repository
 * → Detailansicht. Er prueft Namen im Quelltext, weil ein Kompilierfehler
 * hier nicht anschlaegt — ein Feld kann in allen vier Dateien existieren
 * und trotzdem nirgends zugewiesen werden.
 */
class ParserFieldCoverageTest {

    private fun source(rel: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/threed/app/$rel"),
            java.io.File("app/src/main/java/com/threed/app/$rel")
        )
        return (candidates.firstOrNull { it.exists() } ?: error("nicht gefunden: $rel")).readText()
    }

    /**
     * Felder, die bewusst nicht bis in die Anzeige gehen — mit Grund.
     * Wer hier etwas eintraegt, muss den Grund nennen.
     */
    private val allowedGaps = mapOf(
        // Parser-Ausführungsstatus steuert Annahme/Metadaten, ist keine Modellstatistik.
        "parseStatus" to "wird vor dem Speichern ausgewertet, nicht als Modellfeld persistiert",
        // Wird zu cameraCount/hasCameras verdichtet; die Zahl ist die Aussage.
        "hasCameras" to "wird als cameraCount angezeigt",
        // Sammelobjekte, deren Inhalt in Einzelfeldern steckt.
        "animation" to "Inhalt steckt in animationChannelCount/Duration/Paths",
        "animationStatus" to "Inhalt steckt in animationWarnings",
        // Kapitel 126: Hier stand "generatorVersion" mit dem Hinweis, dass
        // asset.version die glTF-Fassung und nicht die des Generators ist.
        // Die Analyse war richtig — behoben wurde nur die Luecke, nicht der
        // Name. Jetzt heisst das Feld wie das Feld in der Entity, und dieser
        // Eintrag ist nicht mehr noetig.
    )

    @Test
    fun `every parsed field reaches the entity`() {
        val parser = source("extraction/GlbParser.kt")
        val entity = source("data/db/ExtractedModelEntity.kt")
        val block = parser.substringAfter("data class Stats(").substringBefore("\n    )")
        val fields = Regex("""val (\w+):""").findAll(block).map { it.groupValues[1] }.toList()
        assertTrue("keine Felder gefunden — Regex passt nicht mehr", fields.size >= 20)

        val missing = fields.filter { field ->
            field !in allowedGaps && !Regex("""val $field:""").containsMatchIn(entity)
        }
        assertTrue(
            "Diese Felder liest der Parser, speichert aber niemand: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun `every stored field is assigned by the repository`() {
        val entity = source("data/db/ExtractedModelEntity.kt")
        val repository = source("data/ModelRepository.kt")
        val block = entity.substringAfter("data class ExtractedModelEntity(")
            .substringBefore("\n) {")
        val fields = Regex("""val (\w+):""").findAll(block).map { it.groupValues[1] }.toList()
        assertTrue("keine Felder gefunden", fields.size >= 20)

        // Diese Felder setzt der Aufrufer (Datei, URL, Zeitpunkt), nicht stats.
        val fromCaller = setOf(
            "id", "name", "sourceUrl", "sourcePage", "format", "extractionSource",
            "sizeBytes", "filePath", "thumbnailPath", "extractedAt", "isFavorite"
        )
        val missing = fields.filter { field ->
            field !in fromCaller && !Regex("""\b$field\s*=""").containsMatchIn(repository)
        }
        assertTrue(
            "Diese Spalten speichert niemand: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun `camera count is a number, not a flag`() {
        // Vorher: cameraCount = if (stats.hasCameras) 1 else 0
        val repository = source("data/ModelRepository.kt")
        assertTrue(
            "cameraCount wird wieder aus einem Ja/Nein abgeleitet — dann ist " +
                "ein Modell mit vier Ansichten nicht von einem mit einer zu unterscheiden",
            !repository.contains("cameraCount = if (")
        )
        assertTrue(repository.contains("cameraCount = stats.cameraCount"))
    }

    @Test
    fun `required extensions are stored separately`() {
        // extensionsUsed heisst "kann vorkommen", extensionsRequired heisst
        // "ohne mich nicht darstellbar". Eine gemeinsame Liste verliert den
        // Unterschied.
        val entity = source("data/db/ExtractedModelEntity.kt")
        val repository = source("data/ModelRepository.kt")
        val detail = source("ui/detail/ModelDetailScreen.kt")
        assertTrue("extensionsRequired fehlt in der Entity", entity.contains("val extensionsRequired"))
        assertTrue("extensionsRequired wird nicht gespeichert", repository.contains("extensionsRequired = stats.extensionsRequired"))
        assertTrue("extensionsRequired wird nicht angezeigt", detail.contains("model.extensionsRequired"))
    }

    @Test
    fun `the dropped triangle message is translated`() {
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue(messages.contains("WEBGL_DROPPED_TRIANGLES"))
        assertTrue(messages.contains("bridgeWebglDroppedTrianglesFmt"))
    }

    @Test
    fun `der Verlust durch das Zeichenaufruf-Limit wird gemeldet`() {
        // Der Befund: MAX_DRAW_CALLS war 16, `tooManyDraws` wurde gesetzt,
        // aber nie in den Payload geschrieben — 20 Meshes gezeichnet,
        // 16 geliefert, kein Wort darueber. Geprueft wird die ganze Kette,
        // weil jede Station fuer sich richtig aussehen kann: das Skript
        // zaehlt, der Parser liest, die Bruecke meldet.
        // Die Skripte liegen nicht unter src/main/java; `source()` sucht
        // dort. Deshalb hier ein eigener Pfad.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript zaehlt die uebersprungenen Aufrufe",
            hooks.contains("skippedDraws"))
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest das Feld", builder.contains("skippedDraws"))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es", bridge.contains("WEBGL_SKIPPED_MESHES"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert", messages.contains("WEBGL_SKIPPED_MESHES"))
    }

    @Test
    fun `der Verlust von Linien und Punkten wird gemeldet`() {
        // Der Befund: `appendTriangles` zaehlte Linien und Punkte, weil sie
        // sich nicht als Dreiecke darstellen lassen. Der Zaehler stand aber
        // nirgends im Payload — ein Liniennetz ergab eine leere Datei, und
        // niemand erfuhr, warum.
        //
        // Geprueft wird die ganze Kette: Skript schreibt das Feld, Parser
        // liest es, Bruecke meldet es, Meldung existiert. Jede Station
        // allein kann richtig aussehen.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript schreibt das Feld in den Payload",
            hooks.contains("skippedPrimitives:"))
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest das Feld",
            builder.contains("\"skippedPrimitives\""))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es",
            bridge.contains("WEBGL_SKIPPED_PRIMITIVES"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert",
            messages.contains("WEBGL_SKIPPED_PRIMITIVES"))
    }

    @Test
    fun `keine Funktion im Skript ist ungerufen`() {
        // Kapitel 108: Drei Funktionen standen in den Skripten und wurden
        // nirgends gerufen — `uintsFromBuffer`, `ushortsFromBuffer` (Reste
        // eines frueheren Index-Lesers) und `blobUrlFromBase64` (die
        // Decoder-Pfade laufen ueber den WebViewClient, nicht ueber Blobs).
        //
        // Toter Code in einem Skript ist teurer als anderswo: Er sieht wie
        // eine Alternative aus. Wer den Index-Leser anfasst und
        // `ushortsFromBuffer` fuer den aktuellen haelt, aendert nichts und
        // merkt es nicht.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        val definiert = Regex("^\\s*function\\s+(\\w+)\\s*\\(", RegexOption.MULTILINE)
            .findAll(hooks).map { it.groupValues[1] }.toSet()
        val ungerufen = definiert.filter { name ->
            Regex("\\b" + Regex.escape(name) + "\\b").findAll(hooks).count() <= 1
        }
        assertTrue("Funktionen ohne Aufrufer: $ungerufen", ungerufen.isEmpty())
    }

    @Test
    fun `die WebGL-Byte-Grenze steht nur an einer Stelle`() {
        // Kapitel 105: In Kapitel 103 hatte ich `"24"` als Literal an die
        // Meldung geschrieben — derselbe Fehler wie das Literal aus
        // Kapitel 96, nur eine Ebene hoeher. Die Zahl ist im Skript
        // definiert (`MAX_PAYLOAD_BYTES`); hier stand sie noch einmal
        // getippt. Zwei Konstanten, die auseinanderlaufen koennen, ohne dass
        // es jemand merkt — und der Text nennt dann eine Grenze, die nicht
        // mehr gilt.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()

        // Die Grenze aus dem Skript lesen, nicht raten.
        val m = Regex("MAX_PAYLOAD_BYTES = (\\d+) \\* 1024 \\* 1024").find(hooks)
        assertTrue("MAX_PAYLOAD_BYTES im Skript nicht gefunden", m != null)
        val grenzeMb = m!!.groupValues[1].toInt()
        assertEquals(
            "Die Kotlin-Konstante nennt eine andere Grenze als hooks.js",
            grenzeMb, WEBGL_PAYLOAD_LIMIT_MB
        )

        // Und die Meldung tippt die Zahl nicht mehr selbst.
        val client = source("extraction/ExtractorWebViewClient.kt")
        assertTrue("die Grenze wird als Literal getippt",
            !client.contains("EXPORT_TOO_LARGE,\n                    \"2"))
        assertTrue("die Meldung nutzt die Konstante",
            client.contains("WEBGL_PAYLOAD_LIMIT_MB"))
    }

    @Test
    fun `die beiden Puffergrenzen bleiben getrennt`() {
        // Kapitel 100: `droppedBytes` speist die 24-MB-Meldung,
        // `countLimitBytes` die Anzahl-Meldung. Laeuft eins in das andere,
        // nennt die Oberflaeche eine Ursache, die nicht gegriffen hat.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript trennt die Bytes der Anzahlgrenze",
            hooks.contains("countLimitBytes"))
        assertTrue("Skript schreibt beide Felder in den Payload",
            hooks.contains("countLimitBytes: recorder.countLimitBytes"))

        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest countLimitBytes",
            builder.contains("\"countLimitBytes\""))

        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke reicht die Menge zur Anzahl-Meldung",
            bridge.contains("result.countLimitBytes"))
        // Und sie rechnet NICHT mehr selbst in MB um — genau das machte aus
        // 54 KB "1 MB".
        assertTrue("Bruecke rundet noch auf MB",
            !bridge.contains("droppedBytes / (1024 * 1024)"))
    }

    @Test
    fun `die Instanzmeldung rechnet die Zusatzkopien aus`() {
        // Kapitel 99: Die Bruecke darf nicht `instanceCount` durchreichen —
        // das war die Summe der Instanzen und ergab "6 Kopien" fuer zwei
        // Bauteile mit je drei Instanzen. Sie muss rechnen:
        //   Zusatzkopien = (gezaehlt + verschluckt) - gespeicherte Aufrufe
        // Dieser Test prueft die Rechnung im Quelltext, weil es hier keine
        // laufende JsBridge gibt (kein Android-Framework im Test).
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest instanceOverflow",
            builder.contains("\"instanceOverflow\""))
        assertTrue("Parser liest instanceDraws",
            builder.contains("\"instanceDraws\""))

        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke beruecksichtigt den Ueberlauf",
            bridge.contains("result.instanceOverflow"))
        assertTrue("Bruecke zieht die gespeicherten Aufrufe ab",
            bridge.contains("result.instanceDraws"))
        // Und sie meldet NICHT mehr die rohe Instanzzahl — genau das war der
        // Fehler.
        assertTrue("Bruecke meldet noch die rohe Summe",
            !bridge.contains("result.instanceCount.toString()"))
    }

    @Test
    fun `die Wiederholungszahl erreicht die Oberflaeche`() {
        // Kapitel 98: Die Kette hat vier Glieder, und jedes kann reissen.
        // Der Test prueft alle vier — ein Feld, das im Recorder steht und im
        // Parser fehlt, ist so still wie eines, das niemand anzeigt.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript zaehlt die Wiederholung",
            hooks.contains("recorder.repeatedDraws"))
        assertTrue("Skript schreibt das Feld in den Payload",
            hooks.contains("repeatedDraws:"))

        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest das Feld",
            builder.contains("\"repeatedDraws\""))

        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es",
            bridge.contains("WEBGL_REPEATED_DRAWS"))

        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert",
            messages.contains("WEBGL_REPEATED_DRAWS"))
    }

    @Test
    fun `der Verlust durch die Groessengrenze wird gemeldet`() {
        // Der Befund: `oversize` wurde nur gemeldet, wenn gar kein Puffer
        // durchkam. Ueberschritt die Szene die Grenze nur teilweise,
        // entstand ein Modell mit fehlenden Bauteilen, das wie ein
        // vollstaendiges aussah.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript zaehlt die verworfenen Bytes",
            hooks.contains("droppedBytes:"))
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest das Feld",
            builder.contains("\"droppedBytes\""))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es",
            bridge.contains("WEBGL_PAYLOAD_TRUNCATED"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert",
            messages.contains("WEBGL_PAYLOAD_TRUNCATED"))
    }

    @Test
    fun `instanzierte Kopien werden gemeldet statt erfunden`() {
        // Der Befund: Das Skript schrieb `instanceCount` in den Payload,
        // gelesen hat es niemand. Ein Aufruf mit 2 Instanzen ergab ein
        // GLB mit einer Kopie — das Modell sah aus wie ein Einzelstueck.
        //
        // Die Kopien werden NICHT geraten: Wie der Shader ein
        // Instanz-Attribut verwendet, steht nicht in den Puffern. Der
        // Verlust wird benannt.
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest die Instanzzahl",
            builder.contains("\"instanceCount\""))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es",
            bridge.contains("WEBGL_INSTANCES_FLATTENED"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert",
            messages.contains("WEBGL_INSTANCES_FLATTENED"))
    }

    @Test
    fun `stille Filter und gesperrte Texturen werden gemeldet`() {
        // Der Befund: `filteredQuads` und `textureBlocked` wurden im Skript
        // gesetzt und von niemandem gelesen. Beide sind Aussagen ueber den
        // Export: Der eine sagt, dass etwas bewusst weggelassen wurde, der
        // andere, dass etwas nicht lesbar war. Nach der
        // Maximalfidelity-Vorgabe darf keiner davon still bleiben.
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest filteredQuads",
            builder.contains("\"filteredQuads\""))
        assertTrue("Parser liest textureBlocked",
            builder.contains("\"textureBlocked\""))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet die Quads",
            bridge.contains("WEBGL_FILTERED_QUADS"))
        assertTrue("Bruecke meldet die gesperrte Textur",
            bridge.contains("WEBGL_TEXTURE_BLOCKED"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung fuer Quads existiert",
            messages.contains("WEBGL_FILTERED_QUADS"))
        assertTrue("Meldung fuer Textur existiert",
            messages.contains("WEBGL_TEXTURE_BLOCKED"))
    }

    @Test
    fun `komprimierte Texturen werden erkannt und gemeldet`() {
        // Der Befund: `compressedTexImage2D` war gar nicht angehaengt, und
        // die Dokumentation behauptete, solche Uploads liefen ueber
        // `textureBlocked`. Gemessen: der Hook existierte nicht.
        val hooksFile = listOf(
            java.io.File("src/main/assets/js/hooks.js"),
            java.io.File("app/src/main/assets/js/hooks.js")
        ).firstOrNull { it.exists() } ?: error("hooks.js nicht gefunden")
        val hooks = hooksFile.readText()
        assertTrue("Skript haengt compressedTexImage2D an",
            hooks.contains("compressedTexImage2D ="))
        assertTrue("Skript schreibt den Zaehler in den Payload",
            hooks.contains("compressedTextures:"))
        val builder = source("extraction/GlbBuilder.kt")
        assertTrue("Parser liest das Feld",
            builder.contains("\"compressedTextures\""))
        val bridge = source("extraction/JsBridge.kt")
        assertTrue("Bruecke meldet es",
            bridge.contains("WEBGL_COMPRESSED_TEXTURES"))
        val messages = source("ui/i18n/BridgeMessages.kt")
        assertTrue("Meldung existiert",
            messages.contains("WEBGL_COMPRESSED_TEXTURES"))
    }
}
