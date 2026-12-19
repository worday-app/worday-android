package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.WordRepository
import com.wordayapp.worday.domain.time.TimeProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@DisplayName("Bugünün / yarının kelimeleri (US-08)")
class GetTodayWordsUseCaseTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    /** 23:30 İstanbul = 20:30 UTC: gün, UTC'ye göre değil kullanıcının yerel saatine göre belirlenmeli. */
    private val time = object : TimeProvider {
        override fun nowMillis() = ZonedDateTime.of(2026, 12, 19, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        override fun zone(): ZoneId = zone
    }
    private val repository = mockk<WordRepository> {
        coEvery { getOrCreateWordsForDay(any(), any(), any()) } returns emptyList()
        coEvery { getUpcomingWords(any(), any(), any()) } returns emptyList()
    }
    private val progress = UserProgress.createDefault().copy(level = WordLevel.B1, dailyGoal = 15)

    @Test
    fun `bugunun listesi yerel gun, kullanici seviyesi ve hedefiyle istenir`() = runTest {
        GetTodayWordsUseCase(repository, time)(progress)
        coVerify { repository.getOrCreateWordsForDay(LocalDate.of(2026, 12, 19), WordLevel.B1, 15) }
    }

    @Test
    fun `onizleme bugunun listesini disarida birakacak sekilde ayni gunle istenir`() = runTest {
        GetUpcomingWordsUseCase(repository, time)(progress)
        coVerify { repository.getUpcomingWords(LocalDate.of(2026, 12, 19), WordLevel.B1, 15) }
    }
}
