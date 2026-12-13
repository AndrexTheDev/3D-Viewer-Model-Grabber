package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 153: Ein Häkchen, das log, und eines, das fehlte.
 *
 * Die Modellliste zeigt ein Häkchen, wenn ein Modell schon in der Bibliothek
 * liegt. Die Information kommt aus `bridge.savedUrls`; gefüllt wurde sie nur
 * in der Schleife hinter „Alle speichern".
 *
 * Zwei Folgen: Der Einzel-Download setzte nie ein Häkchen (der Knopf blieb
 * stehen, obwohl das Modell da war), und `markSaved` stand in der Sammel-
 * Schleife ausserhalb des `catch` — ein fehlgeschlagener Download wurde als
 * gespeichert markiert.
 */
class SavedUrlRuleTest {

    @Test
    fun `neu gespeichert ergibt ein Haekchen`() {
        assertTrue(SavedUrlRule.saved(SavedUrlRule.Outcome.Saved))
    }

    @Test
    fun `schon vorhanden ergibt ebenfalls ein Haekchen`() {
        // Für das Häkchen zählt „liegt in der Bibliothek", nicht „wurde in
        // diesem Lauf geschrieben". Sonst fehlte es genau bei dem Modell,
        // das der Nutzer eben gespeichert sieht.
        assertTrue(SavedUrlRule.saved(SavedUrlRule.Outcome.AlreadyThere))
    }

    @Test
    fun `fehlgeschlagen ergibt kein Haekchen`() {
        // Der eigentliche Fehler: Ein Fehlschlag darf den Knopf nicht
        // verschliessen. Das Häkchen ist die einzige Anzeige, die „liegt
        // schon da" bedeutet — steht es falsch, gibt es keinen Weg mehr zu
        // diesem Modell.
        assertFalse(SavedUrlRule.saved(SavedUrlRule.Outcome.Failed("kein Platz")))
    }

    @Test
    fun `Fehlschlag und Erfolg sind unterscheidbar`() {
        // Gegenprobe: Wären beide gleich, wäre der Test oben wertlos.
        assertNotEquals(
            SavedUrlRule.saved(SavedUrlRule.Outcome.Saved),
            SavedUrlRule.saved(SavedUrlRule.Outcome.Failed("x"))
        )
    }

    @Test
    fun `der Schluessel ist die normalisierte URL`() {
        // `savedUrls` enthält normalisierte Schlüssel, die Liste fragt mit
        // `model.normalizedKey`. Beides muss dieselbe Funktion benutzen.
        val a = SavedUrlRule.key("https://example.com/model.glb#fragment")
        val b = SavedUrlRule.key("https://example.com/model.glb")
        assertEquals("Fragment darf den Schluessel nicht aendern", b, a)
    }

    @Test
    fun `das Haekchen steht im Erfolgszweig der Sammel-Schleife`() {
        // Wächter gegen den Rueckfall: `markSaved` gehoert VOR das `catch`.
        // Vorher stand der Aufruf dahinter und wurde auch im Fehlerfall
        // ausgefuehrt.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/browser/BrowserScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        val marke = "if (outcome.wasNew) ok++ else skipped++"
        val posOk = text.indexOf(marke)
        assertTrue("Erfolgs-Zweig der Sammel-Schleife nicht gefunden", posOk >= 0)

        val posMark = text.indexOf("bridge.markSaved(model.url)", posOk)
        val posCatch = text.indexOf("} catch (e: Exception) {", posOk)
        assertTrue("markSaved nach dem Erfolgs-Zweig nicht gefunden", posMark >= 0)
        assertTrue("catch nicht gefunden", posCatch >= 0)
        assertTrue(
            "markSaved muss VOR dem catch stehen — sonst wird auch ein " +
                "fehlgeschlagener Download als gespeichert markiert",
            posMark < posCatch
        )
    }

    @Test
    fun `der Einzel-Download meldet das Haekchen selbst`() {
        // Der zweite Teil des Befunds: `saveDetectedModel` setzte nie ein
        // Häkchen, weil es nur die Sammel-Schleife tat.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/browser/BrowserScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()

        val start = text.indexOf("private suspend fun saveDetectedModel")
        assertTrue("saveDetectedModel nicht gefunden", start >= 0)
        // Ende am KDoc der naechsten Funktion. Das Suchmuster endet am
        // Stern, damit keine geschweifte Klammer im Literal steht — der
        // Bilanz-Lexer zaehlt Klammern in Strings mit.
        val ende = text.indexOf("\n/*", start + 10)
        val rumpf = text.substring(start, if (ende > 0) ende else text.length)

        // Vier Erfolgspfade: "schon vorhanden" (am Anfang), "schon vorhanden"
        // (nach dem Download), gepackte Geschwister, unkomprimiert gespeichert.
        assertEquals(
            "Jeder Erfolgspfad muss das Haekchen setzen",
            4,
            Regex("bridge\\.markSaved\\(model\\.url\\)").findAll(rumpf).count()
        )
    }
}
