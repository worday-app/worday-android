package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.lesson.LessonBuilder
import com.wordayapp.worday.domain.lesson.ReviewRules
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.today
import javax.inject.Inject

/**
 * Tekrar oturumunu hazırlar (US-07): zamanı gelmiş en fazla [ReviewRules.MAX_WORDS] kelime + çeldirici adayları.
 * Aynı İngilizce kelimeden tek kayıt alınır. Kelimeler farklı seviyelerden olabilir; her seviyeden aday alınır, böylece çeldiriciler kelimeyle aynı seviyeden gelir.
 * Kelime yoksa boş ders döner.
 */
class PrepareReviewUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    /** Tekrar malzemesi; oturum [ReviewRules.STAGES] aşamalarıyla bundan kurulur. */
    data class PreparedReview(
        val words: List<Word>,
        val candidates: List<Word>,
        val builder: LessonBuilder,
    )

    suspend operator fun invoke(): PreparedReview {
        // Aynı İngilizce kelimenin farklı türdeki kayıtları (ör. "back" zarf/isim) aynı oturumda aynı soruyu
        // iki kez sorardı: her İngilizceden tek kayıt alınır, diğeri zamanı gelmiş kalır ve sonraki tekrarda gelir.
        val words = wordRepository.getReviewBatch(timeProvider.nowMillis(), ReviewRules.MAX_WORDS * 2)
            .distinctBy { TextRules.key(it.english) }
            .take(ReviewRules.MAX_WORDS)
        // Günlük dersin tohumundan farklı: aynı gün ders ve tekrar aynı şıkları üretmesin
        val seed = timeProvider.today().toEpochDay() * 31 + REVIEW_SEED
        val ids = words.map { it.id }.toSet()
        val candidates = words.map { it.level }.distinct().flatMap { level ->
            wordRepository.getDistractorCandidates(level, seed, CANDIDATE_LIMIT)
        }.filter { it.id !in ids }.distinctBy { it.id }
        return PreparedReview(words, candidates, LessonBuilder(seed))
    }

    private companion object {
        const val REVIEW_SEED = 7L
        const val CANDIDATE_LIMIT = 120
    }
}
