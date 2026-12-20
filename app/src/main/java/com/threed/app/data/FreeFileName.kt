package com.threed.app.data

import java.io.File

/**
 * Erster freier Dateiname der Form `rumpf.glb`, `rumpf (1).glb`, `rumpf (2).glb` …
 *
 * Der Befund (Kapitel 149): Der Export in den öffentlichen Download-Ordner
 * hatte zwei Wege mit zwei verschiedenen Ergebnissen, wenn der Name schon
 * belegt war:
 *
 *  - **Android 10+** (`MediaStore`): Android hängt selbst eine Nummer an,
 *    der frühere Export bleibt liegen.
 *  - **Android 8/9** (`exportLegacy`): `copyTo(target, overwrite = true)`
 *    **ersetzte** die vorhandene Datei — still, ohne Hinweis.
 *
 * Dieselbe Handlung, zwei Android-Versionen, einmal Datenverlust und einmal
 * eine zweite Datei. Diese Datei ist die eine Regel für beide Wege.
 *
 * Bewusst ohne Android-Abhängigkeit: `File.exists()` genügt, und so lässt
 * sich die Regel ohne Gerät prüfen.
 */
object FreeFileName {

    /**
     * Erster freier Name in [dir].
     *
     * @param displayName gewünschter Name, etwa `"chair.glb"`
     * @return Datei, deren Name noch nicht belegt ist
     */
    fun inDir(dir: File, displayName: String): File {
        var n = 0
        while (true) {
            val candidate = File(dir, numbered(displayName, n))
            if (!candidate.exists()) return candidate
            n++
        }
    }

    /**
     * Atomically reserves a free name with `createNewFile()`.
     *
     * `inDir()` is a read-only suggestion. A writer that checks `exists()`
     * and opens later has a race: two concurrent legacy exports can both
     * choose the same path and overwrite one another. Reservation makes the
     * name unavailable before the caller starts copying bytes.
     */
    fun reserveInDir(dir: File, displayName: String): File {
        var n = 0
        while (true) {
            val candidate = File(dir, numbered(displayName, n))
            if (candidate.createNewFile()) return candidate
            n++
        }
    }

    private fun numbered(displayName: String, n: Int): String {
        if (n == 0) return displayName
        val point = displayName.lastIndexOf('.')
        // Kein Punkt oder fuehrender Punkt: kein sinnvolles Rumpf/Endung-Paar.
        // ".hidden" bleibt damit ein Name ohne Endung.
        val hasExtension = point > 0 && point < displayName.length - 1
        val body = if (hasExtension) displayName.substring(0, point) else displayName
        val extension = if (hasExtension) displayName.substring(point) else ""
        return "$body ($n)$extension"
    }

    /**
     * Der nächste freie Name, ohne das Dateisystem zu fragen.
     *
     * Für Tests und für Aufrufer, die die Belegung schon kennen: [belegt]
     * sagt, ob ein Name vergeben ist.
     */
    fun next(displayName: String, belegt: (String) -> Boolean): String {
        var n = 0
        var name = numbered(displayName, n)
        while (belegt(name)) {
            n++
            name = numbered(displayName, n)
        }
        return name
    }
}
