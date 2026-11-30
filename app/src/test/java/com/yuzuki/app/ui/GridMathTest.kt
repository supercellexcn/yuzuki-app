package com.yuzuki.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片网格的整数列宽：两列瀑布流各自累加 y，列宽必须严格相等，
 * 所以这里钉住「除不尽时只舍不入」以及「列宽 + 缝 + 内距不超出屏宽」。
 */
class GridMathTest {

    @Test
    fun `1080px 屏 3 倍密度两列各 161dp`() {
        // 360dp 屏 → 左右各 14dp(42px)、列缝 10dp(30px)，可用 1080-84-30=966，两列各 483px = 161dp
        assertEquals(483, GridMath.cellWidthPx(totalWidthPx = 1080, padPx = 42, gapPx = 30, columns = 2))
    }

    @Test
    fun `除不尽时只舍不入，两列严格等宽`() {
        // 1079-84-30=965 → 482（余 1px 舍弃）；两列 × 482 + 30 + 84 = 1078 ≤ 1079
        val cell = GridMath.cellWidthPx(totalWidthPx = 1079, padPx = 42, gapPx = 30, columns = 2)
        assertEquals(482, cell)
        assertTrue(cell * 2 + 30 + 84 <= 1079)
    }

    @Test
    fun `三列时列缝按 columns-1 条扣`() {
        // 1280-84-60=1136 → 378，余 2px 舍弃；378*3+60+84=1278 ≤ 1280
        val cell = GridMath.cellWidthPx(totalWidthPx = 1280, padPx = 42, gapPx = 30, columns = 3)
        assertEquals(378, cell)
        assertTrue(cell * 3 + 60 + 84 <= 1280)
    }

    @Test
    fun `单列没有列缝`() {
        assertEquals(1080 - 84, GridMath.cellWidthPx(totalWidthPx = 1080, padPx = 42, gapPx = 30, columns = 1))
    }

    @Test
    fun `宽度不够时返回 0 且不抛异常`() {
        assertEquals(0, GridMath.cellWidthPx(totalWidthPx = 50, padPx = 42, gapPx = 30, columns = 2))
        assertEquals(0, GridMath.cellWidthPx(totalWidthPx = 0, padPx = 0, gapPx = 0, columns = 0))
    }

    @Test
    fun `收紧后的间距取值`() {
        assertEquals(14, GridMath.PAD_H)
        assertEquals(10, GridMath.GAP_H)
        assertEquals(12, GridMath.GAP_V)
    }
}
