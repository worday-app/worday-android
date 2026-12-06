package com.wordayapp.worday.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.repository.UserProgressRepositoryImpl
import com.wordayapp.worday.data.worker.StreakResetWorker
import com.wordayapp.worday.domain.repository.UserProgressRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Gece çalışan seri sıfırlama işi — gece yarısını beklemeden. */
@RunWith(AndroidJUnit4::class)
class StreakResetWorkerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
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

    private fun worker(repository: UserProgressRepository, attempt: Int = 0) =
        TestListenableWorkerBuilder<StreakResetWorker>(context)
            .setRunAttemptCount(attempt)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(c: Context, name: String, params: WorkerParameters): ListenableWorker =
                    StreakResetWorker(c, params, repository)
            })
            .build()

    @Test
    fun gunKacirildiysaWorkerSeriyiSifirlarEnIyiSeriKorunur() = runTest {
        repo.getUserProgress().first()
        repeat(5) { repo.recordQuizResult(8, 10, true); time.advanceDays(1) }
        time.advanceDays(2)

        val result = worker(repo).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val stored = db.userProgressDao().getProgress()!!
        assertEquals(0, stored.currentStreak)
        assertEquals(5, stored.longestStreak)
    }

    @Test
    fun dunTamamlandiysaWorkerSeriyeDokunmaz() = runTest {
        repo.getUserProgress().first()
        repo.recordQuizResult(8, 10, true)
        time.advanceDays(1)

        worker(repo).doWork()

        assertEquals(1, db.userProgressDao().getProgress()!!.currentStreak)
    }

    @Test
    fun geciciHatadaTekrarDenerLimitAsilincaVazgecer() = runTest {
        val failing = object : UserProgressRepository by repo {
            override suspend fun refreshStreak() = throw IOException("disk meşgul")
        }

        assertEquals(ListenableWorker.Result.retry(), worker(failing, attempt = 0).doWork())
        assertEquals(ListenableWorker.Result.failure(), worker(failing, attempt = 3).doWork())
    }
}
