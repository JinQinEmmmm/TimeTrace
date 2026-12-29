package com.timetrace.storage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timetrace.storage.data.FileCategory
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.data.SortMode
import com.timetrace.storage.ui.UiState
import com.timetrace.storage.ui.components.EmptyState
import com.timetrace.storage.ui.components.FileRow
import com.timetrace.storage.ui.components.GroupHeader

/**
 * 时间轴页面：直接消费 ViewModel 在后台线程算好的 visibleFiles / visibleGroups，
 * 切回本页时不再在主线程做过滤、排序、时间分组，避免卡顿。
 */
@Composable
fun TimelineScreen(
    state: UiState,
    selectMode: Boolean,
    selectedPaths: Set<String>,
    listState: LazyListState,
    onSortChange: (SortMode) -> Unit,
    onFilterChange: (FileCategory?) -> Unit,
    onQueryChange: (String) -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit
) {
    val filtered = state.visibleFiles
    val groups = state.visibleGroups
    val sortMode = state.sortMode
    val filter = state.filter
    val query = state.query
    val showThumbnails = state.showThumbnails

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp)
    ) {
        item(key = "summary") { StorageSummaryCard(state) }

        if (state.scanning) {
            item(key = "scan-progress") {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    LinearProgressIndicator(
                        progress = { state.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "正在扫描… ${state.progress}%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("搜索文件名，如：考研 / .pdf", fontSize = 13.sp)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "清除",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                textStyle = TextStyle(fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }

        item(key = "chips") {
            FilterChips(filter, onFilterChange)
        }

        item(key = "sort-row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filtered.size} 个结果",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${sortMode.label} ⇅",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSortChange(nextSort(sortMode)) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (state.files.isEmpty() && !state.scanning) {
            item(key = "empty") {
                EmptyState(
                    title = "没有找到文件",
                    subtitle = "下拉或点击右上角刷新重新扫描"
                )
            }
        } else if (filtered.isEmpty()) {
            item(key = "empty-filter") {
                EmptyState(
                    title = "没有匹配的文件",
                    subtitle = "换个关键字或筛选条件试试"
                )
            }
        } else if (groups.isNotEmpty()) {
            groups.forEach { group ->
                item(key = "g-${group.label}") {
                    GroupHeader(
                        label = group.label,
                        count = group.items.size,
                        bytes = group.totalBytes
                    )
                }
                items(group.items, key = { it.path }) { item ->
                    FileRow(
                        item = item,
                        selectMode = selectMode,
                        selected = item.path in selectedPaths,
                        showThumbnails = showThumbnails,
                        onClick = { onItemClick(item) },
                        onLongClick = { onItemLongClick(item) }
                    )
                }
            }
        } else {
            items(filtered, key = { it.path }) { item ->
                FileRow(
                    item = item,
                    selectMode = selectMode,
                    selected = item.path in selectedPaths,
                    showThumbnails = showThumbnails,
                    onClick = { onItemClick(item) },
                    onLongClick = { onItemLongClick(item) }
                )
            }
        }
    }
}

private fun nextSort(current: SortMode): SortMode {
    val arr = SortMode.values()
    return arr[(current.ordinal + 1) % arr.size]
}

@Composable
private fun FilterChips(
    filter: FileCategory?,
    onFilterChange: (FileCategory?) -> Unit
) {
    val options: List<Pair<FileCategory?, String>> = listOf(
        null to "全部",
        FileCategory.IMAGE to "图片",
        FileCategory.VIDEO to "视频",
        FileCategory.AUDIO to "音频",
        FileCategory.DOCUMENT to "文档",
        FileCategory.APK to "安装包",
        FileCategory.ARCHIVE to "压缩包",
        FileCategory.OTHER to "其他"
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(options, key = { it.second }) { option ->
            val cat = option.first
            val label = option.second
            FilterChip(
                selected = filter == cat,
                onClick = { onFilterChange(cat) },
                label = { Text(label, fontSize = 11.5.sp) },
                shape = RoundedCornerShape(99.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun StorageSummaryCard(state: UiState) {
    val usedFraction = if (state.totalBytes > 0) {
        (state.usedBytes.toFloat() / state.totalBytes).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2B47C9), Color(0xFF3D6BFF), Color(0xFF3BB6FF))
                )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "机身存储",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp
                )
                Text(
                    text = "已用 ${(usedFraction * 100).toInt()}%",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = Formatters.formatSize(state.usedBytes),
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "/ ${Formatters.formatSize(state.totalBytes)}",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(usedFraction)
                        .fillMaxHeight()
                        .background(Color.White)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "可用 ${Formatters.formatSize(state.availBytes)}",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 10.5.sp
                )
                Text(
                    text = "今日新增 ${state.todayCount} 个 · ${Formatters.formatSize(state.todayBytes)}",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 10.5.sp
                )
            }
        }
    }
}
