package com.threed.app.extraction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Grenze fuer HTML im Injektionspfad.
 *
 * Ohne Grenze landete eine Seite mit eingebetteten Daten-URIs komplett im
 * Speicher — dreimal (Bytes, String, injiziertes Ergebnis).
 */
class HtmlLimitTest {

    @Test
    fun `normal page passes`() {
        assertFalse(HtmlLimit.exceedsDeclared(500 * 1024))
    }

    @Test
    fun `page exactly at the limit passes`() {
        assertFalse(HtmlLimit.exceedsDeclared(HtmlLimit.MAX_BYTES))
    }

    @Test
    fun `page over the limit is rejected`() {
        assertTrue(HtmlLimit.exceedsDeclared(HtmlLimit.MAX_BYTES + 1))
    }

    @Test
    fun `unknown length is not rejected upfront`() {
        // -1 = chunked transfer. Vorab ablehnen waere falsch, die Laenge
        // ist schlicht nicht bekannt; die Leseschleife prueft dann.
        assertFalse(HtmlLimit.exceedsDeclared(-1))
    }

    @Test
    fun `empty page passes`() {
        assertFalse(HtmlLimit.exceedsDeclared(0))
    }

    @Test
    fun `reading over the limit is detected`() {
        assertTrue(HtmlLimit.overflows(HtmlLimit.MAX_BYTES + 1))
        assertFalse(HtmlLimit.overflows(HtmlLimit.MAX_BYTES))
    }

    @Test
    fun `limit is large enough for real pages`() {
        // 8 MB: eine normale Seite ist weit darunter, eine Datenschleuder
        // weit darueber. Sanity-Check gegen versehentliches Verkleinern.
        assertTrue(HtmlLimit.MAX_BYTES >= 1024 * 1024)
    }
}
