package com.threed.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ExtractedModelEntity::class],
    // Version 4: animationWarnings (Kennungen der Datenfehler). Ohne
    // Migration: AppContainer nutzt fallbackToDestructiveMigration — die
    // Bibliothek ist neu aufbaubar, ein Migrationsskript fuer einen
    // Hinweistext waere unnoetiger Aufwand und Fehlerquelle.
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun extractedModelDao(): ExtractedModelDao
}
