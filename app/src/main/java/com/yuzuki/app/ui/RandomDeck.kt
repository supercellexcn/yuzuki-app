package com.yuzuki.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yuzuki.app.data.Work
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.ShapeCard
import com.yuzuki.app.ui.theme.WebColors
import com.yuzuki.app.ui.theme.YuzukiRadius
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

/** 随机推荐浮层的纯逻辑与尺寸常量（JVM 单测可直接断言）。 */
object RandomDeckSpec {
    /** 卡片左右留白（dp）。 */
    const val CARD_PAD_H = 12

    /** 卡片宽度上限（dp）：手机上占满内容宽度，平板上不至于拉得过大。 */
    const val CARD_MAX_WIDTH = 520

    /** 库页搜索栏高度（56dp 栏 + 1dp 分割线）：卡片从它下方开始，搜索栏留在浮层后面被模糊覆盖。 */
    const val TOPBAR_H = 57

    /** 搜索栏底边到卡片顶边的间隙（dp）。 */
    const val CARD_TOP_GAP = 8

    /** 卡片顶边到库页顶部的距离（dp）。 */
    const val CARD_TOP_INSET = TOPBAR_H + CARD_TOP_GAP

    /** 圆形退出按钮直径（dp，≥48dp 触控区）。 */
    const val BACK_SIZE = 56

    /** 返回图标尺寸（dp）。 */
    const val BACK_ICON = 24

    /** 卡片底边到圆形按钮的间距（dp）。 */
    const val EXIT_GAP = 10

    /** 圆形按钮到库页内容区底边（底部导航栏上沿）的间距（dp）。 */
    const val EXIT_BOTTOM_PAD = 12

    /** 卡片下方为圆形按钮预留的总高度（dp）：间距 + 按钮 + 底部间距。 */
    const val EXIT_RESERVE = EXIT_GAP + BACK_SIZE + EXIT_BOTTOM_PAD

    /** 卡片圆角（dp），复用全局卡片圆角令牌 [YuzukiRadius.Card]。 */
    val CARD_RADIUS: Int = YuzukiRadius.Card.value.toInt()

    /**
     * 批次指纹：作品顺序 / 集合变了就换 key，分页状态重建回第 1 张。
     * 同一批数据（甚至重新组合）指纹稳定，停留在当前卡片不被打断。
     */
    fun batchKey(items: List<Work>): String =
        if (items.isEmpty()) "" else items.joinToString(",") { it.rjCode }

    /** 作品下标（0 = 第 1 个推荐）→ Pager 页码：反向对应，使右滑 = 下一个、左滑 = 上一个。 */
    fun pageForIndex(index: Int, count: Int): Int {
        if (count <= 0) return 0
        return count - 1 - index.coerceIn(0, count - 1)
    }

    /** Pager 页码 → 作品下标（0 = 第 1 个推荐）。 */
    fun indexForPage(page: Int, count: Int): Int {
        if (count <= 0) return 0
        return (count - 1 - page).coerceIn(0, count - 1)
    }

    /** 库页随机浮层打开时，外层 Tab Pager 的横滑必须关闭（横滑归随机卡片切上一个/下一个）。 */
    fun tabPagerScrollEnabled(randomMode: Boolean, onLibraryTab: Boolean): Boolean =
        !(randomMode && onLibraryTab)

    /** 库页随机浮层打开时，左边缘右滑拉出筛选侧栏的手势必须关闭。 */
    fun drawerSwipeEnabled(overlayOpen: Boolean, randomOnLibraryTab: Boolean): Boolean =
        !overlayOpen && !randomOnLibraryTab

    /** 库页顶部下拉（左半屏切展示形态 / 右半屏进入随机）只在常规列表生效。 */
    fun libraryFeedPullEnabled(randomMode: Boolean): Boolean = !randomMode
}

/**
 * 随机推荐浮层内容：库界面之上的一张弹出大卡片（右侧示意图），卡片里就是详情界面（[WorkDetailScreen]
 * 的随机卡片形态），从上到下依次是：
 * ① 通栏正方形大封面（宽度 = 卡片宽） → ② 作品信息 → ③ 文件列表；不含相关推荐。
 * 底层库页（含搜索栏）的虚化与压暗由 `LibraryScreen` 负责。
 *
 * - 整个浮层区域（不只是卡片本身）都是横向分页区：普通 `HorizontalPager` 把作品顺序反过来排
 *   （页码 p ↔ 作品下标 count-1-p），从而做到：**右滑 = 下一个推荐，左滑 = 上一个**；
 *   第 1 张继续左滑 / 末张继续右滑都由 Pager 边界自然吸收（无动作）。
 * - 库页原有的横滑（切底部 Tab、左边缘拉筛选侧栏）在浮层打开时全部禁用，
 *   横向手势只用于切随机推荐；浮层内也没有任何下拉手势。
 * - 卡片下方固定居中的 56dp 圆形返回按钮退出随机（唯一出口，另有系统返回）。
 * - 当前是第几张记在 [LibraryState.randomIndex]：切到别的 Tab 再回来仍停在原卡片。
 * - 换一批 / 条件变化时按 [RandomDeckSpec.batchKey] 重置回第 1 张；进场自下向上弹出。
 */
@Composable
fun RandomDeck(
    items: List<Work>,
    onOpenWork: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalAppearance.current
    val nav = appearance.navColor
    val panelBg = WebColors.panel(nav, 1f)
    val controlBg = WebColors.control(appearance.controlAlpha)

    // 弹出动画：整体上移 + 轻微放大 + 淡入；只影响绘制，不改布局、不拦截触摸
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val enter by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "randomDeckEnter",
    )

    val batchKey = remember(items) { RandomDeckSpec.batchKey(items) }

    Box(modifier = modifier.fillMaxSize()) {
        key(batchKey) {
            val count = items.size
            // 页码与作品下标反向对应：p = count-1-index。
            // 普通 Pager 里「手指左滑 = 页码 +1」，映射后就是作品下标 -1（上一个）；
            // 「手指右滑 = 页码 -1」映射后是作品下标 +1（下一个）。
            // 第 1 张（index=0）落在最右一页，继续左滑无页可去（无效）；末张同理右滑无效。
            val startIndex = LibraryState.randomIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
            val pagerState = rememberPagerState(
                initialPage = RandomDeckSpec.pageForIndex(startIndex, count),
                pageCount = { items.size },
            )
            // 记住当前是第几张：切走 Tab 回来（组合重建）从同一张继续
            LaunchedEffect(pagerState, count) {
                snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { page ->
                    if (count > 0) LibraryState.updateRandomIndex(RandomDeckSpec.indexForPage(page, count))
                }
            }
            HorizontalPager(
                state = pagerState,
                // 邻页预组合，手指一拖详情已在，切换不空白
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = enter.coerceIn(0f, 1f)
                        // 整数像素对齐，停下后文字不被半像素采样糊掉
                        translationY = ((1f - p) * 48f).dp.toPx().roundToInt().toFloat()
                        alpha = p
                        scaleX = 0.94f + 0.06f * p
                        scaleY = 0.94f + 0.06f * p
                    },
            ) { page ->
                val work = items.getOrNull(RandomDeckSpec.indexForPage(page, count)) ?: return@HorizontalPager
                // 每个作品独立滚动状态：左右切页 / 切 Tab 回来按作品保留
                val listState = remember(work.rjCode) { LazyListState() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = RandomDeckSpec.CARD_PAD_H.dp,
                            end = RandomDeckSpec.CARD_PAD_H.dp,
                            // 顶边让开库页搜索栏：搜索栏留在浮层后面被模糊覆盖
                            top = RandomDeckSpec.CARD_TOP_INSET.dp,
                            // 底部给圆形退出按钮留位置（卡片不盖住按钮）
                            bottom = RandomDeckSpec.EXIT_RESERVE.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = RandomDeckSpec.CARD_MAX_WIDTH.dp)
                            .fillMaxWidth()
                            .clip(ShapeCard)
                            .background(panelBg)
                            .border(1.dp, WebColors.Border, ShapeCard),
                    ) {
                        WorkDetailScreen(
                            rj = work.rjCode,
                            listState = listState,
                            onOpenWork = onOpenWork,
                            // 随机浮层内点条件：addCond 已退出随机回到库页，无需再跳转
                            onOpenLibrary = {},
                            modifier = Modifier.fillMaxSize(),
                            randomCard = true,
                        )
                    }
                }
            }
        }

        // 卡片下方固定居中的圆形返回控件，点击退出随机推荐
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = RandomDeckSpec.EXIT_BOTTOM_PAD.dp)
                .size(RandomDeckSpec.BACK_SIZE.dp)
                .clip(CircleShape)
                .background(controlBg)
                .border(1.dp, WebColors.Border, CircleShape)
                .clickable(onClick = onExit)
                .semantics { contentDescription = "退出随机推荐" },
            contentAlignment = Alignment.Center,
        ) {
            BackArrowIcon(WebColors.Text, Modifier.size(RandomDeckSpec.BACK_ICON.dp))
        }
    }
}
