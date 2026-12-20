package com.wordayapp.worday.data.repository

import com.wordayapp.worday.data.local.database.dao.DailySessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.DailySessionEntity
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.domain.model.DailySession
import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.rules.DailyGoal
import com.wordayapp.worday.domain.rules.StreakRules
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.startOfTodayMillis
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.time.toLocalDateOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class UserProgressRepositoryImpl @Inject constructor(
    private val userProgressDao: UserProgressDao,
    private val dailySessionDao: DailySessionDao,
    private val wordDao: WordDao,
    private val timeProvider: TimeProvider,
) : UserProgressRepository {

    override fun getUserProgress(): Flow<UserProgress> = flow {
        ensureProgressRow()
        emitAll(
            combine(
                userProgressDao.observeProgress().filterNotNull(),
                wordDao.getLearnedWordCount(),
            ) { entity, learnedCount ->
                val domain = entity.toDomain()
                domain.copy(
                    currentStreak = StreakRules.effectiveStreak(
                        storedStreak = domain.currentStreak,
                        lastCompleted = timeProvider.toLocalDateOrNull(domain.lastQuizCompletedDate),
                        today = timeProvider.today(),
                    ),
                    totalWordsLearned = learnedCount,
                )
            }.distinctUntilChanged()
        )
    }

    /**
     * İlk açılışta varsayılan satırı oluşturur; içeriği olmayan seviyeleri (C2) desteklenen en üst seviyeye,
     * artık sunulmayan günlük hedefleri (20) en yüksek seçeneğe çeker.
     */
    private suspend fun ensureProgressRow() {
        userProgressDao.insertIfAbsent(UserProgress.createDefault().toEntity())
        val stored = userProgressDao.getProgress() ?: return
        if (parseLevel(stored.level) !in WordLevel.WITH_CONTENT) {
            userProgressDao.updateLevel(WordLevel.HIGHEST_WITH_CONTENT.name)
        }
        val goal = DailyGoal.normalize(stored.dailyGoal)
        if (goal != stored.dailyGoal) userProgressDao.updateDailyGoal(goal)
    }

    override suspend fun updateProgress(progress: UserProgress) {
        val existing = userProgressDao.getProgress()
        if (existing == null) userProgressDao.insertOrReplace(progress.toEntity())
        else userProgressDao.update(progress.toEntity())
    }

    override suspend fun recordDailySession(session: DailySession) {
        val dayStart = timeProvider.startOfTodayMillis()
        val dayEnd = timeProvider.today().plusDays(1).atStartOfDay(timeProvider.zone()).toInstant().toEpochMilli()
        dailySessionDao.upsertForDay(dayStart, dayEnd, session.toEntity())
    }

    override fun getDailySessions(limit: Int): Flow<List<DailySession>> =
        dailySessionDao.getRecentSessions(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun refreshStreak() {
        val stored = userProgressDao.getProgress() ?: return
        val effective = StreakRules.effectiveStreak(
            storedStreak = stored.currentStreak,
            lastCompleted = timeProvider.toLocalDateOrNull(stored.lastQuizCompletedDate),
            today = timeProvider.today(),
        )
        if (effective != stored.currentStreak) userProgressDao.resetStreak()
    }

    override suspend fun recordQuizResult(correct: Int, total: Int, passed: Boolean) =
        recordLessonResult(correct, total, passed, wordsStudied = total)

    override suspend fun recordLessonResult(correct: Int, total: Int, passed: Boolean, wordsStudied: Int) {
        val now = timeProvider.nowMillis()
        userProgressDao.addAnswers(correct, total, now)
        recordDailySession(
            DailySession(
                date = now,
                wordsStudied = wordsStudied,
                correctAnswers = correct,
                totalAnswers = total,
                isCompleted = passed,
            )
        )
        if (passed) {
            val stored = userProgressDao.getProgress() ?: return
            val newStreak = StreakRules.streakAfterCompletion(
                storedStreak = stored.currentStreak,
                lastCompleted = timeProvider.toLocalDateOrNull(stored.lastQuizCompletedDate),
                today = timeProvider.today(),
            )
            userProgressDao.markDayCompleted(newStreak, now)
        }
    }

    override suspend fun startNewDay() = userProgressDao.startNewDay(timeProvider.nowMillis())
    override suspend fun updateTodaySeenCount(count: Int) = userProgressDao.updateTodaySeenCount(count)

    // --- Mappers ---

    private fun parseLevel(value: String): WordLevel =
        runCatching { WordLevel.valueOf(value) }.getOrDefault(WordLevel.A1)

    private fun UserProgressEntity.toDomain() = UserProgress(
        userId = userId,
        level = parseLevel(level),
        dailyGoal = dailyGoal,
        currentStreak = currentStreak,
        longestStreak = longestStreak,
        lastStudyDate = lastStudyDate,
        totalWordsLearned = totalWordsLearned,
        totalCorrectAnswers = totalCorrectAnswers,
        totalAnswers = totalAnswers,
        wordOffset = wordOffset,
        todayOffset = todayOffset,
        todaySeenCount = todaySeenCount,
        lastQuizCompletedDate = lastQuizCompletedDate,
        lastDayStartDate = lastDayStartDate
    )

    private fun UserProgress.toEntity() = UserProgressEntity(
        userId = userId,
        level = level.name,
        dailyGoal = dailyGoal,
        currentStreak = currentStreak,
        longestStreak = longestStreak,
        lastStudyDate = lastStudyDate,
        totalWordsLearned = totalWordsLearned,
        totalCorrectAnswers = totalCorrectAnswers,
        totalAnswers = totalAnswers,
        wordOffset = wordOffset,
        todayOffset = todayOffset,
        todaySeenCount = todaySeenCount,
        lastQuizCompletedDate = lastQuizCompletedDate,
        lastDayStartDate = lastDayStartDate
    )

    private fun DailySessionEntity.toDomain() = DailySession(
        id = id, date = date, wordsStudied = wordsStudied,
        correctAnswers = correctAnswers, totalAnswers = totalAnswers, isCompleted = isCompleted
    )

    private fun DailySession.toEntity() = DailySessionEntity(
        id = id, date = date, wordsStudied = wordsStudied,
        correctAnswers = correctAnswers, totalAnswers = totalAnswers, isCompleted = isCompleted
    )
}
