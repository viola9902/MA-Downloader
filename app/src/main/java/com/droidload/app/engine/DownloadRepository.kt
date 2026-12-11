package com.droidload.app.engine

import com.droidload.app.model.DownloadRow
import com.droidload.app.model.QualityOption
import com.droidload.app.model.SidebarCategory
import com.droidload.app.model.SourceEngine
import com.droidload.app.model.detectDownloadSource
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object DownloadRepository {
    private val _tasks = MutableStateFlow<List<DownloadRow>>(emptyList())
    val tasks: StateFlow<List<DownloadRow>> = _tasks

    private val torrentManager = TorrentManager()

    fun addAndStartTask(
        url: String,
        quality: QualityOption,
        connectionsCount: Int,
        outputDir: File,
        onProgressUpdate: (String, Float, String) -> Unit
    ): DownloadRow {
        val engine = detectDownloadSource(url)
        val category = when {
            quality == QualityOption.TORRENT || engine == SourceEngine.TORRENT_MAGNET || engine == SourceEngine.TORRENT_FILE -> SidebarCategory.TORRENT
            quality == QualityOption.MP3_320 || engine == SourceEngine.YOUTUBE_MUSIC -> SidebarCategory.MUSIC
            else -> SidebarCategory.VIDEO
        }

        val id = UUID.randomUUID().toString()
        val row = DownloadRow(
            id = id,
            url = url,
            fileName = url.take(45),
            category = category,
            progress = 0f,
            speed = "جاري البدء..."
        )
        _tasks.value = listOf(row) + _tasks.value
        return row
    }

    suspend fun runDownload(
        row: DownloadRow,
        quality: QualityOption,
        connectionsCount: Int,
        outputDir: File
    ) = withContext(Dispatchers.IO) {
        val engine = detectDownloadSource(row.url)

        if (engine == SourceEngine.TORRENT_MAGNET || engine == SourceEngine.TORRENT_FILE || quality == QualityOption.TORRENT) {
            torrentManager.downloadMagnetOrTorrent(row.url, outputDir).collect { tp ->
                val speedMb = String.format("%.1f MB/s", tp.speedBytesPerSec / (1024f * 1024f))
                updateRow(row.id, tp.progress, speedMb, tp.name)
            }
        } else {
            val request = YoutubeDLRequest(row.url)
            request.addOption("-o", "${outputDir.absolutePath}/%(title)s.%(ext)s")
            request.addOption("--downloader", "aria2c")
            request.addOption("--downloader-args", "aria2c:-x $connectionsCount -s $connectionsCount -k 1M")

            if (quality == QualityOption.MP3_320) {
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
                request.addOption("--embed-thumbnail")
                request.addOption("--add-metadata")
            } else {
                request.addOption("-f", quality.formatCode)
                request.addOption("--merge-output-format", "mp4")
            }

            YoutubeDL.getInstance().execute(request, row.id) { progress, _, line ->
                updateRow(row.id, (progress / 100f).coerceIn(0f, 1f), "نشط (${connectionsCount}x)", null)
            }
        }
    }

    private fun updateRow(id: String, progress: Float, speed: String, newName: String?) {
        _tasks.value = _tasks.value.map {
            if (it.id == id) it.copy(
                progress = progress,
                speed = if (progress >= 1f) "مكتمل" else speed,
                fileName = newName ?: it.fileName
            ) else it
        }
    }

    fun toggleSelect(id: String) {
        _tasks.value = _tasks.value.map {
            if (it.id == id) it.copy(isSelected = !it.isSelected) else it
        }
    }

    fun toggleSelectAll(displayedIds: Set<String>) {
        val allSelected = _tasks.value.filter { it.id in displayedIds }.all { it.isSelected }
        _tasks.value = _tasks.value.map {
            if (it.id in displayedIds) it.copy(isSelected = !allSelected) else it
        }
    }

    fun stopSelected() {
        _tasks.value.filter { it.isSelected }.forEach {
            YoutubeDL.getInstance().destroyProcessById(it.id)
        }
        _tasks.value = _tasks.value.map {
            if (it.isSelected) it.copy(isDownloading = false, speed = "متوقف") else it
        }
    }

    fun deleteSelected() {
        stopSelected()
        _tasks.value = _tasks.value.filterNot { it.isSelected }
    }
}
