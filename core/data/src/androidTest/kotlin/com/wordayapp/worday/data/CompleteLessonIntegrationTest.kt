package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.transaction.RoomTransactionRunner
import com.wordayapp.worday.data.repository.LessonSnapshotRepositoryImpl
import com.wordayapp.worday.data.repository.UserProgressRepositoryImpl
import com.wordayapp.worday.data.repository.WordRepositoryImpl
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonSnapshot
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.usecase.CompleteLessonUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ders sonuçlandırma: SM-2 + seri + transaction bütünlüğü, uçtan uca veri katmanında. */
@RunWith(AndroidJUnit4::class)
class CompleteLessonIntegrationTest {

    private lateinit var db: WordayDatabase
    private lateinit var time: FakeTimeProvider
    private lateinit var wordRepo: WordRepositoryImpl
    private lateinit var progressRepo: UserProgressRepositoryImpl
    private lateinit var snapshotRepo: LessonSnapshotRepositoryImpl
    private lateinit var transaction: RoomTransactionRunner
    private lateinit var completeLesson: CompleteLessonUseCase

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        time = FakeTimeProvider()
        wordRepo = WordRepositoryImpl(db.wordDao(), time)
        progressRepo = UserProgressRepositoryImpl(db.userProgressDao(), db.dailySessionDao(), db.wordDao(), time)
        snapshotRepo = LessonSnapshotRepositoryImpl(db.lessonSessionDao())
        transaction = RoomTransactionRunner(db)
        completeLesson = CompleteLessonUseCase(wordRepo, progressRepo, snapshotRepo, transaction, time)
        kotlinx.coroutines.runBlocking {
            db.insertTestWords((1..30).map { testWord(it) })
            progressRepo.getUserProgress().first()
        }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun todayWords() = wordRepo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)

    /** 5 aşamanın her birinde [wrongIds] yanlış, diğerleri doğru. */
    private fun answers(words: List<Word>, wrongIds: Set<Int>): LessonAnswers {
        var a = LessonAnswers()
        LessonStage.entries.forEach { stage -> words.forEach { a = a.record(stage, it.id, it.id !in wrongIds) } }
        return a
    }

    /** Dersin bitmiş hâlinin kaydı (uygulama kaydetme sırasında kapanmış gibi). */
    private fun finishedSnapshot(words: List<Word>, answers: LessonAnswers) = LessonSnapshot(
        day = time.today().toEpochDay(), wordIds = words.map { it.id }, stageOrder = LessonStage.entries,
        stageIndex = 4, exerciseIndex = 0, isReview = false, attempt = 0, pending = emptyMap(),
        answers = answers, isFinished = true,
    )

    @Test
    fun basariliDersSm2UygularVeErtesiGunYeniKelimelerGelir() = runTest {
        val words = todayWords()
        snapshotRepo.save(finishedSnapshot(words, LessonAnswers()))
        completeLesson(words, answers(words, wrongIds = words.take(2).map { it.id }.toSet())) // 40/50

        val updated = words.map { db.wordDao().getWordById(it.id)!! }
        assertTrue("Tüm kelimeler çalışılmış sayılır", updated.all { it.nextReviewDate > 0 })
        assertEquals("5 aşamada da yanlış yapılan 2 kelime öğrenilmemiş sayılır", 8, updated.count { it.repetitionCount == 1 })
        val progress = progressRepo.getUserProgress().first()
        assertEquals(1, progress.currentStreak)
        assertEquals(50, progress.totalAnswers)
        assertEquals(40, progress.totalCorrectAnswers)
        assertNull("Geçilen dersin yarıda kalma kaydı silinir", snapshotRepo.get())

        assertEquals("Ders bitince bugünün listesi aynı kalır (tekrar çalışma)",
            words.map { it.id }, todayWords().map { it.id })

        time.advanceDays(1)
        val next = todayWords().map { it.id }.toSet()
        assertTrue("Ertesi gün: atlanan kelime olmamalı ve eski kelimeler tekrar gelmemeli",
            next.intersect(words.map { it.id }.toSet()).isEmpty())
        assertEquals(10, next.size)
    }

    @Test
    fun basarisizDersKelimeleriDegistirmezAyniKelimelerKalir() = runTest {
        val before = todayWords()
        val failed = answers(before, wrongIds = before.drop(3).map { it.id }.toSet()) // 15/50
        snapshotRepo.save(finishedSnapshot(before, failed))
        completeLesson(before, failed)

        val after = todayWords()
        assertEquals(before.map { it.id }, after.map { it.id })
        assertTrue(after.all { it.nextReviewDate == 0L && it.repetitionCount == 0 })
        assertEquals(0, progressRepo.getUserProgress().first().currentStreak)
        assertNotNull("Kalınan ders kaydı durur: zayıf aşamalar sonra tekrar edilebilir", snapshotRepo.get())
    }

    @Test
    fun transactionIcindeHataOlursaHicbirDegisiklikKalmaz() = runTest {
        val words = todayWords()

        val result = runCatching {
            transaction {
                wordRepo.updateWords(words.map { it.copy(nextReviewDate = 123L, repetitionCount = 5) })
                error("Yazım ortasında çökme simülasyonu")
            }
        }

        assertTrue(result.isFailure)
        val reread = words.map { db.wordDao().getWordById(it.id)!! }
        assertTrue("Geri alınmalı (rollback)", reread.all { it.nextReviewDate == 0L && it.repetitionCount == 0 })
    }
}
