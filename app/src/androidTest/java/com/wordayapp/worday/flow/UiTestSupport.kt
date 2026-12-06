package com.wordayapp.worday.flow

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import com.wordayapp.worday.data.local.database.entity.WordEntity

/** Test kelimeleri: İngilizce ve Türkçe metinler birbirinin alt dizisi olmayacak şekilde benzersiz. */
fun uiTestWords(count: Int = 14) = (1..count).map { i ->
    val n = i.toString().padStart(2, '0')
    WordEntity(
        id = i,
        english = "englishword$n",
        turkish = "turkcekelime$n",
        definition = "definition $n",
        ipa = "",
        exampleSentence1 = "",
        exampleSentence2 = "",
        level = "A1",
        type = "NOUN",
    )
}

fun ComposeTestRule.exists(text: String, substring: Boolean = false): Boolean =
    onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

fun ComposeTestRule.waitForText(text: String, substring: Boolean = false, timeoutMs: Long = 10_000) =
    waitUntil(timeoutMs) { exists(text, substring) }
