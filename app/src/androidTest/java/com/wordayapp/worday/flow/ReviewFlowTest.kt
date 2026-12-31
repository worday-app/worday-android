package com.wordayapp.worday.flow

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.data.local.database.entity.WordProgressEntity
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.feature.learn.screen.HomeTags
import com.wordayapp.worday.feature.quiz.screen.LessonTags
import com.wordayapp.worday.feature.stats.component.StatsTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Tekrar oturumu uçtan uca (US-07): 1–3 numaralı kelimelerin tekrar zamanı gelmiş, 4'ünkü gelmemiş.
 * Ana sayfadaki karttan açılır; Hatırla + Yaz; 2 numara Yaz'da bilinmez. Sonuç: 1 ve 3'ün aralığı uzar,
 * 2 yarın yeniden sorulur, 4 değişmez; seri ve istatistik değişmez; kart ana sayfadan kalkar.
 */
@HiltAndroidTest
class ReviewFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var progressDao: UserProgressDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    private val day = TimeUnit.DAYS.toMillis(1)
    private val start = System.currentTimeMillis()

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.clear()
            preferences.setOnboardingCompleted()
            wordDao.insertWords(uiTestWords())
            progressDao.insertOrReplace(UserProgressEntity(dailyGoal = 5))
            wordDao.updateStudyStates(
                (1..3).map { studied(it, nextReviewDate = start - TimeUnit.HOURS.toMillis(1)) } +
                    studied(4, nextReviewDate = start + 3 * day),
            )
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(HomeTags.REVIEW_CARD).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun tekrarKartindanAcilirKelimeBazindaGuncellenirSeriDegismez() {
        assertTrue("Kartta zamanı gelen kelime sayısı", compose.exists("3 kelime"))
        compose.onNodeWithTag(HomeTags.REVIEW_START).performScrollTo().performClick()

        val stages = mutableListOf<String>()
        while (!compose.exists("Ana sayfaya dön")) {
            compose.waitUntil(15_000) { compose.exists("Ana sayfaya dön") || currentStage() != null }
            val stage = currentStage() ?: continue
            if (stages.lastOrNull() != stage) stages += stage
            val before = prompt()
            val n = Regex("(\\d{2})").findAll(before).last().value.toInt()
            if (stage.startsWith(LessonStage.TYPE.name)) {
                if (n == 2 && !stage.endsWith("_review")) {
                    compose.onNodeWithText("Bilmiyorum").performScrollTo().performClick()
                } else {
                    compose.onNodeWithTag(LessonTags.TYPE_FIELD).performTextInput(english(n))
                    compose.onNodeWithText("Kontrol et").performScrollTo().performClick()
                }
                compose.waitForText("Devam")
                compose.onNodeWithText("Devam").performScrollTo().performClick()
            } else {
                val options = compose.onAllNodesWithTag(LessonTags.OPTION)
                val index = options.fetchSemanticsNodes().map { it.text() }.indexOf(english(n))
                options[index].performScrollTo().performClick()
            }
            compose.waitUntil(15_000) { compose.exists("Ana sayfaya dön") || prompt() != before || currentStage() != stage }
        }

        assertEquals(
            "Yalnızca Hatırla + Yaz; Yaz'daki yanlış aşama sonunda bir kez daha sorulur",
            listOf("RECALL", "TYPE", "TYPE_review"),
            stages,
        )
        assertTrue(compose.exists("Zorlandığın 1 kelime yarın yeniden sorulacak.", substring = true))
        assertTrue("Tekrarda geçme sınırı yok: 5/6 sonucu da gösterilir", compose.exists("5 / 6 doğru"))

        runBlocking {
            listOf(1, 3).forEach { id ->
                val w = wordDao.getWordById(id)!!
                assertEquals("Hatırlanan kelime ilerler: $id", 3, w.repetitionCount)
                assertTrue("Aralık uzar: $id", w.intervalDays > 6)
            }
            val forgotten = wordDao.getWordById(2)!!
            assertEquals(0, forgotten.repetitionCount)
            assertTrue("Unutulan kelime yarın", forgotten.nextReviewDate in (start + day - 1)..(System.currentTimeMillis() + day))
            assertEquals("Zamanı gelmemiş kelime değişmez", start + 3 * day, wordDao.getWordById(4)!!.nextReviewDate)

            val progress = progressDao.getProgress()!!
            assertEquals("Seri değişmez", 0, progress.currentStreak)
            assertEquals("İstatistiğe yazılmaz", 0, progress.totalAnswers)
            assertEquals("Günlük ders tamamlanmış sayılmaz", 0L, progress.lastQuizCompletedDate)
        }

        compose.onNodeWithText("Ana sayfaya dön").performScrollTo().performClick()
        compose.waitForText("Lesson")
        compose.waitUntil(5_000) { compose.onAllNodesWithTag(HomeTags.REVIEW_CARD).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun statsTekrarBekleyenKelimeSayisiniGosterir() {
        // US-24: eskiden tamamlanmamış günlük oturumları sayıyordu (burada 0). Doğrusu: zamanı gelen 3 kelime.
        compose.onNodeWithText("Stats").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(StatsTags.DUE_COUNT).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithTag(StatsTags.DUE_COUNT).assertTextEquals("3") }.isSuccess }
        compose.onNodeWithTag(StatsTags.DUE_COUNT).assertTextEquals("3")
    }

    @Test
    fun statsSeviyeDagiliminiGosterir() {
        // US-23: 14 A1 kelime; 4'ü çalışılmış ama öğrenilmemiş. Diğer seviyelerde kelime yok ama satırları görünür.
        compose.onNodeWithText("Stats").performClick()
        val a1 = StatsTags.levelCount(WordLevel.A1)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(a1).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(a1).assertTextEquals("0 / 14")
        WordLevel.WITH_CONTENT.drop(1).forEach { level ->
            compose.onNodeWithTag(StatsTags.levelCount(level)).assertTextEquals("0 / 0")
        }
    }

    private fun studied(id: Int, nextReviewDate: Long) = WordProgressEntity(
        wordId = id, intervalDays = 6, repetitionCount = 2, nextReviewDate = nextReviewDate,
    )

    private fun english(n: Int) = "englishword" + n.toString().padStart(2, '0')

    /** Görünen aşamanın etiketi: "RECALL", "TYPE" ya da puansız tekrar turunda "TYPE_review". */
    private fun currentStage(): String? = LessonStage.entries.flatMap { listOf(it to true, it to false) }
        .firstOrNull { (stage, review) -> compose.onAllNodesWithTag(LessonTags.stage(stage, review)).fetchSemanticsNodes().isNotEmpty() }
        ?.let { (stage, review) -> stage.name + if (review) "_review" else "" }

    private fun prompt(): String = compose.onAllNodesWithTag(LessonTags.PROMPT).fetchSemanticsNodes().firstOrNull()?.text().orEmpty()

    private fun SemanticsNode.text(): String = config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
}
