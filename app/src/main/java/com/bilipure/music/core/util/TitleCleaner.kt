package com.bilipure.music.core.util

/**
 * Cleans noisy Bilibili video titles into crisp music titles while extracting
 * meaningful audio / edition badges (Hi-Res, Dolby, Live, Cover, etc.).
 */
object TitleCleaner {

    data class CleanedResult(
        val title: String,
        val tags: List<String>,
    )

    private val htmlTagRegex = Regex("<[^>]+>")
    private val entityMap = mapOf(
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&#39;" to "'",
        "&apos;" to "'",
        "&nbsp;" to " ",
    )

    private val badgeMatchers: List<Pair<Regex, String>> = listOf(
        Regex("hi[-\\s]?res|无损|flac|母带", RegexOption.IGNORE_CASE) to "Hi-Res",
        Regex("杜比|dolby|atmos", RegexOption.IGNORE_CASE) to "Dolby",
        Regex("\\blive\\b|现场|演唱会|音乐节", RegexOption.IGNORE_CASE) to "Live",
        Regex("翻唱|cover", RegexOption.IGNORE_CASE) to "Cover",
        Regex("纯音乐|伴奏|inst\\.|instrumental|钢琴版|piano", RegexOption.IGNORE_CASE) to "Inst",
    )

    // Bracket blocks whose contents are purely platform metadata noise
    private val noiseBracketRegex = Regex(
        """[【\[（(]\s*(?:[^】\]）)]*?(?:MV|PV|4K|8K|1080P|60FPS|HDR|官方|高清|超清|完整版|无损|Hi-?Res|杜比|中字|中日|中英|双语|字幕|歌词|Lyrics?|Official|Music\s*Video|Audio|HD|HQ|动态歌词|纯净版|循环|单曲循环|车载|戴耳机|建议戴耳机|耳机党|3D环绕|全景声)[^】\]）)]*?)\s*[】\]）)]""",
        RegexOption.IGNORE_CASE,
    )

    private val trailingNoiseRegex = Regex(
        """[\s\-–—|/]+(?:Official\s*(?:Music\s*)?(?:Video|Audio|MV|Lyric\s*Video)|MV|PV|4K|HD|HQ|完整版|官方版|高音质|无损音质|带歌词|纯享版)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val guillemetExtractRegex = Regex("""《([^《》]{1,48})》""")
    private val multiSpaceRegex = Regex("""\s{2,}""")

    fun stripHtml(raw: String): String {
        var result = htmlTagRegex.replace(raw, "")
        repeat(2) {
            entityMap.forEach { (k, v) -> result = result.replace(k, v) }
        }
        return result.trim()
    }

    fun clean(rawTitle: String): CleanedResult {
        val plain = stripHtml(rawTitle)
        if (plain.isBlank()) return CleanedResult("", emptyList())

        val tags = buildList {
            for ((regex, label) in badgeMatchers) {
                if (regex.containsMatchIn(plain) && !contains(label)) {
                    add(label)
                }
            }
        }

        var cleaned = noiseBracketRegex.replace(plain, " ")
        cleaned = trailingNoiseRegex.replace(cleaned, "")
        cleaned = multiSpaceRegex.replace(cleaned, " ").trim()
        cleaned = cleaned.trim('-', '–', '—', '|', '/', '·', ' ')

        // If title still contains a clear 《Song Name》 wrapped in verbose commentary,
        // prefer the quoted title when the surrounding commentary is long.
        val bookMatch = guillemetExtractRegex.find(cleaned)
        if (bookMatch != null && cleaned.length > 26) {
            val inner = bookMatch.groupValues[1].trim()
            if (inner.length >= 2) {
                cleaned = inner
            }
        }

        if (cleaned.length < 2) {
            cleaned = plain
        }

        return CleanedResult(title = cleaned, tags = tags)
    }

    /**
     * Produces a compact search query for external lyrics providers.
     */
    fun lyricQuery(rawTitle: String, artist: String): Pair<String, String> {
        val cleaned = clean(rawTitle).title
        // Check common "Artist - Song" or "Song - Artist" pattern
        val splitters = listOf(" - ", " – ", " — ", " / ")
        for (sep in splitters) {
            if (cleaned.contains(sep)) {
                val parts = cleaned.split(sep, limit = 2).map { it.trim() }
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    return parts[1] to parts[0]
                }
            }
        }
        val cleanArtist = artist
            .replace(Regex("""(官方|音乐|Music|Official|Channel|工作室)""", RegexOption.IGNORE_CASE), "")
            .trim()
        return cleaned to cleanArtist
    }
}
