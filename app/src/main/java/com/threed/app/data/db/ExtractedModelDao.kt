package com.threed.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtractedModelDao {

    @Query("SELECT * FROM extracted_models ORDER BY extractedAt DESC")
    fun observeAll(): Flow<List<ExtractedModelEntity>>

    @Query("SELECT * FROM extracted_models WHERE id = :id")
    suspend fun getById(id: Long): ExtractedModelEntity?

    @Query("SELECT * FROM extracted_models")
    suspend fun allOnce(): List<ExtractedModelEntity>

    @Query("SELECT * FROM extracted_models WHERE sourceUrl = :url LIMIT 1")
    suspend fun getByUrl(url: String): ExtractedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(model: ExtractedModelEntity): Long

    @Query("UPDATE extracted_models SET name = :name WHERE id = :id")
    suspend fun setName(id: Long, name: String)

    @Query("UPDATE extracted_models SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE extracted_models SET thumbnailPath = :path WHERE id = :id")
    suspend fun setThumbnail(id: Long, path: String): Int

    @Delete
    suspend fun delete(model: ExtractedModelEntity)

    @Query("DELETE FROM extracted_models WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM extracted_models")
    suspend fun totalSizeBytes(): Long

    @Query("SELECT COUNT(*) FROM extracted_models")
    suspend fun count(): Int
}
