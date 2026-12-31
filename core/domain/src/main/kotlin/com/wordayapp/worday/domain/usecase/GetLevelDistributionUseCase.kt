package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.LevelProgress
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.WordRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Stats'taki seviye dağılımı (US-23): içeriği olan her seviye ([WordLevel.WITH_CONTENT]) sırayla, kelimesi
 * hiç olmasa bile döner. Kelimeler çalışıldıkça yeniden yayınlanır.
 */
class GetLevelDistributionUseCase @Inject constructor(
    private val wordRepository: WordRepository,
) {
    operator fun invoke(): Flow<List<LevelProgress>> =
        wordRepository.observeLevelProgress().map { rows ->
            val byLevel = rows.associateBy { it.level }
            WordLevel.WITH_CONTENT.map { level -> byLevel[level] ?: LevelProgress(level, total = 0, learned = 0, learning = 0) }
        }
}
