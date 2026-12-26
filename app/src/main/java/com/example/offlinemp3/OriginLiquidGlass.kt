package com.example.offlinemp3

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Temporary startup-isolation material.
 * The Backdrop shader path is bypassed while verifying whether it is responsible
 * for the launch crash. The refractive implementation remains available in Git history.
 */
fun Modifier.originLiquidGlass(shape: CornerBasedShape): Modifier =
    clip(shape)
        .background(Color(0xE817171D), shape)
        .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
