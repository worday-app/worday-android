package com.wordayapp.worday.feature.onboarding.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LevelTestState(
    val words: List<Word> = emptyList(),
    val currentIndex: Int = 0,
    val correctCount: Int = 0,
    val isLoading: Boolean = true,
    val isFinished: Boolean = false,
    val detectedLevel: WordLevel = WordLevel.A1,
    val selectedAnswerIndex: Int? = null,
    val correctAnswerIndex: Int? = null,
    val choices: List<String> = emptyList(),
    val correctChoiceIndex: Int = 0,
    val levelScores: Map<WordLevel, Pair<Int, Int>> = emptyMap() // level → (correct, total)
) {
    val currentWord: Word? get() = words.getOrNull(currentIndex)
    val progress: Float get() = if (words.isEmpty()) 0f
        else currentIndex.toFloat() / words.size.toFloat()
    val currentLevel: WordLevel? get() = currentWord?.level
}

@HiltViewModel
class LevelTestViewModel @Inject constructor(
    private val wordRepository: WordRepository  // UseCase yerine direkt repo
) : ViewModel() {

    companion object {
        private const val QUESTIONS_PER_LEVEL = 3
        private const val PASS_THRESHOLD = 0.6f
        private val TEST_LEVELS = WordLevel.WITH_CONTENT
    }

    private val _state = MutableStateFlow(LevelTestState())
    val state = _state.asStateFlow()

    init { loadWords() }

    private fun loadWords() {
        viewModelScope.launch {
            val words = TEST_LEVELS.flatMap { level ->
                wordRepository.getLevelTestWords(level, QUESTIONS_PER_LEVEL)
            }
            if (words.isNotEmpty()) {
                _state.update { it.copy(words = words, isLoading = false) }
                prepareQuestion(words, 0)
            }
        }
    }

    fun onAnswerSelected(choiceIndex: Int) {
        val s = _state.value
        if (s.selectedAnswerIndex != null || s.currentWord == null) return

        val isCorrect = choiceIndex == s.correctChoiceIndex
        val level = s.currentWord!!.level
        val existing = s.levelScores[level] ?: (0 to 0)
        val newScores = s.levelScores + (level to (
                existing.first + (if (isCorrect) 1 else 0) to existing.second + 1
                ))

        _state.update {
            it.copy(
                selectedAnswerIndex = choiceIndex,
                levelScores = newScores
            )
        }
    }

    fun nextQuestion(onFinished: (WordLevel) -> Unit) {
        val s = _state.value
        val nextIndex = s.currentIndex + 1

        if (nextIndex >= s.words.size) {
            val detected = detectLevel(s.levelScores)
            _state.update { it.copy(isFinished = true, detectedLevel = detected) }
            onFinished(detected)
        } else {
            _state.update { it.copy(currentIndex = nextIndex, selectedAnswerIndex = null) }
            prepareQuestion(s.words, nextIndex)
        }
    }

    private fun detectLevel(scores: Map<WordLevel, Pair<Int, Int>>): WordLevel {
        // İlk takıldığı seviyeyi bul
        for (level in TEST_LEVELS) {
            val (correct, total) = scores[level] ?: (0 to QUESTIONS_PER_LEVEL)
            if (total == 0) return level
            val accuracy = correct.toFloat() / total.toFloat()
            if (accuracy < PASS_THRESHOLD) return level
        }
        // Hepsini geçti: içeriği olan en üst seviye (C2 içeriği yok → boş ana ekran oluşmasın)
        return WordLevel.HIGHEST_WITH_CONTENT
    }

    private fun prepareQuestion(words: List<Word>, index: Int) {
        val current = words[index]
        val wrong = words.filter { it.id != current.id }
            .shuffled().take(3).map { it.turkish }
        val all = (wrong + current.turkish).shuffled()
        _state.update {
            it.copy(
                choices = all,
                correctChoiceIndex = all.indexOf(current.turkish),
                selectedAnswerIndex = null
            )
        }
    }
}