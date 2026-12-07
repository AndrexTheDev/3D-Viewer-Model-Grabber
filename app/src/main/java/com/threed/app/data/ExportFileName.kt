package com.threed.app.data

/**
 * Dateiname für den Export in den Download-Ordner.
 *
 * Zwei Fehler steckten vorher in dieser Logik, beide sichtbar für den Nutzer:
 *
 * 1. **Endung wurde anhand eines Punktes entschieden.** Geprüft war
 *    `name.contains('.')`. Ein Modell namens „Modell 2.0", „BMW M3 v1.5"
 *    oder „szene.v2" enthält einen Punkt, hat aber keine Modell-Endung —
 *    die Datei landete ohne Endung im Download-Ordner. Android zeigt dann
 *    kein Modell-Symbol, und viele Programme (inklusive der eigenen
 *    „Öffnen"-Funktion) erkennen das Format nicht, weil sie nach der
 *    Endung gehen. Richtig ist die Frage: Steht eine **bekannte**
 *    Modell-Endung am Ende?
 *
 * 2. **Abschneiden konnte die Endung kosten.** Der Name wurde hart auf 80
 *    Zeichen gekürzt. Ein 90 Zeichen langer Name mit Endung verlor genau
 *    die Endung, die man gerade erhalten wollte. Jetzt wird der Rumpf
 *    gekürzt, die Endung bleibt.
 */
object ExportFileName {

    /** Endungen, die als Modell-Datei gelten (bewusst dieselbe Liste wie die Erkennung). */
    /**
     * Endungen, die ein eigenstaendiges Modell kennzeichnen — bewusst ohne
     * `bin` und `mtl`: Die sind Begleitdateien (Buffer von `.gltf`,
     * Materialien von `.obj`). Standen sie in dieser Liste, galt ein Name
     * wie „Szene 1.mtl" als „hat schon eine Endung", und der Export bekam
     * keine echte Modell-Endung.
     */
    private val MODEL_EXTENSIONS = listOf(
        "glb", "gltf", "obj", "fbx", "usdz", "usd",
        "stl", "ply", "dae", "3mf", "splat", "spz", "zip"
    )

    private const val MAX_LENGTH = 80

    /**
     * Baut den Exportnamen.
     *
     * @param rawName Anzeigename des Modells (kann beliebige Zeichen enthalten)
     * @param format gespeichertes Format, wird ergänzt wenn keine Endung da ist
     */
    fun build(rawName: String, format: String): String {
        val base = sanitize(rawName)
        val fallbackExtension = format.lowercase().let { if (it.isBlank()) "glb" else it }

        val existingExtension = extensionOf(base)
        val name = if (existingExtension != null) base else "$base.$fallbackExtension"
        return limit(name, existingExtension ?: fallbackExtension)
    }

    /**
     * Kürzt auf [MAX_LENGTH], ohne die Endung zu verlieren.
     *
     * Der Rumpf wird gekürzt, nicht der ganze Name — sonst fällt genau das
     * weg, was das Format bestimmt.
     */
    private fun limit(name: String, extension: String): String {
        if (name.length <= MAX_LENGTH) return name
        val suffix = ".$extension"
        val keep = MAX_LENGTH - suffix.length
        if (keep <= 0) return name.take(MAX_LENGTH)
        val body = name.dropLast(suffix.length).take(keep).trimEnd()
        return body.ifBlank { "modell" } + suffix
    }

    /** Bekannte Modell-Endung am Ende, in Kleinschreibung — oder null. */
    private fun extensionOf(name: String): String? {
        val lower = name.lowercase()
        return MODEL_EXTENSIONS.firstOrNull { lower.endsWith(".$it") }
    }

    /**
     * Entfernt Zeichen, die im Dateisystem unzulässig sind.
     *
     * Zusätzlich: führende Punkte. Unter Android/Linux sind das
     * versteckte Dateien — der Nutzer findet den Export im Download-Ordner
     * dann nicht.
     */
    fun sanitize(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[/\\:*?"<>|]"""), "_")
            .replace(Regex("""[\x00-\x1F]"""), "")
            .trim()
            .trimEnd('.')
            .trimStart('.')
        return cleaned.ifBlank { "modell" }
    }
}
