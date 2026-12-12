package com.droidload.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidload.app.model.DownloadRow
import com.droidload.app.model.QualityOption
import com.droidload.app.model.SidebarCategory

@Composable
fun DarkUnifiedDownloaderScreen(
    tasks: List<DownloadRow>,
    selectedCategory: SidebarCategory,
    onSelectCategory: (SidebarCategory) -> Unit,
    onAddClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onScheduleClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onToggleSelectAll: (Set<String>) -> Unit,
    onToggleRow: (String) -> Unit
) {
    val darkBg = Color(0xFF070A12)
    val surfaceDark = Color(0xFF0F1624)
    val borderDark = Color.White.copy(alpha = 0.08f)

    val displayedRows = if (selectedCategory == SidebarCategory.ALL) tasks
    else tasks.filter { it.category == selectedCategory }
    val allSelected = displayedRows.isNotEmpty() && displayedRows.all { it.isSelected }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(darkBg)
                .statusBarsPadding()
        ) {
            // الشريط الأفقي العلوي: Add, Pause, Resume, Schedule, Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surfaceDark)
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopBarIconBtn("Add", Icons.Rounded.AddCircle, Color(0xFF10B981), onAddClick)
                TopBarIconBtn("Pause", Icons.Rounded.PauseCircle, Color(0xFFF59E0B), onPauseClick)
                TopBarIconBtn("Resume", Icons.Rounded.PlayCircle, Color(0xFF3B82F6), onResumeClick)
                TopBarIconBtn("Delete", Icons.Rounded.DeleteForever, Color(0xFFEF4444), onDeleteClick)
                TopBarIconBtn("Schedule", Icons.Rounded.Schedule, Color(0xFF06B6D4), onScheduleClick)
                TopBarIconBtn("Settings", Icons.Rounded.Settings, Color(0xFFA855F7), onSettingsClick)
            }

            HorizontalDivider(color = borderDark)

            Row(modifier = Modifier.fillMaxSize()) {
                // القائمة الجانبية على اليسار
                Column(
                    modifier = Modifier
                        .width(84.dp)
                        .fillMaxHeight()
                        .background(surfaceDark)
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SidebarCategory.entries.forEach { category ->
                        val isSelected = selectedCategory == category
                        Column(
                            modifier = Modifier
                                .width(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) category.color.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { onSelectCategory(category) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = category.title,
                                tint = if (isSelected) category.color else Color(0xFF64748B),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = category.title.replace("All Downloads", "All"),
                                color = if (isSelected) Color.White else Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                VerticalDivider(color = borderDark)

                // الجدول الموحد في المنتصف مع Select All فوق Name
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(surfaceDark)
                        .border(1.dp, borderDark, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0B111E))
                            .clickable { onToggleSelectAll(displayedRows.map { it.id }.toSet()) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allSelected,
                            onCheckedChange = { onToggleSelectAll(displayedRows.map { it.id }.toSet()) },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF6366F1)),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Select All",
                            color = if (allSelected) Color(0xFF818CF8) else Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0B111E))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.width(34.dp))
                        Text("Name", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(1.6f))
                        Text("Type", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(0.8f))
                        Text("Size", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(0.7f))
                        Text("Progress", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Text("Speed", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(0.8f))
                    }

                    HorizontalDivider(color = borderDark)

                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(displayedRows, key = { it.id }) { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleRow(row.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = row.isSelected,
                                    onCheckedChange = { onToggleRow(row.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = Color(0xFF6366F1)),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = row.fileName,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.6f)
                                )
                                Row(modifier = Modifier.weight(0.8f), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(row.category.icon, contentDescription = null, tint = row.category.color, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(row.category.title.replace("All Downloads", "All"), color = row.category.color, fontSize = 11.sp)
                                }
                                Text(row.size, color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.weight(0.7f))
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    LinearProgressIndicator(
                                        progress = { row.progress },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                                        color = if (row.isPaused) Color(0xFFF59E0B) else row.category.color,
                                        trackColor = Color.White.copy(alpha = 0.1f)
                                    )
                                    Text("${(row.progress * 100).toInt()}%", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                }
                                Text(row.speed, color = Color(0xFFE2E8F0), fontSize = 11.sp, modifier = Modifier.weight(0.8f))
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopBarIconBtn(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color(0xFFE2E8F0), fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
fun AddDownloadDialog(
    connectionsCount: Int,
    onDismiss: () -> Unit,
    onConfirmDownload: (url: String, quality: QualityOption, customFileName: String, saveTreeUri: String?) -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf("") }
    var customFileName by remember { mutableStateOf("") }
    var saveTreeUri by remember { mutableStateOf<String?>(null) }
    var folderLabel by remember { mutableStateOf("Download/MA_Downloader (افتراضي)") }
    var selectedQuality by remember { mutableStateOf(QualityOption.MP4_1080) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            saveTreeUri = uri.toString()
            val docName = DocumentFile.fromTreeUri(context, uri)?.name ?: "مجلد مخصص"
            folderLabel = docName
        }
    }

    LaunchedEffect(url) {
        when {
            url.startsWith("magnet:", ignoreCase = true) || url.substringBefore("?").endsWith(".torrent", ignoreCase = true) ->
                selectedQuality = QualityOption.TORRENT
            url.contains("music.youtube.com", ignoreCase = true) ->
                selectedQuality = QualityOption.MP3_320
            url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true) ->
                selectedQuality = QualityOption.MP4_1080
            url.isNotBlank() ->
                selectedQuality = QualityOption.DIRECT
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161E2E),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AddCircle, contentDescription = null, tint = Color(0xFF10B981))
                Spacer(Modifier.width(8.dp))
                Text("إضافة تحميل جديد", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = { Text("ألصق رابط YouTube / Music / Magnet / مباشر...", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF6366F1),
                        unfocusedBorderColor = Color.White.copy(0.15f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // اسم الملف الاختياري
                OutlinedTextField(
                    value = customFileName,
                    onValueChange = { customFileName = it },
                    label = { Text("اسم الملف (اختياري)", fontSize = 12.sp) },
                    placeholder = { Text("اتركه فارغاً للاسم التلقائي", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF6366F1),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF6366F1),
                        unfocusedBorderColor = Color.White.copy(0.15f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // زر تصفح ملفات الجهاز لاختيار مسار الحفظ
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0B101B))
                        .border(1.dp, Color(0xFFF59E0B).copy(0.4f), RoundedCornerShape(14.dp))
                        .clickable { folderPicker.launch(null) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color(0xFFF59E0B))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("مسار الحفظ", color = Color(0xFF94A3B8), fontSize = 10.sp)
                            Text(folderLabel, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text("تصفح", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                QualityOption.entries.forEach { option ->
                    val isSelected = selectedQuality == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0xFF6366F1).copy(0.2f) else Color.White.copy(0.04f))
                            .clickable { selectedQuality = option }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = isSelected, onClick = { selectedQuality = option })
                        Spacer(Modifier.width(8.dp))
                        Text(option.label, color = Color.White, fontSize = 13.sp)
                    }
                }

                Text(
                    "التحميل السريع مفعل: $connectionsCount اتصالات متزامنة",
                    color = Color(0xFF10B981),
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (url.isNotBlank()) onConfirmDownload(url.trim(), selectedQuality, customFileName, saveTreeUri) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text("بدء التحميل", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = Color(0xFF9CA3AF))
            }
        }
    )
}

@Composable
fun ExtensibleSettingsDialog(
    connectionsCount: Int,
    onConnectionsChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F1624),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color(0xFFA855F7))
                Spacer(Modifier.width(10.dp))
                Text("Settings", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0B101B))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color(0xFF6366F1), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("الاتصالات وتسريع التحميل", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("عدد الاتصالات المتزامنة", color = Color(0xFFE2E8F0), fontSize = 13.sp)
                        Text("$connectionsCount اتصالات", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Slider(
                        value = connectionsCount.toFloat(),
                        onValueChange = { onConnectionsChange(it.toInt()) },
                        valueRange = 1f..16f,
                        steps = 14
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
            ) {
                Text("حفظ وإغلاق", color = Color.White)
            }
        }
    )
}
