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
        val punkt = displayName.lastIndexOf('.')
        // Kein Punkt oder fuehrender Punkt: kein sinnvolles Rumpf/Endung-Paar.
        // ".hidden" bleibt damit ein Name ohne Endung, statt zu " (1).hidden"
        // zu werden.
        val hasExtension = punkt > 0 && punkt < displayName.length - 1
        val body = if (hasExtension) displayName.substring(0, punkt) else displayName
        val extension = if (hasExtension) displayName.substring(punkt) else ""

        var kandidat = File(dir, displayName)
        var n = 0
        while (kandidat.exists()) {
            n++
            kandidat = File(dir, "$body ($n)$extension")
        }
        return kandidat
    }

    /**
     * Der nächste freie Name, ohne das Dateisystem zu fragen.
     *
     * Für Tests und für Aufrufer, die die Belegung schon kennen: [belegt]
     * sagt, ob ein Name vergeben ist.
     */
    fun next(displayName: String, belegt: (String) -> Boolean): String {
        val punkt = displayName.lastIndexOf('.')
        val hasExtension = punkt > 0 && punkt < displayName.length - 1
        val body = if (hasExtension) displayName.substring(0, punkt) else displayName
        val extension = if (hasExtension) displayName.substring(punkt) else ""

        var name = displayName
        var n = 0
        while (belegt(name)) {
            n++
            name = "$body ($n)$extension"
        }
        return name
    }
}
