package com.threed.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ExtractedModelEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun extractedModelDao(): ExtractedModelDao
}
