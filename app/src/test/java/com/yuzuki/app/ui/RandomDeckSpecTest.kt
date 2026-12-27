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
        // 卡片让开搜索栏、底部给按钮留位：三段互不重叠
        assertEquals(
            RandomDeckSpec.TOPBAR_H + RandomDeckSpec.CARD_TOP_GAP,
            RandomDeckSpec.CARD_TOP_INSET,
        )
        assertEquals(
            RandomDeckSpec.EXIT_GAP + RandomDeckSpec.BACK_SIZE + RandomDeckSpec.EXIT_BOTTOM_PAD,
            RandomDeckSpec.EXIT_RESERVE,
        )
    }

    @Test
    fun `右滑切到下一个，左滑切到上一个，首张左滑与末张右滑无效`() {
        val n = 3
        // 普通 HorizontalPager：手指右滑 = 页码 -1，左滑 = 页码 +1；到边界就停在原页
        fun swipe(index: Int, pageDelta: Int): Int {
            val page = RandomDeckSpec.pageForIndex(index, n)
            val target = (page + pageDelta).coerceIn(0, n - 1)
            return RandomDeckSpec.indexForPage(target, n)
        }
        // 第 1 张：右滑 → 第 2 张；左滑 → 原地（无效）
        assertEquals(1, swipe(0, -1))
        assertEquals(0, swipe(0, +1))
        // 中间：右滑下一个，左滑上一个
        assertEquals(2, swipe(1, -1))
        assertEquals(0, swipe(1, +1))
        // 最后一张：右滑 → 原地（无效）；左滑 → 上一个
        assertEquals(2, swipe(2, -1))
        assertEquals(1, swipe(2, +1))
        // 页码 ↔ 下标互逆
        for (i in 0 until n) {
            assertEquals(i, RandomDeckSpec.indexForPage(RandomDeckSpec.pageForIndex(i, n), n))
        }
        // 空列表防御
        assertEquals(0, RandomDeckSpec.pageForIndex(0, 0))
        assertEquals(0, RandomDeckSpec.indexForPage(0, 0))
    }

    @Test
    fun `随机浮层打开时屏蔽库页横滑切换Tab与拉出筛选侧栏，并关掉底层下拉`() {
        // 库页 + 随机浮层：Tab 横滑关闭；别的 Tab 正常
        assertTrue(!RandomDeckSpec.tabPagerScrollEnabled(randomMode = true, onLibraryTab = true))
        assertTrue(RandomDeckSpec.tabPagerScrollEnabled(randomMode = true, onLibraryTab = false))
        assertTrue(RandomDeckSpec.tabPagerScrollEnabled(randomMode = false, onLibraryTab = true))
        // 库页 + 随机浮层：筛选侧栏手势关闭；普通覆盖层 / 常规库页正常判断
        assertTrue(!RandomDeckSpec.drawerSwipeEnabled(overlayOpen = false, randomOnLibraryTab = true))
        assertTrue(!RandomDeckSpec.drawerSwipeEnabled(overlayOpen = true, randomOnLibraryTab = false))
        assertTrue(RandomDeckSpec.drawerSwipeEnabled(overlayOpen = false, randomOnLibraryTab = false))
        // 随机浮层内没有任何下拉交互：底层列表的下拉手势也一并关闭
        assertTrue(!RandomDeckSpec.libraryFeedPullEnabled(randomMode = true))
        assertTrue(RandomDeckSpec.libraryFeedPullEnabled(randomMode = false))
    }

    @Test
    fun `随机卡片序号跨 Tab 保留并在换批退出时归零`() {
        LibraryState.home()
        LibraryState.pullRandom()
        assertEquals(0, LibraryState.randomIndex)
        LibraryState.updateRandomIndex(3)
        assertEquals(3, LibraryState.randomIndex)
        // 同一次随机里再记序号不会被重置
        LibraryState.updateRandomIndex(5)
        assertEquals(5, LibraryState.randomIndex)
        // 换一批（已处于随机模式时再拉一次）回到第 1 张
        LibraryState.pullRandom()
        assertEquals(0, LibraryState.randomIndex)
        // 退出随机也归零
        LibraryState.updateRandomIndex(2)
        assertEquals(true, LibraryState.exitRandom())
        assertEquals(0, LibraryState.randomIndex)
        // 负数防御
        LibraryState.updateRandomIndex(-4)
        assertEquals(0, LibraryState.randomIndex)
        LibraryState.home()
    }
}
