package com.eric.changheng.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.eric.changheng.model.AppSkin

/**
 * Dynamic launcher icon manager using the 3 manifest activity-aliases:
 * .IconDefault, .IconTac, .IconStar.
 * Records desired icon immediately and applies it cleanly on onStop() so switching
 * themes never restarts or flickers the active UI (matching original ChangHengPlugin).
 */
object AppIconManager {

  private const val PREFS = "changheng_icon_prefs"
  private const val KEY_WANTED = "wanted_icon"

  private fun iconKeyFor(skin: AppSkin, iconFollow: Boolean): String {
    if (!iconFollow) return "default"
    return when (skin) {
      AppSkin.TAC -> "tac"
      AppSkin.STAR -> "star"
      AppSkin.JADE -> "jade"
      AppSkin.DEFAULT, AppSkin.TIDE -> "default"
    }
  }

  private fun aliasOf(key: String): String = when (key) {
    "tac" -> ".IconTac"
    "star" -> ".IconStar"
    "jade" -> ".IconJade"
    else -> ".IconDefault"
  }

  private fun component(context: Context, key: String): ComponentName {
    val pkg = context.packageName
    return ComponentName(pkg, pkg + aliasOf(key))
  }

  fun setDesiredIcon(context: Context, skin: AppSkin, iconFollow: Boolean) {
    val key = iconKeyFor(skin, iconFollow)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_WANTED, key)
      .apply()
  }

  fun applyPendingIfNeeded(context: Context) {
    // Embedded inside MikuMiku: host app owns the single launcher icon; do not toggle missing aliases.
    return
  }
}
