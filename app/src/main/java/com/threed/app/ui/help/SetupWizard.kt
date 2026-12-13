package com.threed.app.ui.help

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.threed.app.ui.i18n.Language
import com.threed.app.ui.i18n.LanguageState
import com.threed.app.ui.i18n.strings

/**
 * Optionaler Einführungs-Wizard.
 *
 * Warum optional: Wer schon weiß, was er tut, soll nicht durch sieben
 * Seiten klicken müssen. Er erscheint einmal beim ersten Start und lässt
 * sich jederzeit über die Hilfe erneut öffnen.
 *
 * Enthalten ist der Verantwortungshinweis als eigener Schritt — der
 * Nutzer muss ihn bestätigen, um fortzufahren. Das ersetzt den früheren
 * Dialog und bündelt die Einweisung an einer Stelle.
 */
@Composable
fun SetupWizard(
    language: LanguageState,
    onLegalAccepted: () -> Unit,
    onFinish: () -> Unit
) {
    val t = strings
    var step by rememberSaveable { mutableIntStateOf(0) }

    val steps = listOf(
        Step.Welcome,
        Step.Legal,
        Step.Language,
        Step.Browser,
        Step.Extract,
        Step.Compressed,
        Step.Login,
        Step.Finish
    )
    val current = steps[step.coerceIn(0, steps.lastIndex)]
    val isLast = step >= steps.lastIndex

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp)
    ) {
        // Fortschritt
        Text(
            t.wizardStepFmt(step + 1, steps.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
        ) {
            Text(titleFor(current, t), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))

            when (current) {
                Step.Language -> LanguageStep(language)
                Step.Legal -> LegalStep(t.legalBody)
                else -> Text(formatHelpText(bodyFor(current, t)), style = MaterialTheme.typography.bodyLarge)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }) { Text(t.wizardBack) }
            } else {
                // Überspringen ist immer möglich — der Wizard ist freiwillig
                TextButton(onClick = onFinish) { Text(t.wizardSkip) }
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    when {
                        // Der Verantwortungshinweis wird beim Weitergehen
                        // bestätigt — genau wie der frühere Dialog.
                        current == Step.Legal -> {
                            onLegalAccepted()
                            step++
                        }
                        isLast -> onFinish()
                        else -> step++
                    }
                }
            ) {
                Text(if (isLast) t.wizardDone else t.wizardNext)
            }
        }
    }
}

private enum class Step { Welcome, Legal, Language, Browser, Extract, Compressed, Login, Finish }

private fun titleFor(step: Step, t: com.threed.app.ui.i18n.Strings): String = when (step) {
    Step.Welcome -> t.wizardWelcomeTitle
    Step.Legal -> t.wizardLegalTitle
    Step.Language -> t.wizardLanguageTitle
    Step.Browser -> t.wizardBrowserTitle
    Step.Extract -> t.wizardExtractTitle
    Step.Compressed -> t.wizardCompressedTitle
    Step.Login -> t.wizardLoginTitle
    Step.Finish -> t.wizardFinishTitle
}

private fun bodyFor(step: Step, t: com.threed.app.ui.i18n.Strings): String = when (step) {
    Step.Welcome -> t.wizardWelcomeBody
    Step.Legal -> t.wizardLegalBody
    Step.Language -> t.wizardLanguageBody
    Step.Browser -> t.wizardBrowserBody
    Step.Extract -> t.wizardExtractBody
    Step.Compressed -> t.wizardCompressedBody
    Step.Login -> t.wizardLoginBody
    Step.Finish -> t.wizardFinishBody
}

/** Sprachauswahl mit sofortiger Wirkung (die Texte wechseln live mit). */
@Composable
private fun LanguageStep(language: LanguageState) {
    val t = strings
    Text(t.wizardLanguageBody, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(16.dp))

    Column(Modifier.selectableGroup()) {
        Language.entries.forEach { option ->
            Card(
                onClick = { language.set(option) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .selectable(
                        selected = language.language == option,
                        onClick = { language.set(option) },
                        role = Role.RadioButton
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = language.language == option,
                        onClick = null
                    )
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    Text(option.label, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Verantwortungshinweis als eigener Schritt. */
@Composable
private fun LegalStep(body: String) {
    Text(body, style = MaterialTheme.typography.bodyMedium)
}

/**
 * Ob der Wizard schon gezeigt wurde.
 *
 * Bewusst getrennt vom früheren `legal_notice_accepted`: Wer den Wizard
 * überspringt, muss den Hinweis weiterhin sehen — sonst könnte man die
 * Einweisung wegklicken, ohne je von der Verantwortung gelesen zu haben.
 */
object IntroState {

    private const val PREFS = "threed_settings"
    private const val KEY_DONE = "intro_done"

    fun isDone(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DONE, false)

    fun markDone(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DONE, true)
            .apply()
    }

    /** Für „Einführung erneut zeigen" in den Einstellungen. */
    fun reset(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DONE, false)
            .apply()
    }
}

/** Zustand: Einführung jetzt anzeigen? */
@Composable
fun rememberIntroState(context: Context): IntroUiState {
    var visible by remember { mutableStateOf(!IntroState.isDone(context)) }
    return remember(visible) {
        IntroUiState(
            visible = visible,
            close = {
                IntroState.markDone(context)
                visible = false
            },
            open = {
                // Kapitel 147: Oeffnen heisst auch zuruecksetzen.
                //
                // Der Befund: `open` setzte nur `visible = true`. Der Knopf
                // "Einfuehrung erneut zeigen" wirkte damit fuer genau eine
                // Sitzung — nach dem Neustart las `isDone` weiterhin `true`,
                // und die Einfuehrung war wieder weg.
                //
                // `IntroState.reset(context)` stand mit dem Kommentar "Fuer
                // 'Einfuehrung erneut zeigen' in den Einstellungen" in der
                // Datei und wurde NIRGENDS gerufen. Ebenso der Text
                // `introReset` ("Die Einfuehrung erscheint beim naechsten
                // Start") in beiden Sprachen.
                //
                // Mit dem Zuruecksetzen stimmt die Ansage: Wer die Einfuehrung
                // erneut oeffnet, bekommt sie beim naechsten Start wieder.
                IntroState.reset(context)
                visible = true
            }
        )
    }
}

class IntroUiState(
    val visible: Boolean,
    private val close: () -> Unit,
    private val open: () -> Unit
) {
    fun finish() = close()
    fun show() = open()
}
