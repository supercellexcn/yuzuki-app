package com.yuzuki.app.playback

import kotlin.math.roundToInt

/**
 * 定时关闭（sleep timer）的纯数值部分：固定档位、拖动吸附、剩余时间格式化、到期判定。
 *
 * 只放纯 Kotlin（不碰 Android / Compose），JVM 单测直接覆盖；
 * 真正的计时与暂停在 [PlaybackController] 里，面板只在 UI 层调用这里的换算。
 */
object SleepTimer {
    /** 档位间隔（分钟）：固定点，不是无极拖动。 */
    const val STEP_MINUTES = 15

    /** 最大档位（分钟）。 */
    const val MAX_MINUTES = 90

    /**
     * 面板刻度，**从下往上**依次是：关 / 15 / 30 / 45 / 60 / 75 / 90。
     * 下标 0 = 关闭，0 分钟即「不设定」。
     */
    val stops: List<Int> = (0..MAX_MINUTES step STEP_MINUTES).toList()

    fun minutesAt(index: Int): Int = stops[index.coerceIn(0, stops.lastIndex)]

    /**
     * 手指在刻度条上的纵向位置 → 档位下标。
     * `fraction` 0 = 条顶（最大档），1 = 条底（关闭）。
     */
    fun indexAtFraction(fraction: Float): Int {
        val last = stops.lastIndex
        val f = fraction.coerceIn(0f, 1f)
        return ((1f - f) * last).roundToInt().coerceIn(0, last)
    }

    /** 档位下标 → 纵向位置（0 = 条顶，1 = 条底），画滑块用。 */
    fun fractionAt(index: Int): Float {
        val last = stops.lastIndex
        return 1f - index.coerceIn(0, last).toFloat() / last
    }

    /** 面板顶部的大字：分钟数；0 显示「关」。 */
    fun valueText(minutes: Int): String = if (minutes <= 0) "关" else minutes.toString()

    /** 面板顶部的小字：单位；0 时不需要单位。 */
    fun unitText(minutes: Int): String = if (minutes <= 0) "" else "分"

    /**
     * 剩余毫秒 → `m:ss`，向上取整（避免最后不足 1 秒时先显示 0:00 再归零）。
     * 0 或负数返回 `0:00`。
     */
    fun remainingText(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        return "%d:%02d".format(totalSec / 60, totalSec % 60)
    }

    /**
     * 已设定的剩余时间 → 面板应高亮的档位（就近取整）。
     * 用于再次打开面板时把手柄摆回相近的固定点；未设定时停在「关」。
     */
    fun indexForRemaining(remainingMs: Long): Int {
        if (remainingMs <= 0L) return 0
        val minutes = ((remainingMs + 59_999L) / 60_000L).toFloat()
        val index = (minutes / STEP_MINUTES).roundToInt().coerceIn(1, stops.lastIndex)
        return index
    }

    /** 是否已到点：`nowMs` / `endsAtMs` 都是 elapsedRealtime 基准。 */
    fun expired(nowMs: Long, endsAtMs: Long): Boolean = endsAtMs > 0L && nowMs >= endsAtMs

    /** 分钟数 → 毫秒。 */
    fun durationMs(minutes: Int): Long = minutes.coerceAtLeast(0) * 60_000L
}
