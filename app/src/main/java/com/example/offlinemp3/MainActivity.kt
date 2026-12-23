package com.example.offlinemp3

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

enum class AppTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    SEARCH("Search")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0A0A0C),
                    surface = Color(0xFF16161A),
                    primary = Color(0xFFFA2D48), // Apple Music-inspired accent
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
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(permission)
    }

    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var searchQuery by remember { mutableStateOf("") }
    var showNowPlaying by remember { mutableStateOf(false) }
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(1L) }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }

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
            })
        }, MoreExecutors.directExecutor())

        onDispose {
            mediaController?.release()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            songs = MusicRepository.loadLocalSongs(context)
        }
    }

    LaunchedEffect(isPlaying, mediaController) {
        while (isPlaying) {
            mediaController?.let {
                positionMs = it.currentPosition
                durationMs = it.duration.coerceAtLeast(1L)
            }
            delay(500)
        }
    }

    fun playSong(song: Song) {
        currentSong = song
        val item = MediaItem.Builder()
            .setUri(song.contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.albumArtUri)
                    .build()
            )
            .build()
        mediaController?.apply {
            setMediaItem(item)
            prepare()
            play()
        }
        isPlaying = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    !hasPermission -> PermissionPrompt { launcher.launch(permission) }
                    activeTab == AppTab.HOME -> HomeScreen(songs, onPlay = ::playSong)
                    activeTab == AppTab.LIBRARY -> LibraryScreen(songs, onPlay = ::playSong)
                    activeTab == AppTab.SEARCH -> SearchScreen(
                        songs = songs,
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onPlay = ::playSong
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (currentSong != null) 142.dp else 72.dp))
        }

        // Floating Mini Player + Frosted Bottom Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            currentSong?.let { song ->
                MiniPlayerBar(
                    song = song,
                    isPlaying = isPlaying,
                    onTogglePlay = {
                        mediaController?.let {
                            if (it.isPlaying) it.pause() else it.play()
                        }
                    },
                    onOpenFull = { showNowPlaying = true }
                )
            }

            FrostedBottomBar(
                activeTab = activeTab,
                onSelect = { activeTab = it }
            )
        }

        if (showNowPlaying && currentSong != null) {
            NowPlayingScreen(
                song = currentSong!!,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                onSeek = { target ->
                    positionMs = target
                    mediaController?.seekTo(target)
                },
                onTogglePlay = {
                    mediaController?.let {
                        if (it.isPlaying) it.pause() else it.play()
                    }
                },
                onClose = { showNowPlaying = false }
            )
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
        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color(0xFFFA2D48))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Allow access to local music", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(8.dp))
        Text("This app works 100% offline and only reads audio files stored on your phone.", color = Color.Gray)
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onGrant, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFA2D48))) {
            Text("Allow Audio Access", color = Color.White)
        }
    }
}

@Composable
fun HomeScreen(songs: List<Song>, onPlay: (Song) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
    ) {
        item {
            Text("Listen Now", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Recently Added", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE5E5EA))
            Spacer(modifier = Modifier.height(12.dp))
        }
        items(songs.take(20)) { song ->
            SongRow(song = song, onClick = { onPlay(song) })
        }
    }
}

@Composable
fun LibraryScreen(songs: List<Song>, onPlay: (Song) -> Unit) {
    val totalMinutes = songs.sumOf { it.durationMs } / 60000L
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
    ) {
        item {
            Text("Library", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1A1A20),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("LOCAL COLLECTION", fontSize = 11.sp, color = Color(0xFF98989F), fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("${songs.size} Songs", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("$totalMinutes total minutes offline", fontSize = 14.sp, color = Color(0xFF98989F))
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
        items(songs) { song ->
            SongRow(song = song, onClick = { onPlay(song) })
        }
    }
}

@Composable
fun SearchScreen(
    songs: List<Song>,
    query: String,
    onQueryChange: (String) -> Unit,
    onPlay: (Song) -> Unit
) {
    val filtered = remember(songs, query) {
        if (query.isBlank()) songs
        else songs.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text("Search", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Songs, Artists, Albums") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn {
            items(filtered) { song ->
                SongRow(song = song, onClick = { onPlay(song) })
            }
        }
    }
}

@Composable
fun SongRow(song: Song, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = song.albumArtUri,
            contentDescription = song.album,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF2C2C32))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color(0xFF98989F), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatTime(song.durationMs), color = Color(0xFF98989F), fontSize = 12.sp)
    }
}

@Composable
fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenFull: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC1E1E24),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().height(62.dp).clickable(onClick = onOpenFull)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.albumArtUri,
                contentDescription = song.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2C2C32))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Color(0xFFB0B0B8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun FrostedBottomBar(activeTab: AppTab, onSelect: (AppTab) -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xD91A1A20),
        modifier = Modifier.fillMaxWidth().height(58.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    AppTab.HOME -> Icons.Rounded.Home
                    AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
                    AppTab.SEARCH -> Icons.Rounded.Search
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSelect(tab) }.padding(horizontal = 16.dp)
                ) {
                    Icon(icon, contentDescription = tab.label, tint = if (selected) Color(0xFFFA2D48) else Color(0xFF98989F))
                    Text(tab.label, fontSize = 11.sp, color = if (selected) Color(0xFFFA2D48) else Color(0xFF98989F))
                }
            }
        }
    }
}

@Composable
fun NowPlayingScreen(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Blurred Album Art Backdrop
        AsyncImage(
            model = song.albumArtUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(60.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x99000000), Color(0xCC0A0A0C), Color(0xF20A0A0C))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.4f))
                    .clickable(onClick = onClose)
            )
            Spacer(modifier = Modifier.height(36.dp))

            AsyncImage(
                model = song.albumArtUri,
                contentDescription = song.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(310.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF2C2C32))
            )

            Spacer(modifier = Modifier.height(36.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(song.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, fontSize = 18.sp, color = Color(0xFFC7C7CC), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Slider(
                value = positionMs.toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(positionMs), fontSize = 12.sp, color = Color(0xFFB0B0B8))
                Text(formatTime(durationMs), fontSize = 12.sp, color = Color(0xFFB0B0B8))
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                IconButton(onClick = { onSeek((positionMs - 10_000).coerceAtLeast(0L)) }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(72.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.PauseCircleFilled else Icons.Rounded.PlayCircleFilled,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(72.dp)
                    )
                }
                IconButton(onClick = { onSeek((positionMs + 10_000).coerceAtMost(durationMs)) }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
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
