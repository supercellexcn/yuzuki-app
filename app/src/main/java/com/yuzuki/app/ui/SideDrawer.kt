package com.yuzuki.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuzuki.app.data.AppContainer
import com.yuzuki.app.data.CountItem
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.ShapeContainer
import com.yuzuki.app.ui.theme.ShapeItem
import com.yuzuki.app.ui.theme.WebColors
import kotlin.math.roundToInt

/**
 * 左侧抽屉面板的几何（纯数值，JVM 单测直接断言，不依赖 Compose 运行时）。
 *
 * 2026-12-31 起侧滑界面从「贴底浮动圆组」改回**左侧抽屉面板**：
 * 面板宽 = 整屏宽（[PANEL_RATIO] = 100%）；向左拖或系统返回收起。
 * 面板内自上而下：账号 / 设置圆钮 → 已选条件 → 筛选卡片（标签列表 + 输入栏）→ 对话箭头 → 4 个类型圆钮。
 */
internal object DrawerGeometry {
    /**
     * 滑入 / 收起时手指位移换算成「全开」的基准宽度（占屏宽比例）。
     * 必须与 [PANEL_RATIO] 相等：面板的位移量 = 面板宽 × (1 − fraction)，
     * 若基准宽度比面板窄（旧版 0.8），面板就会比手指多走一截（1.25 倍速），手感「不跟手」。
     */
    const val SWIPE_RATIO = 1f
    /** 抽屉面板宽度占屏宽比例：100% 屏宽（2026-12-31 按用户反馈由 88% 改为整屏）。 */
    const val PANEL_RATIO = 1f
    /** 圆钮直径：48dp 触控下限。 */
    const val CIRCLE_DP = 48f
    /** 圆内图标占圆径的比例。 */
    const val ICON_RATIO = 0.5f
    /** 圆与圆之间的间距（4dp 栅格）。 */
    const val GAP_DP = 12f
    /** 底部类型按钮个数：社团 / 系列 / 声优 / 标签。 */
    const val TYPE_COLUMNS = 4
    /** 底部 4 个类型按钮的间距：按钮向中间收拢、间距小一点，方便单手操作。 */
    const val TYPE_GAP_DP = 20f

    fun swipeDp(screenWidthDp: Float): Float = screenWidthDp.coerceAtLeast(240f) * SWIPE_RATIO

    /** 抽屉面板宽度：整屏宽（100% 屏宽），极窄屏按 240dp 兜底。 */
    fun panelWidthDp(screenWidthDp: Float): Float =
        screenWidthDp.coerceAtLeast(240f) * PANEL_RATIO

    /**
     * 对话箭头（小三角）的水平中心：4 个类型按钮按 [circleDp] 直径 + [gapDp] 间距
     * **整组居中**排在按钮行里，箭头对准第 [activeIndex] 个按钮的圆心。
     * @param rowWidthDp 按钮行的实际宽度（面板内容区宽度）
     */
    fun arrowCenterDp(
        activeIndex: Int,
        rowWidthDp: Float,
        columns: Int = TYPE_COLUMNS,
        circleDp: Float = CIRCLE_DP,
        gapDp: Float = TYPE_GAP_DP,
    ): Float {
        val n = columns.coerceAtLeast(1)
        val i = activeIndex.coerceIn(0, n - 1)
        val group = n * circleDp + (n - 1) * gapDp
        val start = (rowWidthDp.coerceAtLeast(0f) - group) / 2f
        return start + i * (circleDp + gapDp) + circleDp / 2f
    }
}

private data class SideEntry(val type: String, val label: String)

/** 底部 4 个类型按钮：社团 / 系列 / 声优 / 标签。 */
private val SIDE_FILTERS = listOf(
    SideEntry("circle", "社团"),
    SideEntry("series", "系列"),
    SideEntry("actor", "声优"),
    SideEntry("tag", "标签"),
)

/** 输入栏右侧清空按钮的橙色。 */
private val ClearOrange = Color(0xFFFF8A3D)

/** 抽屉面板（烟熏玻璃）的不透明度：透出底下被模糊的内容，同时压住对比度。 */
private const val PanelGlassAlpha = 0.62f
/** 抽屉外层的压暗强度（与旧版浮动圆一致，0.45）。 */
private const val ScrimAlpha = 0.45f

/** 筛选卡片底色：对话箭头与卡片同色，看起来是卡片底边长出来的小三角。 */
private val FilterCardBg = WebColors.control(1f)

/** 面板顶部账号 / 设置圆钮直径。 */
private val TopOrbSize = 48.dp
/** 底部类型圆钮直径。 */
private val TypeOrbSize = 48.dp
/** 底部 4 个类型圆钮的间距（与 DrawerGeometry.TYPE_GAP_DP 一致）。 */
private val TypeGap = DrawerGeometry.TYPE_GAP_DP.dp
/** 面板左右内距。 */
private val PanelPadH = 16.dp
/** 已选条件栏的固定高度（2 行胶囊）：没有已选条件时也留白，避免标签列表高度随选中情况跳动。 */
private val SelectedBarHeight = 62.dp

/** 标签选项配色：卡片底 #262B33 上要能一眼看清胶囊边界与选中态。 */
private val ChipBg = Color(0xFF353C4B)
private val ChipBorder = Color(0xFF4C566B)
private val ChipText = Color(0xFFF3F5F9)
private val ChipCount = Color(0xFFAEB7C6)

private fun filterTypeLabel(type: String): String =
    SIDE_FILTERS.firstOrNull { it.type == type }?.label ?: "标签"

/**
 * 侧滑出来的左侧抽屉面板（2026-12-31 按用户草图重做）。
 *
 * 自上而下（与草图一致）：
 * 1. 顶部两个圆钮：左账号（改密 / 服务地址 / 退出登录）、右设置；
 * 2. 已选条件（最多 5 个）：点一下移除；没有已选条件时整行不占位；
 * 3. 筛选卡片：上部是当前类型的标签列表（可滚动、带数量、已选高亮）；
 *    输入关键字后**替换**成匹配结果，并从卡片底部（输入栏正上方）往上排；
 *    底部是输入栏 + 右侧橙色「清空当前类型已选条件」按钮；
 * 4. 卡片底边的小三角箭头：水平对准下方当前选中的类型按钮；
 * 5. 底部 4 个类型圆钮（社团 / 系列 / 声优 / 标签），当前类型高亮，已选数量角标。
 *
 * 手势与旧版一致：右滑拉出跟手、面板上向左拖收起、系统返回关闭（整屏宽已没有面板外空白）。
 * 点选标签后抽屉保持打开（顶部已选条件实时更新），方便连续多选。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SideDrawer(
    fraction: Float,
    /** 手势位移换算基准宽度：拖过这个宽度算「全开」。 */
    swipeWidth: Dp,
    /** 抽屉面板宽度（由 [DrawerGeometry.panelWidthDp] 算出）。 */
    panelWidth: Dp,
    onDragBy: (Float) -> Unit,
    /** 松手回调，参数为整段拖动的水平位移（px，左负右正），用于区分「收起」与「回弹展开」 */
    onDragEnd: (Float) -> Unit,
    userName: String,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit,
    /** 点选 / 取消某个筛选条件（重复点已选中的即取消）。 */
    onToggleCond: (FilterCond) -> Unit,
    onAfterNavigate: () -> Unit,
) {
    val appearance = LocalAppearance.current
    // 面板底：半透明烟熏玻璃 —— 底下内容随 drawerFraction 做高斯模糊，透过来就是旧版「模糊透明」的手感；
    // 卡片 / 圆钮 / 胶囊内部仍是不透明容器，文字不会糊在背景上
    val panelSolid = WebColors.panel(appearance.navColor, 1f)
    val panelGlass = panelSolid.copy(alpha = PanelGlassAlpha)
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    // remember 放在提前 return 之前：抽屉收起再打开时记住上次的类型与关键字
    var activeType by remember { mutableStateOf(SIDE_FILTERS.first().type) }
    var keyword by remember { mutableStateOf("") }
    var counts by remember { mutableStateOf<Map<String, List<CountItem>>>(emptyMap()) }

    LaunchedEffect(fraction > 0f) {
        if (fraction <= 0f) return@LaunchedEffect
        if (counts.isNotEmpty()) return@LaunchedEffect
        counts = mapOf(
            "circle" to AppContainer.api.circles().getOrDefault(emptyList()),
            "series" to AppContainer.api.series().getOrDefault(emptyList()),
            "actor" to AppContainer.api.actors().getOrDefault(emptyList()),
            "tag" to AppContainer.api.tags().getOrDefault(emptyList()),
        )
    }

    if (fraction <= 0f) return

    val density = LocalDensity.current
    val swipePx = with(density) { swipeWidth.toPx() }
    val panelPx = with(density) { panelWidth.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 压暗层：跟手渐入；面板是半透明玻璃，这一层压暗后模糊背景才透得出来又压得住文字
            .background(Color.Black.copy(alpha = ScrimAlpha * fraction))
            // 向左拖即收起，位移实时回传给 RootScreen
            .pointerInput(swipePx) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        total += dragAmount
                        onDragBy(dragAmount / swipePx)
                    },
                    onDragEnd = { onDragEnd(total) },
                    onDragCancel = { onDragEnd(total) },
                )
            }
            // 仍保留外层的点按关闭：面板自身消费点击，滑入动画未完成时点到露出的底层也不会穿透
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            },
    ) {
        // 内容层：跟手水平位移，整块面板从屏幕左侧滑入
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset((-panelPx * (1f - fraction)).roundToInt(), 0) },
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(panelWidth)
                    .fillMaxHeight()
                    .background(panelGlass)
                    // 吃掉面板空白处的点击：避免冒泡到外层 detectTapGestures 把抽屉关掉
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    // 键盘弹起时整块面板内容抬到键盘上方，输入栏 / 匹配结果不被遮住
                    .imePadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = PanelPadH, vertical = 10.dp),
            ) {
                // ---- 1. 顶部：账号（左）/ 设置（右）----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountOrb(
                        size = TopOrbSize,
                        initial = (userName.ifBlank { "U" }).take(1).uppercase(),
                        accent = accent,
                        onAccent = onAccent,
                        onOpenChangePassword = { onAfterNavigate(); onOpenChangePassword() },
                        onChangeServer = { onAfterNavigate(); onChangeServer() },
                        onLogout = { onAfterNavigate(); onLogout() },
                    )
                    Orb(
                        size = TopOrbSize,
                        accent = accent,
                        onAccent = onAccent,
                        onClick = { onAfterNavigate(); onOpenSettings() },
                    ) { tint, modifier -> SideIcon("settings", tint, modifier) }
                }

                // ---- 2. 已选条件（最多 5 个）：固定占位，空着也不塌，标签列表高度不跟着变 ----
                val selected = LibraryState.conds
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().height(SelectedBarHeight)) {
                    if (selected.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            selected.forEach { cond ->
                                SelectedCondChip(
                                    text = "${filterTypeLabel(cond.type)}: ${cond.value}",
                                    onClick = { onToggleCond(cond) },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // ---- 3. 筛选卡片：标签列表 / 匹配结果 + 输入栏 ----
                FilterPanel(
                    type = activeType,
                    items = counts[activeType].orEmpty(),
                    selectedValues = selected.filter { it.type == activeType }.map { it.value },
                    keyword = keyword,
                    onKeywordChange = { keyword = it },
                    onToggle = { name -> onToggleCond(FilterCond(activeType, name)) },
                    onClearSelected = {
                        selected.filter { it.type == activeType }.forEach { onToggleCond(it) }
                    },
                    panelBg = panelSolid,
                    accent = accent,
                    onAccent = onAccent,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                // ---- 4. 对话箭头：卡片正下方，水平对准当前选中的类型按钮 ----
                val activeIndex = SIDE_FILTERS.indexOfFirst { it.type == activeType }.coerceAtLeast(0)
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                ) {
                    val center = DrawerGeometry.arrowCenterDp(activeIndex, maxWidth.value).dp
                    Canvas(
                        modifier = Modifier
                            .offset(x = center - ArrowWidth / 2)
                            .size(ArrowWidth, 8.dp),
                    ) {
                        val p = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width, 0f)
                            lineTo(size.width / 2f, size.height)
                            close()
                        }
                        // 与上方筛选卡片同色：是卡片底边长出来、指向当前类型按钮的对话小三角
                        drawPath(p, FilterCardBg)
                    }
                }

                // ---- 5. 底部 4 个类型圆钮：社团 / 系列 / 声优 / 标签（整组居中、间距收紧）----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TypeGap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SIDE_FILTERS.forEach { entry ->
                        val active = entry.type == activeType
                        Orb(
                            size = TypeOrbSize,
                            active = active,
                            accent = accent,
                            onAccent = onAccent,
                            onClick = {
                                if (activeType != entry.type) {
                                    activeType = entry.type
                                    keyword = ""
                                }
                            },
                        ) { tint, modifier -> SideIcon(entry.type, tint, modifier) }
                    }
                }
            }
        }
    }
}

private val ArrowWidth = 14.dp

/**
 * 筛选卡片：上部列表区（weight 1）+ 底部输入栏。
 * - 关键字为空：显示该类型全部标签（从上往下、可滚动）；
 * - 关键字非空：**替换**为匹配结果，贴底排列（从输入栏上方往上排），方便拇指点选；
 * - 输入栏右侧橙色按钮：只清空当前类型已选中的条件（不动输入文字），没有已选项时置灰不可点。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterPanel(
    type: String,
    items: List<CountItem>,
    selectedValues: List<String>,
    keyword: String,
    onKeywordChange: (String) -> Unit,
    onToggle: (String) -> Unit,
    onClearSelected: () -> Unit,
    panelBg: Color,
    accent: Color,
    onAccent: Color,
    modifier: Modifier = Modifier,
) {
    val q = keyword.trim().lowercase()
    val matches = remember(keyword, items) {
        if (q.isEmpty()) emptyList() else items.filter { it.name.lowercase().contains(q) }.take(300)
    }
    val hasSelected = selectedValues.isNotEmpty()
    // 每个类型 / 输入态用独立的滚动状态：切换类型回到顶部，不把上一类的滚动位置带过来
    val listState = remember(type, q.isEmpty()) { LazyListState() }
    // 标签按内容宽度排布：用 TextMeasurer 预量每个胶囊的宽度，交给 ChipPacking 贪心分行；
    // 每行仍是懒加载的一行（LazyColumn 只组合可见行），既保持「内容多大就多大」，
    // 又不会像 FlowRow 那样在切换类型时一次性组合全部标签造成卡顿。
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .clip(ShapeContainer)
            .background(FilterCardBg)
            .border(1.dp, WebColors.Border, ShapeContainer)
            .padding(10.dp),
    ) {
        if (q.isEmpty()) {
            // 全部标签：懒加载（按行组合），正常从上往下排
            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Text(
                        "加载中…",
                        fontSize = 13.sp,
                        color = WebColors.Muted,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val rowMaxPx = with(density) { maxWidth.roundToPx() }
                    val rows = rememberChipRows(items, rowMaxPx, measurer, density)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(rows) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                row.forEach { idx ->
                                    val item = items[idx]
                                    OptionChip(
                                        name = item.name,
                                        count = item.count,
                                        active = selectedValues.contains(item.name),
                                        accent = accent,
                                        onAccent = onAccent,
                                        onClick = { onToggle(item.name) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // 匹配结果：替换上方列表，reverseLayout 从下（紧挨输入栏）往上排，懒加载不卡
            if (matches.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomStart) {
                    Text(
                        "无匹配项",
                        fontSize = 13.sp,
                        color = WebColors.Muted,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val rowMaxPx = with(density) { maxWidth.roundToPx() }
                    val rows = rememberChipRows(matches, rowMaxPx, measurer, density)
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(rows) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                row.forEach { idx ->
                                    val item = matches[idx]
                                    OptionChip(
                                        name = item.name,
                                        count = item.count,
                                        active = selectedValues.contains(item.name),
                                        accent = accent,
                                        onAccent = onAccent,
                                        onClick = { onToggle(item.name) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 输入栏：圆角输入框 + 右侧橙色清空按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(ShapeItem)
                .background(panelBg)
                .border(1.dp, WebColors.Border, ShapeItem)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = keyword,
                onValueChange = onKeywordChange,
                singleLine = true,
                textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (keyword.isEmpty()) {
                            Text(
                                "输入关键字筛选${filterTypeLabel(type)}…",
                                fontSize = 13.sp,
                                color = WebColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            // 触控区 48dp，视觉圆 36dp；只清当前类型已选条件
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        enabled = hasSelected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClearSelected,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .alpha(if (hasSelected) 1f else 0.35f)
                        .clip(CircleShape)
                        .background(ClearOrange),
                    contentAlignment = Alignment.Center,
                ) {
                    ClearIcon(Color(0xFF1B1E24), Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * 标签选项：不透明底 + 描边 + 4dp 圆角；未选中是明显亮于卡片底的蓝灰 + 亮描边，
 * 已选中 = 强调色实底 + onPrimary 字，两态一眼可分。
 */
@Composable
private fun OptionChip(
    name: String,
    count: Int,
    active: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(ShapeItem)
            .background(if (active) accent else ChipBg)
            .border(1.dp, if (active) onAccent.copy(alpha = 0.55f) else ChipBorder, ShapeItem)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) onAccent else ChipText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = count.toString(),
            fontSize = 11.sp,
            color = if (active) onAccent else ChipCount,
            maxLines = 1,
        )
    }
}

/** 胶囊左右 padding（9dp × 2）与名字 / 数量之间的间距（5dp），测量宽度时要算进去。 */
private val ChipPadH = 9.dp
private val ChipInnerGap = 5.dp
private val ChipRowGap = 6.dp

/**
 * 按实测内容宽度把标签贪心分行（纯测量 + [ChipPacking.greedy]，O(n)）。
 * 名字按 **SemiBold** 量：选中态是粗体，量粗体更保守，未选中时胶囊只会略窄，不会撑破行宽。
 * 单个标签超过整行宽度时按行宽封顶（OptionChip 内的省略号收尾）。
 */
@Composable
private fun rememberChipRows(
    items: List<CountItem>,
    maxWidthPx: Int,
    measurer: TextMeasurer,
    density: Density,
): List<List<Int>> {
    val fontScale = density.fontScale
    return remember(items, maxWidthPx, fontScale, density.density) {
        if (items.isEmpty() || maxWidthPx <= 0) return@remember emptyList()
        val extraPx = with(density) {
            (ChipPadH * 2 + ChipInnerGap).roundToPx()
        }
        val nameStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val countStyle = TextStyle(fontSize = 11.sp)
        val widths = items.map { item ->
            val nameW = measurer.measure(item.name, nameStyle, maxLines = 1).size.width
            val countW = measurer.measure(item.count.toString(), countStyle, maxLines = 1).size.width
            (nameW + countW + extraPx).coerceAtMost(maxWidthPx)
        }
        val gapPx = with(density) { ChipRowGap.roundToPx() }
        ChipPacking.greedy(widths, maxWidthPx, gapPx)
    }
}

/** 已选条件胶囊：点一下移除（与库页悬浮胶囊同一套视觉）。 */
@Composable
private fun SelectedCondChip(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(28.dp)
            .shadow(2.dp, ShapeItem)
            .clip(ShapeItem)
            .background(WebColors.control(1f))
            .border(1.dp, WebColors.Border, ShapeItem)
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = WebColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        ClearIcon(WebColors.Muted, Modifier.size(10.dp))
    }
}

/**
 * 圆钮：**只有图标、绝对居中**，角上不放任何角标（2026-12-31 按用户反馈去掉右上角小角标）。
 * 当前选中时强调色实底（onAccent 图标），否则深底 + 描边。
 */
@Composable
private fun Orb(
    size: Dp,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    active: Boolean = false,
    icon: @Composable (Color, Modifier) -> Unit,
) {
    val tint = if (active) onAccent else WebColors.Text
    Box(modifier = Modifier.size(size).shadow(elevation = 3.dp, shape = CircleShape)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (active) accent else WebColors.control(1f))
                .border(
                    width = if (active) 1.5.dp else 1.dp,
                    color = if (active) accent else WebColors.Border,
                    shape = CircleShape,
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            icon(tint, Modifier.size(size * DrawerGeometry.ICON_RATIO))
        }
    }
}

/**
 * 顶部左侧账号圆：首字母居中，点开仍是改密 / 服务地址 / 退出登录。
 */
@Composable
private fun AccountOrb(
    size: Dp,
    initial: String,
    accent: Color,
    onAccent: Color,
    onOpenChangePassword: () -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit,
) {
    var menuVisible by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(size)
                .shadow(elevation = 3.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(WebColors.control(1f))
                .border(1.dp, WebColors.Border, CircleShape)
                .clickable { menuVisible = true },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initial,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        DropdownMenu(expanded = menuVisible, onDismissRequest = { menuVisible = false }) {
            DropdownMenuItem(
                text = { Text("修改密码") },
                onClick = {
                    menuVisible = false
                    onOpenChangePassword()
                },
            )
            DropdownMenuItem(
                text = { Text("服务地址") },
                onClick = {
                    menuVisible = false
                    onChangeServer()
                },
            )
            DropdownMenuItem(
                text = { Text("退出登录") },
                onClick = {
                    menuVisible = false
                    onLogout()
                },
            )
        }
    }
}
