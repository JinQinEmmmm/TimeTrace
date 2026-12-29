package com.timetrace.storage.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.data.StorageRepository

@Composable
fun CompressDialog(
    items: List<FileItem>,
    compressing: Boolean,
    progress: Int,
    done: Int,
    total: Int,
    current: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onCancelCompress: () -> Unit
) {
    var name by remember { mutableStateOf(StorageRepository.defaultZipName()) }
    val totalBytes = remember(items) { items.sumOf { it.size } }
    val previewName = name.trim().ifEmpty { "压缩包_时间" }.let {
        if (it.endsWith(".zip", ignoreCase = true)) it else "$it.zip"
    }

    AlertDialog(
        onDismissRequest = { if (!compressing) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (compressing) "正在压缩" else "压缩为 ZIP",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (compressing) {
                Column {
                    Text(
                        text = "$done / $total 个文件 · $progress%",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = current,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "压缩过程中请保持应用在前台",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            } else {
                Column {
                    Text(
                        text = "将 ${items.size} 个文件（共 ${Formatters.formatSize(totalBytes)}）打包为一个 ZIP，保存到 Download 目录。",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("压缩包名称", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(fontSize = 13.sp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "保存位置：Download/$previewName",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            if (compressing) {
                TextButton(onClick = onCancelCompress) {
                    Text("取消压缩", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(
                    onClick = { onConfirm(name) },
                    enabled = name.isNotBlank()
                ) {
                    Text("开始压缩", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            if (!compressing) {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}
