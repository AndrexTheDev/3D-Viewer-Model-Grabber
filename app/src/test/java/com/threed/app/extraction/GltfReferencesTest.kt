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
}
