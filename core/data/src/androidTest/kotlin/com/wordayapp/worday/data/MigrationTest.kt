package com.wordayapp.worday.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.migration.CatalogRefreshMigration
import com.wordayapp.worday.data.local.database.migration.MIGRATION_1_2
import com.wordayapp.worday.data.local.database.migration.MIGRATION_2_3
import com.wordayapp.worday.data.local.database.migration.MIGRATION_3_4
import com.wordayapp.worday.data.local.database.migration.allMigrations
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * US-10: Uygulama güncellendiğinde kullanıcının ilerlemesi kaybolmamalı.
 * v1 veritabanı (ilerleme `words` içinde) kurulur, v2'ye taşınır ve veri tek tek kontrol edilir.
 * Room ile açılan testler v5'e kadar tüm yolu çalıştırır; v5'te katalog asset'ten yenilenir (US-41).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WordayDatabase::class.java,
    )

    @After
    fun cleanUp() {
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun v1denV2yeIlerlemeTasinirIcerikKorunur() {
        helper.createDatabase(TEST_DB, 1).apply {
            insertV1Word(id = 1, repetitionCount = 2, easeFactor = 2.6, intervalDays = 6, nextReviewDate = 1_000L)
            insertV1Word(id = 2, isSaved = true)
            insertV1Word(id = 3) // hiç dokunulmamış
            insertV1Word(id = 4, repetitionCount = 5, isLearned = true, nextReviewDate = 2_000L, intervalDays = 30)
            insertV1Progress(currentStreak = 5)
            execSQL("INSERT INTO daily_sessions (date, wordsStudied, correctAnswers, totalAnswers, isCompleted) VALUES (1, 10, 8, 10, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)

        // Sadece dokunulmuş kelimeler için ilerleme satırı açılır
        val ids = db.query("SELECT wordId FROM word_progress ORDER BY wordId").use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0)) }
        }
        assertEquals(listOf(1, 2, 4), ids)

        db.query("SELECT easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate FROM word_progress WHERE wordId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2.6, c.getDouble(0), 0.0001)
            assertEquals(6, c.getInt(1))
            assertEquals(2, c.getInt(2))
            assertEquals(0, c.getInt(3))
            assertEquals(0, c.getInt(4))
            assertEquals(1_000L, c.getLong(5))
        }

        // İçerik ve diğer kullanıcı tabloları dokunulmadan kalır
        db.query("SELECT COUNT(*), MIN(english), MAX(level) FROM words").use { c ->
            c.moveToFirst()
            assertEquals(4, c.getInt(0))
            assertEquals("word1", c.getString(1))
        }
        db.query("SELECT currentStreak FROM user_progress").use { c ->
            c.moveToFirst(); assertEquals(5, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM daily_sessions").use { c ->
            c.moveToFirst(); assertEquals(1, c.getInt(0))
        }
        db.close()
    }

    @Test
    fun tasinmisVeriUygulamaninSorgularindanDogruOkunur() = runBlocking {
        helper.createDatabase(TEST_DB, 1).apply {
            insertV1Word(id = 1, repetitionCount = 1, nextReviewDate = 1L) // tekrar zamanı gelmiş
            insertV1Word(id = 2, isSaved = true)
            insertV1Word(id = 3, isLearned = true, repetitionCount = 4, nextReviewDate = Long.MAX_VALUE / 2)
            insertV1Word(id = 4)
            close()
        }

        val room = openWithRoom()
        val dao = room.wordDao()

        assertEquals(listOf(1), dao.getWordsDueForReview(now = 10L).first().map { it.id })
        assertEquals(listOf(2), dao.getSavedWords().first().map { it.id })
        assertEquals(1, dao.getLearnedWordCount().first())
        // v5'te katalog asset'ten yenilenir: id 2 ve 3 asset'te A2 kelimeleri. Havuzun tamamı istenir.
        val a2Pool = dao.getOrCreateWordsForDay(day = 1, level = "A2", count = 10_000).map { it.id }
        assertTrue("Kaydedilmiş ama çalışılmamış kelime yeni kelime havuzunda kalır", 2 in a2Pool)
        assertFalse("Öğrenilmiş kelime yeni kelime havuzuna girmez", 3 in a2Pool)
        val untouched = dao.getWordById(4)!!
        assertEquals(2.5f, untouched.easeFactor)
        assertEquals(1, untouched.intervalDays)
        assertFalse(untouched.isSaved)
        room.close()
    }

    /**
     * Geliştirici cihazlarındaki v1 veritabanları eski asset'ten kopyalandı; o şemada sütunlarda
     * DEFAULT ifadeleri vardı (Room'un ürettiği şemada yok). Migration ve Room'un şema doğrulaması
     * bu gerçek şemayla da çalışmalı.
     */
    @Test
    fun eskiAssettenKurulmusV1VeritabaniDaTasinir() = runBlocking {
        val path = context.getDatabasePath(TEST_DB).apply { parentFile?.mkdirs() }
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(path.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) = LEGACY_ASSET_SCHEMA.forEach(db::execSQL)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.apply {
            execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, '$V1_IDENTITY_HASH')")
            execSQL("INSERT INTO words (id, english, turkish, level, type, repetitionCount, nextReviewDate) VALUES (7, 'apple', 'elma', 'A1', 'NOUN', 3, 99)")
            execSQL("INSERT INTO words (id, english, turkish, level, type) VALUES (8, 'pear', 'armut', 'A1', 'NOUN')")
            execSQL("INSERT INTO user_progress (userId, currentStreak) VALUES (1, 12)")
            close()
        }

        val room = openWithRoom() // şema uyuşmazsa burada IllegalStateException fırlar
        val word = room.wordDao().getWordById(7)!!
        val catalog = assetCatalog()
        assertEquals("İçerik v5'te asset'ten gelir", catalog.getValue(7)[0], word.word.english)
        assertEquals(3, word.repetitionCount)
        assertEquals(99L, word.nextReviewDate)
        assertEquals(12, room.userProgressDao().getProgress()!!.currentStreak)
        assertEquals(catalog.size, room.wordDao().getTotalWordCount())
        room.close()
    }

    @Test
    fun v2denV3eIlerlemeKorunurGununListesiTablosuEklenir() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO words (id, english, turkish, definition, ipa, exampleSentence1, exampleSentence2, level, type) VALUES (1, 'apple', 'elma', '', '', '', '', 'A1', 'NOUN')")
            execSQL("INSERT INTO word_progress (wordId, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate) VALUES (1, 2.5, 6, 2, 0, 1, 500)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)

        db.query("SELECT repetitionCount, isSaved, nextReviewDate FROM word_progress WHERE wordId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(500L, c.getLong(2))
        }
        db.query("SELECT COUNT(*) FROM daily_words").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }

    @Test
    fun v3tenV4eIlerlemeKorunurYarimDersTablosuEklenir() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL("INSERT INTO words (id, english, turkish, definition, ipa, exampleSentence1, exampleSentence2, level, type) VALUES (1, 'apple', 'elma', '', '', '', '', 'A1', 'NOUN')")
            execSQL("INSERT INTO word_progress (wordId, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate) VALUES (1, 2.5, 6, 2, 0, 1, 500)")
            execSQL("INSERT INTO daily_words (day, wordId) VALUES (20000, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4)

        db.query("SELECT repetitionCount, isSaved FROM word_progress WHERE wordId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
            assertEquals(1, c.getInt(1))
        }
        db.query("SELECT COUNT(*) FROM daily_words").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM lesson_session").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }

    /**
     * US-41: v5 (A1–A2) ve v6 (B1–C1) katalog güncellemeleri. Eski içerik asset'teki içerikle değişir;
     * kullanıcının ilerlemesi, günün listesi ve asset'te olmayan eski kelimeler olduğu gibi kalır.
     */
    @Test
    fun v4tenV5eKatalogAssettenYenilenirIlerlemeKorunur() = assertCatalogRefresh(4, 5)

    @Test
    fun v5tenV6yaKatalogAssettenYenilenirIlerlemeKorunur() = assertCatalogRefresh(5, 6)

    private fun assertCatalogRefresh(from: Int, to: Int) {
        helper.createDatabase(TEST_DB, from).apply {
            insertWord(id = 1, english = "abandon", turkish = "ESKİ KARŞILIK")
            insertWord(id = OLD_ONLY_ID, english = "oldword", turkish = "eski")
            execSQL("INSERT INTO word_progress (wordId, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate) VALUES (1, 2.3, 6, 2, 0, 1, 500)")
            execSQL("INSERT INTO daily_words (day, wordId) VALUES (20000, 1)")
            execSQL("INSERT INTO user_progress (userId, level, dailyGoal, currentStreak, longestStreak, lastStudyDate, totalWordsLearned, totalCorrectAnswers, totalAnswers, wordOffset, todayOffset, todaySeenCount, lastQuizCompletedDate, lastDayStartDate) VALUES (1, 'B1', 10, 4, 9, 0, 0, 0, 0, 0, 0, 0, 0, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, to, true, CatalogRefreshMigration(context, from, to))

        val words = db.query("SELECT ${CONTENT_COLUMNS.joinToString()} FROM words").use { c ->
            buildMap { while (c.moveToNext()) put(c.getInt(0), (1 until c.columnCount).map(c::getString)) }
        }
        val catalog = assetCatalog()
        assertEquals("Asset'teki her kelime asset içeriğiyle", catalog, words - OLD_ONLY_ID)
        assertTrue("Asset'te olmayan eski kelime silinmez", OLD_ONLY_ID in words)

        db.query("SELECT easeFactor, intervalDays, repetitionCount, isSaved, nextReviewDate FROM word_progress").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals(2.3, c.getDouble(0), 0.0001)
            assertEquals(6, c.getInt(1))
            assertEquals(2, c.getInt(2))
            assertEquals(1, c.getInt(3))
            assertEquals(500L, c.getLong(4))
        }
        db.query("SELECT wordId FROM daily_words").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.query("SELECT level, currentStreak FROM user_progress").use { c ->
            c.moveToFirst(); assertEquals("B1", c.getString(0)); assertEquals(4, c.getInt(1))
        }
        db.close()
    }

    /** Asset'teki katalog: id → içerik sütunları (english, turkish, ...). */
    private fun assetCatalog(): Map<Int, List<String>> {
        val copy = File.createTempFile("asset", ".db", context.cacheDir)
        try {
            context.assets.open("worday.db").use { input -> copy.outputStream().use { input.copyTo(it) } }
            return SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT ${CONTENT_COLUMNS.joinToString()} FROM words", null).use { c ->
                    buildMap { while (c.moveToNext()) put(c.getInt(0), (1 until c.columnCount).map(c::getString)) }
                }
            }
        } finally {
            copy.delete()
        }
    }

    private fun SupportSQLiteDatabase.insertWord(id: Int, english: String, turkish: String) = execSQL(
        "INSERT INTO words (${CONTENT_COLUMNS.joinToString()}) VALUES (?, ?, ?, 'eski tanım', '', '', '', 'A1', 'NOUN')",
        arrayOf<Any>(id, english, turkish),
    )

    private fun openWithRoom(): WordayDatabase =
        Room.databaseBuilder(context, WordayDatabase::class.java, TEST_DB)
            .addMigrations(*allMigrations(context))
            .allowMainThreadQueries()
            .build()
            .also { it.openHelper.writableDatabase } // migration + şema doğrulamasını hemen çalıştır

    private fun SupportSQLiteDatabase.insertV1Word(
        id: Int,
        easeFactor: Double = 2.5,
        intervalDays: Int = 1,
        repetitionCount: Int = 0,
        isLearned: Boolean = false,
        isSaved: Boolean = false,
        nextReviewDate: Long = 0L,
    ) = execSQL(
        """
        INSERT INTO words (id, english, turkish, definition, ipa, exampleSentence1, exampleSentence2, level, type,
                           easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate)
        VALUES (?, ?, ?, '', '', '', '', 'A1', 'NOUN', ?, ?, ?, ?, ?, ?)
        """.trimIndent(),
        arrayOf<Any>(id, "word$id", "kelime$id", easeFactor, intervalDays, repetitionCount,
            if (isLearned) 1 else 0, if (isSaved) 1 else 0, nextReviewDate),
    )

    private fun SupportSQLiteDatabase.insertV1Progress(currentStreak: Int) = execSQL(
        """
        INSERT INTO user_progress (userId, level, dailyGoal, currentStreak, longestStreak, lastStudyDate,
            totalWordsLearned, totalCorrectAnswers, totalAnswers, wordOffset, todayOffset, todaySeenCount,
            lastQuizCompletedDate, lastDayStartDate)
        VALUES (1, 'A1', 10, ?, ?, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        """.trimIndent(),
        arrayOf<Any>(currentStreak, currentStreak),
    )

    private companion object {
        const val TEST_DB = "migration-test.db"
        const val OLD_ONLY_ID = 999_999
        val CONTENT_COLUMNS = listOf(
            "id", "english", "turkish", "definition", "ipa", "exampleSentence1", "exampleSentence2", "level", "type",
        )
        const val V1_IDENTITY_HASH = "181fff3bb9c4b7c5767ca7b6bf3500d7"

        /** Sprint 1'deki assets/worday.db şeması (user_version 0, DEFAULT'lu sütunlar). */
        val LEGACY_ASSET_SCHEMA = listOf(
            """CREATE TABLE words (id INTEGER PRIMARY KEY NOT NULL, english TEXT NOT NULL, turkish TEXT NOT NULL,
                definition TEXT NOT NULL DEFAULT '', ipa TEXT NOT NULL DEFAULT '',
                exampleSentence1 TEXT NOT NULL DEFAULT '', exampleSentence2 TEXT NOT NULL DEFAULT '',
                level TEXT NOT NULL, type TEXT NOT NULL, easeFactor REAL NOT NULL DEFAULT 2.5,
                intervalDays INTEGER NOT NULL DEFAULT 1, repetitionCount INTEGER NOT NULL DEFAULT 0,
                isLearned INTEGER NOT NULL DEFAULT 0, isSaved INTEGER NOT NULL DEFAULT 0,
                nextReviewDate INTEGER NOT NULL DEFAULT 0)""",
            """CREATE TABLE user_progress (userId INTEGER PRIMARY KEY NOT NULL DEFAULT 1, level TEXT NOT NULL DEFAULT 'A1',
                dailyGoal INTEGER NOT NULL DEFAULT 10, currentStreak INTEGER NOT NULL DEFAULT 0,
                longestStreak INTEGER NOT NULL DEFAULT 0, lastStudyDate INTEGER NOT NULL DEFAULT 0,
                totalWordsLearned INTEGER NOT NULL DEFAULT 0, totalCorrectAnswers INTEGER NOT NULL DEFAULT 0,
                totalAnswers INTEGER NOT NULL DEFAULT 0, wordOffset INTEGER NOT NULL DEFAULT 0,
                todayOffset INTEGER NOT NULL DEFAULT 0, todaySeenCount INTEGER NOT NULL DEFAULT 0,
                lastQuizCompletedDate INTEGER NOT NULL DEFAULT 0, lastDayStartDate INTEGER NOT NULL DEFAULT 0)""",
            """CREATE TABLE daily_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, date INTEGER NOT NULL,
                wordsStudied INTEGER NOT NULL, correctAnswers INTEGER NOT NULL, totalAnswers INTEGER NOT NULL,
                isCompleted INTEGER NOT NULL DEFAULT 0)""",
            "CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
        )
    }
}
