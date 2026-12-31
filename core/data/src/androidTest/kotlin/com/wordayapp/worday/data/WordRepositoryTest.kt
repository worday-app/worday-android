package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.repository.WordRepositoryImpl
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import com.wordayapp.worday.domain.time.today
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        repo = WordRepositoryImpl(db.wordDao())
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

        val today = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)

        assertEquals(10, today.size)
        assertTrue(today.all { it.level == WordLevel.A1 && it.nextReviewDate == 0L })
        assertTrue("Çalışılmış kelimeler (1–5) gelmemeli", today.none { it.id <= 5 })
    }

    @Test
    fun seviyeDagilimiKelimeBazindaVeEnDusukSeviyedeSayar() = runTest {
        val studied = time.nowMillis() + TimeUnit.DAYS.toMillis(3)
        db.insertTestWords(
            listOf(
                // "back" A1 ve B2'de: tek kelime, A1'de sayılır; B2 kaydı öğrenilmiş → A1'de öğrenilen
                testWord(1, level = "A1", english = "back", type = "NOUN"),
                testWord(2, level = "B2", english = "Back", type = "VERB", nextReviewDate = studied, repetitionCount = 3, isLearned = true),
                // "help" iki tür, çalışılmış ama öğrenilmemiş → öğreniliyor
                testWord(3, level = "A1", english = "help", type = "NOUN", nextReviewDate = studied, repetitionCount = 1),
                testWord(4, level = "A1", english = "help", type = "VERB"),
                testWord(5, level = "A1", english = "white"),
                testWord(6, level = "A2", english = "travel"),
                testWord(7, level = "B2", english = "pursue"),
            )
        )

        val levels = repo.observeLevelProgress().first().associateBy { it.level }

        assertEquals(setOf(WordLevel.A1, WordLevel.A2, WordLevel.B2), levels.keys)
        assertEquals("back, help, white", 3, levels.getValue(WordLevel.A1).total)
        assertEquals(1, levels.getValue(WordLevel.A1).learned)
        assertEquals(1, levels.getValue(WordLevel.A1).learning)
        assertEquals(1, levels.getValue(WordLevel.A2).total)
        assertEquals("pursue yalnız; back A1'de sayıldı", 1, levels.getValue(WordLevel.B2).total)
        assertEquals(0, levels.getValue(WordLevel.B2).learned)
    }

    @Test
    fun gununKelimeleriKararlidirVeYarinlaCakismaz() = runTest {
        db.insertTestWords((1..30).map { testWord(it) })

        val first = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10).map { it.id }
        val again = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10).map { it.id }
        val tomorrow = repo.getUpcomingWords(time.today(), WordLevel.A1, 10).map { it.id }

        assertEquals("Aynı gün içinde liste değişmemeli", first, again)
        assertEquals(10, tomorrow.size)
        assertTrue("Bugün ve yarın ortak kelime içermemeli", first.intersect(tomorrow.toSet()).isEmpty())
    }

    @Test
    fun quizBittiktenSonraBugununKelimeleriKaybolmaz() = runTest {
        db.insertTestWords((1..30).map { testWord(it) })
        val today = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)

        // Quiz: tüm kelimeler çalışıldı (yeni kelime havuzundan çıktılar)
        repo.updateWords(today.map { it.copy(repetitionCount = 1, nextReviewDate = time.nowMillis() + 1) })

        val again = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)
        assertEquals(today.map { it.id }, again.map { it.id })
        assertTrue("Güncel SM-2 durumu okunur", again.all { it.repetitionCount == 1 })
        assertTrue("Önizleme bugünün kelimelerini içermez",
            repo.getUpcomingWords(time.today(), WordLevel.A1, 10).none { w -> today.any { it.id == w.id } })
    }

    @Test
    fun calisilmayanGununKelimeleriErtesiGuneDevreder() = runTest {
        db.insertTestWords((1..30).map { testWord(it) })
        val yesterday = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10).map { it.id }

        time.advanceDays(1) // dün kartlara bakıldı ama quiz yapılmadı
        val today = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10).map { it.id }

        assertEquals("Çalışılmamış kelimeler atlanmaz, aynı liste gelir", yesterday, today)
    }

    @Test
    fun gunIcindeHedefDegisseDeListeSabitKalir() = runTest {
        db.insertTestWords((1..30).map { testWord(it) })
        val ten = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)
        val stillTen = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 20)
        assertEquals(ten.map { it.id }, stillTen.map { it.id })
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

        val due = repo.getWordsDueForReview(time.nowMillis()).first().map { it.id }.toSet()
        assertEquals(setOf(1, 2), due)
    }

    @Test
    fun tekrarOturumuEnGecikmisKelimelerleSinirliGelir() = runTest {
        val now = time.nowMillis()
        val hour = TimeUnit.HOURS.toMillis(1)
        db.insertTestWords(
            listOf(
                testWord(1, repetitionCount = 1, nextReviewDate = now - 1 * hour),
                testWord(2, repetitionCount = 1, nextReviewDate = now - 5 * hour), // en gecikmiş
                testWord(3, repetitionCount = 1, nextReviewDate = now - 3 * hour),
                testWord(4, repetitionCount = 1, nextReviewDate = now + hour),     // henüz değil
                testWord(5),                                                       // hiç çalışılmamış
            )
        )

        assertEquals(listOf(2, 3), repo.getReviewBatch(now, limit = 2).map { it.id })
        assertEquals(listOf(2, 3, 1), repo.getReviewBatch(now, limit = 20).map { it.id })
        // Bir saat sonra 4 de gelir: "şimdi" her sorguda yeniden verilir
        assertEquals(listOf(2, 3, 1, 4), repo.getReviewBatch(now + 2 * hour, limit = 20).map { it.id })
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
    fun ayniIngilizceKelimeAyniGunIkiKezGelmez() = runTest {
        // Katalogda "advance" üç türde ayrı kayıt (US-41); seviyede başka 2 kelime var
        db.insertTestWords(
            listOf(testWord(1, english = "advance"), testWord(2, english = "advance"), testWord(3, english = "Advance")) +
                listOf(testWord(4), testWord(5))
        )
        val today = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 10)
        assertEquals("Hedef 10 ama farklı kelime 3 tane", 3, today.size)
        assertEquals(1, today.count { it.english.equals("advance", ignoreCase = true) })
        assertTrue("Önizleme bugünkü kelimenin diğer kayıtlarını göstermez",
            repo.getUpcomingWords(time.today(), WordLevel.A1, 10).isEmpty())
    }

    @Test
    fun birAnlamiCalisilmisKelimeYeniKelimeOlarakTekrarGelmez() = runTest {
        val studied = time.nowMillis() + TimeUnit.DAYS.toMillis(2)
        db.insertTestWords(
            listOf(testWord(1, english = "light", nextReviewDate = studied), testWord(2, english = "light")) +
                (3..12).map { testWord(it) }
        )
        val ids = repo.getOrCreateWordsForDay(time.today(), WordLevel.A1, 20).map { it.id }
        assertFalse(2 in ids)
        assertEquals((3..12).toList(), ids.sorted())
    }

    @Test
    fun celdiriciAdaylariAyniSeviyedenVeTekrarlanabilir() = runTest {
        db.insertTestWords((1..40).map { testWord(it, level = if (it <= 30) "A1" else "B1") })
        val a = repo.getDistractorCandidates(WordLevel.A1, seed = 7, limit = 10).map { it.id }
        val b = repo.getDistractorCandidates(WordLevel.A1, seed = 7, limit = 10).map { it.id }
        val c = repo.getDistractorCandidates(WordLevel.A1, seed = 8, limit = 10).map { it.id }
        assertEquals(a, b)
        assertTrue(a.all { it <= 30 })
        assertTrue("Farklı gün farklı adaylar", a != c)
    }

    @Test
    fun bilinmeyenSeviyeVeTurDegerleriCokmeyeYolAcmaz() = runTest {
        db.insertTestWords(listOf(testWord(1, level = "Z9", type = "EXCLAMATION")))

        val word = repo.getWordById(1)!!
        assertEquals(WordLevel.A1, word.level)
        assertEquals(WordType.OTHER, word.type)
    }
}
