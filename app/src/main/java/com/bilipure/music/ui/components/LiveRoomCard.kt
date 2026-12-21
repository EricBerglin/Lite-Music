package com.bilipure.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchLanguageFilter
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import java.util.Locale

fun formatLivePopularity(popularity: Long): String = when {
    popularity >= 100_000_000L -> String.format(Locale.US, "%.1f亿", popularity / 100_000_000.0)
    popularity >= 10_000L -> String.format(Locale.US, "%.1f万", popularity / 10_000.0)
    popularity > 0L -> popularity.toString()
    else -> ""
}

/**
 * Formats truthful live heat/watched badge text:
 * - Uses platform's `watched_show.text_small` if available (e.g. `"2.3万人看过"`).
 * - Otherwise explicitly labels popularity as `"热度 xxx"` (NEVER masquerades as exact online viewer count!).
 */
fun buildLiveMetricBadge(watchedText: String, popularity: Long, viewerCount: Long? = null): String {
    if (viewerCount != null && viewerCount > 0L) {
        return "${formatLivePopularity(viewerCount)}人观看"
    }
    val cleanWatched = watchedText.trim()
    if (cleanWatched.isNotBlank()) return cleanWatched
    val popStr = formatLivePopularity(popularity)
    return if (popStr.isNotBlank()) "热度 $popStr" else ""
}

/**
 * Minimalist 2-column 16:9 Live Room Card matching MikuMiku's clean light/dark/pure-black/comic aesthetic.
 * - Zero heavy drop shadows, crisp 12dp rounded corners
 * - Top-left compact `● 直播中` pill; bottom-right truthful popularity/watched badge
 * - Sized Coil image request (no auto-play video previews in the grid!)
 */
@Composable
fun LiveRoomCard(
    room: LiveRoom,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val isTwitch = room.platform == LivePlatform.TWITCH
    val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
    val metricBadge = remember(room.watchedText, room.popularity, room.viewerCount) {
        buildLiveMetricBadge(room.watchedText, room.popularity, room.viewerCount)
    }
    val langBadge = remember(room.language) {
        if (isTwitch) TwitchLanguageFilter.displayBadge(room.language) else ""
    }
    val coverRequest = remember(room.coverUrl) {
        ImageRequest.Builder(context)
            .data(room.coverUrl)
            .size(480, 270)
            .crossfade(true)
            .build()
    }
    val avatarRequest = remember(room.anchorAvatar) {
        ImageRequest.Builder(context)
            .data(room.anchorAvatar)
            .size(72, 72)
            .crossfade(false)
            .build()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(0.97f)
            .clip(RoundedCornerShape(13.dp))
            .background(palette.bgSurface)
            .border(
                width = if (palette.isComicCard) 1.4.dp else 0.7.dp,
                color = if (palette.isComicCard) palette.comicBorder else palette.divider,
                shape = RoundedCornerShape(13.dp),
            )
            .clickable(onClick = onClick),
    ) {
        // 16:9 Cover with top-left Live pill and bottom-right Heat/Watched metric
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp))
                .background(palette.bgElevated),
        ) {
            if (room.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = coverRequest,
                    contentDescription = room.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Subtle bottom scrim for crisp readability
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.62f),
                        )
                    ),
            )

            // Top-left live status badge
            if (room.status.isLive) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(if (isTwitch) twitchPurple else palette.brandAccent),
                    )
                    Text(
                        text = "直播中",
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // Top-right language badge for Twitch rooms
            if (langBadge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(twitchPurple.copy(alpha = 0.85f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = langBadge,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // Bottom-left lightweight area tag
            if (room.areaName.isNotBlank()) {
                Text(
                    text = room.areaName,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 7.dp, bottom = 5.dp, end = 64.dp),
                )
            }

            // Bottom-right truthful heat/watched badge
            if (metricBadge.isNotBlank()) {
                Text(
                    text = metricBadge,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 7.dp, bottom = 5.dp),
                )
            }
        }

        // Bottom info: 2-line title + anchor avatar & name
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = room.title,
                fontSize = 12.8.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (room.anchorAvatar.isNotBlank()) {
                    AsyncImage(
                        model = avatarRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = room.anchorName.take(1).ifBlank { "播" },
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                        )
                    }
                }
                Text(
                    text = room.anchorName.ifBlank { "直播间 ${room.roomId}" },
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun LiveRoomSkeletonCard(modifier: Modifier = Modifier) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(palette.bgSurface)
            .border(0.7.dp, palette.divider, RoundedCornerShape(13.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(palette.bgElevated),
        )
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.bgElevated),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.bgElevated),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated),
                )
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.bgElevated),
                )
            }
        }
    }
}
