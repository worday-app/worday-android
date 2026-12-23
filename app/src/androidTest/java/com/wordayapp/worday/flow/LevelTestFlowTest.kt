package com.wordayapp.worday.flow

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.WordEntity
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.feature.onboarding.screen.LevelTestTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * Uyarlanabilir seviye testi uçtan uca (onboarding):
 * - Her soruya "I don't know" → A1, en az soru sayısında biter; "Start with A1" → hedef → ana sayfa, seviye A1 kaydedilir.
 * - Her soruyu doğru bilen → C1; "Choose another level" seviye seçim ekranını açar.
 */
@HiltAndroidTest
class LevelTestFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var progressDao: UserProgressDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.clear() // önceki testler onboarding'i tamamlamış olabilir
            wordDao.insertWords(levelWords())
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitForText("Get started")
        compose.onNodeWithText("Get started").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(LevelTestTags.PROMPT).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun herSeyeBilmiyorumDiyenA1IleBaslar() {
        var questions = 0
        while (!resultShown()) {
            val before = prompt()
            compose.onNodeWithTag(LevelTestTags.DONT_KNOW).performScrollTo().performClick()
            questions++
            compose.waitUntil(5_000) { resultShown() || prompt() != before }
        }
        assertEquals("Hiç bilmeyen kişi en az soruda biter", 12, questions)
        assertEquals("A1", text(LevelTestTags.RESULT_LEVEL))
        assertTrue(compose.exists("We'll start you with the basics."))

        compose.onNodeWithTag(LevelTestTags.START).performScrollTo().performClick()
        compose.waitForText("Set your daily goal")
        compose.onNodeWithText("Start learning").performClick()
        compose.waitForText("Lesson")
        runBlocking {
            assertEquals(WordLevel.A1.name, preferences.selectedLevel.first())
            assertEquals(WordLevel.A1.name, progressDao.getProgress()!!.level)
        }
    }

    @Test
    fun herSeyiBilenC1AlirBaskaSeviyeSecebilir() {
        val levelsAsked = mutableListOf<String>()
        while (!resultShown()) {
            val before = prompt()
            // Soru "b2word07" ise cevap "b2kelime07", "b2kelime07" ise "b2word07"
            val answer = if ("word" in before) before.replace("word", "kelime") else before.replace("kelime", "word")
            levelsAsked += before.take(2)
            val options = compose.onAllNodesWithTag(LevelTestTags.OPTION)
            val index = options.fetchSemanticsNodes().indexOfFirst { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } == answer
            }
            assertTrue("Doğru şık bulunmalı: $answer", index >= 0)
            options[index].performScrollTo().performClick()
            compose.waitUntil(5_000) { resultShown() || prompt() != before }
        }
        assertEquals("İlk soru B1'den", "b1", levelsAsked.first())
        assertEquals("C1", text(LevelTestTags.RESULT_LEVEL))

        compose.onNodeWithTag(LevelTestTags.CHOOSE_OTHER).performScrollTo().performClick()
        compose.waitForText("What's your level?")
    }

    private fun resultShown() = compose.onAllNodesWithTag(LevelTestTags.RESULT_LEVEL).fetchSemanticsNodes().isNotEmpty()

    private fun prompt(): String = compose.onAllNodesWithTag(LevelTestTags.PROMPT).fetchSemanticsNodes()
        .firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()

    private fun text(tag: String): String = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()

    /** Her seviyeden 40 kelime: "b2word07" / "b2kelime07" (Türkçeye geçmiş kelime gibi görünmez). */
    private fun levelWords(): List<WordEntity> = WordLevel.WITH_CONTENT.flatMap { level ->
        (1..40).map { i ->
            val n = i.toString().padStart(2, '0')
            val prefix = level.name.lowercase()
            WordEntity(
                id = level.ordinal * 100 + i,
                english = "${prefix}word$n",
                turkish = "${prefix}kelime$n",
                definition = "definition $n",
                ipa = "",
                exampleSentence1 = "",
                exampleSentence2 = "",
                level = level.name,
                type = listOf("NOUN", "VERB", "ADJECTIVE")[i % 3],
            )
        }
    }
}
