package com.wordayapp.worday.domain.model

/**
 * Bir seviyedeki ilerleme (US-23). Birim İngilizce kelimedir: aynı kelimenin farklı türleri tek kelime sayılır ve
 * kelime katalogdaki en düşük seviyesinde sayılır (ör. A1'de ve B2'de olan "back" yalnızca A1'de). Böylece her
 * kelime tek bir seviyeye düşer ve her seviye %100'e ulaşabilir.
 *
 * @property learned SM-2'de öğrenilmiş sayılan kelimeler (`isLearned`)
 * @property learning Çalışılmış ama henüz öğrenilmemiş kelimeler
 */
data class LevelProgress(
    val level: WordLevel,
    val total: Int,
    val learned: Int,
    val learning: Int,
) {
    val learnedRatio: Float get() = if (total == 0) 0f else learned.toFloat() / total
    val learningRatio: Float get() = if (total == 0) 0f else learning.toFloat() / total
}
