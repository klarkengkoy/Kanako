package com.smyddevstudio.kanako.service

import com.smyddevstudio.kanako.data.tokenizer.isKanjiCodePoint
import com.smyddevstudio.kanako.data.tokenizer.normalizeOcrLookalikes

internal data class ReadingTarget(val key: String, val anchor: ReadingBounds, val label: ReadingBounds)

internal fun selectReading(
    targets: List<ReadingTarget>, x: Float, y: Float, selected: String?
): String? {
    fun ReadingBounds.hit() = x >= left && x < right && y >= top && y < bottom
    val sources = targets.filter { it.anchor.hit() }
    val candidates = sources.ifEmpty { targets.filter { it.label.hit() } }
    if (candidates.isEmpty()) return null
    val current = candidates.indexOfFirst { it.key == selected }
    return if (current < 0) candidates.last().key else candidates[(current + 1) % candidates.size].key
}

internal fun readingDrawOrder(targets: List<ReadingTarget>, selected: String?): List<Int> =
    targets.indices.filter { targets[it].key != selected } +
        targets.indices.filter { targets[it].key == selected }

internal data class KanjiAnnotation(val start: Int, val end: Int, val reading: String)

internal fun kanjiAnnotation(text: String, reading: String): KanjiAnnotation {
    val source = normalizeOcrLookalikes(text)
    fun Char.kana() = this in '\u3041'..'\u3096' || this in '\u30A1'..'\u30F6' || this == 'ー'
    fun String.hiragana() = map { if (it in '\u30A1'..'\u30F6') (it.code - 0x60).toChar() else it }.joinToString("")
    var first = -1
    var lastEnd = -1
    var index = 0
    while (index < source.length) {
        val cp = Character.codePointAt(source, index)
        val count = Character.charCount(cp)
        if (isKanjiCodePoint(cp)) {
            if (first < 0) first = index
            lastEnd = index + count
        }
        index += count
    }
    if (first < 0) return KanjiAnnotation(0, text.length, reading)
    val prefix = source.take(first)
    val suffix = source.drop(lastEnd)
    if (!prefix.all { it.kana() } || !suffix.all { it.kana() }) return KanjiAnnotation(0, text.length, reading)
    val before = prefix.hiragana()
    val after = suffix.hiragana()
    if (!reading.startsWith(before) || !reading.endsWith(after) ||
        reading.length <= before.length + after.length
    ) return KanjiAnnotation(0, text.length, reading)
    return KanjiAnnotation(first, lastEnd, reading.substring(before.length, reading.length - after.length))
}
