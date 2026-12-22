package com.wordayapp.worday.data.repository

import com.wordayapp.worday.data.local.database.dao.LessonSessionDao
import com.wordayapp.worday.data.local.database.entity.LessonSessionEntity
import com.wordayapp.worday.domain.lesson.LessonSnapshot
import com.wordayapp.worday.domain.lesson.LessonSnapshotCodec as Codec
import com.wordayapp.worday.domain.repository.LessonSnapshotRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LessonSnapshotRepositoryImpl @Inject constructor(
    private val dao: LessonSessionDao,
) : LessonSnapshotRepository {

    override fun observe(): Flow<LessonSnapshot?> = dao.observe().map { it?.toDomainOrNull() }

    override suspend fun get(): LessonSnapshot? = dao.get()?.toDomainOrNull()

    override suspend fun save(snapshot: LessonSnapshot) = dao.save(snapshot.toEntity())

    override suspend fun clear() = dao.clear()
}

/** Okunamayan kayıt (bozuk metin) yok sayılır: ders baştan başlar, uygulama çökmez. */
private fun LessonSessionEntity.toDomainOrNull(): LessonSnapshot? = runCatching {
    LessonSnapshot(
        day = day,
        wordIds = Codec.decodeIds(wordIds),
        stageOrder = Codec.decodeStages(stageOrder),
        stageIndex = stageIndex,
        exerciseIndex = exerciseIndex,
        isReview = isReview,
        attempt = attempt,
        pending = Codec.decodeAnswerMap(pending),
        answers = Codec.decodeAnswers(answers),
        isFinished = isFinished,
    )
}.getOrNull()

private fun LessonSnapshot.toEntity() = LessonSessionEntity(
    day = day,
    wordIds = Codec.encodeIds(wordIds),
    stageOrder = Codec.encodeStages(stageOrder),
    stageIndex = stageIndex,
    exerciseIndex = exerciseIndex,
    isReview = isReview,
    attempt = attempt,
    pending = Codec.encodeAnswerMap(pending),
    answers = Codec.encodeAnswers(answers),
    isFinished = isFinished,
)
