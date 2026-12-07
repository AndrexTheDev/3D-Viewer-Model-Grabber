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

    /**
     * Die offene Datenbank.
     *
     * Bewusst **kein** `by lazy`: [resetDatabase] schliesst die Verbindung und
     * loescht die Datei. Mit `by lazy` blieb danach dieselbe, bereits
     * geschlossene Instanz im Container — und jeder Zugriff warf
     * „attempt to re-open an already-closed object". Der Knopf
     * „Bibliothek zuruecksetzen" machte die Bibliothek also dauerhaft
     * unbrauchbar, bis die App neu startete. Das war genau das Gegenteil
     * seiner Aufgabe.
     */
    @Volatile
    private var databaseInstance: AppDatabase? = null

    val database: AppDatabase
        get() = databaseInstance ?: synchronized(this) {
            databaseInstance ?: Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                "threed.db"
            )
                .fallbackToDestructiveMigration()
                .build()
                .also { databaseInstance = it }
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
            synchronized(this) {
                databaseInstance?.let { if (it.isOpen) it.close() }
                // Auch die Repository-Instanz verwerfen: Sie haelt den DAO
                // der geschlossenen Datenbank.
                databaseInstance = null
                repositoryInstance = null
            }
            // deleteDatabase() meldet false, wenn die Datei nicht weg ist —
            // etwa weil eine andere Verbindung sie noch offen haelt. Das
            // wurde vorher ignoriert und trotzdem true zurueckgegeben; die
            // Oberflaeche blendete den Fehlerbildschirm aus, und der naechste
            // Zugriff scheiterte wieder an derselben Datei.
            appContext.deleteDatabase("threed.db")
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

    @Volatile
    private var repositoryInstance: ModelRepository? = null

    /**
     * Das Repository — nach einem [resetDatabase] ein neues.
     *
     * Wichtig fuer den Fehlerbildschirm der Bibliothek: Dort wird nach dem
     * Zuruecksetzen sofort weitergearbeitet. Ein zwischengespeichertes
     * Repository mit dem DAO der alten Datenbank wuerde beim naechsten
     * Zugriff scheitern.
     */
    val repository: ModelRepository
        get() = repositoryInstance ?: synchronized(this) {
            repositoryInstance ?: ModelRepository(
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
            ).also { repositoryInstance = it }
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
