package com.example.offlinemp3

import android.content.ContentUris
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.nio.charset.Charset

object MusicRepository {

    data class LibraryScanResult(
        val songs: List<Song>,
        val allFolders: List<MusicFolder>
    )

    fun loadLocalLibrary(context: Context, settings: AppSettings): LibraryScanResult {
        val allSongs = mutableListOf<Song>()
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

            val minMs = settings.minDurationSeconds * 1000L
            while (cursor.moveToNext()) {
                val duration = cursor.getLong(durationCol)
                if (duration < minMs) continue

                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val path = cursor.getString(dataCol) ?: ""
                val parent = File(path).parentFile
                val folderName = parent?.name ?: "Music"
                val folderPath = parent?.absolutePath ?: folderName
                val contentUri = ContentUris.withAppendedId(collection, id)
                val albumArtUri = Uri.parse("content://media/external/audio/albumart/$albumId")

                val rawTitle = cursor.getString(titleCol) ?: "Unknown Title"
                val rawArtist = cursor.getString(artistCol) ?: "Unknown Artist"
                val cleanArtist = if (rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                val rawAlbum = cursor.getString(albumCol) ?: "Single"
                val cleanAlbum = if (rawAlbum == "<unknown>") "Single" else rawAlbum

                allSongs.add(
                    Song(
                        id = id,
                        title = rawTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        durationMs = duration,
                        contentUri = contentUri,
                        albumArtUri = albumArtUri,
                        folderName = folderName,
                        folderPath = folderPath,
                        filePath = path,
                        sizeBytes = cursor.getLong(sizeCol),
                        dateAddedSec = cursor.getLong(dateCol)
                    )
                )
            }
        }

        val allFolders = allSongs
            .groupBy { it.folderPath }
            .map { (path, list) ->
                MusicFolder(
                    path = path,
                    name = list.first().folderName,
                    songCount = list.size
                )
            }
            .sortedBy { it.name.lowercase() }

        val filteredSongs = when (settings.folderFilterMode) {
            FolderFilterMode.EXCLUDE -> {
                if (settings.excludedFolders.isEmpty()) allSongs
                else allSongs.filterNot { settings.excludedFolders.contains(it.folderPath) }
            }
            FolderFilterMode.INCLUDE -> {
                if (settings.includedFolders.isEmpty()) emptyList()
                else allSongs.filter { settings.includedFolders.contains(it.folderPath) }
            }
        }

        return LibraryScanResult(filteredSongs, allFolders)
    }

    /**
     * Multi-source offline lyrics loader:
     * 1) Direct .lrc file beside the MP3 (case-insensitive)
     * 2) Storage Access Framework (user-selected Music/Lyrics folder tree)
     * 3) MediaStore.Files query for matching .lrc files (Android 11+ safe)
     * 4) Embedded ID3v2 USLT lyrics tag inside the MP3 file itself
     */
    fun loadSyncedLyrics(context: Context, song: Song, lyricsTreeUri: String?): List<LyricLine> {
        val baseName = if (song.filePath.isNotBlank()) File(song.filePath).nameWithoutExtension else song.title
        val candidates = listOf(
            baseName,
            song.title,
            "${song.artist} - ${song.title}",
            "${song.title} - ${song.artist}"
        ).map { it.trim().lowercase() }.distinct()

        // 1. Direct filesystem lookup (works on Android <=10 or readable dirs)
        if (song.filePath.isNotBlank()) {
            try {
                val audioFile = File(song.filePath)
                val parent = audioFile.parentFile
                if (parent != null && parent.canRead()) {
                    val exact = File(parent, "$baseName.lrc")
                    if (exact.exists() && exact.canRead()) {
                        val parsed = parseLyricsText(exact.readText())
                        if (parsed.isNotEmpty()) return parsed
                    }
                    val matching = parent.listFiles()?.firstOrNull { f ->
                        f.isFile && f.extension.equals("lrc", ignoreCase = true) &&
                            candidates.contains(f.nameWithoutExtension.trim().lowercase())
                    }
                    if (matching != null && matching.canRead()) {
                        val parsed = parseLyricsText(matching.readText())
                        if (parsed.isNotEmpty()) return parsed
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 2. Storage Access Framework folder (guaranteed to bypass Scoped Storage on Android 11-16)
        if (!lyricsTreeUri.isNullOrBlank()) {
            try {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(lyricsTreeUri))
                if (root != null) {
                    val found = findLrcInDocumentTree(root, candidates, maxDepth = 3)
                    if (found != null) {
                        val text = context.contentResolver.openInputStream(found.uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                        if (!text.isNullOrBlank()) {
                            val parsed = parseLyricsText(text)
                            if (parsed.isNotEmpty()) return parsed
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 3. MediaStore.Files query for .lrc files
        try {
            val filesUri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME
            )
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%.lrc")
            context.contentResolver.query(filesUri, projection, selection, args, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameCol) ?: continue
                    val lrcBase = displayName.substringBeforeLast(".").trim().lowercase()
                    if (candidates.contains(lrcBase)) {
                        val uri = ContentUris.withAppendedId(filesUri, cursor.getLong(idCol))
                        val text = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                        if (!text.isNullOrBlank()) {
                            val parsed = parseLyricsText(text)
                            if (parsed.isNotEmpty()) return parsed
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 4. Embedded ID3v2 USLT lyrics directly inside MP3
        try {
            val embedded = readEmbeddedId3Lyrics(context, song.contentUri)
            if (!embedded.isNullOrBlank()) {
                val parsed = parseLyricsText(embedded)
                if (parsed.isNotEmpty()) return parsed
            }
        } catch (_: Exception) {
        }

        return emptyList()
    }

    private fun findLrcInDocumentTree(dir: DocumentFile, candidates: List<String>, maxDepth: Int): DocumentFile? {
        if (maxDepth < 0) return null
        val children = try { dir.listFiles() } catch (_: Exception) { return null }
        for (doc in children) {
            if (doc.isFile) {
                val name = doc.name ?: continue
                if (name.endsWith(".lrc", ignoreCase = true)) {
                    val base = name.substringBeforeLast(".").trim().lowercase()
                    if (candidates.contains(base)) return doc
                }
            }
        }
        if (maxDepth > 0) {
            for (doc in children) {
                if (doc.isDirectory) {
                    val nested = findLrcInDocumentTree(doc, candidates, maxDepth - 1)
                    if (nested != null) return nested
                }
            }
        }
        return null
    }

    private fun parseLyricsText(rawText: String): List<LyricLine> {
        val textClean = rawText.removePrefix("\uFEFF")
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")
        val synced = mutableListOf<LyricLine>()

        textClean.lineSequence().forEach { line ->
            val matches = regex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val lyricText = matches.last().groupValues[4].trim()
                if (lyricText.isNotEmpty()) {
                    matches.forEach { m ->
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val msPart = when (fracRaw.length) {
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            3 -> fracRaw.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        synced.add(LyricLine(min * 60_000L + sec * 1000L + msPart, lyricText, isSynced = true))
                    }
                }
            }
        }

        if (synced.isNotEmpty()) return synced.sortedBy { it.timestampMs }

        // Fallback: plain unsynced lyrics (skip metadata tags like [ar:...])
        val plain = textClean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !(it.startsWith("[") && it.endsWith("]")) }
            .mapIndexed { idx, line -> LyricLine(idx * 4000L, line, isSynced = false) }
            .toList()
        return plain
    }

    /**
     * Lightweight ID3v2 USLT (Unsynchronized Lyrics) reader.
     */
    private fun readEmbeddedId3Lyrics(context: Context, uri: Uri): String? {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val header = ByteArray(10)
            if (stream.read(header) != 10) return null
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                return null
            }
            val majorVersion = header[3].toInt() and 0xFF
            val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                ((header[7].toInt() and 0x7F) shl 14) or
                ((header[8].toInt() and 0x7F) shl 7) or
                (header[9].toInt() and 0x7F)

            val maxRead = tagSize.coerceAtMost(2 * 1024 * 1024) // cap at 2MB
            val tagBytes = ByteArray(maxRead)
            var totalRead = 0
            while (totalRead < maxRead) {
                val r = stream.read(tagBytes, totalRead, maxRead - totalRead)
                if (r <= 0) break
                totalRead += r
            }

            var pos = 0
            while (pos + 10 <= totalRead) {
                val frameId = String(tagBytes, pos, 4, Charsets.ISO_8859_1)
                if (frameId[0] == '\u0000') break
                val frameSize = if (majorVersion >= 4) {
                    ((tagBytes[pos + 4].toInt() and 0x7F) shl 21) or
                        ((tagBytes[pos + 5].toInt() and 0x7F) shl 14) or
                        ((tagBytes[pos + 6].toInt() and 0x7F) shl 7) or
                        (tagBytes[pos + 7].toInt() and 0x7F)
                } else {
                    ((tagBytes[pos + 4].toInt() and 0xFF) shl 24) or
                        ((tagBytes[pos + 5].toInt() and 0xFF) shl 16) or
                        ((tagBytes[pos + 6].toInt() and 0xFF) shl 8) or
                        (tagBytes[pos + 7].toInt() and 0xFF)
                }
                if (frameSize <= 0 || pos + 10 + frameSize > totalRead) break

                if (frameId == "USLT") {
                    val start = pos + 10
                    val encoding = tagBytes[start].toInt() and 0xFF
                    // Skip encoding (1) + language (3)
                    var cursor = start + 4
                    val end = start + frameSize
                    val charset: Charset = when (encoding) {
                        1 -> Charsets.UTF_16
                        2 -> Charsets.UTF_16BE
                        3 -> Charsets.UTF_8
                        else -> Charsets.ISO_8859_1
                    }
                    // Skip content descriptor (null-terminated)
                    if (encoding == 1 || encoding == 2) {
                        while (cursor + 1 < end) {
                            if (tagBytes[cursor] == 0.toByte() && tagBytes[cursor + 1] == 0.toByte()) {
                                cursor += 2
                                break
                            }
                            cursor += 2
                        }
                    } else {
                        while (cursor < end) {
                            if (tagBytes[cursor] == 0.toByte()) {
                                cursor += 1
                                break
                            }
                            cursor += 1
                        }
                    }
                    if (cursor < end) {
                        return String(tagBytes, cursor, end - cursor, charset).trim()
                    }
                }
                pos += 10 + frameSize
            }
        }
        return null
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
