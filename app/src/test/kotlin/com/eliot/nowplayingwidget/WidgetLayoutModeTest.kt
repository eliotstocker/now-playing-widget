package com.eliot.nowplayingwidget

import android.media.session.PlaybackState
import com.eliot.nowplayingwidget.media.MediaSessionHelper
import com.eliot.nowplayingwidget.media.TrackState
import com.eliot.nowplayingwidget.media.computeProgressPermille
import com.eliot.nowplayingwidget.media.isActivePlaybackState
import com.eliot.nowplayingwidget.media.isPlayableController
import com.eliot.nowplayingwidget.widget.WidgetLayoutMode
import com.eliot.nowplayingwidget.widget.isTallLayout
import com.eliot.nowplayingwidget.widget.resolveArtSizeDp
import com.eliot.nowplayingwidget.widget.resolveArtistTextSp
import com.eliot.nowplayingwidget.widget.resolveBadgeSizeDp
import com.eliot.nowplayingwidget.widget.resolveCollapsedSlotCount
import com.eliot.nowplayingwidget.widget.resolveLayoutMode
import com.eliot.nowplayingwidget.widget.resolvePausedArtSizeDp
import com.eliot.nowplayingwidget.widget.resolvePlayIconSizeDp
import com.eliot.nowplayingwidget.widget.resolveProgressHeightDp
import com.eliot.nowplayingwidget.widget.resolveTallArtSizeDp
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
        assertEquals(34, resolveBadgeSizeDp(96))

        assertEquals(18, resolvePlayIconSizeDp(32))
        assertEquals(22, resolvePlayIconSizeDp(48))
        assertEquals(34, resolvePlayIconSizeDp(96))
    }

    @Test
    fun tallLayoutAndPausedIconSizingBehaveCorrectly() {
        assertFalse(isTallLayout(100, rowSpan = 1))
        assertTrue(isTallLayout(100, rowSpan = 2))
        assertFalse(isTallLayout(120, rowSpan = 0))
        assertTrue(isTallLayout(180, rowSpan = 0))

        assertEquals(52, resolvePausedArtSizeDp(1.0f))
        assertEquals(36, resolvePausedArtSizeDp(0.5f))
        assertEquals(76, resolvePausedArtSizeDp(1.8f))

        assertEquals(112, resolveTallArtSizeDp(0, 1.0f))
        assertEquals(136, resolveTallArtSizeDp(160, 1.0f))
        assertEquals(146, resolveTallArtSizeDp(160, 1.5f))

        assertEquals(4, resolveProgressHeightDp(1))
        assertEquals(5, resolveProgressHeightDp(5))
        assertEquals(10, resolveProgressHeightDp(10))
        assertEquals(16, resolveProgressHeightDp(30))
    }

    @Test
    fun playbackProgressPermilleInterpolatesAndClamps() {
        val noDuration = TrackState(durationMs = 0L, positionMs = 5000L, isPlaying = true)
        assertEquals(-1, computeProgressPermille(noDuration, 1000L))

        val paused = TrackState(
            durationMs = 200_000L,
            positionMs = 50_000L,
            isPlaying = false,
            positionUpdatedAtMs = 1_000L
        )
        assertEquals(250, computeProgressPermille(paused, 21_000L))

        val playing = TrackState(
            durationMs = 100_000L,
            positionMs = 20_000L,
            playbackSpeed = 1.5f,
            isPlaying = true,
            positionUpdatedAtMs = 10_000L
        )
        assertEquals(500, computeProgressPermille(playing, 30_000L))
        assertEquals(1000, computeProgressPermille(playing, 200_000L))
    }

    @Test
    fun secondaryTextFallsBackToAlbumAndDescriptionWithoutDuplicatingTitle() {
        assertEquals(
            "Episode Title",
            MediaSessionHelper.resolveSecondaryText(
                title = "Episode Title",
                artist = "Episode Title",
                albumArtist = "Album Artist",
                displaySubtitle = "Subtitle",
                album = "Show Name",
                displayDescription = "Description"
            )
        )
        assertEquals(
            "Show Name",
            MediaSessionHelper.resolveSecondaryText(
                title = "Episode 1",
                artist = null,
                albumArtist = " ",
                displaySubtitle = "",
                album = "Show Name",
                displayDescription = "Season 1"
            )
        )
        assertEquals(
            "Season 1",
            MediaSessionHelper.resolveSecondaryText(
                title = "Episode 1",
                artist = null,
                albumArtist = null,
                displaySubtitle = null,
                album = "episode 1",
                displayDescription = "Season 1"
            )
        )
        assertEquals(
            "",
            MediaSessionHelper.resolveSecondaryText(
                title = "Movie Title",
                artist = null,
                albumArtist = null,
                displaySubtitle = null,
                album = "Movie Title",
                displayDescription = "movie title"
            )
        )
        assertEquals(
            "Raw Title",
            MediaSessionHelper.resolveSecondaryText(
                title = "Display Title",
                artist = null,
                albumArtist = null,
                displaySubtitle = null,
                album = null,
                displayDescription = null,
                altTitle = "Raw Title"
            )
        )
    }

    @Test
    fun notificationSecondaryTextResolvesShowNameOrEpisode() {
        assertEquals(
            "Stranger Things",
            MediaSessionHelper.resolveNotificationSecondaryText(
                title = "Episode 1",
                notifTitle = "Stranger Things",
                notifText = "Episode 1",
                notifSubText = null
            )
        )
        assertEquals(
            "Stranger Things",
            MediaSessionHelper.resolveNotificationSecondaryText(
                title = "Episode 1",
                notifTitle = "Stranger Things",
                notifText = "S4:E1 Episode 1",
                notifSubText = null
            )
        )
        assertEquals(
            "Episode 1",
            MediaSessionHelper.resolveNotificationSecondaryText(
                title = "Show Name",
                notifTitle = "Show Name",
                notifText = "Episode 1",
                notifSubText = null
            )
        )
        assertEquals(
            "Stranger Things",
            MediaSessionHelper.resolveNotificationSecondaryText(
                title = "Episode 1",
                notifTitle = "Episode 1",
                notifText = "",
                notifSubText = "Stranger Things"
            )
        )
        assertEquals(
            "",
            MediaSessionHelper.resolveSecondaryText(
                title = "S1:E15 - Scarlett Fever",
                artist = "Now Playing",
                albumArtist = null,
                displaySubtitle = "Now Playing",
                album = null,
                displayDescription = null
            )
        )
        assertEquals(
            "The Mentalist",
            MediaSessionHelper.resolveNotificationSecondaryText(
                title = "S1:E15 - Scarlett Fever",
                notifTitle = "Now Playing",
                notifText = "The Mentalist",
                notifSubText = "S1:E15 - Scarlett Fever"
            )
        )
    }
}
