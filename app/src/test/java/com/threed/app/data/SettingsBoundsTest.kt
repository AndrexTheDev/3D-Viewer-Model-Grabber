package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Grenzen der Download-Einstellungen.
 *
 * Beide Slider zeigen "unbegrenzt" an, wenn der Wert 0 ist — beim Zeitlimit
 * hiess das aber etwas anderes: `ModelRepository.download` rechnet
 * `timeoutSeconds.coerceAtLeast(10)`. Ein gespeicherter Wert von 0 ergab
 * also ein Zeitlimit von 10 Sekunden, waehrend die Oberflaeche "unbegrenzt"
 * versprach. Wer den Slider ganz nach links zog, machte Downloads damit
 * *langsamer* statt grenzenlos.
 */
class SettingsBoundsTest {

    @Test
    fun `zero timeout means unlimited`() {
        assertEquals(0, ExtractionSettings.normalizedTimeout(0))
        assertEquals(0, ExtractionSettings.normalizedTimeout(-5))
    }

    @Test
    fun `tiny timeouts are lifted to the real minimum`() {
        // 1..9 waeren im Download 10 Sekunden — die Anzeige wuerde luegen.
        assertEquals(10, ExtractionSettings.normalizedTimeout(1))
        assertEquals(10, ExtractionSettings.normalizedTimeout(9))
        assertEquals(10, ExtractionSettings.normalizedTimeout(10))
    }

    @Test
    fun `large timeouts are capped`() {
        assertEquals(600, ExtractionSettings.normalizedTimeout(601))
        assertEquals(600, ExtractionSettings.normalizedTimeout(Int.MAX_VALUE))
    }

    @Test
    fun `sensible timeouts pass through unchanged`() {
        assertEquals(120, ExtractionSettings.normalizedTimeout(120))
        assertEquals(599, ExtractionSettings.normalizedTimeout(599))
    }

    @Test
    fun `negative size limit means unlimited, not always-full`() {
        // maxBytes = mb * 1024 * 1024 waere negativ. Dann schluege
        // "deklarierte Groesse > maxBytes" fuer jedes Modell zu.
        assertEquals(0, ExtractionSettings.normalizedMaxSize(-1))
        assertEquals(0, ExtractionSettings.normalizedMaxSize(Int.MIN_VALUE))
    }

    @Test
    fun `size limit is capped at a value the device can hold`() {
        assertEquals(2048, ExtractionSettings.normalizedMaxSize(999_999))
    }

    @Test
    fun `size limit passes through in range`() {
        assertEquals(0, ExtractionSettings.normalizedMaxSize(0))
        assertEquals(50, ExtractionSettings.normalizedMaxSize(50))
        assertEquals(500, ExtractionSettings.normalizedMaxSize(500))
    }
}
