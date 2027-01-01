package com.wordayapp.worday.feature.stats.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.domain.model.DayActivity
import com.wordayapp.worday.ui.component.WordayCard
import java.time.format.TextStyle
import java.util.Locale

/** Diğer günlerin çubuğu; bugün tam renkte. */
private const val OTHER_DAY_ALPHA = 0.45f

/**
 * Son 7 gün (US-25): her çubuk bir takvim günü, eskiden yeniye; en sağdaki bugün ve vurgulu.
 * Gün adları cihaz dilinde kısa adlardır (ör. "Pzt", "Mon").
 */
@Composable
fun WeeklyChart(
    days: List<DayActivity>,
    modifier: Modifier = Modifier
) {
    val maxValue = days.maxOfOrNull { it.wordsStudied }?.coerceAtLeast(1) ?: 1
    val locale = Locale.getDefault()
    val primary = MaterialTheme.colorScheme.primary

    WordayCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Last 7 days",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                days.forEach { day ->
                    val fillRatio = day.wordsStudied.toFloat() / maxValue
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag(StatsTags.weekDay(day.date.toString())),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (day.wordsStudied > 0) {
                            Text(
                                text = day.wordsStudied.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                // Çalışılmayan gün de ince bir çizgi olarak görünür
                                .fillMaxHeight(fillRatio.coerceIn(0.05f, 1f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(
                                    when {
                                        day.wordsStudied == 0 -> MaterialTheme.colorScheme.outline
                                        day.isToday -> primary
                                        else -> primary.copy(alpha = OTHER_DAY_ALPHA)
                                    }
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                days.forEach { day ->
                    Text(
                        text = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (day.isToday) primary
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
