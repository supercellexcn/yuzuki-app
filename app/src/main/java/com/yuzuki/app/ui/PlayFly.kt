package com.yuzuki.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 「详情页点音频 → 左侧小图标飞到下部导航『播放器』图标里消失，然后再开始播放」。
 *
 * 之前点文件是 `PlaybackController.play()` + 立刻翻到播放器页；现在播放页不再跳转，
 * 改成一次飞行：飞行结束（图标已经落进播放器 Tab）才真正开始播放。
 *
 * 坐标系：全程用**窗口坐标**。文件行里的图标在弹出框里、播放器 Tab 图标在导航栏里，
 * 两者不在同一棵子树，[PlayFlyLayer] 用自己（= 根布局整层）的窗口原点把两端换算到本地。
 */
object PlayFly {

    /** 一次飞行：源图标中心的窗口坐标 + 图标类型 + 落地后要做的事（真正开始播放）。 */
    class Request(val from: Offset, val iconKind: String, val play: () -> Unit)

    /**
     * 底部「播放器」Tab 图标中心的窗口坐标，由 [MainNavigationBar] 每次布局写回。
     * **刻意不是 Compose 状态**：布局里每帧写 state 会造成不必要的重组，
     * 而这里只在点击那一瞬读一次。
     */
    var target: Offset? = null

    /** 待接手的请求。写入后由 [PlayFlyLayer] 接管动画，动画结束时会清空。 */
    var pending by mutableStateOf<Request?>(null)
        private set

    /** 正在飞：这段时间忽略新的点播，避免连点叠出两条轨迹 / 重复下指令。 */
    var flying: Boolean = false
        private set

    /**
     * 发起一次飞行。正在飞或已有请求排队时整轮忽略（连点保护）；
     * 拿不到落点（导航栏不在场，例如设置页）时退化成「立刻播放」，不画幽灵。
     */
    fun launch(from: Offset, iconKind: String, play: () -> Unit) {
        if (flying || pending != null) return
        val to = target
        if (to == null) {
            play()
            return
        }
        pending = Request(from, iconKind, play)
    }

    /** [PlayFlyLayer] 专用：动画开始，占住互斥标记。 */
    internal fun begin() {
        flying = true
    }

    /** [PlayFlyLayer] 专用：动画结束，交出播放动作。 */
    internal fun finish() {
        flying = false
        pending = null
    }
}

/**
 * 飞行轨迹的纯数值：不依赖 Android / Compose，JVM 可直接断言。
 *
 * 两轴的缓动刻意不同：
 * - `y` 走 `t^1.5`（起步慢、越落越快）→ 读起来是「掉下去」而不是匀速平移；
 * - `x` 走 smoothstep（两端速度为 0）→ 横向先漂后收，最后稳稳滑进播放器图标。
 * 合起来是「松手往下坠 + 被落点吸过去」的观感，不会是从行里直线斜飞到导航栏。
 */
object PlayFlyMath {

    /** 一次飞行的时长。太长会明显感到「点了没反应」，太短看不清轨迹。 */
    const val DURATION_MS = 560

    /** 幽灵图标起始 / 落点尺寸（dp）：从行内图标那种小尺寸落到 Tab 图标里再消失。 */
    const val SIZE_START_DP = 22f
    const val SIZE_END_DP = 11f

    /** 从这一进度开始淡出，落到 1.0 时刚好透明 —— 「落进图标后消失」。 */
    const val FADE_FROM = 0.72f

    private const val FALL_POWER = 1.5f

    /** 夹到 0..1：动画值理论上就在区间内，这里只是让纯函数对任意输入都成立。 */
    fun clamp(t: Float): Float = if (t.isNaN()) 0f else t.coerceIn(0f, 1f)

    /** smoothstep：起止速度为 0，用于横向位移。 */
    fun smooth(t: Float): Float {
        val x = clamp(t)
        return x * x * (3f - 2f * x)
    }

    /** 加速下落，用于纵向位移。 */
    fun fall(t: Float): Float = clamp(t).pow(FALL_POWER)

    fun x(fromX: Float, toX: Float, t: Float): Float = fromX + (toX - fromX) * smooth(t)

    fun y(fromY: Float, toY: Float, t: Float): Float = fromY + (toY - fromY) * fall(t)

    fun size(fromDp: Float = SIZE_START_DP, toDp: Float = SIZE_END_DP, t: Float): Float =
        fromDp + (toDp - fromDp) * clamp(t)

    /** 前 [FADE_FROM] 完全实心，之后线性淡到 0。 */
    fun alpha(t: Float): Float {
        val x = clamp(t)
        if (x <= FADE_FROM) return 1f
        return 1f - (x - FADE_FROM) / (1f - FADE_FROM)
    }
}

/**
 * 飞行的落地层：铺满根布局，画一个幽灵图标（类型跟着被点的文件走：音符 / 视频）。
 *
 * 必须挂在 `RootScreen` 最外层 Box 的**最后一个孩子**：详情弹出框、底部导航、Toast 都在它下面，
 * 幽灵才能从弹框里的文件行一路盖过导航栏落到播放器图标上。
 * 整层没有任何 pointerInput，触摸照常穿透到下层。
 */
@Composable
fun PlayFlyLayer(modifier: Modifier = Modifier) {
    // 本层的窗口原点，用来把「源图标 / 播放器图标」的窗口坐标换算到本地坐标。
    // 用可空值而不是 Offset.Zero：量到之前不画，避免真机上第一帧偏一下再跳回来。
    var origin by remember { mutableStateOf<Offset?>(null) }
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() },
    ) {
        val request = PlayFly.pending
        val at = origin
        if (request != null && at != null) FlyGhost(request = request, origin = at)
    }
}

@Composable
private fun FlyGhost(request: PlayFly.Request, origin: Offset) {
    val density = LocalDensity.current
    val end = (PlayFly.target ?: request.from) - origin
    val start = request.from - origin
    val tint = MaterialTheme.colorScheme.primary
    val progress = remember(request) { Animatable(0f) }

    LaunchedEffect(request) {
        PlayFly.begin()
        try {
            progress.snapTo(0f)
            // 线性推进：缓动全在 PlayFlyMath 里，几何规则与动画曲线一处可读
            progress.animateTo(
                1f,
                tween(durationMillis = PlayFlyMath.DURATION_MS, easing = LinearEasing),
            )
        } finally {
            // 正常结束与被取消（Activity 重建 / 图层提前离场）都要交还互斥标记，
            // 否则 `flying` 会永远为 true，之后的点播会被静默忽略。
            // 被取消时也照发播放指令：用户点的是「播这一首」，不是「看这段动画」。
            PlayFly.finish()
            request.play()
        }
    }

    val t = progress.value
    val sizeDp = PlayFlyMath.size(t = t)
    val sizePx = with(density) { sizeDp.dp.toPx() }
    val cx = PlayFlyMath.x(start.x, end.x, t)
    val cy = PlayFlyMath.y(start.y, end.y, t)
    val alpha = PlayFlyMath.alpha(t)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (cx - sizePx / 2f).roundToInt(),
                    (cy - sizePx / 2f).roundToInt(),
                )
            }
            .size(sizeDp.dp)
            .graphicsLayer { this.alpha = alpha },
    ) {
        FileKindIcon(kind = request.iconKind, tint = tint, modifier = Modifier.fillMaxSize())
    }
}
