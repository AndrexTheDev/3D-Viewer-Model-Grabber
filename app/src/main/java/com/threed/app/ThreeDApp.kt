package com.threed.app

import android.app.Application
import android.webkit.WebView
import com.threed.app.di.AppContainer

/**
 * ThreeD — Application-Klasse.
 * Hält den [AppContainer] (manuelle Dependency Injection, keine
 * Closed-Source-Frameworks) und aktiviert WebView-Debugging
 * ausschließlich im Debug-Build (OWASP MASVS).
 */
class ThreeDApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // WebView-Debugging (Chrome DevTools via chrome://inspect)
        // NUR im Debug-Build — niemals in Release (Security).
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
    }
}
