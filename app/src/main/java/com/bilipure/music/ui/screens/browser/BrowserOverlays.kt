package com.bilipure.music.ui.screens.browser

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.browser.BrowserAiAssistant
import com.bilipure.music.core.browser.BrowserReaderTheme
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserSettingsState
import com.bilipure.music.core.browser.BrowserSiteSetting
import com.bilipure.music.core.browser.WebReaderArticle
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Full-featured Mozilla Readability Native Reader Mode overlay:
 * - Structured rendering for headings, paragraphs, blockquotes, code blocks, lists, tables, and clickable images
 * - 6 themes (跟随主题 / 纯白 / 护眼绿 / 羊皮纸 / 浅灰 / 纯黑)
 * - Font size, font family (默认/衬线/等宽), line-height, letter-spacing & paragraph-spacing controls
 * - Persistent scroll-position save/restore per URL
 * - Android native TextToSpeech (TTS) read-aloud
 * - Offline article save toggle
 * - One-tap AI assistant & seamless switch back to original GeckoView webpage
 */
@Composable
fun BrowserReaderOverlay(
    article: WebReaderArticle,
    settings: BrowserSettingsState,
    initialProgress: Pair<Int, Int>,
    isSavedOffline: Boolean,
    onSaveProgress: (itemIndex: Int, scrollOffset: Int) -> Unit,
    onUpdateSettings: ((BrowserSettingsState) -> BrowserSettingsState) -> Unit,
    onToggleSaveOffline: () -> Unit,
    onOpenImageLightbox: (images: List<String>, startIndex: Int) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onExit: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    var showAppearanceBar by remember { mutableStateOf(false) }
    var isTtsSpeaking by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialProgress.first,
        initialFirstVisibleItemScrollOffset = initialProgress.second,
    )

    DisposableEffect(article.url) {
        onDispose {
            onSaveProgress(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            runCatching {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            }
            ttsEngine = null
        }
    }

    fun toggleTts() {
        if (isTtsSpeaking) {
            runCatching { ttsEngine?.stop() }
            isTtsSpeaking = false
            return
        }
        val text = article.plainTextForTts().take(3600)
        if (text.isBlank()) return
        val existing = ttsEngine
        if (existing != null) {
            isTtsSpeaking = true
            existing.speak(text, TextToSpeech.QUEUE_FLUSH, null, "miku_reader_${System.currentTimeMillis()}")
            return
        }
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching { instance?.language = Locale.SIMPLIFIED_CHINESE }
                isTtsSpeaking = true
                instance?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "miku_reader_${System.currentTimeMillis()}")
            }
        }
        ttsEngine = instance
    }

    val (bgColor, textColor, mutedColor) = when (settings.readerTheme) {
        BrowserReaderTheme.FOLLOW_APP -> Triple(palette.bgCanvas, palette.textPrimary, palette.textMuted)
        else -> Triple(
            Color(settings.readerTheme.bgHex),
            Color(settings.readerTheme.textHex),
            Color(settings.readerTheme.mutedHex),
        )
    }

    val readerFontFamily = when (settings.readerFontFamilyId) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    val allImages = remember(article) {
        (listOf(article.leadImageUrl) + article.images + article.effectiveBlocks.filter { it.kind == "image" }.map { it.url })
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top reader bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onExit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回原网页", tint = textColor, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "阅读模式 · ${article.siteName.ifBlank { "纯净正文" }}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // TTS Read-aloud
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { toggleTts() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isTtsSpeaking) Icons.Outlined.StopCircle else Icons.Outlined.RecordVoiceOver,
                    contentDescription = if (isTtsSpeaking) "停止朗读" else "语音朗读",
                    tint = if (isTtsSpeaking) palette.accent else textColor,
                    modifier = Modifier.size(19.dp),
                )
            }
            // Offline save
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleSaveOffline),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isSavedOffline) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    contentDescription = if (isSavedOffline) "已离线保存" else "离线保存",
                    tint = if (isSavedOffline) palette.accent else textColor,
                    modifier = Modifier.size(19.dp),
                )
            }
            // AI
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenAiAssistant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = "AI 网页助手", tint = palette.accent, modifier = Modifier.size(19.dp))
            }
            // Appearance
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { showAppearanceBar = !showAppearanceBar },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = "排版设置", tint = textColor, modifier = Modifier.size(19.dp))
            }
        }

        if (showAppearanceBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface.copy(alpha = 0.96f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("字号 ${settings.readerFontSizeSp.toInt()}sp · 行距 ${"%.1f".format(settings.readerLineHeightMultiplier)}", fontSize = 12.sp, color = palette.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReaderMiniBtn("A-") { onUpdateSettings { it.copy(readerFontSizeSp = (it.readerFontSizeSp - 1f).coerceAtLeast(13f)) } }
                        ReaderMiniBtn("A+") { onUpdateSettings { it.copy(readerFontSizeSp = (it.readerFontSizeSp + 1f).coerceAtMost(24f)) } }
                        ReaderMiniBtn("行距-") { onUpdateSettings { it.copy(readerLineHeightMultiplier = (it.readerLineHeightMultiplier - 0.1f).coerceAtLeast(1.35f)) } }
                        ReaderMiniBtn("行距+") { onUpdateSettings { it.copy(readerLineHeightMultiplier = (it.readerLineHeightMultiplier + 0.1f).coerceAtMost(2.2f)) } }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("字距 / 段距", fontSize = 12.sp, color = palette.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReaderMiniBtn("字距-") { onUpdateSettings { it.copy(readerLetterSpacingEm = (it.readerLetterSpacingEm - 0.01f).coerceAtLeast(0f)) } }
                        ReaderMiniBtn("字距+") { onUpdateSettings { it.copy(readerLetterSpacingEm = (it.readerLetterSpacingEm + 0.01f).coerceAtMost(0.12f)) } }
                        ReaderMiniBtn("段距-") { onUpdateSettings { it.copy(readerParagraphSpacingDp = (it.readerParagraphSpacingDp - 2f).coerceAtLeast(6f)) } }
                        ReaderMiniBtn("段距+") { onUpdateSettings { it.copy(readerParagraphSpacingDp = (it.readerParagraphSpacingDp + 2f).coerceAtMost(24f)) } }
                    }
                }
                // Font family selector
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("sans" to "无衬线", "serif" to "衬线宋体", "mono" to "等宽代码").forEach { (id, label) ->
                        val active = settings.readerFontFamilyId == id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) palette.accentSoft else palette.bgElevated)
                                .clickable { onUpdateSettings { it.copy(readerFontFamilyId = id) } }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, fontSize = 11.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, color = if (active) palette.accent else palette.textPrimary)
                        }
                    }
                }
                // 6 background themes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BrowserReaderTheme.entries.forEach { theme ->
                        val active = theme == settings.readerTheme
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accentSoft else palette.bgElevated)
                                .border(0.6.dp, if (active) palette.accent else palette.divider, RoundedCornerShape(10.dp))
                                .clickable { onUpdateSettings { it.copy(readerThemeId = theme.id) } }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = theme.labelZh,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) palette.accent else palette.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = mutedColor.copy(alpha = 0.2f))

        SelectionContainer {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(settings.readerParagraphSpacingDp.dp),
            ) {
                item {
                    Text(
                        text = article.title,
                        fontSize = (settings.readerFontSizeSp + 5f).sp,
                        lineHeight = (settings.readerFontSizeSp * 1.42f + 5f).sp,
                        fontFamily = readerFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = listOfNotNull(
                            article.author.takeIf { it.isNotBlank() },
                            article.publishedTime.takeIf { it.isNotBlank() },
                            article.siteName.takeIf { it.isNotBlank() },
                            "约 ${article.wordCount} 字",
                        ).joinToString(" · "),
                        fontSize = 12.sp,
                        color = mutedColor,
                    )
                }

                if (article.leadImageUrl.isNotBlank()) {
                    item {
                        AsyncImage(
                            model = article.leadImageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val idx = allImages.indexOf(article.leadImageUrl).coerceAtLeast(0)
                                    onOpenImageLightbox(allImages.ifEmpty { listOf(article.leadImageUrl) }, idx)
                                },
                        )
                    }
                }

                items(article.effectiveBlocks) { block ->
                    when (block.kind) {
                        "image" -> {
                            if (block.url.isNotBlank()) {
                                AsyncImage(
                                    model = block.url,
                                    contentDescription = block.text,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val idx = allImages.indexOf(block.url).coerceAtLeast(0)
                                            onOpenImageLightbox(allImages.ifEmpty { listOf(block.url) }, idx)
                                        },
                                )
                            }
                        }
                        "heading" -> {
                            Text(
                                text = block.text,
                                fontSize = (settings.readerFontSizeSp + 2.5f).sp,
                                lineHeight = (settings.readerFontSizeSp * 1.45f + 2f).sp,
                                fontFamily = readerFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        "quote" -> {
                            Text(
                                text = block.text,
                                fontSize = (settings.readerFontSizeSp - 0.5f).sp,
                                lineHeight = (settings.readerFontSizeSp * settings.readerLineHeightMultiplier).sp,
                                letterSpacing = settings.readerLetterSpacingEm.em,
                                fontFamily = readerFontFamily,
                                color = mutedColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(mutedColor.copy(alpha = 0.08f))
                                    .border(0.7.dp, mutedColor.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                            )
                        }
                        "code" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(mutedColor.copy(alpha = 0.12f))
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = block.text,
                                    fontSize = (settings.readerFontSizeSp - 2.5f).coerceAtLeast(11.5f).sp,
                                    lineHeight = (settings.readerFontSizeSp * 1.35f).sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = textColor,
                                )
                            }
                        }
                        "table" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(0.7.dp, mutedColor.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = block.text,
                                    fontSize = (settings.readerFontSizeSp - 1.5f).coerceAtLeast(12f).sp,
                                    lineHeight = (settings.readerFontSizeSp * 1.45f).sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = textColor,
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = block.text,
                                fontSize = settings.readerFontSizeSp.sp,
                                lineHeight = (settings.readerFontSizeSp * settings.readerLineHeightMultiplier).sp,
                                letterSpacing = settings.readerLetterSpacingEm.em,
                                fontFamily = readerFontFamily,
                                color = textColor,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(42.dp)) }
            }
        }
    }
}

@Composable
private fun ReaderMiniBtn(label: String, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    }
}

/**
 * Fullscreen horizontal-swipe + pinch-to-zoom Image Lightbox for Reader Mode & Webpage Image Enhancer.
 */
@Composable
fun BrowserImageLightboxOverlay(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            var scale by remember(page) { mutableFloatStateOf(1f) }
            var offset by remember(page) { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(page) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            },
                            onTap = { if (scale <= 1.05f) onDismiss() },
                        )
                    }
                    .pointerInput(page) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1.05f) offset + pan else Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = images[page],
                    contentDescription = null,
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

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${pagerState.currentPage + 1} / ${images.size}",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "关闭图片预览", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Complete 11-action AI Webpage Assistant Bottom Sheet:
 * - Strictly user-triggered only; refuses Incognito & login/payment/banking pages
 * - Supports in-page reversible bilingual paragraph translation injection via GeckoView WebExtension
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserAiSheet(
    aiAssistant: BrowserAiAssistant,
    pageUrl: String,
    pageTitle: String,
    isIncognito: Boolean = false,
    initialAction: BrowserAiAssistant.Action? = null,
    selectedText: String = "",
    extractPageText: suspend () -> String,
    onApplyBilingualToPage: (List<Pair<String, String>>) -> Unit = {},
    onClearBilingualFromPage: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    var questionInput by remember { mutableStateOf(selectedText) }
    var isRunning by remember { mutableStateOf(false) }
    var outputText by remember { mutableStateOf("") }
    var errorBanner by remember { mutableStateOf("") }
    var bilingualInjected by remember { mutableStateOf(false) }

    fun trigger(action: BrowserAiAssistant.Action) {
        if (isRunning) return
        scope.launch {
            isRunning = true
            errorBanner = ""
            val body = extractPageText()
            when (val res = aiAssistant.runAction(action, pageUrl, pageTitle, body, questionInput.trim(), isIncognito)) {
                is BrowserAiAssistant.AiResult.Success -> {
                    outputText = res.text
                    if (action == BrowserAiAssistant.Action.BILINGUAL_TRANSLATE && res.bilingualPairs.isNotEmpty()) {
                        onApplyBilingualToPage(res.bilingualPairs)
                        bilingualInjected = true
                    }
                }
                is BrowserAiAssistant.AiResult.BlockedSensitive -> errorBanner = res.reason
                is BrowserAiAssistant.AiResult.NotConfigured -> errorBanner = res.reason
                is BrowserAiAssistant.AiResult.Error -> errorBanner = res.reason
            }
            isRunning = false
        }
    }

    LaunchedEffect(initialAction) {
        if (initialAction != null) {
            trigger(initialAction)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 网页助手", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text("仅用户主动触发 · 自动隔离无痕页与登录/支付敏感页", fontSize = 11.sp, color = palette.textMuted)
                }
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp).clickable(onClick = onDismiss),
                )
            }

            // Primary analysis actions
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    BrowserAiAssistant.Action.SUMMARY,
                    BrowserAiAssistant.Action.KEY_POINTS,
                    BrowserAiAssistant.Action.LONG_SECTION_SUMMARY,
                    BrowserAiAssistant.Action.RELATED_KEYWORDS,
                    BrowserAiAssistant.Action.BILINGUAL_TRANSLATE,
                ).forEach { act ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft)
                            .clickable(enabled = !isRunning) { trigger(act) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                    ) {
                        Text(act.labelZh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                    }
                }
            }

            // Multi-language translation row (CN / EN / JA / KO)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    BrowserAiAssistant.Action.TRANSLATE_ZH,
                    BrowserAiAssistant.Action.TRANSLATE_EN,
                    BrowserAiAssistant.Action.TRANSLATE_JA,
                    BrowserAiAssistant.Action.TRANSLATE_KO,
                ).forEach { act ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgElevated)
                            .clickable(enabled = !isRunning) { trigger(act) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(act.labelZh, fontSize = 11.5.sp, color = palette.textPrimary)
                    }
                }
                if (bilingualInjected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.danger.copy(alpha = 0.12f))
                            .clickable {
                                onClearBilingualFromPage()
                                bilingualInjected = false
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("还原页面原文", fontSize = 11.5.sp, color = palette.danger, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Custom question or selected text input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = { questionInput = it },
                    placeholder = { Text("输入关于当前网页的问题，或粘贴片段解释", fontSize = 12.5.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = !isRunning && questionInput.isNotBlank(),
                    onClick = {
                        val act = if (selectedText.isNotBlank() && questionInput == selectedText) {
                            BrowserAiAssistant.Action.EXPLAIN_SELECTION
                        } else {
                            BrowserAiAssistant.Action.QA
                        }
                        trigger(act)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("提问", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("正在安全分析页面内容…", fontSize = 13.sp, color = palette.textSecondary)
                }
            } else if (errorBanner.isNotBlank()) {
                Text(
                    text = errorBanner,
                    fontSize = 12.5.sp,
                    color = palette.danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.danger.copy(alpha = 0.08f))
                        .padding(12.dp),
                )
            } else if (outputText.isNotBlank()) {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgElevated)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(outputText, fontSize = 13.2.sp, lineHeight = 20.sp, color = palette.textPrimary)
                    }
                }
            }
        }
    }
}

/**
 * Site Security / Domain Info & Toolbox sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserToolboxSheet(
    url: String,
    host: String,
    securityState: BrowserSecurityState,
    blockedAdsCount: Int,
    siteSetting: BrowserSiteSetting,
    onToggleWhitelist: () -> Unit,
    onToggleSiteJs: (Boolean) -> Unit,
    onClearSiteData: () -> Unit,
    onAddToQuickDial: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenAiAssistant: () -> Unit,
    onOpenInCustomTabs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.bgElevated)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = when (securityState) {
                        BrowserSecurityState.SECURE_HTTPS -> Color(0xFF16A34A)
                        BrowserSecurityState.SSL_ERROR -> palette.danger
                        else -> palette.textMuted
                    },
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(host.ifBlank { "起始页" }, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = when (securityState) {
                            BrowserSecurityState.SECURE_HTTPS -> "HTTPS 加密连接 · 本页已拦截 $blockedAdsCount 项追踪/广告"
                            BrowserSecurityState.INSECURE_HTTP -> "HTTP 非加密连接，请勿输入敏感密码"
                            BrowserSecurityState.SSL_ERROR -> "SSL 证书校验异常，已拒绝不安全连接"
                            BrowserSecurityState.HOME -> "MikuMiku 本地极简起始页"
                        },
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                    )
                }
            }

            if (host.isNotBlank()) {
                ToolboxToggleRow(
                    title = "当前站点加入内容拦截白名单",
                    subtitle = "若网页排版异常或登录受阻，可单独对 $host 关闭过滤",
                    checked = siteSetting.adBlockWhitelisted,
                    onCheckedChange = { onToggleWhitelist() },
                )
                ToolboxToggleRow(
                    title = "允许当前站点运行 JavaScript",
                    subtitle = "关闭可拦截顽固脚本与跳转（刷新生效）",
                    checked = siteSetting.jsEnabled,
                    onCheckedChange = onToggleSiteJs,
                )
            }

            ToolboxActionRow(Icons.Outlined.Extension, "管理当前站点内置扩展", "按站点单独启用/关闭阅读模式、净化、暗黑等扩展") {
                onDismiss()
                onOpenExtensions()
            }
            ToolboxActionRow(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "AI 网页助手", "摘要、分段总结、多语言与双语对照翻译、问答") {
                onDismiss()
                onOpenAiAssistant()
            }
            if (host.isNotBlank()) {
                ToolboxActionRow(Icons.Outlined.PushPin, "添加到首页快捷网址", "固定 $host 到浏览器起始页") {
                    onDismiss()
                    onAddToQuickDial()
                }
                ToolboxActionRow(Icons.Outlined.DeleteOutline, "清除当前网站数据", "仅删除 $host 的 GeckoView 站点存储与 Cookie") {
                    onDismiss()
                    onClearSiteData()
                }
                ToolboxActionRow(Icons.AutoMirrored.Outlined.OpenInNew, "使用 Custom Tabs / 系统浏览器打开", "官方 OAuth 或特殊站点兼容性兜底") {
                    onDismiss()
                    onOpenInCustomTabs()
                }
            }
        }
    }
}

/**
 * Tab back-stack history sheet opened on Long-Press Back button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabHistorySheet(
    entries: List<Pair<String, String>>,
    onJumpToUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Text("当前标签页访问记录", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            if (entries.isEmpty()) {
                Text("当前标签页暂无可回溯的历史页面", fontSize = 13.sp, color = palette.textMuted, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                entries.take(12).forEach { (title, url) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated)
                            .clickable {
                                onDismiss()
                                onJumpToUrl(url)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(title.ifBlank { url }, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(url, fontSize = 11.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * Offline saved Reader Mode articles sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserOfflineArticlesSheet(
    articles: List<WebReaderArticle>,
    onOpenArticle: (WebReaderArticle) -> Unit,
    onDeleteArticle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("离线阅读文章 (${articles.size})", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            if (articles.isEmpty()) {
                Text("暂无离线文章。进入任意网页阅读模式后点击右上角收藏图标即可保存离线阅读。", fontSize = 12.5.sp, color = palette.textMuted, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                articles.take(20).forEach { art ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated)
                            .clickable {
                                onDismiss()
                                onOpenArticle(art)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(art.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${art.siteName.ifBlank { "离线文章" }} · 约 ${art.wordCount} 字", fontSize = 11.sp, color = palette.textMuted)
                        }
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "删除离线文章",
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp).clickable { onDeleteArticle(art.url) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolboxToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgElevated.copy(alpha = 0.65f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.sp, color = palette.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccentFill, checkedTrackColor = palette.accentFill),
        )
    }
}

@Composable
private fun ToolboxActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgElevated.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(19.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.sp, color = palette.textMuted)
        }
    }
}
