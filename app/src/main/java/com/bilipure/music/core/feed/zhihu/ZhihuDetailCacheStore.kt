package com.bilipure.music.core.feed.zhihu

import com.bilipure.music.core.storage.BiliPureDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/**
 * Independent Zhihu detail cache contract:
 * - Keyed by content type + real ID (`question:<id>`, `answer:<id>`, `article:<id>`, `daily:<id>`).
 * - Strictly separates feed summary cache from full-content detail cache.
 * - Guarantees a newly fetched SUMMARY / UNAVAILABLE response NEVER overwrites an already cached FULL / PARTIAL body!
 */
interface ZhihuDetailCacheStore {
    fun get(cacheKey: String): ZhihuDetailDocument?
    fun putPreservingRicher(doc: ZhihuDetailDocument): ZhihuDetailDocument
    fun clearAll()
    fun count(): Int
}

class SqliteZhihuDetailCacheStore(
    private val db: BiliPureDatabase,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : ZhihuDetailCacheStore {

    override fun get(cacheKey: String): ZhihuDetailDocument? {
        val raw = db.loadZhihuDetailPayload(cacheKey) ?: return null
        val parsed = runCatching { json.decodeFromString<ZhihuDetailDocument>(raw) }.getOrNull() ?: return null
        // Reject legacy cache versions below CURRENT_CACHE_VERSION so old truncated caches auto-refresh
        if (parsed.cacheVersion < ZhihuDetailDocument.CURRENT_CACHE_VERSION) return null
        return parsed
    }

    override fun putPreservingRicher(doc: ZhihuDetailDocument): ZhihuDetailDocument {
        val existing = get(doc.cacheKey)
        val merged = mergePreservingRicher(existing, doc)
        val payload = runCatching { json.encodeToString(merged) }.getOrNull() ?: return merged
        db.upsertZhihuDetailRow(
            cacheKey = merged.cacheKey,
            contentType = merged.contentType.id,
            contentId = merged.questionId.ifBlank { merged.answerId.ifBlank { merged.articleId } },
            completeness = merged.contentCompleteness.id,
            contentSource = merged.contentSource.id,
            cacheVersion = merged.cacheVersion,
            fetchedAtMs = merged.fetchedAtMs,
            expiresAtMs = merged.expiresAtMs,
            payloadJson = payload,
        )
        return merged
    }

    override fun clearAll() {
        db.clearZhihuDetailCache()
    }

    override fun count(): Int = db.countZhihuDetailCache()

    companion object {
        /**
         * Core anti-clobber invariant:
         * A newly arrived SUMMARY / UNAVAILABLE update NEVER wipes a cached FULL / PARTIAL body or loaded answers.
         */
        fun mergePreservingRicher(
            existing: ZhihuDetailDocument?,
            incoming: ZhihuDetailDocument,
        ): ZhihuDetailDocument {
            if (existing == null) return incoming
            if (existing.cacheVersion < ZhihuDetailDocument.CURRENT_CACHE_VERSION) return incoming

            val keepExistingBody = existing.contentCompleteness.isRicherThan(incoming.contentCompleteness) &&
                (existing.fullHtml.isNotBlank() || existing.fullText.length > incoming.fullText.length)

            val mergedAnswers = mergeAnswerLists(existing.answers, incoming.answers)
            val bestFullHtml = when {
                keepExistingBody -> existing.fullHtml
                incoming.fullHtml.isNotBlank() -> incoming.fullHtml
                else -> existing.fullHtml
            }
            val bestFullText = when {
                keepExistingBody -> existing.fullText
                incoming.fullText.length >= existing.fullText.length -> incoming.fullText
                else -> existing.fullText
            }
            val bestCompleteness = if (existing.contentCompleteness.isRicherThan(incoming.contentCompleteness)) {
                existing.contentCompleteness
            } else {
                incoming.contentCompleteness
            }
            val bestSource = if (keepExistingBody) existing.contentSource else incoming.contentSource

            return incoming.copy(
                title = incoming.title.ifBlank { existing.title },
                summary = incoming.summary.ifBlank { existing.summary },
                fullText = bestFullText,
                fullHtml = bestFullHtml,
                originalUrl = incoming.originalUrl.ifBlank { existing.originalUrl },
                authorName = incoming.authorName.ifBlank { existing.authorName },
                authorAvatar = incoming.authorAvatar.ifBlank { existing.authorAvatar },
                imageUrls = (incoming.imageUrls + existing.imageUrls).distinct().take(60),
                voteCount = incoming.voteCount ?: existing.voteCount,
                commentCount = incoming.commentCount ?: existing.commentCount,
                publishTimeSec = incoming.publishTimeSec.takeIf { it > 0L } ?: existing.publishTimeSec,
                updatedTimeSec = maxOf(incoming.updatedTimeSec, existing.updatedTimeSec),
                contentCompleteness = bestCompleteness,
                contentSource = bestSource,
                answers = mergedAnswers,
                hasMoreAnswers = if (incoming.answers.isNotEmpty()) incoming.hasMoreAnswers else existing.hasMoreAnswers,
                nextOffset = incoming.nextOffset.ifBlank { existing.nextOffset },
                statusReason = if (keepExistingBody) existing.statusReason else incoming.statusReason,
                cacheVersion = ZhihuDetailDocument.CURRENT_CACHE_VERSION,
            )
        }

        private fun mergeAnswerLists(
            existing: List<ZhihuAnswerItem>,
            incoming: List<ZhihuAnswerItem>,
        ): List<ZhihuAnswerItem> {
            if (existing.isEmpty()) return incoming
            if (incoming.isEmpty()) return existing
            val byId = LinkedHashMap<String, ZhihuAnswerItem>()
            for (ans in existing) {
                val key = ans.answerId.ifBlank { ans.contentToken.ifBlank { ans.originalUrl } }
                byId[key] = ans
            }
            for (ans in incoming) {
                val key = ans.answerId.ifBlank { ans.contentToken.ifBlank { ans.originalUrl } }
                val prev = byId[key]
                byId[key] = if (prev == null) {
                    ans
                } else if (prev.completeness.isRicherThan(ans.completeness)) {
                    ans.copy(
                        fullHtml = prev.fullHtml.ifBlank { ans.fullHtml },
                        fullText = prev.fullText.ifBlank { ans.fullText },
                        completeness = prev.completeness,
                        contentSource = prev.contentSource,
                        imageUrls = (prev.imageUrls + ans.imageUrls).distinct(),
                    )
                } else {
                    ans.copy(
                        fullHtml = ans.fullHtml.ifBlank { prev.fullHtml },
                        fullText = if (ans.fullText.length >= prev.fullText.length) ans.fullText else prev.fullText,
                        authorAvatar = ans.authorAvatar.ifBlank { prev.authorAvatar },
                        imageUrls = (ans.imageUrls + prev.imageUrls).distinct(),
                    )
                }
            }
            return byId.values.toList()
        }
    }
}

class InMemoryZhihuDetailCacheStore : ZhihuDetailCacheStore {
    private val map = ConcurrentHashMap<String, ZhihuDetailDocument>()

    override fun get(cacheKey: String): ZhihuDetailDocument? {
        val doc = map[cacheKey] ?: return null
        return if (doc.cacheVersion < ZhihuDetailDocument.CURRENT_CACHE_VERSION) null else doc
    }

    override fun putPreservingRicher(doc: ZhihuDetailDocument): ZhihuDetailDocument {
        val merged = SqliteZhihuDetailCacheStore.mergePreservingRicher(get(doc.cacheKey), doc)
        map[merged.cacheKey] = merged
        return merged
    }

    override fun clearAll() {
        map.clear()
    }

    override fun count(): Int = map.size
}
