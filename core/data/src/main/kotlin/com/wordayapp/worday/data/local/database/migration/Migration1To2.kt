package com.wordayapp.worday.data.local.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2 (US-10): kullanıcı ilerlemesi `words` tablosundan yeni `word_progress` tablosuna taşınır.
 *
 * 1. `word_progress` oluşturulur.
 * 2. Kullanıcının dokunduğu kelimelerin (varsayılandan farklı) SM-2 + kelime defteri verisi kopyalanır.
 *    Hiç çalışılmamış kelimeler için satır açılmaz; sorgular onları varsayılanla okur.
 * 3. `words` tablosu ilerleme sütunları olmadan yeniden kurulur (SQLite'ta güvenli sütun silme yolu:
 *    yeni tablo → kopyala → eskiyi sil → adını değiştir). minSdk 26'da `DROP COLUMN` yok.
 *
 * Room bu migration'ı tek bir transaction içinde çalıştırır: bir adım hata verirse hiçbir şey değişmez.
 * SQL ifadeleri `schemas/.../2.json` içindeki `createSql` ile birebir aynı olmalı (Room açılışta doğrular).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `word_progress` (`wordId` INTEGER NOT NULL, `easeFactor` REAL NOT NULL, " +
                "`intervalDays` INTEGER NOT NULL, `repetitionCount` INTEGER NOT NULL, `isLearned` INTEGER NOT NULL, " +
                "`isSaved` INTEGER NOT NULL, `nextReviewDate` INTEGER NOT NULL, PRIMARY KEY(`wordId`))"
        )
        db.execSQL(
            """
            INSERT INTO word_progress (wordId, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate)
            SELECT id, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate
            FROM words
            WHERE repetitionCount != 0 OR isLearned != 0 OR isSaved != 0 OR nextReviewDate != 0
               OR easeFactor != 2.5 OR intervalDays != 1
            """.trimIndent()
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `words_new` (`id` INTEGER NOT NULL, `english` TEXT NOT NULL, " +
                "`turkish` TEXT NOT NULL, `definition` TEXT NOT NULL, `ipa` TEXT NOT NULL, " +
                "`exampleSentence1` TEXT NOT NULL, `exampleSentence2` TEXT NOT NULL, `level` TEXT NOT NULL, " +
                "`type` TEXT NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            """
            INSERT INTO words_new (id, english, turkish, definition, ipa, exampleSentence1, exampleSentence2, level, type)
            SELECT id, english, turkish, definition, ipa, exampleSentence1, exampleSentence2, level, type FROM words
            """.trimIndent()
        )
        db.execSQL("DROP TABLE words")
        db.execSQL("ALTER TABLE words_new RENAME TO words")

        db.execSQL("CREATE INDEX IF NOT EXISTS `index_words_level` ON `words` (`level`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_word_progress_nextReviewDate` ON `word_progress` (`nextReviewDate`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_word_progress_isSaved` ON `word_progress` (`isSaved`)")
    }
}

/** Uygulamanın bildiği tüm migration'lar; DatabaseModule ve testler aynı listeyi kullanır. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
