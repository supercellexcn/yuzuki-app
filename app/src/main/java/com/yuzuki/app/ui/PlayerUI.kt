package com.yuzuki.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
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
import com.yuzuki.app.playback.SleepTimer
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.ShapeTag
import com.yuzuki.app.ui.theme.SheetTokens
import com.yuzuki.app.ui.theme.WebColors
import com.yuzuki.app.ui.theme.pillTextStyle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 全屏播放器。信息区沿用 web `FullscreenPlayer.vue` 的结构（去掉顶部把手），
 * 控件区按用户提供的播放器视觉稿重排：
 *   ① 图标行：收藏星 / 详情(i) / 播放列表 …… 顺序随机 / 循环
 *   ② 进度行：左侧已播时间 · 白色细轨道 + 圆点 · 右侧总时长
 *   ③ 主按钮行：音量 / 上一曲 / 快退 / 播放 / 快进 / 下一曲 / 定时关闭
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
    var sleepVisible by remember { mutableStateOf(false) }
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
                    // 当前播放的文件名：队列里换曲 / 冷启动恢复都要能一眼看出在放哪个文件。
                    // 文件名常常长过一屏（「01 - 场景名（台本+SE）.wav」这类），
                    // 单行省略号看不全，改为官方 basicMarquee：只在溢出时滚动。
                    // 注意 iterations 必须显式给 Int.MAX_VALUE —— 1.7.4 的 MarqueeDefaults.Iterations 是 3，
                    // 滚三遍后 runAnimation 直接 return，之后永久静止（看起来就像没滚过）。
                    Text(
                        text = item.file.filename,
                        fontSize = 12.sp,
                        color = WebColors.Muted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 1200,
                            ),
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
                                    IconTap(onClick = {
                                        // 两个弹层互斥：同一时刻只留一个，否则会叠在一起
                                        sleepVisible = false
                                        volumeVisible = !volumeVisible
                                    }) {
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
                            // 定时关闭：点击向上弹出固定 15 分钟一档的刻度条（原均衡器预留位）
                            CenterCell {
                                Box {
                                    IconTap(onClick = {
                                        volumeVisible = false
                                        sleepVisible = !sleepVisible
                                    }) {
                                        AlarmIcon(
                                            // 计时中常亮主题色：面板收起来后也能看到「已设了定时」
                                            tint = if (state.sleepRemainingMs > 0L || sleepVisible) accent
                                            else Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    if (sleepVisible) {
                                        Popup(
                                            popupPositionProvider = AboveAnchorProvider,
                                            onDismissRequest = { sleepVisible = false },
                                            properties = PopupProperties(focusable = true),
                                        ) {
                                            SleepTimerPane(
                                                remainingMs = state.sleepRemainingMs,
                                                onPick = { PlaybackController.setSleepTimer(it) },
                                                background = panelSolid,
                                                accent = accent,
                                            )
                                        }
                                    }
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
            // 拖动排序：交给 sh.calvin.reorderable（2026-11-30 第四次改法）。
            //
            // 自研的三版都栽在同一处：**手势挂在行上，而行的生命周期由 LazyColumn 决定** ——
            // v1 顺序不动只靠 translationY，槽位被滚出可视区后行被回收；v2 拖动中真换位，行被重建；
            // v3 把手势挪到容器 + 幽灵层，又出现「隐藏行 + 幽灵行」双份绘制的重影和贴边换格抖动。
            // 这个库的做法就是业内标准：**单份绘制、行内平移、跨过半行才换位、滚动量与位移同源**，
            // 由它维护全部几何；我们只做两件事 —— 换位时同步本地顺序、拖拽开始/结束时开关 PlaylistDrag
            //（PlaylistDrag 用来禁掉横向翻页，并让 SheetPanel 的下拉关闭让路）。
            val dragQueue = remember { mutableStateListOf<MediaFile>().apply { addAll(state.queue) } }
            val reorderState = rememberReorderableLazyListState(playlistState) { from, to ->
                // onMove 里必须**同步**改数据（不能 launch），否则被拖行会闪一下
                if (from.index in dragQueue.indices && to.index in dragQueue.indices) {
                    dragQueue.add(to.index, dragQueue.removeAt(from.index))
                }
            }
            // 队列被外部换掉（切作品 / 自动切歌重建）时同步本地镜像；拖动中不动，
            // 否则正在拖的那一行会被从手下抽走
            LaunchedEffect(state.queue) {
                if (!PlaylistDrag.active && dragQueue.map { it.id } != state.queue.map { it.id }) {
                    dragQueue.clear()
                    dragQueue.addAll(state.queue)
                }
            }
            // 列表被关掉 / 页面销毁时兜底把翻页与弹层手势还回去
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
                LazyColumn(
                    state = playlistState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    itemsIndexed(dragQueue, key = { _, file -> file.id }) { _, file ->
                        // ReorderableItem 负责「单份绘制 + 行内平移 + 换位」，重影与抖动都不归我们管了
                        ReorderableItem(reorderState, key = file.id) { isDragging ->
                            PlaylistRowContent(
                                file = file,
                                playing = file.id == item.file.id,
                                dragging = isDragging,
                                surface = panelSolid,
                                accent = accent,
                                modifier = Modifier
                                    // 点一下 = 播这首并关框；长按 = 拖拽排序（handle 自带长按判定）
                                    .combinedClickable(
                                        onClick = {
                                            PlaybackController.play(item.rj, file, item.work, state.queue)
                                            // 走带滑出动画的 close，而不是直接置 false
                                            close()
                                        },
                                        onLongClick = {},
                                    )
                                    .longPressDraggableHandle(
                                        onDragStarted = {
                                            // 拖拽期间禁掉横向翻页 + 让弹层的下拉关闭失效
                                            PlaylistDrag.active = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragStopped = {
                                            PlaylistDrag.active = false
                                            // 顺序在拖动过程中已同步到本地镜像，这里一次性交给播放器
                                            PlaybackController.reorderQueue(dragQueue.toList())
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 播放列表的一行。圆角 / 底色 / 内距都在这里，位置与手势由调用方（ReorderableItem）负责。
 * 拖动中换成不透明底色，避免透出被它盖住的行。
 */
@OptIn(ExperimentalFoundationApi::class)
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
        // 文件名：路径式长名字（「01 - 场景（台本+SE）.wav」）在窄行里被截断看不全，
        // 这里用官方 basicMarquee。iterations 必须显式无限：库默认只滚 3 遍，
        // 用完就永久静止（见播放页同处注释），速度 / 停顿仍取库默认 30dp/s、各 1.2s。
        Text(
            file.filename,
            fontSize = 14.sp,
            color = if (playing) accent else WebColors.Text,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .weight(1f)
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 1200,
                    repeatDelayMillis = 1200,
                ),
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

/**
 * 定时关闭面板：竖向刻度条，7 个固定点（关 / 15 / 30 / 45 / 60 / 75 / 90 分钟）。
 *
 * 与音量面板同一套外观（同宽圆角竖条 + Popup 承载），但**不是无极拖动**：
 * 手指位置先吸附到最近的刻度，松手才提交，因此不会出现「设了 7 分钟」这种值。
 * 顶部实时回显选中档位与剩余时间，选「关」即取消定时。
 */
@Composable
private fun SleepTimerPane(
    remainingMs: Long,
    onPick: (Int) -> Unit,
    background: Color,
    accent: Color,
) {
    val stops = SleepTimer.stops
    // 只在本面板首次进入组合时对齐到「已设定」的档位；
    // 之后拖动 / 剩余时间每秒变化都不能重置它，否则手柄会被拽回原位
    var picked by remember { mutableIntStateOf(SleepTimer.indexForRemaining(remainingMs)) }
    val pickedMinutes = SleepTimer.minutesAt(picked)
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .width(52.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, WebColors.Border, shape)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            SleepTimer.valueText(pickedMinutes),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (pickedMinutes == 0) WebColors.Muted else accent,
            maxLines = 1,
            softWrap = false,
        )
        // 单位行固定占位：0 也要占一行，否则切换「关 / 15」时整条会上下跳
        Text(
            SleepTimer.unitText(pickedMinutes).ifBlank { " " },
            fontSize = 9.sp,
            color = WebColors.Muted,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            if (remainingMs > 0L) "剩 ${SleepTimer.remainingText(remainingMs)}" else "未设定",
            fontSize = 9.sp,
            color = WebColors.Muted,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(132.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        picked = SleepTimer.indexAtFraction(offset.y / size.height)
                        onPick(SleepTimer.minutesAt(picked))
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            picked = SleepTimer.indexAtFraction(offset.y / size.height)
                        },
                        onVerticalDrag = { change, _ ->
                            picked = SleepTimer.indexAtFraction(change.position.y / size.height)
                        },
                        // 拖动过程中只改手柄位置，松手一次性提交：
                        // 否则每帧都重设到期时刻，倒计时会被一路往后推
                        onDragEnd = { onPick(SleepTimer.minutesAt(picked)) },
                        onDragCancel = { onPick(SleepTimer.minutesAt(picked)) },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val trackW = 3.dp.toPx()
                val dotR = 3.dp.toPx()
                val knobR = 6.dp.toPx()
                val top = knobR + 2.dp.toPx()
                val bottom = size.height - knobR - 2.dp.toPx()

                drawRoundRect(
                    color = Color(0x40FFFFFF),
                    topLeft = Offset(cx - trackW / 2, top),
                    size = Size(trackW, (bottom - top).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(trackW / 2),
                )
                stops.forEachIndexed { index, _ ->
                    val y = top + (bottom - top) * SleepTimer.fractionAt(index)
                    if (index == picked) {
                        drawCircle(color = accent, radius = knobR, center = Offset(cx, y))
                    } else {
                        drawCircle(color = Color(0xB3FFFFFF), radius = dotR, center = Offset(cx, y))
                    }
                }
            }
        }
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
