package com.wordayapp.worday.data.local.database.dao

import androidx.room.*
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProgressDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(progress: UserProgressEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(progress: UserProgressEntity)

    @Update
    suspend fun update(progress: UserProgressEntity)

    @Query("SELECT * FROM user_progress WHERE userId = 1")
    fun observeProgress(): Flow<UserProgressEntity?>

    @Query("SELECT * FROM user_progress WHERE userId = 1")
    suspend fun getProgress(): UserProgressEntity?

    @Query("UPDATE user_progress SET currentStreak = 0 WHERE userId = 1")
    suspend fun resetStreak()

    @Query("UPDATE user_progress SET level = :level WHERE userId = 1")
    suspend fun updateLevel(level: String)

    @Query("UPDATE user_progress SET dailyGoal = :goal WHERE userId = 1")
    suspend fun updateDailyGoal(goal: Int)

    @Query("UPDATE user_progress SET todaySeenCount = 0, lastDayStartDate = :date WHERE userId = 1")
    suspend fun startNewDay(date: Long)

    @Query("UPDATE user_progress SET todaySeenCount = :count WHERE userId = 1")
    suspend fun updateTodaySeenCount(count: Int)

    @Query("""
        UPDATE user_progress SET
            totalAnswers = totalAnswers + :total,
            totalCorrectAnswers = totalCorrectAnswers + :correct,
            lastStudyDate = :now
        WHERE userId = 1
    """)
    suspend fun addAnswers(correct: Int, total: Int, now: Long)

    @Query("""
        UPDATE user_progress SET
            currentStreak = :streak,
            longestStreak = MAX(longestStreak, :streak),
            lastQuizCompletedDate = :now
        WHERE userId = 1
    """)
    suspend fun markDayCompleted(streak: Int, now: Long)
}
