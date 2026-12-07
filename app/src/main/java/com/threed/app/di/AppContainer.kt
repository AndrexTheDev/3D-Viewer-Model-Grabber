package com.threed.app.di

import android.content.Context
import androidx.room.Room
import com.threed.app.data.ExtractionSettings
import com.threed.app.data.ModelFileStore
import com.threed.app.data.ModelRepository
import com.threed.app.data.db.AppDatabase

/**
 * Manuelle Dependency Injection — bewusst ohne Dagger/Hilt
 * (weniger Magie, keine zusätzlichen Abhängigkeiten).
 * Alle Komponenten sind frei/Open Source (Apache 2.0 / MIT).
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: AppDatabase by lazy {
        Room.databaseBuilder(appContext, AppDatabase::class.java, "threed.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    /**
     * Setzt die Datenbank zurück, wenn sie beschädigt ist.
     *
     * SQLite-Dateien können durch einen Absturz oder vollen Speicher
     * unlesbar werden. Ohne diesen Schritt zeigt die Bibliothek dauerhaft
     * „Modell wird geladen…" bzw. die App stürzt beim Start ab, und der
     * Nutzer kann sich nur durch Deinstallieren helfen.
     *
     * @return true, wenn die Datenbank neu angelegt wurde (Einträge verloren)
     */
    fun resetDatabase(): Boolean {
        return try {
            if (database.isOpen) database.close()
            appContext.deleteDatabase("threed.db")
            true
        } catch (_: Exception) {
            false
        }
    }

    val settings: ExtractionSettings by lazy {
        ExtractionSettings(appContext)
    }

    val fileStore: ModelFileStore by lazy {
        ModelFileStore(appContext)
    }

    val repository: ModelRepository by lazy {
        ModelRepository(
            dao = database.extractedModelDao(),
            fileStore = fileStore,
            // Grenzen live aus den Einstellungen lesen (nicht beim Start kopieren)
            limits = {
                val current = settings.current
                ModelRepository.Limits(
                    timeoutSeconds = current.downloadTimeoutSeconds,
                    maxModelSizeMb = current.maxModelSizeMb
                )
            }
        )
    }

    /**
     * Die Browser-Sitzung (WebView + Bridge + Client).
     *
     * Lebt hier und nicht im Screen: Sonst würde jeder Tab-Wechsel die
     * WebView samt geöffneter Seite, Anmeldung und erkannten Modellen
     * verwerfen.
     */
    val browserSession: com.threed.app.ui.browser.BrowserSession by lazy {
        com.threed.app.ui.browser.BrowserSession()
    }
}
