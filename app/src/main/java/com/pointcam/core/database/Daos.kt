package com.pointcam.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {
    @Query("SELECT * FROM photos ORDER BY captureTimestamp DESC")
    fun observeAll(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos ORDER BY captureTimestamp DESC LIMIT 1")
    fun observeLatest(): Flow<PhotoEntity?>

    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun getById(id: Long): PhotoEntity?

    @Query("SELECT * FROM photos WHERE id = :id")
    fun observeById(id: Long): Flow<PhotoEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(photo: PhotoEntity): Long

    @Update
    suspend fun update(photo: PhotoEntity)

    @Delete
    suspend fun delete(photo: PhotoEntity)

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface OverlayTemplateDao {
    @Query("SELECT * FROM overlay_templates ORDER BY isBuiltIn DESC, id ASC")
    fun observeAll(): Flow<List<OverlayTemplateEntity>>

    @Query("SELECT * FROM overlay_templates WHERE id = :id")
    suspend fun getById(id: Long): OverlayTemplateEntity?

    @Query("SELECT * FROM overlay_templates ORDER BY id ASC LIMIT 1")
    suspend fun getFirst(): OverlayTemplateEntity?

    @Query("SELECT COUNT(*) FROM overlay_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: OverlayTemplateEntity): Long

    @Update
    suspend fun update(template: OverlayTemplateEntity)

    @Delete
    suspend fun delete(template: OverlayTemplateEntity)
}

@Dao
interface NotePresetDao {
    @Query("SELECT * FROM note_presets ORDER BY createdTimestamp DESC")
    fun observeAll(): Flow<List<NotePresetEntity>>

    @Query("SELECT COUNT(*) FROM note_presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(preset: NotePresetEntity): Long

    @Update
    suspend fun update(preset: NotePresetEntity)

    @Delete
    suspend fun delete(preset: NotePresetEntity)
}
