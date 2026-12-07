package com.threed.app.ui.browser

import com.threed.app.data.ModelRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Fehlschlag beim Speichern: Ursache statt Zaehler.
 *
 * Der Befund: „Alle speichern" zaehlte Fehlschlaege nur und warf die Ausnahme
 * weg. Der Nutzer erfuhr nie, ob das Modell zu gross war, eine Anmeldung
 * fehlte oder eine glTF ihre Begleitdateien nicht bekam — obwohl die App die
 * Ursache kannte.
 */
class SaveFailureTest {

    private fun download(
        reason: ModelRepository.DownloadException.Reason,
        message: String = "Meldung",
        detail: List<String> = emptyList()
    ) = ModelRepository.DownloadException(reason, message, detail)

    @Test
    fun `http status is its own cause`() {
        val r = SaveFailure.classify(download(ModelRepository.DownloadException.Reason.HTTP_STATUS))
        assertEquals(SaveFailure.Cause.HTTP_STATUS, r.cause)
    }

    @Test
    fun `too large is its own cause`() {
        val r = SaveFailure.classify(download(ModelRepository.DownloadException.Reason.TOO_LARGE))
        assertEquals(SaveFailure.Cause.TOO_LARGE, r.cause)
    }

    @Test
    fun `not a model is its own cause`() {
        val r = SaveFailure.classify(download(ModelRepository.DownloadException.Reason.NOT_A_MODEL))
        assertEquals(SaveFailure.Cause.NOT_A_MODEL, r.cause)
    }

    @Test
    fun `missing siblings keep the file names`() {
        // Der Nutzer braucht die Namen, sonst kann er nichts tun.
        val r = SaveFailure.classify(
            download(
                ModelRepository.DownloadException.Reason.MISSING_SIBLINGS,
                detail = listOf("scene.bin", "tex/base.png")
            )
        )
        assertEquals(SaveFailure.Cause.MISSING_SIBLINGS, r.cause)
        assertEquals("scene.bin, tex/base.png", r.detail)
    }

    @Test
    fun `repack failure is distinguished from unknown`() {
        val r = SaveFailure.classify(download(ModelRepository.DownloadException.Reason.REPACK_FAILED))
        assertEquals(SaveFailure.Cause.REPACK_FAILED, r.cause)
    }

    @Test
    fun `network exceptions are recognised without the app wrapper`() {
        assertEquals(
            SaveFailure.Cause.NETWORK,
            SaveFailure.classify(UnknownHostException("kein DNS")).cause
        )
        assertEquals(
            SaveFailure.Cause.NETWORK,
            SaveFailure.classify(SocketTimeoutException("zu langsam")).cause
        )
    }

    @Test
    fun `anything else is unknown but keeps the text`() {
        val r = SaveFailure.classify(IllegalStateException("kaputt"))
        assertEquals(SaveFailure.Cause.UNKNOWN, r.cause)
        assertEquals("kaputt", r.detail)
    }

    // --- Zaehlung -------------------------------------------------------

    @Test
    fun `empty tally has no dominant cause`() {
        val tally = SaveFailure.Tally()
        assertTrue(tally.isEmpty)
        assertEquals(0, tally.total)
        assertNull(tally.dominant)
    }

    @Test
    fun `tally counts per cause`() {
        val tally = SaveFailure.Tally()
        tally.add(SaveFailure.Cause.TOO_LARGE)
        tally.add(SaveFailure.Cause.TOO_LARGE)
        tally.add(SaveFailure.Cause.NETWORK)

        assertEquals(3, tally.total)
        assertEquals(2, tally.countOf(SaveFailure.Cause.TOO_LARGE))
        assertEquals(1, tally.countOf(SaveFailure.Cause.NETWORK))
        assertEquals(0, tally.countOf(SaveFailure.Cause.REPACK_FAILED))
    }

    @Test
    fun `dominant cause is the most frequent`() {
        val tally = SaveFailure.Tally()
        tally.add(SaveFailure.Cause.NETWORK)
        tally.add(SaveFailure.Cause.TOO_LARGE)
        tally.add(SaveFailure.Cause.TOO_LARGE)
        assertEquals(SaveFailure.Cause.TOO_LARGE, tally.dominant)
    }

    @Test
    fun `tie keeps the first cause that appeared`() {
        // Bei Gleichstand ist „zuerst aufgetreten" die ehrlichere Auskunft
        // als eine willkuerliche Auswahl.
        val tally = SaveFailure.Tally()
        tally.add(SaveFailure.Cause.HTTP_STATUS)
        tally.add(SaveFailure.Cause.NETWORK)
        assertEquals(SaveFailure.Cause.HTTP_STATUS, tally.dominant)
    }

    @Test
    fun `five different causes name one, not five`() {
        // Der eigentliche Zweck: Bei "5 fehlgeschlagen" ist die haeufigste
        // Ursache die Auskunft — eine Liste aller fuenf waere eine Wand.
        val tally = SaveFailure.Tally()
        listOf(
            SaveFailure.Cause.HTTP_STATUS,
            SaveFailure.Cause.NETWORK,
            SaveFailure.Cause.TOO_LARGE,
            SaveFailure.Cause.TOO_LARGE,
            SaveFailure.Cause.UNKNOWN
        ).forEach { tally.add(it) }

        assertEquals(5, tally.total)
        assertEquals(SaveFailure.Cause.TOO_LARGE, tally.dominant)
        assertEquals(4, tally.causes().size)
    }
}
