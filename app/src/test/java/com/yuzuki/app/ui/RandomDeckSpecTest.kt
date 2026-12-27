package com.yuzuki.app.ui

import com.yuzuki.app.data.FilterCond
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 随机推荐浮层的纯逻辑：
 * - 卡片覆盖搜索栏且上/左/右留白一致；底部给圆形按钮留位；每次请求 10 个；
 * - 滑到已加载的最后一张（第 10、20… 张）再追加下一批；
 * - 浮层打开时屏蔽库页 Tab 横滑 / 筛选侧栏手势 / 底层下拉；
 * - 当前卡片序号跨 Tab 保留、换批或退出归零。
 */
class RandomDeckSpecTest {

    @Test
    fun `卡片覆盖搜索栏且顶边距等于左右留白，每次请求10个`() {
        assertTrue(RandomDeckSpec.BACK_SIZE >= 48)
        assertTrue(RandomDeckSpec.CARD_MAX_WIDTH > RandomDeckSpec.CARD_PAD_H * 2)
        // 顶边距 = 左右留白：卡片上移盖住搜索栏，距通知栏与左右边框一致
        assertEquals(RandomDeckSpec.CARD_PAD_H, RandomDeckSpec.CARD_TOP_INSET)
        // 底部按钮区：间距 + 按钮 + 底部间距
        assertEquals(
            RandomDeckSpec.EXIT_GAP + RandomDeckSpec.BACK_SIZE + RandomDeckSpec.EXIT_BOTTOM_PAD,
            RandomDeckSpec.EXIT_RESERVE,
        )
        assertEquals(RandomDeckSpec.PAGE_SIZE, 10)
        // 卡片 / 按钮圆角 = 标签圆角（4dp），不再用大圆角
        assertEquals(4, RandomDeckSpec.CARD_RADIUS)
        // 左右长条按钮：距屏幕边缘 = 卡片左右留白，距圆形控件 = 两倍该留白
        assertEquals(RandomDeckSpec.CARD_PAD_H, RandomDeckSpec.CARD_TOP_INSET)
        assertEquals(RandomDeckSpec.CARD_PAD_H * 2, RandomDeckSpec.CONTROL_GAP)
        assertTrue(RandomDeckSpec.CLOSE_ICON < RandomDeckSpec.BACK_SIZE)
    }

    @Test
    fun `滑到已加载的最后一张才追加下一批10个`() {
        // 首批 10 个：第 9 张（下标 8）不请求，第 10 张（下标 9）触发
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 8, loadedCount = 10, loading = false, endReached = false))
        assertTrue(RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 9, loadedCount = 10, loading = false, endReached = false))
        // 追加到 20 个后：回到第 10 张不再触发，第 20 张（下标 19）才再请求
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 9, loadedCount = 20, loading = false, endReached = false))
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 18, loadedCount = 20, loading = false, endReached = false))
        assertTrue(RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 19, loadedCount = 20, loading = false, endReached = false))
        // 以此类推：第 30 张（下标 29）再请求 40
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 28, loadedCount = 30, loading = false, endReached = false))
        assertTrue(RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 29, loadedCount = 30, loading = false, endReached = false))
        // 正在请求 / 已抽干 / 空列表都不重复请求
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 9, loadedCount = 10, loading = true, endReached = false))
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 9, loadedCount = 10, loading = false, endReached = true))
        assertTrue(!RandomDeckSpec.shouldLoadMoreRandom(currentIndex = 0, loadedCount = 0, loading = false, endReached = false))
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
    fun `库列表指纹只含常规条件，开关随机不触发库列表重置`() {
        LibraryState.home()
        fun seed() = RandomDeckSpec.libraryFingerprintSeed(
            query = LibraryState.query,
            sort = LibraryState.sort,
            order = LibraryState.order,
            conds = LibraryState.conds,
        )
        val normal = seed()
        // 进入 / 换批 / 退出随机：库列表指纹必须不变（否则会清空列表、回顶、重新请求 → 闪一下）
        LibraryState.pullRandom()
        assertEquals(normal, seed())
        LibraryState.pullRandom()
        assertEquals(normal, seed())
        LibraryState.exitRandom()
        assertEquals(normal, seed())
        // 真正的筛选条件变化仍会改变指纹
        assertNotEquals(normal, RandomDeckSpec.libraryFingerprintSeed("测试", "added", "desc", emptyList()))
        assertNotEquals(
            normal,
            RandomDeckSpec.libraryFingerprintSeed("", "added", "desc", listOf(FilterCond("tag", "耳语"))),
        )
        LibraryState.home()
    }

    @Test
    fun `随机卡片序号跨 Tab 保留并在换批退出时归零`() {
        LibraryState.home()
        LibraryState.pullRandom()
        assertEquals(0, LibraryState.randomIndex)
        LibraryState.updateRandomIndex(3)
        assertEquals(3, LibraryState.randomIndex)
        // 同一次随机里（含追加下一批 10 个）再记序号不会被重置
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
