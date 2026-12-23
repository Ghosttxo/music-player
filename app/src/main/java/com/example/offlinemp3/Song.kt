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
    val folderName: String
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)
