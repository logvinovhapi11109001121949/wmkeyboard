package com.wasimaster.wmkeyboard.core.fairy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The word-driven fairy-tale veil round-trips and fails cleanly (#light). */
class FairyTaleTest {

    private val word = "борщ-со-сметаной"
    private val message = "Встреча завтра в 18:00 у фонтана, возьми документы и ключи. Саша."

    @Test
    fun `round trip keeps the message`() {
        val tale = FairyTale.encrypt(message, word)
        assertTrue(FairyTale.isFairy(tale))
        assertEquals(message, FairyTale.decrypt(tale, word))
    }

    @Test
    fun `a wrong word decodes to nothing`() {
        assertNull(FairyTale.decrypt(FairyTale.encrypt(message, word), "не-то-слово"))
        assertNull(FairyTale.decrypt(FairyTale.encrypt(message, word), ""))
    }

    @Test
    fun `plain text is not mistaken for a fairy tale`() {
        assertFalse(FairyTale.isFairy("обычный текст"))
        assertFalse(FairyTale.isFairy(""))
    }

    @Test
    fun `the tale hides the message`() {
        val tale = FairyTale.encrypt(message, word)
        assertFalse(tale.contains("фонтана"))
        assertFalse(tale.contains("документы"))
    }

    @Test
    fun `the same message never encrypts to the same tale`() {
        val first = FairyTale.encrypt(message, word)
        val second = FairyTale.encrypt(message, word)
        assertNotEquals(first, second)
        assertEquals(message, FairyTale.decrypt(first, word))
        assertEquals(message, FairyTale.decrypt(second, word))
    }

    @Test
    fun `a damaged tale decodes to nothing rather than garbage`() {
        val tale = FairyTale.encrypt(message, word)
        val broken = tale.replace("ухват", "захват")
        assertNull(FairyTale.decrypt(broken, word))
    }

    @Test
    fun `unicode survives the round trip`() {
        val text = "Тест: emoji 🐉 и английский test"
        assertEquals(text, FairyTale.decrypt(FairyTale.encrypt(text, word), word))
    }

    @Test
    fun `a long message survives the round trip`() {
        val text = "абв".repeat(500)
        assertEquals(text, FairyTale.decrypt(FairyTale.encrypt(text, word), word))
    }
}
