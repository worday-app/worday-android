package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import com.wordayapp.worday.domain.repository.WordRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("UpdateWordAfterQuizUseCase — SM-2 + Repository entegrasyonu")
class UpdateWordAfterQuizUseCaseTest {

    private lateinit var repository: WordRepository
    private lateinit var useCase: UpdateWordAfterQuizUseCase

    private fun word(id: Int, repetitionCount: Int = 0, intervalDays: Int = 1, easeFactor: Float = 2.5f) = Word(
        id = id,
        english = "word$id",
        turkish = "kelime$id",
        definition = "",
        level = WordLevel.A1,
        type = WordType.NOUN,
        ipa = "",
        exampleSentence1 = "",
        exampleSentence2 = "",
        repetitionCount = repetitionCount,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
    )

    @BeforeEach
    fun setUp() {
        repository = mockk()
        coEvery { repository.updateWord(any()) } just Runs
        coEvery { repository.updateWords(any()) } just Runs
        useCase = UpdateWordAfterQuizUseCase(repository)
    }

    @Test
    fun `dogru cevap SM-2 ile guncellenmis kelimeyi kaydeder ve dondurur`() = runTest {
        val captured = slot<Word>()
        coEvery { repository.updateWord(capture(captured)) } just Runs

        val result = useCase(word(id = 7, repetitionCount = 2, intervalDays = 6), isCorrect = true)

        coVerify(exactly = 1) { repository.updateWord(any()) }
        confirmVerified(repository)
        assertEquals(result, captured.captured)
        assertEquals(3, result.repetitionCount)
        assertEquals(15, result.intervalDays)
        assertTrue(result.isLearned)
    }

    @Test
    fun `yanlis cevap kelimeyi sifirlayarak kaydeder`() = runTest {
        val captured = slot<Word>()
        coEvery { repository.updateWord(capture(captured)) } just Runs

        useCase(word(id = 3, repetitionCount = 4, intervalDays = 40), isCorrect = false)

        with(captured.captured) {
            assertEquals(3, id)
            assertEquals(0, repetitionCount)
            assertEquals(1, intervalDays)
            assertFalse(isLearned)
        }
    }

    @Test
    fun `toplu guncelleme her kelimeyi kendi sonucuna gore tek seferde yazar`() = runTest {
        val captured = slot<List<Word>>()
        coEvery { repository.updateWords(capture(captured)) } just Runs

        useCase(
            listOf(
                word(id = 1) to true,
                word(id = 2, repetitionCount = 3, intervalDays = 15) to false,
                word(id = 3, repetitionCount = 1) to true,
            )
        )

        coVerify(exactly = 1) { repository.updateWords(any()) }
        coVerify(exactly = 0) { repository.updateWord(any()) }

        val byId = captured.captured.associateBy { it.id }
        assertEquals(3, byId.size)
        assertEquals(1, byId.getValue(1).repetitionCount)
        assertEquals(0, byId.getValue(2).repetitionCount)
        assertEquals(1, byId.getValue(2).intervalDays)
        assertEquals(6, byId.getValue(3).intervalDays)
    }

    @Test
    fun `bos liste ile toplu guncelleme bos liste yazar ve hata vermez`() = runTest {
        val captured = slot<List<Word>>()
        coEvery { repository.updateWords(capture(captured)) } just Runs

        useCase(emptyList())

        assertTrue(captured.captured.isEmpty())
    }

    @Test
    fun `ayni kelime ust uste yanlis bilinirse her seferinde ease factor duser`() = runTest {
        var w = word(id = 9)
        val expected = listOf(1.96f, 1.42f, 1.3f)

        expected.forEach { ef ->
            w = useCase(w, isCorrect = false)
            assertEquals(ef, w.easeFactor, 1e-4f)
        }
        coVerify(exactly = 3) { repository.updateWord(any()) }
    }

    @Test
    fun `repository hatasi cagirana iletilir`() = runTest {
        coEvery { repository.updateWord(any()) } throws IllegalStateException("DB yazılamadı")

        val result = runCatching { useCase(word(id = 1), isCorrect = true) }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }
}
