package com.bilipure.music.ui.theme

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DynamicCoverColors(
    val primary: Color,
    val secondary: Color,
    val deepBase: Color,
)

@Composable
fun rememberDynamicCoverColors(
    coverUrl: String?,
    fallbackPalette: BiliPurePalette,
): DynamicCoverColors {
    val context = LocalContext.current
    val fallback = remember(fallbackPalette.id) {
        DynamicCoverColors(
            primary = fallbackPalette.accent,
            secondary = fallbackPalette.accentSecondary,
            deepBase = fallbackPalette.ambientTop,
        )
    }
    var extracted by remember(fallbackPalette.id) { mutableStateOf(fallback) }

    LaunchedEffect(coverUrl, fallbackPalette.id) {
        if (coverUrl.isNullOrBlank()) {
            extracted = fallback
            return@LaunchedEffect
        }
        val result = extractCoverColors(context, coverUrl, fallback)
        extracted = result
    }
    return extracted
}

private suspend fun extractCoverColors(
    context: Context,
    url: String,
    fallback: DynamicCoverColors,
): DynamicCoverColors = withContext(Dispatchers.IO) {
    runCatching {
        val loader = ImageLoader(context)
        val req = ImageRequest.Builder(context)
            .data(url)
            .size(160)
            .allowHardware(false)
            .build()
        val result = loader.execute(req) as? SuccessResult ?: return@withContext fallback
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@withContext fallback
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()

        val vibrant = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
        val muted = palette.darkVibrantSwatch?.rgb
            ?: palette.darkMutedSwatch?.rgb
            ?: palette.mutedSwatch?.rgb

        val p = vibrant?.let { Color(it) } ?: fallback.primary
        val s = muted?.let { Color(it) } ?: fallback.secondary
        val deep = lerp(s, Color(0xFF07060B), 0.65f)
        DynamicCoverColors(primary = p, secondary = s, deepBase = deep)
    }.getOrDefault(fallback)
}
