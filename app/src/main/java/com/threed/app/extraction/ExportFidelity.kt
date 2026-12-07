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
        val hadSkins: Boolean = false,
        /**
         * Hatte die Szene Materialien, Texturen, Morph-Targets?
         *
         * Der Befund: Geprueft wurden nur Animationen und Skins. Ein Export
         * ohne Materialien und Texturen — etwa weil eine Seite eigene
         * Shader benutzt, die der Exporter nicht kennt — galt damit als
         * "alles erhalten", und das Modell kam grau in der Bibliothek an.
         * `null` heisst "die Seite konnte es nicht sagen" (nur Three.js
         * und Babylon melden es).
         */
        val hadMaterials: Boolean? = null,
        val hadTextures: Boolean? = null,
        val hadMorphTargets: Boolean? = null,
        /**
         * Hatte die Szene Lichter, Kameras, Metadaten?
         *
         * Der Befund: Der three.js-Exporter schreibt `KHR_lights_punctual`
         * (dafuer braucht er ein Plugin, das wir ihm nie gegeben haben),
         * `cameras` und `userData` als `extras` — die Bestandsaufnahme der
         * Seite erfasste aber nur Animationen, Skins, Materialien, Texturen
         * und Morphs. Ein Licht, das im Export fehlt, blieb damit
         * unbemerkt; das Modell kam in der Bibliothek ohne Beleuchtung an.
         */
        val hadLights: Boolean? = null,
        val hadCameras: Boolean? = null,
        val hadMetadata: Boolean? = null
    )

    /** Was im exportierten GLB tatsaechlich steht. */
    data class Actual(
        val animationCount: Int = 0,
        val skinCount: Int = 0,
        val materialCount: Int = 0,
        val textureCount: Int = 0,
        val hasMorphTargets: Boolean = false,
        val hasLights: Boolean = false,
        val hasCameras: Boolean = false,
        /** Steht ein nicht-leerer `extras`-Block im GLB? */
        val hasExtras: Boolean = false
    )

    sealed class Outcome {
        /** Alles, was da war, ist noch da. */
        data object Kept : Outcome()

        /**
         * Animationen oder Skins fehlen im Export.
         *
         * [what] ist eine Kennung, kein Satz: Diese Auswertung weiss nicht,
         * in welcher Sprache die Oberflaeche steht. Der Text entsteht in
         * `BridgeMessages` (Kind.SAVED_WITHOUT_ANIMATION).
         */
        data class Lost(val what: Lost.What) : Outcome() {
            /** Was genau fehlt. */
            enum class What {
                ANIMATIONS_AND_RIGGING,
                ANIMATIONS_ONLY,
                RIGGING_ONLY,

                /** Materialien fehlen (Modell kommt grau an). */
                MATERIALS_ONLY,

                /** Texturen fehlen (Modell kommt flaechig/farblos an). */
                TEXTURES_ONLY,

                /** Morph-Targets (Blendshapes) fehlen. */
                MORPHS_ONLY,

                /** Lichter fehlen (Szene kommt ohne Beleuchtung an). */
                LIGHTS_ONLY,

                /** Kameras fehlen (feste Ansichten gehen verloren). */
                CAMERAS_ONLY,

                /** Metadaten (`extras`) fehlen. */
                METADATA_ONLY,

                /** Mehreres gleichzeitig: Animationen und Materialien. */
                ANIMATIONS_AND_MATERIALS
            }
        }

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
        // Bei Materialien und Texturen zaehlt `null` als "unbekannt", nicht
        // als "nein" — sonst meldete jede Seite ohne Selbstauskunft einen
        // Verlust, der keiner ist.
        val materialsLost = expected.hadMaterials == true && actual.materialCount == 0
        val texturesLost = expected.hadTextures == true && actual.textureCount == 0
        val morphsLost = expected.hadMorphTargets == true && !actual.hasMorphTargets
        val lightsLost = expected.hadLights == true && !actual.hasLights
        val camerasLost = expected.hadCameras == true && !actual.hasCameras
        val metadataLost = expected.hadMetadata == true && !actual.hasExtras

        return when {
            // Animation und Rigging zuerst: Das ist der Verlust, der am
            // meisten kostet (eine starre Pose statt eines bewegten Modells).
            animationsLost && skinsLost ->
                Outcome.Lost(Outcome.Lost.What.ANIMATIONS_AND_RIGGING)

            animationsLost && (materialsLost || texturesLost) ->
                Outcome.Lost(Outcome.Lost.What.ANIMATIONS_AND_MATERIALS)

            animationsLost ->
                Outcome.Lost(Outcome.Lost.What.ANIMATIONS_ONLY)

            skinsLost ->
                Outcome.Lost(Outcome.Lost.What.RIGGING_ONLY)

            materialsLost ->
                Outcome.Lost(Outcome.Lost.What.MATERIALS_ONLY)

            texturesLost ->
                Outcome.Lost(Outcome.Lost.What.TEXTURES_ONLY)

            morphsLost ->
                Outcome.Lost(Outcome.Lost.What.MORPHS_ONLY)

            lightsLost ->
                Outcome.Lost(Outcome.Lost.What.LIGHTS_ONLY)

            camerasLost ->
                Outcome.Lost(Outcome.Lost.What.CAMERAS_ONLY)

            metadataLost ->
                Outcome.Lost(Outcome.Lost.What.METADATA_ONLY)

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
