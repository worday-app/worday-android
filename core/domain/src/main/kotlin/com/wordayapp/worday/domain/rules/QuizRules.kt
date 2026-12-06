package com.wordayapp.worday.domain.rules

object QuizRules {
    const val PASS_THRESHOLD = 0.6f

    fun isPassed(correct: Int, total: Int): Boolean =
        total > 0 && correct.toFloat() / total.toFloat() >= PASS_THRESHOLD
}
