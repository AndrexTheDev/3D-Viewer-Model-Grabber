package com.threed.app.data

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Kapitel 166: Die Settings-Anzeige zaehlte Room-Zeilen und gespeicherte
 * `sizeBytes`, waehrend Bibliothek und Browser fehlende Dateien bereits
 * ausblendeten.
 */
class ModelStorageTotalsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun model(id: Long, path: String, recordedBytes: Long) = ExtractedModelEntity(
        id = id,
        name = "model-$id",
        sourceUrl = "https://example.test/$id.glb",
        sourcePage = "https://example.test/",
        format = "glb",
        extractionSource = "fetch",
        sizeBytes = recordedBytes,
        filePath = path
    )

    private fun source(path: String): String {
        val file = listOf(File("src/main/java/$path"), File("app/src/main/java/$path"))
            .first { it.isFile }
        return file.readText()
    }

    @Test
    fun `fehlende Dateien zaehlen weder Modelle noch Bytes`() {
        val present = File(temp.root, "present.glb").apply { writeBytes(ByteArray(7)) }
        val missing = File(temp.root, "missing.glb")
        val totals = ModelStorageTotalsRule.from(
            listOf(model(1, present.absolutePath, 7), model(2, missing.absolutePath, 900))
        )
        assertEquals(1, totals.modelCount)
        assertEquals(7L, totals.bytes)
    }

    @Test
    fun `aktuelle Dateilaenge gilt statt veraltetem sizeBytes`() {
        val file = File(temp.root, "changed.glb").apply { writeBytes(ByteArray(11)) }
        val totals = ModelStorageTotalsRule.from(
            listOf(model(1, file.absolutePath, recordedBytes = 500))
        )
        assertEquals(1, totals.modelCount)
        assertEquals("Die Anzeige soll physischen Platz messen", 11L, totals.bytes)
    }

    @Test
    fun `ein Verzeichnis ist weder Modell noch belegte Modelldatei`() {
        val directory = File(temp.root, "directory").apply { mkdirs() }
        val totals = ModelStorageTotalsRule.from(
            listOf(model(1, directory.absolutePath, recordedBytes = 500))
        )
        assertEquals(0, totals.modelCount)
        assertEquals(0L, totals.bytes)
    }

    @Test
    fun `repository berechnet beide Kennzahlen aus einem Room-Snapshot`() {
        val text = source("com/threed/app/data/ModelRepository.kt")
        val start = text.indexOf("suspend fun storageTotals()")
        assertTrueMarker(start)
        val end = text.indexOf("suspend fun totalSizeBytes()", start)
        val block = text.substring(start, end)
        assertEquals(1, Regex("dao\\.allOnce\\(\\)").findAll(block).count())
        assertTrueMarker(block.indexOf("ModelStorageTotalsRule.from(dao.allOnce())"))
        assertTrueMarker(text.contains("suspend fun totalSizeBytes(): Long = storageTotals().bytes"))
        assertTrueMarker(text.contains("suspend fun count(): Int = storageTotals().modelCount"))
    }

    @Test
    fun `settings nutzt den gemeinsamen physischen Snapshot`() {
        val text = source("com/threed/app/ui/settings/SettingsScreen.kt")
        val start = text.indexOf("private suspend fun storageSummary")
        assertTrueMarker(start)
        val end = text.indexOf("@OptIn", start)
        val block = text.substring(start, end)
        assertEquals(1, Regex("repository\\.storageTotals\\(\\)").findAll(block).count())
        assertEquals(0, Regex("repository\\.(count|totalSizeBytes)\\(\\)").findAll(block).count())
    }

    private fun assertTrueMarker(condition: Boolean) {
        org.junit.Assert.assertTrue(condition)
    }

    private fun assertTrueMarker(position: Int) {
        org.junit.Assert.assertTrue("Quelltext-Marker fehlt", position >= 0)
    }
}
