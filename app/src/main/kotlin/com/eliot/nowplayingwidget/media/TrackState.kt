package com.eliot.nowplayingwidget.media

import android.media.session.PlaybackState

data class TrackState(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val accentColor: Int = COLOR_WHITE,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val positionUpdatedAtMs: Long = 0L
)

fun isActivePlaybackState(state: Int?): Boolean {
    return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
}

fun computeProgressPermille(state: TrackState, nowElapsedMs: Long): Int {
    if(state.durationMs <= 0L) {
        return -1
    }
    val currentPos = if(state.isPlaying
        && state.positionUpdatedAtMs > 0L
        && nowElapsedMs > state.positionUpdatedAtMs
    ) {
        val elapsed = ((nowElapsedMs - state.positionUpdatedAtMs) * state.playbackSpeed.coerceAtLeast(0f)).toLong()
        (state.positionMs + elapsed).coerceIn(0L, state.durationMs)
    } else {
        state.positionMs.coerceIn(0L, state.durationMs)
    }
    return ((currentPos * 1000L) / state.durationMs).toInt().coerceIn(0, 1000)
}

fun isPlayableController(
    playbackState: Int?,
    actions: Long,
    packageName: String,
    activeNotificationPackages: Set<String>?
): Boolean {
    if(isActivePlaybackState(playbackState)) {
        return true
    }
    if(playbackState == null
        || playbackState == PlaybackState.STATE_ERROR
        || playbackState == PlaybackState.STATE_NONE
    ) {
        return false
    }
    val canPlay = (actions and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE)) != 0L
    if(!canPlay) {
        return false
    }
    if(activeNotificationPackages != null && packageName !in activeNotificationPackages) {
        return false
    }
    return true
}
