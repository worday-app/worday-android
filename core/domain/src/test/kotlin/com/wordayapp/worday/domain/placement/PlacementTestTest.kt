package com.wordayapp.worday.domain.placement

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.random.Random

@DisplayName("Seviye testi (PlacementTest)")
class PlacementTestTest {

    private val types = listOf(WordType.NOUN, WordType.VERB, WordType.ADJECTIVE)

    /** Seviye başına 80 kelime: id = seviye × 1000 + sıra. */
    private val pools: Map<WordLevel, List<Word>> = WordLevel.WITH_CONTENT.associateWith { level ->
        (1..80).map { i ->
            Word(
                id = level.ordinal * 1000 + i, english = "${level.name.lowercase()}word$i", turkish = "${level.name.lowercase()}kelime$i",
                definition = "", level = level, type = types[i % types.size], ipa = "", exampleSentence1 = "", exampleSentence2 = "",
            )
        }
    }

    /**
     * Gerçekçi kullanıcı modeli (IRT, testin kendi modelinden bağımsız): yeteneği θ olan kişi, zorluğu
     * b (A1 = −2 … C1 = +2) olan kelimeyi `1 / (1 + e^(−1.5(θ − b)))` olasılıkla bilir. Bilgi seviyeden seviyeye yumuşakça düşer.
     */
    private fun pKnow(theta: Double, level: WordLevel) = 1.0 / (1.0 + kotlin.math.exp(-1.5 * (theta - (level.ordinal - 2.0))))

    /** Bu kullanıcının doğru sonucu: bilme olasılığı %80'in altında kalan ilk seviye. */
    private fun trueLevel(theta: Double) =
        WordLevel.WITH_CONTENT.firstOrNull { pKnow(theta, it) < PlacementModel.MASTERY } ?: WordLevel.C1

    /**
     * Sanal kullanıcı: gerçek yeteneği [theta]; kelimeyi [pKnow] olasılıkla bilir. Bilmediğinde
     * [dontKnowRate] ihtimalle "Bilmiyorum" der, yoksa rastgele bir şık seçer.
     */
    private fun simulate(theta: Double, seed: Long, dontKnowRate: Double = 0.5): PlacementTest {
        val random = Random(seed)
        var test = PlacementTest.start(pools, seed)
        while (!test.isFinished) {
            val q = test.current!!
            val knows = random.nextDouble() < pKnow(theta, q.level)
            val choice = when {
                knows -> q.correctIndex
                random.nextDouble() < dontKnowRate -> null
                else -> random.nextInt(q.options.size)
            }
            test = test.answer(choice)
        }
        return test
    }

    /**
     * Her seviyenin ortasındaki kullanıcı: kendi seviyesinin kelimelerinin ~%65'ini, bir alt seviyenin ~%90'ını bilir
     * (A1: A1 kelimelerinin ~%30'u; C1: C1 kelimelerinin ~%90'ı).
     */
    private val thetaFor = mapOf(
        WordLevel.A1 to -2.5, WordLevel.A2 to -0.6, WordLevel.B1 to 0.4, WordLevel.B2 to 1.4, WordLevel.C1 to 2.5,
    )

    @Test
    fun `gercek seviyesi bilinen kullanicilar dogru seviyeye yerlestirilir`() {
        val runs = 300
        val report = StringBuilder()
        for ((level, theta) in thetaFor) {
            assertEquals(level, trueLevel(theta), "Simülasyonun beklenen seviyesi")
            val results = (1..runs).map { simulate(theta, seed = it.toLong() + level.ordinal * 10_000) }
            val levels = results.map { it.result!!.level }
            val exact = levels.count { it == level } / runs.toDouble()
            val withinOne = levels.count { kotlin.math.abs(it.ordinal - level.ordinal) <= 1 } / runs.toDouble()
            val tooHigh = levels.count { it > level } / runs.toDouble()
            val avgLength = results.map { it.answers.size }.average()
            report.appendLine(
                "$level: tam %.0f%%, ±1 %.0f%%, yüksek %.0f%%, ortalama %.1f soru".format(exact * 100, withinOne * 100, tooHigh * 100, avgLength)
            )
            assertTrue(exact >= 0.70, "$level tam isabet düşük\n$report")
            assertTrue(withinOne >= 0.97, "$level ±1 isabet düşük\n$report")
            // Eski test (seviye başına 3 soru, 2/3 geçer) aynı kullanıcıların ~%80'ini olduğundan yüksek yerleştiriyordu.
            assertTrue(tooHigh <= 0.15, "$level olduğundan yüksek çıkıyor\n$report")
            assertTrue(avgLength <= 28, "$level test çok uzun\n$report")
        }
        println(report)
    }

    @Test
    fun `hic bilmeyip sallayan kullanici A2 ustune cikmaz`() {
        val levels = (1..300).map { simulate(theta = -6.0, seed = it.toLong(), dontKnowRate = 0.0).result!!.level }
        val tooHigh = levels.count { it > WordLevel.A2 }
        assertTrue(tooHigh <= 3, "Sallayarak A2 üstü: $tooHigh / 300")
        assertTrue(levels.count { it == WordLevel.A1 } >= 270, "Çoğu A1 olmalı: ${levels.groupingBy { it }.eachCount()}")
    }

    @Test
    fun `her soruya bilmiyorum diyen A1 alir ve test kisa surer`() {
        var test = PlacementTest.start(pools, 1)
        while (!test.isFinished) test = test.answer(null)

        assertEquals(WordLevel.A1, test.result!!.level)
        assertEquals(PlacementTest.MIN_QUESTIONS, test.answers.size)
    }

    @Test
    fun `hepsini bilen C1 alir`() {
        var test = PlacementTest.start(pools, 2)
        while (!test.isFinished) test = test.answer(test.current!!.correctIndex)

        assertEquals(WordLevel.C1, test.result!!.level)
        assertTrue(test.answers.size <= PlacementTest.MAX_QUESTIONS)
    }

    @Test
    fun `sorular kurallara uyar`() {
        val test = simulate(theta = 0.5, seed = 7)
        val questions = test.answers.map { it.question }

        assertEquals(WordLevel.B1, questions.first().level, "İlk soru B1'den")
        assertEquals(questions.size, questions.map { it.word.id }.toSet().size, "Kelime tekrar sorulmaz")
        questions.forEachIndexed { i, q ->
            val expected = if (i % 2 == 0) PlacementFormat.MEANING else PlacementFormat.WORD
            assertEquals(expected, q.format, "Yönler sırayla değişir")
            assertEquals(4, q.options.size)
            assertEquals(4, q.options.toSet().size, "Şıklar farklı")
            val correct = if (q.format == PlacementFormat.MEANING) q.word.turkish else q.word.english
            assertEquals(correct, q.options[q.correctIndex])
            val prefix = q.level.name.lowercase()
            assertTrue(q.options.all { it.startsWith(prefix) }, "Çeldiriciler aynı seviyeden: ${q.options}")
        }
    }

    @Test
    fun `keskin sinirli kullanici asla fazla yuksege yerlesmez - B1i biliyor B2yi bilmiyor`() {
        // Doğrusu B2 (bilinmeyen ilk seviye). Model bilgiyi yumuşak düşen bir eğri saydığı için bazen B1 der:
        // bu kasıtlı tutucu davranış. C1 ise asla olmamalı.
        val results = (0 until 50).map { seed ->
            val random = Random(seed)
            var test = PlacementTest.start(pools, seed.toLong())
            while (!test.isFinished) {
                val q = test.current!!
                test = test.answer(if (q.level <= WordLevel.B1) q.correctIndex else if (random.nextBoolean()) null else random.nextInt(4))
            }
            test.result!!.level
        }
        assertTrue(results.all { it == WordLevel.B1 || it == WordLevel.B2 }, "Sonuçlar: $results")
    }

    @Test
    fun `bilmiyorum yanlisla ayni kanit, dogru cevap sans payi yuzunden zayif kanittir`() {
        fun theta(r: PlacementResponse) = PlacementModel.estimate(listOf(WordLevel.B1 to r)).theta
        val start = PlacementModel.estimate(emptyList()).theta
        assertEquals(theta(PlacementResponse.WRONG), theta(PlacementResponse.DONT_KNOW), 1e-9)
        assertTrue(theta(PlacementResponse.WRONG) < start)
        assertTrue(start - theta(PlacementResponse.WRONG) > theta(PlacementResponse.CORRECT) - start, "Doğru cevap daha az iter")
    }

    @Test
    fun `sonucta seviye bazinda skorlar var`() {
        val result = simulate(theta = 0.0, seed = 3).result!!
        assertEquals(result.scores.sumOf { it.total }, simulate(theta = 0.0, seed = 3).answers.size)
        assertEquals(result.scores.map { it.level }, result.scores.map { it.level }.sorted())
        assertFalse(result.scores.isEmpty())
    }

    @Test
    fun `turkceye gecmis kelimeler ayiklanir`() {
        listOf(
            "rotation" to "rotasyon", "filter" to "filtre", "critical" to "kritik", "analysis" to "analiz",
            "democracy" to "demokrasi", "potential" to "potansiyel", "impose" to "empoze etmek", "passport" to "pasaport",
        ).forEach { (en, tr) -> assertTrue(LoanwordRule.isLoanword(en, tr), "$en / $tr") }
        listOf(
            "hope" to "umut", "reception" to "kabul, resepsiyon".substringBefore(","), "soft" to "yumuşak",
            "deposit" to "mevduat", "fraud" to "sahtekar", "precious" to "değerli", "egg" to "yumurta",
        ).forEach { (en, tr) -> assertFalse(LoanwordRule.isLoanword(en, tr), "$en / $tr") }
        assertTrue(LoanwordRule.isLoanword("reception", "kabul, resepsiyon"), "Anlamlardan biri benziyorsa yeter")
    }
}
