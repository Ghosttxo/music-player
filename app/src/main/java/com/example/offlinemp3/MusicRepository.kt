package com.example.offlinemp3

import android.content.ContentUris
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import java.io.File

object MusicRepository {

    fun loadLocalSongs(context: Context, minDurationSec: Int = 10): List<Song> {
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            val minMs = minDurationSec * 1000L
            while (cursor.moveToNext()) {
                val duration = cursor.getLong(durationCol)
                if (duration < minMs) continue

                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val path = cursor.getString(dataCol) ?: ""
                val folder = File(path).parentFile?.name ?: "Music"
                val contentUri = ContentUris.withAppendedId(collection, id)
                val albumArtUri = Uri.parse("content://media/external/audio/albumart/$albumId")

                val rawTitle = cursor.getString(titleCol) ?: "Unknown Title"
                val rawArtist = cursor.getString(artistCol) ?: "Unknown Artist"
                val cleanArtist = if (rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                val rawAlbum = cursor.getString(albumCol) ?: "Single"
                val cleanAlbum = if (rawAlbum == "<unknown>") "Single" else rawAlbum

                songs.add(
                    Song(
                        id = id,
                        title = rawTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        durationMs = duration,
                        contentUri = contentUri,
                        albumArtUri = albumArtUri,
                        folderName = folder,
                        filePath = path,
                        sizeBytes = cursor.getLong(sizeCol),
                        dateAddedSec = cursor.getLong(dateCol)
                    )
                )
            }
        }
        return songs
    }

    /**
     * Reads synced .lrc file located next to the audio file (same base name).
     */
    fun loadSyncedLyrics(song: Song): List<LyricLine> {
        if (song.filePath.isBlank()) return emptyList()
        return try {
            val audioFile = File(song.filePath)
            val lrcFile = File(audioFile.parentFile, audioFile.nameWithoutExtension + ".lrc")
            if (!lrcFile.exists() || !lrcFile.canRead()) return emptyList()

            val regex = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?](.*)""")
            val parsed = mutableListOf<LyricLine>()
            lrcFile.forEachLine { line ->
                val matches = regex.findAll(line).toList()
                if (matches.isNotEmpty()) {
                    val text = matches.last().groupValues[4].trim()
                    if (text.isNotEmpty()) {
                        matches.forEach { m ->
                            val min = m.groupValues[1].toLongOrNull() ?: 0L
                            val sec = m.groupValues[2].toLongOrNull() ?: 0L
                            val fracRaw = m.groupValues[3]
                            val msPart = when (fracRaw.length) {
                                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                                3 -> fracRaw.toLongOrNull() ?: 0L
                                else -> 0L
                            }
                            parsed.add(LyricLine(min * 60_000L + sec * 1000L + msPart, text))
                        }
                    }
                }
            }
            parsed.sortedBy { it.timestampMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getSongTechInfo(context: Context, song: Song): SongTechInfo {
        var bitrate = 0
        var sampleRate = 0
        var mime = "audio/mpeg"
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, song.contentUri)
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.div(1000) ?: 0
            sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull() ?: 0
            mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: "audio/mpeg"
        } catch (_: Exception) {
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
        val sizeMb = song.sizeBytes / (1024.0 * 1024.0)
        return SongTechInfo(bitrate, sampleRate, mime, sizeMb)
    }

    fun getConnectedAudioOutput(context: Context): AudioOutputDevice {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioOutputDevice("Phone Speaker", isBluetooth = false, isWired = false)

        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val bt = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        }
        if (bt != null) {
            val name = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio"
            return AudioOutputDevice(name, isBluetooth = true, isWired = false)
        }
        val wired = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        if (wired != null) {
            val name = wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired Headphones"
            return AudioOutputDevice(name, isBluetooth = false, isWired = true)
        }
        return AudioOutputDevice("Phone Speaker", isBluetooth = false, isWired = false)
    }
}
