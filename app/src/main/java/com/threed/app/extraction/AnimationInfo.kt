package com.threed.app.extraction

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Wertet die Animations-, Skin- und Morph-Daten eines glTF/GLB-JSON aus.
 *
 * Warum das mehr ist als `animations.length`: Ein Zaehler sagt, dass Daten
 * da sind — nicht, ob sie etwas tun. Nach glTF 2.0 sind folgende Faelle
 * formal vorhanden und praktisch unbrauchbar:
 *
 *  - eine Animation ohne Kanäle (`channels: []`)
 *  - ein Kanal, dessen Zielknoten es nicht gibt
 *  - ein animierter Knoten, der `matrix` statt TRS hat (die Spezifikation
 *    verbietet das ausdrücklich: "When a node is targeted for animation,
 *    only TRS properties may be present")
 *  - ein Skin, dessen `joints` auf nicht vorhandene Knoten zeigen
 *  - ein Skin ohne `inverseBindMatrices` — erlaubt (dann gelten
 *    Identitätsmatrizen), aber eine Erwähnung wert
 *
 * Die Auswertung bleibt bewusst frei von Android-Abhängigkeiten: Sie nimmt
 * das geparste JSON und liefert ein beschreibendes Ergebnis.
 */
/**
 * Kennungen der Auffaelligkeiten.
 *
 * Warum Kennungen statt fertiger Saetze: Diese Auswertung lief bisher nur
 * auf Deutsch, und die Saetze landeten unveraendert in der Oberflaeche. Wer
 * die App auf Englisch gestellt hatte, bekam hier Deutsch. Ausserdem wurden
 * sie berechnet und dann nie gezeigt — das ist jetzt behoben (siehe
 * AnimationSummary.warnings).
 *
 * Aufbau: `warn:…` oder `<anzahl>warn:…`, damit die Anzahl mitreisen kann,
 * ohne dass die Auswertung die Grammatik der Zielsprache kennen muss.
 */
private const val SEP = "|"

/**
 * Kennungen der Auffaelligkeiten — an einer Stelle, damit Auswertung,
 * Oberflaeche und Tests dieselbe Quelle benutzen.
 */
object AnimationInfoKeys {
    const val FIXED_MATRIX = "warn:fixed-matrix"
    const val EMPTY_CHANNELS = "warn:empty-channels"
    const val SKIN_NO_JOINTS = "warn:skin-no-joints"
    const val SKIN_MISSING_JOINT = "warn:skin-missing-joint"
    const val SKIN_NO_BIND_POSE = "warn:skin-no-bindpose"

    /**
     * Kapitel 145: Ein Kanal zeigt auf einen Knoten, den es nicht gibt.
     *
     * Der Fall stand seit jeher in der Klassen-Doku als „formal vorhanden und
     * praktisch unbrauchbar" — gemeldet wurde er nie. Der Kanal verschwand
     * stillschweigend aus dem Zaehler.
     */
    const val MISSING_TARGET_NODE = "warn:missing-target-node"
}

private const val WARN_FIXED_MATRIX = AnimationInfoKeys.FIXED_MATRIX
private const val WARN_EMPTY_CHANNELS = AnimationInfoKeys.EMPTY_CHANNELS
private const val WARN_SKIN_NO_JOINTS = AnimationInfoKeys.SKIN_NO_JOINTS
private const val WARN_SKIN_MISSING_JOINT = AnimationInfoKeys.SKIN_MISSING_JOINT
private const val WARN_SKIN_NO_BIND_POSE = AnimationInfoKeys.SKIN_NO_BIND_POSE
private const val WARN_MISSING_TARGET_NODE = AnimationInfoKeys.MISSING_TARGET_NODE

object AnimationInfo {

    /** Pfade, die ein Animationskanal nach glTF 2.0 haben darf. */
    val VALID_PATHS = listOf("translation", "rotation", "scale", "weights")

    /** Obergrenze für die Dauer-Auswertung: mehr Keyframes liest niemand. */
    private const val MAX_SAMPLES_FOR_DURATION = 20_000

    /**
     * Ab wann eine Dauer als unbrauchbar gilt.
     *
     * Sechs Stunden. Nicht weil es so etwas nicht gibt, sondern weil ein
     * Animationszyklus in einem Betrachter nie so lang ist — und weil ein
     * Wert darueber in aller Regel ein Einheiten- oder Datenfehler in der
     * Datei ist. Dann ist „unbekannt" die ehrliche Antwort.
     */
    private const val MAX_PLAUSIBLE_SECONDS = 6.0 * 60 * 60

    data class Result(
        /** Anzahl der `animations`-Einträge. */
        val animationCount: Int = 0,
        /** Anzahl der Kanäle über alle Animationen. */
        val channelCount: Int = 0,
        /** Welche Pfade animiert werden ("translation", "rotation", …). */
        val paths: Set<String> = emptySet(),
        /** Längste Animationsdauer in Sekunden (0, wenn unbekannt). */
        val durationSeconds: Double = 0.0,
        /** Anzahl der `skins`-Einträge. */
        val skinCount: Int = 0,
        /** Anzahl der Gelenke über alle Skins. */
        val jointCount: Int = 0,
        /** Mindestens ein Mesh hat Morph-Targets. */
        val hasMorphTargets: Boolean = false,
        /** Anzahl der Morph-Targets über alle Primitive. */
        val morphTargetCount: Int = 0,
        /** Gefundene Auffälligkeiten (deutsche Klartexte, für die Oberfläche). */
        val warnings: List<String> = emptyList()
    ) {
        /** Es gibt Animationsdaten mit mindestens einem brauchbaren Kanal. */
        val hasUsableAnimation: Boolean
            get() = animationCount > 0 && channelCount > 0

        /** Es gibt ein Rigging (Skin), unabhängig davon, ob es animiert wird. */
        val hasRigging: Boolean get() = skinCount > 0

        val isEmpty: Boolean
            get() = animationCount == 0 && skinCount == 0 && !hasMorphTargets
    }

    /**
     * Liest die Animationsdaten aus dem Wurzelobjekt der glTF-JSON.
     *
     * @param root geparstes glTF-JSON
     */
    fun analyze(root: JsonObject): Result {
        val nodes = root.arrayOrNull("nodes")
        val nodeCount = nodes?.size ?: 0
        val accessors = root.arrayOrNull("accessors")
        val animations = root.arrayOrNull("animations")
        val skins = root.arrayOrNull("skins")
        val meshes = root.arrayOrNull("meshes")

        val warnings = mutableListOf<String>()
        var channelCount = 0
        val paths = mutableSetOf<String>()
        var duration = 0.0
        var emptyAnimations = 0
        var missingTargetNode = 0

        animations?.forEach { element ->
            val animation = element as? JsonObject ?: return@forEach
            val channels = animation.arrayOrNull("channels")
            if (channels == null || channels.isEmpty()) {
                emptyAnimations++
                return@forEach
            }

            channels.forEach { channelElement ->
                val channel = channelElement as? JsonObject ?: return@forEach
                // channel.target = { node, path }
                val target = channel["target"] as? JsonObject
                val path = (target?.get("path") as? JsonPrimitive)?.contentOrNull
                val nodeIndex = (target?.get("node") as? JsonPrimitive)?.intOrNull

                if (path == null || path !in VALID_PATHS) {
                    // Ohne Ziel keine Wirkung — zaehlt nicht als Kanal.
                    return@forEach
                }
                if (nodeIndex != null && (nodeIndex < 0 || nodeIndex >= nodeCount)) {
                    // Zielknoten existiert nicht. Der Kanal zaehlt nicht als
                    // brauchbar — aber er verschwindet nicht mehr stumm.
                    //
                    // Kapitel 145: Vorher stand hier ein nacktes
                    // `return@forEach`. Die Klassen-Doku fuehrt genau diesen
                    // Fall als einen von fuenf auf, und es war der einzige
                    // ohne Warnung: Ein Modell, dessen saemtliche Kanaele ins
                    // Leere zeigen, galt als "statisch" — obwohl die Datei
                    // Animationen behauptet.
                    missingTargetNode++
                    return@forEach
                }

                // Animierter Knoten darf kein matrix haben (glTF 2.0, § Animations).
                if (nodeIndex != null) {
                    val node = nodes?.getOrNull(nodeIndex) as? JsonObject
                    if (node?.get("matrix") != null) {
                        warnings += WARN_FIXED_MATRIX
                    }
                }

                channelCount++
                paths += path

                // Dauer aus dem Sampler-Input (Zugriff auf max des Accessors).
                val samplerIndex = (channel["sampler"] as? JsonPrimitive)?.intOrNull
                val samplers = animation.arrayOrNull("samplers")
                val sampler = samplers?.getOrNull(samplerIndex ?: -1) as? JsonObject
                val inputIndex = (sampler?.get("input") as? JsonPrimitive)?.intOrNull
                val accessor = accessors?.getOrNull(inputIndex ?: -1) as? JsonObject
                accessorDuration(accessor)?.let { if (it > duration) duration = it }
            }
        }

        if (emptyAnimations > 0) {
            // Anzahl mitliefern: Der Text haengt von ihr ab, und die
            // Oberflaeche soll ihn in ihrer Sprache bilden.
            warnings += "$emptyAnimations$SEP$WARN_EMPTY_CHANNELS"
        }

        if (missingTargetNode > 0) {
            warnings += "$missingTargetNode$SEP$WARN_MISSING_TARGET_NODE"
        }

        // Skins
        var jointCount = 0
        skins?.forEach { element ->
            val skin = element as? JsonObject ?: return@forEach
            val joints = skin.arrayOrNull("joints")
            if (joints == null || joints.isEmpty()) {
                warnings += WARN_SKIN_NO_JOINTS
                return@forEach
            }
            joints.forEach { joint ->
                val index = (joint as? JsonPrimitive)?.intOrNull
                if (index == null || index < 0 || index >= nodeCount) {
                    warnings += WARN_SKIN_MISSING_JOINT
                }
            }
            jointCount += joints.size
            if (skin["inverseBindMatrices"] == null) {
                // Erlaubt (Identitätsmatrizen), aber eine Erwaehnung wert:
                // deutet meist auf einen Export hin, der die Bind-Pose
                // nicht geschrieben hat.
                warnings += WARN_SKIN_NO_BIND_POSE
            }
        }

        // Morph-Targets
        var morphTargets = 0
        meshes?.forEach { meshElement ->
            val mesh = meshElement as? JsonObject ?: return@forEach
            mesh.arrayOrNull("primitives")?.forEach { primElement ->
                val prim = primElement as? JsonObject ?: return@forEach
                (prim["targets"] as? JsonArray)?.let { morphTargets += it.size }
            }
        }

        return Result(
            animationCount = animations?.size ?: 0,
            channelCount = channelCount,
            paths = paths,
            durationSeconds = duration,
            skinCount = skins?.size ?: 0,
            jointCount = jointCount,
            hasMorphTargets = morphTargets > 0,
            morphTargetCount = morphTargets,
            // Gleiche Warnung mehrfach zusammenfassen — sonst steht bei 60
            // Gelenken 60-mal derselbe Satz.
            warnings = warnings.distinct()
        )
    }

    /**
     * Dauer eines Zeit-Accessors aus `max` (falls vorhanden) oder aus
     * `count` und der impliziten Rate. Ohne `max` bleibt die Dauer 0:
     * Die tatsaechlichen Zeitstempel liegen im BIN-Chunk, den diese
     * Auswertung bewusst nicht liest (die Bytes sind im JSON nicht da).
     */
    /**
     * Dauer eines Animations-Samplers.
     *
     * Der Befund: Hier stand `return max` — der **Endzeitpunkt** der
     * Keyframes, nicht die Dauer. Der Input-Accessor eines Samplers beginnt
     * zwar in aller Regel bei 0 (die Spec verlangt aufsteigende Zeiten,
     * aber keinen Startpunkt), doch eine Animation, die bei t=5 s beginnt
     * und bei t=8 s endet, ist 3 s lang und nicht 8 s.
     *
     * Dazu kam ein zweiter Punkt: Der Wert wurde ungeprueft uebernommen.
     * `max` ist ein Feld aus der Datei — steht dort ein unsinniger Wert
     * (etwa 1e9 oder negativ), zeigte die Detailansicht „277778 Stunden"
     * oder eine negative Dauer. Die Anzeige glaubte der Datei.
     *
     * Beides wird jetzt behandelt: `min` abziehen, und ein Wert ausserhalb
     * des Plausiblen ist kein Messwert, sondern ein fehlender.
     */
    private fun accessorDuration(accessor: JsonObject?): Double? {
        if (accessor == null) return null
        val count = (accessor["count"] as? JsonPrimitive)?.longOrNull ?: return null
        if (count <= 0 || count > MAX_SAMPLES_FOR_DURATION) return null
        val bounds = accessor["max"] as? JsonArray ?: return null
        val max = (bounds.firstOrNull() as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
            ?: return null
        val min = (accessor["min"] as? JsonArray)
            ?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() }
            ?: 0.0
        val span = max - min
        // Plausibilitaet: Eine Animation dauert nicht negativ und nicht
        // Wochen. Ist der Wert unbrauchbar, gilt die Dauer als unbekannt —
        // eine erfundene Zahl ist schlechter als keine.
        if (!span.isFinite() || span < 0.0 || span > MAX_PLAUSIBLE_SECONDS) return null
        return span
    }

    private fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
}
