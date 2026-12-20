package com.wordayapp.worday.domain.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DailyGoalTest {
    @Test
    fun `secenekler 5, 10, 15`() = assertEquals(listOf(5, 10, 15), DailyGoal.OPTIONS)

    @Test
    fun `eski 20 hedefi 15e cekilir, gecersiz deger varsayilana`() {
        assertEquals(15, DailyGoal.normalize(20))
        assertEquals(10, DailyGoal.normalize(10))
        assertEquals(DailyGoal.DEFAULT, DailyGoal.normalize(0))
    }
}
