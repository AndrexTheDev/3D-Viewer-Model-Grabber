package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Was entscheidet, ob eine Antwort ein Modell ist: die Bytes oder der
 * Content-Type?
 *
 * Der Befund: Der Filter lehnte nach Content-Type **vor** der
 * Signaturprüfung ab. Ein echter GLB, den ein Server mit `image/png` oder
 * `text/plain` ausliefert, wurde damit verworfen — und das ist kein
 * Ausnahmefall: CDNs und Hobby-Server setzen den Typ oft falsch, weil sie
 * die Endung nicht kennen.
 *
 * Der Content-Type ist eine Behauptung des Servers. Der GLB-Header ist die
 * Datei selbst. Wenn beide sich widersprechen, gewinnt die Datei.
 */
class VerdictOrderTest {

    /** Kopfdaten eines GLB (magic + Version + Länge). */
    private val glbHead: ByteArray = byteArrayOf(
        0x67, 0x6C, 0x54, 0x46,   // "glTF"
        0x02, 0x00, 0x00, 0x00,   // Version 2
        0x1C, 0x00, 0x00, 0x00,   // Länge 28
        0x00, 0x00, 0x00, 0x00,
        0x4A, 0x53, 0x4F, 0x4E
    )

    /** Kopfdaten eines PNG. */
    private val pngHead: ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    private fun check(head: ByteArray, mime: String) =
        ModelVerdict.check(head, "https://example.com/modell.glb", mime)

    @Test
    fun `a real glb with a wrong image content type is accepted`() {
        val result = check(glbHead, "image/png")
        assertTrue("Der GLB-Header ist eindeutig — der Server-Typ ist es nicht", result.isAccepted)
        assertEquals("glb", result.format)
    }

    @Test
    fun `a real glb with a plain text content type is accepted`() {
        assertTrue(check(glbHead, "text/plain").isAccepted)
    }

    @Test
    fun `a real glb with a generic content type is accepted`() {
        assertTrue(check(glbHead, "application/octet-stream").isAccepted)
    }

    // --- Gegenrichtung: die Erweiterung darf die Prüfung nicht aufweichen ---

    @Test
    fun `a png with an image content type is still rejected`() {
        val result = check(pngHead, "image/png")
        assertFalse("Ein Bild bleibt ein Bild", result.isAccepted)
        assertEquals(ModelVerdict.Reason.NOT_A_MODEL_TYPE, result.reason)
    }

    @Test
    fun `a png with a generic content type falls back to the file extension`() {
        // Bewusst festgehalten, weil es NICHT offensichtlich ist: Sagt der
        // Server nichts Brauchbares ueber den Typ, entscheidet die Endung —
        // auch wenn die Bytes ein Bild sind. Das ist die bewusste Regel:
        // Ein Viewer, der seine Texturen als .glb ausliefert, gibt es nicht;
        // ein CDN, das Modelle ohne Typ ausliefert, dagegen schon.
        val result = check(pngHead, "application/octet-stream")
        assertTrue(result.isAccepted)
        assertEquals("glb", result.format)
    }

    @Test
    fun `a png with an image content type is rejected despite the glb extension`() {
        // Hier widersprechen sich Server-Typ und Endung — und der Typ
        // gewinnt, weil die Bytes ihn bestaetigen (kein Modell-Kopf).
        val result = check(pngHead, "image/png")
        assertFalse(result.isAccepted)
        assertEquals(ModelVerdict.Reason.NOT_A_MODEL_TYPE, result.reason)
    }

    @Test
    fun `an html page is rejected before anything else`() {
        val html = "<!DOCTYPE html><html><body>Anmeldung</body></html>".toByteArray()
        val result = ModelVerdict.check(html, "https://example.com/a.glb", "image/png")
        assertFalse(result.isAccepted)
        assertEquals(ModelVerdict.Reason.HTML, result.reason)
    }

    @Test
    fun `empty bytes are rejected`() {
        assertEquals(ModelVerdict.Reason.EMPTY, check(ByteArray(0), "model/gltf-binary").reason)
    }
}
