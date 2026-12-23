package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.Word
import kotlin.random.Random

/**
 * Çeldirici (yanlış şık) seçimi; günlük ders ve seviye testi aynı kuralları kullanır (US-21).
 *
 * - Doğru cevapla aynı Türkçeyi veya aynı İngilizceyi taşıyan kelime çeldirici olamaz (iki "doğru" şık oluşmasın).
 * - Sıralama: önce [preferIds], sonra aynı tür, sonra [similarity] puanı yüksek olanlar; eşitlikte rastgele.
 */
object DistractorRules {

    /** [word] için en fazla [count] çeldirici. [answerKey] şıkta görünecek metnin karşılaştırma anahtarıdır. */
    fun pick(
        word: Word,
        pool: List<Word>,
        random: Random,
        count: Int,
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
            .take(count)
    }

    /** Hatırla (TR → EN) için yazımca benzerlik: aynı ilk harf ve yakın uzunluk daha zor çeldiricidir. */
    fun spellingSimilarity(word: Word): (Word) -> Int {
        val first = TextRules.key(word.english).firstOrNull()
        return { candidate ->
            val c = TextRules.key(candidate.english)
            (if (c.firstOrNull() == first) 2 else 0) + (if (kotlin.math.abs(c.length - word.english.length) <= 2) 1 else 0)
        }
    }
}
