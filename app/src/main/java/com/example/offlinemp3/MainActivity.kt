package com.example.offlinemp3

import android.Manifest
import android.app.Activity
import android.webkit.MimeTypeMap
import java.io.File
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.net.Uri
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
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop

private fun outfitTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = OutfitFontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = OutfitFontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = OutfitFontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = OutfitFontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = OutfitFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = OutfitFontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = OutfitFontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = OutfitFontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = OutfitFontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = OutfitFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = OutfitFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = OutfitFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = OutfitFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = OutfitFontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = OutfitFontFamily)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                typography = outfitTypography(),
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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission state is managed by Android. */ }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(permission)
    }

    var settings by remember { mutableStateOf(store.getSettings()) }

    LaunchedEffect(settings.force120Hz) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val preferredMode = if (settings.force120Hz) {
            activity.windowManager.defaultDisplay.supportedModes
                .filter { it.refreshRate >= 119f }
                .minByOrNull { kotlin.math.abs(it.refreshRate - 120f) }
        } else null
        activity.window.attributes = activity.window.attributes.apply {
            preferredDisplayModeId = preferredMode?.modeId ?: 0
        }
    }
    var rawSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var allFolders by remember { mutableStateOf<List<MusicFolder>>(emptyList()) }
    var favorites by remember { mutableStateOf(store.getFavorites()) }
    var recentSearches by remember { mutableStateOf(store.getRecentSearches()) }
    var recentlyPlayedIds by remember { mutableStateOf(store.getRecentlyPlayedIds()) }
    var playlists by remember { mutableStateOf(store.getPlaylists()) }
    var totalPlays by remember { mutableStateOf(store.getTotalPlays()) }
    var totalMinutesListened by remember { mutableStateOf(store.getTotalListenedMinutes()) }

    val songs = remember(rawSongs, settings.sortOrder) {
        when (settings.sortOrder) {
            SongSortOrder.DATE_ADDED -> rawSongs.sortedByDescending { it.dateAddedSec }
            SongSortOrder.TITLE -> rawSongs.sortedBy { it.title.lowercase() }
            SongSortOrder.ARTIST -> rawSongs.sortedBy { it.artist.lowercase() }
            SongSortOrder.DURATION -> rawSongs.sortedByDescending { it.durationMs }
        }
    }

    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var librarySection by remember { mutableStateOf(LibrarySection.ROOT) }
    var libraryFilterTitle by remember { mutableStateOf<String?>(null) }
    var libraryFilterSongs by remember { mutableStateOf<List<Song>?>(null) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var coverPickerPlaylistId by remember { mutableStateOf<String?>(null) }

    var showSettings by remember { mutableStateOf(false) }
    var showFolderManager by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var currentSong by remember { mutableStateOf<Song?>(null) }
    var activeQueue by remember { mutableStateOf<List<Song>>(emptyList()) }
    var queueSourceLabel by remember { mutableStateOf("Origin") }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(0) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(1L) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    // Keep open playlist filtered songs synced whenever playlist changes
    val openPlaylist = remember(playlists, openPlaylistId) {
        playlists.find { it.id == openPlaylistId }
    }

    // SAF Lyrics / Music Folder picker (persists across restarts)
    val lyricsFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            val updated = settings.copy(lyricsTreeUri = uri.toString())
            settings = updated
            store.saveSettings(updated)
        }
    }

    // Playlist cover image picker
    val coverImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val plId = coverPickerPlaylistId
        coverPickerPlaylistId = null
        if (uri != null && plId != null) {
            // Keep a private copy: some document providers return temporary or non-persistable URIs.
            runCatching {
                val mime = context.contentResolver.getType(uri)
                val extension = MimeTypeMap.getSingleton()
                    .getExtensionFromMimeType(mime) ?: "jpg"
                val coverDirectory = File(context.filesDir, "playlist-covers").apply { mkdirs() }
                val destination = File(coverDirectory, "${plId}-${System.currentTimeMillis()}.$extension")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Unable to open selected image")
                playlists = store.updatePlaylistCover(plId, Uri.fromFile(destination).toString())
            }
        }
    }

    LaunchedEffect(coverPickerPlaylistId) {
        if (coverPickerPlaylistId != null) {
            coverImageLauncher.launch(arrayOf("image/*"))
        }
    }

    BackHandler(
        enabled = showNowPlaying || showFolderManager || showSettings || openPlaylistId != null || libraryFilterSongs != null || librarySection != LibrarySection.ROOT
    ) {
        when {
            showNowPlaying -> showNowPlaying = false
            showFolderManager -> showFolderManager = false
            showSettings -> showSettings = false
            openPlaylistId != null -> openPlaylistId = null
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
            controller.setPlaybackSpeed(settings.playbackSpeed)
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val mediaId = mediaItem?.mediaId?.toLongOrNull()
                    if (mediaId != null) {
                        rawSongs.find { it.id == mediaId }?.let {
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

    LaunchedEffect(settings.playbackSpeed, mediaController) {
        mediaController?.setPlaybackSpeed(settings.playbackSpeed)
    }

    suspend fun reloadSongs(activeSettings: AppSettings = settings) {
        if (hasPermission) {
            val result = withContext(Dispatchers.IO) {
                MusicRepository.loadLocalLibrary(context, activeSettings)
            }
            rawSongs = result.songs
            allFolders = result.allFolders
        }
    }

    LaunchedEffect(
        hasPermission,
        settings.minDurationSeconds,
        settings.folderFilterMode,
        settings.excludedFolders,
        settings.includedFolders
    ) {
        reloadSongs(settings)
    }

    val appScope = rememberCoroutineScope()

    // Playback polling + smooth Crossfade (fade-out at end / fade-in at start up to 10s)
    LaunchedEffect(isPlaying, mediaController, settings.crossfadeEnabled, settings.crossfadeSeconds) {
        var tick = 0
        while (isPlaying) {
            mediaController?.let { ctrl ->
                val pos = ctrl.currentPosition.coerceAtLeast(0L)
                val dur = ctrl.duration.coerceAtLeast(1L)
                positionMs = pos
                durationMs = dur

                if (settings.crossfadeEnabled && dur > 4000L) {
                    val fadeMs = (settings.crossfadeSeconds.coerceIn(1, 10) * 1000L)
                        .coerceAtMost(dur / 3L)
                    val remaining = (dur - pos).coerceAtLeast(0L)
                    val vol = when {
                        pos < fadeMs -> (pos.toFloat() / fadeMs.toFloat()).coerceIn(0.08f, 1f)
                        remaining < fadeMs -> (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.08f, 1f)
                        else -> 1f
                    }
                    ctrl.volume = vol
                    if (remaining in 1..280 && ctrl.hasNextMediaItem()) {
                        ctrl.seekToNextMediaItem()
                    }
                } else {
                    ctrl.volume = 1f
                }
            }
            delay(250)
            tick++
            if (tick % 20 == 0) {
                store.addListenedMs(5000L)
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
            setPlaybackSpeed(settings.playbackSpeed)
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

    val appBackdrop = rememberLayerBackdrop(
        onDraw = {
            // Keep the sampled layer opaque so page text cannot show through the glass unblurred.
            drawRect(BgPureBlack)
            drawContent()
        }
    )
    CompositionLocalProvider(LocalOriginBackdrop provides appBackdrop) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPureBlack)
    ) {
        Box(
            modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.fillMaxSize().layerBackdrop(appBackdrop)
            } else {
                Modifier.fillMaxSize()
            }
        ) {
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInHorizontally(initialOffsetX = { it / 18 }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                    (fadeOut(tween(160)) + slideOutHorizontally(targetOffsetX = { -it / 24 }, animationSpec = tween(180)))
            },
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
                    onOpenSettings = { showSettings = true }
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
                    openPlaylist = openPlaylist,
                    onChangeSection = { librarySection = it },
                    onOpenFilteredSongs = { title, filtered ->
                        libraryFilterTitle = title
                        libraryFilterSongs = filtered
                        librarySection = LibrarySection.SONGS
                    },
                    onOpenPlaylist = { openPlaylistId = it.id },
                    onClosePlaylist = { openPlaylistId = null },
                    onClearFilter = {
                        libraryFilterSongs = null
                        libraryFilterTitle = null
                    },
                    onCreatePlaylist = { playlists = store.createPlaylist(it) },
                    onRenamePlaylist = { id, name -> playlists = store.renamePlaylist(id, name) },
                    onPickPlaylistCover = { coverPickerPlaylistId = it },
                    onSetPlaylistSongs = { id, ids -> playlists = store.setPlaylistSongs(id, ids) },
                    onRemoveSongFromPlaylist = { id, songId -> playlists = store.removeSongFromPlaylist(id, songId) },
                    onDeletePlaylist = { playlists = store.deletePlaylist(it) },
                    onPlay = { s, q, src -> playSong(s, q, src) },
                    onOpenSettings = { showSettings = true }
                )
                tab == AppTab.SONGS -> SongsScreen(
                    songs = songs,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onPlay = { s -> playSong(s, songs, "All Songs") },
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
        }

        if (!showSettings && !showFolderManager) {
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

                AppBottomDock(
                    activeTab = activeTab,
                    onSelect = {
                        activeTab = it
                        if (it == AppTab.LIBRARY) {
                            librarySection = LibrarySection.ROOT
                            libraryFilterSongs = null
                            libraryFilterTitle = null
                            openPlaylistId = null
                        }
                    }
                )
            }
        }

        // Settings Screen
        AnimatedVisibility(
            visible = showSettings && !showFolderManager,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
        ) {
            SettingsScreen(
                settings = settings,
                songCount = songs.size,
                totalFoldersCount = allFolders.size,
                onUpdateSettings = {
                    settings = it
                    store.saveSettings(it)
                },
                onOpenFolderManager = { showFolderManager = true },
                onPickLyricsFolder = { lyricsFolderLauncher.launch(null) },
                onOpenEqualizer = {
                    try {
                        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                        intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                },
                onRescan = { appScope.launch { reloadSongs(settings) } },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onBack = { showSettings = false }
            )
        }

        // Include / Exclude Folder Manager Screen
        AnimatedVisibility(
            visible = showFolderManager,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
        ) {
            FolderManagerScreen(
                folders = allFolders,
                settings = settings,
                onUpdateSettings = { updated ->
                    settings = updated
                    store.saveSettings(updated)
                },
                onBack = { showFolderManager = false }
            )
        }

        // Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = showNowPlaying && currentSong != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = fadeOut(tween(120))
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
                    onUpdateSettings = {
                        settings = it
                        store.saveSettings(it)
                    },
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
                    onPickLyricsFolder = { lyricsFolderLauncher.launch(null) },
                    onClose = { showNowPlaying = false }
                )
            }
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
        Text("Welcome to Origin", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(8.dp))
        Text("100% offline. Allow access to read audio files stored on your phone.", color = TextMuted, fontSize = 14.sp)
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
    onOpenSettings: () -> Unit
) {
    val chips = listOf("All", "Recent", "Liked", "Short", "Long")
    var selectedChip by remember { mutableStateOf("All") }

    val filteredSongs = remember(songs, selectedChip, recentlyPlayedIds, favorites) {
        when (selectedChip) {
            "Recent" -> recentlyPlayedIds.mapNotNull { id -> songs.find { it.id == id } }.ifEmpty { songs }
            "Liked" -> songs.filter { favorites.contains(it.id) }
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
    val artists = remember(songs) {
        songs.groupBy { it.artist }.entries
            .sortedByDescending { it.value.size }
            .take(15)
    }
    val albums = remember(songs) {
        songs.groupBy { it.album }.values.map { it.first() }.take(10)
    }

    val artistPalettes = remember {
        listOf(
            Color(0xFFFF7A00) to Color(0xFFFFA000),
            Color(0xFFD92B6B) to Color(0xFF8C194F),
            Color(0xFF2D6CDF) to Color(0xFF14357A),
            Color(0xFF00A878) to Color(0xFF005C4B),
            Color(0xFF8E44AD) to Color(0xFF4A235A),
            Color(0xFFE67E22) to Color(0xFF935116)
        )
    }

    val bottomPad = if (currentSong != null) 160.dp else 96.dp

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPad)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaveLogoMark(modifier = Modifier.size(34.dp), tint = Color.White)
                    Text("ORIGIN", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 2.2.sp)
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .border(1.dp, Color(0xFF2A2A30), CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(chips) { chip ->
                    val selected = chip == selectedChip
                    val pillTransition = updateTransition(targetState = selected, label = "homeCategoryPill")
                    val pillColor by pillTransition.animateColor(
                        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy) },
                        label = "pillColor"
                    ) { active -> if (active) Color.White else SurfaceCard }
                    val textColor by pillTransition.animateColor(
                        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy) },
                        label = "pillTextColor"
                    ) { active -> if (active) Color.Black else Color.White }
                    val pillScale by pillTransition.animateFloat(
                        transitionSpec = { spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy) },
                        label = "pillScale"
                    ) { active -> if (active) 1f else 0.97f }
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(CircleShape)
                            .background(pillColor)
                            .border(1.dp, if (selected) Color.White else Color(0xFF2A2A30), CircleShape)
                            .clickable { selectedChip = chip }
                            .padding(horizontal = 19.dp, vertical = 10.dp)
                    ) {
                        Text(
                            chip,
                            color = textColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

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
                    items(topPicks, key = { it.id }, contentType = { "featured-song" }) { song ->
                        Box(
                            modifier = Modifier
                                .width(268.dp)
                                .height(312.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(24.dp))
                                .clickable { onPlay(song, filteredSongs, "Top Picks") }
                        ) {
                            AsyncImage(
                                model = song.albumArtUri,
                                contentDescription = song.album,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().padding(7.dp).clip(RoundedCornerShape(19.dp))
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
            items(recents, key = { "recent-${it.id}" }, contentType = { "song-row" }) { song ->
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

        // Artists Cards Section (replaces Find Your Mood)
        if (artists.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    "Artists",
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
                    items(artists, key = { it.key }, contentType = { "artist-card" }) { (artistName, tracks) ->
                        val palette = artistPalettes[Math.floorMod(artistName.hashCode(), artistPalettes.size)]
                        ArtistCard(
                            artistName = artistName,
                            trackCount = tracks.size,
                            artworkUri = tracks.firstOrNull()?.albumArtUri,
                            startColor = palette.first,
                            endColor = palette.second,
                            onClick = {
                                if (tracks.isNotEmpty()) onPlay(tracks.first(), tracks, artistName)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(26.dp))
            }
        }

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
                    items(albums, key = { it.id }, contentType = { "album-card" }) { sample ->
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
            items(songs.drop(6).take(12), key = { "listen-again-${it.id}" }) { song ->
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

@OptIn(ExperimentalFoundationApi::class)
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
    openPlaylist: UserPlaylist?,
    onChangeSection: (LibrarySection) -> Unit,
    onOpenFilteredSongs: (String, List<Song>) -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onClosePlaylist: () -> Unit,
    onClearFilter: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onPickPlaylistCover: (String) -> Unit,
    onSetPlaylistSongs: (String, List<Long>) -> Unit,
    onRemoveSongFromPlaylist: (String, Long) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlay: (Song, List<Song>, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val bottomPad = if (currentSong != null) 160.dp else 96.dp
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var actionTargetPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var renameTargetPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var addSongsTargetPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var showPlaylistOriginMenu by remember { mutableStateOf(false) }

    val songsById = remember(songs) { songs.associateBy { it.id } }
    val albumsMap = remember(songs) { songs.groupBy { it.album } }
    val artistsMap = remember(songs) { songs.groupBy { it.artist } }
    val foldersMap = remember(songs) { songs.groupBy { it.folderName } }
    val favoriteSongs = remember(songs, favorites) { songs.filter { favorites.contains(it.id) } }
    val libraryTotalMin = remember(songs) { songs.sumOf { it.durationMs } / 60_000L }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPad)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (openPlaylist != null || section != LibrarySection.ROOT || filterSongs != null) {
                        IconButton(
                            onClick = {
                                when {
                                    openPlaylist != null -> onClosePlaylist()
                                    filterSongs != null -> onClearFilter()
                                    else -> onChangeSection(LibrarySection.ROOT)
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (openPlaylist == null) {
                        Text(
                            text = filterTitle ?: section.title,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Three-dot Origin popup menu inside an opened playlist
                if (openPlaylist != null) {
                    Box {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SurfaceElevated)
                                .border(1.dp, Color(0xFF2A2A30), CircleShape)
                                .clickable { showPlaylistOriginMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(
                            expanded = showPlaylistOriginMenu,
                            onDismissRequest = { showPlaylistOriginMenu = false },
                            modifier = Modifier.width(248.dp),
                            shape = RoundedCornerShape(24.dp),
                            containerColor = Color(0xFF1A1A20)
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.White) },
                                text = { Text("Edit playlist name", color = Color.White) },
                                onClick = {
                                    showPlaylistOriginMenu = false
                                    renameTargetPlaylist = openPlaylist
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, tint = Color.White) },
                                text = { Text("Change cover image", color = Color.White) },
                                onClick = {
                                    showPlaylistOriginMenu = false
                                    onPickPlaylistCover(openPlaylist.id)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White) },
                                text = { Text("Add / manage songs", color = Color.White) },
                                onClick = {
                                    showPlaylistOriginMenu = false
                                    addSongsTargetPlaylist = openPlaylist
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = AccentRose) },
                                text = { Text("Delete playlist", color = AccentRose) },
                                onClick = {
                                    showPlaylistOriginMenu = false
                                    onDeletePlaylist(openPlaylist.id)
                                }
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SurfaceElevated)
                            .border(1.dp, Color(0xFF2A2A30), CircleShape)
                            .clickable(onClick = onOpenSettings),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Opened Playlist detail view
        if (openPlaylist != null) {
            val plSongs = openPlaylist.songIds.mapNotNull(songsById::get)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF7546B8), Color(0xFFDA4B9D))))
                            .clickable { onPickPlaylistCover(openPlaylist.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!openPlaylist.coverUri.isNullOrBlank()) {
                            AsyncImage(
                                model = Uri.parse(openPlaylist.coverUri),
                                contentDescription = "Change cover for ${openPlaylist.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(76.dp))
                        }
                        Box(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(36.dp)
                                .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Change playlist cover", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(openPlaylist.name, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("Playlist", color = TextMuted, fontSize = 17.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Playlist · ${plSongs.size} Tracks", color = TextMuted, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (plSongs.isNotEmpty()) {
                                    val shuffled = plSongs.shuffled()
                                    onPlay(shuffled.first(), shuffled, openPlaylist.name)
                                }
                            },
                            modifier = Modifier.size(54.dp).clip(CircleShape).background(SurfaceElevated)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist", tint = Color.White)
                        }
                        Button(
                            onClick = { if (plSongs.isNotEmpty()) onPlay(plSongs.first(), plSongs, openPlaylist.name) },
                            enabled = plSongs.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, disabledContainerColor = Color.White.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(32.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier.weight(1f).height(56.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Play", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(
                            onClick = { addSongsTargetPlaylist = openPlaylist },
                            modifier = Modifier.size(54.dp).clip(CircleShape).background(SurfaceElevated)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add songs", tint = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }

            if (plSongs.isEmpty()) {
                item {
                    Text(
                        "No songs yet. Tap + Add or the three-dot menu to add tracks.",
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                }
            } else {
                items(plSongs, key = { it.id }) { song ->
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        TrackListRow(
                            song = song,
                            isCurrent = currentSong?.id == song.id,
                            isPlaying = isPlaying && currentSong?.id == song.id,
                            onClick = { onPlay(song, plSongs, openPlaylist.name) },
                            onMoreClick = { onRemoveSongFromPlaylist(openPlaylist.id, song.id) }
                        )
                    }
                }
            }
        } else if (filterSongs != null) {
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
                                        .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(24.dp))
                                        .padding(20.dp)
                                ) {
                                    WaveLogoMark(
                                        modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                                        tint = Color.White.copy(alpha = 0.85f)
                                    )
                                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "ORIGIN LISTENING STATS",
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
                                            "$totalPlays plays • ${songs.size} songs",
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
                                        .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(24.dp))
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
                                            "${foldersMap.size} folders active",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(22.dp))
                    }

                    // Favorites row removed because Liked Music is already in Playlists below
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
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }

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
                                    coverUri = null,
                                    colors = listOf(Color(0xFFB388FF), Color(0xFF7C4DFF)),
                                    icon = Icons.Rounded.ThumbUp,
                                    onClick = { onChangeSection(LibrarySection.FAVORITES) },
                                    onLongClick = {}
                                )
                            }
                            items(playlists, key = { it.id }) { pl ->
                                val plSongs = pl.songIds.mapNotNull { id -> songs.find { it.id == id } }
                                PlaylistGradientCard(
                                    title = pl.name,
                                    subtitle = "${plSongs.size} songs",
                                    coverUri = pl.coverUri,
                                    colors = listOf(Color(0xFF43A047), Color(0xFF1B5E20)),
                                    icon = Icons.Rounded.QueueMusic,
                                            onClick = { onOpenPlaylist(pl) },
                                    onLongClick = { actionTargetPlaylist = pl }
                                )
                            }
                        }
                    }
                }

                LibrarySection.SONGS -> {
                    items(songs, key = { it.id }) { song ->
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
                                "Tap the star on any song while playing to add it to Liked Music.",
                                color = TextMuted,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    } else {
                        items(favoriteSongs, key = { it.id }) { song ->
                            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                TrackListRow(
                                    song = song,
                                    isCurrent = currentSong?.id == song.id,
                                    isPlaying = isPlaying && currentSong?.id == song.id,
                                    onClick = { onPlay(song, favoriteSongs, "Liked Music") }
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
                                onOpenPlaylist(pl)
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Playlist dialog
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

    // Long-press Playlist quick actions sheet
    actionTargetPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { actionTargetPlaylist = null },
            containerColor = Color(0xF51A1A20),
            title = { Text(target.name, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PlaylistMenuRow(Icons.Rounded.Edit, "Edit playlist name") {
                        actionTargetPlaylist = null
                        renameTargetPlaylist = target
                    }
                    PlaylistMenuRow(Icons.Rounded.Image, "Change cover image") {
                        actionTargetPlaylist = null
                        onPickPlaylistCover(target.id)
                    }
                    PlaylistMenuRow(Icons.Rounded.Add, "Add / manage songs") {
                        actionTargetPlaylist = null
                        addSongsTargetPlaylist = target
                    }
                    PlaylistMenuRow(Icons.Rounded.DeleteOutline, "Delete playlist", tint = AccentRose) {
                        actionTargetPlaylist = null
                        onDeletePlaylist(target.id)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTargetPlaylist = null }) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    // Rename Playlist dialog
    renameTargetPlaylist?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTargetPlaylist = null },
            containerColor = SurfaceElevated,
            title = { Text("Edit Playlist Name", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) onRenamePlaylist(target.id, newName)
                    renameTargetPlaylist = null
                }) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetPlaylist = null }) { Text("Cancel", color = TextMuted) }
            }
        )
    }

    // Add / Manage Songs in Playlist dialog
    addSongsTargetPlaylist?.let { target ->
        var selectedIds by remember(target.id) { mutableStateOf(target.songIds.toSet()) }
        var filterQuery by remember { mutableStateOf("") }
        val filtered = remember(songs, filterQuery) {
            if (filterQuery.isBlank()) songs
            else songs.filter {
                it.title.contains(filterQuery, ignoreCase = true) ||
                    it.artist.contains(filterQuery, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { addSongsTargetPlaylist = null },
            containerColor = Color(0xF518181E),
            title = { Text("Add Songs to ${target.name}", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp)) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filter songs") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(filtered, key = { it.id }) { s ->
                            val checked = selectedIds.contains(s.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .surfacePanel(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - s.id else selectedIds + s.id
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = s.albumArtUri,
                                    contentDescription = s.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceElevated)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isOn ->
                                        selectedIds = if (isOn) selectedIds + s.id else selectedIds - s.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.artist, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetPlaylistSongs(target.id, selectedIds.toList())
                    addSongsTargetPlaylist = null
                }) { Text("Save (${selectedIds.size})", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { addSongsTargetPlaylist = null }) { Text("Cancel", color = TextMuted) }
            }
        )
    }
}

@Composable
private fun PlaylistMenuRow(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGradientCard(
    title: String,
    subtitle: String,
    coverUri: String?,
    colors: List<Color>,
    icon: ImageVector,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(142.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(142.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), colors.first().copy(alpha = 0.72f), colors.last().copy(alpha = 0.45f))))
                .border(1.5.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!coverUri.isNullOrBlank()) {
                AsyncImage(
                    model = Uri.parse(coverUri),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
fun SongsScreen(
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlay: (Song) -> Unit,
    onOpenSettings: () -> Unit
) {
    val visibleSongs = songs

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 18.dp, bottom = if (currentSong != null) 160.dp else 96.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Your music", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("${songs.size} songs stored offline", color = TextMuted, fontSize = 13.sp)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("All songs", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${visibleSongs.size}", color = TextMuted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
        if (visibleSongs.isEmpty()) {
            item {
                Text(
                    if (songs.isEmpty()) "No audio files found yet" else "No matching songs",
                    color = TextMuted,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            }
        } else {
            items(visibleSongs, key = { it.id }, contentType = { "song-row" }) { song ->
                Box(Modifier.padding(horizontal = 20.dp)) {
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
                    focusedBorderColor = Color(0xFF2A2A30),
                    unfocusedBorderColor = Color(0xFF2A2A30),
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
                    .border(1.dp, Color(0xFF2A2A30), CircleShape)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(scopes) { scope ->
                val selected = scope == selectedScope
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) Color.White else SurfaceCard)
                        .border(1.dp, if (selected) Color.White else Color(0xFF2A2A30), RoundedCornerShape(20.dp))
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
            items(filtered, key = { it.id }, contentType = { "song-row" }) { song ->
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
    totalFoldersCount: Int,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenFolderManager: () -> Unit,
    onPickLyricsFolder: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRescan: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var rescanMessage by remember { mutableStateOf<String?>(null) }

    val activeFilterLabel = when (settings.folderFilterMode) {
        FolderFilterMode.EXCLUDE -> if (settings.excludedFolders.isEmpty()) "All $totalFoldersCount folders" else "${settings.excludedFolders.size} excluded"
        FolderFilterMode.INCLUDE -> "${settings.includedFolders.size} included only"
    }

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
                .border(1.dp, Color(0xFF2A2A30), CircleShape)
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
                focusedBorderColor = Color(0xFF2A2A30),
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(18.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Text("AUDIO & CROSSFADE", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = SurfaceCard, modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(20.dp))) {
                    Column {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Speed,
                            title = "Prefer 120 Hz",
                            subtitle = if (settings.force120Hz) "Requests 120 Hz when your display supports it" else "Use a higher refresh rate when available",
                            checked = settings.force120Hz
                        ) { onUpdateSettings(settings.copy(force120Hz = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = "Crossfade",
                            subtitle = if (settings.crossfadeEnabled) "Fade between tracks (${settings.crossfadeSeconds}s)" else "Smooth fade-out and fade-in",
                            checked = settings.crossfadeEnabled
                        ) { onUpdateSettings(settings.copy(crossfadeEnabled = it)) }

                        if (settings.crossfadeEnabled) {
                            Column(modifier = Modifier.padding(start = 52.dp, end = 16.dp, bottom = 12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Crossfade duration", color = TextMuted, fontSize = 12.sp)
                                    Text("${settings.crossfadeSeconds} s", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = settings.crossfadeSeconds.toFloat(),
                                    onValueChange = { onUpdateSettings(settings.copy(crossfadeSeconds = it.toInt().coerceIn(1, 10))) },
                                    valueRange = 1f..10f,
                                    steps = 8,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color.White,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                    )
                                )
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.CompareArrows,
                            title = "Gapless playback",
                            subtitle = "Eliminate silence between consecutive tracks",
                            checked = settings.gaplessPlayback
                        ) { onUpdateSettings(settings.copy(gaplessPlayback = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Playback speed", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("Adjust tempo without changing pitch", color = TextMuted, fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                val steps = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                val idx = steps.indexOfFirst { kotlin.math.abs(it - settings.playbackSpeed) < 0.05f }
                                val next = steps[(idx + 1) % steps.size]
                                onUpdateSettings(settings.copy(playbackSpeed = next))
                            }) {
                                Text("${settings.playbackSpeed}x", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenEqualizer).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Equalizer", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("Open device audio effects & bass boost", color = TextMuted, fontSize = 12.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
                        }
                    }
                }
            }

            item {
                Text("LOCAL MUSIC & FOLDERS", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = SurfaceCard, modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(20.dp))) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenFolderManager).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include / Exclude folders", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(activeFilterLabel, color = TextMuted, fontSize = 12.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onPickLyricsFolder).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lyrics folder access", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (settings.lyricsTreeUri != null) "Folder linked for .lrc files" else "Grant access to read .lrc files",
                                    color = TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Sort, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Default song sort order", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(settings.sortOrder.label, color = TextMuted, fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                val all = SongSortOrder.entries
                                val next = all[(all.indexOf(settings.sortOrder) + 1) % all.size]
                                onUpdateSettings(settings.copy(sortOrder = next))
                            }) {
                                Text("Change", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onRescan()
                                    rescanMessage = "Rescanned ($songCount tracks shown)"
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Rescan local library", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(rescanMessage ?: "$songCount tracks currently shown", color = TextMuted, fontSize = 12.sp)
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
                Text("PLAYBACK & DISPLAY", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = SurfaceCard, modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(20.dp))) {
                    Column {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Lyrics,
                            title = "Lyrics preview on player",
                            subtitle = "Show current .lrc line under track title",
                            checked = settings.showLyricsPreview
                        ) { onUpdateSettings(settings.copy(showLyricsPreview = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onRequestNotificationPermission)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notification permission", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Allow playback notifications" else "Managed by Android on this version",
                                    color = TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.BrightnessHigh,
                            title = "Keep screen on in Now Playing",
                            subtitle = "Prevent sleep while viewing lyrics or art",
                            checked = settings.keepScreenOnNowPlaying
                        ) { onUpdateSettings(settings.copy(keepScreenOnNowPlaying = it)) }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(start = 52.dp))

                        SettingsSwitchRow(
                            icon = Icons.Rounded.Headphones,
                            title = "Resume on headset connect",
                            subtitle = "Auto-resume when Bluetooth/wired connects",
                            checked = settings.resumeOnHeadsetConnect
                        ) { onUpdateSettings(settings.copy(resumeOnHeadsetConnect = it)) }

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
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Origin v4.0 • 100% Local Offline Player", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun FolderManagerScreen(
    folders: List<MusicFolder>,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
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
                .border(1.dp, Color(0xFF2A2A30), CircleShape)
        ) {
            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Manage Folders", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            if (settings.folderFilterMode == FolderFilterMode.EXCLUDE)
                "Exclude mode: toggle OFF folders you want to hide."
            else
                "Include mode: toggle ON only the folders you want to show.",
            color = TextMuted,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(
                FolderFilterMode.EXCLUDE to "Exclude Mode",
                FolderFilterMode.INCLUDE to "Include Mode"
            ).forEach { (mode, label) ->
                val selected = settings.folderFilterMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) Color.White else SurfaceCard)
                        .border(1.dp, if (selected) Color.White else Color(0xFF2A2A30), RoundedCornerShape(16.dp))
                        .clickable { onUpdateSettings(settings.copy(folderFilterMode = mode)) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(folders) { folder ->
                val isChecked = when (settings.folderFilterMode) {
                    FolderFilterMode.EXCLUDE -> !settings.excludedFolders.contains(folder.path)
                    FolderFilterMode.INCLUDE -> settings.includedFolders.contains(folder.path)
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = if (isChecked) Color.White else TextMuted
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                folder.name,
                                color = if (isChecked) Color.White else TextMuted,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${folder.songCount} files • ${folder.path}",
                                color = TextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                val updated = when (settings.folderFilterMode) {
                                    FolderFilterMode.EXCLUDE -> {
                                        val next = settings.excludedFolders.toMutableSet()
                                        if (checked) next.remove(folder.path) else next.add(folder.path)
                                        settings.copy(excludedFolders = next)
                                    }
                                    FolderFilterMode.INCLUDE -> {
                                        val next = settings.includedFolders.toMutableSet()
                                        if (checked) next.add(folder.path) else next.remove(folder.path)
                                        settings.copy(includedFolders = next)
                                    }
                                }
                                onUpdateSettings(updated)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = Color.White
                            )
                        )
                    }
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
