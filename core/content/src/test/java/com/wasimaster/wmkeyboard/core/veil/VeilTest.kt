package com.wasimaster.wmkeyboard.core.veil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VeilTest {
    @Test
    fun `round trip keeps the text`() {
        val plain = "Встречаемся в 21:40 у фонтана, код 4471"
        val veiled = Veil.veil(plain, "морковка")
        assertTrue(veiled.startsWith(Veil.MARKER))
        assertEquals(plain, Veil.unveil(veiled, "морковка"))
    }

    @Test
    fun `wrong word fails, never garbage`() {
        val veiled = Veil.veil("тайна", "морковка")
        try {
            Veil.unveil(veiled, "капуста")
            fail("a wrong word must fail")
        } catch (e: Veil.VeilException) {
            assertEquals("не то слово", e.message)
        }
    }

    @Test
    fun `plain text is rejected`() {
        try {
            Veil.unveil("обычный текст", "морковка")
            fail("plain text must fail")
        } catch (e: Veil.VeilException) {
            assertEquals("это не сказка", e.message)
        }
    }

    @Test
    fun `same note veils differently every time`() {
        val a = Veil.veil("тайна", "морковка")
        val b = Veil.veil("тайна", "морковка")
        assertNotEquals(a, b)
        assertEquals("тайна", Veil.unveil(a, "морковка"))
        assertEquals("тайна", Veil.unveil(b, "морковка"))
    }

    @Test
    fun `long note round trips`() {
        val plain = "важное ".repeat(300)
        assertEquals(plain, Veil.unveil(Veil.veil(plain, "слово"), "слово"))
    }

    @Test
    fun `torn tale fails cleanly`() {
        val veiled = Veil.veil("тайна", "морковка")
        val torn = veiled.dropLast(4)
        try {
            Veil.unveil(torn, "морковка")
            fail("a torn tale must fail")
        } catch (e: Veil.VeilException) {
            // any of the two clean failures is acceptable
        }
    }

    @Test
    fun `torn word in the middle fails cleanly`() {
        val veiled = Veil.veil("тайна постояльца", "морковка")
        val torn = veiled.replace(veiled.split(" ")[2], "чужбина")
        try {
            Veil.unveil(torn, "морковка")
            fail("a tampered tale must fail")
        } catch (e: Veil.VeilException) {
            // "не то слово" or "чужое слово в сказке" — both are clean refusals
        }
    }

    @Test
    fun `dictionary is complete and unique`() {
        assertEquals(2048, VeilWords.WORDS.size)
        assertEquals(2048, VeilWords.WORDS.toSet().size)
        assertEquals(11, VeilWords.BITS)
        assertTrue(VeilWords.WORDS.all { it.length in 4..10 })
    }
}
