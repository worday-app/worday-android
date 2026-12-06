package com.wordayapp.worday

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.wordayapp.worday.data.worker.StreakResetWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * WorkManager, @HiltWorker sınıflarını oluşturabilmek için HiltWorkerFactory ile
 * talep üzerine (on-demand) başlatılır. Varsayılan başlatıcı manifest'te kaldırılmıştır.
 */
@HiltAndroidApp
class WordayApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.ERROR)
            .build()

    override fun onCreate() {
        super.onCreate()
        StreakResetWorker.schedule(WorkManager.getInstance(this))
    }
}
