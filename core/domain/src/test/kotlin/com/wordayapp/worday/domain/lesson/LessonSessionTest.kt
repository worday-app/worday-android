package com.wordayapp.worday.domain.lesson

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Ders akışı (LessonSession)")
class LessonSessionTest {

    private val words = (1..10).map { lessonWord(it) }
    private val candidates = (101..130).map { lessonWord(it) }
    private fun start() = LessonSession.start(words, candidates, LessonBuilder(5))

    /** Mevcut alıştırmanın tüm kelimelerini [correct] kararına göre cevaplayıp sonrakine geçer. */
    private fun LessonSession.play(correct: (LessonSession, Int) -> Boolean): LessonSession {
        var s = this
        s.current!!.words.forEach { w -> s = s.answer(w.id, correct(s, w.id)) }
        return s.next()
    }

    /** Ders bitene kadar oynar; ziyaret edilen (aşama, tekrar mı) sırasını da döner. */
    private fun LessonSession.playToEnd(correct: (LessonSession, Int) -> Boolean): Pair<LessonSession, List<Pair<LessonStage, Boolean>>> {
        var s = this
        val visited = mutableListOf<Pair<LessonStage, Boolean>>()
        while (!s.isFinished) {
            if (visited.lastOrNull() != (s.stage to s.isReview)) visited += s.stage to s.isReview
            s = s.play(correct)
        }
        return s to visited
    }

    @Test
    fun `hepsi dogruysa 5 asama sirayla, tekrar turu yok, 50de 50`() {
        val (end, visited) = start().playToEnd { _, _ -> true }
        assertEquals(LessonStage.entries.map { it to false }, visited)
        assertEquals(50, end.result.correct)
        assertEquals(50, end.result.total)
        assertTrue(end.result.passed)
        assertNull(end.current)
        assertEquals(1f, end.progress)
    }

    @Test
    fun `yanlis yapilan kelimeler asama sonunda puansiz tekrar edilir`() {
        val wrongInRecognize = setOf(1, 2)
        var s = start()
        while (s.stage == LessonStage.RECOGNIZE && !s.isReview) s = s.play { _, id -> id !in wrongInRecognize }

        assertTrue(s.isReview)
        assertEquals(LessonStage.RECOGNIZE, s.stage)
        assertEquals(wrongInRecognize, s.plan.exercises.flatMap { it.words }.map { it.id }.toSet())
        // Tekrarda doğru bilmek puanı değiştirmez
        while (s.isReview) s = s.play { _, _ -> true }
        assertEquals(LessonStage.RECALL, s.stage)
        assertEquals(8, s.answers.byStage.getValue(LessonStage.RECOGNIZE).count { it.value })
    }

    @Test
    fun `ayni kelimeye ikinci cevap ve tekrar turundaki cevap sayilmaz`() {
        val s = start()
        val id = s.current!!.words.first().id
        val answered = s.answer(id, false).answer(id, true)
        assertEquals(mapOf(id to false), answered.pending)
    }

    @Test
    fun `kalinca sadece zayif asamalar tekrar edilir, digerlerinin puani korunur`() {
        val weak = setOf(LessonStage.MATCH, LessonStage.CLOZE, LessonStage.TYPE)
        val (failed, _) = start().playToEnd { s, _ -> s.isReview || s.stage !in weak }
        assertFalse(failed.result.passed) // 20/50
        assertEquals(weak.toList(), failed.result.weakStages)

        val (end, visited) = failed.retryWeakStages().playToEnd { _, _ -> true }
        assertEquals(weak.map { it to false }, visited)
        assertEquals(50, end.result.correct)
        assertTrue(end.result.passed)
    }

    @Test
    fun `gecilen derste zayif asama tekrari bir sey yapmaz`() {
        val (end, _) = start().playToEnd { _, _ -> true }
        assertSame(end, end.retryWeakStages())
    }

    @Test
    fun `ilerleme asama icinde artar ve tekrar turunda asama bitmis sayilir`() {
        var s = start()
        assertEquals(0f, s.progress)
        s = s.play { _, _ -> true }
        assertEquals(1f / 10 / 5, s.progress, 1e-6f)
        while (s.stage == LessonStage.RECOGNIZE && !s.isReview) s = s.play { _, id -> id != 1 }
        assertTrue(s.isReview)
        assertEquals(1f / 5, s.progress, 1e-6f)
    }

    @Test
    fun `eslestirme asamasinda bir alistirma 5 kelimeyi puanlar`() {
        var s = start()
        while (s.stage != LessonStage.MATCH) s = s.play { _, _ -> true }
        assertEquals(2, s.exercisesInStage)
        assertEquals(5, s.current!!.words.size)
    }
}
