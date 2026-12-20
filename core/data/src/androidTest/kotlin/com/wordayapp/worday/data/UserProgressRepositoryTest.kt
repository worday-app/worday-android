package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.data.repository.UserProgressRepositoryImpl
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.time.startOfTodayMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Seri, sayaçlar ve günlük oturum kayıtları — gerçek Room veritabanı üzerinde. */
@RunWith(AndroidJUnit4::class)
class UserProgressRepositoryTest {

    private lateinit var db: WordayDatabase
    private lateinit var time: FakeTimeProvider
    private lateinit var repo: UserProgressRepositoryImpl

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        time = FakeTimeProvider()
        repo = UserProgressRepositoryImpl(db.userProgressDao(), db.dailySessionDao(), db.wordDao(), time)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun progress() = repo.getUserProgress().first()
    private suspend fun stored() = db.userProgressDao().getProgress()!!

    @Test
    fun ilkAcilistaVarsayilanKayitOlusur() = runTest {
        val p = progress()
        assertEquals(WordLevel.A1, p.level)
        assertEquals(0, p.currentStreak)
        assertEquals(10, p.dailyGoal)
    }

    @Test
    fun ilkBasariliQuizSeriyi1YaparVeSayaclariGunceller() = runTest {
        progress()
        repo.recordQuizResult(correct = 8, total = 10, passed = true)

        val p = progress()
        assertEquals(1, p.currentStreak)
        assertEquals(1, p.longestStreak)
        assertEquals(10, p.totalAnswers)
        assertEquals(8, p.totalCorrectAnswers)
    }

    @Test
    fun ardisikGunlerdeSeriArtar() = runTest {
        progress()
        repo.recordQuizResult(8, 10, true)
        time.advanceDays(1)
        repo.recordQuizResult(9, 10, true)
        time.advanceDays(1)
        repo.recordQuizResult(7, 10, true)

        assertEquals(3, progress().currentStreak)
        assertEquals(3, progress().longestStreak)
    }

    @Test
    fun ayniGunIkiBasariSeriyiIkiKezArtirmazVeTekOturumKaydiTutulur() = runTest {
        progress()
        repo.recordQuizResult(4, 10, false) // kaldı
        repo.recordQuizResult(8, 10, true)  // geçti
        repo.recordQuizResult(10, 10, true) // aynı gün tekrar

        assertEquals(1, progress().currentStreak)
        val sessions = repo.getDailySessions().first()
        assertEquals("Gün başına tek kayıt", 1, sessions.size)
        assertTrue(sessions.single().isCompleted)
        assertEquals("Oturum tarihi gün başına normalize edilir", time.startOfTodayMillis(), sessions.single().date)
        assertEquals(30, progress().totalAnswers)
        assertEquals(22, progress().totalCorrectAnswers)
    }

    @Test
    fun gunKacirilincaSeriOkumaAnindaSifirGorunurEnIyiSeriKorunur() = runTest {
        progress()
        repeat(4) { repo.recordQuizResult(8, 10, true); time.advanceDays(1) }
        time.advanceDays(2) // son tamamlamadan 3 gün sonra

        assertEquals("Kullanıcı 0 görür (worker çalışmasa bile)", 0, progress().currentStreak)
        assertEquals(4, progress().longestStreak)
        assertEquals("DB henüz yazılmadı", 4, stored().currentStreak)

        repo.refreshStreak()
        assertEquals(0, stored().currentStreak)
        assertEquals(4, stored().longestStreak)
    }

    @Test
    fun gunKacirildiktanSonraYeniSeri1denBaslar() = runTest {
        progress()
        repeat(5) { repo.recordQuizResult(8, 10, true); time.advanceDays(1) }
        time.advanceDays(10)
        repo.recordQuizResult(8, 10, true)

        assertEquals(1, progress().currentStreak)
        assertEquals(5, progress().longestStreak)
    }

    @Test
    fun dunTamamlandiysaSeriBugunHalaKorunur() = runTest {
        progress()
        repo.recordQuizResult(8, 10, true)
        time.advanceDays(1)

        repo.refreshStreak()
        assertEquals(1, progress().currentStreak)
        assertEquals(1, stored().currentStreak)
    }

    @Test
    fun basarisizQuizSeriyiVeTamamlanmaTarihiniDegistirmez() = runTest {
        progress()
        repo.recordQuizResult(3, 10, false)

        val s = stored()
        assertEquals(0, s.currentStreak)
        assertEquals(0L, s.lastQuizCompletedDate)
        assertEquals(10, s.totalAnswers)
        assertFalse(repo.getDailySessions().first().single().isCompleted)
    }

    @Test
    fun icerigiOlmayanC2SeviyesiC1eCekilir() = runTest {
        db.userProgressDao().insertOrReplace(UserProgressEntity(level = "C2"))
        assertEquals(WordLevel.C1, progress().level)
    }

    @Test
    fun ogrenilenKelimeSayisiVeritabanindanCanliHesaplanir() = runTest {
        db.insertTestWords((1..5).map { testWord(it, isLearned = it <= 3, repetitionCount = 3) })
        assertEquals(3, progress().totalWordsLearned)
    }

    @Test
    fun eskiSurumdeki20KelimeHedefi15eCekilir() = runTest {
        db.userProgressDao().insertOrReplace(
            UserProgressEntity(dailyGoal = 20)
        )
        assertEquals(15, repo.getUserProgress().first().dailyGoal)
    }
}
