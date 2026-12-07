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
     * (siehe BrowserSession). Zerstört wird sie erst hier — beim echten Ende
     * der Activity. Ohne diesen Aufruf bliebe eine WebView samt Renderer
     * zurück, und der Prozess hielte Speicher fest.
     */
    override fun onDestroy() {
        if (isFinishing) {
            (application as ThreeDApp).container.browserSession.destroy()
        }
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
