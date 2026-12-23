package com.wordayapp.worday.domain.placement

/**
 * Türkçeye geçmiş, Türkçesi İngilizcesine çok benzeyen kelimeler (`rotation → rotasyon`, `filter → filtre`).
 * İngilizce bilmeyen biri de bunları tahmin eder; seviye testinde sorulursa seviye olduğundan yüksek çıkar
 * (her seviyede kelimelerin ~%11'i). Seviye testi bunları sormaz. Birkaç gerçek olmayan eşleşme
 * (`brain → beyin`) de elenir; havuz geniş olduğu için sorun değildir.
 */
object LoanwordRule {

    /** Benzerlik (0–1) bu değer ve üstündeyse kelime ayıklanır. */
    private const val THRESHOLD = 0.6

    fun isLoanword(english: String, turkish: String): Boolean {
        val en = sound(english)
        if (en.length < 4) return false
        return turkish.split(",").any { meaning ->
            // "analiz etmek" → "analiz": yardımcı fiil karşılaştırmaya katılmaz
            val tr = sound(asciiTurkish(meaning.trim().substringBefore(' ')))
            tr.length >= 3 && similarity(en, tr) >= THRESHOLD
        }
    }

    private fun asciiTurkish(text: String): String = text.lowercase()
        .replace('ı', 'i').replace('ş', 's').replace('ç', 'c').replace('ğ', 'g')
        .replace('ö', 'o').replace('ü', 'u').replace('â', 'a').replace("i̇", "i")

    /** Yazımı sese yaklaştırır: İngilizce `c`, Türkçe `k` gibi yazılır (`critical → kritik`). */
    private fun sound(text: String): String {
        var s = text.lowercase()
        listOf("ph" to "f", "qu" to "k", "x" to "ks", "th" to "t", "sh" to "s", "ch" to "c", "c" to "k", "w" to "v", "y" to "i", "j" to "c")
            .forEach { (from, to) -> s = s.replace(from, to) }
        return s.filter { it.isLetter() }
    }

    /** 1 − (düzenleme mesafesi / uzun olanın uzunluğu). */
    private fun similarity(a: String, b: String): Double {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            previous = current
        }
        return 1.0 - previous[b.length].toDouble() / maxOf(a.length, b.length)
    }
}
