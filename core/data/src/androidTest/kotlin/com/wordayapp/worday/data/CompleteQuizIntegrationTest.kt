package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.transaction.RoomTransactionRunner
import com.wordayapp.worday.data.repository.UserProgressRepositoryImpl
import com.wordayapp.worday.data.repository.WordRepositoryImpl
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.usecase.CompleteQuizUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Quiz sonuçlandırma: SM-2 + seri + transaction bütünlüğü, uçtan uca veri katmanında. */
@RunWith(AndroidJUnit4::class)
class CompleteQuizIntegrationTest {

    private lateinit var db: WordayDatabase
    private lateinit var time: FakeTimeProvider
    private lateinit var wordRepo: WordRepositoryImpl
    private lateinit var progressRepo: UserProgressRepositoryImpl
    private lateinit var transaction: RoomTransactionRunner
    private lateinit var completeQuiz: CompleteQuizUseCase

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        time = FakeTimeProvider()
        wordRepo = WordRepositoryImpl(db.wordDao(), time)
        progressRepo = UserProgressRepositoryImpl(db.userProgressDao(), db.dailySessionDao(), db.wordDao(), time)
        transaction = RoomTransactionRunner(db)
        completeQuiz = CompleteQuizUseCase(wordRepo, progressRepo, transaction, time)
        kotlinx.coroutines.runBlocking {
            db.insertTestWords((1..30).map { testWord(it) })
            progressRepo.getUserProgress().first()
        }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun todayWords() = wordRepo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)

    @Test
    fun basariliQuizSm2UygularVeErtesiGunYeniKelimelerGelir() = runTest {
        val words = todayWords()
        completeQuiz(words.mapIndexed { i, w -> w to (i < 8) })

        val updated = words.map { db.wordDao().getWordById(it.id)!! }
        assertTrue("Tüm kelimeler çalışılmış sayılır", updated.all { it.nextReviewDate > 0 })
        assertEquals(8, updated.count { it.repetitionCount == 1 })
        assertEquals(1, progressRepo.getUserProgress().first().currentStreak)

        assertEquals("Quiz bitince bugünün listesi aynı kalır (tekrar çalışma)",
            words.map { it.id }, todayWords().map { it.id })

        time.advanceDays(1)
        val next = todayWords().map { it.id }.toSet()
        assertTrue("Ertesi gün: atlanan kelime olmamalı ve eski kelimeler tekrar gelmemeli",
            next.intersect(words.map { it.id }.toSet()).isEmpty())
        assertEquals(10, next.size)
    }

    @Test
    fun basarisizQuizKelimeleriDegistirmezTekrarDeneAyniKelimeleriGetirir() = runTest {
        val before = todayWords()
        completeQuiz(before.mapIndexed { i, w -> w to (i < 3) })

        val after = todayWords()
        assertEquals(before.map { it.id }, after.map { it.id })
        assertTrue(after.all { it.nextReviewDate == 0L && it.repetitionCount == 0 })
        assertEquals(0, progressRepo.getUserProgress().first().currentStreak)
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
