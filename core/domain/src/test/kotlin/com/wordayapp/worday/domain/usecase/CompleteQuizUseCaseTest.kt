package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import com.wordayapp.worday.domain.repository.TransactionRunner
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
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
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@DisplayName("CompleteQuizUseCase")
class CompleteQuizUseCaseTest {

    private val now = 1_765_000_000_000L
    private lateinit var wordRepository: WordRepository
    private lateinit var progressRepository: UserProgressRepository
    private var transactionCalls = 0
    private lateinit var useCase: CompleteQuizUseCase

    private val transaction = object : TransactionRunner {
        override suspend fun <T> invoke(block: suspend () -> T): T {
            transactionCalls++
            return block()
        }
    }
    private val time = object : TimeProvider {
        override fun nowMillis() = now
        override fun zone(): ZoneId = ZoneId.of("Europe/Istanbul")
    }

    private fun word(id: Int) = Word(
        id = id, english = "w$id", turkish = "k$id", definition = "", level = WordLevel.A1,
        type = WordType.NOUN, ipa = "", exampleSentence1 = "", exampleSentence2 = "",
    )

    @BeforeEach
    fun setUp() {
        wordRepository = mockk()
        progressRepository = mockk()
        coEvery { wordRepository.updateWords(any()) } just Runs
        coEvery { progressRepository.recordQuizResult(any(), any(), any()) } just Runs
        transactionCalls = 0
        useCase = CompleteQuizUseCase(wordRepository, progressRepository, transaction, time)
    }

    @Test
    fun `gecilen quizde SM-2 toplu uygulanir ve sonuc tek transactionda kaydedilir`() = runTest {
        val written = slot<List<Word>>()
        coEvery { wordRepository.updateWords(capture(written)) } just Runs
        val answers = (1..10).map { word(it) to (it <= 7) } // 7/10

        val result = useCase(answers)

        assertTrue(result.passed)
        assertEquals(1, transactionCalls)
        coVerifyOrder {
            wordRepository.updateWords(any())
            progressRepository.recordQuizResult(7, 10, true)
        }
        assertEquals(10, written.captured.size)
        val correctWord = written.captured.first { it.id == 1 }
        val wrongWord = written.captured.first { it.id == 10 }
        assertEquals(1, correctWord.repetitionCount)
        assertEquals(0, wrongWord.repetitionCount)
        // Enjekte edilen saat kullanılır (System.currentTimeMillis değil)
        assertEquals(now + TimeUnit.DAYS.toMillis(1), correctWord.nextReviewDate)
    }

    @Test
    fun `basarisiz quizde kelimeler degismez - tekrar dene ayni kelimeleri getirir`() = runTest {
        val answers = (1..10).map { word(it) to (it <= 5) } // 5/10

        val result = useCase(answers)

        assertFalse(result.passed)
        coVerify(exactly = 0) { wordRepository.updateWords(any()) }
        coVerify(exactly = 1) { progressRepository.recordQuizResult(5, 10, false) }
    }

    @Test
    fun `bos quiz hicbir sey yazmaz`() = runTest {
        val result = useCase(emptyList())

        assertFalse(result.passed)
        assertEquals(0, transactionCalls)
        coVerify(exactly = 0) { progressRepository.recordQuizResult(any(), any(), any()) }
    }

    @Test
    fun `kayit hatasi cagirana iletilir`() = runTest {
        coEvery { progressRepository.recordQuizResult(any(), any(), any()) } throws IllegalStateException("disk dolu")

        val outcome = runCatching { useCase(listOf(word(1) to true)) }

        assertTrue(outcome.exceptionOrNull() is IllegalStateException)
    }
}
