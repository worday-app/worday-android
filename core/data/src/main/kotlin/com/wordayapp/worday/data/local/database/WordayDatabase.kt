package com.wordayapp.worday.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wordayapp.worday.data.local.database.converter.Converters
import com.wordayapp.worday.data.local.database.dao.DailySessionDao
import com.wordayapp.worday.data.local.database.dao.LessonSessionDao
import com.wordayapp.worday.data.local.database.dao.UserProgressDao
import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.DailySessionEntity
import com.wordayapp.worday.data.local.database.entity.DailyWordEntity
import com.wordayapp.worday.data.local.database.entity.LessonSessionEntity
import com.wordayapp.worday.data.local.database.entity.UserProgressEntity
import com.wordayapp.worday.data.local.database.entity.WordEntity
import com.wordayapp.worday.data.local.database.entity.WordProgressEntity

@Database(
    entities = [
        WordEntity::class,
        WordProgressEntity::class,
        DailyWordEntity::class,
        UserProgressEntity::class,
        DailySessionEntity::class,
        LessonSessionEntity::class,
    ],
    version = WordayDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class WordayDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao
    abstract fun userProgressDao(): UserProgressDao
    abstract fun dailySessionDao(): DailySessionDao
    abstract fun lessonSessionDao(): LessonSessionDao

    companion object {
        /**
         * Şema değişirse: VERSION'ı artır, `migration/` altına Migration yaz, `ALL_MIGRATIONS`'a ekle,
         * `assets/worday.db`'yi yeni şemayla yeniden üret (bkz. `core/data/tools/build_asset_db.py`).
         */
        const val VERSION = 4
    }
}