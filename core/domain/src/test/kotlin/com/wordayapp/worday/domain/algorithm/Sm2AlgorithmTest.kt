package com.wordayapp.worday.domain.algorithm

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.util.concurrent.TimeUnit

/**
 * Sm2Algorithm sınır durumu (edge case) testleri.
 *
 * Not: Algoritma `System.currentTimeMillis()` değerini doğrudan okuduğu için
 * nextReviewDate, çağrı öncesi/sonrası alınan zaman penceresine göre doğrulanır.
 */
@DisplayName("SM-2 Algoritması")
class Sm2AlgorithmTest {

    private val delta = 1e-4f

    private fun word(
        repetitionCount: Int = 0,
        easeFactor: Float = 2.5f,
        intervalDays: Int = 1,
        nextReviewDate: Long = 0L,
        isLearned: Boolean = false,
    ) = Word(
        id = 1,
        english = "resilient",
        turkish = "dayanıklı",
        definition = "able to recover quickly",
        level = WordLevel.B2,
        type = WordType.ADJECTIVE,
        ipa = "/rɪˈzɪliənt/",
        exampleSentence1 = "",
        exampleSentence2 = "",
        repetitionCount = repetitionCount,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewDate = nextReviewDate,
        isLearned = isLearned,
    )

    private fun daysToMillis(days: Int) = TimeUnit.DAYS.toMillis(days.toLong())

    /** nextReviewDate'in "şimdi + intervalDays" penceresinde olduğunu doğrular. */
    private fun assertScheduledFromNow(before: Long, after: Long, result: Word) {
        val expectedMin = before + daysToMillis(result.intervalDays)
        val expectedMax = after + daysToMillis(result.intervalDays)
        assertTrue(result.nextReviewDate in expectedMin..expectedMax) {
            "nextReviewDate=${result.nextReviewDate} beklenen aralıkta değil [$expectedMin, $expectedMax]"
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Kalite (quality) doğrulaması")
    inner class QualityValidation {

        @ParameterizedTest(name = "quality={0} -> IllegalArgumentException")
        @ValueSource(ints = [-1, 6, Int.MIN_VALUE, Int.MAX_VALUE])
        fun `aralik disi kalite degeri reddedilir`(quality: Int) {
            assertThrows<IllegalArgumentException> { Sm2Algorithm.calculate(word(), quality) }
        }

        @ParameterizedTest(name = "quality={0} kabul edilir")
        @ValueSource(ints = [0, 1, 2, 3, 4, 5])
        fun `sinir kalite degerleri kabul edilir`(quality: Int) {
            Sm2Algorithm.calculate(word(), quality) // exception fırlatmamalı
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Ease Factor hesabı")
    inner class EaseFactor {

        @ParameterizedTest(name = "q={0}: 2.5 -> {1}")
        @CsvSource(
            "5, 2.6",
            "4, 2.5",
            "3, 2.36",
            "2, 2.18",
            "1, 1.96",
            "0, 1.7",
        )
        fun `kaliteye gore ease factor guncellenir`(quality: Int, expected: Float) {
            val result = Sm2Algorithm.calculate(word(easeFactor = 2.5f), quality)
            assertEquals(expected, result.easeFactor, delta)
        }

        @Test
        fun `isCorrect true kalite 4 olarak eslenir ve ease factor degismez`() {
            val result = Sm2Algorithm.calculate(word(easeFactor = 2.5f), isCorrect = true)
            assertEquals(2.5f, result.easeFactor, delta)
        }

        @Test
        fun `isCorrect false kalite 1 olarak eslenir ve ease factor 0_54 duser`() {
            val result = Sm2Algorithm.calculate(word(easeFactor = 2.5f), isCorrect = false)
            assertEquals(1.96f, result.easeFactor, delta)
        }

        @Test
        fun `ease factor asla 1_3 alt sinirinin altina inmez`() {
            val result = Sm2Algorithm.calculate(word(easeFactor = 1.3f), quality = 0)
            assertEquals(1.3f, result.easeFactor, delta)
        }

        @Test
        fun `alt sinirdaki ease factor dogru cevapla korunur`() {
            val result = Sm2Algorithm.calculate(word(easeFactor = 1.3f), isCorrect = true)
            assertEquals(1.3f, result.easeFactor, delta)
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Üst üste yanlış cevaplar")
    inner class ConsecutiveFailures {

        @Test
        fun `ust uste yanlis cevaplarda ease factor kademeli duser ve 1_3te sabitlenir`() {
            var w = word()
            val expectedEaseFactors = listOf(1.96f, 1.42f, 1.3f, 1.3f, 1.3f)

            expectedEaseFactors.forEachIndexed { attempt, expected ->
                w = Sm2Algorithm.calculate(w, isCorrect = false)
                assertEquals(expected, w.easeFactor, delta) { "Deneme #${attempt + 1}" }
                assertEquals(0, w.repetitionCount)
                assertEquals(1, w.intervalDays)
                assertFalse(w.isLearned)
            }
        }

        @Test
        fun `yuzlerce yanlis cevap sonrasi da durum tutarli kalir`() {
            var w = word()
            repeat(500) { w = Sm2Algorithm.calculate(w, quality = 0) }

            assertEquals(1.3f, w.easeFactor, delta)
            assertEquals(0, w.repetitionCount)
            assertEquals(1, w.intervalDays)
        }

        @Test
        fun `ogrenilmis kelime yanlis bilinirse ogrenildi durumu kaybolur ve sifirlanir`() {
            val learned = word(repetitionCount = 5, easeFactor = 2.5f, intervalDays = 90, isLearned = true)

            val before = System.currentTimeMillis()
            val result = Sm2Algorithm.calculate(learned, isCorrect = false)
            val after = System.currentTimeMillis()

            assertEquals(0, result.repetitionCount)
            assertEquals(1, result.intervalDays)
            assertFalse(result.isLearned)
            assertEquals(1.96f, result.easeFactor, delta)
            assertScheduledFromNow(before, after, result)
        }

        @Test
        fun `dusuk ease factor ile yeniden ogrenmede araliklar daha yavas buyur`() {
            // 3 yanlış -> EF 1.3; ardından doğru cevaplar
            var w = word()
            repeat(3) { w = Sm2Algorithm.calculate(w, isCorrect = false) }

            w = Sm2Algorithm.calculate(w, isCorrect = true) // rep 0 -> 1, interval 1
            assertEquals(1, w.intervalDays)
            w = Sm2Algorithm.calculate(w, isCorrect = true) // rep 1 -> 2, interval 6
            assertEquals(6, w.intervalDays)
            w = Sm2Algorithm.calculate(w, isCorrect = true) // 6 * 1.3 = 7.8 -> 7
            assertEquals(7, w.intervalDays)
            assertTrue(w.isLearned)
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Doğru cevap ilerlemesi")
    inner class CorrectProgression {

        @Test
        fun `klasik SM-2 araliklari 1 - 6 - EF carpimi sirasini izler`() {
            var w = word()

            w = Sm2Algorithm.calculate(w, isCorrect = true)
            assertEquals(1, w.repetitionCount); assertEquals(1, w.intervalDays); assertFalse(w.isLearned)

            w = Sm2Algorithm.calculate(w, isCorrect = true)
            assertEquals(2, w.repetitionCount); assertEquals(6, w.intervalDays); assertFalse(w.isLearned)

            w = Sm2Algorithm.calculate(w, isCorrect = true)
            assertEquals(3, w.repetitionCount); assertEquals(15, w.intervalDays); assertTrue(w.isLearned)

            w = Sm2Algorithm.calculate(w, isCorrect = true)
            assertEquals(4, w.repetitionCount); assertEquals(37, w.intervalDays) // 15 * 2.5 = 37.5 -> 37
        }

        @Test
        fun `isLearned esigi tam olarak 3 tekrardir`() {
            val atTwo = Sm2Algorithm.calculate(word(repetitionCount = 1, intervalDays = 1), isCorrect = true)
            assertFalse(atTwo.isLearned)

            val atThree = Sm2Algorithm.calculate(word(repetitionCount = 2, intervalDays = 6), isCorrect = true)
            assertTrue(atThree.isLearned)
        }

        @Test
        fun `kalite 3 dogru sayilir ama ease factor duser`() {
            val result = Sm2Algorithm.calculate(word(repetitionCount = 2, intervalDays = 6), quality = 3)
            assertEquals(3, result.repetitionCount)
            assertEquals(2.36f, result.easeFactor, delta)
            assertEquals((6 * 2.36f).toInt(), result.intervalDays) // yeni EF kullanılır -> 14
        }

        @Test
        fun `kalite 2 yanlis sayilir - dogru ile yanlis arasindaki sinir 3tur`() {
            val result = Sm2Algorithm.calculate(word(repetitionCount = 4, intervalDays = 30), quality = 2)
            assertEquals(0, result.repetitionCount)
            assertEquals(1, result.intervalDays)
        }

        @Test
        fun `cok uzun dogru serisinde aralik tasmaz ve azalmaz`() {
            var w = word()
            var previousInterval = 0

            repeat(60) {
                w = Sm2Algorithm.calculate(w, quality = 5)
                assertTrue(w.intervalDays >= previousInterval) { "Aralık azaldı: $previousInterval -> ${w.intervalDays}" }
                assertTrue(w.intervalDays > 0) { "Aralık negatif/sıfır oldu (Int taşması?)" }
                assertTrue(w.nextReviewDate > 0) { "nextReviewDate taştı" }
                previousInterval = w.intervalDays
            }
            // Float -> Int dönüşümü doygunluğa (saturate) ulaşır, taşma olmaz.
            assertEquals(Int.MAX_VALUE, w.intervalDays)
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Uzun süre uygulamaya girilmemesi (gecikmiş tekrar)")
    inner class OverdueReview {

        private val hundredDaysAgo get() = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(100)

        @Test
        fun `100 gun gecikmis kelime dogru bilinirse yeni tarih bugunden itibaren hesaplanir`() {
            val overdue = word(repetitionCount = 3, intervalDays = 15, nextReviewDate = hundredDaysAgo)

            val before = System.currentTimeMillis()
            val result = Sm2Algorithm.calculate(overdue, isCorrect = true)
            val after = System.currentTimeMillis()

            // Mevcut davranış: gecikme süresi hesaba katılmaz, saklı intervalDays kullanılır.
            assertEquals(37, result.intervalDays)
            assertEquals(4, result.repetitionCount)
            assertScheduledFromNow(before, after, result)
            assertTrue(result.nextReviewDate > before) { "Yeni tarih geçmişte kalmamalı" }
        }

        @Test
        fun `100 gun gecikmis kelime yanlis bilinirse ertesi gune planlanir`() {
            val overdue = word(repetitionCount = 6, intervalDays = 120, nextReviewDate = hundredDaysAgo, isLearned = true)

            val before = System.currentTimeMillis()
            val result = Sm2Algorithm.calculate(overdue, isCorrect = false)
            val after = System.currentTimeMillis()

            assertEquals(1, result.intervalDays)
            assertEquals(0, result.repetitionCount)
            assertFalse(result.isLearned)
            assertScheduledFromNow(before, after, result)
        }

        @Test
        fun `hic tekrar edilmemis kelime icin nextReviewDate sifir olsa da hesap guvenlidir`() {
            val fresh = word(nextReviewDate = 0L)
            val before = System.currentTimeMillis()
            val result = Sm2Algorithm.calculate(fresh, isCorrect = true)
            val after = System.currentTimeMillis()

            assertEquals(1, result.intervalDays)
            assertScheduledFromNow(before, after, result)
        }
    }

    // ---------------------------------------------------------------------
    @Nested
    @DisplayName("Değişmezlik (immutability) ve alan koruma")
    inner class Immutability {

        @Test
        fun `girdi nesnesi degistirilmez ve SM-2 disi alanlar korunur`() {
            val original = word(repetitionCount = 2, intervalDays = 6).copy(isSaved = true)
            val snapshot = original.copy()

            val result = Sm2Algorithm.calculate(original, isCorrect = true)

            assertEquals(snapshot, original)
            assertEquals(original.id, result.id)
            assertEquals(original.english, result.english)
            assertEquals(original.turkish, result.turkish)
            assertEquals(original.level, result.level)
            assertTrue(result.isSaved) { "isSaved alanı korunmalı" }
        }
    }
}
