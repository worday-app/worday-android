package com.wordayapp.worday.domain.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate

@DisplayName("Seri kuralları")
class StreakRulesTest {

    private val today = LocalDate.of(2026, 12, 6)

    @Nested
    @DisplayName("Okuma anında geçerli seri")
    inner class Effective {
        @Test fun `hic tamamlanmamissa seri 0`() =
            assertEquals(0, StreakRules.effectiveStreak(5, null, today))

        @Test fun `bugun tamamlandiysa seri korunur`() =
            assertEquals(5, StreakRules.effectiveStreak(5, today, today))

        @Test fun `dun tamamlandiysa seri korunur - bugun hala sansi var`() =
            assertEquals(5, StreakRules.effectiveStreak(5, today.minusDays(1), today))

        @Test fun `bir gun kacirildiysa seri 0`() =
            assertEquals(0, StreakRules.effectiveStreak(5, today.minusDays(2), today))

        @Test fun `100 gun sonra acildiginda seri 0`() =
            assertEquals(0, StreakRules.effectiveStreak(42, today.minusDays(100), today))

        @Test fun `cihaz saati geri alinsa da seri sifirlanmaz`() =
            assertEquals(5, StreakRules.effectiveStreak(5, today.plusDays(3), today))

        @Test fun `bozuk negatif deger 0a cekilir`() =
            assertEquals(0, StreakRules.effectiveStreak(-3, today, today))
    }

    @Nested
    @DisplayName("Quiz tamamlandığında yeni seri")
    inner class AfterCompletion {
        @Test fun `ilk tamamlama seriyi 1 yapar`() =
            assertEquals(1, StreakRules.streakAfterCompletion(0, null, today))

        @Test fun `dun tamamlandiysa seri 1 artar`() =
            assertEquals(6, StreakRules.streakAfterCompletion(5, today.minusDays(1), today))

        @Test fun `ayni gun ikinci tamamlama seriyi artirmaz`() =
            assertEquals(5, StreakRules.streakAfterCompletion(5, today, today))

        @Test fun `gun kacirildiktan sonra seri 1den baslar`() =
            assertEquals(1, StreakRules.streakAfterCompletion(9, today.minusDays(4), today))

        @Test fun `saat geri alindiysa seri sisirilmez`() =
            assertEquals(5, StreakRules.streakAfterCompletion(5, today.plusDays(1), today))

        @Test fun `yil donumunde ardisik gunler dogru sayilir`() =
            assertEquals(
                3,
                StreakRules.streakAfterCompletion(2, LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1))
            )
    }
}
