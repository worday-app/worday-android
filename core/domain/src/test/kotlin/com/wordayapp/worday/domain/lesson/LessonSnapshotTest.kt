package com.wordayapp.worday.domain.lesson

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Yarıda kalan ders (LessonSnapshot)")
class LessonSnapshotTest {

    private val day = 20_000L
    private val words = (1..10).map { lessonWord(it) }
    private val candidates = (101..130).map { lessonWord(it) }
    private val builder = LessonBuilder(day)
    private fun start() = LessonSession.start(words, candidates, builder)

    /** Kelime 1–5 her aşamada yanlış (%50): ders kalınır, tekrar turları ve zayıf aşama tekrarı oluşur. */
    private val wrongIds = setOf(1, 2, 3, 4, 5)
    private fun LessonSession.step(): LessonSession {
        var s = this
        s.current!!.words.forEach { w -> s = s.answer(w.id, w.id !in wrongIds) }
        return s.next()
    }

    private fun LessonSession.restored(): LessonSession =
        LessonSession.restore(snapshot(day), words, candidates, builder)!!

    private fun assertSameState(expected: LessonSession, actual: LessonSession) {
        assertEquals(expected.stageOrder, actual.stageOrder)
        assertEquals(expected.stageIndex, actual.stageIndex)
        assertEquals(expected.isReview, actual.isReview)
        assertEquals(expected.attempt, actual.attempt)
        assertEquals(expected.isFinished, actual.isFinished)
        if (!expected.isFinished) assertEquals(expected.plan, actual.plan) // biten derste plan kullanılmaz
        assertEquals(expected.current, actual.current)
        assertEquals(expected.answers, actual.answers)
    }

    @Test
    fun `dersin her adiminda kayittan ayni soru ve ayni plan kurulur`() {
        var s = start()
        var steps = 0
        while (!s.isFinished) {
            assertSameState(s, s.restored())
            s = s.step()
            steps++
        }
        assertSameState(s, s.restored())
        assertFalse(s.result.passed)

        // Zayıf aşama tekrarı (attempt 1) da aynı şekilde kurulur
        s = s.retryWeakStages()
        while (!s.isFinished) {
            assertSameState(s, s.restored())
            s = s.step()
        }
        assertTrue(steps > 50, "Tekrar turları da denendi")
    }

    @Test
    fun `kayittan devam eden ders kesintisiz oynanan dersle ayni sonucu verir`() {
        var uninterrupted = start()
        while (!uninterrupted.isFinished) uninterrupted = uninterrupted.step()

        var resumed = start()
        while (!resumed.isFinished) resumed = resumed.step().restored()

        assertEquals(uninterrupted.answers, resumed.answers)
        assertEquals(uninterrupted.result, resumed.result)
    }

    @Test
    fun `cevaptan sonra next oncesi alinan kayit cevaplanmis soruyu tekrar gostermez`() {
        val s = start()
        val first = s.current as ChoiceExercise
        val answered = s.answer(first.word.id, true)

        val restored = answered.restored()

        assertEquals(1, restored.exerciseIndex)
        assertEquals(mapOf(first.word.id to true), restored.pending)
    }

    @Test
    fun `eslestirme turunun tumu cevaplandiysa sonraki ture gecilir`() {
        var s = start()
        while (s.stage != LessonStage.MATCH) s = s.step()
        val round = s.current as MatchExercise
        round.words.forEach { s = s.answer(it.id, true) }

        val restored = s.restored()

        assertEquals(LessonStage.MATCH, restored.stage)
        assertEquals(1, restored.exerciseIndex)
    }

    @Test
    fun `kelimeler farkli sirayla gelse de ayni plan kurulur`() {
        var s = start()
        repeat(13) { s = s.step() }

        val restored = LessonSession.restore(s.snapshot(day), words.reversed(), candidates, builder)!!

        assertSameState(s, restored)
    }

    @Test
    fun `gunun kelimeleri degistiyse kayit kullanilmaz`() {
        val snapshot = start().step().snapshot(day)
        val otherWords = (1..9).map { lessonWord(it) } + lessonWord(11)

        assertNull(LessonSession.restore(snapshot, otherWords, candidates, builder))
        assertNull(LessonSession.restore(snapshot.copy(stageIndex = 9), words, candidates, builder))
    }

    @Test
    fun `pratikte tek asama secilebilir`() {
        var s = LessonSession.start(words, candidates, builder, stages = listOf(LessonStage.TYPE))
        assertEquals(LessonStage.TYPE, s.stage)
        while (!s.isFinished) s = s.step()

        assertEquals(listOf(LessonStage.TYPE), s.result.stageScores.map { it.stage })
        assertEquals(10, s.result.total)
    }

    @Test
    fun `kodlama geri cozulunce ayni kayit cikar`() {
        var s = start()
        repeat(17) { s = s.step() }
        s = s.answer((s.current as ChoiceExercise).word.id, false)
        val snapshot = s.snapshot(day)

        val decoded = snapshot.copy(
            wordIds = LessonSnapshotCodec.decodeIds(LessonSnapshotCodec.encodeIds(snapshot.wordIds)),
            stageOrder = LessonSnapshotCodec.decodeStages(LessonSnapshotCodec.encodeStages(snapshot.stageOrder)),
            pending = LessonSnapshotCodec.decodeAnswerMap(LessonSnapshotCodec.encodeAnswerMap(snapshot.pending)),
            answers = LessonSnapshotCodec.decodeAnswers(LessonSnapshotCodec.encodeAnswers(snapshot.answers)),
        )

        assertEquals(snapshot, decoded)
        assertTrue(snapshot.pending.isNotEmpty())
        assertEquals(LessonAnswers(), LessonSnapshotCodec.decodeAnswers(""))
        assertEquals(emptyMap<Int, Boolean>(), LessonSnapshotCodec.decodeAnswerMap(""))
    }

    @Test
    fun `bozuk metin hata verir`() {
        assertThrows(IllegalArgumentException::class.java) { LessonSnapshotCodec.decodeAnswerMap("1:2") }
        assertThrows(IllegalArgumentException::class.java) { LessonSnapshotCodec.decodeAnswers("RECALL") }
        assertThrows(IllegalArgumentException::class.java) { LessonSnapshotCodec.decodeStages("FLY") }
        assertThrows(NumberFormatException::class.java) { LessonSnapshotCodec.decodeIds("a,b") }
        assertNotNull(LessonSnapshotCodec.decodeIds("3,4"))
    }
}
