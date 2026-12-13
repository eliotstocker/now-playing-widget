package com.eliot.nowplayingwidget.media

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent

object MediaSessionHelper {
    private val BITMAP_KEYS = arrayOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART,
        MediaMetadata.METADATA_KEY_ART,
        MediaMetadata.METADATA_KEY_DISPLAY_ICON
    )

    private val ART_URI_KEYS = arrayOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
        MediaMetadata.METADATA_KEY_ART_URI,
        MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
    )

    private val PLACEHOLDER_LABELS = setOf(
        "now playing",
        "playing",
        "paused",
        "casting",
        "buffering",
        "loading"
    )

    fun listenerComponent(context: Context): ComponentName {
        return ComponentName(context, MediaListenerService::class.java)
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val target = listenerComponent(context).flattenToString()
        return enabled.split(':').any { entry -> entry.equals(target, ignoreCase = true) }
    }

    fun getDeduplicatedControllers(context: Context): List<MediaController> {
        val controllers = queryActiveControllers(context)
        if(controllers.isEmpty()) {
            return emptyList()
        }
        val activeNotifPkgs = MediaListenerService.activeMediaNotificationPackages
        val byPackage = LinkedHashMap<String, MediaController>()
        for(controller in controllers) {
            val pkg = controller.packageName
            if(pkg.isNullOrBlank()) {
                continue
            }
            val playback = controller.playbackState
            if(!isPlayableController(playback?.state, playback?.actions ?: 0L, pkg, activeNotifPkgs)) {
                continue
            }
            val existing = byPackage[pkg]
            if(existing == null) {
                byPackage[pkg] = controller
                continue
            }
            val newPlaying = isActivePlaybackState(playback?.state)
            val existingPlaying = isActivePlaybackState(existing.playbackState?.state)
            val newHasTitle = extractTitle(controller.metadata).isNotBlank()
            val existingHasTitle = extractTitle(existing.metadata).isNotBlank()
            if((newPlaying && !existingPlaying) || (!existingPlaying && newHasTitle && !existingHasTitle)) {
                byPackage[pkg] = controller
            }
        }
        return byPackage.values.take(4)
    }

    fun getBestController(context: Context): MediaController? {
        val controllers = getDeduplicatedControllers(context)
        if(controllers.isEmpty()) {
            return null
        }
        val playing = controllers.firstOrNull { controller ->
            isActivePlaybackState(controller.playbackState?.state)
        }
        if(playing != null) {
            return playing
        }
        val withTitle = controllers.firstOrNull { controller ->
            extractTitle(controller.metadata).isNotBlank()
        }
        return withTitle ?: controllers.firstOrNull()
    }

    private fun queryActiveControllers(context: Context): List<MediaController> {
        if(!isNotificationAccessEnabled(context)) {
            return emptyList()
        }
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return emptyList()
        return try {
            manager.getActiveSessions(listenerComponent(context))
        } catch(_: SecurityException) {
            emptyList()
        }
    }

    fun syncFromSessions(context: Context): Pair<TrackState, MediaController?> {
        val deduped = getDeduplicatedControllers(context)
        for(session in deduped) {
            val sessionArt = extractArt(context, session.metadata)
            TrackStore.savePackageArt(context, session.packageName, sessionArt)
        }
        TrackStore.saveSessionPackages(context, deduped.map { session -> session.packageName })

        val controller = getBestController(context)
        if(controller == null) {
            val previous = TrackStore.load(context)
            val stopped = previous.copy(isPlaying = false)
            TrackStore.save(context, stopped, null)
            return stopped to null
        }

        val metadata = controller.metadata
        val playback = controller.playbackState
        val notifText = MediaListenerService.activeMediaNotificationTextByToken[controller.sessionToken]
            ?: MediaListenerService.activeMediaNotificationTextByPackage[controller.packageName]
        val title = extractTitle(metadata).ifBlank { resolveNotificationTitle(notifText) }
        val artist = extractArtist(metadata, title).ifBlank {
            if(notifText != null) {
                resolveNotificationSecondaryText(
                    title = title,
                    notifTitle = notifText.title,
                    notifText = notifText.text,
                    notifSubText = notifText.subText
                )
            } else {
                ""
            }
        }
        val playing = isActivePlaybackState(playback?.state)
        val previous = TrackStore.load(context)
        val art = extractArt(context, metadata)
        val accentColor = if(art != null) {
            extractDominantAccent(samplePixels(art))
        } else {
            previous.accentColor
        }
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L
        val playbackSpeed = playback?.playbackSpeed ?: 1f
        val positionUpdatedAtMs = playback?.lastPositionUpdateTime ?: 0L

        val resolvedState = TrackState(
            title = title.ifBlank { previous.title },
            artist = if(title.isNotBlank()) artist else previous.artist,
            packageName = controller.packageName ?: previous.packageName,
            isPlaying = playing,
            accentColor = accentColor,
            durationMs = durationMs,
            positionMs = positionMs,
            playbackSpeed = playbackSpeed,
            positionUpdatedAtMs = positionUpdatedAtMs
        )
        TrackStore.save(context, resolvedState, art)
        return resolvedState to controller
    }

    fun playPackage(context: Context, packageName: String) {
        if(packageName.isBlank()) {
            playPause(context)
            return
        }
        val target = getDeduplicatedControllers(context).firstOrNull { controller ->
            controller.packageName == packageName
        }
        if(target != null) {
            target.transportControls.play()
            return
        }
        playPause(context)
    }

    fun playPause(context: Context) {
        val controller = getBestController(context)
        if(controller != null) {
            val playing = isActivePlaybackState(controller.playbackState?.state)
            if(playing) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            return
        }
        //fall back to media key so collapsed play button can resume last player
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
    }

    fun skipNext(context: Context) {
        getBestController(context)?.transportControls?.skipToNext()
    }

    fun skipPrevious(context: Context) {
        getBestController(context)?.transportControls?.skipToPrevious()
    }

    fun buildOpenAppPendingIntent(
        context: Context,
        controller: MediaController?,
        fallbackPackage: String
    ): PendingIntent? {
        val sessionIntent = controller?.sessionActivity
        if(sessionIntent != null) {
            return sessionIntent
        }
        val pkg = controller?.packageName ?: fallbackPackage
        if(pkg.isBlank()) {
            return null
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return null
        return PendingIntent.getActivity(
            context,
            pkg.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun extractTitle(metadata: MediaMetadata?): String {
        if(metadata == null) {
            return ""
        }
        val displayTitle = metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if(!displayTitle.isNullOrBlank()) {
            return displayTitle.trim()
        }
        return metadata.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim() ?: ""
    }

    private fun extractArtist(metadata: MediaMetadata?, title: String = ""): String {
        if(metadata == null) {
            return ""
        }
        return resolveSecondaryText(
            title = title,
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST),
            albumArtist = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            displaySubtitle = metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM),
            displayDescription = metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
            altTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
        )
    }

    internal fun resolveSecondaryText(
        title: String,
        artist: String?,
        albumArtist: String?,
        displaySubtitle: String?,
        album: String?,
        displayDescription: String?,
        altTitle: String? = null
    ): String {
        val primaryCandidates = listOf(artist, albumArtist, displaySubtitle)
        for(candidate in primaryCandidates) {
            val trimmed = candidate?.trim()
            if(!trimmed.isNullOrEmpty() && !isPlaceholderText(trimmed)) {
                return trimmed
            }
        }
        val trimmedTitle = title.trim()
        val fallbackCandidates = listOf(album, displayDescription, altTitle)
        for(candidate in fallbackCandidates) {
            val trimmed = candidate?.trim()
            if(!trimmed.isNullOrEmpty()
                && !trimmed.equals(trimmedTitle, ignoreCase = true)
                && !isPlaceholderText(trimmed)
            ) {
                return trimmed
            }
        }
        return ""
    }

    internal fun resolveNotificationTitle(notifText: NotificationMediaText?): String {
        if(notifText == null) {
            return ""
        }
        val candidates = listOf(notifText.title, notifText.text, notifText.subText)
        for(candidate in candidates) {
            val trimmed = candidate.trim()
            if(trimmed.isNotEmpty() && !isPlaceholderText(trimmed)) {
                return trimmed
            }
        }
        return notifText.title.trim()
    }

    internal fun resolveNotificationSecondaryText(
        title: String,
        notifTitle: String?,
        notifText: String?,
        notifSubText: String?
    ): String {
        val trimmedTitle = title.trim()
        val tTitle = notifTitle?.trim().orEmpty()
        val tText = notifText?.trim().orEmpty()
        val tSub = notifSubText?.trim().orEmpty()

        val isUsable = { value: String ->
            value.isNotEmpty()
                && !value.equals(trimmedTitle, ignoreCase = true)
                && !isPlaceholderText(value)
        }

        if(isUsable(tTitle) && isUsable(tText)) {
            if(tText.contains(trimmedTitle, ignoreCase = true)
                && !tTitle.contains(trimmedTitle, ignoreCase = true)
            ) {
                return tTitle
            }
            if(tTitle.contains(trimmedTitle, ignoreCase = true)
                && !tText.contains(trimmedTitle, ignoreCase = true)
            ) {
                return tText
            }
            return tText
        }

        val candidates = listOf(tText, tTitle, tSub)
        for(candidate in candidates) {
            if(isUsable(candidate)) {
                return candidate
            }
        }
        return ""
    }

    private fun isPlaceholderText(value: String): Boolean {
        return PLACEHOLDER_LABELS.contains(value.trim().lowercase())
    }

    private fun extractArt(context: Context, metadata: MediaMetadata?): Bitmap? {
        if(metadata == null) {
            return null
        }
        for(key in BITMAP_KEYS) {
            val bitmap = metadata.getBitmap(key)
            if(bitmap != null && !bitmap.isRecycled) {
                return bitmap
            }
        }
        for(key in ART_URI_KEYS) {
            val rawUri = metadata.getString(key)
            if(rawUri.isNullOrBlank()) {
                continue
            }
            val uri = Uri.parse(rawUri)
            val scheme = uri.scheme?.lowercase()
            if(scheme != "content" && scheme != "file") {
                continue
            }
            val decoded = decodeUriBitmap(context, uri)
            if(decoded != null) {
                return decoded
            }
        }
        return null
    }

    private fun decodeUriBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch(_: Exception) {
            null
        }
    }
}
