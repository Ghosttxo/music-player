package com.example.offlinemp3

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur

val LocalOriginBackdrop = staticCompositionLocalOf<Backdrop> {
    error("Origin backdrop was not provided")
}

/**
 * Stage 1: captured-background blur only.
 * Refraction and other shader effects remain disabled until this path is
 * confirmed stable on a real device.
 */
@Composable
fun Modifier.originLiquidGlass(shape: CornerBasedShape): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return clip(shape)
            .background(Color(0xE817171D), shape)
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
    }

    val backdrop = LocalOriginBackdrop.current
    val blurRadius = with(LocalDensity.current) { 10.dp.toPx() * 0.5f }

    return clip(shape).drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(blurRadius)
        },
        highlight = null,
        shadow = null,
        onDrawSurface = {
            drawRect(Color(0x80171720))
        },
        backdropScale = 0.5f
    ).border(
        width = 0.8.dp,
        color = Color.White.copy(alpha = 0.18f),
        shape = shape
    )
}
