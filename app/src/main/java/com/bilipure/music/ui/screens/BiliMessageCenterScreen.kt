package com.bilipure.music.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.bilipure.music.core.message.BiliDmMessageItem
import com.bilipure.music.core.message.BiliDmSession
import com.bilipure.music.core.message.BiliMessageCenterController
import com.bilipure.music.core.message.BiliMessageTab
import com.bilipure.music.core.message.BiliNotificationItem
import com.bilipure.music.ui.components.FrostedEdge
import com.bilipure.music.ui.components.ProgressiveFrostedBackdrop
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale

/**
 * Bilibili Personal Message & Notification Center (消息中心).
 *
 * Capabilities:
 * - Native tabs: 私信 (DM sessions + native thread reader), 回复, @我的, 赞和收藏 (authentic received likes),
 *   系统通知 (when returned by platform).
 * - Strictly distinguishes "received interaction notifications" from "my own favorites"; never fabricates
 *   received-favorite items when Bilibili web API does not provide a separate feed.
 * - Strictly account-scoped in-memory cache; never logs DM content or exposes private messages to AI.
 * - Never auto-marks all notifications as read upon opening; DM read ack fires ONLY when user actually
 *   opens a specific conversation and succeeds on server.
 * - Provides seamless built-in browser fallback to official `https://message.bilibili.com/` for full replies
 *   or unsupported card types.
 */
@Composable
fun BiliMessageCenterScreen(
    controller: BiliMessageCenterController,
    isBiliLoggedIn: Boolean,
    ownerMid: Long,
    onBack: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onOpenOfficialWebUrl: (url: String, title: String) -> Unit,
    onOpenAuthorProfile: (Long) -> Unit = {},
    onOpenMyFavorites: () -> Unit = {},
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val isDark = palette.isDark
    val state by controller.uiState.collectAsState()

    val bgColor = palette.bgCanvas
    val cardColor = palette.bgSurface
    val inkPrimary = palette.textPrimary
    val inkSecondary = palette.textSecondary
    val inkMuted = palette.textMuted
    val dividerColor = if (isDark) Color(0x18FFFFFF) else Color(0x181D8BFF)
    val accent = palette.brandAccent

    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val backdropLayer = rememberGraphicsLayer()
    val statusTopPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showMoreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(isBiliLoggedIn, ownerMid) {
        controller.syncAccountScope()
        if (isBiliLoggedIn && ownerMid > 0L) {
            controller.refreshUnreadIfStale(force = true)
            controller.loadCurrentTab(forceRefresh = false)
        }
    }

    val activeSession = state.activeDmSession
    BackHandler {
        if (activeSession != null) {
            controller.closeDmSession()
        } else {
            onBack()
        }
    }

    val headerBodyHeight = if (activeSession != null) 52.dp else 96.dp
    val totalHeaderHeight = statusTopPad + headerBodyHeight

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        // Scrollable content recorded into backdropLayer so top frosted glass blurs cleanly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (supportsRealBlur) {
                        Modifier.drawWithContent {
                            backdropLayer.record {
                                drawRect(bgColor)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(backdropLayer)
                        }
                    } else Modifier,
                ),
        ) {
            when {
                !isBiliLoggedIn -> {
                    GuestMessagePlaceholder(
                        topPadding = totalHeaderHeight + 36.dp,
                        inkPrimary = inkPrimary,
                        inkSecondary = inkSecondary,
                        accent = accent,
                        cardColor = cardColor,
                        dividerColor = dividerColor,
                        onOpenQrLogin = onOpenQrLogin,
                    )
                }

                activeSession != null -> {
                    DmThreadContent(
                        session = activeSession,
                        messages = state.activeDmMessages,
                        isLoading = state.isLoadingThread,
                        errorMessage = state.threadError,
                        topPadding = totalHeaderHeight + 10.dp,
                        bottomPadding = navBottomPad + 16.dp,
                        isDark = isDark,
                        cardColor = cardColor,
                        inkPrimary = inkPrimary,
                        inkSecondary = inkSecondary,
                        inkMuted = inkMuted,
                        accent = accent,
                        dividerColor = dividerColor,
                        onRetry = { controller.openDmSession(activeSession) },
                        onOpenOfficialThread = {
                            onOpenOfficialWebUrl(activeSession.officialWebUrl, "私信 · ${activeSession.talkerName}")
                        },
                    )
                }

                else -> {
                    MessageTabListContent(
                        tab = state.selectedTab,
                        sessions = state.dmSessions,
                        replies = state.replies,
                        mentions = state.mentions,
                        likes = state.likes,
                        systemNotices = state.systemNotices,
                        isLoading = state.isLoadingTab,
                        errorMessage = state.tabError,
                        topPadding = totalHeaderHeight + 8.dp,
                        bottomPadding = navBottomPad + 24.dp,
                        isDark = isDark,
                        cardColor = cardColor,
                        inkPrimary = inkPrimary,
                        inkSecondary = inkSecondary,
                        inkMuted = inkMuted,
                        dividerColor = dividerColor,
                        accent = accent,
                        onRetry = { controller.loadCurrentTab(forceRefresh = true) },
                        onOpenOfficialTab = {
                            onOpenOfficialWebUrl(state.selectedTab.webUrl, "B站消息 · ${state.selectedTab.label}")
                        },
                        onOpenMyFavorites = onOpenMyFavorites,
                        onOpenSession = { controller.openDmSession(it) },
                        onOpenAuthorProfile = onOpenAuthorProfile,
                        onOpenNotification = { item ->
                            val url = item.targetUri.takeIf { it.startsWith("http") }
                                ?: state.selectedTab.webUrl
                            onOpenOfficialWebUrl(url, item.targetTitle.ifBlank { item.title.ifBlank { "消息详情" } })
                        },
                    )
                }
            }
        }

        // Unified Progressive Frosted Glass Top Header
        ProgressiveFrostedBackdrop(
            edge = FrostedEdge.TOP,
            totalHeight = totalHeaderHeight + 16.dp,
            featherHeight = 16.dp,
            isDark = isDark,
            backdropLayer = if (supportsRealBlur) backdropLayer else null,
            revealFraction = 1f,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            // Row 1: ←  Title  ⋮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .pressableScale(0.92f)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (activeSession != null) controller.closeDmSession() else onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = inkPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = activeSession?.talkerName ?: "消息中心",
                        color = inkPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeSession != null) {
                        Text(
                            text = "B站私信会话 · 只读预览",
                            color = inkMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }

                Box {
                    if (activeSession != null) {
                        Row(
                            modifier = Modifier
                                .pressableScale(0.94f)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f))
                                .border(0.7.dp, accent.copy(alpha = 0.45f), CircleShape)
                                .clickable {
                                    onOpenOfficialWebUrl(activeSession.officialWebUrl, "私信 · ${activeSession.talkerName}")
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                            Text("官方页", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pressableScale(0.92f)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMoreMenu = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "更多选项",
                                tint = inkPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = cardColor,
                        ) {
                            DropdownMenuItem(
                                text = { Text("刷新消息", color = inkPrimary, fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = inkSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMoreMenu = false
                                    controller.refreshUnreadIfStale(force = true)
                                    controller.loadCurrentTab(forceRefresh = true)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("打开 B 站官方消息页", color = inkPrimary, fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenOfficialWebUrl(state.selectedTab.webUrl, "B站官方消息中心")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("我的收藏夹（非互动通知）", color = inkPrimary, fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = inkSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenMyFavorites()
                                },
                            )
                        }
                    }
                }
            }

            // Row 2: [私信] [回复] [@我的] [赞和收藏] [系统通知]
            if (activeSession == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BiliMessageTab.entries.forEach { tab ->
                        val selected = state.selectedTab == tab
                        val tabUnread = if (isBiliLoggedIn) state.unread.tabUnreadCount(tab) else 0
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                                    else if (isDark) Color(0x14FFFFFF) else Color(0x0D000000),
                                )
                                .border(
                                    width = if (selected) 0.9.dp else 0.5.dp,
                                    color = if (selected) accent.copy(alpha = 0.65f) else dividerColor,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    controller.selectTab(tab)
                                }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) accent else inkSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                            if (tabUnread > 0) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (tabUnread > 99) "99+" else tabUnread.toString(),
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
        }
    }
}

@Composable
private fun GuestMessagePlaceholder(
    topPadding: androidx.compose.ui.unit.Dp,
    inkPrimary: Color,
    inkSecondary: Color,
    accent: Color,
    cardColor: Color,
    dividerColor: Color,
    onOpenQrLogin: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .border(0.8.dp, accent.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.NotificationsNone, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
        }
        Text("登录 B 站查看个人消息与互动通知", color = inkPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "查看私信会话、回复我的、@我的与收到的赞。消息数据仅保留在本地内存会话中，退出或切换账号自动清理，绝不上传或用于 AI 推荐。",
            color = inkSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .pressableScale(0.96f)
                .clip(CircleShape)
                .background(accent)
                .clickable(onClick = onOpenQrLogin)
                .padding(horizontal = 24.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("扫码登录 B 站", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MessageTabListContent(
    tab: BiliMessageTab,
    sessions: List<BiliDmSession>,
    replies: List<BiliNotificationItem>,
    mentions: List<BiliNotificationItem>,
    likes: List<BiliNotificationItem>,
    systemNotices: List<BiliNotificationItem>,
    isLoading: Boolean,
    errorMessage: String?,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    isDark: Boolean,
    cardColor: Color,
    inkPrimary: Color,
    inkSecondary: Color,
    inkMuted: Color,
    dividerColor: Color,
    accent: Color,
    onRetry: () -> Unit,
    onOpenOfficialTab: () -> Unit,
    onOpenMyFavorites: () -> Unit,
    onOpenSession: (BiliDmSession) -> Unit,
    onOpenAuthorProfile: (Long) -> Unit,
    onOpenNotification: (BiliNotificationItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
    ) {
        if (tab == BiliMessageTab.LIKES_AND_FAVS) {
            item(key = "likes_fav_honest_notice") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardColor)
                        .border(0.6.dp, dividerColor, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "B 站公开消息接口当前返回「收到的赞」互动通知；暂未提供独立的「他人收藏了我」消息流。",
                        color = inkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "打开官方消息页 >",
                            color = accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenOfficialTab)
                                .padding(vertical = 2.dp),
                        )
                        Text(
                            text = "我的收藏夹（非通知） >",
                            color = inkSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenMyFavorites)
                                .padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }

        if (isLoading && (
                (tab == BiliMessageTab.DIRECT_MESSAGES && sessions.isEmpty()) ||
                    (tab == BiliMessageTab.REPLIES && replies.isEmpty()) ||
                    (tab == BiliMessageTab.MENTIONS && mentions.isEmpty()) ||
                    (tab == BiliMessageTab.LIKES_AND_FAVS && likes.isEmpty()) ||
                    (tab == BiliMessageTab.SYSTEM && systemNotices.isEmpty())
                )
        ) {
            item(key = "msg_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.2.dp, modifier = Modifier.size(26.dp))
                }
            }
            return@LazyColumn
        }

        if (!errorMessage.isNullOrBlank()) {
            item(key = "msg_error") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 28.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardColor)
                        .border(0.6.dp, dividerColor, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(errorMessage, color = inkSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent)
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text("重试", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .border(0.8.dp, dividerColor, CircleShape)
                                .clickable(onClick = onOpenOfficialTab)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text("官方消息页查看", color = inkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        when (tab) {
            BiliMessageTab.DIRECT_MESSAGES -> {
                if (sessions.isEmpty()) {
                    item(key = "dm_empty") {
                        EmptyMessageTabNotice("暂无私信会话", inkMuted, accent, onOpenOfficialTab)
                    }
                } else {
                    items(sessions, key = { "dm:${it.talkerId}:${it.sessionType}" }) { session ->
                        DmSessionRow(
                            session = session,
                            inkPrimary = inkPrimary,
                            inkSecondary = inkSecondary,
                            inkMuted = inkMuted,
                            accent = accent,
                            isDark = isDark,
                            onClick = { onOpenSession(session) },
                        )
                        HorizontalDivider(color = dividerColor, thickness = 0.5.dp, modifier = Modifier.padding(start = 70.dp))
                    }
                }
            }

            BiliMessageTab.REPLIES -> renderNotificationItems(replies, "暂无新回复", inkPrimary, inkSecondary, inkMuted, dividerColor, accent, isDark, onOpenOfficialTab, onOpenAuthorProfile, onOpenNotification)
            BiliMessageTab.MENTIONS -> renderNotificationItems(mentions, "暂无 @我的 通知", inkPrimary, inkSecondary, inkMuted, dividerColor, accent, isDark, onOpenOfficialTab, onOpenAuthorProfile, onOpenNotification)
            BiliMessageTab.LIKES_AND_FAVS -> renderNotificationItems(likes, "暂无收到的赞", inkPrimary, inkSecondary, inkMuted, dividerColor, accent, isDark, onOpenOfficialTab, onOpenAuthorProfile, onOpenNotification)
            BiliMessageTab.SYSTEM -> renderNotificationItems(systemNotices, "暂无系统通知", inkPrimary, inkSecondary, inkMuted, dividerColor, accent, isDark, onOpenOfficialTab, onOpenAuthorProfile, onOpenNotification)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderNotificationItems(
    items: List<BiliNotificationItem>,
    emptyText: String,
    inkPrimary: Color,
    inkSecondary: Color,
    inkMuted: Color,
    dividerColor: Color,
    accent: Color,
    isDark: Boolean,
    onOpenOfficialTab: () -> Unit,
    onOpenAuthorProfile: (Long) -> Unit,
    onOpenNotification: (BiliNotificationItem) -> Unit,
) {
    if (items.isEmpty()) {
        item(key = "empty_$emptyText") {
            EmptyMessageTabNotice(emptyText, inkMuted, accent, onOpenOfficialTab)
        }
        return
    }
    items(items, key = { it.id }) { item ->
        NotificationItemRow(
            item = item,
            inkPrimary = inkPrimary,
            inkSecondary = inkSecondary,
            inkMuted = inkMuted,
            accent = accent,
            isDark = isDark,
            onAvatarClick = { if (item.senderMid > 0L) onOpenAuthorProfile(item.senderMid) },
            onClick = { onOpenNotification(item) },
        )
        HorizontalDivider(color = dividerColor, thickness = 0.5.dp, modifier = Modifier.padding(start = 66.dp))
    }
}

@Composable
private fun EmptyMessageTabNotice(
    message: String,
    inkMuted: Color,
    accent: Color,
    onOpenOfficialTab: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(message, color = inkMuted, fontSize = 14.sp)
        Text(
            text = "前往 B 站官方消息页查看更多 >",
            color = accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenOfficialTab)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DmSessionRow(
    session: BiliDmSession,
    inkPrimary: Color,
    inkSecondary: Color,
    inkMuted: Color,
    accent: Color,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MessageAvatar(url = session.talkerAvatar, name = session.talkerName, size = 44.dp, accent = accent, isDark = isDark)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = session.talkerName,
                    color = inkPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (session.lastMessageTimestampSec > 0L) {
                    Text(
                        text = formatRelativeFeedTime(session.lastMessageTimestampSec),
                        color = inkMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = session.lastMessagePreview,
                    color = inkSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (session.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (session.unreadCount > 99) "99+" else session.unreadCount.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationItemRow(
    item: BiliNotificationItem,
    inkPrimary: Color,
    inkSecondary: Color,
    inkMuted: Color,
    accent: Color,
    isDark: Boolean,
    onAvatarClick: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.clickable(onClick = onAvatarClick)) {
            MessageAvatar(url = item.senderAvatar, name = item.senderName, size = 40.dp, accent = accent, isDark = isDark)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.senderName.ifBlank { "哔哩哔哩" },
                    color = inkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isUnread) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                }
                if (item.timestampSec > 0L) {
                    Text(
                        text = formatRelativeFeedTime(item.timestampSec),
                        color = inkMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
            if (item.title.isNotBlank()) {
                Text(item.title, color = inkSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.body.isNotBlank()) {
                Text(item.body, color = inkPrimary, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (item.targetTitle.isNotBlank() && item.targetTitle != item.body) {
                Text(
                    text = "原内容：${item.targetTitle}",
                    color = inkMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.targetCoverUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = item.targetCoverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun DmThreadContent(
    session: BiliDmSession,
    messages: List<BiliDmMessageItem>,
    isLoading: Boolean,
    errorMessage: String?,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    isDark: Boolean,
    cardColor: Color,
    inkPrimary: Color,
    inkSecondary: Color,
    inkMuted: Color,
    accent: Color,
    dividerColor: Color,
    onRetry: () -> Unit,
    onOpenOfficialThread: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = topPadding, bottom = 12.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isLoading) {
                item(key = "thread_loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent, strokeWidth = 2.2.dp, modifier = Modifier.size(24.dp))
                    }
                }
            } else if (!errorMessage.isNullOrBlank()) {
                item(key = "thread_err") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(errorMessage, color = inkSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.clip(CircleShape).background(accent).clickable(onClick = onRetry)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) { Text("重试", color = Color.White, fontSize = 13.sp) }
                            Box(
                                modifier = Modifier.clip(CircleShape).border(0.8.dp, dividerColor, CircleShape)
                                    .clickable(onClick = onOpenOfficialThread)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) { Text("在官方页查看", color = inkPrimary, fontSize = 13.sp) }
                        }
                    }
                }
            } else if (messages.isEmpty()) {
                item(key = "thread_empty") {
                    EmptyMessageTabNotice("暂无最近消息记录", inkMuted, accent, onOpenOfficialThread)
                }
            } else {
                items(messages, key = { "${it.msgKey}_${it.msgSeqno}" }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isFromSelf) Arrangement.End else Arrangement.Start,
                    ) {
                        Column(
                            horizontalAlignment = if (msg.isFromSelf) Alignment.End else Alignment.Start,
                            modifier = Modifier.widthIn(max = 280.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (msg.isFromSelf) accent.copy(alpha = 0.22f) else cardColor)
                                    .border(
                                        0.6.dp,
                                        if (msg.isFromSelf) accent.copy(alpha = 0.45f) else dividerColor,
                                        RoundedCornerShape(16.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (msg.previewText.isNotBlank()) {
                                        Text(
                                            text = msg.previewText,
                                            color = inkPrimary,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                        )
                                    }
                                    if (msg.imageUrl.isNotBlank()) {
                                        SubcomposeAsyncImage(
                                            model = msg.imageUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(160.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    }
                                }
                            }
                            if (msg.timestampSec > 0L) {
                                Text(
                                    text = formatRelativeFeedTime(msg.timestampSec),
                                    color = inkMuted,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom safe bar linking to official web reply (read-only native v1, no unauthorized write ops!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardColor)
                .border(0.5.dp, dividerColor)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "当前支持原生阅读；发送消息请在官方页完成",
                color = inkMuted,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent)
                    .clickable(onClick = onOpenOfficialThread)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text("前往官方页回复", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MessageAvatar(
    url: String,
    name: String,
    size: androidx.compose.ui.unit.Dp,
    accent: Color,
    isDark: Boolean,
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF23232E) else Color(0xFFEAECEF)),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank()) {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                error = {
                    Text(initial, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                },
            )
        } else {
            Text(initial, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
