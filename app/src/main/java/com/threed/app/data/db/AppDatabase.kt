package com.threed.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ExtractedModelEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun extractedModelDao(): ExtractedModelDao
}
