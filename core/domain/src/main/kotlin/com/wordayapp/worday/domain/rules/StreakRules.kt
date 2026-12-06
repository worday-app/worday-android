package com.wordayapp.worday.domain.rules

import java.time.LocalDate

/**
 * Seri (streak) kuralları — saf fonksiyonlar.
 *
 * Seri, arka plan işinin zamanında çalışmasına bağlı olmadan, son başarılı quiz tarihinden
 * okuma anında türetilir. Böylece WorkManager gecikse bile kullanıcı doğru değeri görür.
 */
object StreakRules {

    /** Gösterilecek/geçerli seri: son tamamlama dün veya bugünse korunur, aksi halde 0. */
    fun effectiveStreak(storedStreak: Int, lastCompleted: LocalDate?, today: LocalDate): Int = when {
        lastCompleted == null -> 0
        lastCompleted.isBefore(today.minusDays(1)) -> 0
        else -> storedStreak.coerceAtLeast(0)
    }

    /** Bugün quiz başarıyla tamamlandığında yeni seri. */
    fun streakAfterCompletion(storedStreak: Int, lastCompleted: LocalDate?, today: LocalDate): Int = when {
        lastCompleted == null -> 1
        // Bugün zaten sayıldı veya cihaz saati geri alındı: değiştirme.
        !lastCompleted.isBefore(today) -> storedStreak.coerceAtLeast(1)
        lastCompleted == today.minusDays(1) -> storedStreak.coerceAtLeast(0) + 1
        else -> 1
    }
}
