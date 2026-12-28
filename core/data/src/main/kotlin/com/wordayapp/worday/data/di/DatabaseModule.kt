package com.wordayapp.worday.data.di

import android.content.Context
import androidx.room.Room
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.dao.DailySessionDao
import com.wordayapp.worday.data.local.database.dao.LessonSessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.migration.allMigrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideWordayDatabase(
        @ApplicationContext context: Context
    ): WordayDatabase {
        return Room.databaseBuilder(
            context,
            WordayDatabase::class.java,
            "worday.db"
        )
            .createFromAsset("worday.db")
            // fallbackToDestructiveMigration() bilerek YOK: migration eksikse uygulama
            // kullanıcının ilerlemesini sessizce silmek yerine açılışta hata verir (testlerde yakalanır).
            .addMigrations(*allMigrations(context))
            .build()
    }

    @Provides
    fun provideWordDao(db: WordayDatabase): WordDao = db.wordDao()

    @Provides
    fun provideUserProgressDao(db: WordayDatabase): UserProgressDao = db.userProgressDao()

    @Provides
    fun provideDailySessionDao(db: WordayDatabase): DailySessionDao = db.dailySessionDao()

    @Provides
    fun provideLessonSessionDao(db: WordayDatabase): LessonSessionDao = db.lessonSessionDao()
}
