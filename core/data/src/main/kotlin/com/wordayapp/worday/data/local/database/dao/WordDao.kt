package com.wordayapp.worday.data.local.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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
        ORDER BY p.nextReviewDate
        """
    )
    abstract fun getWordsDueForReview(now: Long): Flow<List<WordWithProgress>>

    @Query(
        """
        SELECT $WORD_WITH_PROGRESS
        WHERE w.level = :level AND COALESCE(p.nextReviewDate, 0) = 0
        ORDER BY (w.id * 2654435761) % 999999937, w.id
        LIMIT :count OFFSET :offset
        """
    )
    abstract fun getDailyWords(level: String, count: Int, offset: Int): Flow<List<WordWithProgress>>

    @Query(
        """
        SELECT $WORD_COLUMNS, $PROGRESS_COLUMNS
        FROM word_progress p INNER JOIN words w ON w.id = p.wordId
        WHERE p.isSaved = 1
        """
    )
    abstract fun getSavedWords(): Flow<List<WordWithProgress>>

    @Query("SELECT $WORD_WITH_PROGRESS ORDER BY RANDOM() LIMIT 20")
    abstract suspend fun getLevelTestWords(): List<WordWithProgress>

    @Query("SELECT $WORD_WITH_PROGRESS WHERE w.level = :level ORDER BY RANDOM() LIMIT :count")
    abstract suspend fun getLevelTestWords(level: String, count: Int): List<WordWithProgress>

    @Query("SELECT COUNT(*) FROM word_progress WHERE isLearned = 1")
    abstract fun getLearnedWordCount(): Flow<Int>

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

        /** "SELECT" sonrası: içerik + ilerleme, ilerleme satırı olmasa da her kelime gelir. */
        private const val WORD_WITH_PROGRESS =
            "$WORD_COLUMNS, $PROGRESS_COLUMNS FROM words w LEFT JOIN word_progress p ON p.wordId = w.id"
    }
}
