package com.bilipure.music.ui.screens

import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.bilipure.music.core.posts.PostAuthor
import com.bilipure.music.core.posts.PostMedia
import com.bilipure.music.core.posts.PostQuote
import com.bilipure.music.core.posts.SocialPostClassifier
import com.bilipure.music.ui.components.formatRelativeFeedTime

private val detectedAutoBannerUrls = java.util.Collections.synchronizedSet(HashSet<String>())

/**
 * Reliable, high-speed X-proportioned author avatar with:
 * - Sized Bilibili CDN thumbnail (`@96w_96h_1c_1s.webp`) + strict 96x96px Coil decode cap
 * - Zero crossfade + `placeholderMemoryCacheKey` for 0-frame flicker on 120Hz scrolls
 * - Lightweight neutral placeholder during loading; author initial ONLY on genuine failure/missing URL
 * - Crisp X-style LIVE ring + "直播" badge when live; authentic Bilibili pendant & lightning otherwise
 */
@Composable
internal fun SocialAuthorAvatar(
    author: PostAuthor,
    size: Dp = 44.dp,
    isDark: Boolean,
    isLive: Boolean = false,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val avatarThumb = remember(author.avatarUrl) {
        SocialPostClassifier.toBiliAvatarUrl(author.avatarUrl, sizePx = 96)
    }
    // When UP is currently LIVE, suppress avatar pendant frame & corner lightning in favor of the clean X-style LIVE ring + "直播" badge
    val hasPendant = !isLive && author.pendantUrl.isNotBlank()
    val pendantSize = size * 1.38f
    var loadFailed by remember(avatarThumb) { mutableStateOf(false) }
    val placeholderBg = if (isDark) Color(0xFF1F2026) else Color(0xFFECEEF3)
    val fallbackTextColor = if (isDark) Color(0xFFD4D4DC) else Color(0xFF4B5060)
    val liveRingColor = Color(0xFFFF2E54)
    val pageBgColor = if (isDark) Color(0xFF000000) else Color.White

    Box(
        modifier = Modifier
            .size(size)
            .clickable(enabled = author.mid > 0L || isLive, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Circular avatar image (with crisp live ring when LIVE)
        Box(
            modifier = Modifier
                .size(size)
                .then(
                    if (isLive) {
                        Modifier
                            .clip(CircleShape)
                            .border(1.8.dp, liveRingColor, CircleShape)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(placeholderBg)
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(placeholderBg)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarThumb.isNotBlank() && !loadFailed) {
                val req = remember(context, avatarThumb) {
                    ImageRequest.Builder(context)
                        .data(avatarThumb)
                        .size(Size(96, 96))
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(avatarThumb)
                        .placeholderMemoryCacheKey(avatarThumb)
                        .diskCacheKey(avatarThumb)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = author.name,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = author.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fallbackTextColor,
                )
            }
        }

        if (isLive) {
            // Crisp bottom-center red "直播" pill matching X-style live indicator
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFF4212E))
                    .border(1.dp, pageBgColor, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "直播",
                    color = Color.White,
                    fontSize = 8.5.sp,
                    lineHeight = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        } else {
            // Authentic Bilibili UP avatar pendant frame (头像框) cleanly proportioned around avatar circle
            if (hasPendant) {
                val pendantThumb = remember(author.pendantUrl) {
                    SocialPostClassifier.toBiliAvatarUrl(author.pendantUrl, sizePx = 144)
                }
                val pendantReq = remember(context, pendantThumb) {
                    ImageRequest.Builder(context)
                        .data(pendantThumb)
                        .size(Size(144, 144))
                        .scale(Scale.FIT)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(pendantThumb)
                        .placeholderMemoryCacheKey(pendantThumb)
                        .diskCacheKey(pendantThumb)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = pendantReq,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.requiredSize(pendantSize),
                )
            }

            // Authentic Bilibili official lightning badge (小闪电: 0=个人黄闪电, 1=机构蓝闪电)
            if (author.officialType in 0..1) {
                BiliLightningVerifyIcon(
                    officialType = author.officialType,
                    size = 14.5.dp,
                    borderColor = pageBgColor,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 1.dp),
                )
            }
        }
    }
}

/**
 * Authentic Bilibili official lightning certification icon (小闪电):
 * - `officialType == 0`: Personal golden-yellow lightning (`#FFB020`)
 * - `officialType == 1`: Organization sky-blue lightning (`#28A9FF`)
 */
@Composable
internal fun BiliLightningVerifyIcon(
    officialType: Int,
    size: Dp = 15.dp,
    borderColor: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    if (officialType !in 0..1) return
    val badgeBg = if (officialType == 0) Color(0xFFFFB020) else Color(0xFF28A9FF)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeBg)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.2.dp, borderColor, CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.16f)) {
            val w = this.size.width
            val h = this.size.height
            val bolt = Path().apply {
                moveTo(w * 0.60f, h * 0.04f)
                lineTo(w * 0.16f, h * 0.54f)
                lineTo(w * 0.48f, h * 0.54f)
                lineTo(w * 0.36f, h * 0.96f)
                lineTo(w * 0.84f, h * 0.44f)
                lineTo(w * 0.52f, h * 0.44f)
                close()
            }
            drawPath(path = bolt, color = Color.White)
        }
    }
}

/**
 * X-style adaptive media grid (1 / 2 / 3 / 4 / 5..9+ with +N badge) + single-image aspect ratio
 * preservation + runtime Bilibili auto-text-banner collapse (for article covers).
 */
@Composable
internal fun SocialPostMediaGrid(
    media: List<PostMedia>,
    isArticleCover: Boolean,
    isDark: Boolean,
    resolvedVideoAspect: Float? = null,
    onCoverPortraitDetected: ((Float) -> Unit)? = null,
    inlinePreviewPlayer: ExoPlayer? = null,
    isInlinePreviewActive: Boolean = false,
    isInlineFirstFrameRendered: Boolean = false,
    isInlineMuted: Boolean = true,
    onToggleInlineMute: () -> Unit = {},
    onImageClick: (Int) -> Unit,
    onVideoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (media.isEmpty()) return
    val surfaceColor = if (isDark) Color(0xFF16161B) else Color(0xFFF3F4F7)
    val borderColor = if (isDark) Color(0xFF25252B) else Color(0xFFE6E8EE)
    val first = media.first()

    // Video attachment (strictly single video preview card, never duplicated as photo grid)
    if (first.isVideoCover) {
        SocialVideoAttachmentCard(
            media = first,
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            resolvedVideoAspect = resolvedVideoAspect,
            onCoverPortraitDetected = onCoverPortraitDetected,
            inlinePreviewPlayer = inlinePreviewPlayer,
            isInlinePreviewActive = isInlinePreviewActive,
            isInlineFirstFrameRendered = isInlineFirstFrameRendered,
            isInlineMuted = isInlineMuted,
            onToggleInlineMute = onToggleInlineMute,
            onClick = onVideoClick,
            modifier = modifier,
        )
        return
    }

    // Single image (or article cover with auto-text-banner collapse)
    if (media.size == 1) {
        var detectedAutoBanner by remember(first.url) {
            mutableStateOf(first.url in detectedAutoBannerUrls)
        }
        if (detectedAutoBanner) return

        val ratio = remember(first.width, first.height, isArticleCover) {
            first.aspectRatio?.coerceIn(0.75f, 1.95f) ?: if (isArticleCover) 1.78f else 1.45f
        }
        val mediaShape = RoundedCornerShape(12.dp)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(mediaShape)
                .background(surfaceColor)
                .border(0.5.dp, borderColor, mediaShape)
                .clickable { onImageClick(0) },
        ) {
            SocialRetryableImage(
                url = first.thumbnailUrl,
                contentDescription = null,
                checkAutoBanner = isArticleCover,
                targetSizePx = 760,
                onAutoBannerDetected = {
                    if (detectedAutoBannerUrls.size > 300) detectedAutoBannerUrls.clear()
                    detectedAutoBannerUrls.add(first.url)
                    detectedAutoBanner = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .heightIn(max = 350.dp),
            )
            if (first.isGif) {
                MediaBadgePill(
                    text = "GIF",
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                )
            } else if (first.isTallImage) {
                MediaBadgePill(
                    text = "长图",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        return
    }

    // 2 / 3 / 4 / 5..9+ X-style unified rounded container with crisp 2dp inner gaps
    val gap = 2.dp
    val gridShape = RoundedCornerShape(12.dp)
    val tileTargetPx = if (media.size == 2) 480 else 380
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.66f)
            .clip(gridShape)
            .background(surfaceColor)
            .border(0.5.dp, borderColor, gridShape),
    ) {
        when (media.size) {
            2 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    media.forEachIndexed { idx, item ->
                        SocialGridTile(
                            media = item,
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(idx) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
            3 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    SocialGridTile(
                        media = media[0],
                        targetSizePx = 480,
                        onClick = { onImageClick(0) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        SocialGridTile(
                            media = media[1],
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(1) },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                        SocialGridTile(
                            media = media[2],
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(2) },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }
            }
            else -> {
                // 4 or 5..9+ images -> 2x2 grid; 4th tile displays "+N" when > 4
                val overflow = (media.size - 4).coerceAtLeast(0)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        SocialGridTile(
                            media = media[0],
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(0) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        SocialGridTile(
                            media = media[1],
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(1) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        SocialGridTile(
                            media = media[2],
                            targetSizePx = tileTargetPx,
                            onClick = { onImageClick(2) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        SocialGridTile(
                            media = media[3],
                            targetSizePx = tileTargetPx,
                            overflowCount = overflow,
                            onClick = { onImageClick(3) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialGridTile(
    media: PostMedia,
    targetSizePx: Int = 400,
    overflowCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        SocialRetryableImage(
            url = media.thumbnailUrl,
            contentDescription = null,
            checkAutoBanner = false,
            targetSizePx = targetSizePx,
            modifier = Modifier.fillMaxSize(),
        )
        if (media.isGif && overflowCount == 0) {
            MediaBadgePill(
                text = "GIF",
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            )
        }
        if (overflowCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x8A09090B)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$overflowCount",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SocialVideoAttachmentCard(
    media: PostMedia,
    surfaceColor: Color,
    borderColor: Color,
    resolvedVideoAspect: Float? = null,
    onCoverPortraitDetected: ((Float) -> Unit)? = null,
    inlinePreviewPlayer: ExoPlayer? = null,
    isInlinePreviewActive: Boolean = false,
    isInlineFirstFrameRendered: Boolean = false,
    isInlineMuted: Boolean = true,
    onToggleInlineMute: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var coverPortraitRatio by remember(media.url) { mutableStateOf<Float?>(null) }

    // 4-layer exact video aspect detection:
    // 1) ExoPlayer onVideoSizeChanged / x/web-interface/view dimension+rotate / DASH (resolvedVideoAspect)
    // 2) Dynamic API archive.dimension+rotate (media.aspectRatio)
    // 3) Clearly portrait cover image intrinsic dimensions (coverPortraitRatio)
    // 4) Default 16:9 landscape fallback
    val effectiveRatio = remember(resolvedVideoAspect, media.width, media.height, media.isPortrait, coverPortraitRatio) {
        when {
            resolvedVideoAspect != null && resolvedVideoAspect in 0.25f..3.5f -> resolvedVideoAspect
            media.aspectRatio != null -> media.aspectRatio!!
            coverPortraitRatio != null -> coverPortraitRatio!!
            media.isPortrait -> 9f / 16f
            else -> 16f / 9f
        }
    }
    val isPortraitVideo = effectiveRatio < 0.92f || (resolvedVideoAspect == null && media.aspectRatio == null && media.isPortrait)
    val boxAspectRatio = if (isPortraitVideo) {
        effectiveRatio.coerceIn(0.5625f, 0.86f)
    } else {
        effectiveRatio.coerceIn(1.25f, 2.0f)
    }
    val cardShape = RoundedCornerShape(12.dp)

    // Portrait videos sit in a dedicated compact left-aligned vertical frame;
    // Landscape videos span the full post content column.
    // Avoid animateContentSize here so LazyColumn scroll heights stay rock-steady at 120Hz!
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isPortraitVideo) {
                        Modifier
                            .fillMaxWidth(0.58f)
                            .widthIn(min = 164.dp, max = 216.dp)
                            .aspectRatio(boxAspectRatio)
                            .heightIn(max = 330.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(boxAspectRatio)
                            .heightIn(max = 300.dp)
                    },
                )
                .clip(cardShape)
                .background(if (isInlinePreviewActive) Color.Black else surfaceColor)
                .border(0.5.dp, borderColor, cardShape)
                .clickable(onClick = onClick),
        ) {
            // Inline muted TextureView preview sized strictly to true video aspect ratio (ZERO stretching!)
            if (isInlinePreviewActive && inlinePreviewPlayer != null) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    val containerW = maxWidth
                    val containerH = maxHeight
                    val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else boxAspectRatio
                    val videoRatio = effectiveRatio.coerceIn(0.35f, 3.0f)
                    val (tvW, tvH) = if (containerRatio > videoRatio) {
                        (containerH * videoRatio) to containerH
                    } else {
                        containerW to (containerW / videoRatio)
                    }
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                inlinePreviewPlayer.setVideoTextureView(this)
                            }
                        },
                        update = { tv ->
                            inlinePreviewPlayer.setVideoTextureView(tv)
                        },
                        onRelease = { tv ->
                            inlinePreviewPlayer.clearVideoTextureView(tv)
                        },
                        modifier = Modifier.requiredSize(width = tvW, height = tvH),
                    )
                }
            }

            // Keep cover visible until the very first video frame renders to prevent black flash
            if (!isInlinePreviewActive || !isInlineFirstFrameRendered) {
                SocialRetryableImage(
                    url = media.thumbnailUrl,
                    contentDescription = media.videoTitle.ifBlank { "视频" },
                    checkAutoBanner = false,
                    onImageSizeDetected = { iw, ih ->
                        if (iw > 0 && ih > 0) {
                            val r = iw.toFloat() / ih.toFloat()
                            if (r < 0.90f) {
                                coverPortraitRatio = r
                                onCoverPortraitDetected?.invoke(r)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                // Subtle center play button when not actively playing
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(if (isPortraitVideo) 42.dp else 46.dp)
                        .clip(CircleShape)
                        .background(Color(0x940B111A))
                        .border(1.1.dp, Color(0xCCFFFFFF), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "播放视频",
                        tint = Color.White,
                        modifier = Modifier.size(if (isPortraitVideo) 24.dp else 26.dp),
                    )
                }
            }

            // Bottom-left duration badge
            if (media.durationText.isNotBlank()) {
                MediaBadgePill(
                    text = media.durationText,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                )
            }

            // Bottom-right mute/unmute toggle while inline preview is playing (starts muted by default)
            if (isInlinePreviewActive && isInlineFirstFrameRendered) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xB809090D))
                        .clickable(onClick = onToggleInlineMute),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isInlineMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (isInlineMuted) "取消静音" else "静音",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaBadgePill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB809090D))
            .padding(horizontal = 6.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Zero-subcomposition, flicker-free feed image built on `AsyncImage` (3-5x faster than
 * `SubcomposeAsyncImage` inside 120Hz `LazyColumn` feeds):
 * - Caps bitmap decode dimensions via [targetSizePx] so huge photos never cause GC/jank
 * - Uses `placeholderMemoryCacheKey(url)` + `crossfade(false)` for frame-0 snap on scroll-back
 * - Displays tap-to-retry fallback ONLY on genuine load error
 */
@Composable
internal fun SocialRetryableImage(
    url: String,
    contentDescription: String?,
    checkAutoBanner: Boolean,
    targetSizePx: Int = 720,
    onAutoBannerDetected: () -> Unit = {},
    onImageSizeDetected: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var retryNonce by remember(url) { mutableIntStateOf(0) }
    var loadFailed by remember(url, retryNonce) { mutableStateOf(false) }
    val req = remember(context, url, retryNonce, checkAutoBanner, targetSizePx) {
        ImageRequest.Builder(context)
            .data(url)
            .size(Size(targetSizePx, targetSizePx))
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .memoryCacheKey(url)
            .placeholderMemoryCacheKey(url)
            .diskCacheKey(url)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowHardware(!checkAutoBanner)
            .crossfade(false)
            .build()
    }
    Box(modifier = modifier) {
        AsyncImage(
            model = req,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onSuccess = { state ->
                if (loadFailed) loadFailed = false
                val drawable = state.result.drawable
                if (onImageSizeDetected != null) {
                    val iw = drawable.intrinsicWidth
                    val ih = drawable.intrinsicHeight
                    if (iw > 0 && ih > 0) {
                        onImageSizeDetected(iw, ih)
                    }
                }
                if (checkAutoBanner && isTextBanner(drawable)) {
                    onAutoBannerDetected()
                }
            },
            onError = {
                loadFailed = true
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (loadFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        loadFailed = false
                        retryNonce++
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = Color(0x889999A6),
                        modifier = Modifier.size(22.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color(0xAA9999A6),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "点击重试",
                            fontSize = 11.sp,
                            color = Color(0xAA9999A6),
                        )
                    }
                }
            }
        }
    }
}

/**
 * X-style single-border embedded Quote / Forward card.
 */
@Composable
internal fun SocialQuoteCard(
    quote: PostQuote,
    isDark: Boolean,
    inkColor: Color,
    subInkColor: Color,
    lineColor: Color,
    onOpenOriginal: () -> Unit,
    onOpenOriginalAuthor: () -> Unit,
    onOpenQuoteImage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isDark) Color(0xFF101014) else Color(0xFFFAFAFC)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(0.6.dp, lineColor, RoundedCornerShape(12.dp))
            .clickable(enabled = !quote.isUnavailable, onClick = onOpenOriginal)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (quote.isUnavailable) {
            Text(
                text = "原内容已被删除或暂不可查看",
                fontSize = 13.sp,
                color = subInkColor,
            )
            return
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.clickable(enabled = quote.authorMid > 0L, onClick = onOpenOriginalAuthor),
        ) {
            SocialAuthorAvatar(
                author = PostAuthor(
                    mid = quote.authorMid,
                    name = quote.authorName,
                    avatarUrl = quote.authorAvatar,
                ),
                size = 20.dp,
                isDark = isDark,
                onClick = onOpenOriginalAuthor,
            )
            Text(
                text = quote.authorName,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            val rel = remember(quote.publishTimeSec) { formatRelativeFeedTime(quote.publishTimeSec) }
            if (rel.isNotBlank()) {
                Text(
                    text = "· $rel",
                    fontSize = 12.sp,
                    color = subInkColor,
                    maxLines = 1,
                )
            }
        }
        if (quote.title.isNotBlank() && quote.title != quote.bodyText) {
            Text(
                text = quote.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (quote.bodyText.isNotBlank()) {
            Text(
                text = quote.bodyText,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = inkColor.copy(alpha = 0.88f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (quote.media.isNotEmpty()) {
            SocialPostMediaGrid(
                media = quote.media,
                isArticleCover = false,
                isDark = isDark,
                onImageClick = onOpenQuoteImage,
                onVideoClick = onOpenOriginal,
            )
        }
    }
}

/**
 * Full-screen interactive multi-image Lightbox starting at clicked index, supporting:
 * - HorizontalPager swipe across all original full-res images (including 5..9+ galleries)
 * - Double-tap zoom & pinch-to-zoom with pan
 * - System share action + exact index indicator
 */
@Composable
internal fun SocialImageLightboxDialog(
    imageUrls: List<String>,
    initialIndex: Int,
    onShareUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (imageUrls.isEmpty()) return
    val safeStart = initialIndex.coerceIn(0, imageUrls.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { imageUrls.size })
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSavingImage by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offset by remember(page) { mutableStateOf(Offset.Zero) }
                val rawUrl = imageUrls[page]
                val req = remember(context, rawUrl) {
                    ImageRequest.Builder(context)
                        .data(rawUrl)
                        .memoryCacheKey("full_$rawUrl")
                        .diskCacheKey(rawUrl)
                        .crossfade(120)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page) {
                            detectTapGestures(
                                onTap = { if (scale <= 1.05f) onDismiss() },
                                onDoubleTap = {
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                },
                            )
                        }
                        .pointerInput(page) {
                            // Only intercept gestures for multi-touch pinch zoom OR when already zoomed in,
                            // so single-finger horizontal swipes at 1x pass straight through to HorizontalPager!
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (pointerCount >= 2 || scale > 1.02f) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        scale = nextScale
                                        offset = if (nextScale > 1.02f) {
                                            Offset(
                                                x = (offset.x + panChange.x).coerceIn(-680f, 680f),
                                                y = (offset.y + panChange.y).coerceIn(-900f, 900f),
                                            )
                                        } else {
                                            Offset.Zero
                                        }
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = req,
                        contentDescription = "原图 ${page + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }

            // Top overlay bar: close | page counter | download + share
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x78000000))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(20.dp))
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x78000000))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${imageUrls.size}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x78000000))
                            .clickable(enabled = !isSavingImage) {
                                val targetUrl = imageUrls[pagerState.currentPage]
                                isSavingImage = true
                                scope.launch {
                                    val result = savePostImageToGallery(context, targetUrl)
                                    isSavingImage = false
                                    android.widget.Toast.makeText(
                                        context,
                                        result.fold(
                                            onSuccess = { "已保存到相册 Pictures/MikuMiku" },
                                            onFailure = { "保存失败：${it.message ?: "请检查网络"}" },
                                        ),
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "保存图片到相册",
                            tint = if (isSavingImage) Color.White.copy(alpha = 0.5f) else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x78000000))
                            .clickable { onShareUrl(imageUrls[pagerState.currentPage]) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "分享图片链接", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
            }

            Spacer(Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}

private suspend fun savePostImageToGallery(
    context: android.content.Context,
    rawUrl: String,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val cleanUrl = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
        val client = okhttp3.OkHttpClient.Builder()
            .followRedirects(true)
            .build()
        val req = okhttp3.Request.Builder()
            .url(cleanUrl)
            .header("Referer", "https://www.bilibili.com/")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
            .build()
        val (bytes, mimeType, ext) = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            val bodyBytes = resp.body?.bytes() ?: throw java.io.IOException("空图片数据")
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            val (mime, suffix) = when {
                ct.contains("png") || cleanUrl.contains(".png", ignoreCase = true) -> "image/png" to "png"
                ct.contains("webp") || cleanUrl.contains(".webp", ignoreCase = true) -> "image/webp" to "webp"
                ct.contains("gif") || cleanUrl.contains(".gif", ignoreCase = true) -> "image/gif" to "gif"
                else -> "image/jpeg" to "jpg"
            }
            Triple(bodyBytes, mime, suffix)
        }
        val fileName = "MikuMiku_${System.currentTimeMillis()}.$ext"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_PICTURES}/MikuMiku")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw java.io.IOException("无法写入系统相册")
            try {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw java.io.IOException("无法打开相册输出流")
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Throwable) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = java.io.File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
                "MikuMiku",
            ).apply { mkdirs() }
            val outFile = java.io.File(dir, fileName)
            outFile.writeBytes(bytes)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
        }
        Unit
    }
}
