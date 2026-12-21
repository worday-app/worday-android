package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.lesson.MatchBoard.Outcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Eşleştirme turu (MatchBoard)")
class MatchBoardTest {

    private val words = (1..3).map { lessonWord(it) }
    private val board = MatchBoard(MatchExercise(words, words.reversed()))

    @Test
    fun `soldan secmeden sagdan dokunmak bir sey yapmaz`() {
        val (b, outcome) = board.selectRight(1)
        assertEquals(Outcome.None, outcome)
        assertEquals(board, b)
    }

    @Test
    fun `ilk denemede dogru cift dogru sayilir`() {
        val (b, outcome) = board.selectLeft(1).selectRight(1)
        assertEquals(Outcome.Matched(1, correct = true), outcome)
        assertEquals(setOf(1), b.matchedIds)
        assertNull(b.selectedLeftId)
    }

    @Test
    fun `yanlis denemeden sonra bulunan kelime yanlis sayilir, sagdaki kelimenin puani etkilenmez`() {
        val (afterMiss, miss) = board.selectLeft(1).selectRight(2)
        assertEquals(Outcome.Mismatch(1, 2), miss)
        val (_, hit1) = afterMiss.selectLeft(1).selectRight(1)
        assertEquals(Outcome.Matched(1, correct = false), hit1)
        val (_, hit2) = afterMiss.selectLeft(2).selectRight(2)
        assertEquals(Outcome.Matched(2, correct = true), hit2)
    }

    @Test
    fun `eslesmis kelime tekrar secilemez, ayni sola iki dokunus secimi kaldirir`() {
        val (b, _) = board.selectLeft(1).selectRight(1)
        assertNull(b.selectLeft(1).selectedLeftId)
        assertNull(board.selectLeft(2).selectLeft(2).selectedLeftId)
    }

    @Test
    fun `tum ciftler bulununca tur biter`() {
        var b = board
        assertFalse(b.isComplete)
        words.forEach { w -> b = b.selectLeft(w.id).selectRight(w.id).first }
        assertTrue(b.isComplete)
    }
}
