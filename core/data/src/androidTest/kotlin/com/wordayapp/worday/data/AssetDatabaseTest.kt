package com.wordayapp.worday.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.migration.ALL_MIGRATIONS
import com.wordayapp.worday.domain.model.WordLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Yeni kurulum: `assets/worday.db` uygulamanın beklediği şemayla birebir uyumlu mu?
 * Uyumsuzsa Room açılışta hata verir; bu test onu CI'da yakalar (asset'i yeniden üretmeyi unutmak gibi).
 */
@RunWith(AndroidJUnit4::class)
class AssetDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: WordayDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(TEST_DB)
        db = Room.databaseBuilder(context, WordayDatabase::class.java, TEST_DB)
            .createFromAsset("worday.db") // uygulamadaki DatabaseModule ile aynı ayarlar
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun assetAcilirVeSurumuGuncelSemayladir() {
        val sqlite = db.openHelper.writableDatabase // şema doğrulaması burada çalışır
        assertEquals(WordayDatabase.VERSION, sqlite.version)
    }

    @Test
    fun yeniKurulumdaKatalogDoluKullaniciVerisiBostur() = runBlocking {
        assertTrue("Katalog boş olmamalı", db.wordDao().getTotalWordCount() > 1000)
        assertEquals(0, db.wordDao().getLearnedWordCount().first())
        assertTrue(db.wordDao().getSavedWords().first().isEmpty())
        assertEquals(null, db.userProgressDao().getProgress())

        WordLevel.WITH_CONTENT.forEachIndexed { day, level ->
            val words = db.wordDao().getOrCreateWordsForDay(day.toLong(), level.name, 10)
            assertEquals("$level seviyesinde günün kelimeleri gelmeli", 10, words.size)
        }
    }

    private companion object {
        const val TEST_DB = "asset-test.db"
    }
}
