package com.eric.changheng.sidebar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import com.bilipure.music.R
import kotlin.math.abs

/**
 * System-wide persistent edge sidebar handle for Changheng Quick Notes (常恒速记侧边栏):
 * - Renders a minimalist white semi-transparent vertical pill bar docked to the left or right edge
 * - Long-press (>= 320ms) triggers haptic feedback and allows smooth vertical dragging to reposition
 *   anywhere along the screen height (and snaps to left/right edge if dragged across the center)
 * - Inward swipe (or quick tap) launches [QuickNotesOverlayActivity] immediately over any app
 * - Position & enabled preference are persisted in `changheng_sidebar_prefs`
 */
class QuickNotesSidebarService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var handleContainer: FrameLayout? = null
    private var pillView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var isLeftEdge: Boolean = true
    private var yFraction: Float = 0.36f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        loadPosition()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                setSidebarEnabled(this, false)
                removeHandle()
                stopForegroundSafely()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HIDE_TEMP -> {
                handleContainer?.visibility = View.GONE
                return START_STICKY
            }
            ACTION_SHOW_TEMP -> {
                handleContainer?.visibility = View.VISIBLE
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        startForegroundCompat()
        ensureHandleAttached()
        return START_STICKY
    }

    override fun onDestroy() {
        removeHandle()
        stopForegroundSafely()
        super.onDestroy()
    }

    private fun ensureHandleAttached() {
        if (handleContainer != null || wm == null) {
            handleContainer?.visibility = View.VISIBLE
            return
        }

        val dm = resources.displayMetrics
        val density = dm.density
        val dp = { v: Float -> (v * density + 0.5f).toInt() }
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        val touchWidthPx = dp(22f)
        val touchHeightPx = dp(82f)
        val pillWidthNormal = dp(4.5f)
        val pillWidthDragging = dp(7.5f)
        val pillHeightNormal = dp(56f)
        val pillHeightDragging = dp(68f)

        val pillDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f).toFloat()
            setColor(Color.argb(195, 255, 255, 255))
            setStroke(dp(0.8f).coerceAtLeast(1), Color.argb(110, 20, 24, 32))
        }

        val pill = View(this).apply {
            background = pillDrawable
            elevation = dp(2f).toFloat()
        }
        pillView = pill

        val container = FrameLayout(this).apply {
            val lp = FrameLayout.LayoutParams(
                pillWidthNormal,
                pillHeightNormal,
                Gravity.CENTER_VERTICAL or (if (isLeftEdge) Gravity.START else Gravity.END),
            ).apply {
                marginStart = if (isLeftEdge) dp(2f) else 0
                marginEnd = if (isLeftEdge) 0 else dp(2f)
            }
            addView(pill, lp)
        }

        val minY = dp(88f)
        val maxY = (screenH - touchHeightPx - dp(96f)).coerceAtLeast(minY + 1)
        val startY = (screenH * yFraction).toInt().coerceIn(minY, maxY)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            touchWidthPx,
            touchHeightPx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (isLeftEdge) 0 else (screenW - touchWidthPx)
            y = startY
        }

        // Gesture state: Long-press to drag vertically (and swap edge), swipe inward or tap to open overlay
        var downRawX = 0f
        var downRawY = 0f
        var startParamY = 0
        var isDraggingMode = false
        var hasOpenedForGesture = false

        val enterDragModeRunnable = Runnable {
            isDraggingMode = true
            performHapticTick(strong = true)
            pillDrawable.setColor(Color.argb(240, 255, 255, 255))
            val lp = pill.layoutParams as FrameLayout.LayoutParams
            lp.width = pillWidthDragging
            lp.height = pillHeightDragging
            pill.layoutParams = lp
        }

        fun resetPillAppearance() {
            pillDrawable.setColor(Color.argb(195, 255, 255, 255))
            val lp = pill.layoutParams as FrameLayout.LayoutParams
            lp.width = pillWidthNormal
            lp.height = pillHeightNormal
            lp.gravity = Gravity.CENTER_VERTICAL or (if (isLeftEdge) Gravity.START else Gravity.END)
            lp.marginStart = if (isLeftEdge) dp(2f) else 0
            lp.marginEnd = if (isLeftEdge) 0 else dp(2f)
            pill.layoutParams = lp
        }

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startParamY = params.y
                    isDraggingMode = false
                    hasOpenedForGesture = false
                    mainHandler.removeCallbacks(enterDragModeRunnable)
                    mainHandler.postDelayed(enterDragModeRunnable, LONG_PRESS_MS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDraggingMode) {
                        // Cancel long-press if user starts swiping inward immediately
                        val inwardDelta = if (isLeftEdge) dx else -dx
                        if (inwardDelta > dp(24f) && inwardDelta > abs(dy) * 1.15f) {
                            mainHandler.removeCallbacks(enterDragModeRunnable)
                            if (!hasOpenedForGesture) {
                                hasOpenedForGesture = true
                                performHapticTick(strong = false)
                                openQuickNotesOverlay()
                            }
                        } else if (abs(dx) > dp(12f) || abs(dy) > dp(12f)) {
                            mainHandler.removeCallbacks(enterDragModeRunnable)
                        }
                    } else {
                        val curScreenH = resources.displayMetrics.heightPixels
                        val curScreenW = resources.displayMetrics.widthPixels
                        val curMaxY = (curScreenH - touchHeightPx - dp(96f)).coerceAtLeast(minY + 1)
                        params.y = (startParamY + dy.toInt()).coerceIn(minY, curMaxY)
                        // Allow docking to left or right edge if dragged across screen center
                        val wantLeft = event.rawX < curScreenW * 0.5f
                        if (wantLeft != isLeftEdge) {
                            isLeftEdge = wantLeft
                            params.x = if (isLeftEdge) 0 else (curScreenW - touchWidthPx)
                        }
                        runCatching { wm?.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(enterDragModeRunnable)
                    if (isDraggingMode) {
                        isDraggingMode = false
                        val curScreenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
                        val curScreenW = resources.displayMetrics.widthPixels
                        params.x = if (isLeftEdge) 0 else (curScreenW - touchWidthPx)
                        yFraction = (params.y.toFloat() / curScreenH.toFloat()).coerceIn(0.08f, 0.85f)
                        savePosition()
                        resetPillAppearance()
                        runCatching { wm?.updateViewLayout(container, params) }
                        performHapticTick(strong = false)
                    } else if (!hasOpenedForGesture && event.actionMasked == MotionEvent.ACTION_UP) {
                        val dx = abs(event.rawX - downRawX)
                        val dy = abs(event.rawY - downRawY)
                        if (dx < dp(14f) && dy < dp(14f)) {
                            performHapticTick(strong = false)
                            openQuickNotesOverlay()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm?.addView(container, params)
            handleContainer = container
            layoutParams = params
        }
    }

    private fun openQuickNotesOverlay() {
        val intent = Intent(this, QuickNotesOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
            putExtra(QuickNotesOverlayActivity.EXTRA_FROM_LEFT, isLeftEdge)
        }
        runCatching { startActivity(intent) }
    }

    private fun removeHandle() {
        handleContainer?.let { v ->
            runCatching { wm?.removeViewImmediate(v) }
        }
        handleContainer = null
        pillView = null
        layoutParams = null
    }

    private fun performHapticTick(strong: Boolean) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val ms = if (strong) 22L else 12L
                    val amp = if (strong) 180 else 100
                    vibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(if (strong) 22L else 12L)
                }
            }
        }
    }

    private fun loadPosition() {
        val sp = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isLeftEdge = sp.getBoolean(KEY_LEFT_EDGE, true)
        yFraction = sp.getFloat(KEY_Y_FRACTION, 0.36f).coerceIn(0.08f, 0.85f)
    }

    private fun savePosition() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LEFT_EDGE, isLeftEdge)
            .putFloat(KEY_Y_FRACTION, yFraction)
            .apply()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "常恒速记侧边栏",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "保持屏幕边缘白色半透明速记侧边栏常驻"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun startForegroundCompat() {
        val openIntent = Intent(this, QuickNotesOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPi = PendingIntent.getActivity(
            this,
            51,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = Intent(this, QuickNotesSidebarService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this,
            52,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("常恒速记侧边栏运行中")
            .setContentText("侧边滑出快速记笔记与待办，长按竖条可上下调位")
            .setContentIntent(openPi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "关闭", stopPi)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
    }

    private fun stopForegroundSafely() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    companion object {
        private const val PREFS_NAME = "changheng_sidebar_prefs"
        private const val KEY_ENABLED = "sidebar_enabled"
        private const val KEY_LEFT_EDGE = "sidebar_left_edge"
        private const val KEY_Y_FRACTION = "sidebar_y_fraction"
        private const val LONG_PRESS_MS = 320L

        private const val CHANNEL_ID = "changheng_quick_sidebar"
        private const val NOTIF_ID = 4508

        const val ACTION_START = "com.eric.changheng.sidebar.ACTION_START"
        const val ACTION_STOP = "com.eric.changheng.sidebar.ACTION_STOP"
        const val ACTION_HIDE_TEMP = "com.eric.changheng.sidebar.ACTION_HIDE_TEMP"
        const val ACTION_SHOW_TEMP = "com.eric.changheng.sidebar.ACTION_SHOW_TEMP"

        fun isSidebarEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)

        fun setSidebarEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }

        fun start(context: Context) {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return
            setSidebarEnabled(appCtx, true)
            val intent = Intent(appCtx, QuickNotesSidebarService::class.java).apply { action = ACTION_START }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            setSidebarEnabled(appCtx, false)
            runCatching { appCtx.stopService(Intent(appCtx, QuickNotesSidebarService::class.java)) }
        }

        fun setHandleTemporarilyVisible(context: Context, visible: Boolean) {
            val appCtx = context.applicationContext
            if (!isSidebarEnabled(appCtx) || !Settings.canDrawOverlays(appCtx)) return
            val intent = Intent(appCtx, QuickNotesSidebarService::class.java).apply {
                action = if (visible) ACTION_SHOW_TEMP else ACTION_HIDE_TEMP
            }
            runCatching { appCtx.startService(intent) }
        }
    }
}
