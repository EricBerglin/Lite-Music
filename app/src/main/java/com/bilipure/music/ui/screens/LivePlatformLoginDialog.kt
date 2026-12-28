package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.MultiPlatformLiveAuthManager
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Official WebView Sign-In Dialog for Huya (虎牙), Douyu (斗鱼), and AcFun (A站) live platforms.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePlatformLoginDialog(
    platform: LivePlatform,
    onDismiss: () -> Unit,
    onLoginSuccess: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var handledSuccess by remember { mutableStateOf(false) }

    val brandColor = when (platform) {
        LivePlatform.DOUYIN -> Color(0xFFFE2C55)
        LivePlatform.HUYA -> Color(0xFFFF9600)
        LivePlatform.DOUYU -> Color(0xFFFF5D23)
        LivePlatform.ACFUN -> Color(0xFFFD4C5D)
        else -> palette.accent
    }
    val loginUrl = remember(platform) { MultiPlatformLiveAuthManager.loginUrlFor(platform) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgSurface)
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = palette.textPrimary,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(onClick = onDismiss),
                    )
                    Text(
                        text = "登录${platform.displayName}账号",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                }
                Text(
                    text = "完成检测",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = brandColor,
                    modifier = Modifier
                        .clickable {
                            CookieManager.getInstance().flush()
                            val acc = MultiPlatformLiveAuthManager.refresh(platform)
                            if (acc.isLoggedIn) {
                                Toast.makeText(context, "已登录${platform.displayName}：${acc.displayName}", Toast.LENGTH_SHORT).show()
                                onLoginSuccess()
                            } else {
                                Toast.makeText(context, "暂未检测到${platform.displayName}登录态，请在页面内完成登录", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = brandColor,
                    trackColor = palette.divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.userAgentString = if (platform == LivePlatform.DOUYIN) {
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                            } else {
                                settings.userAgentString
                                    .replace("; wv", "")
                                    .replace("Version/4.0 ", "")
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                ): Boolean {
                                    val u = request?.url?.toString().orEmpty()
                                    if (u.startsWith("http://") || u.startsWith("https://")) {
                                        return false
                                    }
                                    // Never jump out to external Douyin app during in-app WebView login
                                    if (platform == LivePlatform.DOUYIN) {
                                        return true
                                    }
                                    // Allow official app handoff if installed; silently ignore if not installed
                                    runCatching {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(u),
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        ctx.startActivity(intent)
                                    }
                                    return true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (platform == LivePlatform.DOUYIN && view != null) {
                                        view.evaluateJavascript(
                                            "(function(){var m=document.querySelector('meta[name=\"viewport\"]');" +
                                                "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}" +
                                                "m.content='width=1180,initial-scale=0.34,minimum-scale=0.25,maximum-scale=2.5,user-scalable=yes';})();",
                                            null,
                                        )
                                    }
                                    if (!handledSuccess) {
                                        cm.flush()
                                        val acc = MultiPlatformLiveAuthManager.refresh(platform)
                                        if (acc.isLoggedIn) {
                                            handledSuccess = true
                                            Toast.makeText(
                                                ctx,
                                                "已登录${platform.displayName}：${acc.displayName}",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            onLoginSuccess()
                                        }
                                    }
                                }
                            }
                            if (loginUrl.isNotBlank()) {
                                loadUrl(loginUrl)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
