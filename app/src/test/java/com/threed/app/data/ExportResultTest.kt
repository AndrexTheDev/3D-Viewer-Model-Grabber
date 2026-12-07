package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Export gab frueher `null` zurueck — fuer jeden Fehler denselben Wert.
 * Die Oberflaeche antwortete mit einem einzigen Satz ueber den freien
 * Speicherplatz, auch wenn die Datei fehlte oder (auf Android 8/9) die
 * Berechtigung nie angefragt worden war. Diese Tests halten fest, dass die
 * Faelle unterscheidbar bleiben.
 */
class ExportResultTest {

    @Test
    fun `full storage is recognised`() {
        assertEquals(
            ExportResult.NoSpace,
            ExportResult.classify("java.io.IOException: ENOSPC (No space left on device)")
        )
        assertEquals(ExportResult.NoSpace, ExportResult.classify("No space left on device"))
        assertEquals(ExportResult.NoSpace, ExportResult.classify("Disk full"))
    }

    @Test
    fun `missing permission is recognised`() {
        assertEquals(
            ExportResult.PermissionNeeded,
            ExportResult.classify("java.io.FileNotFoundException: /storage/emulated/0/Download: EACCES (Permission denied)")
        )
        assertEquals(
            ExportResult.PermissionNeeded,
            ExportResult.classify("open failed: EPERM")
        )
    }

    @Test
    fun `anything else is a rejection with the original text`() {
        val result = ExportResult.classify("IllegalStateException: MediaStore leer")
        assertTrue(result is ExportResult.Rejected)
        assertEquals(
            "IllegalStateException: MediaStore leer",
            (result as ExportResult.Rejected).detail
        )
    }

    @Test
    fun `a rejection without text still has a reason`() {
        // "unbekannt" ist keine gute Meldung, aber besser als eine leere:
        // Eine leere Zeile sieht aus wie ein Programmierfehler.
        val result = ExportResult.classify(null)
        assertTrue(result is ExportResult.Rejected)
        assertTrue((result as ExportResult.Rejected).detail.isNotBlank())
    }

    @Test
    fun `classification is case insensitive`() {
        assertEquals(ExportResult.NoSpace, ExportResult.classify("no SPACE left"))
        assertEquals(ExportResult.PermissionNeeded, ExportResult.classify("eacces"))
    }

    @Test
    fun `success is a separate case, not a null uri`() {
        // Gegenprobe: Der Erfolgsfall ist ein eigener Typ. Waere er weiter
        // `Uri?`, wuerde `null` sowohl Erfolg-als-auch-Fehler bedeuten —
        // und genau daran ist die alte Oberflaeche gescheitert.
        val done: ExportResult = ExportResult.Done("content://media/external/downloads/1")
        assertFalse(done is ExportResult.Rejected)
        assertFalse(done is ExportResult.NoSpace)
        assertFalse(done is ExportResult.PermissionNeeded)
        assertFalse(done is ExportResult.SourceMissing)
        assertEquals("content://media/external/downloads/1", (done as ExportResult.Done).uri)
    }
}
