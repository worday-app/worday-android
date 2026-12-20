package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.lesson.LessonStage.CLOZE
import com.wordayapp.worday.domain.lesson.LessonStage.MATCH
import com.wordayapp.worday.domain.lesson.LessonStage.RECALL
import com.wordayapp.worday.domain.lesson.LessonStage.RECOGNIZE
import com.wordayapp.worday.domain.lesson.LessonStage.TYPE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Ders puanlaması")
class LessonScoringTest {

    /** [correctPerStage] aşama başına kaç kelimenin doğru olduğu (ilk N kelime doğru). */
    private fun answers(vararg correctPerStage: Pair<LessonStage, Int>, words: Int = 10): LessonAnswers {
        var a = LessonAnswers()
        correctPerStage.forEach { (stage, correct) ->
            (1..words).forEach { id -> a = a.record(stage, id, id <= correct) }
        }
        return a
    }

    @Test
    fun `toplam yuzde 60 ve ustu gecer`() {
        val r = LessonResult.from(answers(RECOGNIZE to 10, RECALL to 8, MATCH to 6, CLOZE to 4, TYPE to 2))
        assertEquals(30, r.correct)
        assertEquals(50, r.total)
        assertTrue(r.passed)
    }

    @Test
    fun `yuzde 60 altinda kalir ve zayif asamalar listelenir`() {
        val r = LessonResult.from(answers(RECOGNIZE to 9, RECALL to 7, MATCH to 5, CLOZE to 4, TYPE to 3))
        assertFalse(r.passed) // 28/50
        assertEquals(listOf(MATCH, CLOZE, TYPE), r.weakStages)
    }

    @Test
    fun `zayif asama tekrarlaninca sadece o asamanin puani degisir`() {
        val first = answers(RECOGNIZE to 9, RECALL to 7, MATCH to 5, CLOZE to 4, TYPE to 3)
        val retried = first
            .replaceStage(MATCH, (1..10).associateWith { true })
            .replaceStage(CLOZE, (1..10).associateWith { it <= 8 })
            .replaceStage(TYPE, (1..10).associateWith { it <= 6 })
        val r = LessonResult.from(retried)
        assertEquals(9 + 7 + 10 + 8 + 6, r.correct)
        assertTrue(r.passed)
        assertTrue(r.weakStages.isEmpty())
    }

    @Test
    fun `bir kelime asama basina bir kez puanlanir - ilk cevap gecerli`() {
        val a = LessonAnswers().record(TYPE, 1, false).record(TYPE, 1, true)
        assertEquals(mapOf(1 to false), a.byStage[TYPE])
        assertEquals(listOf(1), a.wrongWordIds(TYPE))
    }

    @Test
    fun `SM-2 notu kelimenin 5 asamadaki yanlis sayisindan`() {
        var a = LessonAnswers()
        LessonStage.entries.forEachIndexed { i, stage ->
            a = a.record(stage, 1, true)          // hiç yanlış yok
            a = a.record(stage, 2, i != 0)        // 1 yanlış
            a = a.record(stage, 3, i >= 2)        // 2 yanlış
            a = a.record(stage, 4, i == 4)        // 4 yanlış
        }
        val r = LessonResult.from(a)
        assertEquals(5, r.sm2Quality(1))
        assertEquals(4, r.sm2Quality(2))
        assertEquals(3, r.sm2Quality(3))
        assertEquals(2, r.sm2Quality(4))
    }
}
