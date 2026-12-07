package com.threed.app.ui.browser

import com.threed.app.data.ModelRepository

/**
 * Uebersetzt einen fehlgeschlagenen Speichervorgang in Klartext.
 *
 * Der Befund: Das Speichern mehrerer erkannter Modelle („Alle speichern")
 * zaehlte Fehlschlaege nur (`1 fehlgeschlagen`) und warf die Ursache weg
 * (`catch (_: Exception) { failed++ }`). Der Nutzer erfuhr nie, ob das Modell
 * zu gross war, eine Anmeldung fehlte, die Seite eine Fehlerseite lieferte
 * oder eine `.gltf` ihre Begleitdateien nicht bekam.
 *
 * Diese Stelle ist absichtlich reine Logik ohne Android: Sie ordnet einer
 * Ausnahme eine Meldung zu und ist damit ohne Geraet pruefbar.
 */
object SaveFailure {

    /** Gruende, die eine eigene Meldung verdienen. */
    enum class Cause {
        /** Server antwortete mit einem Fehlerstatus. */
        HTTP_STATUS,

        /** Datei ist groesser als das eingestellte Limit. */
        TOO_LARGE,

        /** Antwort war kein 3D-Modell (Fehlerseite, Skript, …). */
        NOT_A_MODEL,

        /** Netzwerkfehler, Timeout, abgebrochene Verbindung. */
        NETWORK,

        /** Eine .gltf braucht Dateien, die nicht erreichbar sind. */
        MISSING_SIBLINGS,

        /** Umpacken der .gltf zu GLB fehlgeschlagen. */
        REPACK_FAILED,

        /** Alles andere — unbekannte Ursache. */
        UNKNOWN
    }

    data class Result(
        val cause: Cause,
        /** Zusaetzliche Angaben (Dateinamen, Statuscode) — kann leer sein. */
        val detail: String = ""
    )

    /**
     * Ordnet eine Ausnahme ein.
     *
     * Bewusst nur [ModelRepository.DownloadException] mit ihren Gruenden:
     * Alles andere ist fuer den Nutzer nicht unterscheidbar und landet in
     * [Cause.UNKNOWN] mit dem Originaltext.
     */
    fun classify(error: Throwable): Result = when (error) {
        is ModelRepository.DownloadException -> when (error.reason) {
            ModelRepository.DownloadException.Reason.HTTP_STATUS ->
                Result(Cause.HTTP_STATUS, error.message.orEmpty())

            ModelRepository.DownloadException.Reason.TOO_LARGE ->
                Result(Cause.TOO_LARGE, error.message.orEmpty())

            ModelRepository.DownloadException.Reason.NOT_A_MODEL ->
                Result(Cause.NOT_A_MODEL, error.message.orEmpty())

            ModelRepository.DownloadException.Reason.NETWORK ->
                Result(Cause.NETWORK, error.message.orEmpty())

            ModelRepository.DownloadException.Reason.MISSING_SIBLINGS ->
                Result(Cause.MISSING_SIBLINGS, error.detail.joinToString(", "))

            ModelRepository.DownloadException.Reason.REPACK_FAILED ->
                Result(Cause.REPACK_FAILED, error.message.orEmpty())
        }

        // Diese beiden werden vom Aufrufer als eigener Text behandelt; hier
        // nur fuer den Fall, dass sie doch einmal durchrutschen.
        is java.net.UnknownHostException,
        is java.net.SocketTimeoutException,
        is java.net.ConnectException ->
            Result(Cause.NETWORK, error.message.orEmpty())

        else -> Result(Cause.UNKNOWN, error.message.orEmpty())
    }

    /**
     * Zaehlt Fehlschluesse nach Ursache.
     *
     * Der Sinn: Bei „5 fehlgeschlagen" ist die haeufigste Ursache die
     * eigentliche Auskunft. Fuenf verschiedene Gruende als Liste zeigen
     * waere eine Wand aus Text; der haeufigste nennt das Problem.
     */
    class Tally {
        private val counts = LinkedHashMap<Cause, Int>()

        fun add(cause: Cause) {
            counts[cause] = (counts[cause] ?: 0) + 1
        }

        val total: Int get() = counts.values.sum()

        val isEmpty: Boolean get() = counts.isEmpty()

        /** Haeufigste Ursache; bei Gleichstand die zuerst aufgetretene. */
        val dominant: Cause?
            get() = counts.entries
                .maxByOrNull { it.value }
                ?.key

        /** Anzahl je Ursache (fuer Tests und die Zusammenfassung). */
        fun countOf(cause: Cause): Int = counts[cause] ?: 0

        fun causes(): Set<Cause> = counts.keys
    }
}
