package com.eric.changheng

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.ui.ChanghengApp
import com.eric.changheng.ui.ChanghengViewModel
import com.eric.changheng.ui.theme.resolveIsDark
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Dedicated host Activity for the embedded Changheng Native module (launched from MikuMiku's Mine screen
 * or tapped from FocusTimerService live countdown / reminder notifications).
 * Keeps Changheng's theme, skins, status bar style, keep-screen-on, and Xiaomi Notes fully isolated
 * from MikuMiku's MainActivity without any lifecycle or UI conflicts.
 */
class ChanghengHostActivity : ComponentActivity() {

  private val viewModel: ChanghengViewModel by viewModels()

  private val notifPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { /* User choice handled gracefully in Settings */ }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    captureShareIntent(intent)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }

    setContent {
      val persisted by viewModel.persisted.collectAsStateWithLifecycle()
      val isDark = resolveIsDark(persisted.settings.skin, persisted.settings.themeMode, isSystemInDarkTheme())

      LaunchedEffect(isDark) {
        enableEdgeToEdge(
          statusBarStyle = if (isDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
          } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
          },
          navigationBarStyle = if (isDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
          } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
          },
        )
      }

      // Observe only boolean running state so 1-second timer ticks never trigger root Activity recomposition
      LaunchedEffect(persisted.settings.keepAwake) {
        combine(viewModel.timer, viewModel.sport) { t, s ->
          t.phase == TimerPhase.RUNNING || s.phase == TimerPhase.RUNNING
        }.distinctUntilChanged().collect { anyRunning ->
          if (persisted.settings.keepAwake && anyRunning) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
          } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
          }
        }
      }

      ChanghengApp(
        vm = viewModel,
        skipIntroSplash = true,
        onExitToHost = { finish() },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    captureShareIntent(intent)
  }

  private fun captureShareIntent(intent: Intent?) {
    if (intent == null) return
    val openNoteId = intent.getStringExtra(EXTRA_OPEN_NOTE_ID)
    if (!openNoteId.isNullOrBlank()) {
      viewModel.openNoteById(openNoteId)
      return
    }
    if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
      val text = intent.getStringExtra(Intent.EXTRA_TEXT)
      viewModel.handleIncomingSharedText(subject, text)
    }
  }

  companion object {
    const val EXTRA_OPEN_NOTE_ID = "com.eric.changheng.EXTRA_OPEN_NOTE_ID"
  }
}
