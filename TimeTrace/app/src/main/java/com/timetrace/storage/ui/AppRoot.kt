package com.timetrace.storage.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.timetrace.storage.data.FileCategory
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.data.StorageRepository
import com.timetrace.storage.ui.screens.CategoryScreen
import com.timetrace.storage.ui.screens.CompressDialog
import com.timetrace.storage.ui.screens.DetailSheet
import com.timetrace.storage.ui.screens.OverviewScreen
import com.timetrace.storage.ui.screens.PermissionScreen
import com.timetrace.storage.ui.screens.RenameDialog
import com.timetrace.storage.ui.screens.TimelineScreen
import com.timetrace.storage.ui.screens.ToolsScreen

@Composable
fun AppRoot(vm: StorageViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val timelineListState = rememberLazyListState()

    var tab by rememberSaveable { mutableStateOf(0) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf(setOf<String>()) }
    var detailItem by remember { mutableStateOf<FileItem?>(null) }
    var categoryView by remember { mutableStateOf<FileCategory?>(null) }
    var pendingDelete by remember { mutableStateOf<List<FileItem>?>(null) }
    var pendingEmptyDirs by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var renameError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refreshPermission() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearMessage()
        }
    }

    val selectedItems = remember(state.files, selectedPaths) {
        state.files.filter { it.path in selectedPaths }
    }

    val onFileClick: (FileItem) -> Unit = { item ->
        if (selectMode) {
            selectedPaths = if (item.path in selectedPaths) {
                selectedPaths - item.path
            } else {
                selectedPaths + item.path
            }
        } else {
            detailItem = item
        }
    }

    val onFileLongClick: (FileItem) -> Unit = { item ->
        if (!selectMode) {
            selectMode = true
            selectedPaths = setOf(item.path)
        }
    }

    val openFile: (FileItem) -> Unit = { item ->
        val intent = StorageRepository.openFileIntent(context, item)
        if (intent == null) {
            Toast.makeText(context, "无法打开该文件", Toast.LENGTH_SHORT).show()
        } else {
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "没有可以打开该文件的应用", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val shareFile: (FileItem) -> Unit = { item ->
        val intent = StorageRepository.shareIntent(context, listOf(item))
        if (intent == null) {
            Toast.makeText(context, "分享失败：无法生成文件链接", Toast.LENGTH_SHORT).show()
        } else {
            try {
                // chooser 也要带上读权限和 ClipData，否则系统转发后接收方读不到文件
                val chooser = Intent.createChooser(intent, "分享文件").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    clipData = intent.clipData
                }
                context.startActivity(chooser)
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "分享失败：${e.message ?: e.javaClass.simpleName}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val requestPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            } catch (e: Exception) {
                try {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (_: Exception) {
                }
            }
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    if (!state.hasPermission) {
        PermissionScreen(onRequest = requestPermission)
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (selectMode) {
                    SelectionBar(
                        count = selectedPaths.size,
                        bytes = selectedItems.sumOf { it.size },
                        onCancel = {
                            selectMode = false
                            selectedPaths = emptySet()
                        },
                        onCompress = {
                            if (selectedItems.isNotEmpty()) showCompressDialog = true
                        },
                        onDelete = {
                            if (selectedItems.isNotEmpty()) pendingDelete = selectedItems
                        }
                    )
                } else {
                    MainNavigationBar(
                        tab = tab,
                        onTabChange = { newTab ->
                            tab = newTab
                            categoryView = null
                            selectMode = false
                            selectedPaths = emptySet()
                        }
                    )
                }
            }
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
            ) {
                val cv = categoryView
                AppHeader(
                    title = when {
                        tab == 1 && cv != null -> "分类 · ${cv.label}"
                        tab == 0 -> "时间轴"
                        tab == 1 -> "分类"
                        tab == 2 -> "空间"
                        else -> "工具"
                    },
                    subtitle = when {
                        tab == 0 -> if (state.scanning) {
                            "正在扫描 ${state.progress}%"
                        } else {
                            "共 ${state.files.size} 个文件" +
                                if (state.lastScanAt > 0) {
                                    " · 更新于 ${Formatters.formatRelative(state.lastScanAt)}"
                                } else {
                                    ""
                                }
                        }
                        tab == 1 && cv != null -> "${state.files.count { it.category == cv }} 个文件"
                        tab == 1 -> "按文件类型查看占用"
                        tab == 2 -> "存储与内存使用情况"
                        else -> "清理与维护"
                    },
                    actions = {
                        if (tab == 1 && cv != null) {
                            HeaderIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回") {
                                categoryView = null
                                selectMode = false
                                selectedPaths = emptySet()
                            }
                        }
                        if (tab == 0 || tab == 2) {
                            HeaderIcon(Icons.Default.Refresh, "刷新") { vm.scan() }
                        }
                        if (tab == 0 || (tab == 1 && cv != null)) {
                            HeaderIcon(
                                icon = if (selectMode) Icons.Default.Close else Icons.Default.DoneAll,
                                desc = if (selectMode) "退出多选" else "多选"
                            ) {
                                if (selectMode) {
                                    selectMode = false
                                    selectedPaths = emptySet()
                                } else {
                                    selectMode = true
                                }
                            }
                        }
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (tab) {
                        0 -> TimelineScreen(
                            state = state,
                            selectMode = selectMode,
                            selectedPaths = selectedPaths,
                            listState = timelineListState,
                            onSortChange = { vm.setSortMode(it) },
                            onFilterChange = { vm.setFilter(it) },
                            onQueryChange = { vm.setQuery(it) },
                            onItemClick = onFileClick,
                            onItemLongClick = onFileLongClick
                        )
                        1 -> CategoryScreen(
                            state = state,
                            categoryView = cv,
                            onOpenCategory = { categoryView = it },
                            selectMode = selectMode,
                            selectedPaths = selectedPaths,
                            showThumbnails = state.showThumbnails,
                            onItemClick = onFileClick,
                            onItemLongClick = onFileLongClick
                        )
                        2 -> OverviewScreen(state = state)
                        else -> ToolsScreen(
                            state = state,
                            showThumbnails = state.showThumbnails,
                            onToggleThumbnails = { vm.setShowThumbnails(it) },
                            onDetectDuplicates = { vm.detectDuplicates() },
                            onScanEmptyDirs = { vm.scanEmptyDirs() },
                            onDeleteEmptyDirs = {
                                if (state.emptyDirs.isNotEmpty()) pendingEmptyDirs = true
                            },
                            onDeleteDuplicates = { items ->
                                if (items.isNotEmpty()) pendingDelete = items
                            },
                            onDeleteAllDuplicates = {
                                val redundant = state.duplicates.flatMap { it.items.drop(1) }
                                if (redundant.isNotEmpty()) pendingDelete = redundant
                            },
                            onOpenBigFile = { detailItem = it },
                            onOpenStorageSettings = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                                } catch (e: Exception) {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        val sheetItem = detailItem
        if (sheetItem != null) {
            DetailSheet(
                item = sheetItem,
                onDismiss = { detailItem = null },
                onOpen = {
                    detailItem = null
                    openFile(sheetItem)
                },
                onShare = {
                    detailItem = null
                    shareFile(sheetItem)
                },
                onCopyPath = {
                    clipboard.setText(AnnotatedString(sheetItem.path))
                    Toast.makeText(context, "已复制路径", Toast.LENGTH_SHORT).show()
                },
                onRename = {
                    detailItem = null
                    renameError = null
                    renameTarget = sheetItem
                },
                onDelete = {
                    detailItem = null
                    pendingDelete = listOf(sheetItem)
                }
            )
        }

        val renaming = renameTarget
        if (renaming != null) {
            RenameDialog(
                item = renaming,
                error = renameError,
                onDismiss = {
                    renameTarget = null
                    renameError = null
                },
                onConfirm = { newName ->
                    vm.renameItem(renaming, newName) { error ->
                        if (error == null) {
                            renameTarget = null
                            renameError = null
                        } else {
                            renameError = error
                        }
                    }
                }
            )
        }

        if (showCompressDialog) {
            CompressDialog(
                items = selectedItems,
                compressing = state.compressing,
                progress = state.compressProgress,
                done = state.compressDone,
                total = state.compressTotal,
                current = state.compressCurrent,
                onDismiss = { showCompressDialog = false },
                onConfirm = { zipName ->
                    vm.compressItems(selectedItems, zipName) {
                        showCompressDialog = false
                        selectMode = false
                        selectedPaths = emptySet()
                    }
                },
                onCancelCompress = { vm.cancelCompress() }
            )
        }

        val deleting = pendingDelete
        if (deleting != null) {
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text("确认清理", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        text = "将删除 ${deleting.size} 个文件，共 ${Formatters.formatSize(deleting.sumOf { it.size })}。删除后无法恢复。",
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDelete = null
                        selectMode = false
                        selectedPaths = emptySet()
                        vm.deleteItems(deleting)
                    }) {
                        Text(
                            text = "一键清理",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("取消")
                    }
                }
            )
        }

        if (pendingEmptyDirs) {
            AlertDialog(
                onDismissRequest = { pendingEmptyDirs = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text("确认清理空文件夹", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        text = "将删除 ${state.emptyDirs.size} 个空文件夹，其中不包含任何文件，删除后无法恢复。",
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingEmptyDirs = false
                        vm.deleteEmptyDirs()
                    }) {
                        Text(
                            text = "一键清理",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingEmptyDirs = false }) {
                        Text("取消")
                    }
                }
            )
        }
    }
}

@Composable
private fun AppHeader(
    title: String,
    subtitle: String,
    actions: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

@Composable
private fun HeaderIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(38.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun MainNavigationBar(tab: Int, onTabChange: (Int) -> Unit) {
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("时间轴", Icons.Outlined.History, 0),
        Triple("分类", Icons.Outlined.GridView, 1),
        Triple("空间", Icons.Outlined.PieChart, 2),
        Triple("工具", Icons.Outlined.Build, 3)
    )
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        items.forEach { (label, icon, index) ->
            NavigationBarItem(
                selected = tab == index,
                onClick = { onTabChange(index) },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        modifier = Modifier.size(21.dp)
                    )
                },
                label = { Text(label, fontSize = 10.5.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    bytes: Long,
    onCancel: () -> Unit,
    onCompress: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = Color(0xFF111827),
        contentColor = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "已选 $count 项",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "共 ${Formatters.formatSize(bytes)}",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            TextButton(
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "取消",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onCompress,
                enabled = count > 0,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF3D6BFF),
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "压缩",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onDelete,
                enabled = count > 0,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE5484D),
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "删除",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
