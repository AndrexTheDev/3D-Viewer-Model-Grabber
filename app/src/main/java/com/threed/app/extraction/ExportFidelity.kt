package com.threed.app.extraction

/**
 * Vergleicht, was die Seite hatte, mit dem, was im exportierten GLB steht.
 *
 * Der Anlass: Strategie A (Szene-Re-Export) ist der Pfad mit der hoechsten
 * Fidelity — und der einzige, der Animationen mitnehmen kann. Wenn dabei
 * etwas verloren geht, sieht der Nutzer eine Datei, die in Blender starr
 * dasteht, waehrend die App vorher „3 Animationen" angezeigt hat. Das ist
 * ein Widerspruch, den die App bemerken kann, weil sie beide Zahlen kennt.
 *
 * Die Pruefung ist bewusst nachsichtig: Ein Export darf mehr enthalten als
 * die Schaetzung (etwa wenn Morph-Kanaele als Animation dazukommen). Nur
 * Verlust ist ein Befund.
 */
object ExportFidelity {

    /** Was wir erwartet haben (Angaben der Seite vor dem Export). */
    data class Expected(
        val hadAnimations: Boolean = false,
        val hadSkins: Boolean = false
    )

    /** Was im exportierten GLB tatsaechlich steht. */
    data class Actual(
        val animationCount: Int = 0,
        val skinCount: Int = 0
    )

    sealed class Outcome {
        /** Alles, was da war, ist noch da. */
        data object Kept : Outcome()

        /** Animationen oder Skins fehlen im Export. */
        data class Lost(val message: String) : Outcome()

        /**
         * Nichts verloren, aber auch nichts zu erwarten — kein Befund,
         * keine Meldung.
         */
        data object NothingToCheck : Outcome()
    }

    /**
     * Vergleicht.
     *
     * @param expected was die Seite laut JS hatte (null = unbekannt)
     * @param actual was das GLB enthaelt
     * @param animatedSource hatte die Seite Animationen zu vergeben?
     */
    fun check(expected: Expected?, actual: Actual): Outcome {
        if (expected == null) return Outcome.NothingToCheck

        val animationsLost = expected.hadAnimations && actual.animationCount == 0
        val skinsLost = expected.hadSkins && actual.skinCount == 0

        return when {
            animationsLost && skinsLost ->
                Outcome.Lost("Animationen und Rigging fehlen im Export")

            animationsLost ->
                Outcome.Lost("Animationen fehlen im Export (Rigging ist erhalten)")

            skinsLost ->
                Outcome.Lost("Rigging fehlt im Export (Animationen sind erhalten)")

            else -> Outcome.Kept
        }
    }

    /**
     * Ist mit einem Verlust zu rechnen, weil dieser Engine-Pfad Animationen
     * grundsaetzlich nicht mitnimmt?
     *
     * Vor dem Fix am three.js-Export war das die Regel: der Exporteur
     * schrieb keine `animations`, weil sie nicht uebergeben wurden. Die
     * Funktion bleibt, damit ein alter Pfad oder eine fremde Engine
     * ehrlich gemeldet wird statt still zu verlieren.
     */
    fun engineKeepsAnimations(engine: String): Boolean = when (engine.lowercase()) {
        // three.js: GLTFExporter nimmt Clips nur ueber die Option mit —
        // seit dem Fix tun wir das.
        "threejs", "three", "three.js" -> true
        // Babylon: GLTF2Export exportiert scene.animationGroups selbst.
        "babylonjs", "babylon", "babylon.js" -> true
        else -> false
    }
}
