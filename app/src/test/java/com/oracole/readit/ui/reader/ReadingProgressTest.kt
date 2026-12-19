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
}
