package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.algorithm.Sm2Algorithm
import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonResult
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.LessonSnapshotRepository
import com.wordayapp.worday.domain.repository.TransactionRunner
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Günlük dersi sonuçlandırır (5 aşama). Kurallar:
 * SM-2 yalnızca ders **geçildiğinde** uygulanır; tüm yazımlar tek transaction'dadır.
 * Fark: her kelimenin SM-2 notu, 5 aşamadaki yanlış sayısına göre verilir ([LessonResult.sm2Quality]).
 * Geçilen dersin yarıda kalma kaydı ([LessonSnapshotRepository]) da aynı transaction'da silinir. Kaydetme
 * başarısız olursa o kayıt da kalır; ders yeniden açılınca kaydetme tekrar denenir.
 */
class CompleteLessonUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val userProgressRepository: UserProgressRepository,
    private val lessonSnapshotRepository: LessonSnapshotRepository,
    private val transaction: TransactionRunner,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(words: List<Word>, answers: LessonAnswers): LessonResult {
        val result = LessonResult.from(answers)
        if (result.total == 0) return result

        transaction {
            if (result.passed) {
                val now = timeProvider.nowMillis()
                wordRepository.updateWords(words.map { Sm2Algorithm.calculate(it, result.sm2Quality(it.id), now) })
            }
            userProgressRepository.recordLessonResult(
                correct = result.correct,
                total = result.total,
                passed = result.passed,
                wordsStudied = words.size,
            )
            if (result.passed) lessonSnapshotRepository.clear()
        }
        return result
    }
}
