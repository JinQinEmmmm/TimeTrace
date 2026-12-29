package com.timetrace.storage.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 文件大类 */
enum class FileCategory(val label: String, val shortLabel: String) {
    IMAGE("图片", "图"),
    VIDEO("视频", "视"),
    AUDIO("音频", "音"),
    DOCUMENT("文档", "文"),
    APK("安装包", "APK"),
    ARCHIVE("压缩包", "压"),
    OTHER("其他", "他")
}

/** 列表排序方式 */
enum class SortMode(val label: String) {
    TIME_DESC("按时间倒序"),
    TIME_ASC("按时间正序"),
    SIZE_DESC("按体积从大到小"),
    NAME("按名称")
}

/** 单个文件条目 */
data class FileItem(
    val path: String,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val category: FileCategory,
    val ext: String,
    val source: String
)

/** 一组内容相同的文件 */
data class DuplicateGroup(
    val hash: String,
    val items: List<FileItem>
) {
    /** 保留第一项后可释放的空间 */
    val wastedBytes: Long
        get() = items.drop(1).sumOf { it.size }
}

/** 目录占用 */
data class DirUsage(
    val name: String,
    val bytes: Long,
    val count: Int
)

/** 时间分组 */
data class TimeGroup(
    val label: String,
    val items: List<FileItem>
) {
    val totalBytes: Long
        get() = items.sumOf { it.size }
}

object FileClassifier {

    private val imageExts = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "tiff", "ico"
    )
    private val videoExts = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp", "m4v", "ts", "rmvb", "mpg", "mpeg"
    )
    private val audioExts = setOf(
        "mp3", "flac", "wav", "aac", "ogg", "m4a", "wma", "amr", "ape", "opus", "mid"
    )
    private val docExts = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv",
        "epub", "mobi", "rtf", "odt", "ods", "json", "xml", "html", "htm"
    )
    private val apkExts = setOf("apk", "apks", "xapk", "apkm", "apk.1")
    private val archiveExts = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "tgz", "cab"
    )

    fun extOf(name: String): String {
        val idx = name.lastIndexOf('.')
        if (idx <= 0 || idx == name.length - 1) return ""
        return name.substring(idx + 1).lowercase(Locale.ROOT)
    }

    fun categoryOf(ext: String): FileCategory = when {
        ext in imageExts -> FileCategory.IMAGE
        ext in videoExts -> FileCategory.VIDEO
        ext in audioExts -> FileCategory.AUDIO
        ext in docExts -> FileCategory.DOCUMENT
        ext in apkExts -> FileCategory.APK
        ext in archiveExts -> FileCategory.ARCHIVE
        else -> FileCategory.OTHER
    }

    /** 根据路径推断文件来源 */
    fun sourceOf(path: String): String {
        val lower = path.lowercase(Locale.ROOT)
        return when {
            lower.contains("weixin") || lower.contains("micromsg") || lower.contains("wechat") -> "微信"
            lower.contains("telegram") || lower.contains("/tg/") -> "Telegram"
            lower.contains("tencent") || lower.contains("/qq/") || lower.contains("qzone") -> "QQ"
            lower.contains("quark") || lower.contains("ucdownload") || lower.contains("browser") -> "浏览器"
            lower.contains("/dcim/") || lower.contains("/camera/") || lower.contains("/pictures/") -> "相册"
            lower.contains("/documents/") -> "文档"
            lower.contains("/download/") -> "下载"
            lower.contains("/movies/") -> "视频"
            lower.contains("/music/") || lower.contains("/recordings/") || lower.contains("/audio/") -> "音频"
            else -> {
                val parts = path.split('/').filter { it.isNotBlank() }
                val idx = parts.indexOf("0")
                if (idx >= 0 && idx + 1 < parts.size) parts[idx + 1] else "存储"
            }
        }
    }
}

object Formatters {

    private val dateTimeFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
    }
    private val hourFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", Locale.CHINA)
    }
    private val shortFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDateTime(ts: Long): String = dateTimeFormat.get()!!.format(Date(ts))

    fun formatRelative(ts: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - ts
        return when {
            diff < 60_000L -> "刚刚"
            diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
            diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
            diff < 2 * 86_400_000L -> "昨天 " + hourFormat.get()!!.format(Date(ts))
            else -> shortFormat.get()!!.format(Date(ts))
        }
    }

    fun startOfDay(ts: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ts
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** 返回 今天 / 昨天 / 本周 / 本月 / 今年 / 更早 */
    fun timeGroupOf(ts: Long, now: Long = System.currentTimeMillis()): String {
        val dayMs = 86_400_000L
        val dayDiff = (startOfDay(now) - startOfDay(ts)) / dayMs
        return when {
            dayDiff <= 0 -> "今天"
            dayDiff == 1L -> "昨天"
            dayDiff < 7L -> "本周"
            dayDiff < 30L -> "本月"
            dayDiff < 365L -> "今年"
            else -> "更早"
        }
    }

    val timeGroupOrder = listOf("今天", "昨天", "本周", "本月", "今年", "更早")

    fun timeBuckets(now: Long = System.currentTimeMillis()): TimeBuckets = TimeBuckets(now)
}

/**
 * 预计算时间边界的快速分组器：构造时只做一次 Calendar 计算，
 * 之后每个文件只做几次时间戳比较，避免逐文件创建 Calendar 导致列表分组卡顿。
 */
class TimeBuckets(now: Long) {
    private val todayStart = Formatters.startOfDay(now)
    private val yesterdayStart = todayStart - DAY
    private val weekStart = todayStart - 6 * DAY
    private val monthStart = todayStart - 29 * DAY
    private val yearStart = todayStart - 364 * DAY

    fun labelOf(ts: Long): String = when {
        ts >= todayStart -> "今天"
        ts >= yesterdayStart -> "昨天"
        ts >= weekStart -> "本周"
        ts >= monthStart -> "本月"
        ts >= yearStart -> "今年"
        else -> "更早"
    }

    companion object {
        private const val DAY = 86_400_000L
    }
}
