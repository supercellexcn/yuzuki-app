package com.yuzuki.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 方案 §5.4 圆角规范：所有框体一律圆角，禁止直角与 <8dp 锐角。
 * 全原生实现下由 GlassSurface 统一出口复用这些令牌，禁止散落硬编码。
 */
object YuzukiRadius {
    val Card = 20.dp
    val Container = 16.dp
    val Item = 12.dp

    /**
     * 标签圆角基准 = 播放器标签的 4dp（2026-11-30 统一）。
     *
     * 声优胶囊 / 封面类型标签 / 详情与收藏页标签 / 作品卡片全部用这一枚，
     * 不再各写各的（此前分别是 50% 胶囊、8dp、10dp，同一屏里出现三种角度）。
     * 新增标签类框体一律引用 [ShapeTag]。
     */
    val Tag = 4.dp
}

val ShapeCard = RoundedCornerShape(YuzukiRadius.Card)
val ShapeContainer = RoundedCornerShape(YuzukiRadius.Container)
val ShapeItem = RoundedCornerShape(YuzukiRadius.Item)
val ShapeTag = RoundedCornerShape(YuzukiRadius.Tag)

// 全胶囊：用百分比而非 999dp，避免小控件上圆角溢出
val ShapePill = RoundedCornerShape(percent = 50)

val YuzukiShapes = Shapes(
    extraSmall = ShapeItem,
    small = ShapeItem,
    medium = ShapeContainer,
    large = ShapeCard,
    extraLarge = ShapeCard,
)
