package com.oracole.readit.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 来源跳转锚点定位回归：句子与词形匹配、空白/标点/大小写差异、具体词区间和回退。
 * 被测纯函数是 ReadingProgress.kt 的 locateAnchor，调用方 ReaderScreen。
 */
class AnchorLocatorTest {

    @Test
    fun `running 在句中找到具体词区间`() {
        val paragraphs = listOf("Intro text." to 0, "He is running fast." to 100)
        val loc = locateAnchor(paragraphs, "He is running fast.", "running")
        assertEquals(1, loc!!.paraIndex)
        assertEquals(100 to 119, loc.sentenceRange)
        assertEquals(106 to 113, loc.wordRange)
        assertEquals(106 to 113, loc.flashRange)
        assertEquals(106, loc.scrollOffset)
    }

    @Test
    fun `went 与 going 等变形词都能定位`() {
        val text = "She went home. He is going to school."
        val paragraphs = listOf(text to 0)
        val went = locateAnchor(paragraphs, "She went home.", "went")!!
        assertEquals(4 to 8, went.wordRange)
        assertEquals(0 to 14, went.sentenceRange)

        val going = locateAnchor(paragraphs, "He is going to school.", "going")!!
        assertEquals(21 to 26, going.wordRange)
        assertEquals(15 to 37, going.sentenceRange)
    }

    @Test
    fun `词组多空格 大小写和连字符差异都能命中`() {
        val text = "Please   LOOK   up the word, and don’t skip well-known terms."
        val paragraphs = listOf(text to 0)
        val lookUp = locateAnchor(paragraphs, text, "look up")!!
        val lookRange = lookUp.wordRange!!
        assertEquals("LOOK   up", text.substring(lookRange.first, lookRange.second))
        assertEquals(text.indexOf("LOOK   up"), lookRange.first)

        val dont = locateAnchor(paragraphs, text, "don't")!!
        val dontRange = dont.wordRange!!
        assertEquals("don’t", text.substring(dontRange.first, dontRange.second))

        val wellKnown = locateAnchor(paragraphs, text, "well known")!!
        val wellRange = wellKnown.wordRange!!
        assertEquals("well-known", text.substring(wellRange.first, wellRange.second))
    }

    @Test
    fun `句子大小写不同和首尾空白也能找到句子`() {
        val paragraphs = listOf("  He is running fast.  " to 50)
        val loc = locateAnchor(
            paragraphs,
            "  HE IS RUNNING FAST. \n",
            "RUNNING"
        )!!
        assertEquals(0, loc.paraIndex)
        assertEquals("  He is running fast.  ", paragraphs[0].first)
        // 段内偏移 + 段首偏移
        val expectedWord = 50 + paragraphs[0].first.indexOf("running")
        assertEquals(expectedWord to expectedWord + "running".length, loc.wordRange)
    }

    @Test
    fun `句子标点和空白差异不影响匹配`() {
        val paragraphs = listOf("He  is, running fast!" to 0)
        val loc = locateAnchor(paragraphs, "He is running fast.", "running")!!
        assertEquals(0 to 21, loc.sentenceRange)
        assertEquals(
            "running",
            paragraphs[0].first.substring(loc.wordRange!!.first, loc.wordRange!!.second)
        )
    }

    @Test
    fun `长段落里目标偏移指向句子和词而不是段首`() {
        val prefix = "A long paragraph before the target. ".repeat(30)
        val text = prefix + "He is running fast."
        val paragraphs = listOf(text to 0)
        val loc = locateAnchor(paragraphs, "He is running fast.", "running")!!
        val expectedWordStart = text.indexOf("running")
        assertEquals(expectedWordStart, loc.scrollOffset)
        assertEquals(expectedWordStart to expectedWordStart + 7, loc.wordRange)
        assertEquals(text.indexOf("He is running fast.") to text.length, loc.sentenceRange)
    }

    @Test
    fun `词形找不到时回退到句子且不误命中间部分词`() {
        val paragraphs = listOf("He is running fast." to 20)
        // run 不是完整词形，不能命中 running 内部
        val loc = locateAnchor(paragraphs, "He is running fast.", "run")!!
        assertNull(loc.wordRange)
        assertEquals(20 to 39, loc.sentenceRange)
        assertEquals(20 to 39, loc.flashRange)
        assertEquals(20, loc.scrollOffset)

        // 原形 go 在 went 句子里找不到，同样回退句子
        val went = locateAnchor(listOf("She went home." to 0), "She went home.", "go")!!
        assertNull(went.wordRange)
        assertEquals(0 to 14, went.flashRange)
    }

    @Test
    fun `空词形退回句子 空句子返回空`() {
        val paragraphs = listOf("He is running fast." to 0)
        val blankWord = locateAnchor(paragraphs, "He is running fast.", "   ")!!
        assertNull(blankWord.wordRange)
        assertEquals(0 to 19, blankWord.flashRange)
        assertNull(locateAnchor(paragraphs, "", "running"))
        assertNull(locateAnchor(paragraphs, "   ", "running"))
        assertNull(locateAnchor(paragraphs, "Completely different sentence.", "running"))
        assertNull(locateAnchor(paragraphs, "!!!", "running"))
        assertNull(locateAnchor(emptyList(), "He is running fast.", "running"))
    }
}
