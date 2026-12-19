package com.wordayapp.worday.flow

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/** Ana sayfadaki kartta kaydet → Kelime Defteri'nde görünür → kaldır. */
@HiltAndroidTest
class WordbookFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.setOnboardingCompleted()
            wordDao.insertWords(uiTestWords())
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitForText("Bugünün Kelimeleri")
    }

    @Test
    fun kartiKaydetKelimeDefterindeGorunurVeKaldirilabilir() {
        compose.onNodeWithContentDescription("Kelime defterine kaydet").performClick()
        compose.waitUntil(5_000) { runBlocking { wordDao.getSavedWords().first().isNotEmpty() } }
        val saved = runBlocking { wordDao.getSavedWords().first() }
        assertEquals(1, saved.size)

        // Kart üzerindeki ikon "kaldır" durumuna geçer
        compose.onNodeWithContentDescription("Kelime defterinden kaldır").assertExistsCompat()

        compose.onNodeWithText("Wordbook").performClick()
        compose.waitForText(saved.single().word.english)
        compose.waitForText("All (1)")

        // Kaldır → onay
        compose.onNodeWithContentDescription("Remove").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.waitForText("No saved words yet")
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsCompat() = assertExists()
