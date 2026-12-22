package com.wordayapp.worday.data.local.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wordayapp.worday.data.local.database.entity.LessonSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonSessionDao {

    @Query("SELECT * FROM lesson_session LIMIT 1")
    fun observe(): Flow<LessonSessionEntity?>

    @Query("SELECT * FROM lesson_session LIMIT 1")
    suspend fun get(): LessonSessionEntity?

    /** Tek satır: aynı id ile yazıldığı için eski kaydın yerine geçer. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(session: LessonSessionEntity)

    @Query("DELETE FROM lesson_session")
    suspend fun clear()
}
