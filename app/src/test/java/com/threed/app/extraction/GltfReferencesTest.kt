package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Externe Verweise in einer glTF-JSON erkennen.
 *
 * Der Fall: Eine Seite liefert `scene.gltf` neben `scene.bin` und Texturen.
 * Die App lud nur die JSON und legte einen Eintrag ab, der scheiterte — ohne
 * Hinweis darauf, dass Geschwisterdateien fehlten.
 */
class GltfReferencesTest {

    private fun scan(json: String) =
        GltfReferences.scan(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun `glb style gltf is self contained`() {
        // Kein uri am Buffer = BIN-Chunk. Bilder ueber bufferView.
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"byteLength": 1024}],
              "images": [{"bufferView": 0, "mimeType": "image/png"}]
            }
            """
        )
        assertTrue("Sollte vollständig sein: ${r.external}", r.isSelfContained)
        assertEquals(2, r.embeddedCount)
    }

    @Test
    fun `buffer without uri is the bin chunk`() {
        // Wichtig fuer den Umgang mit echten Dateien: glTF-Pipelines schreiben
        // auch .gltf mit einem Buffer ohne uri. Der zeigt auf den BIN-Chunk
        // und ist damit eingebettet — nicht "fehlende Datei".
        val r = scan("""{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}]}""")
        assertTrue("Buffer ohne uri gilt als fehlend: $r", r.isSelfContained)
        assertEquals(1, r.embeddedCount)
        assertTrue(r.references.isEmpty())
    }

    @Test
    fun `relative buffer is external`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "chair.bin", "byteLength": 1024}]
            }
            """
        )
        assertFalse(r.isSelfContained)
        assertEquals(listOf("chair.bin"), r.neededFiles)
    }

    @Test
    fun `relative image path is external`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"byteLength": 1}],
              "images": [{"uri": "textures/base_color.png"}]
            }
            """
        )
        assertEquals(listOf("textures/base_color.png"), r.neededFiles)
    }

    @Test
    fun `data uri is embedded`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "data:application/octet-stream;base64,AAAA", "byteLength": 3}]
            }
            """
        )
        assertTrue(r.isSelfContained)
        assertEquals(GltfReferences.Kind.EMBEDDED, r.references.single().kind)
    }

    @Test
    fun `remote url is not a sibling file`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "https://cdn.example/chair.bin", "byteLength": 1}]
            }
            """
        )
        assertEquals(GltfReferences.Kind.REMOTE, r.references.single().kind)
        // Fern heisst nicht "Datei holen" — es wird nur gemeldet.
        assertTrue(r.neededFiles.isEmpty())
    }

    @Test
    fun `path escaping the directory is unsafe`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "../../etc/passwd", "byteLength": 1}]
            }
            """
        )
        assertEquals(GltfReferences.Kind.UNSAFE, r.references.single().kind)
    }

    @Test
    fun `absolute path is unsafe`() {
        assertEquals(GltfReferences.Kind.UNSAFE, GltfReferences.kindOf("/sdcard/model.bin"))
    }

    @Test
    fun `windows drive path is unsafe`() {
        assertEquals(GltfReferences.Kind.UNSAFE, GltfReferences.kindOf("C:\\model.bin"))
    }

    @Test
    fun `protocol relative url is remote`() {
        assertEquals(GltfReferences.Kind.REMOTE, GltfReferences.kindOf("//cdn.example/x.bin"))
    }

    @Test
    fun `multiple siblings are listed once`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "a.bin", "byteLength": 1}],
              "images": [{"uri": "a.bin"}, {"uri": "b.png"}, {"uri": "b.png"}]
            }
            """
        )
        assertEquals(listOf("a.bin", "b.png"), r.neededFiles)
    }

    @Test
    fun `locations are named`() {
        val r = scan(
            """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "a.bin", "byteLength": 1}],
              "images": [{"bufferView": 0, "mimeType": "image/png"}, {"uri": "b.png"}]
            }
            """
        )
        val locations = r.external.map { it.location }
        assertTrue("Buffer nicht benannt: $locations", locations.contains("buffers[0]"))
        assertTrue("Bild nicht benannt: $locations", locations.contains("images[1]"))
    }

    @Test
    fun `gltf without resources is self contained`() {
        assertTrue(scan("""{"asset":{"version":"2.0"}}""").isSelfContained)
    }

    @Test
    fun `empty uri is ignored`() {
        val r = scan("""{"asset":{"version":"2.0"},"buffers":[{"uri":"","byteLength":0}]}""")
        assertTrue(r.isSelfContained)
    }

    // ------------------------------------------------------------------
    // Kapitel 143: Die gemeldete Zahl war zu gross
    // ------------------------------------------------------------------

    @Test
    fun `die Meldung an den Nutzer zaehlt nur aufzuloesende Verweise`() {
        // Der Beleg ohne den neuen Namen: Der Test liest die Quelle von
        // ModelRepository und verlangt, dass die gemeldete Zahl NICHT aus
        // `external` kommt. Mit der alten Fassung stand dort
        // `onSiblingsFound?.invoke(needed.size)` mit
        // `val needed = references.external.map { it.uri }` — und `external`
        // enthaelt auch absolute URLs.
        //
        // Ein Server, der `"uri": "https://cdn2.example/x.bin"` schreibt,
        // erzeugte damit "1 Begleitdatei wird geladen", waehrend keine
        // einzige nachgeladen wurde: Die URL ist schon absolut.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/data/ModelRepository.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        val aufruf = text.indexOf("onSiblingsFound?.invoke(")
        assertTrue("onSiblingsFound-Aufruf nicht gefunden", aufruf >= 0)
        val zeile = text.substring(aufruf, minOf(text.length, aufruf + 80))
        assertTrue(
            "Die gemeldete Zahl darf nicht aus external stammen: $zeile",
            !zeile.contains("needed.size")
        )
        assertTrue(
            "Die gemeldete Zahl muss die aufzuloesenden Verweise zaehlen",
            zeile.contains("loadCount")
        )
    }

    @Test
    fun `absolute URLs zaehlen nicht als nachzuladende Datei`() {
        // Der Befund: ModelRepository meldete `references.external.size` —
        // und das zaehlt auch absolute URLs. Fuer eine .gltf mit
        // "uri": "https://cdn2.example/x.bin" stand "1 Begleitdatei wird
        // geladen" auf dem Schirm, waehrend keine einzige nachgeladen wurde:
        // Die URL ist schon absolut, resolve gibt sie unveraendert zurueck.
        val r = scan(
            """{"asset":{"version":"2.0"},
                "buffers":[{"uri":"https://cdn2.example.com/x.bin","byteLength":64}]}"""
        )

        assertEquals(1, r.external.size)       // extern ist sie
        assertEquals(0, r.loadCount)           // aber nichts aufzuloesen
        assertTrue(
            "Eine absolute URL braucht keine Geschwisterdatei",
            r.neededFiles.isEmpty()
        )
    }

    @Test
    fun `relative Dateien zaehlen auch als nachzuladend`() {
        // Die Gegenprobe: Der Fix darf den Normalfall nicht kleiner machen.
        val r = scan(
            """{"asset":{"version":"2.0"},
                "buffers":[{"uri":"chair.bin","byteLength":64}],
                "images":[{"uri":"tex/base.png"}]}"""
        )
        assertEquals(2, r.external.size)
        assertEquals(2, r.loadCount)
        assertEquals(listOf("chair.bin", "tex/base.png"), r.neededFiles)
    }

    @Test
    fun `die Meldung nennt nur, was wirklich geladen wird`() {
        // Gemischter Fall: eine Geschwisterdatei und eine absolute URL.
        // Gemeldet werden darf nur die eine, die geholt werden muss.
        val r = scan(
            """{"asset":{"version":"2.0"},
                "buffers":[{"uri":"scene.bin","byteLength":64},
                           {"uri":"https://cdn2.example.com/large.bin","byteLength":64}]}"""
        )
        assertEquals(2, r.external.size)
        assertEquals(1, r.loadCount)
        assertEquals(listOf("scene.bin"), r.neededFiles)
    }

    @Test
    fun `eingebettete Daten zaehlen nie`() {
        val r = scan(
            """{"asset":{"version":"2.0"},
                "buffers":[{"uri":"data:application/octet-stream;base64,AAAA","byteLength":4}]}"""
        )
        assertTrue(r.isSelfContained)
        assertEquals(0, r.loadCount)
    }

    @Test
    fun `loadCount passt fuer jede Art einzeln`() {
        // Pinning der Zuordnung: RELATIVE und UNSAFE ja, REMOTE nein.
        val faelle = listOf(
            Triple("scene.bin", 1, "relativ"),
            Triple("textures/a.png", 1, "relativ verschachtelt"),
            Triple("/abs/x.bin", 1, "unsicherer absoluter Pfad"),
            Triple("https://cdn2.example/x.bin", 0, "absolute URL"),
            Triple("//cdn2.example/x.bin", 0, "protokollrelativ"),
            Triple("file:///etc/passwd", 0, "file-Schema (REMOTE eingeordnet)")
        )
        for ((uri, soll, note) in faelle) {
            val r = scan(
                """{"asset":{"version":"2.0"},"buffers":[{"uri":"$uri","byteLength":64}]}"""
            )
            assertEquals("loadCount fuer $note ($uri)", soll, r.loadCount)
        }
    }
}
