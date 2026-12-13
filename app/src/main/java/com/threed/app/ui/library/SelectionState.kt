package com.threed.app.ui.library

/**
 * Mehrfachauswahl in der Bibliothek — reine Logik, ohne Compose.
 *
 * Warum getrennt von der Oberfläche: Die Auswahl hat Regeln, die man
 * leicht falsch macht (gelöschte IDs bleiben markiert, „alle auswählen"
 * schaltet nicht zurück). Hier sind sie ohne Emulator prüfbar; die
 * Compose-Hülle liegt in `rememberSelectionState`.
 *
 * Alle Methoden verändern [ids] nur durch Neuzuweisung, nie in place —
 * sonst würde Compose eine Änderung nicht bemerken.
 */
class SelectionModel {

    /** Die ausgewählten IDs — stets eine unveränderliche Kopie. */
    var ids: Set<Long> = emptySet()
        private set

    /** Ist der Auswahlmodus aktiv? */
    val active: Boolean get() = ids.isNotEmpty()

    val count: Int get() = ids.size

    fun contains(id: Long): Boolean = ids.contains(id)

    /** Schaltet ein Modell um. */
    fun toggle(id: Long) {
        ids = if (ids.contains(id)) ids - id else ids + id
    }

    /** Wählt genau diese IDs aus (ersetzt die bisherige Auswahl). */
    fun select(newIds: Collection<Long>) {
        ids = newIds.toSet()
    }

    /**
     * Wählt alle sichtbaren Modelle aus. Ist bereits alles gewählt, wird
     * die Auswahl geleert — ein zweiter Tipp hebt die Auswahl also auf.
     */
    fun toggleAll(visible: Collection<Long>) {
        val target = visible.toSet()
        // Nichts sichtbar (z. B. leere Suche) → nichts tun. Ohne diese
        // Prüfung würde ein Tipp auf „Alle auswählen" bei leerer Liste die
        // bestehende Auswahl löschen.
        if (target.isEmpty()) return
        ids = if (ids.containsAll(target)) emptySet() else target
    }

    /** Entfernt eine ID (z. B. nach dem Löschen eines Modells). */
    fun remove(id: Long) {
        if (ids.contains(id)) ids = ids - id
    }

    /** Entfernt alle IDs, die es nicht mehr gibt (nach dem Löschen). */
    fun retain(existing: Collection<Long>) {
        ids = ids.intersect(existing.toSet())
    }

    /** Beendet den Auswahlmodus. */
    fun clear() {
        ids = emptySet()
    }
}

/**
 * Compose-Hülle um [SelectionModel].
 *
 * Der Zustand liegt in einem `MutableState`, damit Compose bei jeder
 * Änderung neu zeichnet (gleiche Bauweise wie
 * [com.threed.app.ui.i18n.LanguageState]).
 */
class SelectionState(
    private val state: androidx.compose.runtime.MutableState<Set<Long>>
) {
    private val model = SelectionModel()

    val ids: Set<Long> get() = state.value
    val active: Boolean get() = state.value.isNotEmpty()
    val count: Int get() = state.value.size

    fun contains(id: Long): Boolean = state.value.contains(id)

    fun toggle(id: Long) = commit { it.toggle(id) }
    fun select(ids: Collection<Long>) = commit { it.select(ids) }
    fun toggleAll(visible: Collection<Long>) = commit { it.toggleAll(visible) }
    fun remove(id: Long) = commit { it.remove(id) }
    fun retain(existing: Collection<Long>) = commit { it.retain(existing) }
    fun clear() = commit { it.clear() }

    /** Führt eine Änderung am Modell aus und übernimmt das Ergebnis. */
    private fun commit(action: (SelectionModel) -> Unit) {
        model.select(state.value)
        action(model)
        state.value = model.ids
    }
}

/**
 * Compose-Helfer: Auswahl, die Neuzusammensetzungen übersteht.
 *
 * Kapitel 157: `rememberSaveable` statt `remember`. Die Navigation verspricht
 * mit `restoreState = true`, den Zustand eines Tabs wiederherzustellen — ein
 * `remember` überlebt das Verlassen des Ziels aber nicht. Wer Modelle
 * auswählt, zu den Einstellungen wechselt und zurückkommt, fand eine leere
 * Auswahl vor: Die Mehrfachauswahl war weg, ohne dass etwas sie beendet hätte.
 *
 * `Set<Long>` ist über die Standard-Saver von Compose sicherbar (Liste von
 * Longs); `SelectionState` selbst nicht, deshalb wird der Satz gesichert und
 * die Hülle darum neu gebaut.
 */
@androidx.compose.runtime.Composable
fun rememberSelectionState(): SelectionState {
    // Der Saver arbeitet auf dem MutableState, nicht auf dem nackten Satz:
    // `rememberSaveable { mutableStateOf(...) }` gibt den State zurueck, und
    // genau dessen Wert sichert der Saver.
    val saved = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.MutableState<Set<Long>>, Long>(
            // `save` hat einen SaverScope-Empfänger; `it` ist der State.
            save = { it.value.toList() },
            restore = { liste -> androidx.compose.runtime.mutableStateOf(liste.toSet()) }
        )
    ) {
        androidx.compose.runtime.mutableStateOf(emptySet<Long>())
    }
    return androidx.compose.runtime.remember(saved) { SelectionState(saved) }
}
