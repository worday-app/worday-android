package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Tekrar zamanı gelmiş kelimeler. "Şimdi" akış kurulurken bir kez alınmaz: her [REFRESH_MS]'de yeniden sorgulanır,
 * böylece uygulama açıkken zamanı gelen kelimeler de listeye düşer. Kelimeler güncellenince (ör. tekrar bitince)
 * liste hemen yenilenir.
 */
class GetWordsDueForReviewUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<Word>> =
        flow {
            while (true) {
                emit(timeProvider.nowMillis())
                delay(REFRESH_MS)
            }
        }.flatMapLatest { now -> wordRepository.getWordsDueForReview(now) }

    companion object {
        const val REFRESH_MS = 5 * 60 * 1000L
    }
}
