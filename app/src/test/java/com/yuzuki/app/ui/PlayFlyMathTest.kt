package com.yuzuki.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「文件图标飞进播放器图标」的轨迹规则：两轴缓动不同（横向 smoothstep、纵向加速下落）、
 * 两端必须精确落在起止点、尺寸单调缩小、并且是「落地那一刻才完全透明」。
 *
 * 这些断言钉住的是观感背后的数值：起手几乎竖直、末段才横向滑入、落点不偏不差。
 */
class PlayFlyMathTest {

    @Test
    fun `两端精确落在起点与落点`() {
        val from = Pair(120f, 900f)
        val to = Pair(300f, 2400f)
        assertEquals(from.first, PlayFlyMath.x(from.first, to.first, 0f), 0.001f)
        assertEquals(from.second, PlayFlyMath.y(from.second, to.second, 0f), 0.001f)
        assertEquals(to.first, PlayFlyMath.x(from.first, to.first, 1f), 0.001f)
        assertEquals(to.second, PlayFlyMath.y(from.second, to.second, 1f), 0.001f)
    }

    @Test
    fun `横向与纵向都单调推进，不会回头`() {
        var lastX = Float.NEGATIVE_INFINITY
        var lastY = Float.NEGATIVE_INFINITY
        for (i in 0..100) {
            val t = i / 100f
            val x = PlayFlyMath.x(0f, 500f, t)
            val y = PlayFlyMath.y(0f, 2000f, t)
            assertTrue("x 在 t=$t 处回退", x >= lastX)
            assertTrue("y 在 t=$t 处回退", y >= lastY)
            lastX = x
            lastY = y
        }
    }

    @Test
    fun `纵向全程落后于线性，横向是两端都收得住的 S 曲线`() {
        // 纵向：t^1.5 恒小于 t —— 起步慢、越落越快，是「落下」而不是匀速平移
        listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f).forEach { t ->
            assertTrue("t=$t 处纵向应落后于线性", PlayFlyMath.y(0f, 1f, t) < t)
        }
        // 横向：smoothstep 两端速度为 0，所以中段领先、两端落后于线性
        assertTrue(PlayFlyMath.x(0f, 1f, 0.05f) < 0.05f)
        assertTrue(PlayFlyMath.x(0f, 1f, 0.95f) > 0.95f)
        // 对称：前半程 + 后半程刚好走完全程，中点正好一半
        assertEquals(1f, PlayFlyMath.x(0f, 1f, 0.25f) + PlayFlyMath.x(0f, 1f, 0.75f), 0.0001f)
        assertEquals(0.5f, PlayFlyMath.x(0f, 1f, 0.5f), 0.0001f)
    }

    @Test
    fun `尺寸从起始值单调缩到落点值`() {
        assertEquals(PlayFlyMath.SIZE_START_DP, PlayFlyMath.size(t = 0f), 0.001f)
        assertEquals(PlayFlyMath.SIZE_END_DP, PlayFlyMath.size(t = 1f), 0.001f)
        var last = Float.MAX_VALUE
        for (i in 0..50) {
            val s = PlayFlyMath.size(t = i / 50f)
            assertTrue("尺寸应单调缩小", s <= last + 0.0001f)
            last = s
        }
        assertTrue(PlayFlyMath.SIZE_END_DP < PlayFlyMath.SIZE_START_DP)
    }

    @Test
    fun `前段实心，落地时刚好透明`() {
        assertEquals(1f, PlayFlyMath.alpha(0f), 0.0001f)
        assertEquals(1f, PlayFlyMath.alpha(PlayFlyMath.FADE_FROM), 0.0001f)
        assertEquals(0f, PlayFlyMath.alpha(1f), 0.0001f)
        // 中点还没开始淡出：飞行的绝大部分是可看清的
        assertEquals(1f, PlayFlyMath.alpha(0.5f), 0.0001f)
        // 淡出段单调递减
        assertTrue(PlayFlyMath.alpha(0.85f) > PlayFlyMath.alpha(0.95f))
    }

    @Test
    fun `越界与非法输入被夹到合法区间`() {
        assertEquals(0f, PlayFlyMath.smooth(-1f), 0.0001f)
        assertEquals(1f, PlayFlyMath.smooth(2f), 0.0001f)
        // NaN 视为「还没开始」：位置在起点、尺寸最大、完全实心（不会闪一下空白或透明）
        assertEquals(0f, PlayFlyMath.fall(Float.NaN), 0.0001f)
        assertEquals(1f, PlayFlyMath.alpha(Float.NaN), 0.0001f)
        assertEquals(PlayFlyMath.SIZE_START_DP, PlayFlyMath.size(t = Float.NaN), 0.0001f)
    }
}
