package com.droidload.app.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class SidebarCategory(val title: String, val icon: ImageVector, val color: Color) {
    ALL("All Downloads", Icons.Rounded.Download, Color(0xFF6366F1)),
    COMPRESSED("Compressed", Icons.Rounded.FolderZip, Color(0xFFF59E0B)),
    PROGRAMS("Programs", Icons.Rounded.Apps, Color(0xFF3B82F6)),
    TORRENT("Torrent", Icons.Rounded.Hub, Color(0xFF10B981)),
    MUSIC("Music", Icons.Rounded.MusicNote, Color(0xFFFF0055)),
    VIDEO("Video", Icons.Rounded.Movie, Color(0xFFEF4444))
}

enum class QualityOption(val label: String, val formatCode: String) {
    MP4_1080("فيديو MP4 • 1080p", "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]"),
    MP4_720("فيديو MP4 • 720p", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]"),
    MP3_320("صوت MP3 • 320kbps", "mp3"),
    TORRENT("تورنت / Magnet URL", "torrent"),
    DIRECT("تحميل ملف مباشر (MP4/MP3/ZIP/APK)", "direct")
}

enum class SourceEngine {
    YOUTUBE_VIDEO, YOUTUBE_MUSIC, TORRENT_MAGNET, TORRENT_FILE, DIRECT_HTTP
}

data class DownloadRow(
    val id: String,
    val url: String,
    val fileName: String,
    val category: SidebarCategory,
    val quality: QualityOption = QualityOption.MP4_1080,
    val customFileName: String = "",
    val saveTreeUri: String? = null,
    val size: String = "...",
    val progress: Float = 0f,
    val speed: String = "في الانتظار",
    val isSelected: Boolean = false,
    val isDownloading: Boolean = true,
    val isPaused: Boolean = false
)

fun detectDownloadSource(input: String): SourceEngine {
    val trimmed = input.trim()
    val cleanUrl = trimmed.substringBefore("?").lowercase()
    return when {
        trimmed.startsWith("magnet:", ignoreCase = true) -> SourceEngine.TORRENT_MAGNET
        cleanUrl.endsWith(".torrent") -> SourceEngine.TORRENT_FILE
        trimmed.contains("music.youtube.com", ignoreCase = true) -> SourceEngine.YOUTUBE_MUSIC
        trimmed.contains("youtube.com", ignoreCase = true) || trimmed.contains("youtu.be", ignoreCase = true) -> SourceEngine.YOUTUBE_VIDEO
        else -> SourceEngine.DIRECT_HTTP
    }
}

fun detectCategoryFromUrl(url: String): SidebarCategory {
    val clean = url.substringBefore("?").lowercase()
    return when {
        url.startsWith("magnet:", true) || clean.endsWith(".torrent") -> SidebarCategory.TORRENT
        clean.endsWith(".zip") || clean.endsWith(".rar") || clean.endsWith(".7z") -> SidebarCategory.COMPRESSED
        clean.endsWith(".apk") || clean.endsWith(".exe") -> SidebarCategory.PROGRAMS
        clean.endsWith(".mp3") || clean.endsWith(".flac") || clean.endsWith(".m4a") || url.contains("music.youtube.com", true) -> SidebarCategory.MUSIC
        else -> SidebarCategory.VIDEO
    }
}
