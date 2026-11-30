package com.yuzuki.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
 * 板块顺序由设置页决定（`TabOrderPrefs`，默认 库 / 收藏 / 播放器 / 历史），
 * 导航按传入的 [order] 渲染，并且与 Pager 共用同一份索引 —— 换序后 Tab 与面板不会错位。
 */
val TabBarHeight = 65.dp

private val TabBarBackground = Color(0xFF000000)
private val TabBarDivider = Color(0xFF1C1C22)
private val TabSelected = Color(0xFFA888F8)
private val TabUnselected = Color(0xFF8E8E9A)

/** 播放器图标绕中轴转一圈的时长。够慢，才不会抢注意力。 */
private const val PLAYER_SPIN_MS = 4000

@Composable
fun MainNavigationBar(
    order: List<MainTab>,
    selected: MainTab,
    /** 有正在播放的曲目：播放器图标绕中轴缓慢自转（暂停即停）。 */
    playing: Boolean,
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
            tabs.forEach { tab -> MainTabItem(tab, selected, playing, onSelect) }
        }
    }
}

@Composable
private fun RowScope.MainTabItem(
    tab: MainTab,
    selected: MainTab,
    playing: Boolean,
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
            .size(23.dp)
            .onGloballyPositioned { coords ->
                if (tab == MainTab.Player) PlayFly.target = coords.boundsInWindow().center
            }
        if (tab == MainTab.Player && playing) {
            // 绕**竖直中轴**转（rotationY），不是平面内顺时针 / 逆时针（rotationZ）：
            // 图标会像硬币立着转，转到侧边时变成一条细线，再转回来。
            // cameraDistance 比默认的 8 稍大，透视没那么夸张，小图标不会在边缘被拉糊。
            val transition = rememberInfiniteTransition(label = "playerSpin")
            val angle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = PLAYER_SPIN_MS, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "playerSpinAngle",
            )
            TabBarIcon(
                tab = tab,
                tint = tint,
                active = active,
                modifier = anchor.graphicsLayer {
                    rotationY = angle
                    cameraDistance = 12f * density
                },
            )
        } else {
            TabBarIcon(tab = tab, tint = tint, active = active, modifier = anchor)
        }
        Text(
            text = tab.label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
        )
    }
}
