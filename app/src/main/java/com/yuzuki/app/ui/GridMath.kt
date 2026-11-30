package com.yuzuki.app.ui

/**
 * 作品卡片网格的间距与列宽（库页 / 收藏页 / 历史页共用的唯一来源）。
 *
 * 2026-11-30 收紧：页面左右内距 20 → 14、列缝 16 → 10、行缝 16 → 12，
 * 2 列卡片在 360dp 屏上从 152dp 变宽到 161dp（左右不再空那么多，列与列也更靠在一起）。
 * 行缝与列缝分成两个值：只收紧「左右」会把行挤成一条缝，分开后才能各取所需。
 *
 * 列宽必须是**整数像素**：两列瀑布流各自累加 y，列宽差 1px 就会一路放大
 * （实测 1280px 屏分列 557 / 556，卡片越高错位越明显），所以统一由 [cellWidthPx] 算。
 */
object GridMath {
    /** 页面左右内距（dp）。 */
    const val PAD_H = 14

    /** 列间距（dp）。 */
    const val GAP_H = 10

    /** 行间距（dp）。 */
    const val GAP_V = 12

    /**
     * 一列的整数像素宽度：扣掉左右内距与 (columns-1) 条列缝后均分。
     *
     * 除不尽的余数直接舍弃（宁可两列都窄 0.x px，也不要各列不等宽）。
     */
    fun cellWidthPx(totalWidthPx: Int, padPx: Int, gapPx: Int, columns: Int): Int {
        val cols = columns.coerceAtLeast(1)
        val usable = totalWidthPx - padPx * 2 - gapPx * (cols - 1)
        return (usable / cols).coerceAtLeast(0)
    }
}
