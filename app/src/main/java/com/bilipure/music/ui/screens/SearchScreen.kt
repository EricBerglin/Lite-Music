package com.bilipure.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.QualityBadge
import com.bilipure.music.ui.components.TrackRow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import com.bilipure.music.core.search.SearchRankingEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    api: BiliApiService,
    searchHistory: List<String>,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    offlineKeys: Set<String>,
    initialSharedQuery: String?,
    onSharedQueryConsumed: () -> Unit,
    bottomContentPadding: PaddingValues,
    onSaveHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onBack: (() -> Unit)? = null,
    favoriteKeys: Set<String> = emptySet(),
    onToggleFavorite: ((Track) -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }

    fun executeSearch(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        val expanded = SearchRankingEngine.expandAliasQuery(clean)
        query = clean
        suggestions = emptyList()
        keyboard?.hide()
        onSaveHistory(clean)
        // Cancel previous in-flight search job so stale responses can never overwrite newer searches
        activeSearchJob?.cancel()
        activeSearchJob = scope.launch {
            isLoading = true
            errorMsg = null
            hasSearched = true
            currentPage = 1
            runCatching { api.searchTracks(expanded, page = 1) }
                .onSuccess { raw ->
                    results = SearchRankingEngine.rankAndDeduplicate(clean, raw)
                }
                .onFailure { errorMsg = it.message ?: "搜索失败，请稍后重试" }
            isLoading = false
        }
    }

    LaunchedEffect(initialSharedQuery) {
        if (!initialSharedQuery.isNullOrBlank()) {
            executeSearch(initialSharedQuery)
            onSharedQueryConsumed()
        }
    }

    LaunchedEffect(query) {
        if (query.isBlank() || hasSearched) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val localAliases = SearchRankingEngine.localAliasSuggestions(query)
        if (localAliases.isNotEmpty()) {
            suggestions = localAliases
        }
        delay(260L)
        val remote = runCatching { api.getSearchSuggestions(query) }.getOrDefault(emptyList())
        suggestions = (localAliases + remote).distinct().take(10)
    }

    val detectedDirectLink = remember(query) {
        AvBvConverter.extractBvid(query) != null ||
            AvBvConverter.extractAid(query) != null ||
            AvBvConverter.extractShortUrl(query) != null
    }

    val hotQuickTags = remember {
        listOf("周杰伦 Hi-Res", "米津玄师 Live", "YOASOBI", "陈奕迅 现场", "纯音乐 钢琴", "明日方舟 OST", "原神 音乐会", "古风 翻唱")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Header + Search Input Pill
        if (palette.isPureWhiteCard) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onBack != null) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .pressableScale()
                                .shadow(6.dp, CircleShape, ambientColor = Color(0x14111216))
                                .clip(CircleShape)
                                .background(palette.bgSurface)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("返回", "Back"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color(0x14111216))
                            .clip(RoundedCornerShape(50))
                            .background(palette.bgSurface)
                            .padding(start = 14.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (detectedDirectLink) Icons.Rounded.Link else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = tr("搜索歌曲、歌手或 BV 号", "Search songs, artists, BV"),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = {
                                    query = it
                                    hasSearched = false
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    color = palette.textPrimary,
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    query = ""
                                    results = emptyList()
                                    suggestions = emptyList()
                                    hasSearched = false
                                    errorMsg = null
                                },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("清除", "Clear"),
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(palette.accent)
                                .clickable { executeSearch(query) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("搜索", "Go"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.onAccent,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                if (detectedDirectLink && !hasSearched) {
                    Spacer(Modifier.height(10.dp))
                    FrostedCard(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = palette.accentSoft,
                        onClick = { executeSearch(query) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("检测到 B 站链接 / BV 号，点击直接解析音轨", "Bilibili link / BV ID detected — tap to resolve audio"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = palette.textPrimary,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(tr("搜索", "Search"), style = MaterialTheme.typography.displaySmall, color = palette.textPrimary)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bgSurface)
                        .border(0.9.dp, palette.glassBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (detectedDirectLink) Icons.Rounded.Link else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = tr("搜歌名、歌手、BV号 或粘贴 B 站分享链接", "Search songs, artists, BV ID or Bilibili URL"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textMuted,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                hasSearched = false
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                results = emptyList()
                                suggestions = emptyList()
                                hasSearched = false
                                errorMsg = null
                            },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除",
                                tint = palette.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (detectedDirectLink && !hasSearched) {
                    Spacer(Modifier.height(10.dp))
                    FrostedCard(
                        shape = RoundedCornerShape(14.dp),
                        containerColor = palette.accentSoft,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = { executeSearch(query) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("检测到 B 站链接 / BV 号，点击直接解析音轨", "Bilibili link / BV ID detected — tap to resolve audio"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent,
                            )
                        }
                    }
                }
            }
        }

        // Body
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
        ) {
            if (!hasSearched && suggestions.isNotEmpty()) {
                items(suggestions) { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { executeSearch(sug) }
                            .padding(horizontal = 24.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(sug, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    }
                }
            } else if (!hasSearched) {
                if (searchHistory.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr("搜索历史", "Recent Searches"), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                }
                                IconButton(onClick = onClearHistory, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空历史", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                searchHistory.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.bgSurface)
                                            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                                            .clickable { executeSearch(item) }
                                            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(item, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "删除",
                                            tint = palette.textMuted,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { onRemoveHistory(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(tr("热门曲风直达", "Trending Genres"), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            hotQuickTags.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accentSoft)
                                        .clickable { executeSearch(tag) }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
                                ) {
                                    Text(tag, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                                }
                            }
                        }
                    }
                }
            } else if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                    }
                }
            } else if (!errorMsg.isNullOrBlank()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = palette.danger)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { executeSearch(query) }) {
                            Text(tr("重新搜索", "Retry Search"), color = palette.accent)
                        }
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(tr("未找到相关曲目，换个关键词试试吧", "No tracks found. Try another keyword."), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            } else if (palette.isPureWhiteCard) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("搜索结果", "Results"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = tr("B 站音乐音源", "Bilibili Audio"),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textMuted,
                        )
                    }
                }
                item {
                    val cardShape = RoundedCornerShape(24.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .shadow(8.dp, cardShape, ambientColor = Color(0x14111216))
                            .clip(cardShape)
                            .background(palette.bgSurface),
                    ) {
                        results.forEachIndexed { idx, track ->
                            val isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey
                            val isFav = track.uniqueKey in favoriteKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayTrack(track, results) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CoverArtwork(
                                    url = track.coverUrl,
                                    cornerRadius = 12.dp,
                                    modifier = Modifier.size(50.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.effectiveTitle(cleanTitleEnabled),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (isCurrent) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val firstTag = track.qualityTags.firstOrNull() ?: "HQ"
                                        QualityBadge(label = firstTag, highlighted = true)
                                        Text(
                                            text = "${track.artist.ifBlank { "Bilibili" }} · ${Formatters.formatDurationSec(track.durationSec)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (onToggleFavorite != null) {
                                    IconButton(
                                        onClick = { onToggleFavorite(track) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        BiliLikeBurstIcon(
                                            liked = isFav,
                                            activeIcon = Icons.Rounded.Favorite,
                                            inactiveIcon = Icons.Rounded.FavoriteBorder,
                                            activeTint = palette.accent,
                                            inactiveTint = palette.textMuted,
                                            contentDescription = tr("收藏", "Favorite"),
                                            iconSize = 19.dp,
                                            itemKey = track.uniqueKey,
                                            tiltDegrees = -14f,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onTrackMore(track) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = tr("更多", "More"),
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            if (idx < results.lastIndex) {
                                HorizontalDivider(
                                    color = palette.divider,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                            }
                        }
                    }
                }

                if (!detectedDirectLink) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLoadingMore) {
                                WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = palette.accent)
                            } else {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            isLoadingMore = true
                                            val nextPage = currentPage + 1
                                            val expanded = SearchRankingEngine.expandAliasQuery(query)
                                            runCatching { api.searchTracks(expanded, page = nextPage) }
                                                .onSuccess { more ->
                                                    if (more.isNotEmpty()) {
                                                        currentPage = nextPage
                                                        val rankedMore = SearchRankingEngine.rankAndDeduplicate(query, more)
                                                        results = (results + rankedMore).distinctBy { it.uniqueKey }
                                                    }
                                                }
                                            isLoadingMore = false
                                        }
                                    },
                                ) {
                                    Text(tr("加载更多结果", "Load More Results"), color = palette.accent)
                                }
                            }
                        }
                    }
                }
            } else {
                items(results, key = { "sr_${it.uniqueKey}" }) { track ->
                    TrackRow(
                        track = track,
                        cleanTitleEnabled = cleanTitleEnabled,
                        isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey,
                        isPlaying = playbackState.isPlaying,
                        isCached = track.uniqueKey in offlineKeys,
                        onClick = { onPlayTrack(track, results) },
                        onMoreClick = { onTrackMore(track) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }

                if (!detectedDirectLink) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLoadingMore) {
                                WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = palette.accent)
                            } else {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            isLoadingMore = true
                                            val nextPage = currentPage + 1
                                            val expanded = SearchRankingEngine.expandAliasQuery(query)
                                            runCatching { api.searchTracks(expanded, page = nextPage) }
                                                .onSuccess { more ->
                                                    if (more.isNotEmpty()) {
                                                        currentPage = nextPage
                                                        val rankedMore = SearchRankingEngine.rankAndDeduplicate(query, more)
                                                        results = (results + rankedMore).distinctBy { it.uniqueKey }
                                                    }
                                                }
                                            isLoadingMore = false
                                        }
                                    },
                                ) {
                                    Text(tr("加载更多结果", "Load More Results"), color = palette.accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
