package com.wordayapp.worday.domain.usecase

import com.wordayapp.worday.domain.model.DailySession
import com.wordayapp.worday.domain.model.DayActivity
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.today
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Stats'taki haftalık grafik (US-25): bugün dahil son 7 takvim günü, eskiden yeniye. Oturumlar yerel güne göre
 * toplanır, oturumu olmayan gün 0'dır. "Bugün" her [REFRESH_MS]'de yeniden alınır; uygulama gece yarısı açık
 * kalsa da grafik yeni güne kayar.
 */
class GetWeeklyActivityUseCase @Inject constructor(
    private val userProgressRepository: UserProgressRepository,
    private val timeProvider: TimeProvider,
) {
    operator fun invoke(): Flow<List<DayActivity>> {
        val today = flow {
            while (true) {
                emit(timeProvider.today())
                delay(REFRESH_MS)
            }
        }.distinctUntilChanged()
        return combine(userProgressRepository.getDailySessions(SESSION_LIMIT), today) { sessions, day ->
            lastDays(sessions, day, timeProvider.zone())
        }
    }

    companion object {
        const val DAYS = 7
        const val REFRESH_MS = 5 * 60 * 1000L

        /** Son 7 günü kapsamaya yeter: günde tek kayıt tutulur, eski normalize edilmemiş kayıtlar için pay var. */
        private const val SESSION_LIMIT = 30

        fun lastDays(sessions: List<DailySession>, today: LocalDate, zone: ZoneId): List<DayActivity> {
            val byDay = sessions.groupBy { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }
                .mapValues { (_, list) -> list.sumOf { it.wordsStudied } }
            return (DAYS - 1 downTo 0).map { back ->
                val date = today.minusDays(back.toLong())
                DayActivity(date, wordsStudied = byDay[date] ?: 0, isToday = back == 0)
            }
        }
    }
}
