package com.wordayapp.worday.domain.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeProviderTest {

    private fun providerAt(dateTime: ZonedDateTime) = object : TimeProvider {
        override fun nowMillis() = dateTime.toInstant().toEpochMilli()
        override fun zone(): ZoneId = dateTime.zone
    }

    private val istanbul = ZoneId.of("Europe/Istanbul")
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun `gece yarisindan bir dakika once ve sonra farkli gunlerdir`() {
        val beforeMidnight = providerAt(ZonedDateTime.of(2026, 12, 6, 23, 59, 0, 0, istanbul))
        val afterMidnight = ZonedDateTime.of(2026, 12, 7, 0, 1, 0, 0, istanbul).toInstant().toEpochMilli()

        assertFalse(beforeMidnight.isToday(afterMidnight))
        assertTrue(beforeMidnight.isToday(beforeMidnight.nowMillis()))
    }

    @Test
    fun `sifir zaman damgasi hic olmadi anlamina gelir`() {
        val p = providerAt(ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, istanbul))
        assertNull(p.toLocalDateOrNull(0L))
        assertFalse(p.isToday(0L))
    }

    @Test
    fun `yaz saati gecis gunu baslangici dogru hesaplanir`() {
        // Berlin: 29.03.2026 02:00 → 03:00 (23 saatlik gün)
        val p = providerAt(ZonedDateTime.of(2026, 3, 29, 12, 0, 0, 0, berlin))
        val expected = ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, berlin).toInstant().toEpochMilli()
        assertEquals(expected, p.startOfTodayMillis())
        assertEquals(LocalDate.of(2026, 3, 29), p.today())
    }
}
