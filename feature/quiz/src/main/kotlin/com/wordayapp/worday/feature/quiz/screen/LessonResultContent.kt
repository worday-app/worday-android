package com.wordayapp.worday.feature.quiz.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.domain.lesson.LessonResult
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.rules.QuizRules
import com.wordayapp.worday.feature.quiz.R
import com.wordayapp.worday.feature.quiz.viewmodel.LessonContent
import com.wordayapp.worday.ui.component.WordayButton
import com.wordayapp.worday.ui.component.WordayOutlinedButton
import com.wordayapp.worday.ui.theme.WordayTheme
import kotlin.math.roundToInt

/** Sonuç (tasarım §6): toplam skor, aşama skorları, en çok zorlanılan kelimeler, duruma göre butonlar. */
@Composable
fun LessonResultContent(
    content: LessonContent,
    onRetryWeakStages: () -> Unit,
    onRestartPractice: () -> Unit,
    onToggleSaved: (Int) -> Unit,
    onNavigateHome: () -> Unit,
) {
    val result = content.result ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScoreCard(result, isReview = content.isReviewSession)

        Text(
            text = when {
                content.saveFailed -> stringResource(R.string.lesson_result_save_failed)
                content.isReviewSession && content.reviewAgainCount == 0 -> stringResource(R.string.review_result_all_good)
                content.isReviewSession -> pluralStringResource(R.plurals.review_result_again, content.reviewAgainCount, content.reviewAgainCount)
                content.isPractice -> stringResource(R.string.lesson_result_practice)
                result.passed -> stringResource(R.string.lesson_result_passed)
                else -> stringResource(R.string.lesson_result_failed, (QuizRules.PASS_THRESHOLD * 100).roundToInt())
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (content.saveFailed) WordayTheme.colors.wrong else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )

        val hardest = content.hardestWords
        if (hardest.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.lesson_result_hardest),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                hardest.forEach { (word, wrong) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(word.english, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                            Text(
                                text = "${TextRules.displayTurkish(word.turkish)} · ${stringResource(R.string.lesson_result_wrong_count, wrong)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            )
                        }
                        val saved = word.id in content.savedWordIds
                        IconButton(onClick = { onToggleSaved(word.id) }) {
                            Icon(
                                imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = stringResource(if (saved) R.string.lesson_unsave_word else R.string.lesson_save_word),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        when {
            content.isReviewSession -> WordayButton(text = stringResource(R.string.lesson_result_home), onClick = onNavigateHome)
            content.isPractice -> {
                WordayButton(text = stringResource(R.string.lesson_result_restart_practice), onClick = onRestartPractice)
                WordayOutlinedButton(text = stringResource(R.string.lesson_result_home), onClick = onNavigateHome)
            }
            result.passed -> WordayButton(text = stringResource(R.string.lesson_result_home), onClick = onNavigateHome)
            else -> {
                WordayButton(text = stringResource(R.string.lesson_result_retry_weak), onClick = onRetryWeakStages)
                WordayOutlinedButton(text = stringResource(R.string.lesson_result_home), onClick = onNavigateHome)
            }
        }
    }
}

@Composable
private fun ScoreCard(result: LessonResult, isReview: Boolean) {
    val percent = if (result.total == 0) 0 else result.correct * 100 / result.total
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Tekrarda geçme/kalma yok: sonuç her zaman "bitti" olarak gösterilir
            Text(text = if (isReview) "🔁" else if (result.passed) "🎉" else "💪", style = MaterialTheme.typography.displayMedium)
            Text(
                text = stringResource(R.string.lesson_result_percent, percent),
                style = MaterialTheme.typography.headlineMedium,
                color = if (result.passed) WordayTheme.colors.learned else WordayTheme.colors.wrong,
            )
            Text(
                text = stringResource(R.string.lesson_result_steps, result.correct, result.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            result.stageScores.forEach { score ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stageName(score.stage), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        text = stringResource(R.string.lesson_result_stage_score, score.correct, score.total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (score.isWeak) WordayTheme.colors.wrong else WordayTheme.colors.learned,
                    )
                }
            }
        }
    }
}
