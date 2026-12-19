package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.today
import javax.inject.Inject

/**
 * Bugünün kelimeleri (US-08). Liste gün içinde ilk istendiğinde seçilip saklanır; Home, Learn ve Quiz
 * aynı listeyi görür. Günün quizi bittikten sonra da aynı liste döner, böylece kelimeler tekrar çalışılabilir.
 */
class GetTodayWordsUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(progress: UserProgress): List<Word> =
        wordRepository.getOrCreateWordsForDay(timeProvider.today(), progress.level, progress.dailyGoal)
}
