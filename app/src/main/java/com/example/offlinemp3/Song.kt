package com.example.offlinemp3

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: Uri,
    val albumArtUri: Uri,
    val folderName: String,
    val folderPath: String = "",
    val filePath: String = "",
    val sizeBytes: Long = 0L,
    val dateAddedSec: Long = 0L
)

data class MusicFolder(
    val path: String,
    val name: String,
    val songCount: Int
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val isSynced: Boolean = true
)

data class SongTechInfo(
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val mimeType: String,
    val fileSizeMb: Double
)

data class AudioOutputDevice(
    val name: String,
    val isBluetooth: Boolean,
    val isWired: Boolean
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Long>,
    val coverUri: String? = null
)

data class AppSettings(
    val showLyricsPreview: Boolean = true,
    val highBlurBackdrop: Boolean = true,
    val minDurationSeconds: Int = 10,
    val autoPlayQueue: Boolean = true,
    val folderFilterMode: FolderFilterMode = FolderFilterMode.EXCLUDE,
    val excludedFolders: Set<String> = emptySet(),
    val includedFolders: Set<String> = emptySet(),
    val lyricsTreeUri: String? = null,
    // Crossfade & typical MP3 player options
    val crossfadeEnabled: Boolean = false,
    val crossfadeSeconds: Int = 5,
    val gaplessPlayback: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val keepScreenOnNowPlaying: Boolean = false,
    val resumeOnHeadsetConnect: Boolean = false,
    val showAlbumArtOnHome: Boolean = true,
    val sortOrder: SongSortOrder = SongSortOrder.DATE_ADDED,
    val playerBackgroundStyle: Int = 0,
    val liquidGlassEnabled: Boolean = false
)

enum class SongSortOrder(val label: String) {
    DATE_ADDED("Date added"),
    TITLE("Title A–Z"),
    ARTIST("Artist"),
    DURATION("Duration")
}

enum class FolderFilterMode {
    EXCLUDE,
    INCLUDE
}

enum class AppTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    SONGS("Songs"),
    SEARCH("Search")
}

enum class LibrarySection(val title: String) {
    ROOT("Library"),
    SONGS("All Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    FAVORITES("Liked Music"),
    PLAYLISTS("Playlists")
}

enum class PlayerPanel {
    ARTWORK,
    LYRICS,
    QUEUE
}
