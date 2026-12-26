package com.example.offlinemp3

import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.lens

/**
 * Isolated rendering sandbox. This Activity is exposed as a second launcher
 * entry so Backdrop can be tested without touching MainActivity or app startup.
 * Stage 2 tests guarded lens refraction after the card has been measured.
 */
class GlassLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 10, 18)
        window.navigationBarColor = android.graphics.Color.rgb(8, 10, 18)
        setContent {
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                GlassLabScreen()
            }
        }
    }
}

@Composable
private fun GlassLabScreen() {
    val backdrop = rememberLayerBackdrop()
    val cardShape = RoundedCornerShape(30.dp)
    // Diagnostic pass: keep blur deliberately weak so refraction cannot be hidden.
    val blurRadius = with(LocalDensity.current) { 5.dp.toPx() }
    var cardMeasured by remember { mutableStateOf(false) }
    val lensFailureLogged = remember { AtomicBoolean(false) }
    // Slow, reversible movement makes distortion visible without adding
    // expensive particle effects or changing the glass shader itself.
    val lightMotion = rememberInfiniteTransition(label = "glass-lab-light-motion")
    val blueDrift by lightMotion.animateFloat(
        initialValue = 0f,
        targetValue = 170f,
        animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Reverse),
        label = "blue-light-drift"
    )
    val violetDrift by lightMotion.animateFloat(
        initialValue = 0f,
        targetValue = -190f,
        animationSpec = infiniteRepeatable(tween(11000), RepeatMode.Reverse),
        label = "violet-light-drift"
    )
    val greenDrift by lightMotion.animateFloat(
        initialValue = 0f,
        targetValue = 145f,
        animationSpec = infiniteRepeatable(tween(10000), RepeatMode.Reverse),
        label = "green-light-drift"
    )
    val gridDrift by lightMotion.animateFloat(
        initialValue = -24f,
        targetValue = 24f,
        animationSpec = infiniteRepeatable(tween(5000), RepeatMode.Reverse),
        label = "grid-drift"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080A12))
    ) {
        // Only this decorative background is recorded. The glass card is a
        // sibling, so it cannot capture itself or the rest of the application.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF17264A),
                                Color(0xFF352052),
                                Color(0xFF102E36),
                                Color(0xFF080A12)
                            )
                        )
                    )
            )
            // High-contrast moving grid: unlike soft colour blobs, straight
            // edges make lens displacement directly visible.
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = gridDrift.dp.toPx() }
            ) {
                val step = 34.dp.toPx()
                val stroke = 2.dp.toPx()
                var x = 0f
                while (x <= size.width + step) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.72f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = stroke
                    )
                    x += step
                }
                var y = 0f
                while (y <= size.height + step) {
                    drawLine(
                        color = Color(0xFF63E7FF).copy(alpha = 0.62f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = stroke
                    )
                    y += step
                }
            }

            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-48).dp + blueDrift.dp, y = 95.dp + (blueDrift * 0.22f).dp)
                    .size(230.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF58C8FF), Color(0x0058C8FF))
                        ),
                        CircleShape
                    )
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 78.dp + violetDrift.dp, y = (-30).dp + (violetDrift * 0.18f).dp)
                    .size(270.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFFB66BFF), Color(0x00B66BFF))
                        ),
                        CircleShape
                    )
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 20.dp + greenDrift.dp, y = 65.dp - (greenDrift * 0.25f).dp)
                    .size(240.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF48D9B0), Color(0x0048D9B0))
                        ),
                        CircleShape
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 28.dp, top = 76.dp)
            ) {
                Text(
                    "ORIGIN / LAB",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Light in layers.",
                    color = Color.White,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "A safe space to test real glass.",
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 46.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(
                    Color(0xFF4F8BCE),
                    Color(0xFFB36DCE),
                    Color(0xFF4DAF9B)
                ).forEach { color ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(76.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.28f))
                                )
                            )
                    )
                }
            }
        }

        val glassModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { cardShape },
                effects = {
                    blur(blurRadius)
                    if (cardMeasured && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching {
                            lens(
                                refractionHeight = with(this) { 20.dp.toPx() },
                                refractionAmount = with(this) { 14.dp.toPx() },
                                depthEffect = false,
                                chromaticAberration = false
                            )
                        }.onFailure { error ->
                            if (lensFailureLogged.compareAndSet(false, true)) {
                                Log.e("OriginGlassLab", "Lens initialization failed; retaining blur-only fallback", error)
                            }
                        }
                    }
                },
                highlight = null,
                shadow = null,
                onDrawSurface = { drawRect(Color.White.copy(alpha = 0.075f)) },
                backdropScale = 1f
            )
        } else {
            Modifier
                .clip(cardShape)
                .background(Color(0xE817171D), cardShape)
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .onSizeChanged { measured -> cardMeasured = measured.width > 0 && measured.height > 0 }
                .then(glassModifier)
                .border(1.dp, Color.White.copy(alpha = 0.38f), cardShape)
                .padding(24.dp)
        ) {
            Text(
                "STAGE 03",
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Balanced liquid glass",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "A softer lens profile with restrained blur and a clearer surface. Watch the moving grid near the rounded edges to judge the balance between clarity and distortion.",
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
            Spacer(Modifier.height(20.dp))
            Text(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "STAGE 03 • BALANCED REFRACTION"
                } else {
                    "STATIC FALLBACK • ANDROID 8–11"
                },
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
        }
    }
}
