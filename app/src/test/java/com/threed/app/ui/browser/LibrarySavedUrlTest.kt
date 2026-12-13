package com.threed.app.ui.browser

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 154: Der Merksatz driftet von der Bibliothek weg.
 *
 * `savedUrls` sagt, welche Modelle schon gespeichert sind. Gepflegt wurde er
 * 1:1 — gesetzt beim Speichern, geleert beim Seitenwechsel. Abgeleitet nie.
 * Zwei Folgen, beide belegt:
 *
 *  1. `ModelRepository.delete` entfernt Datei, Vorschaubild und Zeile; der
 *     Satz bleibt. Nach dem Löschen zeigt die Seite ein Häkchen für ein
 *     Modell, das nicht mehr existiert — und der Knopf ist weg.
 *  2. `onPageStarted` ruft `resetDetected()` und leert den Satz. Die
 *     Bibliothek behält ihre Einträge, also fehlen danach alle Häkchen.
 *
 * Geprüft wird `SavedUrlRule.fromLibrary`: Der Satz wird aus der Bibliothek
 * gebildet, nicht neben ihr geführt.
 */
class LibrarySavedUrlTest {

    private fun modell(id: Long, url: String) = ExtractedModelEntity(
        id = id,
        name = "modell-$id",
        sourceUrl = url,
        sourcePage = "https://viewer.example.com/",
        format = "glb",
        extractionSource = "fetch",
        sizeBytes = 1024L,
        filePath = "/data/model-$id.glb"
    )

    private val brille = "https://cdn.example.com/chair.glb"

    @Test
    fun `ein Modell in der Bibliothek bekommt ein Haekchen`() {
        val satz = SavedUrlRule.fromLibrary(listOf(modell(1, brille)))
        assertTrue(satz.contains(SavedUrlRule.key(brille)))
    }

    @Test
    fun `ein geloeschtes Modell verliert das Haekchen`() {
        // Der Kern von Befund 1: Die Bibliothek ist leer, der alte
        // Bruecken-Satz ist es nicht mehr. Vorher gewann der Satz.
        val satz = SavedUrlRule.fromLibrary(library = emptyList())
        assertFalse(
            "Ohne Eintrag in der Bibliothek darf kein Haekchen stehen",
            satz.contains(SavedUrlRule.key(brille))
        )
    }

    @Test
    fun `nach einem Seitenwechsel bleiben die Haekchen`() {
        // Befund 2: `resetDetected()` leert den Bruecken-Satz, die
        // Bibliothek nicht. Der abgeleitete Satz kennt beide Modelle
        // weiterhin.
        val modelle = listOf(modell(1, brille), modell(2, "https://cdn.example.com/table.glb"))
        val satz = SavedUrlRule.fromLibrary(modelle)
        assertEquals(2, satz.size)
    }

    @Test
    fun `kein Zuschlag aus der Bruecke`() {
        // Der erste Versuch vereinigte den abgeleiteten Satz mit
        // `bridge.savedUrls`. Die Gegenprobe widerlegte ihn: `markSaved` wird
        // beim Loeschen nie zurueckgenommen, also brachte die Vereinigung den
        // Loesch-Fall zurueck. Der Waechter prueft, dass die Signatur keinen
        // solchen Zuschlag mehr annimmt.
        val satz = SavedUrlRule.fromLibrary(emptyList())
        assertTrue("Ohne Bibliothek kein Haekchen", satz.isEmpty())
    }

    @Test
    fun `leere und fehlende Quell-URLs erzeugen keinen Schluessel`() {
        // Eine Zeile ohne sourceUrl wuerde sonst den leeren String als
        // Schluessel eintragen — und `savedUrls.contains("")` waere fuer
        // jedes Modell ohne URL wahr.
        val satz = SavedUrlRule.fromLibrary(
            listOf(modell(1, ""), modell(2, "   "), modell(3, brille))
        )
        assertEquals(1, satz.size)
        assertFalse(satz.contains(""))
    }

    @Test
    fun `Fragment und Query aendern den Schluessel nicht`() {
        val satz = SavedUrlRule.fromLibrary(
            listOf(modell(1, "https://cdn.example.com/chair.glb?v=2#cache"))
        )
        assertTrue(satz.contains(SavedUrlRule.key(brille)))
    }

    @Test
    fun `die Oberflaeche leitet den Satz ab statt ihn zu uebernehmen`() {
        // Waechter gegen den Rueckfall: `savedUrls` darf nicht mehr direkt
        // aus der Bruecke kommen.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/browser/BrowserScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertEquals(
            "savedUrls darf nicht mehr direkt der Bruecken-Zustand sein",
            0,
            Regex("val savedUrls by bridge\\.savedUrls").findAll(text).count()
        )
        assertEquals(
            "Der Satz muss aus der Bibliothek gebildet werden",
            1,
            Regex("SavedUrlRule\\.fromLibrary\\(").findAll(text).count()
        )
        assertEquals(
            "Die Bibliothek muss beobachtet werden",
            1,
            Regex("repository\\.observeModels\\(\\)").findAll(text).count()
        )
    }
}
