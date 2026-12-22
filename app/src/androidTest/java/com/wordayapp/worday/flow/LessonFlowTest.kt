package com.wordayapp.worday.flow

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.LessonSessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.feature.quiz.screen.LessonTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * 5 aşamalı ders uçtan uca (günlük hedef 5 → 25 adım):
 * 1) 3 aşamada her şey yanlış → %40, kalır, hiçbir şey kaydedilmez; yanlışlar aşama sonunda puansız tekrar edilir.
 * 2) "Zayıf aşamaları tekrar et" yalnızca o 3 aşamayı getirir → geçer: seri 1, SM-2 uygulanır.
 * 3) Zorlanılan kelime sonuç ekranından kelime defterine kaydedilir.
 * 4) Pratik ders: tek aşama (Yaz) seçilir; aynı kelimeler, hiçbir şey kaydedilmez.
 * Ayrıca: yarıda bırakılan ders ana sayfadan kaldığı yerden devam eder (US-19).
 */
@HiltAndroidTest
class LessonFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var progressDao: UserProgressDao
    @Inject lateinit var lessonSessionDao: LessonSessionDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    private val words = uiTestWords()

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.setOnboardingCompleted()
            wordDao.insertWords(words)
            progressDao.insertOrReplace(UserProgressEntity(dailyGoal = GOAL))
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitForText("Lesson")
    }

    @Test
    fun kalinanDersteZayifAsamalarTekrarEdilirSonraGecilirPratikKaydedilmez() {
        compose.onNodeWithText("Lesson").performClick()

        // 1) Kal: Eşleştir, Cümlede kullan ve Yaz tamamen yanlış → 10/25
        val weak = setOf(LessonStage.MATCH, LessonStage.CLOZE, LessonStage.TYPE)
        val first = playLesson { stage, _ -> stage !in weak }
        assertEquals("Ana turda 5 aşama sırayla", LessonStage.entries, first.mainStages)
        assertEquals("Yanlışlar aşama sonunda tekrar edilir\n" + first.log.joinToString("\n"), weak.toList(), first.reviewStages)
        compose.waitForText("Zayıf aşamaları tekrar et")
        assertTrue(compose.exists("%40"))
        assertTrue("Geçme eşiği metinde doğru yazılır", compose.exists("en az %60 doğru", substring = true))
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals("Kalınca seri değişmez", 0, progress.currentStreak)
            assertEquals("Kalınca istatistiklere yazılmaz", 0, progress.totalAnswers)
            assertTrue("Kalınca SM-2 uygulanmaz", lessonWordIds().all { wordDao.getWordById(it)!!.nextReviewDate == 0L })
        }

        // 2) Zayıf aşamalar: sadece 3 aşama; Yaz'da bir kelime "Bilmiyorum" → 24/25, geçer
        compose.onNodeWithText("Zayıf aşamaları tekrar et").performClick()
        var skipped: Int? = null
        val retry = playLesson { stage, n ->
            if (stage == LessonStage.TYPE && skipped == null) { skipped = n; false } else true
        }
        assertEquals(weak.toList(), retry.mainStages)
        compose.waitForText("Günü tamamladın", substring = true)
        assertTrue(compose.exists("%96"))
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals(1, progress.currentStreak)
            assertEquals(25, progress.totalAnswers)
            assertEquals(24, progress.totalCorrectAnswers)
            assertTrue("Geçince SM-2 uygulanır", lessonWordIds().all { wordDao.getWordById(it)!!.nextReviewDate > 0L })
        }

        // 3) En çok zorlanılan kelime: Yaz'da bilinmeyen kelime listede, kelime defterine kaydedilir
        compose.waitForText("En çok zorlandığın kelimeler")
        assertTrue(compose.exists(english(skipped!!)))
        compose.onNodeWithContentDescription("Kelime defterine kaydet").performClick()
        compose.waitUntil(5_000) { runBlocking { wordDao.getWordById(skipped!!)!!.isSaved } }

        // 4) Pratik: tek aşama seçilir (Yaz); aynı kelimeler, hiçbir şey değişmez
        val reviewDates = runBlocking { lessonWordIds().map { wordDao.getWordById(it)!!.nextReviewDate } }
        assertNull("Geçilen dersin yarıda kalma kaydı silinir", runBlocking { lessonSessionDao.get() })
        compose.onNodeWithText("Ana sayfaya dön").performClick()
        compose.waitForText("Bugünü tamamladın!")
        compose.onNodeWithText("Pratik ders").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.existsTag(LessonTags.PICK_ALL) }
        compose.onNodeWithTag(LessonTags.pick(LessonStage.TYPE)).performScrollTo().performClick()
        val practice = playLesson { _, _ -> true }
        assertEquals("Pratikte yalnızca seçilen aşama", listOf(LessonStage.TYPE), practice.mainStages)
        assertEquals("Pratikte bugünün kelimeleri", first.numbers, practice.numbers)
        compose.waitForText("Pratik bitti", substring = true)
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals(1, progress.currentStreak)
            assertEquals(25, progress.totalAnswers)
            assertEquals(reviewDates, lessonWordIds().map { wordDao.getWordById(it)!!.nextReviewDate })
            assertNull("Pratik kaydedilmez", lessonSessionDao.get())
        }
        // "Tekrar pratik yap" seçim ekranına döner
        compose.onNodeWithText("Tekrar pratik yap").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.existsTag(LessonTags.PICK_ALL) }
    }

    @Test
    fun yaridaBirakilanDersKaldigiYerdenDevamEder() {
        compose.onNodeWithText("Lesson").performClick()

        // Tanı bitti, Hatırla'nın 3. sorusunda çıkılır (onaylı)
        val before = playLesson(stopAt = { stage, position -> stage == LessonStage.RECALL && position == "3 / $GOAL" }) { _, _ -> true }
        assertEquals(listOf(LessonStage.RECOGNIZE, LessonStage.RECALL), before.mainStages)
        compose.onNodeWithContentDescription("Dersten çık").performClick()
        compose.waitForText("Dersten çıkılsın mı?")
        compose.onNodeWithTag(LessonTags.EXIT_CONFIRM).performClick()

        // Ana sayfa devam etmeyi önerir; kayıtta Tanı'nın 5 cevabı ve Hatırla'nın ilk 2 cevabı var
        compose.waitForText("Derse devam et (Aşama 2/5)")
        val saved = runBlocking { lessonSessionDao.get() }
        assertNotNull(saved)
        assertEquals(2, saved!!.exerciseIndex)

        // Devam: aynı soru (Hatırla 3/5) gelir, ders sonuna kadar oynanır
        compose.onNodeWithText("Derse devam et (Aşama 2/5)").performScrollTo().performClick()
        compose.waitUntil(5_000) { currentStage() == (LessonStage.RECALL to false) }
        assertEquals("3 / $GOAL", compose.onNodeWithTag(LessonTags.POSITION).fetchSemanticsNode().text())
        val after = playLesson { _, _ -> true }
        assertEquals(listOf(LessonStage.RECALL, LessonStage.MATCH, LessonStage.CLOZE, LessonStage.TYPE), after.mainStages)

        // Çıkmadan önceki cevaplar da sayılır: 25/25
        compose.waitForText("Günü tamamladın", substring = true)
        assertTrue(compose.exists("%100"))
        runBlocking {
            val progress = progressDao.getProgress()!!
            assertEquals(1, progress.currentStreak)
            assertEquals(25, progress.totalAnswers)
            assertEquals(25, progress.totalCorrectAnswers)
            assertNull("Geçilince kayıt silinir", lessonSessionDao.get())
        }
    }

    // --- Dersi oynayan yardımcılar ---

    private class Played {
        val mainStages = mutableListOf<LessonStage>()
        val reviewStages = mutableListOf<LessonStage>()
        val numbers = sortedSetOf<Int>()
        val log = mutableListOf<String>()
    }

    private var lessonNumbers: Set<Int> = emptySet()
    private fun lessonWordIds() = lessonNumbers.toList()
    private fun english(n: Int) = "englishword" + n.toString().padStart(2, '0')
    private fun turkish(n: Int) = "turkcekelime" + n.toString().padStart(2, '0')

    /**
     * Sonuç ekranı gelene kadar oynar. [correct] (aşama, kelime no) → doğru mu cevaplansın.
     * Puansız tekrar turları her zaman doğru cevaplanır. Kelime no = test kelimesinin id'si.
     * [stopAt] (aşama, "3 / 5" gibi sıra) true dönerse o alıştırmaya dokunmadan durur.
     */
    private fun playLesson(
        stopAt: (LessonStage, String) -> Boolean = { _, _ -> false },
        correct: (LessonStage, Int) -> Boolean,
    ): Played {
        val played = Played()
        while (true) {
            compose.waitUntil(15_000) { resultShown() || currentStage() != null }
            if (resultShown()) break
            // Ekran okunurken değişebilir (geçişin ortası): aşama iki kez okunur, farklıysa döngü başına dönülür.
            val seen = currentStage() ?: continue
            // Eşleştirme turu bitti, sonraki ekran bekleniyor: burada beklenirse ekran tam o an değişebilir
            // ve test hiç dokunmadığı ekranın değişmesini bekler. Döngü başına dönülür.
            val roundOver = seen.first == LessonStage.MATCH && compose.onAllNodes(matchLeftNodes).fetchSemanticsNodes().isEmpty()
            if (roundOver || currentStage() != seen) continue
            val (stage, review) = seen
            if (!review && stopAt(stage, compose.onNodeWithTag(LessonTags.POSITION).fetchSemanticsNode().text())) break
            val list = if (review) played.reviewStages else played.mainStages
            if (list.lastOrNull() != stage) list += stage

            val before = signature()
            played.log += before
            when (stage) {
                LessonStage.MATCH -> playMatch(played, review, correct)
                LessonStage.TYPE -> {
                    val n = promptNumber()
                    played.numbers += n
                    if (review || correct(stage, n)) {
                        compose.onNodeWithTag(LessonTags.TYPE_FIELD).performTextInput(english(n))
                        compose.onNodeWithText("Kontrol et").performScrollTo().performClick()
                    } else {
                        compose.onNodeWithText("Bilmiyorum").performScrollTo().performClick()
                    }
                    compose.waitForText("Devam")
                    compose.onNodeWithText("Devam").performScrollTo().performClick()
                }
                else -> {
                    val n = promptNumber()
                    played.numbers += n
                    val answer = if (stage == LessonStage.RECOGNIZE) turkish(n) else english(n)
                    val options = compose.onAllNodesWithTag(LessonTags.OPTION)
                    val texts = options.fetchSemanticsNodes().map { it.text() }
                    val index = if (review || correct(stage, n)) texts.indexOf(answer) else texts.indexOfFirst { it != answer }
                    options[index].performScrollTo().performClick()
                }
            }
            runCatching { compose.waitUntil(15_000) { resultShown() || signature() != before } }.onFailure {
                throw AssertionError(
                    "Sonraki alıştırmaya geçilmedi. Önce: $before / Şimdi: ${signature()}\n" +
                        compose.onRoot().printToString(), it,
                )
            }
        }
        lessonNumbers = lessonNumbers + played.numbers
        return played
    }

    private fun playMatch(played: Played, review: Boolean, correct: (LessonStage, Int) -> Boolean) {
        val ids = compose.onAllNodes(matchLeftNodes).fetchSemanticsNodes()
            .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.TestTag)?.removePrefix("match_left_")?.toInt() }
        played.numbers += ids
        // Yanlış denemeler önce: son çift kalınca yanlış deneyecek başka seçenek kalmaz.
        for (id in ids) {
            if (!review && !correct(LessonStage.MATCH, id)) {
                compose.onNodeWithTag(LessonTags.matchLeft(id)).performClick()
                compose.onNodeWithTag(LessonTags.matchRight(ids.first { it != id })).performClick()
                compose.waitForIdle()
            }
        }
        for (id in ids) {
            compose.onNodeWithTag(LessonTags.matchLeft(id)).performClick()
            compose.onNodeWithTag(LessonTags.matchRight(id)).performClick()
            compose.waitUntil(5_000) { !compose.existsTag(LessonTags.matchLeft(id)) }
        }
    }

    private val matchLeftNodes = SemanticsMatcher("eşleştirme sol sütunu") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("match_left_") == true
    }

    private fun resultShown() = compose.exists("Ana sayfaya dön")

    private fun currentStage(): Pair<LessonStage, Boolean>? = LessonStage.entries.firstNotNullOfOrNull { stage ->
        when {
            compose.existsTag(LessonTags.stage(stage, review = true)) -> stage to true
            compose.existsTag(LessonTags.stage(stage, review = false)) -> stage to false
            else -> null
        }
    }

    /** Ekranın kimliği: aşama + sıra + soru; değişince bir sonraki alıştırmaya geçilmiştir. */
    private fun signature(): String = listOf(LessonTags.POSITION, LessonTags.PROMPT).joinToString("|") { tag ->
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().joinToString { it.text() }
    } + "|" + currentStage() + "|" + compose.onAllNodes(matchLeftNodes).fetchSemanticsNodes().size

    /** Sorudaki metnin sonundaki iki haneli numara: englishword05 / turkcekelime05 / definition 05. */
    private fun promptNumber(): Int {
        val text = compose.onNodeWithTag(LessonTags.PROMPT).fetchSemanticsNode().text()
        return Regex("(\\d{2})").findAll(text).last().value.toInt()
    }

    private fun androidx.compose.ui.semantics.SemanticsNode.text(): String =
        config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.existsTag(tag: String) =
        onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private companion object { const val GOAL = 5 }
}
