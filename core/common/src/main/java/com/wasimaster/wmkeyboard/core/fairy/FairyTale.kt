package com.wasimaster.wmkeyboard.core.fairy

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The fairy-tale veil: turns a private message into a passage of nonsense
 * folk-lore words and back. One word drives it: the same word encrypts and
 * decrypts, a wrong word yields null, and the output carries no clue about
 * the word itself. Entirely offline — plain javax.crypto, no dependencies,
 * nothing to download.
 *
 * Wire format: [HEAD] word* [TAIL], where each word encodes one byte of
 * (IV ‖ AES-GCM ciphertext+tag). The IV is random per message, so the same
 * message never encrypts to the same tale twice.
 */
object FairyTale {

    /** Marks the start of an encrypted passage. */
    const val HEAD: String = "Жили-были."

    /** Marks the end of an encrypted passage. */
    const val TAIL: String = "Тут и сказке конец."

    private const val AAD: String = "wmkb.fairy.v1"
    private const val SALT: String = "wmkb-fairy-v1"
    private const val ITERATIONS: Int = 120_000
    private const val KEY_BITS: Int = 256
    private const val TAG_BITS: Int = 128
    private const val IV_BYTES: Int = 12
    private const val BITS_PER_WORD: Int = 8

    private const val DICTIONARY_SOURCE: String =
        "дуб роща поле конь пёс кот зоря ночь день роса мёд хлеб соль меч щит лук воз сани печь окно дверь изба хата " +
        "лужа река омут плёс бор стог сноп рожь овёс лён волк лиса сова ужик пчела ворон воробей синица дрозд щегол " +
        "сорока белуга судак лещ ёрш налим жемчуг янтарь медь жесть олово кость рог дуга сбруя узда стремя плеть " +
        "вожжи ярмо хомут жито греча просо репа брюква тыква дыня арбуз крыжовник морошка брусника клюква черника " +
        "малина калина рябина боярышник печурка заслон ухват кочерга чугунок крынка плошка лучина светец коптилка " +
        "фонарь ставень наличник лемех кровля слюда мох лубок дёготь смола тетива колчан кольчуга шлем бармица " +
        "булава шестопал кистень сабля тесак бердыш самопал пищаль рогатина острога верша невод мерёжа бредень " +
        "якорь узел верёвка лыко мочало рогожа мешок куль сума торба кисет сундучок ларец шкатулка свиток грамота " +
        "береста пергамент чернила перо чернильница палочка мелок доска букварь азбука псалтырь часослов крестик " +
        "ладанка образок лампадка кадило свечка огарок фитилёк подсвечник полость перина подушка одеяло простыня " +
        "наволочка половик дорожка ковёр палас кошма войлок сукно ситец сатин сумрак туман искра пламя иней снег " +
        "метель вьюга стужа мороз капель весна лето осень зима вечер полдень рассвет закат луна месяц звезда туча " +
        "гроза гром дождь ливень радуга ветер вихрь буря камень галька песок глина торф дёрн трава стебель бутон " +
        "венок плетень колодец ведро бочка кадка ушат таз ковш кружка блюдце миска ложка вилка салфетка скатерть " +
        "лавка табурет сундук шкаф полка зеркало свеча самовар чайник чаша блюдо ключ замок засов петля порог " +
        "сени крыльцо труба шорох гул звон шёпот крик свист ропот хохот плач"

    private val DICTIONARY: List<String> = DICTIONARY_SOURCE.split(' ').also { require(it.size == 256) { "dictionary must hold 256 words" } }
    private val WORD_INDEX: Map<String, Int> = DICTIONARY.withIndex().associate { (index, word) -> word to index }

    private fun key(word: String): SecretKeySpec =
        SecretKeySpec(
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(word.toCharArray(), SALT.toByteArray(Charsets.UTF_8), ITERATIONS, KEY_BITS))
                .encoded,
            "AES",
        )

    /** True when [text] already looks like an encrypted passage. */
    fun isFairy(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith(HEAD) && trimmed.endsWith(TAIL)
    }

    /** Wraps [plain] into a fairy tale only the holders of [word] can read. */
    fun encrypt(plain: String, word: String): String {
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(word), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
        val payload = iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return buildString {
            append(HEAD)
            var acc = 0L
            var bits = 0
            for (byte in payload) {
                acc = acc shl 8 or (byte.toLong() and 0xFFL)
                bits += 8
                while (bits >= BITS_PER_WORD) {
                    bits -= BITS_PER_WORD
                    append(' ').append(DICTIONARY[((acc shr bits) and 0xFFL).toInt()])
                }
            }
            if (bits > 0) append(' ').append(DICTIONARY[((acc shl BITS_PER_WORD - bits) and 0xFFL).toInt()])
            append(' ').append(TAIL)
        }
    }

    /**
     * Returns the plain message behind [fairy], or null when [word] is wrong
     * or the passage is damaged — never garbage.
     */
    fun decrypt(fairy: String, word: String): String? {
        if (!isFairy(fairy)) return null
        val body = fairy.trim().removePrefix(HEAD).trimEnd().removeSuffix(TAIL).trim()
        val bytes = ArrayList<Byte>(body.length)
        var acc = 0L
        var bits = 0
        for (token in body.split(' ')) {
            if (token.isEmpty()) continue
            val index = WORD_INDEX[token] ?: return null
            acc = acc shl BITS_PER_WORD or index.toLong()
            bits += BITS_PER_WORD
            while (bits >= 8) {
                bits -= 8
                bytes.add(((acc shr bits) and 0xFFL).toByte())
            }
        }
        if (bytes.size < IV_BYTES + TAG_BITS / 8) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = ByteArray(IV_BYTES) { bytes[it] }
            cipher.init(Cipher.DECRYPT_MODE, key(word), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(bytes.toByteArray().copyOfRange(IV_BYTES, bytes.size)), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
