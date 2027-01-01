package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.DailySession
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.time.TimeProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@DisplayName("Haftalık grafik (US-25)")
class GetWeeklyActivityUseCaseTest {

    private val zone = ZoneId.of("Europe/Istanbul")
    private val today = LocalDate.of(2027, 1, 1) // Cuma

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun session(date: LocalDate, words: Int, hour: Int = 12) = DailySession(date = at(date, hour), wordsStudied = words)

    @Test
    fun `son 7 takvim gunu, eskiden yeniye, en sondaki bugun`() {
        val days = GetWeeklyActivityUseCase.lastDays(emptyList(), today, zone)

        assertEquals((6 downTo 0).map { today.minusDays(it.toLong()) }, days.map { it.date })
        assertTrue(days.last().isToday)
        assertEquals(1, days.count { it.isToday })
        assertTrue(days.all { it.wordsStudied == 0 }, "Oturum yoksa her gün 0")
    }

    @Test
    fun `oturumlar gune gore toplanir, eksik gunler 0, 7 gunden eskiler alinmaz`() {
        // Depodan en yeni önce (DESC) gelir; eskiden ters sırayla takeLast(7) en eski kayıtları alıyordu
        val sessions = listOf(
            session(today, 10),
            session(today.minusDays(2), 5, hour = 9),
            session(today.minusDays(2), 3, hour = 21), // aynı güne ikinci kayıt: toplanır
            session(today.minusDays(6), 7),
            session(today.minusDays(7), 99), // pencerenin dışında
            session(today.minusDays(20), 99),
        )

        val days = GetWeeklyActivityUseCase.lastDays(sessions, today, zone)

        assertEquals(listOf(7, 0, 0, 0, 8, 0, 10), days.map { it.wordsStudied })
    }

    @Test
    fun `gun siniri yerel saate gore`() {
        // 23:30 yerel saatte biten ders o güne, 00:10'da biten ertesi güne yazılır (UTC'de ikisi de aynı gün)
        val sessions = listOf(
            DailySession(date = at(today.minusDays(1), 23, 30), wordsStudied = 4),
            DailySession(date = at(today, 0, 10), wordsStudied = 6),
        )

        val days = GetWeeklyActivityUseCase.lastDays(sessions, today, zone)

        assertEquals(4, days[5].wordsStudied)
        assertEquals(6, days[6].wordsStudied)
    }

    @Test
    fun `akis depodaki oturumlari ve bugunu kullanir`() = runTest {
        val repo = mockk<UserProgressRepository> {
            every { getDailySessions(any()) } returns flowOf(listOf(session(today, 5)))
        }
        val time = object : TimeProvider {
            override fun nowMillis() = at(today, 15)
            override fun zone(): ZoneId = zone
        }

        val days = GetWeeklyActivityUseCase(repo, time)().first()

        assertEquals(7, days.size)
        assertEquals(today, days.last().date)
        assertEquals(5, days.last().wordsStudied)
    }
}
