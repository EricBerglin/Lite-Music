package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Security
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.browser.BrowserAiAssistant
import com.bilipure.music.core.browser.BrowserReaderTheme
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserSettingsState
import com.bilipure.music.core.browser.BrowserSiteSetting
import com.bilipure.music.core.browser.WebReaderArticle
import com.bilipure.music.core.search.ArticleReadingPositionStore
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch

/**
 * Clean native Web Reading Mode with typography controls, theme switching, and scroll-position persistence.
 */
@Composable
fun BrowserReaderOverlay(
    article: WebReaderArticle,
    settings: BrowserSettingsState,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateLineHeight: (Float) -> Unit,
    onUpdateTheme: (BrowserReaderTheme) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onExit: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var showAppearanceBar by remember { mutableStateOf(false) }
    val posId = remember(article.url) { article.url.hashCode().toLong() and 0x7FFFFFFFL }
    val savedPos = remember(posId) { ArticleReadingPositionStore.get(posId) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedPos?.first ?: 0,
        initialFirstVisibleItemScrollOffset = savedPos?.second ?: 0,
    )

    DisposableEffect(posId) {
        onDispose {
            ArticleReadingPositionStore.save(
                posId,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
    }

    val (bgColor, textColor, mutedColor) = when (settings.readerTheme) {
        BrowserReaderTheme.PAPER -> Triple(Color(0xFFFAF9F6), Color(0xFF1F2329), Color(0xFF6B7280))
        BrowserReaderTheme.SEPIA -> Triple(Color(0xFFF5ECD8), Color(0xFF3A2E21), Color(0xFF7D6B54))
        BrowserReaderTheme.NIGHT -> Triple(Color(0xFF15171D), Color(0xFFE5E7EB), Color(0xFF9CA3AF))
        BrowserReaderTheme.FOLLOW_APP -> Triple(palette.bgCanvas, palette.textPrimary, palette.textMuted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onExit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "退出阅读模式", tint = textColor, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "阅读模式 · ${article.siteName.ifBlank { "网页正文" }}",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenAiAssistant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI 网页助手", tint = palette.accent, modifier = Modifier.size(19.dp))
            }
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("字号 ${settings.readerFontSizeSp.toInt()}sp", fontSize = 12.5.sp, color = palette.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReaderMiniBtn("A-") { onUpdateFontSize((settings.readerFontSizeSp - 1f).coerceAtLeast(13f)) }
                        ReaderMiniBtn("A+") { onUpdateFontSize((settings.readerFontSizeSp + 1f).coerceAtMost(24f)) }
                        ReaderMiniBtn("行距-") { onUpdateLineHeight((settings.readerLineHeightMultiplier - 0.1f).coerceAtLeast(1.35f)) }
                        ReaderMiniBtn("行距+") { onUpdateLineHeight((settings.readerLineHeightMultiplier + 0.1f).coerceAtMost(2.2f)) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BrowserReaderTheme.entries.forEach { theme ->
                        val active = theme == settings.readerTheme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accentSoft else palette.bgElevated)
                                .clickable { onUpdateTheme(theme) }
                                .padding(vertical = 7.dp),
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Text(
                        text = article.title,
                        fontSize = (settings.readerFontSizeSp + 5f).sp,
                        lineHeight = (settings.readerFontSizeSp * 1.45f + 5f).sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = listOfNotNull(
                            article.author.takeIf { it.isNotBlank() },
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
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
                items(article.paragraphs) { para ->
                    val isHeading = para.startsWith("## ")
                    val isQuote = para.startsWith("> ")
                    val display = para.removePrefix("## ").removePrefix("> ")
                    Text(
                        text = display,
                        fontSize = if (isHeading) (settings.readerFontSizeSp + 2f).sp else settings.readerFontSizeSp.sp,
                        lineHeight = (settings.readerFontSizeSp * settings.readerLineHeightMultiplier).sp,
                        fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal,
                        color = if (isQuote) mutedColor else textColor,
                        modifier = if (isQuote) {
                            Modifier
                                .fillMaxWidth()
                                .border(0.8.dp, mutedColor.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    )
                }
                item { Spacer(Modifier.height(36.dp)) }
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
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    }
}

/**
 * User-triggered AI Webpage Assistant sheet (Summary / Key Points / Translate / Explain Selection / Q&A).
 * Strictly blocks sensitive/login/payment pages and never runs automatically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserAiSheet(
    aiAssistant: BrowserAiAssistant,
    pageUrl: String,
    pageTitle: String,
    initialAction: BrowserAiAssistant.Action? = null,
    selectedText: String = "",
    extractPageText: suspend () -> String,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    var questionInput by remember { mutableStateOf(selectedText) }
    var isRunning by remember { mutableStateOf(false) }
    var outputText by remember { mutableStateOf("") }
    var errorBanner by remember { mutableStateOf("") }

    fun trigger(action: BrowserAiAssistant.Action) {
        if (isRunning) return
        scope.launch {
            isRunning = true
            errorBanner = ""
            val body = extractPageText()
            when (val res = aiAssistant.runAction(action, pageUrl, pageTitle, body, questionInput.trim())) {
                is BrowserAiAssistant.AiResult.Success -> outputText = res.text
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 网页助手", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text("仅在你主动点击时分析公开正文 · 自动拦截登录/支付敏感页", fontSize = 11.sp, color = palette.textMuted)
                }
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp).clickable(onClick = onDismiss),
                )
            }

            // Quick action chips
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    BrowserAiAssistant.Action.SUMMARY,
                    BrowserAiAssistant.Action.KEY_POINTS,
                    BrowserAiAssistant.Action.TRANSLATE_ZH,
                ).forEach { act ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft)
                            .clickable(enabled = !isRunning) { trigger(act) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(act.labelZh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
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
                    placeholder = { Text("输入关于当前网页的问题，或粘贴选中片段解释", fontSize = 12.5.sp) },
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
                    Text("正在生成回答…", fontSize = 13.sp, color = palette.textSecondary)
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
 * Site Security / Domain Info & Toolbox sheet:
 * Shows real domain, HTTPS status, per-site adblock whitelist, JS toggle, Clear This Site's Data,
 * Add to Quick Dial, AI Assistant, and Custom Tabs compatibility fallback.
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
            // Real Website Domain & Security Header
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
                    Text(
                        text = host.ifBlank { "起始页" },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when (securityState) {
                            BrowserSecurityState.SECURE_HTTPS -> "HTTPS 加密连接 · 本页已过滤 $blockedAdsCount 项广告/追踪"
                            BrowserSecurityState.INSECURE_HTTP -> "HTTP 非加密连接，请勿输入敏感密码"
                            BrowserSecurityState.SSL_ERROR -> "SSL 证书校验异常，已拦截不安全连接"
                            BrowserSecurityState.HOME -> "MikuMiku 本地极简起始页"
                        },
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                    )
                }
            }

            if (host.isNotBlank()) {
                ToolboxToggleRow(
                    title = "当前站点加入广告过滤白名单",
                    subtitle = "若网页排版异常或无法登录，可单独关闭此站过滤",
                    checked = siteSetting.adBlockWhitelisted,
                    onCheckedChange = { onToggleWhitelist() },
                )
                ToolboxToggleRow(
                    title = "允许当前站点运行 JavaScript",
                    subtitle = "关闭后可拦截顽固脚本与弹窗（刷新生效）",
                    checked = siteSetting.jsEnabled,
                    onCheckedChange = onToggleSiteJs,
                )
            }

            ToolboxActionRow(Icons.Outlined.AutoAwesome, "AI 网页助手", "网页摘要、翻译、重点提取与内容问答") {
                onDismiss()
                onOpenAiAssistant()
            }
            if (host.isNotBlank()) {
                ToolboxActionRow(Icons.Outlined.PushPin, "添加到首页快捷网址", "固定 $host 到浏览器起始页") {
                    onDismiss()
                    onAddToQuickDial()
                }
                ToolboxActionRow(Icons.Outlined.DeleteOutline, "清除当前网站数据", "仅删除 $host 的 Cookie、缓存与本地存储") {
                    onDismiss()
                    onClearSiteData()
                }
                ToolboxActionRow(Icons.AutoMirrored.Outlined.OpenInNew, "使用系统浏览器 / Custom Tabs 打开", "特殊网页或登录兼容性兜底") {
                    onDismiss()
                    onOpenInCustomTabs()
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
