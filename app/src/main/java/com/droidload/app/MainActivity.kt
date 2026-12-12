package com.droidload.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.droidload.app.engine.DownloadRepository
import com.droidload.app.engine.DownloadService
import com.droidload.app.model.SidebarCategory
import com.droidload.app.ui.AddDownloadDialog
import com.droidload.app.ui.DarkUnifiedDownloaderScreen
import com.droidload.app.ui.ExtensibleSettingsDialog

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val tasks by DownloadRepository.tasks.collectAsState()
            var selectedCategory by remember { mutableStateOf(SidebarCategory.ALL) }
            var connectionsCount by remember { mutableIntStateOf(16) }
            var showAddDialog by remember { mutableStateOf(false) }
            var showSettingsDialog by remember { mutableStateOf(false) }

            DarkUnifiedDownloaderScreen(
                tasks = tasks,
                selectedCategory = selectedCategory,
                onSelectCategory = { selectedCategory = it },
                onAddClick = { showAddDialog = true },
                onPauseClick = { DownloadRepository.pauseSelected() },
                onResumeClick = {
                    DownloadRepository.getSelectedPausedIds().forEach { resumeId ->
                        val intent = Intent(this@MainActivity, DownloadService::class.java).apply {
                            putExtra("resumeId", resumeId)
                            putExtra("connections", connectionsCount)
                        }
                        ContextCompat.startForegroundService(this@MainActivity, intent)
                    }
                },
                onDeleteClick = { DownloadRepository.deleteSelected(this@MainActivity) },
                onScheduleClick = { /* WorkManager scheduling hook */ },
                onSettingsClick = { showSettingsDialog = true },
                onToggleSelectAll = { ids -> DownloadRepository.toggleSelectAll(ids) },
                onToggleRow = { id -> DownloadRepository.toggleSelect(id) }
            )

            if (showAddDialog) {
                AddDownloadDialog(
                    connectionsCount = connectionsCount,
                    onDismiss = { showAddDialog = false },
                    onConfirmDownload = { url, quality, customFileName, saveTreeUri ->
                        showAddDialog = false
                        val intent = Intent(this@MainActivity, DownloadService::class.java).apply {
                            putExtra("url", url)
                            putExtra("quality", quality.name)
                            putExtra("customFileName", customFileName)
                            putExtra("saveTreeUri", saveTreeUri)
                            putExtra("connections", connectionsCount)
                        }
                        ContextCompat.startForegroundService(this@MainActivity, intent)
                    }
                )
            }

            if (showSettingsDialog) {
                ExtensibleSettingsDialog(
                    connectionsCount = connectionsCount,
                    onConnectionsChange = { connectionsCount = it },
                    onDismiss = { showSettingsDialog = false }
                )
            }
        }
    }
}
