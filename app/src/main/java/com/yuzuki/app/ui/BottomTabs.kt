package com.yuzuki.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuzuki.app.data.MainTab
import com.yuzuki.app.data.TabOrderPrefs

/**
 * 视觉稿底部导航（图2）：纯黑底 + 顶部分割线，选中项整组变紫，无胶囊底。
 * 图标的形状按视觉稿自绘（滑块 / 五角星 / 圆靶 / 时钟回退），不再是 Home / PlayArrow / List。
 *
 * 播放器 Tab 的图标是一个「进度环 + 播放控件」圆（`PlayerTabProgressIcon`）：
 * 圆环两段颜色表示已播放 / 未播放，环心按播放状态显示三角 / 竖线。
 * 2026-12-02 起**不再有任何循环动画**（原为播放时绕竖直中轴自转，已按用户要求去掉）。
 *
 * 板块顺序由设置页决定（`TabOrderPrefs`，默认 库 / 收藏 / 播放器 / 历史），
 * 导航按传入的 [order] 渲染，并且与 Pager 共用同一份索引 —— 换序后 Tab 与面板不会错位。
 */
val TabBarHeight = 65.dp

private val TabBarBackground = Color(0xFF000000)
private val TabBarDivider = Color(0xFF1C1C22)
private val TabSelected = Color(0xFFA888F8)
private val TabUnselected = Color(0xFF8E8E9A)

/** 图标位统一 26dp：播放器圆的直径比旧图标大一圈，其余图标仍按 23dp 绘制后居中。 */
private val IconSlot = 26.dp
private val PlainIcon = 23.dp

@Composable
fun MainNavigationBar(
    order: List<MainTab>,
    selected: MainTab,
    /** 有正在播放的曲目：圆内显示三角；暂停时显示两条竖线。 */
    playing: Boolean,
    /** 当前曲目进度 0..1，画成播放器 Tab 图标圆环上的已播放段。 */
    progress: Float,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 脏数据兜底：永远渲染 4 项（缺的按默认顺序补尾巴）
    val tabs = remember(order) { TabOrderPrefs(order).sanitized().order }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(TabBarDivider),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(TabBarBackground),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab -> MainTabItem(tab, selected, playing, progress, onSelect) }
        }
    }
}

@Composable
private fun RowScope.MainTabItem(
    tab: MainTab,
    selected: MainTab,
    playing: Boolean,
    progress: Float,
    onSelect: (MainTab) -> Unit,
) {
    val active = selected == tab
    val tint = if (active) TabSelected else TabUnselected
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onSelect(tab) },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 播放器 Tab 的图标中心要当「文件图标飞入」的落点，每次布局写回一次。
        // 不是 Compose 状态（见 PlayFly.target 的注释），只值一次读。
        val anchor = Modifier
            .size(IconSlot)
            .onGloballyPositioned { coords ->
                if (tab == MainTab.Player) PlayFly.target = coords.boundsInWindow().center
            }
        Box(modifier = anchor, contentAlignment = Alignment.Center) {
            if (tab == MainTab.Player) {
                PlayerTabProgressIcon(
                    playing = playing,
                    progress = progress,
                    tint = tint,
                    // Canvas 必须显式给尺寸：不给的话在 Box 里会被量成 0×0，整格空白
                    modifier = Modifier.size(IconSlot),
                )
            } else {
                TabBarIcon(
                    tab = tab,
                    tint = tint,
                    active = active,
                    modifier = Modifier.size(PlainIcon),
                )
            }
        }
        Text(
            text = tab.label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
        )
    }
}
