package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.model.Word
import com.wordayapp.worday.domain.model.WordLevel
import com.wordayapp.worday.domain.model.WordType

/** Ders testleri için kelime. Varsayılan cümle kelimeyi içerir, tanım içermez. */
fun lessonWord(
    id: Int,
    english: String = "word$id",
    turkish: String = "kelime$id",
    type: WordType = WordType.NOUN,
    definition: String = "Definition number $id.",
    sentence1: String = "This sentence uses $english here.",
    sentence2: String = "",
) = Word(
    id = id, english = english, turkish = turkish, definition = definition, level = WordLevel.A1,
    type = type, ipa = "", exampleSentence1 = sentence1, exampleSentence2 = sentence2,
)
