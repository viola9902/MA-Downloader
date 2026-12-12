package com.droidload.app.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.droidload.app.model.*
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

object DownloadRepository {
    private const val TAG = "DroidLoadRepo"

    private val _tasks = MutableStateFlow<List<DownloadRow>>(emptyList())
    val tasks: StateFlow<List<DownloadRow>> = _tasks

    private val torrentManager = TorrentManager()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val ytDlpUpdatedThisSession = AtomicBoolean(false)

    private val speedRegex = Regex("""at\s+([\d.]+\s*[KMG]i?B/s)""")
    private val sizeRegex = Regex("""of\s+~?\s*([\d.]+\s*[KMG]i?B)""")
    private val destRegex = Regex("""Destination:\s+(.+)""")

    fun addTask(url: String, quality: QualityOption, customFileName: String, saveTreeUri: String?): DownloadRow {
        val engine = detectDownloadSource(url)
        val category = when (quality) {
            QualityOption.TORRENT -> SidebarCategory.TORRENT
            QualityOption.MP3_320 -> SidebarCategory.MUSIC
            QualityOption.DIRECT -> detectCategoryFromUrl(url)
            else -> if (engine == SourceEngine.YOUTUBE_MUSIC) SidebarCategory.MUSIC else SidebarCategory.VIDEO
        }

        val initialName = customFileName.trim().ifBlank {
            url.substringBefore("?").substringAfterLast("/").ifBlank { url.take(40) }
        }

        val id = UUID.randomUUID().toString()
        val row = DownloadRow(
            id = id,
            url = url,
            fileName = initialName,
            category = category,
            quality = quality,
            customFileName = customFileName.trim(),
            saveTreeUri = saveTreeUri,
            size = "...",
            progress = 0f,
            speed = "جاري الاتصال..."
        )
        _tasks.value = listOf(row) + _tasks.value
        return row
    }

    fun getTaskById(id: String): DownloadRow? = _tasks.value.find { it.id == id }

    private suspend fun ensureYoutubeDlUpdated(context: Context, taskId: String) {
        if (ytDlpUpdatedThisSession.compareAndSet(false, true)) {
            updateRow(taskId, 0f, "تحديث محرك اليوتيوب...", null, null, isDownloading = true, isPaused = false)
            val result = withTimeoutOrNull(25_000L) {
                runCatching {
                    val status = YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext)
                    Log.i(TAG, "YoutubeDL update status: $status")
                }.onFailure { err ->
                    Log.w(TAG, "YoutubeDL update failed (continuing with bundled version)", err)
                }
            }
            if (result == null) {
                Log.w(TAG, "YoutubeDL update timed out (continuing with bundled version)")
            }
            updateRow(taskId, 0f, "جاري الاتصال...", null, null, isDownloading = true, isPaused = false)
        }
    }

    suspend fun runDownload(
        context: Context,
        row: DownloadRow,
        connectionsCount: Int
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val tempDir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "job_${row.id}")
        if (!tempDir.exists() && !tempDir.mkdirs()) {
            val msg = "تعذر إنشاء مجلد مؤقت"
            Log.e(TAG, "$msg: ${tempDir.absolutePath}")
            updateRow(row.id, 0f, msg, null, null, isDownloading = false, isPaused = false)
            return@withContext
        }

        val job = coroutineContext[Job]
        if (job != null) activeJobs[row.id] = job

        updateRow(row.id, row.progress, "جاري الاتصال...", null, null, isDownloading = true, isPaused = false)

        try {
            val engine = detectDownloadSource(row.url)
            Log.d(TAG, "Starting task=${row.id}, engine=$engine, quality=${row.quality}, url=${row.url}")

            if (engine == SourceEngine.TORRENT_MAGNET || engine == SourceEngine.TORRENT_FILE || row.quality == QualityOption.TORRENT) {
                torrentManager.downloadMagnetOrTorrent(row.url, tempDir).collect { tp ->
                    updateRow(row.id, tp.progress, formatSpeed(tp.speedBytesPerSec), null, tp.name)
                }
            } else if (engine == SourceEngine.DIRECT_HTTP || row.quality == QualityOption.DIRECT) {
                DirectHttpDownloader.download(row.url, tempDir, connectionsCount) { name, prog, speedBytes, totalBytes ->
                    val sizeText = if (totalBytes > 0) String.format("%.1f MB", totalBytes / (1024f * 1024f)) else "..."
                    val displayName = if (row.customFileName.isNotBlank()) row.customFileName else name
                    updateRow(row.id, prog, formatSpeed(speedBytes), sizeText, displayName)
                }
            } else {
                ensureYoutubeDlUpdated(appContext, row.id)

                val templateName = if (row.customFileName.isNotBlank()) {
                    "${row.customFileName}.%(ext)s"
                } else {
                    "%(title)s.%(ext)s"
                }

                val request = YoutubeDLRequest(row.url)
                request.addOption("-o", "${tempDir.absolutePath}/$templateName")
                request.addOption("--newline")
                request.addOption("--no-mtime")
                request.addOption("--continue")
                request.addOption("--no-check-certificate")
                request.addOption("--extractor-args", "youtube:player_client=android,web")
                request.addOption("--concurrent-fragments", connectionsCount.toString())

                if (row.quality == QualityOption.MP3_320 || engine == SourceEngine.YOUTUBE_MUSIC) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                    request.addOption("--audio-quality", "0")
                    request.addOption("--embed-thumbnail")
                    request.addOption("--add-metadata")
                } else {
                    request.addOption("-f", row.quality.formatCode)
                    request.addOption("--merge-output-format", "mp4")
                }

                YoutubeDL.getInstance().execute(request, row.id) { progress, _, line ->
                    if (line.isNotBlank()) {
                        Log.d(TAG, "[yt-dlp:${row.id}] $line")
                    }
                    val parsedDest = destRegex.find(line)?.groupValues?.get(1)?.let { File(it).name }
                    val parsedSpeed = speedRegex.find(line)?.groupValues?.get(1)
                        ?.replace("KiB", "KB")?.replace("MiB", "MB")?.replace("GiB", "GB")
                        ?: if (progress > 0f) "جاري المعالجة..." else "جاري الاتصال..."
                    val parsedSize = sizeRegex.find(line)?.groupValues?.get(1)
                        ?.replace("KiB", "KB")?.replace("MiB", "MB")?.replace("GiB", "GB")

                    val titleUpdate = if (row.customFileName.isBlank()) parsedDest else null
                    updateRow(row.id, (progress / 100f).coerceIn(0f, 1f), parsedSpeed, parsedSize, titleUpdate)
                }
            }

            moveFilesToDestination(appContext, tempDir, row.customFileName, row.saveTreeUri)
            tempDir.deleteRecursively()
            updateRow(row.id, 1f, "مكتمل", null, null, isDownloading = false, isPaused = false)
        } catch (e: CancellationException) {
            Log.i(TAG, "Task ${row.id} cancelled/paused")
            updateRow(row.id, getTaskById(row.id)?.progress ?: row.progress, "متوقف مؤقتاً", null, null, isDownloading = false, isPaused = true)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Download failed for task=${row.id}, url=${row.url}", e)
            val current = getTaskById(row.id)
            if (current?.isPaused == true) {
                updateRow(row.id, current.progress, "متوقف مؤقتاً", null, null, isDownloading = false, isPaused = true)
            } else {
                val rawDetail = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: e.message?.takeIf { it.isNotBlank() }
                    ?: e::class.simpleName
                    ?: "خطأ غير معروف"
                val errDisplay = "خطأ: $rawDetail"
                updateRow(row.id, 0f, errDisplay, null, null, isDownloading = false, isPaused = false)
            }
        } finally {
            activeJobs.remove(row.id)
        }
    }

    private fun moveFilesToDestination(context: Context, sourceDir: File, customName: String, saveTreeUri: String?) {
        val files = sourceDir.listFiles() ?: return
        for (file in files) {
            if (!file.isFile || file.name == "temp.torrent" || file.name.endsWith(".part")) continue
            val ext = file.extension
            val finalName = if (customName.isNotBlank() && ext.isNotBlank() && !customName.endsWith(".$ext", true)) {
                "$customName.$ext"
            } else if (customName.isNotBlank()) {
                customName
            } else {
                file.name
            }

            if (saveTreeUri != null) {
                val treeDoc = DocumentFile.fromTreeUri(context, Uri.parse(saveTreeUri))
                val targetDoc = treeDoc?.createFile("application/octet-stream", finalName)
                if (targetDoc != null) {
                    context.contentResolver.openOutputStream(targetDoc.uri)?.use { out ->
                        file.inputStream().use { input -> input.copyTo(out) }
                    }
                    continue
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, finalName)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MA_Downloader")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    context.contentResolver.openOutputStream(it)?.use { out ->
                        file.inputStream().use { input -> input.copyTo(out) }
                    }
                }
            } else {
                val destDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MA_Downloader")
                destDir.mkdirs()
                file.copyTo(File(destDir, finalName), overwrite = true)
            }
        }
    }

    private fun formatSpeed(bytesPerSec: Int): String {
        val kb = bytesPerSec / 1024f
        return if (kb >= 1024f) String.format("%.1f MB/s", kb / 1024f)
        else String.format("%.0f KB/s", kb)
    }

    private fun updateRow(
        id: String,
        progress: Float,
        speed: String,
        size: String?,
        newName: String?,
        isDownloading: Boolean? = null,
        isPaused: Boolean? = null
    ) {
        _tasks.value = _tasks.value.map {
            if (it.id == id) it.copy(
                progress = progress,
                speed = speed,
                size = size ?: it.size,
                fileName = newName ?: it.fileName,
                isDownloading = isDownloading ?: it.isDownloading,
                isPaused = isPaused ?: it.isPaused
            ) else it
        }
    }

    fun toggleSelect(id: String) {
        _tasks.value = _tasks.value.map { if (it.id == id) it.copy(isSelected = !it.isSelected) else it }
    }

    fun toggleSelectAll(displayedIds: Set<String>) {
        val allSelected = _tasks.value.filter { it.id in displayedIds }.all { it.isSelected }
        _tasks.value = _tasks.value.map { if (it.id in displayedIds) it.copy(isSelected = !allSelected) else it }
    }

    fun pauseSelected() {
        val selected = _tasks.value.filter { it.isSelected && it.isDownloading }
        selected.forEach { row ->
            _tasks.value = _tasks.value.map {
                if (it.id == row.id) it.copy(isDownloading = false, isPaused = true, speed = "متوقف مؤقتاً") else it
            }
            YoutubeDL.getInstance().destroyProcessById(row.id)
            activeJobs[row.id]?.cancel()
        }
    }

    fun deleteSelected(context: Context) {
        val selected = _tasks.value.filter { it.isSelected }
        selected.forEach { row ->
            YoutubeDL.getInstance().destroyProcessById(row.id)
            activeJobs[row.id]?.cancel()
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "job_${row.id}").deleteRecursively()
        }
        _tasks.value = _tasks.value.filterNot { it.isSelected }
    }

    fun getSelectedPausedIds(): List<String> {
        return _tasks.value.filter { it.isSelected && it.isPaused }.map { it.id }
    }
}
