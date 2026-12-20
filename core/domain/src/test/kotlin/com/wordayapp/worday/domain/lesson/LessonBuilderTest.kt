package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.WordType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Ders planı (LessonBuilder)")
class LessonBuilderTest {

    private val today = (1..10).map { lessonWord(it) }
    private val candidates = (101..160).map {
        lessonWord(it, type = if (it % 2 == 0) WordType.NOUN else WordType.VERB)
    }
    private val builder = LessonBuilder(seed = 20_000)

    private fun choices(plan: LessonPlan, stage: LessonStage) =
        plan.stages.single { it.stage == stage }.exercises.map { it as ChoiceExercise }

    @Test
    fun `5 asama sirayla, her asamada gunun her kelimesi bir kez - 10 kelime 50 adim`() {
        val plan = builder.build(today, candidates)
        assertEquals(LessonStage.entries, plan.stages.map { it.stage })
        assertEquals(50, plan.stepCount)
        plan.stages.forEach { stage ->
            assertEquals(today.map { it.id }.toSet(), stage.exercises.flatMap { it.words }.map { it.id }.toSet(), "${stage.stage}")
            assertEquals(10, stage.stepCount)
        }
    }

    @Test
    fun `secmeli sorularda dogru cevap dogru indekste ve siklar tekil`() {
        val plan = builder.build(today, candidates)
        for (stage in listOf(LessonStage.RECOGNIZE, LessonStage.RECALL, LessonStage.CLOZE)) {
            choices(plan, stage).forEach { q ->
                val expected = if (stage == LessonStage.RECOGNIZE) q.word.turkish else q.word.english
                assertEquals(expected, q.options[q.correctIndex])
                assertEquals(4, q.options.size)
                assertEquals(q.options.size, q.options.map { TextRules.key(it) }.toSet().size)
            }
        }
    }

    @Test
    fun `ayni turkceyi veya ayni ingilizceyi tasiyan kelime celdirici olamaz`() {
        val tricky = listOf(
            lessonWord(1, english = "light", turkish = "ışık"),
            lessonWord(2, english = "lamp", turkish = "ışık"),          // aynı Türkçe
            lessonWord(3, english = "light", turkish = "hafif", type = WordType.ADJECTIVE), // aynı İngilizce
        ) + (4..10).map { lessonWord(it) }
        val plan = LessonBuilder(1).build(tricky, candidates)
        val q = choices(plan, LessonStage.RECOGNIZE).single { it.word.id == 1 }
        assertEquals(1, q.options.count { TextRules.key(it) == "ışık" })
        assertFalse(q.options.contains("hafif"))
        val r = choices(plan, LessonStage.RECALL).single { it.word.id == 1 }
        assertFalse(r.options.contains("lamp"))
    }

    @Test
    fun `celdiriciler once ayni turden secilir`() {
        val verb = lessonWord(1, type = WordType.VERB)
        val plan = builder.build(listOf(verb) + (2..10).map { lessonWord(it) }, candidates)
        val q = choices(plan, LessonStage.RECOGNIZE).single { it.word.id == 1 }
        val all = today + candidates
        val distractorTypes = q.options.filterIndexed { i, _ -> i != q.correctIndex }
            .map { opt -> all.first { it.turkish == opt }.type }
        assertTrue(distractorTypes.all { it == WordType.VERB }, "$distractorTypes")
    }

    @Test
    fun `eslestirme 5erli turlar, ayni turkce ayni turda olmaz`() {
        val words = (1..10).map { lessonWord(it, turkish = if (it <= 2) "aynı" else "k$it") }
        val rounds = LessonBuilder(3).build(words, candidates)
            .stages.single { it.stage == LessonStage.MATCH }.exercises.map { it as MatchExercise }
        assertTrue(rounds.all { it.words.size <= 5 })
        assertEquals(10, rounds.sumOf { it.words.size })
        rounds.forEach { r ->
            assertEquals(r.words.size, r.words.map { it.turkish }.toSet().size)
            assertEquals(r.words.toSet(), r.turkishOrder.toSet())
        }
    }

    @Test
    fun `cumlede kelime yoksa tanim sorusu sorulur`() {
        val broke = lessonWord(1, english = "break", sentence1 = "She broke her arm.", definition = "To separate into pieces.")
        val plan = builder.build(listOf(broke) + (2..10).map { lessonWord(it) }, candidates)
        val q = choices(plan, LessonStage.CLOZE).single { it.word.id == 1 }
        assertTrue(q.prompt is ChoicePrompt.Definition)
        val other = choices(plan, LessonStage.CLOZE).single { it.word.id == 2 }
        assertTrue(other.prompt is ChoicePrompt.Sentence)
    }

    @Test
    fun `cumle sikleri oncelikle gunun kelimeleri`() {
        val plan = builder.build(today, candidates)
        choices(plan, LessonStage.CLOZE).forEach { q ->
            assertTrue(q.options.all { opt -> today.any { it.english == opt } }, "${q.options}")
        }
    }

    @Test
    fun `yazma asamasinda tanim kelimeyi ele vermez`() {
        val w = lessonWord(1, english = "archive", definition = "A place for an archive of documents.")
        val type = LessonBuilder(1).build(listOf(w), candidates)
            .stages.single { it.stage == LessonStage.TYPE }.exercises.single() as TypeExercise
        assertFalse(type.definition.contains("archive", ignoreCase = true))
        assertEquals("a _ _ _ _ _ _", type.hint)
    }

    @Test
    fun `ayni tohum ayni plan - Tekrar dene ayni sorulari getirir`() {
        assertEquals(LessonBuilder(42).build(today, candidates), LessonBuilder(42).build(today, candidates))
    }

    @Test
    fun `farkli tur numarasi soru sirasini ve siklari degistirir`() {
        val a = builder.buildStage(LessonStage.RECOGNIZE, today, candidates, round = 0)
        val b = builder.buildStage(LessonStage.RECOGNIZE, today, candidates, round = 1)
        assertNotEquals(a, b)
    }

    @Test
    fun `cok az kelime varsa eksik sik olusmaz, uygulama cokmez`() {
        val plan = LessonBuilder(1).build(listOf(lessonWord(1)), emptyList())
        choices(plan, LessonStage.RECOGNIZE).single().let { q ->
            assertEquals(listOf(q.word.turkish), q.options)
            assertEquals(0, q.correctIndex)
        }
    }
}
