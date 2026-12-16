package com.threed.app.data

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Kapitel 163: Eine Datenbankzeile ohne Datei darf nicht als „gespeichert"
 * gelten.
 *
 * `observeModels()` speiste sowohl die Bibliothek als auch die Browser-
 * Haekchen. Der Browser startete keinen Aufraeumlauf; eine verwaiste Zeile
 * blieb dort daher als Treffer sichtbar. Ausserdem behandelten `existsForUrl`
 * und `findExisting` dieselbe Zeile als Dublette — ein erneuter Speicherversuch
 * konnte die fehlende Datei nicht reparieren.
 *
 * Die Regel fuer sichtbare Modelle ist hier gegen echte Temp-Dateien getestet.
 * Die Repository-Verdrahtung wird zusaetzlich durch Waechter gesichert, weil
 * die Repository-Integration ein Android-DAO benoetigt.
 */
class ModelFilePresenceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun model(id: Long, path: String) = ExtractedModelEntity(
        id = id,
        name = "model-$id",
        sourceUrl = "https://example.test/$id.glb",
        sourcePage = "https://example.test/",
        format = "glb",
        extractionSource = "fetch",
        sizeBytes = 16,
        filePath = path
    )

    private fun repositorySource(): String {
        val file = listOf(
            File("src/main/java/com/threed/app/data/ModelRepository.kt"),
            File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        ).first { it.isFile }
        return file.readText()
    }

    @Test
    fun `ein vorhandener Modellpfad bleibt sichtbar`() {
        val file = File(temp.root, "model.glb").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val visible = ModelFilePresence.existing(listOf(model(1, file.absolutePath)))
        assertEquals(listOf(1L), visible.map { it.id })
    }

    @Test
    fun `ein fehlender Modellpfad verschwindet aus der beobachteten Liste`() {
        val missing = File(temp.root, "deleted.glb")
        assertFalse(missing.exists())
        val visible = ModelFilePresence.existing(listOf(model(1, missing.absolutePath)))
        assertTrue("Eine Zeile ohne Datei darf kein Bibliotheksmodell sein", visible.isEmpty())
    }

    @Test
    fun `ein Verzeichnis ist keine Modell-Datei`() {
        val directory = File(temp.root, "not-a-model").apply { mkdirs() }
        val visible = ModelFilePresence.existing(listOf(model(1, directory.absolutePath)))
        assertTrue("exists() allein wuerde ein Verzeichnis akzeptieren", visible.isEmpty())
    }

    @Test
    fun `gemischte Liste zeigt nur tatsaechlich vorhandene Dateien`() {
        val present = File(temp.root, "present.glb").apply { writeBytes(byteArrayOf(1)) }
        val absent = File(temp.root, "absent.glb")
        val visible = ModelFilePresence.existing(
            listOf(model(1, absent.absolutePath), model(2, present.absolutePath))
        )
        assertEquals(listOf(2L), visible.map { it.id })
    }

    @Test
    fun `die Room-Beobachtung filtert auf IO statt im UI`() {
        val text = repositorySource()
        val start = text.indexOf("fun observeModels()")
        assertTrue("observeModels nicht gefunden", start >= 0)
        val block = text.substring(start, minOf(text.length, start + 700))
        assertTrue(
            "Die beobachtete Liste muss fehlende Dateien ausfiltern",
            block.contains("ModelFilePresence.existing")
        )
        assertTrue(
            "Die Dateipruefung muss auf IO laufen",
            block.contains("flowOn(Dispatchers.IO)")
        )
    }

    @Test
    fun `existsForUrl nutzt dieselbe dateigebundene Dublettenpruefung`() {
        val text = repositorySource()
        val start = text.indexOf("suspend fun existsForUrl")
        assertTrue("existsForUrl nicht gefunden", start >= 0)
        val block = text.substring(start, minOf(text.length, start + 300))
        assertTrue("existsForUrl muss fehlende Dateien mitpruefen", block.contains("findExisting(url) != null"))
        assertFalse("Der alte reine DB-Treffer darf nicht zurueckkommen", block.contains("dao.getByUrl(url) != null"))
    }

    @Test
    fun `findExisting entfernt stale Zeilen und laesst erneut speichern`() {
        val text = repositorySource()
        val start = text.indexOf("private suspend fun findExisting")
        assertTrue("findExisting nicht gefunden", start >= 0)
        val ende = text.indexOf("private suspend fun insertRecord", start)
        assertTrue("insertRecord hinter findExisting nicht gefunden", ende > start)
        val block = text.substring(start, ende)
        assertTrue("Stale Treffer muessen die Dateipruefung durchlaufen", block.contains("usableExisting("))
        assertTrue("Stale Treffer muessen uebersprungen werden, nicht das Suchen beenden", block.contains("for (candidate in dao.allOnce())"))
        assertTrue("Die stale Zeile muss aus Room entfernt werden", block.contains("dao.delete(model)"))
    }
}
