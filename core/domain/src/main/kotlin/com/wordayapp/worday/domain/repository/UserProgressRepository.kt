package com.wordayapp.worday.domain.repository

import com.wordayapp.worday.domain.model.DailySession
import com.wordayapp.worday.domain.model.UserProgress
import kotlinx.coroutines.flow.Flow

interface UserProgressRepository {
    /** Seri okuma anında doğrulanmış, totalWordsLearned canlı hesaplanmış ilerleme. */
    fun getUserProgress(): Flow<UserProgress>
    suspend fun updateProgress(progress: UserProgress)

    /** Günlük oturumu gün bazında kaydeder (aynı gün için tek satır). */
    suspend fun recordDailySession(session: DailySession)
    fun getDailySessions(limit: Int = 30): Flow<List<DailySession>>

    /** Kaçırılmış gün varsa saklanan seriyi sıfırlar (idempotent). */
    suspend fun refreshStreak()

    /**
     * Quiz denemesinin sonucunu işler: sayaçlar, günlük oturum ve — geçtiyse — seri +
     * tamamlanma tarihi. Tek transaction içinde çağrılmalıdır.
     */
    suspend fun recordQuizResult(correct: Int, total: Int, passed: Boolean)

    /**
     * Ders sonucu: [correct]/[total] adım (10 kelime × 5 aşama = 50), [wordsStudied] kelime.
     * Geçildiyse seri günceller. [recordQuizResult] ile aynı kurallar; tek fark günlük oturuma yazılan kelime sayısı.
     */
    suspend fun recordLessonResult(correct: Int, total: Int, passed: Boolean, wordsStudied: Int)

    suspend fun startNewDay()
    suspend fun updateTodaySeenCount(count: Int)
}
