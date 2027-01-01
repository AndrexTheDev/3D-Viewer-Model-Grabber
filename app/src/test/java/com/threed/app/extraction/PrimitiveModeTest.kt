package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Parser zaehlte Dreiecke ohne den Primitiv-Modus anzusehen.
 *
 * Nach glTF 2.0 bestimmt `mode`, was die Daten bedeuten:
 *
 *   0 POINTS          — Punktwolke (Photogrammetrie, Laserscan)
 *   1 LINES           — Linienpaare
 *   2 LINE_LOOP       — geschlossener Linienzug
 *   3 LINE_STRIP      — offener Linienzug
 *   4 TRIANGLES       — Dreiecke (Vorgabe)
 *   5 TRIANGLE_STRIP  — Dreiecksstreifen
 *   6 TRIANGLE_FAN    — Dreiecksfaecher
 *
 * Die alte Rechnung `indexCount / 3` machte aus einer Punktwolke mit
 * 30 000 Punkten „10 000 Dreiecke" — eine Zahl, die im Modell nicht
 * existiert. In der Detailansicht stand sie trotzdem, und jeder
 * Betrachter zeichnet dieselbe Datei als Punkte.
 */
class PrimitiveModeTest {

    /**
     * Vergleicht einen optionalen Zaehler.
     *
     * Warum ein eigener Helfer: `assertEquals(Long, Long?)` gibt es in
     * JUnit nicht — die drei Kandidaten (long, long, long) / (Object,
     * Object) / (long, long) passen alle nicht auf einen nullbaren Wert.
     * Ohne Helfer bricht schon die Testkompilierung ab.
     */
    private fun assertCount(expected: Long?, actual: Long?, what: String) {
        assertEquals(what, expected, actual)
    }

    /** Baut ein GLB mit einem einzigen Primitiv im angegebenen Modus. */
    private fun glb(mode: Int?, count: Int, indices: Boolean): ByteArray {
        val modePart = if (mode == null) "" else ",\"mode\":$mode"
        val indexPart = if (indices) ",\"indices\":1" else ""
        val json = """
        {
          "asset": {"version": "2.0"},
          "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": $count, "type": "VEC3", "min": [0, 0, 0], "max": [0, 0, 0]},
            {"bufferView": 1, "componentType": 5125, "count": $count, "type": "SCALAR"}
          ],
          "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": ${count * 12}},
            {"buffer": 0, "byteOffset": ${count * 12}, "byteLength": ${count * 4}}
          ],
          "buffers": [{"byteLength": ${count * 16}}],
          "meshes": [
            {"primitives": [{"attributes": {"POSITION": 0}$indexPart$modePart}]}
          ]
        }
        """.trimIndent()
        return GlbBuilder.packGlb(
            kotlinx.serialization.json.Json.parseToJsonElement(json)
                as kotlinx.serialization.json.JsonObject,
            ByteArray(count * 16)
        )
    }

    @Test
    fun `Punktwolke wird nicht als Dreiecksnetz gezaehlt`() {
        val stats = GlbParser.parse(glb(mode = 0, count = 3000, indices = false))
        assertTrue("eine Punktwolke hat keine Dreiecke", stats.triangleCount == null)
        assertCount(3000L, stats.pointCount, "")
        assertCount(3000L, stats.vertexCount, "")
    }

    @Test
    fun `Linien werden als Linien gezaehlt`() {
        val stats = GlbParser.parse(glb(mode = 1, count = 100, indices = false))
        assertNull(stats.triangleCount)
        assertCount(50L, stats.lineCount, "100 Punkte = 50 Linien")
    }

    @Test
    fun `Line-Strip hat eine Linie weniger als Punkte`() {
        val stats = GlbParser.parse(glb(mode = 3, count = 100, indices = false))
        assertCount(99L, stats.lineCount, "")
        assertNull(stats.triangleCount)
    }

    @Test
    fun `Dreiecke werden weiterhin gezaehlt`() {
        val stats = GlbParser.parse(glb(mode = 4, count = 30, indices = false))
        assertCount(10L, stats.triangleCount, "")
        assertNull(stats.pointCount)
        assertNull(stats.lineCount)
    }

    @Test
    fun `ohne Modus gilt die Vorgabe TRIANGLES`() {
        // mode ist optional; fehlt er, sind es Dreiecke (Spec).
        val stats = GlbParser.parse(glb(mode = null, count = 30, indices = false))
        assertCount(10L, stats.triangleCount, "")
    }

    @Test
    fun `Triangle-Strip ergibt count minus zwei Dreiecke`() {
        val stats = GlbParser.parse(glb(mode = 5, count = 12, indices = false))
        assertCount(10L, stats.triangleCount, "12 Punkte im Strip = 10 Dreiecke")
    }

    @Test
    fun `Triangle-Fan ergibt count minus zwei Dreiecke`() {
        val stats = GlbParser.parse(glb(mode = 6, count = 12, indices = false))
        assertCount(10L, stats.triangleCount, "")
    }

    @Test
    fun `Primitive werden gezaehlt`() {
        // Ein Mesh kann mehrere Primitive haben (ein Primitiv je Material).
        // Die Zahl fehlte bisher ganz.
        val stats = GlbParser.parse(glb(mode = 4, count = 30, indices = false))
        assertEquals("ein Primitiv", 1, stats.primitiveCount ?: -1)
    }

    @Test
    fun `Indizes bestimmen die Zahl, nicht die Vertices`() {
        val stats = GlbParser.parse(glb(mode = 4, count = 30, indices = true))
        assertCount(10L, stats.triangleCount, "")
    }
}
