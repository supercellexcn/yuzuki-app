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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.yuzuki.app.ui.theme.ShapePill
import com.yuzuki.app.ui.theme.WebColors
import kotlin.math.roundToInt

/**
 * 左侧抽屉面板的几何（纯数值，JVM 单测直接断言，不依赖 Compose 运行时）。
 *
 * 2026-12-31 起侧滑界面从「贴底浮动圆组」改回**左侧抽屉面板**：
 * 面板宽 [PANEL_RATIO] × 屏宽（上限 [PANEL_MAX_DP]），右侧留一条压暗区可点按关闭；
 * 面板内自上而下：账号 / 设置圆钮 → 已选条件 → 筛选卡片（标签列表 + 输入栏）→ 对话箭头 → 4 个类型圆钮。
 */
internal object DrawerGeometry {
    /** 滑入 / 收起时手指位移换算成「全开」的基准宽度（占屏宽比例）。 */
    const val SWIPE_RATIO = 0.8f
    /** 抽屉面板宽度占屏宽比例：右侧留一条压暗区，点它关闭抽屉。 */
    const val PANEL_RATIO = 0.88f
    /** 面板最大宽度：平板 / 横屏时不要拉得过宽。 */
    const val PANEL_MAX_DP = 420f
    /** 圆钮直径：48dp 触控下限。 */
    const val CIRCLE_DP = 48f
    /** 圆内图标占圆径的比例。 */
    const val ICON_RATIO = 0.5f
    /** 圆与圆之间的间距（4dp 栅格）。 */
    const val GAP_DP = 12f
    /** 底部类型按钮个数：社团 / 系列 / 声优 / 标签。 */
    const val TYPE_COLUMNS = 4

    fun swipeDp(screenWidthDp: Float): Float = screenWidthDp.coerceAtLeast(240f) * SWIPE_RATIO

    /** 抽屉面板宽度：88% 屏宽，最大 420dp；极窄屏按 240dp 兜底。 */
    fun panelWidthDp(screenWidthDp: Float): Float =
        minOf(screenWidthDp.coerceAtLeast(240f) * PANEL_RATIO, PANEL_MAX_DP)

    /**
     * 对话箭头（小三角）的水平中心：底部 4 个类型按钮等分整行，对准第 [activeIndex] 个槽位的中心。
     * @param rowWidthDp 按钮行的实际宽度（面板内容区宽度）
     */
    fun arrowCenterDp(activeIndex: Int, rowWidthDp: Float, columns: Int = TYPE_COLUMNS): Float {
        val safeColumns = columns.coerceAtLeast(1)
        val i = activeIndex.coerceIn(0, safeColumns - 1)
        return rowWidthDp.coerceAtLeast(0f) / safeColumns * (i + 0.5f)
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

/** 面板右侧两个圆角。 */
private val PanelShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)

/** 面板顶部账号 / 设置圆钮直径。 */
private val TopOrbSize = 48.dp
/** 底部类型圆钮直径。 */
private val TypeOrbSize = 48.dp
/** 面板左右内距。 */
private val PanelPadH = 16.dp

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
 * 手势与旧版一致：右滑拉出跟手、面板上向左拖收起、点右侧压暗区关闭、系统返回关闭。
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
    // 面板 / 卡片必须不透明：底下是被模糊压暗的列表，半透明会让文字糊在一起
    val panelSolid = WebColors.panel(appearance.navColor, 1f)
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
            // 压暗层：只露在面板右侧（面板本身不透明），文字 / 图片不会和抽屉抢视线
            .background(Color.Black.copy(alpha = 0.45f * fraction))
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
            // 点面板外的右侧空白关闭；面板自身消费点击（见下），不会误关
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
                    .clip(PanelShape)
                    .background(panelSolid)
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

                // ---- 2. 已选条件（最多 5 个）：空的时候整行不占位 ----
                val selected = LibraryState.conds
                if (selected.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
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
                        drawPath(p, accent)
                    }
                }

                // ---- 5. 底部 4 个类型圆钮：社团 / 系列 / 声优 / 标签 ----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SIDE_FILTERS.forEach { entry ->
                        val active = entry.type == activeType
                        val count = selected.count { it.type == entry.type }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Orb(
                                size = TypeOrbSize,
                                active = active,
                                badge = count,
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

    Column(
        modifier = modifier
            .clip(ShapeContainer)
            .background(WebColors.control(1f))
            .border(1.dp, WebColors.Border, ShapeContainer)
            .padding(10.dp),
    ) {
        if (q.isEmpty()) {
            // 全部标签：正常从上往下排，可滚动
            val scroll = rememberScrollState()
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll),
            ) {
                if (items.isEmpty()) {
                    Text(
                        "加载中…",
                        fontSize = 13.sp,
                        color = WebColors.Muted,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items.forEach { item ->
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
        } else {
            // 匹配结果：替换上方列表，整体贴底（紧挨输入栏上方），从下往上堆
            val scroll = rememberScrollState()
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.BottomStart,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(scroll),
                ) {
                    if (matches.isEmpty()) {
                        Text(
                            "无匹配项",
                            fontSize = 13.sp,
                            color = WebColors.Muted,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            matches.forEach { item ->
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

/** 标签选项：不透明底 + 描边 + 4dp 圆角；已选中 = 强调色实底 + onPrimary 字。 */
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
            .background(if (active) accent else panelChipBg())
            .border(1.dp, if (active) accent else WebColors.Border, ShapeItem)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            color = if (active) onAccent else WebColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = count.toString(),
            fontSize = 11.sp,
            color = if (active) onAccent else WebColors.Muted,
        )
    }
}

private fun panelChipBg(): Color = Color(0xFF2B2B36)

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
 * 圆钮：**只有图标、绝对居中**。当前选中时强调色实底（onAccent 图标），否则深底 + 描边。
 * 右上角显示已选数量角标（画在裁剪层之外，不会被圆裁掉）。
 */
@Composable
private fun Orb(
    size: Dp,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    active: Boolean = false,
    badge: Int = 0,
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
        if (badge > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .height(16.dp)
                    .background(if (active) onAccent else accent, ShapePill)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    badge.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) accent else onAccent,
                )
            }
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
