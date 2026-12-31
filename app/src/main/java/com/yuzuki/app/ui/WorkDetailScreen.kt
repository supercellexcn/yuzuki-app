package com.yuzuki.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import com.yuzuki.app.data.AppContainer
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.data.ImageSave
import com.yuzuki.app.data.MediaFile
import com.yuzuki.app.data.Work
import com.yuzuki.app.data.WorkDetail
import com.yuzuki.app.playback.PlaybackController
import com.yuzuki.app.ui.theme.LocalAppearance
import com.yuzuki.app.ui.theme.WebColors
import com.yuzuki.app.ui.theme.pillTextStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/*
 * 作品详情页：按 web `views/PlayerView.vue` + `components/FileList.vue` 的 CSS 1:1 复刻。
 * 网页在 412px 视口下的 px 值直接当 dp 用（与 LibraryScreen 同一套换算约定）。
 */

/** .file-list: radius 14 / border 1px / overflow hidden。 */
private val FileListShape = RoundedCornerShape(14.dp)

/** .cover: radius 10。 */
private val CoverShape = RoundedCornerShape(10.dp)

/** 全屏看图解码长边：卡片用 720，查看器提到 1440，比原图清晰又不会 OOM。 */
private const val VIEWER_TARGET_PX = 1440

/**
 * 文件行内「类型图标中心的窗口坐标」持有者。
 *
 * 布局每帧都可能重排（列表滚动），所以不能写成 Compose State（会逐帧触发反向重组）；
 * 这里只在点击那一瞬读一次，普通可变字段足够。
 */
private class IconAnchor {
    var center: Offset = Offset.Zero
}

private fun MediaFile.depth(): Int = (relPath.split('/').size - 1).coerceAtLeast(0)

/** FileList.formatSize：B / KB / MB / GB（大图查看器也会用到，图片可能上百 MB）。 */
private fun formatSize(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    n < 1024L * 1024 * 1024 -> "%.1f MB".format(n / 1024.0 / 1024.0)
    else -> "%.2f GB".format(n / 1024.0 / 1024.0 / 1024.0)
}

/** FileList.icon：文件类型 → 线性图标名。 */
private fun kindIcon(kind: String): String = when (kind) {
    "audio" -> "music"
    "video" -> "video"
    "image" -> "image"
    else -> "file"
}

/**
 * 作品详情的内容体（2026-11-25 起不再是一个整页界面，而是详情弹出框里的内容）。
 *
 * 顶栏、弹出框外壳、下滑关闭手势都在 [WorkDetailOverlay] / [DetailSheet] 里；
 * 这里只负责内容与会话级状态。列表状态由外层注入：弹框要读「是否已在顶部」来决定
 * 下拉是关框还是正常浏览文件。
 */
@Composable
fun WorkDetailScreen(
    rj: String,
    listState: LazyListState,
    onOpenWork: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 随机推荐浮层里的卡片形态：
     * 通栏正方形大封面（宽 = 卡片宽）→ 作品信息 → 文件列表；
     * 不显示「相关推荐」，也不请求推荐接口。其余交互（展开目录 / 播放 / 看图 / 收藏 / 点标签筛选）
     * 与详情弹框完全复用同一套实现。
     */
    randomCard: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val playState by PlaybackController.state.collectAsState()
    val appearance = LocalAppearance.current
    val nav = appearance.navColor

    var detail by remember(rj) { mutableStateOf<WorkDetail?>(null) }
    var error by remember(rj) { mutableStateOf<String?>(null) }
    var recommendations by remember(rj) { mutableStateOf<List<Work>>(emptyList()) }
    var recLoading by remember(rj) { mutableStateOf(false) }
    var expanded by remember(rj) { mutableStateOf<Set<String>>(emptySet()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var viewerFiles by remember { mutableStateOf<List<MediaFile>>(emptyList()) }

    suspend fun reload() {
        error = null
        AppContainer.library.work(rj).fold(
            onSuccess = { detail = it },
            onFailure = {
                detail = null
                error = it.message ?: "加载失败"
            },
        )
        if (!randomCard && AppContainer.settings.current.recommendationEnabled) {
            recLoading = true
            AppContainer.api.recommendations(rj)
                .onSuccess { recommendations = it }
                .onFailure { recommendations = emptyList() }
            recLoading = false
        }
    }

    LaunchedEffect(rj, randomCard) { reload() }
    // 图片查看器打开时，系统返回先关查看器，不直接退出作品
    BackHandler(enabled = viewerIndex != null) { viewerIndex = null }

    val data = detail
    val work = data?.work
    val files = data?.files.orEmpty()
    val fav = FavoritesState.workRjs.contains(rj)
    // 封面原图宽高比：容器按它定形，避免 Fit 留黑边（缓存命中时首帧即正确）
    val coverUrl = AppContainer.api.coverUrl(rj)
    var coverAspect by remember(coverUrl) {
        val bmp = ImageCache.peek(coverUrl)
        mutableStateOf(if (bmp != null && bmp.height > 0) bmp.width.toFloat() / bmp.height else 1f)
    }
    val onCoverSize: (Int, Int) -> Unit = { w, h ->
        if (w > 0 && h > 0) coverAspect = w.toFloat() / h
    }
    // 图片查看器：只在「被点图片的同一目录」内左右切换（web openImage）
    val images = files.filter { !it.isDir && it.kind == "image" }
    // 播放候选池：整棵文件树的可播放项。真正的队列由 PlaybackController 按「被点文件所在目录」
    // 收敛（QueueMath.sameDir），所以这里给全量即可，不要在这里提前按目录过滤。
    val queue = files.filter { it.playable }

    val panelBg = WebColors.panel(nav, appearance.panelAlpha)
    val filelistBg = WebColors.panel(nav, appearance.filelistAlpha)
    val genreBg = WebColors.tagBg(appearance.tagColor, appearance.genreTagAlpha)
    val actorBg = WebColors.tagBg(appearance.actorColor, appearance.actorTagAlpha)
    val accent = MaterialTheme.colorScheme.primary

    Column(modifier = modifier.fillMaxSize()) {
        if (data == null || work == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // .empty { padding: 60px 0; text-align: center; color: var(--muted) }
                Text(
                    text = error?.let { "加载失败：$it" } ?: "加载中…",
                    fontSize = 15.sp,
                    color = WebColors.Muted,
                )
                if (error != null) {
                    Text(
                        "点击重试",
                        fontSize = 15.sp,
                        color = accent,
                        modifier = Modifier.clickable { scope.launch { reload() } },
                    )
                }
            }
            return@Column
        }

        if (randomCard) {
            val onToggleFav: (String, String, String) -> Unit = { type, value, extra ->
                scope.launch { FavoritesState.toggleWithToast(type, value, extra) }
            }
            val onCond: (FilterCond) -> Unit = { cond ->
                LibraryState.addCond(cond)
                onOpenLibrary()
            }
            // 双击随机卡片（大封面 / 作品信息区）收藏或取消收藏：震动反馈 + 左上角星标状态即时切换；
            // 不弹 toast，避免挡住底部「上一个 / × / 下一个」控件。
            val haptic = LocalHapticFeedback.current
            val onDoubleTapFavorite: () -> Unit = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { FavoritesState.toggleWork(rj) }
            }
            // 随机卡片：大封面固定在卡片顶部不动（正方形，宽 = 卡片宽）；
            // LazyColumn 铺满整卡并把首项留出封面高度，信息与文件在封面下面滚动，
            // 上滑时内容从封面底下穿过去、被不透明的封面挡住。
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // 封面高度随原图比例（宽 / (宽/高)），不留黑边；下方直接接作品信息
                val coverHeight = maxWidth / coverAspect.coerceIn(0.1f, 10f)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = coverHeight, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "header") {
                        // ② 作品信息：复用详情页信息块（双击空白处同样可收藏 / 取消收藏）
                        HeaderInfo(
                            work = work,
                            actorBg = actorBg,
                            genreBg = genreBg,
                            onCond = onCond,
                            onToggleFav = onToggleFav,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(rj) {
                                    detectTapGestures(onDoubleTap = { onDoubleTapFavorite() })
                                }
                                .padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "files_title") {
                        Box(Modifier.padding(horizontal = 16.dp)) { WebSectionTitle("文件（${files.size}）") }
                    }
                    item(key = "files") {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            FileListBlock(
                                files = files,
                                expanded = expanded,
                                playingId = playState.current?.file?.id,
                                filelistBg = filelistBg,
                                accent = accent,
                                onToggleDir = { dir ->
                                    expanded = if (expanded.contains(dir)) expanded - dir else expanded + dir
                                },
                                onOpenImage = { file ->
                                    // 只在「被点图片的同一目录」内左右切换（web openImage）
                                    val list = images.filter { it.dirOf() == file.dirOf() }
                                    viewerFiles = list
                                    viewerIndex = list.indexOfFirst { it.id == file.id }.coerceAtLeast(0)
                                },
                                onPlayFile = { file, iconCenter ->
                                    // 不再立刻跳播放器页：小图标先落到导航栏的播放器图标里消失，
                                    // 落地那一刻（PlayFlyLayer 的回调里）才真正开播。
                                    PlayFly.launch(iconCenter, kindIcon(file.kind)) {
                                        PlaybackController.play(rj, file, work, queue)
                                    }
                                },
                            )
                        }
                    }
                    // 随机卡片不显示「相关推荐」：只保留 封面 / 信息 / 文件
                }
                // ① 大封面：固定压在最上层，滚动内容从它下面穿过并被挡住；双击封面收藏 / 取消收藏
                WorkCover(
                    work = work,
                    coverUrl = coverUrl,
                    favored = fav,
                    onToggleWorkFav = { scope.launch { FavoritesState.toggleWorkWithToast(rj) } },
                    onCoverSize = onCoverSize,
                    modifier = Modifier
                        .pointerInput(rj) {
                            detectTapGestures(onDoubleTap = { onDoubleTapFavorite() })
                        }
                        .fillMaxWidth()
                        .height(coverHeight)
                        .background(Color(0xFF0D0F12)),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                // .content padding: 14px 20px 24px；.player-view gap: 16
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "header") {
                    HeaderCard(
                        work = work,
                        coverUrl = coverUrl,
                        coverAspect = coverAspect,
                        onCoverSize = onCoverSize,
                        favored = fav,
                        actorBg = actorBg,
                        genreBg = genreBg,
                        onToggleWorkFav = { scope.launch { FavoritesState.toggleWorkWithToast(rj) } },
                        onCond = { cond ->
                            LibraryState.addCond(cond)
                            onOpenLibrary()
                        },
                        onToggleFav = { type, value, extra ->
                            scope.launch { FavoritesState.toggleWithToast(type, value, extra) }
                        },
                    )
                }

                item(key = "files_title") { WebSectionTitle("文件（${files.size}）") }

                item(key = "files") {
                    FileListBlock(
                        files = files,
                        expanded = expanded,
                        playingId = playState.current?.file?.id,
                        filelistBg = filelistBg,
                        accent = accent,
                        onToggleDir = { dir ->
                            expanded = if (expanded.contains(dir)) expanded - dir else expanded + dir
                        },
                        onOpenImage = { file ->
                            // 只在「被点图片的同一目录」内左右切换（web openImage）
                            val list = images.filter { it.dirOf() == file.dirOf() }
                            viewerFiles = list
                            viewerIndex = list.indexOfFirst { it.id == file.id }.coerceAtLeast(0)
                        },
                        onPlayFile = { file, iconCenter ->
                            // 不再立刻跳播放器页：小图标先落到导航栏的播放器图标里消失，
                            // 落地那一刻（PlayFlyLayer 的回调里）才真正开播。
                            PlayFly.launch(iconCenter, kindIcon(file.kind)) {
                                PlaybackController.play(rj, file, work, queue)
                            }
                        },
                    )
                }

                if (AppContainer.settings.current.recommendationEnabled) {
                    item(key = "rec_title") { WebSectionTitle("相关推荐") }
                    item(key = "rec") {
                        RecBlock(
                            works = recommendations,
                            loading = recLoading,
                            cardWidth = AppContainer.settings.current.cardWidth.dp,
                            onOpen = onOpenWork,
                            onCond = { cond ->
                                LibraryState.addCond(cond)
                                onOpenLibrary()
                            },
                            cardBg = panelBg,
                            metaBg = WebColors.cardMeta(nav),
                            genreBg = genreBg,
                            actorBg = actorBg,
                        )
                    }
                }
            }
        }
    }

    val index = viewerIndex
    if (index != null && viewerFiles.isNotEmpty()) {
        ImageViewer(
            images = viewerFiles,
            index = index,
            rj = rj,
            onIndexChange = { viewerIndex = it },
            onClose = { viewerIndex = null },
        )
    }
}

// ---------------------------------------------------------------- 顶部信息区

@Composable
private fun HeaderCard(
    work: Work,
    coverUrl: String,
    coverAspect: Float,
    onCoverSize: (Int, Int) -> Unit,
    favored: Boolean,
    actorBg: Color,
    genreBg: Color,
    onToggleWorkFav: () -> Unit,
    onToggleFav: (String, String, String) -> Unit,
    onCond: (FilterCond) -> Unit,
) {
    // 不再套卡片容器（2026-11-25）：之前在圆角面板 + 1dp 描边 + 16dp 内距里，
    // 去掉描边后元素仍旧被那 16dp 框着。现在直接铺在弹出框底色上，
    // 内容宽度 = 页面内容宽度，元素真正拿到空间。
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // 封面在左（固定 160dp 宽、高度按原图比例自适应），
        // 发售日 / 销量 / 售价 / 播放次数 收到封面右侧，不再在信息区各占一行。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WorkCover(
                work = work,
                coverUrl = coverUrl,
                favored = favored,
                onToggleWorkFav = onToggleWorkFav,
                onCoverSize = onCoverSize,
                modifier = Modifier
                    .width(160.dp)
                    .aspectRatio(coverAspect.coerceIn(0.1f, 10f))
                    .clip(CoverShape)
                    .background(Color(0xFF0D0F12)),
            )
            StatsColumn(
                work = work,
                modifier = Modifier.weight(1f),
            )
        }
        HeaderInfo(
            work = work,
            actorBg = actorBg,
            genreBg = genreBg,
            onCond = onCond,
            onToggleFav = onToggleFav,
            includeStats = false,
        )
    }
}

/** 封面右侧的元信息列：发售日 / 销量 / 售价 / 播放次数；缺省项不占位。 */
@Composable
private fun StatsColumn(work: Work, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (work.releaseDate.isNotBlank()) MetaTextRow("发售日", work.releaseDate)
        work.salesCount?.let { MetaTextRow("销量", "%,d".format(it)) }
        work.price?.let { MetaTextRow("售价", formatPrice(it)) }
        if (work.playCount > 0) MetaTextRow("播放次数", "%,d".format(work.playCount))
    }
}

/** 售价口径与网页端一致：0 = 免费，其余「N 日元」。 */
private fun formatPrice(price: Int): String =
    if (price == 0) "免费" else "%,d 日元".format(price)

@Composable
private fun MetaTextRow(label: String, value: String) {
    MetaRow(label) {
        Text(value, fontSize = 15.sp, color = WebColors.Text)
    }
}

/**
 * 封面（含左上角收藏星）：尺寸由调用方按图片宽高比决定；
 * 随机推荐卡片用通栏大图，详情弹框用 160dp 宽的自适应图。
 */
@Composable
private fun WorkCover(
    work: Work,
    coverUrl: String,
    favored: Boolean,
    onToggleWorkFav: () -> Unit,
    modifier: Modifier = Modifier,
    onCoverSize: (Int, Int) -> Unit = { _, _ -> },
) {
    Box(modifier = modifier) {
        if (work.coverUrl.isNotBlank()) {
            // 容器已按原图比例定形，Fit 完整显示且无留白；回调尺寸用于驱动该比例
            RemoteImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onBitmapSize = onCoverSize,
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(work.rjCode, fontSize = 15.sp, color = WebColors.Muted)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(30.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleWorkFav),
            contentAlignment = Alignment.Center,
        ) {
            FavoriteStarIcon(
                favored = favored,
                tint = if (favored) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 作品信息块（标题 + 社团 / 系列 / 声优 / 类型；随机卡片另带发售日 / 销量 / 售价 / 播放次数）：
 * 详情弹框与随机卡片共用。
 */
@Composable
private fun HeaderInfo(
    work: Work,
    actorBg: Color,
    genreBg: Color,
    onCond: (FilterCond) -> Unit,
    onToggleFav: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    includeStats: Boolean = true,
) {
    // .info: gap 8；标题 margin-bottom 6 → 用 padding 补 6
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = work.title.ifBlank { work.rjCode },
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            color = WebColors.Text,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        if (work.circle.isNotBlank()) {
            MetaRow("社团") {
                Text(
                    work.circle,
                    fontSize = 15.sp,
                    color = WebColors.Text,
                    modifier = Modifier.clickable { onCond(FilterCond("circle", work.circle)) },
                )
                // 社团后的方形 +/- 标签：22×22 主题色
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(TagShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable { onToggleFav("circle", work.circle, "") },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (FavoritesState.circles.contains(work.circle)) "−" else "+",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }

        // 详情页已挪到封面右侧（includeStats = false）；随机推荐卡片没有左右分栏，仍排在信息区
        if (includeStats && work.releaseDate.isNotBlank()) {
            MetaTextRow("发售日", work.releaseDate)
        }

        if (work.series.isNotBlank()) {
            MetaRow("系列") {
                Text(
                    work.series,
                    fontSize = 15.sp,
                    color = WebColors.Text,
                    modifier = Modifier.clickable { onCond(FilterCond("series", work.series)) },
                )
            }
        }

        if (includeStats) {
            work.salesCount?.let { MetaTextRow("销量", "%,d".format(it)) }
            work.price?.let { MetaTextRow("售价", formatPrice(it)) }
            if (work.playCount > 0) MetaTextRow("播放次数", "%,d".format(work.playCount))
        }

        if (work.actors.isNotEmpty()) {
            MetaRow("声优") {
                work.actors.forEach { actor ->
                    FavableTag(
                        text = actor,
                        category = "",
                        background = actorBg,
                        favored = FavoritesState.actors.contains(actor),
                        onOpen = { onCond(FilterCond("actor", actor)) },
                        onToggle = { onToggleFav("actor", actor, "") },
                    )
                }
            }
        }

        if (work.tags.isNotEmpty()) {
            // 类型标签允许重排：按实测宽度求最少行数，行内长标签在前、短标签填缝
            PackedMetaRow("类型") {
                work.tags.forEach { tag ->
                    FavableTag(
                        text = tag.name,
                        category = tag.category,
                        background = genreBg,
                        favored = FavoritesState.tags.contains(tag.name),
                        onOpen = { onCond(FilterCond("tag", tag.name)) },
                        onToggle = { onToggleFav("tag", tag.name, tag.category) },
                    )
                }
            }
        }
    }
}

/** .meta-row：15px / gap 8 / 可换行。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaRow(label: String, content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, fontSize = 15.sp, color = WebColors.Muted)
        content()
    }
}

/**
 * 可重排的标签行：一次测量后按 [ChipPacking.packOrdered] 摆放。
 * 首行行首是标签文字，第一行可用宽度扣除标签；换行后的行从行首开始。
 */
@Composable
private fun PackedMetaRow(label: String, content: @Composable () -> Unit) {
    Layout(
        content = {
            Text(label, fontSize = 15.sp, color = WebColors.Muted)
            content()
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val gapPx = 8.dp.roundToPx()
        val rowGapPx = 6.dp.roundToPx()
        val labelPlaceable = measurables.first().measure(Constraints())
        val chips = measurables.drop(1).map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val rows = if (chips.isEmpty()) emptyList() else ChipPacking.packOrdered(
            widths = chips.map { it.width },
            maxWidth = maxWidth,
            gap = gapPx,
            firstRowExtra = labelPlaceable.width + gapPx,
        )
        if (rows.isEmpty()) {
            return@Layout layout(labelPlaceable.width, labelPlaceable.height) {
                labelPlaceable.placeRelative(0, 0)
            }
        }
        val rowHeights = rows.mapIndexed { r, row ->
            maxOf(
                if (r == 0) labelPlaceable.height else 0,
                row.maxOfOrNull { chips[it].height } ?: 0,
            )
        }
        val totalHeight = rowHeights.sum() + rowGapPx * (rows.size - 1).coerceAtLeast(0)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else
            rows.maxOf { row ->
                row.sumOf { chips[it].width } + gapPx * (row.size - 1).coerceAtLeast(0)
            } + labelPlaceable.width + gapPx
        layout(width, totalHeight) {
            var y = 0
            rows.forEachIndexed { r, row ->
                val rowHeight = rowHeights[r]
                var x = 0
                if (r == 0) {
                    labelPlaceable.placeRelative(0, y + (rowHeight - labelPlaceable.height) / 2)
                    x = labelPlaceable.width + gapPx
                }
                row.forEach { idx ->
                    val chip = chips[idx]
                    chip.placeRelative(x, y + (rowHeight - chip.height) / 2)
                    x += chip.width + gapPx
                }
                y += rowHeight + rowGapPx
            }
        }
    }
}

// ---------------------------------------------------------------- 文件列表

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileListBlock(
    files: List<MediaFile>,
    expanded: Set<String>,
    playingId: Long?,
    filelistBg: Color,
    accent: Color,
    onToggleDir: (String) -> Unit,
    onOpenImage: (MediaFile) -> Unit,
    /** 点可播放文件：带上左侧类型图标的窗口中心，供「飞进播放器图标」动画取起点。 */
    onPlayFile: (MediaFile, Offset) -> Unit,
) {
    // web isVisible：只有当所有祖先目录都展开时这一行才可见
    val visible = files.filter { file ->
        val ancestors = file.relPath.split('/').dropLast(1)
        ancestors.indices.all { i -> expanded.contains(ancestors.take(i + 1).joinToString("/")) }
    }

    // 当前正在显示「全名气泡」的行（同一时刻只允许一个）。长按换行会顶掉上一个。
    var tipPath by remember { mutableStateOf<String?>(null) }
    // 3 秒后自动收起：长按松手后仍能读完，但不会一直挡着列表
    LaunchedEffect(tipPath) {
        val shown = tipPath ?: return@LaunchedEffect
        delay(3000)
        if (tipPath == shown) tipPath = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FileListShape)
            .background(filelistBg)
            .border(1.dp, WebColors.Border, FileListShape),
    ) {
        if (visible.isEmpty()) {
            Text(
                "没有可显示的文件",
                fontSize = 15.sp,
                color = WebColors.Muted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        visible.forEachIndexed { index, file ->
            FileRow(
                file = file,
                playing = playingId != null && playingId == file.id,
                expanded = expanded.contains(file.relPath),
                accent = accent,
                showDivider = index != visible.lastIndex,
                showTip = tipPath == file.relPath,
                onLongPress = { tipPath = file.relPath },
                onDismissTip = { if (tipPath == file.relPath) tipPath = null },
                onOpen = { iconCenter ->
                    // 打开 / 展开目录时顺手收起气泡，避免它悬在刚变动的列表上
                    tipPath = null
                    when {
                        file.isDir -> onToggleDir(file.relPath)
                        file.kind == "image" -> onOpenImage(file)
                        file.playable -> onPlayFile(file, iconCenter)
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    file: MediaFile,
    playing: Boolean,
    expanded: Boolean,
    accent: Color,
    showDivider: Boolean,
    showTip: Boolean,
    onLongPress: () -> Unit,
    onDismissTip: () -> Unit,
    /** 点击时把左侧类型图标中心的窗口坐标带出去（飞行动画的起点）。 */
    onOpen: (Offset) -> Unit,
) {
    // .file-item: gap 12 / padding 10 14 10 12+20*depth / 15px / 底边 1px
    // 图片行不再响应「图片专用」的长按菜单（2026-11-25 移除）；
    // 2026-11-30 起长按统一只做一件事：在行上方浮出完整文件名（关闭跑马灯后的替代方案）。
    // 图标中心由布局写、点击读，用**普通持有者**而不是 State：列表每滚一帧都会重排，
    // 写成 State 会把整屏行反向重组一遍。
    val anchor = remember { IconAnchor() }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { onOpen(anchor.center) }, onLongClick = onLongPress)
                .background(if (playing) accent.copy(alpha = 0.2f) else Color.Transparent)
                .padding(
                    start = (12 + file.depth() * 20).dp,
                    end = 14.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .onGloballyPositioned { anchor.center = it.boundsInWindow().center },
                contentAlignment = Alignment.Center,
            ) {
                if (file.isDir) {
                    ChevronRightIcon(
                        tint = WebColors.Muted,
                        modifier = Modifier.size(16.dp).rotate(if (expanded) 90f else 0f),
                    )
                } else {
                    FileKindIcon(
                        kind = kindIcon(file.kind),
                        tint = WebColors.Muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (file.isDir) {
                    FolderIcon(
                        tint = WebColors.Muted,
                        modifier = Modifier.size(16.dp).padding(end = 0.dp),
                    )
                    Box(Modifier.width(6.dp))
                }
                // 2026-11-30：关闭跑马灯（用户觉得滚动分心）。这里恢复单行省略号，
                // 全名靠长按本行在上方浮出的气泡查看。
                Text(
                    file.filename,
                    fontSize = 15.sp,
                    fontWeight = if (file.isDir) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (playing) accent else WebColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!file.isDir) {
                Text(formatSize(file.size), fontSize = 13.sp, color = WebColors.Muted)
                // 行尾原来显示「播放 / 查看」：音频列表里每行都一样，没有信息量；
                // 换成扩展名（WAV / MP3 / PNG），一眼能看出格式
                val ext = file.extLabel
                if (ext.isNotEmpty()) {
                    Text(ext, fontSize = 13.sp, color = WebColors.Muted)
                }
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(WebColors.Border),
            )
        }
        // 长按出的全名气泡：锚点是本行，浮在行的正上方；3 秒自动收起。
        // 这里**不能**用 focusable = true：那会新开一个抢焦点的窗口，把整个弹框的触摸都拦下来，
        // 气泡挂着的 3 秒里列表上下都滑不动（0.2.17 的实测问题）。非 focusable 只拦气泡自己那一小块。
        if (showTip) {
            Popup(
                popupPositionProvider = AboveAnchorProvider,
                onDismissRequest = onDismissTip,
                properties = PopupProperties(focusable = false),
            ) {
                Text(
                    file.filename,
                    fontSize = 13.sp,
                    color = WebColors.Text,
                    modifier = Modifier
                        .clickable(onClick = onDismissTip)
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.panel(null, 1f))
                        .border(1.dp, WebColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 相关推荐

@Composable
private fun RecBlock(
    works: List<Work>,
    loading: Boolean,
    cardWidth: androidx.compose.ui.unit.Dp,
    onOpen: (String) -> Unit,
    onCond: (FilterCond) -> Unit,
    cardBg: Color,
    metaBg: Color,
    genreBg: Color,
    actorBg: Color,
) {
    when {
        loading -> RecEmpty("加载中…")
        works.isEmpty() -> RecEmpty("暂无相关推荐，可在「设置」中开启或立即计算推荐。")
        else -> Row(
            // .rec: flex / gap 12 / overflow-x auto
            // claimHorizontalGesture：本行左右滑动时不把 RootScreen 的侧栏手势扯出来
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .claimHorizontalGesture(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 固定卡宽，高度各自自然（不强行等高，避免多留空白）
            works.forEach { work ->
                WorkCard(
                    work = work,
                    imageMode = LibraryState.imageMode,
                    cardBg = cardBg,
                    metaBg = metaBg,
                    genreBg = genreBg,
                    actorBg = actorBg,
                    onOpen = { onOpen(work.rjCode) },
                    modifier = Modifier.width(cardWidth),
                    onCond = onCond,
                )
            }
        }
    }
}

/** .rec-empty: padding 20px 0 / center / muted / 14px。 */
@Composable
private fun RecEmpty(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, color = WebColors.Muted)
    }
}

// ---------------------------------------------------------------- 图片查看器

@Composable
private fun ImageViewer(
    images: List<MediaFile>,
    index: Int,
    rj: String,
    onIndexChange: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val safeIndex = index.coerceIn(0, images.lastIndex)
    val file = images[safeIndex]

    var menuOpen by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }

    /** 把某张图按全屏档（1440）预先解码进内存缓存，翻页时首帧即出图，不黑闪。 */
    fun warmUp(i: Int) {
        scope.launch {
            ImageCache.load(context, AppContainer.api.mediaUrl(rj, images[i].id), VIEWER_TARGET_PX)
        }
    }

    // Dialog 是独立窗口，根布局的 AppToast 会被它盖住，所以提示条自己画、1.8s 自动消失
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(1800)
            hint = null
        }
    }

    fun downloadNow() {
        if (downloading) return
        downloading = true
        scope.launch {
            val result = ImageSave.downloadToGallery(
                context = context,
                url = AppContainer.api.mediaUrl(rj, file.id),
                filename = file.filename,
            )
            downloading = false
            hint = result.fold(
                onSuccess = { "已保存到相册 Pictures/Yuzuki" },
                onFailure = { "保存失败：${it.message ?: "未知错误"}" },
            )
        }
    }

    // Android 8/9 写公共 Pictures 目录需要存储权限；10+ 走 MediaStore 免权限
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) downloadNow() else hint = "没有存储权限，无法保存"
    }

    fun requestDownload() {
        menuOpen = false
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !granted) {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            downloadNow()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color(0xFF000000))) {
            val density = LocalDensity.current
            val pagePx = with(density) { maxWidth.toPx() }
            val viewportW = pagePx
            val viewportH = with(density) { maxHeight.toPx() }
            // 跟手位移：拖动时整屏实时平移，相邻图从屏幕边缘补位；松手再吸附 / 回弹
            val offsetX = remember(safeIndex) { Animatable(0f) }
            // 正在靠近的相邻图（首尾循环取），位移回到 0 时清空
            var incoming by remember(safeIndex) { mutableStateOf<Int?>(null) }
            // 缩放：scale 以视口中心为 pivot，pan 是以屏幕像素计的平移（推导见 ViewerZoom 注释）
            var zoomScale by remember(safeIndex) { mutableFloatStateOf(ViewerZoom.MIN_SCALE) }
            var panX by remember(safeIndex) { mutableFloatStateOf(0f) }
            var panY by remember(safeIndex) { mutableFloatStateOf(0f) }
            // 原图像素尺寸：解码完成后才知道，用于算放大后的可平移边界（Fit 后尺寸才是边界依据）
            var imageSize by remember(safeIndex) { mutableStateOf<Pair<Int, Int>?>(null) }
            // 双指捏合进行中：单指翻页必须让位（draggable 仍挂在链上，靠它读这个标记）
            val pinching = remember(safeIndex) { mutableStateOf(false) }
            var zoomJob by remember(safeIndex) { mutableStateOf<Job?>(null) }

            val fitted = imageSize?.let { (w, h) ->
                ViewerZoom.fittedSize(viewportW, viewportH, w.toFloat(), h.toFloat())
            } ?: (viewportW to viewportH)
            val limits: (Float) -> Pair<Float, Float> = { s ->
                ViewerZoom.panLimit(viewportW, fitted.first, s) to
                    ViewerZoom.panLimit(viewportH, fitted.second, s)
            }
            // 解码完成后 fitted 会变，但手势协程不重启（key 没变）——经 State 让它每次取最新边界
            val limitsNow = rememberUpdatedState(limits)

            /** 双击 / 松手复位用：倍率与平移一起补间，避免画面跳一下。 */
            fun animateZoomTo(targetScale: Float, targetPanX: Float, targetPanY: Float) {
                val fromScale = zoomScale
                val fromPanX = panX
                val fromPanY = panY
                zoomJob?.cancel()
                zoomJob = scope.launch {
                    animate(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { t, _ ->
                        zoomScale = fromScale + (targetScale - fromScale) * t
                        panX = fromPanX + (targetPanX - fromPanX) * t
                        panY = fromPanY + (targetPanY - fromPanY) * t
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 双击：自适应 ↔ 放大（以点击点为中心放大，再双击回到自适应）
                    .pointerInput(safeIndex, images.size, viewportW, viewportH) {
                        detectTapGestures(
                            onDoubleTap = { pos ->
                                val target = ViewerZoom.doubleTapTarget(zoomScale)
                                if (target <= ViewerZoom.MIN_SCALE) {
                                    animateZoomTo(ViewerZoom.MIN_SCALE, 0f, 0f)
                                } else {
                                    val (nx, ny) = ViewerZoom.panKeeping(
                                        cx = pos.x - viewportW / 2f,
                                        cy = pos.y - viewportH / 2f,
                                        panX = panX,
                                        panY = panY,
                                        from = zoomScale,
                                        to = target,
                                    )
                                    val (limitX, limitY) = limitsNow.value(target)
                                    animateZoomTo(
                                        target,
                                        ViewerZoom.clampPan(nx, limitX),
                                        ViewerZoom.clampPan(ny, limitY),
                                    )
                                }
                            },
                            onLongPress = { menuOpen = true },
                        )
                    }
                    // 捏合缩放 + 放大后单指平移（Initial pass 接管，未放大时完全不消费 → 翻页照旧）
                    .pointerInput(safeIndex, images.size) {
                        viewerZoomGesture(
                            scale = { zoomScale },
                            pan = { panX to panY },
                            limits = { s -> limitsNow.value(s) },
                            pinching = pinching,
                            onIntercept = { zoomJob?.cancel() },
                            onPinchStart = {
                                // 双指介入时把正在进行的翻页位移立刻收回，避免松手误翻页
                                scope.launch { offsetX.snapTo(0f) }
                                incoming = null
                            },
                            onUpdate = { s, x, y ->
                                zoomScale = s
                                panX = x
                                panY = y
                            },
                            onSettle = { s, x, y ->
                                val (limitX, limitY) = limitsNow.value(s)
                                val cx = ViewerZoom.clampPan(x, limitX)
                                val cy = ViewerZoom.clampPan(y, limitY)
                                if (!ViewerZoom.isZoomed(s)) {
                                    animateZoomTo(ViewerZoom.MIN_SCALE, 0f, 0f)
                                } else if (cx != x || cy != y) {
                                    // 越界了：补间回边界，别硬跳一帧
                                    animateZoomTo(s, cx, cy)
                                }
                            },
                        )
                    }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            // 放大状态下的单指拖动是平移（由 viewerZoomGesture 消费），这里不能再翻页
                            if (pinching.value || ViewerZoom.isZoomed(zoomScale)) {
                                return@rememberDraggableState
                            }
                            scope.launch {
                                offsetX.snapTo(offsetX.value + delta)
                                val moved = offsetX.value
                                val dir = when {
                                    moved < -1f -> ViewerSwipe.NEXT
                                    moved > 1f -> ViewerSwipe.PREV
                                    else -> ViewerSwipe.NONE
                                }
                                val target = ViewerSwipe.neighbor(safeIndex, dir, images.size)
                                if (target != incoming) {
                                    incoming = target
                                    // 邻居提前进内存缓存，翻过去首帧即出图
                                    if (target != null) warmUp(target)
                                }
                            }
                        },
                        onDragStopped = { velocity ->
                            val decided = if (pinching.value ||
                                ViewerZoom.isZoomed(zoomScale)
                            ) {
                                // 双指接管或画面已放大：位移不参与翻页判定（放大状态下滑动是平移）
                                ViewerSwipe.NONE
                            } else {
                                ViewerSwipe.decide(offsetX.value, velocity, pagePx)
                            }
                            if (decided == ViewerSwipe.NONE) {
                                // 没滑够：弹簧回原位，图片不换
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            } else {
                                // 滑够：把整屏推出去（邻居正好补到正中），再提交下标
                                offsetX.animateTo(
                                    targetValue = if (decided == ViewerSwipe.NEXT) -pagePx else pagePx,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                )
                                incoming = null
                                ViewerSwipe.neighbor(safeIndex, decided, images.size)
                                    ?.let { onIndexChange(it) }
                            }
                        },
                    ),
            ) {
                RemoteImage(
                    url = AppContainer.api.mediaUrl(rj, file.id),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 翻页位移与缩放平移叠加；未放大时 pan 恒为 0，互不干扰
                            translationX = offsetX.value + panX
                            translationY = panY
                            scaleX = zoomScale
                            scaleY = zoomScale
                        },
                    contentScale = ContentScale.Fit,
                    // 全屏看图：长边按 1440 解码（卡片用 720），比原图清晰又不会 OOM
                    targetPx = VIEWER_TARGET_PX,
                    // Fit 后的实际尺寸决定放大后能拖多远（否则能拖出大片黑边）
                    onBitmapSize = { w, h -> imageSize = w to h },
                )
                incoming?.let { i ->
                    RemoteImage(
                        url = AppContainer.api.mediaUrl(rj, images[i].id),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // 贴住当前图：左滑（负位移）时邻居停在右侧一屏处
                                translationX = offsetX.value +
                                    if (offsetX.value < 0f) pagePx else -pagePx
                            },
                        contentScale = ContentScale.Fit,
                        targetPx = VIEWER_TARGET_PX,
                    )
                }
            }
            // 顶栏：左 ✕ 关闭 / 中 文件大小 / 右 当前第几张·同目录总数 + ⋮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                ViewerIconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    ClearIcon(Color.White, Modifier.size(20.dp))
                }
                // 参考图里的「原画表示」不放，中间只留当前图片文件大小
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(ViewerPillBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(formatSize(file.size), fontSize = 12.sp, color = ViewerText)
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        "${safeIndex + 1}/${images.size}",
                        fontSize = 13.sp,
                        color = ViewerText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ViewerPillBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                    Box {
                        ViewerIconButton(onClick = { menuOpen = true }) {
                            MoreVerticalIcon(Color.White, Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (downloading) "下载中…" else "下载图片") },
                                enabled = !downloading,
                                onClick = { requestDownload() },
                            )
                        }
                    }
                }
            }
            hint?.let { text ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                        .clip(CircleShape)
                        .background(Color(0xE61B1B23))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(text, fontSize = 13.sp, color = ViewerText)
                }
            }
        }
    }
}

/** 查看器内的深色半透明胶囊底：亮图上也能保证图标与文字可读（项目禁用模糊 / 叠层遮罩）。 */
private val ViewerPillBg = Color(0x66000000)

/** 查看器文字色：与 App 其它深色面板一致的高对比白。 */
private val ViewerText = Color(0xFFF2F2F5)

@Composable
private fun ViewerIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(ViewerPillBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * 图片查看器的缩放 / 平移手势（在 Initial pass 上「旁路观察 → 需要时接管」）。
 *
 * 分工，保证三种手势互不抢事件：
 * - 未放大 + 单指：完全不接管、不消费，翻页仍由外层 `draggable` 处理，双击仍由 `detectTapGestures` 处理；
 * - 已放大 + 单指：平移。先按 touchSlop 攒位移，过了门槛才消费 —— 这样「放大状态下双击还原」
 *   不会被这一层提前吃掉（tap 检测遇到 consumed 会取消）；
 * - 双指（任何状态）：以两指质心为不动点捏合缩放，质心移动即双指平移（`ViewerZoom.panKeeping`）。
 *
 * 消费写在 Initial pass：`draggable` 在 Main pass 看到 consumed 就不会再翻页；
 * 已放大的单指拖动因此不会顺带翻页，而未放大时这一层不存在任何消费动作。
 *
 * @param onIntercept  双指接管的第一帧（取消正在跑的双击动画）
 * @param onPinchStart 双指接管的第一帧（把正在翻页的位移收回，松手不误翻页）
 * @param onSettle     手势结束：调用方按倍率决定要不要复弹到边界或还原成自适应
 */
private suspend fun PointerInputScope.viewerZoomGesture(
    scale: () -> Float,
    pan: () -> Pair<Float, Float>,
    limits: (Float) -> Pair<Float, Float>,
    pinching: MutableState<Boolean>,
    onIntercept: () -> Unit,
    onPinchStart: () -> Unit,
    onUpdate: (scale: Float, panX: Float, panY: Float) -> Unit,
    onSettle: (scale: Float, panX: Float, panY: Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var claimed = ViewerZoom.isZoomed(scale())
        var pastSlop = false
        var multi = false
        var intercepted = false
        var lastCentroid = down.position
        var lastScale = scale()
        var lastPan = pan()
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                val centroid = event.calculateCentroid(useCurrent = true)
                if (centroid.x.isNaN() || centroid.y.isNaN()) break
                if (pressed >= 2 && !claimed) {
                    // 双指加入：从这一帧开始接管，之前由翻页手势累计的位移直接丢弃
                    claimed = true
                    onIntercept()
                    lastCentroid = centroid
                    lastScale = scale()
                    lastPan = pan()
                }
                if (pressed >= 2 && !multi) {
                    multi = true
                    pinching.value = true
                    onPinchStart()
                }
                if (!claimed) continue
                val zoomChange = event.calculateZoom()
                if (!pastSlop) {
                    val moved = (centroid - lastCentroid).getDistance()
                    if (multi) {
                        pastSlop = true
                    } else if (moved > viewConfiguration.touchSlop) {
                        // 单指：阈值这段当死区吃掉，否则画面会在起手第一帧跳一下
                        pastSlop = true
                        lastCentroid = centroid
                        continue
                    } else {
                        continue
                    }
                }
                if (!intercepted) {
                    // 真正开始动画面了：先掐掉双击的补间动画，否则动画会跟手指抢这几帧
                    intercepted = true
                    onIntercept()
                }
                val newScale = ViewerZoom.clampScale(lastScale * zoomChange)
                // 单指拖动时 k = 1，位移跟手；双指则是「缩放 + 质心漂移」一次算完
                val (keepX, keepY) = ViewerZoom.panFollowing(
                    prevCx = lastCentroid.x,
                    prevCy = lastCentroid.y,
                    curCx = centroid.x,
                    curCy = centroid.y,
                    panX = lastPan.first,
                    panY = lastPan.second,
                    from = lastScale,
                    to = newScale,
                )
                val (limitX, limitY) = limits(newScale)
                val nextX = ViewerZoom.clampPan(keepX, limitX)
                val nextY = ViewerZoom.clampPan(keepY, limitY)
                onUpdate(newScale, nextX, nextY)
                lastScale = newScale
                lastPan = nextX to nextY
                lastCentroid = centroid
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } finally {
            pinching.value = false
            if (claimed) {
                val s = scale()
                val p = pan()
                onSettle(s, p.first, p.second)
            }
        }
    }
}
