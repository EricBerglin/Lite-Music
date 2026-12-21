package com.bilipure.music.ui.screens.ebook

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bilipure.music.core.ebook.PdfViewMode
import com.bilipure.music.core.novel.LocalBookImporter
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelBookmark
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private val INVERT_COLOR_MATRIX = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    )
)

/**
 * Native Memory-Safe Android [PdfRenderer] Ebook Reader:
 * - Renders ONLY visible pages on-demand with a bounded 24 MB LruCache so large 100+ page textbooks
 *   never trigger OOM!
 * - Supports Pinch-to-Zoom & Double-Tap Zoom (1x <-> 2.2x), Continuous Vertical Scroll,
 *   Single-Page Horizontal Pager, Landscape Dual-Page Spread, Night/Invert Mode, Page Jump Slider,
 *   Exact Progress Recovery, Bookmarks, and MikuMiku Companion Music Mini Bar!
 */
@Composable
fun PdfReaderScreen(
    book: NovelBook,
    initialPageIndex: Int,
    novelRepository: NovelRepository,
    playbackState: PlaybackUiState,
    onToggleMusicPlayPause: () -> Unit,
    onMusicPrev: () -> Unit,
    onMusicNext: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val activity = remember(context) { context.findPdfHostActivity() }
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()

    var viewMode by remember { mutableStateOf(PdfViewMode.CONTINUOUS_SCROLL) }
    var nightInvert by remember { mutableStateOf(palette.isDark) }
    var showToolbar by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var currentPage by remember(book.unifiedId) { mutableIntStateOf(initialPageIndex.coerceAtLeast(0)) }
    var totalPages by remember(book.unifiedId) { mutableIntStateOf(1) }
    var errorText by remember(book.unifiedId) { mutableStateOf<String?>(null) }
    val sessionStartMs = remember { mutableLongStateOf(System.currentTimeMillis()) }

    val renderMutex = remember(book.unifiedId) { Mutex() }
    val bitmapCache = remember(book.unifiedId) {
        object : LruCache<Int, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
        }
    }

    var pfd by remember(book.unifiedId) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember(book.unifiedId) { mutableStateOf<PdfRenderer?>(null) }

    // Open PdfRenderer safely off main thread
    LaunchedEffect(book.localFilePath) {
        withContext(Dispatchers.IO) {
            val file = File(book.localFilePath)
            if (!file.exists()) {
                errorText = "本地 PDF 文件不存在或已被移除"
                return@withContext
            }
            runCatching {
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                pfd = fd
                renderer = r
                totalPages = r.pageCount.coerceAtLeast(1)
                currentPage = initialPageIndex.coerceIn(0, (r.pageCount - 1).coerceAtLeast(0))
            }.onFailure { err ->
                errorText = "无法打开此 PDF（可能已加密或文件损坏）：${err.message}"
            }
        }
    }

    fun persistPdfProgress(flushTime: Boolean = false) {
        val elapsedSec = if (flushTime) {
            val sec = ((System.currentTimeMillis() - sessionStartMs.longValue) / 1000L).coerceAtLeast(0L)
            sessionStartMs.longValue = System.currentTimeMillis()
            sec
        } else 0L
        scope.launch {
            novelRepository.updateReadingProgress(
                book = book,
                chapterIndex = currentPage,
                chapterTitle = "第 ${currentPage + 1} 页",
                charOffset = 0,
                totalChapters = totalPages.coerceAtLeast(1),
                activeSourceId = LocalBookImporter.LOCAL_SOURCE_ID,
                addReadingSeconds = elapsedSec,
            )
        }
    }

    DisposableEffect(book.unifiedId) {
        onDispose {
            persistPdfProgress(flushTime = true)
            bitmapCache.evictAll()
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            activity?.let { act ->
                act.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                showPdfSystemBars(act)
            }
        }
    }

    DisposableEffect(showToolbar, activity) {
        if (activity != null) {
            activity.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (showToolbar) showPdfSystemBars(activity) else hidePdfSystemBars(activity)
        }
        onDispose { if (activity != null) showPdfSystemBars(activity) }
    }

    suspend fun renderPageBitmap(pageIdx: Int, targetWidthPx: Int): Bitmap? {
        bitmapCache.get(pageIdx)?.let { if (!it.isRecycled) return it }
        val r = renderer ?: return null
        if (pageIdx !in 0 until r.pageCount) return null
        return withContext(Dispatchers.IO) {
            renderMutex.withLock {
                bitmapCache.get(pageIdx)?.let { if (!it.isRecycled) return@withLock it }
                runCatching {
                    r.openPage(pageIdx).use { page ->
                        val safeW = targetWidthPx.coerceIn(480, 1440)
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1)
                        val safeH = (safeW * ratio).toInt().coerceIn(320, 2400)
                        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmapCache.put(pageIdx, bmp)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    BackHandler {
        if (showToolbar) showToolbar = false
        else {
            persistPdfProgress(flushTime = true)
            onBack()
        }
    }

    val stageBg = if (nightInvert) Color(0xFF0E1014) else Color(0xFFE5E7EB)
    val effectiveMode = if (isLandscape && viewMode == PdfViewMode.DUAL_PAGE_LANDSCAPE) {
        PdfViewMode.DUAL_PAGE_LANDSCAPE
    } else if (viewMode == PdfViewMode.DUAL_PAGE_LANDSCAPE && !isLandscape) {
        PdfViewMode.SINGLE_PAGE
    } else {
        viewMode
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialPageIndex.coerceAtLeast(0))
    LaunchedEffect(listState, effectiveMode) {
        if (effectiveMode == PdfViewMode.CONTINUOUS_SCROLL) {
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { idx ->
                    if (idx in 0 until totalPages) {
                        currentPage = idx
                        persistPdfProgress(false)
                    }
                }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(stageBg)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showToolbar = !showToolbar },
                    onDoubleTap = {
                        if (zoomScale > 1.15f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        } else {
                            zoomScale = 2.2f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextZoom = (zoomScale * zoom).coerceIn(1f, 3.8f)
                    zoomScale = nextZoom
                    panOffset = if (nextZoom <= 1.02f) {
                        Offset.Zero
                    } else {
                        Offset(
                            (panOffset.x + pan.x).coerceIn(-600f * nextZoom, 600f * nextZoom),
                            (panOffset.y + pan.y).coerceIn(-600f * nextZoom, 600f * nextZoom),
                        )
                    }
                }
            },
    ) {
        if (errorText != null) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(errorText!!, fontSize = 14.sp, color = if (nightInvert) Color.White else Color.Black)
                Text(
                    text = "返回书架",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.onAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.accent)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        } else if (renderer == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else {
            val contentModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }

            when (effectiveMode) {
                PdfViewMode.CONTINUOUS_SCROLL -> {
                    LazyColumn(
                        state = listState,
                        modifier = contentModifier,
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(totalPages, key = { it }) { pageIdx ->
                            PdfPageTile(
                                pageIndex = pageIdx,
                                nightInvert = nightInvert,
                                render = { renderPageBitmap(pageIdx, 1100) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                PdfViewMode.SINGLE_PAGE -> {
                    val pagerState = rememberPagerState(
                        initialPage = currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                        pageCount = { totalPages },
                    )
                    LaunchedEffect(pagerState.currentPage) {
                        currentPage = pagerState.currentPage
                        persistPdfProgress(false)
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = contentModifier,
                    ) { pageIdx ->
                        Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                            PdfPageTile(
                                pageIndex = pageIdx,
                                nightInvert = nightInvert,
                                render = { renderPageBitmap(pageIdx, 1280) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                PdfViewMode.DUAL_PAGE_LANDSCAPE -> {
                    val spreadCount = ((totalPages + 1) / 2).coerceAtLeast(1)
                    val pagerState = rememberPagerState(
                        initialPage = (currentPage / 2).coerceIn(0, spreadCount - 1),
                        pageCount = { spreadCount },
                    )
                    LaunchedEffect(pagerState.currentPage) {
                        currentPage = (pagerState.currentPage * 2).coerceIn(0, totalPages - 1)
                        persistPdfProgress(false)
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = contentModifier,
                    ) { spreadIdx ->
                        val leftIdx = spreadIdx * 2
                        val rightIdx = leftIdx + 1
                        Row(
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PdfPageTile(
                                pageIndex = leftIdx,
                                nightInvert = nightInvert,
                                render = { renderPageBitmap(leftIdx, 960) },
                                modifier = Modifier.weight(1f),
                            )
                            if (rightIdx < totalPages) {
                                PdfPageTile(
                                    pageIndex = rightIdx,
                                    nightInvert = nightInvert,
                                    render = { renderPageBitmap(rightIdx, 960) },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Subtle Page Counter Badge
        Text(
            text = "${currentPage + 1} / $totalPages",
            fontSize = 11.sp,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )

        // Top Toolbar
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                        persistPdfProgress(true)
                        onBack()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(book.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("PDF · 第 ${currentPage + 1} / $totalPages 页 · ${viewMode.labelZh}", fontSize = 11.sp, color = palette.textMuted)
                }
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                        scope.launch {
                            novelRepository.addBookmark(
                                NovelBookmark(
                                    bookId = book.unifiedId,
                                    chapterIndex = currentPage,
                                    chapterTitle = "第 ${currentPage + 1} 页",
                                    charOffset = 0,
                                    excerpt = "${book.title} · PDF 第 ${currentPage + 1} 页",
                                )
                            )
                            Toast.makeText(context, "已收藏第 ${currentPage + 1} 页为书签", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "书签", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { nightInvert = !nightInvert },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (nightInvert) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "夜间反色",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                        val all = PdfViewMode.entries
                        viewMode = all[(all.indexOf(viewMode) + 1) % all.size]
                        zoomScale = 1f
                        panOffset = Offset.Zero
                        Toast.makeText(context, "已切换：${viewMode.labelZh}", Toast.LENGTH_SHORT).show()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.ViewCarousel, contentDescription = "切换翻页模式", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Bottom Toolbar (Companion Music + Page Jump Slider)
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    Text(
                        text = playbackState.currentTrack?.title ?: "音乐伴读 · 未播放",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp).clickable(onClick = onMusicPrev))
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp).clickable(onClick = onToggleMusicPlayPause),
                    )
                    Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp).clickable(onClick = onMusicNext))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("页码", fontSize = 12.5.sp, color = palette.textSecondary)
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { target ->
                            val idx = target.toInt().coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                            currentPage = idx
                            if (effectiveMode == PdfViewMode.CONTINUOUS_SCROLL) {
                                scope.launch { runCatching { listState.scrollToItem(idx) } }
                            }
                            persistPdfProgress(false)
                        },
                        valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                    )
                    Text("${currentPage + 1}/$totalPages", fontSize = 12.sp, color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun PdfPageTile(
    pageIndex: Int,
    nightInvert: Boolean,
    render: suspend () -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = pageIndex) {
        value = render()
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (nightInvert) Color(0xFF1A1D24) else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null && !b.isRecycled) {
            val ratio = (b.width.toFloat() / b.height.coerceAtLeast(1).toFloat()).coerceIn(0.4f, 2.2f)
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = "第 ${pageIndex + 1} 页",
                contentScale = ContentScale.Fit,
                colorFilter = if (nightInvert) ColorFilter.colorMatrix(INVERT_COLOR_MATRIX) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private tailrec fun Context.findPdfHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPdfHostActivity()
    else -> null
}

private fun hidePdfSystemBars(activity: Activity) {
    val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    c.hide(WindowInsetsCompat.Type.systemBars())
}

private fun showPdfSystemBars(activity: Activity) {
    WindowCompat.getInsetsController(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars())
}
