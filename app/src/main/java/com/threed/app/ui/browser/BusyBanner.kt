package com.threed.app.ui.browser

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.dp

/**
 * Bleibende Rueckmeldung fuer laufende Vorgaenge.
 *
 * Der Anlass war konkret: Das Entpacken komprimierter Modelle darf bis zu
 * drei Minuten dauern. Die Rueckmeldung lief ueber eine Snackbar, die nach
 * rund vier Sekunden verschwindet — danach sah der Nutzer nichts mehr. In
 * dieser Zeit tippt man auf "Speichern" oder verlaesst die Seite, und die
 * Arbeit war umsonst.
 *
 * Ab [BusyStatus.DEFAULT_SLOW_AFTER_MS] kommt ein zweiter Satz dazu: "dauert
 * laenger als ueblich" ist die Information, die fehlt, wenn eine Anzeige
 * minutenlang unveraendert stehen bleibt.
 */
@Composable
fun BusyBanner(
    label: String,
    elapsedMs: Long,
    isSlow: Boolean,
    slowHint: String
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    "$label ${secondsOf(elapsedMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (isSlow) {
                    Text(
                        slowHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

/**
 * Sekundenangabe fuer die Anzeige.
 *
 * Bewusst ohne Sprachressource: Es ist eine Zahl mit "s", in beiden
 * Sprachen gleich lesbar. Ein eigener Format-Text fuer "12 s" waere
 * mehr Uebersetzung als Information.
 */
internal fun secondsOf(elapsedMs: Long): String = "${elapsedMs / 1000} s"
