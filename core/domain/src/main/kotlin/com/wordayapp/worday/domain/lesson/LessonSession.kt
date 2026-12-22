package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.Word

/**
 * Bir dersin akışı (değişmez durum makinesi). Ekran yalnızca [current] alıştırmayı gösterir,
 * cevabı [answer] ile, "sonraki"yi [next] ile bildirir.
 *
 * Akış (tasarım §2–§5):
 * - [stageOrder] sırasıyla aşamalar oynanır. Puanlı turun cevapları önce [pending]'de toplanır,
 *   tur bitince aşamanın sonucu olarak [answers]'a yazılır (zayıf aşama tekrarında eski sonuç değişir).
 * - Puanlı tur bitince o aşamada yanlış yapılan kelimeler aynı formatta bir kez daha sorulur
 *   ([isReview]); bu tur puanı değiştirmez.
 * - Son aşama bitince [isFinished]. Ders kalındıysa [retryWeakStages] yalnızca %60 altı aşamaları yeniden başlatır.
 * - Yarıda kalan ders [snapshot] ile kaydedilir, [restore] ile aynı yerden kurulur (US-19).
 */
data class LessonSession(
    val words: List<Word>,
    val candidates: List<Word>,
    val builder: LessonBuilder,
    val stageOrder: List<LessonStage> = LessonStage.entries,
    val stageIndex: Int = 0,
    val plan: StagePlan = builder.buildStage(stageOrder.first(), words, candidates),
    val exerciseIndex: Int = 0,
    val isReview: Boolean = false,
    /** 0: ilk deneme; her zayıf aşama tekrarında artar (şıklar ve sıra değişir). */
    val attempt: Int = 0,
    val pending: Map<Int, Boolean> = emptyMap(),
    val answers: LessonAnswers = LessonAnswers(),
    val isFinished: Boolean = false,
) {
    val stage: LessonStage get() = plan.stage
    val current: Exercise? get() = if (isFinished) null else plan.exercises.getOrNull(exerciseIndex)
    val result: LessonResult get() = LessonResult.from(answers)

    /** Üst çubuk için: bu turdaki sıra (1'den) ve turdaki adım sayısı. */
    val positionInStage: Int get() = exerciseIndex + 1
    val exercisesInStage: Int get() = plan.exercises.size

    /** Tüm dersin ilerlemesi (0–1): biten aşamalar + içinde bulunulan aşamanın bitmiş kısmı. Tekrar turu aşamanın sonu sayılır. */
    val progress: Float
        get() {
            if (isFinished) return 1f
            val inStage = if (isReview) 1f else exerciseIndex.toFloat() / plan.exercises.size.coerceAtLeast(1)
            return (stageIndex + inStage) / stageOrder.size
        }

    /** Kelimenin bu aşamadaki cevabını kaydeder. Puansız turda ve ikinci cevapta bir şey değişmez. */
    fun answer(wordId: Int, correct: Boolean): LessonSession {
        if (isReview || isFinished || wordId in pending) return this
        return copy(pending = pending + (wordId to correct))
    }

    /** Sıradaki alıştırmaya, gerekirse yanlışların tekrarına veya sonraki aşamaya geçer. */
    fun next(): LessonSession {
        if (isFinished) return this
        if (exerciseIndex + 1 < plan.exercises.size) return copy(exerciseIndex = exerciseIndex + 1)

        if (!isReview) {
            val committed = answers.replaceStage(stage, pending)
            val wrongIds = pending.filterValues { !it }.keys
            val wrongWords = words.filter { it.id in wrongIds }
            if (wrongWords.isNotEmpty()) {
                return copy(
                    answers = committed,
                    pending = emptyMap(),
                    plan = builder.buildStage(stage, wrongWords, candidates, round = REVIEW_ROUND_BASE + attempt),
                    exerciseIndex = 0,
                    isReview = true,
                )
            }
            return copy(answers = committed, pending = emptyMap()).startStage(stageIndex + 1)
        }
        return startStage(stageIndex + 1)
    }

    /** Ders kalındıysa yalnızca zayıf aşamalarla yeni bir tur; diğer aşamaların puanı korunur. */
    fun retryWeakStages(): LessonSession {
        val weak = result.weakStages
        if (!isFinished || weak.isEmpty()) return this
        val nextAttempt = attempt + 1
        return copy(
            stageOrder = weak,
            stageIndex = 0,
            attempt = nextAttempt,
            plan = builder.buildStage(weak.first(), words, candidates, round = nextAttempt),
            exerciseIndex = 0,
            isReview = false,
            pending = emptyMap(),
            isFinished = false,
        )
    }

    /** Kaydedilecek durum. Plan saklanmaz: [restore] onu aynı tohumla yeniden kurar. */
    fun snapshot(day: Long): LessonSnapshot = LessonSnapshot(
        day = day,
        wordIds = words.map { it.id },
        stageOrder = stageOrder,
        stageIndex = stageIndex,
        exerciseIndex = exerciseIndex,
        isReview = isReview,
        attempt = attempt,
        pending = pending,
        answers = answers,
        isFinished = isFinished,
    )

    private fun startStage(index: Int): LessonSession {
        if (index >= stageOrder.size) return copy(isFinished = true, isReview = false, exerciseIndex = 0)
        return copy(
            stageIndex = index,
            plan = builder.buildStage(stageOrder[index], words, candidates, round = attempt),
            exerciseIndex = 0,
            isReview = false,
        )
    }

    companion object {
        /** Tekrar turlarının tohumu ana turlarla çakışmasın. */
        private const val REVIEW_ROUND_BASE = 100

        /** [stages]: pratikte tek aşama seçilebilir; günün dersi her zaman 5 aşamadır. */
        fun start(
            words: List<Word>,
            candidates: List<Word>,
            builder: LessonBuilder,
            stages: List<LessonStage> = LessonStage.entries,
        ): LessonSession {
            require(words.isNotEmpty()) { "Ders için en az bir kelime gerekir" }
            require(stages.isNotEmpty()) { "Ders için en az bir aşama gerekir" }
            return LessonSession(words, candidates, builder, stageOrder = stages)
        }

        /**
         * Kayıttan dersi kurar. Kayıt bu kelimelere ait değilse veya tutarsızsa null döner (ders baştan başlar).
         *
         * Kelimeler kayıttaki sırayla dizilir: plan kelime sırasına bağlıdır, sıra değişirse sorular da değişirdi.
         * Kayıt bir cevap ile "sonraki" arasında alındıysa (ör. cevaptan hemen sonra uygulama kapandı), cevaplanmış
         * alıştırma tekrar gösterilmez, sıradakine geçilir.
         */
        fun restore(
            snapshot: LessonSnapshot,
            words: List<Word>,
            candidates: List<Word>,
            builder: LessonBuilder,
        ): LessonSession? {
            val byId = words.associateBy { it.id }
            if (snapshot.wordIds.isEmpty() || snapshot.wordIds.toSet() != byId.keys) return null
            val ordered = snapshot.wordIds.map { byId.getValue(it) }
            val stage = snapshot.stageOrder.getOrNull(snapshot.stageIndex) ?: return null

            val plan = if (snapshot.isReview) {
                val wrongIds = snapshot.answers.wrongWordIds(stage).toSet()
                val wrongWords = ordered.filter { it.id in wrongIds }
                if (wrongWords.isEmpty()) return null
                builder.buildStage(stage, wrongWords, candidates, round = REVIEW_ROUND_BASE + snapshot.attempt)
            } else {
                builder.buildStage(stage, ordered, candidates, round = snapshot.attempt)
            }
            val session = LessonSession(
                words = ordered,
                candidates = candidates,
                builder = builder,
                stageOrder = snapshot.stageOrder,
                stageIndex = snapshot.stageIndex,
                plan = plan,
                exerciseIndex = snapshot.exerciseIndex.coerceIn(0, plan.exercises.lastIndex.coerceAtLeast(0)),
                isReview = snapshot.isReview,
                attempt = snapshot.attempt,
                pending = snapshot.pending,
                answers = snapshot.answers,
                isFinished = snapshot.isFinished,
            )
            val current = session.current ?: return session
            val alreadyAnswered = !session.isReview && current.words.all { it.id in session.pending }
            return if (alreadyAnswered) session.next() else session
        }
    }
}
