package com.yuzuki.app.ui

/**
 * 胶囊换行的「少行数」分组（纯函数，JVM 可测）。
 *
 * 卡片上的声优胶囊原来是按输入顺序贪心换行：`1 2 3 4` 一旦名字长短不齐，
 * 就会出现「一个占一行、共四行」的浪费；其实 `1 + 4`、`2 + 3` 两行就能放下。
 * 这里做一个真正的**分行最优解**：先只保证行数最少（能塞两行就绝不用三行），
 * 行数相同时再让各行尽量均衡（剩余宽度平方和最小），避免「一行挤满、一行空一半」。
 *
 * 采用「枚举集合划分」的精确解：每项依次尝试放进任一已有行（放不下就换新行），
 * n = 4 时只有 15 种划分、n = 6 时 203 种，纯整数比较，开销可以忽略；
 * 超过 [MAX_EXACT] 个胶囊直接退回贪心（那种情况下一屏也放不下，均衡没有意义）。
 */
object ChipPacking {

    /** 精确解的项数上限；再多就走贪心，避免组合爆炸。 */
    const val MAX_EXACT = 6

    /**
     * 把 [widths]（每个胶囊的实测像素宽）分到若干行，每行宽度 + 间距不超过 [maxWidth]。
     *
     * @return 每行一组下标；行按「行内最小下标」升序排列，行内下标升序 ——
     *         摆放时就从左到右、从上到下的自然阅读顺序，用户看到的还是原来的胶囊。
     */
    fun pack(widths: List<Int>, maxWidth: Int, gap: Int): List<List<Int>> {
        if (widths.isEmpty()) return emptyList()
        // 宽度不受限（外层没给上界）：一行摆完，不用算
        if (maxWidth >= Int.MAX_VALUE / 2) return listOf(widths.indices.toList())
        if (widths.size > MAX_EXACT || maxWidth <= 0) return greedy(widths, maxWidth, gap)

        val best = ArrayList<ArrayList<Int>>()
        var bestRows = Int.MAX_VALUE
        var bestCost = Long.MAX_VALUE
        val current = ArrayList<ArrayList<Int>>()

        fun rowWidth(row: List<Int>): Int {
            if (row.isEmpty()) return 0
            var sum = 0
            row.forEachIndexed { i, idx ->
                if (i > 0) sum += gap
                sum += widths[idx]
            }
            return sum
        }

        fun search(index: Int) {
            // 剪枝：行数已经多于当前最优，后面每项各占一行也不会更好
            if (current.size > bestRows) return
            if (index == widths.size) {
                var cost = 0L
                current.forEach { row ->
                    val rest = (maxWidth - rowWidth(row)).toLong()
                    cost += rest * rest
                }
                if (current.size < bestRows || cost < bestCost) {
                    bestRows = current.size
                    bestCost = cost
                    best.clear()
                    current.forEach { best.add(ArrayList(it)) }
                }
                return
            }

            val need = widths[index]
            // 只尝试「本项之前已经存在的行」：这里必须按下标遍历 —— 递归里会临时给 current
            // 追加新行，用迭代器遍历会被判成并发修改
            val rowCount = current.size
            for (i in 0 until rowCount) {
                val row = current[i]
                // 只有间距 + 自身宽度还能塞得下才并入这一行
                if (rowWidth(row) + gap + need <= maxWidth) {
                    row.add(index)
                    search(index + 1)
                    row.removeAt(row.size - 1)
                }
            }
            // 单独开一行（自身超宽也只能独占一行，由外层裁切处理）
            current.add(arrayListOf(index))
            search(index + 1)
            current.removeAt(current.size - 1)
        }

        search(0)

        return best
            .map { row -> row.sorted() }
            .sortedBy { row -> row.first() }
    }

    /** 可调顺序的最优解项数上限：再多走「长标签优先」顺序贪心。 */
    const val MAX_ORDER_EXACT = 8

    /**
     * 详情页「类型」行的标签重排：可以改变标签顺序，求**行数最少**的排布。
     *
     * 与 [pack] 不同，本函数允许打乱输入顺序 —— 每行内按实测宽度从长到短排列
     * （长标签在前、短标签填缝）。行数相同时**优先把靠前的行填满**：
     * 先让第一行剩余宽度最小，再看第二行……（不采用「各行剩余相等」的均分方案，
     * 否则两行都只用到一半，第一行右边会空出一大截，看起来像还能再放却没放）。
     * [firstRowExtra] 是首行行首被「类型」标签占掉的宽度（含标签后的间距），
     * 第一行容量相应变小，其余行仍是整行容量。
     *
     * @return 每行一组原始下标（行内已按宽度降序）；项数超过 [MAX_ORDER_EXACT] 时
     *         退回「全量按宽度降序 + 顺序贪心」，仍保证覆盖每一项。
     */
    fun packOrdered(
        widths: List<Int>,
        maxWidth: Int,
        gap: Int,
        firstRowExtra: Int = 0,
    ): List<List<Int>> {
        if (widths.isEmpty()) return emptyList()
        val extra = firstRowExtra.coerceAtLeast(0)
        if (maxWidth >= Int.MAX_VALUE / 2) {
            // 宽度不受限：一行摆完，行内仍按长到短排
            return listOf(widths.indices.sortedWith(
                compareByDescending<Int> { widths[it] }.thenBy { it },
            ))
        }
        if (maxWidth <= 0) return widths.indices.map { listOf(it) }
        if (widths.size > MAX_ORDER_EXACT) return greedyLongFirst(widths, maxWidth, gap, extra)

        val best = ArrayList<ArrayList<Int>>()
        var bestRows = Int.MAX_VALUE
        var bestRest: List<Int> = emptyList()
        val current = ArrayList<ArrayList<Int>>()

        fun rowWidth(row: List<Int>, first: Boolean): Int {
            if (row.isEmpty()) return 0
            var sum = if (first) extra else 0
            row.forEachIndexed { i, idx ->
                if (i > 0) sum += gap
                sum += widths[idx]
            }
            return sum
        }

        fun search(index: Int) {
            if (current.size > bestRows) return
            if (index == widths.size) {
                // 同一组行可以任意换顺序展示：挑「放得进首行容量且最满」的一行当第一行，
                // 其余行按宽度从大到小排（让靠前的行尽量满）
                val base = current.map { rowWidth(it, false) }
                var first = -1
                var firstUsed = Int.MIN_VALUE
                for (i in current.indices) {
                    val used = base[i] + extra
                    if (used <= maxWidth && used > firstUsed) {
                        first = i
                        firstUsed = used
                    }
                }
                if (first < 0) first = 0
                val order = ArrayList<Int>(current.size)
                order.add(first)
                current.indices
                    .filter { it != first }
                    .sortedWith(compareByDescending<Int> { base[it] }.thenBy { it })
                    .forEach { order.add(it) }
                val rests = order.map { r ->
                    if (r == first) maxWidth - (base[r] + extra) else maxWidth - base[r]
                }
                // 行数优先；行数相同按剩余宽度字典序（第一行剩余最小者优先，依次往后）
                var better = current.size < bestRows
                if (!better && current.size == bestRows) {
                    for (k in rests.indices) {
                        if (rests[k] != bestRest[k]) {
                            better = rests[k] < bestRest[k]
                            break
                        }
                    }
                }
                if (better) {
                    bestRows = current.size
                    bestRest = rests
                    best.clear()
                    order.forEach { best.add(ArrayList(current[it])) }
                }
                return
            }

            val need = widths[index]
            val rowCount = current.size
            for (i in 0 until rowCount) {
                val row = current[i]
                val used = rowWidth(row, i == 0)
                val next = if (row.isEmpty()) need else used + gap + need
                if (next <= maxWidth) {
                    row.add(index)
                    search(index + 1)
                    row.removeAt(row.size - 1)
                }
            }
            // 单独开一行：已有一行以上时不再受首行 extra 限制
            current.add(arrayListOf(index))
            search(index + 1)
            current.removeAt(current.size - 1)
        }

        search(0)

        // 行内长标签在前；首行保持第一（它带着「类型」标签的缩进），其余行保持生成顺序
        return best.map { row ->
            row.sortedWith(compareByDescending<Int> { widths[it] }.thenBy { it })
        }
    }

    /** [packOrdered] 的超上限兜底：全部标签按宽度降序，再顺序贪心换行。 */
    private fun greedyLongFirst(
        widths: List<Int>,
        maxWidth: Int,
        gap: Int,
        firstRowExtra: Int,
    ): List<List<Int>> {
        val order = widths.indices.sortedWith(
            compareByDescending<Int> { widths[it] }.thenBy { it },
        )
        val rows = mutableListOf<MutableList<Int>>()
        var rowWidth = 0
        order.forEach { index ->
            val w = widths[index]
            val row = rows.lastOrNull()
            if (row == null) {
                rows.add(mutableListOf(index))
                rowWidth = firstRowExtra + w
                return@forEach
            }
            val need = rowWidth + gap + w
            if (need > maxWidth) {
                rows.add(mutableListOf(index))
                rowWidth = w
            } else {
                row.add(index)
                rowWidth = need
            }
        }
        return rows
    }

    /** 原顺序贪心换行（旧行为），也用于项数超过 [MAX_EXACT] 的兜底。 */
    fun greedy(widths: List<Int>, maxWidth: Int, gap: Int): List<List<Int>> {
        if (widths.isEmpty()) return emptyList()
        val rows = mutableListOf<MutableList<Int>>()
        var rowWidth = 0
        widths.forEachIndexed { index, w ->
            val row = rows.lastOrNull()
            if (row.isNullOrEmpty()) {
                rows.add(mutableListOf(index))
                rowWidth = w
                return@forEachIndexed
            }
            val need = rowWidth + gap + w
            if (maxWidth > 0 && need > maxWidth) {
                rows.add(mutableListOf(index))
                rowWidth = w
            } else {
                row.add(index)
                rowWidth = need
            }
        }
        return rows
    }
}
