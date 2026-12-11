package com.droidload.app.engine

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.libtorrent4j.AlertListener
import org.libtorrent4j.SessionManager
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.TorrentFinishedAlert
import java.io.File
import java.net.URL

data class TorrentProgress(
    val name: String,
    val progress: Float,
    val speedBytesPerSec: Int,
    val seeds: Int,
    val isFinished: Boolean
)

class TorrentManager {
    private val session = SessionManager()

    fun startSession() {
        if (!session.isRunning) {
            session.start()
        }
    }

    fun downloadMagnetOrTorrent(
        source: String,
        saveDir: File
    ): Flow<TorrentProgress> = flow {
        startSession()
        var isDone = false

        session.addListener(object : AlertListener {
            override fun types() = intArrayOf(AlertType.TORRENT_FINISHED.swig())
            override fun alert(alert: Alert<*>) {
                if (alert is TorrentFinishedAlert) isDone = true
            }
        })

        val torrentInfo: TorrentInfo? = when {
            source.startsWith("magnet:", ignoreCase = true) -> {
                val data = session.fetchMagnet(source, 30, saveDir)
                if (data != null) TorrentInfo.bdecode(data) else null
            }
            source.startsWith("http", ignoreCase = true) -> {
                val tempTorrent = File(saveDir, "temp.torrent")
                URL(source).openStream().use { input ->
                    tempTorrent.outputStream().use { out -> input.copyTo(out) }
                }
                TorrentInfo(tempTorrent)
            }
            else -> TorrentInfo(File(source))
        }

        if (torrentInfo == null) return@flow

        session.download(torrentInfo, saveDir)
        val infoHash = torrentInfo.infoHash()

        while (!isDone) {
            val status = session.find(infoHash)?.status()
            val rate = session.stats().downloadRate().toInt()
            emit(
                TorrentProgress(
                    name = torrentInfo.name(),
                    progress = status?.progress() ?: 0f,
                    speedBytesPerSec = rate,
                    seeds = status?.numSeeds() ?: 0,
                    isFinished = status?.isFinished ?: false
                )
            )
            if (status?.isFinished == true) isDone = true
            delay(1000)
        }
    }

    fun stopSession() {
        if (session.isRunning) session.stop()
    }
}
