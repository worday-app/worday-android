package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.placement.LoanwordRule
import com.wordayapp.worday.domain.placement.PlacementTest
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import javax.inject.Inject
import kotlin.random.Random

/**
 * Seviye testini hazırlar: her seviyeden geniş bir kelime havuzu (sorular ve aynı seviyeden çeldiriciler).
 * Türkçeye geçmiş kelimeler ([LoanwordRule]) ve aynı İngilizcenin tekrarları ayıklanır.
 * Her açılışta farklı kelimeler gelir (tohum: şu an).
 */
class StartPlacementTestUseCase @Inject constructor(
    private val wordRepository: WordRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(): PlacementTest {
        val seed = timeProvider.nowMillis()
        val pools = WordLevel.WITH_CONTENT.associateWith { level ->
            wordRepository.getDistractorCandidates(level, seed, POOL_SIZE)
                .filter { it.english.isNotBlank() && it.turkish.isNotBlank() }
                .filterNot { LoanwordRule.isLoanword(it.english, it.turkish) }
                .distinctBy { TextRules.key(it.english) }
                .shuffled(Random(seed + level.ordinal))
        }
        return PlacementTest.start(pools, seed)
    }

    private companion object {
        /** Bir seviyeden en fazla ~15 soru sorulur; geri kalanı aynı türden çeldirici bulmak için. */
        const val POOL_SIZE = 200
    }
}
