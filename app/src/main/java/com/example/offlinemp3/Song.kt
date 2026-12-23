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
    val songIds: List<Long>
)

data class AppSettings(
    val showLyricsPreview: Boolean = true,
    val highBlurBackdrop: Boolean = true,
    val minDurationSeconds: Int = 10,
    val autoPlayQueue: Boolean = true,
    val folderFilterMode: FolderFilterMode = FolderFilterMode.EXCLUDE,
    val excludedFolders: Set<String> = emptySet(),
    val includedFolders: Set<String> = emptySet(),
    val lyricsTreeUri: String? = null
)

enum class FolderFilterMode {
    EXCLUDE,
    INCLUDE
}

enum class AppTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    SEARCH("Search")
}

enum class LibrarySection(val title: String) {
    ROOT("Library"),
    SONGS("All Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    FAVORITES("Favorites"),
    PLAYLISTS("Playlists")
}

enum class PlayerPanel {
    ARTWORK,
    LYRICS,
    QUEUE
}
