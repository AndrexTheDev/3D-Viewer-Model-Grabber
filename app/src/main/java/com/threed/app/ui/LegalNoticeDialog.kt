package com.threed.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Einmaliger Hinweis beim ersten Start.
 *
 * ThreeD ist ein Werkzeug: Es speichert, was eine von dir geöffnete Seite
 * ohnehin an dein Gerät ausliefert. Die rechtliche Verantwortung für die
 * Nutzung — Nutzungsrechte, Lizenzbedingungen, Urheberrecht, AGB der
 * besuchten Seiten, Anmeldung mit eigenen Zugangsdaten — liegt
 * ausdrücklich bei dir.
 *
 * Der Hinweis wird in den SharedPreferences quittiert und erscheint
 * danach nicht wieder (jederzeit über die Einstellungen erneut abrufbar).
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
}

@Composable
fun LegalNoticeDialog(
    show: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!show) return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hinweis zur Nutzung") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "ThreeD speichert 3D-Modelle, die von dir geöffnete Webseiten " +
                        "an dein Gerät übertragen. Die App umgeht keine Bezahlschranken, " +
                        "keine Zugangskontrollen und keinen Kopierschutz.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "\nDie Verantwortung für die Nutzung liegt vollständig bei dir: " +
                        "Prüfe, ob du die Rechte an den Modellen hast, und beachte die " +
                        "Nutzungsbedingungen und Lizenzangaben der jeweiligen Seiten. " +
                        "Modelle mit Lizenzhinweisen (z. B. CC-BY) dürfen oft nur mit " +
                        "Namensnennung weiterverwendet werden.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "\nAnmeldungen: Wenn du dich auf einer Seite anmeldest, gelten die " +
                        "Bedingungen dieses Anbieters. Deine Zugangsdaten werden " +
                        "ausschließlich an die von dir aufgerufene Seite übertragen — " +
                        "ThreeD zeichnet keine Passwörter auf. Alle Daten bleiben lokal " +
                        "auf deinem Gerät; es gibt kein Tracking und keine Analyse.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "\nDie in der App enthaltenen Bibliotheken sind freie Software " +
                        "(Three.js MIT, Draco Apache 2.0, Basis Universal Apache 2.0, " +
                        "meshoptimizer MIT, Filament/SceneView Apache 2.0).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text("Verstanden") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/** Zustand für den ersten Start (Composable-Helfer). */
@Composable
fun rememberLegalNoticeState(context: Context): Pair<Boolean, () -> Unit> {
    var show by remember { mutableStateOf(!LegalNotice.hasAccepted(context)) }
    val accept = {
        LegalNotice.accept(context)
        show = false
    }
    return show to accept
}
