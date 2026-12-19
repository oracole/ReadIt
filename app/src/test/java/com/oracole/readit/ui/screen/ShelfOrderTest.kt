/*
 * 书架“最近阅读”固定顺序排列函数的单元测试。
 * 被测函数 orderShelfArticles 在 ui/screen/ShelfScreen.kt，被 ui/ReadItApp.kt 的书架分支调用。
 * 覆盖：空顺序保持原样、固定顺序生效、新文章排最前、已删文章跳过。
 */
package com.oracole.readit.ui.screen

import com.oracole.readit.data.Article
import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfOrderTest {

    private fun article(id: Long): Article = Article(
        id = id,
        title = "t$id",
        content = "content",
        charCount = 7,
        wordCount = 1,
        createdAt = id
    )

    @Test
    fun emptyOrderKeepsRepositoryOrder() {
        val articles = listOf(article(3), article(1), article(2))
        assertEquals(listOf(3L, 1L, 2L), orderShelfArticles(articles, emptyList()).map { it.id })
    }

    @Test
    fun frozenOrderIsApplied() {
        val articles = listOf(article(2), article(3), article(1))
        assertEquals(listOf(1L, 2L, 3L), orderShelfArticles(articles, listOf(1L, 2L, 3L)).map { it.id })
    }

    @Test
    fun newArticlesGoFirst() {
        val articles = listOf(article(9), article(8), article(2), article(1))
        assertEquals(listOf(9L, 8L, 1L, 2L), orderShelfArticles(articles, listOf(1L, 2L)).map { it.id })
    }

    @Test
    fun deletedArticlesAreSkipped() {
        val articles = listOf(article(2), article(4))
        assertEquals(listOf(2L, 4L), orderShelfArticles(articles, listOf(1L, 2L, 3L, 4L)).map { it.id })
    }
}
