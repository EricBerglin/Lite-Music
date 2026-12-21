package com.bilipure.music.core.novel

import android.graphics.Paint
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor

/**
 * Single laid-out reader page with exact character offset bounds in the source chapter text.
 * Anchoring by [startCharOffset] guarantees zero reading-position jumps whenever font size,
 * line spacing, margins, or screen orientation change!
 */
data class NovelTextPage(
    val pageIndex: Int,
    val totalPages: Int,
    val chapterTitle: String,
    val lines: List<String>,
    val startCharOffset: Int,
    val endCharOffset: Int,
    val isFirstPageOfChapter: Boolean,
)

data class NovelPaginationKey(
    val chapterKey: String,
    val viewportWidthPx: Int,
    val viewportHeightPx: Int,
    val fontSizePx: Int,
    val lineHeightPx: Int,
    val paragraphSpacingPx: Int,
    val firstLineIndentChars: Int,
    val letterSpacingEm: Float,
    val fontId: String,
    val fontWeight: Int,
)

/**
 * Background-thread (`Dispatchers.Default`) text pagination engine with bounded LRU cache
 * for current & adjacent chapters so page turns stay locked at 90/120fps.
 */
class NovelPaginator {

    private val layoutCache = object : LinkedHashMap<NovelPaginationKey, List<NovelTextPage>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<NovelPaginationKey, List<NovelTextPage>>?): Boolean =
            size > 12
    }

    private val cacheLock = Any()

    suspend fun paginateChapter(
        chapterKey: String,
        chapterTitle: String,
        rawText: String,
        viewportWidthPx: Int,
        viewportHeightPx: Int,
        fontSizePx: Float,
        lineHeightMultiplier: Float,
        paragraphSpacingPx: Float,
        firstLineIndentChars: Int,
        letterSpacingEm: Float,
        fontFamily: NovelReaderFontFamily,
        fontWeight: Int,
    ): List<NovelTextPage> = withContext(Dispatchers.Default) {
        val safeW = viewportWidthPx.coerceAtLeast(180)
        val safeH = viewportHeightPx.coerceAtLeast(240)
        val lineHeightPx = (fontSizePx * lineHeightMultiplier).coerceAtLeast(fontSizePx * 1.15f)
        val key = NovelPaginationKey(
            chapterKey = chapterKey,
            viewportWidthPx = safeW,
            viewportHeightPx = safeH,
            fontSizePx = fontSizePx.toInt(),
            lineHeightPx = lineHeightPx.toInt(),
            paragraphSpacingPx = paragraphSpacingPx.toInt(),
            firstLineIndentChars = firstLineIndentChars,
            letterSpacingEm = letterSpacingEm,
            fontId = fontFamily.id,
            fontWeight = fontWeight,
        )
        synchronized(cacheLock) {
            layoutCache[key]?.let { return@withContext it }
        }

        val pages = paginateSync(
            chapterTitle = chapterTitle,
            rawText = rawText,
            viewportWidthPx = safeW,
            viewportHeightPx = safeH,
            fontSizePx = fontSizePx,
            lineHeightPx = lineHeightPx,
            paragraphSpacingPx = paragraphSpacingPx,
            firstLineIndentChars = firstLineIndentChars,
            letterSpacingEm = letterSpacingEm,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
        )
        synchronized(cacheLock) {
            layoutCache[key] = pages
        }
        pages
    }

    /**
     * Pure deterministic paginator callable from JVM unit tests as well as Android UI.
     */
    fun paginateSync(
        chapterTitle: String,
        rawText: String,
        viewportWidthPx: Int,
        viewportHeightPx: Int,
        fontSizePx: Float,
        lineHeightPx: Float,
        paragraphSpacingPx: Float,
        firstLineIndentChars: Int,
        letterSpacingEm: Float,
        fontFamily: NovelReaderFontFamily = NovelReaderFontFamily.SANS_SERIF,
        fontWeight: Int = 400,
    ): List<NovelTextPage> {
        val cleanText = rawText.replace("\r\n", "\n").trim()
        if (cleanText.isBlank()) {
            return listOf(
                NovelTextPage(
                    pageIndex = 0,
                    totalPages = 1,
                    chapterTitle = chapterTitle,
                    lines = listOf("（本章暂无正文内容）"),
                    startCharOffset = 0,
                    endCharOffset = 0,
                    isFirstPageOfChapter = true,
                )
            )
        }

        val paint = runCatching {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = fontSizePx
                letterSpacing = letterSpacingEm
                typeface = when (fontFamily) {
                    NovelReaderFontFamily.SERIF -> Typeface.SERIF
                    NovelReaderFontFamily.MONOSPACE -> Typeface.MONOSPACE
                    else -> Typeface.SANS_SERIF
                }
                isFakeBoldText = fontWeight >= 600
            }
        }.getOrNull()

        val indentPrefix = "\u3000".repeat(firstLineIndentChars.coerceIn(0, 4))

        // Build wrapped visual lines along with exact character offsets in `cleanText`
        data class VisualLine(
            val text: String,
            val startOffset: Int,
            val endOffset: Int,
            val isParagraphEnd: Boolean,
        )

        val visualLines = ArrayList<VisualLine>(128)
        var cursor = 0
        val totalLen = cleanText.length

        while (cursor < totalLen) {
            var nextBreak = cleanText.indexOf('\n', cursor)
            if (nextBreak < 0) nextBreak = totalLen
            val rawPara = cleanText.substring(cursor, nextBreak)
            val paraStart = cursor
            cursor = nextBreak + 1
            while (cursor < totalLen && cleanText[cursor] == '\n') cursor++

            val trimmedPara = rawPara.trim()
            if (trimmedPara.isEmpty()) continue
            val trimShift = rawPara.indexOf(trimmedPara).coerceAtLeast(0)
            val baseOffset = paraStart + trimShift

            val fullLine = indentPrefix + trimmedPara
            var pos = 0
            while (pos < fullLine.length) {
                val count = measureFittingChars(fullLine, pos, viewportWidthPx.toFloat(), fontSizePx, paint)
                val end = (pos + count).coerceAtMost(fullLine.length)
                val slice = fullLine.substring(pos, end)
                val origStart = (baseOffset + (pos - indentPrefix.length).coerceAtLeast(0)).coerceIn(0, totalLen)
                val origEnd = (baseOffset + (end - indentPrefix.length).coerceAtLeast(0)).coerceIn(origStart, totalLen)
                visualLines += VisualLine(
                    text = slice,
                    startOffset = origStart,
                    endOffset = origEnd,
                    isParagraphEnd = end >= fullLine.length,
                )
                pos = end
            }
        }

        if (visualLines.isEmpty()) {
            return listOf(
                NovelTextPage(0, 1, chapterTitle, listOf(cleanText.take(100)), 0, cleanText.length, true)
            )
        }

        // Group visual lines into viewport-sized pages (reserving title space on page 0)
        val rawPages = ArrayList<List<VisualLine>>()
        var currentLines = ArrayList<VisualLine>()
        val titleBlockHeightPx = lineHeightPx * 2.1f
        var usedHeight = titleBlockHeightPx

        for (vl in visualLines) {
            val needed = lineHeightPx + if (vl.isParagraphEnd) paragraphSpacingPx else 0f
            if (currentLines.isNotEmpty() && usedHeight + lineHeightPx > viewportHeightPx) {
                rawPages += currentLines
                currentLines = ArrayList()
                usedHeight = 0f
            }
            currentLines += vl
            usedHeight += needed
        }
        if (currentLines.isNotEmpty()) {
            rawPages += currentLines
        }

        val totalPages = rawPages.size.coerceAtLeast(1)
        return rawPages.mapIndexed { idx, lines ->
            NovelTextPage(
                pageIndex = idx,
                totalPages = totalPages,
                chapterTitle = chapterTitle,
                lines = lines.map { it.text },
                startCharOffset = lines.first().startOffset,
                endCharOffset = lines.last().endOffset,
                isFirstPageOfChapter = idx == 0,
            )
        }
    }

    /**
     * Resolves the exact page index containing [charOffset] after a font/layout/rotation change.
     */
    fun findPageIndexForCharOffset(pages: List<NovelTextPage>, charOffset: Int): Int {
        if (pages.isEmpty()) return 0
        val safeOffset = charOffset.coerceAtLeast(0)
        val idx = pages.indexOfFirst { safeOffset in it.startCharOffset..it.endCharOffset }
        if (idx >= 0) return idx
        val before = pages.indexOfLast { it.startCharOffset <= safeOffset }
        return if (before >= 0) before else 0
    }

    private fun measureFittingChars(
        text: String,
        start: Int,
        maxWidthPx: Float,
        fontSizePx: Float,
        paint: Paint?,
    ): Int {
        if (paint != null) {
            val measured = runCatching { paint.breakText(text, start, text.length, true, maxWidthPx, null) }.getOrDefault(0)
            if (measured > 0) return measured
        }
        // Fallback metric for non-Android pure JVM unit tests (average CJK width ~ 1.0em, ASCII ~ 0.55em)
        var width = 0f
        var count = 0
        var i = start
        while (i < text.length) {
            val ch = text[i]
            val charW = if (ch.code <= 0x00FF) fontSizePx * 0.56f else fontSizePx * 1.02f
            if (count > 0 && width + charW > maxWidthPx) break
            width += charW
            count++
            i++
        }
        return count.coerceAtLeast(1)
    }

    fun clearCache() {
        synchronized(cacheLock) { layoutCache.clear() }
    }
}
