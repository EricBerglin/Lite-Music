package com.bilipure.music.core.music

import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.sqrt

/**
 * Compact, L2-normalized 28-dimensional local music feature vector.
 * - Dimensions 0..27 capture verifiable metadata/content features (language, genre, mood,
 *   vocal/arrangement, era, version style, duration bucket).
 * - Optional [acousticEmbedding] is reserved for Phase 2 real audio DSP features
 *   (BPM, energy, loudness, dynamic range, spectral centroid, MFCC summary) when available.
 */
data class MusicFeatureVector(
    val values: FloatArray,
    val acousticEmbedding: FloatArray? = null,
) {
    val size: Int get() = values.size

    fun cosineSimilarity(other: MusicFeatureVector): Double {
        val metaSim = cosine(values, other.values)
        val a1 = acousticEmbedding
        val a2 = other.acousticEmbedding
        return if (a1 != null && a2 != null && a1.size == a2.size && a1.isNotEmpty()) {
            val acousticSim = cosine(a1, a2)
            (metaSim * 0.65 + acousticSim * 0.35).coerceIn(0.0, 1.0)
        } else {
            metaSim
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MusicFeatureVector) return false
        return values.contentEquals(other.values) &&
            ((acousticEmbedding == null && other.acousticEmbedding == null) ||
                (acousticEmbedding != null && other.acousticEmbedding != null && acousticEmbedding.contentEquals(other.acousticEmbedding)))
    }

    override fun hashCode(): Int {
        var result = values.contentHashCode()
        result = 31 * result + (acousticEmbedding?.contentHashCode() ?: 0)
        return result
    }

    companion object {
        const val DIM = 28

        fun l2Normalize(raw: FloatArray): FloatArray {
            var sumSq = 0.0
            for (v in raw) sumSq += v * v
            if (sumSq <= 1e-12) return FloatArray(raw.size)
            val inv = (1.0 / sqrt(sumSq)).toFloat()
            return FloatArray(raw.size) { i -> raw[i] * inv }
        }

        fun cosine(a: FloatArray, b: FloatArray): Double {
            val n = minOf(a.size, b.size)
            if (n == 0) return 0.0
            var dot = 0.0
            var na = 0.0
            var nb = 0.0
            for (i in 0 until n) {
                val x = a[i].toDouble()
                val y = b[i].toDouble()
                dot += x * y
                na += x * x
                nb += y * y
            }
            if (na <= 1e-12 || nb <= 1e-12) return 0.0
            return (dot / sqrt(na * nb)).coerceIn(0.0, 1.0)
        }
    }
}

/**
 * Local content-based music similarity & taste-clustering engine:
 * - Encodes any [Track] or [MusicCandidate] into an L2-normalized [MusicFeatureVector]
 * - Clusters a user's full Red-Heart playlist into up to K multi-taste centroids via
 *   deterministic lightweight K-Means (so a user who loves BOTH Japanese Rock and Chinese Ballads
 *   keeps two sharp taste centroids instead of one muddy average!)
 * - Computes weighted recent-taste centroid for short-term interest shift tracking
 * - Computes artist association / similarity neighborhood scores for artist-based recommendations.
 */
class MusicSimilarityEngine(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
) {

    fun vectorize(track: Track): MusicFeatureVector = vectorize(MusicCandidate(track = track))

    fun vectorize(candidate: MusicCandidate): MusicFeatureVector {
        val v = FloatArray(MusicFeatureVector.DIM)
        val id = qualityFilter.identify(candidate)
        val text = "${candidate.rawTitle} ${candidate.tags.joinToString(" ")} ${candidate.description} ${candidate.tname}"
        val lower = text.lowercase(Locale.ROOT)

        // 0..3: Language / Zone (strongest primary axis)
        val zone = MusicClassificationEngine.detectKnownArtistZone(id.realArtist)
            ?: classifier.classifyBestZone(candidate).zone
        when (zone) {
            MusicZone.CHINESE -> v[0] = 1.4f
            MusicZone.JAPANESE -> v[1] = 1.4f
            MusicZone.ENGLISH -> v[2] = 1.4f
            MusicZone.INSTRUMENTAL -> {
                v[3] = 1.5f
                v[20] = 1.1f // instrumental / no-vocal axis
            }
            null -> Unit
        }

        // 4..11: Genre axes (aligned with MusicTasteProfileManager.GENRE_RULES)
        val genres = MusicTasteProfileManager.extractGenreCues(text)
        for (g in genres) {
            when (g) {
                "港乐", "独立音乐" -> v[4] += 1.0f
                "摇滚" -> v[5] += 1.1f
                "R&B", "爵士/蓝调", "说唱" -> v[6] += 1.1f
                "民谣" -> v[7] += 1.1f
                "古风" -> v[8] += 1.2f
                "动漫/ACG" -> v[9] += 1.2f
                "电子/CityPop" -> v[10] += 1.1f
                "器乐/纯音" -> v[11] += 1.1f
            }
        }
        if (lower.contains("流行") || lower.contains("pop")) v[4] += 0.7f
        if (lower.contains("rap") || lower.contains("hip-hop") || lower.contains("说唱")) v[6] += 0.7f
        if (lower.contains("j-pop") || lower.contains("jpop")) { v[1] = maxOf(v[1], 1.2f); v[4] += 0.6f }
        if (lower.contains("j-rock") || lower.contains("jrock")) { v[1] = maxOf(v[1], 1.2f); v[5] += 0.9f }

        // 12..16: Mood axes (aligned with MusicTasteProfileManager.MOOD_RULES)
        val moods = MusicTasteProfileManager.extractMoodCues(text)
        for (m in moods) {
            when (m) {
                "治愈舒缓" -> v[12] += 1.0f
                "深夜伤感" -> v[13] += 1.0f
                "高燃节奏" -> v[14] += 1.0f
                "清新浪漫" -> v[15] += 1.0f
                "经典怀旧" -> v[16] += 1.0f
            }
        }

        // 17..20: Vocal / Arrangement axes (only from verifiable cues)
        if (lower.contains("男声") || lower.contains("male vocal")) v[17] += 0.8f
        if (lower.contains("女声") || lower.contains("female vocal")) v[18] += 0.8f
        if (lower.contains("乐队") || lower.contains("band") || lower.contains("组合") || id.realArtist in KNOWN_BANDS) {
            v[19] += 0.8f
        }
        if (lower.contains("纯音乐") || lower.contains("instrumental") || lower.contains("钢琴独奏") || lower.contains("无人声")) {
            v[20] += 1.0f
        }

        // 21..23: Era axes
        when (MusicTasteProfileManager.extractEraCue(text)) {
            "90s/00s经典" -> v[21] += 0.7f
            "2010s" -> v[22] += 0.7f
            "2020s新歌" -> v[23] += 0.7f
        }

        // 24..25: Version preference axes
        when (id.versionType) {
            MusicVersionType.OFFICIAL_STUDIO -> v[24] += 0.5f
            MusicVersionType.LIVE, MusicVersionType.COVER, MusicVersionType.REMIX -> v[25] += 0.6f
            else -> Unit
        }

        // 26..27: Duration bucket (weak auxiliary axis)
        val dur = candidate.track.durationSec
        if (dur in 90..270) v[26] += 0.35f else if (dur > 270) v[27] += 0.35f

        return MusicFeatureVector(MusicFeatureVector.l2Normalize(v))
    }

    /**
     * Deterministic lightweight K-Means clustering over a user's Red-Heart feature vectors.
     * Produces up to [maxClusters] sharp L2-normalized taste centroids without any external ML library.
     */
    fun clusterTasteCentroids(
        vectors: List<MusicFeatureVector>,
        maxClusters: Int = 4,
        iterations: Int = 6,
    ): List<MusicFeatureVector> {
        val nonZero = vectors.filter { vec -> vec.values.any { it != 0f } }
        if (nonZero.isEmpty()) return emptyList()
        if (nonZero.size <= 3) return listOf(computeWeightedCentroid(nonZero))

        val k = when {
            nonZero.size < 8 -> 2
            nonZero.size < 20 -> minOf(3, maxClusters)
            else -> maxClusters.coerceIn(1, 5)
        }

        // Deterministic farthest-first initialization (K-Means++ deterministic variant)
        val centroids = mutableListOf(nonZero.first().values.copyOf())
        while (centroids.size < k) {
            var bestVec: FloatArray? = null
            var bestMinDist = -1.0
            for (vec in nonZero) {
                var maxSim = 0.0
                for (c in centroids) {
                    val sim = MusicFeatureVector.cosine(vec.values, c)
                    if (sim > maxSim) maxSim = sim
                }
                val dist = 1.0 - maxSim
                if (dist > bestMinDist) {
                    bestMinDist = dist
                    bestVec = vec.values
                }
            }
            if (bestVec == null || bestMinDist < 0.12) break
            centroids += bestVec.copyOf()
        }

        if (centroids.size == 1) return listOf(computeWeightedCentroid(nonZero))

        val assignments = IntArray(nonZero.size)
        repeat(iterations) {
            var changed = false
            for (i in nonZero.indices) {
                val vec = nonZero[i].values
                var bestIdx = 0
                var bestSim = -1.0
                for (cIdx in centroids.indices) {
                    val sim = MusicFeatureVector.cosine(vec, centroids[cIdx])
                    if (sim > bestSim) {
                        bestSim = sim
                        bestIdx = cIdx
                    }
                }
                if (assignments[i] != bestIdx) {
                    assignments[i] = bestIdx
                    changed = true
                }
            }
            // Recompute centroids
            for (cIdx in centroids.indices) {
                val acc = FloatArray(MusicFeatureVector.DIM)
                var count = 0
                for (i in nonZero.indices) {
                    if (assignments[i] == cIdx) {
                        val vec = nonZero[i].values
                        for (d in acc.indices) acc[d] += vec[d]
                        count++
                    }
                }
                if (count > 0) {
                    centroids[cIdx] = MusicFeatureVector.l2Normalize(acc)
                }
            }
            if (!changed) return@repeat
        }

        // Order clusters by member count descending (primary taste cluster first)
        val counts = IntArray(centroids.size)
        for (a in assignments) if (a in counts.indices) counts[a]++
        return centroids.indices
            .filter { counts[it] > 0 }
            .sortedByDescending { counts[it] }
            .map { MusicFeatureVector(centroids[it]) }
    }

    /**
     * Weighted L2-normalized centroid (used for recent/short-term taste vector).
     */
    fun computeWeightedCentroid(
        vectors: List<MusicFeatureVector>,
        weights: List<Double>? = null,
    ): MusicFeatureVector {
        if (vectors.isEmpty()) return MusicFeatureVector(FloatArray(MusicFeatureVector.DIM))
        val acc = FloatArray(MusicFeatureVector.DIM)
        for (i in vectors.indices) {
            val w = (weights?.getOrNull(i) ?: 1.0).toFloat()
            val v = vectors[i].values
            for (d in acc.indices) acc[d] += v[d] * w
        }
        return MusicFeatureVector(MusicFeatureVector.l2Normalize(acc))
    }

    /**
     * Maximum cosine similarity between a candidate song vector and the user's multi-cluster centroids.
     */
    fun maxSimilarityToCentroids(
        candidateVec: MusicFeatureVector,
        centroids: List<MusicFeatureVector>,
    ): Double {
        if (centroids.isEmpty()) return 0.0
        var best = 0.0
        for (c in centroids) {
            val sim = candidateVec.cosineSimilarity(c)
            if (sim > best) best = sim
        }
        return best
    }

    /**
     * Computes artist association score (0.0..1.0) using curated local musical neighborhood clusters
     * so fans of e.g. YOASOBI also receive strong association boosts for Yorushika / Zutomayo / Aimer,
     * and fans of 周杰伦 receive boosts for 林俊杰 / 陶喆 / 方大同 / 孙燕姿.
     */
    fun artistAssociationScore(candidateArtist: String, userTopArtists: List<String>): Double {
        val candKey = HomeMusicRecommendationEngine.normalizeArtistKey(candidateArtist)
        if (candKey.isBlank() || userTopArtists.isEmpty()) return 0.0
        val userKeys = userTopArtists.map { HomeMusicRecommendationEngine.normalizeArtistKey(it) }.toSet()
        if (candKey in userKeys) return 1.0

        for (group in ARTIST_NEIGHBORHOODS) {
            if (candKey in group && group.any { it in userKeys }) {
                return 0.72
            }
        }
        return 0.0
    }

    /**
     * Returns associated neighbor artists for recall expansion (excluding artists already in user's top list).
     */
    fun findAssociatedArtists(userTopArtists: List<String>, limit: Int = 4): List<String> {
        val userKeys = userTopArtists.map { HomeMusicRecommendationEngine.normalizeArtistKey(it) }.toSet()
        val results = linkedSetOf<String>()
        for (group in ARTIST_NEIGHBORHOODS) {
            if (group.any { it in userKeys }) {
                for (member in group) {
                    if (member !in userKeys) {
                        results += ARTIST_DISPLAY_NAMES[member] ?: member
                    }
                }
            }
        }
        return results.take(limit)
    }

    companion object {
        private val KNOWN_BANDS = setOf(
            "YOASOBI", "ヨルシカ", "Yorushika", "ずっと真夜中でいいのに。", "ZUTOMAYO",
            "Official髭男dism", "RADWIMPS", "King Gnu", "ONE OK ROCK", "Mrs. GREEN APPLE",
            "五月天", "草东没有派对", "告五人", "落日飞车", "新裤子", "万能青年旅店",
            "Coldplay", "Linkin Park", "Imagine Dragons", "Maroon 5", "Cigarettes After Sex",
        )

        // Curated artist similarity neighborhoods (normalized lowercase keys)
        private val ARTIST_NEIGHBORHOODS: List<Set<String>> = listOf(
            setOf("yoasobi", "ヨルシカ", "yorushika", "zutomayo", "ずっと真夜中でいいのに", "ado", "eve", "米津玄師", "米津玄师", "aimer", "lisa", "vaundy"),
            setOf("official髭男dism", "radwimps", "kinggnu", "oneokrock", "mrsgreenapple", "backnumber", "sekainoowari", "spitz", "bumpofchicken"),
            setOf("周杰伦", "林俊杰", "陶喆", "王力宏", "陈奕迅", "孙燕姿", "蔡健雅", "方大同", "薛之谦", "李荣浩", "邓紫棋"),
            setOf("王菲", "张学友", "陈奕迅", "林忆莲", "张国荣", "容祖儿", "杨千嬅", "古巨基", "李克勤", "beyond"),
            setOf("毛不易", "赵雷", "陈粒", "房东的猫", "郭顶", "许嵩", "汪苏泷", "周深", "单依纯", "告五人"),
            setOf("草东没有派对", "万能青年旅店", "落日飞车", "新裤子", "痛仰", "回春丹", "橘子海", "康姆士"),
            setOf("taylorswift", "billieeilish", "oliviarodrigo", "lanadelrey", "arianagrande", "dualipa", "lorde", "gracieabrams"),
            setOf("theweeknd", "brunomars", "charlieputh", "edsheeran", "justinbieber", "shawnmendes", "postmalone", "coldplay"),
            setOf("久石让", "久石譲", "坂本龙一", "坂本龍一", "泽野弘之", "澤野弘之", "hanszimmer", "ludovicoeinaudi", "yiruma", "押尾光太郎", "岸部真明"),
        )

        private val ARTIST_DISPLAY_NAMES: Map<String, String> = mapOf(
            "yoasobi" to "YOASOBI",
            "yorushika" to "ヨルシカ",
            "zutomayo" to "ずっと真夜中でいいのに。",
            "ado" to "Ado",
            "eve" to "Eve",
            "米津玄师" to "米津玄師",
            "aimer" to "Aimer",
            "vaundy" to "Vaundy",
            "radwimps" to "RADWIMPS",
            "kinggnu" to "King Gnu",
            "oneokrock" to "ONE OK ROCK",
            "mrsgreenapple" to "Mrs. GREEN APPLE",
            "backnumber" to "back number",
            "taylorswift" to "Taylor Swift",
            "billieeilish" to "Billie Eilish",
            "lanadelrey" to "Lana Del Rey",
            "theweeknd" to "The Weeknd",
            "brunomars" to "Bruno Mars",
            "coldplay" to "Coldplay",
            "hanszimmer" to "Hans Zimmer",
            "ludovicoeinaudi" to "Ludovico Einaudi",
            "yiruma" to "Yiruma",
        )
    }
}
