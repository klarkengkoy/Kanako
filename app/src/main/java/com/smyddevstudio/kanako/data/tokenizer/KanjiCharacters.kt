package com.smyddevstudio.kanako.data.tokenizer

private const val TWO_COUNTERS = "人本冊回個日月年匹杯時分階度枚台番十百千万歳名社"
private const val ONE_COUNTERS = "人本冊回個日月年匹杯時分階度枚台番十百千万歳名緒"
private const val KUCHI_PREFIXES = "入出人北南東西窓改札開閉傷悪陰"
private const val CHIKARA_PREFIXES = "努能電体協実権暴魅全強圧火水風学気視聴筋魔効磁重引推張耐無有"
private const val YUU_SUFFIXES = "方食日暮飯焼刻陽"

private fun Char.isKatakanaBody(): Boolean = this in '\u30A1'..'\u30FA'
private fun Char.isKatakanaOrDash(): Boolean = isKatakanaBody() || this == 'ー'

internal fun normalizeOcrLookalikes(text: String): String {
    if (text.isEmpty()) return text
    var chars: CharArray? = null
    for (index in text.indices) {
        val ch = text[index]
        val prev = text.getOrNull(index - 1)
        val next = text.getOrNull(index + 1)
        val replacement = when (ch) {
            'ニ' -> if (next != null && next in TWO_COUNTERS && (prev == null || !prev.isKatakanaOrDash())) '二' else ch
            'ー' -> if (next != null && next in ONE_COUNTERS && (prev == null || !prev.isKatakanaBody())) '一' else ch
            'ロ' -> if (prev != null && prev in KUCHI_PREFIXES && (next == null || !next.isKatakanaOrDash())) '口' else ch
            'カ' -> if (prev != null && prev in CHIKARA_PREFIXES && (next == null || !next.isKatakanaOrDash())) '力' else ch
            'タ' -> if (next != null && next in YUU_SUFFIXES && (prev == null || !prev.isKatakanaOrDash())) '夕' else ch
            else -> ch
        }
        if (replacement != ch) {
            val out = chars ?: text.toCharArray().also { chars = it }
            out[index] = replacement
        }
    }
    return chars?.let { String(it) } ?: text
}

internal fun isKanjiCodePoint(codePoint: Int): Boolean =
    codePoint in 0x4E00..0x9FFF ||
        codePoint in 0x3400..0x4DBF ||
        codePoint in 0x20000..0x323AF ||
        codePoint in 0xF900..0xFAFF ||
        codePoint in 0x2F800..0x2FA1F ||
        codePoint == 0x3005 ||
        codePoint == 0x3006 ||
        codePoint == 0x3007

internal fun String.containsKanji(): Boolean {
    var index = 0
    while (index < length) {
        val cp = Character.codePointAt(this, index)
        if (isKanjiCodePoint(cp)) return true
        index += Character.charCount(cp)
    }
    return false
}
