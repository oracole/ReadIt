package com.oracole.readit.ui.reader

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.roundToInt

/**
 * 阅读进度换算：字符偏移 <-> 段落序号 + 段内比例（按文字高度线性近似），
 * 以及按“当前屏可见正文”计算阅读百分比（千分比）。
 * 纯函数调用方：ReaderScreen 的保存、恢复、顶栏进度；单元测试 ReadingProgressTest。
 * 偏移单位是正文字符下标，字号与段距变化不影响；段内比例精度约一行。
 */
internal fun paraIndexAt(offsets: IntArray, offset: Int): Int =
    if (offsets.isEmpty()) 0 else offsets.indexOfLast { it <= offset }.coerceAtLeast(0)

internal fun paraFracAt(offsets: IntArray, total: Int, offset: Int): Float {
    if (offsets.isEmpty()) return 0f
    val idx = paraIndexAt(offsets, offset)
    val base = offsets[idx]
    val next = offsets.getOrNull(idx + 1) ?: total
    val len = next - base
    if (len <= 0) return 0f
    return ((offset - base).toFloat() / len).coerceIn(0f, 1f)
}

internal fun offsetAt(offsets: IntArray, total: Int, index: Int, frac: Float): Int {
    if (offsets.isEmpty() || total <= 0) return 0
    val i = index.coerceIn(0, offsets.lastIndex)
    val base = offsets[i]
    val next = offsets.getOrNull(i + 1) ?: total
    val len = (next - base).coerceAtLeast(0)
    return (base + len * frac.coerceIn(0f, 1f)).roundToInt().coerceIn(0, total)
}

/** LazyColumn 可见项在像素坐标里的位置，供纯函数计算可见正文字符数。 */
internal data class VisibleTextItem(val index: Int, val offset: Int, val size: Int)

/**
 * 当前视口里能看到多少正文字符：只算正文文字高度覆盖的部分，
 * 段间距、尾部「— 完 —」和底部留白都不计入。
 */
internal fun visibleTextChars(
    offsets: IntArray,
    total: Int,
    gapPx: Float,
    viewportStart: Int,
    viewportEnd: Int,
    items: List<VisibleTextItem>
): Float {
    if (offsets.isEmpty() || total <= 0 || viewportEnd <= viewportStart) return 0f
    var chars = 0f
    for (item in items) {
        val i = item.index
        // 尾项是「— 完 —」，不是正文段落
        if (i < 0 || i >= offsets.size) continue
        val base = offsets[i]
        val next = offsets.getOrNull(i + 1) ?: total
        val len = (next - base).coerceAtLeast(0)
        val textH = item.size.toFloat() - gapPx
        if (len <= 0 || textH <= 0f) continue
        val textTop = item.offset.toFloat()
        val textBottom = textTop + textH
        val top = maxOf(textTop, viewportStart.toFloat())
        val bottom = minOf(textBottom, viewportEnd.toFloat())
        if (bottom > top) chars += len * (bottom - top) / textH
    }
    return chars.coerceIn(0f, total.toFloat())
}

/**
 * 阅读百分比千分比 0..1000。
 * 分母扣掉当前屏能看到的正文：滚到正文末尾时分子分母相等，自然得到 1000，
 * 不受文章长短影响，也不靠“滚不动就强制 100%”。
 */
internal fun readProgressPermille(topOffset: Int, visibleChars: Float, total: Int): Int {
    if (total <= 0) return 0
    if (topOffset >= total) return 1000
    val visible = visibleChars.coerceIn(0f, total.toFloat())
    // 屏幕底部进入尾部留白时 top+visible 会略超末尾，留 0.5 字容差保证末尾严格为 100%
    if (topOffset + visible >= total - 0.5f) return 1000
    val denom = total - visible
    if (denom <= 0f) return 1000
    val p = (topOffset.toFloat() / denom).coerceIn(0f, 1f)
    return (p * 1000f).toInt().coerceIn(0, 1000)
}

/**
 * 把偏移对应的位置滚到视口顶部：先定位段首，等该段完成布局后
 * 按文字高度（扣掉段间距）补滚段内比例。最多等 3 帧；
 * 用户已经先动过列表就放弃，不和手指抢。
 */
internal suspend fun scrollToAnchor(
    state: LazyListState,
    offsets: IntArray,
    total: Int,
    offset: Int,
    gapPx: Float
) {
    if (offsets.isEmpty()) return
    val idx = paraIndexAt(offsets, offset)
    val frac = paraFracAt(offsets, total, offset)
    state.scrollToItem(idx)
    if (frac <= 0f) return
    var itemH = 0
    for (i in 0 until 3) {
        if (itemH > 0) break
        withFrameNanos { }
        itemH = state.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == idx }?.size ?: 0
    }
    if (itemH <= 0) return
    if (state.firstVisibleItemIndex != idx || state.firstVisibleItemScrollOffset > 2) return
    val textH = (itemH.toFloat() - gapPx).coerceAtLeast(1f)
    state.scrollBy(frac * textH)
}
