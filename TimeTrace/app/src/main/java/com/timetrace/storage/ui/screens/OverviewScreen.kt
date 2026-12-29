package com.timetrace.storage.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timetrace.storage.data.DirUsage
import com.timetrace.storage.data.FileCategory
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.ui.UiState
import com.timetrace.storage.ui.components.EmptyState
import com.timetrace.storage.ui.components.SectionTitle
import com.timetrace.storage.ui.components.paletteOf

private data class CategoryStat(val category: FileCategory, val count: Int, val bytes: Long)

@Composable
fun OverviewScreen(state: UiState) {
    val stats = remember(state.files) {
        FileCategory.values().map { cat ->
            val list = state.files.filter { it.category == cat }
            CategoryStat(cat, list.size, list.sumOf { it.size })
        }.filter { it.bytes > 0 }.sortedByDescending { it.bytes }
    }
    val maxDir = state.dirUsage.maxOfOrNull { it.bytes } ?: 0L
    val totalCat = stats.sumOf { it.bytes }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)
    ) {
        item(key = "storage") { StorageCard(state, stats) }
        item(key = "ram") { RamCard(state) }

        item(key = "type-title") { SectionTitle("类型占用") }
        if (stats.isEmpty()) {
            item(key = "type-empty") { EmptyState(title = "暂无文件数据", subtitle = "授权并完成扫描后显示") }
        } else {
            items(stats, key = { it.category.name }) { stat ->
                TypeUsageRow(
                    category = stat.category,
                    count = stat.count,
                    bytes = stat.bytes,
                    total = totalCat
                )
            }
        }

        item(key = "dir-title") { SectionTitle("目录占用 Top ${state.dirUsage.size}") }
        if (state.dirUsage.isEmpty()) {
            item(key = "dir-empty") { EmptyState(title = "暂无目录数据") }
        } else {
            items(state.dirUsage, key = { it.name }) { dir ->
                DirUsageRow(dir = dir, maxBytes = maxDir)
            }
        }
    }
}

@Composable
private fun StorageCard(state: UiState, stats: List<CategoryStat>) {
    val usedFraction = if (state.totalBytes > 0) {
        (state.usedBytes.toFloat() / state.totalBytes).coerceIn(0f, 1f)
    } else {
        0f
    }
    val totalCat = stats.sumOf { it.bytes }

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
                Text("机身存储", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp)
                Text(
                    "已用 ${(usedFraction * 100).toInt()}%",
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
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                if (totalCat > 0) {
                    stats.forEach { stat ->
                        val w = (stat.bytes.toFloat() / totalCat).coerceAtLeast(0.001f)
                        Box(
                            modifier = Modifier
                                .weight(w)
                                .fillMaxHeight()
                                .background(paletteOf(stat.category).base)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "可用 ${Formatters.formatSize(state.availBytes)}",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 10.5.sp
                )
                Text(
                    text = "今日新增 ${state.todayCount} 个 · ${Formatters.formatSize(state.todayBytes)}",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
private fun RamCard(state: UiState) {
    val used = (state.ramTotal - state.ramAvail).coerceAtLeast(0L)
    val usedFraction = if (state.ramTotal > 0) {
        (used.toFloat() / state.ramTotal).coerceIn(0f, 1f)
    } else {
        0f
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "运行内存",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "可用 ${Formatters.formatSize(state.ramAvail)} / ${Formatters.formatSize(state.ramTotal)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .weight(usedFraction.coerceAtLeast(0.001f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(
                    modifier = Modifier
                        .weight((1f - usedFraction).coerceAtLeast(0.001f))
                        .fillMaxHeight()
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "已用 ${Formatters.formatSize(used)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "可用 ${Formatters.formatSize(state.ramAvail)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "只读信息",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun TypeUsageRow(
    category: FileCategory,
    count: Int,
    bytes: Long,
    total: Long
) {
    val palette = paletteOf(category)
    val fraction = if (total > 0) (bytes.toFloat() / total).coerceIn(0.02f, 1f) else 0f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(palette.base)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = category.label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(56.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(palette.base)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${Formatters.formatSize(bytes)} · $count",
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(84.dp)
        )
    }
}

@Composable
private fun DirUsageRow(dir: DirUsage, maxBytes: Long) {
    val fraction = if (maxBytes > 0) {
        (dir.bytes.toFloat() / maxBytes).coerceIn(0.03f, 1f)
    } else {
        0f
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dir.name,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(96.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = Formatters.formatSize(dir.bytes),
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(64.dp)
        )
    }
}
