package com.bilipure.music.ui.screens.browser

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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserTab
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Via-inspired ultra-clean 48dp top address bar:
 * `[Security / Domain Info]  [Address or Search Omnibox]  [Reload / Stop]`
 * plus a razor-thin 2dp progress indicator tinted in the active MikuMiku accent color.
 */
@Composable
fun BrowserAddressBar(
    tab: BrowserTab,
    isEditingAddress: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onSubmitInput: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenSecurityInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val displayLabel = remember(tab.url, tab.title, tab.isHomePage) {
        if (tab.isHomePage) {
            ""
        } else {
            val host = BrowserUrlHandler.extractRawHost(tab.url)
            if (host.isNotBlank()) host else tab.title.ifBlank { tab.url }
        }
    }

    var textFieldValue by remember(tab.id) {
        mutableStateOf(TextFieldValue(if (tab.isHomePage) "" else tab.url))
    }

    LaunchedEffect(isEditingAddress, tab.url) {
        if (isEditingAddress) {
            val editStr = if (tab.isHomePage) "" else tab.url
            textFieldValue = TextFieldValue(editStr, selection = TextRange(0, editStr.length))
            runCatching { focusRequester.requestFocus() }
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg)
            .statusBarsPadding(),
    ) {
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

            // Center: Minimalist omnibox pill
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(pillBg)
                    .border(
                        width = if (isEditingAddress) 1.dp else 0.5.dp,
                        color = if (isEditingAddress) palette.accent.copy(alpha = 0.65f) else palette.divider.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(17.dp),
                    )
                    .clickable(enabled = !isEditingAddress) {
                        onEditingChange(true)
                    }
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
                            textStyle = TextStyle(
                                color = barText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Go,
                                keyboardType = KeyboardType.Uri,
                            ),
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
                                        Text(
                                            text = "输入网址或搜索内容",
                                            color = barMuted,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (!state.isFocused && isEditingAddress) {
                                        onEditingChange(false)
                                    }
                                },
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
                            Text(
                                text = "无痕",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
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
                    }
                }
            }

            // Right: Reload / Stop button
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

        // Ultra-thin 2dp loading progress bar following app accent color
        val targetProgress = if (tab.isLoading) (tab.progress / 100f).coerceIn(0.05f, 0.98f) else 0f
        val animatedProgress by animateFloatAsState(
            targetValue = targetProgress,
            animationSpec = tween(durationMillis = 150),
            label = "browserProgress",
        )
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
}
