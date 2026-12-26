package com.wordayapp.worday.feature.quiz.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordayapp.worday.common.ui.UiState
import com.wordayapp.worday.domain.lesson.ChoiceExercise
import com.wordayapp.worday.domain.lesson.ChoicePrompt
import com.wordayapp.worday.domain.lesson.LessonResult
import com.wordayapp.worday.domain.lesson.LessonBuilder
import com.wordayapp.worday.domain.lesson.LessonSession
import com.wordayapp.worday.domain.lesson.LessonStage
import com.wordayapp.worday.domain.lesson.MatchBoard
import com.wordayapp.worday.domain.lesson.MatchExercise
import com.wordayapp.worday.domain.lesson.ReviewRules
import com.wordayapp.worday.domain.lesson.TextRules
import com.wordayapp.worday.domain.lesson.TextRules.TypedResult
import com.wordayapp.worday.domain.lesson.TypeExercise
import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.repository.LessonSnapshotRepository
import com.wordayapp.worday.domain.time.TimeProvider
import com.wordayapp.worday.domain.time.isToday
import com.wordayapp.worday.domain.time.today
import com.wordayapp.worday.domain.usecase.CompleteLessonUseCase
import com.wordayapp.worday.domain.usecase.CompleteReviewUseCase
import com.wordayapp.worday.domain.usecase.GetUserProgressUseCase
import com.wordayapp.worday.domain.usecase.PrepareLessonUseCase
import com.wordayapp.worday.domain.usecase.PrepareReviewUseCase
import com.wordayapp.worday.domain.usecase.SaveWordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ekranın açıldığı amaç. Navigasyon argümanı [LessonViewModel.MODE_ARG] ile gelir. */
enum class LessonMode {
    /** Günün 5 aşamalı dersi (geçilmişse pratik). */
    DAILY,

    /** Tekrar zamanı gelmiş kelimeler (US-07): Hatırla + Yaz, geçme sınırı yok, seriyi etkilemez. */
    REVIEW,
}

enum class LessonPhase {
    /** Pratik: önce tüm ders mi, tek aşama mı seçilir. */
    CHOOSING,
    PLAYING,
    SAVING,
    RESULT,
}

/** Oynanan dersin ekran durumu. Akışın kendisi [session]'da (saf domain); burada yalnızca anlık geri bildirim var. */
data class LessonContent(
    val session: LessonSession,
    /** Günün dersi zaten geçildi: hiçbir şey kaydedilmez (seri, istatistik, SM-2). */
    val isPractice: Boolean,
    val mode: LessonMode = LessonMode.DAILY,
    val phase: LessonPhase = LessonPhase.PLAYING,
    /** Seçmeli soruda dokunulan şık; null ise henüz cevaplanmadı. */
    val selectedIndex: Int? = null,
    /** Yazma aşaması: yazılan metin ve kontrol sonucu (null: henüz kontrol edilmedi). */
    val typed: String = "",
    val typedResult: TypedResult? = null,
    /** Eşleştirme turu ve kısa süre kırmızı gösterilen yanlış çift (sol, sağ). */
    val match: MatchBoard? = null,
    val mismatch: Pair<Int, Int>? = null,
    val result: LessonResult? = null,
    /** Sonuç kaydedilemedi (veritabanı hatası). */
    val saveFailed: Boolean = false,
    val savedWordIds: Set<Int> = emptySet(),
) {
    val isReviewSession: Boolean get() = mode == LessonMode.REVIEW

    /** Tekrar sonunda: en az bir yanlışı olan, yarın yeniden sorulacak kelime sayısı. */
    val reviewAgainCount: Int get() = result?.wrongCountByWord.orEmpty().count { it.value > 0 }

    /** Sonuç ekranındaki "en çok zorlandığın kelimeler" (US-22): en az bir yanlış, en çok yanlıştan aza. */
    val hardestWords: List<Pair<Word, Int>>
        get() = result?.wrongCountByWord.orEmpty()
            .filterValues { it > 0 }
            .entries.sortedByDescending { it.value }
            .mapNotNull { (id, count) -> session.words.firstOrNull { it.id == id }?.let { it to count } }
            .take(HARDEST_WORDS_LIMIT)

    private companion object { const val HARDEST_WORDS_LIMIT = 5 }
}

data class LessonUiState(
    val content: UiState<LessonContent> = UiState.Loading,
    /** Bugün için kelime yok (seviye bitti) ya da tekrar zamanı gelmiş kelime yok. */
    val isEmpty: Boolean = false,
    val mode: LessonMode = LessonMode.DAILY,
)

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getUserProgress: GetUserProgressUseCase,
    private val prepareLesson: PrepareLessonUseCase,
    private val completeLesson: CompleteLessonUseCase,
    private val prepareReview: PrepareReviewUseCase,
    private val completeReview: CompleteReviewUseCase,
    private val saveWord: SaveWordUseCase,
    private val snapshots: LessonSnapshotRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val mode: LessonMode = savedStateHandle.get<String>(MODE_ARG)
        ?.let { arg -> LessonMode.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) } }
        ?: LessonMode.DAILY

    private val _state = MutableStateFlow(LessonUiState(mode = mode))
    val state = _state.asStateFlow()

    /** Dersin malzemesi; pratikte seçilen aşamayla yeni ders bundan kurulur. */
    private class Material(val words: List<Word>, val candidates: List<Word>, val builder: LessonBuilder)
    private var material: Material? = null
    private var lessonDay: Long = 0
    private var feedbackJob: Job? = null

    /**
     * Veritabanı yazımları sırayla çalışır: dersin son kaydı, "ders geçildi" kaydından (ve onun sildiği
     * yarıda kalma kaydından) önce yazılır; aksi hâlde geçilen ders ana sayfada "devam et" olarak kalabilirdi.
     */
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        viewModelScope.launch { for (write in writes) runCatching { write() } }
        if (mode == LessonMode.REVIEW) loadReview() else load()
    }

    /** Tekrar oturumu: kayıt (yarıda kalma) tutulmaz; en fazla 40 adım sürer. */
    private fun loadReview() {
        viewModelScope.launch {
            runCatching {
                val prepared = prepareReview()
                if (prepared.words.isEmpty()) {
                    _state.update { it.copy(content = UiState.Idle, isEmpty = true) }
                    return@launch
                }
                val session = LessonSession.start(prepared.words, prepared.candidates, prepared.builder, ReviewRules.STAGES)
                val savedIds = prepared.words.filter { it.isSaved }.map { it.id }.toSet()
                val content = LessonContent(session, isPractice = false, mode = LessonMode.REVIEW, savedWordIds = savedIds)
                _state.update { it.copy(content = UiState.Success(withExercise(content))) }
            }.onFailure { e ->
                _state.update { it.copy(content = UiState.Error(e.message.orEmpty())) }
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            runCatching {
                val progress = getUserProgress().first()
                val practice = timeProvider.isToday(progress.lastQuizCompletedDate)
                val prepared = prepareLesson(progress)
                if (prepared.words.isEmpty()) {
                    _state.update { it.copy(content = UiState.Idle, isEmpty = true) }
                    return@launch
                }
                material = Material(prepared.words, prepared.candidates, prepared.builder)
                lessonDay = timeProvider.today().toEpochDay()

                // Yarıda kalan ders (US-19): yalnızca bugünün dersi ve pratik değilse. Kullanılamayan kayıt silinir.
                val saved = runCatching { snapshots.get() }.getOrNull()
                val restored = saved
                    ?.takeIf { !practice && it.day == lessonDay }
                    ?.let { LessonSession.restore(it, prepared.words, prepared.candidates, prepared.builder) }
                if (saved != null && restored == null) writes.trySend { snapshots.clear() }

                val session = restored ?: LessonSession.start(prepared.words, prepared.candidates, prepared.builder)
                val savedIds = prepared.words.filter { it.isSaved }.map { it.id }.toSet()
                val phase = if (practice) LessonPhase.CHOOSING else LessonPhase.PLAYING
                _state.update {
                    it.copy(content = UiState.Success(withExercise(LessonContent(session, practice, phase = phase, savedWordIds = savedIds))))
                }
                // Sonuç ekranında kapatılmış ders: kalındıysa sonuç gösterilir, geçildiyse kaydetme yeniden denenir.
                if (restored?.isFinished == true) finish()
            }.onFailure { e ->
                _state.update { it.copy(content = UiState.Error(e.message.orEmpty())) }
            }
        }
    }

    private val content: LessonContent? get() = (_state.value.content as? UiState.Success)?.data

    /** İçeriği günceller; günün dersinin akışı değiştiyse kaydeder (her cevap ve geçişten sonra). */
    private fun updateContent(block: (LessonContent) -> LessonContent) {
        val before = content ?: return
        _state.update { s -> (s.content as? UiState.Success)?.let { s.copy(content = UiState.Success(block(it.data))) } ?: s }
        val after = content ?: return
        if (!after.isPractice && !after.isReviewSession && after.session !== before.session) {
            val snapshot = after.session.snapshot(lessonDay)
            writes.trySend { snapshots.save(snapshot) }
        }
    }

    // --- Seçmeli (Tanı, Hatırla, Cümlede kullan) ---

    fun onChoiceSelected(index: Int) {
        val c = content ?: return
        val exercise = c.session.current as? ChoiceExercise ?: return
        if (c.selectedIndex != null || c.phase != LessonPhase.PLAYING) return
        updateContent {
            it.copy(selectedIndex = index, session = it.session.answer(exercise.word.id, index == exercise.correctIndex))
        }
        // Cümle sorusunda tamamlanmış cümle okunabilsin diye biraz daha uzun beklenir.
        val wait = if (exercise.prompt is ChoicePrompt.Sentence) SENTENCE_FEEDBACK_MS else CHOICE_FEEDBACK_MS
        advanceAfter(wait)
    }

    // --- Yaz ---

    fun onTypedChange(text: String) {
        if (content?.typedResult == null) updateContent { it.copy(typed = text) }
    }

    fun onCheckTyped() {
        val c = content ?: return
        val exercise = c.session.current as? TypeExercise ?: return
        if (c.typedResult != null || c.typed.isBlank()) return
        val result = TextRules.checkTyped(exercise.word.english, c.typed)
        updateContent {
            it.copy(typedResult = result, session = it.session.answer(exercise.word.id, result != TypedResult.WRONG))
        }
    }

    /** "Bilmiyorum": yanlış sayılır, cevap gösterilir. */
    fun onDontKnow() {
        val c = content ?: return
        val exercise = c.session.current as? TypeExercise ?: return
        if (c.typedResult != null) return
        updateContent { it.copy(typedResult = TypedResult.WRONG, session = it.session.answer(exercise.word.id, false)) }
    }

    /** Yazma geri bildiriminden sonra "Devam". */
    fun onContinue() {
        if (content?.typedResult != null) advance()
    }

    // --- Eşleştir ---

    /** Yeni bir dokunuş, yanlış çiftin kırmızı gösterimini hemen bitirir (kullanıcı beklemek zorunda kalmaz). */
    fun onMatchLeft(wordId: Int) {
        if (content?.match == null) return
        feedbackJob?.cancel()
        updateContent { it.copy(match = it.match?.selectLeft(wordId), mismatch = null) }
    }

    fun onMatchRight(wordId: Int) {
        val c = content ?: return
        val board = c.match ?: return
        if (c.mismatch != null) {
            feedbackJob?.cancel()
            updateContent { it.copy(mismatch = null) }
        }
        val (next, outcome) = board.selectRight(wordId)
        when (outcome) {
            is MatchBoard.Outcome.Matched -> {
                updateContent { it.copy(match = next, session = it.session.answer(outcome.wordId, outcome.correct)) }
                if (next.isComplete) advanceAfter(MATCH_DONE_MS)
            }
            is MatchBoard.Outcome.Mismatch -> {
                updateContent { it.copy(match = next, mismatch = outcome.leftId to outcome.rightId) }
                feedbackJob?.cancel()
                feedbackJob = viewModelScope.launch {
                    delay(MISMATCH_MS)
                    updateContent { it.copy(mismatch = null) }
                }
            }
            MatchBoard.Outcome.None -> Unit
        }
    }

    // --- Sonuç ---

    /** Kalınca: yalnızca %60 altı aşamalar yeniden. */
    fun onRetryWeakStages() {
        val c = content ?: return
        if (c.phase != LessonPhase.RESULT || c.isPractice || c.isReviewSession || c.result?.passed != false) return
        updateContent { withExercise(it.copy(session = it.session.retryWeakStages(), phase = LessonPhase.PLAYING, result = null)) }
    }

    /** Pratik: [stage] null ise tüm ders, değilse yalnızca o aşama. */
    fun onPracticeStageSelected(stage: LessonStage?) {
        val m = material ?: return
        if (content?.phase != LessonPhase.CHOOSING) return
        val stages = stage?.let { listOf(it) } ?: LessonStage.entries
        val session = LessonSession.start(m.words, m.candidates, m.builder, stages)
        updateContent { withExercise(it.copy(session = session, phase = LessonPhase.PLAYING, result = null)) }
    }

    /** Pratik bittikten sonra seçim ekranına döner. */
    fun onRestartPractice() {
        if (content?.isPractice != true) return
        updateContent { it.copy(phase = LessonPhase.CHOOSING, result = null) }
    }

    fun onToggleSaved(wordId: Int) {
        val c = content ?: return
        val save = wordId !in c.savedWordIds
        viewModelScope.launch {
            runCatching { saveWord(wordId, save) }.onSuccess {
                updateContent { it.copy(savedWordIds = if (save) it.savedWordIds + wordId else it.savedWordIds - wordId) }
            }
        }
    }

    // --- Akış ---

    private fun advanceAfter(ms: Long) {
        feedbackJob?.cancel()
        feedbackJob = viewModelScope.launch {
            delay(ms)
            advance()
        }
    }

    private fun advance() {
        val c = content ?: return
        val next = c.session.next()
        updateContent { withExercise(it.copy(session = next)) }
        if (next.isFinished) finish()
    }

    /** Yeni alıştırma için anlık durumu sıfırlar. */
    private fun withExercise(c: LessonContent): LessonContent = c.copy(
        selectedIndex = null,
        typed = "",
        typedResult = null,
        // Yarıda kalan dersten dönülünce turda önceden eşleştirilmiş kelimeler eşleşmiş görünür.
        match = (c.session.current as? MatchExercise)?.let { exercise ->
            MatchBoard(exercise, matchedIds = exercise.words.map { it.id }.filter { it in c.session.pending }.toSet())
        },
        mismatch = null,
    )

    /**
     * Ders bitti. Kayıt yalnızca geçince yapılır (tasarım §5: kalınca hiçbir şey kaydedilmez);
     * böylece zayıf aşama tekrarından sonra istatistiklere aynı ders iki kez yazılmaz. Pratik hiç kaydedilmez.
     */
    private fun finish() {
        val c = content ?: return
        val result = c.session.result
        if (c.isReviewSession) {
            save(result) { completeReview(c.session.words, c.session.answers) }
            return
        }
        if (c.isPractice || !result.passed) {
            updateContent { it.copy(phase = LessonPhase.RESULT, result = result) }
            return
        }
        save(result) { completeLesson(c.session.words, c.session.answers) }
    }

    /** Sonucu yazar ([writes] sırasıyla), sonra sonuç ekranını gösterir. Yazılamazsa [fallback] gösterilir. */
    private fun save(fallback: LessonResult, write: suspend () -> LessonResult) {
        updateContent { it.copy(phase = LessonPhase.SAVING) }
        viewModelScope.launch {
            val done = CompletableDeferred<Result<LessonResult>>()
            writes.send { done.complete(runCatching { write() }) }
            val saved = done.await()
            updateContent {
                it.copy(phase = LessonPhase.RESULT, result = saved.getOrDefault(fallback), saveFailed = saved.isFailure)
            }
        }
    }

    companion object {
        /** Navigasyon argümanı: [LessonMode] adı ("review"); yoksa günlük ders. */
        const val MODE_ARG = "mode"

        private const val CHOICE_FEEDBACK_MS = 900L
        private const val SENTENCE_FEEDBACK_MS = 1_600L
        private const val MATCH_DONE_MS = 500L
        private const val MISMATCH_MS = 600L
    }
}
