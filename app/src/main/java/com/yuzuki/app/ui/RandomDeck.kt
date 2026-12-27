package com.yuzuki.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.data.Work
import com.yuzuki.app.ui.theme.WebColors

/** 随机推荐卡片栈的纯逻辑与尺寸常量（JVM 单测可直接断言）。 */
object RandomDeckSpec {
    /** 大卡片左右留白（dp）。 */
    const val CARD_PAD_H = 16

    /** 大卡片宽度上限（dp）：手机上占满内容宽度，平板上不至于拉得过大。 */
    const val CARD_MAX_WIDTH = 420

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
 * 随机推荐：库页内容区中央一张放大的作品详情卡片，一次只展示一个作品。
 *
 * - 左右滑：`HorizontalPager(reverseLayout = true)` —— 右滑 = 下一个推荐，左滑 = 上一个；
 *   在第 1 张继续左滑 / 最后一张继续右滑都由 Pager 边界自然吸收（无动作、不换批，换批走右半屏下拉）。
 * - 卡片下方固定居中的圆形返回按钮：退出随机推荐（与「右半屏下拉按住 N 秒」并存）。
 * - 数据换了批次（换一批 / 条件变化）时按 [RandomDeckSpec.batchKey] 重置，回到第 1 张。
 * - 卡片复用 [WorkCard] 详情形态（封面 + RJ/收藏星 + 标题/系列/社团/销量/播放数/声优/标签），
 *   宽度占满可用区；屏幕较矮、卡片放不下时可纵向滚动，不会裁掉信息区。
 */
@Composable
fun RandomDeck(
    items: List<Work>,
    cardBg: Color,
    metaBg: Color,
    genreBg: Color,
    actorBg: Color,
    controlBg: Color,
    onOpenWork: (String) -> Unit,
    onCond: (FilterCond) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val batchKey = remember(items) { RandomDeckSpec.batchKey(items) }
    Column(modifier = modifier.fillMaxSize()) {
        key(batchKey) {
            val pagerState = rememberPagerState(pageCount = { items.size })
            HorizontalPager(
                state = pagerState,
                // 反转滚动方向：右滑进入下一页（下一个推荐），左滑回上一页
                reverseLayout = true,
                // 手指一拖邻页内容就已经在，切换不空白
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val work = items.getOrNull(page) ?: return@HorizontalPager
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val viewportHeight = maxHeight
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            // 内容比视口矮时居中，比视口高时可纵向滚动（圆角卡片不会被裁掉底部信息）
                            .heightIn(min = viewportHeight)
                            .padding(
                                start = RandomDeckSpec.CARD_PAD_H.dp,
                                end = RandomDeckSpec.CARD_PAD_H.dp,
                                top = 8.dp,
                                bottom = 8.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        WorkCard(
                            work = work,
                            imageMode = false,
                            cardBg = cardBg,
                            metaBg = metaBg,
                            genreBg = genreBg,
                            actorBg = actorBg,
                            onOpen = { onOpenWork(work.rjCode) },
                            onCond = onCond,
                            modifier = Modifier
                                .widthIn(max = RandomDeckSpec.CARD_MAX_WIDTH.dp)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 卡片下方：圆形返回控件，点击退出随机推荐
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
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
}
