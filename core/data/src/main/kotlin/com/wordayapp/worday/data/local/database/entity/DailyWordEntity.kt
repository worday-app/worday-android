package com.wordayapp.worday.data.local.database.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Bir günün kelime listesi (US-08). Gün ilk açıldığında seçilir ve o gün boyunca sabit kalır;
 * quiz bittikten sonra da "bugünün kelimeleri" buradan okunur (tekrar çalışma).
 *
 * @property day Yerel takvim günü, `LocalDate.toEpochDay()`.
 */
@Entity(
    tableName = "daily_words",
    primaryKeys = ["day", "wordId"],
    indices = [Index("wordId")],
)
data class DailyWordEntity(
    val day: Long,
    val wordId: Int,
)
