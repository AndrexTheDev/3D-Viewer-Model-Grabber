package com.threed.app.data

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordInsertGateTest {

    @Test
    fun `simultaneous equivalent URL check and insert are serialized`() {
        val gate = RecordInsertGate()
        val records = mutableSetOf<String>()
        val inserted = AtomicInteger()
        val firstInside = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        val secondInside = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val first = pool.submit {
                runBlocking {
                    gate.withLock {
                        val key = UrlKey.of("https://cdn.test/model.glb?v=1")
                        firstInside.countDown()
                        assertTrue("Test must release the first check", releaseFirst.await(5, TimeUnit.SECONDS))
                        if (records.add(key)) inserted.incrementAndGet()
                    }
                }
            }
            assertTrue("First request should hold the gate", firstInside.await(5, TimeUnit.SECONDS))

            val second = pool.submit {
                secondStarted.countDown()
                runBlocking {
                    gate.withLock {
                        secondInside.countDown()
                        if (records.add(UrlKey.of("https://cdn.test/model.glb?v=2"))) {
                            inserted.incrementAndGet()
                        }
                    }
                }
            }

            assertTrue("Second request should reach the gate", secondStarted.await(5, TimeUnit.SECONDS))
            assertFalse(
                "The second URL check must wait until the first check+insert finishes",
                secondInside.await(250, TimeUnit.MILLISECONDS)
            )
            releaseFirst.countDown()
            first.get(5, TimeUnit.SECONDS)
            second.get(5, TimeUnit.SECONDS)
            assertEquals("Cache-busted URLs must share one inserted record", 1, inserted.get())
            runBlocking {
                gate.withLock {
                    if (records.add(UrlKey.of("https://cdn.test/other.glb"))) inserted.incrementAndGet()
                }
            }
            assertEquals("A genuinely different model must still be inserted", 2, inserted.get())
        } finally {
            releaseFirst.countDown()
            pool.shutdownNow()
        }
    }

    @Test
    fun `repository keeps lookup and DAO insert in the same gate`() {
        val source = listOf(
            File("src/main/java/com/threed/app/data/ModelRepository.kt"),
            File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        ).first { it.isFile }.readText()
        val start = source.indexOf("return recordInsertGate.withLock {")
        val lookup = source.indexOf("val existing = findExisting(sourceUrl)", start)
        val insert = source.indexOf("val id = dao.insert(entity)", start)
        val functionEnd = source.indexOf("private data class InsertRecordOutcome", start)

        assertTrue("Record gate must wrap the duplicate lookup", start >= 0 && lookup > start)
        assertTrue("Record gate must wrap Room insertion", insert > lookup)
        assertTrue("Both operations must remain within insertRecord", functionEnd > insert)
        val section = source.substring(start, functionEnd)
        assertTrue("The duplicate return must be marked as not new", section.contains("wasNew = false"))
        assertTrue("The actual insert must be marked as new", section.contains("wasNew = true"))
        assertTrue("Download result must preserve duplicate status", source.contains("SaveOutcome(saved.model, saved.wasNew)"))
        assertTrue("Repacked glTF result must preserve duplicate status", source.contains("wasNew = saved.wasNew"))
    }
}
