package com.wordayapp.worday.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Tek zaman kaynağı. İş kuralları `System.currentTimeMillis()` yerine bunu kullanır;
 * böylece gün sınırı hesapları test edilebilir ve saat dilimi / yaz saati değişikliklerine dayanıklı olur.
 */
interface TimeProvider {
    fun nowMillis(): Long

    /** Her çağrıda güncel cihaz saat dilimi (kullanıcı seyahat ederse değişebilir). */
    fun zone(): ZoneId
}

class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

fun TimeProvider.today(): LocalDate = toLocalDate(nowMillis())

fun TimeProvider.toLocalDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()

/** 0 veya negatif zaman damgası "hiç olmadı" anlamına gelir. */
fun TimeProvider.toLocalDateOrNull(millis: Long): LocalDate? =
    if (millis <= 0L) null else toLocalDate(millis)

fun TimeProvider.isToday(millis: Long): Boolean = toLocalDateOrNull(millis) == today()

/** Bugünün 00:00 anı (yerel saat dilimi; DST günlerinde de doğru). */
fun TimeProvider.startOfTodayMillis(): Long =
    today().atStartOfDay(zone()).toInstant().toEpochMilli()
