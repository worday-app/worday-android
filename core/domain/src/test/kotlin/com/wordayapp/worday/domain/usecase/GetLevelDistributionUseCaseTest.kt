package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.LevelProgress
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.WordRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Seviye dağılımı (US-23)")
class GetLevelDistributionUseCaseTest {

    private val wordRepository = mockk<WordRepository>()

    @Test
    fun `icerigi olan her seviye sirayla gelir, kelimesi olmayan seviye sifirdir`() = runTest {
        every { wordRepository.observeLevelProgress() } returns flowOf(
            listOf(
                LevelProgress(WordLevel.B1, total = 681, learned = 2, learning = 5),
                LevelProgress(WordLevel.A1, total = 801, learned = 12, learning = 30),
            )
        )

        val levels = GetLevelDistributionUseCase(wordRepository)().first()

        assertEquals(listOf(WordLevel.A1, WordLevel.A2, WordLevel.B1, WordLevel.B2, WordLevel.C1), levels.map { it.level })
        assertEquals(LevelProgress(WordLevel.A1, 801, 12, 30), levels[0])
        assertEquals(LevelProgress(WordLevel.A2, 0, 0, 0), levels[1])
        assertEquals(LevelProgress(WordLevel.B1, 681, 2, 5), levels[2])
    }

    @Test
    fun `oranlar toplama gore, bos seviyede sifir`() {
        val a1 = LevelProgress(WordLevel.A1, total = 800, learned = 200, learning = 100)
        assertEquals(0.25f, a1.learnedRatio)
        assertEquals(0.125f, a1.learningRatio)
        assertEquals(0f, LevelProgress(WordLevel.C1, 0, 0, 0).learnedRatio)
    }
}
