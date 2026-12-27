package com.yuzuki.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.data.Work
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.ShapeTag
import com.yuzuki.app.ui.theme.WebColors
import com.yuzuki.app.ui.theme.YuzukiRadius
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 随机推荐浮层的纯逻辑与尺寸常量（JVM 单测可直接断言）。 */
object RandomDeckSpec {
    /** 卡片左右留白（dp）。 */
    const val CARD_PAD_H = 12

    /** 卡片宽度上限（dp）：手机上占满内容宽度，平板上不至于拉得过大。 */
    const val CARD_MAX_WIDTH = 520

    /**
     * 卡片顶边到库页顶部（状态栏下方）的距离（dp）= 左右留白：
     * 卡片直接盖住搜索栏，上边距与左右边距一致。
     */
    const val CARD_TOP_INSET = CARD_PAD_H

    /** 底部按钮（圆形 × 与左右长条按钮）的高度 / 直径（dp，≥48dp 触控区）。 */
    const val BACK_SIZE = 56

    /** 关闭图标（×）尺寸（dp）。 */
    const val CLOSE_ICON = 22

    /** 卡片底边到按钮行的间距（dp）。 */
    const val EXIT_GAP = 10

    /** 按钮行到库页内容区底边（底部导航栏上沿）的间距（dp）。 */
    const val EXIT_BOTTOM_PAD = 12

    /** 卡片下方为按钮行预留的总高度（dp）：间距 + 按钮 + 底部间距。 */
    const val EXIT_RESERVE = EXIT_GAP + BACK_SIZE + EXIT_BOTTOM_PAD

    /** 左右长条按钮到圆形控件 / 屏幕边缘的间距（dp）：两倍卡片左右留白。 */
    const val CONTROL_GAP = CARD_PAD_H * 2

    /** 每次随机请求的作品数：进入随机取 10 个，滑到当前最后一张（第 10 / 20… 张）再取 10 个。 */
    const val PAGE_SIZE = 10

    /** 卡片 / 按钮圆角（dp）与标签一致：复用全局标签圆角 [YuzukiRadius.Tag]。 */
    val CARD_RADIUS: Int = YuzukiRadius.Tag.value.toInt()

    /**
     * 随机模式下是否该追加下一批 10 个：
     * 停在已加载的最后一张（第 10、20、30… 张）且当前没在请求、也没有抽干时触发。
     */
    fun shouldLoadMoreRandom(
        currentIndex: Int,
        loadedCount: Int,
        loading: Boolean,
        endReached: Boolean,
    ): Boolean = !loading && !endReached && loadedCount > 0 && currentIndex >= loadedCount - 1

    /** 库页随机浮层打开时，外层 Tab Pager 的横滑必须关闭（横滑归随机卡片切上一个/下一个）。 */
    fun tabPagerScrollEnabled(randomMode: Boolean, onLibraryTab: Boolean): Boolean =
        !(randomMode && onLibraryTab)

    /** 库页随机浮层打开时，左边缘右滑拉出筛选侧栏的手势必须关闭。 */
    fun drawerSwipeEnabled(overlayOpen: Boolean, randomOnLibraryTab: Boolean): Boolean =
        !overlayOpen && !randomOnLibraryTab

    /** 库页顶部下拉（左半屏切展示形态 / 右半屏进入随机）只在常规列表生效。 */
    fun libraryFeedPullEnabled(randomMode: Boolean): Boolean = !randomMode

    /**
     * 库页常规列表的条件指纹原料：只含搜索 / 筛选 / 排序，**不含随机模式与随机批次号**。
     * 随机推荐已拆到独立的 [RandomDeckViewModel]，开关浮层不再触发库列表重置、重新请求或回顶。
     */
    fun libraryFingerprintSeed(
        query: String,
        sort: String,
        order: String,
        conds: List<FilterCond>,
    ): List<String> = listOf(query, sort, order) + conds.map { "${it.type}:${it.value}" }
}

/**
 * 随机推荐浮层内容：库界面之上的一张弹出卡片，卡片里就是详情界面（[WorkDetailScreen]
 * 的随机卡片形态），从上到下依次是：
 * ① 通栏正方形大封面（固定不动，宽 = 卡片宽） → ② 作品信息 → ③ 文件列表；不含相关推荐。
 * 信息与文件在封面下方滚动，上滑时从封面底下穿过并被不透明封面挡住。
 * 底层库页（含搜索栏）的虚化与压暗由 `LibraryScreen` 负责。
 *
 * - 整个浮层区域（不只是卡片本身）都是横向分页区：普通 `HorizontalPager`（页码 = 作品下标），
 *   **左滑 = 下一个推荐，右滑 = 上一个**；滑到已加载的最后一张会由上层追加下一批 10 个。
 * - 卡片下方一行控件：左右两条长条按钮（上一个 / 下一个，高度 = 圆形控件直径，距屏幕边缘 = 卡片左右留白，
 *   距圆形控件 = 两倍该留白），中间是 56dp 圆形关闭按钮（×），点击退出随机。
 * - 库页原有的横滑（切底部 Tab、左边缘拉筛选侧栏）在浮层打开时全部禁用；浮层内没有任何下拉手势。
 * - 当前是第几张记在 [LibraryState.randomIndex]：切到别的 Tab 再回来仍停在原卡片。
 * - 进入随机 / 换一批（[LibraryState.randomEpoch] 变化）时分页重建回第 1 张；
 *   进场整体自下向上轻滑淡入（无缩放），与背景虚化同步。
 */
@Composable
fun RandomDeck(
    items: List<Work>,
    onOpenWork: (String) -> Unit,
    onExit: () -> Unit,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalAppearance.current
    val nav = appearance.navColor
    val panelBg = WebColors.panel(nav, 1f)
    val controlBg = WebColors.control(appearance.controlAlpha)
    val scope = rememberCoroutineScope()
    val cardShape = ShapeTag

    // 弹出动画：整体轻微上移 + 淡入（不做缩放，避免文字发虚、控件与卡片动作不一致）
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val enter by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "randomDeckEnter",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = enter.coerceIn(0f, 1f)
                // 整数像素对齐，停下后文字不被半像素采样糊掉
                translationY = ((1f - p) * 36f).dp.toPx().roundToInt().toFloat()
                alpha = p
            },
    ) {
        // 以随机批次号重置分页：进入随机 / 换一批回到第 1 张；
        // 滑到末尾追加 10 个（items 变长）不会重建分页，当前卡片不跳。
        key(LibraryState.randomEpoch) {
            val count = items.size
            val startPage = LibraryState.randomIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
            val pagerState = rememberPagerState(initialPage = startPage, pageCount = { items.size })
            // 记住当前是第几张：切走 Tab 回来（组合重建）从同一张继续。
            // 必须跟着 items.size 重启：追加下一批后仍用旧 size 会把下标夹回旧末页，导致永不触发后续分页。
            LaunchedEffect(pagerState, items.size) {
                snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { page ->
                    if (items.isNotEmpty()) {
                        LibraryState.updateRandomIndex(page.coerceIn(0, items.size - 1))
                    }
                }
            }

            // 点击「下一个」时若正卡在已加载的最后一张：先请求下一批，到货后自动翻过去
            var pendingNext by remember { mutableStateOf(false) }
            LaunchedEffect(items.size, pendingNext) {
                if (pendingNext && pagerState.currentPage + 1 < items.size) {
                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    pendingNext = false
                }
            }
            LaunchedEffect(hasMore) {
                if (!hasMore) pendingNext = false
            }

            HorizontalPager(
                state = pagerState,
                // 邻页预组合，手指一拖详情已在，切换不空白
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val work = items.getOrNull(page) ?: return@HorizontalPager
                // 每个作品独立滚动状态：左右切页 / 切 Tab 回来按作品保留
                val listState = remember(work.rjCode) { LazyListState() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = RandomDeckSpec.CARD_PAD_H.dp,
                            end = RandomDeckSpec.CARD_PAD_H.dp,
                            // 顶边距与左右一致：卡片上移直接盖住搜索栏
                            top = RandomDeckSpec.CARD_TOP_INSET.dp,
                            // 底部给按钮行留位置（卡片不盖住按钮）
                            bottom = RandomDeckSpec.EXIT_RESERVE.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 卡片材质：投影抬起 + 不透明面板 + 顶部微高光渐变 + 亮一点的 1dp 描边（标签圆角）
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = RandomDeckSpec.CARD_MAX_WIDTH.dp)
                            .fillMaxWidth()
                            .shadow(elevation = 18.dp, shape = cardShape, clip = false)
                            .clip(cardShape)
                            .background(panelBg)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.06f), Color.Transparent),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape),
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

            // 卡片下方控件行：左「上一个」长条、中间圆形 ×、右「下一个」长条
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = RandomDeckSpec.CARD_PAD_H.dp,
                        end = RandomDeckSpec.CARD_PAD_H.dp,
                        bottom = RandomDeckSpec.EXIT_BOTTOM_PAD.dp,
                    )
                    .height(RandomDeckSpec.BACK_SIZE.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeckBarButton(
                    text = "上一个",
                    enabled = pagerState.currentPage > 0,
                    background = controlBg,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    scope.launch {
                        val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                        if (target != pagerState.currentPage) pagerState.animateScrollToPage(target)
                    }
                }
                Spacer(Modifier.width(RandomDeckSpec.CONTROL_GAP.dp))
                Box(
                    modifier = Modifier
                        .size(RandomDeckSpec.BACK_SIZE.dp)
                        .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(1.dp, WebColors.Border, CircleShape)
                        .clickable(onClick = onExit)
                        .semantics { contentDescription = "退出随机推荐" },
                    contentAlignment = Alignment.Center,
                ) {
                    ClearIcon(WebColors.Text, Modifier.size(RandomDeckSpec.CLOSE_ICON.dp))
                }
                Spacer(Modifier.width(RandomDeckSpec.CONTROL_GAP.dp))
                val canGoNext = pagerState.currentPage + 1 < items.size
                DeckBarButton(
                    text = "下一个",
                    enabled = canGoNext || hasMore,
                    background = controlBg,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    if (canGoNext) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else if (hasMore) {
                        pendingNext = true
                        onLoadMore()
                    }
                }
            }
        }
    }
}

/** 底部左右长条按钮：高度 = 圆形控件直径、标签圆角、不透明底 + 1dp 描边。 */
@Composable
private fun DeckBarButton(
    text: String,
    enabled: Boolean,
    background: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .shadow(elevation = if (enabled) 4.dp else 0.dp, shape = ShapeTag, clip = false)
            .clip(ShapeTag)
            .background(background)
            .border(1.dp, WebColors.Border, ShapeTag)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) WebColors.Text else WebColors.Muted.copy(alpha = 0.45f),
            maxLines = 1,
        )
    }
}
