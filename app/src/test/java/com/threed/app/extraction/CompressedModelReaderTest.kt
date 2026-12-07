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
    fun `Hinweistexte sind verstaendlich und nennen das Ergebnis`() {
        val plain = CompressedModelReader.analyze(emptyList(), emptyList())
        assertTrue(
            CompressedModelReader.userHint(
                plain, CompressedModelReader.Action.SAVE_AS_IS, decoded = false
            ).contains("nicht komprimiert")
        )

        val draco = CompressedModelReader.analyze(listOf("KHR_draco_mesh_compression"), emptyList())
        assertTrue(
            CompressedModelReader.userHint(
                draco, CompressedModelReader.Action.DECODE_IN_WEBVIEW, decoded = true
            ).contains("entpackt")
        )
        assertTrue(
            CompressedModelReader.userHint(
                draco, CompressedModelReader.Action.DECODE_IN_WEBVIEW, decoded = false
            ).contains("Original")
        )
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
}
