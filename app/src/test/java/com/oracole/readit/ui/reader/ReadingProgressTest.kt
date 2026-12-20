package com.oracole.readit.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingProgressTest {

    // 三段：段 0 [0,10)，段 1 [10,30)，段 2 [30,40)，全长 40
    private val offsets = intArrayOf(0, 10, 30)
    private val total = 40

    @Test
    fun indexAtBoundaries() {
        assertEquals(0, paraIndexAt(offsets, 0))
        assertEquals(0, paraIndexAt(offsets, 9))
        assertEquals(1, paraIndexAt(offsets, 10))
        assertEquals(1, paraIndexAt(offsets, 29))
        assertEquals(2, paraIndexAt(offsets, 30))
        assertEquals(2, paraIndexAt(offsets, 40))
    }

    @Test
    fun indexAtEmpty() {
        assertEquals(0, paraIndexAt(intArrayOf(), 5))
    }

    @Test
    fun fracWithinParagraph() {
        assertEquals(0f, paraFracAt(offsets, total, 10), 0.0001f)
        assertEquals(0.5f, paraFracAt(offsets, total, 20), 0.0001f)
        assertEquals(0f, paraFracAt(offsets, total, 30), 0.0001f)
        assertEquals(1f, paraFracAt(offsets, total, 40), 0.0001f)
    }

    @Test
    fun singleParagraphUsesWholeTotal() {
        val one = intArrayOf(0)
        assertEquals(0.5f, paraFracAt(one, 100, 50), 0.0001f)
        assertEquals(0, paraIndexAt(one, 50))
    }

    @Test
    fun fracEmptyOffsets() {
        assertEquals(0f, paraFracAt(intArrayOf(), 100, 50), 0.0001f)
    }

    @Test
    fun offsetRoundTrip() {
        for (saved in intArrayOf(0, 5, 9, 10, 20, 29, 30, 35, 40)) {
            val idx = paraIndexAt(offsets, saved)
            val frac = paraFracAt(offsets, total, saved)
            assertEquals(saved, offsetAt(offsets, total, idx, frac))
        }
    }

    @Test
    fun offsetClampsFracAndIndex() {
        assertEquals(0, offsetAt(offsets, total, 0, -1f))
        assertEquals(10, offsetAt(offsets, total, 0, 2f))
        assertEquals(40, offsetAt(offsets, total, 99, 1f))
        assertEquals(0, offsetAt(intArrayOf(), total, 0, 0.5f))
        assertEquals(0, offsetAt(offsets, 0, 0, 0.5f))
    }

    @Test
    fun visibleCharsExcludesGapsAndFooter() {
        // 每段末尾 4px 段间距，尾项是「— 完 —」，都不该算成正文
        val items = listOf(
            VisibleTextItem(0, 0, 14),
            VisibleTextItem(1, 14, 24),
            VisibleTextItem(2, 38, 14),
            VisibleTextItem(3, 56, 30)
        )
        assertEquals(20f, visibleTextChars(offsets, total, 4f, 0, 24, items), 0.001f)
        assertEquals(10f, visibleTextChars(offsets, total, 4f, 0, 14, items), 0.001f)
        assertEquals(10f, visibleTextChars(offsets, total, 4f, 38, 60, items), 0.001f)
        assertEquals(40f, visibleTextChars(offsets, total, 4f, 0, 100, items), 0.001f)
    }

    @Test
    fun progressIndependentOfArticleLength() {
        // 同样扣掉一屏 200 字，短篇和长篇在相同相对位置得到相同百分比
        assertEquals(0, readProgressPermille(0, 200f, 1000))
        assertEquals(500, readProgressPermille(400, 200f, 1000))
        assertEquals(1000, readProgressPermille(800, 200f, 1000))
        assertEquals(0, readProgressPermille(0, 200f, 10000))
        assertEquals(500, readProgressPermille(4900, 200f, 10000))
        assertEquals(1000, readProgressPermille(9800, 200f, 10000))
    }

    @Test
    fun progressReachesFullAtEndWithoutJump() {
        assertEquals(999, readProgressPermille(9799, 200f, 10000))
        assertEquals(1000, readProgressPermille(9800, 200f, 10000))
        // 尾部留白进入视口后可见正文变少，仍保持 100%
        assertEquals(1000, readProgressPermille(950, 50f, 1000))
        assertEquals(1000, readProgressPermille(980, 20f, 1000))
        // 整篇一屏装得下
        assertEquals(1000, readProgressPermille(0, 1000f, 1000))
        assertEquals(0, readProgressPermille(0, 0f, 0))
    }
}
