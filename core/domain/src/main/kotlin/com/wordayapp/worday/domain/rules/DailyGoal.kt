package com.wordayapp.worday.domain.rules

/**
 * Günlük kelime hedefi seçenekleri. 5 aşamalı derste her kelime 5 adım sürer; 20 kelime 100 adım
 * (~20 dk) ettiği için 20 seçeneği kaldırıldı (kullanıcı kararı, 20.12.2026). En uzun ders 75 adım.
 */
object DailyGoal {
    val OPTIONS: List<Int> = listOf(5, 10, 15)
    const val DEFAULT = 10
    const val MAX = 15

    /** Eski sürümde 20 seçmiş kullanıcıyı 15'e çeker; geçersiz değerleri varsayılana. */
    fun normalize(goal: Int): Int = when {
        goal <= 0 -> DEFAULT
        goal > MAX -> MAX
        else -> goal
    }
}
