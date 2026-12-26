package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.algorithm.Sm2Algorithm
import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonResult
import com.wordayapp.worday.domain.lesson.ReviewRules
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Tekrar oturumunu sonuçlandırır (US-07). Günlük dersten farkı:
 * - Geçme sınırı yok; her kelimenin SM-2'si kendi sonucuyla güncellenir ([ReviewRules.sm2Quality]).
 * - Seri, günlük ders ve istatistikler değişmez (kullanıcı kararı: tekrar günlük dersten bağımsız).
 * Hiç cevaplanmamış kelime (ör. oturum yarıda bırakıldı) güncellenmez; zamanı gelmiş olarak kalır.
 */
class CompleteReviewUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(words: List<Word>, answers: LessonAnswers): LessonResult {
        val result = LessonResult.from(answers)
        val answered = answers.byStage.values.flatMap { it.keys }.toSet()
        val now = timeProvider.nowMillis()
        val updated = words.filter { it.id in answered }.map { word ->
            Sm2Algorithm.calculate(word, ReviewRules.sm2Quality(result.wrongCountByWord[word.id] ?: 0), now)
        }
        if (updated.isNotEmpty()) wordRepository.updateWords(updated)
        return result
    }
}
