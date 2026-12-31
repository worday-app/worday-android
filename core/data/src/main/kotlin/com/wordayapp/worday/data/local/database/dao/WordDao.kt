package com.wordayapp.worday.data.local.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.wordayapp.worday.data.local.database.entity.LevelCountRow
import com.wordayapp.worday.data.local.database.entity.WordEntity
import com.wordayapp.worday.data.local.database.entity.WordProgressEntity
import com.wordayapp.worday.data.local.database.entity.WordWithProgress
import kotlinx.coroutines.flow.Flow

/**
 * Kelime sorguları her zaman `words` (içerik) ile `word_progress` (kullanıcı verisi) birleşimini döner.
 * İlerleme satırı olmayan kelimeler varsayılan değerlerle gelir.
 *
 * Not: minSdk 26'daki SQLite (3.18) `INSERT ... ON CONFLICT DO UPDATE` desteklemez; bu yüzden
 * yazma işlemleri "satır yoksa varsayılanla oluştur, sonra güncelle" şeklinde, tek transaction'da yapılır.
 */
@Dao
abstract class WordDao {

    // ---------- İçerik (katalog) ----------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertWords(words: List<WordEntity>)

    @Query("SELECT COUNT(*) FROM words")
    abstract suspend fun getTotalWordCount(): Int

    // ---------- Okuma (içerik + ilerleme) ----------

    @Query("SELECT $WORD_WITH_PROGRESS WHERE w.id = :id")
    abstract suspend fun getWordById(id: Int): WordWithProgress?

    /** Daha önce çalışılmış (nextReviewDate > 0) ve tekrar zamanı gelmiş kelimeler; en gecikmiş önce. */
    @Query(
        """
        SELECT $WORD_COLUMNS, $PROGRESS_COLUMNS
        FROM word_progress p INNER JOIN words w ON w.id = p.wordId
        WHERE p.nextReviewDate > 0 AND p.nextReviewDate <= :now
        ORDER BY p.nextReviewDate, w.id
        """
    )
    abstract fun getWordsDueForReview(now: Long): Flow<List<WordWithProgress>>

    /** Tekrar oturumu (US-07): tekrar zamanı gelmiş en fazla [limit] kelime, en gecikmiş önce. */
    @Query(
        """
        SELECT $WORD_COLUMNS, $PROGRESS_COLUMNS
        FROM word_progress p INNER JOIN words w ON w.id = p.wordId
        WHERE p.nextReviewDate > 0 AND p.nextReviewDate <= :now
        ORDER BY p.nextReviewDate, w.id
        LIMIT :limit
        """
    )
    abstract suspend fun getReviewBatch(now: Long, limit: Int): List<WordWithProgress>

    // ---------- Günün kelimeleri (US-08) ----------

    /** O güne atanmış kelimeler; quiz bitse (kelimeler çalışılmış olsa) bile aynı liste döner. */
    @Query("SELECT $WORD_WITH_PROGRESS INNER JOIN daily_words d ON d.wordId = w.id WHERE d.day = :day ORDER BY $POOL_ORDER")
    abstract suspend fun getWordsForDay(day: Long): List<WordWithProgress>

    @Query("SELECT COUNT(*) FROM daily_words WHERE day = :day")
    protected abstract suspend fun countWordsForDay(day: Long): Int

    /**
     * Havuzun başındaki [count] kelimeyi o güne atar: seviyedeki hiç çalışılmamış kelimeler, sabit sırayla.
     *
     * Katalogda aynı İngilizce kelime farklı türlerde ayrı kayıt olabilir (`advance` sıfat/isim/fiil; bkz. US-41).
     * Aynı gün aynı kelime iki kez gelmesin diye her İngilizce kelimeden tek kayıt (en küçük id) alınır;
     * bir anlamı zaten çalışılmış kelimenin diğer kayıtları da yeni kelime olarak gelmez.
     */
    @Query(
        """
        INSERT OR IGNORE INTO daily_words (day, wordId)
        SELECT :day, MIN(w.id) FROM words w LEFT JOIN word_progress p ON p.wordId = w.id
        WHERE w.level = :level AND COALESCE(p.nextReviewDate, 0) = 0
          AND lower(w.english) NOT IN ($STUDIED_ENGLISH)
        GROUP BY lower(w.english)
        ORDER BY $GROUP_ORDER
        LIMIT :count
        """
    )
    protected abstract suspend fun assignNewWords(day: Long, level: String, count: Int)

    /**
     * Günün listesini döner; gün için henüz liste yoksa oluşturur. Tek transaction'da çalıştığı için
     * Home, Learn ve Quiz aynı anda çağırsa da tek bir liste oluşur.
     * Dün bitirilmemiş (çalışılmamış) kelimeler havuzda kaldığı için bugünün listesine yeniden girer; atlanan kelime olmaz.
     */
    @Transaction
    open suspend fun getOrCreateWordsForDay(day: Long, level: String, count: Int): List<WordWithProgress> {
        if (countWordsForDay(day) == 0) assignNewWords(day, level, count)
        return getWordsForDay(day)
    }

    /**
     * Sıradaki yeni kelimeler (önizleme): [assignNewWords] ile aynı kurallar, ama [day] gününün listesindeki
     * kelimeler (ve aynı İngilizceyi taşıyan diğer kayıtları) hariç.
     */
    @Query(
        """
        SELECT $WORD_WITH_PROGRESS
        WHERE w.id IN (
            SELECT MIN(w.id) FROM words w LEFT JOIN word_progress p ON p.wordId = w.id
            WHERE w.level = :level AND COALESCE(p.nextReviewDate, 0) = 0
              AND lower(w.english) NOT IN ($STUDIED_ENGLISH)
              AND lower(w.english) NOT IN (
                  SELECT lower(dw.english) FROM daily_words d INNER JOIN words dw ON dw.id = d.wordId WHERE d.day = :day
              )
            GROUP BY lower(w.english)
            ORDER BY $GROUP_ORDER
            LIMIT :count
        )
        ORDER BY $POOL_ORDER
        """
    )
    abstract suspend fun getUpcomingWords(day: Long, level: String, count: Int): List<WordWithProgress>

    /**
     * Çeldirici adayları: aynı seviyeden kelimeler, gün bazlı [seed] ile karışık ama tekrarlanabilir sırada
     * (aynı gün aynı adaylar → "Tekrar dene" aynı şıkları üretir).
     */
    @Query(
        """
        SELECT $WORD_WITH_PROGRESS
        WHERE w.level = :level
        ORDER BY ((w.id + :seed) * 2654435761) % 999999937, w.id
        LIMIT :limit
        """
    )
    abstract suspend fun getDistractorCandidates(level: String, seed: Long, limit: Int): List<WordWithProgress>

    @Query(
        """
        SELECT $WORD_COLUMNS, $PROGRESS_COLUMNS
        FROM word_progress p INNER JOIN words w ON w.id = p.wordId
        WHERE p.isSaved = 1
        """
    )
    abstract fun getSavedWords(): Flow<List<WordWithProgress>>

    @Query("SELECT COUNT(*) FROM word_progress WHERE isLearned = 1")
    abstract fun getLearnedWordCount(): Flow<Int>

    /**
     * Seviye dağılımı (US-23). Önce her İngilizce kelime tek satıra iner (türleri birleşir, en düşük seviyesi
     * alınır; seviye adları A1 < A2 < B1 < B2 < C1 olarak alfabetik sıralı). Kelimenin herhangi bir kaydı
     * öğrenilmişse "öğrenilen", öğrenilmemiş ama çalışılmışsa "öğreniliyor" sayılır.
     */
    @Query(
        """
        SELECT lv AS level, COUNT(*) AS total,
               SUM(learned) AS learned,
               SUM(CASE WHEN learned = 0 THEN studied ELSE 0 END) AS learning
        FROM (
            SELECT MIN(w.level) AS lv,
                   MAX(COALESCE(p.isLearned, 0)) AS learned,
                   MAX(CASE WHEN p.nextReviewDate > 0 THEN 1 ELSE 0 END) AS studied
            FROM words w LEFT JOIN word_progress p ON p.wordId = w.id
            GROUP BY lower(w.english)
        )
        GROUP BY lv
        ORDER BY lv
        """
    )
    abstract fun observeLevelCounts(): Flow<List<LevelCountRow>>

    // ---------- Yazma (sadece word_progress) ----------

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertProgressIfAbsent(progress: List<WordProgressEntity>)

    @Query(
        """
        UPDATE word_progress SET
            easeFactor = :easeFactor, intervalDays = :intervalDays, repetitionCount = :repetitionCount,
            isLearned = :isLearned, nextReviewDate = :nextReviewDate
        WHERE wordId = :wordId
        """
    )
    protected abstract suspend fun updateStudyState(
        wordId: Int,
        easeFactor: Float,
        intervalDays: Int,
        repetitionCount: Int,
        isLearned: Boolean,
        nextReviewDate: Long,
    )

    @Query("UPDATE word_progress SET isSaved = :saved WHERE wordId = :wordId")
    protected abstract suspend fun updateSaved(wordId: Int, saved: Boolean)

    /**
     * SM-2 sonucunu yazar. `isSaved`'e bilerek dokunmaz: quiz sürerken kullanıcı kelimeyi
     * kaydederse, quiz sonucu bu tercihi eski değerle ezmemeli.
     */
    @Transaction
    open suspend fun updateStudyStates(progress: List<WordProgressEntity>) {
        insertProgressIfAbsent(progress.map { WordProgressEntity(wordId = it.wordId) })
        progress.forEach {
            updateStudyState(it.wordId, it.easeFactor, it.intervalDays, it.repetitionCount, it.isLearned, it.nextReviewDate)
        }
    }

    @Transaction
    open suspend fun setSaved(wordId: Int, saved: Boolean) {
        insertProgressIfAbsent(listOf(WordProgressEntity(wordId = wordId)))
        updateSaved(wordId, saved)
    }

    companion object {
        private const val WORD_COLUMNS =
            "w.id, w.english, w.turkish, w.definition, w.ipa, w.exampleSentence1, w.exampleSentence2, w.level, w.type"

        private const val PROGRESS_COLUMNS = """
            COALESCE(p.easeFactor, ${WordProgressEntity.DEFAULT_EASE_FACTOR}) AS easeFactor,
            COALESCE(p.intervalDays, ${WordProgressEntity.DEFAULT_INTERVAL_DAYS}) AS intervalDays,
            COALESCE(p.repetitionCount, 0) AS repetitionCount,
            COALESCE(p.isLearned, 0) AS isLearned,
            COALESCE(p.isSaved, 0) AS isSaved,
            COALESCE(p.nextReviewDate, 0) AS nextReviewDate"""

        /** Yeni kelime havuzunun sırası: herkes için aynı, ama alfabetik olmayan karışık sıra. */
        private const val POOL_ORDER = "(w.id * 2654435761) % 999999937, w.id"

        /** Gruplanmış (her İngilizce kelimeden tek kayıt) havuzun sırası; [POOL_ORDER] ile aynı karışım. */
        private const val GROUP_ORDER = "(MIN(w.id) * 2654435761) % 999999937, MIN(w.id)"

        /** Bir anlamı çalışılmış (tekrar takviminde olan) İngilizce kelimeler. */
        private const val STUDIED_ENGLISH =
            "SELECT lower(sw.english) FROM word_progress sp INNER JOIN words sw ON sw.id = sp.wordId WHERE sp.nextReviewDate > 0"

        /** "SELECT" sonrası: içerik + ilerleme, ilerleme satırı olmasa da her kelime gelir. */
        private const val WORD_WITH_PROGRESS =
            "$WORD_COLUMNS, $PROGRESS_COLUMNS FROM words w LEFT JOIN word_progress p ON p.wordId = w.id"
    }
}
