package com.threed.app.extraction

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kapitel 167: Bridge-Callbacks liefen asynchron und lasen currentPageUrl
 * erst spaeter. Eine Navigation dazwischen schrieb Seite A's Modell unter
 * Seite B als Quelle.
 */
class BridgePageAttributionTest {

    private fun source(path: String): String {
        val file = listOf(File("src/main/java/$path"), File("app/src/main/java/$path"))
            .first { it.isFile }
        return file.readText()
    }

    private fun body(text: String, signature: String): String {
        val start = text.indexOf(signature)
        assertTrue("Callback nicht gefunden: $signature", start >= 0)
        val open = text.indexOf('{', start)
        assertTrue("Callback-Rumpf nicht gefunden: $signature", open > start)
        var depth = 0
        var end = open
        while (end < text.length) {
            when (text[end]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) break
                }
            }
            end++
        }
        assertTrue("Callback-Rumpf nicht geschlossen: $signature", depth == 0)
        return text.substring(open, end + 1)
    }

    private fun assertSnapshotBeforeLaunch(block: String, usage: String) {
        val snapshot = block.indexOf("val sourcePage = currentPageUrl")
        val launch = block.indexOf("scope.launch(Dispatchers.IO)")
        assertTrue("Seiten-URL muss am Callback-Eingang gesichert werden", snapshot >= 0 && snapshot < launch)
        assertTrue("Die Coroutine muss den Snapshot verwenden: $usage", block.contains(usage))
        assertTrue(
            "Die Coroutine darf den spaeteren Seitenzustand nicht erneut lesen",
            !block.substring(launch).contains("currentPageUrl")
        )
    }

    @Test
    fun `sofortige Callback-Pfade verwenden die Eingangsseite`() {
        val text = source("com/threed/app/extraction/JsBridge.kt")
        assertSnapshotBeforeLaunch(
            body(text, "fun onModelData("),
            "sourcePage = sourcePage"
        )
        assertSnapshotBeforeLaunch(
            body(text, "private fun onSceneExported(base64"),
            "pageUrl = sourcePage"
        )
        val geometry = body(text, "fun onGeometryPayload(")
        assertSnapshotBeforeLaunch(geometry, "sourcePage = sourcePage")
        assertTrue(
            "Geometrie-Builder muss denselben Snapshot verwenden",
            geometry.contains("fromHookPayloadDetailed(payloadJson, sourcePage)")
        )
    }

    @Test
    fun `Chunk-Auftrag traegt seine Quellseite bis finish`() {
        val bridge = source("com/threed/app/extraction/JsBridge.kt")
        val begin = body(bridge, "fun beginSceneExport(")
        val snapshot = begin.indexOf("val sourcePage = currentPageUrl")
        val storeBegin = begin.indexOf("exportStore.begin(")
        assertTrue("Chunk-Job muss die Startseite vor dem begin-Aufruf sichern", snapshot >= 0 && snapshot < storeBegin)
        assertTrue("Chunk-Job muss den Snapshot speichern", begin.contains("sourcePage = sourcePage"))

        val finish = body(bridge, "fun finishSceneExport(")
        assertTrue("finish muss die Quellseite des Jobs verwenden", finish.contains("job.sourcePage"))
        assertTrue("finish darf nicht die inzwischen aktuelle Seite lesen", !finish.contains("currentPageUrl"))

        val store = source("com/threed/app/extraction/SceneExportStore.kt")
        assertTrue("Job muss die Quellseite unveraendert speichern", store.contains("val sourcePage: String"))
        assertTrue("begin muss den Snapshot im Job ablegen", store.contains("Job(jobId, engine, expectedBytes, file, sourcePage, clock)"))
    }

    @Test
    fun `die WebView-Seiten-URL ist zwischen UI und Bridge sichtbar`() {
        val text = source("com/threed/app/extraction/JsBridge.kt")
        val start = text.indexOf("var currentPageUrl: String")
        assertTrue("currentPageUrl nicht gefunden", start >= 0)
        val prefix = text.substring(maxOf(0, start - 40), start)
        assertTrue("currentPageUrl muss ueber Threadgrenzen sichtbar sein", prefix.contains("@Volatile"))
    }
}
