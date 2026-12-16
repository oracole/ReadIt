package com.oracole.readit.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 拖选异或语义回归。区间用 (start, end, word) 三元组，和 ReaderScreen 的 picked 同构。
 */
class DragSelectionTest {

    private val w1 = Triple(0, 3, "one")
    private val w2 = Triple(4, 7, "two")
    private val w3 = Triple(8, 11, "three")

    @Test
    fun `空底划过去加上`() {
        assertEquals(listOf(w1, w2), toggleSpan(emptyList(), listOf(w1, w2)))
    }

    @Test
    fun `同一趟划回来去掉`() {
        // 第一趟扫到 w1 w2，第二趟区间缩回 w1：w2 应被取消
        assertEquals(listOf(w1), toggleSpan(emptyList(), listOf(w1)))
    }

    @Test
    fun `第二趟划已选的词取消`() {
        // 底里已有 w1（上一趟选的），本趟扫 w1 w2：w1 取消、w2 加上
        assertEquals(listOf(w2), toggleSpan(listOf(w1), listOf(w1, w2)))
    }

    @Test
    fun `区间外的选区保留`() {
        assertEquals(listOf(w1, w3), toggleSpan(listOf(w3), listOf(w1)))
    }

    @Test
    fun `全扫已选等于清空`() {
        assertEquals(emptyList<Triple<Int, Int, String>>(), toggleSpan(listOf(w1, w2), listOf(w1, w2)))
    }

    @Test
    fun `结果按位置排序`() {
        assertEquals(listOf(w1, w2, w3), toggleSpan(listOf(w3), listOf(w2, w1)))
    }

    @Test
    fun `完整序列_长按起点不在底里_第一趟拖动保留起点`() {
        // 长按前空底 → 长按 w1 初始化 → 拖到 w2 → 划回 w1
        val pre = emptyList<Triple<Int, Int, String>>()
        assertEquals(listOf(w1), toggleSpan(pre, listOf(w1)))
        assertEquals(listOf(w1, w2), toggleSpan(pre, listOf(w1, w2)))
        assertEquals(listOf(w1), toggleSpan(pre, listOf(w1)))
    }

    @Test
    fun `长按已选词等于再划一次_取消`() {
        assertEquals(emptyList<Triple<Int, Int, String>>(), toggleSpan(listOf(w1), listOf(w1)))
    }
}
