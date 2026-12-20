package com.oracole.readit.data

/**
 * 文章实体
 * progressOffset 存屏幕顶部对应的字符偏移，只用于恢复位置；
 * progressPermille 存阅读百分比千分比（0..1000），用于顶栏和书架显示。
 */
data class Article(
    val id: Long = 0,
    val title: String,
    val content: String,
    val charCount: Int,
    val wordCount: Int,
    val progressOffset: Int = 0,
    val isFavorite: Boolean = false,
    val isFinished: Boolean = false,
    val sourceName: String? = null,
    val createdAt: Long,
    val lastReadAt: Long? = null,
    val finishedAt: Long? = null,
    /** 生成文章时用到的目标词，逗号分隔。普通导入的文章为 null */
    val targetWords: String? = null,
    /** 阅读页是否给目标词加标注（每篇独立，随时可开关） */
    val highlightTargets: Boolean = false,
    /** 阅读百分比千分比 0..1000；-1 表示旧数据没有，按 progressOffset/charCount 兼容 */
    val progressPermille: Int = -1
) {
    /** 目标词列表 */
    val targetList: List<String>
        get() = targetWords?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    val isGenerated: Boolean get() = !targetWords.isNullOrBlank()
    /** 阅读进度 0f..1f */
    val progress: Float
        get() = when {
            progressPermille >= 0 -> progressPermille.coerceIn(0, 1000) / 1000f
            charCount <= 0 -> 0f
            else -> (progressOffset.toFloat() / charCount).coerceIn(0f, 1f)
        }

    val progressPercent: Int
        get() = if (progressPermille >= 0) progressPermille.coerceIn(0, 1000) / 10
        else (progress * 100).toInt()
}

/** 估算词数：按空白切分 */
fun countWords(text: String): Int =
    text.split(' ', '\n', '\t', '\r')
        .count { it.any(Char::isLetterOrDigit) }

/** 从正文提取标题：第一行非空，截断到 40 字 */
fun deriveTitle(text: String, fallback: String = "未命名"): String {
    val firstLine = text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: return fallback
    return if (firstLine.length <= 40) firstLine else firstLine.take(40) + "…"
}
