package com.bilipure.music.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bilipure.music.ui.theme.BiliPurePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Loads a high-resolution software Bitmap suitable for smooth interactive cropping
 * (respecting EXIF rotation and HEIC/WebP/PNG/JPEG via ImageDecoder on API 28+).
 */
internal fun loadBitmapForCrop(ctx: Context, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (longest > 1440) {
                    val scale = 1440f / longest.toFloat()
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(200),
                        (h * scale).toInt().coerceAtLeast(200),
                    )
                }
            }
        }.getOrNull()
        if (decoded != null) return decoded
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        ?: throw IllegalStateException("无法读取所选图片")
    val srcW = bounds.outWidth
    val srcH = bounds.outHeight
    if (srcW <= 0 || srcH <= 0) throw IllegalStateException("图片格式不支持")

    var sample = 1
    while (max(srcW, srcH) / (sample * 2) >= 1440) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        ?: throw IllegalStateException("图片解码失败，请换一张常见格式图片")
}

/**
 * Extracts the exact circular-frame square region from [source], scales to 200x200,
 * and compresses to a JPEG Data URI guaranteed under server limits.
 */
internal fun cropBitmapToAvatarDataUri(
    source: Bitmap,
    cropSidePx: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
): String {
    val bw = source.width.coerceAtLeast(1)
    val bh = source.height.coerceAtLeast(1)
    val safeCrop = cropSidePx.coerceAtLeast(1f)
    val baseScale = max(safeCrop / bw.toFloat(), safeCrop / bh.toFloat())
    val totalScale = (baseScale * scale.coerceIn(1f, 5f)).coerceAtLeast(0.0001f)
    val dispW = bw * totalScale
    val dispH = bh * totalScale
    val maxOffX = ((dispW - safeCrop) / 2f).coerceAtLeast(0f)
    val maxOffY = ((dispH - safeCrop) / 2f).coerceAtLeast(0f)
    val clampedX = offsetX.coerceIn(-maxOffX, maxOffX)
    val clampedY = offsetY.coerceIn(-maxOffY, maxOffY)

    val dx = (dispW - safeCrop) / 2f - clampedX
    val dy = (dispH - safeCrop) / 2f - clampedY
    val srcLeft = (dx / totalScale).roundToInt().coerceIn(0, bw - 1)
    val srcTop = (dy / totalScale).roundToInt().coerceIn(0, bh - 1)
    val maxValidSide = min(bw - srcLeft, bh - srcTop).coerceAtLeast(1)
    val srcSide = (safeCrop / totalScale).roundToInt().coerceIn(1, maxValidSide)

    val cropped = Bitmap.createBitmap(source, srcLeft, srcTop, srcSide, srcSide)
    val targetDim = 200
    val scaled = if (cropped.width == targetDim && cropped.height == targetDim) {
        cropped
    } else {
        Bitmap.createScaledBitmap(cropped, targetDim, targetDim, true)
    }

    var result = ""
    try {
        for (quality in listOf(84, 74, 62, 48, 36)) {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (b64.length <= 44000) {
                result = "data:image/jpeg;base64,$b64"
                break
            }
        }
    } finally {
        if (scaled !== cropped && !scaled.isRecycled) scaled.recycle()
        if (cropped !== source && !cropped.isRecycled) cropped.recycle()
    }
    if (result.isEmpty()) throw IllegalStateException("裁切后的图片过大，请换一张图片")
    return result
}

/**
 * Full-screen interactive circular avatar cropper with pinch-to-zoom, drag-to-pan,
 * zoom slider, and pixel-accurate circular cutout preview.
 */
@Composable
internal fun MikuAvatarCropDialog(
    uri: Uri,
    palette: BiliPurePalette,
    onCancel: () -> Unit,
    onCropped: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val activityCtx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadedBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(uri) { mutableStateOf(true) }
    var exporting by remember { mutableStateOf(false) }

    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }
    var activeCropSidePx by remember { mutableFloatStateOf(600f) }

    LaunchedEffect(uri) {
        loading = true
        try {
            loadedBitmap = withContext(Dispatchers.IO) { loadBitmapForCrop(activityCtx, uri) }
        } catch (e: Exception) {
            onError(e.message ?: "读取图片失败，请换一张重试")
            onCancel()
        } finally {
            loading = false
        }
    }

    DisposableEffect(loadedBitmap) {
        val bmp = loadedBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!exporting) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !exporting,
            dismissOnClickOutside = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0E))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Bar: Cancel | Title | Reset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    color = Color(0xFFD4D4DC),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !exporting) { onCancel() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Text(
                    text = "裁切头像",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !exporting && loadedBitmap != null) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "重置",
                        tint = Color(0xFFD4D4DC),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "重置",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.5.sp),
                        color = Color(0xFFD4D4DC),
                    )
                }
            }

            // Center Interactive Crop Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }
                val boxH = with(density) { maxHeight.toPx() }
                val cropSidePx = (min(boxW, boxH) - with(density) { 44.dp.toPx() })
                    .coerceIn(with(density) { 200.dp.toPx() }, with(density) { 340.dp.toPx() })

                LaunchedEffect(cropSidePx) {
                    activeCropSidePx = cropSidePx
                }

                val bmp = loadedBitmap
                if (loading || bmp == null) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp),
                    )
                } else {
                    val imageBmp = remember(bmp) { bmp.asImageBitmap() }
                    val bw = bmp.width.toFloat().coerceAtLeast(1f)
                    val bh = bmp.height.toFloat().coerceAtLeast(1f)
                    val baseScale = max(cropSidePx / bw, cropSidePx / bh)

                    fun clampOffsets(nextScale: Float, rawX: Float, rawY: Float): Pair<Float, Float> {
                        val dispW = bw * baseScale * nextScale
                        val dispH = bh * baseScale * nextScale
                        val maxX = ((dispW - cropSidePx) / 2f).coerceAtLeast(0f)
                        val maxY = ((dispH - cropSidePx) / 2f).coerceAtLeast(0f)
                        return rawX.coerceIn(-maxX, maxX) to rawY.coerceIn(-maxY, maxY)
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(bmp, cropSidePx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                    val (nx, ny) = clampOffsets(nextScale, offsetX + pan.x, offsetY + pan.y)
                                    scale = nextScale
                                    offsetX = nx
                                    offsetY = ny
                                }
                            },
                    ) {
                        val totalScale = baseScale * scale
                        val dispW = (bw * totalScale).roundToInt().coerceAtLeast(1)
                        val dispH = (bh * totalScale).roundToInt().coerceAtLeast(1)
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val left = (centerX - dispW / 2f + offsetX).roundToInt()
                        val top = (centerY - dispH / 2f + offsetY).roundToInt()

                        // Draw the panned & zoomed user photo
                        drawImage(
                            image = imageBmp,
                            dstOffset = IntOffset(left, top),
                            dstSize = IntSize(dispW, dispH),
                        )

                        // Dark scrim with exact circular cutout
                        val half = cropSidePx / 2f
                        val cropRect = Rect(
                            left = centerX - half,
                            top = centerY - half,
                            right = centerX + half,
                            bottom = centerY + half,
                        )
                        val overlayPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addOval(cropRect)
                        }
                        drawPath(path = overlayPath, color = Color(0xB8000000))

                        // Subtle 3x3 alignment grid inside circle
                        val third = cropSidePx / 3f
                        val gridColor = Color(0x30FFFFFF)
                        drawLine(
                            color = gridColor,
                            start = Offset(cropRect.left + third, cropRect.top + half * 0.12f),
                            end = Offset(cropRect.left + third, cropRect.bottom - half * 0.12f),
                            strokeWidth = 1f,
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(cropRect.left + third * 2f, cropRect.top + half * 0.12f),
                            end = Offset(cropRect.left + third * 2f, cropRect.bottom - half * 0.12f),
                            strokeWidth = 1f,
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(cropRect.left + half * 0.12f, cropRect.top + third),
                            end = Offset(cropRect.right - half * 0.12f, cropRect.top + third),
                            strokeWidth = 1f,
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(cropRect.left + half * 0.12f, cropRect.top + third * 2f),
                            end = Offset(cropRect.right - half * 0.12f, cropRect.top + third * 2f),
                            strokeWidth = 1f,
                        )

                        // Crisp circular crop frame border
                        drawCircle(
                            color = Color.White,
                            radius = half,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }

            // Bottom Zoom Slider + Confirm Action
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121218))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "双指缩放或拖动滑块调整头像区域",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = Color(0xFF9CA0B0),
                )

                Slider(
                    value = scale,
                    onValueChange = { nextScale ->
                        val bmp = loadedBitmap
                        if (bmp != null) {
                            val bw = bmp.width.toFloat().coerceAtLeast(1f)
                            val bh = bmp.height.toFloat().coerceAtLeast(1f)
                            val baseScale = max(activeCropSidePx / bw, activeCropSidePx / bh)
                            val dispW = bw * baseScale * nextScale
                            val dispH = bh * baseScale * nextScale
                            val maxX = ((dispW - activeCropSidePx) / 2f).coerceAtLeast(0f)
                            val maxY = ((dispH - activeCropSidePx) / 2f).coerceAtLeast(0f)
                            scale = nextScale
                            offsetX = offsetX.coerceIn(-maxX, maxX)
                            offsetY = offsetY.coerceIn(-maxY, maxY)
                        } else {
                            scale = nextScale
                        }
                    },
                    valueRange = 1f..5f,
                    enabled = !exporting && loadedBitmap != null,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = Color(0xFF2D2E3A),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val bmp = loadedBitmap ?: return@Button
                        if (exporting) return@Button
                        exporting = true
                        val snapScale = scale
                        val snapX = offsetX
                        val snapY = offsetY
                        val snapCrop = activeCropSidePx
                        scope.launch {
                            try {
                                val dataUri = withContext(Dispatchers.IO) {
                                    cropBitmapToAvatarDataUri(
                                        source = bmp,
                                        cropSidePx = snapCrop,
                                        scale = snapScale,
                                        offsetX = snapX,
                                        offsetY = snapY,
                                    )
                                }
                                onCropped(dataUri)
                            } catch (e: Exception) {
                                onError(e.message ?: "裁切头像失败，请重试")
                                onCancel()
                            } finally {
                                exporting = false
                            }
                        }
                    },
                    enabled = !exporting && !loading && loadedBitmap != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentFill,
                        contentColor = palette.onAccentFill,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (exporting) {
                        CircularProgressIndicator(
                            color = palette.onAccentFill,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = if (exporting) "正在生成头像…" else "确定使用此头像",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }
}
