package com.wordayapp.worday.domain.lesson

/**
 * Günlük dersin aşamaları, kolaydan zora (tasarım: `analysis/design/gunluk_ders_tasarimi.md`).
 * Her aşamada günün tüm kelimeleri bir kez sorulur.
 */
enum class LessonStage {
    /** İngilizce kelime → Türkçe anlamı seç. */
    RECOGNIZE,

    /** Türkçe anlam → İngilizce kelimeyi seç. */
    RECALL,

    /** Kelime ↔ anlam eşleştirme (5'erli turlar). */
    MATCH,

    /** Örnek cümledeki boşluğa doğru kelimeyi seç. */
    CLOZE,

    /** Tanımdan kelimeyi klavyeyle yaz. */
    TYPE,
}
