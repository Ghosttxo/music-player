package com.example.offlinemp3

import android.app.ActivityManager
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NowPlayingSheet(
    song: Song,
    queue: List<Song>,
    sourceLabel: String,
    isPlaying: Boolean,
    isFavorite: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    positionMs: Long,
    durationMs: Long,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    playlists: List<UserPlaylist>,
    sleepTimerRemainingMin: Int?,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayFromQueue: (Song) -> Unit,
    onAddToPlaylist: (String, Long) -> Unit,
    onCreatePlaylistWithSong: (String, Long) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onPickLyricsFolder: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isLowRamDevice = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    }
    val artworkImageLoader = remember(context) { ImageLoader(context) }
    var artworkGradientColors by remember(song.id) {
        mutableStateOf(
            listOf(
                Color(0xFF34313E),
                Color(0xFF25232D),
                Color(0xFF17171D)
            )
        )
    }

    // Extract a tiny colour palette once per track. The UI animates the colours;
    // no full-resolution artwork is kept blurred behind the player.
    LaunchedEffect(song.id, song.albumArtUri) {
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(song.albumArtUri)
                    .size(96)
                    .allowHardware(false)
                    .build()
                val result = artworkImageLoader.execute(request)
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null
                withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                    val first = palette.darkVibrantSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: 0xFF34313E.toInt()
                    val second = palette.lightVibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: first
                    val third = palette.darkMutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                        ?: 0xFF17171D.toInt()
                    listOf(Color(first), Color(second), Color(third))
                }
            }.getOrNull()
        }
        if (extracted != null) artworkGradientColors = extracted
    }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(settings.keepScreenOnNowPlaying) {
        val prev = view.keepScreenOn
        if (settings.keepScreenOnNowPlaying) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }.coerceAtLeast(800f)
    val dismissThresholdPx = with(density) { 150.dp.toPx() }

    // Smooth single-source-of-truth Animatable for vertical drag & dismiss (zero snap/jump glitch)
    val dragOffsetY = remember { Animatable(0f) }

    var activePanel by remember { mutableStateOf(PlayerPanel.ARTWORK) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSongInfo by remember { mutableStateOf(false) }
    var showOutputSheet by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    var lyrics by remember(song.id, settings.lyricsTreeUri) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var outputDevice by remember(song.id) { mutableStateOf(MusicRepository.getConnectedAudioOutput(context)) }
    var techInfo by remember(song.id) { mutableStateOf<SongTechInfo?>(null) }

    LaunchedEffect(song.id, settings.lyricsTreeUri) {
        lyrics = withContext(Dispatchers.IO) {
            MusicRepository.loadSyncedLyrics(context, song, settings.lyricsTreeUri)
        }
    }

    LaunchedEffect(song.id) {
        techInfo = withContext(Dispatchers.IO) { MusicRepository.getSongTechInfo(context, song) }
        outputDevice = MusicRepository.getConnectedAudioOutput(context)
    }

    val currentLyricIndex = remember(lyrics, positionMs) {
        if (lyrics.isEmpty()) -1
        else if (!lyrics.first().isSynced) -1
        else lyrics.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }

    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.88f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "artScale"
    )

    val dragProgress = (dragOffsetY.value / screenHeightPx).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffsetY.value
                val scale = 1f - (dragProgress * 0.04f)
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(activePanel) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (activePanel == PlayerPanel.ARTWORK || dragOffsetY.value > 0f) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val target = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                            scope.launch { dragOffsetY.snapTo(target) }
                        }
                    },
                    onDragEnd = {
                        val velocityY = velocityTracker.calculateVelocity().y
                        if (dragOffsetY.value > dismissThresholdPx || velocityY > 1400f) {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = screenHeightPx,
                                    animationSpec = tween(durationMillis = 220)
                                )
                                onClose()
                            }
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.82f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                    }
                )
            }
    ) {
        val atmosphere = rememberInfiniteTransition(label = "albumAtmosphere")
        val glowPulse by atmosphere.animateFloat(
            initialValue = 0.96f,
            targetValue = if (isLowRamDevice) 0.96f else 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glowPulse"
        )
        val ambientColorOne by androidx.compose.animation.animateColorAsState(
            targetValue = artworkGradientColors[0],
            animationSpec = tween(1100),
            label = "ambientColorOne"
        )
        val ambientColorTwo by androidx.compose.animation.animateColorAsState(
            targetValue = artworkGradientColors[1],
            animationSpec = tween(1300),
            label = "ambientColorTwo"
        )
        val ambientColorThree by androidx.compose.animation.animateColorAsState(
            targetValue = artworkGradientColors[2],
            animationSpec = tween(1500),
            label = "ambientColorThree"
        )

        // Artwork-driven ambient gradient. Only a tiny palette is sampled from the
        // cover, then slowly drifting colour fields create the Apple-style atmosphere.
        if (settings.playerBackgroundStyle == 0 || settings.playerBackgroundStyle == 2) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                ambientColorOne.copy(alpha = 0.92f),
                                ambientColorTwo.copy(alpha = 0.78f),
                                ambientColorThree.copy(alpha = 0.96f)
                            )
                        )
                    )
            )
            if (!isLowRamDevice) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(
                            x = ((glowPulse - 1f) * 42f - 54f).dp,
                            y = (72f + (glowPulse - 1f) * 22f).dp
                        )
                        .size(350.dp)
                        .graphicsLayer {
                            val drift = (glowPulse - 1f)
                            scaleX = 1.035f + drift * 0.10f
                            scaleY = 1.035f + drift * 0.10f
                            alpha = 0.34f
                        }
                        .blur(if (settings.highBlurBackdrop) 78.dp else 62.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(ambientColorTwo.copy(alpha = 0.90f), Color.Transparent)
                            ),
                            CircleShape
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(
                            x = (58f - (glowPulse - 1f) * 38f).dp,
                            y = (-66f - (glowPulse - 1f) * 24f).dp
                        )
                        .size(330.dp)
                        .graphicsLayer {
                            val drift = (glowPulse - 1f)
                            scaleX = 1.04f - drift * 0.08f
                            scaleY = 1.04f - drift * 0.08f
                            alpha = 0.30f
                        }
                        .blur(if (settings.highBlurBackdrop) 86.dp else 68.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(ambientColorOne.copy(alpha = 0.82f), Color.Transparent)
                            ),
                            CircleShape
                        )
                )
            }
            // A restrained dark wash keeps text and controls readable over bright covers.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        } else if (settings.playerBackgroundStyle == 1 && !isLowRamDevice) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-80f + (glowPulse - 1f) * 36f).dp, y = 76.dp)
                    .size(350.dp)
                    .graphicsLayer { alpha = 0.24f }
                    .blur(88.dp)
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF7860D8), Color.Transparent)),
                        CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 70.dp, y = (-70f - (glowPulse - 1f) * 30f).dp)
                    .size(320.dp)
                    .graphicsLayer { alpha = 0.20f }
                    .blur(92.dp)
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF4D8C9C), Color.Transparent)),
                        CircleShape
                    )
            )
        }

        if (settings.playerBackgroundStyle == 1 || settings.playerBackgroundStyle == 3) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    when (settings.playerBackgroundStyle) {
                        1 -> Brush.linearGradient(listOf(Color(0x99101A35), Color(0xB325103B), Color(0xE8071F2A)))
                        else -> Brush.verticalGradient(listOf(Color(0xFF11131B), Color(0xFF08090E), Color.Black))
                    }
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Grab Handle + Source label
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        scope.launch {
                            dragOffsetY.animateTo(screenHeightPx, tween(220))
                            onClose()
                        }
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.45f))
                )
            }
            Text(
                text = "Playing from $sourceLabel",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            // Middle Morphing Area: Artwork / Synced Lyrics / Queue
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = activePanel,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            slideInVertically { it / 12 }) togetherWith
                            (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                slideOutVertically { -it / 12 })
                    },
                    label = "playerPanelMorph"
                ) { panel ->
                    when (panel) {
                        PlayerPanel.ARTWORK -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AnimatedContent(
                                    targetState = song.albumArtUri,
                                    transitionSpec = {
                                        (fadeIn(tween(220)) + slideInHorizontally { it / 5 } + scaleIn(initialScale = 0.98f, animationSpec = tween(220))) togetherWith
                                            (fadeOut(tween(160)) + slideOutHorizontally { -it / 6 })
                                    },
                                    label = "songArtworkTransition"
                                ) { artworkUri ->
                                    AsyncImage(
                                        model = artworkUri,
                                        contentDescription = song.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth(0.88f)
                                            .aspectRatio(1f)
                                            .heightIn(max = 300.dp)
                                            .scale(artScale)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(SurfaceElevated)
                                    )
                                }
                                Spacer(modifier = Modifier.height(26.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AnimatedContent(
                                        targetState = song,
                                        transitionSpec = {
                                            (fadeIn(tween(190)) + slideInHorizontally { it / 5 }) togetherWith
                                                (fadeOut(tween(140)) + slideOutHorizontally { -it / 6 })
                                        },
                                        label = "songMetadataTransition",
                                        modifier = Modifier.weight(1f)
                                    ) { displayedSong ->
                                        Column {
                                            Text(
                                                text = displayedSong.title,
                                                color = Color.White,
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = displayedSong.artist,
                                                color = Color.White.copy(alpha = 0.78f),
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(onClick = onToggleFavorite) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                            contentDescription = "Favorite",
                                            tint = if (isFavorite) Color.White else Color.White.copy(alpha = 0.75f),
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    IconButton(onClick = { showMoreMenu = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreHoriz,
                                            contentDescription = "More",
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                if (settings.showLyricsPreview) {
                                    val previewLine = when {
                                        currentLyricIndex in lyrics.indices -> lyrics[currentLyricIndex].text
                                        lyrics.isNotEmpty() -> lyrics.first().text
                                        else -> "Tap to open lyrics or grant folder access"
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { activePanel = PlayerPanel.LYRICS }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = previewLine,
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        PlayerPanel.LYRICS -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                CompactPlayerHeader(
                                    song = song,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = onToggleFavorite,
                                    onMore = { showMoreMenu = true },
                                    onBackToArtwork = { activePanel = PlayerPanel.ARTWORK }
                                )
                                Spacer(modifier = Modifier.height(18.dp))

                                if (lyrics.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Lyrics,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.45f),
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                "No lyrics detected yet",
                                                color = Color.White.copy(alpha = 0.9f),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                "Android blocks reading .lrc files in other folders until you grant access to your Music folder.",
                                                color = Color.White.copy(alpha = 0.6f),
                                                fontSize = 13.sp
                                            )
                                            Spacer(modifier = Modifier.height(18.dp))
                                            Button(
                                                onClick = onPickLyricsFolder,
                                                shape = RoundedCornerShape(22.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                                            ) {
                                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Select Lyrics Folder", color = Color.Black, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                } else {
                                    val listState = rememberLazyListState()
                                    LaunchedEffect(currentLyricIndex) {
                                        if (currentLyricIndex >= 0) {
                                            listState.animateScrollToItem(
                                                (currentLyricIndex - 1).coerceAtLeast(0)
                                            )
                                        }
                                    }
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 28.dp),
                                        verticalArrangement = Arrangement.spacedBy(18.dp)
                                    ) {
                                        itemsIndexed(lyrics) { idx, line ->
                                            val isCurrent = !line.isSynced || idx == currentLyricIndex
                                            val alpha by animateFloatAsState(
                                                targetValue = if (isCurrent) 1f else 0.42f,
                                                label = "lyricAlpha"
                                            )
                                            val scale by animateFloatAsState(
                                                targetValue = if (line.isSynced && idx == currentLyricIndex) 1.02f else 0.98f,
                                                label = "lyricScale"
                                            )
                                            Text(
                                                text = line.text,
                                                color = Color.White,
                                                fontSize = if (line.isSynced && idx == currentLyricIndex) 27.sp else 23.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 34.sp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .scale(scale)
                                                    .alpha(alpha)
                                                    .clickable(enabled = line.isSynced) { onSeek(line.timestampMs) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PlayerPanel.QUEUE -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                CompactPlayerHeader(
                                    song = song,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = onToggleFavorite,
                                    onMore = { showMoreMenu = true },
                                    onBackToArtwork = { activePanel = PlayerPanel.ARTWORK }
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    QueueTogglePill(
                                        icon = Icons.Rounded.Shuffle,
                                        active = shuffleEnabled,
                                        onClick = onToggleShuffle,
                                        modifier = Modifier.weight(1f)
                                    )
                                    QueueTogglePill(
                                        icon = if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        active = repeatMode != 0,
                                        onClick = onCycleRepeat,
                                        modifier = Modifier.weight(1f)
                                    )
                                    QueueTogglePill(
                                        icon = Icons.Rounded.Bedtime,
                                        active = sleepTimerRemainingMin != null,
                                        onClick = { showSleepDialog = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Continue Playing",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Offline queue • ${queue.size} tracks",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    itemsIndexed(queue) { _, item ->
                                        TrackListRow(
                                            song = item,
                                            isCurrent = item.id == song.id,
                                            isPlaying = isPlaying && item.id == song.id,
                                            onClick = { onPlayFromQueue(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OriginLevelBar(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                onValueChange = { onSeek(it.toLong()) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-6).dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTime(positionMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
                Text(formatTime(durationMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(62.dp)) {
                    Icon(
                        Icons.Rounded.FastRewind,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(78.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(62.dp)) {
                    Icon(
                        Icons.Rounded.FastForward,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeIconButton(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    active = activePanel == PlayerPanel.LYRICS,
                    onClick = {
                        activePanel = if (activePanel == PlayerPanel.LYRICS) PlayerPanel.ARTWORK else PlayerPanel.LYRICS
                    }
                )
                ModeIconButton(
                    icon = if (outputDevice.isBluetooth) Icons.Rounded.Headphones else Icons.Rounded.Speaker,
                    active = false,
                    onClick = {
                        outputDevice = MusicRepository.getConnectedAudioOutput(context)
                        showOutputSheet = true
                    }
                )
                ModeIconButton(
                    icon = Icons.Rounded.QueueMusic,
                    active = activePanel == PlayerPanel.QUEUE,
                    onClick = {
                        activePanel = if (activePanel == PlayerPanel.QUEUE) PlayerPanel.ARTWORK else PlayerPanel.QUEUE
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = outputDevice.name,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showMoreMenu) {
        AlertDialog(
            onDismissRequest = { showMoreMenu = false },
            containerColor = Color(0xF21D1D22),
            title = {
                Column {
                    Text(song.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MenuActionRow(
                        if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        if (isFavorite) "Remove from Favorites" else "Add to Favorites"
                    ) {
                        onToggleFavorite()
                        showMoreMenu = false
                    }
                    MenuActionRow(Icons.Rounded.PlaylistAdd, "Add to Playlist") {
                        showMoreMenu = false
                        showPlaylistDialog = true
                    }
                    MenuActionRow(Icons.Rounded.Info, "Song Info") {
                        showMoreMenu = false
                        showSongInfo = true
                    }
                    MenuActionRow(Icons.Rounded.Bedtime, "Sleep Timer") {
                        showMoreMenu = false
                        showSleepDialog = true
                    }
                    MenuActionRow(Icons.Rounded.Lyrics, "View Synced Lyrics") {
                        showMoreMenu = false
                        activePanel = PlayerPanel.LYRICS
                    }
                    MenuActionRow(Icons.Rounded.FolderOpen, "Link Lyrics Folder") {
                        showMoreMenu = false
                        onPickLyricsFolder()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoreMenu = false }) {
                    Text("Done", color = Color.White)
                }
            }
        )
    }

    if (showSongInfo) {
        AlertDialog(
            onDismissRequest = { showSongInfo = false },
            containerColor = Color(0xF5141418),
            title = {
                Column {
                    Text("Song Info", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${song.title} • ${song.artist}", color = TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow("Album", song.album)
                    InfoRow("Folder", song.folderName)
                    InfoRow("Duration", formatTime(song.durationMs))
                    techInfo?.let { info ->
                        if (info.bitrateKbps > 0) InfoRow("Bitrate", "${info.bitrateKbps} kbps")
                        if (info.sampleRateHz > 0) InfoRow("Sample rate", "${info.sampleRateHz / 1000.0} kHz")
                        InfoRow("Format", info.mimeType.substringAfter("/").uppercase())
                        InfoRow("File size", "%.2f MB".format(info.fileSizeMb))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSongInfo = false }) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showOutputSheet) {
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        var curVol by remember { mutableStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }

        AlertDialog(
            onDismissRequest = { showOutputSheet = false },
            containerColor = Color(0xF518181E),
            title = { Text("Audio output", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (outputDevice.isBluetooth) Icons.Rounded.Headphones else Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(outputDevice.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Playing here", color = TextMuted, fontSize = 12.sp)
                        }
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        OriginLevelBar(
                            value = curVol,
                            valueRange = 0f..maxVol.toFloat(),
                            onValueChange = {
                                curVol = it
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    techInfo?.let { info ->
                        val khz = if (info.sampleRateHz > 0) "${info.sampleRateHz / 1000} kHz" else "Local"
                        Text(
                            "Audio Pipeline • ${if (info.bitrateKbps > 0) "${info.bitrateKbps} kbps" else "MP3"} • $khz",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutputSheet = false }) {
                    Text("Done", color = Color.White)
                }
            }
        )
    }

    if (showPlaylistDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            containerColor = Color(0xF518181E),
            title = { Text("Add to Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (newName.isNotBlank()) {
                        Button(
                            onClick = {
                                onCreatePlaylistWithSong(newName, song.id)
                                showPlaylistDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentRose),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Add", color = Color.White)
                        }
                    }
                    playlists.forEach { pl ->
                        MenuActionRow(Icons.Rounded.QueueMusic, "${pl.name} (${pl.songIds.size})") {
                            onAddToPlaylist(pl.id, song.id)
                            showPlaylistDialog = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = Color(0xF518181E),
            title = { Text("Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(10, 20, 30, 45, 60).forEach { mins ->
                        MenuActionRow(Icons.Rounded.Timer, "$mins minutes") {
                            onSetSleepTimer(mins)
                            showSleepDialog = false
                        }
                    }
                    if (sleepTimerRemainingMin != null) {
                        MenuActionRow(Icons.Rounded.Close, "Turn off timer ($sleepTimerRemainingMin min left)") {
                            onSetSleepTimer(null)
                            showSleepDialog = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text("Done", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun CompactPlayerHeader(
    song: Song,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onMore: () -> Unit,
    onBackToArtwork: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onBackToArtwork),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = song.albumArtUri,
            contentDescription = song.album,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceElevated)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "Favorite",
                tint = Color.White
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White)
        }
    }
}

@Composable
private fun QueueTogglePill(
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) Color.Black else Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ModeIconButton(icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) Color.White else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(23.dp)
        )
    }
}

@Composable
private fun MenuActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextMuted, fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun OriginLevelBar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val progress = ((value - valueRange.start) / range).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 220),
        label = "originLevelBarProgress"
    )
    Canvas(
        modifier = modifier
            .height(28.dp)
            .pointerInput(valueRange) {
                detectTapGestures { point ->
                    onValueChange(valueRange.start + (point.x / size.width.coerceAtLeast(1) * range).coerceIn(0f, range))
                }
            }
            .pointerInput(valueRange) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onValueChange(valueRange.start + (change.position.x / size.width.coerceAtLeast(1) * range).coerceIn(0f, range))
                }
            }
    ) {
        val trackHeight = 8.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        val radius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = androidx.compose.ui.geometry.Offset(0f, top),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = radius
        )
        drawRoundRect(
            color = Color.White,
            topLeft = androidx.compose.ui.geometry.Offset(0f, top),
            size = androidx.compose.ui.geometry.Size(size.width * smoothProgress, trackHeight),
            cornerRadius = radius
        )
    }
}
