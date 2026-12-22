package com.wordayapp.worday.di

import android.content.Context
import androidx.room.Room
import com.wordayapp.worday.data.di.DatabaseModule
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.dao.DailySessionDao
import com.wordayapp.worday.data.local.database.dao.LessonSessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/** Testlerde gerçek worday.db yerine her test için sıfırdan, bellekte bir veritabanı. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): WordayDatabase =
        Room.inMemoryDatabaseBuilder(context, WordayDatabase::class.java).build()

    @Provides fun provideWordDao(db: WordayDatabase): WordDao = db.wordDao()
    @Provides fun provideUserProgressDao(db: WordayDatabase): UserProgressDao = db.userProgressDao()
    @Provides fun provideDailySessionDao(db: WordayDatabase): DailySessionDao = db.dailySessionDao()
    @Provides fun provideLessonSessionDao(db: WordayDatabase): LessonSessionDao = db.lessonSessionDao()
}
