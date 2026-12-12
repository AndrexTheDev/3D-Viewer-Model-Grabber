package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressedModelReaderTest {

    @Test
    fun `unkomprimiertes GLB braucht kein Entpacken`() {
        val analysis = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_lights_punctual"),
            extensionsRequired = emptyList()
        )
        assertEquals(CompressedModelReader.Compression.NONE, analysis.compression)
        assertFalse(analysis.needsDecoding)
        assertEquals(
            CompressedModelReader.Action.SAVE_AS_IS,
            CompressedModelReader.decide(analysis, canDecodeInWebView = true)
        )
    }

    @Test
    fun `Draco wird erkannt`() {
        val analysis = CompressedModelReader.analyze(
            listOf("KHR_draco_mesh_compression"),
            listOf("KHR_draco_mesh_compression")
        )
        assertEquals(CompressedModelReader.Compression.DRACO, analysis.compression)
        assertTrue(analysis.needsDecoding)
    }

    @Test
    fun `meshopt wird erkannt, auch als EXT und KHR`() {
        assertEquals(
            CompressedModelReader.Compression.MESHOPT,
            CompressedModelReader.analyze(listOf("EXT_meshopt_compression"), emptyList()).compression
        )
        assertEquals(
            CompressedModelReader.Compression.MESHOPT,
            CompressedModelReader.analyze(listOf("KHR_meshopt_compression"), emptyList()).compression
        )
    }

    @Test
    fun `KTX2 Texturen werden erkannt`() {
        val analysis = CompressedModelReader.analyze(
            listOf("KHR_texture_basisu"),
            emptyList()
        )
        assertEquals(CompressedModelReader.Compression.KTX2, analysis.compression)
        assertTrue(analysis.needsDecoding)
    }

    @Test
    fun `kombinierte Verfahren werden als MIXED erkannt`() {
        val analysis = CompressedModelReader.analyze(
            listOf("KHR_draco_mesh_compression", "KHR_texture_basisu"),
            emptyList()
        )
        assertEquals(CompressedModelReader.Compression.MIXED, analysis.compression)
        assertTrue(analysis.needsDecoding)
    }

    @Test
    fun `grossschreibung spielt keine Rolle`() {
        val analysis = CompressedModelReader.analyze(
            listOf("khr_Draco_Mesh_Compression"),
            emptyList()
        )
        assertEquals(CompressedModelReader.Compression.DRACO, analysis.compression)
    }

    @Test
    fun `komprimiert plus WebView-Faehigkeit ergibt Entpacken`() {
        val analysis = CompressedModelReader.analyze(listOf("KHR_draco_mesh_compression"), emptyList())
        assertEquals(
            CompressedModelReader.Action.DECODE_IN_WEBVIEW,
            CompressedModelReader.decide(analysis, canDecodeInWebView = true)
        )
    }

    @Test
    fun `komprimiert ohne WebView-Faehigkeit ergibt Warnung`() {
        val analysis = CompressedModelReader.analyze(listOf("EXT_meshopt_compression"), emptyList())
        assertEquals(
            CompressedModelReader.Action.SAVE_WITH_WARNING,
            CompressedModelReader.decide(analysis, canDecodeInWebView = false)
        )
    }

    @Test
    fun `Hinweis faellt weg, wenn nichts zu entpacken ist`() {
        // Der Text selbst lebt in der Oberflaeche (Strings, beide Sprachen).
        // Hier bleibt nur die Einordnung: Muss ueberhaupt entpackt werden?
        val plain = CompressedModelReader.analyze(emptyList(), emptyList())
        assertFalse(CompressedModelReader.needsDecodingHint(plain))

        val draco = CompressedModelReader.analyze(
            listOf("KHR_draco_mesh_compression"), emptyList()
        )
        assertTrue(CompressedModelReader.needsDecodingHint(draco))
    }

    @Test
    fun `Dateiname fuer entpackte Modelle`() {
        assertEquals(
            "modell-decode.glb",
            CompressedModelReader.decodedFileName("modell.glb")
        )
        assertEquals(
            "ohne-endung-decode.glb",
            CompressedModelReader.decodedFileName("ohne-endung")
        )
    }

    // ------------------------------------------------------------------
    // Kapitel 144: komprimiert ist nicht dasselbe wie Decoder-Pflicht
    // ------------------------------------------------------------------

    @Test
    fun `Kompressions-Erweiterung in extensionsRequired verlangt einen Decoder`() {
        // "Ohne Decoder oeffnet die Datei nicht" — das sagt nur
        // extensionsRequired.
        val a = CompressedModelReader.analyze(
            extensionsUsed = emptyList(),
            extensionsRequired = listOf("KHR_draco_mesh_compression")
        )
        assertTrue("Kompression erkannt", a.needsDecoding)
        assertTrue("Decoder ist Pflicht", a.decoderRequired)
    }

    @Test
    fun `Kompressions-Erweiterung nur in extensionsUsed verlangt KEINEN Decoder`() {
        // Der Befund: Eine Datei, die Draco nur in extensionsUsed nennt, darf
        // jeder Leser ignorieren — sie oeffnet ueberall. Der Hinweis "die
        // Datei braucht zum Oeffnen noch einen Decoder" war damit unwahr.
        val a = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_draco_mesh_compression"),
            extensionsRequired = emptyList()
        )
        assertTrue("Komprimiert ist sie", a.needsDecoding)
        assertFalse("Aber niemand MUSS sie entpacken", a.decoderRequired)
    }

    @Test
    fun `Pflicht-Erweiterung ohne Kompression bleibt Pflicht`() {
        // Die Gegenrichtung: Eine Pflicht-Erweiterung, die nicht komprimiert,
        // darf decoderRequired nicht auf true setzen — sonst behauptet der
        // Hinweis wieder etwas Falsches, nur andersherum.
        val a = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_texture_transform"),
            extensionsRequired = listOf("KHR_texture_transform")
        )
        assertFalse("nicht komprimiert", a.needsDecoding)
        assertFalse("also kein Decoder noetig", a.decoderRequired)
    }

    @Test
    fun `gemischte Listen - Pflicht zaehlt`() {
        // Draco steht in beiden Listen, meshopt nur in used.
        val a = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_draco_mesh_compression", "EXT_meshopt_compression"),
            extensionsRequired = listOf("KHR_draco_mesh_compression")
        )
        assertEquals(CompressedModelReader.Compression.MIXED, a.compression)
        assertTrue("Draco ist Pflicht", a.decoderRequired)
    }

    @Test
    fun `jede der drei Kompressionsarten kann Pflicht sein`() {
        val faelle = listOf(
            "KHR_draco_mesh_compression" to CompressedModelReader.Compression.DRACO,
            "EXT_meshopt_compression" to CompressedModelReader.Compression.MESHOPT,
            "KHR_texture_basisu" to CompressedModelReader.Compression.KTX2,
            "EXT_texture_ktx2" to CompressedModelReader.Compression.KTX2
        )
        for ((name, art) in faelle) {
            val pflicht = CompressedModelReader.analyze(emptyList(), listOf(name))
            assertEquals("compression fuer $name", art, pflicht.compression)
            assertTrue("decoderRequired fuer $name", pflicht.decoderRequired)

            val optional = CompressedModelReader.analyze(listOf(name), emptyList())
            assertEquals("compression fuer $name (used)", art, optional.compression)
            assertFalse("decoderRequired fuer $name (used)", optional.decoderRequired)
        }
    }

    @Test
    fun `beide Seiten benutzen dieselbe Namensliste`() {
        // Damit eine spaetere Aenderung an den Erkenner-Namen nicht nur eine
        // der beiden Seiten erreicht: Ein Name, der als Kompression erkannt
        // wird, muss auch als Decoder-Pflicht erkannt werden koennen.
        val namen = listOf(
            "KHR_draco_mesh_compression",
            "EXT_meshopt_compression",
            "KHR_meshopt_compression",
            "KHR_texture_basisu",
            "EXT_texture_ktx2"
        )
        for (n in namen) {
            val a = CompressedModelReader.analyze(emptyList(), listOf(n))
            assertTrue("$n muss als Kompression gelten", a.needsDecoding)
            assertTrue("$n muss als Decoder-Pflicht gelten", a.decoderRequired)
        }
    }

    @Test
    fun `die Oberflaeche fragt decoderRequired und nicht nur needsDecoding`() {
        // Beleg ohne den neuen Namen im Test selbst: Die Anzeige darf den
        // Satz "braucht einen Decoder" nicht mehr allein an needsDecoding
        // haengen. Vorher stand dort genau das — und damit auch fuer eine
        // Datei, die in jedem Viewer oeffnet.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        val stelle = text.indexOf("t.compressedNeedsDecoderFmt(")
        assertTrue("Aufruf von compressedNeedsDecoderFmt nicht gefunden", stelle >= 0)
        // Der Satz muss innerhalb einer Verzweigung ueber decoderRequired stehen.
        val davor = text.substring(0, stelle).takeLast(400)
        assertTrue(
            "compressedNeedsDecoderFmt muss an decoderRequired haengen, steht aber: " +
                davor.takeLast(120),
            davor.contains("decoderRequired")
        )
    }
}
