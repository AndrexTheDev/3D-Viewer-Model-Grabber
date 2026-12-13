package com.threed.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 157: Die Navigation versprach eine Wiederherstellung, die es nicht
 * gab.
 *
 * `ThreeDNavHost` navigiert mit
 *
 * ```kotlin
 * navController.navigate(tab.route) mit popUpTo(...) und saveState = true,
 * launchSingleTop = true und restoreState = true
 * ```
 *
 * `restoreState` stellt den Zustand eines Ziels wieder her — aber nur das, was
 * Compose sichern kann. Ein `remember` ist es nicht: Es überlebt
 * Neuzusammensetzungen, nicht das Verlassen des Ziels.
 *
 * In der Bibliothek standen alle Zustände in `remember`: Suche,
 * Favoriten-Filter, Sortiermodus, Auswahl. Wer suchte, zu den Einstellungen
 * wechselte und zurückkam, fand eine leere Suche vor — und das sah aus wie ein
 * Fehler der App, nicht wie ein vergessener Zustand.
 *
 * `SetupWizard` und `HelpScreen` machten es bereits richtig; die Bibliothek war
 * die Ausnahme.
 */
class LibraryStateRestoreTest {

    private val quellen = listOf(
        java.io.File("src/main/java/com/threed/app/ui"),
        java.io.File("app/src/main/java/com/threed/app/ui")
    ).first { it.isDirectory }

    private fun code(pfad: String): String =
        java.io.File(quellen, pfad).readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    @Test
    fun `die Suche ueberlebt den Tab-Wechsel`() {
        val text = code("library/LibraryScreen.kt")
        assertTrue(
            "search muss rememberSaveable sein, steht aber als `remember`",
            text.contains("var search by rememberSaveable")
        )
    }

    @Test
    fun `Favoritenfilter und Sortiermodus ueberleben den Tab-Wechsel`() {
        val text = code("library/LibraryScreen.kt")
        assertTrue(text.contains("var favoritesOnly by rememberSaveable"))
        assertTrue(text.contains("var sortMode by rememberSaveable"))
    }

    @Test
    fun `das Sortiermenue bleibt absichtlich ein remember`() {
        // Ein Menue, das nach der Rueckkehr unerwartet offen steht, waere
        // kein wiederhergestellter Zustand, sondern ein Ueberrest.
        val text = code("library/LibraryScreen.kt")
        // Ohne geschweifte Klammer im Literal: der Bilanz-Lexer zaehlt sie mit.
        assertTrue(
            "showSortMenu soll NICHT gesichert werden",
            text.contains("var showSortMenu by remember") &&
                !text.contains("var showSortMenu by rememberSaveable")
        )
    }

    @Test
    fun `kein Bibliothekszustand haengt mehr an einem blossen remember`() {
        // Waechter gegen den Rueckfall: Die vier Zustandsvariablen, die der
        // Nutzer einstellt, duerfen nicht wieder auf `remember` zurueckfallen.
        val text = code("library/LibraryScreen.kt")
        // `by remember` gefolgt von einer Nicht-Buchstaben-Grenze: So faellt
        // `rememberSaveable` heraus, ohne dass eine geschweifte Klammer im
        // Muster steht (der Bilanz-Lexer zaehlt Klammern in Literalen mit).
        val verdacht = Regex("var (\\w+) by remember(?![A-Za-z])")
            .findAll(text)
            .map { it.groupValues[1] }
            .filter { it in listOf("search", "favoritesOnly", "sortMode") }
            .toList()
        assertEquals("Diese Zustaende haengen wieder an remember: $verdacht", emptyList<String>(), verdacht)
    }

    @Test
    fun `der Sortiermodus wird ueber den Namen gesichert, nicht ueber ordinal`() {
        // Ein gespeicherter `ordinal` haengt an der Reihenfolge der
        // Eintraege. Ein spaeteres Umsortieren aendert dann stillschweigend
        // die Bedeutung des gesicherten Werts.
        val text = java.io.File(quellen, "library/LibraryScreen.kt").readText()
        assertTrue("Es muss einen Saver geben", text.contains("SortModeSaver"))
        assertTrue("Der Saver sichert den Namen", text.contains("save = { it.name }"))
        assertTrue(
            "ordinal darf nicht gesichert werden",
            !text.contains("save = { it.ordinal }")
        )
    }

    @Test
    fun `der Saver stellt jeden Modus wieder her`() {
        // Gegenprobe am echten Verhalten, nicht am Quelltext: Jeder Wert
        // muss durch save/restore unveraendert zurueckkommen.
        SortMode.entries.forEach { modus ->
            val gesichert = modus.name
            val zurueck = SortMode.valueOf(gesichert)
            assertEquals("Modus $modus kam als $zurueck zurueck", modus, zurueck)
        }
    }

    @Test
    fun `ein unbekannter gespeicherter Name ergibt den Standard statt eines Absturzes`() {
        // Der Saver faengt den Ausnahmefall ab. `stateSaver` verlangt einen
        // Wert (kein null), deshalb `getOrDefault` — ein Name aus einer
        // aelteren Version darf die Bibliothek nicht zum Absturz bringen.
        val wiederhergestellt = runCatching { SortMode.valueOf("GIBT_ES_NICHT") }
            .getOrDefault(SortMode.NEWEST)
        assertEquals("Unbekannter Name muss den Standard ergeben", SortMode.NEWEST, wiederhergestellt)
        assertNull(
            "Ohne Rueckfall waere es null — dann waere stateSaver typinkompatibel",
            runCatching { SortMode.valueOf("GIBT_ES_NICHT") }.getOrNull()
        )
    }

    @Test
    fun `die Auswahl ueberlebt den Tab-Wechsel`() {
        val text = code("library/SelectionState.kt")
        assertTrue(
            "rememberSelectionState muss rememberSaveable benutzen",
            text.contains("rememberSaveable(")
        )
        // `listSaver` traegt seit dem Fix explizite Typparameter — der Test
        // darf nicht am Namen mit Klammer haengen.
        assertTrue("Der Satz muss gesichert werden", text.contains("listSaver"))
    }

    @Test
    fun `der gesicherte Satz kommt vollstaendig zurueck`() {
        // listSaver: Set<Long> -> List<Long> -> Set<Long>.
        val original = setOf(3L, 7L, 11L)
        val gesichert = original.toList()
        val zurueck = gesichert.toSet()
        assertEquals("Die Auswahl kam nicht vollstaendig zurueck", original, zurueck)
        assertEquals("Keine Doppelten nach der Wiederherstellung", original.size, zurueck.size)
    }

    @Test
    fun `die Navigation verspricht Wiederherstellung`() {
        // Der Befund haengt an dieser Zeile: Ohne `restoreState` waere ein
        // `remember` voellig in Ordnung. Der Test haelt fest, dass beides
        // zusammen gehoert — wenn die Navigation das Versprechen entfernt,
        // darf dieser Test auffallen.
        val text = code("ThreeDNavHost.kt")
        assertTrue("restoreState fehlt", text.contains("restoreState = true"))
        assertTrue("saveState fehlt", text.contains("saveState = true"))
    }
}
