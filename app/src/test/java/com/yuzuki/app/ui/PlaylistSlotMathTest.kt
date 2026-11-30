package com.yuzuki.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放列表拖动的「按格换位」几何：残差必须在 ±半行内、跨半行就换位、
 * 到头钉在边上（残差不能累积成跑出屏幕的平移，否则行会被 LazyColumn 回收 → 手势中断）。
 */
class PlaylistSlotMathTest {

    private val row = 60f

    @Test
    fun `半行以内不换位`() {
        val slot = PlaylistSlotMath.settle(index = 3, residual = 29f, rowHeight = row, lastIndex = 9)
        assertEquals(3, slot.index)
        assertEquals(29f, slot.residual, 0.001f)
    }

    @Test
    fun `越过半行换一格`() {
        // 31 > 30 → 换到 4，残差 31 - 60 = -29
        val slot = PlaylistSlotMath.settle(index = 3, residual = 31f, rowHeight = row, lastIndex = 9)
        assertEquals(4, slot.index)
        assertEquals(-29f, slot.residual, 0.001f)
    }

    @Test
    fun `快速拖动一次跨三格`() {
        // 残差 3.4 行 → 换 3 格，剩 0.4 行（24px）
        val slot = PlaylistSlotMath.settle(index = 1, residual = 3.4f * row, rowHeight = row, lastIndex = 9)
        assertEquals(4, slot.index)
        assertEquals(24f, slot.residual, 0.001f)
    }

    @Test
    fun `往上拖同样按半行换位`() {
        // -2.5 行 → 上移两格，残差 -150 + 120 = -30（正好半行，不再继续换）
        val slot = PlaylistSlotMath.settle(index = 5, residual = -2.5f * row, rowHeight = row, lastIndex = 9)
        assertEquals(3, slot.index)
        assertEquals(-30f, slot.residual, 0.001f)
    }

    @Test
    fun `已经到首位时钉在边上，残差不出半行`() {
        val slot = PlaylistSlotMath.settle(index = 0, residual = -500f, rowHeight = row, lastIndex = 9)
        assertEquals(0, slot.index)
        assertTrue(kotlin.math.abs(slot.residual) <= row / 2f)
        assertEquals(-30f, slot.residual, 0.001f)
    }

    @Test
    fun `已经到末位时钉在边上`() {
        val slot = PlaylistSlotMath.settle(index = 9, residual = 500f, rowHeight = row, lastIndex = 9)
        assertEquals(9, slot.index)
        assertEquals(30f, slot.residual, 0.001f)
    }

    @Test
    fun `行高还没量到时原样返回，等下一帧`() {
        val slot = PlaylistSlotMath.settle(index = 2, residual = 42f, rowHeight = 0f, lastIndex = 9)
        assertEquals(2, slot.index)
        assertEquals(42f, slot.residual, 0.001f)
    }

    @Test
    fun `下标越界先夹进范围`() {
        val slot = PlaylistSlotMath.settle(index = 99, residual = 0f, rowHeight = row, lastIndex = 4)
        assertEquals(4, slot.index)
        assertEquals(0f, slot.residual, 0.001f)
    }
}
