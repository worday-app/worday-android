package com.wordayapp.worday.domain.repository

import com.wordayapp.worday.domain.model.LevelProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface WordRepository {
    /** Tekrar zamanı [now] anında gelmiş kelimeler (en gecikmiş önce); kelimeler güncellenince yeniden yayınlanır. */
    fun getWordsDueForReview(now: Long): Flow<List<Word>>

    /** Tekrar oturumu için [now] anında zamanı gelmiş en fazla [limit] kelime, en gecikmiş önce. */
    suspend fun getReviewBatch(now: Long, limit: Int): List<Word>

    /**
     * [day] gününün kelime listesi. Liste günün ilk isteğinde seviyedeki hiç çalışılmamış kelimelerden
     * ([count] adet, sabit sırayla) seçilir ve kaydedilir; o gün boyunca — quiz bittikten sonra da — aynı kalır.
     */
    suspend fun getOrCreateWordsForDay(day: LocalDate, level: WordLevel, count: Int): List<Word>

    /** Sıradaki yeni kelimeler (önizleme): [day] listesinde olmayan, hiç çalışılmamış kelimeler. */
    suspend fun getUpcomingWords(day: LocalDate, level: WordLevel, count: Int): List<Word>
    /** Çeldirici adayları: [level] seviyesinden en fazla [limit] kelime, [seed]'e bağlı tekrarlanabilir sırada. */
    suspend fun getDistractorCandidates(level: WordLevel, seed: Long, limit: Int): List<Word>

    /** Seviye başına toplam / öğrenilen / öğreniliyor kelime sayısı ([LevelProgress]'teki sayım kuralıyla). */
    fun observeLevelProgress(): Flow<List<LevelProgress>>

    fun getSavedWords(): Flow<List<Word>>
    suspend fun getWordById(id: Int): Word?
    suspend fun updateWord(word: Word)
    suspend fun updateWords(words: List<Word>)
    suspend fun saveWord(wordId: Int)
    suspend fun unsaveWord(wordId: Int)
}
