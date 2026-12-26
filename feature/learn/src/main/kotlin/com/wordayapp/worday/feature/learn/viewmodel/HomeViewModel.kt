package com.wordayapp.worday.feature.learn.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.lesson.LessonSnapshot
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.model.UserProgress
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.LessonSnapshotRepository
import com.wordayapp.worday.domain.repository.UserProgressRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.isToday
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.usecase.GetTodayWordsUseCase
import com.wordayapp.worday.domain.usecase.GetUpcomingWordsUseCase
import com.wordayapp.worday.domain.usecase.GetUserProgressUseCase
import com.wordayapp.worday.domain.usecase.GetWordsDueForReviewUseCase
import com.wordayapp.worday.domain.usecase.SaveWordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeState(
    val progressState: UiState<UserProgress> = UiState.Loading,
    val todayWords: List<Word> = emptyList(),
    val tomorrowWords: List<Word> = emptyList(),
    /** Tekrar kartında gösterilen ilk birkaç kelime. */
    val reviewWords: List<Word> = emptyList(),
    /** Tekrar zamanı gelmiş toplam kelime sayısı (US-07). */
    val reviewCount: Int = 0,
    val currentCardIndex: Int = 0,
    val isWordsLoading: Boolean = true,
    val dailyGoal: Int = 10,
    val todayQuizCompleted: Boolean = false,
    /** Bugünün yarıda kalan dersi (US-19); yoksa null. */
    val savedLesson: LessonSnapshot? = null,
) {
    /** "Derse devam et" gösterilsin mi: gün tamamlanmadıysa ve bugünün kaydı varsa. */
    val resumableLesson: LessonSnapshot?
        get() = savedLesson.takeIf { !todayQuizCompleted }

    val allWordsSeen: Boolean
        get() = todayWords.isNotEmpty() && currentCardIndex >= todayWords.size

    val todayStudied: Int
        get() = if (todayQuizCompleted) dailyGoal else currentCardIndex.coerceAtMost(todayWords.size)

    val currentWord: Word?
        get() = todayWords.getOrNull(currentCardIndex)

    /** Seviyede çalışılmamış kelime kalmadı. */
    val isLevelExhausted: Boolean
        get() = !isWordsLoading && !todayQuizCompleted && todayWords.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getUserProgress: GetUserProgressUseCase,
    private val getTodayWords: GetTodayWordsUseCase,
    private val getUpcomingWords: GetUpcomingWordsUseCase,
    private val getWordsDueForReview: GetWordsDueForReviewUseCase,
    private val saveWord: SaveWordUseCase,
    private val userProgressRepository: UserProgressRepository,
    private val lessonSnapshots: LessonSnapshotRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    init {
        observeProgress()
        loadWords()
    }

    private fun observeProgress() {
        viewModelScope.launch {
            getUserProgress()
                .catch { _state.update { it.copy(progressState = UiState.Error("Yüklenemedi")) } }
                .collect { progress ->
                    _state.update {
                        it.copy(
                            progressState = UiState.Success(progress),
                            todayQuizCompleted = timeProvider.isToday(progress.lastQuizCompletedDate),
                        )
                    }
                }
        }
        viewModelScope.launch {
            lessonSnapshots.observe()
                .map { saved -> saved?.takeIf { it.day == timeProvider.today().toEpochDay() } }
                .distinctUntilChanged()
                .catch { emit(null) }
                .collect { saved -> _state.update { it.copy(savedLesson = saved) } }
        }
        viewModelScope.launch {
            getWordsDueForReview()
                // Tekrar oturumuyla aynı sayım: aynı İngilizce kelimenin farklı kayıtları bir kelime sayılır
                .map { all -> all.distinctBy { TextRules.key(it.english) } }
                .map { words -> words.take(MAX_REVIEW_PREVIEW) to words.size }
                .distinctUntilChanged()
                .catch { emit(emptyList<Word>() to 0) }
                .collect { (preview, count) -> _state.update { it.copy(reviewWords = preview, reviewCount = count) } }
        }
    }

    private fun loadWords() {
        viewModelScope.launch {
            runCatching { userProgressRepository.refreshStreak() }

            var progress = getUserProgress().first()
            if (!timeProvider.isToday(progress.lastDayStartDate)) {
                userProgressRepository.startNewDay()
                progress = getUserProgress().first()
            }

            val goal = progress.dailyGoal
            val completed = timeProvider.isToday(progress.lastQuizCompletedDate)

            // Günün listesi saklı: quiz bittikten sonra da aynı kelimeler gelir (tekrar çalışma için).
            val todayWords = getTodayWords(progress)
            val tomorrowWords = getUpcomingWords(progress)

            _state.update {
                it.copy(
                    todayWords = todayWords,
                    tomorrowWords = tomorrowWords,
                    isWordsLoading = false,
                    dailyGoal = goal,
                    todayQuizCompleted = completed,
                    currentCardIndex = progress.todaySeenCount.coerceIn(0, todayWords.size),
                )
            }
        }
    }

    fun onCardSwiped() {
        val s = _state.value
        if (s.currentCardIndex >= s.todayWords.size) return
        val newIndex = s.currentCardIndex + 1
        _state.update { it.copy(currentCardIndex = newIndex) }
        viewModelScope.launch { userProgressRepository.updateTodaySeenCount(newIndex) }
    }

    fun onToggleSave(word: Word) {
        val target = !word.isSaved
        _state.update { s ->
            s.copy(todayWords = s.todayWords.map { if (it.id == word.id) it.copy(isSaved = target) else it })
        }
        viewModelScope.launch { saveWord(word.id, target) }
    }

    private companion object {
        const val MAX_REVIEW_PREVIEW = 3
    }
}
