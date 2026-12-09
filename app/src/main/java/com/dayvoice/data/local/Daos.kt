package com.dayvoice.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryEntryDao {

    @Query("SELECT * FROM entries ORDER BY entryDate DESC, createdAt DESC")
    fun observeAll(): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM entries WHERE entryDate = :date ORDER BY createdAt DESC")
    fun observeByDate(date: String): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id")
    fun observeById(id: Long): Flow<DiaryEntryEntity?>

    @Query("SELECT DISTINCT entryDate FROM entries")
    fun observeDates(): Flow<List<String>>

    @Query("SELECT tags FROM entries WHERE tags != ''")
    fun observeTagRows(): Flow<List<String>>

    @Query(
        """
        SELECT * FROM entries
        WHERE (:query = '' OR title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%'
               OR IFNULL(originalTranscription, '') LIKE '%' || :query || '%'
               OR IFNULL(highlights, '') LIKE '%' || :query || '%'
               OR IFNULL(thoughts, '') LIKE '%' || :query || '%')
          AND (:mood IS NULL OR mood = :mood)
          AND (:tagPattern = '' OR tags LIKE :tagPattern)
          AND (:favoritesOnly = 0 OR favorite = 1)
        ORDER BY entryDate DESC, createdAt DESC
        """
    )
    fun search(
        query: String,
        mood: String?,
        tagPattern: String,
        favoritesOnly: Int
    ): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: Long): DiaryEntryEntity?

    @Query("SELECT * FROM entries ORDER BY entryDate DESC, createdAt DESC")
    suspend fun getAll(): List<DiaryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DiaryEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<DiaryEntryEntity>)

    @Update
    suspend fun update(entity: DiaryEntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE entries SET favorite = :favorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean, updatedAt: Long)
}

@Dao
interface DraftDao {

    @Query("SELECT * FROM draft WHERE id = ${DraftEntity.SINGLETON_ID}")
    fun observe(): Flow<DraftEntity?>

    @Query("SELECT * FROM draft WHERE id = ${DraftEntity.SINGLETON_ID}")
    suspend fun get(): DraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entity: DraftEntity)

    @Query("DELETE FROM draft")
    suspend fun clear()
}
