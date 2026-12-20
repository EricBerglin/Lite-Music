package com.bilipure.music.core.recommend

import com.bilipure.music.core.storage.BiliPureDatabase
import java.util.concurrent.ConcurrentHashMap

enum class RecContentType(val id: String) {
    VIDEO("video"),
    ARTICLE("article");

    companion object {
        fun fromId(id: String): RecContentType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: VIDEO
    }
}

enum class RecBehaviorType(val weight: Double) {
    FAST_SWIPE(RecommendationConfig.WEIGHT_FAST_SWIPE),
    DWELL_3S(RecommendationConfig.WEIGHT_DWELL_3S),
    CLICK(RecommendationConfig.WEIGHT_CLICK),
    READ_15S(RecommendationConfig.WEIGHT_READ_15S),
    WATCH_50P(RecommendationConfig.WEIGHT_WATCH_50P),
    WATCH_COMPLETE(RecommendationConfig.WEIGHT_WATCH_COMPLETE),
    OPEN_COMMENTS(RecommendationConfig.WEIGHT_OPEN_COMMENTS),
    LIKE(RecommendationConfig.WEIGHT_LIKE),
    FAVORITE(RecommendationConfig.WEIGHT_FAVORITE),
    DISLIKE(RecommendationConfig.WEIGHT_DISLIKE),
}

data class ExposureRecord(
    val contentType: RecContentType,
    val contentId: String,
    val secondaryId: String = "",
    val normTitle: String = "",
    val titleSimHash: Long = 0L,
    val authorMid: Long = 0L,
    val category: String = "",
    val coverKey: String = "",
    val durationSec: Int = 0,
    val firstExposedAt: Long = 0L,
    val lastExposedAt: Long = 0L,
    val exposureCount: Int = 0,
    val clickCount: Int = 0,
    val dwellMs: Long = 0L,
    val watchCompletion: Float = 0f,
    val liked: Boolean = false,
    val favorited: Boolean = false,
    val disliked: Boolean = false,
    val commented: Boolean = false,
)

data class InterestFeature(
    val dimension: String,
    val featureKey: String,
    val score: Double,
    val eventCount: Int,
    val updatedAt: Long,
)

/**
 * Storage abstraction enabling both real SQLite persistence (`SqliteRecommendationStore`)
 * and deterministic JVM unit testing (`InMemoryRecommendationStore`, including restart simulation).
 */
interface RecommendationStore {
    fun loadExposures(type: RecContentType, limit: Int = RecommendationConfig.MAX_RECORDS_PER_TYPE): List<ExposureRecord>
    fun upsertExposuresBatch(records: List<ExposureRecord>)
    fun pruneOldExposures(type: RecContentType, keepLimit: Int = RecommendationConfig.MAX_RECORDS_PER_TYPE)

    fun loadInterestFeatures(): List<InterestFeature>
    fun applyInterestDeltasBatch(deltas: List<InterestDelta>)
}

data class InterestDelta(
    val dimension: String,
    val featureKey: String,
    val delta: Double,
    val timestampMs: Long,
)

class SqliteRecommendationStore(
    private val db: BiliPureDatabase,
) : RecommendationStore {
    override fun loadExposures(type: RecContentType, limit: Int): List<ExposureRecord> =
        db.loadRecExposures(type, limit)

    override fun upsertExposuresBatch(records: List<ExposureRecord>) =
        db.upsertRecExposuresBatch(records)

    override fun pruneOldExposures(type: RecContentType, keepLimit: Int) =
        db.pruneRecExposures(type, keepLimit)

    override fun loadInterestFeatures(): List<InterestFeature> =
        db.loadRecInterestFeatures()

    override fun applyInterestDeltasBatch(deltas: List<InterestDelta>) =
        db.applyRecInterestDeltasBatch(deltas)
}

/**
 * Thread-safe in-memory store for unit tests (supports cloning/re-attaching to simulate cold app restart!).
 */
class InMemoryRecommendationStore : RecommendationStore {
    private val exposures = ConcurrentHashMap<Pair<RecContentType, String>, ExposureRecord>()
    private val interests = ConcurrentHashMap<Pair<String, String>, InterestFeature>()

    override fun loadExposures(type: RecContentType, limit: Int): List<ExposureRecord> =
        exposures.values
            .filter { it.contentType == type }
            .sortedByDescending { it.lastExposedAt }
            .take(limit)

    override fun upsertExposuresBatch(records: List<ExposureRecord>) {
        for (r in records) {
            exposures[r.contentType to r.contentId] = r
        }
    }

    override fun pruneOldExposures(type: RecContentType, keepLimit: Int) {
        val sorted = exposures.values
            .filter { it.contentType == type && !it.disliked }
            .sortedByDescending { it.lastExposedAt }
        if (sorted.size > keepLimit) {
            sorted.drop(keepLimit).forEach { exposures.remove(type to it.contentId) }
        }
    }

    override fun loadInterestFeatures(): List<InterestFeature> = interests.values.toList()

    override fun applyInterestDeltasBatch(deltas: List<InterestDelta>) {
        for (d in deltas) {
            val key = d.dimension to d.featureKey
            val prev = interests[key]
            val nextScore = ((prev?.score ?: 0.0) + d.delta)
                .coerceIn(-RecommendationConfig.MAX_INTEREST_SCORE_ABS, RecommendationConfig.MAX_INTEREST_SCORE_ABS)
            interests[key] = InterestFeature(
                dimension = d.dimension,
                featureKey = d.featureKey,
                score = nextScore,
                eventCount = (prev?.eventCount ?: 0) + 1,
                updatedAt = d.timestampMs,
            )
        }
    }

    fun exposureCount(type: RecContentType): Int = exposures.values.count { it.contentType == type }
}
