package com.bilipure.music.ui.screens.novel

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.bilipure.music.core.ebook.EbookAiAction
import com.bilipure.music.core.ebook.EbookFullTextHit
import com.bilipure.music.core.ebook.EbookHighlight
import com.bilipure.music.core.ebook.EbookMetadataParser
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.novel.NovelAiCharacterGraph
import com.bilipure.music.core.novel.NovelAiRecapResult
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelBookmark
import com.bilipure.music.core.novel.NovelChapter
import com.bilipure.music.core.novel.NovelChapterContent
import com.bilipure.music.core.novel.NovelChapterSwitchMatch
import com.bilipure.music.core.novel.NovelPageTurnMode
import com.bilipure.music.core.novel.NovelReaderFontFamily
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelSourceBinding
import com.bilipure.music.core.novel.NovelSourceSelector
import com.bilipure.music.core.novel.NovelTextPage
import com.bilipure.music.core.novel.NovelTtsController
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-Featured Native Compose Novel Reader:
 * - Immersive full-screen mode with auto-hiding system bars, top chapter header, and bottom clock/battery/progress bar.
 * - Background-thread pagination with exact character-offset anchoring (zero jumps on font/margin/rotation changes!).
 * - Supports Tap zones, Horizontal Swipe (Slide / Cover / Simulation / None), Continuous Vertical Scroll, Volume-Key Flip, and Auto-Flip.
 * - Integrated MikuMiku Companion Music mini-controller + Playlist binding, System TTS Audiobook, Spoiler-Free AI Recap & Character Graph,
 *   Bookmarks/Notes, Text Selection/Copy, TOC Sidebar, and Smart Auto-Source Switching.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelReaderScreen(
    initialBook: NovelBook,
    initialSourceId: String,
    initialChapterIndex: Int,
    initialCharOffset: Int,
    repository: NovelRepository,
    ebookRepository: EbookRepository? = null,
    preferences: AppPreferences,
    playbackState: PlaybackUiState,
    userPlaylists: List<Playlist>,
    onToggleMusicPlayPause: () -> Unit,
    onMusicPrev: () -> Unit,
    onMusicNext: () -> Unit,
    onPauseMusicForTts: () -> Unit,
    onPlayCompanionPlaylist: (String) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val activity = remember(context) { context.findNovelActivity() }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyFocusRequester = remember { FocusRequester() }

    val config by preferences.novelReaderConfig.collectAsState()
    val bookshelf by repository.bookshelf.collectAsState()
    val shelfEntry = remember(bookshelf, initialBook.unifiedId) {
        bookshelf.firstOrNull { it.unifiedId == initialBook.unifiedId }
    }

    var activeSourceId by remember(initialBook.unifiedId) { mutableStateOf(initialSourceId.ifBlank { initialBook.sourceId }) }
    var chapters by remember(initialBook.unifiedId) { mutableStateOf<List<NovelChapter>>(emptyList()) }
    var currentChapterIndex by remember(initialBook.unifiedId) { mutableIntStateOf(initialChapterIndex.coerceAtLeast(0)) }
    var anchorCharOffset by remember(initialBook.unifiedId) { mutableIntStateOf(initialCharOffset.coerceAtLeast(0)) }
    var currentContent by remember(initialBook.unifiedId) { mutableStateOf<NovelChapterContent?>(null) }
    var pages by remember(initialBook.unifiedId) { mutableStateOf<List<NovelTextPage>>(emptyList()) }
    var currentPageIndex by remember(initialBook.unifiedId) { mutableIntStateOf(0) }

    var isLoadingChapter by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showToolbar by remember { mutableStateOf(false) }
    var isAutoFlipActive by remember { mutableStateOf(false) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showBookmarksTabInToc by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showTtsSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showAiConsentDialog by remember { mutableStateOf(false) }
    var showBookmarkNoteDialog by remember { mutableStateOf(false) }
    var showSelectTextSheet by remember { mutableStateOf(false) }
    var showFullTextSearchSheet by remember { mutableStateOf(false) }
    var fullTextQuery by remember { mutableStateOf("") }
    var fullTextHits by remember { mutableStateOf<List<EbookFullTextHit>>(emptyList()) }
    var ebookAiOutput by remember { mutableStateOf<String?>(null) }
    var ebookAiQuestion by remember { mutableStateOf("") }
    var showCompanionPlaylistSheet by remember { mutableStateOf(false) }
    var pendingSourceConfirm by remember { mutableStateOf<Pair<NovelSourceBinding, NovelChapterSwitchMatch>?>(null) }

    var bookmarks by remember(initialBook.unifiedId) { mutableStateOf<List<NovelBookmark>>(emptyList()) }
    var bookmarkNoteDraft by remember { mutableStateOf("") }

    var aiRecap by remember { mutableStateOf<NovelAiRecapResult?>(null) }
    var aiCharGraph by remember { mutableStateOf<NovelAiCharacterGraph?>(null) }
    var aiLoading by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }

    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var sessionStartMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Clock & Battery status ticker
    var clockText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    LaunchedEffect(Unit) {
        while (isActive) {
            clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            batteryPct = readBatteryPercent(context)
            delay(30_000L)
        }
    }

    // Native TTS controller
    val ttsController = remember(context) {
        NovelTtsController(context = context, onPauseMusicIfNeeded = onPauseMusicForTts)
    }
    val ttsState by ttsController.state.collectAsState()

    // Immersive system bars & brightness override
    DisposableEffect(showToolbar, activity) {
        if (activity != null) {
            if (showToolbar) showNovelSystemBars(activity) else hideNovelSystemBars(activity)
        }
        onDispose {
            if (activity != null) showNovelSystemBars(activity)
        }
    }

    DisposableEffect(config.brightnessOverride, activity) {
        val win = activity?.window
        if (win != null) {
            val lp = win.attributes
            lp.screenBrightness = if (config.brightnessOverride in 0.02f..1f) config.brightnessOverride else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            win.attributes = lp
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (win != null) {
                val lp = win.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Persist reading progress cleanly
    fun persistProgress(flushTime: Boolean = false) {
        val chTitle = chapters.getOrNull(currentChapterIndex)?.title ?: currentContent?.chapterTitle.orEmpty()
        val elapsedSec = if (flushTime) {
            val sec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(0L)
            sessionStartMs = System.currentTimeMillis()
            sec
        } else 0L
        scope.launch {
            repository.updateReadingProgress(
                book = initialBook,
                chapterIndex = currentChapterIndex,
                chapterTitle = chTitle,
                charOffset = anchorCharOffset,
                totalChapters = chapters.size.coerceAtLeast(1),
                activeSourceId = activeSourceId,
                addReadingSeconds = elapsedSec,
            )
        }
    }

    DisposableEffect(Unit) {
        runCatching { keyFocusRequester.requestFocus() }
        onDispose {
            persistProgress(flushTime = true)
            ttsController.release()
        }
    }

    // Load chapter content (with automatic smart failover if alternate sources exist)
    fun loadChapter(targetIndex: Int, targetCharOffset: Int = 0, useSourceId: String = activeSourceId) {
        scope.launch {
            isLoadingChapter = true
            loadError = null
            if (chapters.isEmpty()) {
                chapters = repository.getChapters(initialBook, sourceId = useSourceId)
            }
            val safeIdx = targetIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            currentChapterIndex = safeIdx
            anchorCharOffset = targetCharOffset.coerceAtLeast(0)

            val res = repository.getChapterContent(
                book = initialBook,
                chapters = chapters,
                chapterIndex = safeIdx,
                sourceId = useSourceId,
                preloadAdjacent = true,
            )
            res.onSuccess { content ->
                currentContent = content
                isLoadingChapter = false
                persistProgress(flushTime = false)
            }.onFailure { err ->
                // Attempt intelligent alternate source failover if unlocked and alternates exist
                val lockedId = shelfEntry?.lockedSourceId.orEmpty()
                val alternates = if (lockedId.isBlank()) {
                    NovelSourceSelector.rankAlternateSources(initialBook.alternateSources, useSourceId, repository.healthManager)
                } else emptyList()

                var switched = false
                for (alt in alternates.take(2)) {
                    val altChapters = repository.getChapters(initialBook, sourceId = alt.sourceId)
                    val curTitle = chapters.getOrNull(safeIdx)?.title.orEmpty()
                    val match = NovelSourceSelector.matchChapterOnSwitch(
                        currentChapterTitle = curTitle,
                        prevChapterTitle = chapters.getOrNull(safeIdx - 1)?.title,
                        nextChapterTitle = chapters.getOrNull(safeIdx + 1)?.title,
                        targetChapters = altChapters,
                    )
                    if (match != null && !match.needsUserConfirmation) {
                        val altRes = repository.getChapterContent(initialBook, altChapters, match.targetChapterIndex, alt.sourceId)
                        if (altRes.isSuccess) {
                            activeSourceId = alt.sourceId
                            chapters = altChapters
                            currentChapterIndex = match.targetChapterIndex
                            currentContent = altRes.getOrNull()
                            isLoadingChapter = false
                            switched = true
                            Toast.makeText(context, "已自动切换至更稳定书源：${alt.sourceName}", Toast.LENGTH_SHORT).show()
                            persistProgress(flushTime = false)
                            break
                        }
                    } else if (match != null) {
                        pendingSourceConfirm = alt to match
                        break
                    }
                }
                if (!switched) {
                    isLoadingChapter = false
                    loadError = err.message ?: "章节正文加载失败，请重试或切换书源"
                }
            }
        }
    }

    LaunchedEffect(initialBook.unifiedId) {
        repository.ensureInitialized()
        bookmarks = repository.loadBookmarks(initialBook.unifiedId)
        chapters = repository.getChapters(initialBook, sourceId = activeSourceId)
        loadChapter(initialChapterIndex, initialCharOffset, activeSourceId)
    }

    fun goNextPage() {
        if (pages.isEmpty()) return
        if (currentPageIndex + 1 < pages.size) {
            currentPageIndex += 1
            anchorCharOffset = pages[currentPageIndex].startCharOffset
            persistProgress(flushTime = false)
        } else if (currentChapterIndex + 1 < chapters.size) {
            loadChapter(currentChapterIndex + 1, 0)
        } else {
            Toast.makeText(context, "已经是最后一章了", Toast.LENGTH_SHORT).show()
            isAutoFlipActive = false
        }
    }

    fun goPrevPage() {
        if (pages.isEmpty()) return
        if (currentPageIndex > 0) {
            currentPageIndex -= 1
            anchorCharOffset = pages[currentPageIndex].startCharOffset
            persistProgress(flushTime = false)
        } else if (currentChapterIndex > 0) {
            loadChapter(currentChapterIndex - 1, 0)
        } else {
            Toast.makeText(context, "已经是第一章第一页", Toast.LENGTH_SHORT).show()
        }
    }

    // Auto-timed page flip coroutine
    LaunchedEffect(isAutoFlipActive, config.autoFlipIntervalSec, currentChapterIndex, currentPageIndex) {
        if (!isAutoFlipActive) return@LaunchedEffect
        delay(config.autoFlipIntervalSec.coerceIn(5, 60) * 1000L)
        if (isAutoFlipActive && !showToolbar) {
            goNextPage()
        }
    }

    BackHandler {
        when {
            showToolbar -> showToolbar = false
            else -> {
                persistProgress(flushTime = true)
                onBack()
            }
        }
    }

    val bgColor = Color(config.effectiveBgHex)
    val textColor = Color(config.effectiveTextHex)
    val secondaryColor = Color(config.effectiveSecondaryTextHex)
    val readerFontFamily = when (config.fontFamily) {
        NovelReaderFontFamily.SERIF -> FontFamily.Serif
        NovelReaderFontFamily.MONOSPACE -> FontFamily.Monospace
        NovelReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        NovelReaderFontFamily.SYSTEM_CALLIGRAPHY -> FontFamily.Default
    }
    val readerFontWeight = when (config.fontWeightLevel) {
        300 -> FontWeight.Light
        500 -> FontWeight.Medium
        600 -> FontWeight.SemiBold
        else -> FontWeight.Normal
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .focusRequester(keyFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (config.volumeKeyFlip && ev.type == KeyEventType.KeyDown) {
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_VOLUME_DOWN -> {
                            goNextPage()
                            true
                        }
                        KeyEvent.KEYCODE_VOLUME_UP -> {
                            goPrevPage()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        // 1. Main Reading Stage (measures exact viewport & paginates off-UI-thread)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = config.paddingTopDp.dp,
                    bottom = config.paddingBottomDp.dp,
                    start = config.paddingHorizontalDp.dp,
                    end = config.paddingHorizontalDp.dp,
                ),
        ) {
            val contentWpx = with(density) { maxWidth.toPx().toInt() }
            val contentHpx = with(density) { maxHeight.toPx().toInt() }
            val fontSizePx = with(density) { config.fontSizeSp.sp.toPx() }
            val paraSpacingPx = with(density) { config.paragraphSpacingDp.dp.toPx() }

            // Re-paginate cleanly in background whenever chapter or typography/viewport changes;
            // ALWAYS restore exact reading position by `anchorCharOffset`!
            LaunchedEffect(
                currentContent?.chapterIndex,
                currentContent?.sourceId,
                currentContent?.text,
                contentWpx,
                contentHpx,
                config.fontSizeSp,
                config.lineHeightMultiplier,
                config.paragraphSpacingDp,
                config.firstLineIndentChars,
                config.letterSpacingEm,
                config.fontFamily,
                config.fontWeightLevel,
            ) {
                val content = currentContent ?: return@LaunchedEffect
                val computed = repository.paginator.paginateChapter(
                    chapterKey = "${content.bookId}:${content.sourceId}:${content.chapterIndex}",
                    chapterTitle = content.chapterTitle,
                    rawText = content.text,
                    viewportWidthPx = contentWpx,
                    viewportHeightPx = contentHpx,
                    fontSizePx = fontSizePx,
                    lineHeightMultiplier = config.lineHeightMultiplier,
                    paragraphSpacingPx = paraSpacingPx,
                    firstLineIndentChars = config.firstLineIndentChars,
                    letterSpacingEm = config.letterSpacingEm,
                    fontFamily = config.fontFamily,
                    fontWeight = config.fontWeightLevel,
                )
                pages = computed
                currentPageIndex = repository.paginator.findPageIndexForCharOffset(computed, anchorCharOffset)
            }

            if (isLoadingChapter && currentContent == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent, modifier = Modifier.size(28.dp))
                        Text("正在加载章节正文…", fontSize = 13.sp, color = secondaryColor)
                    }
                }
            } else if (loadError != null && currentContent == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(loadError!!, fontSize = 14.sp, color = textColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "重新加载",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.accent)
                                .clickable { loadChapter(currentChapterIndex, anchorCharOffset) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        Text(
                            text = "切换书源",
                            fontSize = 13.sp,
                            color = textColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .border(0.8.dp, secondaryColor, RoundedCornerShape(16.dp))
                                .clickable { showSourceSheet = true }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            } else if (config.pageTurnMode == NovelPageTurnMode.SCROLL) {
                // Continuous Vertical Scroll Mode
                val scrollState = rememberScrollState()
                val content = currentContent
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { showToolbar = !showToolbar })
                        },
                    verticalArrangement = Arrangement.spacedBy(config.paragraphSpacingDp.dp),
                ) {
                    if (content != null) {
                        Text(
                            text = content.chapterTitle,
                            fontSize = (config.fontSizeSp + 3f).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = readerFontFamily,
                            color = textColor,
                            lineHeight = ((config.fontSizeSp + 3f) * 1.4f).sp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val indent = "\u3000".repeat(config.firstLineIndentChars.coerceIn(0, 4))
                        content.text.split("\n\n").filter { it.isNotBlank() }.forEach { para ->
                            val trimmedP = para.trim()
                            if (trimmedP.startsWith(EbookMetadataParser.IMAGE_MARKER_PREFIX) && trimmedP.endsWith(EbookMetadataParser.IMAGE_MARKER_SUFFIX)) {
                                val imgPath = trimmedP
                                    .removePrefix(EbookMetadataParser.IMAGE_MARKER_PREFIX)
                                    .removeSuffix(EbookMetadataParser.IMAGE_MARKER_SUFFIX)
                                AsyncImage(
                                    model = java.io.File(imgPath),
                                    contentDescription = "正文插图",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                Text(
                                    text = indent + trimmedP,
                                    fontSize = config.fontSizeSp.sp,
                                    fontWeight = readerFontWeight,
                                    fontFamily = readerFontFamily,
                                    letterSpacing = config.letterSpacingEm.em,
                                    lineHeight = (config.fontSizeSp * config.lineHeightMultiplier).sp,
                                    color = textColor,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (currentChapterIndex > 0) {
                                Text(
                                    text = "← 上一章",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { loadChapter(currentChapterIndex - 1, 0) }
                                        .padding(10.dp),
                                )
                            } else Spacer(Modifier.width(1.dp))
                            if (currentChapterIndex + 1 < chapters.size) {
                                Text(
                                    text = "下一章 →",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { loadChapter(currentChapterIndex + 1, 0) }
                                        .padding(10.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                // Paginated Reading Stage with Tap Zones + Slide / Cover / Simulation Horizontal Gestures
                val activePage = pages.getOrNull(currentPageIndex)
                val gestureScaleX = when (config.pageTurnMode) {
                    NovelPageTurnMode.SIMULATION -> (1f - (kotlin.math.abs(dragOffsetPx) / (contentWpx.coerceAtLeast(1) * 4f))).coerceIn(0.92f, 1f)
                    else -> 1f
                }
                val gestureTranslationX = when (config.pageTurnMode) {
                    NovelPageTurnMode.NONE -> 0f
                    NovelPageTurnMode.COVER -> dragOffsetPx.coerceAtMost(0f)
                    else -> dragOffsetPx * 0.65f
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(config.pageTurnMode, pages.size, currentPageIndex, currentChapterIndex) {
                            detectTapGestures { pos ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                when {
                                    pos.x < w * 0.30f -> {
                                        if (showToolbar) showToolbar = false else goPrevPage()
                                    }
                                    pos.x > w * 0.70f -> {
                                        if (showToolbar) showToolbar = false else goNextPage()
                                    }
                                    else -> showToolbar = !showToolbar
                                }
                            }
                        }
                        .pointerInput(config.pageTurnMode, pages.size, currentPageIndex, currentChapterIndex) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragOffsetPx = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragOffsetPx += dragAmount
                                },
                                onDragEnd = {
                                    val threshold = size.width * 0.14f
                                    when {
                                        dragOffsetPx < -threshold -> goNextPage()
                                        dragOffsetPx > threshold -> goPrevPage()
                                    }
                                    dragOffsetPx = 0f
                                },
                                onDragCancel = { dragOffsetPx = 0f },
                            )
                        },
                ) {
                    if (activePage != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = gestureTranslationX
                                    scaleX = gestureScaleX
                                },
                        ) {
                            if (activePage.isFirstPageOfChapter) {
                                Text(
                                    text = activePage.chapterTitle,
                                    fontSize = (config.fontSizeSp + 3f).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = readerFontFamily,
                                    color = textColor,
                                    lineHeight = ((config.fontSizeSp + 3f) * 1.38f).sp,
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }
                            activePage.lines.forEach { line ->
                                Text(
                                    text = line,
                                    fontSize = config.fontSizeSp.sp,
                                    fontWeight = readerFontWeight,
                                    fontFamily = readerFontFamily,
                                    letterSpacing = config.letterSpacingEm.em,
                                    lineHeight = (config.fontSizeSp * config.lineHeightMultiplier).sp,
                                    color = textColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        // Subtle simulation page-edge shadow while dragging
                        if (config.pageTurnMode == NovelPageTurnMode.SIMULATION && kotlin.math.abs(dragOffsetPx) > 12f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(24.dp)
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f))
                                        )
                                    ),
                            )
                        }
                    }
                }
            }
        }

        // 2. Subtle Top Header (Chapter Name) & Bottom Status Bar (Time, Battery, Page & Book %)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = config.paddingHorizontalDp.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = currentContent?.chapterTitle ?: chapters.getOrNull(currentChapterIndex)?.title ?: initialBook.title,
                fontSize = 11.sp,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isAutoFlipActive) {
                Text("自动翻页中", fontSize = 10.5.sp, color = palette.accent)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = config.paddingHorizontalDp.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$clockText · 电量 $batteryPct%",
                fontSize = 11.sp,
                color = secondaryColor,
            )
            val totalCh = chapters.size.coerceAtLeast(1)
            val pct = (((currentChapterIndex + 1).toFloat() / totalCh.toFloat()) * 100f).coerceIn(0f, 100f)
            val pageInfo = if (pages.isNotEmpty() && config.pageTurnMode != NovelPageTurnMode.SCROLL) {
                "${currentPageIndex + 1}/${pages.size} · "
            } else ""
            Text(
                text = "$pageInfo${String.format("%.1f", pct)}%",
                fontSize = 11.sp,
                color = secondaryColor,
            )
        }

        // Floating TTS Active Pill
        if (ttsState.isSpeaking || ttsState.isPaused) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 44.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.accent)
                    .clickable { showTtsSheet = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(16.dp))
                Text(
                    text = if (ttsState.isSpeaking) "听书中 ${ttsState.currentSentenceIndex + 1}/${ttsState.totalSentences}" else "听书已暂停",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onAccent,
                )
            }
        }

        // 3. Top Toolbar Overlay
        AnimatedVisibility(
            visible = showToolbar,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable {
                            persistProgress(flushTime = true)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(initialBook.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = chapters.getOrNull(currentChapterIndex)?.title ?: "",
                        fontSize = 11.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ReaderIconButton(Icons.Rounded.Search, "全文搜索") {
                    showFullTextSearchSheet = true
                }
                ReaderIconButton(Icons.Rounded.BookmarkAdd, "书签/笔记") {
                    bookmarkNoteDraft = ""
                    showBookmarkNoteDialog = true
                }
                ReaderIconButton(Icons.Rounded.ContentCopy, "选词/高亮/翻译") {
                    showSelectTextSheet = true
                }
                ReaderIconButton(Icons.Rounded.SwapHoriz, "换源") {
                    showSourceSheet = true
                }
                ReaderIconButton(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "AI 助手") {
                    if (!repository.aiAssistant.isAiConfigured()) {
                        Toast.makeText(context, "请先在「我的 → 设置」中配置 AI API Key", Toast.LENGTH_LONG).show()
                    } else if (!config.aiConsentGranted) {
                        showAiConsentDialog = true
                    } else {
                        showAiSheet = true
                    }
                }
            }
        }

        // 4. Bottom Toolbar Overlay (Progress Slider + Companion Music Mini-Bar + Action Buttons)
        AnimatedVisibility(
            visible = showToolbar,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // MikuMiku Companion Music Mini Controller
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.softPillBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playbackState.currentTrack?.title ?: (shelfEntry?.companionPlaylistName?.takeIf { it.isNotBlank() }?.let { "伴读歌单：$it" } ?: "音乐伴读 · 未播放"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = palette.textPrimary, modifier = Modifier.size(20.dp).clickable(onClick = onMusicPrev))
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "播放/暂停",
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp).clickable(onClick = onToggleMusicPlayPause),
                    )
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = palette.textPrimary, modifier = Modifier.size(20.dp).clickable(onClick = onMusicNext))
                    Text(
                        text = "歌单",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accentSoft)
                            .clickable { showCompanionPlaylistSheet = true }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                // Chapter Progress Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "上一章",
                        fontSize = 12.5.sp,
                        color = if (currentChapterIndex > 0) palette.textPrimary else palette.textMuted,
                        modifier = Modifier.clickable(enabled = currentChapterIndex > 0) {
                            loadChapter(currentChapterIndex - 1, 0)
                        },
                    )
                    Slider(
                        value = currentChapterIndex.toFloat(),
                        onValueChange = { idx ->
                            val target = idx.toInt().coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
                            if (target != currentChapterIndex) loadChapter(target, 0)
                        },
                        valueRange = 0f..(chapters.size - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                    )
                    Text(
                        text = "下一章",
                        fontSize = 12.5.sp,
                        color = if (currentChapterIndex + 1 < chapters.size) palette.textPrimary else palette.textMuted,
                        modifier = Modifier.clickable(enabled = currentChapterIndex + 1 < chapters.size) {
                            loadChapter(currentChapterIndex + 1, 0)
                        },
                    )
                }

                // Bottom Tool Row: 目录 / 听书 / 自动翻页 / 排版设置
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolbarBottomItem(Icons.AutoMirrored.Rounded.FormatListBulleted, "目录/书签") {
                        showBookmarksTabInToc = false
                        showTocSheet = true
                    }
                    ToolbarBottomItem(Icons.Rounded.Headphones, "TTS 听书") {
                        ttsController.initialize(config.ttsSpeechRate, config.ttsPitch, config.ttsVoiceName)
                        showTtsSheet = true
                    }
                    ToolbarBottomItem(
                        icon = if (isAutoFlipActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        label = if (isAutoFlipActive) "停止翻页" else "自动翻页",
                    ) {
                        isAutoFlipActive = !isAutoFlipActive
                        if (isAutoFlipActive) showToolbar = false
                    }
                    ToolbarBottomItem(Icons.Rounded.Tune, "排版主题") {
                        showSettingsSheet = true
                    }
                }
            }
        }
    }

    // --- Sheets & Dialogs ---

    if (showSettingsSheet) {
        NovelReaderSettingsSheet(
            config = config,
            onUpdate = { preferences.updateNovelReaderConfig(it) },
            onDismiss = { showSettingsSheet = false },
        )
    }

    // TOC & Bookmarks Sheet
    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Text(
                        text = "章节目录 (${chapters.size})",
                        fontSize = 15.sp,
                        fontWeight = if (!showBookmarksTabInToc) FontWeight.Bold else FontWeight.Normal,
                        color = if (!showBookmarksTabInToc) palette.accent else palette.textSecondary,
                        modifier = Modifier.clickable { showBookmarksTabInToc = false },
                    )
                    Text(
                        text = "书签与笔记 (${bookmarks.size})",
                        fontSize = 15.sp,
                        fontWeight = if (showBookmarksTabInToc) FontWeight.Bold else FontWeight.Normal,
                        color = if (showBookmarksTabInToc) palette.accent else palette.textSecondary,
                        modifier = Modifier.clickable { showBookmarksTabInToc = true },
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                if (!showBookmarksTabInToc) {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                        items(chapters, key = { "${it.sourceId}:${it.index}" }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showTocSheet = false
                                        showToolbar = false
                                        loadChapter(ch.index, 0)
                                    }
                                    .padding(vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = ch.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (ch.index == currentChapterIndex) FontWeight.Bold else FontWeight.Normal,
                                    color = if (ch.index == currentChapterIndex) palette.accent else palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("#${ch.index + 1}", fontSize = 11.sp, color = palette.textMuted)
                            }
                            HorizontalDivider(thickness = 0.4.dp, color = palette.divider)
                        }
                    }
                } else {
                    if (bookmarks.isEmpty()) {
                        NovelEmptyStateCard("暂无书签或笔记", "点击顶部书签按钮即可记录当前阅读位置与心得")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                            items(bookmarks, key = { it.id }) { bm ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showTocSheet = false
                                            showToolbar = false
                                            loadChapter(bm.chapterIndex, bm.charOffset)
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(bm.chapterTitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent, modifier = Modifier.weight(1f))
                                        Text(
                                            text = "删除",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFFEF4444),
                                            modifier = Modifier.clickable {
                                                scope.launch {
                                                    repository.deleteBookmark(bm.id)
                                                    bookmarks = repository.loadBookmarks(initialBook.unifiedId)
                                                }
                                            },
                                        )
                                    }
                                    if (bm.excerpt.isNotBlank()) {
                                        Text(bm.excerpt, fontSize = 12.sp, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (bm.note.isNotBlank()) {
                                        Text("笔记：${bm.note}", fontSize = 12.sp, color = palette.textPrimary)
                                    }
                                }
                                HorizontalDivider(thickness = 0.4.dp, color = palette.divider)
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Bookmark & Note Dialog
    if (showBookmarkNoteDialog) {
        val currentExcerpt = pages.getOrNull(currentPageIndex)?.lines?.take(2)?.joinToString("")?.trim().orEmpty()
        AlertDialog(
            onDismissRequest = { showBookmarkNoteDialog = false },
            title = { Text("添加书签 / 笔记", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (currentExcerpt.isNotBlank()) {
                        Text("摘录：$currentExcerpt", fontSize = 12.sp, color = palette.textMuted, maxLines = 2)
                    }
                    BasicTextField(
                        value = bookmarkNoteDraft,
                        onValueChange = { bookmarkNoteDraft = it },
                        textStyle = TextStyle(fontSize = 13.5.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.softPillBg)
                            .padding(10.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repository.addBookmark(
                            NovelBookmark(
                                bookId = initialBook.unifiedId,
                                chapterIndex = currentChapterIndex,
                                chapterTitle = chapters.getOrNull(currentChapterIndex)?.title ?: "",
                                charOffset = anchorCharOffset,
                                excerpt = currentExcerpt,
                                note = bookmarkNoteDraft.trim(),
                            )
                        )
                        bookmarks = repository.loadBookmarks(initialBook.unifiedId)
                        showBookmarkNoteDialog = false
                        Toast.makeText(context, "已保存书签与笔记", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkNoteDialog = false }) { Text("取消") }
            },
        )
    }

    // Text Selection, Highlight, Note, Translate & Ask AI Sheet
    if (showSelectTextSheet) {
        val selectable = (pages.getOrNull(currentPageIndex)?.lines?.joinToString("\n")
            ?: currentContent?.text?.take(2000).orEmpty())
            .replace(Regex("""\[\[IMG:.*?]]"""), "[插图]")
        ModalBottomSheet(
            onDismissRequest = { showSelectTextSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("选词 · 高亮 · 翻译 · 问 AI", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                // Quick Action Bar: [复制] [高亮] [笔记] [翻译] [问AI]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "复制" to {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("excerpt", selectable))
                            Toast.makeText(context, "已复制当前页文本", Toast.LENGTH_SHORT).show()
                        },
                        "高亮" to {
                            scope.launch {
                                ebookRepository?.addHighlight(
                                    EbookHighlight(
                                        bookId = initialBook.unifiedId,
                                        chapterIndex = currentChapterIndex,
                                        chapterTitle = chapters.getOrNull(currentChapterIndex)?.title.orEmpty(),
                                        charStart = anchorCharOffset,
                                        charEnd = anchorCharOffset + selectable.length,
                                        selectedText = selectable.take(200),
                                    )
                                )
                                Toast.makeText(context, "已保存高亮标记", Toast.LENGTH_SHORT).show()
                            }
                        },
                        "笔记" to {
                            showSelectTextSheet = false
                            bookmarkNoteDraft = ""
                            showBookmarkNoteDialog = true
                        },
                        "翻译" to {
                            if (ebookRepository?.aiAssistant?.isConfigured() != true) {
                                Toast.makeText(context, "请先在设置页配置 AI API Key", Toast.LENGTH_SHORT).show()
                            } else if (!config.aiConsentGranted) {
                                showSelectTextSheet = false
                                showAiConsentDialog = true
                            } else {
                                showSelectTextSheet = false
                                showAiSheet = true
                                aiLoading = true
                                aiError = null
                                scope.launch {
                                    val r = ebookRepository.aiAssistant.runAction(
                                        EbookAiAction.TRANSLATE_SELECTION,
                                        initialBook.title,
                                        chapters.getOrNull(currentChapterIndex)?.title.orEmpty(),
                                        selectable.take(1500),
                                    )
                                    aiLoading = false
                                    r.onSuccess { ebookAiOutput = it }.onFailure { aiError = it.message }
                                }
                            }
                        },
                        "问AI" to {
                            showSelectTextSheet = false
                            if (!repository.aiAssistant.isAiConfigured()) {
                                Toast.makeText(context, "请先在设置页配置 AI API Key", Toast.LENGTH_SHORT).show()
                            } else if (!config.aiConsentGranted) {
                                showAiConsentDialog = true
                            } else {
                                showAiSheet = true
                            }
                        },
                    ).forEach { (label, action) ->
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .clickable { action() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                SelectionContainer {
                    Text(selectable, fontSize = 15.sp, lineHeight = 24.sp, color = palette.textPrimary)
                }
            }
        }
    }

    // Full-Text Book Search Sheet
    if (showFullTextSearchSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFullTextSearchSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("本书全文搜索", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = fullTextQuery,
                        onValueChange = { fullTextQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.softPillBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                    Text(
                        text = "搜索",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.onAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .clickable {
                                scope.launch {
                                    fullTextHits = ebookRepository?.searchFullTextInBook(
                                        initialBook.unifiedId,
                                        activeSourceId,
                                        chapters,
                                        fullTextQuery,
                                    ).orEmpty()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(fullTextHits) { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.softPillBg)
                                .clickable {
                                    showFullTextSearchSheet = false
                                    showToolbar = false
                                    loadChapter(hit.chapterIndex, hit.charOffset)
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(hit.chapterTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                            Text(hit.snippet, fontSize = 12.5.sp, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // TTS Audiobook Bottom Sheet
    if (showTtsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTtsSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("TTS 系统听书", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                ttsState.errorMessage?.let { err ->
                    Text(err, fontSize = 12.sp, color = Color(0xFFEF4444))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (ttsState.isSpeaking) "暂停朗读" else "开始朗读本章",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.onAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .clickable {
                                if (ttsState.isSpeaking) {
                                    ttsController.pause()
                                } else if (ttsState.isPaused) {
                                    ttsController.resume()
                                } else {
                                    val txt = currentContent?.text.orEmpty()
                                    if (txt.isNotBlank()) {
                                        ttsController.startReading(txt, anchorCharOffset) {
                                            if (currentChapterIndex + 1 < chapters.size) {
                                                loadChapter(currentChapterIndex + 1, 0)
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                    if (ttsState.isSpeaking || ttsState.isPaused) {
                        Text(
                            text = "停止",
                            fontSize = 13.5.sp,
                            color = palette.textPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.softPillBg)
                                .clickable { ttsController.stop() }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }

                Text("语速：${String.format("%.1fx", ttsState.speechRate)}", fontSize = 13.sp, color = palette.textSecondary)
                Slider(
                    value = ttsState.speechRate,
                    onValueChange = {
                        ttsController.updateRateAndPitch(it, ttsState.pitch)
                        preferences.updateNovelReaderConfig(config.copy(ttsSpeechRate = it))
                    },
                    valueRange = 0.6f..2.0f,
                )

                Text("音调：${String.format("%.1f", ttsState.pitch)}", fontSize = 13.sp, color = palette.textSecondary)
                Slider(
                    value = ttsState.pitch,
                    onValueChange = {
                        ttsController.updateRateAndPitch(ttsState.speechRate, it)
                        preferences.updateNovelReaderConfig(config.copy(ttsPitch = it))
                    },
                    valueRange = 0.6f..1.6f,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("定时停止：", fontSize = 13.sp, color = palette.textSecondary)
                    listOf(0 to "关闭", 15 to "15分", 30 to "30分", 60 to "60分").forEach { (min, label) ->
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .clickable { ttsController.setSleepTimerMinutes(min) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }

    // Companion Playlist Picker Sheet
    if (showCompanionPlaylistSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCompanionPlaylistSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("为《${initialBook.title}》绑定伴读歌单", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                if (userPlaylists.isEmpty()) {
                    Text("暂无自建歌单，可先在「我的」页创建歌单，或继续播放当前音乐队列。", fontSize = 13.sp, color = palette.textMuted)
                } else {
                    userPlaylists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.softPillBg)
                                .clickable {
                                    scope.launch {
                                        if (shelfEntry == null) repository.addToBookshelf(initialBook)
                                        repository.bindCompanionPlaylist(initialBook.unifiedId, pl.id.toString(), pl.name)
                                    }
                                    onPlayCompanionPlaylist(pl.id.toString())
                                    showCompanionPlaylistSheet = false
                                    Toast.makeText(context, "已绑定并开始伴读歌单：${pl.name}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(pl.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                            Text("${pl.trackCount} 首", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }
                }
            }
        }
    }

    // AI Consent Dialog (Required before sending read chapter excerpts to third-party AI!)
    if (showAiConsentDialog) {
        AlertDialog(
            onDismissRequest = { showAiConsentDialog = false },
            title = { Text("启用 AI 阅读助手授权确认", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "使用「AI 前情回顾」或「AI 人物关系」时，应用仅会将你【已经读过】的最近数章正文片段发送至你自行配置的 AI 接口，严禁读取任何未读章节。是否同意？",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    preferences.updateNovelReaderConfig(config.copy(aiConsentGranted = true))
                    showAiConsentDialog = false
                    showAiSheet = true
                }) { Text("同意并继续") }
            },
            dismissButton = {
                TextButton(onClick = { showAiConsentDialog = false }) { Text("取消") }
            },
        )
    }

    // AI Recap & Character Graph Sheet
    if (showAiSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAiSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("AI 伴读助手（严格防剧透）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text("仅分析截至第 ${currentChapterIndex + 1} 章的已读内容，绝不读取后续未读章节。", fontSize = 12.sp, color = palette.textMuted)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "生成前情回顾",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .clickable(enabled = !aiLoading) {
                                aiLoading = true
                                aiError = null
                                scope.launch {
                                    val read = repository.loadReadChaptersForAi(initialBook, activeSourceId, currentChapterIndex)
                                    val res = repository.aiAssistant.generateStoryRecap(initialBook.title, currentChapterIndex, read)
                                    aiLoading = false
                                    res.onSuccess { aiRecap = it }.onFailure { aiError = it.message }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    Text(
                        text = "整理人物关系",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .clickable(enabled = !aiLoading) {
                                aiLoading = true
                                aiError = null
                                scope.launch {
                                    val read = repository.loadReadChaptersForAi(initialBook, activeSourceId, currentChapterIndex)
                                    val res = repository.aiAssistant.analyzeCharacters(initialBook.title, currentChapterIndex, read)
                                    aiLoading = false
                                    res.onSuccess { aiCharGraph = it }.onFailure { aiError = it.message }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                if (ebookRepository != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            EbookAiAction.SUMMARIZE_CHAPTER,
                            EbookAiAction.GENERATE_NOTES,
                            EbookAiAction.EXPLAIN_TERM,
                            EbookAiAction.EXTRACT_KNOWLEDGE,
                        ).forEach { act ->
                            Text(
                                text = act.labelZh,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.softPillBg)
                                    .clickable(enabled = !aiLoading) {
                                        aiLoading = true
                                        aiError = null
                                        scope.launch {
                                            val excerpt = currentContent?.text?.take(3200).orEmpty()
                                            val res = ebookRepository.aiAssistant.runAction(
                                                act,
                                                initialBook.title,
                                                chapters.getOrNull(currentChapterIndex)?.title.orEmpty(),
                                                excerpt,
                                            )
                                            aiLoading = false
                                            res.onSuccess { ebookAiOutput = it }.onFailure { aiError = it.message }
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = ebookAiQuestion,
                            onValueChange = { ebookAiQuestion = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.softPillBg)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Text(
                            text = "已读问答",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .clickable(enabled = !aiLoading && ebookAiQuestion.isNotBlank()) {
                                    aiLoading = true
                                    aiError = null
                                    scope.launch {
                                        val excerpt = currentContent?.text?.take(3200).orEmpty()
                                        val res = ebookRepository.aiAssistant.runAction(
                                            EbookAiAction.QA_READ_CONTENT,
                                            initialBook.title,
                                            chapters.getOrNull(currentChapterIndex)?.title.orEmpty(),
                                            excerpt,
                                            ebookAiQuestion,
                                        )
                                        aiLoading = false
                                        res.onSuccess { ebookAiOutput = it }.onFailure { aiError = it.message }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }

                    ebookAiOutput?.let { out ->
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.softPillBg).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("AI 阅读助手回复", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                            Text(out, fontSize = 12.5.sp, lineHeight = 19.sp, color = palette.textPrimary)
                        }
                    }
                }

                if (aiLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(16.dp))
                        Text("AI 正在整理已读剧情…", fontSize = 12.5.sp, color = palette.textMuted)
                    }
                }
                aiError?.let { Text(it, fontSize = 12.5.sp, color = Color(0xFFEF4444)) }

                aiRecap?.let { recap ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.softPillBg).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("前情回顾（截至 ${recap.throughChapterTitle}）", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text(recap.summary, fontSize = 13.sp, lineHeight = 19.sp, color = palette.textSecondary)
                        recap.keyPlotPoints.forEach { pt ->
                            Text("• $pt", fontSize = 12.5.sp, color = palette.textPrimary)
                        }
                    }
                }

                aiCharGraph?.let { graph ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.softPillBg).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("已登场人物与势力", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        graph.characters.forEach { c ->
                            Text(
                                text = "${c.name}（${c.role}）${if (c.factionOrLocation.isNotBlank()) " · ${c.factionOrLocation}" else ""}\n${c.relationships}",
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = palette.textSecondary,
                            )
                        }
                        if (graph.keyEvents.isNotEmpty()) {
                            Text("重要事件", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            graph.keyEvents.forEach { ev -> Text("• $ev", fontSize = 12.sp, color = palette.textPrimary) }
                        }
                    }
                }
            }
        }
    }

    // Manual Source Switcher Sheet
    if (showSourceSheet) {
        val bindings = initialBook.alternateSources.ifEmpty {
            listOf(NovelSourceBinding(initialBook.sourceId, initialBook.sourceName, initialBook.originBookId, initialBook.bookUrl))
        }
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("切换阅读书源", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                bindings.forEach { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (b.sourceId == activeSourceId) palette.accentSoft else palette.softPillBg)
                            .clickable {
                                showSourceSheet = false
                                if (b.sourceId != activeSourceId) {
                                    scope.launch {
                                        val altChapters = repository.getChapters(initialBook, sourceId = b.sourceId)
                                        val curTitle = chapters.getOrNull(currentChapterIndex)?.title.orEmpty()
                                        val match = NovelSourceSelector.matchChapterOnSwitch(
                                            currentChapterTitle = curTitle,
                                            prevChapterTitle = chapters.getOrNull(currentChapterIndex - 1)?.title,
                                            nextChapterTitle = chapters.getOrNull(currentChapterIndex + 1)?.title,
                                            targetChapters = altChapters,
                                        )
                                        if (match == null) {
                                            Toast.makeText(context, "目标书源目录为空", Toast.LENGTH_SHORT).show()
                                        } else if (match.needsUserConfirmation) {
                                            pendingSourceConfirm = b to match
                                        } else {
                                            activeSourceId = b.sourceId
                                            chapters = altChapters
                                            loadChapter(match.targetChapterIndex, 0, b.sourceId)
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(b.sourceName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text("健康度 ${repository.healthManager.score(b.sourceId).toInt()}分", fontSize = 12.sp, color = palette.textMuted)
                    }
                }
            }
        }
    }

    // Uncertain Chapter Alignment Confirmation Dialog (NEVER blind index jump!)
    pendingSourceConfirm?.let { (binding, match) ->
        AlertDialog(
            onDismissRequest = { pendingSourceConfirm = null },
            title = { Text("确认换源章节定位", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "目标书源「${binding.sourceName}」与当前章节标题存在差异，智能匹配到：\n「${match.targetChapterTitle}」（置信度 ${(match.confidence * 100).toInt()}%）。\n确认切换到该章节吗？",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingSourceConfirm = null
                    scope.launch {
                        val altChapters = repository.getChapters(initialBook, sourceId = binding.sourceId)
                        activeSourceId = binding.sourceId
                        chapters = altChapters
                        loadChapter(match.targetChapterIndex, 0, binding.sourceId)
                    }
                }) { Text("确认切换") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSourceConfirm = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ReaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = palette.textPrimary, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun ToolbarBottomItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = label, tint = palette.textPrimary, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 11.sp, color = palette.textSecondary)
    }
}

private fun readBatteryPercent(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    return if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else 100
}

private tailrec fun Context.findNovelActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findNovelActivity()
    else -> null
}

private fun hideNovelSystemBars(activity: Activity) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

private fun showNovelSystemBars(activity: Activity) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.show(WindowInsetsCompat.Type.systemBars())
}
