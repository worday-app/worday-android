package com.wordayapp.worday.domain.model

import java.time.LocalDate

/** Bir takvim günündeki çalışma (US-25): o gün derslerde çalışılan kelime sayısı. */
data class DayActivity(
    val date: LocalDate,
    val wordsStudied: Int,
    val isToday: Boolean,
)
