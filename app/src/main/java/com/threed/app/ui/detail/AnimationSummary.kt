package com.threed.app.ui.detail

import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.extraction.AnimationInfoKeys
import com.threed.app.extraction.AnimationStatus

/**
 * Formuliert aus den gespeicherten Animationswerten eine Aussage.
 *
 * Warum eine eigene, testbare Funktion: Die Detailansicht zeigte bisher drei
 * Zeilen — „Animationen 3", „Skins ja", „Morph Targets ja". Das beantwortet
 * nicht die Frage, mit der man davorschaut: *Laeuft das?*
 *
 * Besonders taeuscht die Kombination „Animationen 0 / Skins ja": Sie liest
 * sich wie „geriggt", bedeutet aber eine starre Pose. Wer das erwartet und
 * nichts laufen sieht, haelt den Export fuer kaputt — obwohl das Modell
 * genau so gebaut ist.
 */
object AnimationSummary {

    /**
     * Der Zustand aus den gespeicherten Feldern.
     *
     * Bewusst aus der Datenbank gelesen statt neu geparst: Die Werte stehen
     * seit dem Speichern dort (siehe ExtractedModelEntity), und ein erneutes
     * Parsen bei jedem Oeffnen der Detailansicht waere bei grossen Modellen
     * unnoetige Arbeit.
     */
    fun kindOf(model: ExtractedModelEntity): AnimationStatus.Kind =
        runCatching { AnimationStatus.Kind.valueOf(model.animationKind) }
            .getOrDefault(AnimationStatus.Kind.STATIC)

    /**
     * Gibt es etwas abzuspielen?
     *
     * „Geriggt ohne Animation" ist der Fall, in dem ein automatisches
     * Abspielen nichts bewegt — der Nutzer sieht eine starre Pose und
     * sucht den Fehler bei der App.
     */
    fun canPlay(model: ExtractedModelEntity): Boolean {
        val kind = kindOf(model)
        return kind == AnimationStatus.Kind.ANIMATED_RIG ||
            kind == AnimationStatus.Kind.ANIMATED_OBJECT ||
            (model.animationCount ?: 0) > 0
    }

    /** Ist ueberhaupt etwas animiert oder geriggt? */
    fun isInteresting(model: ExtractedModelEntity): Boolean =
        kindOf(model) != AnimationStatus.Kind.STATIC ||
            (model.animationCount ?: 0) > 0 ||
            model.hasSkins ||
            model.hasMorphTargets

    /**
     * Kurzzeile fuer die Kopfzeile der Detailansicht, z. B.
     * „3 Animationen · Rigging" oder „Rigging ohne Animation (starre Pose)".
     *
     * @param labels die Texte der aktuellen Sprache
     */
    fun headline(model: ExtractedModelEntity, labels: Labels): String {
        val kind = kindOf(model)
        val animations = model.animationCount ?: 0
        return when (kind) {
            AnimationStatus.Kind.ANIMATED_RIG ->
                "${labels.animations(animations)} · ${labels.rigging}"

            AnimationStatus.Kind.ANIMATED_OBJECT ->
                labels.animations(animations)

            AnimationStatus.Kind.RIGGED_POSE_ONLY -> labels.riggedPoseOnly

            AnimationStatus.Kind.BLENDSHAPES_ONLY -> labels.blendshapesOnly

            AnimationStatus.Kind.STATIC -> labels.static
        }
    }

    /**
     * Erklaerung unter der Kopfzeile — oder null, wenn keine noetig ist.
     *
     * Nur die Faelle, die im Viewer starr aussehen, obwohl das Modell in
     * Ordnung ist. Ohne diesen Satz wirkt der Export kaputt.
     */
    fun explanation(model: ExtractedModelEntity, labels: Labels): String? {
        val joints = model.jointCount
        return when (kindOf(model)) {
            AnimationStatus.Kind.RIGGED_POSE_ONLY ->
                if (joints > 0) labels.poseOnlyWithJoints(joints) else labels.poseOnly

            AnimationStatus.Kind.BLENDSHAPES_ONLY ->
                if (model.morphTargetCount > 0) {
                    labels.blendshapesCount(model.morphTargetCount)
                } else {
                    null
                }

            else -> null
        }
    }

    /**
     * Dauer als Kurztext („2,4 s"). Leer, wenn unbekannt.
     *
     * Ohne Sprachressource, weil es eine Zahl mit Einheit ist — in beiden
     * Sprachen gleich lesbar.
     */
    fun durationText(model: ExtractedModelEntity, locale: java.util.Locale): String? {
        val seconds = model.animationDurationSeconds
        if (seconds <= 0.0) return null
        return String.format(locale, "%.1f s", seconds)
    }

    /**
     * Die animierten Pfade als lesbare Liste („Position, Rotation").
     *
     * Morph-Gewichte werden als „Gewichte" beschriftet — im glTF heisst der
     * Pfad `weights`, was ohne Erklaerung nach nichts klingt.
     */
    fun pathText(model: ExtractedModelEntity, labels: Labels): String? {
        val raw = model.animationPaths?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        if (raw.isNullOrEmpty()) return null
        return raw.map { path ->
            when (path) {
                "translation" -> labels.pathTranslation
                "rotation" -> labels.pathRotation
                "scale" -> labels.pathScale
                "weights" -> labels.pathWeights
                else -> path
            }
        }.joinToString(", ")
    }

    /**
     * Die gefundenen Datenfehler des Modells als lesbare Zeilen.
     *
     * Bisher wurden sie berechnet und dann nie gezeigt: `AnimationInfo`
     * sammelte sie in `warnings`, `AnimationStatus` reichte sie weiter — und
     * die Detailansicht las nur die Anzahl. Wer ein Modell mit einem Skin
     * ohne Gelenke oder Animationen ohne Kanaele vor sich hatte, sah den
     * Fehler nicht, sondern nur „3 Animationen".
     *
     * Der Fehler entsteht in der Quelle, nicht in der App — deshalb ist die
     * Formulierung eine Erklärung, keine Fehlermeldung.
     */
    fun warnings(model: ExtractedModelEntity, labels: Labels): List<String> {
        val raw = model.parseWarnings()
        if (raw.isEmpty()) return emptyList()
        return raw.map { warning ->
            when (warning) {
                // Feste Kennungen aus AnimationInfo — die Texte entstehen dort,
                // wo die Daten gelesen werden, und werden hier uebersetzt.
                AnimationInfoKeys.FIXED_MATRIX -> labels.warnFixedMatrix
                AnimationInfoKeys.SKIN_NO_JOINTS -> labels.warnSkinNoJoints
                AnimationInfoKeys.SKIN_MISSING_JOINT -> labels.warnSkinMissingJoint
                AnimationInfoKeys.SKIN_NO_BIND_POSE -> labels.warnSkinNoBindPose
                // "3|warn:empty-channels" -> Anzahl mitgeben
                else -> if (warning.endsWith(AnimationInfoKeys.EMPTY_CHANNELS)) {
                    val count = warning.substringBefore('|').toIntOrNull() ?: 0
                    if (count > 1) labels.warnEmptyChannelsCount(count)
                    else labels.warnEmptyChannels
                } else if (warning.endsWith(AnimationInfoKeys.MISSING_TARGET_NODE)) {
                    // Kapitel 145: derselbe Aufbau wie oben — die Anzahl
                    // reist im Kennungsstring mit.
                    val count = warning.substringBefore('|').toIntOrNull() ?: 0
                    if (count > 1) labels.warnMissingTargetNodeCount(count)
                    else labels.warnMissingTargetNode
                } else {
                    // Unbekannte Warnung unveraendert zeigen — besser als
                    // sie zu verschlucken.
                    warning
                }
            }
        }
    }

    /** Alle Texte, die diese Einheit braucht — von aussen hereingereicht. */
    interface Labels {
        val warnFixedMatrix: String
        val warnEmptyChannels: String
        fun warnEmptyChannelsCount(count: Int): String
        val warnSkinNoJoints: String
        val warnSkinMissingJoint: String
        val warnSkinNoBindPose: String

        /** Kapitel 145: Kanaele, deren Zielknoten es nicht gibt. */
        val warnMissingTargetNode: String
        fun warnMissingTargetNodeCount(count: Int): String
        fun animations(count: Int): String
        val rigging: String
        val riggedPoseOnly: String
        val blendshapesOnly: String
        val static: String
        val poseOnly: String
        fun poseOnlyWithJoints(joints: Int): String
        fun blendshapesCount(count: Int): String
        val pathTranslation: String
        val pathRotation: String
        val pathScale: String
        val pathWeights: String
    }
}
