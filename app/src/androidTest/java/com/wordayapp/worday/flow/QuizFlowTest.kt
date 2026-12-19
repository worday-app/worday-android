package com.wordayapp.worday.flow

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * Quiz akışı uçtan uca: önce başarısız, "Tekrar dene" ile aynı kelimeler, sonra başarılı;
 * en sonda günün kelimeleriyle pratik quiz (kaydedilmez).
 * Uygulama gerçekten açılır; dokunuşlar ve ekran kontrolleri Compose test API'si ile yapılır.
 */
@HiltAndroidTest
class QuizFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var progressDao: UserProgressDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    private val words = uiTestWords()
    private val englishToTurkish = words.associate { it.english to it.turkish }

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.setOnboardingCompleted()
            wordDao.insertWords(words)
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitForText("Quiz")
    }

    /** Quizi oynar; ilk [correctCount] soruyu doğru, kalanını yanlış cevaplar. Sorulma sırasını döner. */
    private fun playQuiz(correctCount: Int): List<String> {
        val asked = mutableListOf<String>()
        repeat(10) { index ->
            compose.waitUntil(10_000) { englishToTurkish.keys.any { it !in asked && compose.exists(it) } }
            val english = englishToTurkish.keys.first { it !in asked && compose.exists(it) }
            asked += english

            val correct = englishToTurkish.getValue(english)
            val choice = if (index < correctCount) correct
            else englishToTurkish.values.first { it != correct && compose.exists(it) }
            compose.onNodeWithText(choice).performClick()

            // Sonraki soruya veya sonuç ekranına geçişi bekle
            compose.waitUntil(10_000) { !compose.exists(english) }
        }
        return asked
    }

    @Test
    fun basarisizQuizSonrasiTekrarDeneAyniKelimeleriGetirirSonraBasariSeriyiBaslatir() {
        compose.onNodeWithText("Quiz").performClick()

        // 1) Başarısız: 4/10
        val firstAttempt = playQuiz(correctCount = 4)
        compose.waitForText("Tekrar dene")
        assertTrue(compose.exists("40%", substring = true))
        runBlocking {
            assertEquals("Başarısızlıkta seri değişmemeli", 0, progressDao.getProgress()!!.currentStreak)
            val ids = words.filter { it.english in firstAttempt }.map { it.id }
            assertTrue("Başarısızlıkta SM-2 uygulanmamalı",
                ids.all { wordDao.getWordById(it)!!.nextReviewDate == 0L })
        }

        // 2) Tekrar dene: aynı kelimeler, aynı sıra
        compose.onNodeWithText("Tekrar dene").performClick()
        val secondAttempt = playQuiz(correctCount = 8)
        assertEquals("Tekrar denemede aynı kelimeler aynı sırayla gelmeli", firstAttempt, secondAttempt)

        // 3) Başarılı: seri 1, kelimeler çalışılmış
        compose.waitForText("Günü tamamladın", substring = true)
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals(1, progress.currentStreak)
            assertEquals(20, progress.totalAnswers)
            assertEquals(12, progress.totalCorrectAnswers)
            val ids = words.filter { it.english in secondAttempt }.map { it.id }
            assertTrue(ids.all { wordDao.getWordById(it)!!.nextReviewDate > 0L })
        }

        // 4) Ana sayfa "tamamlandı" durumunu gösterir
        compose.onNodeWithText("Ana sayfaya dön").performClick()
        compose.waitForText("Bugünü tamamladın!")

        // 5) Tekrar çalışma (US-08): bugünün kelimeleriyle pratik quiz; hiçbir şey kaydedilmez
        val ids = words.filter { it.english in secondAttempt }.map { it.id }
        val reviewDatesBefore = runBlocking { ids.map { wordDao.getWordById(it)!!.nextReviewDate } }
        compose.onNodeWithText("Pratik quiz").performScrollTo().performClick()
        compose.waitForText("Pratik ·", substring = true)
        val practice = playQuiz(correctCount = 10)
        assertEquals("Pratikte bugünün kelimeleri gelmeli", secondAttempt.toSet(), practice.toSet())
        compose.waitForText("Pratik bitti", substring = true)
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals("Pratik seriyi değiştirmez", 1, progress.currentStreak)
            assertEquals("Pratik istatistiklere yazılmaz", 20, progress.totalAnswers)
            assertEquals("Pratik SM-2'yi değiştirmez",
                reviewDatesBefore, ids.map { wordDao.getWordById(it)!!.nextReviewDate })
        }
    }
}
