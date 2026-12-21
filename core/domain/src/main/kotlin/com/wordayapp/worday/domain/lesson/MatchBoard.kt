package com.wordayapp.worday.domain.lesson

/**
 * Eşleştirme turunun durumu. Önce soldan (İngilizce), sonra sağdan (Türkçe) dokunulur.
 *
 * Puan kuralı (tasarım §3): kelime ilk denemede doğru eşleştirildiyse doğru sayılır. Yanlış bir çift denendiğinde
 * soldaki kelime (cevabı aranan) yanlış sayılır; sağdaki Türkçe başka bir kelimeye ait olduğu için onun puanına dokunulmaz.
 */
data class MatchBoard(
    val exercise: MatchExercise,
    val selectedLeftId: Int? = null,
    val matchedIds: Set<Int> = emptySet(),
    val mistakeIds: Set<Int> = emptySet(),
) {
    sealed interface Outcome {
        data object None : Outcome
        /** Doğru çift: [correct] bu kelimenin puanıdır (ilk denemede mi bulundu). */
        data class Matched(val wordId: Int, val correct: Boolean) : Outcome
        /** Yanlış çift: ekranda kısa süre kırmızı gösterilir. */
        data class Mismatch(val leftId: Int, val rightId: Int) : Outcome
    }

    val isComplete: Boolean get() = matchedIds.size == exercise.words.size

    fun selectLeft(wordId: Int): MatchBoard =
        if (wordId in matchedIds) this else copy(selectedLeftId = if (selectedLeftId == wordId) null else wordId)

    /** Sağdaki [wordId]'ye ait Türkçe seçildi. */
    fun selectRight(wordId: Int): Pair<MatchBoard, Outcome> {
        val left = selectedLeftId ?: return this to Outcome.None
        if (wordId in matchedIds) return this to Outcome.None
        if (left == wordId) {
            val board = copy(selectedLeftId = null, matchedIds = matchedIds + left)
            return board to Outcome.Matched(left, correct = left !in mistakeIds)
        }
        return copy(selectedLeftId = null, mistakeIds = mistakeIds + left) to Outcome.Mismatch(left, wordId)
    }
}
