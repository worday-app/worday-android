package com.wordayapp.worday.feature.quiz.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.domain.lesson.ChoiceExercise
import com.wordayapp.worday.domain.lesson.ChoicePrompt
import com.wordayapp.worday.domain.lesson.MatchBoard
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.lesson.TextRules.TypedResult
import com.wordayapp.worday.domain.lesson.TypeExercise
import com.wordayapp.worday.feature.quiz.R
import com.wordayapp.worday.feature.quiz.screen.LessonTags
import com.wordayapp.worday.ui.component.WordayButton
import com.wordayapp.worday.ui.component.WordayOutlinedButton
import com.wordayapp.worday.ui.theme.WordayTheme

/** Tanı, Hatırla ve Cümlede kullan: soru kartı + 4 şık. */
@Composable
fun ChoiceExerciseContent(exercise: ChoiceExercise, selectedIndex: Int?, onSelect: (Int) -> Unit) {
    val answered = selectedIndex != null
    PromptCard {
        val hint = when (exercise.prompt) {
            ChoicePrompt.EnglishWord -> R.string.lesson_hint_recognize
            is ChoicePrompt.TurkishMeaning -> R.string.lesson_hint_recall
            is ChoicePrompt.Sentence -> R.string.lesson_hint_cloze
            is ChoicePrompt.Definition -> R.string.lesson_hint_cloze_definition
        }
        Instruction(stringResource(hint))
        when (val p = exercise.prompt) {
            ChoicePrompt.EnglishWord -> {
                BigText(exercise.word.english)
                val meta = listOf(exercise.word.ipa, exercise.word.type.name.lowercase()).filter { it.isNotBlank() }
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                )
            }
            is ChoicePrompt.TurkishMeaning -> BigText(p.turkish)
            is ChoicePrompt.Sentence -> SentenceText(p, revealed = answered)
            is ChoicePrompt.Definition -> PromptText(p.text)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        exercise.options.forEachIndexed { index, option ->
            val state = when {
                !answered -> ChoiceState.Idle
                index == exercise.correctIndex -> ChoiceState.Correct
                index == selectedIndex -> ChoiceState.Wrong
                else -> ChoiceState.Idle
            }
            QuizChoiceButton(
                text = option,
                state = state,
                enabled = !answered,
                onClick = { onSelect(index) },
                modifier = Modifier.testTag(LessonTags.OPTION),
            )
        }
    }
}

/** Eşleştir: sol İngilizce, sağ Türkçe; eşleşen çiftler kaybolur, yanlış çift kısa süre kırmızı. */
@Composable
fun MatchExerciseContent(
    board: MatchBoard,
    mismatch: Pair<Int, Int>?,
    onLeft: (Int) -> Unit,
    onRight: (Int) -> Unit,
) {
    Instruction(stringResource(R.string.lesson_hint_match))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            board.exercise.words.forEach { word ->
                MatchItem(
                    text = word.english,
                    matched = word.id in board.matchedIds,
                    state = when {
                        mismatch?.first == word.id -> ChoiceState.Wrong
                        board.selectedLeftId == word.id -> ChoiceState.Selected
                        else -> ChoiceState.Idle
                    },
                    onClick = { onLeft(word.id) },
                    tag = LessonTags.matchLeft(word.id),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            board.exercise.turkishOrder.forEach { word ->
                MatchItem(
                    text = TextRules.displayTurkish(word.turkish),
                    matched = word.id in board.matchedIds,
                    state = if (mismatch?.second == word.id) ChoiceState.Wrong else ChoiceState.Idle,
                    onClick = { onRight(word.id) },
                    tag = LessonTags.matchRight(word.id),
                )
            }
        }
    }
}

@Composable
private fun MatchItem(text: String, matched: Boolean, state: ChoiceState, onClick: () -> Unit, tag: String) {
    if (matched) {
        // Yer tutucu: sütunlar kaymasın diye eşleşen çiftin yeri boş kalır.
        Spacer(modifier = Modifier.fillMaxWidth().height(52.dp))
        return
    }
    QuizChoiceButton(text = text, state = state, enabled = true, onClick = onClick, modifier = Modifier.testTag(tag))
}

/** Yaz: tanım + Türkçe anlam + ipucu → kelimeyi yaz. */
@Composable
fun TypeExerciseContent(
    exercise: TypeExercise,
    typed: String,
    result: TypedResult?,
    onTypedChange: (String) -> Unit,
    onCheck: () -> Unit,
    onDontKnow: () -> Unit,
    onContinue: () -> Unit,
) {
    PromptCard {
        Instruction(stringResource(R.string.lesson_hint_type))
        if (exercise.definition.isNotBlank()) PromptText("“${exercise.definition}”")
        Text(
            text = "${exercise.turkish} · ${exercise.word.type.name.lowercase()}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = exercise.hint,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    val focus = remember(exercise.word.id) { FocusRequester() }
    LaunchedEffect(exercise.word.id) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value = typed,
        onValueChange = onTypedChange,
        label = { Text(stringResource(R.string.lesson_type_label)) },
        singleLine = true,
        readOnly = result != null,
        isError = result == TypedResult.WRONG,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { if (result == null) onCheck() else onContinue() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(LessonTags.TYPE_FIELD),
        shape = MaterialTheme.shapes.medium,
    )

    if (result == null) {
        WordayButton(text = stringResource(R.string.lesson_type_check), onClick = onCheck, enabled = typed.isNotBlank())
        WordayOutlinedButton(text = stringResource(R.string.lesson_type_dont_know), onClick = onDontKnow)
    } else {
        val (text, color) = when (result) {
            TypedResult.CORRECT -> stringResource(R.string.lesson_type_correct) to WordayTheme.colors.learned
            TypedResult.ALMOST -> stringResource(R.string.lesson_type_almost, exercise.word.english) to WordayTheme.colors.learned
            TypedResult.WRONG -> stringResource(R.string.lesson_type_wrong, exercise.word.english) to WordayTheme.colors.wrong
        }
        Text(text = text, style = MaterialTheme.typography.titleMedium, color = color)
        WordayButton(text = stringResource(R.string.lesson_continue), onClick = onContinue)
    }
}

@Composable
private fun PromptCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

@Composable
private fun Instruction(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
    textAlign = TextAlign.Center,
)

@Composable
private fun BigText(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.displayMedium,
    color = MaterialTheme.colorScheme.onBackground,
    textAlign = TextAlign.Center,
    modifier = Modifier.testTag(LessonTags.PROMPT),
)

@Composable
private fun PromptText(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.onBackground,
    textAlign = TextAlign.Center,
    modifier = Modifier.testTag(LessonTags.PROMPT),
)

/** Boşluklu cümle; cevaplandıktan sonra boşluk cümledeki asıl hâliyle (ör. `computed`) dolar. */
@Composable
private fun SentenceText(prompt: ChoicePrompt.Sentence, revealed: Boolean) {
    val highlight: Color = if (revealed) WordayTheme.colors.learned else MaterialTheme.colorScheme.primary
    Text(
        text = buildAnnotatedString {
            append(prompt.before)
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = highlight)) {
                append(if (revealed) prompt.answer else GAP)
            }
            append(prompt.after)
        },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(LessonTags.PROMPT),
    )
}

private const val GAP = "______"
