package com.example.offlinemp3

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = BgPureBlack,
                    surface = SurfaceCard,
                    primary = AccentWhite,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                OfflineMusicApp()
            }
        }
    }
}

@Composable
fun OfflineMusicApp() {
    val context = LocalContext.current
    val store = remember { LocalStatsStore(context) }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(permission)
    }

    var settings by remember { mutableStateOf(store.getSettings()) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var favorites by remember { mutableStateOf(store.getFavorites()) }
    var recentSearches by remember { mutableStateOf(store.getRecentSearches()) }
    var recentlyPlayedIds by remember { mutableStateOf(store.getRecentlyPlayedIds()) }
    var playlists by remember { mutableStateOf(store.getPlaylists()) }
    var totalPlays by remember { mutableStateOf(store.getTotalPlays()) }
    var totalMinutesListened by remember { mutableStateOf(store.getTotalListenedMinutes()) }

    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var librarySection by remember { mutableStateOf(LibrarySection.ROOT) }
    var libraryFilterTitle by remember { mutableStateOf<String?>(null) }
    var libraryFilterSongs by remember { mutableStateOf<List<Song>?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var currentSong by remember { mutableStateOf<Song?>(null) }
    var activeQueue by remember { mutableStateOf<List<Song>>(emptyList()) }
    var queueSourceLabel by remember { mutableStateOf("Library") }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(0) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(1L) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    // Back gesture handling priority: Now Playing -> Settings -> Library sub-view
    BackHandler(enabled = showNowPlaying || showSettings || libraryFilterSongs != null || librarySection != LibrarySection.ROOT) {
        when {
            showNowPlaying -> showNowPlaying = false
            showSettings -> showSettings = false
            libraryFilterSongs != null -> {
                libraryFilterSongs = null
                libraryFilterTitle = null
            }
            librarySection != LibrarySection.ROOT -> librarySection = LibrarySection.ROOT
        }
    }

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val controller = future.get()
            mediaController = controller
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val mediaId = mediaItem?.mediaId?.toLongOrNull()
                    if (mediaId != null) {
                        songs.find { it.id == mediaId }?.let {
                            currentSong = it
                            durationMs = it.durationMs.coerceAtLeast(1L)
                            store.recordPlay(it.id)
                            recentlyPlayedIds = store.getRecentlyPlayedIds()
                            totalPlays = store.getTotalPlays()
                        }
                    }
                }
            })
        }, MoreExecutors.directExecutor())

        onDispose { mediaController?.release() }
    }

    fun reloadSongs() {
        if (hasPermission) {
            songs = MusicRepository.loadLocalSongs(context, settings.minDurationSeconds)
        }
    }

    LaunchedEffect(hasPermission, settings.minDurationSeconds) {
        reloadSongs()
    }

    LaunchedEffect(isPlaying, mediaController) {
        var tick = 0
        while (isPlaying) {
            mediaController?.let {
                positionMs = it.currentPosition.coerceAtLeast(0L)
                durationMs = it.duration.coerceAtLeast(1L)
            }
            delay(400)
            tick++
            if (tick % 12 == 0) { // ~5 sec
                store.addListenedMs(4800L)
                totalMinutesListened = store.getTotalListenedMinutes()
            }
        }
    }

    LaunchedEffect(sleepTimerMinutes) {
        val mins = sleepTimerMinutes ?: return@LaunchedEffect
        if (mins <= 0) {
            mediaController?.pause()
            sleepTimerMinutes = null
        } else {
            delay(60_000L)
            sleepTimerMinutes = (sleepTimerMinutes ?: 1) - 1
        }
    }

    fun playSong(song: Song, queue: List<Song> = songs, source: String = "Recents") {
        val q = if (queue.isNotEmpty()) queue else listOf(song)
        activeQueue = q
        queueSourceLabel = source
        currentSong = song
        durationMs = song.durationMs.coerceAtLeast(1L)
        positionMs = 0L

        val startIndex = q.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val mediaItems = q.map { s ->
            MediaItem.Builder()
                .setMediaId(s.id.toString())
                .setUri(s.contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(s.title)
                        .setArtist(s.artist)
                        .setAlbumTitle(s.album)
                        .setArtworkUri(s.albumArtUri)
                        .build()
                )
                .build()
        }

        mediaController?.apply {
            setMediaItems(mediaItems, startIndex, 0L)
            shuffleModeEnabled = shuffleEnabled
            this.repeatMode = when (repeatMode) {
                1 -> Player.REPEAT_MODE_ONE
                2 -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
            prepare()
            play()
        }
        isPlaying = true
        store.recordPlay(song.id)
        recentlyPlayedIds = store.getRecentlyPlayedIds()
        totalPlays = store.getTotalPlays()
    }

    fun togglePlayPause() {
        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun skipNext() {
        mediaController?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }
    }

    fun skipPrevious() {
        mediaController?.let {
            if (it.currentPosition > 3000L) it.seekTo(0L)
            else if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem()
            else it.seekTo(0L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPureBlack)
    ) {
        // Main Tab Content with smooth crossfade
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tabTransition"
        ) { tab ->
            when {
                !hasPermission -> PermissionPrompt { launcher.launch(permission) }
                tab == AppTab.HOME -> HomeScreen(
                    songs = songs,
                    recentlyPlayedIds = recentlyPlayedIds,
                    favorites = favorites,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onPlay = { s, q, src -> playSong(s, q, src) },
                    onOpenSettings = { showSettings = true },
                    onOpenLibraryFavorites = {
                        activeTab = AppTab.LIBRARY
                        librarySection = LibrarySection.FAVORITES
                    }
                )
                tab == AppTab.LIBRARY -> LibraryScreen(
                    songs = songs,
                    favorites = favorites,
                    playlists = playlists,
                    totalPlays = totalPlays,
                    totalMinutesListened = totalMinutesListened,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    section = librarySection,
                    filterTitle = libraryFilterTitle,
                    filterSongs = libraryFilterSongs,
                    onChangeSection = {
                        librarySection = it
                        libraryFilterSongs = null
                        libraryFilterTitle = null
                    },
                    onOpenFilteredSongs = { title, list ->
                        libraryFilterTitle = title
                        libraryFilterSongs = list
                    },
                    onClearFilter = {
                        libraryFilterTitle = null
                        libraryFilterSongs = null
                    },
                    onCreatePlaylist = { name ->
                        playlists = store.createPlaylist(name)
                    },
                    onPlay = { s, q, src -> playSong(s, q, src) },
                    onOpenSettings = { showSettings = true }
                )
                tab == AppTab.SEARCH -> SearchScreen(
                    songs = songs,
                    query = searchQuery,
                    recentSearches = recentSearches,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onQueryChange = { searchQuery = it },
                    onPlay = { s ->
                        if (searchQuery.isNotBlank()) {
                            recentSearches = (listOf(searchQuery.trim()) + recentSearches).distinct().take(10)
                            store.saveRecentSearches(recentSearches)
                        }
                        playSong(s, songs, "Search")
                    },
                    onSelectRecent = { searchQuery = it },
                    onRemoveRecent = { term ->
                        recentSearches = recentSearches.filterNot { it == term }
                        store.saveRecentSearches(recentSearches)
                    },
                    onClearRecents = {
                        recentSearches = emptyList()
                        store.saveRecentSearches(emptyList())
                    },
                    onOpenSettings = { showSettings = true }
                )
            }
        }

        // Stacked Mini-Player + Liquid Glass Bottom Dock
        if (!showSettings) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = currentSong != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    currentSong?.let { song ->
                        FloatingMiniPlayer(
                            song = song,
                            isPlaying = isPlaying,
                            progress = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f,
                            onTogglePlay = ::togglePlayPause,
                            onSkipNext = ::skipNext,
                            onOpenFull = { showNowPlaying = true }
                        )
                    }
                }

                LiquidGlassBottomDock(
                    activeTab = activeTab,
                    onSelect = {
                        activeTab = it
                        if (it == AppTab.LIBRARY) {
                            libraryFilterSongs = null
                            libraryFilterTitle = null
                        }
                    }
                )
            }
        }

        // Settings Screen Overlay (matches video 01:12-01:16)
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
        ) {
            SettingsScreen(
                settings = settings,
                songCount = songs.size,
                onUpdateSettings = {
                    settings = it
                    store.saveSettings(it)
                },
                onRescan = { reloadSongs() },
                onBack = { showSettings = false }
            )
        }

        // Full-Screen Now Playing Sheet (Artwork / Synced Lyrics / Queue)
        AnimatedVisibility(
            visible = showNowPlaying && currentSong != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) + fadeOut()
        ) {
            currentSong?.let { song ->
                NowPlayingSheet(
                    song = song,
                    queue = activeQueue,
                    sourceLabel = queueSourceLabel,
                    isPlaying = isPlaying,
                    isFavorite = favorites.contains(song.id),
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    settings = settings,
                    playlists = playlists,
                    sleepTimerRemainingMin = sleepTimerMinutes,
                    onSeek = { target ->
                        positionMs = target
                        mediaController?.seekTo(target)
                    },
                    onTogglePlay = ::togglePlayPause,
                    onSkipNext = ::skipNext,
                    onSkipPrevious = ::skipPrevious,
                    onToggleFavorite = { favorites = store.toggleFavorite(song.id) },
                    onToggleShuffle = {
                        shuffleEnabled = !shuffleEnabled
                        mediaController?.shuffleModeEnabled = shuffleEnabled
                    },
                    onCycleRepeat = {
                        repeatMode = (repeatMode + 1) % 3
                        mediaController?.repeatMode = when (repeatMode) {
                            1 -> Player.REPEAT_MODE_ONE
                            2 -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                    onPlayFromQueue = { item -> playSong(item, activeQueue, queueSourceLabel) },
                    onAddToPlaylist = { plId, sId -> playlists = store.addSongToPlaylist(plId, sId) },
                    onCreatePlaylistWithSong = { name, sId -> playlists = store.createPlaylist(name, sId) },
                    onSetSleepTimer = { sleepTimerMinutes = it },
                    onClose = { showNowPlaying = false }
                )
            }
        }
    }
}

@Composable
fun PermissionPrompt(onGrant: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WaveLogoMark(modifier = Modifier.size(64.dp), tint = Color.White)
        Spacer(modifier = Modifier.height(22.dp))
        Text("Allow access to local music", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(8.dp))
        Text("100% offline. Only reads audio files stored on your phone.", color = TextMuted, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onGrant,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White)
        ) {
            Text("Allow Audio Access", color = Color.Black, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun HomeScreen(
    songs: List<Song>,
    recentlyPlayedIds: List<Long>,
    favorites: Set<Long>,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlay: (Song, List<Song>, String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibraryFavorites: () -> Unit
) {
    val chips = listOf("All", "Recent", "Favorites", "Short", "Long")
    var selectedChip by remember { mutableStateOf("All") }

    val filteredSongs = remember(songs, selectedChip, recentlyPlayedIds, favorites) {
        when (selectedChip) {
            "Recent" -> recentlyPlayedIds.mapNotNull { id -> songs.find { it.id == id } }.ifEmpty { songs }
            "Favorites" -> songs.filter { favorites.contains(it.id) }
            "Short" -> songs.filter { it.durationMs <= 180_000L }
            "Long" -> songs.filter { it.durationMs > 240_000L }
            else -> songs
        }
    }

    val topPicks = remember(filteredSongs) { filteredSongs.take(6) }
    val recents = remember(recentlyPlayedIds, songs) {
        val list = recentlyPlayedIds.mapNotNull { id -> songs.find { it.id == id } }
        if (list.size >= 4) list.take(6) else songs.take(6)
    }
    val albums = remember(songs) {
        songs.groupBy { it.album }.values.map { it.first() }.take(10)
    }

    val bottomPad = if (currentSong != null) 160.dp else 96.dp

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPad)
    ) {
        // Header with Wave Logo + Profile/Settings pill (matches video 00:00)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaveLogoMark(modifier = Modifier.size(34.dp), tint = Color.White)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1D1D24))
                            .border(1.dp, GlassStroke, RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("OFFLINE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = 1.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .border(1.dp, GlassStroke, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Mood / Filter Chips row (matches video 00:00)
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(chips) { chip ->
                    val selected = chip == selectedChip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (selected) Color.White else SurfaceCard)
                            .border(1.dp, if (selected) Color.White else GlassStroke, RoundedCornerShape(22.dp))
                            .clickable { selectedChip = chip }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) {
                        Text(
                            chip,
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // Large Top Picks for You Carousel (matches video 00:00-00:02)
        if (topPicks.isNotEmpty()) {
            item {
                Text(
                    "Top Picks for You",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(topPicks) { song ->
                        Box(
                            modifier = Modifier
                                .width(268.dp)
                                .height(312.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, GlassStroke, RoundedCornerShape(24.dp))
                                .clickable { onPlay(song, filteredSongs, "Top Picks") }
                        ) {
                            AsyncImage(
                                model = song.albumArtUri,
                                contentDescription = song.album,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Transparent, Color(0xD9000000))
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(18.dp)
                            ) {
                                Text(
                                    song.artist.uppercase(),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    song.title,
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    song.album,
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(26.dp))
            }
        }

        // Recents List (matches video 00:00-00:04)
        if (recents.isNotEmpty()) {
            item {
                Text(
                    "Recents",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            items(recents) { song ->
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TrackListRow(
                        song = song,
                        isCurrent = currentSong?.id == song.id,
                        isPlaying = isPlaying && currentSong?.id == song.id,
                        onClick = { onPlay(song, recents, "Recents") }
                    )
                }
            }
        }

        // Find Your Mood Geometric Cards (matches video 00:04-00:08)
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                "Find Your Mood",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    MoodCard("Focus", Color(0xFFFF7A00), Color(0xFFFFA000), 0) {
                        val subset = songs.shuffled()
                        if (subset.isNotEmpty()) onPlay(subset.first(), subset, "Focus")
                    }
                }
                item {
                    MoodCard("Feel Good", Color(0xFFFFB800), Color(0xFFF5A300), 1) {
                        val subset = songs.filter { favorites.contains(it.id) }.ifEmpty { songs.shuffled() }
                        if (subset.isNotEmpty()) onPlay(subset.first(), subset, "Feel Good")
                    }
                }
                item {
                    MoodCard("Chill", Color(0xFFD92B6B), Color(0xFF8C194F), 2) {
                        val subset = songs.filter { it.durationMs > 200_000L }.ifEmpty { songs }
                        if (subset.isNotEmpty()) onPlay(subset.first(), subset, "Chill")
                    }
                }
            }
            Spacer(modifier = Modifier.height(26.dp))
        }

        // Albums & Singles Shelf (matches video 00:06-00:08)
        if (albums.isNotEmpty()) {
            item {
                Text(
                    "Albums & singles",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(albums) { sample ->
                        val albumTracks = songs.filter { it.album == sample.album }
                        Column(
                            modifier = Modifier
                                .width(156.dp)
                                .clickable { onPlay(sample, albumTracks, sample.album) }
                        ) {
                            AsyncImage(
                                model = sample.albumArtUri,
                                contentDescription = sample.album,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(156.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceElevated)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                sample.album,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${albumTracks.size} tracks • ${sample.artist}",
                                color = TextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(26.dp))
            }
        }

        // Listen Again
        if (songs.size > 6) {
            item {
                Text(
                    "Listen again",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            items(songs.drop(6).take(12)) { song ->
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TrackListRow(
                        song = song,
                        isCurrent = currentSong?.id == song.id,
                        isPlaying = isPlaying && currentSong?.id == song.id,
                        onClick = { onPlay(song, songs, "Listen again") }
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    songs: List<Song>,
    favorites: Set<Long>,
    playlists: List<UserPlaylist>,
    totalPlays: Int,
    totalMinutesListened: Long,
    currentSong: Song?,
    isPlaying: Boolean,
    section: LibrarySection,
    filterTitle: String?,
    filterSongs: List<Song>?,
    onChangeSection: (LibrarySection) -> Unit,
    onOpenFilteredSongs: (String, List<Song>) -> Unit,
    onClearFilter: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onPlay: (Song, List<Song>, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val bottomPad = if (currentSong != null) 160.dp else 96.dp
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val albumsMap = remember(songs) { songs.groupBy { it.album } }
    val artistsMap = remember(songs) { songs.groupBy { it.artist } }
    val foldersMap = remember(songs) { songs.groupBy { it.folderName } }
    val favoriteSongs = remember(songs, favorites) { songs.filter { favorites.contains(it.id) } }
    val libraryTotalMin = remember(songs) { songs.sumOf { it.durationMs } / 60_000L }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPad)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (section != LibrarySection.ROOT || filterSongs != null) {
                        IconButton(
                            onClick = {
                                if (filterSongs != null) onClearFilter()
                                else onChangeSection(LibrarySection.ROOT)
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = filterTitle ?: section.title,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .border(1.dp, GlassStroke, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (filterSongs != null) {
            items(filterSongs) { song ->
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TrackListRow(
                        song = song,
                        isCurrent = currentSong?.id == song.id,
                        isPlaying = isPlaying && currentSong?.id == song.id,
                        onClick = { onPlay(song, filterSongs, filterTitle ?: "Library") }
                    )
                }
            }
        } else {
            when (section) {
                LibrarySection.ROOT -> {
                    // Swipeable Listening Experience Stats Cards (matches video 00:56-01:02)
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .width(292.dp)
                                        .height(168.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF1F3647), Color(0xFF121820), Color(0xFF0E1014))
                                            )
                                        )
                                        .border(1.dp, GlassStroke, RoundedCornerShape(24.dp))
                                        .padding(20.dp)
                                ) {
                                    WaveLogoMark(
                                        modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                                        tint = Color.White.copy(alpha = 0.85f)
                                    )
                                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "YOUR LISTENING EXPERIENCE",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 1.sp
                                        )
                                        Column {
                                            Text(
                                                "${if (totalMinutesListened > 0) totalMinutesListened else libraryTotalMin}",
                                                color = Color.White,
                                                fontSize = 40.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                if (totalMinutesListened > 0) "MINUTES LISTENED" else "MINUTES OF LOCAL MUSIC",
                                                color = Color.White.copy(alpha = 0.65f),
                                                fontSize = 11.sp,
                                                letterSpacing = 0.6.sp
                                            )
                                        }
                                        Text(
                                            "$totalPlays plays • ${songs.size} offline songs",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            item {
                                val topAlbum = albumsMap.entries.maxByOrNull { it.value.size }
                                Box(
                                    modifier = Modifier
                                        .width(240.dp)
                                        .height(168.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF33213D), Color(0xFF17131C), Color(0xFF0E0E12))
                                            )
                                        )
                                        .border(1.dp, GlassStroke, RoundedCornerShape(24.dp))
                                        .padding(20.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "TOP COLLECTION",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 1.sp
                                        )
                                        Column {
                                            Text(
                                                topAlbum?.key ?: "No albums",
                                                color = Color.White,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${topAlbum?.value?.size ?: 0} tracks",
                                                color = Color.White.copy(alpha = 0.65f),
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            "${foldersMap.size} folders indexed",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(22.dp))
                    }

                    // Clean Library Navigation Rows (matches video 00:56)
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            LibraryNavRow(Icons.Rounded.MusicNote, "Local music", "${songs.size}") {
                                onChangeSection(LibrarySection.SONGS)
                            }
                            LibraryNavRow(Icons.Rounded.Folder, "Folders", "${foldersMap.size}") {
                                onChangeSection(LibrarySection.FOLDERS)
                            }
                            LibraryNavRow(Icons.Rounded.Album, "Albums", "${albumsMap.size}") {
                                onChangeSection(LibrarySection.ALBUMS)
                            }
                            LibraryNavRow(Icons.Rounded.Person, "Artists", "${artistsMap.size}") {
                                onChangeSection(LibrarySection.ARTISTS)
                            }
                            LibraryNavRow(Icons.Rounded.Favorite, "Favorites", "${favoriteSongs.size}") {
                                onChangeSection(LibrarySection.FAVORITES)
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    // Playlists Colorful Cards Grid Row (matches video 00:56-01:02)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Playlists", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "+ New",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { showCreatePlaylist = true }
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                PlaylistGradientCard(
                                    title = "Liked Music",
                                    subtitle = "${favoriteSongs.size} songs",
                                    colors = listOf(Color(0xFFB388FF), Color(0xFF7C4DFF)),
                                    icon = Icons.Rounded.ThumbUp
                                ) { onChangeSection(LibrarySection.FAVORITES) }
                            }
                            items(playlists) { pl ->
                                val plSongs = pl.songIds.mapNotNull { id -> songs.find { it.id == id } }
                                PlaylistGradientCard(
                                    title = pl.name,
                                    subtitle = "${plSongs.size} songs",
                                    colors = listOf(Color(0xFF43A047), Color(0xFF1B5E20)),
                                    icon = Icons.Rounded.QueueMusic
                                ) { onOpenFilteredSongs(pl.name, plSongs) }
                            }
                        }
                    }
                }

                LibrarySection.SONGS -> {
                    items(songs) { song ->
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            TrackListRow(
                                song = song,
                                isCurrent = currentSong?.id == song.id,
                                isPlaying = isPlaying && currentSong?.id == song.id,
                                onClick = { onPlay(song, songs, "All Songs") }
                            )
                        }
                    }
                }

                LibrarySection.FAVORITES -> {
                    if (favoriteSongs.isEmpty()) {
                        item {
                            Text(
                                "Tap the star on any song while playing to add it here.",
                                color = TextMuted,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    } else {
                        items(favoriteSongs) { song ->
                            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                TrackListRow(
                                    song = song,
                                    isCurrent = currentSong?.id == song.id,
                                    isPlaying = isPlaying && currentSong?.id == song.id,
                                    onClick = { onPlay(song, favoriteSongs, "Favorites") }
                                )
                            }
                        }
                    }
                }

                LibrarySection.FOLDERS -> {
                    items(foldersMap.entries.sortedBy { it.key }) { (folder, list) ->
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            LibraryNavRow(Icons.Rounded.Folder, folder, "${list.size} songs") {
                                onOpenFilteredSongs(folder, list)
                            }
                        }
                    }
                }

                LibrarySection.ALBUMS -> {
                    items(albumsMap.entries.sortedBy { it.key }) { (album, list) ->
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            LibraryNavRow(Icons.Rounded.Album, album, "${list.size} tracks") {
                                onOpenFilteredSongs(album, list)
                            }
                        }
                    }
                }

                LibrarySection.ARTISTS -> {
                    items(artistsMap.entries.sortedBy { it.key }) { (artist, list) ->
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            LibraryNavRow(Icons.Rounded.Person, artist, "${list.size} songs") {
                                onOpenFilteredSongs(artist, list)
                            }
                        }
                    }
                }

                LibrarySection.PLAYLISTS -> {
                    items(playlists) { pl ->
                        val plSongs = pl.songIds.mapNotNull { id -> songs.find { it.id == id } }
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            LibraryNavRow(Icons.Rounded.QueueMusic, pl.name, "${plSongs.size} songs") {
                                onOpenFilteredSongs(pl.name, plSongs)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = SurfaceElevated,
            title = { Text("New Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) onCreatePlaylist(name)
                    showCreatePlaylist = false
                }) { Text("Create", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel", color = TextMuted) }
            }
        )
    }
}

@Composable
private fun LibraryNavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = TextMuted, fontSize = 13.sp)
        Spacer(modifier = Modifier.width(6.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PlaylistGradientCard(
    title: String,
    subtitle: String,
    colors: List<Color>,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.width(142.dp).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .size(142.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
fun SearchScreen(
    songs: List<Song>,
    query: String,
    recentSearches: List<String>,
    currentSong: Song?,
    isPlaying: Boolean,
    onQueryChange: (String) -> Unit,
    onPlay: (Song) -> Unit,
    onSelectRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val scopes = listOf("All", "Songs", "Artists", "Albums", "Folders")
    var selectedScope by remember { mutableStateOf("All") }

    val filtered = remember(songs, query, selectedScope) {
        if (query.isBlank()) songs
        else songs.filter {
            when (selectedScope) {
                "Songs" -> it.title.contains(query, ignoreCase = true)
                "Artists" -> it.artist.contains(query, ignoreCase = true)
                "Albums" -> it.album.contains(query, ignoreCase = true)
                "Folders" -> it.folderName.contains(query, ignoreCase = true)
                else -> it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    it.folderName.contains(query, ignoreCase = true)
            }
        }
    }

    val bottomPad = if (currentSong != null) 160.dp else 96.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Search Bar + Settings Button (matches video 01:06-01:08)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Artists, Songs, Albums & Folders", color = TextMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceElevated,
                    unfocusedContainerColor = SurfaceCard,
                    focusedBorderColor = GlassStroke,
                    unfocusedBorderColor = GlassStroke,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SurfaceCard)
                    .border(1.dp, GlassStroke, CircleShape)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Segmented Filter Pills (matches video 01:06)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(scopes) { scope ->
                val selected = scope == selectedScope
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) Color.White else SurfaceCard)
                        .border(1.dp, if (selected) Color.White else GlassStroke, RoundedCornerShape(20.dp))
                        .clickable { selectedScope = scope }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        scope,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (query.isBlank() && recentSearches.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent searches", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Clear", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, modifier = Modifier.clickable(onClick = onClearRecents))
            }
            Spacer(modifier = Modifier.height(8.dp))
            recentSearches.forEach { term ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectRecent(term) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(term, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemoveRecent(term) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = TextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        LazyColumn(contentPadding = PaddingValues(bottom = bottomPad)) {
            items(filtered) { song ->
                TrackListRow(
                    song = song,
                    isCurrent = currentSong?.id == song.id,
                    isPlaying = isPlaying && currentSong?.id == song.id,
                    onClick = { onPlay(song) }
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    songCount: Int,
    onUpdateSettings: (AppSettings) -> Unit,
    onRescan: () -> Unit,
    onBack: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var rescanMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SurfaceCard)
                .border(1.dp, GlassStroke, CircleShape)
        ) {
            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Settings", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search settings", color = TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceElevated,
                unfocusedContainerColor = SurfaceCard,
                focusedBorderColor = GlassStroke,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(18.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Text("PLAYBACK & APPEARANCE", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = SurfaceCard, modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, RoundedCornerShape(20.dp))) {
                    Column {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Lyrics,
                            title = "Lyrics preview on player",
                            subtitle = "Show current .lrc line under track title",
                            checked = settings.showLyricsPreview
                        ) { onUpdateSettings(settings.copy(showLyricsPreview = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.BlurOn,
                            title = "High blur atmospheric backdrop",
                            subtitle = "Deeper Apple Music-style album blur",
                            checked = settings.highBlurBackdrop
                        ) { onUpdateSettings(settings.copy(highBlurBackdrop = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.QueueMusic,
                            title = "Auto-continue queue",
                            subtitle = "Keep playing next local tracks",
                            checked = settings.autoPlayQueue
                        ) { onUpdateSettings(settings.copy(autoPlayQueue = it)) }
                    }
                }
            }

            item {
                Text("LOCAL MUSIC", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = SurfaceCard, modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, RoundedCornerShape(20.dp))) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onRescan()
                                    rescanMessage = "Rescanned ($songCount tracks found)"
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Rescan local library", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(rescanMessage ?: "$songCount tracks currently indexed", color = TextMuted, fontSize = 12.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.FilterAlt, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Skip short clips", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("Ignore audio shorter than ${settings.minDurationSeconds}s", color = TextMuted, fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                val next = when (settings.minDurationSeconds) {
                                    0 -> 10
                                    10 -> 30
                                    30 -> 60
                                    else -> 0
                                }
                                onUpdateSettings(settings.copy(minDurationSeconds = next))
                            }) {
                                Text("${settings.minDurationSeconds}s", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Offline MP3 Player v2.0 • 100% Local", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White
            )
        )
    }
}
