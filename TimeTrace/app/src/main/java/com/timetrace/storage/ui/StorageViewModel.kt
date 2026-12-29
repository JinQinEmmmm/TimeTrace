package com.timetrace.storage.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.timetrace.storage.data.DirUsage
import com.timetrace.storage.data.DuplicateGroup
import com.timetrace.storage.data.FileCategory
import com.timetrace.storage.data.FileItem
import com.timetrace.storage.data.FileClassifier
import com.timetrace.storage.data.Formatters
import com.timetrace.storage.data.SettingsStore
import com.timetrace.storage.data.SortMode
import com.timetrace.storage.data.StorageRepository
import com.timetrace.storage.data.StorageScanner
import com.timetrace.storage.data.ThumbnailLoader
import com.timetrace.storage.data.TimeGroup
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val hasPermission: Boolean = false,
    val scanning: Boolean = false,
    val progress: Int = 0,
    val files: List<FileItem> = emptyList(),
    val sortMode: SortMode = SortMode.TIME_DESC,
    val filter: FileCategory? = null,
    val query: String = "",
    val visibleFiles: List<FileItem> = emptyList(),
    val visibleGroups: List<TimeGroup> = emptyList(),
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availBytes: Long = 0L,
    val todayCount: Int = 0,
    val todayBytes: Long = 0L,
    val dirUsage: List<DirUsage> = emptyList(),
    val duplicates: List<DuplicateGroup> = emptyList(),
    val duplicateScanning: Boolean = false,
    val duplicateProgress: Int = 0,
    val emptyDirs: List<String> = emptyList(),
    val emptyScanning: Boolean = false,
    val compressing: Boolean = false,
    val compressProgress: Int = 0,
    val compressDone: Int = 0,
    val compressTotal: Int = 0,
    val compressCurrent: String = "",
    val ramAvail: Long = 0L,
    val ramTotal: Long = 0L,
    val truncated: Boolean = false,
    val lastScanAt: Long = 0L,
    val showThumbnails: Boolean = true,
    val message: String? = null
)

private data class ScanBundle(
    val files: List<FileItem>,
    val dirUsage: List<DirUsage>,
    val truncated: Boolean,
    val total: Long,
    val used: Long,
    val avail: Long,
    val todayCount: Int,
    val todayBytes: Long,
    val ramAvail: Long,
    val ramTotal: Long,
    val now: Long,
    val visibleFiles: List<FileItem>,
    val visibleGroups: List<TimeGroup>
)

class StorageViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(
        UiState(
            hasPermission = StorageRepository.hasStoragePermission(app),
            showThumbnails = SettingsStore.isThumbnailsEnabled(app)
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var compressJob: Job? = null
    private var timelineJob: Job? = null

    init {
        if (_state.value.hasPermission) scan()
    }

    /** 页面回到前台时调用，检查权限是否已授予 */
    fun refreshPermission() {
        val granted = StorageRepository.hasStoragePermission(getApplication())
        val prev = _state.value.hasPermission
        _state.update { it.copy(hasPermission = granted) }
        if (granted && (!prev || _state.value.lastScanAt == 0L)) scan()
    }

    /** 全量扫描主存储，每次进入应用都会重新扫描以拿到最新文件 */
    fun scan() {
        if (_state.value.scanning) return
        val filterSnap = _state.value.filter
        val querySnap = _state.value.query
        val sortSnap = _state.value.sortMode
        viewModelScope.launch {
            _state.update { it.copy(scanning = true, progress = 0) }
            val app = getApplication<Application>()
            val bundle = withContext(Dispatchers.IO) {
                // 清理旧版本遗留的扫描缓存文件
                File(app.filesDir, "scan_cache.json").delete()
                val result = StorageScanner.scan { p ->
                    _state.update { s -> if (s.scanning) s.copy(progress = p) else s }
                }
                val (total, used, avail) = StorageRepository.storageStats()
                val (ramAvail, ramTotal) = StorageRepository.ramInfo(app)
                val now = System.currentTimeMillis()
                val todayStart = Formatters.startOfDay(now)
                val todayFiles = result.files.filter { it.lastModified >= todayStart }
                // 在 IO 线程直接算好时间轴视图，扫描完成时一次性提交，列表不闪
                val timeline = computeTimeline(result.files, filterSnap, querySnap, sortSnap)
                ScanBundle(
                    files = result.files,
                    dirUsage = result.dirUsage,
                    truncated = result.truncated,
                    total = total,
                    used = used,
                    avail = avail,
                    todayCount = todayFiles.size,
                    todayBytes = todayFiles.sumOf { it.size },
                    ramAvail = ramAvail,
                    ramTotal = ramTotal,
                    now = now,
                    visibleFiles = timeline.files,
                    visibleGroups = timeline.groups
                )
            }
            _state.update { s ->
                s.copy(
                    scanning = false,
                    progress = 100,
                    files = bundle.files,
                    visibleFiles = bundle.visibleFiles,
                    visibleGroups = bundle.visibleGroups,
                    dirUsage = bundle.dirUsage,
                    truncated = bundle.truncated,
                    totalBytes = bundle.total,
                    usedBytes = bundle.used,
                    availBytes = bundle.avail,
                    todayCount = bundle.todayCount,
                    todayBytes = bundle.todayBytes,
                    ramAvail = bundle.ramAvail,
                    ramTotal = bundle.ramTotal,
                    lastScanAt = bundle.now,
                    duplicates = emptyList(),
                    emptyDirs = emptyList(),
                    message = if (bundle.truncated) {
                        "文件较多，仅加载前 ${bundle.files.size} 个"
                    } else {
                        "扫描完成，共 ${bundle.files.size} 个文件"
                    }
                )
            }
        }
    }

    /** 删除一组文件（或目录），完成后回调 */
    fun deleteItems(items: List<FileItem>, onFinished: () -> Unit = {}) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val paths = items.map { it.path }
            val pathSet = paths.toSet()
            val (ok, fail) = withContext(Dispatchers.IO) {
                StorageRepository.deletePaths(getApplication(), paths)
            }
            val stats = withContext(Dispatchers.IO) { StorageRepository.storageStats() }
            _state.update { s ->
                val remaining = s.files.filter { it.path !in pathSet }
                val todayStart = Formatters.startOfDay(System.currentTimeMillis())
                val today = remaining.filter { it.lastModified >= todayStart }
                s.copy(
                    files = remaining,
                    dirUsage = StorageScanner.computeDirUsage(remaining),
                    totalBytes = stats.first,
                    usedBytes = stats.second,
                    availBytes = stats.third,
                    todayCount = today.size,
                    todayBytes = today.sumOf { it.size },
                    duplicates = s.duplicates
                        .map { g -> g.copy(items = g.items.filter { it.path !in pathSet }) }
                        .filter { it.items.size >= 2 },
                    emptyDirs = s.emptyDirs.filter { it !in pathSet },
                    message = if (fail == 0) {
                        "已删除 $ok 个文件"
                    } else {
                        "删除完成：成功 $ok 个，失败 $fail 个"
                    }
                )
            }
            refreshTimeline()
            onFinished()
        }
    }

    fun detectDuplicates() {
        if (_state.value.duplicateScanning) return
        viewModelScope.launch {
            _state.update { it.copy(duplicateScanning = true, duplicateProgress = 0) }
            val filesSnapshot = _state.value.files
            val groups = withContext(Dispatchers.IO) {
                StorageRepository.findDuplicates(filesSnapshot) { p ->
                    _state.update { s -> if (s.duplicateScanning) s.copy(duplicateProgress = p) else s }
                }
            }
            val wasted = groups.sumOf { it.wastedBytes }
            _state.update {
                it.copy(
                    duplicateScanning = false,
                    duplicateProgress = 100,
                    duplicates = groups,
                    message = if (groups.isEmpty()) {
                        "没有发现重复文件"
                    } else {
                        "发现 ${groups.size} 组重复文件，可释放 ${Formatters.formatSize(wasted)}"
                    }
                )
            }
        }
    }

    fun scanEmptyDirs() {
        if (_state.value.emptyScanning) return
        viewModelScope.launch {
            _state.update { it.copy(emptyScanning = true) }
            val dirs = withContext(Dispatchers.IO) { StorageRepository.findEmptyDirs() }
            _state.update {
                it.copy(
                    emptyScanning = false,
                    emptyDirs = dirs,
                    message = if (dirs.isEmpty()) "没有发现空文件夹" else "发现 ${dirs.size} 个空文件夹"
                )
            }
        }
    }

    fun deleteEmptyDirs() {
        val dirs = _state.value.emptyDirs
        if (dirs.isEmpty()) return
        viewModelScope.launch {
            val (ok, fail) = withContext(Dispatchers.IO) {
                StorageRepository.deletePaths(getApplication(), dirs)
            }
            _state.update {
                it.copy(
                    emptyDirs = emptyList(),
                    message = if (fail == 0) "已清理 $ok 个空文件夹" else "清理完成：成功 $ok 个，失败 $fail 个"
                )
            }
        }
    }

    /** 把选中的多个文件压缩成一个 ZIP 到 Download 目录，完成后回调 onFinished（主线程） */
    fun compressItems(items: List<FileItem>, zipName: String, onFinished: () -> Unit = {}) {
        if (_state.value.compressing || items.isEmpty()) return
        compressJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    compressing = true,
                    compressProgress = 0,
                    compressDone = 0,
                    compressTotal = items.size,
                    compressCurrent = ""
                )
            }
            val scope = this
            try {
                val result = withContext(Dispatchers.IO) {
                    StorageRepository.compressToZip(
                        items = items,
                        zipName = zipName,
                        onProgress = { percent, done, total, current ->
                            _state.update { s ->
                                if (s.compressing) {
                                    s.copy(
                                        compressProgress = percent,
                                        compressDone = done,
                                        compressTotal = total,
                                        compressCurrent = current
                                    )
                                } else {
                                    s
                                }
                            }
                        },
                        isCancelled = { !scope.isActive }
                    )
                }

                if (result.cancelled) {
                    _state.update {
                        it.copy(
                            compressing = false,
                            compressProgress = 0,
                            compressCurrent = "",
                            message = "已取消压缩"
                        )
                    }
                } else if (result.success && result.zipPath != null) {
                    val zipFile = File(result.zipPath)
                    val now = System.currentTimeMillis()
                    val newItem = FileItem(
                        path = zipFile.absolutePath,
                        name = zipFile.name,
                        size = zipFile.length(),
                        lastModified = now,
                        category = FileCategory.ARCHIVE,
                        ext = "zip",
                        source = FileClassifier.sourceOf(zipFile.absolutePath)
                    )
                    val stats = withContext(Dispatchers.IO) { StorageRepository.storageStats() }
                    _state.update { s ->
                        val newFiles = (listOf(newItem) + s.files).sortedWith(
                            compareByDescending<FileItem> { it.lastModified }.thenByDescending { it.size }
                        )
                        val todayStart = Formatters.startOfDay(now)
                        val today = newFiles.filter { it.lastModified >= todayStart }
                        s.copy(
                            compressing = false,
                            compressProgress = 100,
                            compressCurrent = "",
                            files = newFiles,
                            dirUsage = StorageScanner.computeDirUsage(newFiles),
                            totalBytes = stats.first,
                            usedBytes = stats.second,
                            availBytes = stats.third,
                            todayCount = today.size,
                            todayBytes = today.sumOf { it.size },
                            message = "已压缩 ${result.entryCount} 个文件 → ${zipFile.name}（" +
                                "${Formatters.formatSize(result.originalBytes)} → ${Formatters.formatSize(result.zipBytes)}）"
                        )
                    }
                    refreshTimeline()
                } else {
                    _state.update {
                        it.copy(
                            compressing = false,
                            compressProgress = 0,
                            compressCurrent = "",
                            message = "压缩失败：${result.error ?: "未知错误"}"
                        )
                    }
                }
            } catch (e: CancellationException) {
                _state.update {
                    it.copy(
                        compressing = false,
                        compressProgress = 0,
                        compressCurrent = "",
                        message = "已取消压缩"
                    )
                }
            } finally {
                compressJob = null
                onFinished()
            }
        }
    }

    fun cancelCompress() {
        compressJob?.cancel()
    }

    /** 开关缩略图显示，写入本地设置 */
    fun setShowThumbnails(enabled: Boolean) {
        SettingsStore.setThumbnailsEnabled(getApplication(), enabled)
        _state.update { it.copy(showThumbnails = enabled) }
    }

    /** 重命名文件；onFinished 传 null 表示成功，否则为错误信息 */
    fun renameItem(item: FileItem, newName: String, onFinished: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageRepository.renameFile(getApplication(), item, newName)
            }
            if (result.success && result.newPath != null) {
                val newPath = result.newPath
                val targetName = File(newPath).name
                val newExt = FileClassifier.extOf(targetName)
                val newItem = item.copy(
                    path = newPath,
                    name = targetName,
                    ext = newExt,
                    category = FileClassifier.categoryOf(newExt),
                    source = FileClassifier.sourceOf(newPath)
                )
                ThumbnailLoader.evict(item)
                _state.update { s ->
                    s.copy(
                        files = s.files.map { if (it.path == item.path) newItem else it },
                        duplicates = s.duplicates.map { g ->
                            g.copy(items = g.items.map { if (it.path == item.path) newItem else it })
                        },
                        message = "已重命名为 $targetName"
                    )
                }
                refreshTimeline()
                onFinished(null)
            } else {
                onFinished(result.error ?: "重命名失败")
            }
        }
    }

    fun setSortMode(mode: SortMode) {
        if (_state.value.sortMode == mode) return
        _state.update { it.copy(sortMode = mode) }
        refreshTimeline()
    }

    fun setFilter(category: FileCategory?) {
        if (_state.value.filter == category) return
        _state.update { it.copy(filter = category) }
        refreshTimeline()
    }

    fun setQuery(text: String) {
        if (_state.value.query == text) return
        _state.update { it.copy(query = text) }
        refreshTimeline()
    }

    /**
     * 在后台线程重算时间轴视图（筛选 / 排序 / 时间分组），避免切回时间轴时主线程做重活。
     * 旧任务会被取消，快速输入或连续切换时只保留最后一次结果。
     */
    private fun refreshTimeline() {
        timelineJob?.cancel()
        val snapshot = _state.value
        val files = snapshot.files
        val filter = snapshot.filter
        val query = snapshot.query
        val sortMode = snapshot.sortMode
        timelineJob = viewModelScope.launch(Dispatchers.Default) {
            val result = computeTimeline(files, filter, query, sortMode)
            _state.update {
                it.copy(
                    visibleFiles = result.files,
                    visibleGroups = result.groups
                )
            }
        }
    }

    private fun computeTimeline(
        files: List<FileItem>,
        filter: FileCategory?,
        query: String,
        sortMode: SortMode
    ): TimelineResult {
        val q = query.trim()
        val filtered = if (filter == null && q.isEmpty()) {
            files
        } else {
            files.filter { f ->
                (filter == null || f.category == filter) &&
                    (q.isEmpty() || f.name.contains(q, ignoreCase = true))
            }
        }
        val sorted = when (sortMode) {
            SortMode.TIME_DESC -> filtered.sortedWith(
                compareByDescending<FileItem> { it.lastModified }.thenByDescending { it.size }
            )
            SortMode.TIME_ASC -> filtered.sortedWith(
                compareBy<FileItem> { it.lastModified }.thenBy { it.size }
            )
            SortMode.SIZE_DESC -> filtered.sortedByDescending { it.size }
            SortMode.NAME -> filtered.sortedBy { it.name.lowercase() }
        }
        val groups = if (sortMode == SortMode.TIME_DESC || sortMode == SortMode.TIME_ASC) {
            val buckets = Formatters.timeBuckets(System.currentTimeMillis())
            val map = HashMap<String, MutableList<FileItem>>()
            for (f in sorted) {
                val label = buckets.labelOf(f.lastModified)
                map.getOrPut(label) { ArrayList() }.add(f)
            }
            val order = if (sortMode == SortMode.TIME_ASC) {
                Formatters.timeGroupOrder.reversed()
            } else {
                Formatters.timeGroupOrder
            }
            order.mapNotNull { label -> map[label]?.let { TimeGroup(label, it) } }
        } else {
            emptyList()
        }
        return TimelineResult(sorted, groups)
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }
}

private data class TimelineResult(
    val files: List<FileItem>,
    val groups: List<TimeGroup>
)
