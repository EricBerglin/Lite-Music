package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bilipure.music.ui.components.openExternalUrlInCustomTab
import com.bilipure.music.ui.components.openZhihuUrlPreferringApp
import com.bilipure.music.ui.components.shareExternalArticle
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.util.Locale

/**
 * Security-hardened in-app Zhihu official web reader (Tier 3 fallback):
 * - Native MikuMiku toolbar: [返回] 知乎原文 [刷新] [更多]
 * - Strict HTTPS host validation (blocks `zhihu://`, `intent://`, `file://`, `javascript:` auto-launches)
 * - ZERO JavaScriptInterface bridges, ZERO Bilibili cookies, ZERO DeepSeek keys, ZERO SSL bypass
 * - Does NOT require the external Zhihu app; users voluntarily choose Browser or Zhihu app from More menu.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZhihuWebReaderScreen(
    url: String,
    title: String = "知乎原文",
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val safeInitialUrl = remember(url) { sanitizeZhihuWebUrl(url) }

    var currentUrl by remember(safeInitialUrl) { mutableStateOf(safeInitialUrl) }
    var pageTitle by remember(title) { mutableStateOf(title.ifBlank { "知乎原文" }) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var blockedSchemeHint by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Native MikuMiku Top Bar: [返回]  知乎原文  [刷新] [更多]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pageTitle.ifBlank { "知乎原文" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "知乎官方网页 · 应用内安全浏览",
                    fontSize = 10.5.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        loadError = null
                        blockedSchemeHint = false
                        webViewRef?.reload()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable { showMoreMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "更多",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = palette.bgSurface,
                ) {
                    DropdownMenuItem(
                        text = { Text("刷新页面", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMoreMenu = false
                            loadError = null
                            webViewRef?.reload()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制链接", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMoreMenu = false
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("知乎链接", currentUrl))
                            Toast.makeText(context, "已复制知乎链接", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享链接", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMoreMenu = false
                            shareExternalArticle(context, pageTitle, currentUrl)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("使用浏览器打开", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMoreMenu = false
                            openExternalUrlInCustomTab(context, currentUrl)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("使用知乎客户端打开", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMoreMenu = false
                            openZhihuUrlPreferringApp(context, currentUrl)
                        },
                    )
                }
            }
        }

        if (isLoading && loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = palette.accent,
                trackColor = palette.divider,
            )
        } else {
            HorizontalDivider(color = palette.divider, thickness = 0.7.dp)
        }

        if (blockedSchemeHint) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentSoft.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "已拦截页面自动唤起知乎客户端，你可继续在应用内浏览或从右上角菜单切换打开方式",
                    fontSize = 11.5.sp,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (safeInitialUrl.isBlank()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "链接地址无效或非可信 HTTPS 知乎域名，已出于安全原因阻止加载。",
                    fontSize = 13.5.sp,
                    color = palette.textSecondary,
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                loadsImagesAutomatically = true
                                blockNetworkImage = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                // Strict security hardening: zero local file / universal access, zero mixed content
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                @Suppress("DEPRECATION")
                                allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                allowUniversalAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                savePassword = false
                                @Suppress("DEPRECATION")
                                saveFormData = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = MOBILE_WEB_UA
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isLoading = newProgress < 100
                                }

                                override fun onReceivedTitle(view: WebView?, webTitle: String?) {
                                    val clean = webTitle?.trim().orEmpty()
                                    if (clean.isNotBlank() && !clean.startsWith("http")) {
                                        pageTitle = clean
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url ?: return true
                                    val scheme = target.scheme?.lowercase(Locale.ROOT).orEmpty()
                                    // Block non-HTTPS schemes (zhihu://, intent://, market://, javascript:, file://)
                                    if (scheme != "https") {
                                        if (scheme == "zhihu" || scheme == "intent") {
                                            blockedSchemeHint = true
                                        }
                                        return true
                                    }
                                    val targetStr = target.toString()
                                    if (!isAllowedZhihuNavigationHost(target.host.orEmpty())) {
                                        // Non-Zhihu external link: open safely via system Custom Tabs instead of inside Zhihu reader
                                        openExternalUrlInCustomTab(ctx, targetStr)
                                        return true
                                    }
                                    currentUrl = targetStr
                                    return false
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    loadError = null
                                    if (!url.isNullOrBlank() && url.startsWith("https://")) {
                                        currentUrl = url
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    loadProgress = 100
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        loadError = error?.description?.toString()?.ifBlank { "网页加载失败" } ?: "网页加载失败"
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?,
                                ) {
                                    // Strictly NEVER ignore SSL certificate errors!
                                    handler?.cancel()
                                    isLoading = false
                                    loadError = "HTTPS 安全证书校验失败，已拒绝继续加载"
                                }
                            }
                            loadUrl(safeInitialUrl)
                        }
                    },
                )

                if (loadError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.bgCanvas.copy(alpha = 0.96f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgElevated)
                                .border(0.7.dp, palette.divider, RoundedCornerShape(16.dp))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "知乎网页暂未能加载",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = loadError ?: "网络异常或知乎页面需要验证，请重试或改用浏览器打开。",
                                fontSize = 12.5.sp,
                                color = palette.textSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        loadError = null
                                        webViewRef?.loadUrl(currentUrl)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accentFill,
                                        contentColor = palette.onAccentFill,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("重新加载", fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { openExternalUrlInCustomTab(context, currentUrl) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accentSoft,
                                        contentColor = palette.accent,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("浏览器打开", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun sanitizeZhihuWebUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    if (clean.isBlank()) return ""
    val normalized = when {
        clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("http://", ignoreCase = true) -> "https://" + clean.removePrefix("http://")
        else -> return ""
    }
    val host = runCatching { java.net.URI(normalized).host.orEmpty() }.getOrDefault("")
    return if (isAllowedZhihuNavigationHost(host)) normalized else ""
}

internal fun isAllowedZhihuNavigationHost(hostRaw: String): Boolean {
    val host = hostRaw.trim().lowercase(Locale.ROOT)
    if (host.isBlank()) return false
    return host == "zhihu.com" ||
        host.endsWith(".zhihu.com") ||
        host == "zhimg.com" ||
        host.endsWith(".zhimg.com")
}

private const val MOBILE_WEB_UA =
    "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
