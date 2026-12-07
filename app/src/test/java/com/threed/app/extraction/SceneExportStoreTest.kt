package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Chunk-Sammlung für Szene-Exporte.
 *
 * Vorher lag alles in einem `ByteArrayOutputStream`. Die Prüfung „> 512 MB"
 * konnte nie greifen, weil Android den Prozess vorher beendet. Geprüft wird
 * hier, dass die Grenzen **vor** dem Schreiben greifen und dass eine
 * abgebrochene Übertragung keine Datei hinterlässt.
 */
class SceneExportStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(totalLimit: Long = 0, jobLimit: Long = 0): SceneExportStore =
        SceneExportStore(tmp.newFolder("export"), totalLimit, jobLimit)

    @Test
    fun `chunks are written to a file in order`() {
        val store = store()
        val job = store.begin("job1", "threejs", 6, maxParallel = 4)
        assertNotNull(job)
        assertTrue(store.append("job1", "abc".toByteArray()))
        assertTrue(store.append("job1", "def".toByteArray()))
        val finished = store.finish("job1")
        assertNotNull(finished)
        assertEquals("abcdef", finished!!.file.readText())
        assertEquals(6, finished.written)
    }

    @Test
    fun `begin is limited in parallelism`() {
        val store = store()
        assertNotNull(store.begin("a", "threejs", 0, maxParallel = 2))
        assertNotNull(store.begin("b", "threejs", 0, maxParallel = 2))
        assertNull(store.begin("c", "threejs", 0, maxParallel = 2))
        assertEquals(SceneExportStore.Failure.TOO_MANY, store.lastRefusal)
    }

    @Test
    fun `job limit aborts before writing beyond the limit`() {
        val store = store(jobLimit = 4)
        store.begin("job1", "threejs", 0, maxParallel = 4)
        assertTrue(store.append("job1", "abcd".toByteArray()))
        // Überschreitung: wird nicht mehr geschrieben
        assertTrue(store.append("job1", "e".toByteArray()))
        assertTrue(store.isFailed("job1"))
        assertNull(store.finish("job1"))
    }

    @Test
    fun `total limit applies across jobs`() {
        val store = store(totalLimit = 6)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)
        assertTrue(store.append("a", "abcd".toByteArray()))
        // Gesamtgrenze (6) wäre mit 4 + 4 überschritten
        store.append("b", "efgh".toByteArray())
        assertTrue(store.isFailed("b"))
    }

    @Test
    fun `aborted job leaves no file behind`() {
        val store = store()
        val job = store.begin("job1", "threejs", 0, maxParallel = 4)!!
        store.append("job1", "daten".toByteArray())
        val file: File = job.file
        assertTrue(file.exists())
        store.abort("job1")
        assertFalse("Angebrochene Datei muss weg sein", file.exists())
        assertNull(store.finish("job1"))
    }

    @Test
    fun `appending to unknown job is ignored`() {
        val store = store()
        assertFalse(store.append("gibt-es-nicht", "x".toByteArray()))
    }

    @Test
    fun `finish removes the job so it cannot be finished twice`() {
        val store = store()
        store.begin("job1", "threejs", 0, maxParallel = 4)
        assertNotNull(store.finish("job1"))
        assertNull(store.finish("job1"))
        assertEquals(0, store.activeCount)
    }

    @Test
    fun `stale jobs are pruned and their files deleted`() {
        val store = store()
        val job = store.begin("job1", "threejs", 0, maxParallel = 4)!!
        store.append("job1", "x".toByteArray())
        val file = job.file
        val removed = store.pruneStale(staleMs = -1) // alles gilt als alt
        assertEquals(1, removed)
        assertFalse(file.exists())
        assertEquals(0, store.activeCount)
    }

    @Test
    fun `fresh jobs survive pruning`() {
        val store = store()
        store.begin("job1", "threejs", 0, maxParallel = 4)
        assertEquals(0, store.pruneStale(staleMs = 60_000))
        assertEquals(1, store.activeCount)
    }

    @Test
    fun `abortAll cleans everything up`() {
        val store = store()
        val a = store.begin("a", "threejs", 0, maxParallel = 4)!!
        val b = store.begin("b", "babylonjs", 0, maxParallel = 4)!!
        store.abortAll()
        assertEquals(0, store.activeCount)
        assertFalse(a.file.exists())
        assertFalse(b.file.exists())
    }

    @Test
    fun `totalWrittenBytes sums running jobs`() {
        val store = store()
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)
        store.append("a", "12345".toByteArray())
        store.append("b", "123".toByteArray())
        assertEquals(8, store.totalWrittenBytes())
    }
}
