package com.yuzuki.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.yuzuki.app.data.AppContainer
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.data.MediaFile
import com.yuzuki.app.data.Work
import com.yuzuki.app.playback.PlaybackController
import com.yuzuki.app.playback.RepeatMode
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.ShapeTag
import com.yuzuki.app.ui.theme.SheetTokens
import com.yuzuki.app.ui.theme.WebColors
import com.yuzuki.app.ui.theme.pillTextStyle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 全屏播放器。信息区沿用 web `FullscreenPlayer.vue` 的结构（去掉顶部把手），
 * 控件区按用户提供的播放器视觉稿重排：
 *   ① 图标行：收藏星 / 详情(i) / 播放列表 …… 顺序随机 / 循环
 *   ② 进度行：左侧已播时间 · 白色细轨道 + 圆点 · 右侧总时长
 *   ③ 主按钮行：音量 / 上一曲 / 快退 / 播放 / 快进 / 下一曲 / 均衡器（预留）
 */
/** 标签圆角：全站基准（4dp）由 [ShapeTag] 提供，播放器是它的定义来源。 */
private val ChipShape = ShapeTag

/**
 * 播放列表标题栏高度（定值）。
 *
 * 它是「按住标题栏往下拉收起」热区的一部分（`SheetTokens.GrabberArea + 这一行`），
 * 所以不能靠 padding 撑出高度 —— 撑出来的高度一变，热区就对不上手指的位置了。
 */
private val PlaylistHeaderHeight = 56.dp

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FullscreenPlayer(
    onClose: () -> Unit,
    onOpenWork: (String) -> Unit,
    onApplyCond: (FilterCond) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by PlaybackController.state.collectAsState()
    val item = state.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current
    val accent = MaterialTheme.colorScheme.primary
    val accentFg = MaterialTheme.colorScheme.onPrimary
    // .fs-scrim = var(--panel)
    val scrim = WebColors.panel(appearance.navColor, appearance.panelAlpha)
    val panelSolid = WebColors.panel(appearance.navColor, 1f)
    val genreBg = WebColors.tagBg(appearance.tagColor, appearance.genreTagAlpha)
    val actorBg = WebColors.tagBg(appearance.actorColor, appearance.actorTagAlpha)
    val seekSeconds = AppContainer.settings.current.seekSeconds

    var seekPreview by remember { mutableStateOf<Float?>(null) }
    var playlistVisible by remember { mutableStateOf(false) }
    var volumeVisible by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    // 打开播放列表 / 切歌时滚到当前文件，冷启动恢复后也能直接看到上次那一首。
    // 键取「当前文件」而不是 queueIndex / queue.size：手动排序后下标会变，
    // 若按下标触发，排完序列表会被立刻拽回当前曲目。
    val playlistState = rememberLazyListState()
    LaunchedEffect(playlistVisible, state.current?.file?.id) {
        if (playlistVisible && state.queue.isNotEmpty()) {
            playlistState.scrollToItem(state.queueIndex.coerceIn(0, state.queue.lastIndex))
        }
    }

    // 快照恢复出来的 Work 只带标题 / 社团 / 声优，系列与类型标签是空的；
    // 这里按 rj 补一次详情，热启动（列表里带着完整 Work）不会重复请求。
    var detailWork by remember(item?.rj) { mutableStateOf<Work?>(null) }
    LaunchedEffect(item?.rj) {
        val rj = item?.rj ?: return@LaunchedEffect
        val known = item?.work
        if (known != null && known.tags.isNotEmpty() && known.series.isNotBlank()) return@LaunchedEffect
        detailWork = AppContainer.api.work(rj).getOrNull()?.work
    }
    val work = detailWork ?: item?.work
    val workFav = item != null && FavoritesState.workRjs.contains(item.rj)

    // 播放页是横向 Pager 的一页：翻页手势由 Pager 统一接管（跟手），
    // 页面自身不再识别横滑，避免和 Pager 抢手势。
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WebColors.PageBg),
    ) {
        // 底色：外观设置的面板色兜底（封面未加载 / 无曲目时可见）
        Box(modifier = Modifier.fillMaxSize().background(scrim))

        // ---- 背景：当前封面裁剪放大 + 模糊 + 压暗 ----
        // 纯装饰层，不承载任何文字与控件，因此不影响内容清晰度。
        if (item != null) {
            RemoteImage(
                url = AppContainer.api.coverUrl(item.rj),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.3f
                        scaleY = 1.3f
                    }
                    // Rectangle（默认）而不是 Unbounded：Unbounded 会让模糊采样画出图层边界，
                    // 在 Pager 里就糊到相邻的库页 / 历史页，看起来像一条外来遮罩。
                    // 这里封面已按 1.3 倍放大，边缘裁剪不可见，所以裁掉是安全的。
                    .blur(30.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle),
                contentScale = ContentScale.Crop,
                placeholder = Color.Transparent,
            )
            // 顶部略暗、中部透出封面、底部压到接近全黑，保证信息区与控件区文字可读
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x99000000),
                            0.45f to Color(0x73000000),
                            1f to Color(0xE6000000),
                        )
                    ),
            )
        }

        // 背景（封面模糊 + 渐变）铺满整块内容区，一直延伸到状态栏后面；
        // 控件与文字在这一层用 statusBarsPadding 避让，做到"背景沉浸、内容不挡"。
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- 封面：1:1 正方形，宽度撑满，居中，无上下色块 ----
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (item == null) {
                    Text("未开始播放", fontSize = 16.sp, color = WebColors.Muted)
                } else {
                    val side = minOf(maxWidth, maxHeight)
                    RemoteImage(
                        url = AppContainer.api.coverUrl(item.rj),
                        modifier = Modifier
                            .size(side)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop,
                        placeholder = Color.Transparent,
                    )
                }
            }

            if (item != null) {
                // ---- .fs-info：标题 → 社团 → 系列 → 声优 → 类型（顺序固定）----
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        work?.title?.ifBlank { item.rj } ?: item.rj,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = WebColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 当前播放的文件名：队列里换曲 / 冷启动恢复都要能一眼看出在放哪个文件
                    Text(
                        text = item.file.filename,
                        fontSize = 12.sp,
                        color = WebColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (work != null && work.circle.isNotBlank()) {
                        val circleFav = FavoritesState.circles.contains(work.circle)
                        Row(
                            modifier = Modifier
                                .clip(ChipShape)
                                .clickable { applyFilter(onApplyCond, onClose, FilterCond("circle", work.circle)) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("社团", fontSize = 14.sp, color = WebColors.Muted)
                            Text(
                                work.circle,
                                fontSize = 14.sp,
                                color = WebColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(ChipShape)
                                    .background(accent)
                                    .clickable {
                                        scope.launch {
                                            FavoritesState.toggleWithToast("circle", work.circle)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (circleFav) "−" else "+",
                                    style = pillTextStyle(13.sp, FontWeight.Bold),
                                    color = accentFg,
                                )
                            }
                        }
                    }

                    // 系列：与社团同样一行，点击加入筛选（系列没有独立收藏，故不带 + 按钮）
                    if (work != null && work.series.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(ChipShape)
                                .clickable { applyFilter(onApplyCond, onClose, FilterCond("series", work.series)) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("系列", fontSize = 14.sp, color = WebColors.Muted)
                            Text(
                                work.series,
                                fontSize = 14.sp,
                                color = WebColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }

                    if (work != null && work.actors.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            work.actors.take(6).forEach { actor ->
                                FavChip(
                                    text = actor,
                                    category = "",
                                    background = actorBg,
                                    favored = FavoritesState.actors.contains(actor),
                                    onToggleFav = { scope.launch { FavoritesState.toggleWithToast("actor", actor) } },
                                    onClick = { applyFilter(onApplyCond, onClose, FilterCond("actor", actor)) },
                                )
                            }
                        }
                    }

                    if (work != null && work.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            work.tags.take(8).forEach { tag ->
                                FavChip(
                                    text = tag.name,
                                    category = tag.category,
                                    background = genreBg,
                                    favored = FavoritesState.tags.contains(tag.name),
                                    onToggleFav = {
                                        scope.launch {
                                            FavoritesState.toggleWithToast("tag", tag.name, tag.category)
                                        }
                                    },
                                    onClick = { applyFilter(onApplyCond, onClose, FilterCond("tag", tag.name)) },
                                )
                            }
                        }
                    }
                }

                // ---- 控件区（按视觉稿）----
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // ① 图标行：收藏星 / 详情 / 播放列表 …… 顺序随机 / 循环
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconTap(onClick = {
                                scope.launch { FavoritesState.toggleWorkWithToast(item.rj) }
                            }) {
                                FavoriteStarIcon(
                                    favored = workFav,
                                    tint = if (workFav) accent else Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            IconTap(onClick = { onOpenWork(item.rj) }) {
                                InfoCircleIcon(Color.White, Modifier.size(24.dp))
                            }
                            IconTap(onClick = { playlistVisible = true }) {
                                PlaylistIcon(Color.White, Modifier.size(24.dp))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 随机：开 / 关，开启时变色并在底部提示
                            IconTap(onClick = {
                                PlaybackController.toggleShuffle()
                                AppToast.show(
                                    if (PlaybackController.state.value.shuffle) "随机播放已开启"
                                    else "随机播放已关闭",
                                )
                            }) {
                                ShuffleIcon(
                                    tint = if (state.shuffle) accent else Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            // 循环只有两态：顺序播放 ↔ 单曲循环。
                            // 切换不改颜色，只靠右下角有没有「1」区分单曲循环。
                            IconTap(onClick = {
                                PlaybackController.cycleRepeat()
                                AppToast.show(
                                    when (PlaybackController.state.value.repeat) {
                                        RepeatMode.ONE -> "单曲循环"
                                        RepeatMode.ALL -> "列表循环"
                                        RepeatMode.OFF -> "顺序播放"
                                    },
                                )
                            }) {
                                Box {
                                    RepeatIcon(Color.White, Modifier.size(24.dp))
                                    if (state.repeat == RepeatMode.ONE) {
                                        Text(
                                            "1",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .offset(x = 3.dp, y = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ② 进度行：已播时间 · 轨道 · 总时长
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 注意：不能用 coerceAtLeast(1) 兜底 —— duration 无效时会变成 1ms，
                        // 进度条比例乘出来几乎是 0，点了后面就跳回开头
                        val duration = state.durationMs.coerceAtLeast(0L)
                        val value = seekPreview ?: state.positionMs.toFloat().coerceAtMost(duration.toFloat())
                        Text(fmtTime(value.toLong()), fontSize = 13.sp, color = Color.White)
                        ProgressSlider(
                            progress = if (duration > 0f) (value / duration).coerceIn(0f, 1f) else 0f,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            onChange = { ratio ->
                                if (duration > 0f) seekPreview = ratio * duration
                            },
                            onCommit = { ratio ->
                                // 只传比例，时长由 player 提供：状态里的 duration 可能瞬时无效
                                PlaybackController.seekToRatio(ratio)
                                seekPreview = null
                            },
                        )
                        Text(fmtTime(state.durationMs), fontSize = 13.sp, color = Color.White)
                    }

                    // ③ 主按钮行：音量 / 上一曲 / 快退 / 播放 / 快进 / 下一曲 / 均衡器
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenterCell {
                                Box {
                                    IconTap(onClick = { volumeVisible = !volumeVisible }) {
                                        VolumeIcon(
                                            on = state.volume > 0f,
                                            tint = if (volumeVisible) accent else Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    // 真·弹出框：使用 Popup 绘制在独立窗口里，
                                    // 不参与布局，因此不会把上下控件顶位移。
                                    if (volumeVisible) {
                                        Popup(
                                            popupPositionProvider = AboveAnchorProvider,
                                            onDismissRequest = { volumeVisible = false },
                                            properties = PopupProperties(focusable = true),
                                        ) {
                                            VolumePane(
                                                value = state.volume,
                                                onChange = { PlaybackController.setVolume(it) },
                                                background = panelSolid,
                                            )
                                        }
                                    }
                                }
                            }
                            CenterCell {
                                IconTap(onClick = { PlaybackController.prev() }) {
                                    PrevIcon(Color.White, Modifier.size(26.dp))
                                }
                            }
                            CenterCell {
                                IconTap(onClick = { PlaybackController.seekBy(-seekSeconds) }) {
                                    RewindIcon(Color.White, Modifier.size(26.dp))
                                }
                            }
                            CenterCell {
                                IconTap(size = 54.dp, onClick = { PlaybackController.toggle() }) {
                                    if (state.playing) {
                                        PauseIcon(Color.White, Modifier.size(38.dp))
                                    } else {
                                        PlayIcon(Color.White, Modifier.size(38.dp))
                                    }
                                }
                            }
                            CenterCell {
                                IconTap(onClick = { PlaybackController.seekBy(seekSeconds) }) {
                                    ForwardIcon(Color.White, Modifier.size(26.dp))
                                }
                            }
                            CenterCell {
                                IconTap(onClick = { PlaybackController.next() }) {
                                    NextIcon(Color.White, Modifier.size(26.dp))
                                }
                            }
                            // 均衡器入口：暂不接功能，留给后续 EQ
                            CenterCell {
                                IconTap(onClick = { }) {
                                    EqualizerIcon(Color.White, Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    "从作品详情或播放列表开始播放",
                    fontSize = 14.sp,
                    color = WebColors.Muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                )
            }
        }

        // ---- 播放列表（底部 55%，顶部圆角 12）----
        if (playlistVisible && item != null) {
            // 拖动排序（幽灵层版，2026-11-30 第三次重做）：
            //
            // 前两版都把拖拽手势挂在「行」上，都被 LazyColumn 的行生命周期坑了：
            //   v1 顺序不动、只靠 translationY 跟手 —— 被拖行的布局槽位留在原下标，
            //      贴边滚动把它推出可视区后行被回收，指针没了，手势当场断；
            //   v2 改成拖动中真换位 —— 行一换位仍可能被 LazyColumn 重建，压到列表顶部时同样断。
            // 共同点：**手势依赖行节点存活**。所以这一版把手势挪到列表容器上（与行无关），
            // 被拖行改由列表**外面**的幽灵层绘制：
            //   - 长按在容器上判定（Initial 阶段），命中按下点所在的行；
            //   - 拖拽期间容器在 Initial 阶段吃掉事件：列表自己不再滚，滚动只由贴边规则驱动；
            //   - 幽灵层按 dragVisualY 绝对定位，行怎么换位、怎么被回收都不影响它；
            //   - 落点 = 幽灵中心压到哪个槽位，就把被拖行换到那个下标（行等高 ⇒ 槽位与顺序无关，不会来回跳）。
            val dragQueue = remember { mutableStateListOf<MediaFile>().apply { addAll(state.queue) } }
            var dragId by remember { mutableStateOf<Long?>(null) }
            // 被拖行「想待的位置」：列表可视区坐标（与 layoutInfo.offset 同一原点）。
            // 手指位移只改它，幽灵层按它定位 —— 不再依赖被拖行自己的布局槽位。
            var dragVisualY by remember { mutableFloatStateOf(0f) }
            // 行高：幽灵层的高度与落点换算都靠它（行都是单行文本等高）
            var dragRowH by remember { mutableFloatStateOf(0f) }
            val density = LocalDensity.current
            val edgePx = with(density) { 56.dp.toPx() }
            val rollStepPx = with(density) { 9.dp.toPx() }
            // 队列被外部换掉（切作品 / 自动切歌重建）时同步本地镜像；
            // 拖动中不动，否则正在拖的那一行会被从手下抽走
            LaunchedEffect(state.queue, dragId) {
                if (dragId == null && dragQueue.map { it.id } != state.queue.map { it.id }) {
                    dragQueue.clear()
                    dragQueue.addAll(state.queue)
                }
            }
            // 把被拖行在队列里的位置换到 [to]
            fun moveWithin(id: Long, to: Int) {
                val from = dragQueue.indexOfFirst { it.id == id }
                if (from < 0 || from == to || to !in dragQueue.indices) return
                dragQueue.add(to, dragQueue.removeAt(from))
            }
            // 拖动期间每帧一轮：夹住幽灵位置 → 算落点换位 → 贴边自动滚动。
            // 这里**完全不读被拖行的布局信息**（它可能已经被 LazyColumn 回收），只认幽灵位置 + 可见行。
            LaunchedEffect(dragId) {
                val id = dragId ?: return@LaunchedEffect
                while (true) {
                    withFrameNanos { }
                    val info = playlistState.layoutInfo
                    // 所有行等高，随便取一个可见行的高度当作步长
                    val rowH = info.visibleItemsInfo.firstOrNull()?.size?.toFloat() ?: continue
                    dragRowH = rowH
                    // 幽灵只能待在可视区内；手指继续往外拖由「贴边自动滚动」接手
                    dragVisualY = dragVisualY.coerceIn(
                        info.viewportStartOffset.toFloat(),
                        (info.viewportEndOffset - rowH).toFloat(),
                    )
                    // 落点：幽灵中心压在哪个槽位上，就把被拖行换到那个槽位的下标。
                    // 行等高 ⇒ 槽位位置与顺序无关，换完位下一帧不会再判成另一个槽位，不会来回跳。
                    val center = dragVisualY + rowH / 2f
                    val target = info.visibleItemsInfo.firstOrNull {
                        it.key != id && center >= it.offset && center < it.offset + it.size
                    }?.index
                    if (target != null) {
                        val cur = dragQueue.indexOfFirst { it.id == id }
                        if (cur >= 0 && cur != target) moveWithin(id, target)
                    }
                    // 贴住上下边时自动滚动：滚动只带着列表走，幽灵停在手指处，
                    // 新露出来的行被幽灵压到就换位 —— 手感就是「列表慢慢滚，行一直按在我手里」
                    val step = DragAutoScroll.step(
                        center = center,
                        viewportStart = info.viewportStartOffset,
                        viewportEnd = info.viewportEndOffset,
                        edge = edgePx,
                        maxStep = rollStepPx,
                    )
                    if (step != 0f) playlistState.scrollBy(step)
                }
            }
            // 收尾：顺序在拖动过程中已经改好，这里只把最终顺序交给播放器。
            // `reorderQueue` 对「同一批文件、顺序没变」会直接忽略，不必自己判重。
            fun commitDrag() {
                val order = dragQueue.toList()
                dragId = null
                dragRowH = 0f
                PlaylistDrag.active = false
                PlaybackController.reorderQueue(order)
            }
            // 列表被关掉 / 页面销毁时手势随协程一起消失，这里兜底把 Pager 的翻页手势还回去
            DisposableEffect(Unit) {
                onDispose { PlaylistDrag.active = false }
            }
            // 弹出 / 收起动画、压暗层、顶部白条、下拉收起全部由 SheetPanel 统一接管：
            // 与作品详情弹框同一套时长与缓动（SheetTokens），不再「瞬间出现又瞬间消失」。
            SheetPanel(
                onDismiss = { playlistVisible = false },
                heightFraction = 0.55f,
                // 白条 + 标题栏这一条带子：按住往下拉就能收起，列表滚到哪都行
                dragZoneHeight = SheetTokens.GrabberArea + PlaylistHeaderHeight,
                // 带子以外的列表区域仍要求滚到顶部才接管下拉，否则正常滚动 / 长按排序
                atTop = {
                    playlistState.firstVisibleItemIndex == 0 &&
                        playlistState.firstVisibleItemScrollOffset == 0
                },
                // 长按排序期间不许把框往下拉：否则往下拖排序项会顺手把列表关掉
                dragSuppressed = { PlaylistDrag.active },
                grabber = true,
            ) { close ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PlaylistHeaderHeight)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "播放列表",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WebColors.Text,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier.size(32.dp).clip(CircleShape).clickable { close() },
                        contentAlignment = Alignment.Center,
                    ) {
                        ClearIcon(WebColors.Muted, Modifier.size(15.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(WebColors.Border))
                // 列表与幽灵层同处一个坐标系：LazyColumn 的内边距挪到这个 Box 上，
                // 这样 layoutInfo 的 offset 与幽灵的 offset 都相对同一个左上角，不用加偏移。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    LazyColumn(
                        state = playlistState,
                        modifier = Modifier
                            .fillMaxSize()
                            // 长按拖拽的手势挂在**列表容器**上，不挂在行上（2026-11-30 第二次重做）：
                            // 行挂在行上时，只要它在 LazyColumn 里换了位 / 被回收，行的 pointerInput
                            // 就可能被重建，手势当场结束 —— 用户看到的就是「还没松手，项目就被放下」。
                            // 挂在容器上则与行的生命周期无关：行随便换位、随便回收，按住的手势都在。
                            .pointerInput(Unit) {
                                val slop = viewConfiguration.touchSlop
                                val longPressMs = viewConfiguration.longPressTimeoutMillis
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    var dragging = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        if (!dragging) {
                                            // 手指先动 = 想滚动 / 想点击，本轮不抢
                                            if ((change.position - down.position).getDistance() > slop) break
                                            if (change.uptimeMillis - down.uptimeMillis < longPressMs) continue
                                            // 长按成立：命中按下点所在的那一行
                                            val row = playlistState.layoutInfo.visibleItemsInfo.firstOrNull {
                                                change.position.y >= it.offset &&
                                                    change.position.y < it.offset + it.size
                                            } ?: break
                                            val id = row.key as? Long ?: break
                                            dragId = id
                                            dragVisualY = row.offset.toFloat()
                                            dragRowH = row.size.toFloat()
                                            // 拖列表期间禁掉横向翻页：手指斜着拖时 Pager 会抢走手势
                                            PlaylistDrag.active = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            dragging = true
                                        }
                                        // 拖拽中在 Initial 阶段就把事件吃掉：列表自己不再滚
                                        // （滚动完全交给贴边规则），外层弹层也拉不动
                                        val dy = change.positionChange().y
                                        change.consume()
                                        dragVisualY += dy
                                    }
                                    // 松手 / 被系统打断都按当前顺序提交，顺序在拖动过程中已经改好
                                    if (dragging) commitDrag()
                                }
                            },
                    ) {
                        itemsIndexed(dragQueue, key = { _, file -> file.id }) { _, file ->
                            val lifted = dragId == file.id
                            PlaylistRowContent(
                                file = file,
                                playing = file.id == item.file.id,
                                dragging = lifted,
                                surface = panelSolid,
                                accent = accent,
                                // 被拎起来的那一行原地留空（真正的画面画在下面的幽灵层）
                                modifier = Modifier
                                    .alpha(if (lifted) 0f else 1f)
                                    .combinedClickable(
                                        onClick = {
                                            PlaybackController.play(item.rj, file, item.work, state.queue)
                                            // 走带滑出动画的 close，而不是直接置 false
                                            close()
                                        },
                                        onLongClick = {},
                                    ),
                            )
                        }
                    }
                    // 幽灵层：被拖起来的行单独画在列表**外面**，与行的布局 / 回收彻底解耦
                    val lifted = dragQueue.firstOrNull { it.id == dragId }
                    if (lifted != null && dragRowH > 0f) {
                        PlaylistRowContent(
                            file = lifted,
                            playing = lifted.id == item.file.id,
                            dragging = true,
                            surface = panelSolid,
                            accent = accent,
                            modifier = Modifier
                                .offset { IntOffset(0, dragVisualY.roundToInt()) }
                                .zIndex(2f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 播放列表的一行（列表项与拖拽幽灵层共用同一份渲染，避免两处样式走样）。
 *
 * 圆角 / 底色 / 内距都在这里：列表项额外挂点击与隐藏（被拎起来时原地留空），
 * 幽灵层只负责位置，所以两层画出来必然一模一样。
 */
@Composable
private fun PlaylistRowContent(
    file: MediaFile,
    playing: Boolean,
    dragging: Boolean,
    surface: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    // 拖动中必须是不透明底，否则会透出被它盖住的行
                    dragging -> surface
                    playing -> accent.copy(alpha = 0.2f)
                    else -> Color.Transparent
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 左侧图标：平时是音符（视频为 ▶），拖起来后变成列表图标 —— 提示可以上下拖
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (dragging) {
                PlaylistIcon(accent, Modifier.size(16.dp))
            } else {
                Text(
                    if (file.playable && file.kind == "video") "▶" else "♪",
                    fontSize = 13.sp,
                    color = WebColors.Muted,
                )
            }
        }
        Text(
            file.filename,
            fontSize = 14.sp,
            color = if (playing) accent else WebColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun applyFilter(onApplyCond: (FilterCond) -> Unit, onClose: () -> Unit, cond: FilterCond) {
    onApplyCond(cond)
    onClose()
}

/** 播放器里的纯图标按钮：无边框、无底色，只有一个 ≥44dp 的触控区。 */
@Composable
private fun IconTap(
    size: Dp = 44.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 主按钮行的一格：等分宽度，图标居中。 */
@Composable
private fun RowScope.CenterCell(content: @Composable () -> Unit) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        content()
    }
}

/** 进度条：白色细轨道 + 白色圆点，点击 / 拖动都能跳转。 */
@Composable
private fun ProgressSlider(
    progress: Float,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                    onChange(ratio)
                    onCommit(ratio)
                }
            }
            .pointerInput(Unit) {
                var lastX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        lastX = offset.x
                        onChange((offset.x / size.width).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        lastX = change.position.x
                        onChange((change.position.x / size.width).coerceIn(0f, 1f))
                    },
                    onDragEnd = { onCommit((lastX / size.width).coerceIn(0f, 1f)) },
                    onDragCancel = { onCommit((lastX / size.width).coerceIn(0f, 1f)) },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackH = 4.dp.toPx()
            val knobR = 9.dp.toPx()
            val usable = (size.width - knobR * 2).coerceAtLeast(1f)
            val x = knobR + usable * progress.coerceIn(0f, 1f)

            drawRoundRect(
                color = Color(0x59FFFFFF),
                topLeft = Offset(knobR, cy - trackH / 2),
                size = Size(usable, trackH),
                cornerRadius = CornerRadius(trackH / 2),
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(knobR, cy - trackH / 2),
                size = Size((x - knobR).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2),
            )
            drawCircle(color = Color.White, radius = knobR, center = Offset(x, cy))
        }
    }
}

/** 音量弹条内容：竖排滑块 + 百分比（由 Popup 承载，不参与页面布局）。 */
@Composable
private fun VolumePane(
    value: Float,
    onChange: (Float) -> Unit,
    background: Color,
) {
    Column(
        modifier = Modifier
            .width(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(background)
            .border(1.dp, WebColors.Border, RoundedCornerShape(23.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VerticalVolumeSlider(
            value = value,
            onChange = onChange,
            modifier = Modifier.width(30.dp).height(118.dp),
        )
        Text(
            "${(value.coerceIn(0f, 1f) * 100).roundToInt()}",
            fontSize = 11.sp,
            color = WebColors.Muted,
        )
    }
}

@Composable
private fun VerticalVolumeSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChange(1f - (offset.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        onChange(1f - (offset.y / size.height).coerceIn(0f, 1f))
                    },
                    onVerticalDrag = { change, _ ->
                        onChange(1f - (change.position.y / size.height).coerceIn(0f, 1f))
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val trackW = 4.dp.toPx()
            val knobR = 7.dp.toPx()
            val top = knobR
            val bottom = size.height - knobR
            val y = bottom - (bottom - top) * value.coerceIn(0f, 1f)

            drawRoundRect(
                color = Color(0x59FFFFFF),
                topLeft = Offset(cx - trackW / 2, top),
                size = Size(trackW, (bottom - top).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(trackW / 2),
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(cx - trackW / 2, y),
                size = Size(trackW, (bottom - y).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(trackW / 2),
            )
            drawCircle(color = Color.White, radius = knobR, center = Offset(cx, y))
        }
    }
}

/** 标签内的 +/- 区块（.fav-toggle：24 宽，与文字用 1px 竖线分隔）。 */
@Composable
private fun FavChip(
    text: String,
    category: String,
    background: Color,
    favored: Boolean,
    onToggleFav: () -> Unit,
    onClick: () -> Unit,
) {
    // 自定义标签（含内置「全年龄」）与 web `.tag-custom` 一致：深绿底 + 薄荷绿字 + 深绿描边
    val custom = category == CUSTOM_TAG
    Row(
        modifier = Modifier
            .height(24.dp)
            .clip(ChipShape)
            .background(if (custom) WebColors.CustomTagBg else background)
            .then(if (custom) Modifier.border(1.dp, WebColors.CustomTagBorder, ChipShape) else Modifier)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = pillTextStyle(12.sp),
            color = if (custom) WebColors.CustomTagFg else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp, end = 2.dp),
        )
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(24.dp)
                .clickable(onClick = onToggleFav),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (favored) "−" else "+",
                style = pillTextStyle(12.sp, FontWeight.Bold),
                color = if (custom) WebColors.CustomTagFg.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

/** 把弹层放在锚点正上方居中（越界时贴边）。 */
private val AboveAnchorProvider = object : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = anchorBounds.center.x - popupContentSize.width / 2
        val y = anchorBounds.top - popupContentSize.height - 12
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceAtLeast(0),
        )
    }
}

/** 与 web 的 fmt() 一致：m:ss。 */
private fun fmtTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}
