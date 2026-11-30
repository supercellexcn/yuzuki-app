package com.yuzuki.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 定时关闭的纯数值换算：档位、吸附、剩余格式化、到期判定。
 *
 * 计时本身在 PlaybackController 里（依赖 Handler / SystemClock），不在这里测；
 * 这里只钉住「手指位置 ↔ 固定档位」和「剩余时间显示」这两处最容易写错的边界。
 */
class SleepTimerTest {

    @Test
    fun 档位从关开始每十五分钟一档到九十分钟() {
        assertEquals(listOf(0, 15, 30, 45, 60, 75, 90), SleepTimer.stops)
        assertEquals(0, SleepTimer.minutesAt(0))
        assertEquals(90, SleepTimer.minutesAt(SleepTimer.stops.lastIndex))
        // 越界下标一律收敛到两端，防止面板高度变化时算出非法档位
        assertEquals(0, SleepTimer.minutesAt(-3))
        assertEquals(90, SleepTimer.minutesAt(99))
    }

    @Test
    fun 纵向位置吸附到最近档位() {
        // 条顶 = 最大档（90），条底 = 关
        assertEquals(6, SleepTimer.indexAtFraction(0f))
        assertEquals(0, SleepTimer.indexAtFraction(1f))
        assertEquals(3, SleepTimer.indexAtFraction(0.5f))
        // 半档以内吸附到原档，超过半档才跳到下一档
        assertEquals(6, SleepTimer.indexAtFraction(0.08f))
        assertEquals(5, SleepTimer.indexAtFraction(0.09f))
        // 越界拖动不会越出「关 / 90」
        assertEquals(6, SleepTimer.indexAtFraction(-2f))
        assertEquals(0, SleepTimer.indexAtFraction(3f))
    }

    @Test
    fun 档位与纵向位置互逆() {
        SleepTimer.stops.indices.forEach { index ->
            assertEquals(index, SleepTimer.indexAtFraction(SleepTimer.fractionAt(index)))
        }
        assertEquals(1f, SleepTimer.fractionAt(0), 0.0001f)
        assertEquals(0f, SleepTimer.fractionAt(SleepTimer.stops.lastIndex), 0.0001f)
    }

    @Test
    fun 剩余时间向上取整显示成分秒() {
        assertEquals("0:00", SleepTimer.remainingText(0))
        assertEquals("0:01", SleepTimer.remainingText(1))
        assertEquals("0:01", SleepTimer.remainingText(999))
        assertEquals("0:01", SleepTimer.remainingText(1000))
        assertEquals("1:00", SleepTimer.remainingText(59_001))
        assertEquals("12:34", SleepTimer.remainingText(754_000))
        assertEquals("90:00", SleepTimer.remainingText(90 * 60_000L))
        // 负数（时钟抖动）不显示负号
        assertEquals("0:00", SleepTimer.remainingText(-500))
    }

    @Test
    fun 已设定的剩余时间回填到最近档位() {
        assertEquals(0, SleepTimer.indexForRemaining(0))
        assertEquals(1, SleepTimer.indexForRemaining(1))
        // 14 分钟落在 15 档（就近取整），16 分钟同样回 15
        assertEquals(1, SleepTimer.indexForRemaining(14 * 60_000L))
        assertEquals(1, SleepTimer.indexForRemaining(16 * 60_000L))
        assertEquals(2, SleepTimer.indexForRemaining(23 * 60_000L))
        assertEquals(6, SleepTimer.indexForRemaining(89 * 60_000L))
        // 超过上限也不会算出第 8 档
        assertEquals(6, SleepTimer.indexForRemaining(240 * 60_000L))
    }

    @Test
    fun 到期判定只看有效终点() {
        assertFalse(SleepTimer.expired(nowMs = 1_000, endsAtMs = 0))
        assertFalse(SleepTimer.expired(nowMs = 999, endsAtMs = 1_000))
        assertTrue(SleepTimer.expired(nowMs = 1_000, endsAtMs = 1_000))
        assertTrue(SleepTimer.expired(nowMs = 5_000, endsAtMs = 1_000))
    }

    @Test
    fun 分钟换算毫秒() {
        assertEquals(0L, SleepTimer.durationMs(0))
        assertEquals(900_000L, SleepTimer.durationMs(15))
        assertEquals(5_400_000L, SleepTimer.durationMs(90))
        assertEquals(0L, SleepTimer.durationMs(-15))
    }

    @Test
    fun 顶部大字与单位() {
        assertEquals("关", SleepTimer.valueText(0))
        assertEquals("", SleepTimer.unitText(0))
        assertEquals("30", SleepTimer.valueText(30))
        assertEquals("分", SleepTimer.unitText(30))
    }
}
