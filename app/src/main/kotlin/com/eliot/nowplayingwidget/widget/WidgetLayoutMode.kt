package com.eliot.nowplayingwidget.widget

import kotlin.math.roundToInt

enum class WidgetLayoutMode {
    COLLAPSED,
    COMPACT_PLAYING,
    MEDIUM_PLAYING,
    FULL_PLAYING
}

enum class ArtShape {
    CIRCLE,
    SQUIRCLE,
    COOKIE,
    SQUARE
}

const val DEFAULT_TEXT_SIZE_SCALE = 1.0f
const val DEFAULT_ART_SIZE_SCALE = 1.0f
const val BASE_TITLE_SP = 17f
const val BASE_ARTIST_SP = 14f

fun resolveLayoutMode(isPlaying: Boolean, widthDp: Int): WidgetLayoutMode {
    if(!isPlaying) {
        return WidgetLayoutMode.COLLAPSED
    }
    if(widthDp in 1..149) {
        return WidgetLayoutMode.COMPACT_PLAYING
    }
    if(widthDp in 150..239) {
        return WidgetLayoutMode.MEDIUM_PLAYING
    }
    return WidgetLayoutMode.FULL_PLAYING
}

fun resolveArtSizeDp(heightDp: Int, scale: Float = DEFAULT_ART_SIZE_SCALE): Int {
    val base = if(heightDp <= 0) 48 else (heightDp - 12).coerceIn(40, 72)
    return (base * scale.coerceIn(0.70f, 1.50f)).roundToInt().coerceIn(32, 96)
}

fun resolveBadgeSizeDp(artSizeDp: Int): Int {
    return (artSizeDp * 0.36f).roundToInt().coerceIn(14, 26)
}

fun resolvePlayIconSizeDp(artSizeDp: Int): Int {
    return (artSizeDp * 0.46f).roundToInt().coerceIn(18, 34)
}

fun resolveCollapsedSlotCount(sessionCount: Int, widthDp: Int, artSizeDp: Int): Int {
    if(sessionCount <= 1) {
        return 1
    }
    val maxByWidth = if(widthDp <= 0) {
        4
    } else {
        ((widthDp - 8) / (artSizeDp + 10)).coerceIn(1, 4)
    }
    return sessionCount.coerceAtMost(maxByWidth)
}

fun resolveTitleTextSp(scale: Float): Float {
    return BASE_TITLE_SP * scale.coerceIn(0.75f, 1.60f)
}

fun resolveArtistTextSp(scale: Float): Float {
    return BASE_ARTIST_SP * scale.coerceIn(0.75f, 1.60f)
}
