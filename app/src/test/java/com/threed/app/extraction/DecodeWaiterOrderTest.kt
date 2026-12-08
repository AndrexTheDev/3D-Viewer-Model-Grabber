package com.threed.app.extraction

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Wartende muss eingetragen sein, bevor der Auftrag startet.
 *
 * Der Befund: `awaitDecodeResult` trug den Wartenden ein, aber gestartet
 * wurde er davor — in `BrowserScreen` per `launch`, dessen erster Schritt
 * der Aufruf ins WebView ist. Antwortet das JS sofort (kleine Datei,
 * bereits im Cache), lief `signalDecode` ins Leere: kein Wartender, kein
 * Empfänger. Der Aufrufer wartete bis zum Zeitlimit und meldete
 * „Zeitüberschreitung beim Entpacken", obwohl das Modell entpackt war.
 *
 * Ein echter Nebenläufigkeitstest bräuchte ein WebView und ein Repository —
 * beides gibt es im Unit-Test nicht. Geprüft wird deshalb die Reihenfolge im
 * Quelltext: Der Start ist ein Lambda-Parameter, das Eintragen steht davor.
 */
class DecodeWaiterOrderTest {

    private fun source(name: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/threed/app/$name"),
            java.io.File("app/src/main/java/com/threed/app/$name")
        )
        return (candidates.firstOrNull { it.exists() } ?: error("$name nicht gefunden"))
            .readText()
    }

    private fun codeOnly(source: String): String =
        source.lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    @Test
    fun `the waiter is registered before the job starts`() {
        val code = codeOnly(source("extraction/JsBridge.kt"))
        val body = code.substringAfter("suspend fun awaitDecodeResult", "")
            .substringBefore("\n    }")

        val register = body.indexOf("decodeWaiters[jobId] = waiter")
        val start = body.indexOf("start()")
        assertTrue("Eintragen des Wartenden fehlt", register >= 0)
        assertTrue("Der Start muss im Rumpf liegen", start >= 0)
        assertTrue(
            "Der Start darf erst nach dem Eintragen des Wartenden erfolgen — " +
                "sonst geht eine sofortige Antwort verloren",
            register < start
        )
    }

    @Test
    fun `the call site passes the start as a lambda`() {
        val code = codeOnly(source("ui/browser/BrowserScreen.kt"))
        assertTrue(
            "awaitDecodeResult muss mit Start-Lambda aufgerufen werden",
            Regex("""awaitDecodeResult\s*\(\s*jobId\s*\)\s*\{""").containsMatchIn(code)
        )
        assertTrue(
            "Der frühere Weg (erst starten, dann started.await()) darf nicht zurückkommen",
            !Regex("""started\.await\(\)""").containsMatchIn(code)
        )
    }
}
