package com.eliot.nowplayingwidget

import com.eliot.nowplayingwidget.media.COLOR_NEAR_BLACK
import com.eliot.nowplayingwidget.media.COLOR_WHITE
import com.eliot.nowplayingwidget.media.TextToneMode
import com.eliot.nowplayingwidget.media.buildExpressivePalette
import com.eliot.nowplayingwidget.media.buildMaterialYouPalette
import com.eliot.nowplayingwidget.media.extractDominantAccent
import com.eliot.nowplayingwidget.media.isWallpaperBrightnessLight
import com.eliot.nowplayingwidget.media.isWallpaperColorsLight
import com.eliot.nowplayingwidget.media.shouldUseDarkText
import com.eliot.nowplayingwidget.media.tintArtistColor
import com.eliot.nowplayingwidget.media.tintTitleColor
import com.eliot.nowplayingwidget.media.withAlpha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackColorTest {

    @Test
    fun emptyOrMonochromePixelsReturnWhite() {
        assertEquals(COLOR_WHITE, extractDominantAccent(intArrayOf()))

        val darkAndGrey = intArrayOf(
            0xFF101010.toInt(),
            0xFF404040.toInt(),
            0xFF909090.toInt(),
            0xFFE5E5E5.toInt()
        )
        assertEquals(COLOR_WHITE, extractDominantAccent(darkAndGrey))
    }

    @Test
    fun dominantSaturatedColorExtractsBrightHue() {
        val pixels = IntArray(16) { index ->
            if(index < 6) 0xFF121212.toInt() else 0xFFD02030.toInt()
        }
        val accent = extractDominantAccent(pixels)
        val r = (accent ushr 16) and 0xFF
        val g = (accent ushr 8) and 0xFF
        val b = accent and 0xFF

        assertEquals(0xFF, (accent ushr 24) and 0xFF)
        assertTrue(r > g && r > b)
        assertEquals(255, maxOf(r, g, b))
    }

    @Test
    fun textTintKeepsHighBrightnessAndSubtleHue() {
        val whiteTitle = tintTitleColor(COLOR_WHITE)
        assertEquals(COLOR_WHITE, whiteTitle)

        val blueAccent = 0xFF2080FF.toInt()
        val title = tintTitleColor(blueAccent)
        val artist = tintArtistColor(blueAccent)

        val titleR = (title ushr 16) and 0xFF
        val titleB = title and 0xFF
        val artistR = (artist ushr 16) and 0xFF
        val artistB = artist and 0xFF

        assertEquals(0xFF, (title ushr 24) and 0xFF)
        assertEquals(0xE6, (artist ushr 24) and 0xFF)
        assertTrue(titleB > titleR && titleR >= 170)
        assertTrue(artistB > artistR && artistR >= 150)
    }

    @Test
    fun darkTextTintStaysReadableWithSubtleHue() {
        assertEquals(COLOR_NEAR_BLACK, tintTitleColor(COLOR_WHITE, darkText = true))
        assertEquals(0xD9242424.toInt(), tintArtistColor(COLOR_WHITE, darkText = true))

        val blueAccent = 0xFF2080FF.toInt()
        val title = tintTitleColor(blueAccent, darkText = true)
        val artist = tintArtistColor(blueAccent, darkText = true)

        val titleR = (title ushr 16) and 0xFF
        val titleB = title and 0xFF
        val artistR = (artist ushr 16) and 0xFF
        val artistB = artist and 0xFF

        assertEquals(0xFF, (title ushr 24) and 0xFF)
        assertEquals(0xD9, (artist ushr 24) and 0xFF)
        assertTrue(titleB > titleR && titleB <= 90)
        assertTrue(artistB > artistR && artistB <= 95)
    }

    @Test
    fun textToneModeResolutionMatchesWallpaperAndOverride() {
        assertFalse(shouldUseDarkText(TextToneMode.AUTO, false))
        assertTrue(shouldUseDarkText(TextToneMode.AUTO, true))
        assertFalse(shouldUseDarkText(TextToneMode.LIGHT_TEXT, true))
        assertTrue(shouldUseDarkText(TextToneMode.DARK_TEXT, false))
    }

    @Test
    fun expressivePaletteContrastsPlayButtonWithWallpaperTone() {
        val redAccent = 0xFFFF3040.toInt()
        val darkWallpaperPalette = buildExpressivePalette(redAccent, darkText = false)
        val lightWallpaperPalette = buildExpressivePalette(redAccent, darkText = true)

        assertEquals(0xE6, (darkWallpaperPalette.primaryBg ushr 24) and 0xFF)
        assertEquals(0xFF141414.toInt(), darkWallpaperPalette.primaryIcon)
        assertEquals(0x8C, (darkWallpaperPalette.secondaryBg ushr 24) and 0xFF)
        assertEquals(0xD9, (darkWallpaperPalette.progressTrackBg ushr 24) and 0xFF)

        assertEquals(0xE6, (lightWallpaperPalette.primaryBg ushr 24) and 0xFF)
        assertEquals(COLOR_WHITE, lightWallpaperPalette.primaryIcon)
        assertEquals(0xA6, (lightWallpaperPalette.secondaryBg ushr 24) and 0xFF)
        assertEquals(0xD9, (lightWallpaperPalette.progressTrackBg ushr 24) and 0xFF)
    }

    @Test
    fun wallpaperLuminanceDetectsBrightNonWhiteWallpapers() {
        assertTrue(isWallpaperBrightnessLight(null, supportsDarkTextHint = true, threshold = 0.36f))
        assertFalse(isWallpaperBrightnessLight(null, supportsDarkTextHint = false, threshold = 0.36f))
        assertTrue(
            isWallpaperBrightnessLight(
                luminance = null,
                supportsDarkTextHint = false,
                threshold = 0.36f,
                systemIsLightMode = true
            )
        )
        assertFalse(
            isWallpaperBrightnessLight(
                luminance = 0.25f,
                supportsDarkTextHint = false,
                threshold = 0.36f,
                systemIsLightMode = true
            )
        )
        assertTrue(isWallpaperBrightnessLight(0.48f, supportsDarkTextHint = false, threshold = 0.36f))
        assertFalse(isWallpaperBrightnessLight(0.48f, supportsDarkTextHint = true, threshold = 0.60f))
        assertTrue(isWallpaperColorsLight(false, 0xFF9FBBE2.toInt(), null, null))
        assertFalse(isWallpaperColorsLight(false, 0xFF182230.toInt(), 0xFF101520.toInt(), null))
    }

    @Test
    fun materialYouPalettePreservesRgbAndAppliesSurfaceAlpha() {
        assertEquals(0x80112233.toInt(), withAlpha(0xFF112233.toInt(), 0x80))

        val darkModePalette = buildMaterialYouPalette(
            primaryBg = 0xFFAABBCC.toInt(),
            primaryIcon = 0xFF112233.toInt(),
            secondaryBg = 0xFF223344.toInt(),
            secondaryIcon = 0xFFDDEEFF.toInt(),
            darkText = false,
            progressTrackBg = 0xFF443355.toInt()
        )
        assertEquals(0xE6AABBCC.toInt(), darkModePalette.primaryBg)
        assertEquals(0xFF112233.toInt(), darkModePalette.primaryIcon)
        assertEquals(0xA6223344.toInt(), darkModePalette.secondaryBg)
        assertEquals(0xFFDDEEFF.toInt(), darkModePalette.secondaryIcon)
        assertEquals(0xD9443355.toInt(), darkModePalette.progressTrackBg)

        val lightModePalette = buildMaterialYouPalette(
            primaryBg = 0xFF335577.toInt(),
            primaryIcon = 0xFFFFFFFF.toInt(),
            secondaryBg = 0xFFDDEEFF.toInt(),
            secondaryIcon = 0xFF112233.toInt(),
            darkText = true,
            progressTrackBg = 0xFFEEDDFF.toInt()
        )
        assertEquals(0xE6335577.toInt(), lightModePalette.primaryBg)
        assertEquals(0xFFFFFFFF.toInt(), lightModePalette.primaryIcon)
        assertEquals(0xCCDDEEFF.toInt(), lightModePalette.secondaryBg)
        assertEquals(0xFF112233.toInt(), lightModePalette.secondaryIcon)
        assertEquals(0xD9EEDDFF.toInt(), lightModePalette.progressTrackBg)
    }
}
