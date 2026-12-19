package com.wordayapp.worday.data.local.database.entity

import androidx.room.Embedded

/**
 * Sorgu sonucu: kelime içeriği + kullanıcı ilerlemesi. İlerleme satırı yoksa
 * alanlar SQL'deki `COALESCE` ile varsayılan değerlere düşer (bkz. `WordDao`).
 */
data class WordWithProgress(
    @Embedded val word: WordEntity,
    val easeFactor: Float,
    val intervalDays: Int,
    val repetitionCount: Int,
    val isLearned: Boolean,
    val isSaved: Boolean,
    val nextReviewDate: Long,
) {
    val id: Int get() = word.id
}
