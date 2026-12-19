package com.wordayapp.worday.feature.learn.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.isToday
import com.wordayapp.worday.domain.usecase.GetTodayWordsUseCase
import com.wordayapp.worday.domain.usecase.GetUserProgressUseCase
import com.wordayapp.worday.domain.usecase.SaveWordUseCase
import com.wordayapp.worday.ui.tts.TtsHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Günün kelimelerinin ayrıntılı görünümü (tanım, örnek, telaffuz, kaydetme).
 * Home'daki kart akışıyla aynı kelime setini ve aynı ilerleme sayacını (todaySeenCount) kullanır.
 * Günün quizi bittiyse [LearnState.isTodayCompleted] true olur ve ekran tekrar çalışma modunda açılır.
 */
data class LearnState(
    val wordsState: UiState<List<Word>> = UiState.Loading,
    val currentIndex: Int = 0,
    val seenCount: Int = 0,
    val isFinished: Boolean = false,
    val isTodayCompleted: Boolean = false,
) {
    private val words: List<Word> get() = (wordsState as? UiState.Success)?.data.orEmpty()

    val currentWord: Word? get() = words.getOrNull(currentIndex)
    val totalWords: Int get() = words.size
    val hasPrevious: Boolean get() = currentIndex > 0
    val progress: Float
        get() = if (totalWords == 0) 0f else (currentIndex + 1).toFloat() / totalWords.toFloat()
}

@HiltViewModel
class LearnViewModel @Inject constructor(
    private val getTodayWords: GetTodayWordsUseCase,
    private val getUserProgress: GetUserProgressUseCase,
    private val saveWord: SaveWordUseCase,
    private val userProgressRepository: UserProgressRepository,
    private val timeProvider: TimeProvider,
    private val ttsHelper: TtsHelper,
) : ViewModel() {

    private val _state = MutableStateFlow(LearnState())
    val state = _state.asStateFlow()

    init {
        loadWords()
    }

    private fun loadWords() {
        viewModelScope.launch {
            runCatching {
                val progress = getUserProgress().first()
                // Quiz bittiyse de bugünün kelimeleri gösterilir: tekrar çalışma (ilerlemeyi etkilemez).
                val completed = timeProvider.isToday(progress.lastQuizCompletedDate)
                val words = getTodayWords(progress)
                val seen = if (timeProvider.isToday(progress.lastDayStartDate)) progress.todaySeenCount else 0
                _state.update {
                    it.copy(wordsState = UiState.Success(words), seenCount = seen, isTodayCompleted = completed)
                }
            }.onFailure {
                _state.update { it.copy(wordsState = UiState.Error("Kelimeler yüklenemedi")) }
            }
        }
    }

    fun onNext() {
        val s = _state.value
        if (s.totalWords == 0) return
        val next = s.currentIndex + 1
        val newSeen = maxOf(s.seenCount, next.coerceAtMost(s.totalWords))
        _state.update {
            if (next >= s.totalWords) it.copy(isFinished = true, seenCount = newSeen)
            else it.copy(currentIndex = next, seenCount = newSeen)
        }
        if (newSeen != s.seenCount && !s.isTodayCompleted) {
            viewModelScope.launch { userProgressRepository.updateTodaySeenCount(newSeen) }
        }
    }

    fun onPrevious() {
        _state.update { if (it.currentIndex > 0) it.copy(currentIndex = it.currentIndex - 1) else it }
    }

    fun onToggleSave() {
        val word = _state.value.currentWord ?: return
        val target = !word.isSaved
        _state.update { s ->
            val words = (s.wordsState as? UiState.Success)?.data ?: return@update s
            s.copy(wordsState = UiState.Success(words.map { if (it.id == word.id) it.copy(isSaved = target) else it }))
        }
        viewModelScope.launch { saveWord(word.id, target) }
    }

    fun onSpeakWord() {
        val word = _state.value.currentWord ?: return
        ttsHelper.speak(word.english)
    }

    override fun onCleared() {
        super.onCleared()
        ttsHelper.stop()
    }
}
