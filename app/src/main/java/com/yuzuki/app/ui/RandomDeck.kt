package com.yuzuki.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import kotlin.math.roundToInt

/** 随机推荐卡片栈的纯逻辑与尺寸常量（JVM 单测可直接断言）。 */
object RandomDeckSpec {
    /** 浮层卡片左右留白（dp）。 */
    const val CARD_PAD_H = 16

    /** 浮层卡片宽度上限（dp）：手机上占满内容宽度，平板上不至于拉得过大。 */
    const val CARD_MAX_WIDTH = 520

    /** 卡片圆角（dp），复用全局卡片圆角令牌 [YuzukiRadius.Card]。 */
    val CARD_RADIUS: Int = YuzukiRadius.Card.value.toInt()

    /** 下方圆形退出按钮直径（dp，≥48dp 触控区）。 */
    const val BACK_SIZE = 56

    /** 返回图标尺寸（dp）。 */
    const val BACK_ICON = 24

    /**
     * 批次指纹：作品顺序 / 集合变了就换 key，分页状态重建回第 1 张。
     * 同一批数据（甚至重新组合）指纹稳定，停留在当前卡片不被打断。
     */
    fun batchKey(items: List<Work>): String =
        if (items.isEmpty()) "" else items.joinToString(",") { it.rjCode }
}

/**
 * 随机推荐浮层内容：库界面之上的弹出大卡片，卡片内就是**作品详情**（[WorkDetailScreen]，
 * 与点开作品详情弹框的内容一致：封面、标题、社团 / 发售日 / 系列 / 销量 / 声优 / 类型、
 * 文件列表与相关推荐），一次只展示一个作品。底层库页的模糊与压暗由 `LibraryScreen` 负责。
 *
 * - 左右滑：`HorizontalPager(reverseLayout = true)` —— 右滑 = 下一个推荐，左滑 = 上一个；
 *   在第 1 张继续左滑 / 最后一张继续右滑都由 Pager 边界自然吸收（无动作、不换批，换批走右半屏下拉）。
 * - 卡片下方固定居中的 56dp 圆形返回按钮：退出随机推荐（与「右半屏下拉按住 N 秒」并存）。
 * - 数据换了批次（换一批 / 条件变化）时按 [RandomDeckSpec.batchKey] 重置，回到第 1 张。
 * - 进场：自下向上弹出（上移 + 轻微放大 + 淡入），约 240ms。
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

    // 弹出动画：只做进场进度，不改布局尺寸，不拦截触摸
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val enter by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "randomDeckEnter",
    )

    val batchKey = remember(items) { RandomDeckSpec.batchKey(items) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = enter.coerceIn(0f, 1f)
                // 整数像素对齐，停下后文字不被半像素采样糊掉
                translationY = ((1f - p) * 64f).dp.toPx().roundToInt().toFloat()
                alpha = p
                scaleX = 0.94f + 0.06f * p
                scaleY = 0.94f + 0.06f * p
            }
            .padding(
                start = RandomDeckSpec.CARD_PAD_H.dp,
                end = RandomDeckSpec.CARD_PAD_H.dp,
                top = 18.dp,
                bottom = 14.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        key(batchKey) {
            val pagerState = rememberPagerState(pageCount = { items.size })
            HorizontalPager(
                state = pagerState,
                // 反转滚动方向：右滑进入下一页（下一个推荐），左滑回上一页
                reverseLayout = true,
                // 邻页预组合，手指一拖详情已在，切换不空白
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = RandomDeckSpec.CARD_MAX_WIDTH.dp)
                    .fillMaxWidth(),
            ) { page ->
                val work = items.getOrNull(page) ?: return@HorizontalPager
                // 每个作品一份滚动状态：左右切页 / 换作品不会继承上一个作品的浏览位置
                val listState = remember(work.rjCode) { LazyListState() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(ShapeCard)
                        .background(panelBg)
                        .border(1.dp, WebColors.Border, ShapeCard),
                ) {
                    WorkDetailScreen(
                        rj = work.rjCode,
                        listState = listState,
                        onOpenWork = onOpenWork,
                        // 在随机浮层里点条件：addCond 已退出随机回到库页，这里无需再跳转
                        onOpenLibrary = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 卡片下方：圆形返回控件，点击退出随机推荐
        Box(
            modifier = Modifier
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
