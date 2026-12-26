package com.example.offlinemp3

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.lens

val BgPureBlack = Color(0xFF000000)
val SurfaceCard = Color(0xFF141418)
val SurfaceElevated = Color(0xFF1E1E24)
val TextPrimary = Color(0xFFFFFFFF)
val TextMuted = Color(0xFF9A9AA3)
val AccentWhite = Color(0xFFFFFFFF)

val OutfitFontFamily = FontFamily(Font(R.font.outfit, FontWeight.Normal))
val AccentRose = Color(0xFFFA2D48)

fun Modifier.surfacePanel(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp)): Modifier {
    return this.clip(shape).background(SurfaceCard)
}

@Composable
fun WaveLogoMark(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = h * 0.14f, cap = StrokeCap.Round)
        listOf(0.22f, 0.50f, 0.78f).forEachIndexed { idx, yFrac ->
            val y = h * yFrac
            val path = Path().apply {
                moveTo(w * 0.08f, y + h * 0.06f)
                cubicTo(
                    w * 0.32f, y - h * (0.14f - idx * 0.02f),
                    w * 0.68f, y + h * (0.16f - idx * 0.02f),
                    w * 0.92f, y - h * 0.06f
                )
            }
            drawPath(path = path, color = tint, style = stroke)
        }
    }
}

@Composable
fun MoodCard(
    title: String,
    startColor: Color,
    endColor: Color,
    patternType: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(164.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(startColor, endColor)))
            .clickable(onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.44f)
            val lineColor = Color.White.copy(alpha = 0.65f)
            when (patternType) {
                0 -> {
                    listOf(0.14f, 0.27f, 0.40f).forEach { r ->
                        drawCircle(
                            color = lineColor,
                            radius = size.minDimension * r,
                            center = c,
                            style = Stroke(width = 3.5f)
                        )
                    }
                }
                1 -> {
                    val rOuter = size.minDimension * 0.36f
                    val rInner = size.minDimension * 0.09f
                    val path = Path().apply {
                        moveTo(c.x, c.y - rOuter)
                        quadraticTo(c.x + rInner, c.y - rInner, c.x + rOuter, c.y)
                        quadraticTo(c.x + rInner, c.y + rInner, c.x, c.y + rOuter)
                        quadraticTo(c.x - rInner, c.y + rInner, c.x - rOuter, c.y)
                        quadraticTo(c.x - rInner, c.y - rInner, c.x, c.y - rOuter)
                        close()
                    }
                    drawPath(path, color = lineColor, style = Stroke(width = 3.5f))
                }
                else -> {
                    listOf(-26f, 0f, 26f).forEach { offsetY ->
                        val y = c.y + offsetY
                        val p = Path().apply {
                            moveTo(size.width * 0.14f, y)
                            cubicTo(
                                size.width * 0.35f, y - 28f,
                                size.width * 0.65f, y + 28f,
                                size.width * 0.86f, y
                            )
                        }
                        drawPath(p, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                    }
                }
            }
        }

        WaveLogoMark(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(22.dp),
            tint = Color.White.copy(alpha = 0.9f)
        )

        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        )
    }
}

@Composable
fun TrackListRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
            ) {
                AsyncImage(
                    model = song.albumArtUri,
                    contentDescription = song.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isCurrent) AccentRose else TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = song.artist,
                    color = TextMuted,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = formatTime(song.durationMs),
                color = TextMuted,
                fontSize = 14.sp
            )
            if (onMoreClick != null) {
                IconButton(onClick = onMoreClick) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove from playlist",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }
        }
        HorizontalDivider(
            color = Color.White.copy(alpha = 0.12f),
            thickness = 0.7.dp,
            modifier = Modifier.padding(start = 94.dp)
        )
    }
}

@Composable
fun FloatingMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenFull: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .originLiquidGlass(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenFull)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.albumArtUri,
                    contentDescription = song.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artist,
                        color = Color(0xFFB8B8C2),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(Color.White.copy(alpha = 0.85f))
                )
            }
        }
    }
}

@Composable

/**
 * ORIGIN's shared Backdrop surface. The page is captured once and this
 * component only samples that capture, avoiding a second full-screen draw.
 * Android 13+ gets the tested refractive lens; Android 12 gets blur only;
 * older versions retain a legible opaque fallback.
 */
fun Modifier.originLiquidGlass(
    backdrop: LayerBackdrop,
    shape: androidx.compose.foundation.shape.CornerBasedShape
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return clip(shape)
            .background(Color(0xE817171D), shape)
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
    }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(with(this) { 5.dp.toPx() })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = with(this) { 20.dp.toPx() },
                    refractionAmount = with(this) { 14.dp.toPx() },
                    depthEffect = false,
                    chromaticAberration = false
                )
            }
        },
        highlight = null,
        shadow = null,
        onDrawSurface = { drawRect(Color.White.copy(alpha = 0.075f)) },
        backdropScale = 0.75f
    ).border(0.8.dp, Color.White.copy(alpha = 0.24f), shape)
}

fun AppBottomDock(
    activeTab: AppTab,
    backdrop: LayerBackdrop,
    onSelect: (AppTab) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .height(60.dp)
                .originLiquidGlass(backdrop, RoundedCornerShape(32.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf(AppTab.HOME, AppTab.LIBRARY, AppTab.SONGS).forEach { tab ->
                    val selected = activeTab == tab
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                        label = "tabBg"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) Color.White else TextMuted,
                        label = "tabTint"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.0f else 0.94f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "tabScale"
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .scale(scale)
                            .clip(RoundedCornerShape(26.dp))
                            .background(bgColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(tab) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (tab) {
                                AppTab.HOME -> Icons.Rounded.Home
                                AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
                                AppTab.SONGS -> Icons.Rounded.MusicNote
                                AppTab.SEARCH -> Icons.Rounded.Search
                            },
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = iconTint
                        )
                    }
                }
            }
        }

        val searchSelected = activeTab == AppTab.SEARCH
        val searchBg by animateColorAsState(
            targetValue = if (searchSelected) Color.White.copy(alpha = 0.22f) else SurfaceCard,
            label = "searchBg"
        )
        Surface(
            shape = CircleShape,
            color = searchBg,
            modifier = Modifier
                .size(60.dp)
                .border(1.dp, Color(0xFF2A2A30), CircleShape)
                .clickable { onSelect(AppTab.SEARCH) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = if (searchSelected) Color.White else TextMuted,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}


@Composable
fun ArtistCard(
    artistName: String,
    trackCount: Int,
    artworkUri: android.net.Uri?,
    startColor: Color,
    endColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(164.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(startColor, endColor)))
            .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = artistName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                startColor.copy(alpha = 0.28f),
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.82f)
                            )
                        )
                    )
            )
        }

        WaveLogoMark(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(20.dp),
            tint = Color.White.copy(alpha = 0.88f)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = artistName,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$trackCount ${if (trackCount == 1) "track" else "tracks"}",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
