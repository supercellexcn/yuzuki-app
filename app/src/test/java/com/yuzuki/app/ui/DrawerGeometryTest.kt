package com.yuzuki.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 左侧抽屉面板的纯几何：滑入手势基准宽度、面板宽度（100% 屏宽）、
 * 圆钮尺寸（48dp 触控下限）与底层对话箭头的水平对位（对准当前选中的类型按钮中心）。
 */
class DrawerGeometryTest {

    @Test
    fun `滑入基准宽度与面板等宽，面板 1 比 1 跟手`() {
        // 360dp 屏：基准宽 = 360 × 1.0 = 360dp（与整屏宽面板等宽）
        assertEquals(360f, DrawerGeometry.swipeDp(360f), 0.01f)
        // 位移基准与面板宽必须相等，否则面板会比手指多走一截（旧版 0.8 基准 = 1.25 倍速）
        assertEquals(DrawerGeometry.panelWidthDp(360f), DrawerGeometry.swipeDp(360f), 0.01f)
        assertEquals(DrawerGeometry.panelWidthDp(600f), DrawerGeometry.swipeDp(600f), 0.01f)
        // 极窄屏按 240dp 兜底，避免滑一点点就全开
        assertEquals(240f, DrawerGeometry.swipeDp(240f), 0.01f)
        assertEquals(240f, DrawerGeometry.swipeDp(200f), 0.01f)
    }

    @Test
    fun `面板宽度为整屏宽`() {
        // 360dp 屏 → 360dp（100% 屏宽，不再留右侧压暗条）
        assertEquals(360f, DrawerGeometry.panelWidthDp(360f), 0.01f)
        assertEquals(600f, DrawerGeometry.panelWidthDp(600f), 0.01f)
        // 极窄屏按 240dp 兜底
        assertEquals(240f, DrawerGeometry.panelWidthDp(200f), 0.01f)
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
    fun `对话箭头水平对准当前选中的类型按钮中心且整组居中`() {
        // 内容区宽 328dp（360 屏 − 左右内距 32），4 × 48dp 按钮 + 3 × 20dp 间距 = 252dp 整组居中
        // 起点 (328 − 252) / 2 = 38，圆心依次 62 / 130 / 198 / 266
        assertEquals(62f, DrawerGeometry.arrowCenterDp(0, 328f), 0.01f)
        assertEquals(130f, DrawerGeometry.arrowCenterDp(1, 328f), 0.01f)
        assertEquals(198f, DrawerGeometry.arrowCenterDp(2, 328f), 0.01f)
        assertEquals(266f, DrawerGeometry.arrowCenterDp(3, 328f), 0.01f)
        // 整组关于行中心对称：首尾圆心之和 = 行宽
        val first = DrawerGeometry.arrowCenterDp(0, 328f)
        val last = DrawerGeometry.arrowCenterDp(3, 328f)
        assertEquals(328f, first + last, 0.01f)
        // 越界下标夹到首 / 尾，不会把箭头画出面板
        assertEquals(62f, DrawerGeometry.arrowCenterDp(-1, 328f), 0.01f)
        assertEquals(266f, DrawerGeometry.arrowCenterDp(9, 328f), 0.01f)
        // 按钮组宽度 = 4 × 48 + 3 × 20 = 252，明显窄于整行（间距收紧、更靠中间）
        val group = DrawerGeometry.TYPE_COLUMNS * DrawerGeometry.CIRCLE_DP +
            (DrawerGeometry.TYPE_COLUMNS - 1) * DrawerGeometry.TYPE_GAP_DP
        assertEquals(252f, group, 0.01f)
        assertTrue(group < 328f)
    }
}
