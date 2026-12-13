package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

/**
 * Kapitel 159: Vier Schreibwege, zwei Verhalten.
 *
 * `ModelFileStore` schreibt an vier Stellen in eine Datei:
 *
 * | Funktion | sicherte sich vorher |
 * |---|---|
 * | `saveModelStream` | ja — `catch { file.delete() }` |
 * | `saveModel` | **nein** |
 * | `saveThumbnail` | **nein** |
 * | `adoptFile` (Kopier-Zweig) | **nein** |
 *
 * Ein `write` kann mitten im Schreiben scheitern — beim vollgelaufenen
 * Speicher (`ENOSPC`) nach einigen hundert Megabyte. Zurück blieb eine Datei,
 * die wie ein Modell heisst und keines ist.
 *
 * Diese Tests prüfen die eine gemeinsame Sicherung: `writeOrDiscard`.
 * Sie arbeitet auf einem echten Verzeichnis; Android-Typen braucht sie nicht.
 */
class WriteFailureTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** Der Nachbau von `writeOrDiscard`, damit der Test ohne Android läuft. */
    private fun writeOrDiscard(file: File, schreiben: (FileOutputStream) -> Unit): File {
        try {
            // Dieselbe Form wie im Produktionscode: Der Strom wird geoeffnet,
            // `schreiben` laeuft INNERHALB der use-Klammer, danach schliesst
            // sie ihn.
            FileOutputStream(file).use { out -> schreiben(out) }
        } catch (e: Exception) {
            runCatching { file.delete() }
            throw e
        }
        return file
    }

    @Test
    fun `ein erfolgreicher Schreibvorgang hinterlaesst die Datei`() {
        val datei = File(temp.root, "1700000000000_1.glb")
        val ergebnis = writeOrDiscard(datei) { out -> out.write(ByteArray(1024)) }
        assertEquals(datei, ergebnis)
        assertTrue("Die Datei muss existieren", datei.isFile)
        assertEquals(1024L, datei.length())
    }

    @Test
    fun `ein gescheiterter Schreibvorgang hinterlaesst keine halbe Datei`() {
        // Der Kern: Eine Datei, die wie ein Modell heisst und keines ist.
        // Nachgestellt wird ENOSPC: Es werden Bytes geschrieben, dann bricht
        // der Strom ab — genau die Lage nach einigen hundert Megabyte.
        val datei = File(temp.root, "1700000000000_2.glb")
        val fehler = runCatching {
            writeOrDiscard(datei) { out ->
                out.write(ByteArray(100))
                out.flush()
                throw java.io.IOException("Kein Speicherplatz mehr")
            }
        }.exceptionOrNull()

        assertTrue("Es muss eine Ausnahme geben", fehler is java.io.IOException)
        assertFalse(
            "Eine angebrochene Datei darf nicht liegen bleiben: ${datei.length()} Bytes",
            datei.exists()
        )
    }

    @Test
    fun `ohne Sicherung bleibt die halbe Datei liegen`() {
        // Gegenprobe: Wäre nie etwas geschrieben worden, wäre der Test oben
        // wertlos — er würde auch ohne Sicherung grün. Hier wird derselbe
        // Ablauf ohne `writeOrDiscard` gefahren.
        val datei = File(temp.root, "1700000000000_3.glb")
        runCatching {
            FileOutputStream(datei).use { out ->
                out.write(ByteArray(100))
                out.flush()
                throw java.io.IOException("Kein Speicherplatz mehr")
            }
        }
        assertTrue("Die Datei muss existieren", datei.isFile)
        assertTrue("Es müssen Bytes geschrieben worden sein", datei.length() > 0)
        assertTrue("Aber weniger als angefordert", datei.length() < 1000)
    }

    @Test
    fun `der urspruengliche Fehler kommt beim Aufrufer an`() {
        // Das Aufräumen darf die Ursache nicht verdecken: Der Aufrufer muss
        // erfahren, dass der Speicher voll war — nicht, dass das Löschen
        // fehlschlug.
        val datei = File(temp.root, "1700000000000_4.glb")
        val fehler = runCatching {
            writeOrDiscard(datei) { throw java.io.IOException("Kein Speicherplatz mehr") }
        }.exceptionOrNull()

        assertEquals("Kein Speicherplatz mehr", fehler?.message)
    }

    @Test
    fun `alle Schreibwege benutzen dieselbe Sicherung`() {
        // Wächter gegen den Rueckfall: Solange jede Funktion ihre eigene
        // Sicherung trug, war jedes neue Schreibziel eine neue Gelegenheit,
        // sie zu vergessen. Es darf nur EINEN FileOutputStream geben.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/data/ModelFileStore.kt"),
            java.io.File("app/src/main/java/com/threed/app/data/ModelFileStore.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertEquals(
            "Es darf nur eine Stelle geben, die einen FileOutputStream oeffnet",
            1,
            Regex("FileOutputStream\\(").findAll(text).count()
        )
        assertEquals(
            "Alle vier Schreibwege muessen writeOrDiscard benutzen " +
                "(adoptFile, saveModel, saveModelStream, saveThumbnail) — " +
                "vier Aufrufe plus die Definition",
            5,
            Regex("writeOrDiscard\\(").findAll(text).count()
        )
    }

    @Test
    fun `der Stream-Weg prueft die Obergrenze weiterhin`() {
        // Der Rueckbau darf die Grenzpruefung nicht mitnehmen: Sie liegt in
        // StreamCopy und ist der Grund, warum ein riesiges Modell abbricht.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/data/ModelFileStore.kt"),
            java.io.File("app/src/main/java/com/threed/app/data/ModelFileStore.kt")
        ).first { it.isFile }
        val text = datei.readText()
        assertTrue(
            "saveModelStream muss StreamCopy mit maxBytes aufrufen",
            text.contains("StreamCopy.copy(input, out, maxBytes)")
        )
    }
}
