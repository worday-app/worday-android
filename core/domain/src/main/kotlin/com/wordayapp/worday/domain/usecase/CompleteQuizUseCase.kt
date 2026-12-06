package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.algorithm.Sm2Algorithm
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.TransactionRunner
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.rules.QuizRules
import com.wordayapp.worday.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Günlük quizi sonuçlandırır.
 *
 * İş kuralı: SM-2 güncellemeleri yalnızca quiz **geçildiğinde** uygulanır. Başarısız denemede kelimeler
 * havuzda kalır; böylece "Tekrar dene" aynı kelimeleri getirir ve SM-2 bir kelimeye iki kez uygulanmaz.
 * Tüm yazımlar tek transaction içindedir: yarım kalmış bir quiz veritabanını tutarsız bırakamaz.
 */
class CompleteQuizUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val userProgressRepository: UserProgressRepository,
    private val transaction: TransactionRunner,
    private val timeProvider: TimeProvider,
) {
    data class Result(val correct: Int, val total: Int, val passed: Boolean)

    suspend operator fun invoke(answers: List<Pair<Word, Boolean>>): Result {
        val total = answers.size
        val correct = answers.count { it.second }
        val passed = QuizRules.isPassed(correct, total)
        if (total == 0) return Result(0, 0, false)

        transaction {
            if (passed) {
                val now = timeProvider.nowMillis()
                wordRepository.updateWords(
                    answers.map { (word, isCorrect) -> Sm2Algorithm.calculate(word, isCorrect, now) }
                )
            }
            userProgressRepository.recordQuizResult(correct, total, passed)
        }
        return Result(correct, total, passed)
    }
}
