package com.wordayapp.worday.domain.lesson

/**
 * Tekrar oturumunun kuralları (US-07, kullanıcı kararı 26.12.2026).
 * Tasarım: `analysis/design/gunluk_ders_tasarimi.md` §12.
 *
 * - Tekrar zamanı gelmiş en fazla [MAX_WORDS] kelime, en gecikmiş önce.
 * - Yalnızca [STAGES]: kelimeyi akıldan çıkarmak (tanımaktan zor) unutup unutmadığını en iyi gösterir.
 * - Geçme sınırı yok: her kelime kendi sonucuna göre güncellenir ([sm2Quality]).
 * - Günlük dersten ve seriden bağımsızdır; istediği zaman açılır.
 */
object ReviewRules {
    const val MAX_WORDS = 20

    val STAGES: List<LessonStage> = listOf(LessonStage.RECALL, LessonStage.TYPE)

    /**
     * SM-2 notu: iki aşamada da doğruysa 5 (aralık uzar). Bir yanlış bile varsa 2: kelime unutulmaya başlamış,
     * yarın yeniden sorulur (SM-2'de 3'ün altı tekrar sayısını sıfırlar).
     */
    fun sm2Quality(wrongCount: Int): Int = if (wrongCount <= 0) 5 else 2
}
