package com.bilipure.music.ui.screens.ebook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Safe Chrome Custom Tabs launcher for official external websites (such as Z-Library `https://z-lib.by/`
 * or user-added trusted websites):
 * - User signs in, browses, and downloads entirely inside their own isolated browser tab.
 * - App NEVER reads cookies, NEVER collects credentials, NEVER proxies logins, and NEVER bypasses limits.
 */
object CustomTabsHelper {
    fun openUrl(context: Context, rawUrl: String) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) {
            Toast.makeText(context, "无效的网址：$clean", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = Uri.parse(clean)
        runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .build()
            customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabs.launchUrl(context, uri)
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(context, "未找到可用的浏览器应用", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
