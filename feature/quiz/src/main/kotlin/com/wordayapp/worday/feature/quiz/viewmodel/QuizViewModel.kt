package com.wordayapp.worday.feature.quiz.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.rules.QuizRules
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.isToday
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.usecase.CompleteQuizUseCase
import com.wordayapp.worday.domain.usecase.GetTodayWordsUseCase
import com.wordayapp.worday.domain.usecase.GetUserProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Random
import javax.inject.Inject

data class QuizState(
    val words: List<Word> = emptyList(),
    val currentIndex: Int = 0,
    val answers: Map<Int, Boolean> = emptyMap(), // wordId → doğru mu
    val isLoading: Boolean = true,
    val isFinishing: Boolean = false,
    val isFinished: Boolean = false,
    val isPassed: Boolean = false,
    val selectedChoiceIndex: Int? = null,
    val correctChoiceIndex: Int = 0,
    val choices: List<String> = emptyList(),
    /** Günün quizi zaten geçildi: bu tur pratik — SM-2'ye, seriye ve istatistiklere yazılmaz. */
    val isPractice: Boolean = false,
    val loadError: Boolean = false,
) {
    val currentWord: Word? get() = words.getOrNull(currentIndex)
    val totalWords: Int get() = words.size
    val correctCount: Int get() = answers.count { it.value }
    val wrongCount: Int get() = answers.count { !it.value }
    val progress: Float get() = if (totalWords == 0) 0f else currentIndex.toFloat() / totalWords.toFloat()
    val isEmpty: Boolean get() = !isLoading && words.isEmpty()
}

@HiltViewModel
class QuizViewModel @Inject constructor(
    private val getTodayWords: GetTodayWordsUseCase,
    private val getUserProgress: GetUserProgressUseCase,
    private val completeQuiz: CompleteQuizUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(QuizState())
    val state = _state.asStateFlow()

    /** Gün bazlı tohum: aynı gün (ve "Tekrar dene"de) soru ve şık sırası aynı kalır. */
    private val daySeed: Long = timeProvider.today().toEpochDay()
    private var advanceJob: Job? = null

    init { loadWords() }

    private fun loadWords() {
        viewModelScope.launch {
            runCatching {
                val progress = getUserProgress().first()
                val practice = timeProvider.isToday(progress.lastQuizCompletedDate)
                val words = getTodayWords(progress).shuffled(Random(daySeed))
                _state.update { it.copy(words = words, isLoading = false, isPractice = practice) }
                if (words.isNotEmpty()) prepareQuestion(0)
            }.onFailure {
                _state.update { it.copy(isLoading = false, loadError = true) }
            }
        }
    }

    private fun prepareQuestion(index: Int) {
        val words = _state.value.words
        val current = words.getOrNull(index) ?: return
        // Çeldiriciler doğru cevapla ve birbirleriyle aynı metni taşıyamaz (aksi halde iki "doğru" şık oluşur).
        val distractors = words.asSequence()
            .map { it.turkish }
            .filter { !it.equals(current.turkish, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .toList()
            .shuffled(Random(daySeed * 31 + current.id))
            .take(CHOICE_COUNT - 1)
        val choices = (distractors + current.turkish).shuffled(Random(daySeed * 17 + current.id))
        _state.update {
            it.copy(
                currentIndex = index,
                choices = choices,
                correctChoiceIndex = choices.indexOf(current.turkish),
                selectedChoiceIndex = null,
            )
        }
    }

    fun onChoiceSelected(choiceIndex: Int) {
        val s = _state.value
        val word = s.currentWord ?: return
        if (s.selectedChoiceIndex != null || s.isFinishing || s.isFinished) return

        val isCorrect = choiceIndex == s.correctChoiceIndex
        _state.update {
            it.copy(selectedChoiceIndex = choiceIndex, answers = it.answers + (word.id to isCorrect))
        }

        advanceJob?.cancel()
        advanceJob = viewModelScope.launch {
            delay(ANSWER_FEEDBACK_MS)
            goNext()
        }
    }

    private fun goNext() {
        val s = _state.value
        val nextIndex = s.currentIndex + 1
        if (nextIndex >= s.totalWords) finishQuiz() else prepareQuestion(nextIndex)
    }

    private fun finishQuiz() {
        val s = _state.value
        if (s.isFinishing || s.isFinished) return
        _state.update { it.copy(isFinishing = true) }

        if (s.isPractice) {
            // Pratik: hiçbir şey kaydedilmez, sadece sonuç gösterilir.
            _state.update {
                it.copy(isFinishing = false, isFinished = true, isPassed = QuizRules.isPassed(s.correctCount, s.totalWords))
            }
            return
        }

        viewModelScope.launch {
            val answers = s.words.mapNotNull { w -> s.answers[w.id]?.let { w to it } }
            val result = runCatching { completeQuiz(answers) }.getOrNull()
            _state.update {
                it.copy(
                    isFinishing = false,
                    isFinished = true,
                    isPassed = result?.passed ?: false,
                )
            }
        }
    }

    private companion object {
        const val CHOICE_COUNT = 4
        const val ANSWER_FEEDBACK_MS = 900L
    }
}
