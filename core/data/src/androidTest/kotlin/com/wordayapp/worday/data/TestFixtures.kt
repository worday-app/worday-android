package com.wordayapp.worday.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.data.local.database.entity.WordEntity
import com.wordayapp.worday.data.local.database.entity.WordProgressEntity
import com.wordayapp.worday.domain.time.TimeProvider
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * "Zaman makinesi": testler cihaz saatini değiştirmeden günler ileri gidebilir.
 * Root yetkisi veya emülatör saat ayarı gerekmez.
 */
class FakeTimeProvider(
    start: ZonedDateTime = ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, ZoneId.of("Europe/Istanbul")),
) : TimeProvider {
    var now: ZonedDateTime = start
        private set

    override fun nowMillis(): Long = now.toInstant().toEpochMilli()
    override fun zone(): ZoneId = now.zone

    fun advanceDays(days: Long) { now = now.plusDays(days) }
    fun advance(duration: Duration) { now = now.plus(duration) }
}

fun inMemoryDatabase(): WordayDatabase =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        WordayDatabase::class.java,
    ).allowMainThreadQueries().build()

/** Test kelimesi: katalog içeriği + (varsa) kullanıcı ilerlemesi. */
data class TestWord(val content: WordEntity, val progress: WordProgressEntity?)

fun testWord(
    id: Int,
    level: String = "A1",
    english: String = "word$id",
    type: String = "NOUN",
    nextReviewDate: Long = 0L,
    repetitionCount: Int = 0,
    isLearned: Boolean = false,
    isSaved: Boolean = false,
): TestWord {
    val content = WordEntity(
        id = id,
        english = english,
        turkish = "kelime$id",
        definition = "",
        ipa = "",
        exampleSentence1 = "",
        exampleSentence2 = "",
        level = level,
        type = type,
    )
    val touched = nextReviewDate != 0L || repetitionCount != 0 || isLearned || isSaved
    val progress = if (touched) {
        WordProgressEntity(
            wordId = id,
            repetitionCount = repetitionCount,
            isLearned = isLearned,
            isSaved = isSaved,
            nextReviewDate = nextReviewDate,
        )
    } else null
    return TestWord(content, progress)
}

/** Katalog satırlarını ve ilerleme satırlarını (gerçek uygulamadaki gibi ayrı tablolara) yazar. */
suspend fun WordayDatabase.insertTestWords(words: List<TestWord>) {
    wordDao().insertWords(words.map { it.content })
    val progress = words.mapNotNull { it.progress }
    if (progress.isNotEmpty()) {
        wordDao().updateStudyStates(progress)
        progress.filter { it.isSaved }.forEach { wordDao().setSaved(it.wordId, true) }
    }
}
