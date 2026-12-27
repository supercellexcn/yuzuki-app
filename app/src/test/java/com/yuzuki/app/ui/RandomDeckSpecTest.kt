package com.yuzuki.app.ui

import com.yuzuki.app.data.Work
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 随机推荐卡片栈的纯逻辑：批次指纹（决定分页是否回到第 1 张）与触控尺寸约束。
 * 滑动方向 / 边界由 HorizontalPager 自身语义保证，单测不重复验证手势本体。
 */
class RandomDeckSpecTest {

    private fun work(rj: String) = Work(
        id = 1L,
        rjCode = rj,
        title = "title-$rj",
        circle = "circle",
        releaseDate = "",
        series = "",
        salesCount = null,
        playCount = 0,
        fileCount = 0,
        folderPath = "",
        addedAt = "",
        updatedAt = "",
        coverUrl = "",
        actors = emptyList(),
        tags = emptyList(),
    )

    @Test
    fun `同一批数据指纹稳定`() {
        val a = listOf(work("RJ001"), work("RJ002"), work("RJ003"))
        assertEquals(RandomDeckSpec.batchKey(a), RandomDeckSpec.batchKey(a.toList()))
    }

    @Test
    fun `换一批或顺序变化后指纹改变`() {
        val a = listOf(work("RJ001"), work("RJ002"))
        val b = listOf(work("RJ003"), work("RJ004"))
        val reversed = a.reversed()
        assertNotEquals(RandomDeckSpec.batchKey(a), RandomDeckSpec.batchKey(b))
        // 头尾相同但顺序变了也要换 key，避免停在旧页
        assertNotEquals(RandomDeckSpec.batchKey(a), RandomDeckSpec.batchKey(reversed))
    }

    @Test
    fun `空列表指纹为空串`() {
        assertEquals("", RandomDeckSpec.batchKey(emptyList()))
    }

    @Test
    fun `退出按钮满足最小触控区且大卡片有宽度上限`() {
        assertTrue(RandomDeckSpec.BACK_SIZE >= 48)
        assertTrue(RandomDeckSpec.CARD_MAX_WIDTH > RandomDeckSpec.CARD_PAD_H * 2)
    }
}
