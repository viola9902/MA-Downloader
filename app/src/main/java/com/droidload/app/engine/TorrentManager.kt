package com.droidload.app.engine

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.libtorrent4j.AlertListener
import org.libtorrent4j.SessionManager
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.TorrentFinishedAlert
import java.io.File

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

        if (source.startsWith("magnet:", ignoreCase = true)) {
            session.download(source, saveDir, TorrentFlags.SEQUENTIAL_MODE)
        } else {
            val torrentInfo = TorrentInfo(File(source))
            session.download(torrentInfo, saveDir)
        }

        while (!isDone) {
            val handles = session.stats()
            val rate = handles.downloadRate().toInt()
            emit(
                TorrentProgress(
                    name = if (source.startsWith("magnet:", true)) "Magnet Download" else File(source).name,
                    progress = 0.0f,
                    speedBytesPerSec = rate,
                    seeds = 0,
                    isFinished = isDone
                )
            )
            delay(1000)
        }
    }

    fun stopSession() {
        if (session.isRunning) session.stop()
    }
}
