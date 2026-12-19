package com.oracole.readit.ui.reader

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.roundToInt

/**
 * 阅读进度换算：字符偏移 <-> 段落序号 + 段内比例（按文字高度线性近似）。
 * 纯函数调用方：ReaderScreen 的保存、恢复、回到阅读进度；单元测试 ReadingProgressTest。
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
