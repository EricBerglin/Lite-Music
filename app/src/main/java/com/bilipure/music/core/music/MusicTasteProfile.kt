package com.bilipure.music.core.music

import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.random.Random

/**
 * Persistence interface for [MusicTasteProfile] so unit tests can run purely in memory
 * while production persists incrementally in SQLite (`music_taste_profile` table).
 */
interface MusicTasteProfileStore {
    fun saveProfileRows(rows: List<Triple<String, String, Pair<Double, Int>>>, nowMs: Long)
    fun loadProfileRows(): List<Triple<String, String, Pair<Double, Int>>>
}

class InMemoryMusicTasteProfileStore : MusicTasteProfileStore {
    private var rows: List<Triple<String, String, Pair<Double, Int>>> = emptyList()
    override fun saveProfileRows(rows: List<Triple<String, String, Pair<Double, Int>>>, nowMs: Long) {
        this.rows = rows
    }
    override fun loadProfileRows(): List<Triple<String, String, Pair<Double, Int>>> = rows
}

class SqliteMusicTasteProfileStore(private val db: BiliPureDatabase) : MusicTasteProfileStore {
    override fun saveProfileRows(rows: List<Triple<String, String, Pair<Double, Int>>>, nowMs: Long) {
        db.replaceMusicTasteProfile(rows, nowMs)
    }
    override fun loadProfileRows(): List<Triple<String, String, Pair<Double, Int>>> = db.loadMusicTasteProfile()
}

/**
 * Full long-term music taste profile built from the user's entire Red-Heart playlist.
 * Only infers dimensions (genre, era, mood, vocal/instrumental, tempo/arrangement, version)
 * from verifiable metadata/tags/title/known artists — never fabricates audio analysis.
 */
data class MusicTasteSnapshot(
    val totalHeartCount: Int = 0,
    val artistWeights: Map<String, Double> = emptyMap(),
    val languageWeights: Map<MusicZone, Double> = emptyMap(),
    val genreWeights: Map<String, Double> = emptyMap(),
    val eraWeights: Map<String, Double> = emptyMap(),
    val moodWeights: Map<String, Double> = emptyMap(),
    val vocalTypeWeights: Map<String, Double> = emptyMap(),
    val versionWeights: Map<MusicVersionType, Double> = emptyMap(),
    val recentArtistWeights: Map<String, Double> = emptyMap(),
    val recentLanguageWeights: Map<MusicZone, Double> = emptyMap(),
    val heartBvids: Set<String> = emptySet(),
    val heartCanonicalKeys: Set<String> = emptySet(),
    val tasteCentroids: List<MusicFeatureVector> = emptyList(),
    val recentTasteVector: MusicFeatureVector? = null,
    val updatedAtMs: Long = 0L,
) {
    val isEmpty: Boolean get() = totalHeartCount == 0 && artistWeights.isEmpty()

    fun topArtists(limit: Int = 8): List<String> =
        artistWeights.entries.sortedByDescending { it.value }.take(limit).map { it.key }

    fun topLanguages(limit: Int = 3): List<MusicZone> =
        languageWeights.entries.sortedByDescending { it.value }.take(limit).map { it.key }

    fun topGenres(limit: Int = 5): List<String> =
        genreWeights.entries.sortedByDescending { it.value }.take(limit).map { it.key }

    fun topMoods(limit: Int = 3): List<String> =
        moodWeights.entries.sortedByDescending { it.value }.take(limit).map { it.key }

    fun preferredVersions(): Set<MusicVersionType> =
        versionWeights.entries
            .filter { it.key != MusicVersionType.UNKNOWN && it.value >= 2.0 }
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key }
            .toSet()

    /**
     * Compact, token-efficient summary of the ENTIRE Red-Heart playlist for DeepSeek context
     * (avoids sending hundreds of songs to the LLM while preserving complete taste fidelity).
     */
    fun toCompactPromptSummary(): String {
        if (isEmpty) return "暂无红心歌单历史画像"
        val parts = mutableListOf<String>()
        parts += "红心歌单总量：${totalHeartCount}首"
        val langs = languageWeights.entries.sortedByDescending { it.value }.take(3)
        if (langs.isNotEmpty()) {
            val totalL = langs.sumOf { it.value }.coerceAtLeast(1.0)
            parts += "语种/类型分布：" + langs.joinToString("、") {
                "${it.key.label} ${(it.value * 100 / totalL).toInt()}%"
            }
        }
        val artists = topArtists(8)
        if (artists.isNotEmpty()) parts += "核心偏爱歌手：${artists.joinToString("、")}"
        val genres = topGenres(5)
        if (genres.isNotEmpty()) parts += "常听曲风：${genres.joinToString("、")}"
        val moods = topMoods(3)
        if (moods.isNotEmpty()) parts += "情绪氛围：${moods.joinToString("、")}"
        val eras = eraWeights.entries.sortedByDescending { it.value }.take(2).map { it.key }
        if (eras.isNotEmpty()) parts += "偏好年代：${eras.joinToString("、")}"
        val vers = preferredVersions().map { it.id }
        if (vers.isNotEmpty()) parts += "版本偏好：${vers.joinToString("、")}"
        val recent = recentArtistWeights.entries.sortedByDescending { it.value }.take(4).map { it.key }
        if (recent.isNotEmpty()) parts += "近期新增红心倾向：${recent.joinToString("、")}"
        return parts.joinToString("\n")
    }
}

class MusicTasteProfileManager(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
    private val store: MusicTasteProfileStore = InMemoryMusicTasteProfileStore(),
    private val similarityEngine: MusicSimilarityEngine = MusicSimilarityEngine(classifier, qualityFilter),
) {
    private val lock = Any()
    @Volatile
    private var cachedSnapshot: MusicTasteSnapshot? = null
    private var lastHeartSignature: Int = 0

    fun currentSnapshot(): MusicTasteSnapshot {
        cachedSnapshot?.let { return it }
        return synchronized(lock) {
            cachedSnapshot ?: loadFromStore().also { cachedSnapshot = it }
        }
    }

    /**
     * Analyzes the ENTIRE Red-Heart playlist locally and persists the compact profile to SQLite.
     * Skips redundant full rebuilds if the Red-Heart list has not changed.
     */
    fun rebuildFromRedHeartPlaylist(
        redHeartTracks: List<Track>,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): MusicTasteSnapshot {
        val signature = redHeartTracks.fold(redHeartTracks.size) { acc, t -> 31 * acc + t.bvid.hashCode() }
        if (!force && signature == lastHeartSignature && cachedSnapshot != null) {
            return cachedSnapshot!!
        }

        val artistWeights = mutableMapOf<String, Double>()
        val languageWeights = mutableMapOf<MusicZone, Double>()
        val genreWeights = mutableMapOf<String, Double>()
        val eraWeights = mutableMapOf<String, Double>()
        val moodWeights = mutableMapOf<String, Double>()
        val vocalWeights = mutableMapOf<String, Double>()
        val versionWeights = mutableMapOf<MusicVersionType, Double>()
        val recentArtistWeights = mutableMapOf<String, Double>()
        val recentLanguageWeights = mutableMapOf<MusicZone, Double>()
        val heartBvids = linkedSetOf<String>()
        val heartCanonicals = linkedSetOf<String>()

        // Sort newest-added first (Track.addedAt descending; fallback to original order)
        val ordered = redHeartTracks.sortedByDescending { it.addedAt }
        val recentCutoffCount = (ordered.size / 4).coerceIn(5, 25)

        ordered.forEachIndexed { idx, track ->
            val cand = MusicCandidate(track = track)
            val id = qualityFilter.identify(cand)
            heartBvids += track.bvid
            heartCanonicals += id.canonicalSongKey

            val isRecent = idx < recentCutoffCount || (track.addedAt > 0L && (nowMs - track.addedAt) <= 14L * 86_400_000L)
            val recencyWeight = if (isRecent) 1.45 else 1.0

            if (id.realArtist.length >= 2 && !MusicClassificationEngine.isGenericUploaderName(id.realArtist)) {
                artistWeights[id.realArtist] = (artistWeights[id.realArtist] ?: 0.0) + recencyWeight
                if (isRecent) {
                    recentArtistWeights[id.realArtist] = (recentArtistWeights[id.realArtist] ?: 0.0) + 1.0
                }
            }

            val zone = MusicClassificationEngine.detectKnownArtistZone(id.realArtist)
                ?: classifier.classifyBestZone(cand).zone
                ?: inferSoftZoneFromTitle(track.title)
            if (zone != null) {
                languageWeights[zone] = (languageWeights[zone] ?: 0.0) + recencyWeight
                if (isRecent) {
                    recentLanguageWeights[zone] = (recentLanguageWeights[zone] ?: 0.0) + 1.0
                }
            }

            if (id.versionType != MusicVersionType.UNKNOWN) {
                versionWeights[id.versionType] = (versionWeights[id.versionType] ?: 0.0) + recencyWeight
            }

            // Only extract genre/mood/era/vocal when explicit metadata/title cues exist (never fabricate!)
            val text = "${track.title} ${track.qualityTags.joinToString(" ")}"
            extractGenreCues(text).forEach { g ->
                genreWeights[g] = (genreWeights[g] ?: 0.0) + recencyWeight
            }
            extractMoodCues(text).forEach { m ->
                moodWeights[m] = (moodWeights[m] ?: 0.0) + recencyWeight
            }
            extractEraCue(text)?.let { era ->
                eraWeights[era] = (eraWeights[era] ?: 0.0) + recencyWeight
            }
            extractVocalTypeCue(text, zone)?.let { v ->
                vocalWeights[v] = (vocalWeights[v] ?: 0.0) + recencyWeight
            }
        }

        val allVectors = redHeartTracks.map { similarityEngine.vectorize(it) }
        val tasteCentroids = similarityEngine.clusterTasteCentroids(allVectors, maxClusters = 4)
        val recentCount = (redHeartTracks.size / 4).coerceIn(1, 15).coerceAtMost(allVectors.size)
        val recentTasteVector = if (recentCount > 0) {
            val recentVecs = allVectors.take(recentCount)
            val recentW = List(recentVecs.size) { idx -> 1.0 - (idx.toDouble() / (recentVecs.size + 1.0)) * 0.45 }
            similarityEngine.computeWeightedCentroid(recentVecs, recentW)
        } else null

        val snapshot = MusicTasteSnapshot(
            totalHeartCount = redHeartTracks.size,
            artistWeights = artistWeights,
            languageWeights = languageWeights,
            genreWeights = genreWeights,
            eraWeights = eraWeights,
            moodWeights = moodWeights,
            vocalTypeWeights = vocalWeights,
            versionWeights = versionWeights,
            recentArtistWeights = recentArtistWeights,
            recentLanguageWeights = recentLanguageWeights,
            heartBvids = heartBvids,
            heartCanonicalKeys = heartCanonicals,
            tasteCentroids = tasteCentroids,
            recentTasteVector = recentTasteVector,
            updatedAtMs = nowMs,
        )

        synchronized(lock) {
            cachedSnapshot = snapshot
            lastHeartSignature = signature
        }
        persistSnapshot(snapshot, nowMs)
        return snapshot
    }

    /**
     * Stratified Red-Heart sampling replacing pure random 22-song sampling:
     * - 35% long-term core preference (top artists & primary languages)
     * - 25% recently added Red-Heart songs
     * - 20% high-replay / high-completion songs (from behavior tracker)
     * - 10% under-represented music genres/zones
     * - 10% random exploration samples
     */
    fun buildStratifiedHeartSample(
        redHeartTracks: List<Track>,
        snapshot: MusicTasteSnapshot,
        highEngagementBvids: Set<String> = emptySet(),
        sampleSize: Int = 20,
        seed: Long = System.currentTimeMillis() / 600_000L,
    ): List<Track> {
        if (redHeartTracks.isEmpty()) return emptyList()
        val effectiveSize = sampleSize.coerceAtMost(redHeartTracks.size)
        if (redHeartTracks.size <= effectiveSize) return redHeartTracks

        val rng = Random(seed)
        val picked = mutableListOf<Track>()
        val usedBvids = mutableSetOf<String>()

        fun addUnique(candidates: List<Track>, quota: Int) {
            var added = 0
            for (t in candidates) {
                if (added >= quota || picked.size >= effectiveSize) break
                if (usedBvids.add(t.bvid)) {
                    picked += t
                    added++
                }
            }
        }

        val qCore = (effectiveSize * 0.35).toInt().coerceAtLeast(1)
        val qRecent = (effectiveSize * 0.25).toInt().coerceAtLeast(1)
        val qReplay = (effectiveSize * 0.20).toInt().coerceAtLeast(1)
        val qMinority = (effectiveSize * 0.10).toInt().coerceAtLeast(1)

        // 1. 35% Long-term core preference
        val topArtists = snapshot.topArtists(6).map { it.lowercase(Locale.ROOT) }.toSet()
        val corePool = redHeartTracks.filter { t ->
            val a = classifier.extractRealArtist(MusicCandidate(track = t)).lowercase(Locale.ROOT)
            a in topArtists
        }.shuffled(rng)
        addUnique(corePool, qCore)

        // 2. 25% Recently added Red-Heart tracks
        val recentPool = redHeartTracks.sortedByDescending { it.addedAt }.take((redHeartTracks.size / 3).coerceAtLeast(qRecent))
        addUnique(recentPool, qRecent)

        // 3. 20% High-replay & high-completion tracks
        val replayPool = redHeartTracks.filter { it.bvid in highEngagementBvids }.shuffled(rng)
        addUnique(replayPool, qReplay)

        // 4. 10% Under-represented styles / minority artists
        val minorityPool = redHeartTracks.filter { t ->
            val a = classifier.extractRealArtist(MusicCandidate(track = t)).lowercase(Locale.ROOT)
            a !in topArtists
        }.shuffled(rng)
        addUnique(minorityPool, qMinority)

        // 5. 10% + remainder: random exploration samples
        addUnique(redHeartTracks.shuffled(rng), effectiveSize - picked.size)
        return picked
    }

    private fun persistSnapshot(snapshot: MusicTasteSnapshot, nowMs: Long) {
        val rows = mutableListOf<Triple<String, String, Pair<Double, Int>>>()
        snapshot.artistWeights.entries.sortedByDescending { it.value }.take(80).forEach {
            rows += Triple("artist", it.key, it.value to 1)
        }
        snapshot.languageWeights.forEach { (z, w) ->
            rows += Triple("lang", z.id, w to 1)
        }
        snapshot.genreWeights.entries.sortedByDescending { it.value }.take(30).forEach {
            rows += Triple("genre", it.key, it.value to 1)
        }
        snapshot.moodWeights.entries.sortedByDescending { it.value }.take(20).forEach {
            rows += Triple("mood", it.key, it.value to 1)
        }
        snapshot.eraWeights.forEach { (k, w) -> rows += Triple("era", k, w to 1) }
        snapshot.versionWeights.forEach { (v, w) -> rows += Triple("version", v.id, w to 1) }
        snapshot.tasteCentroids.forEachIndexed { idx, vec ->
            val encoded = vec.values.joinToString(",") { String.format(Locale.US, "%.4f", it) }
            rows += Triple("centroid", "$idx:$encoded", 1.0 to idx)
        }
        snapshot.recentTasteVector?.let { vec ->
            val encoded = vec.values.joinToString(",") { String.format(Locale.US, "%.4f", it) }
            rows += Triple("recent_vec", encoded, 1.0 to 1)
        }
        rows += Triple("meta", "total_hearts", snapshot.totalHeartCount.toDouble() to snapshot.totalHeartCount)
        runCatching { store.saveProfileRows(rows, nowMs) }
    }

    private fun loadFromStore(): MusicTasteSnapshot {
        val rows = runCatching { store.loadProfileRows() }.getOrDefault(emptyList())
        if (rows.isEmpty()) return MusicTasteSnapshot()
        val artists = mutableMapOf<String, Double>()
        val langs = mutableMapOf<MusicZone, Double>()
        val genres = mutableMapOf<String, Double>()
        val moods = mutableMapOf<String, Double>()
        val eras = mutableMapOf<String, Double>()
        val versions = mutableMapOf<MusicVersionType, Double>()
        val centroidsIndexed = mutableListOf<Pair<Int, MusicFeatureVector>>()
        var recentVec: MusicFeatureVector? = null
        var total = 0
        for ((dim, key, meta) in rows) {
            when (dim) {
                "artist" -> artists[key] = meta.first
                "lang" -> MusicZone.entries.firstOrNull { it.id == key }?.let { langs[it] = meta.first }
                "genre" -> genres[key] = meta.first
                "mood" -> moods[key] = meta.first
                "era" -> eras[key] = meta.first
                "version" -> MusicVersionType.entries.firstOrNull { it.id == key }?.let { versions[it] = meta.first }
                "centroid" -> {
                    val payload = key.substringAfter(':', "")
                    val arr = payload.split(',').mapNotNull { it.toFloatOrNull() }.toFloatArray()
                    if (arr.size == MusicFeatureVector.DIM) {
                        centroidsIndexed += meta.second to MusicFeatureVector(arr)
                    }
                }
                "recent_vec" -> {
                    val arr = key.split(',').mapNotNull { it.toFloatOrNull() }.toFloatArray()
                    if (arr.size == MusicFeatureVector.DIM) recentVec = MusicFeatureVector(arr)
                }
                "meta" -> if (key == "total_hearts") total = meta.second
            }
        }
        return MusicTasteSnapshot(
            totalHeartCount = total,
            artistWeights = artists,
            languageWeights = langs,
            genreWeights = genres,
            moodWeights = moods,
            eraWeights = eras,
            versionWeights = versions,
            tasteCentroids = centroidsIndexed.sortedBy { it.first }.map { it.second },
            recentTasteVector = recentVec,
        )
    }

    companion object {
        private val GENRE_RULES: List<Pair<Regex, String>> = listOf(
            Regex("""r&b|节奏布鲁斯""", RegexOption.IGNORE_CASE) to "R&B",
            Regex("""摇滚|rock|乐队|band""", RegexOption.IGNORE_CASE) to "摇滚",
            Regex("""民谣|folk|木吉他""", RegexOption.IGNORE_CASE) to "民谣",
            Regex("""电子|edm|电音|synth|city\s*pop""", RegexOption.IGNORE_CASE) to "电子/CityPop",
            Regex("""古风|国风|戏腔""", RegexOption.IGNORE_CASE) to "古风",
            Regex("""爵士|jazz|蓝调|blues""", RegexOption.IGNORE_CASE) to "爵士/蓝调",
            Regex("""说唱|rap|hip-?hop|嘻哈""", RegexOption.IGNORE_CASE) to "说唱",
            Regex("""动漫|anime|番剧|ost|二次元|vocaloid""", RegexOption.IGNORE_CASE) to "动漫/ACG",
            Regex("""古典|交响|钢琴独奏|指弹|纯音乐|轻音乐""", RegexOption.IGNORE_CASE) to "器乐/纯音",
            Regex("""独立|indie""", RegexOption.IGNORE_CASE) to "独立音乐",
            Regex("""粤语|港乐""", RegexOption.IGNORE_CASE) to "港乐",
        )

        private val MOOD_RULES: List<Pair<Regex, String>> = listOf(
            Regex("""治愈|温柔|安静|助眠|舒缓|晚安|轻柔""", RegexOption.IGNORE_CASE) to "治愈舒缓",
            Regex("""emo|伤感|虐心|孤独|遗憾|深夜|失恋|催泪""", RegexOption.IGNORE_CASE) to "深夜伤感",
            Regex("""燃|热血|高燃|震撼|史诗|蹦迪|节奏感""", RegexOption.IGNORE_CASE) to "高燃节奏",
            Regex("""甜|浪漫|恋爱|心动|夏日|清新|微风""", RegexOption.IGNORE_CASE) to "清新浪漫",
            Regex("""复古|怀旧|经典|老歌""", RegexOption.IGNORE_CASE) to "经典怀旧",
        )

        private val ERA_REGEX = Regex("""(80年代|90年代|00年代|千禧|200\d|201\d|202[0-6]|经典老歌)""")

        fun extractGenreCues(text: String): List<String> =
            GENRE_RULES.mapNotNull { (re, label) -> if (re.containsMatchIn(text)) label else null }

        fun extractMoodCues(text: String): List<String> =
            MOOD_RULES.mapNotNull { (re, label) -> if (re.containsMatchIn(text)) label else null }

        fun extractEraCue(text: String): String? = ERA_REGEX.find(text)?.value

        fun extractVocalTypeCue(text: String, zone: MusicZone?): String? = when {
            zone == MusicZone.INSTRUMENTAL -> "纯音乐"
            Regex("""女声|女歌手|女翻唱""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "女声"
            Regex("""男声|男歌手|男翻唱""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "男声"
            Regex("""乐队|组合|合唱|band""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "组合/乐队"
            else -> null
        }

        private fun inferSoftZoneFromTitle(title: String): MusicZone? = when {
            MusicClassificationEngine.containsKana(title) -> MusicZone.JAPANESE
            Regex("""纯音乐|无人声|钢琴独奏|指弹""", RegexOption.IGNORE_CASE).containsMatchIn(title) -> MusicZone.INSTRUMENTAL
            Regex("""粤语|华语|国语""", RegexOption.IGNORE_CASE).containsMatchIn(title) -> MusicZone.CHINESE
            Regex("""欧美|英文歌""", RegexOption.IGNORE_CASE).containsMatchIn(title) -> MusicZone.ENGLISH
            else -> null
        }
    }
}
