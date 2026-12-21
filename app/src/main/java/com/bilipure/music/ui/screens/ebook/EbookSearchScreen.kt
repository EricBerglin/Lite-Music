package com.bilipure.music.ui.screens.ebook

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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ebook.EbookFormat
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.ui.screens.novel.NovelEmptyStateCard
import com.bilipure.music.ui.screens.novel.NovelListRowCard
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Multi-Source Ebook Search Screen (OPDS 1.2 / OPDS 2.0 / Public Domain):
 * - Supports title, author, ISBN, subject, language, and format filters.
 * - Preserves distinct editions & formats via `EbookItem.versions`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EbookSearchScreen(
    repository: EbookRepository,
    onOpenDetail: (EbookItem) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val history by repository.searchHistory.collectAsState()

    var query by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var formatFilter by remember { mutableStateOf<EbookFormat?>(null) }
    var languageFilter by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<EbookItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun execute(raw: String, fmt: EbookFormat? = formatFilter, lang: String? = languageFilter) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        searchJob?.cancel()
        query = clean
        activeQuery = clean
        keyboard?.hide()
        isSearching = true
        searchJob = scope.launch {
            results = runCatching { repository.searchEbooks(clean, fmt, lang) }.getOrDefault(emptyList())
            isSearching = false
        }
    }

    LaunchedEffect(Unit) { repository.ensureInitialized() }
    BackHandler { searchJob?.cancel(); onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).clickable { searchJob?.cancel(); onBack() },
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
                    if (query.isEmpty()) Text("搜索书名 / 作者 / ISBN / 关键词", fontSize = 13.sp, color = palette.textMuted, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { execute(query) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.textMuted,
                        modifier = Modifier.size(17.dp).clickable { query = ""; activeQuery = ""; results = emptyList() },
                    )
                }
            }
            Text(
                text = "搜索",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { execute(query) }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Format & Language Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            item {
                EbookFilterChip("全部格式", formatFilter == null) { formatFilter = null; if (activeQuery.isNotBlank()) execute(activeQuery, null, languageFilter) }
            }
            items(listOf(EbookFormat.EPUB, EbookFormat.PDF, EbookFormat.TXT)) { fmt ->
                EbookFilterChip(fmt.label, formatFilter == fmt) { formatFilter = fmt; if (activeQuery.isNotBlank()) execute(activeQuery, fmt, languageFilter) }
            }
            item {
                EbookFilterChip("中文", languageFilter == "zh") {
                    val next = if (languageFilter == "zh") null else "zh"
                    languageFilter = next
                    if (activeQuery.isNotBlank()) execute(activeQuery, formatFilter, next)
                }
            }
            item {
                EbookFilterChip("English", languageFilter == "en") {
                    val next = if (languageFilter == "en") null else "en"
                    languageFilter = next
                    if (activeQuery.isNotBlank()) execute(activeQuery, formatFilter, next)
                }
            }
        }

        if (activeQuery.isBlank()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (history.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("搜索历史", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text("清空", fontSize = 12.sp, color = palette.textMuted, modifier = Modifier.clickable { repository.clearSearchHistory() })
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        history.forEach { term ->
                            Text(
                                text = term,
                                fontSize = 12.5.sp,
                                color = palette.textPrimary,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(palette.softPillBg).clickable { execute(term) }.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Text("推荐学科与主题搜索", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Philosophy", "Physics", "Mathematics", "History", "Psychology", "Astronomy", "红楼梦", "西游记", "Sherlock Holmes").forEach { kw ->
                        Text(
                            text = kw,
                            fontSize = 12.5.sp,
                            color = palette.accent,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(palette.accentSoft).clickable { execute(kw) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        } else if (isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent)
            }
        } else if (results.isEmpty()) {
            NovelEmptyStateCard("未找到匹配的电子书", "可尝试英文书名/作者名，或在书库管理中添加更多 OPDS 在线书库", "重新搜索", { execute(activeQuery) })
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.id }) { item ->
                    val unified = item.toUnifiedShelfBook().copy(
                        latestChapter = buildString {
                            append(item.format.label)
                            if (item.versions.size > 1) append(" · ${item.versions.size}个版本")
                            if (item.language.isNotBlank()) append(" · ${item.language}")
                        }
                    )
                    NovelListRowCard(book = unified, onClick = { onOpenDetail(item) })
                }
            }
        }
    }
}

@Composable
private fun EbookFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) palette.onAccent else palette.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.accent else palette.softPillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    )
}
