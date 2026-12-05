package com.eliot.nowplayingwidget.media

import android.media.session.PlaybackState

data class TrackState(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val accentColor: Int = COLOR_WHITE
)

fun isActivePlaybackState(state: Int?): Boolean {
    return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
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
