package com.yuzuki.app.ui

/**
 * 播放列表拖动排序的「按格换位」几何（纯函数，JVM 可测）。
 *
 * 2026-11-30 重做：旧实现拖动期间完全不动队列顺序，只靠 `translationY` 跟手，
 * 被拖行的**布局槽位**就永远停在原下标上 —— 贴边自动滚动时槽位被推出可视区、
 * 被 LazyColumn 回收，手势跟着消失（「拖到最上面、按住那项消失后脱手」）。
 *
 * 现在改成「跨过半行就换一格位置」：视觉位置先算成相对当前槽位的残差，
 * 超过 ±半行就把下标挪一格、残差减/加一个行高，直到落回 ±半行内。
 * 这样槽位始终追着视觉位置，永远落在可视区里；残差也不会累积成跑出屏幕的平移。
 */
object PlaylistSlotMath {

    /** 一次归一化的结果。 */
    data class Slot(
        /** 归一化后的下标（换位要落到这个位置）。 */
        val index: Int,
        /** 相对该下标的绘制残差，绝对值不超过半个行高。 */
        val residual: Float,
    )

    /**
     * 把 [residual]（视觉位置 − 当前槽位顶边）归一化到 ±半行以内。
     *
     * - 一次手指移动可能跨好几行（快速拖动 / 贴边滚动），所以用循环一直换到落回半行内；
     * - 已经在首 / 末位时不再换位，残差直接夹在 ±半行：行会「钉」在边上，不会被画到可视区外；
     * - [rowHeight] 非正（还没量到行高）时原样返回，调用方等下一帧再算。
     */
    fun settle(index: Int, residual: Float, rowHeight: Float, lastIndex: Int): Slot {
        if (rowHeight <= 0f || lastIndex < 0) return Slot(index, residual)
        var i = index.coerceIn(0, lastIndex)
        var r = residual
        val half = rowHeight / 2f
        // 正常最多换两三格；上限只是防脏数据死循环
        var guard = 0
        while (guard++ < 64) {
            if (r > half && i < lastIndex) {
                i++
                r -= rowHeight
            } else if (r < -half && i > 0) {
                i--
                r += rowHeight
            } else {
                break
            }
        }
        return Slot(i, r.coerceIn(-half, half))
    }
}
