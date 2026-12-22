package com.wordayapp.worday.domain.lesson

/**
 * Yarıda kalan dersin kaydı (US-19, tasarım §7). Alıştırmaların kendisi saklanmaz: ders planı gün tohumuyla
 * ([LessonBuilder]) aynı kelimelerden her seferinde aynı çıkar, bu yüzden yerini ve cevapları bilmek yeter.
 *
 * @property day Dersin günü (`LocalDate.toEpochDay()`); gün değişince kayıt geçersizdir.
 * @property wordIds Dersin kelimeleri; günün listesi değiştiyse (ör. hedef değişti) kayıt kullanılmaz.
 */
data class LessonSnapshot(
    val day: Long,
    val wordIds: List<Int>,
    val stageOrder: List<LessonStage>,
    val stageIndex: Int,
    val exerciseIndex: Int,
    val isReview: Boolean,
    val attempt: Int,
    val pending: Map<Int, Boolean>,
    val answers: LessonAnswers,
    val isFinished: Boolean,
) {
    /** Ana sayfadaki "Derse devam et (Aşama 3/5)" için: içinde bulunulan aşama. */
    val stage: LessonStage get() = stageOrder.getOrElse(stageIndex) { stageOrder.last() }
}

/**
 * Cevapların veritabanında tek metin sütununda saklanma biçimi. Saf Kotlin, böylece JVM testleriyle denenir.
 *
 * - Cevaplar: kelime id'si ve 1 (doğru) / 0 (yanlış), virgülle ayrılır → `"12:1,15:0"`.
 * - Aşamalar: `"RECOGNIZE=12:1,15:0;MATCH=12:0"`.
 * - Liste: `"RECOGNIZE,MATCH"` / `"12,15"`.
 *
 * Bozuk metin (elle değiştirilmiş, eski biçim) [IllegalArgumentException] fırlatır; çağıran kaydı yok sayar.
 */
object LessonSnapshotCodec {

    fun encodeIds(ids: List<Int>): String = ids.joinToString(",")

    fun decodeIds(text: String): List<Int> = if (text.isEmpty()) emptyList() else text.split(",").map { it.toInt() }

    fun encodeStages(stages: List<LessonStage>): String = stages.joinToString(",") { it.name }

    fun decodeStages(text: String): List<LessonStage> =
        if (text.isEmpty()) emptyList() else text.split(",").map { LessonStage.valueOf(it) }

    fun encodeAnswerMap(map: Map<Int, Boolean>): String =
        map.entries.joinToString(",") { (id, correct) -> "$id:${if (correct) 1 else 0}" }

    fun decodeAnswerMap(text: String): Map<Int, Boolean> {
        if (text.isEmpty()) return emptyMap()
        return text.split(",").associate { pair ->
            val (id, correct) = pair.split(":").also { require(it.size == 2) { "Bozuk cevap: $pair" } }
            require(correct == "0" || correct == "1") { "Bozuk cevap: $pair" }
            id.toInt() to (correct == "1")
        }
    }

    fun encodeAnswers(answers: LessonAnswers): String =
        answers.byStage.entries.joinToString(";") { (stage, map) -> "${stage.name}=${encodeAnswerMap(map)}" }

    fun decodeAnswers(text: String): LessonAnswers {
        if (text.isEmpty()) return LessonAnswers()
        val byStage = text.split(";").associate { part ->
            val (stage, map) = part.split("=").also { require(it.size == 2) { "Bozuk aşama: $part" } }
            LessonStage.valueOf(stage) to decodeAnswerMap(map)
        }
        return LessonAnswers(byStage)
    }
}
