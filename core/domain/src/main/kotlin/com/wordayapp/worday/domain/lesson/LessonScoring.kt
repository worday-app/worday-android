package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.rules.QuizRules

/**
 * Dersteki cevaplar: aşama → (kelime id → doğru mu). Değişmez; her kayıt yeni bir kopya döner.
 * Zayıf bir aşama tekrar yapılınca o aşamanın sonuçları [replaceStage] ile tamamen değiştirilir.
 * Puansız tekrarlar (aşama sonu yanlışlar, pratik) buraya yazılmaz.
 */
data class LessonAnswers(val byStage: Map<LessonStage, Map<Int, Boolean>> = emptyMap()) {

    fun record(stage: LessonStage, wordId: Int, correct: Boolean): LessonAnswers {
        val stageAnswers = byStage[stage].orEmpty()
        if (wordId in stageAnswers) return this // her kelime aşama başına bir kez puanlanır (ilk cevap geçerli)
        return copy(byStage = byStage + (stage to stageAnswers + (wordId to correct)))
    }

    fun replaceStage(stage: LessonStage, answers: Map<Int, Boolean>): LessonAnswers =
        copy(byStage = byStage + (stage to answers))

    fun wrongWordIds(stage: LessonStage): List<Int> = byStage[stage].orEmpty().filterValues { !it }.keys.toList()
}

/** Bir aşamanın skoru. */
data class StageScore(val stage: LessonStage, val correct: Int, val total: Int) {
    val isWeak: Boolean get() = total > 0 && !QuizRules.isPassed(correct, total)
}

/** Dersin sonucu. Geçme kuralı: tüm adımların en az %60'ı doğru ([QuizRules.PASS_THRESHOLD]). */
data class LessonResult(val stageScores: List<StageScore>, val wrongCountByWord: Map<Int, Int>) {
    val correct: Int get() = stageScores.sumOf { it.correct }
    val total: Int get() = stageScores.sumOf { it.total }
    val passed: Boolean get() = QuizRules.isPassed(correct, total)

    /** Kalınca yalnızca bunlar tekrar yapılır (kullanıcı kararı, 20.12.2026). */
    val weakStages: List<LessonStage> get() = stageScores.filter { it.isWeak }.map { it.stage }

    fun sm2Quality(wordId: Int): Int = LessonScoring.sm2Quality(wrongCountByWord[wordId] ?: 0)

    companion object {
        fun from(answers: LessonAnswers): LessonResult {
            val scores = LessonStage.entries.mapNotNull { stage ->
                val a = answers.byStage[stage] ?: return@mapNotNull null
                StageScore(stage, correct = a.count { it.value }, total = a.size)
            }
            val wrong = answers.byStage.values
                .flatMap { it.entries }
                .groupBy({ it.key }, { if (it.value) 0 else 1 })
                .mapValues { (_, v) -> v.sum() }
            return LessonResult(scores, wrong)
        }
    }
}

object LessonScoring {
    /**
     * Kelimenin 5 aşamadaki yanlış sayısından SM-2 notu (0–5):
     * 0 → 5 (mükemmel), 1 → 4, 2 → 3 (zorlanarak), 3+ → 2 (öğrenilmedi: ertesi gün tekrar).
     */
    fun sm2Quality(wrongCount: Int): Int = when {
        wrongCount <= 0 -> 5
        wrongCount == 1 -> 4
        wrongCount == 2 -> 3
        else -> 2
    }
}
