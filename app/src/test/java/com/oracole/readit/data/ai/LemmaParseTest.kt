package com.oracole.readit.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 轻量原形请求的解析。
 * 只清空白、不擅自改大小写：专名由 AI 判断，比较时忽略大小写。
 */
class LemmaParseTest {

    @Test
    fun `去掉首尾空格并合并内部空白`() {
        val r = parseLemma("""{"base":"  give   up  "}""")
        assertEquals("give up", r?.base)
    }

    @Test
    fun `保留专有名词大小写`() {
        val r = parseLemma("""{"base":"GitHub"}""")
        assertEquals("GitHub", r?.base)
    }

    @Test
    fun `空原形视为失败`() {
        assertNull(parseLemma("""{"base":"   "}"""))
        assertNull(parseLemma("""{"base":null}"""))
    }
}
