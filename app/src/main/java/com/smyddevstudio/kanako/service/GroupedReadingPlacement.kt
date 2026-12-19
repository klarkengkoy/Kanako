package com.smyddevstudio.kanako.service

import com.smyddevstudio.kanako.model.preferredReadingFontPixels

internal data class GroupedRubyRequest(val anchor: ReadingBounds, val vertical: Boolean = false, val clip: ReadingBounds? = null)

internal data class GroupedRubyMeasurement<T>(
    val width: Int,
    val height: Int,
    val gap: Int,
    val content: T
)

internal data class GroupedRubyPlacement<T>(
    val bounds: ReadingBounds,
    val fontPixels: Float,
    val measurement: GroupedRubyMeasurement<T>
)

internal fun <T> placeGroupedReadings(
    requests: List<GroupedRubyRequest>,
    clip: ReadingBounds,
    sourceText: List<ReadingBounds>,
    minimumFontPixels: Float,
    measure: (Int, Float) -> GroupedRubyMeasurement<T>?,
    checkCancellation: () -> Unit = {},
    sizeScale: Float = 1f
): List<GroupedRubyPlacement<T>?> {
    if (clip.isEmpty || !minimumFontPixels.isFinite() || minimumFontPixels <= 0f) {
        return List(requests.size) { null }
    }
    fun measured(index: Int, font: Float): GroupedRubyPlacement<T>? {
        checkCancellation()
        val request = requests[index]
        val viewport = request.clip?.intersection(clip) ?: if (request.clip == null) clip else return null
        if (request.anchor.isEmpty || !viewport.contains(request.anchor)) return null
        val size = measure(index, font) ?: return null
        val bounds = placeRubyReadings(
            listOf(RubyRequest(request.anchor, viewport, size.width, size.height, request.vertical)), size.gap
        ).single() ?: return null
        if (sourceText.any { it.intersection(bounds) != null }) return null
        return GroupedRubyPlacement(bounds, font, size)
    }
    val minimum = requests.indices.map { measured(it, minimumFontPixels) }
    val kept = MutableList<GroupedRubyPlacement<T>?>(requests.size) { null }
    for (index in requests.indices) {
        val candidate = minimum[index] ?: continue
        val overlapsKept = kept.any { it != null && it.bounds.intersection(candidate.bounds) != null }
        if (!overlapsKept) kept[index] = candidate
    }
    val result = MutableList<GroupedRubyPlacement<T>?>(requests.size) { null }
    fun fits(index: Int, candidate: GroupedRubyPlacement<T>): Boolean =
        kept.indices.none { other ->
            other != index && (kept[other]?.bounds?.intersection(candidate.bounds) != null ||
                result[other]?.bounds?.intersection(candidate.bounds) != null)
        }
    requests.forEachIndexed { index, request ->
        checkCancellation()
        var best = kept[index]?.takeIf { fits(index, it) } ?: return@forEachIndexed
        val sourceSize = if (request.vertical) request.anchor.right - request.anchor.left
            else request.anchor.bottom - request.anchor.top
        val natural = preferredReadingFontPixels(minimumFontPixels, sourceSize.toFloat(), sizeScale)
        if (natural > minimumFontPixels) {
            val grown = measured(index, natural)
            if (grown != null && fits(index, grown)) best = grown
            else {
                var low = minimumFontPixels
                var high = natural
                repeat(8) {
                    val font = (low + high) / 2f
                    val candidate = measured(index, font)
                    if (candidate != null && fits(index, candidate)) {
                        best = candidate
                        low = font
                    } else high = font
                }
            }
        }
        result[index] = best
    }
    return result
}
