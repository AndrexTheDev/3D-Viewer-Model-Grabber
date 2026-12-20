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
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
    fun `job behält die Seite vom Start bis zum Abschluss`() {
        val store = store()
        val job = store.begin(
            "job1", "threejs", 0, maxParallel = 4,
            sourcePage = "https://viewer.example/seite-a"
        )!!
        // Navigation waehrend des laufenden Chunk-Exports aendert die
        // Attribution dieses Auftrags nicht.
        val spaeterAktuelleSeite = "https://viewer.example/seite-b"
        assertEquals("https://viewer.example/seite-a", job.sourcePage)
        assertFalse(job.sourcePage == spaeterAktuelleSeite)
        store.abort("job1")
    }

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
    fun `duplicate jobId does not replace an open stream`() {
        val dir = tmp.newFolder("duplicate-job")
        val store = SceneExportStore(dir, clock = { 1234L })
        val first = store.begin("same-id", "threejs", 0, maxParallel = 4)!!
        assertTrue(store.append("same-id", "first".toByteArray()))

        val duplicate = store.begin("same-id", "babylonjs", 0, maxParallel = 4)

        assertNull("Eine offene ID darf keinen zweiten Stream oeffnen", duplicate)
        assertEquals(SceneExportStore.Failure.DUPLICATE_ID, store.lastRefusal)
        assertEquals("Der erste Auftrag muss aktiv bleiben", 1, store.activeCount)
        assertTrue(store.append("same-id", "-second".toByteArray()))
        val finished = store.finish("same-id")!!
        assertEquals("first-second", finished.file.readText())
        assertEquals(first.file, finished.file)
        finished.file.delete()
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
    fun `pruning measures the last write, not the start`() {
        // Der Befund: Aufgeraeumt wurde nach startedAt. Ein Export, der
        // laenger als die Frist laeuft und dabei weiter Chunks schickt,
        // wurde mitten im Schreiben geloescht — die restlichen Chunks gingen
        // verloren, am Ende fehlte die Datei.
        var now = 0L
        val store = SceneExportStore(tmp.newFolder("export"), clock = { now })
        store.begin("job1", "threejs", 0, maxParallel = 4)!!

        now = 9 * 60_000            // neun Minuten alter Export
        store.append("job1", "x".toByteArray())   // schreibt gerade eben
        now += 60_000               // Frist 10 min, Stille 1 min

        assertEquals(0, store.pruneStale(staleMs = 10 * 60_000))
        assertEquals(1, store.activeCount)
    }

    @Test
    fun `a job that stopped writing is pruned after the deadline`() {
        var now = 0L
        val store = SceneExportStore(tmp.newFolder("export"), clock = { now })
        store.begin("job1", "threejs", 0, maxParallel = 4)!!
        store.append("job1", "x".toByteArray())

        now = 11 * 60_000           // seit elf Minuten nichts geschrieben
        assertEquals(1, store.pruneStale(staleMs = 10 * 60_000))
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
    fun `parallel starts never exceed the limit`() {
        // Der Befund: begin() prueft jobs.size und traegt danach ein — zwei
        // Aufrufe konnten denselben Stand sehen und beide angenommen werden.
        // Jeder Auftrag haelt eine Datei offen; bei maxParallel = 4 waren es
        // dann mehr, und die Grenze ist genau dafuer da.
        val store = store()
        val start = java.util.concurrent.CountDownLatch(1)
        val accepted = java.util.concurrent.atomic.AtomicInteger(0)
        val threads = (1..12).map { i ->
            Thread {
                start.await()
                if (store.begin("job$i", "threejs", 0, maxParallel = 4) != null) {
                    accepted.incrementAndGet()
                }
            }
        }
        threads.forEach { it.start() }
        start.countDown()
        threads.forEach { it.join() }

        assertEquals("Genau vier Auftraege duerfen gleichzeitig laufen", 4, accepted.get())
        assertEquals(4, store.activeCount)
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

    @Test
    fun `an unknown job id leaves no file behind`() {
        // Der reale Fall: Die Seite meldet finish fuer eine jobId, die der
        // Store nicht (mehr) kennt — etwa weil der Prozess neu gestartet
        // oder der Auftrag gepruned wurde. finish() gab dann nur null
        // zurueck, und die .part-Datei blieb im Cache liegen.
        val store = store()
        val orphan = File(store.dirForTest(), "export_1_unbekannt.part")
        orphan.parentFile?.mkdirs()
        orphan.writeText("daten")
        assertTrue(orphan.exists())

        assertNull(store.finish("unbekannt"))
        assertFalse("Verwaiste .part-Datei muss weg sein", orphan.exists())
    }

    @Test
    fun `deleteOrphans removes only untracked files`() {
        val store = store()
        val running = store.begin("laeuft", "threejs", 0, maxParallel = 4)!!
        store.append("laeuft", "x".toByteArray())

        val orphan = File(running.file.parentFile, "export_0_gibtsnicht.part")
        orphan.writeText("rest")

        val removed = store.deleteOrphans()

        assertFalse(orphan.exists())
        assertTrue("Laufender Auftrag darf nicht geloescht werden", running.file.exists())
        assertEquals(1, removed)
    }

    @Test
    fun `deleteOrphans is harmless on a missing directory`() {
        val store = SceneExportStore(tmp.newFolder("weg"), 0, 0)
        assertEquals(0, store.deleteOrphans())
    }

    // ------------------------------------------------------------------
    // Kapitel 117: Exporte, die still verschwanden
    // ------------------------------------------------------------------

    @Test
    fun `die Gesamtgrenze wird als solche benannt`() {
        // Vorher hiess auch dieser Fall TOO_LARGE, und die Meldung nannte
        // die Grenze JE EXPORT (512 MB) — obwohl die Gesamtgrenze (1 GB)
        // der Grund war. Der Nutzer haette 512 MB freigeraeumt, ohne dass
        // sich etwas aendert.
        val store = store(totalLimit = 100, jobLimit = 1000)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)
        store.append("a", ByteArray(60))
        store.append("b", ByteArray(30))
        // b hat 30, a hat 60 → naechste 30 bei b waeren zusammen 120 > 100.
        store.append("b", ByteArray(30))

        assertEquals(
            SceneExportStore.Failure.TOTAL_TOO_LARGE,
            store.failureReason("b")
        )
        assertTrue(store.isFailed("b"))
    }

    @Test
    fun `die Grenze je Export bleibt TOO_LARGE`() {
        // Gegenprobe: Sonst hiesse jeder Abbruch "gesamt", und der Nutzer
        // raeumte die falsche Baustelle.
        val store = store(totalLimit = 0, jobLimit = 50)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.append("a", ByteArray(40))
        store.append("a", ByteArray(40))

        assertEquals(SceneExportStore.Failure.TOO_LARGE, store.failureReason("a"))
    }

    @Test
    fun `ein zu grosser Chunk waechst die Datei nicht`() {
        // Diese Zusicherung galt schon VOR dem Kapitel — sie steht hier als
        // Regressionsschutz, nicht als Beleg fuer die Aenderung. Ein Test,
        // der vorher und nachher gruen ist, beweist nichts; er haelt nur
        // fest, was nicht kaputtgehen darf.
        val store = store(totalLimit = 0, jobLimit = 50)
        val job = store.begin("a", "threejs", 0, maxParallel = 4)!!
        store.append("a", ByteArray(40))
        store.append("a", ByteArray(40)) // 80 > 50

        assertEquals("Datei darf nicht ueber die Grenze wachsen", 40, job.written)
        assertEquals(SceneExportStore.Failure.TOO_LARGE, store.failureReason("a"))
    }

    @Test
    fun `Verlassen meldet die Zahl der abgebrochenen Exporte`() {
        // Kapitel 117: Ein stiller Abbruch sieht aus wie ein Absturz. Die
        // Zahl ist die Begruendung fuer die Meldung.
        val store = store()
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)

        val abgebrochen = store.abortAllForLeave()

        assertEquals(2, abgebrochen)
        assertEquals(0, store.activeCount)
        assertEquals(2, store.abandonedCount)
    }

    @Test
    fun `Verlassen ohne laufende Exporte meldet nichts`() {
        // Gegenprobe: Eine Meldung bei jedem Tab-Wechsel waere Rauschen und
        // verdraengte die wichtigen Meldungen (die Liste haelt nur fuenf).
        val store = store()
        assertEquals(0, store.abortAllForLeave())
        assertEquals(0, store.abandonedCount)
    }

    // ------------------------------------------------------------------
    // Kapitel 138: Eine Pruefung, ein Lock ueber alle Auftraege
    // ------------------------------------------------------------------

    @Test
    fun `die Gesamtgrenze gilt ueber alle Auftraege, nicht je Auftrag`() {
        // Der Befund: Die Gesamtgrenze wurde unter `synchronized(job)`
        // geprueft — also nur gegen gleichzeitige Schreibvorgaenge DESSELBEN
        // Auftrags. Zwei verschiedene Exports sahen damit beide einen
        // zulaessigen Stand und schrieben beide.
        //
        // Belegt mit einem Rendezvous: Beide Threads treffen sich, BEVOR sie
        // anmelden. Ohne gemeinsames Lock rechnen beide mit `andere = 0` und
        // schreiben beide. Gemessen im Modell mit echten Threads: mit dem
        // alten Lock je Auftrag ueberschritten 299 von 300 Durchlaeufen die
        // Grenze, mit dem gemeinsamen Lock 0 von 300.
        val store = SceneExportStore(tmp.newFolder("export"), 100, 0)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)

        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        val teil = { id: String ->
            pool.submit {
                barrier.await(5, TimeUnit.SECONDS)
                store.append(id, ByteArray(60))
            }
        }
        val fa = teil("a")
        val fb = teil("b")
        fa.get(10, TimeUnit.SECONDS)
        fb.get(10, TimeUnit.SECONDS)
        pool.shutdown()

        val gesamt = store.totalWrittenBytes()
        assertTrue(
            "Gesamtgrenze 100 darf nicht ueberschritten werden, geschrieben: $gesamt",
            gesamt <= 100
        )
        assertTrue(
            "Genau einer der beiden Auftraege muss abgebrochen sein",
            store.isFailed("a") != store.isFailed("b")
        )
        val gescheitert = if (store.isFailed("a")) "a" else "b"
        assertEquals(
            "Der Grund ist die Gesamtgrenze, nicht die Grenze je Export",
            SceneExportStore.Failure.TOTAL_TOO_LARGE,
            store.failureReason(gescheitert)
        )
    }

    @Test
    fun `sequenziell greift die Gesamtgrenze weiterhin`() {
        // Regressionsschutz: Der Umbau darf den einfachen Fall nicht
        // veraendern. Reihenfolge wie in Kapitel 117 geprueft.
        val store = store(totalLimit = 100, jobLimit = 1000)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.begin("b", "threejs", 0, maxParallel = 4)
        store.append("a", ByteArray(60))
        store.append("b", ByteArray(30))
        store.append("b", ByteArray(30))   // 60 + 60 = 120 > 100

        assertTrue(store.isFailed("b"))
        assertEquals(
            SceneExportStore.Failure.TOTAL_TOO_LARGE,
            store.failureReason("b")
        )
        assertFalse(store.isFailed("a"))
    }

    @Test
    fun `greifen beide Grenzen, gewinnt die Grenze je Export`() {
        // Die Gegenprobe zur Unterscheidung: Wenn BEIDE Grenzen greifen,
        // ist die Grenze je Export die genauere Auskunft — der Nutzer muss
        // diesen einen Export verkleinern, nicht Speicher freiraeumen.
        val store = store(totalLimit = 50, jobLimit = 50)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.append("a", ByteArray(30))
        store.append("a", ByteArray(30))

        assertTrue(store.isFailed("a"))
        assertEquals(SceneExportStore.Failure.TOO_LARGE, store.failureReason("a"))
    }

    @Test
    fun `ein abgebrochener Auftrag nimmt keine weiteren Chunks mehr an`() {
        // Die Umbau-Zusicherung: Die Grenzpruefung sitzt jetzt unter den
        // Locks. Ein Auftrag, der einmal abgebrochen ist, darf weder
        // weiterwachsen noch seinen Grund aendern.
        val store = store(totalLimit = 0, jobLimit = 40)
        store.begin("a", "threejs", 0, maxParallel = 4)
        store.append("a", ByteArray(30))
        store.append("a", ByteArray(30))   // 60 > 40 → Abbruch
        assertEquals(SceneExportStore.Failure.TOO_LARGE, store.failureReason("a"))

        assertTrue(store.append("a", ByteArray(5)))
        assertEquals(
            "Der Grund darf sich nicht nachtraeglich aendern",
            SceneExportStore.Failure.TOO_LARGE,
            store.failureReason("a")
        )
        assertEquals("Nach dem Abbruch darf nichts mehr wachsen", 30L, store.totalWrittenBytes())
    }
}
