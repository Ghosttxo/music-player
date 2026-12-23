package com.example.offlinemp3

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LocalStatsStore(context: Context) {
    private val prefs = context.getSharedPreferences("offline_mp3_store", Context.MODE_PRIVATE)

    fun getFavorites(): Set<Long> {
        val raw = prefs.getStringSet("favorites", emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun toggleFavorite(songId: Long): Set<Long> {
        val current = getFavorites().toMutableSet()
        if (!current.add(songId)) current.remove(songId)
        prefs.edit().putStringSet("favorites", current.map { it.toString() }.toSet()).apply()
        return current
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString("recent_searches", "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }
    }

    fun saveRecentSearches(items: List<String>) {
        prefs.edit().putString("recent_searches", items.take(10).joinToString("\n")).apply()
    }

    fun getRecentlyPlayedIds(): List<Long> {
        val raw = prefs.getString("recent_played_ids", "") ?: ""
        return raw.split(",").mapNotNull { it.toLongOrNull() }
    }

    fun recordPlay(songId: Long, durationListenedMs: Long = 0L) {
        val updated = (listOf(songId) + getRecentlyPlayedIds()).distinct().take(30)
        val totalPlays = prefs.getInt("total_plays", 0) + 1
        val totalMs = prefs.getLong("total_listened_ms", 0L) + durationListenedMs.coerceAtLeast(0L)
        prefs.edit()
            .putString("recent_played_ids", updated.joinToString(","))
            .putInt("total_plays", totalPlays)
            .putLong("total_listened_ms", totalMs)
            .apply()
    }

    fun addListenedMs(deltaMs: Long) {
        if (deltaMs <= 0L) return
        val totalMs = prefs.getLong("total_listened_ms", 0L) + deltaMs
        prefs.edit().putLong("total_listened_ms", totalMs).apply()
    }

    fun getTotalPlays(): Int = prefs.getInt("total_plays", 0)

    fun getTotalListenedMinutes(): Long = prefs.getLong("total_listened_ms", 0L) / 60_000L

    fun getPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString("playlists_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val idsArr = obj.optJSONArray("songIds") ?: JSONArray()
                val ids = (0 until idsArr.length()).map { j -> idsArr.getLong(j) }
                val cover = obj.optString("coverUri", "").takeIf { it.isNotBlank() }
                UserPlaylist(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    songIds = ids,
                    coverUri = cover
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePlaylists(playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { p ->
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("songIds", JSONArray(p.songIds))
            if (!p.coverUri.isNullOrBlank()) {
                obj.put("coverUri", p.coverUri)
            }
            arr.put(obj)
        }
        prefs.edit().putString("playlists_json", arr.toString()).apply()
    }

    fun createPlaylist(name: String, initialSongId: Long? = null): List<UserPlaylist> {
        val current = getPlaylists().toMutableList()
        val songs = if (initialSongId != null) listOf(initialSongId) else emptyList()
        current.add(0, UserPlaylist(UUID.randomUUID().toString(), name.trim(), songs))
        savePlaylists(current)
        return current
    }

    fun renamePlaylist(playlistId: String, newName: String): List<UserPlaylist> {
        val clean = newName.trim()
        if (clean.isEmpty()) return getPlaylists()
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId) p.copy(name = clean) else p
        }
        savePlaylists(updated)
        return updated
    }

    fun updatePlaylistCover(playlistId: String, coverUri: String?): List<UserPlaylist> {
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId) p.copy(coverUri = coverUri) else p
        }
        savePlaylists(updated)
        return updated
    }

    fun addSongToPlaylist(playlistId: String, songId: Long): List<UserPlaylist> {
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId && !p.songIds.contains(songId)) {
                p.copy(songIds = p.songIds + songId)
            } else p
        }
        savePlaylists(updated)
        return updated
    }

    fun setPlaylistSongs(playlistId: String, songIds: List<Long>): List<UserPlaylist> {
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId) p.copy(songIds = songIds.distinct()) else p
        }
        savePlaylists(updated)
        return updated
    }

    fun removeSongFromPlaylist(playlistId: String, songId: Long): List<UserPlaylist> {
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId) p.copy(songIds = p.songIds.filterNot { it == songId }) else p
        }
        savePlaylists(updated)
        return updated
    }

    fun deletePlaylist(playlistId: String): List<UserPlaylist> {
        val updated = getPlaylists().filterNot { it.id == playlistId }
        savePlaylists(updated)
        return updated
    }

    fun getSettings(): AppSettings {
        val modeName = prefs.getString("folder_filter_mode", FolderFilterMode.EXCLUDE.name)
        val mode = try {
            FolderFilterMode.valueOf(modeName ?: FolderFilterMode.EXCLUDE.name)
        } catch (_: Exception) {
            FolderFilterMode.EXCLUDE
        }
        val sortName = prefs.getString("song_sort_order", SongSortOrder.DATE_ADDED.name)
        val sortOrder = try {
            SongSortOrder.valueOf(sortName ?: SongSortOrder.DATE_ADDED.name)
        } catch (_: Exception) {
            SongSortOrder.DATE_ADDED
        }
        return AppSettings(
            showLyricsPreview = prefs.getBoolean("show_lyrics_preview", true),
            highBlurBackdrop = prefs.getBoolean("high_blur_backdrop", true),
            minDurationSeconds = prefs.getInt("min_duration_sec", 10),
            autoPlayQueue = prefs.getBoolean("autoplay_queue", true),
            folderFilterMode = mode,
            excludedFolders = prefs.getStringSet("excluded_folders", emptySet())?.toSet() ?: emptySet(),
            includedFolders = prefs.getStringSet("included_folders", emptySet())?.toSet() ?: emptySet(),
            lyricsTreeUri = prefs.getString("lyrics_tree_uri", null),
            crossfadeEnabled = prefs.getBoolean("crossfade_enabled", false),
            crossfadeSeconds = prefs.getInt("crossfade_seconds", 5).coerceIn(1, 10),
            gaplessPlayback = prefs.getBoolean("gapless_playback", true),
            playbackSpeed = prefs.getFloat("playback_speed", 1.0f).coerceIn(0.5f, 2.0f),
            keepScreenOnNowPlaying = prefs.getBoolean("keep_screen_on_now_playing", false),
            resumeOnHeadsetConnect = prefs.getBoolean("resume_on_headset_connect", false),
            showAlbumArtOnHome = prefs.getBoolean("show_album_art_on_home", true),
            sortOrder = sortOrder,
            playerBackgroundStyle = prefs.getInt("player_background_style", 0).coerceIn(0, 3),
            liquidGlassEnabled = prefs.getBoolean("liquid_glass_enabled", false)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean("show_lyrics_preview", settings.showLyricsPreview)
            .putBoolean("high_blur_backdrop", settings.highBlurBackdrop)
            .putInt("min_duration_sec", settings.minDurationSeconds)
            .putBoolean("autoplay_queue", settings.autoPlayQueue)
            .putString("folder_filter_mode", settings.folderFilterMode.name)
            .putStringSet("excluded_folders", settings.excludedFolders)
            .putStringSet("included_folders", settings.includedFolders)
            .putString("lyrics_tree_uri", settings.lyricsTreeUri)
            .putBoolean("crossfade_enabled", settings.crossfadeEnabled)
            .putInt("crossfade_seconds", settings.crossfadeSeconds.coerceIn(1, 10))
            .putBoolean("gapless_playback", settings.gaplessPlayback)
            .putFloat("playback_speed", settings.playbackSpeed.coerceIn(0.5f, 2.0f))
            .putBoolean("keep_screen_on_now_playing", settings.keepScreenOnNowPlaying)
            .putBoolean("resume_on_headset_connect", settings.resumeOnHeadsetConnect)
            .putBoolean("show_album_art_on_home", settings.showAlbumArtOnHome)
            .putString("song_sort_order", settings.sortOrder.name)
            .putInt("player_background_style", settings.playerBackgroundStyle.coerceIn(0, 3))
            .putBoolean("liquid_glass_enabled", settings.liquidGlassEnabled)
            .apply()
    }
}
