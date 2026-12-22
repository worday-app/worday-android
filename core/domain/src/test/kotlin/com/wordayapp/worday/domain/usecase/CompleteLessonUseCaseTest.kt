package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.lesson.lessonWord
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.LessonSnapshotRepository
import com.wordayapp.worday.domain.repository.TransactionRunner
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@DisplayName("CompleteLessonUseCase")
class CompleteLessonUseCaseTest {

    private val now = 1_765_000_000_000L
    private val wordRepository = mockk<WordRepository> { coEvery { updateWords(any()) } just Runs }
    private val progressRepository = mockk<UserProgressRepository> {
        coEvery { recordLessonResult(any(), any(), any(), any()) } just Runs
    }
    private val snapshotRepository = mockk<LessonSnapshotRepository> { coEvery { clear() } just Runs }
    private var transactionCalls = 0
    private val transaction = object : TransactionRunner {
        override suspend fun <T> invoke(block: suspend () -> T): T { transactionCalls++; return block() }
    }
    private val time = object : TimeProvider {
        override fun nowMillis() = now
        override fun zone(): ZoneId = ZoneId.of("Europe/Istanbul")
    }
    private val useCase = CompleteLessonUseCase(wordRepository, progressRepository, snapshotRepository, transaction, time)
    private val words = (1..10).map { lessonWord(it) }

    /** Kelime 1 hiç yanlış yapmaz, kelime 2 her aşamada yanlış yapar, diğerleri [othersCorrect] aşamada doğru. */
    private fun answers(othersCorrect: Int): LessonAnswers {
        var a = LessonAnswers()
        LessonStage.entries.forEachIndexed { i, stage ->
            words.forEach { w ->
                val correct = when (w.id) { 1 -> true; 2 -> false; else -> i < othersCorrect }
                a = a.record(stage, w.id, correct)
            }
        }
        return a
    }

    @Test
    fun `gecince SM-2 kelime basina yanlis sayisina gore uygulanir`() = runTest {
        val written = slot<List<Word>>()
        coEvery { wordRepository.updateWords(capture(written)) } just Runs

        val result = useCase(words, answers(othersCorrect = 4)) // 5 + 0 + 8×4 = 37/50

        assertTrue(result.passed)
        val byId = written.captured.associateBy { it.id }
        assertEquals(10, byId.size)
        assertEquals(1, byId.getValue(1).repetitionCount)                        // not 5: öğrenildi
        assertEquals(now + TimeUnit.DAYS.toMillis(1), byId.getValue(1).nextReviewDate)
        assertEquals(0, byId.getValue(2).repetitionCount)                        // not 2: öğrenilemedi
        assertEquals(now + TimeUnit.DAYS.toMillis(1), byId.getValue(2).nextReviewDate) // ertesi gün tekrar
        assertTrue(byId.getValue(1).easeFactor > byId.getValue(3).easeFactor)     // 0 yanlış > 1 yanlış
        coVerify { progressRepository.recordLessonResult(37, 50, true, 10) }
        coVerify(exactly = 1) { snapshotRepository.clear() } // yarıda kalma kaydı da silinir
        assertEquals(1, transactionCalls)
    }

    @Test
    fun `kalinca SM-2 uygulanmaz ama deneme kaydedilir`() = runTest {
        val result = useCase(words, answers(othersCorrect = 2)) // 5 + 0 + 8×2 = 21/50

        assertFalse(result.passed)
        coVerify(exactly = 0) { wordRepository.updateWords(any()) }
        coVerify { progressRepository.recordLessonResult(21, 50, false, 10) }
        coVerify(exactly = 0) { snapshotRepository.clear() }
    }

    @Test
    fun `cevap yoksa hicbir sey yazilmaz`() = runTest {
        val result = useCase(words, LessonAnswers())
        assertEquals(0, result.total)
        assertEquals(0, transactionCalls)
        coVerify(exactly = 0) { progressRepository.recordLessonResult(any(), any(), any(), any()) }
    }
}
