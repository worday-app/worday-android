package com.wordayapp.worday.data.local.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Kullanıcının bir kelimedeki ilerlemesi (SM-2 durumu + kelime defteri).
 *
 * Satır yalnızca kullanıcı kelimeyle etkileşime girince oluşur; satırı olmayan kelime
 * "hiç çalışılmamış" demektir ve sorgularda aşağıdaki varsayılanlarla okunur.
 * `words` tablosuna foreign key bilerek konmadı: katalog yeniden kurulurken
 * kullanıcı verisinin silinmesi (CASCADE) veya işlemin engellenmesi istenmez.
 */
@Entity(
    tableName = "word_progress",
    indices = [Index("nextReviewDate"), Index("isSaved")],
)
data class WordProgressEntity(
    @PrimaryKey val wordId: Int,
    val easeFactor: Float = DEFAULT_EASE_FACTOR,
    val intervalDays: Int = DEFAULT_INTERVAL_DAYS,
    val repetitionCount: Int = 0,
    val isLearned: Boolean = false,
    val isSaved: Boolean = false,
    val nextReviewDate: Long = 0L,
) {
    companion object {
        const val DEFAULT_EASE_FACTOR = 2.5f
        const val DEFAULT_INTERVAL_DAYS = 1
    }
}
