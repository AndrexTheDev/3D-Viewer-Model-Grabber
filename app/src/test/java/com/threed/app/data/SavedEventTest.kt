package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Speicher-Ereignis: Zaehler und Modell-ID reisen zusammen.
 *
 * Der Befund (Kapitel 151): `BrowserScreen` beobachtete `bridge.savedCount`
 * und las im selben Effekt `repository.lastSavedModelId`. Zwei getrennte
 * Zustaende, die zusammengehoeren mussten, aber nicht gekoppelt waren.
 *
 * Zwei Folgen, beide am Code gemessen:
 *
 *  1. `downloadIfNew` („Alle speichern") speicherte Modelle, erhoehte den
 *     Zaehler aber nie. Der beobachtende Effekt lief nie — diese Modelle
 *     bekamen **kein Vorschaubild**, ohne dass es irgendwo stand.
 *  2. Wer den Zaehler erhoehte, las die ID erst beim Ausfuehren des Effekts.
 *     Hatte inzwischen ein anderer Pfad gespeichert, beschrieb der Screenshot
 *     das falsche Modell.
 *
 * Kapitel 164: Ein Zaehler plus letzte ID reicht bei `StateFlow` nicht fuer
 * mehrere schnelle Ereignisse — Zwischenstaende koennen zusammengefasst
 * werden. `pending` bewahrt jedes Paar bis zur UI-Quittierung.
 *
 * Der Test prueft `ModelRepository.SavedEvent` — reine Daten, kein Geraet.
 */
class SavedEventTest {

    @Test
    fun `der Anfangszustand hat Zaehler null und keine ID`() {
        val start = ModelRepository.SavedEvent()
        assertEquals(0L, start.count)
        assertNull(start.modelId)
        assertTrue(start.pending.isEmpty())
    }

    @Test
    fun `jedes Ereignis traegt seine eigene ID`() {
        // Zaehler, letzte ID und wartende Ereignisse werden gemeinsam
        // fortgeschrieben; kein Zwischenstand kann die fruehere ID ersetzen.
        var e = ModelRepository.SavedEvent()
        val ids = listOf(7L, 12L, 3L)
        for (id in ids) {
            e = e.append(id)
            assertEquals("Zaehler nach $id", ids.indexOf(id) + 1L, e.count)
            assertEquals("letzte ID", id, e.modelId)
        }
        assertEquals(ids, e.pending.map { it.modelId })
        assertEquals(listOf(1L, 2L, 3L), e.pending.map { it.count })
    }

    @Test
    fun `zusammengefasste StateFlow-Staende behalten alle IDs`() {
        // Ein langsamer Collector kann direkt vom Anfang beim dritten Stand
        // aufwachen. Die letzte StateFlow-Version muss dann trotzdem alle
        // unquittierten Ereignisse enthalten, nicht nur die letzte ID.
        val latest = listOf(7L, 12L, 3L).fold(ModelRepository.SavedEvent()) { state, id ->
            state.append(id)
        }
        assertEquals(3L, latest.count)
        assertEquals(listOf(7L, 12L, 3L), latest.pending.map { it.modelId })
    }

    @Test
    fun `Quittierung entfernt nur bereits verarbeitete Ereignisse`() {
        val state = listOf(7L, 12L, 3L).fold(ModelRepository.SavedEvent()) { current, id ->
            current.append(id)
        }
        val afterFirst = state.acknowledge(1)
        assertEquals(listOf(12L, 3L), afterFirst.pending.map { it.modelId })
        assertEquals(3L, afterFirst.count)
        assertEquals(3L, afterFirst.modelId)
    }

    @Test
    fun `Quittierung verliert kein parallel angehaengtes Ereignis`() {
        val before = ModelRepository.SavedEvent().append(7).append(12)
        val concurrent = before.append(3).acknowledge(1)
        assertEquals(listOf(12L, 3L), concurrent.pending.map { it.modelId })
    }

    @Test
    fun `dieselbe ID zweimal ist ein neues Ereignis`() {
        // Ein erneuter Export desselben Modells ist ein neues Ereignis und
        // bekommt ein neues Bild — die Nummer unterscheidet Ereignisse,
        // nicht Modelle.
        val e = ModelRepository.SavedEvent().append(42).append(42)
        assertEquals(2L, e.count)
        assertEquals(42L, e.modelId)
        assertEquals(listOf(1L, 2L), e.pending.map { it.count })
    }

    @Test
    fun `es gibt keine Moeglichkeit, nur den Zaehler zu erhoehen`() {
        // Der Waechter gegen den Rueckfall: Die ID hat keinen Vorgabewert,
        // der das Setzen erlaubt. Ein `SavedEvent(count = 1)` ohne ID
        // kompiliert — deshalb prueft der Test die Quelle darauf, dass
        // reportSaved beides setzt.
        val quelle = java.io.File("src/main/java/com/threed/app/data/ModelRepository.kt")
        val alternativ = java.io.File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        val datei = if (quelle.isFile) quelle else alternativ
        assertTrue("ModelRepository nicht gefunden", datei.isFile)
        val text = datei.readText()

        val start = text.indexOf("fun reportSaved")
        assertTrue("reportSaved nicht gefunden", start >= 0)
        val klammerAuf = text.indexOf('{', start)
        var tiefe = 0
        var ende = klammerAuf
        while (ende < text.length) {
            when (text[ende]) {
                '{' -> tiefe++
                '}' -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            ende++
        }
        val rumpf = text.substring(klammerAuf, ende)
        assertTrue(
            "reportSaved muss lastSavedModelId setzen, steht aber: $rumpf",
            rumpf.contains("lastSavedModelId = id")
        )
        assertTrue(
            "reportSaved muss den Zaehler, die ID und die Queue gemeinsam setzen",
            rumpf.contains("it.append(id)")
        )
    }

    @Test
    fun `beide Speicherpfade melden ein Ereignis`() {
        // Der eigentliche Befund: Der Pfad „Alle speichern" meldete nie.
        // Beide Stellen, an denen ein Modell in der Bibliothek landet,
        // muessen `reportSaved` rufen.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/data/ModelRepository.kt"),
            java.io.File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        val meldungen = Regex("\\breportSaved\\(").findAll(text).count()
        // Definition + zwei Aufrufe (existing-Zweig, neuer Eintrag).
        assertEquals("reportSaved: eine Definition und zwei Aufrufe erwartet", 3, meldungen)

        // Und die Zuweisung darf nur noch an EINER Stelle stehen: im Rumpf
        // von reportSaved. Vorher stand sie zweimal verstreut — an jeder
        // Speicherstelle einzeln, und die eine Stelle vergass den Zaehler.
        val alle = Regex("^\\s*lastSavedModelId = \\S+\\s*$", RegexOption.MULTILINE)
            .findAll(text).toList()
        assertEquals(
            "lastSavedModelId darf nur in reportSaved gesetzt werden, gefunden: " +
                alle.joinToString { it.value.trim() },
            1, alle.size
        )
    }

    @Test
    fun `die Oberflaeche liest das Paar aus einer Quelle`() {
        // Der zweite Teil des Befunds: `captureThumbnail` las die ID selbst.
        // Jetzt muss sie als Parameter ankommen.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/browser/BrowserScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()

        val start = text.indexOf("private fun captureThumbnail")
        assertTrue("captureThumbnail nicht gefunden", start >= 0)
        val kopf = text.substring(start, minOf(text.length, start + 900))
        // Nur bis zur schliessenden runden Klammer: geschweifte Klammern im
        // String-Literal wuerde der Bilanz-Lexer mitzaehlen.
        val parameterTeil = kopf.substringBefore(")")

        assertTrue(
            "captureThumbnail muss die Modell-ID als Parameter nehmen",
            parameterTeil.contains("modelId: Long?")
        )
        assertTrue(
            "Die UI muss jedes gespeicherte Ereignis sammeln",
            text.contains("container.repository.saved.collect")
        )
        assertTrue(
            "Die UI muss jede wartende ID einzeln abarbeiten",
            text.contains("event.pending.forEach") && text.contains("saved.modelId")
        )
        assertTrue(
            "Die UI muss verarbeitete Ereignisse quittieren",
            text.contains("acknowledgeSaved(saved.count)")
        )
        assertTrue(
            "Die UI muss sammeln statt einen conflated Zwischenstand zu lesen",
            text.contains("container.repository.saved.collect")
        )
    }
}
