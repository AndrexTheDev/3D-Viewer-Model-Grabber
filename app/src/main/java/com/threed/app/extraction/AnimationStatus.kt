package com.threed.app.extraction

/**
 * Beantwortet die Frage, die Nutzer wirklich haben: „Laeuft das Modell?"
 *
 * Drei Zahlen nebeneinander (Animationen, Skins, Morph Targets) tun das
 * nicht. Erst ihre Kombination sagt, was man erwarten kann:
 *
 *  | Animationen | Skin | Morph | Bedeutung                                  |
 *  |-------------|------|-------|--------------------------------------------|
 *  | >0          | ja   | –     | lauffaehiges Rigging (Charakter animiert)  |
 *  | 0           | ja   | –     | eingefrorene Pose, Rigging vorhanden       |
 *  | >0          | nein | ja    | Morph-Animation (Gesicht, Blendshapes)     |
 *  | 0           | nein | ja    | Blendshapes ohne Animation                 |
 *  | >0          | nein | nein  | Objekt-/Kamera-Animation                   |
 *  | 0           | nein | nein  | statisch                                   |
 *
 * Der haeufigste Irrtum ist die zweite Zeile: „Skins: ja" liest sich wie
 * „animiert", ist aber eine starre Pose. Wer das erwartet und nichts laufen
 * sieht, haelt den Export fuer kaputt.
 */
object AnimationStatus {

    enum class Kind {
        /** Nichts animiert, nichts geriggt. */
        STATIC,

        /** Skin vorhanden, aber keine Animation — starre Pose. */
        RIGGED_POSE_ONLY,

        /** Morph-Targets, aber keine Animation — von Hand regelbar. */
        BLENDSHAPES_ONLY,

        /** Rigging **und** Animation — das, was man erwartet. */
        ANIMATED_RIG,

        /** Animation ohne Skin (Objekt, Kamera, Blendshape-Kanal). */
        ANIMATED_OBJECT
    }

    data class Status(
        val kind: Kind,
        /** Anzahl brauchbarer Animationen (mit mindestens einem Kanal). */
        val animationCount: Int,
        /** Anzahl der Skins. */
        val skinCount: Int,
        val hasMorphTargets: Boolean,
        /** Auffaelligkeiten aus der Auswertung (bereits zusammengefasst). */
        val warnings: List<String>
    ) {
        val isAnimated: Boolean
            get() = kind == Kind.ANIMATED_RIG || kind == Kind.ANIMATED_OBJECT
    }

    /**
     * Leitet den Status ab.
     *
     * [info] kommt aus [AnimationInfo.analyze].
     */
    fun of(info: AnimationInfo.Result): Status {
        val animated = info.hasUsableAnimation
        val rigged = info.hasRigging
        val morph = info.hasMorphTargets

        val kind = when {
            animated && rigged -> Kind.ANIMATED_RIG
            animated -> Kind.ANIMATED_OBJECT
            rigged -> Kind.RIGGED_POSE_ONLY
            morph -> Kind.BLENDSHAPES_ONLY
            else -> Kind.STATIC
        }

        return Status(
            kind = kind,
            animationCount = info.animationCount,
            skinCount = info.skinCount,
            hasMorphTargets = morph,
            warnings = info.warnings
        )
    }

    /**
     * Braucht dieser Status eine Erklärung in der Oberfläche?
     *
     * „Rigging ohne Animation" und „Blendshapes ohne Animation" sehen im
     * Viewer starr aus. Ohne einen Satz dazu denkt der Nutzer, es sei
     * etwas schiefgegangen — obwohl das Modell genau so gebaut ist.
     */
    fun needsExplanation(status: Status): Boolean = when (status.kind) {
        Kind.RIGGED_POSE_ONLY, Kind.BLENDSHAPES_ONLY -> true
        else -> false
    }

    /** Ist eine Wiedergabesteuerung sinnvoll? Nur wenn es etwas abzuspielen gibt. */
    fun canPlay(status: Status): Boolean = status.isAnimated
}
