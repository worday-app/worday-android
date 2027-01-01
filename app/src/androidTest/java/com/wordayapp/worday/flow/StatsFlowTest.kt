package com.wordayapp.worday.flow

import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.wordayapp.worday.MainActivity
import com.wordayapp.worday.data.local.database.dao.DailySessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.DailySessionEntity
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import com.wordayapp.worday.feature.stats.component.StatsTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Stats haftalık grafik (US-25): son 7 takvim günü, bugün en sağda. Bugün 5, iki gün önce 3 kelime çalışılmış;
 * 10 gün önceki oturum grafikte görünmez.
 */
@HiltAndroidTest
class StatsFlowTest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var wordDao: WordDao
    @Inject lateinit var progressDao: UserProgressDao
    @Inject lateinit var sessionDao: DailySessionDao
    @Inject lateinit var preferences: UserPreferencesDataStore

    private val today = LocalDate.now()

    private fun noon(date: LocalDate) =
        date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            preferences.clear()
            preferences.setOnboardingCompleted()
            wordDao.insertWords(uiTestWords())
            progressDao.insertOrReplace(UserProgressEntity(dailyGoal = 5))
            listOf(today to 5, today.minusDays(2) to 3, today.minusDays(10) to 9).forEach { (day, words) ->
                sessionDao.insertSession(
                    DailySessionEntity(date = noon(day), wordsStudied = words, correctAnswers = words, totalAnswers = words, isCompleted = true)
                )
            }
        }
        ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) { compose.exists("Stats") }
    }

    @Test
    fun haftalikGrafikSonYediTakvimGunuGosterir() {
        compose.onNodeWithText("Stats").performClick()
        val todayTag = StatsTags.weekDay(today.toString())
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(todayTag).fetchSemanticsNodes().isNotEmpty() }

        (0L..6L).forEach { back ->
            compose.onNodeWithTag(StatsTags.weekDay(today.minusDays(back).toString())).assertExists()
        }
        compose.onNodeWithTag(StatsTags.weekDay(today.minusDays(7).toString())).assertDoesNotExist()
        compose.onNodeWithTag(todayTag).onChildren().filterToOne(hasText("5")).assertExists()
        compose.onNodeWithTag(StatsTags.weekDay(today.minusDays(2).toString())).onChildren().filterToOne(hasText("3")).assertExists()
        compose.onNodeWithTag(StatsTags.weekDay(today.minusDays(1).toString())).onChildren().filterToOne(hasText("0")).assertDoesNotExist()
    }
}
