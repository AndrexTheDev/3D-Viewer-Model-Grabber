package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Kapitel 155: Aufräumen kannte nur eine Richtung.
 *
 * `pruneMissingFiles` fragte: Gibt es zu jedem Eintrag eine Datei? Wenn nicht,
 * Eintrag weg. Die umgekehrte Frage wurde nie gestellt — und der Schreibpfad
 * lädt sie ein:
 *
 * ```kotlin
 * val file = fileStore.saveModel(bytes, format)   // Datei liegt da
 * insertRecord(file = file, …)                    // … und erst jetzt der Eintrag
 * ```
 *
 * Bricht es dazwischen ab, bleibt die Datei liegen. Sie erscheint in keiner
 * Liste, keine Reinigung erfasst sie, und sie belegt Platz bis zur
 * Deinstallation. Die Einstellungen zeigen den Verbrauch, „Aufräumen" meldet
 * „nichts zu tun".
 *
 * Geprüft wird `ModelFileStore.orphans` — eine reine Verzeichnisoperation.
 */
class OrphanFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** Ein Name, wie ihn `uniqueFile` erzeugt. */
    private fun eigenerName(stamp: Long = 1_700_000_000_000L, seq: Long = 1, ext: String = "glb") =
        "${stamp}_${seq}.$ext"

    /** Legt eine Datei mit gesetztem Änderungszeitpunkt an. */
    private fun datei(name: String, alterMs: Long = 0L): File {
        val f = File(temp.root, name)
        f.writeText("x")
        if (alterMs > 0) f.setLastModified(System.currentTimeMillis() - alterMs)
        return f
    }

    @Test
    fun `eine Datei ohne Eintrag ist eine Waise`() {
        // Der Abbruch zwischen saveModel und insertRecord.
        val verwaist = datei(eigenerName(seq = 1), alterMs = 2 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = emptySet())
        assertEquals(listOf(verwaist.name), gefunden.map { it.name })
    }

    @Test
    fun `eine Datei mit Eintrag bleibt liegen`() {
        val datei = datei(eigenerName(seq = 2), alterMs = 2 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = setOf(datei.absolutePath))
        assertTrue("Eine Datei mit Eintrag ist keine Waise", gefunden.isEmpty())
    }

    @Test
    fun `der Vergleich laeuft ueber den Dateinamen nicht ueber den Pfad`() {
        // `known` enthält Pfade aus der Datenbank; der Aufräumlauf arbeitet
        // im Modellordner. Ein Vergleich der vollen Pfade fände nichts.
        val datei = datei(eigenerName(seq = 3), alterMs = 2 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = setOf(datei.name))
        assertTrue("Der blosse Dateiname muss ebenfalls schuetzen", gefunden.isEmpty())
    }

    @Test
    fun `eine gerade geschriebene Datei ist noch keine Waise`() {
        // Der Eintrag folgt unmittelbar nach dem Schreiben. Ein Aufräumlauf im
        // selben Moment sähe eine Datei ohne Eintrag, die eine Millisekunde
        // später einen bekommt — und würde ein frisch gespeichertes Modell
        // löschen.
        val frisch = datei(eigenerName(seq = 4))
        val gefunden = ModelFileStore.orphans(temp.root, known = emptySet())
        assertTrue("Innerhalb der Schonfrist darf nichts geloescht werden", gefunden.isEmpty())
        assertTrue("Die Datei muss noch da sein", frisch.exists())
    }

    @Test
    fun `fremde Dateinamen werden nie angefasst`() {
        // Der Aufräumlauf darf nur loeschen, was diese Klasse selbst angelegt
        // hat. Alles andere kann von einer anderen Version, einem Export oder
        // dem System stammen.
        val fremd = datei("mein-modell.glb", alterMs = 5 * 60 * 60 * 1000)
        val auchFremd = datei("thumb.png", alterMs = 5 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = emptySet())
        assertTrue("Fremde Namen duerfen nicht als Waise gelten", gefunden.isEmpty())
        assertTrue(fremd.exists())
        assertTrue(auchFremd.exists())
    }

    @Test
    fun `das _stream-Muster wird als eigener Name erkannt`() {
        // `saveModelStream` haengt `_stream` an. Bricht der Download dort ab,
        // raeumt die Funktion selbst auf — bricht der Prozess ab, nicht.
        val stream = datei(eigenerName(seq = 5, ext = "glb").replace(".glb", "_stream.glb"),
            alterMs = 2 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = emptySet())
        assertEquals(listOf(stream.name), gefunden.map { it.name })
    }

    @Test
    fun `der Aufraeumlauf meldet nur Waisen`() {
        // Gemischt: eine echte Waise, eine geschuetzte Datei, eine frische,
        // ein fremder Name.
        val waise = datei(eigenerName(seq = 6), alterMs = 2 * 60 * 60 * 1000)
        val geschuetzt = datei(eigenerName(seq = 7), alterMs = 2 * 60 * 60 * 1000)
        datei(eigenerName(seq = 8))
        datei("fremd.glb", alterMs = 2 * 60 * 60 * 1000)

        val gefunden = ModelFileStore.orphans(
            temp.root,
            known = setOf(geschuetzt.absolutePath)
        )
        assertEquals(1, gefunden.size)
        assertEquals(waise.name, gefunden.first().name)
    }

    @Test
    fun `ohne Waisen ist die Liste leer`() {
        // Gegenprobe: Wäre die Funktion immer nicht-leer, wäre "Aufräumen
        // meldet nichts zu tun" nicht unterscheidbar.
        val datei = datei(eigenerName(seq = 9), alterMs = 2 * 60 * 60 * 1000)
        val gefunden = ModelFileStore.orphans(temp.root, known = setOf(datei.absolutePath))
        assertTrue(gefunden.isEmpty())
    }

    @Test
    fun `ein fehlendes Verzeichnis ergibt eine leere Liste statt eines Absturzes`() {
        val fehlt = File(temp.root, "gibt-es-nicht")
        assertTrue(ModelFileStore.orphans(fehlt, known = emptySet()).isEmpty())
    }

    @Test
    fun `das Aufraeumen steht auch im Aufraeumlauf der Bibliothek`() {
        // Wächter: `pruneMissingFiles` darf nicht wieder nur eine Richtung
        // prüfen. Vorher suchte es Dateien zu Einträgen, nie Einträge zu
        // Dateien.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/data/ModelRepository.kt"),
            java.io.File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        val start = text.indexOf("suspend fun pruneMissingFiles")
        assertTrue("pruneMissingFiles nicht gefunden", start >= 0)
        val rumpf = text.substring(start, minOf(text.length, start + 900))

        assertTrue(
            "Die zweite Richtung muss im Aufraeumlauf stehen",
            rumpf.contains("deleteOrphans(")
        )
        assertTrue(
            "Die bekannten Pfade muessen aus der Datenbank kommen",
            rumpf.contains("dao.allOnce()")
        )
    }
}
