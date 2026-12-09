package com.threed.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Zahl im README stimmt mit den Tests ueberein.
 *
 * Der Befund (Kapitel 94.7): Das README nannte "630 Unit-Tests", und diese
 * Zahl stand seit Pull Request #17 unveraendert da. Sie war damals richtig;
 * seither kamen Dutzende Tests dazu, ohne dass jemand die Zahl nachzog.
 * Aufgefallen ist es nur, weil ich fuer einen anderen Zweck nachzaehlte —
 * und dann auch noch falsch rechnete (630 plus meine drei neuen Tests,
 * statt die echte Summe zu nehmen).
 *
 * Die JS-Zahl in derselben Zeile blieb richtig, weil `run.js` sie bei jedem
 * Lauf ausgibt. Fuer die Kotlin-Zahl gab es keinen solchen Ort. Dieser Test
 * ist der Ort.
 */
class ReleaseCountTest {

    /** Das README liegt eine Ebene ueber `app/` — die Tests laufen dort. */
    private val readme = File("../README.md")

    /** Wurzel der Unit-Tests, ebenfalls relativ zum Arbeitsverzeichnis `app/`. */
    private val testRoot = File("src/test/java")

    private fun ktFiles(dir: File): List<File> =
        (dir.listFiles() ?: emptyArray()).flatMap { f ->
            when {
                f.isDirectory -> ktFiles(f)
                f.extension == "kt" -> listOf(f)
                else -> emptyList()
            }
        }

    /** Zaehlt die Annotationen, nicht die Zeilen mit dem Wort `@Test`. */
    private fun countTests(): Int =
        ktFiles(testRoot).sumOf { file ->
            file.readLines().count { it.trimStart().startsWith("@Test") }
        }

    @Test
    fun `the readme exists`() {
        // Gegenprobe: Ein falscher Pfad wuerde den Test unten still bestehen,
        // wenn er nur "keine Abweichung" prueft.
        assertTrue("README nicht gefunden: ${readme.absolutePath}", readme.isFile)
    }

    @Test
    fun `the test root holds more than a handful of files`() {
        // Zweite Gegenprobe: Ein leerer Ordner ergaebe 0 Tests, und 0 steht
        // nicht im README — aber die Fehlermeldung waere irrefuehrend.
        assertTrue("Zu wenige Testdateien unter $testRoot", ktFiles(testRoot).size > 20)
    }

    @Test
    fun `the readme names the real number of tests`() {
        val real = countTests()
        val text = readme.readText()

        // Beide Stellen nennen dieselbe Zahl: der Absatz ueber die
        // Testbarkeit und die Zusammenfassung weiter unten.
        val stated = Regex("Aktuell: (\\d+)\\.").find(text)?.groupValues?.get(1)?.toIntOrNull()
        assertEquals("Das README nennt keine Zahl ('Aktuell: N.')", real, stated)

        val summary = Regex("(\\d+) Unit-Tests laufen").find(text)?.groupValues?.get(1)?.toIntOrNull()
        assertEquals("Die Zusammenfassung nennt eine andere Zahl als der Absatz oben", real, summary)
    }

    @Test
    fun `the counter counts annotations, not mentions`() {
        // Selbsttest der Heuristik: "// @Test" in einer Zeile ist keine
        // Annotation, "@Test" am Zeilenanfang schon. Ohne diesen Selbsttest
        // waere oben nur bewiesen, dass zwei Regex dieselbe Zahl finden.
        val lines = listOf("    @Test", "// @Test ist keine Annotation", " * @Test auch nicht")
        assertEquals(1, lines.count { it.trimStart().startsWith("@Test") })
    }
}
