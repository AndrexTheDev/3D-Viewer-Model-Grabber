package com.threed.app.extraction

import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 115: Der Renderer-Prozess ist gestorben.
 *
 * Android-APIs sind hier nicht instanziierbar (kein Framework im Unit-Test),
 * also prueft der Test den Quelltext. Das ist bei diesem Kapitel vertretbar,
 * weil die eigentliche Entscheidung eine einzige Zeile ist — `return true` —
 * und ihr Fehlen die App beendet.
 */
class RenderProcessGoneTest {

    private fun quelltext(): String {
        val datei = listOf(
            File("src/main/java/com/threed/app/extraction/ExtractorWebViewClient.kt"),
            File("app/src/main/java/com/threed/app/extraction/ExtractorWebViewClient.kt")
        ).firstOrNull { it.isFile }
        assertNotNull("ExtractorWebViewClient.kt nicht gefunden", datei)
        return datei!!.readText()
    }

    /** Schneidet den Rumpf einer ueberschriebenen Methode heraus. */
    private fun rumpf(name: String): String? {
        val quelle = quelltext()
        val kopf = quelle.indexOf("override fun $name(")
        if (kopf < 0) return null
        val start = quelle.indexOf('{', quelle.indexOf(')', kopf))
        if (start < 0) return null
        var tiefe = 0
        for (i in start until quelle.length) {
            when (quelle[i]) {
                '{' -> tiefe++
                '}' -> {
                    tiefe--
                    if (tiefe == 0) return quelle.substring(start, i + 1)
                }
            }
        }
        return null
    }

    @Test
    fun `der Renderer-Absturz wird behandelt`() {
        // Ohne diesen Callback beendet das System die App, sobald der
        // Renderer stirbt. Genau das passiert bei grossen three.js-Seiten.
        val rumpf = rumpf("onRenderProcessGone")
        assertNotNull(
            "onRenderProcessGone fehlt — die App stirbt am Renderer-Absturz",
            rumpf
        )
        assertTrue(
            "onRenderProcessGone muss true zurueckgeben (= behandelt), sonst beendet das System die App",
            Regex("""return\s+true""").containsMatchIn(rumpf ?: "")
        )
    }

    @Test
    fun `die tote WebView wird entfernt und zerstoert`() {
        // Nach dem Absturz ist jede weitere Nutzung eine RuntimeException.
        // Wer sie nur meldet, laesst den Nutzer auf einer Flaeche tippen,
        // die bei jedem Tippen abstuerzt.
        val rumpf = rumpf("onRenderProcessGone")!!
        assertTrue("Ansicht wird nicht entfernt", rumpf.contains("removeView"))
        assertTrue("WebView wird nicht zerstoert", rumpf.contains("destroy()"))
    }

    @Test
    fun `Absturz und Speichermangel werden unterschieden`() {
        // didCrash() ist der einzige Unterschied, den der Nutzer merken kann:
        // Bei Speichermangel hilft "andere Apps schliessen", bei einem
        // Absturz nicht.
        val rumpf = rumpf("onRenderProcessGone")!!
        assertTrue("didCrash() wird nicht ausgewertet", rumpf.contains("didCrash()"))
        assertTrue("keine Meldung an die Oberflaeche", rumpf.contains("RENDERER_GONE"))
    }

    @Test
    fun `die Sitzung vergisst die tote WebView`() {
        // Sonst liefert BrowserSession.obtain() fuer immer dieselbe tote
        // Instanz — und der naechste Klick auf "laden" stuerzt ab.
        val quelle = quelltext()
        assertTrue(
            "ExtractorWebViewClient informiert die Sitzung nicht (onRendererGone)",
            quelle.contains("var onRendererGone: (() -> Unit)?")
        )
        val sitzung = listOf(
            File("src/main/java/com/threed/app/ui/browser/BrowserSession.kt"),
            File("app/src/main/java/com/threed/app/ui/browser/BrowserSession.kt")
        ).firstOrNull { it.isFile }
        assertNotNull("BrowserSession.kt nicht gefunden", sitzung)
        val text = sitzung!!.readText()
        val kopf = text.indexOf("fun onRendererGone()")
        assertTrue("BrowserSession.onRendererGone fehlt", kopf >= 0)
        val rumpf = text.substring(kopf, minOf(text.length, kopf + 400))
        assertTrue("webView wird nicht vergessen", rumpf.contains("webView = null"))
    }
}
