package com.wasimaster.wmkeyboard.core.veil

/**
 * The fairy-tale dictionary the veil speaks in. Every word carries 11 bits of
 * the ciphertext, so a veiled note reads as old-fairy-tale nonsense to anyone
 * without this keyboard and the secret word, and decodes in milliseconds with
 * it.
 *
 * The words are not stored — they are derived from fixed syllable tables in a
 * fixed order, so the dictionary is identical on every device and every build
 * and costs no APK space. The tables and the order are frozen: changing either
 * locks out every veiled text made before the change, and every future text
 * read by older builds.
 */
object VeilWords {
    /** How many words the dictionary holds; each encodes 11 bits. */
    const val COUNT = 2048

    /** Bits encoded by a single dictionary word. */
    const val BITS = 11

    val WORDS: List<String> = build()

    private val ROOTS = listOf(
        "зор", "бер", "вел", "веш", "гриб", "дуб", "дун", "ист", "кал", "кит", "кол", "ку",
        "ли", "лун", "мак", "мор", "нес", "пек", "рал", "рак", "свет", "снов", "сой", "стол",
        "тав", "тор", "трав", "фав", "хол", "цвел", "чар", "шат", "бег", "бор", "вир", "гом",
        "дар", "дог", "ест", "жим", "ком", "лет", "мил", "ног", "пат", "рез", "сар", "тис",
        "фил", "ход", "цит", "шум", "бек", "вон", "гус", "дек", "лем", "нист", "роз", "сир",
        "тум", "фол", "хом", "цик", "шол", "вер", "жиг", "край", "мост", "ня", "пол", "сень",
        "теп", "ург", "хвал", "чер", "яр",
    )

    private val SUFFIXES = listOf(
        "ава", "аль", "арка", "ашка", "ень", "енька", "ика", "ина", "исть", "ица", "кой",
        "лист", "ница", "онь", "онька", "орье", "ость", "рава", "рок", "тава", "уга", "ушка",
        "як", "ад", "ай", "ой", "ей", "ва", "до", "ли", "на", "но", "ра", "та", "ха", "це",
        "ша", "ше", "шко", "мо", "не", "ги", "ди", "ки", "ми", "пи", "си", "ти", "фи", "хи",
        "ци", "чи", "ши", "щи", "ье", "ьея", "ада", "ево", "ово", "овь", "есть", "ога",
        "одь", "ола",
    )

    /** Substrings that must never appear; the syllables are chosen to avoid them anyway. */
    private val FORBIDDEN = listOf(
        "ху", "еб", "пизд", "бляд", "дроч", "секс", "трах", "член", "жопа", "срак", "ганд",
        "залуп", "муде",
    )

    private fun build(): List<String> {
        val words = ArrayList<String>(COUNT)
        outer@ for (root in ROOTS) {
            for (suffix in SUFFIXES) {
                val word = root + suffix
                if (word.length < 4 || word.length > 10) continue
                if (FORBIDDEN.any { word.contains(it) }) continue
                words.add(word)
                if (words.size == COUNT) break@outer
            }
        }
        check(words.size == COUNT) { "the fairy-tale dictionary fell short: ${words.size}" }
        return words
    }

    private val INDEX: Map<String, Int> by lazy { WORDS.withIndex().associate { (i, w) -> w to i } }

    /** The word at [index]; indexes are 11-bit values, so always in range. */
    fun at(index: Int): String = WORDS[index]

    /** The 11-bit value a word encodes, or null when it is not in the dictionary. */
    fun indexOf(word: String): Int? = INDEX[word]
}
