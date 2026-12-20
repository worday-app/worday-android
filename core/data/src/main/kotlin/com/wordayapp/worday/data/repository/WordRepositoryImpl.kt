package com.wordayapp.worday.data.repository

import com.wordayapp.worday.data.local.database.dao.WordDao
import com.wordayapp.worday.data.local.database.entity.WordProgressEntity
import com.wordayapp.worday.data.local.database.entity.WordWithProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class WordRepositoryImpl @Inject constructor(
    private val wordDao: WordDao,
    private val timeProvider: TimeProvider,
) : WordRepository {

    override fun getWordsDueForReview(): Flow<List<Word>> =
        wordDao.getWordsDueForReview(timeProvider.nowMillis()).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun getOrCreateWordsForDay(day: LocalDate, level: WordLevel, count: Int): List<Word> =
        wordDao.getOrCreateWordsForDay(day.toEpochDay(), level.name, count).map { it.toDomain() }

    override suspend fun getUpcomingWords(day: LocalDate, level: WordLevel, count: Int): List<Word> =
        wordDao.getUpcomingWords(day.toEpochDay(), level.name, count).map { it.toDomain() }

    override suspend fun getDistractorCandidates(level: WordLevel, seed: Long, limit: Int): List<Word> =
        wordDao.getDistractorCandidates(level.name, seed, limit).map { it.toDomain() }

    override fun getSavedWords(): Flow<List<Word>> =
        wordDao.getSavedWords().map { list -> list.map { it.toDomain() } }

    override suspend fun getWordById(id: Int): Word? =
        wordDao.getWordById(id)?.toDomain()

    override suspend fun updateWord(word: Word) =
        wordDao.updateStudyStates(listOf(word.toProgressEntity()))

    override suspend fun updateWords(words: List<Word>) =
        wordDao.updateStudyStates(words.map { it.toProgressEntity() })

    override suspend fun saveWord(wordId: Int) =
        wordDao.setSaved(wordId, saved = true)

    override suspend fun unsaveWord(wordId: Int) =
        wordDao.setSaved(wordId, saved = false)

    override suspend fun getLevelTestWords(): List<Word> =
        wordDao.getLevelTestWords().map { it.toDomain() }

    override suspend fun getLevelTestWords( level: WordLevel, count: Int ): List<Word> =
        wordDao.getLevelTestWords(level.name, count).map { it.toDomain() }

    // --- Mapper'lar ---

    private fun WordWithProgress.toDomain() = Word(
        id = word.id,
        english = word.english,
        turkish = word.turkish,
        definition = word.definition,
        ipa = word.ipa,
        exampleSentence1 = word.exampleSentence1,
        exampleSentence2 = word.exampleSentence2,
        // Bilinmeyen değerler çökme yerine güvenli varsayılana düşer
        level = runCatching { WordLevel.valueOf(word.level) }.getOrDefault(WordLevel.A1),
        type = runCatching { WordType.valueOf(word.type) }.getOrDefault(WordType.OTHER),
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        repetitionCount = repetitionCount,
        isLearned = isLearned,
        isSaved = isSaved,
        nextReviewDate = nextReviewDate
    )

    /** Sadece kullanıcıya ait alanlar yazılır; kelime içeriği (katalog) salt okunurdur. */
    private fun Word.toProgressEntity() = WordProgressEntity(
        wordId = id,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        repetitionCount = repetitionCount,
        isLearned = isLearned,
        isSaved = isSaved,
        nextReviewDate = nextReviewDate
    )
}
