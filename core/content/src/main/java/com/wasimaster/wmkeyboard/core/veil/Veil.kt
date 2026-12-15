package com.wasimaster.wmkeyboard.core.veil

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The fairy-tale veil: turns a private note into a string of nonsense
 * fairy-tale words that only this keyboard, with the secret word, can read
 * back — instantly, fully offline, without any model involved.
 *
 * The construction is plain and boring on purpose, because the reverse trip
 * (`unveil`) has to be exact, not plausible:
 *
 * - the secret word is stretched into a 256-bit AES key with PBKDF2
 *   (50,000 SHA-256 rounds, salted by a digest of the word itself);
 * - the note is encrypted with AES-GCM, a fresh 12-byte IV per message, so
 *   the same note veiled twice never reads the same;
 * - the bytes (version, length, IV, ciphertext) are re-spoken as 11 bits per
 *   dictionary word from [VeilWords], so the output is a line of gibberish
 *   that looks like a fairy tale and carries no plain residue;
 * - `unveil` walks the same road backwards. A wrong word fails GCM's
 *   authentication tag, which surfaces as "не то слово" — never as garbage
 *   that pretends to have decoded.
 *
 * The word itself is never written anywhere: not into the code, not into the
 * repository, not into the veiled text. Whoever holds this keyboard holds the
 * decoder; whoever knows the word holds the key.
 */
object Veil {
    /** Every veiled text opens with this sigil; the keyboard looks for it to offer the reverse trip. */
    const val MARKER = "✶"

    /** Payload format version; a bump here means older texts need a migration path. */
    const val VERSION = 1

    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KDF_ITERATIONS = 50_000
    private val random = SecureRandom()

    /** Raised when a text cannot be unveiled, with the reason a reader can act on. */
    class VeilException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /** Whether [text] is a veiled note this keyboard can offer to unveil. */
    fun veils(text: String): Boolean = text.trimStart().startsWith(MARKER)

    /**
     * Veils [plain] under [word]. The same note veiled twice never reads the
     * same: every message gets a fresh IV.
     */
    fun veil(plain: String, word: String): String {
        require(plain.isNotBlank()) { "nothing to veil" }
        require(word.isNotBlank()) { "the word is missing" }
        val key = keyFor(word)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(3 + IV_BYTES + body.size)
        payload[0] = VERSION.toByte()
        val len = body.size
        payload[1] = (len shr 8 and 0xFF).toByte()
        payload[2] = (len and 0xFF).toByte()
        iv.copyInto(payload, 3)
        body.copyInto(payload, 3 + IV_BYTES)
        return "$MARKER " + speak(payload)
    }

    /**
     * Unveils a veiled note under [word]. Fails loudly on a wrong word, a torn
     * text or an unknown format — never returns plausible garbage.
     */
    fun unveil(veiled: String, word: String): String {
        require(word.isNotBlank()) { "the word is missing" }
        val text = veiled.trimStart()
        if (!text.startsWith(MARKER)) throw VeilException("это не сказка")
        val payload = try {
            unspeak(text.removePrefix(MARKER).trim())
        } catch (e: VeilException) {
            throw e
        } catch (e: Exception) {
            throw VeilException("сказка порвалась", e)
        }
        if (payload.size < 3 + IV_BYTES + 16 || payload[0].toInt() != VERSION) {
            throw VeilException("сказка порвалась")
        }
        val bodyLen = ((payload[1].toInt() and 0xFF) shl 8) or (payload[2].toInt() and 0xFF)
        if (bodyLen < 16 || payload.size < 3 + bodyLen) throw VeilException("сказка порвалась")
        val iv = payload.copyOfRange(3, 3 + IV_BYTES)
        val body = payload.copyOfRange(3 + IV_BYTES, 3 + bodyLen)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyFor(word), GCMParameterSpec(TAG_BITS, iv))
        return try {
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (e: Exception) {
            throw VeilException("не то слово", e)
        }
    }

    /** A deterministic 256-bit AES key for [word]; the word never leaves the device. */
    private fun keyFor(word: String): SecretKeySpec {
        val salt = MessageDigest.getInstance("SHA-256").digest(word.toByteArray(Charsets.UTF_8)).copyOf(16)
        val spec = PBEKeySpec(word.toCharArray(), salt, KDF_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    /** Speaks [payload] as dictionary words: 11 bits per word, zero-padded at the tail. */
    private fun speak(payload: ByteArray): String {
        val bits = StringBuilder(payload.size * 8 + 8)
        for (b in payload) {
            var v = b.toInt() and 0xFF
            repeat(8) {
                bits.append(if (v and 0x80 == 0) '0' else '1')
                v = v shl 1
            }
        }
        val words = StringBuilder()
        var i = 0
        while (i < bits.length) {
            var index = 0
            repeat(VeilWords.BITS) {
                index = (index shl 1) or (if (i < bits.length) bits[i] - '0' else 0)
                i++
            }
            words.append(VeilWords.at(index)).append(' ')
        }
        return words.toString().trimEnd()
    }

    /** Reads a word stream back into bytes; tolerates case and stray punctuation. */
    private fun unspeak(text: String): ByteArray {
        val words = text.split(Regex("\\s+"))
        val bits = StringBuilder(words.size * VeilWords.BITS)
        for (raw in words) {
            if (raw.isEmpty()) continue
            val cleaned = raw.lowercase().filter { it.isLetterOrDigit() }
            val index = VeilWords.indexOf(cleaned)
                ?: throw VeilException("чужое слово в сказке")
            repeat(VeilWords.BITS) { shift ->
                bits.append(if (index shr (VeilWords.BITS - 1 - shift) and 1 == 1) '1' else '0')
            }
        }
        val bytes = ByteArray(bits.length / 8)
        for (b in bytes.indices) {
            var v = 0
            for (bit in 0 until 8) v = (v shl 1) or (bits[b * 8 + bit] - '0')
            bytes[b] = v.toByte()
        }
        return bytes
    }
}
