package com.yuzuki.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 左侧抽屉面板的纯几何：滑入手势基准宽度、面板宽度（88% 屏宽，上限 420dp）、
 * 圆钮尺寸（48dp 触控下限）与底层对话箭头的水平对位（对准当前选中的类型按钮中心）。
 */
class DrawerGeometryTest {

    @Test
    fun `滑入基准宽度按屏宽比例`() {
        // 360dp 屏 → 288dp（360 × 0.8）
        assertEquals(288f, DrawerGeometry.swipeDp(360f), 0.01f)
        // 极窄屏按 240dp 兜底，避免滑一点点就全开
        assertEquals(192f, DrawerGeometry.swipeDp(240f), 0.01f)
        assertEquals(192f, DrawerGeometry.swipeDp(200f), 0.01f)
    }

    @Test
    fun `面板宽度取屏宽比例且不超过上限`() {
        // 360dp 屏 → 316.8dp，右侧剩约 43dp 压暗区可点关闭
        assertEquals(316.8f, DrawerGeometry.panelWidthDp(360f), 0.01f)
        assertTrue(DrawerGeometry.panelWidthDp(360f) < 360f)
        // 极窄屏按 240dp 兜底：240 × 0.88 = 211.2
        assertEquals(211.2f, DrawerGeometry.panelWidthDp(200f), 0.01f)
        // 平板 / 横屏封顶 420dp，不会拉得过宽
        assertEquals(420f, DrawerGeometry.panelWidthDp(600f), 0.01f)
        assertEquals(420f, DrawerGeometry.panelWidthDp(800f), 0.01f)
    }

    @Test
    fun `圆钮为 48dp 触控下限且间距走 4dp 栅格`() {
        assertEquals(48f, DrawerGeometry.CIRCLE_DP, 0.01f)
        assertTrue(DrawerGeometry.CIRCLE_DP >= 48f)
        // 48 × 0.5 = 24dp，正好是 Material 标准图标尺寸
        assertEquals(24f, DrawerGeometry.CIRCLE_DP * DrawerGeometry.ICON_RATIO, 0.01f)
        assertEquals(0f, DrawerGeometry.GAP_DP % 4f, 0.01f)
        assertEquals(4, DrawerGeometry.TYPE_COLUMNS)
    }

    @Test
    fun `对话箭头水平对准当前选中的类型按钮中心`() {
        // 内容区宽 300dp 等分 4 格，每格 75dp，中心分别在 37.5 / 112.5 / 187.5 / 262.5
        assertEquals(37.5f, DrawerGeometry.arrowCenterDp(0, 300f), 0.01f)
        assertEquals(112.5f, DrawerGeometry.arrowCenterDp(1, 300f), 0.01f)
        assertEquals(187.5f, DrawerGeometry.arrowCenterDp(2, 300f), 0.01f)
        assertEquals(262.5f, DrawerGeometry.arrowCenterDp(3, 300f), 0.01f)
        // 越界下标夹到首 / 尾，不会把箭头画出面板
        assertEquals(37.5f, DrawerGeometry.arrowCenterDp(-1, 300f), 0.01f)
        assertEquals(262.5f, DrawerGeometry.arrowCenterDp(9, 300f), 0.01f)
        // 按 360dp 屏的实际内容区（面板 316.8 − 左右内距 32 = 284.8）验证第 1 个按钮
        val rowWidth = DrawerGeometry.panelWidthDp(360f) - 32f
        assertEquals(284.8f, rowWidth, 0.01f)
        assertEquals(35.6f, DrawerGeometry.arrowCenterDp(0, rowWidth), 0.01f)
    }
}
