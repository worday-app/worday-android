package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.today
import javax.inject.Inject

/** Yarının (sıradaki) kelimeleri: bugünün listesinde olmayan, hiç çalışılmamış kelimeler. Önizleme içindir. */
class GetUpcomingWordsUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(progress: UserProgress): List<Word> =
        wordRepository.getUpcomingWords(timeProvider.today(), progress.level, progress.dailyGoal)
}
