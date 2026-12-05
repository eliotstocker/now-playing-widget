package com.eliot.nowplayingwidget

import android.media.session.PlaybackState
import com.eliot.nowplayingwidget.media.isActivePlaybackState
import com.eliot.nowplayingwidget.media.isPlayableController
import com.eliot.nowplayingwidget.widget.WidgetLayoutMode
import com.eliot.nowplayingwidget.widget.resolveArtSizeDp
import com.eliot.nowplayingwidget.widget.resolveArtistTextSp
import com.eliot.nowplayingwidget.widget.resolveBadgeSizeDp
import com.eliot.nowplayingwidget.widget.resolveCollapsedSlotCount
import com.eliot.nowplayingwidget.widget.resolveLayoutMode
import com.eliot.nowplayingwidget.widget.resolvePlayIconSizeDp
import com.eliot.nowplayingwidget.widget.resolveTitleTextSp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutModeTest {

    @Test
    fun notPlayingAlwaysCollapsesAcrossWidths() {
        assertEquals(WidgetLayoutMode.COLLAPSED, resolveLayoutMode(false, 0))
        assertEquals(WidgetLayoutMode.COLLAPSED, resolveLayoutMode(false, 80))
        assertEquals(WidgetLayoutMode.COLLAPSED, resolveLayoutMode(false, 180))
        assertEquals(WidgetLayoutMode.COLLAPSED, resolveLayoutMode(false, 320))
    }

    @Test
    fun playingSelectsModeFromWidth() {
        assertEquals(WidgetLayoutMode.COMPACT_PLAYING, resolveLayoutMode(true, 40))
        assertEquals(WidgetLayoutMode.COMPACT_PLAYING, resolveLayoutMode(true, 149))
        assertEquals(WidgetLayoutMode.MEDIUM_PLAYING, resolveLayoutMode(true, 150))
        assertEquals(WidgetLayoutMode.MEDIUM_PLAYING, resolveLayoutMode(true, 239))
        assertEquals(WidgetLayoutMode.FULL_PLAYING, resolveLayoutMode(true, 240))
        assertEquals(WidgetLayoutMode.FULL_PLAYING, resolveLayoutMode(true, 0))
    }

    @Test
    fun artSizeDefaultsAndClamps() {
        assertEquals(48, resolveArtSizeDp(0))
        assertEquals(48, resolveArtSizeDp(-10))
        assertEquals(40, resolveArtSizeDp(40))
        assertEquals(58, resolveArtSizeDp(70))
        assertEquals(72, resolveArtSizeDp(120))
    }

    @Test
    fun activePlaybackStatesOnlyIncludePlayingAndBuffering() {
        assertTrue(isActivePlaybackState(PlaybackState.STATE_PLAYING))
        assertTrue(isActivePlaybackState(PlaybackState.STATE_BUFFERING))
        assertFalse(isActivePlaybackState(PlaybackState.STATE_PAUSED))
        assertFalse(isActivePlaybackState(PlaybackState.STATE_STOPPED))
        assertFalse(isActivePlaybackState(null))
    }

    @Test
    fun collapsedSlotCountRespectsSessionCountAndWidth() {
        assertEquals(1, resolveCollapsedSlotCount(0, 300, 48))
        assertEquals(1, resolveCollapsedSlotCount(1, 300, 48))
        assertEquals(1, resolveCollapsedSlotCount(3, 60, 48))
        assertEquals(2, resolveCollapsedSlotCount(3, 130, 48))
        assertEquals(3, resolveCollapsedSlotCount(3, 250, 48))
        assertEquals(4, resolveCollapsedSlotCount(6, 0, 48))
    }

    @Test
    fun playableControllerFilterDropsDismissedAndErrorSessions() {
        val pkg = "com.google.android.youtube"
        assertTrue(isPlayableController(PlaybackState.STATE_PLAYING, 0L, pkg, emptySet()))
        assertFalse(
            isPlayableController(
                PlaybackState.STATE_ERROR,
                0L,
                pkg,
                setOf(pkg)
            )
        )
        assertFalse(
            isPlayableController(
                PlaybackState.STATE_PAUSED,
                0L,
                pkg,
                setOf(pkg)
            )
        )
        assertTrue(
            isPlayableController(
                PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PLAY,
                pkg,
                setOf(pkg)
            )
        )
        assertTrue(
            isPlayableController(
                PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PLAY,
                pkg,
                null
            )
        )
        assertFalse(
            isPlayableController(
                PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PLAY,
                pkg,
                setOf("com.google.android.apps.youtube.music")
            )
        )
    }

    @Test
    fun textSizeHelpersScaleAndClamp() {
        assertEquals(17f, resolveTitleTextSp(1.0f), 0.01f)
        assertEquals(14f, resolveArtistTextSp(1.0f), 0.01f)
        assertEquals(17f * 0.75f, resolveTitleTextSp(0.2f), 0.01f)
        assertEquals(14f * 1.60f, resolveArtistTextSp(3.0f), 0.01f)
    }

    @Test
    fun artSizeAndBadgeScaleAndClamp() {
        assertEquals(48, resolveArtSizeDp(0, 1.0f))
        assertEquals(34, resolveArtSizeDp(0, 0.5f))
        assertEquals(72, resolveArtSizeDp(0, 2.0f))
        assertEquals(96, resolveArtSizeDp(120, 1.5f))

        assertEquals(14, resolveBadgeSizeDp(32))
        assertEquals(17, resolveBadgeSizeDp(48))
        assertEquals(26, resolveBadgeSizeDp(96))

        assertEquals(18, resolvePlayIconSizeDp(32))
        assertEquals(22, resolvePlayIconSizeDp(48))
        assertEquals(34, resolvePlayIconSizeDp(96))
    }
}
