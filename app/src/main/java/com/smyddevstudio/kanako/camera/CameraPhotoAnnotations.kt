package com.smyddevstudio.kanako.camera

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Color
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.smyddevstudio.kanako.data.tokenizer.JapaneseTextTokenizer
import com.smyddevstudio.kanako.model.ScriptType
import com.smyddevstudio.kanako.model.preferredReadingFontPixels
import com.smyddevstudio.kanako.ui.theme.ReadingAppearanceTokens
import com.smyddevstudio.kanako.service.ReadingBounds
import com.smyddevstudio.kanako.service.ReadingTarget
import com.smyddevstudio.kanako.service.readingWords
import com.smyddevstudio.kanako.service.ReadingGroup
import com.smyddevstudio.kanako.service.drawReadingHighlight
import kotlin.math.ceil
import kotlin.math.roundToInt

private data class MeasuredPhotoReading(val layouts: List<StaticLayout>, val padding: Int)

internal fun cameraPhotoReadings(
    lines: List<CameraReadingLine>, width: Int, height: Int, script: ScriptType,
    checkCancellation: () -> Unit = {}
): List<CameraPhotoReading> {
    if (width <= 0 || height <= 0) return emptyList()
    val clip = ReadingBounds(0, 0, width, height)
    val formatter = JapaneseTextTokenizer()
    return buildList {
        lines.forEachIndexed { lineIndex, line ->
            checkCancellation()
            val vertical = line.isVertical
            readingWords(line.text, line.segments, checkCancellation).forEach { word ->
                checkCancellation()
                val reading = formatter.formatReading(word.reading, script)
                val outline = cameraWordOutline(line, word.start, word.end)
                val token = cameraTokenBounds(line, word.readingStart, word.readingEnd)
                val anchor = clip.intersection(ReadingBounds(token.left.roundToInt(), token.top.roundToInt(),
                    token.right.roundToInt(), token.bottom.roundToInt())) ?: return@forEach
                val bounds = outline.bounds
                val highlight = clip.intersection(ReadingBounds(bounds.left.roundToInt(), bounds.top.roundToInt(),
                    bounds.right.roundToInt(), bounds.bottom.roundToInt())) ?: return@forEach
                add(CameraPhotoReading(ReadingGroup(anchor, vertical, reading,
                    line.trackingKey ?: "$lineIndex:${word.start}:${word.source}", word.source, highlight),
                    outlines = listOf(outline)))
            }
        }
    }
}

internal fun layoutCameraPhotoAnnotations(
    lines: List<CameraReadingLine>, width: Int, height: Int, minimumFontPixels: Float, script: ScriptType,
    readingTypeface: Typeface? = null,
    sizeScale: Float = 1f,
    paddingPixels: Int? = null,
    gapPixels: Int? = null,
    checkCancellation: () -> Unit = {}
): CameraAnnotationLayout = layoutCameraPhotoReadings(
    cameraPhotoReadings(lines, width, height, script, checkCancellation),
    lines.map { ReadingBounds(it.bounds.left.roundToInt(), it.bounds.top.roundToInt(),
        it.bounds.right.roundToInt(), it.bounds.bottom.roundToInt()) },
    width, height, minimumFontPixels, readingTypeface = readingTypeface,
    sizeScale = sizeScale, paddingPixels = paddingPixels, gapPixels = gapPixels, checkCancellation = checkCancellation
)

internal fun layoutCameraPhotoReadings(
    readings: List<CameraPhotoReading>, sourceText: List<ReadingBounds>,
    width: Int, height: Int, minimumFontPixels: Float,
    selected: String? = null,
    selectionClip: ReadingBounds = ReadingBounds(0, 0, width, height),
    readingTypeface: Typeface? = null,
    sizeScale: Float = 1f,
    paddingPixels: Int? = null,
    gapPixels: Int? = null,
    checkCancellation: () -> Unit = {}
): CameraAnnotationLayout {
    if (width <= 0 || height <= 0 || !minimumFontPixels.isFinite() || minimumFontPixels <= 0f) {
        return CameraAnnotationLayout(emptyList())
    }
    val clip = ReadingBounds(0, 0, width, height)
    fun measure(index: Int, font: Float, callout: Boolean = false): PhotoRubyMeasurement<MeasuredPhotoReading>? {
        checkCancellation()
        val item = readings[index]
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = font
            typeface = readingTypeface ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
            if (readingTypeface != null) setFontVariationSettings("'wght' 500")
        }
        val padding = paddingPixels?.coerceAtLeast(1) ?: (font / 10).roundToInt().coerceAtLeast(1)
        val gap = gapPixels?.coerceAtLeast(1) ?: (font / 16).roundToInt().coerceAtLeast(1)
        val available = (if (callout) selectionClip.right - selectionClip.left else width) - padding * 2
        if (available <= 0) return null
        val text = if (item.vertical && !callout) item.reading.toList().joinToString("\n") else item.reading
        val desired = ceil(Layout.getDesiredWidth(text, paint).toDouble())
        if (!desired.isFinite() || (!callout && desired > available)) return null
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, desired.toInt().coerceIn(1, available))
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
            .setLineSpacing(0f, ReadingAppearanceTokens.lineHeightMultiplier).build()
        return PhotoRubyMeasurement(layout.width + padding * 2, layout.height + padding * 2, gap,
            MeasuredPhotoReading(listOf(layout), padding))
    }
    fun ruby(index: Int, bounds: ReadingBounds, size: PhotoRubyMeasurement<MeasuredPhotoReading>, callout: Boolean = false): CameraRuby {
        val item = readings[index]
        return CameraRuby(bounds, if (callout) selectionClip else clip, size.content.layouts,
            size.content.padding, size.gap, item.vertical && !callout, item.reading,
            ReadingTarget(item.key, item.highlight, bounds))
    }
    val basePlacements = placeCameraPhotoReadings(
        readings.map { PhotoRubyRequest(it.anchor, it.vertical) }, clip, sourceText, minimumFontPixels,
        measure = { index, font -> measure(index, font) }, checkCancellation = checkCancellation, sizeScale = sizeScale
    )
    val selectedIndex = readings.indexOfFirst { it.key == selected }
    if (selectedIndex >= 0) {
        val item = readings[selectedIndex]
        val anchor = item.anchor.intersection(selectionClip)
        if (anchor != null) {
            val sourceSize = if (item.vertical) item.anchor.right - item.anchor.left else item.anchor.bottom - item.anchor.top
            val natural = preferredReadingFontPixels(minimumFontPixels, sourceSize.toFloat(), sizeScale)
            var size = measure(selectedIndex, natural, callout = true)
                ?: measure(selectedIndex, minimumFontPixels, callout = true)
            if (size != null && size.height > selectionClip.bottom - selectionClip.top) {
                size = measure(selectedIndex, minimumFontPixels, callout = true)
            }
            val selectedBounds = size?.let {
                placeCameraPhotoCallout(anchor, selectionClip, it.width, it.height, it.gap, item.vertical)
            }
            if (size != null && selectedBounds != null) {
                val labels = buildList {
                    add(ruby(selectedIndex, selectedBounds, size, callout = true))
                    basePlacements.forEachIndexed { index, placement ->
                        if (index != selectedIndex && placement != null &&
                            placement.bounds.intersection(selectedBounds) == null
                        ) {
                            add(ruby(index, placement.bounds, placement.measurement))
                        }
                    }
                }
                return CameraAnnotationLayout(labels)
            }
        }
        return CameraAnnotationLayout(emptyList())
    }
    return CameraAnnotationLayout(basePlacements.mapIndexedNotNull { index, placement ->
        placement?.let { ruby(index, it.bounds, it.measurement) }
    })
}

internal fun drawCameraPhotoHighlights(
    canvas: Canvas, readings: List<CameraPhotoReading>, selected: String?, strokeWidth: Float
) {
    if (!strokeWidth.isFinite() || strokeWidth <= 0f) return
    readings.forEach { item ->
        drawReadingHighlight(canvas, item.anchor, item.key == selected, strokeWidth, item.vertical)
    }
}
