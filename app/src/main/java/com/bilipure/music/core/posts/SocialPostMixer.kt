package com.bilipure.music.core.posts

import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationStrictness
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import kotlin.math.max
import kotlin.math.min

/**
 * Editable local algorithm weights for the 2F Social Posts timeline.
 *
 * Strictly respects 0 values configured in Algorithm Studio:
 * - `exploreRatioPercent == 0` -> `explorationRate == 0f` and `exploreWeight == 0f`
 * - `followedAuthorRatioPercent == 0` -> `prioritizeFollowedCreators == false` and `followWeight == 0f`
 * - `postAiCalibrationEnabled` defaults to `false` (strict opt-in; never auto-enabled by having an API key!)
 */
data class SocialPostAlgorithmConfig(
    val featuredRatio: Float = 0.40f,
    val dailyRatio: Float = 0.25f,
    val dynamicsRatio: Float = 0.35f,
    val maxVideosPerTen: Int = 3,
    val preventConsecutiveSameAuthor: Boolean = true,
    val preventConsecutiveVideos: Boolean = true,
    val allowFollowingHistoryFallback: Boolean = true,
    val prioritizeFollowedCreators: Boolean = true,
    val explorationRate: Float = 0.10f,
    val aiCalibrationEnabled: Boolean = false,
    val aiCalibrationMode: AiCalibrationMode = AiCalibrationMode.OFF,
    val aiCalibrationStrength: Int = 60,
    val autoLearnBehavior: Boolean = true,
    val qualityWeight: Float = 0.30f,
    val interestWeight: Float = 0.25f,
    val engagementWeight: Float = 0.15f,
    val freshnessWeight: Float = 0.10f,
    val creatorWeight: Float = 0.08f,
    val followWeight: Float = 0.07f,
    val exploreWeight: Float = 0.05f,
    val maxConsecutiveSameTopic: Int = 2,
    val newAuthorRatioPercent: Int = 20,
    val maxPublishAgeDays: Int = 0,
    val cooldownExposedDays: Int = 1,
    val cooldownReadDays: Int = 5,
    val includeKeywords: List<String> = emptyList(),
    val excludeKeywords: List<String> = emptyList(),
    val preferredAuthors: List<String> = emptyList(),
    val blockedAuthors: List<String> = emptyList(),
    val shareLongTermInterest: Boolean = true,
    val explicitCategoryStrengths: Map<String, Int> = emptyMap(),
    val strictness: RecommendationStrictness = RecommendationStrictness.BALANCED,
    val imageFormRatio: Float = 0.35f,
    val articleFormRatio: Float = 0.20f,
    val textFormRatio: Float = 0.20f,
    val videoFormRatio: Float = 0.15f,
    val quoteFormRatio: Float = 0.10f,
) {
    data class ScoreWeights(
        val quality: Double,
        val interest: Double,
        val engagement: Double,
        val freshness: Double,
        val creator: Double,
        val follow: Double,
        val explore: Double,
    )

    fun normalizedScoreWeights(profileReady: Boolean): ScoreWeights {
        val interestScale = if (profileReady) 1.0 else 0.42
        val qualityScale = if (profileReady) 1.0 else 1.32
        val effExplore = if (explorationRate <= 0.001f) 0.0 else (exploreWeight.coerceAtLeast(0f).toDouble() + explorationRate.coerceIn(0f, 0.4f) * 0.4)
        val effFollow = if (!prioritizeFollowedCreators && followWeight <= 0.001f) 0.0 else followWeight.coerceAtLeast(0f).toDouble()
        val raw = doubleArrayOf(
            qualityWeight.coerceAtLeast(0f) * qualityScale,
            interestWeight.coerceAtLeast(0f) * interestScale,
            engagementWeight.coerceAtLeast(0f).toDouble(),
            freshnessWeight.coerceAtLeast(0f).toDouble(),
            creatorWeight.coerceAtLeast(0f).toDouble(),
            effFollow,
            effExplore,
        )
        val sum = raw.sum().coerceAtLeast(0.001)
        return ScoreWeights(
            quality = raw[0] / sum,
            interest = raw[1] / sum,
            engagement = raw[2] / sum,
            freshness = raw[3] / sum,
            creator = raw[4] / sum,
            follow = raw[5] / sum,
            explore = raw[6] / sum,
        )
    }

    fun creatorBucketRatios(): BiliCreatorPool.BucketRatios {
        // Strictly respect 0 when user sets newAuthorRatioPercent = 0!
        val fresh = (newAuthorRatioPercent / 100f).coerceIn(0f, 0.45f)
        val remaining = (1f - fresh).coerceAtLeast(0.4f)
        return BiliCreatorPool.BucketRatios(
            quality = remaining * 0.56f,
            interest = remaining * 0.31f,
            fresh = fresh,
            stale = remaining * 0.13f,
        ).normalized()
    }

    companion object {
        fun fromStudio(profile: RecommendationProfile): SocialPostAlgorithmConfig {
            val explore = (profile.exploreRatioPercent / 100f).coerceIn(0f, 0.4f)
            val followEnabled = profile.followedAuthorRatioPercent > 0
            val explicitPostAi = profile.postAiCalibrationEnabled && profile.aiCalibrationMode != AiCalibrationMode.OFF
            return SocialPostAlgorithmConfig(
                explorationRate = explore,
                exploreWeight = if (explore <= 0.001f) 0f else 0.05f,
                prioritizeFollowedCreators = followEnabled,
                followWeight = if (followEnabled) (0.04f + profile.followedAuthorRatioPercent / 100f * 0.08f) else 0f,
                preventConsecutiveSameAuthor = profile.maxConsecutiveSameAuthor <= 1,
                maxConsecutiveSameTopic = profile.maxConsecutiveSameTopic.coerceIn(1, 5),
                freshnessWeight = if (profile.freshnessPreference <= 0) 0f else (0.04f + profile.freshnessPreference / 100f * 0.12f),
                engagementWeight = if (profile.popularityPreference <= 0) 0f else (0.04f + profile.popularityPreference / 100f * 0.14f),
                qualityWeight = if (profile.qualityRequirement <= 0) 0.10f else (0.20f + profile.qualityRequirement / 100f * 0.16f),
                interestWeight = if (profile.interestMatchStrength <= 0) 0f else (0.08f + profile.interestMatchStrength / 100f * 0.22f),
                aiCalibrationEnabled = explicitPostAi,
                aiCalibrationMode = if (explicitPostAi) profile.aiCalibrationMode else AiCalibrationMode.OFF,
                aiCalibrationStrength = profile.aiCalibrationStrength.coerceIn(0, 100),
                autoLearnBehavior = profile.autoLearnBehavior,
                newAuthorRatioPercent = profile.newAuthorRatioPercent.coerceIn(0, 50),
                maxPublishAgeDays = profile.maxPublishAgeDays.coerceAtLeast(0),
                cooldownExposedDays = profile.cooldownExposedDays.coerceIn(0, 30),
                cooldownReadDays = profile.cooldownWatch10sDays.coerceIn(1, 30),
                includeKeywords = profile.includeKeywords,
                excludeKeywords = profile.excludeKeywords,
                preferredAuthors = profile.preferredAuthors,
                blockedAuthors = profile.blockedAuthors,
                shareLongTermInterest = profile.shareLongTermInterest,
                explicitCategoryStrengths = profile.videoCategoryStrengths,
                strictness = profile.strictness,
            )
        }
    }

    fun normalizedRatios(hasDynamicsPool: Boolean): Triple<Float, Float, Float> {
        val f = featuredRatio.coerceAtLeast(0f)
        val d = dailyRatio.coerceAtLeast(0f)
        val dyn = if (hasDynamicsPool) dynamicsRatio.coerceAtLeast(0f) else 0f
        val sum = f + d + dyn
        return if (sum <= 0.001f) {
            if (hasDynamicsPool) Triple(0.40f, 0.25f, 0.35f) else Triple(0.60f, 0.40f, 0f)
        } else {
            Triple(f / sum, d / sum, dyn / sum)
        }
    }
}

/**
 * Quality-gated, multi-objective mixing, deduplication, and diversity scheduler for MikuMiku's 2F timeline.
 *
 * Strict Priority Order:
 * 1. User explicit blocks & Algorithm Studio exclusions
 * 2. Hard Content Admission Gate (C-tier spam/lottery/bare-forward is PERMANENTLY excluded; NEVER resurrected!)
 * 3. Stable identity, cross-format, & near-duplicate dedup
 * 4. Interest match + intrinsic content quality (S/A before B; quality gap guard defers weak source quotas)
 * 5. Author & topic diversity (including cross-page tail)
 * 6. Source & content-form soft ratios
 * 7. Exploration slots (only S/A quality!)
 */
object SocialPostMixer {

    private const val SOURCE_QUOTA_QUALITY_GAP = 0.16

    data class MixRequest(
        val featured: List<PostFeedItem>,
        val daily: List<PostFeedItem>,
        val dynamics: List<PostFeedItem>,
        val alreadyDisplayedStableIds: Set<String> = emptySet(),
        val alreadyDisplayedVideoBvids: Set<String> = emptySet(),
        val sessionSeenStableIds: Set<String> = emptySet(),
        val sessionSeenCanonicalIds: Set<String> = emptySet(),
        val sessionSeenVideoBvids: Set<String> = emptySet(),
        val sessionSeenFingerprints: List<ContentSimilarity.ContentFingerprint> = emptyList(),
        val sessionSeenMediaFingerprints: Set<String> = emptySet(),
        val recentlyExposedIds: Map<String, Long> = emptyMap(),
        val feedback: ArticleFeedbackProfile = ArticleFeedbackProfile(),
        val interestKeywords: List<String> = emptyList(),
        val shortTermKeywords: List<String> = emptyList(),
        val sessionKeywords: List<String> = emptyList(),
        val accountAuthorPrefs: Map<Long, Double> = emptyMap(),
        val filter: PostContentFilter = PostContentFilter.ALL,
        val targetCount: Int = 20,
        val isFirstPage: Boolean = true,
        val nowSec: Long = System.currentTimeMillis() / 1000L,
        val config: SocialPostAlgorithmConfig = SocialPostAlgorithmConfig(),
        val interestAuthorMids: List<Long> = emptyList(),
        val previousPageTail: List<PostFeedItem> = emptyList(),
        val aiScoreDeltas: Map<String, Double> = emptyMap(),
        val aiReasonTags: Map<String, String> = emptyMap(),
    )

    data class MixResult(
        val items: List<PostFeedItem>,
        val consumedStableIds: Set<String>,
        val sourceCounts: Map<PostSource, Int>,
        val rankedById: Map<String, PostFeedRanker.RankedPost> = emptyMap(),
        val dedupDroppedCount: Int = 0,
        val lowQualityDroppedCount: Int = 0,
        val explorationPickedCount: Int = 0,
    )

    fun fingerprintOf(post: PostFeedItem): ContentSimilarity.ContentFingerprint {
        val cid = post.rawArticle.canonicalRecId.ifBlank { post.stableId }
        val effectiveTitle = post.title.ifBlank { post.bodyText.take(96) }
        val coverUrl = post.media.firstOrNull()?.url.orEmpty().ifBlank { post.rawArticle.coverUrl }
        return ContentSimilarity.fingerprintOf(
            contentId = cid,
            title = effectiveTitle,
            secondaryId = post.rawArticle.secondaryRecId,
            authorMid = post.author.mid,
            coverUrl = coverUrl,
        )
    }

    fun mediaFingerprintOf(post: PostFeedItem): String {
        val photoKeys = post.media
            .filterNot { it.isVideoCover }
            .take(3)
            .map { ContentSimilarity.normalizeCoverKey(it.url) }
            .filter { it.isNotBlank() }
        if (photoKeys.isEmpty()) return ""
        val dayBucket = if (post.publishTimeSec > 0L) post.publishTimeSec / 86_400L else 0L
        return "${post.author.mid}|${photoKeys.joinToString(",")}|$dayBucket"
    }

    fun mergeAndDeduplicate(
        featured: List<PostFeedItem>,
        daily: List<PostFeedItem>,
        dynamics: List<PostFeedItem>,
        feedback: ArticleFeedbackProfile = ArticleFeedbackProfile(),
        alreadyDisplayedStableIds: Set<String> = emptySet(),
        alreadyDisplayedVideoBvids: Set<String> = emptySet(),
        sessionSeenStableIds: Set<String> = emptySet(),
        sessionSeenCanonicalIds: Set<String> = emptySet(),
        sessionSeenVideoBvids: Set<String> = emptySet(),
        sessionSeenFingerprints: List<ContentSimilarity.ContentFingerprint> = emptyList(),
        sessionSeenMediaFingerprints: Set<String> = emptySet(),
        config: SocialPostAlgorithmConfig = SocialPostAlgorithmConfig(),
    ): List<PostFeedItem> {
        val byStableId = LinkedHashMap<String, PostFeedItem>()
        val byCanonicalId = HashMap<String, String>()
        val byVideoBvid = HashMap<String, String>()
        val seenBareForwardOrig = HashSet<String>()
        val batchFingerprints = ArrayList<ContentSimilarity.ContentFingerprint>()
        val batchMediaFps = HashSet<String>()

        val ordered = buildList(dynamics.size + daily.size + featured.size) {
            addAll(dynamics)
            addAll(daily)
            addAll(featured)
        }

        for (post in ordered) {
            if (!passesSafetyAndFeedback(post, feedback, config)) continue
            if (post.stableId in alreadyDisplayedStableIds || post.stableId in sessionSeenStableIds) continue

            val isSubstantiveQuote = post.contentType == PostContentType.QUOTE && !post.isPlainForwardWithoutComment
            val canonicalId = post.rawArticle.canonicalRecId
            val secondaryId = if (isSubstantiveQuote) "" else post.rawArticle.secondaryRecId
            if (canonicalId.isNotBlank() && canonicalId in sessionSeenCanonicalIds) continue
            if (secondaryId.isNotBlank() && secondaryId in sessionSeenCanonicalIds) continue

            if (!isSubstantiveQuote && post.videoBvid.isNotBlank()) {
                if (post.videoBvid in alreadyDisplayedVideoBvids || post.videoBvid in sessionSeenVideoBvids) continue
                val existingVideoKey = byVideoBvid[post.videoBvid]
                if (existingVideoKey != null && existingVideoKey != post.stableId) {
                    val prev = byStableId[existingVideoKey]
                    if (prev != null) byStableId[existingVideoKey] = mergeProvenance(prev, post)
                    continue
                }
            }

            if (post.isPlainForwardWithoutComment && post.quote?.origDynamicId?.isNotBlank() == true) {
                val origKey = post.quote.origDynamicId
                if (!seenBareForwardOrig.add(origKey)) continue
            }

            val existingCanonicalKey = (canonicalId.takeIf(String::isNotBlank)?.let { byCanonicalId[it] })
                ?: (secondaryId.takeIf(String::isNotBlank)?.let { byCanonicalId[it] })
            if (existingCanonicalKey != null && existingCanonicalKey != post.stableId) {
                val prev = byStableId[existingCanonicalKey]
                if (prev != null) byStableId[existingCanonicalKey] = mergeProvenance(prev, post)
                continue
            }

            val existing = byStableId[post.stableId]
            if (existing == null) {
                val fp = fingerprintOf(post)
                val mediaFp = if (!isSubstantiveQuote && fp.normTitle.length < 8) mediaFingerprintOf(post) else ""
                if (mediaFp.isNotBlank()) {
                    if (mediaFp in sessionSeenMediaFingerprints || !batchMediaFps.add(mediaFp)) continue
                }
                val isArticle = post.contentType == PostContentType.ARTICLE
                val hasStrongFpSignal = fp.coverKey.isNotBlank() || fp.normTitle.length >= 24 || (isArticle && fp.normTitle.length >= 8)
                if (!isSubstantiveQuote && hasStrongFpSignal) {
                    if (sessionSeenFingerprints.any { isSocialNearDuplicate(fp, it, isArticle) }) continue
                    if (batchFingerprints.any { isSocialNearDuplicate(fp, it, isArticle) }) continue
                    batchFingerprints += fp
                } else if (!isSubstantiveQuote && fp.normTitle.length >= 10) {
                    if (sessionSeenFingerprints.any { it.normTitle == fp.normTitle && (it.authorMid == fp.authorMid || fp.normTitle.length >= 18) }) {
                        continue
                    }
                    if (batchFingerprints.any { it.authorMid > 0L && it.authorMid == fp.authorMid && it.normTitle == fp.normTitle }) {
                        continue
                    }
                    batchFingerprints += fp
                }
                byStableId[post.stableId] = post
                if (canonicalId.isNotBlank()) byCanonicalId[canonicalId] = post.stableId
                if (secondaryId.isNotBlank()) byCanonicalId[secondaryId] = post.stableId
                if (!isSubstantiveQuote && post.videoBvid.isNotBlank()) {
                    byVideoBvid[post.videoBvid] = post.stableId
                }
            } else {
                byStableId[post.stableId] = mergeProvenance(existing, post)
            }
        }
        return byStableId.values.toList()
    }

    private fun isSocialNearDuplicate(
        candidate: ContentSimilarity.ContentFingerprint,
        existing: ContentSimilarity.ContentFingerprint,
        isArticle: Boolean,
    ): Boolean {
        if (candidate.coverKey.isNotBlank() && candidate.coverKey == existing.coverKey &&
            candidate.normTitle.length >= 8 && candidate.normTitle == existing.normTitle
        ) return true
        val sameAuthor = candidate.authorMid > 0L && candidate.authorMid == existing.authorMid
        if (sameAuthor && ContentSimilarity.isNearDuplicate(candidate, existing)) return true
        if ((isArticle || (candidate.normTitle.length >= 24 && existing.normTitle.length >= 24)) &&
            ContentSimilarity.isNearDuplicate(candidate, existing)
        ) {
            return true
        }
        return false
    }

    /**
     * Produces a quality-gated, diversified, multi-objective ranked batch for 「为你推荐」.
     * C-tier spam/lottery/bare-forward items are UNCONDITIONALLY dropped and NEVER resurrected!
     */
    fun mixForYou(req: MixRequest): MixResult {
        val rawTotal = req.featured.size + req.daily.size + req.dynamics.size
        var merged = mergeAndDeduplicate(
            featured = req.featured,
            daily = req.daily,
            dynamics = req.dynamics,
            feedback = req.feedback,
            alreadyDisplayedStableIds = req.alreadyDisplayedStableIds,
            alreadyDisplayedVideoBvids = req.alreadyDisplayedVideoBvids,
            sessionSeenStableIds = req.sessionSeenStableIds,
            sessionSeenCanonicalIds = req.sessionSeenCanonicalIds,
            sessionSeenVideoBvids = req.sessionSeenVideoBvids,
            sessionSeenFingerprints = req.sessionSeenFingerprints,
            sessionSeenMediaFingerprints = req.sessionSeenMediaFingerprints,
            config = req.config,
        ).filter { it.matchesFilter(req.filter) }
        val dedupDropped = (rawTotal - merged.size).coerceAtLeast(0)

        // Single-pass HARD Admission Gate BEFORE any anti-blank fallback:
        // Score once, permanently reject C-tier spam/giveaway/flame-war/bare-forward, and reuse in Ranker!
        val precomputedQualities = HashMap<String, PostQualityScorer.QualityBreakdown>(merged.size * 2)
        fun filterAdmissible(list: List<PostFeedItem>): List<PostFeedItem> =
            list.filter { item ->
                val q = precomputedQualities.getOrPut(item.stableId) {
                    PostQualityScorer.score(item, nowSec = req.nowSec)
                }
                q.tier != PostQualityScorer.ContentTier.C
            }

        val beforeGate = merged.size
        merged = filterAdmissible(merged)
        var lowQualityDropped = (beforeGate - merged.size).coerceAtLeast(0)

        // Anti-blank safety net ONLY for cold empty initial screen — STILL enforces strict C-tier rejection!
        if (merged.isEmpty() && req.isFirstPage && req.alreadyDisplayedStableIds.isEmpty() &&
            (req.sessionSeenStableIds.isNotEmpty() || req.sessionSeenCanonicalIds.isNotEmpty() || req.sessionSeenFingerprints.isNotEmpty())
        ) {
            val relaxed = mergeAndDeduplicate(
                featured = req.featured,
                daily = req.daily,
                dynamics = req.dynamics,
                feedback = req.feedback,
                alreadyDisplayedStableIds = req.alreadyDisplayedStableIds,
                alreadyDisplayedVideoBvids = req.alreadyDisplayedVideoBvids,
                config = req.config,
            ).filter { it.matchesFilter(req.filter) }
            val admitted = filterAdmissible(relaxed)
            lowQualityDropped += (relaxed.size - admitted.size).coerceAtLeast(0)
            merged = admitted
        }

        if (merged.isEmpty()) {
            return MixResult(emptyList(), emptySet(), emptyMap(), emptyMap(), dedupDropped, lowQualityDropped, 0)
        }

        val rankedList = PostFeedRanker.rank(merged, req, precomputedQualities)
        val ranked = rankedList.associateBy { it.post.stableId }
        fun rankedQueue(sourceMatch: (PostFeedItem) -> Boolean) = ArrayDeque(
            merged.filter(sourceMatch)
                .sortedByDescending { ranked[it.stableId]?.score ?: 0.0 }
                .map { ranked[it.stableId]?.post ?: it },
        )
        val dynQueue = rankedQueue { it.primarySource == PostSource.DYNAMICS || it.primarySource == PostSource.FOLLOWING_HISTORY }
        val dailyQueue = rankedQueue { it.primarySource == PostSource.DAILY }
        val featQueue = rankedQueue { it.primarySource == PostSource.FEATURED || it.primarySource == PostSource.TOPIC }

        val (featRatio, dailyRatio, dynRatio) = req.config.normalizedRatios(hasDynamicsPool = dynQueue.isNotEmpty())
        val enforceVideoDiversity = req.filter == PostContentFilter.ALL && req.config.maxVideosPerTen > 0
        val targetExploreSlots = if (req.filter == PostContentFilter.ALL) {
            PostFeedRanker.explorationSlots(min(req.targetCount, merged.size), req.config.explorationRate)
        } else 0
        val targetNewAuthorSlots = if (req.filter == PostContentFilter.ALL && req.config.newAuthorRatioPercent > 0) {
            kotlin.math.round(min(req.targetCount, merged.size) * (req.config.newAuthorRatioPercent / 100f).coerceIn(0f, 0.35f)).toInt()
        } else 0
        val isColdStartUser = req.interestKeywords.size + req.shortTermKeywords.size + req.sessionKeywords.size < 3 &&
            req.interestAuthorMids.isEmpty() &&
            req.config.includeKeywords.isEmpty() &&
            req.config.explicitCategoryStrengths.values.none { it > 0 }
        val hasSingleExplicitDomain = req.config.explicitCategoryStrengths.values.count { it > 0 } == 1
        // Domain diversity cap prevents single-domain takeover (especially on cold-start feeds!)
        val maxItemsPerDomain = when {
            req.filter != PostContentFilter.ALL || hasSingleExplicitDomain -> req.targetCount
            isColdStartUser -> max(3, (req.targetCount * 0.30).toInt())
            else -> max(4, (req.targetCount * 0.45).toInt())
        }
        var explorePicked = 0
        var newAuthorPicked = 0
        val domainCounts = HashMap<String, Int>()
        val authorTotalCounts = HashMap<String, Int>()

        val result = ArrayList<PostFeedItem>(min(req.targetCount, merged.size))
        val counts = mutableMapOf(
            PostSource.FEATURED to 0,
            PostSource.DAILY to 0,
            PostSource.DYNAMICS to 0,
        )

        val pools = listOf(
            PostSource.FEATURED to featQueue,
            PostSource.DAILY to dailyQueue,
            PostSource.DYNAMICS to dynQueue,
        )

        fun effectiveDomainOf(item: PostFeedItem): String =
            ranked[item.stableId]?.inferredDomain
                ?: item.topicLabel.takeIf { it.isNotBlank() }
                ?: "生活日常"

        fun authorKeyOf(item: PostFeedItem): String =
            if (item.author.mid > 0L) "m:${item.author.mid}" else "n:${item.author.name.lowercase()}"

        fun hasAnySATierRemaining(): Boolean = pools.any { (_, q) ->
            q.any { item ->
                val tier = ranked[item.stableId]?.quality?.tier ?: PostQualityScorer.ContentTier.A
                tier == PostQualityScorer.ContentTier.S || tier == PostQualityScorer.ContentTier.A
            }
        }

        fun globalBestScoreRemaining(): Double = pools.maxOfOrNull { (_, q) ->
            q.firstOrNull()?.let { ranked[it.stableId]?.score } ?: Double.NEGATIVE_INFINITY
        } ?: Double.NEGATIVE_INFINITY

        fun pickCandidateFrom(
            queue: ArrayDeque<PostFeedItem>,
            strictLevel: Int,
            preferExplore: Boolean = false,
            preferNewAuthor: Boolean = false,
            globalBest: Double = Double.NEGATIVE_INFINITY,
            saAvailable: Boolean = false,
            allowCleanSourceIntro: Boolean = false,
        ): PostFeedItem? {
            if (queue.isEmpty()) return null
            val timeline = req.previousPageTail + result
            val last = timeline.lastOrNull()
            val prev2 = timeline.getOrNull(timeline.lastIndex - 1)
            val recent12 = timeline.takeLast(12)
            val recent10 = timeline.takeLast(10)
            val recent6 = timeline.takeLast(6)
            val recentVideoCount = recent10.count { it.isVideo }
            val lastDomain = last?.let { effectiveDomainOf(it) }.orEmpty()
            val recentSameTopic = if (last == null || lastDomain.isBlank()) 0 else {
                var n = 0
                for (item in timeline.asReversed()) {
                    if (effectiveDomainOf(item).equals(lastDomain, ignoreCase = true)) n++ else break
                }
                n
            }

            val idx = queue.indexOfFirst { cand ->
                val rp = ranked[cand.stableId]
                val tier = rp?.quality?.tier ?: PostQualityScorer.ContentTier.A
                // C-tier is NEVER picked at ANY strictLevel!
                if (tier == PostQualityScorer.ContentTier.C) return@indexOfFirst false
                if (preferExplore && rp?.explore != true) return@indexOfFirst false
                if (preferNewAuthor && (rp?.isNewAuthor != true || tier !in setOf(PostQualityScorer.ContentTier.S, PostQualityScorer.ContentTier.A))) {
                    return@indexOfFirst false
                }

                // First-5 quality protection & quality gap guard (enforced at strictLevel 0 and 1!)
                if (strictLevel <= 1) {
                    if (saAvailable && tier == PostQualityScorer.ContentTier.B) return@indexOfFirst false
                    if (req.isFirstPage && result.size < 5 && (rp?.quality?.risk ?: 0.0) >= 0.35) {
                        return@indexOfFirst false
                    }
                    // Defer this source's quota when its candidate trails global best by a wide quality gap
                    // (except for clean risk<0.20 S/A first-5 source diversity intro slots on cold start)
                    val bypassGapForCleanIntro = allowCleanSourceIntro &&
                        tier in setOf(PostQualityScorer.ContentTier.S, PostQualityScorer.ContentTier.A) &&
                        (rp?.quality?.risk ?: 1.0) < 0.20
                    if (strictLevel == 0 && !bypassGapForCleanIntro && globalBest > Double.NEGATIVE_INFINITY && rp != null &&
                        (globalBest - rp.score) > SOURCE_QUOTA_QUALITY_GAP
                    ) {
                        return@indexOfFirst false
                    }
                }
                if (strictLevel >= 2) return@indexOfFirst true

                if (req.config.preventConsecutiveSameAuthor && last != null && sameAuthor(last, cand)) {
                    return@indexOfFirst false
                }
                val aKey = authorKeyOf(cand)
                if (strictLevel == 0) {
                    if (recent6.any { sameAuthor(it, cand) }) return@indexOfFirst false
                    if ((authorTotalCounts[aKey] ?: 0) >= 2) return@indexOfFirst false
                } else if (strictLevel == 1) {
                    if ((authorTotalCounts[aKey] ?: 0) >= 2) return@indexOfFirst false
                }
                if (last != null && cand.relatedContentKey.isNotBlank() && cand.relatedContentKey == last.relatedContentKey) {
                    return@indexOfFirst false
                }

                // Cross-author Same-Event Throttling at strictLevel 0 (prevent multiple bloggers covering the exact same event)
                if (strictLevel == 0) {
                    val candTokens = rp?.eventTokens.orEmpty()
                    if (candTokens.size >= 10 && recent12.any { prev ->
                            val prevTokens = ranked[prev.stableId]?.eventTokens ?: PostSemanticMatcher.eventTokens(prev)
                            PostSemanticMatcher.isSameEventCluster(candTokens, prevTokens)
                        }
                    ) {
                        return@indexOfFirst false
                    }
                }

                if (enforceVideoDiversity && cand.isVideo) {
                    if (req.config.preventConsecutiveVideos && last?.isVideo == true) return@indexOfFirst false
                    if (recentVideoCount >= req.config.maxVideosPerTen) return@indexOfFirst false
                }

                // Domain diversity (enforced at strictLevel 0; relaxed gracefully at level 1 when pool has few domains)
                val candDomain = effectiveDomainOf(cand)
                if (strictLevel == 0 && req.filter == PostContentFilter.ALL && candDomain.isNotBlank()) {
                    if (last != null && candDomain.equals(lastDomain, ignoreCase = true) &&
                        recentSameTopic >= req.config.maxConsecutiveSameTopic
                    ) return@indexOfFirst false
                    if ((domainCounts[candDomain] ?: 0) >= maxItemsPerDomain) return@indexOfFirst false
                }

                if (strictLevel == 0 && req.filter == PostContentFilter.ALL && result.isNotEmpty()) {
                    val candForm = formOf(cand)
                    if (candForm == "article" && last != null && prev2 != null &&
                        formOf(last) == "article" && formOf(prev2) == "article"
                    ) return@indexOfFirst false
                    val behind = formsBehindQuota(result, req.config)
                    if (behind.isNotEmpty() && candForm !in behind &&
                        queue.any { other -> formOf(other) in behind }
                    ) return@indexOfFirst false
                }
                true
            }
            return if (idx >= 0) queue.removeAt(idx) else null
        }

        fun pickWithFallback(
            preferredOrder: List<Pair<PostSource, ArrayDeque<PostFeedItem>>>,
            wantExploreSlot: Boolean,
            wantNewAuthorSlot: Boolean,
            cleanIntroSource: PostSource? = null,
        ): Pair<PostSource, PostFeedItem>? {
            val globalBest = globalBestScoreRemaining()
            val saAvailable = hasAnySATierRemaining()
            if (cleanIntroSource != null) {
                preferredOrder.firstOrNull { it.first == cleanIntroSource }?.let { (src, q) ->
                    pickCandidateFrom(
                        q,
                        strictLevel = 0,
                        globalBest = globalBest,
                        saAvailable = saAvailable,
                        allowCleanSourceIntro = true,
                    )?.let { return src to it }
                }
            }
            if (wantNewAuthorSlot) {
                for ((src, q) in preferredOrder) {
                    pickCandidateFrom(q, strictLevel = 0, preferNewAuthor = true, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
                }
                for ((src, q) in preferredOrder) {
                    pickCandidateFrom(q, strictLevel = 1, preferNewAuthor = true, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
                }
            }
            if (wantExploreSlot) {
                for ((src, q) in preferredOrder) {
                    pickCandidateFrom(q, strictLevel = 0, preferExplore = true, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
                }
                for ((src, q) in preferredOrder) {
                    pickCandidateFrom(q, strictLevel = 1, preferExplore = true, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
                }
            }
            // Level 0: full diversity + quality gap guard + S/A priority
            for ((src, q) in preferredOrder) {
                pickCandidateFrom(q, strictLevel = 0, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
            }
            // Level 1: relax form quota & quality gap, still enforce author/domain/same-event caps & S/A priority!
            val byScoreOrder = preferredOrder.sortedByDescending { (_, q) ->
                q.firstOrNull()?.let { ranked[it.stableId]?.score } ?: Double.NEGATIVE_INFINITY
            }
            for ((src, q) in byScoreOrder) {
                pickCandidateFrom(q, strictLevel = 1, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
            }
            // Level 2: allow remaining B-tier / relaxed diversity (C-tier is STILL permanently blocked!)
            for ((src, q) in byScoreOrder) {
                pickCandidateFrom(q, strictLevel = 2, globalBest = globalBest, saAvailable = saAvailable)?.let { return src to it }
            }
            return null
        }

        while (result.size < req.targetCount && pools.any { it.second.isNotEmpty() }) {
            val pos = result.size
            val totalPicked = max(1, pos)

            val wantExplore = targetExploreSlots > 0 &&
                explorePicked < targetExploreSlots &&
                pos >= 3 && (pos % 5 == 4)
            val wantNewAuthor = !wantExplore &&
                targetNewAuthorSlots > 0 &&
                newAuthorPicked < targetNewAuthorSlots &&
                pos >= 2 && (pos % 4 == 2)

            // Quality-constrained source ordering: only promote DYNAMICS/DAILY early if they hold an S/A candidate!
            val dynHasQuality = dynQueue.firstOrNull()?.let {
                val rp = ranked[it.stableId]
                rp != null && rp.quality.tier in setOf(PostQualityScorer.ContentTier.S, PostQualityScorer.ContentTier.A)
            } == true
            val dailyHasQuality = dailyQueue.firstOrNull()?.let {
                val rp = ranked[it.stableId]
                rp != null && rp.quality.tier in setOf(PostQualityScorer.ContentTier.S, PostQualityScorer.ContentTier.A)
            } == true

            val orderedSources: List<Pair<PostSource, ArrayDeque<PostFeedItem>>> = when {
                req.isFirstPage && pos == 1 && (counts[PostSource.DYNAMICS] ?: 0) == 0 && dynHasQuality -> {
                    listOf(PostSource.DYNAMICS to dynQueue, PostSource.FEATURED to featQueue, PostSource.DAILY to dailyQueue)
                }
                req.isFirstPage && pos == 2 && (counts[PostSource.DAILY] ?: 0) == 0 && dailyHasQuality -> {
                    listOf(PostSource.DAILY to dailyQueue, PostSource.FEATURED to featQueue, PostSource.DYNAMICS to dynQueue)
                }
                else -> {
                    val deficits = listOf(
                        Triple(PostSource.FEATURED, featQueue, featRatio - (counts[PostSource.FEATURED] ?: 0).toFloat() / totalPicked),
                        Triple(PostSource.DAILY, dailyQueue, dailyRatio - (counts[PostSource.DAILY] ?: 0).toFloat() / totalPicked),
                        Triple(PostSource.DYNAMICS, dynQueue, dynRatio - (counts[PostSource.DYNAMICS] ?: 0).toFloat() / totalPicked),
                    ).filter { it.second.isNotEmpty() }
                        .sortedByDescending { it.third }
                    deficits.map { it.first to it.second }
                }
            }

            val cleanIntroSource: PostSource? = when {
                req.isFirstPage && pos == 1 && (counts[PostSource.DYNAMICS] ?: 0) == 0 && dynHasQuality -> PostSource.DYNAMICS
                req.isFirstPage && pos == 2 && (counts[PostSource.DAILY] ?: 0) == 0 && dailyHasQuality -> PostSource.DAILY
                else -> null
            }

            val chosen = pickWithFallback(
                orderedSources,
                wantExploreSlot = wantExplore,
                wantNewAuthorSlot = wantNewAuthor,
                cleanIntroSource = cleanIntroSource,
            ) ?: break
            result += chosen.second
            counts[chosen.first] = (counts[chosen.first] ?: 0) + 1
            val chosenDomain = effectiveDomainOf(chosen.second)
            domainCounts[chosenDomain] = (domainCounts[chosenDomain] ?: 0) + 1
            val aKey = authorKeyOf(chosen.second)
            authorTotalCounts[aKey] = (authorTotalCounts[aKey] ?: 0) + 1
            if (ranked[chosen.second.stableId]?.explore == true) explorePicked++
            if (ranked[chosen.second.stableId]?.isNewAuthor == true) newAuthorPicked++
        }

        return MixResult(
            items = result,
            consumedStableIds = result.mapTo(HashSet()) { it.stableId },
            sourceCounts = counts.filterValues { it > 0 },
            rankedById = ranked,
            dedupDroppedCount = dedupDropped,
            lowQualityDroppedCount = lowQualityDropped,
            explorationPickedCount = explorePicked,
        )
    }

    /**
     * Strict reverse-chronological filter & dedup for 「只看关注」.
     * ONLY verified followed creators appear (strictly checked against [verifiedFollowedMids] when non-empty
     * so unfollowed creators NEVER linger in Following!).
     */
    fun filterStrictFollowing(
        items: List<PostFeedItem>,
        verifiedFollowedMids: Set<Long>,
        feedback: ArticleFeedbackProfile,
        filter: PostContentFilter = PostContentFilter.ALL,
        alreadyDisplayedStableIds: Set<String> = emptySet(),
        followingsRegistry: FollowingsRegistry? = null,
    ): List<PostFeedItem> {
        val seen = HashSet<String>(alreadyDisplayedStableIds)
        return items
            .asSequence()
            .filter { post ->
                if (post.author.mid <= 0L) return@filter false
                if (followingsRegistry != null) {
                    val signal = if (post.rawArticle.isAuthorFollowed) {
                        FollowRelationSignal.FOLLOWED
                    } else {
                        FollowRelationSignal.UNKNOWN
                    }
                    followingsRegistry.isAllowedInFollowingFeed(
                        authorMid = post.author.mid,
                        relationSignal = signal,
                        fromHistoryFallback = post.primarySource == PostSource.FOLLOWING_HISTORY,
                    )
                } else if (verifiedFollowedMids.isNotEmpty()) {
                    post.author.mid in verifiedFollowedMids
                } else {
                    post.author.isFollowedVerified
                }
            }
            .filter { passesSafetyAndFeedback(it, feedback) }
            .filter { it.matchesFilter(filter) }
            .filter { seen.add(it.stableId) }
            .sortedByDescending { it.publishTimeSec }
            .toList()
    }

    fun passesSafetyAndFeedback(
        post: PostFeedItem,
        feedback: ArticleFeedbackProfile,
        config: SocialPostAlgorithmConfig = SocialPostAlgorithmConfig(),
    ): Boolean {
        if (post.rawArticle.id in feedback.hiddenArticleIds) return false
        if (post.stableId in feedback.hiddenGlobalIds) return false
        if ("bili:${post.rawArticle.canonicalRecId}" in feedback.hiddenGlobalIds) return false
        val authorLower = post.author.name.lowercase()
        if (feedback.dislikedAuthors.any { it.equals(authorLower, ignoreCase = true) }) return false
        if (config.blockedAuthors.any { it.isNotBlank() && it.equals(authorLower, ignoreCase = true) }) return false
        val allMuted = if (config.excludeKeywords.isEmpty()) feedback.mutedKeywords else feedback.mutedKeywords + config.excludeKeywords
        if (allMuted.isNotEmpty()) {
            val hay = "${post.title} ${post.bodyText} ${post.summaryText} ${post.topicLabel}".lowercase()
            if (allMuted.any { kw -> kw.isNotBlank() && hay.contains(kw.lowercase()) }) return false
        }
        return true
    }

    private fun mergeProvenance(primary: PostFeedItem, secondary: PostFeedItem): PostFeedItem {
        val mergedSources = primary.sources + secondary.sources
        val winningSource = when {
            PostSource.DYNAMICS in mergedSources -> PostSource.DYNAMICS
            PostSource.FOLLOWING_HISTORY in mergedSources -> PostSource.FOLLOWING_HISTORY
            PostSource.DAILY in mergedSources -> PostSource.DAILY
            PostSource.FEATURED in mergedSources -> PostSource.FEATURED
            else -> primary.primarySource
        }
        val bestAuthor = if (primary.author.avatarUrl.isBlank() && secondary.author.avatarUrl.isNotBlank()) {
            primary.author.copy(
                avatarUrl = secondary.author.avatarUrl,
                isFollowedVerified = primary.author.isFollowedVerified || secondary.author.isFollowedVerified,
            )
        } else {
            primary.author.copy(
                isFollowedVerified = primary.author.isFollowedVerified || secondary.author.isFollowedVerified,
            )
        }
        return primary.copy(
            sources = mergedSources,
            primarySource = winningSource,
            author = bestAuthor,
        )
    }

    internal fun formOf(post: PostFeedItem): String = when {
        post.contentType == PostContentType.QUOTE && !post.isPlainForwardWithoutComment -> "quote"
        post.contentType == PostContentType.ARTICLE -> "article"
        post.isVideo -> "video"
        post.contentType == PostContentType.IMAGE ||
            post.contentType == PostContentType.GALLERY ||
            post.contentType == PostContentType.GIF -> "image"
        else -> "text"
    }

    private fun formsBehindQuota(result: List<PostFeedItem>, config: SocialPostAlgorithmConfig): Set<String> {
        val total = result.size.coerceAtLeast(1).toFloat()
        val targets = mapOf(
            "image" to config.imageFormRatio,
            "article" to config.articleFormRatio,
            "text" to config.textFormRatio,
            "video" to config.videoFormRatio,
            "quote" to config.quoteFormRatio,
        )
        val counts = result.groupingBy { formOf(it) }.eachCount()
        return targets.filter { (form, ratio) ->
            ratio > 0f && (counts[form] ?: 0) / total + 0.02f < ratio
        }.keys
    }

    private fun sameAuthor(a: PostFeedItem, b: PostFeedItem): Boolean {
        if (a.author.mid > 0L && b.author.mid > 0L) return a.author.mid == b.author.mid
        return a.author.name.equals(b.author.name, ignoreCase = true)
    }
}
