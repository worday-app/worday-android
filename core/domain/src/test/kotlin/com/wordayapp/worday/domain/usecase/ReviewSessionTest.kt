package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonSession
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.lesson.ReviewRules
import com.wordayapp.worday.domain.lesson.TypeExercise
import com.wordayapp.worday.domain.lesson.lessonWord
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@DisplayName("Tekrar oturumu (US-07)")
class ReviewSessionTest {

    private var now = 1_765_000_000_000L
    private val day = TimeUnit.DAYS.toMillis(1)
    private val time = object : TimeProvider {
        override fun nowMillis() = now
        override fun zone(): ZoneId = ZoneId.of("Europe/Istanbul")
    }
    private val wordRepository = mockk<WordRepository> { coEvery { updateWords(any()) } just Runs }

    /** Daha önce iki kez doğru bilinmiş, tekrar zamanı gelmiş kelime (aralık 6 gün). */
    private fun dueWord(id: Int, level: WordLevel = WordLevel.A1): Word =
        lessonWord(id).copy(level = level, repetitionCount = 2, intervalDays = 6, nextReviewDate = now - day)

    @Test
    fun `kurallar - Hatirla ve Yaz, en fazla 20 kelime, yanlis varsa yarin`() {
        assertEquals(listOf(LessonStage.RECALL, LessonStage.TYPE), ReviewRules.STAGES)
        assertEquals(20, ReviewRules.MAX_WORDS)
        assertEquals(5, ReviewRules.sm2Quality(0))
        assertEquals(2, ReviewRules.sm2Quality(1))
        assertEquals(2, ReviewRules.sm2Quality(2))
    }

    @Test
    fun `hazirlik - en gecikmis 20 kelime ve her seviyeden celdirici`() = runTest {
        val words = listOf(dueWord(1, WordLevel.A1), dueWord(2, WordLevel.B1))
        coEvery { wordRepository.getReviewBatch(now, 40) } returns words
        coEvery { wordRepository.getDistractorCandidates(WordLevel.A1, any(), any()) } returns
            listOf(lessonWord(1)) + (10..15).map { lessonWord(it) }
        coEvery { wordRepository.getDistractorCandidates(WordLevel.B1, any(), any()) } returns
            (20..25).map { lessonWord(it).copy(level = WordLevel.B1) }

        val prepared = PrepareReviewUseCase(wordRepository, time)()

        assertEquals(listOf(1, 2), prepared.words.map { it.id })
        assertTrue(prepared.candidates.none { it.id in setOf(1, 2) }, "Tekrar kelimesi kendine çeldirici olmaz")
        assertEquals(setOf(WordLevel.A1, WordLevel.B1), prepared.candidates.map { it.level }.toSet())

        // Oturum yalnızca Hatırla + Yaz
        var session = LessonSession.start(prepared.words, prepared.candidates, prepared.builder, ReviewRules.STAGES)
        val stages = mutableListOf<LessonStage>()
        while (!session.isFinished) {
            stages += session.stage
            val exercise = session.current!!
            session = session.answer(exercise.words.first().id, true).next()
        }
        assertEquals(listOf(LessonStage.RECALL, LessonStage.RECALL, LessonStage.TYPE, LessonStage.TYPE), stages)
        assertTrue(session.result.passed)
    }

    @Test
    fun `hazirlik - ayni Ingilizce kelimeden tek kayit, en fazla 20`() = runTest {
        val back1 = dueWord(1).copy(english = "back", turkish = "geri")
        val back2 = dueWord(2).copy(english = "Back", turkish = "arka")
        val others = (3..30).map { dueWord(it) }
        coEvery { wordRepository.getReviewBatch(now, 40) } returns listOf(back1, back2) + others
        coEvery { wordRepository.getDistractorCandidates(any(), any(), any()) } returns emptyList()

        val prepared = PrepareReviewUseCase(wordRepository, time)()

        assertEquals(20, prepared.words.size)
        assertEquals(listOf(1, 3), prepared.words.take(2).map { it.id }, "En gecikmiş kayıt kalır, ikinci 'back' atlanır")
    }

    @Test
    fun `hazirlik - zamani gelen kelime yoksa bos`() = runTest {
        coEvery { wordRepository.getReviewBatch(any(), any()) } returns emptyList()
        val prepared = PrepareReviewUseCase(wordRepository, time)()
        assertTrue(prepared.words.isEmpty())
    }

    @Test
    fun `bitis - gecme siniri yok, her kelime kendi sonucuyla guncellenir`() = runTest {
        val words = (1..5).map { dueWord(it) }
        var answers = LessonAnswers()
        // 1–4 iki aşamada da doğru; 5 Yaz'da yanlış. Toplam %90 ama 5 yine de yarın sorulmalı.
        words.forEach { answers = answers.record(LessonStage.RECALL, it.id, true) }
        words.forEach { answers = answers.record(LessonStage.TYPE, it.id, it.id != 5) }

        val updated = slot<List<Word>>()
        coEvery { wordRepository.updateWords(capture(updated)) } just Runs
        CompleteReviewUseCase(wordRepository, time)(words, answers)

        val byId = updated.captured.associateBy { it.id }
        assertEquals(5, byId.size)
        (1..4).forEach { id ->
            assertTrue(byId.getValue(id).intervalDays > 6, "Doğru bilinen kelimenin aralığı uzar")
            assertEquals(3, byId.getValue(id).repetitionCount)
        }
        val forgotten = byId.getValue(5)
        assertEquals(0, forgotten.repetitionCount)
        assertEquals(now + day, forgotten.nextReviewDate, "Unutulan kelime yarın tekrar sorulur")
    }

    @Test
    fun `bitis - kotu sonucta da kaydedilir, cevaplanmayan kelime degismez`() = runTest {
        val words = (1..3).map { dueWord(it) }
        var answers = LessonAnswers()
        answers = answers.record(LessonStage.RECALL, 1, false)
        answers = answers.record(LessonStage.RECALL, 2, false)

        val updated = slot<List<Word>>()
        coEvery { wordRepository.updateWords(capture(updated)) } just Runs
        val result = CompleteReviewUseCase(wordRepository, time)(words, answers)

        assertEquals(0, result.correct)
        assertEquals(listOf(1, 2), updated.captured.map { it.id })
        assertTrue(updated.captured.all { it.nextReviewDate == now + day })
    }

    @Test
    fun `bitis - hic cevap yoksa veritabanina yazilmaz`() = runTest {
        CompleteReviewUseCase(wordRepository, time)(listOf(dueWord(1)), LessonAnswers())
        coVerify(exactly = 0) { wordRepository.updateWords(any()) }
    }

    @Test
    fun `zamani gelenler - simdi her yenilemede tekrar alinir`() = runTest {
        val asked = mutableListOf<Long>()
        every { wordRepository.getWordsDueForReview(any()) } answers {
            asked += firstArg<Long>()
            flowOf(emptyList())
        }
        val useCase = GetWordsDueForReviewUseCase(wordRepository, time)

        useCase().first()
        now += 1_000
        // Sanal zamanda iki yenileme: her birinde güncel "şimdi"
        useCase().take(2).toList()

        assertEquals(listOf(now - 1_000, now, now), asked)
    }

    @Test
    fun `zamani gelenler - ayni Ingilizce kelimenin kayitlari tek kelime sayilir (US-24)`() = runTest {
        // "back" isim ve zarf olarak iki kayıt: Home ve Stats ikisini tek kelime saymalı, en gecikmiş kayıt kalır
        val words = listOf(
            dueWord(1).copy(english = "back", nextReviewDate = now - 3 * day),
            dueWord(2).copy(english = "word2"),
            dueWord(3).copy(english = " Back "),
        )
        every { wordRepository.getWordsDueForReview(any()) } returns flowOf(words)

        val due = GetWordsDueForReviewUseCase(wordRepository, time)().first()

        assertEquals(listOf(1, 2), due.map { it.id })
    }

    @Test
    fun `yaz asamasi tanimdan kelimeyi sorar`() {
        val words = listOf(dueWord(1))
        val session = LessonSession.start(words, emptyList(), com.wordayapp.worday.domain.lesson.LessonBuilder(1), listOf(LessonStage.TYPE))
        assertTrue(session.current is TypeExercise)
    }
}
