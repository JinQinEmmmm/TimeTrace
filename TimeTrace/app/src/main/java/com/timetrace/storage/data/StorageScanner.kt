package com.timetrace.storage.data

import android.os.Environment
import java.io.File

data class ScanResult(
    val files: List<FileItem>,
    val dirUsage: List<DirUsage>,
    val truncated: Boolean
)

/**
 * 扫描主存储：遍历目录、收集文件元数据、按修改时间倒序。
 * 纯 IO 操作，调用方需在 IO 线程执行。
 */
object StorageScanner {

    private const val MAX_FILES = 30000
    private const val MAX_DEPTH = 8
    private const val MAX_DIR_USAGE = 12

    fun scan(onProgress: (Int) -> Unit = {}): ScanResult {
        val root = Environment.getExternalStorageDirectory()
        val rootPath = root.absolutePath
        val items = ArrayList<FileItem>(4096)
        val dirBytes = HashMap<String, Long>()
        val dirCount = HashMap<String, Int>()
        var truncated = false

        val stack = ArrayDeque<Pair<File, Int>>()
        stack.addLast(root to 0)
        var visitedDirs = 0

        while (stack.isNotEmpty() && !truncated) {
            val (dir, depth) = stack.removeLast()
            val children = try {
                dir.listFiles()
            } catch (e: Exception) {
                null
            } ?: continue
            visitedDirs++

            for (child in children) {
                if (items.size >= MAX_FILES) {
                    truncated = true
                    break
                }
                val name = child.name
                if (name.startsWith(".")) continue

                if (child.isDirectory) {
                    if (depth >= MAX_DEPTH) continue
                    if (name.equals("Android", ignoreCase = true) ||
                        name.equals("obb", ignoreCase = true)
                    ) continue
                    stack.addLast(child to depth + 1)
                } else {
                    val size = child.length()
                    val ext = FileClassifier.extOf(name)
                    val item = FileItem(
                        path = child.absolutePath,
                        name = name,
                        size = size,
                        lastModified = child.lastModified(),
                        category = FileClassifier.categoryOf(ext),
                        ext = ext,
                        source = FileClassifier.sourceOf(child.absolutePath)
                    )
                    items.add(item)

                    val key = dirKey(rootPath, child.absolutePath)
                    dirBytes[key] = (dirBytes[key] ?: 0L) + size
                    dirCount[key] = (dirCount[key] ?: 0) + 1
                }
            }

            if (visitedDirs % 20 == 0) {
                val p = (items.size * 100 / MAX_FILES).coerceIn(0, 95)
                onProgress(p)
            }
        }

        items.sortWith(
            compareByDescending<FileItem> { it.lastModified }.thenByDescending { it.size }
        )
        onProgress(100)

        val usage = dirBytes.map { (k, v) -> DirUsage(k, v, dirCount[k] ?: 0) }
            .sortedByDescending { it.bytes }
            .take(MAX_DIR_USAGE)

        return ScanResult(files = items, dirUsage = usage, truncated = truncated)
    }

    /** 根据文件列表重新聚合目录占用（删除文件后调用） */
    fun computeDirUsage(files: List<FileItem>): List<DirUsage> {
        val rootPath = Environment.getExternalStorageDirectory().absolutePath
        val bytes = HashMap<String, Long>()
        val count = HashMap<String, Int>()
        for (f in files) {
            val key = dirKey(rootPath, f.path)
            bytes[key] = (bytes[key] ?: 0L) + f.size
            count[key] = (count[key] ?: 0) + 1
        }
        return bytes.map { (k, v) -> DirUsage(k, v, count[k] ?: 0) }
            .sortedByDescending { it.bytes }
            .take(MAX_DIR_USAGE)
    }

    private fun dirKey(rootPath: String, filePath: String): String {
        val rel = filePath.removePrefix(rootPath).trim('/')
        val parts = rel.split('/').filter { it.isNotEmpty() }
        return when {
            parts.size <= 1 -> "根目录"
            parts.size == 2 -> parts[0]
            else -> parts[0] + "/" + parts[1]
        }
    }
}
