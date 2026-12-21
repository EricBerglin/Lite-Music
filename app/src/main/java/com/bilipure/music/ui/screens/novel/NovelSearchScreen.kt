package com.bilipure.music.ui.screens.novel

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelCategory
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelStatus
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Multi-Source Streaming Novel Search Screen:
 * - Launches concurrent queries across all enabled sources (concurrency cap = 4).
 * - Displays fastest valid results immediately while slower sources append incrementally.
 * - Cancels previous search cleanly when user submits a new query or changes filters.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovelSearchScreen(
    repository: NovelRepository,
    onOpenBook: (NovelBook) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val searchHistory by repository.searchHistory.collectAsState()
    val allSources by repository.sources.collectAsState()
    val enabledSearchSources = remember(allSources) {
        allSources.filter { it.enabled && it.supportsSearch }
    }

    var query by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<NovelCategory?>(null) }
    var selectedStatus by remember { mutableStateOf<NovelStatus?>(null) }
    var selectedSourceId by remember { mutableStateOf<String?>(null) }

    var results by remember { mutableStateOf<List<NovelBook>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var completedSources by remember { mutableIntStateOf(0) }
    var totalSources by remember { mutableIntStateOf(0) }
    var sourceErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun triggerSearch(
        raw: String,
        cat: NovelCategory? = selectedCategory,
        status: NovelStatus? = selectedStatus,
        srcId: String? = selectedSourceId,
    ) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        searchJob?.cancel()
        query = clean
        activeQuery = clean
        keyboard?.hide()
        isSearching = true
        completedSources = 0
        results = emptyList()
        sourceErrors = emptyMap()

        searchJob = scope.launch {
            repository.searchStreaming(
                query = clean,
                sourceIdFilter = srcId,
                categoryFilter = cat,
                statusFilter = status,
            ).collect { batch ->
                results = batch.results
                completedSources = batch.completedSources
                totalSources = batch.totalSources
                sourceErrors = batch.sourceErrors
                if (batch.completedSources >= batch.totalSources) {
                    isSearching = false
                }
            }
            isSearching = false
        }
    }

    LaunchedEffect(Unit) {
        repository.ensureInitialized()
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler {
        searchJob?.cancel()
        onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        searchJob?.cancel()
                        onBack()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(22.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .border(0.6.dp, palette.glassBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("搜索书名、作者（如：红楼梦、三国演义、Pride）", fontSize = 13.sp, color = palette.textMuted, maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { triggerSearch(query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清除",
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                searchJob?.cancel()
                                query = ""
                                activeQuery = ""
                                results = emptyList()
                                isSearching = false
                            },
                    )
                }
            }

            Text(
                text = "搜索",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { triggerSearch(query) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Source / Status Filter Row
        if (activeQuery.isNotBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                item {
                    SearchFilterChip(
                        label = "全部书源",
                        selected = selectedSourceId == null,
                        onClick = {
                            selectedSourceId = null
                            triggerSearch(activeQuery, srcId = null)
                        },
                    )
                }
                items(enabledSearchSources, key = { it.id }) { src ->
                    SearchFilterChip(
                        label = src.name,
                        selected = selectedSourceId == src.id,
                        onClick = {
                            selectedSourceId = src.id
                            triggerSearch(activeQuery, srcId = src.id)
                        },
                    )
                }
                item {
                    SearchFilterChip(
                        label = "仅完结",
                        selected = selectedStatus == NovelStatus.COMPLETED,
                        onClick = {
                            val next = if (selectedStatus == NovelStatus.COMPLETED) null else NovelStatus.COMPLETED
                            selectedStatus = next
                            triggerSearch(activeQuery, status = next)
                        },
                    )
                }
            }
        }

        if (activeQuery.isBlank()) {
            // Search History + Suggested Classic Queries
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (searchHistory.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("搜索历史", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { repository.clearSearchHistory() }
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
                                Text("清空", fontSize = 12.sp, color = palette.textMuted)
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            searchHistory.forEach { term ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.softPillBg)
                                        .clickable { triggerSearch(term) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(term, fontSize = 12.5.sp, color = palette.textPrimary)
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "删除",
                                        tint = palette.textMuted,
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clickable { repository.removeSearchHistory(term) },
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("探索书单推荐", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("红楼梦", "三国演义", "西游记", "水浒传", "封神演义", "聊斋志异", "儒林外史", "Sherlock Holmes", "Alice").forEach { kw ->
                            Text(
                                text = kw,
                                fontSize = 12.5.sp,
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.accentSoft)
                                    .clickable { triggerSearch(kw) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        } else {
            // Streaming Progress Header
            if (isSearching || sourceErrors.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = "并发搜索中（$completedSources / $totalSources 源）… 已返回 ${results.size} 部",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                        )
                    } else if (sourceErrors.isNotEmpty()) {
                        Text(
                            text = "部分书源暂不可用：${sourceErrors.keys.joinToString("、")}",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (!isSearching && results.isEmpty()) {
                NovelEmptyStateCard(
                    title = "未搜索到匹配书籍",
                    subtitle = "可尝试更换简繁体/关键词，或在「书源」页检查已启用的书源",
                    actionLabel = "重新搜索",
                    onAction = { triggerSearch(activeQuery) },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(results, key = { it.unifiedId }) { book ->
                        NovelListRowCard(
                            book = book,
                            onClick = { onOpenBook(book) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) palette.onAccent else palette.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.accent else palette.softPillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    )
}
