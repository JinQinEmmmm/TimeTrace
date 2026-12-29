package com.timetrace.storage.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timetrace.storage.data.DuplicateGroup
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.ui.UiState
import com.timetrace.storage.ui.components.CategoryIcon
import com.timetrace.storage.ui.components.FileRow

@Composable
fun ToolsScreen(
    state: UiState,
    showThumbnails: Boolean,
    onToggleThumbnails: (Boolean) -> Unit,
    onDetectDuplicates: () -> Unit,
    onScanEmptyDirs: () -> Unit,
    onDeleteEmptyDirs: () -> Unit,
    onDeleteDuplicates: (List<FileItem>) -> Unit,
    onDeleteAllDuplicates: () -> Unit,
    onOpenBigFile: (FileItem) -> Unit,
    onOpenStorageSettings: () -> Unit
) {
    var showBigFiles by remember { mutableStateOf(false) }
    val bigFiles = remember(state.files) {
        state.files.sortedByDescending { it.size }.take(20)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "thumbnails") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "显示缩略图",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "图片和视频显示缩略图，关闭后使用类型图标",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showThumbnails,
                        onCheckedChange = onToggleThumbnails
                    )
                }
            }
        }

        item(key = "big") {
            ToolCard(
                title = "大文件排行",
                subtitle = if (bigFiles.isEmpty()) {
                    "按体积找出最占空间的文件"
                } else {
                    "Top ${bigFiles.size} · 最大 ${Formatters.formatSize(bigFiles.first().size)}"
                },
                actionLabel = if (showBigFiles) "收起" else "查看",
                actionEnabled = bigFiles.isNotEmpty(),
                onAction = { showBigFiles = !showBigFiles }
            ) {
                if (showBigFiles) {
                    Spacer(Modifier.height(6.dp))
                    bigFiles.forEach { item ->
                        FileRow(
                            item = item,
                            selectMode = false,
                            selected = false,
                            showThumbnails = showThumbnails,
                            onClick = { onOpenBigFile(item) },
                            onLongClick = {}
                        )
                    }
                }
            }
        }

        item(key = "duplicate") {
            ToolCard(
                title = "重复文件检测",
                subtitle = if (state.duplicates.isEmpty()) {
                    "按大小 + 内容哈希找出重复文件"
                } else {
                    "发现 ${state.duplicates.size} 组，可释放 ${Formatters.formatSize(state.duplicates.sumOf { it.wastedBytes })}"
                },
                actionLabel = if (state.duplicateScanning) "检测中…" else if (state.duplicates.isNotEmpty()) "重新检测" else "开始检测",
                actionEnabled = !state.duplicateScanning && state.files.isNotEmpty(),
                onAction = onDetectDuplicates
            ) {
                if (state.duplicateScanning) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.duplicateProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "正在比对内容… ${state.duplicateProgress}%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.duplicates.isNotEmpty()) {
                    val redundantCount = remember(state.duplicates) {
                        state.duplicates.sumOf { it.items.size - 1 }
                    }
                    val totalWasted = remember(state.duplicates) {
                        state.duplicates.sumOf { it.wastedBytes }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onDeleteAllDuplicates,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Text(
                            text = "一键清理全部重复文件 · 释放 ${Formatters.formatSize(totalWasted)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "每组保留 1 个，共删除 $redundantCount 个多余副本",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    state.duplicates.forEach { group ->
                        DuplicateGroupCard(group = group) {
                            onDeleteDuplicates(group.items.drop(1))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        item(key = "empty-dirs") {
            ToolCard(
                title = "空文件夹清理",
                subtitle = if (state.emptyDirs.isEmpty()) {
                    "找出没有任何文件的空目录"
                } else {
                    "发现 ${state.emptyDirs.size} 个空文件夹"
                },
                actionLabel = if (state.emptyScanning) "扫描中…" else if (state.emptyDirs.isNotEmpty()) "重新扫描" else "扫描",
                actionEnabled = !state.emptyScanning && state.files.isNotEmpty(),
                onAction = onScanEmptyDirs
            ) {
                if (state.emptyDirs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    state.emptyDirs.take(10).forEach { path ->
                        Text(
                            text = path,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    if (state.emptyDirs.size > 10) {
                        Text(
                            text = "… 还有 ${state.emptyDirs.size - 10} 个",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onDeleteEmptyDirs,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Text(
                            text = "一键清理全部 ${state.emptyDirs.size} 个空文件夹",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item(key = "settings") {
            ToolCard(
                title = "系统存储设置",
                subtitle = "查看各应用占用与系统清理入口",
                actionLabel = "前往",
                onAction = onOpenStorageSettings
            )
        }

        item(key = "about") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = "时迹 TimeTrace v1.0",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "本地运行 · 不联网 · 不上传任何文件信息",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (actionLabel != null) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onAction,
                        enabled = actionEnabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(actionLabel, fontSize = 11.5.sp)
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun DuplicateGroupCard(group: DuplicateGroup, onDeleteRest: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${group.items.size} 个相同文件",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "可释放 ${Formatters.formatSize(group.wastedBytes)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(6.dp))
            group.items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryIcon(item.category, size = 28.dp)
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.path,
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (index == 0) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "保留",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onDeleteRest,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(
                    text = "删除其余 ${group.items.size - 1} 项",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
