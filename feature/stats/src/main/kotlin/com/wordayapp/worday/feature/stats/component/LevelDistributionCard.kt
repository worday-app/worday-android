package com.wordayapp.worday.feature.stats.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.domain.model.LevelProgress
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.ui.component.WordayCard

private val levelColors = mapOf(
    WordLevel.A1 to Color(0xFF1565C0),
    WordLevel.A2 to Color(0xFF2E7D32),
    WordLevel.B1 to Color(0xFFF57F17),
    WordLevel.B2 to Color(0xFFE65100),
    WordLevel.C1 to Color(0xFF6A1B9A),
    WordLevel.C2 to Color(0xFFB71C1C)
)

/** "Öğreniliyor" kısmı seviye renginin açık tonu. */
private const val LEARNING_ALPHA = 0.35f

/** 1 / 800 gibi çok küçük oranlar da çubukta görünsün diye en küçük doluluk. */
private const val MIN_VISIBLE_RATIO = 0.02f

/**
 * Seviye dağılımı (US-23): her seviyede öğrenilen (koyu) ve öğreniliyor (açık) kelimeler, yanında
 * "öğrenilen / toplam". Sayım kuralı [LevelProgress]'te.
 */
@Composable
fun LevelDistributionCard(
    levels: List<LevelProgress>,
    modifier: Modifier = Modifier
) {
    WordayCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Level distribution",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Legend()

            levels.forEach { item -> LevelRow(item) }
        }
    }
}

@Composable
private fun Legend() {
    val color = MaterialTheme.colorScheme.primary
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendItem(color = color, label = "learned")
        LegendItem(color = color.copy(alpha = LEARNING_ALPHA), label = "learning")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun LevelRow(item: LevelProgress) {
    val color = levelColors[item.level] ?: MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(color.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = item.level.name,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.outline)
        ) {
            // Açık kısım öğrenilen + öğreniliyor kadar; koyu kısım üstünde, yalnızca öğrenilen kadar
            BarPart(ratio = visibleRatio(item.learned + item.learning, item.learnedRatio + item.learningRatio), color = color.copy(alpha = LEARNING_ALPHA))
            BarPart(ratio = visibleRatio(item.learned, item.learnedRatio), color = color)
        }

        Text(
            text = "${item.learned} / ${item.total}",
            modifier = Modifier.testTag(StatsTags.levelCount(item.level)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun BarPart(ratio: Float, color: Color) {
    if (ratio <= 0f) return
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(ratio)
            .clip(RoundedCornerShape(4.dp))
            .background(color)
    )
}

private fun visibleRatio(count: Int, ratio: Float): Float =
    if (count == 0) 0f else ratio.coerceIn(MIN_VISIBLE_RATIO, 1f)
