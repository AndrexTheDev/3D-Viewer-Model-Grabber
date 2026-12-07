package com.threed.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.threed.app.ui.ThreeDNavHost

/**
 * ThreeD — Einstiegspunkt.
 * Eine einzige Activity mit Jetpack Compose (Material 3).
 * Die WebView für den Browser-Tab wird in [com.threed.app.ui.browser.BrowserScreen]
 * per AndroidView eingebettet.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ThreeDApp).container
        setContent {
            ThreeDTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ThreeDNavHost(container = container)
                }
            }
        }
    }

    /**
     * Die Browser-Sitzung hält die WebView über Tab-Wechsel hinweg am Leben
     * (siehe BrowserSession). Zerstört wird sie erst hier — aber in **jedem**
     * Fall, nicht nur bei `isFinishing`.
     *
     * Der frühere Zustand: `if (isFinishing) destroy()`. Bei Konfigurations-
     * wechseln ist das richtig (die Sitzung überlebt sie). Bei einem
     * *Prozess-Ende durch das System* ist `isFinishing` aber ebenfalls
     * false — und dann blieb eine WebView samt Renderer-Prozess aktiv, bis
     * Android den Speicher brauchte. Eine geladene three.js-Seite ist einer
     * der größten Posten im Arbeitsspeicher dieser App.
     *
     * Gemerkt wird die zuletzt geladene Adresse; eine neue Sitzung baut der
     * Browser dann dort wieder auf, mit denselben Cookies.
     */
    override fun onDestroy() {
        (application as ThreeDApp).container.browserSession.releaseForProcessEnd()
        super.onDestroy()
    }
}

@Composable
fun ThreeDTheme(content: @Composable () -> Unit) {
    // Material 3, Dark Theme als Standard (3D-Content wirkt darauf am besten).
    // Dynamische Farben werden auf Android 12+ automatisch angewendet.
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(),
        content = content
    )
}

@Preview(showBackground = true)
@Composable
private fun ThreeDThemePreview() {
    ThreeDTheme { }
}
