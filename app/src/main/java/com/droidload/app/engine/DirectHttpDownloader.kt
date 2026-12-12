package com.droidload.app.engine

import kotlinx.coroutines.*
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

object DirectHttpDownloader {

    suspend fun download(
        fileUrl: String,
        outputDir: File,
        connectionsCount: Int,
        onProgress: (fileName: String, progress: Float, speedBytesPerSec: Int, totalSizeBytes: Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val url = URL(fileUrl)
        val probeConn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=0-0")
            setRequestProperty("User-Agent", "Mozilla/5.0")
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 15000
        }

        val contentRange = probeConn.getHeaderField("Content-Range")
        var totalSize = if (contentRange != null && contentRange.contains("/")) {
            contentRange.substringAfterLast("/").toLongOrNull() ?: -1L
        } else {
            probeConn.contentLengthLong
        }
        val acceptRanges = probeConn.responseCode == 206 ||
            probeConn.getHeaderField("Accept-Ranges")?.contains("bytes", true) == true
        val fileName = extractFileName(fileUrl, probeConn.getHeaderField("Content-Disposition"))
        probeConn.disconnect()

        val outFile = File(outputDir, fileName)
        val existingBytes = if (outFile.exists()) outFile.length() else 0L
        val downloadedBytes = AtomicLong(existingBytes)
        val startTime = System.currentTimeMillis()

        val progressJob = launch {
            var lastBytes = existingBytes
            var lastTime = startTime
            while (isActive) {
                delay(800)
                val now = System.currentTimeMillis()
                val current = downloadedBytes.get()
                val dt = ((now - lastTime).coerceAtLeast(1)) / 1000f
                val speed = ((current - lastBytes) / dt).toInt().coerceAtLeast(0)
                val prog = if (totalSize > 0) (current.toFloat() / totalSize).coerceIn(0f, 1f) else 0f
                onProgress(fileName, prog, speed, totalSize)
                lastBytes = current
                lastTime = now
            }
        }

        try {
            if (existingBytes > 0 && acceptRanges && totalSize > existingBytes) {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    setRequestProperty("Range", "bytes=$existingBytes-${totalSize - 1}")
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 15000
                }
                conn.inputStream.use { input ->
                    RandomAccessFile(outFile, "rw").use { raf ->
                        raf.seek(existingBytes)
                        val buffer = ByteArray(16 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloadedBytes.addAndGet(read.toLong())
                        }
                    }
                }
                conn.disconnect()
            } else if (totalSize > 0 && acceptRanges && connectionsCount > 1) {
                RandomAccessFile(outFile, "rw").use { it.setLength(totalSize) }
                val parts = connectionsCount.coerceIn(1, 16)
                val chunkSize = totalSize / parts

                coroutineScope {
                    for (i in 0 until parts) {
                        val start = i * chunkSize
                        val end = if (i == parts - 1) totalSize - 1 else (start + chunkSize - 1)
                        launch(Dispatchers.IO) {
                            val conn = (url.openConnection() as HttpURLConnection).apply {
                                setRequestProperty("Range", "bytes=$start-$end")
                                setRequestProperty("User-Agent", "Mozilla/5.0")
                                instanceFollowRedirects = true
                                connectTimeout = 15000
                                readTimeout = 15000
                            }
                            conn.inputStream.use { input ->
                                RandomAccessFile(outFile, "rw").use { raf ->
                                    raf.seek(start)
                                    val buffer = ByteArray(16 * 1024)
                                    while (isActive) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        raf.write(buffer, 0, read)
                                        downloadedBytes.addAndGet(read.toLong())
                                    }
                                }
                            }
                            conn.disconnect()
                        }
                    }
                }
            } else {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 15000
                }
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes.addAndGet(read.toLong())
                        }
                    }
                }
                conn.disconnect()
            }
            if (isActive) onProgress(fileName, 1f, 0, totalSize)
        } finally {
            progressJob.cancel()
        }
    }

    private fun extractFileName(rawUrl: String, contentDisposition: String?): String {
        contentDisposition?.let {
            val match = Regex("""filename="?([^";]+)"?""").find(it)
            if (match != null) return match.groupValues[1]
        }
        val cleanPath = rawUrl.substringBefore("?").substringAfterLast("/")
        return if (cleanPath.contains(".")) cleanPath else "download_${System.currentTimeMillis()}.bin"
    }
}
