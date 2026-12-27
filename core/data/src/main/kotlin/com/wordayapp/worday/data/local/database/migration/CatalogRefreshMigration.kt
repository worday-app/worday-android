package com.wordayapp.worday.data.local.database.migration

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

/**
 * Katalog güncellemesi (ADR-004 "İçerik güncelleme yolu", US-41): uygulamayla gelen `assets/worday.db`
 * içindeki `words` içeriği mevcut veritabanına yazılır. Room asset'i sadece ilk kurulumda kopyaladığı için
 * düzeltilmiş içerik (Türkçe karşılık, tanım…) mevcut kurulumlara bu migration ile ulaşır.
 *
 * - Sadece `words` değişir; `word_progress` ve diğer kullanıcı tabloları dokunulmaz. Kelime id'leri sabit
 *   olduğundan ilerleme yine doğru kelimeye bağlı kalır.
 * - Asset'te olmayan eski kelimeler silinmez: günün listesi veya yarım kalan ders onlara bakıyor olabilir.
 * - Şema değişmeyen bir içerik güncellemesi için de şema sürümü artırılır ve bu sınıf yeni sürümle eklenir.
 */
class CatalogRefreshMigration(
    private val context: Context,
    startVersion: Int,
    endVersion: Int,
) : Migration(startVersion, endVersion) {

    override fun migrate(db: SupportSQLiteDatabase) {
        // Asset bir dosya yolu değil; SQLite ile okumak için önce geçici bir kopyası alınır.
        val copy = File.createTempFile("catalog", ".db", context.cacheDir)
        try {
            context.assets.open(ASSET_NAME).use { input -> copy.outputStream().use { input.copyTo(it) } }
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { catalog ->
                copyWords(catalog, db)
            }
        } finally {
            copy.delete()
        }
    }

    private fun copyWords(catalog: SQLiteDatabase, db: SupportSQLiteDatabase) {
        val insert = db.compileStatement(
            "INSERT OR REPLACE INTO words (${COLUMNS.joinToString()}) VALUES (${COLUMNS.joinToString { "?" }})"
        )
        catalog.rawQuery("SELECT ${COLUMNS.joinToString()} FROM words", null).use { c ->
            check(c.count > 0) { "Asset kataloğu boş" }
            while (c.moveToNext()) {
                insert.clearBindings()
                insert.bindLong(1, c.getLong(0))
                for (i in 1 until COLUMNS.size) insert.bindString(i + 1, c.getString(i))
                insert.executeInsert()
            }
        }
        insert.close()
    }

    private companion object {
        const val ASSET_NAME = "worday.db"
        val COLUMNS = listOf(
            "id", "english", "turkish", "definition", "ipa",
            "exampleSentence1", "exampleSentence2", "level", "type",
        )
    }
}
