package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Kapitel 165: `saveThumbnail()` erzeugt jedes Mal einen neuen eindeutigen
 * PNG-Pfad, aber `setThumbnail()` ersetzte nur den Room-Verweis. Das alte PNG
 * blieb im Cache liegen; die Waisenbereinigung durchsucht nur den Modellordner.
 */
class ThumbnailReplacementTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun source(path: String): String {
        val file = listOf(File("src/main/java/$path"), File("app/src/main/java/$path"))
            .first { it.isFile }
        return file.readText()
    }

    private fun repositorySource() = source("com/threed/app/data/ModelRepository.kt")

    @Test
    fun `bei erfolgreichem Austausch wird nur der alte Pfad ausgewaehlt`() {
        val old = File(temp.root, "old.png").apply { writeBytes(byteArrayOf(1)) }
        val current = File(temp.root, "current.png").apply { writeBytes(byteArrayOf(2)) }
        val obsolete = ThumbnailPathRule.previousToDelete(old.absolutePath, current.absolutePath)
        assertEquals(old.absolutePath, obsolete)
        File(obsolete!!).delete()
        assertFalse(old.exists())
        assertTrue("Das neu referenzierte Thumbnail muss erhalten bleiben", current.exists())
    }

    @Test
    fun `gleicher Pfad wird nicht geloescht`() {
        val current = File(temp.root, "same.png").apply { writeBytes(byteArrayOf(1)) }
        assertNull(ThumbnailPathRule.previousToDelete(current.absolutePath, current.absolutePath))
        assertTrue(current.exists())
    }

    @Test
    fun `leerer oder fehlender Altpfad wird ignoriert`() {
        assertNull(ThumbnailPathRule.previousToDelete(null, "/cache/new.png"))
        assertNull(ThumbnailPathRule.previousToDelete("  ", "/cache/new.png"))
    }

    @Test
    fun `thumbnail wird erst nach Room-Commit ersetzt und danach aufgeraeumt`() {
        val text = repositorySource()
        val start = text.indexOf("suspend fun setThumbnail")
        assertTrue("setThumbnail nicht gefunden", start >= 0)
        val end = text.indexOf("Das zuletzt gespeicherte Modell", start)
        assertTrue("Folgender Abschnitt nicht gefunden", end > start)
        val block = text.substring(start, end)

        val save = block.indexOf("fileStore.saveThumbnail")
        val update = block.indexOf("dao.setThumbnail")
        val cleanup = block.indexOf("ThumbnailPathRule.previousToDelete")
        assertTrue("Neues PNG muss vor dem DB-Update geschrieben werden", save >= 0 && save < update)
        assertTrue("Altes PNG darf erst nach dem DB-Commit geloescht werden", update >= 0 && update < cleanup)
        assertTrue("Nur ein bestaetigtes Update ohne Zeile darf das neue PNG verwerfen", block.contains("if (updated != 1)"))
        assertTrue("Fehlende DB-Zeile darf kein Thumbnail erzeugen", block.contains("dao.getById(id)"))
        assertTrue("Bei Update-Ausnahme darf die neue Datei nicht blind geloescht werden", !block.contains("catch (e: Exception)"))
    }

    @Test
    fun `thumbnail-Austausch und Modellloeschung teilen dieselbe Sperre`() {
        val text = repositorySource()
        val startSet = text.indexOf("suspend fun setThumbnail")
        val startDelete = text.indexOf("suspend fun delete(model")
        assertTrue("setThumbnail nicht gefunden", startSet >= 0)
        assertTrue("delete nicht gefunden", startDelete >= 0)
        val setBlock = text.substring(startSet, text.indexOf("Das zuletzt gespeicherte Modell", startSet))
        val deleteBlock = text.substring(startDelete, text.indexOf("suspend fun pruneMissingFiles", startDelete))

        assertTrue("setThumbnail muss gegen parallele Writes serialisieren", setBlock.contains("thumbnailMutex.withLock"))
        assertTrue("delete muss denselben Lock nehmen", deleteBlock.contains("thumbnailMutex.withLock"))
        assertTrue("delete muss den aktuellen DB-Pfad neu lesen", deleteBlock.contains("dao.getById(model.id)"))

        val staleStart = text.indexOf("private suspend fun usableExisting")
        val staleBlock = text.substring(staleStart, text.indexOf("private suspend fun insertRecord", staleStart))
        assertTrue("Stale-Row-Bereinigung muss denselben Lock nehmen", staleBlock.contains("thumbnailMutex.withLock"))
        val replaceStart = text.indexOf("if (existing != null && replaceExisting)")
        assertTrue("Ersetzen eines Modells nicht gefunden", replaceStart >= 0)
        assertTrue("Modellersatz muss denselben Lock nehmen", text.substring(replaceStart, replaceStart + 400).contains("thumbnailMutex.withLock"))
        val pruneStart = text.indexOf("suspend fun pruneMissingFiles")
        assertTrue("Aufraeumlauf muss denselben Lock nehmen", text.substring(pruneStart, pruneStart + 700).contains("thumbnailMutex.withLock"))

        val dao = source("com/threed/app/data/db/ExtractedModelDao.kt")
        assertTrue("Der DAO muss melden, ob das Update eine Zeile traf", dao.contains("suspend fun setThumbnail(id: Long, path: String): Int"))
    }
}
