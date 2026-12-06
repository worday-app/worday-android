package com.wordayapp.worday.domain.model

enum class WordLevel {
    A1, A2, B1, B2, C1, C2;

    companion object {
        /** Paketlenmiş içerikte kelimesi bulunan seviyeler (worday.db'de C2 kelimesi yok). */
        val WITH_CONTENT: List<WordLevel> = listOf(A1, A2, B1, B2, C1)
        val HIGHEST_WITH_CONTENT: WordLevel = C1
    }
}
