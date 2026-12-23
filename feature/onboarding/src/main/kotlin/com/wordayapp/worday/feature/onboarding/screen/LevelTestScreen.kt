package com.wordayapp.worday.feature.onboarding.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.placement.PlacementFormat
import com.wordayapp.worday.domain.placement.PlacementQuestion
import com.wordayapp.worday.domain.placement.PlacementResult
import com.worday.feature.onboarding.R
import com.wordayapp.worday.feature.onboarding.viewmodel.LevelTestContent
import com.wordayapp.worday.feature.onboarding.viewmodel.LevelTestViewModel
import com.wordayapp.worday.ui.component.LoadingIndicator
import com.wordayapp.worday.ui.component.WordayButton

/** Test etiketleri: UI testleri soruyu ve sonucu bunlardan okur. */
object LevelTestTags {
    const val PROMPT = "level_test_prompt"
    const val OPTION = "level_test_option"
    const val DONT_KNOW = "level_test_dont_know"
    const val RESULT_LEVEL = "level_test_result_level"
    const val START = "level_test_start"
    const val CHOOSE_OTHER = "level_test_choose_other"
}

/**
 * Uyarlanabilir seviye testi (tasarım: `analysis/design/seviye_testi_tasarimi.md`).
 * Sorunun seviyesi gösterilmez ve doğru/yanlış söylenmez; test bitince sonuç ekranı gelir.
 */
@Composable
fun LevelTestScreen(
    onFinished: (WordLevel) -> Unit,
    onChooseLevel: () -> Unit,
    onSkip: () -> Unit,
    viewModel: LevelTestViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()

    when (val s = state) {
        UiState.Idle, UiState.Loading -> LoadingIndicator()
        is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.level_test_load_error), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = viewModel::onRetry) { Text(stringResource(R.string.level_test_retry)) }
                TextButton(onClick = onSkip) { Text(stringResource(R.string.level_test_skip)) }
            }
        }
        is UiState.Success -> {
            val result = s.data.test.result
            if (result != null) {
                LevelTestResult(result, onStart = { onFinished(result.level) }, onChooseLevel = onChooseLevel)
            } else {
                LevelTestQuestion(s.data, viewModel::onAnswer, viewModel::onDontKnow, onSkip)
            }
        }
    }
}

@Composable
private fun LevelTestQuestion(
    content: LevelTestContent,
    onAnswer: (Int) -> Unit,
    onDontKnow: () -> Unit,
    onSkip: () -> Unit,
) {
    val test = content.test
    val question: PlacementQuestion = test.current ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.level_test_question, test.questionNumber),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
            LinearProgressIndicator(
                progress = { test.progress },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(
                    if (question.format == PlacementFormat.MEANING) R.string.level_test_hint_meaning else R.string.level_test_hint_word
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(LevelTestTags.PROMPT)
            )
            if (question.format == PlacementFormat.MEANING && question.word.ipa.isNotBlank()) {
                Text(
                    text = question.word.ipa,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.options.forEachIndexed { index, option ->
                OptionButton(
                    text = option,
                    selected = content.selected == index,
                    enabled = content.selected == null,
                    onClick = { onAnswer(index) },
                    modifier = Modifier.testTag(LevelTestTags.OPTION),
                )
            }
            OptionButton(
                text = stringResource(R.string.level_test_dont_know),
                selected = content.selected == LevelTestContent.DONT_KNOW,
                enabled = content.selected == null,
                onClick = onDontKnow,
                muted = true,
                modifier = Modifier.testTag(LevelTestTags.DONT_KNOW),
            )
        }

        Text(
            text = stringResource(R.string.level_test_dont_know_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                text = stringResource(R.string.level_test_skip),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }
    }
}

/** Seçim yalnızca vurgulanır (doğru/yanlış rengi yok). */
@Composable
private fun OptionButton(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val container = if (selected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background
    val content = when {
        selected -> primary
        muted -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.onBackground
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container,
            disabledContentColor = content
        ),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) primary else MaterialTheme.colorScheme.outline)
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LevelTestResult(result: PlacementResult, onStart: () -> Unit, onChooseLevel: () -> Unit) {
    val level = result.level
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.level_test_result_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Text(
            text = level.name,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(LevelTestTags.RESULT_LEVEL)
        )
        Text(
            text = levelName(level),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = when (level) {
                WordLevel.A1 -> stringResource(R.string.level_test_result_body_start)
                WordLevel.HIGHEST_WITH_CONTENT -> stringResource(R.string.level_test_result_body_top, level.name)
                else -> stringResource(R.string.level_test_result_body, level.name)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )

        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.level_test_result_scores),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                result.scores.forEach { score ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(score.level.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            stringResource(R.string.level_test_result_score, score.correct, score.total),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        WordayButton(
            text = stringResource(R.string.level_test_result_start, level.name),
            onClick = onStart,
            modifier = Modifier.testTag(LevelTestTags.START)
        )
        TextButton(onClick = onChooseLevel, modifier = Modifier.testTag(LevelTestTags.CHOOSE_OTHER)) {
            Text(stringResource(R.string.level_test_result_choose))
        }
    }
}

@Composable
private fun levelName(level: WordLevel): String = stringResource(
    when (level) {
        WordLevel.A1 -> R.string.level_name_a1
        WordLevel.A2 -> R.string.level_name_a2
        WordLevel.B1 -> R.string.level_name_b1
        WordLevel.B2 -> R.string.level_name_b2
        WordLevel.C1 -> R.string.level_name_c1
        WordLevel.C2 -> R.string.level_name_c2
    }
)
