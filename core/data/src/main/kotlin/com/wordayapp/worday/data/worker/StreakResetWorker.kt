package com.wordayapp.worday.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wordayapp.worday.domain.repository.UserProgressRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Kaçırılmış günlerde saklanan seriyi sıfırlar.
 *
 * Doğruluk bu işe bağlı değildir: seri, okuma anında `StreakRules` ile zaten doğrulanır.
 * Bu iş yalnızca veritabanındaki değeri tutarlı tutar ve idempotenttir (geç/çift çalışması zararsız).
 */
@HiltWorker
class StreakResetWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val userProgressRepository: UserProgressRepository,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = try {
        userProgressRepository.refreshStreak()
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        private const val MAX_RETRIES = 3
        const val WORK_NAME = "streak_reset_worker"

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<StreakResetWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delayUntilNextMidnight().toMillis(), TimeUnit.MILLISECONDS)
                .build()

            // KEEP: her uygulama açılışında zamanlayıcıyı yeniden başlatmaz.
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Bir sonraki gece 00:01'e kalan süre (DST güvenli). */
        private fun delayUntilNextMidnight(): Duration {
            val zone = ZoneId.systemDefault()
            val now = ZonedDateTime.now(zone)
            val next = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusMinutes(1)
            return Duration.between(now, next)
        }
    }
}
