package com.wordayapp.worday.data.local.database.dao

import androidx.room.*
import com.wordayapp.worday.data.local.database.entity.DailySessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailySessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: DailySessionEntity)

    @Update
    suspend fun updateSession(session: DailySessionEntity)

    /** [dayStartMillis, dayEndMillis) aralığındaki ilk kayıt (eski, normalize edilmemiş kayıtları da yakalar). */
    @Query("SELECT * FROM daily_sessions WHERE date >= :dayStartMillis AND date < :dayEndMillis ORDER BY id LIMIT 1")
    suspend fun getSessionForDay(dayStartMillis: Long, dayEndMillis: Long): DailySessionEntity?

    @Query("SELECT * FROM daily_sessions ORDER BY date DESC LIMIT :limit")
    fun getRecentSessions(limit: Int): Flow<List<DailySessionEntity>>

    /** Aynı gün içinde tek kayıt: denemeler birleştirilir, bir kez geçildiyse gün tamamlanmış sayılır. */
    @Transaction
    suspend fun upsertForDay(dayStart: Long, dayEnd: Long, session: DailySessionEntity) {
        val existing = getSessionForDay(dayStart, dayEnd)
        if (existing == null) {
            insertSession(session.copy(id = 0, date = dayStart))
        } else {
            updateSession(
                existing.copy(
                    wordsStudied = maxOf(existing.wordsStudied, session.wordsStudied),
                    correctAnswers = session.correctAnswers,
                    totalAnswers = session.totalAnswers,
                    isCompleted = existing.isCompleted || session.isCompleted,
                )
            )
        }
    }
}
