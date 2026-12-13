package com.eliot.nowplayingwidget.media

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import kotlin.math.abs
import kotlin.math.roundToInt

const val COLOR_WHITE = 0xFFFFFFFF.toInt()
const val COLOR_NEAR_BLACK = 0xFF161616.toInt()
private const val COLOR_DARK_ARTIST = 0xFF242424.toInt()

enum class ControlColorMode {
    ALBUM_ART,
    MATERIAL_YOU
}

data class ExpressivePalette(
    val primaryBg: Int,
    val primaryIcon: Int,
    val secondaryBg: Int,
    val secondaryIcon: Int,
    val progressTrackBg: Int
)

fun extractDominantAccent(pixels: IntArray): Int {
    if(pixels.isEmpty()) {
        return COLOR_WHITE
    }

    var sumR = 0f
    var sumG = 0f
    var sumB = 0f
    var weightSum = 0f

    for(pixel in pixels) {
        val alpha = (pixel ushr 24) and 0xFF
        if(alpha < 128) {
            continue
        }
        val r = ((pixel ushr 16) and 0xFF) / 255f
        val g = ((pixel ushr 8) and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val value = max
        val sat = if(max > 0f) delta / max else 0f

        //skip near-black or nearly grey pixels so accent tracks actual art color
        if(value < 0.14f || sat < 0.12f) {
            continue
        }
        val weight = sat * sat * value + 0.05f
        sumR += r * weight
        sumG += g * weight
        sumB += b * weight
        weightSum += weight
    }

    if(weightSum <= 0.2f) {
        return COLOR_WHITE
    }

    val avgR = (sumR / weightSum).coerceIn(0f, 1f)
    val avgG = (sumG / weightSum).coerceIn(0f, 1f)
    val avgB = (sumB / weightSum).coerceIn(0f, 1f)

    val (hue, sat, _) = rgbToHsv(avgR, avgG, avgB)
    val clampedSat = sat.coerceIn(0.45f, 0.90f)
    return hsvToArgb(0xFF, hue, clampedSat, 1.0f)
}

fun tintTitleColor(accentColor: Int, darkText: Boolean = false): Int {
    if(!darkText) {
        return blendRgb(COLOR_WHITE, accentColor, 0.30f, 0xFF)
    }
    if(accentColor == COLOR_WHITE) {
        return COLOR_NEAR_BLACK
    }
    return blendRgb(COLOR_NEAR_BLACK, darkenAccent(accentColor), 0.42f, 0xFF)
}

fun tintArtistColor(accentColor: Int, darkText: Boolean = false): Int {
    if(!darkText) {
        return blendRgb(COLOR_WHITE, accentColor, 0.38f, 0xE6)
    }
    if(accentColor == COLOR_WHITE) {
        return 0xD9242424.toInt()
    }
    return blendRgb(COLOR_DARK_ARTIST, darkenAccent(accentColor), 0.48f, 0xD9)
}

private fun darkenAccent(accentColor: Int): Int {
    return scaleAccentValue(accentColor, 0xFF, 0.45f, 0.85f, 0.38f)
}

fun buildExpressivePalette(accentColor: Int, darkText: Boolean): ExpressivePalette {
    if(!darkText) {
        val primaryBg = if(accentColor == COLOR_WHITE) {
            0xE6FFFFFF.toInt()
        } else {
            scaleAccentValue(accentColor, 0xE6, 0.45f, 0.78f, 0.96f)
        }
        val trackColor = if(accentColor == COLOR_WHITE) {
            0xD9555555.toInt()
        } else {
            scaleAccentValue(accentColor, 0xD9, 0.35f, 0.70f, 0.48f)
        }
        return ExpressivePalette(
            primaryBg = primaryBg,
            primaryIcon = 0xFF141414.toInt(),
            secondaryBg = blendRgb(0xFF1E1E1E.toInt(), accentColor, 0.25f, 0x8C),
            secondaryIcon = tintTitleColor(accentColor, darkText = false),
            progressTrackBg = trackColor
        )
    }

    val primaryBg = if(accentColor == COLOR_WHITE) {
        0xE61E1E1E.toInt()
    } else {
        scaleAccentValue(accentColor, 0xE6, 0.45f, 0.80f, 0.30f)
    }
    val trackColor = if(accentColor == COLOR_WHITE) {
        0xD9CCCCCC.toInt()
    } else {
        blendRgb(COLOR_WHITE, accentColor, 0.42f, 0xD9)
    }
    return ExpressivePalette(
        primaryBg = primaryBg,
        primaryIcon = COLOR_WHITE,
        secondaryBg = blendRgb(COLOR_WHITE, accentColor, 0.18f, 0xA6),
        secondaryIcon = tintTitleColor(accentColor, darkText = true),
        progressTrackBg = trackColor
    )
}

fun withAlpha(argb: Int, alpha: Int): Int {
    return ((alpha and 0xFF) shl 24) or (argb and 0x00FFFFFF)
}

fun buildMaterialYouPalette(
    primaryBg: Int,
    primaryIcon: Int,
    secondaryBg: Int,
    secondaryIcon: Int,
    darkText: Boolean,
    progressTrackBg: Int = secondaryBg
): ExpressivePalette {
    val secondaryAlpha = if(darkText) 0xCC else 0xA6
    val trackAlpha = 0xD9
    return ExpressivePalette(
        primaryBg = withAlpha(primaryBg, 0xE6),
        primaryIcon = primaryIcon,
        secondaryBg = withAlpha(secondaryBg, secondaryAlpha),
        secondaryIcon = secondaryIcon,
        progressTrackBg = withAlpha(progressTrackBg, trackAlpha)
    )
}

fun loadMaterialYouPalette(
    context: Context,
    fallbackAccent: Int,
    darkText: Boolean
): ExpressivePalette {
    if(Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return buildExpressivePalette(fallbackAccent, darkText)
    }
    if(!darkText) {
        return buildMaterialYouPalette(
            primaryBg = context.getColor(android.R.color.system_accent1_200),
            primaryIcon = context.getColor(android.R.color.system_accent1_800),
            secondaryBg = context.getColor(android.R.color.system_neutral1_800),
            secondaryIcon = context.getColor(android.R.color.system_accent1_100),
            darkText = false,
            progressTrackBg = context.getColor(android.R.color.system_accent3_500)
        )
    }
    return buildMaterialYouPalette(
        primaryBg = context.getColor(android.R.color.system_accent1_600),
        primaryIcon = context.getColor(android.R.color.system_neutral1_0),
        secondaryBg = context.getColor(android.R.color.system_accent2_100),
        secondaryIcon = context.getColor(android.R.color.system_accent1_800),
        darkText = true,
        progressTrackBg = context.getColor(android.R.color.system_accent3_300)
    )
}

private fun scaleAccentValue(
    accentColor: Int,
    alpha: Int,
    minSat: Float,
    maxSat: Float,
    value: Float
): Int {
    val r = ((accentColor ushr 16) and 0xFF) / 255f
    val g = ((accentColor ushr 8) and 0xFF) / 255f
    val b = (accentColor and 0xFF) / 255f
    val (hue, sat, _) = rgbToHsv(r, g, b)
    return hsvToArgb(alpha, hue, sat.coerceIn(minSat, maxSat), value)
}

fun samplePixels(bitmap: Bitmap): IntArray {
    val w = bitmap.width
    val h = bitmap.height
    if(w < 1 || h < 1 || bitmap.isRecycled) {
        return IntArray(0)
    }
    val grid = 8
    val out = IntArray(grid * grid)
    var index = 0
    for(i in 0 until grid) {
        val x = if(w == 1) 0 else ((w - 1) * i) / (grid - 1)
        for(j in 0 until grid) {
            val y = if(h == 1) 0 else ((h - 1) * j) / (grid - 1)
            out[index++] = bitmap.getPixel(x, y)
        }
    }
    return out
}

private fun blendRgb(baseColor: Int, tintColor: Int, ratio: Float, alpha: Int): Int {
    val inv = 1f - ratio
    val br = (baseColor ushr 16) and 0xFF
    val bg = (baseColor ushr 8) and 0xFF
    val bb = baseColor and 0xFF

    val tr = (tintColor ushr 16) and 0xFF
    val tg = (tintColor ushr 8) and 0xFF
    val tb = tintColor and 0xFF

    val r = (br * inv + tr * ratio).roundToInt().coerceIn(0, 255)
    val g = (bg * inv + tg * ratio).roundToInt().coerceIn(0, 255)
    val b = (bb * inv + tb * ratio).roundToInt().coerceIn(0, 255)
    return ((alpha and 0xFF) shl 24) or (r shl 16) or (g shl 8) or b
}

private fun rgbToHsv(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val sat = if(max > 0f) delta / max else 0f
    var hue = when {
        delta == 0f -> 0f
        max == r -> ((g - b) / delta) * 60f
        max == g -> ((b - r) / delta + 2f) * 60f
        else -> ((r - g) / delta + 4f) * 60f
    }
    if(hue < 0f) {
        hue += 360f
    }
    return Triple(hue, sat, max)
}

private fun hsvToArgb(alpha: Int, hue: Float, sat: Float, value: Float): Int {
    val c = value * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = value - c
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return ((alpha and 0xFF) shl 24) or (r shl 16) or (g shl 8) or b
}
