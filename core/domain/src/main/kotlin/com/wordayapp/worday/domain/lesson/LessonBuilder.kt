package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.Word
import kotlin.random.Random

/**
 * Günün kelimelerinden 5 aşamalı ders planı kurar. Saf Kotlin: veritabanı/UI bilmez, tamamen test edilebilir.
 *
 * Rastgelelik [seed]'e bağlıdır (gün bazlı): aynı gün aynı plan çıkar, "Tekrar dene" aynı soruları getirir.
 *
 * Çeldirici kuralları (US-21):
 * - Doğru cevapla aynı Türkçeyi veya aynı İngilizceyi taşıyan kelime çeldirici olamaz (iki "doğru" şık oluşmasın).
 * - Önce aynı türden (isim/fiil/…) kelimeler; Hatırla aşamasında ayrıca yazımca benzer olanlar (aynı ilk harf, yakın uzunluk).
 * - Çeldiriciler günün kelimeleri + [candidates] (aynı seviyeden ek kelimeler) arasından seçilir; böylece
 *   sadece günün 10 kelimesinden eleme yaparak cevap bulunamaz.
 */
class LessonBuilder(private val seed: Long) {

    fun build(words: List<Word>, candidates: List<Word>): LessonPlan =
        LessonPlan(LessonStage.entries.map { buildStage(it, words, candidates) })

    /**
     * Tek aşama. Yanlışların tekrarı ve zayıf aşamanın yeniden yapılması da bunu kullanır;
     * [round] farklı verilerek şık ve soru sırası değiştirilir.
     */
    fun buildStage(stage: LessonStage, words: List<Word>, candidates: List<Word>, round: Int = 0): StagePlan {
        val random = Random(seed * 31 + stage.ordinal * 7 + round * 1_000_003L)
        val pool = (words + candidates).distinctBy { it.id }
        val ordered = words.shuffled(random)
        val exercises: List<Exercise> = when (stage) {
            LessonStage.RECOGNIZE -> ordered.map { recognize(it, pool, random) }
            LessonStage.RECALL -> ordered.map { recall(it, pool, random) }
            LessonStage.MATCH -> matchRounds(ordered, random)
            LessonStage.CLOZE -> ordered.map { cloze(it, words, pool, random) }
            LessonStage.TYPE -> ordered.map { typing(it) }
        }
        return StagePlan(stage, exercises)
    }

    private fun recognize(word: Word, pool: List<Word>, random: Random): ChoiceExercise {
        val distractors = distractors(word, pool, random) { TextRules.key(it.turkish) }
            .map { TextRules.displayTurkish(it.turkish) }
        return choice(LessonStage.RECOGNIZE, word, ChoicePrompt.EnglishWord, TextRules.displayTurkish(word.turkish), distractors, random)
    }

    private fun recall(word: Word, pool: List<Word>, random: Random): ChoiceExercise {
        val first = TextRules.key(word.english).firstOrNull()
        val distractors = distractors(word, pool, random, similarity = { candidate ->
            val c = TextRules.key(candidate.english)
            (if (c.firstOrNull() == first) 2 else 0) + (if (kotlin.math.abs(c.length - word.english.length) <= 2) 1 else 0)
        }) { TextRules.key(it.english) }.map { it.english }
        val prompt = ChoicePrompt.TurkishMeaning(TextRules.displayTurkish(word.turkish))
        return choice(LessonStage.RECALL, word, prompt, word.english, distractors, random)
    }

    private fun cloze(word: Word, todayWords: List<Word>, pool: List<Word>, random: Random): ChoiceExercise {
        // Şıklar öncelikle günün kelimeleri: kullanıcı bugün öğrendiği kelimeler arasından doğru olanı bağlama göre seçer.
        val optionsPool = todayWords + pool.filter { p -> todayWords.none { it.id == p.id } }
        val distractors = distractors(word, optionsPool, random, preferIds = todayWords.map { it.id }.toSet()) {
            TextRules.key(it.english)
        }.map { it.english }
        val gap = TextRules.findGap(listOf(word.exampleSentence1, word.exampleSentence2), word.english)
        val prompt = if (gap != null) {
            ChoicePrompt.Sentence(gap.before, gap.answer, gap.after)
        } else {
            ChoicePrompt.Definition(TextRules.definitionForTyping(word.definition, word.english))
        }
        return choice(LessonStage.CLOZE, word, prompt, word.english, distractors, random)
    }

    private fun typing(word: Word) = TypeExercise(
        word = word,
        definition = TextRules.definitionForTyping(word.definition, word.english),
        turkish = TextRules.displayTurkish(word.turkish),
        hint = TextRules.hint(word.english),
    )

    /** 5'erli turlar; aynı Türkçeyi taşıyan iki kelime aynı tura konmaz (eşleştirme belirsiz olurdu). */
    private fun matchRounds(words: List<Word>, random: Random): List<MatchExercise> {
        val rounds = mutableListOf<MutableList<Word>>()
        for (word in words) {
            val key = TextRules.key(word.turkish)
            val target = rounds.firstOrNull { r -> r.size < MATCH_ROUND_SIZE && r.none { TextRules.key(it.turkish) == key } }
            if (target != null) target += word else rounds += mutableListOf(word)
        }
        return rounds.map { MatchExercise(words = it, turkishOrder = it.shuffled(random)) }
    }

    private fun choice(
        stage: LessonStage,
        word: Word,
        prompt: ChoicePrompt,
        correct: String,
        distractors: List<String>,
        random: Random,
    ): ChoiceExercise {
        val options = (distractors + correct).shuffled(random)
        return ChoiceExercise(stage, word, prompt, options, options.indexOf(correct))
    }

    /**
     * [word] için en fazla 3 çeldirici. [answerKey] şıkta görünecek metnin karşılaştırma anahtarıdır.
     * Sıralama: önce [preferIds], sonra aynı tür, sonra [similarity] puanı yüksek olanlar; eşitlikte rastgele.
     */
    private fun distractors(
        word: Word,
        pool: List<Word>,
        random: Random,
        preferIds: Set<Int> = emptySet(),
        similarity: (Word) -> Int = { 0 },
        answerKey: (Word) -> String,
    ): List<Word> {
        val correctKey = answerKey(word)
        val englishKey = TextRules.key(word.english)
        val turkishKey = TextRules.key(word.turkish)
        return pool.asSequence()
            .filter { it.id != word.id }
            .filter { TextRules.key(it.english) != englishKey && TextRules.key(it.turkish) != turkishKey }
            .filter { answerKey(it) != correctKey && answerKey(it).isNotEmpty() }
            .toList()
            .shuffled(random)
            .sortedWith(
                compareByDescending<Word> { it.id in preferIds }
                    .thenByDescending { it.type == word.type }
                    .thenByDescending(similarity)
            )
            .distinctBy(answerKey)
            .take(CHOICE_COUNT - 1)
    }

    companion object {
        const val CHOICE_COUNT = 4
        const val MATCH_ROUND_SIZE = 5
    }
}
