package com.wordayapp.worday.domain.placement

import com.wordayapp.worday.domain.lesson.DistractorRules
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import kotlin.random.Random

/** Soru yönü: sorular sırayla değişir, böylece hem tanıma hem hatırlama ölçülür. */
enum class PlacementFormat {
    /** İngilizce kelime → Türkçe anlamı seç. */
    MEANING,

    /** Türkçe anlam → İngilizce kelimeyi seç. */
    WORD,
}

data class PlacementQuestion(
    val word: Word,
    val format: PlacementFormat,
    val options: List<String>,
    val correctIndex: Int,
) {
    val level: WordLevel get() = word.level
    val prompt: String
        get() = if (format == PlacementFormat.MEANING) word.english else TextRules.displayTurkish(word.turkish)
}

data class PlacementAnswer(val question: PlacementQuestion, val response: PlacementResponse)

/** Seviye bazında sorulan ve doğru bilinen soru sayısı (sonuç ekranı için). */
data class LevelScore(val level: WordLevel, val correct: Int, val total: Int)

data class PlacementResult(
    val level: WordLevel,
    val estimate: PlacementModel.Estimate,
    val scores: List<LevelScore>,
)

/**
 * Uyarlanabilir seviye testi (değişmez durum makinesi). Tasarım: `analysis/design/seviye_testi_tasarimi.md`.
 *
 * 1. Her cevaptan sonra yetenek tahmini güncellenir ([PlacementModel.estimate]).
 * 2. Sıradaki soru, tahmine göre en çok bilgi veren seviyeden gelir (ne çok kolay ne çok zor).
 * 3. Sonuç seviyesi yeterince kesinleşince ([TARGET_CONFIDENCE]) ya da [MAX_QUESTIONS] soruda test biter.
 *    Yeteneği sayısal olarak daraltmak yerine seviye kararına bakılır: en alttaki/üstteki kişide yetenek tam
 *    ölçülemez (daha kolay/zor soru yok), ama seviyesi kesindir.
 *
 * [pools]: seviye başına soru adayları (Türkçeye geçmiş kelimeler ayıklanmış, karışık sırada). Çeldiriciler aynı
 * seviyenin havuzundan gelir: farklı seviyeden şıklar soruyu eleyerek çözmeyi kolaylaştırırdı.
 */
data class PlacementTest(
    private val pools: Map<WordLevel, List<Word>>,
    private val seed: Long,
    val answers: List<PlacementAnswer> = emptyList(),
    val current: PlacementQuestion? = null,
) {
    val isFinished: Boolean get() = current == null
    val questionNumber: Int get() = answers.size + 1
    val estimate: PlacementModel.Estimate get() = PlacementModel.estimate(answers.map { it.question.level to it.response })

    /**
     * İlerleme çubuğu (0–1). Testin uzunluğu baştan belli değil: soru sayısı ve sonucun kesinliği birlikte kullanılır,
     * böylece çubuk ileri gider ve test biterken dolar.
     */
    val progress: Float
        get() {
            if (isFinished) return 1f
            val byCount = answers.size.toFloat() / MAX_QUESTIONS
            val byConfidence = (answers.size.toFloat() / MIN_QUESTIONS).coerceAtMost(1f) *
                (estimate.confidence / TARGET_CONFIDENCE).toFloat().coerceAtMost(1f)
            return maxOf(byCount, byConfidence * 0.95f)
        }

    /** Biten testin sonucu; test sürerken null. */
    val result: PlacementResult?
        get() = if (!isFinished) null else PlacementResult(
            level = estimate.level,
            estimate = estimate,
            scores = answers.groupBy { it.question.level }
                .map { (level, list) -> LevelScore(level, list.count { it.response == PlacementResponse.CORRECT }, list.size) }
                .sortedBy { it.level },
        )

    /** [choiceIndex]: seçilen şık; null ise "Bilmiyorum". */
    fun answer(choiceIndex: Int?): PlacementTest {
        val question = current ?: return this
        val response = when (choiceIndex) {
            null -> PlacementResponse.DONT_KNOW
            question.correctIndex -> PlacementResponse.CORRECT
            else -> PlacementResponse.WRONG
        }
        val answered = copy(answers = answers + PlacementAnswer(question, response))
        return answered.copy(current = answered.nextQuestion())
    }

    private fun nextQuestion(): PlacementQuestion? {
        val estimate = estimate
        val enough = answers.size >= MIN_QUESTIONS && estimate.confidence >= TARGET_CONFIDENCE
        if (enough || answers.size >= MAX_QUESTIONS) return null

        val used = answers.map { it.question.word.id }.toSet()
        val level = pools.filterValues { pool -> pool.any { it.id !in used } }.keys
            .maxByOrNull { PlacementModel.information(estimate.theta, it) } ?: return null
        val pool = pools.getValue(level)
        val word = pool.first { it.id !in used }
        val format = if (answers.size % 2 == 0) PlacementFormat.MEANING else PlacementFormat.WORD
        return buildQuestion(word, format, pool, Random(seed * 31 + answers.size))
    }

    companion object {
        /** En az bu kadar soru sorulur: ilk birkaç şanslı/şanssız cevap sonucu belirlemesin. */
        const val MIN_QUESTIONS = 12

        /** En fazla soru: test birkaç dakikayı geçmesin. */
        const val MAX_QUESTIONS = 30

        /** Sonucun bu seviye olma olasılığı bu değere ulaşınca test biter. */
        const val TARGET_CONFIDENCE = 0.8

        private const val CHOICES = 4

        /** İlk soru B1'den başlar (başlangıç tahmini θ = 0). */
        fun start(pools: Map<WordLevel, List<Word>>, seed: Long): PlacementTest {
            require(pools.values.any { it.isNotEmpty() }) { "Seviye testi için kelime gerekir" }
            val empty = PlacementTest(pools.filterValues { it.isNotEmpty() }, seed)
            return empty.copy(current = empty.nextQuestion())
        }

        fun buildQuestion(word: Word, format: PlacementFormat, pool: List<Word>, random: Random): PlacementQuestion {
            val (correct, distractors) = when (format) {
                PlacementFormat.MEANING -> TextRules.displayTurkish(word.turkish) to
                    DistractorRules.pick(word, pool, random, CHOICES - 1) { TextRules.key(it.turkish) }
                        .map { TextRules.displayTurkish(it.turkish) }
                PlacementFormat.WORD -> word.english to
                    DistractorRules.pick(word, pool, random, CHOICES - 1, similarity = DistractorRules.spellingSimilarity(word)) {
                        TextRules.key(it.english)
                    }.map { it.english }
            }
            val options = (distractors + correct).shuffled(random)
            return PlacementQuestion(word, format, options, options.indexOf(correct))
        }
    }
}
