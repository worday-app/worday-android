package com.wordayapp.worday.domain.lesson

import com.wordayapp.worday.domain.lesson.TextRules.TypedResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@DisplayName("Ders metin kuralları")
class TextRulesTest {

    @Nested
    @DisplayName("Cümlede boşluk (Cümlede kullan aşaması)")
    inner class Gap {
        @Test
        fun `kelime aynen geciyorsa onun yeri bosaltilir`() {
            val gap = TextRules.findGap("He spoke frankly about the ordeal.", "frankly")!!
            assertEquals("He spoke ", gap.before)
            assertEquals("frankly", gap.answer)
            assertEquals(" about the ordeal.", gap.after)
        }

        @Test
        fun `buyuk harfle baslayan cumle basi da bulunur`() {
            assertEquals("Archive", TextRules.findGap("Archive files are old.", "archive")!!.answer)
        }

        @Test
        fun `cekimli hal bulunur`() {
            assertEquals("computed", TextRules.findGap("The losses were computed at £5 million.", "compute")!!.answer)
            assertEquals("studies", TextRules.findGap("She studies every night.", "study")!!.answer)
        }

        @Test
        fun `kisa kelimenin cogulu bulunur`() {
            assertEquals("eggs", TextRules.findGap("The fish lay thousands of eggs at one time.", "egg")!!.answer)
            assertEquals("boxes", TextRules.findGap("Put the boxes here.", "box")!!.answer)
        }

        @Test
        fun `cok kelimeli girdi bulunur`() {
            val gap = TextRules.findGap("Are you getting along all right in your new job?", "all right")!!
            assertEquals("all right", gap.answer)
            assertEquals(" in your new job?", gap.after)
        }

        @Test
        fun `duzensiz cekim bulunamazsa null (tanim sorusuna dusulur)`() {
            assertNull(TextRules.findGap("She fell off a ladder and broke her arm.", "break"))
        }

        @Test
        fun `kisa kelimede sadece birebir eslesme - baska kelimenin parcasi olmaz`() {
            assertNull(TextRules.findGap("Bread is on the table.", "bed"))
            assertNull(TextRules.findGap("The cathedral is old.", "cat"))
        }

        @Test
        fun `ilk cumlede yoksa ikinci cumleye bakilir`() {
            val gap = TextRules.findGap(listOf("Nothing here.", "I love apples."), "apple")!!
            assertEquals("apples", gap.answer)
        }
    }

    @Nested
    @DisplayName("Yazma aşaması tanımı ve ipucu")
    inner class Definition {
        @Test
        fun `tanimda kelimenin kendisi gizlenir`() {
            val text = TextRules.definitionForTyping(
                "A place for storing material. An archive usually contains documents.", "archive",
            )
            assertFalse(text.contains("archive", ignoreCase = true))
        }

        @Test
        fun `tanimdaki cekimli hal de gizlenir`() {
            val text = TextRules.definitionForTyping("To reckon; computing or computed values.", "compute")
            assertFalse(text.contains("comput", ignoreCase = true), text)
        }

        @Test
        fun `uzun tanim ilk cumleye kisaltilir`() {
            val text = TextRules.definitionForTyping("First sentence here. Second sentence is long.", "zebra")
            assertEquals("First sentence here.", text)
        }

        @Test
        fun `cok uzun tek cumle 140 karakterde kelime sinirindan kesilir`() {
            val long = (1..60).joinToString(" ") { "word$it" }
            val text = TextRules.definitionForTyping(long, "zebra")
            assertTrue(text.length <= 141)
            assertTrue(text.endsWith("…"))
        }

        @Test
        fun `ipucu ilk harf ve harf sayisi`() {
            assertEquals("a _ _ _ _ _ _", TextRules.hint("archive"))
            assertEquals("i _ _   c _ _ _ _", TextRules.hint("ice cream"))
        }
    }

    @Nested
    @DisplayName("Yazılan cevabın kontrolü")
    inner class Typed {
        @Test
        fun `birebir dogru - buyuk kucuk harf ve bosluk onemsiz`() {
            assertEquals(TypedResult.CORRECT, TextRules.checkTyped("archive", "  Archive "))
        }

        @Test
        fun `5 ve uzeri harfte 1 harf hatasi neredeyse dogru`() {
            assertEquals(TypedResult.ALMOST, TextRules.checkTyped("archive", "archiv"))   // eksik
            assertEquals(TypedResult.ALMOST, TextRules.checkTyped("archive", "archivee")) // fazla
            assertEquals(TypedResult.ALMOST, TextRules.checkTyped("archive", "arshive"))  // farklı
        }

        @Test
        fun `iki harf hatasi yanlis`() {
            assertEquals(TypedResult.WRONG, TextRules.checkTyped("archive", "arshiv"))
        }

        @Test
        fun `4 harfli kelimede tolerans yok`() {
            assertEquals(TypedResult.WRONG, TextRules.checkTyped("book", "bok"))
            assertEquals(TypedResult.CORRECT, TextRules.checkTyped("book", "BOOK"))
        }

        @Test
        fun `bos cevap yanlis`() {
            assertEquals(TypedResult.WRONG, TextRules.checkTyped("archive", "   "))
        }
    }

    @Test
    fun `buyuk harfle baslayan turkce karsilik kucultulur, kisaltmaya dokunulmaz`() {
        assertEquals("sunmak", TextRules.displayTurkish("Sunmak"))
        assertEquals("ışık", TextRules.displayTurkish("Işık"))
        assertEquals("TV", TextRules.displayTurkish("TV"))
    }
}
