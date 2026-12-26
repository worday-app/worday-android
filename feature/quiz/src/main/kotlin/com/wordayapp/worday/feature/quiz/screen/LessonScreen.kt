package com.wordayapp.worday.feature.quiz.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.lesson.ChoiceExercise
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.lesson.MatchExercise
import com.wordayapp.worday.domain.lesson.TypeExercise
import com.wordayapp.worday.feature.quiz.R
import com.wordayapp.worday.feature.quiz.component.ChoiceExerciseContent
import com.wordayapp.worday.feature.quiz.component.MatchExerciseContent
import com.wordayapp.worday.feature.quiz.component.TypeExerciseContent
import com.wordayapp.worday.feature.quiz.viewmodel.LessonContent
import com.wordayapp.worday.feature.quiz.viewmodel.LessonMode
import com.wordayapp.worday.feature.quiz.viewmodel.LessonPhase
import com.wordayapp.worday.feature.quiz.viewmodel.LessonViewModel
import com.wordayapp.worday.ui.component.LoadingIndicator
import com.wordayapp.worday.ui.component.WordayButton
import com.wordayapp.worday.ui.component.WordayOutlinedButton

/** Test etiketleri: UI testleri aşamayı ve soruyu bunlardan okur. */
object LessonTags {
    const val PROMPT = "lesson_prompt"
    const val OPTION = "lesson_option"
    const val TYPE_FIELD = "lesson_type_field"
    const val POSITION = "lesson_position"
    const val PICK_ALL = "practice_pick_all"
    const val EXIT_CONFIRM = "lesson_exit_confirm"
    fun pick(stage: LessonStage) = "practice_pick_${stage.name}"
    fun stage(stage: LessonStage, review: Boolean) = "lesson_stage_${stage.name}" + if (review) "_review" else ""
    fun matchLeft(wordId: Int) = "match_left_$wordId"
    fun matchRight(wordId: Int) = "match_right_$wordId"
}

@Composable
fun LessonScreen(
    viewModel: LessonViewModel,
    onNavigateHome: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()

    if (state.isEmpty) {
        Message(stringResource(if (state.mode == LessonMode.REVIEW) R.string.review_empty else R.string.lesson_empty), onNavigateBack)
        return
    }
    when (val content = state.content) {
        UiState.Idle, UiState.Loading -> LoadingIndicator()
        is UiState.Error -> Message(stringResource(R.string.lesson_load_error), onNavigateBack)
        is UiState.Success -> when (content.data.phase) {
            LessonPhase.CHOOSING -> PracticePicker(viewModel::onPracticeStageSelected, onNavigateBack)
            LessonPhase.PLAYING -> LessonPlaying(content.data, viewModel, onNavigateBack)
            LessonPhase.SAVING -> LoadingIndicator()
            LessonPhase.RESULT -> LessonResultContent(
                content = content.data,
                onRetryWeakStages = viewModel::onRetryWeakStages,
                onRestartPractice = viewModel::onRestartPractice,
                onToggleSaved = viewModel::onToggleSaved,
                onNavigateHome = onNavigateHome,
            )
        }
    }
}

@Composable
private fun LessonPlaying(content: LessonContent, viewModel: LessonViewModel, onNavigateBack: () -> Unit) {
    val session = content.session
    val exercise = session.current ?: return

    // Çıkış (✕ veya geri tuşu) onay ister. Günün dersi her cevapta kaydedildiği için çıkınca kaybolmaz.
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmExit = true }
    if (confirmExit) {
        ExitDialog(
            message = stringResource(
                when {
                    content.isReviewSession -> R.string.review_exit_message
                    content.isPractice -> R.string.lesson_exit_message_practice
                    else -> R.string.lesson_exit_message
                }
            ),
            onExit = { confirmExit = false; onNavigateBack() },
            onStay = { confirmExit = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { confirmExit = true }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.lesson_exit))
            }
            // Tekrarda yalnızca 2 aşama var: sıra oturumdaki aşamalara göre (Aşama 1/2)
            val header = if (content.isReviewSession) {
                stringResource(R.string.lesson_header, session.stageIndex + 1, session.stageOrder.size, stageName(session.stage))
            } else {
                stringResource(R.string.lesson_header, session.stage.ordinal + 1, LessonStage.entries.size, stageName(session.stage))
            }
            Text(
                text = header,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag(LessonTags.stage(session.stage, session.isReview)),
            )
            if (content.isPractice || content.isReviewSession) {
                Text(
                    text = stringResource(if (content.isReviewSession) R.string.review_label else R.string.lesson_practice),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = if (session.isReview) {
                    stringResource(R.string.lesson_review_position, session.positionInStage, session.exercisesInStage)
                } else {
                    stringResource(R.string.lesson_position, session.positionInStage, session.exercisesInStage)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.testTag(LessonTags.POSITION),
            )
        }

        LinearProgressIndicator(
            progress = { session.progress },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline,
        )

        if (session.isReview) {
            Text(
                text = stringResource(R.string.lesson_review_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }

        when (exercise) {
            is ChoiceExercise -> ChoiceExerciseContent(exercise, content.selectedIndex, viewModel::onChoiceSelected)
            is MatchExercise -> content.match?.let { board ->
                MatchExerciseContent(board, content.mismatch, viewModel::onMatchLeft, viewModel::onMatchRight)
            }
            is TypeExercise -> TypeExerciseContent(
                exercise = exercise,
                typed = content.typed,
                result = content.typedResult,
                onTypedChange = viewModel::onTypedChange,
                onCheck = viewModel::onCheckTyped,
                onDontKnow = viewModel::onDontKnow,
                onContinue = viewModel::onContinue,
            )
        }
    }
}

@Composable
private fun ExitDialog(message: String, onExit: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text(stringResource(R.string.lesson_exit_title)) },
        text = {
            Text(message)
        },
        confirmButton = {
            TextButton(onClick = onExit, modifier = Modifier.testTag(LessonTags.EXIT_CONFIRM)) {
                Text(stringResource(R.string.lesson_exit_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onStay) { Text(stringResource(R.string.lesson_exit_stay)) } },
    )
}

/** Pratik başlangıcı: tüm ders veya tek aşama (tasarım §5). */
@Composable
private fun PracticePicker(onSelect: (LessonStage?) -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.lesson_back))
            }
            Text(
                text = stringResource(R.string.lesson_practice),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = stringResource(R.string.lesson_pick_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
        WordayButton(
            text = stringResource(R.string.lesson_pick_all),
            onClick = { onSelect(null) },
            modifier = Modifier.testTag(LessonTags.PICK_ALL),
        )
        Text(
            text = stringResource(R.string.lesson_pick_single),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp),
        )
        LessonStage.entries.forEach { stage ->
            WordayOutlinedButton(
                text = stageName(stage),
                onClick = { onSelect(stage) },
                modifier = Modifier.testTag(LessonTags.pick(stage)),
            )
        }
    }
}

@Composable
fun stageName(stage: LessonStage): String = stringResource(
    when (stage) {
        LessonStage.RECOGNIZE -> R.string.lesson_stage_recognize
        LessonStage.RECALL -> R.string.lesson_stage_recall
        LessonStage.MATCH -> R.string.lesson_stage_match
        LessonStage.CLOZE -> R.string.lesson_stage_cloze
        LessonStage.TYPE -> R.string.lesson_stage_type
    }
)

@Composable
private fun Message(text: String, onNavigateBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onNavigateBack) { Text(stringResource(R.string.lesson_back)) }
        }
    }
}
