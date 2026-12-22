package com.wordayapp.worday.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.entity.LessonSessionEntity
import com.wordayapp.worday.data.repository.LessonSnapshotRepositoryImpl
import com.wordayapp.worday.domain.lesson.LessonAnswers
import com.wordayapp.worday.domain.lesson.LessonSnapshot
import com.wordayapp.worday.domain.lesson.LessonStage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Yarıda kalan dersin kaydı (US-19): yazıp okuma, tek satır, bozuk kayıt. */
@RunWith(AndroidJUnit4::class)
class LessonSnapshotRepositoryTest {

    private lateinit var db: WordayDatabase
    private lateinit var repo: LessonSnapshotRepositoryImpl

    private val snapshot = LessonSnapshot(
        day = 20_000,
        wordIds = listOf(5, 3, 9),
        stageOrder = listOf(LessonStage.MATCH, LessonStage.TYPE),
        stageIndex = 1,
        exerciseIndex = 2,
        isReview = true,
        attempt = 1,
        pending = mapOf(5 to true, 3 to false),
        answers = LessonAnswers(
            mapOf(
                LessonStage.RECOGNIZE to mapOf(5 to true, 3 to true, 9 to false),
                LessonStage.MATCH to mapOf(5 to false, 3 to true, 9 to true),
            )
        ),
        isFinished = false,
    )

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repo = LessonSnapshotRepositoryImpl(db.lessonSessionDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun kaydedilenDersAyniSekildeOkunur() = runTest {
        repo.save(snapshot)

        assertEquals(snapshot, repo.get())
        assertEquals(snapshot, repo.observe().first())
    }

    @Test
    fun yeniKayitEskisininYerineGecerSilinceBosKalir() = runTest {
        repo.save(snapshot)
        repo.save(snapshot.copy(day = 20_001, exerciseIndex = 0))

        assertEquals(20_001L, repo.get()!!.day)
        db.query("SELECT COUNT(*) FROM lesson_session", null).use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }

        repo.clear()
        assertNull(repo.get())
        assertNull(repo.observe().first())
    }

    @Test
    fun bozukKayitYokSayilir() = runTest {
        db.lessonSessionDao().save(
            LessonSessionEntity(
                day = 1, wordIds = "1,2", stageOrder = "FLY", stageIndex = 0, exerciseIndex = 0,
                isReview = false, attempt = 0, pending = "", answers = "", isFinished = false,
            )
        )

        assertNull(repo.get())
    }
}
