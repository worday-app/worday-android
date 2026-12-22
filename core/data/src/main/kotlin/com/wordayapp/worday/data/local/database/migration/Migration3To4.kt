package com.wordayapp.worday.data.local.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v3 → v4 (US-19): yarıda kalan ders `lesson_session` tablosunda saklanır.
 * Sadece yeni tablo eklenir; mevcut veriye dokunulmaz.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `lesson_session` (`id` INTEGER NOT NULL, `day` INTEGER NOT NULL, " +
                "`wordIds` TEXT NOT NULL, `stageOrder` TEXT NOT NULL, `stageIndex` INTEGER NOT NULL, " +
                "`exerciseIndex` INTEGER NOT NULL, `isReview` INTEGER NOT NULL, `attempt` INTEGER NOT NULL, " +
                "`pending` TEXT NOT NULL, `answers` TEXT NOT NULL, `isFinished` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}
