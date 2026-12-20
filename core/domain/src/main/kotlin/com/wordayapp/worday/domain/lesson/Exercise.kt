package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.Word

/** Dersteki tek bir ekran. Bir alıştırma bir veya (eşleştirmede) birden çok kelimeyi puanlar. */
sealed interface Exercise {
    val stage: LessonStage

    /** Bu alıştırmanın puanladığı kelimeler; her kelime bir "adım" sayılır. */
    val words: List<Word>
}

/** Çoktan seçmeli soru (Tanı, Hatırla, Cümlede kullan). */
data class ChoiceExercise(
    override val stage: LessonStage,
    val word: Word,
    val prompt: ChoicePrompt,
    val options: List<String>,
    val correctIndex: Int,
) : Exercise {
    override val words: List<Word> get() = listOf(word)
}

/** Soruda ne gösterildiği. */
sealed interface ChoicePrompt {
    /** İngilizce kelime gösterilir, Türkçe anlamı sorulur. */
    data object EnglishWord : ChoicePrompt

    /** Türkçe anlam gösterilir, İngilizce kelime sorulur. */
    data class TurkishMeaning(val turkish: String) : ChoicePrompt

    /** Cümle, kelimenin yeri boş bırakılarak gösterilir: `before ____ after`. Doğru cevaptan sonra [answer] gösterilir. */
    data class Sentence(val before: String, val answer: String, val after: String) : ChoicePrompt

    /** Cümlede kelime bulunamazsa (ör. `break` → `broke`) yerine tanım gösterilir. */
    data class Definition(val text: String) : ChoicePrompt
}

/**
 * Eşleştirme turu. Sol sütun [words] sırasıyla İngilizce, sağ sütun [turkishOrder] sırasıyla Türkçe gösterilir.
 * Bir kelime, ilk denemede doğru eşleştirildiyse doğru sayılır.
 */
data class MatchExercise(
    override val words: List<Word>,
    val turkishOrder: List<Word>,
) : Exercise {
    override val stage: LessonStage get() = LessonStage.MATCH
}

/** Tanımdan kelimeyi yazma. [definition] kelimenin kendisi gizlenmiş ve kısaltılmış hâlidir. */
data class TypeExercise(
    val word: Word,
    val definition: String,
    val turkish: String,
    val hint: String,
) : Exercise {
    override val stage: LessonStage get() = LessonStage.TYPE
    override val words: List<Word> get() = listOf(word)
}

/** Bir aşamanın alıştırmaları. */
data class StagePlan(val stage: LessonStage, val exercises: List<Exercise>) {
    val stepCount: Int get() = exercises.sumOf { it.words.size }
}

/** Günün dersi: aşamalar sırayla. */
data class LessonPlan(val stages: List<StagePlan>) {
    val stepCount: Int get() = stages.sumOf { it.stepCount }
}
