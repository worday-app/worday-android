package com.wordayapp.worday.domain.repository

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import kotlinx.coroutines.flow.Flow

interface WordRepository {
    fun getWordsDueForReview(): Flow<List<Word>>

    /**
     * Seviyedeki henüz hiç çalışılmamış kelimeler, sabit sırayla.
     * [offset] bu havuz içindedir: bugün = 0, yarın = günlük hedef.
     */
    fun getDailyWords(level: WordLevel, count: Int, offset: Int = 0): Flow<List<Word>>
    fun getSavedWords(): Flow<List<Word>>
    suspend fun getWordById(id: Int): Word?
    suspend fun updateWord(word: Word)
    suspend fun updateWords(words: List<Word>)
    suspend fun saveWord(wordId: Int)
    suspend fun unsaveWord(wordId: Int)
    suspend fun getLevelTestWords(): List<Word>
    suspend fun getLevelTestWords(level: WordLevel, count: Int): List<Word>
}
