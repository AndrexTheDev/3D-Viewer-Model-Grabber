package com.threed.app.data

import java.io.InputStream
import java.io.OutputStream

/**
 * Das Größenlimit beim Streamen — mit einem Grund, der nicht verloren geht.
 *
 * Der Befund: Wird die eingestellte Höchstgröße **während** der Übertragung
 * überschritten (der Server nennt keine Länge, was bei signierten URLs und
 * CDNs der Normalfall ist), brach [ModelFileStore.saveModelStream] mit einer
 * `IllegalStateException` ab. Die landete in der Oberfläche bei „die Ursache
 * ist unklar" — obwohl die App genau wusste, was passiert war: Der Nutzer
 * hatte selbst ein Limit gesetzt und bekam es nie zu sehen.
 *
 * Eigene Ausnahme, eigener Grund: Sie wird jetzt bis in die Meldung
 * durchgereicht.
 */
class SizeLimitExceeded(
    /** Das Limit, an dem abgebrochen wurde (in Bytes). */
    val maxBytes: Long
) : Exception("Modell ist groesser als das Limit von ${maxBytes / (1024 * 1024)} MB") {

    /** Dasselbe Limit in MB — so steht es auch in den Einstellungen. */
    val maxMegabytes: Long
        get() = maxBytes / (1024 * 1024)
}

/**
 * Kopiert einen Stream und bricht ab, sobald [maxBytes] überschritten wird.
 *
 * Bewusst ohne Android: Die Schleife ist die Stelle mit der Grenzprüfung, und
 * genau dort sass der Fehler. Hier ist sie mit einem `ByteArrayInputStream`
 * prüfbar, ohne Gerät und ohne Dateisystem.
 *
 * `maxBytes <= 0` bedeutet unbegrenzt.
 */
object StreamCopy {

    /** Standardgröße des Puffers — dieselbe wie im Dateischreiber. */
    const val BUFFER_SIZE = 64 * 1024

    /**
     * Überträgt [input] nach [out] und liefert die Anzahl der Bytes.
     *
     * @throws SizeLimitExceeded sobald mehr als [maxBytes] gelesen wurden.
     *   Der Aufrufer ist dafür zuständig, eine angebrochene Datei zu löschen.
     */
    fun copy(
        input: InputStream,
        out: OutputStream,
        maxBytes: Long = 0L,
        bufferSize: Int = BUFFER_SIZE
    ): Long {
        require(bufferSize > 0) { "Puffergroesse muss positiv sein" }
        val buffer = ByteArray(bufferSize)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (maxBytes > 0 && total > maxBytes) {
                throw SizeLimitExceeded(maxBytes)
            }
            out.write(buffer, 0, read)
        }
        return total
    }
}
