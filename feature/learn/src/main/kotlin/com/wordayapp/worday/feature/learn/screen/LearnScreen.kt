package com.wordayapp.worday.feature.learn.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.feature.learn.component.WordCard
import com.wordayapp.worday.feature.learn.viewmodel.LearnViewModel
import com.wordayapp.worday.ui.component.LoadingIndicator
import com.wordayapp.worday.ui.component.WordayButton
import com.wordayapp.worday.ui.component.WordayOutlinedButton

@Composable
fun LearnScreen(
    onNavigateToQuiz: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LearnViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()

    when {
        state.isFinished && state.isTodayCompleted -> {
            MessageContent(
                emoji = "🔁",
                title = "Tekrarı bitirdin!",
                message = "İstersen pratik ders yap. Serin ve ilerlemen etkilenmez.",
                buttonText = "Pratik ders",
                onClick = onNavigateToQuiz
            )
            return
        }
        state.isFinished -> {
            MessageContent(
                emoji = "🎯",
                title = "Tüm kelimelere baktın!",
                message = "Şimdi 5 aşamalı derste öğrendiklerini pekiştir.",
                buttonText = "Derse başla",
                onClick = onNavigateToQuiz
            )
            return
        }
    }

    when (val wordsState = state.wordsState) {
        is UiState.Loading, UiState.Idle -> LoadingIndicator()

        is UiState.Error -> MessageContent(
            emoji = "⚠️",
            title = "Bir sorun oluştu",
            message = wordsState.message,
            buttonText = "Geri dön",
            onClick = onNavigateBack
        )

        is UiState.Success -> {
            val word = state.currentWord
            if (word == null) {
                MessageContent(
                    emoji = "🏁",
                    title = "Bu seviyede yeni kelime kalmadı",
                    message = "Tebrikler! Bu seviyedeki tüm kelimeleri çalıştın.",
                    buttonText = "Ana sayfaya dön",
                    onClick = onNavigateBack
                )
                return
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onNavigateBack) {
                        Text(
                            "← Geri",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                    Text(
                        text = "${state.currentIndex + 1} / ${state.totalWords}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                }

                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline
                )

                WordCard(
                    word = word,
                    onTtsClick = viewModel::onSpeakWord,
                    onToggleSave = viewModel::onToggleSave,
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WordayOutlinedButton(
                        text = "Önceki",
                        onClick = viewModel::onPrevious,
                        enabled = state.hasPrevious,
                        modifier = Modifier.weight(1f)
                    )
                    WordayButton(
                        text = if (state.currentIndex + 1 >= state.totalWords) "Bitir" else "Sonraki",
                        onClick = viewModel::onNext,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun MessageContent(
    emoji: String,
    title: String,
    message: String,
    buttonText: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = emoji, style = MaterialTheme.typography.displayMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        WordayButton(text = buttonText, onClick = onClick)
    }
}
