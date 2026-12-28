package com.bilipure.music.ui.screens.browser

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.browser.BrowserBookmark
import com.bilipure.music.core.browser.BrowserHistoryEntry
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserTab
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Via × Firefox × Safari omnibox address bar supporting:
 * - Both TOP and BOTTOM bar placement
 * - Real domain + HTTPS security lock + Reader Mode indicator
 * - Automatic clipboard URL detection when editing
 * - Local bookmark & history autocomplete suggestions
 * - 1-tap Copy / Share / Bookmark bar while editing current URL
 * - Razor-thin accent loading progress bar
 */
@Composable
fun BrowserAddressBar(
    tab: BrowserTab,
    isEditingAddress: Boolean,
    isTopPosition: Boolean = true,
    isBookmarked: Boolean = false,
    readingLabel: String? = null,
    bookmarks: List<BrowserBookmark> = emptyList(),
    history: List<BrowserHistoryEntry> = emptyList(),
    onEditingChange: (Boolean) -> Unit,
    onSubmitInput: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenSecurityInfo: () -> Unit,
    onToggleReaderMode: () -> Unit = {},
    onCopyUrl: () -> Unit = {},
    onShareUrl: () -> Unit = {},
    onToggleBookmark: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val displayLabel = remember(tab.url, tab.title, tab.isHomePage, readingLabel) {
        if (readingLabel != null) readingLabel
        else if (tab.isHomePage) {
            ""
        } else {
            val host = BrowserUrlHandler.extractRawHost(tab.url)
            if (host.isNotBlank()) host else tab.title.ifBlank { tab.url }
        }
    }

    var textFieldValue by remember(tab.id) {
        mutableStateOf(TextFieldValue(if (tab.isHomePage) "" else tab.url))
    }
    var clipboardUrl by remember { mutableStateOf("") }

    LaunchedEffect(isEditingAddress, tab.url) {
        if (isEditingAddress) {
            val editStr = if (tab.isHomePage) "" else tab.url
            textFieldValue = TextFieldValue(editStr, selection = TextRange(0, editStr.length))
            clipboardUrl = readClipboardWebUrl(context, currentUrl = tab.url)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val suggestions = remember(isEditingAddress, textFieldValue.text, bookmarks, history) {
        if (!isEditingAddress) emptyList()
        else {
            val q = textFieldValue.text.trim().lowercase()
            if (q.length < 2) emptyList()
            else {
                val bmMatches = bookmarks.filter {
                    it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
                }.take(3).map { Triple(it.title, it.url, true) }
                val bmUrls = bmMatches.map { it.second }.toSet()
                val histMatches = history.filter {
                    it.url !in bmUrls && (it.title.lowercase().contains(q) || it.url.lowercase().contains(q))
                }.take(3).map { Triple(it.title, it.url, false) }
                (bmMatches + histMatches).take(5)
            }
        }
    }

    val barBg = if (tab.isIncognito) {
        if (palette.isDark) Color(0xFF191B22) else Color(0xFF23262F)
    } else {
        palette.bgSurface
    }
    val barText = if (tab.isIncognito) Color(0xFFF3F4F6) else palette.textPrimary
    val barMuted = if (tab.isIncognito) Color(0xFF9CA3AF) else palette.textMuted
    val pillBg = if (tab.isIncognito) Color(0xFF2B2F3A) else palette.bgElevated

    val targetProgress = if (tab.isLoading) (tab.progress / 100f).coerceIn(0.05f, 0.98f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 150),
        label = "browserProgress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg)
            .then(if (isTopPosition) Modifier.statusBarsPadding() else Modifier),
    ) {
        // When placed at bottom, show progress & suggestions ABOVE the input bar
        if (!isTopPosition) {
            if (isEditingAddress) {
                EditingSuggestionsPanel(
                    tab = tab,
                    clipboardUrl = clipboardUrl,
                    suggestions = suggestions,
                    isBookmarked = isBookmarked,
                    onPickUrl = { url ->
                        focusManager.clearFocus()
                        onEditingChange(false)
                        onSubmitInput(url)
                    },
                    onCopyUrl = {
                        onCopyUrl()
                        focusManager.clearFocus()
                        onEditingChange(false)
                    },
                    onShareUrl = {
                        onShareUrl()
                        focusManager.clearFocus()
                        onEditingChange(false)
                    },
                    onToggleBookmark = {
                        onToggleBookmark()
                    },
                )
            }
            ThinProgressLine(tab = tab, animatedProgress = animatedProgress)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Left: Security status / Incognito indicator
            val securityIcon = when {
                tab.isIncognito && tab.isHomePage -> Icons.Outlined.Shield
                tab.securityState == BrowserSecurityState.SECURE_HTTPS -> Icons.Outlined.Lock
                tab.securityState == BrowserSecurityState.SSL_ERROR -> Icons.Outlined.GppBad
                tab.securityState == BrowserSecurityState.INSECURE_HTTP -> Icons.Outlined.Info
                else -> Icons.Outlined.Search
            }
            val securityTint = when {
                tab.securityState == BrowserSecurityState.SSL_ERROR -> palette.danger
                tab.securityState == BrowserSecurityState.SECURE_HTTPS -> if (tab.isIncognito) Color(0xFF86EFAC) else Color(0xFF16A34A)
                tab.securityState == BrowserSecurityState.INSECURE_HTTP -> Color(0xFFD97706)
                else -> barMuted
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        focusManager.clearFocus()
                        onEditingChange(false)
                        onOpenSecurityInfo()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = securityIcon,
                    contentDescription = "网站安全信息",
                    tint = securityTint,
                    modifier = Modifier.size(18.dp),
                )
            }

            // Center: Omnibox pill
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(35.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(pillBg)
                    .border(
                        width = if (isEditingAddress) 1.dp else 0.5.dp,
                        color = if (isEditingAddress) palette.accent.copy(alpha = 0.65f) else palette.divider.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clickable(enabled = !isEditingAddress && readingLabel == null) { onEditingChange(true) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (isEditingAddress) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BasicTextField(
                            value = textFieldValue,
                            onValueChange = { textFieldValue = it },
                            singleLine = true,
                            cursorBrush = SolidColor(palette.accent),
                            textStyle = TextStyle(color = barText, fontSize = 13.5.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val query = textFieldValue.text.trim()
                                    focusManager.clearFocus()
                                    onEditingChange(false)
                                    onSubmitInput(query)
                                }
                            ),
                            decorationBox = { inner ->
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                    if (textFieldValue.text.isEmpty()) {
                                        Text("输入网址或搜索内容", color = barMuted, fontSize = 13.sp, maxLines = 1)
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                        )
                        if (textFieldValue.text.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "清除输入",
                                tint = barMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { textFieldValue = TextFieldValue("") },
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (tab.isIncognito) {
                            Text("无痕", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        }
                        Text(
                            text = if (displayLabel.isBlank()) "搜索或输入网址" else displayLabel,
                            color = if (displayLabel.isBlank()) barMuted else barText,
                            fontSize = 13.5.sp,
                            fontWeight = if (displayLabel.isBlank()) FontWeight.Normal else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!tab.isHomePage && tab.readerAvailable) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accentSoft)
                                    .clickable(onClick = onToggleReaderMode)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MenuBook,
                                    contentDescription = "进入阅读模式",
                                    tint = palette.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Right: Reload / Stop / Cancel editing
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (isEditingAddress) {
                            focusManager.clearFocus()
                            onEditingChange(false)
                        } else {
                            onReloadOrStop()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isEditingAddress || tab.isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                    contentDescription = if (tab.isLoading) "停止加载" else "刷新",
                    tint = barText.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (isTopPosition) {
            ThinProgressLine(tab = tab, animatedProgress = animatedProgress)
            if (isEditingAddress) {
                EditingSuggestionsPanel(
                    tab = tab,
                    clipboardUrl = clipboardUrl,
                    suggestions = suggestions,
                    isBookmarked = isBookmarked,
                    onPickUrl = { url ->
                        focusManager.clearFocus()
                        onEditingChange(false)
                        onSubmitInput(url)
                    },
                    onCopyUrl = {
                        onCopyUrl()
                        focusManager.clearFocus()
                        onEditingChange(false)
                    },
                    onShareUrl = {
                        onShareUrl()
                        focusManager.clearFocus()
                        onEditingChange(false)
                    },
                    onToggleBookmark = { onToggleBookmark() },
                )
            }
        }
    }
}

@Composable
private fun ThinProgressLine(tab: BrowserTab, animatedProgress: Float) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = palette.divider.copy(alpha = if (tab.isIncognito) 0.25f else 0.55f),
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        if (tab.isLoading && animatedProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .height(2.dp)
                    .background(palette.accent),
            )
        }
    }
}

@Composable
private fun EditingSuggestionsPanel(
    tab: BrowserTab,
    clipboardUrl: String,
    suggestions: List<Triple<String, String, Boolean>>,
    isBookmarked: Boolean,
    onPickUrl: (String) -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onToggleBookmark: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgSurface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!tab.isHomePage) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickOmniboxAction(Icons.Outlined.ContentCopy, "复制链接", Modifier.weight(1f), onCopyUrl)
                QuickOmniboxAction(Icons.Outlined.Share, "分享", Modifier.weight(1f), onShareUrl)
                QuickOmniboxAction(
                    if (isBookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    if (isBookmarked) "已收藏" else "收藏",
                    Modifier.weight(1f),
                    onToggleBookmark,
                )
            }
        }
        if (clipboardUrl.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentSoft)
                    .clickable { onPickUrl(clipboardUrl) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("访问剪贴板中的链接", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                    Text(clipboardUrl, fontSize = 11.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        suggestions.forEach { (title, url, isBm) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated.copy(alpha = 0.7f))
                    .clickable { onPickUrl(url) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isBm) Icons.Outlined.BookmarkAdded else Icons.Outlined.History,
                    contentDescription = null,
                    tint = if (isBm) palette.accent else palette.textMuted,
                    modifier = Modifier.size(15.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(url, fontSize = 10.8.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun QuickOmniboxAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = palette.textPrimary, modifier = Modifier.size(14.dp))
        Text(" $label", fontSize = 11.5.sp, color = palette.textPrimary)
    }
}

private fun readClipboardWebUrl(context: Context, currentUrl: String): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    val text = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim() }
        .getOrNull()
        .orEmpty()
    if (text.isBlank() || text == currentUrl) return ""
    val candidate = text.lines().firstOrNull()?.trim().orEmpty()
    return if (BrowserUrlHandler.isSafeWebUrl(candidate) && candidate.length <= 512) candidate else ""
}
