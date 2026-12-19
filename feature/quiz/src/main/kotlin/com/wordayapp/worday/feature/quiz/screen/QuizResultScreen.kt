package com.wordayapp.worday.feature.quiz.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.feature.quiz.component.QuizResultCard
import com.wordayapp.worday.ui.component.WordayButton
import com.wordayapp.worday.ui.component.WordayOutlinedButton

@Composable
fun QuizResultScreen(
    correctCount: Int,
    totalWords: Int,
    isPassed: Boolean,
    isPractice: Boolean = false,
    onNavigateHome: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.weight(1f))

        QuizResultCard(
            totalWords = totalWords,
            correctCount = correctCount,
            wrongCount = (totalWords - correctCount).coerceAtLeast(0)
        )

        Text(
            text = when {
                isPractice -> "Pratik bitti. Serin ve kelime ilerlemen değişmedi."
                isPassed -> "Günü tamamladın, serin devam ediyor! 🔥"
                else -> "Geçmek için en az %60 doğru gerekiyor. Aynı kelimelerle tekrar deneyebilirsin."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.weight(1f))

        if (isPractice) {
            WordayButton(text = "Tekrar pratik yap", onClick = onRetry)
            WordayOutlinedButton(text = "Ana sayfaya dön", onClick = onNavigateHome)
        } else if (isPassed) {
            WordayButton(text = "Ana sayfaya dön", onClick = onNavigateHome)
        } else {
            WordayButton(text = "Tekrar dene", onClick = onRetry)
            WordayOutlinedButton(text = "Ana sayfaya dön", onClick = onNavigateHome)
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
