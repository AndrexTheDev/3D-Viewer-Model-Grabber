package com.threed.app.di

import android.content.Context
import androidx.room.Room
import com.squareup.okhttp3.OkHttpClient
import com.threed.app.data.ModelFileStore
import com.threed.app.data.ModelRepository
import com.threed.app.data.db.AppDatabase
import java.util.concurrent.TimeUnit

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

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val fileStore: ModelFileStore by lazy {
        ModelFileStore(appContext)
    }

    val repository: ModelRepository by lazy {
        ModelRepository(
            dao = database.extractedModelDao(),
            fileStore = fileStore,
            httpClient = httpClient
        )
    }
}
