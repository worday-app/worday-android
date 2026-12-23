package com.wordayapp.worday.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.migration.ALL_MIGRATIONS
import com.wordayapp.worday.data.repository.WordRepositoryImpl
import com.wordayapp.worday.domain.lesson.ChoiceExercise
import com.wordayapp.worday.domain.lesson.ChoicePrompt
import com.wordayapp.worday.domain.lesson.LessonBuilder
import com.wordayapp.worday.domain.lesson.MatchExercise
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.lesson.TypeExercise
import com.wordayapp.worday.domain.time.SystemTimeProvider
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.placement.LoanwordRule
import com.wordayapp.worday.domain.placement.PlacementFormat
import com.wordayapp.worday.domain.usecase.StartPlacementTestUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Yeni kurulum: `assets/worday.db` uygulamanın beklediği şemayla birebir uyumlu mu?
 * Uyumsuzsa Room açılışta hata verir; bu test onu CI'da yakalar (asset'i yeniden üretmeyi unutmak gibi).
 */
@RunWith(AndroidJUnit4::class)
class AssetDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: WordayDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(TEST_DB)
        db = Room.databaseBuilder(context, WordayDatabase::class.java, TEST_DB)
            .createFromAsset("worday.db") // uygulamadaki DatabaseModule ile aynı ayarlar
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun assetAcilirVeSurumuGuncelSemayladir() {
        val sqlite = db.openHelper.writableDatabase // şema doğrulaması burada çalışır
        assertEquals(WordayDatabase.VERSION, sqlite.version)
    }

    @Test
    fun yeniKurulumdaKatalogDoluKullaniciVerisiBostur() = runBlocking {
        assertTrue("Katalog boş olmamalı", db.wordDao().getTotalWordCount() > 1000)
        assertEquals(0, db.wordDao().getLearnedWordCount().first())
        assertTrue(db.wordDao().getSavedWords().first().isEmpty())
        assertEquals(null, db.userProgressDao().getProgress())

        WordLevel.WITH_CONTENT.forEachIndexed { day, level ->
            val words = db.wordDao().getOrCreateWordsForDay(day.toLong(), level.name, 10)
            assertEquals("$level seviyesinde günün kelimeleri gelmeli", 10, words.size)
        }
    }

    /**
     * Gerçek 5604 kelimelik katalogla ders kurulabiliyor mu? Her seviye için ilk 3 günün dersi kurulur ve
     * içerik kaynaklı sorunlar aranır: eksik şık, aynı metinli iki şık, cevabı ele veren yazma tanımı.
     */
    @Test
    fun gercekKatalogla5AsamaliDersKurulur() = runBlocking {
        val repo = WordRepositoryImpl(db.wordDao(), SystemTimeProvider())
        var choiceCount = 0
        var sentenceCount = 0
        for (level in WordLevel.WITH_CONTENT) {
            for (dayIndex in 0 until 3) {
                val day = java.time.LocalDate.of(2027, 1, 1).plusDays(dayIndex.toLong() + level.ordinal * 10L)
                val words = repo.getOrCreateWordsForDay(day, level, 15)
                assertEquals("$level", 15, words.size)
                assertEquals("$level: aynı İngilizce iki kez", 15, words.map { it.english.lowercase() }.toSet().size)
                val candidates = repo.getDistractorCandidates(level, day.toEpochDay(), 120)
                    .filter { c -> words.none { it.id == c.id } }
                val plan = LessonBuilder(day.toEpochDay()).build(words, candidates)

                assertEquals(75, plan.stepCount)
                plan.stages.flatMap { it.exercises }.forEach { ex ->
                    when (ex) {
                        is ChoiceExercise -> {
                            choiceCount++
                            if (ex.prompt is ChoicePrompt.Sentence) sentenceCount++
                            assertEquals("${ex.stage} ${ex.word.english}: ${ex.options}", 4, ex.options.size)
                            assertEquals(ex.options.size, ex.options.map { TextRules.key(it) }.toSet().size)
                        }
                        is TypeExercise -> assertFalse(
                            "Tanım cevabı veriyor: ${ex.word.english} → ${ex.definition}",
                            Regex("(?i)\\b" + Regex.escape(ex.word.english) + "\\b").containsMatchIn(ex.definition),
                        )
                        is MatchExercise -> assertTrue(ex.words.size <= 5)
                    }
                }
            }
        }
        // Cümle aşamasının büyük çoğunluğu gerçek cümleyle sorulmalı (tanıma düşen az olmalı)
        val clozeTotal = WordLevel.WITH_CONTENT.size * 3 * 15
        assertTrue("Cümleyle sorulan: $sentenceCount / $clozeTotal", sentenceCount >= clozeTotal * 0.9)
        assertTrue(choiceCount > 0)
    }

    @Test
    fun gercekKataloglaSeviyeTestiKurulurVeSonunaKadarCozulur() = runBlocking {
        val start = StartPlacementTestUseCase(WordRepositoryImpl(db.wordDao(), SystemTimeProvider()), SystemTimeProvider())
        var test = start()
        assertEquals("İlk soru B1'den", WordLevel.B1, test.current!!.level)

        // Her soruyu doğru cevaplayan kullanıcı: her seviyede soru ve 4 farklı şık bulunur
        while (!test.isFinished) {
            val q = test.current!!
            assertEquals("${q.word.english}: 4 farklı şık ${q.options}", 4, q.options.toSet().size)
            assertFalse("Türkçeye geçmiş kelime sorulmaz: ${q.word.english}/${q.word.turkish}",
                LoanwordRule.isLoanword(q.word.english, q.word.turkish))
            val correct = if (q.format == PlacementFormat.MEANING) TextRules.displayTurkish(q.word.turkish) else q.word.english
            assertEquals(correct, q.options[q.correctIndex])
            test = test.answer(q.correctIndex)
        }
        assertEquals(WordLevel.C1, test.result!!.level)
        assertTrue("Soruların çoğu üst seviyelerden", test.answers.count { it.question.level >= WordLevel.B2 } >= test.answers.size / 2)
    }

    private companion object {
        const val TEST_DB = "asset-test.db"
    }
}
