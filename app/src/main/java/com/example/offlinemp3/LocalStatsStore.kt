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
                UserPlaylist(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    songIds = ids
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

    fun addSongToPlaylist(playlistId: String, songId: Long): List<UserPlaylist> {
        val updated = getPlaylists().map { p ->
            if (p.id == playlistId && !p.songIds.contains(songId)) {
                p.copy(songIds = p.songIds + songId)
            } else p
        }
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
        return AppSettings(
            showLyricsPreview = prefs.getBoolean("show_lyrics_preview", true),
            highBlurBackdrop = prefs.getBoolean("high_blur_backdrop", true),
            minDurationSeconds = prefs.getInt("min_duration_sec", 10),
            autoPlayQueue = prefs.getBoolean("autoplay_queue", true),
            folderFilterMode = mode,
            excludedFolders = prefs.getStringSet("excluded_folders", emptySet())?.toSet() ?: emptySet(),
            includedFolders = prefs.getStringSet("included_folders", emptySet())?.toSet() ?: emptySet(),
            lyricsTreeUri = prefs.getString("lyrics_tree_uri", null)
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
            .apply()
    }
}
