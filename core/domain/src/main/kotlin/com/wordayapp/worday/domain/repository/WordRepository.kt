package com.wordayapp.worday.domain.repository

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface WordRepository {
    fun getWordsDueForReview(): Flow<List<Word>>

    /**
     * [day] gününün kelime listesi. Liste günün ilk isteğinde seviyedeki hiç çalışılmamış kelimelerden
     * ([count] adet, sabit sırayla) seçilir ve kaydedilir; o gün boyunca — quiz bittikten sonra da — aynı kalır.
     */
    suspend fun getOrCreateWordsForDay(day: LocalDate, level: WordLevel, count: Int): List<Word>

    /** Sıradaki yeni kelimeler (önizleme): [day] listesinde olmayan, hiç çalışılmamış kelimeler. */
    suspend fun getUpcomingWords(day: LocalDate, level: WordLevel, count: Int): List<Word>
    /** Çeldirici adayları: [level] seviyesinden en fazla [limit] kelime, [seed]'e bağlı tekrarlanabilir sırada. */
    suspend fun getDistractorCandidates(level: WordLevel, seed: Long, limit: Int): List<Word>

    fun getSavedWords(): Flow<List<Word>>
    suspend fun getWordById(id: Int): Word?
    suspend fun updateWord(word: Word)
    suspend fun updateWords(words: List<Word>)
    suspend fun saveWord(wordId: Int)
    suspend fun unsaveWord(wordId: Int)
    suspend fun getLevelTestWords(): List<Word>
    suspend fun getLevelTestWords(level: WordLevel, count: Int): List<Word>
}
