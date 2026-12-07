package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Inhaltsprüfung vor dem Speichern.
 *
 * Der Kern: Ob etwas ein Modell ist, entscheiden die **Bytes** — nicht die
 * Endung. Eine „weiche 404" liefert HTML mit Status 200 und einer URL, die
 * auf `.glb` endet; ohne diese Prüfung landete die Fehlerseite dauerhaft in
 * der Bibliothek.
 */
class ModelVerdictTest {

    private fun glbHeader(): ByteArray {
        val bytes = ByteArray(16)
        "glTF".forEachIndexed { i, c -> bytes[i] = c.code.toByte() }
        bytes[4] = 2 // Version 2, little endian
        return bytes
    }

    private fun html(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    // --- HTML erkennen ------------------------------------------------

    @Test
    fun `html documents are recognised`() {
        assertTrue(ModelVerdict.looksLikeHtml(html("<!DOCTYPE html><html><body>404</body></html>")))
        assertTrue(ModelVerdict.looksLikeHtml(html("<html><head></head></html>")))
        assertTrue(ModelVerdict.looksLikeHtml(html("  \n\t<html>")))
        assertTrue(ModelVerdict.looksLikeHtml(html("<?xml version=\"1.0\"?>")))
    }

    @Test
    fun `html with byte order mark is recognised`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertTrue(ModelVerdict.looksLikeHtml(bom + html("<html><body>x</body></html>")))
    }

    @Test
    fun `binary formats are not mistaken for html`() {
        assertFalse(ModelVerdict.looksLikeHtml(glbHeader()))
        assertFalse(ModelVerdict.looksLikeHtml(byteArrayOf(0, 0, 0, 4, 1, 2, 3, 4)))
        assertFalse(ModelVerdict.looksLikeHtml(ByteArray(0)))
    }

    // --- Entscheidungen ------------------------------------------------

    @Test
    fun `glb is accepted with its own format`() {
        val result = ModelVerdict.check(glbHeader(), "https://a.com/x.bin", "application/octet-stream")
        assertTrue(result.accepted)
        assertEquals("glb", result.format)
    }

    @Test
    fun `html answer is rejected even with a glb url`() {
        val result = ModelVerdict.check(
            html("<!DOCTYPE html><html>Not found</html>"),
            "https://a.com/model.glb",
            "text/html"
        )
        assertFalse(result.accepted)
        assertEquals(ModelVerdict.Reason.HTML, result.reason)
    }

    @Test
    fun `html answer is rejected without any content type`() {
        // Manche Server schicken keinen Content-Type.
        val result = ModelVerdict.check(
            html("<html><body>Bitte anmelden</body></html>"),
            "https://a.com/model.glb",
            null
        )
        assertFalse(result.accepted)
        assertEquals(ModelVerdict.Reason.HTML, result.reason)
    }

    @Test
    fun `empty content is rejected`() {
        val result = ModelVerdict.check(ByteArray(0), "https://a.com/x.glb", null)
        assertFalse(result.accepted)
        assertEquals(ModelVerdict.Reason.EMPTY, result.reason)
    }

    @Test
    fun `javascript and images are rejected by type`() {
        val js = ModelVerdict.check(
            "function x(){}".toByteArray(),
            "https://a.com/model/x.js",
            "application/javascript"
        )
        assertEquals(ModelVerdict.Reason.NOT_A_MODEL_TYPE, js.reason)

        val png = ModelVerdict.check(
            byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()),
            "https://a.com/assets/logo.png",
            "image/png"
        )
        assertEquals(ModelVerdict.Reason.NOT_A_MODEL_TYPE, png.reason)
    }

    @Test
    fun `unknown bytes without hints are rejected`() {
        val result = ModelVerdict.check(
            byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8),
            "https://a.com/asset/7f3a",
            "application/octet-stream"
        )
        assertFalse(result.accepted)
        assertEquals(ModelVerdict.Reason.UNKNOWN_FORMAT, result.reason)
    }

    @Test
    fun `url extension decides when bytes are inconclusive`() {
        // OBJ ist Text ohne Magic Bytes — hier muss die Endung genügen.
        val result = ModelVerdict.check(
            "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n".toByteArray(),
            "https://a.com/chair.obj",
            "text/plain"
        )
        assertTrue(result.accepted)
        assertEquals("obj", result.format)
    }

    @Test
    fun `model mime type is accepted`() {
        val result = ModelVerdict.check(
            byteArrayOf(1, 2, 3, 4),
            "https://a.com/api/asset/1",
            "model/gltf-binary"
        )
        assertTrue(result.accepted)
    }

    @Test
    fun `gltf json is accepted`() {
        val json = """{"asset":{"version":"2.0"},"scenes":[]}""".toByteArray()
        val result = ModelVerdict.check(json, "https://a.com/m.gltf", "model/gltf+json")
        assertTrue(result.accepted)
        assertEquals("gltf", result.format)
    }

    @Test
    fun `reason names are stable for messages`() {
        // Die Oberfläche baut Meldungen aus dem Namen; eine Umbenennung
        // soll hier auffallen und nicht still eine unverständliche
        // Meldung erzeugen.
        assertEquals(
            listOf("NONE", "EMPTY", "HTML", "NOT_A_MODEL_TYPE", "UNKNOWN_FORMAT", "TOO_LARGE"),
            ModelVerdict.Reason.entries.map { it.name }
        )
    }
}
