package com.wordayapp.worday.domain.lesson

import java.util.Locale

/** Ders metinleriyle ilgili saf kurallar: karşılaştırma, cümlede boşluk, tanım maskeleme, yazma kontrolü. */
object TextRules {

    private val TURKISH = Locale.forLanguageTag("tr")
    private val WORD_TOKEN = Regex("[A-Za-z][A-Za-z'’\\-]*")
    private const val MAX_DEFINITION_LENGTH = 140
    const val BLANK = "____"

    /** Karşılaştırma anahtarı: baştaki/sondaki boşluk, büyük/küçük harf ve çoklu boşluk önemsiz. */
    fun key(text: String): String = text.trim().lowercase(Locale.ROOT).replace('’', '\'').replace(Regex("\\s+"), " ")

    /** Katalogdaki "Sunmak" gibi büyük harfle başlayan karşılıkları "sunmak" olarak gösterir (kısaltmalara dokunmaz). */
    fun displayTurkish(text: String): String {
        val t = text.trim()
        if (t.length < 2 || !t[0].isUpperCase() || t[1].isUpperCase()) return t
        return t.substring(0, 1).lowercase(TURKISH) + t.substring(1)
    }

    /** Cümlede kelimenin geçtiği yer (çekimli hâli dahil: `computed` ← compute). */
    data class Gap(val before: String, val answer: String, val after: String)

    /**
     * [sentence] içinde [word]'ü bulur. Önce birebir (çok kelimeli girdiler dahil), sonra çekimli hâl:
     * 4+ harfli kelimelerde son harfi atılmış kök ile başlayan, en fazla 4 harf uzun bir kelime
     * (`studies` ← study, `computed` ← compute); 3 harfli kelimelerde yalnızca çoğul (`eggs` ← egg). Bulamazsa null.
     */
    fun findGap(sentence: String, word: String): Gap? {
        val target = key(word)
        if (target.isEmpty() || sentence.isBlank()) return null

        if (target.contains(' ')) {
            val m = Regex("(?i)(?<![A-Za-z])" + Regex.escape(target).replace(" ", "\\E\\s+\\Q") + "(?![A-Za-z])")
                .find(sentence) ?: return null
            return Gap(sentence.substring(0, m.range.first), m.value, sentence.substring(m.range.last + 1))
        }

        val tokens = WORD_TOKEN.findAll(sentence).toList()
        val exact = tokens.firstOrNull { key(it.value) == target }
        val match = exact ?: run {
            // Kısa kelimede kök araması yanlış eşleşir (bed → bread); yalnızca çoğul eki kabul edilir (egg → eggs).
            if (target.length < 4) return@run tokens.firstOrNull { key(it.value) == target + "s" || key(it.value) == target + "es" }
            val stem = target.dropLast(1)
            tokens.firstOrNull {
                val t = key(it.value)
                t.startsWith(stem) && t.length <= target.length + 4
            }
        } ?: return null
        return Gap(sentence.substring(0, match.range.first), match.value, sentence.substring(match.range.last + 1))
    }

    /** İki örnek cümleden ilkinde boşluk bırakılabilen. */
    fun findGap(sentences: List<String>, word: String): Gap? = sentences.firstNotNullOfOrNull { findGap(it, word) }

    /**
     * Yazma aşaması için tanım: kelimenin kendisi (ve çekimli hâlleri) [BLANK] ile gizlenir — aksi halde
     * cevabı ele verir — ve uzun tanımlar ilk cümleye / [MAX_DEFINITION_LENGTH] karaktere kısaltılır.
     */
    fun definitionForTyping(definition: String, word: String): String {
        var text = definition.trim()
        var guard = 0
        while (guard++ < 5) {
            val gap = findGap(text, word) ?: break
            text = gap.before + BLANK + gap.after
        }
        return shorten(text)
    }

    private fun shorten(text: String): String {
        val firstSentence = Regex("^(.+?[.!?])\\s+[A-Z]").find(text)?.groupValues?.get(1) ?: text
        if (firstSentence.length <= MAX_DEFINITION_LENGTH) return firstSentence
        val cut = firstSentence.substring(0, MAX_DEFINITION_LENGTH).substringBeforeLast(' ')
        return "$cut…"
    }

    /** İpucu: ilk harf ve harf sayısı (`archive` → `a _ _ _ _ _ _`, `ice cream` → `i _ _   c _ _ _ _`). */
    fun hint(word: String): String =
        word.trim().split(Regex("\\s+")).joinToString("   ") { part ->
            part.mapIndexed { i, c -> if (i == 0 || !c.isLetter()) c.toString() else "_" }.joinToString(" ")
        }

    enum class TypedResult { CORRECT, ALMOST, WRONG }

    /** Yazılan cevabı kontrol eder. 5+ harfli kelimelerde 1 harf hatası (eksik/fazla/farklı) [TypedResult.ALMOST] = doğru sayılır. */
    fun checkTyped(expected: String, typed: String): TypedResult {
        val e = key(expected)
        val t = key(typed)
        return when {
            t.isEmpty() -> TypedResult.WRONG
            t == e -> TypedResult.CORRECT
            e.length >= ALMOST_MIN_LENGTH && editDistanceAtMostOne(e, t) -> TypedResult.ALMOST
            else -> TypedResult.WRONG
        }
    }

    const val ALMOST_MIN_LENGTH = 5

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++edits > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        edits += (a.length - i) + (b.length - j)
        return edits <= 1
    }
}
