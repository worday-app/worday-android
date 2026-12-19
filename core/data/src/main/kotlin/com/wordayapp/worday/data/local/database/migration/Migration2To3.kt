package com.wordayapp.worday.data.local.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v2 → v3 (US-08): günün kelime listesi `daily_words` tablosunda saklanır.
 * Sadece yeni tablo eklenir; mevcut veriye dokunulmaz.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_words` (`day` INTEGER NOT NULL, `wordId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`day`, `wordId`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_words_wordId` ON `daily_words` (`wordId`)")
    }
}
