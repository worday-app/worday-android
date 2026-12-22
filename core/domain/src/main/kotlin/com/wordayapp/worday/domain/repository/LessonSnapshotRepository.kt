package com.wordayapp.worday.domain.repository

import com.wordayapp.worday.domain.lesson.LessonSnapshot
import kotlinx.coroutines.flow.Flow

/**
 * Yarıda kalan günün dersi (US-19). Tek kayıt tutulur: yeni kayıt eskisinin yerine geçer.
 * Pratik dersler kaydedilmez.
 */
interface LessonSnapshotRepository {
    /** Kayıtlı ders; yoksa null. Gün kontrolü çağıranındır ([LessonSnapshot.day]). */
    fun observe(): Flow<LessonSnapshot?>

    suspend fun get(): LessonSnapshot?

    suspend fun save(snapshot: LessonSnapshot)

    /** Ders geçilince (aynı transaction içinde) veya gün değişince. */
    suspend fun clear()
}
