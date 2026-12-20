package com.threed.app.data

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Freier Name beim Export in den Download-Ordner.
 *
 * Der Befund (Kapitel 149): Zwei Export-Wege, zwei Ergebnisse bei belegtem
 * Namen.
 *
 *  - Android 10+ (`MediaStore`): Android haengt selbst eine Nummer an.
 *  - Android 8/9 (`exportLegacy`): `copyTo(target, overwrite = true)`
 *    ersetzte die vorhandene Datei — still.
 *
 * Ein Test mit echtem Verzeichnis, kein Quelltext-Beleg: Die Regel ist
 * reines Dateisystem-Verhalten und braucht kein Geraet.
 */
class FreeFileNameTest {

    private val dir: File = Files.createTempDirectory("freiname").toFile()

    @After
    fun aufraeumen() {
        dir.deleteRecursively()
    }

    private fun belege(vararg namen: String) {
        for (n in namen) {
            File(dir, n).writeText("x")
        }
    }

    @Test
    fun `freier Name bleibt unveraendert`() {
        assertEquals("chair.glb", FreeFileName.inDir(dir, "chair.glb").name)
    }

    @Test
    fun `belegter Name bekommt eine Nummer`() {
        belege("chair.glb")
        assertEquals("chair (1).glb", FreeFileName.inDir(dir, "chair.glb").name)
    }

    @Test
    fun `Nummer zaehlt hoch statt zu ueberschreiben`() {
        // Der eigentliche Befund: Der Legacy-Pfad hat ueberschrieben. Hier
        // muss die dritte Datei die Nummer 2 bekommen — und die ersten beiden
        // muessen unveraendert bleiben.
        belege("chair.glb", "chair (1).glb")
        val dritter = FreeFileName.inDir(dir, "chair.glb")
        assertEquals("chair (2).glb", dritter.name)

        assertTrue("erste Datei muss bleiben", File(dir, "chair.glb").exists())
        assertTrue("zweite Datei muss bleiben", File(dir, "chair (1).glb").exists())
        assertFalse("neuer Name darf noch nicht existieren", dritter.exists())
    }

    @Test
    fun `die Endung bleibt am Ende`() {
        // Der Fehler, den ExportFileName schon einmal hatte: Kuerzen kostet
        // die Endung. Hier gilt dasselbe — die Nummer kommt vor den Punkt.
        belege("szene.gltf")
        assertEquals("szene (1).gltf", FreeFileName.inDir(dir, "szene.gltf").name)
    }

    @Test
    fun `mehrere Punkte im Namen bleiben stehen`() {
        // "Modell 2.0.glb" -> der letzte Punkt trennt die Endung.
        belege("Modell 2.0.glb")
        assertEquals("Modell 2.0 (1).glb", FreeFileName.inDir(dir, "Modell 2.0.glb").name)
    }

    @Test
    fun `ein Name ohne Endung bekommt die Nummer hinten`() {
        belege("modell")
        assertEquals("modell (1)", FreeFileName.inDir(dir, "modell").name)
    }

    @Test
    fun `ein Punkt am Anfang ist keine Endung`() {
        // ".hidden" ist ein Name ohne Endung — sonst wuerde daraus
        // " (1).hidden", also ein leerer Rumpf.
        belege(".hidden")
        assertEquals(".hidden (1)", FreeFileName.inDir(dir, ".hidden").name)
    }

    @Test
    fun `der Punkt am Ende ist keine Endung`() {
        // "modell." hat nach dem Punkt nichts — daraus darf keine leere
        // Endung werden.
        belege("modell.")
        assertEquals("modell. (1)", FreeFileName.inDir(dir, "modell.").name)
    }

    @Test
    fun `next liefert denselben Namen wie inDir`() {
        // Die beiden Wege (Dateisystem und Belegungsfunktion) duerfen nicht
        // auseinanderlaufen — sonst gibt es wieder zwei Regeln.
        belege("a.glb", "a (1).glb")
        val belegt = setOf("a.glb", "a (1).glb")
        assertEquals(
            FreeFileName.inDir(dir, "a.glb").name,
            FreeFileName.next("a.glb") { it in belegt }
        )
    }

    @Test
    fun `parallele Reservierungen bekommen atomar verschiedene Namen`() {
        val workers = 8
        val barrier = CyclicBarrier(workers)
        val pool = Executors.newFixedThreadPool(workers)
        try {
            val futures = (0 until workers).map {
                pool.submit<String> {
                    barrier.await(10, TimeUnit.SECONDS)
                    FreeFileName.reserveInDir(dir, "parallel.glb").name
                }
            }
            val names = futures.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals("Jeder parallele Export braucht einen eigenen Pfad", workers, names.toSet().size)
            assertTrue("Jede Reservierung muss die Datei sofort anlegen", names.all { File(dir, it).isFile })
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `Legacy-Export benutzt die atomare Reservierung`() {
        val candidates = listOf(
            File("src/main/java/com/threed/app/data/ModelFileStore.kt"),
            File("app/src/main/java/com/threed/app/data/ModelFileStore.kt")
        )
        val source = candidates.first { it.isFile }.readText()
        val start = source.indexOf("private fun exportLegacy")
        val end = source.indexOf("fun shareIntent", start)
        assertTrue("Legacy-Export nicht gefunden", start >= 0 && end > start)
        val legacy = source.substring(start, end)
        assertTrue("Der Legacy-Export muss den Zielnamen atomar reservieren", legacy.contains("FreeFileName.reserveInDir"))
    }

    @Test
    fun `fuenfzig Kollisionen bleiben eindeutig`() {
        // Kein Endloslauf und keine doppelte Nummer.
        val namen = mutableSetOf<String>()
        for (i in 1..50) {
            val name = FreeFileName.next("x.glb") { it in namen }
            assertTrue("Name doppelt: $name", namen.add(name))
        }
        assertEquals(50, namen.size)
        assertTrue("letzter Name sollte (49) enthalten", namen.contains("x (49).glb"))
    }
}
