package com.wordayapp.worday.domain.placement

import com.wordayapp.worday.domain.model.WordLevel
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Seviye testinin ölçme modeli: **madde tepki kuramı** (IRT, 3 parametreli lojistik model).
 * Tasarım: `analysis/design/seviye_testi_tasarimi.md`.
 *
 * - Kullanıcının tek bir yetenek puanı vardır: θ. Kelimenin zorluğu CEFR seviyesinden gelir ([difficulty]).
 * - θ'sı olan kişi kelimeyi [pKnow] olasılıkla bilir. Bilmiyorsa 4 şıktan rastgele seçebilir ([GUESS] = %25 şans),
 *   bu yüzden doğru cevap kesin kanıt değildir.
 * - "Bilmiyorum" bilmediğini gösterir; tek başına yanlış cevapla aynı kanıttır (olasılıkları orantılı). Faydası, bilmeyen
 *   kişinin şans eseri doğru tutturmasını (yanıltıcı "biliyor" kanıtını) önlemesidir.
 * - θ, her cevaptan sonra Bayes kuralıyla güncellenir ([estimate]).
 * - Önerilen seviye, kelimelerinin [MASTERY] kadarını bilmediği ilk seviyedir ([levelFor]).
 *   Bilgi seviyeden seviyeye yumuşakça düştüğü için emin olunmayan durumda alt seviyeye kayar; bu kasıtlıdır:
 *   bir üst seviyeye geçmek kolaydır, fazla zor seviyede başlamak kullanıcıyı kaybettirir (eski testin sorunu).
 */
object PlacementModel {

    /** Ayırt edicilik: bilme olasılığının θ ile ne kadar hızlı değiştiği. */
    const val DISCRIMINATION = 1.5

    /** Şans başarısı: 4 şıklı soruda bilmeden doğru bulma olasılığı. */
    const val GUESS = 0.25

    /** Bir seviyeyi "biliyor" saymak için o seviyedeki kelimelerin en az bu kadarını bilmek gerekir. */
    const val MASTERY = 0.8

    private const val PRIOR_MEAN = 0.0
    private const val PRIOR_SD = 1.5

    /** θ ızgarası: −4 … 4, 0,05 adım. */
    private val GRID: List<Double> = (-80..80).map { it / 20.0 }

    /** Seviyenin zorluğu: A1 = −2, A2 = −1, B1 = 0, B2 = 1, C1 = 2. */
    fun difficulty(level: WordLevel): Double = level.ordinal - 2.0

    /** Yeteneği [theta] olan kişinin bu seviyeden bir kelimeyi bilme olasılığı. */
    fun pKnow(theta: Double, level: WordLevel): Double =
        1.0 / (1.0 + exp(-DISCRIMINATION * (theta - difficulty(level))))

    /** Doğru cevap olasılığı: bilir ya da bilmeden doğru şıkkı tutturur. */
    fun pCorrect(theta: Double, level: WordLevel): Double = GUESS + (1 - GUESS) * pKnow(theta, level)

    /** Bu cevabın olasılığı. "Bilmiyorum" = bilmiyor ve tahmin etmedi. */
    fun likelihood(theta: Double, level: WordLevel, response: PlacementResponse): Double = when (response) {
        PlacementResponse.CORRECT -> pCorrect(theta, level)
        PlacementResponse.WRONG -> 1 - pCorrect(theta, level)
        PlacementResponse.DONT_KNOW -> 1 - pKnow(theta, level)
    }

    /** Bu seviyeden bir sorunun θ hakkında verdiği bilgi (Fisher bilgisi). Sıradaki soruyu seçmek için. */
    fun information(theta: Double, level: WordLevel): Double {
        val p = pCorrect(theta, level)
        val q = 1 - p
        val k = pKnow(theta, level)
        val dp = (1 - GUESS) * DISCRIMINATION * k * (1 - k)
        return dp * dp / (p * q)
    }

    /**
     * Yetenek tahmini.
     * @property theta en olası değerlerin ortalaması
     * @property sd belirsizlik
     * @property levelProbabilities sonucun her seviye olma olasılığı (toplamı 1)
     */
    data class Estimate(val theta: Double, val sd: Double, val levelProbabilities: Map<WordLevel, Double>) {
        /** Önerilen seviye: en olası sonuç. */
        val level: WordLevel get() = levelProbabilities.maxBy { it.value }.key

        /** Önerilen seviyenin olasılığı: test, bu yeterince yüksek olunca biter. */
        val confidence: Double get() = levelProbabilities.getValue(level)
    }

    /** Cevaplara göre θ'nın sonsal dağılımı (ızgara üzerinde) ve ondan çıkan seviye olasılıkları. */
    fun estimate(answers: List<Pair<WordLevel, PlacementResponse>>): Estimate {
        val logs = GRID.map { theta ->
            val z = (theta - PRIOR_MEAN) / PRIOR_SD
            -0.5 * z * z + answers.sumOf { (level, response) -> ln(likelihood(theta, level, response).coerceAtLeast(1e-12)) }
        }
        val max = logs.max()
        val weights = logs.map { exp(it - max) }
        val total = weights.sum()
        val mean = GRID.indices.sumOf { GRID[it] * weights[it] } / total
        val variance = GRID.indices.sumOf { (GRID[it] - mean) * (GRID[it] - mean) * weights[it] } / total
        val byLevel = WordLevel.WITH_CONTENT.associateWith { 0.0 }.toMutableMap()
        GRID.indices.forEach { i ->
            val level = levelFor(GRID[i])
            byLevel[level] = byLevel.getValue(level) + weights[i] / total
        }
        return Estimate(mean, sqrt(variance), byLevel)
    }

    /** Yeteneği [theta] olan kişinin başlaması gereken seviye: bilme olasılığı [MASTERY]'nin altında kalan ilk seviye. */
    fun levelFor(theta: Double): WordLevel =
        WordLevel.WITH_CONTENT.firstOrNull { pKnow(theta, it) < MASTERY } ?: WordLevel.HIGHEST_WITH_CONTENT
}

/** Seviye testindeki bir cevabın türü. */
enum class PlacementResponse { CORRECT, WRONG, DONT_KNOW }
