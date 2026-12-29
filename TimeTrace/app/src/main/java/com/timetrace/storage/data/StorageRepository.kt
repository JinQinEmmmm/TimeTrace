package com.timetrace.storage.data

import android.Manifest
import android.app.ActivityManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 系统能力封装：权限、容量、RAM、删除、重复检测、打开/分享 Intent。
 */
object StorageRepository {

    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /** 返回 (总容量, 已用, 可用) */
    fun storageStats(): Triple<Long, Long, Long> {
        val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
        val total = stat.totalBytes
        val avail = stat.availableBytes
        return Triple(total, (total - avail).coerceAtLeast(0L), avail)
    }

    /** 返回 (可用内存, 总内存) */
    fun ramInfo(context: Context): Pair<Long, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem to info.totalMem
    }

    /** 删除文件/目录，返回 (成功数, 失败数) */
    fun deletePaths(context: Context, paths: List<String>): Pair<Int, Int> {
        var ok = 0
        var fail = 0
        val deleted = ArrayList<String>()
        for (p in paths) {
            val f = File(p)
            val success = try {
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            } catch (e: Exception) {
                false
            }
            if (success) {
                ok++
                deleted.add(p)
            } else {
                fail++
            }
        }
        if (deleted.isNotEmpty()) {
            try {
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    deleted.toTypedArray(),
                    null,
                    null
                )
            } catch (_: Exception) {
            }
        }
        return ok to fail
    }

    /** 递归找出没有任何文件的目录（子目录在前，父目录在后） */
    fun findEmptyDirs(): List<String> {
        val root = Environment.getExternalStorageDirectory()
        val result = ArrayList<String>()
        walkEmpty(root, 0, root, result)
        return result
    }

    private fun walkEmpty(dir: File, depth: Int, root: File, out: MutableList<String>): Boolean {
        if (depth > 8) return false
        val children = try {
            dir.listFiles()
        } catch (e: Exception) {
            null
        } ?: return false

        var hasContent = false
        for (c in children) {
            if (c.name.startsWith(".")) continue
            if (c.isDirectory) {
                if (c.name.equals("Android", ignoreCase = true) ||
                    c.name.equals("obb", ignoreCase = true)
                ) {
                    hasContent = true
                    continue
                }
                val childEmpty = walkEmpty(c, depth + 1, root, out)
                if (!childEmpty) hasContent = true
            } else {
                hasContent = true
            }
        }
        if (!hasContent && dir.absolutePath != root.absolutePath) {
            out.add(dir.absolutePath)
        }
        return !hasContent
    }

    /** 重复文件检测：同大小分组 -> 前 64KB SHA-256 确认 */
    fun findDuplicates(
        files: List<FileItem>,
        onProgress: (Int) -> Unit = {}
    ): List<DuplicateGroup> {
        val candidates = files.filter { it.size >= 1024L }
            .groupBy { it.size }
            .filter { it.value.size >= 2 }

        val groups = ArrayList<DuplicateGroup>()
        var done = 0
        val total = candidates.size.coerceAtLeast(1)

        for ((_, list) in candidates) {
            val limited = list.take(20)
            val byHash = HashMap<String, MutableList<FileItem>>()
            for (item in limited) {
                val h = hashHead(File(item.path)) ?: continue
                byHash.getOrPut(h) { ArrayList() }.add(item)
            }
            for ((h, same) in byHash) {
                if (same.size >= 2) {
                    groups.add(DuplicateGroup(h, same.sortedBy { it.lastModified }))
                }
            }
            done++
            onProgress(done * 100 / total)
        }
        return groups.sortedByDescending { it.wastedBytes }
    }

    private fun hashHead(file: File): String? {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                val read = input.read(buf)
                if (read > 0) md.update(buf, 0, read)
            }
            md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
        } catch (e: Exception) {
            null
        }
    }

    fun openFileIntent(context: Context, item: FileItem): Intent? {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                File(item.path)
            )
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.ext) ?: "*/*"
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                clipData = ClipData.newUri(context.contentResolver, item.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } catch (e: Exception) {
            null
        }
    }

    fun shareIntent(context: Context, items: List<FileItem>): Intent? {
        val uris = ArrayList<Uri>()
        for (item in items) {
            try {
                uris.add(
                    FileProvider.getUriForFile(
                        context,
                        context.packageName + ".fileprovider",
                        File(item.path)
                    )
                )
            } catch (_: Exception) {
            }
        }
        if (uris.isEmpty()) return null

        val mime = if (uris.size == 1) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(items[0].ext) ?: "*/*"
        } else {
            "*/*"
        }

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }

        // 关键：把 URI 放进 ClipData 并授予读权限。
        // 只设置 EXTRA_STREAM 时，经过系统分享面板转发后部分接收方（微信/QQ 等）拿不到读权限，会直接分享失败。
        val clip = ClipData.newUri(context.contentResolver, "shared_file", uris[0])
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        intent.clipData = clip
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return intent
    }

    /** 重命名文件（同目录内），成功后返回新路径 */
    fun renameFile(context: Context, item: FileItem, rawNewName: String): RenameResult {
        val newName = rawNewName.trim()
        if (newName.isEmpty()) return RenameResult(false, error = "文件名不能为空")
        if (newName == item.name) return RenameResult(false, error = "文件名没有变化")
        if (newName.contains('/') || newName.contains('\\')) {
            return RenameResult(false, error = "文件名不能包含 / 或 \\")
        }
        if (newName == "." || newName == "..") return RenameResult(false, error = "文件名无效")
        val source = File(item.path)
        if (!source.exists()) return RenameResult(false, error = "原文件不存在")
        val parent = source.parentFile ?: return RenameResult(false, error = "无法定位所在目录")
        val target = File(parent, newName)
        if (target.exists()) return RenameResult(false, error = "同目录下已存在同名文件")
        val ok = try {
            source.renameTo(target)
        } catch (e: Exception) {
            false
        }
        if (!ok) return RenameResult(false, error = "重命名失败，请检查存储权限")
        try {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                arrayOf(target.absolutePath),
                null,
                null
            )
        } catch (_: Exception) {
        }
        return RenameResult(true, newPath = target.absolutePath)
    }

    /** 默认压缩包名：压缩包_yyyyMMdd_HHmmss */
    fun defaultZipName(): String =
        "压缩包_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())

    /**
     * 把多个文件打包为一个 ZIP，保存到 Download 目录。
     * 压缩过程按 256KB 节流上报进度，可通过 isCancelled 中途取消（会删除半成品）。
     */
    fun compressToZip(
        items: List<FileItem>,
        zipName: String,
        onProgress: (percent: Int, doneFiles: Int, totalFiles: Int, current: String) -> Unit = { _, _, _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): CompressResult {
        if (items.isEmpty()) {
            return CompressResult(success = false, error = "没有可压缩的文件")
        }
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        try {
            if (!downloadDir.exists()) downloadDir.mkdirs()
        } catch (_: Exception) {
        }
        if (!downloadDir.exists() || !downloadDir.canWrite()) {
            return CompressResult(success = false, error = "无法写入 Download 目录")
        }

        val rawName = zipName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val cleanName = rawName.ifEmpty { defaultZipName() }
        val baseName = if (cleanName.lowercase(Locale.ROOT).endsWith(".zip")) {
            cleanName.dropLast(4)
        } else {
            cleanName
        }

        var zipFile = File(downloadDir, "$baseName.zip")
        var suffix = 2
        while (zipFile.exists()) {
            zipFile = File(downloadDir, "${baseName}_$suffix.zip")
            suffix++
        }

        val totalFiles = items.size
        val totalBytes = items.sumOf { it.size }.coerceAtLeast(1L)
        var processedBytes = 0L
        var doneFiles = 0
        var lastReportedBytes = -1L
        val usedNames = HashSet<String>()
        val buffer = ByteArray(64 * 1024)

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                for (item in items) {
                    if (isCancelled()) throw CompressCancelledException()
                    val source = File(item.path)
                    if (!source.exists() || !source.isFile) {
                        doneFiles++
                        onProgress(
                            (processedBytes * 100 / totalBytes).toInt().coerceIn(0, 100),
                            doneFiles, totalFiles, item.name
                        )
                        continue
                    }

                    // 不同目录下的同名文件自动加序号，避免 ZIP 内条目重名
                    var entryName = item.name
                    var dup = 1
                    while (!usedNames.add(entryName)) {
                        dup++
                        val dot = item.name.lastIndexOf('.')
                        entryName = if (dot > 0) {
                            item.name.substring(0, dot) + "_" + dup + item.name.substring(dot)
                        } else {
                            item.name + "_" + dup
                        }
                    }

                    val entry = ZipEntry(entryName)
                    entry.time = item.lastModified
                    zos.putNextEntry(entry)
                    source.inputStream().use { input ->
                        while (true) {
                            if (isCancelled()) throw CompressCancelledException()
                            val read = input.read(buffer)
                            if (read < 0) break
                            zos.write(buffer, 0, read)
                            processedBytes += read
                            if (processedBytes - lastReportedBytes >= 256 * 1024) {
                                lastReportedBytes = processedBytes
                                onProgress(
                                    (processedBytes * 100 / totalBytes).toInt().coerceIn(0, 100),
                                    doneFiles, totalFiles, item.name
                                )
                            }
                        }
                    }
                    zos.closeEntry()
                    doneFiles++
                    onProgress(
                        (processedBytes * 100 / totalBytes).toInt().coerceIn(0, 100),
                        doneFiles, totalFiles, item.name
                    )
                }
            }
        } catch (e: CompressCancelledException) {
            zipFile.delete()
            return CompressResult(success = false, cancelled = true)
        } catch (e: Exception) {
            zipFile.delete()
            return CompressResult(success = false, error = e.message ?: e.javaClass.simpleName)
        }

        return CompressResult(
            success = true,
            zipPath = zipFile.absolutePath,
            entryCount = doneFiles,
            originalBytes = processedBytes,
            zipBytes = zipFile.length()
        )
    }
}

data class CompressResult(
    val success: Boolean,
    val zipPath: String? = null,
    val entryCount: Int = 0,
    val originalBytes: Long = 0L,
    val zipBytes: Long = 0L,
    val error: String? = null,
    val cancelled: Boolean = false
)

data class RenameResult(
    val success: Boolean,
    val newPath: String? = null,
    val error: String? = null
)

private class CompressCancelledException : Exception()
