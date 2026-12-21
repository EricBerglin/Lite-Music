package com.bilipure.music.ui.screens.novel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelStatus
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import java.io.File
import kotlin.math.abs

private val COVER_PALETTES = listOf(
    Color(0xFF334155) to Color(0xFF1E293B),
    Color(0xFF3F4E4F) to Color(0xFF2C3639),
    Color(0xFF5C4B51) to Color(0xFF3D3135),
    Color(0xFF3B4D6B) to Color(0xFF233148),
    Color(0xFF4A5D4E) to Color(0xFF2E3D31),
    Color(0xFF6B4F4B) to Color(0xFF483434),
)

/**
 * 3:4 Vertical Book Cover with refined typographic fallback for coverless public-domain classics & local TXT books.
 */
@Composable
fun NovelCoverImage(
    book: NovelBook,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    badgeText: String? = null,
) {
    val palette = LocalBiliPurePalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val tonePair = COVER_PALETTES[abs(book.title.hashCode()) % COVER_PALETTES.size]

    Box(
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tonePair.first, tonePair.second)))
            .border(0.6.dp, palette.glassBorder, shape),
    ) {
        if (book.coverUrl.isNotBlank()) {
            val model: Any = if (book.coverUrl.startsWith("/")) File(book.coverUrl) else book.coverUrl
            AsyncImage(
                model = model,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Minimal literary book-cover typography when source provides no artwork
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.45f)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = book.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp,
                    )
                    Text(
                        text = book.author.ifBlank { book.category.labelZh },
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun NovelHorizontalBookCard(
    book: NovelBook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 104.dp,
    badgeText: String? = null,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = modifier
            .width(width)
            .pressableScale(0.96f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        NovelCoverImage(
            book = book,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 10.dp,
            badgeText = badgeText ?: book.localFormat.takeIf { it.isNotBlank() },
        )
        Text(
            text = book.title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp,
        )
        Text(
            text = book.author.ifBlank { book.category.labelZh },
            fontSize = 11.sp,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NovelListRowCard(
    book: NovelBook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rankIndex: Int? = null,
) {
    val palette = LocalBiliPurePalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(0.985f)
            .clip(shape)
            .background(if (palette.isDark) palette.bgSurface else Color.White)
            .border(0.6.dp, palette.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (rankIndex != null) {
            val rankColor = when (rankIndex) {
                0 -> Color(0xFFEF4444)
                1 -> Color(0xFFF97316)
                2 -> Color(0xFFEAB308)
                else -> palette.textMuted
            }
            Text(
                text = "${rankIndex + 1}",
                fontSize = if (rankIndex < 3) 16.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                color = rankColor,
                modifier = Modifier
                    .width(22.dp)
                    .padding(top = 4.dp),
            )
        }
        NovelCoverImage(
            book = book,
            modifier = Modifier.width(68.dp),
            cornerRadius = 8.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = book.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = book.author.ifBlank { "佚名" },
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = book.category.labelZh,
                    fontSize = 10.5.sp,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 6.dp, vertical = 1.5.dp),
                )
                if (book.status != NovelStatus.UNKNOWN) {
                    Text(
                        text = book.status.labelZh,
                        fontSize = 10.5.sp,
                        color = palette.textMuted,
                    )
                }
            }
            if (book.intro.isNotBlank()) {
                Text(
                    text = book.intro,
                    fontSize = 12.sp,
                    color = palette.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.5.sp,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (book.totalSourceCount > 1) "${book.sourceName} 等 ${book.totalSourceCount} 源" else book.sourceName,
                    fontSize = 11.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (book.popularityLabel.isNotBlank()) {
                    Text(
                        text = book.popularityLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                } else if (book.latestChapter.isNotBlank()) {
                    Text(
                        text = book.latestChapter,
                        fontSize = 11.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun NovelSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(actionLabel, fontSize = 12.5.sp, color = palette.accent, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun NovelEmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoStories,
            contentDescription = null,
            tint = palette.textMuted.copy(alpha = 0.5f),
            modifier = Modifier.size(34.dp),
        )
        Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
        Text(subtitle, fontSize = 12.5.sp, color = palette.textMuted)
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = actionLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.onAccent,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.accent)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

fun openNovelExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
    }
}
