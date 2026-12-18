package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.repository.WordRepositoryImpl
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Günlük kelime havuzu, tekrar listesi ve kaydetme — gerçek Room veritabanı üzerinde. */
@RunWith(AndroidJUnit4::class)
class WordRepositoryTest {

    private lateinit var db: WordayDatabase
    private lateinit var time: FakeTimeProvider
    private lateinit var repo: WordRepositoryImpl

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        time = FakeTimeProvider()
        repo = WordRepositoryImpl(db.wordDao(), time)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun gununKelimeleriSadeceHicCalisilmamisVeDogruSeviyedekilerdir() = runTest {
        val studied = time.nowMillis() + TimeUnit.DAYS.toMillis(3)
        db.insertTestWords(
            (1..20).map { testWord(it, level = "A1", nextReviewDate = if (it <= 5) studied else 0L) } +
                (21..30).map { testWord(it, level = "B1") }
        )

        val today = repo.getDailyWords(WordLevel.A1, 10).first()

        assertEquals(10, today.size)
        assertTrue(today.all { it.level == WordLevel.A1 && it.nextReviewDate == 0L })
        assertTrue("Çalışılmış kelimeler (1–5) gelmemeli", today.none { it.id <= 5 })
    }

    @Test
    fun gununKelimeleriKararlidirVeYarinlaCakismaz() = runTest {
        db.insertTestWords((1..30).map { testWord(it) })

        val first = repo.getDailyWords(WordLevel.A1, 10, 0).first().map { it.id }
        val again = repo.getDailyWords(WordLevel.A1, 10, 0).first().map { it.id }
        val tomorrow = repo.getDailyWords(WordLevel.A1, 10, 10).first().map { it.id }

        assertEquals("Aynı gün içinde liste değişmemeli", first, again)
        assertTrue("Bugün ve yarın ortak kelime içermemeli", first.intersect(tomorrow.toSet()).isEmpty())
    }

    @Test
    fun yanlisBilinenKelimeTekrarListesineDuser() = runTest {
        val past = time.nowMillis() - TimeUnit.HOURS.toMillis(1)
        val future = time.nowMillis() + TimeUnit.DAYS.toMillis(5)
        db.insertTestWords(
            listOf(
                testWord(1, repetitionCount = 0, nextReviewDate = past),   // yanlış bilinmiş, zamanı gelmiş
                testWord(2, repetitionCount = 2, nextReviewDate = past),   // doğru bilinmiş, zamanı gelmiş
                testWord(3, repetitionCount = 2, nextReviewDate = future), // henüz değil
                testWord(4),                                               // hiç çalışılmamış
            )
        )

        val due = repo.getWordsDueForReview().first().map { it.id }.toSet()
        assertEquals(setOf(1, 2), due)
    }

    @Test
    fun kaydetmeVeKaldirmaKelimeDefteriniGunceller() = runTest {
        db.insertTestWords((1..3).map { testWord(it) })

        repo.saveWord(2)
        assertEquals(listOf(2), repo.getSavedWords().first().map { it.id })

        repo.unsaveWord(2)
        assertTrue(repo.getSavedWords().first().isEmpty())
    }

    @Test
    fun quizSonucuKelimeDefteriTercihiniEzmez() = runTest {
        db.insertTestWords((1..3).map { testWord(it) })
        val beforeQuiz = repo.getWordById(2)!!          // quiz bu kopyayla başladı (isSaved = false)

        repo.saveWord(2)                                // quiz sürerken kullanıcı kelimeyi kaydetti
        repo.updateWords(listOf(beforeQuiz.copy(repetitionCount = 1, nextReviewDate = time.nowMillis())))

        val after = repo.getWordById(2)!!
        assertTrue("Kaydetme korunmalı", after.isSaved)
        assertEquals(1, after.repetitionCount)
    }

    @Test
    fun kaydetmeSm2DurumunuDegistirmez() = runTest {
        val due = time.nowMillis() + TimeUnit.DAYS.toMillis(6)
        db.insertTestWords(listOf(testWord(1, repetitionCount = 2, nextReviewDate = due)))

        repo.saveWord(1)
        repo.unsaveWord(1)

        val word = repo.getWordById(1)!!
        assertEquals(2, word.repetitionCount)
        assertEquals(due, word.nextReviewDate)
    }

    @Test
    fun bilinmeyenSeviyeVeTurDegerleriCokmeyeYolAcmaz() = runTest {
        db.insertTestWords(listOf(testWord(1, level = "Z9", type = "EXCLAMATION")))

        val word = repo.getWordById(1)!!
        assertEquals(WordLevel.A1, word.level)
        assertEquals(WordType.OTHER, word.type)
    }
}
