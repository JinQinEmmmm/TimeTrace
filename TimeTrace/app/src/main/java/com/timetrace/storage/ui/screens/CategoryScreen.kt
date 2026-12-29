package com.timetrace.storage.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timetrace.storage.data.FileCategory
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.ui.UiState
import com.timetrace.storage.ui.components.CategoryIcon
import com.timetrace.storage.ui.components.EmptyState
import com.timetrace.storage.ui.components.FileRow
import com.timetrace.storage.ui.components.GroupHeader

@Composable
fun CategoryScreen(
    state: UiState,
    categoryView: FileCategory?,
    onOpenCategory: (FileCategory) -> Unit,
    selectMode: Boolean,
    selectedPaths: Set<String>,
    showThumbnails: Boolean,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit
) {
    if (categoryView == null) {
        CategoryGrid(state = state, onOpenCategory = onOpenCategory)
    } else {
        CategoryDetail(
            state = state,
            category = categoryView,
            selectMode = selectMode,
            selectedPaths = selectedPaths,
            showThumbnails = showThumbnails,
            onItemClick = onItemClick,
            onItemLongClick = onItemLongClick
        )
    }
}

@Composable
private fun CategoryGrid(state: UiState, onOpenCategory: (FileCategory) -> Unit) {
    val stats = remember(state.files) {
        val counts = HashMap<FileCategory, Int>()
        val bytes = HashMap<FileCategory, Long>()
        for (f in state.files) {
            counts[f.category] = (counts[f.category] ?: 0) + 1
            bytes[f.category] = (bytes[f.category] ?: 0L) + f.size
        }
        FileCategory.values().associateWith { cat ->
            (counts[cat] ?: 0) to (bytes[cat] ?: 0L)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(FileCategory.values().toList(), key = { it.name }) { cat ->
            val pair = stats[cat] ?: (0 to 0L)
            CategoryCard(
                category = cat,
                count = pair.first,
                bytes = pair.second,
                onClick = { onOpenCategory(cat) }
            )
        }
    }
}

@Composable
private fun CategoryCard(
    category: FileCategory,
    count: Int,
    bytes: Long,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(13.dp)) {
            CategoryIcon(category, size = 36.dp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = category.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = "$count 项 · ${Formatters.formatSize(bytes)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryDetail(
    state: UiState,
    category: FileCategory,
    selectMode: Boolean,
    selectedPaths: Set<String>,
    showThumbnails: Boolean,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit
) {
    val list = remember(state.files, category) {
        state.files.filter { it.category == category }.sortedByDescending { it.lastModified }
    }
    val groups = remember(list) {
        val buckets = Formatters.timeBuckets()
        val map = HashMap<String, MutableList<FileItem>>()
        for (f in list) {
            val label = buckets.labelOf(f.lastModified)
            map.getOrPut(label) { ArrayList() }.add(f)
        }
        Formatters.timeGroupOrder.mapNotNull { label -> map[label]?.let { label to it } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp)
    ) {
        if (list.isEmpty()) {
            item(key = "empty") { EmptyState(title = "该类目下暂无文件") }
        } else {
            groups.forEach { (label, groupItems) ->
                item(key = "g-$label") {
                    GroupHeader(
                        label = label,
                        count = groupItems.size,
                        bytes = groupItems.sumOf { it.size }
                    )
                }
                items(groupItems, key = { it.path }) { item ->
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
}
