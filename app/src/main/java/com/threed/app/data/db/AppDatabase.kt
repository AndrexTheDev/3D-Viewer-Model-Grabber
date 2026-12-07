package com.threed.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ExtractedModelEntity::class],
    // Version 4: animationWarnings (Kennungen der Datenfehler).
    // Version 5: primitiveCount, pointCount, lineCount, cameraCount als Zahl.
    // Version 6: extensionsRequired — der Unterschied zwischen "kann
    //            vorkommen" und "ohne mich nicht darstellbar".
    // Ohne Migration: AppContainer nutzt fallbackToDestructiveMigration —
    // die Bibliothek ist neu aufbaubar, ein Migrationsskript fuer
    // Anzeigefelder waere unnoetiger Aufwand und Fehlerquelle.
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun extractedModelDao(): ExtractedModelDao
}
