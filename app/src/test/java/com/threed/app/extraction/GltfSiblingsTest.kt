package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Relative glTF-Verweise gegen die eigene URL aufloesen.
 *
 * Der teuerste Fehler waere hier, stillschweigend eine falsche URL zu
 * liefern: Dann laedt die App eine 404-Seite als Buffer herunter und baut
 * daraus ein GLB, das aussieht wie ein Modell. Deshalb prüfen die Tests
 * jede Form von relativem Pfad einzeln.
 */
class GltfSiblingsTest {

    private val base = "https://cdn.example.com/assets/models/chair.gltf"

    @Test
    fun `simple sibling stays in the same directory`() {
        assertEquals(
            "https://cdn.example.com/assets/models/chair.bin",
            GltfSiblings.resolve(base, "chair.bin")
        )
    }

    @Test
    fun `nested path is appended`() {
        assertEquals(
            "https://cdn.example.com/assets/models/textures/base.png",
            GltfSiblings.resolve(base, "textures/base.png")
        )
    }

    @Test
    fun `parent directory is resolved`() {
        assertEquals(
            "https://cdn.example.com/assets/shared/x.bin",
            GltfSiblings.resolve(base, "../shared/x.bin")
        )
    }

    @Test
    fun `several parent steps are resolved`() {
        assertEquals(
            "https://cdn.example.com/x.bin",
            GltfSiblings.resolve(base, "../../x.bin")
        )
    }

    @Test
    fun `escaping above the host is refused`() {
        // Ein Pfad kann nicht ueber den Wurzelpunkt hinaus. Wer hier eine URL
        // baut, landet bei einem fremden Pfad — besser ehrlich null.
        assertNull(GltfSiblings.resolve(base, "../../../x.bin"))
    }

    @Test
    fun `absolute path stays on the same host`() {
        assertEquals(
            "https://cdn.example.com/shared/x.bin",
            GltfSiblings.resolve(base, "/shared/x.bin")
        )
    }

    @Test
    fun `absolute url is kept as is`() {
        assertEquals(
            "https://other.example/y.bin",
            GltfSiblings.resolve(base, "https://other.example/y.bin")
        )
    }

    @Test
    fun `protocol relative url takes the base scheme`() {
        assertEquals(
            "https://other.example/y.bin",
            GltfSiblings.resolve(base, "//other.example/y.bin")
        )
    }

    @Test
    fun `query of the base is not carried over`() {
        // ?v=2 gehoert zur glTF, nicht zu den Dateien daneben.
        assertEquals(
            "https://cdn.example.com/assets/models/chair.bin",
            GltfSiblings.resolve("$base?v=2", "chair.bin")
        )
    }

    @Test
    fun `port in the base is kept`() {
        assertEquals(
            "http://localhost:8080/models/a.bin",
            GltfSiblings.resolve("http://localhost:8080/models/x.gltf", "a.bin")
        )
    }

    @Test
    fun `base without path works`() {
        assertEquals(
            "https://cdn.example.com/x.bin",
            GltfSiblings.resolve("https://cdn.example.com", "x.bin")
        )
    }

    @Test
    fun `dot segments are normalized`() {
        assertEquals(
            "https://cdn.example.com/assets/models/x.bin",
            GltfSiblings.resolve(base, "./x.bin")
        )
        assertEquals(
            "https://cdn.example.com/assets/models/x.bin",
            GltfSiblings.resolve(base, "a/../x.bin")
        )
    }

    @Test
    fun `garbage base is refused instead of guessed`() {
        assertNull(GltfSiblings.resolve("keine-url", "x.bin"))
        assertNull(GltfSiblings.resolve("scene-export://three#page#1", "x.bin"))
    }

    @Test
    fun `empty uri is refused`() {
        assertNull(GltfSiblings.resolve(base, ""))
        assertNull(GltfSiblings.resolve(base, "   "))
    }

    @Test
    fun `urls for pairs relative with absolute`() {
        val pairs = GltfSiblings.urlsFor(base, listOf("a.bin", "t/b.png"))
        assertEquals(
            listOf(
                "a.bin" to "https://cdn.example.com/assets/models/a.bin",
                "t/b.png" to "https://cdn.example.com/assets/models/t/b.png"
            ),
            pairs
        )
    }

    @Test
    fun `unresolvable entries are dropped, not faked`() {
        val pairs = GltfSiblings.urlsFor(base, listOf("../../../x.bin", "ok.bin"))
        assertEquals(listOf("ok.bin" to "https://cdn.example.com/assets/models/ok.bin"), pairs)
    }

    // ------------------------------------------------------------------
    // Kapitel 142: Eine Fehlerseite ist kein Buffer
    // ------------------------------------------------------------------

    @Test
    fun `die Lesefunktion kennt looksLikeHtml und benutzt es`() {
        // Der Beleg, der ohne den neuen Namen auskommt: `looksLikeHtml` gab es
        // in dieser Datei schon vor dem Kapitel — gerufen hat es niemand.
        // Dieser Test liest den Quelltext und verlangt, dass der Inhalt einer
        // heruntergeladenen Datei VOR der Annahme geprueft wird.
        //
        // Er ist damit auch mit der alten Fassung rot: dort stand in der
        // Annahme nur `it.size.toLong() <= MAX_FILE_BYTES`.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/extraction/GltfSiblingLoader.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        val anfang = text.indexOf("fun fetch(")
        assertTrue("fetch nicht gefunden", anfang >= 0)
        val ende = text.indexOf("\n    /**", anfang).let { if (it < 0) text.length else it }
        val rumpf = text.substring(anfang, ende)

        assertTrue(
            "fetch muss den Inhalt pruefen, nicht nur den Statuscode",
            rumpf.contains("looksLikeHtml") || rumpf.contains("isHtmlInsteadOfData")
        )
        // Und die Pruefung muss IN DER ANNAHME stehen (innerhalb von takeIf),
        // nicht davor und nicht danach: Sonst waeren die Bytes schon als
        // Buffer eingeordnet, wenn die Pruefung greift.
        //
        // Der erste Anlauf pruefte `indexOf("looksLikeHtml") > indexOf("takeIf") - 200`
        // — eine willkuerliche Zahl, und der Name stand gar nicht im Rumpf
        // (er wird in der Hilfsfunktion `isHtmlInsteadOfData` gerufen). CI hat
        // das gefunden. Jetzt wird der takeIf-Block gelesen und darin gesucht.
        val annahme = rumpf.substringAfter("takeIf", "")
        assertTrue("takeIf nicht gefunden", annahme.isNotEmpty())
        val block = annahme.substringBefore("}")
        assertTrue(
            "Die Inhaltspruefung muss in der takeIf-Annahme stehen, nicht daneben",
            block.contains("isHtmlInsteadOfData") || block.contains("looksLikeHtml")
        )
    }

    @Test
    fun `eine HTML-Fehlerseite mit Status 200 wird nicht als Buffer genommen`() {
        // Der Befund: `fetch` pruefte nur `responseCode !in 200..299`. Eine
        // Fehlerseite mit Status 200 kam damit als Buffer durch — und das ist
        // der Normalfall bei CDN-Fehlerantworten, Login-Walls und weichen
        // 404s. Der Repacker bettete die Bytes als Buffer ins GLB ein; das
        // Ergebnis liess sich oeffnen und die Geometrie war Muell.
        //
        // `looksLikeHtml` gab es bereits in dieser Datei — gerufen hat es
        // niemand. Hier wird geprueft, dass es jetzt mitentscheidet.
        val html = "<!DOCTYPE html><html><body>Access denied</body></html>"
            .toByteArray(Charsets.ISO_8859_1)
        assertTrue(
            "text/html ist eine Fehlerseite, kein Buffer",
            GltfSiblingLoader.isHtmlInsteadOfData(html, "text/html")
        )
        assertTrue(
            "Auch ohne passenden Content-Type: der Inhalt beginnt mit <",
            GltfSiblingLoader.isHtmlInsteadOfData(html, "")
        )
        assertTrue(
            "Ein Server, der octet-stream behauptet, aendert den Inhalt nicht",
            GltfSiblingLoader.isHtmlInsteadOfData(html, "application/octet-stream")
        )
    }

    @Test
    fun `ein echter Buffer bleibt ein Buffer`() {
        // Die Gegenprobe: Der Schutz darf keinen echten Buffer verwerfen.
        // glTF-BIN-Chunks beginnen mit Nutzdaten, Bilder mit ihrer Signatur.
        val glbBin = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0xFF.toByte(), 0x7F)
        assertFalse(
            GltfSiblingLoader.isHtmlInsteadOfData(glbBin, "application/octet-stream")
        )
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        )
        assertFalse(GltfSiblingLoader.isHtmlInsteadOfData(png, "image/png"))
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertFalse(GltfSiblingLoader.isHtmlInsteadOfData(jpeg, "image/jpeg"))
        // Und ein leerer Puffer ist kein HTML (er ist nur leer).
        assertFalse(GltfSiblingLoader.isHtmlInsteadOfData(ByteArray(0), ""))
    }

    @Test
    fun `ein XML-Dokument als Textur ist eine Fehlerseite`() {
        // Bekannter Fall: S3 liefert bei fehlendem Objekt ein XML-Dokument
        // mit Status 200. Es ist kein Buffer, sondern eine Nachricht.
        val xml = "<?xml version=\"1.0\"?><Error><Code>NoSuchKey</Code></Error>"
            .toByteArray(Charsets.ISO_8859_1)
        assertTrue(GltfSiblingLoader.isHtmlInsteadOfData(xml, ""))
    }

    @Test
    fun `groesserer Stream wird direkt an der Grenze verworfen`() {
        val input = java.io.ByteArrayInputStream(ByteArray(100) { it.toByte() })
        assertNull(BoundedInputRead.read(input, maxBytes = 5, bufferSize = 3))
        assertEquals("Es darf hoechstens ein Puffer ueber das Limit gelesen werden", 94, input.available())
    }

    @Test
    fun `Stream exakt am Limit bleibt erhalten`() {
        val expected = byteArrayOf(1, 2, 3, 4, 5)
        val actual = BoundedInputRead.read(
            java.io.ByteArrayInputStream(expected),
            maxBytes = expected.size.toLong(),
            bufferSize = 3
        )
        assertTrue(
            "Exakte Grenzgroesse muss angenommen werden",
            actual != null && expected.contentEquals(actual)
        )
    }

    @Test
    fun `fetch benutzt begrenztes Lesen statt readBytes`() {
        val source = listOf(
            java.io.File("src/main/java/com/threed/app/extraction/GltfSiblingLoader.kt"),
            java.io.File("app/src/main/java/com/threed/app/extraction/GltfSiblingLoader.kt")
        ).first { it.isFile }.readText()
        val start = source.indexOf("fun fetch(")
        val end = source.indexOf("/**", start + 10)
        assertTrue("fetch muss existieren", start >= 0 && end > start)
        val fetch = source.substring(start, end)
        assertTrue("Fetch muss den bounded reader benutzen", fetch.contains("BoundedInputRead.read"))
        assertFalse("Unbegrenztes readBytes darf nicht zurueckkommen", fetch.contains("readBytes()"))
    }
}
