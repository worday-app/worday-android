package com.wordayapp.worday.feature.onboarding.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.placement.PlacementTest
import com.wordayapp.worday.domain.usecase.StartPlacementTestUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Uyarlanabilir seviye testi ekranının durumu. Testin kendisi [test]'te (saf domain, `PlacementTest`).
 * Seviye testlerinde yaygın olduğu gibi doğru/yanlış gösterilmez: seçim kısa süre vurgulanır, sonraki soruya geçilir.
 */
data class LevelTestContent(
    val test: PlacementTest,
    /** Dokunulan şık (vurgu için); null ise bekleniyor. "Bilmiyorum" için [DONT_KNOW]. */
    val selected: Int? = null,
) {
    companion object {
        const val DONT_KNOW = -1
    }
}

@HiltViewModel
class LevelTestViewModel @Inject constructor(
    private val startPlacementTest: StartPlacementTestUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<LevelTestContent>>(UiState.Loading)
    val state = _state.asStateFlow()

    private var advanceJob: Job? = null

    init { load() }

    private fun load() {
        viewModelScope.launch {
            _state.value = runCatching { UiState.Success(LevelTestContent(startPlacementTest())) }
                .getOrElse { UiState.Error(it.message.orEmpty()) }
        }
    }

    fun onRetry() {
        _state.value = UiState.Loading
        load()
    }

    /** Şık seçildi. */
    fun onAnswer(index: Int) = select(index)

    fun onDontKnow() = select(LevelTestContent.DONT_KNOW)

    private fun select(choice: Int) {
        val content = (_state.value as? UiState.Success)?.data ?: return
        if (content.selected != null || content.test.isFinished) return
        _state.value = UiState.Success(content.copy(selected = choice))
        advanceJob?.cancel()
        advanceJob = viewModelScope.launch {
            delay(SELECTION_MS)
            _state.update { s ->
                val c = (s as? UiState.Success)?.data ?: return@update s
                val answer = c.selected?.takeIf { it != LevelTestContent.DONT_KNOW }
                UiState.Success(LevelTestContent(c.test.answer(answer)))
            }
        }
    }

    private companion object {
        const val SELECTION_MS = 300L
    }
}
