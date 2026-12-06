package com.wordayapp.worday.feature.onboarding.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wordayapp.worday.domain.model.WordLevel

@Composable
fun LevelSelectionScreen(
    onLevelSelected: (WordLevel) -> Unit
) {
    val labels = mapOf(
        WordLevel.A1 to "Beginner",
        WordLevel.A2 to "Elementary",
        WordLevel.B1 to "Intermediate",
        WordLevel.B2 to "Upper Intermediate",
        WordLevel.C1 to "Advanced",
        WordLevel.C2 to "Proficient"
    )
    // Yalnızca içeriği olan seviyeler sunulur
    val levels = WordLevel.WITH_CONTENT.map { it to labels.getValue(it) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("What's your level?", style = MaterialTheme.typography.titleLarge)
        Text(
            "You'll start learning from this level.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )

        levels.forEach { (level, label) ->
            OutlinedButton(
                onClick = { onLevelSelected(level) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(level.name, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(label, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                }
            }
        }
    }
}