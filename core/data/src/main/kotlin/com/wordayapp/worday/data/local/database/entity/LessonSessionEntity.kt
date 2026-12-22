package com.wordayapp.worday.data.local.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Yarıda kalan günün dersi (US-19). Tabloda en fazla bir satır olur ([SINGLE_ROW_ID]).
 * Liste ve cevap sütunlarının biçimi: [com.wordayapp.worday.domain.lesson.LessonSnapshotCodec].
 *
 * @property day Yerel takvim günü, `LocalDate.toEpochDay()`.
 */
@Entity(tableName = "lesson_session")
data class LessonSessionEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val day: Long,
    val wordIds: String,
    val stageOrder: String,
    val stageIndex: Int,
    val exerciseIndex: Int,
    val isReview: Boolean,
    val attempt: Int,
    val pending: String,
    val answers: String,
    val isFinished: Boolean,
) {
    companion object {
        const val SINGLE_ROW_ID = 0
    }
}
