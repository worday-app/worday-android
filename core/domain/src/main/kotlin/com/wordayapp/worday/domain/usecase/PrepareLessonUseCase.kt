package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.lesson.LessonBuilder
import com.wordayapp.worday.domain.lesson.LessonPlan
import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.today
import javax.inject.Inject

/**
 * Günün dersini hazırlar: bugünün kelimeleri + aynı seviyeden çeldirici adayları → 5 aşamalı plan.
 * Gün bazlı tohum: aynı gün aynı plan (Tekrar dene / devam et tutarlı olur).
 */
class PrepareLessonUseCase @Inject constructor(
    private val getTodayWords: GetTodayWordsUseCase,
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    /** Hazır ders. [builder] ve [candidates], aşama tekrarları (yanlışlar, zayıf aşamalar) için saklanır. */
    data class PreparedLesson(
        val words: List<Word>,
        val candidates: List<Word>,
        val builder: LessonBuilder,
        val plan: LessonPlan,
    )

    suspend operator fun invoke(progress: UserProgress): PreparedLesson {
        val seed = timeProvider.today().toEpochDay()
        val words = getTodayWords(progress)
        val todayIds = words.map { it.id }.toSet()
        val candidates = wordRepository
            .getDistractorCandidates(progress.level, seed, CANDIDATE_LIMIT)
            .filter { it.id !in todayIds }
        val builder = LessonBuilder(seed)
        return PreparedLesson(words, candidates, builder, builder.build(words, candidates))
    }

    private companion object {
        /** Aynı türden yeterli çeldirici bulunsun diye geniş tutulur (seviye başına ~900–1500 kelime var). */
        const val CANDIDATE_LIMIT = 120
    }
}
