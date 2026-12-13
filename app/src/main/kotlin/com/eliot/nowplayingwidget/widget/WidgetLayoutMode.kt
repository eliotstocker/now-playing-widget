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
const val DEFAULT_PROGRESS_HEIGHT_DP = 5
const val MIN_PROGRESS_HEIGHT_DP = 4
const val MAX_PROGRESS_HEIGHT_DP = 16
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

fun isTallLayout(heightDp: Int, rowSpan: Int = 0): Boolean {
    if(rowSpan > 0) {
        return rowSpan >= 2
    }
    return heightDp >= 135
}

fun resolveArtSizeDp(heightDp: Int, scale: Float = DEFAULT_ART_SIZE_SCALE): Int {
    val base = if(heightDp <= 0) 48 else (heightDp - 12).coerceIn(40, 72)
    return (base * scale.coerceIn(0.70f, 1.50f)).roundToInt().coerceIn(32, 96)
}

fun resolvePausedArtSizeDp(scale: Float = DEFAULT_ART_SIZE_SCALE): Int {
    return (52f * scale.coerceIn(0.70f, 1.50f)).roundToInt().coerceIn(36, 76)
}

fun resolveTallArtSizeDp(heightDp: Int, scale: Float = DEFAULT_ART_SIZE_SCALE): Int {
    val base = if(heightDp <= 0) 112 else (heightDp - 24).coerceIn(96, 152)
    val scaled = (base * scale.coerceIn(0.70f, 1.50f)).roundToInt().coerceIn(72, 168)
    if(heightDp > 0) {
        return scaled.coerceAtMost((heightDp - 14).coerceAtLeast(72))
    }
    return scaled
}

fun resolveBadgeSizeDp(artSizeDp: Int): Int {
    return (artSizeDp * 0.36f).roundToInt().coerceIn(14, 34)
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

fun resolveProgressHeightDp(heightDp: Int): Int {
    return heightDp.coerceIn(MIN_PROGRESS_HEIGHT_DP, MAX_PROGRESS_HEIGHT_DP)
}
