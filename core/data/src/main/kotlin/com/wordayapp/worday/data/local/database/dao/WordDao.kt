package com.wordayapp.worday.data.local.database.dao

import androidx.room.*
import com.wordayapp.worday.data.local.database.entity.WordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWords(words: List<WordEntity>)

    @Update
    suspend fun updateWord(word: WordEntity)

    @Update
    suspend fun updateWords(words: List<WordEntity>)

    @Query("SELECT * FROM words WHERE id = :id")
    suspend fun getWordById(id: Int): WordEntity?

    /** Daha önce çalışılmış (nextReviewDate > 0) ve tekrar zamanı gelmiş kelimeler; en gecikmiş önce. */
    @Query("SELECT * FROM words WHERE nextReviewDate > 0 AND nextReviewDate <= :now ORDER BY nextReviewDate")
    fun getWordsDueForReview(now: Long): Flow<List<WordEntity>>

    @Query("""
        SELECT * FROM words
        WHERE level = :level AND nextReviewDate = 0
        ORDER BY (id * 2654435761) % 999999937, id
        LIMIT :count OFFSET :offset
    """)
    fun getDailyWords(level: String, count: Int, offset: Int): Flow<List<WordEntity>>
    @Query("SELECT * FROM words WHERE isSaved = 1")
    fun getSavedWords(): Flow<List<WordEntity>>

    @Query("UPDATE words SET isSaved = 1 WHERE id = :wordId")
    suspend fun saveWord(wordId: Int)

    @Query("UPDATE words SET isSaved = 0 WHERE id = :wordId")
    suspend fun unsaveWord(wordId: Int)

    @Query("SELECT * FROM words ORDER BY RANDOM() LIMIT 20")
    suspend fun getLevelTestWords(): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words WHERE isLearned = 1")
    fun getLearnedWordCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM words")
    suspend fun getTotalWordCount(): Int

    @Query("""
        SELECT * FROM words
        WHERE level = :level
        ORDER BY RANDOM()
        LIMIT :count
    """)
    suspend fun getLevelTestWords(level: String, count: Int): List<WordEntity>
}