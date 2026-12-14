package com.bilipure.music.core.util

/**
 * Detects and converts Bilibili BV / AV identifiers and share links.
 */
object AvBvConverter {
    private val bvidRegex = Regex("""BV[0-9A-Za-z]{10}""")
    private val avidRegex = Regex("""(?i)\bav(\d+)\b""")
    private val b23Regex = Regex("""https?://(?:b23\.tv|bili2233\.cn)/[0-9A-Za-z]+""")

    private const val XOR_CODE = 23442827791579L
    private const val MAX_AID = 1L shl 51
    private const val BASE = 58L
    private const val TABLE = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"

    fun extractBvid(input: String): String? = bvidRegex.find(input)?.value

    fun extractAid(input: String): Long? = avidRegex.find(input)?.groupValues?.getOrNull(1)?.toLongOrNull()

    fun extractShortUrl(input: String): String? = b23Regex.find(input)?.value

    fun avToBv(aid: Long): String {
        val bytes = charArrayOf('B', 'V', '1', '0', '0', '0', '0', '0', '0', '0', '0', '0')
        var bvIdx = 11
        var tmp = (MAX_AID or aid) xor XOR_CODE
        while (tmp > 0L && bvIdx >= 3) {
            bytes[bvIdx] = TABLE[(tmp % BASE).toInt()]
            tmp /= BASE
            bvIdx--
        }
        // Swap positions per Bilibili's standard BV1 permutation
        val t1 = bytes[3]; bytes[3] = bytes[9]; bytes[9] = t1
        val t2 = bytes[4]; bytes[4] = bytes[7]; bytes[7] = t2
        return String(bytes)
    }

    fun bvToAv(bvid: String): Long? {
        val clean = bvid.trim()
        if (clean.length != 12 || !clean.startsWith("BV1")) return null
        val chars = clean.toCharArray()
        val t1 = chars[3]; chars[3] = chars[9]; chars[9] = t1
        val t2 = chars[4]; chars[4] = chars[7]; chars[7] = t2
        var tmp = 0L
        for (i in 3..11) {
            val idx = TABLE.indexOf(chars[i])
            if (idx < 0) return null
            tmp = tmp * BASE + idx
        }
        val aid = (tmp xor XOR_CODE) and (MAX_AID - 1L)
        return aid.takeIf { it > 0L }
    }

    fun normalizeImageUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> url.replaceFirst("http://", "https://")
            else -> url
        }
    }
}
