package com.threed.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.threed.app.ui.i18n.strings

/**
 * Einwilligung zum Verantwortungshinweis.
 *
 * Der Text wird im Schritt „Rechtliches" der Einführung angezeigt. Wer die
 * Einführung überspringt, hat den Hinweis damit **nicht** angenommen —
 * deshalb gibt es zusätzlich diese eigenständige Seite. Sie erscheint nur,
 * wenn die Einwilligung fehlt, und lässt sich nicht wegtippen: Die
 * Bestätigung ist der einzige Weg weiter.
 */
object LegalNotice {

    private const val PREFS = "threed_settings"
    private const val KEY_ACCEPTED = "legal_notice_accepted"

    fun hasAccepted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACCEPTED, false)

    fun accept(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, true)
            .apply()
    }

    /** Für Tests und „erneut zeigen". */
    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, false)
            .apply()
    }
}

/**
 * Seite mit dem Verantwortungshinweis und einer Bestätigung.
 *
 * Bewusst als ganze Fläche statt Dialog: Ein Dialog lässt sich mit
 * „Zurück" schließen, und dann fehlt die Einwilligung still.
 */
@Composable
fun LegalNoticeGate(onAccept: () -> Unit) {
    val t = strings
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Text(
                t.legalTitle,
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                t.legalBody,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 16.dp)
                    .verticalScroll(rememberScrollState())
            )
            Button(
                onClick = onAccept,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                Text(t.legalAccept)
            }
        }
    }
}
