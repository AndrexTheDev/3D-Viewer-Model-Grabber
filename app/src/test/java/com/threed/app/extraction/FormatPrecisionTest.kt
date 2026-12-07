package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Erkenntnis aus der Bestandsaufnahme: Die Formaterkennung war zu grob.
 *
 * Zwei Fehler, beide mit Folgen fuer den Nutzer:
 *
 *  1. **Jedes JSON galt als glTF.** Geprueft war nur das erste Zeichen
 *     (`{`). Eine Konfigurationsdatei, ein API-Ergebnis, ein Analytics-Paket
 *     landete damit als „Modell" in der Bibliothek — mit Format „gltf", und
 *     beim Oeffnen kam nichts.
 *
 *  2. **Jedes ZIP galt als „zip".** USDZ (Apple, AR) und 3MF (3D-Druck)
 *     sind ZIPs; ihre Endung stand aber nirgends. Die Bibliothek zeigte
 *     „zip", die Vorschau lehnte ab, und Android bot ein Archivprogramm an,
 *     obwohl der Typ im Archiv selbst steht.
 */
class FormatPrecisionTest {

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }

    private fun zipWithNames(names: List<String>) = run {
        // Lokaler Dateikopf + Namen; das genuegt, um den Container zu erkennen.
        val out = java.io.ByteArrayOutputStream()
        out.write(bytes(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
        names.forEach { name ->
            out.write(name.toByteArray(Charsets.US_ASCII))
            out.write(ByteArray(20)) // Rest des Kopfes / Inhalts
        }
        out.toByteArray()
    }

    // --- JSON: glTF oder nicht? ----------------------------------------

    @Test
    fun `echtes glTF-JSON wird erkannt`() {
        val json = """{"asset":{"version":"2.0","generator":"Blender"}}""".toByteArray()
        assertEquals("gltf", ModelDetector.sniffFormat(json))
        assertTrue(ModelDetector.looksLikeGltfJson(json))
    }

    @Test
    fun `beliebiges JSON ist kein Modell`() {
        // Das war der Fehler: `{` allein genuegte.
        val config = """{"apiKey":"abc","endpoint":"/v1/chat"}""".toByteArray()
        assertNull(ModelDetector.sniffFormat(config))

        val analytics = """{"event":"page_view","user":123}""".toByteArray()
        assertNull(ModelDetector.sniffFormat(analytics))

        val array = """[{"id":1},{"id":2}]""".toByteArray()
        assertNull(ModelDetector.sniffFormat(array))
    }

    @Test
    fun `asset ohne version ist kein glTF`() {
        // `"asset"` allein sagt nichts: Manche APIs haben ein Feld asset.
        val json = """{"asset":{"id":7},"items":[]}""".toByteArray()
        assertFalse(ModelDetector.looksLikeGltfJson(json))
        assertNull(ModelDetector.sniffFormat(json))
    }

    @Test
    fun `glTF mit Leerraum davor wird erkannt`() {
        val json = "\n  {\"asset\":{\"version\":\"2.0\"}}".toByteArray()
        // Fuehrender Leerraum: `sniffFormat` verlangt `{` an Position 0 —
        // das ist Absicht (Magic Bytes), aber `looksLikeGltfJson` soll
        // trotzdem greifen, weil die Inhaltspruefung darauf aufsetzt.
        assertTrue(ModelDetector.looksLikeGltfJson(json))
    }

    @Test
    fun `sehr kurzes JSON wird nicht als glTF gewertet`() {
        assertNull(ModelDetector.sniffFormat("{}".toByteArray()))
        assertFalse(ModelDetector.looksLikeGltfJson("{}".toByteArray()))
    }

    // --- ZIP: welches Format steckt drin? -------------------------------

    @Test
    fun `USDZ wird als USDZ erkannt, nicht als ZIP`() {
        val usdz = zipWithNames(listOf("model.usdz", "0/thumbnail.png"))
        assertEquals("usdz", ModelDetector.zipFormat(usdz))
    }

    @Test
    fun `3MF wird erkannt`() {
        val threemf = zipWithNames(listOf("3D/3dmodel.model", "[Content_Types].xml"))
        assertEquals("3mf", ModelDetector.zipFormat(threemf))
    }

    @Test
    fun `gepacktes OBJ wird erkannt`() {
        val zip = zipWithNames(listOf("modell.obj", "textur.png"))
        assertEquals("obj", ModelDetector.zipFormat(zip))
    }

    @Test
    fun `unbekanntes Archiv bleibt zip`() {
        val zip = zipWithNames(listOf("readme.txt", "data.csv"))
        assertNull(ModelDetector.zipFormat(zip))
        assertEquals("zip", ModelDetector.sniffFormat(zip))
    }

    @Test
    fun `Dateinamen im zentralen Verzeichnis werden gefunden`() {
        // Bei manchen Archiven steht der Name nur am Ende (zentrales
        // Verzeichnis). Ohne diesen zweiten Blick waere eine solche USDZ
        // wieder ein namenloses ZIP.
        val out = java.io.ByteArrayOutputStream()
        out.write(bytes(0x50, 0x4B, 0x03, 0x04))
        out.write(ByteArray(3000)) // Inhalt ohne Namen am Anfang
        out.write("model.usdz".toByteArray(Charsets.US_ASCII))
        assertEquals("usdz", ModelDetector.zipFormat(out.toByteArray()))
    }

    @Test
    fun `zu kurze ZIP-Daten ergeben keinen Treffer`() {
        assertNull(ModelDetector.zipFormat(bytes(0x50, 0x4B)))
    }

    // --- Zusammenspiel --------------------------------------------------

    @Test
    fun `Inhaltspruefung verwirft JSON ohne Modellbezug`() {
        // Der Weg, auf dem das JSON bisher in die Bibliothek kam: Die
        // Inhaltspruefung fragt sniffFormat, und das sagte "gltf".
        val verdict = ModelVerdict.check(
            head = """{"status":"ok","data":[]}""".toByteArray(),
            url = "https://api.example.com/v1/status",
            mimeType = "application/json"
        )
        assertFalse(
            "Reines API-JSON darf nicht als Modell gelten",
            verdict.isAccepted
        )
    }

    @Test
    fun `Inhaltspruefung akzeptiert echtes glTF`() {
        val verdict = ModelVerdict.check(
            head = """{"asset":{"version":"2.0"},"scenes":[{"nodes":[]}]}""".toByteArray(),
            url = "https://cdn.example.com/scene.gltf",
            mimeType = "model/gltf+json"
        )
        assertTrue(verdict.isAccepted)
        assertEquals("gltf", verdict.format)
    }
}
