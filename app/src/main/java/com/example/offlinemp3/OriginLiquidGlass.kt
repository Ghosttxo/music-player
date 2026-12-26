package com.example.offlinemp3

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lens

/**
 * ORIGIN's page-only backdrop. The navigation and mini-player surfaces sit
 * outside the recording layer so they never sample themselves.
 */
val LocalOriginBackdrop = staticCompositionLocalOf<Backdrop> {
    error("Origin backdrop was not provided")
}

/**
 * A refractive glass material powered by Kyant0/Backdrop.
 *
 * API 31+ uses a recorded page backdrop and RenderEffect blur. API 33+ adds
 * the AGSL lens with depth and chromatic dispersion. Older Android versions
 * receive a lightweight translucent material instead of an unsupported shader.
 */
@Composable
fun Modifier.originLiquidGlass(shape: CornerBasedShape): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return clip(shape)
            .background(Color(0xE817171D), shape)
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
    }

    val backdrop = LocalOriginBackdrop.current
    val density = LocalDensity.current
    // Downsample the captured page before shader work to keep the lens affordable on mid-range phones.
    val resolutionScale = 0.33f
    val blurRadius = with(density) { 8.dp.toPx() } * resolutionScale
    val lensDepth = with(density) { 24.dp.toPx() } * resolutionScale

    return clip(shape).drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.18f)
            blur(blurRadius)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensDepth,
                    refractionAmount = lensDepth * 0.78f,
                    depthEffect = true,
                    chromaticAberration = false
                )
            }
        },
        // Keep startup compatible with devices whose GPU drivers reject the optional
        // highlight/dispersion shader paths. The core refractive lens remains enabled.
        highlight = null,
        shadow = null,
        onDrawSurface = {
            drawRect(Color(0x66171720))
        },
        backdropScale = resolutionScale
    ).border(
        width = 0.75.dp,
        brush = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.30f),
                Color.White.copy(alpha = 0.045f),
                Color.White.copy(alpha = 0.17f)
            )
        ),
        shape = shape
    )
}
