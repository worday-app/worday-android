package com.wordayapp.worday.domain.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class QuizRulesTest {
    @ParameterizedTest(name = "{0}/{1} → geçti={2}")
    @CsvSource(
        "0, 0, false",   // boş quiz: 0/0 NaN olmamalı
        "6, 10, true",   // tam eşik
        "5, 10, false",
        "3, 5, true",
        "2, 5, false",
        "10, 10, true",
        "12, 20, true",
        "11, 20, false",
    )
    fun `gecme esigi yuzde 60`(correct: Int, total: Int, expected: Boolean) {
        assertEquals(expected, QuizRules.isPassed(correct, total))
    }
}
