package com.eliot.nowplayingwidget.media

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import kotlin.math.pow

const val DEFAULT_DARK_TEXT_THRESHOLD = 0.36f

enum class TextToneMode {
    AUTO,
    LIGHT_TEXT,
    DARK_TEXT
}

data class WallpaperSnapshot(
    val luminance: Float?,
    val supportsDarkTextHint: Boolean,
    val swatchColors: List<Int>
)

fun shouldUseDarkText(mode: TextToneMode, wallpaperSupportsDarkText: Boolean): Boolean {
    return when(mode) {
        TextToneMode.LIGHT_TEXT -> false
        TextToneMode.DARK_TEXT -> true
        TextToneMode.AUTO -> wallpaperSupportsDarkText
    }
}

fun relativeLuminance(argb: Int): Float {
    val r = linearizeChannel((argb ushr 16) and 0xFF)
    val g = linearizeChannel((argb ushr 8) and 0xFF)
    val b = linearizeChannel(argb and 0xFF)
    return (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
}

fun computeWeightedLuminance(
    primaryArgb: Int,
    secondaryArgb: Int?,
    tertiaryArgb: Int?
): Float {
    var weightedSum = relativeLuminance(primaryArgb) * 0.60f
    var totalWeight = 0.60f

    if(secondaryArgb != null) {
        weightedSum += relativeLuminance(secondaryArgb) * 0.25f
        totalWeight += 0.25f
    }
    if(tertiaryArgb != null) {
        weightedSum += relativeLuminance(tertiaryArgb) * 0.15f
        totalWeight += 0.15f
    }
    return weightedSum / totalWeight
}

fun isWallpaperBrightnessLight(
    luminance: Float?,
    supportsDarkTextHint: Boolean,
    threshold: Float = DEFAULT_DARK_TEXT_THRESHOLD,
    systemIsLightMode: Boolean = false
): Boolean {
    if(luminance != null) {
        return luminance >= threshold
    }
    if(supportsDarkTextHint) {
        return true
    }
    return systemIsLightMode
}

fun isWallpaperColorsLight(
    supportsDarkTextHint: Boolean,
    primaryArgb: Int,
    secondaryArgb: Int?,
    tertiaryArgb: Int?,
    threshold: Float = DEFAULT_DARK_TEXT_THRESHOLD
): Boolean {
    val luminance = computeWeightedLuminance(primaryArgb, secondaryArgb, tertiaryArgb)
    return isWallpaperBrightnessLight(luminance, supportsDarkTextHint, threshold)
}

fun isSystemLightMode(context: Context): Boolean {
    val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return nightMask != Configuration.UI_MODE_NIGHT_YES
}

fun inspectWallpaper(context: Context): WallpaperSnapshot {
    if(Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
        return WallpaperSnapshot(null, false, emptyList())
    }
    val colors = try {
        WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    } catch(_: Exception) {
        null
    } ?: return WallpaperSnapshot(null, false, emptyList())

    val hint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        && (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
    val primary = colors.primaryColor.toArgb()
    val secondary = colors.secondaryColor?.toArgb()
    val tertiary = colors.tertiaryColor?.toArgb()
    val swatches = listOfNotNull(primary, secondary, tertiary)
    val luminance = computeWeightedLuminance(primary, secondary, tertiary)
    return WallpaperSnapshot(luminance, hint, swatches)
}

fun isWallpaperLight(
    context: Context,
    threshold: Float = DEFAULT_DARK_TEXT_THRESHOLD
): Boolean {
    val snapshot = inspectWallpaper(context)
    return isWallpaperBrightnessLight(
        luminance = snapshot.luminance,
        supportsDarkTextHint = snapshot.supportsDarkTextHint,
        threshold = threshold,
        systemIsLightMode = isSystemLightMode(context)
    )
}

private fun linearizeChannel(channel: Int): Double {
    val srgb = channel.coerceIn(0, 255) / 255.0
    if(srgb <= 0.04045) {
        return srgb / 12.92
    }
    return ((srgb + 0.055) / 1.055).pow(2.4)
}
