package com.eliot.nowplayingwidget.media

import android.app.Notification
import android.app.WallpaperManager
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.eliot.nowplayingwidget.widget.NowPlayingWidgetProvider

class MediaListenerService : NotificationListenerService() {
    private var sessionManager: MediaSessionManager? = null
    private var wallpaperManager: WallpaperManager? = null
    private var wallpaperColorsListener: WallpaperManager.OnColorsChangedListener? = null
    private val attachedControllers = mutableListOf<MediaController>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            rebindControllers(controllers.orEmpty())
            refreshWidget()
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            refreshWidget()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            refreshWidget()
        }

        override fun onSessionDestroyed() {
            refreshActiveSessions()
            refreshWidget()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerWallpaperListener()
        syncActiveMediaNotifications()
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = manager
        try {
            val component = MediaSessionHelper.listenerComponent(this)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            rebindControllers(manager.getActiveSessions(component))
            refreshWidget()
        } catch(_: SecurityException) {
            //permission may be revoked concurrently
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if(sbn != null && isMediaNotification(sbn)) {
            syncActiveMediaNotifications()
            refreshWidget()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if(sbn != null && isMediaNotification(sbn)) {
            syncActiveMediaNotifications()
            refreshWidget()
        }
    }

    override fun onListenerDisconnected() {
        cleanupListeners()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        cleanupListeners()
        super.onDestroy()
    }

    private fun registerWallpaperListener() {
        if(Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return
        }
        val manager = WallpaperManager.getInstance(this)
        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                NowPlayingWidgetProvider.updateAll(this)
            }
        }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        wallpaperManager = manager
        wallpaperColorsListener = listener
    }

    private fun syncActiveMediaNotifications() {
        val current = try {
            activeNotifications
        } catch(_: Exception) {
            return
        } ?: return

        val packages = HashSet<String>()
        for(sbn in current) {
            if(isMediaNotification(sbn)) {
                val pkg = sbn.packageName
                if(!pkg.isNullOrBlank()) {
                    packages.add(pkg)
                }
            }
        }
        activeMediaNotificationPackages = packages
    }

    private fun isMediaNotification(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification ?: return false
        val extras = notification.extras
        if(extras != null && extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            return true
        }
        return notification.category == Notification.CATEGORY_TRANSPORT
    }

    private fun refreshActiveSessions() {
        val manager = sessionManager ?: return
        try {
            val controllers = manager.getActiveSessions(MediaSessionHelper.listenerComponent(this))
            rebindControllers(controllers)
        } catch(_: SecurityException) {
            rebindControllers(emptyList())
        }
    }

    private fun rebindControllers(controllers: List<MediaController>) {
        for(controller in attachedControllers) {
            controller.unregisterCallback(controllerCallback)
        }
        attachedControllers.clear()
        for(controller in controllers) {
            controller.registerCallback(controllerCallback)
            attachedControllers.add(controller)
        }
    }

    private fun cleanupListeners() {
        for(controller in attachedControllers) {
            controller.unregisterCallback(controllerCallback)
        }
        attachedControllers.clear()
        sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        sessionManager = null
        activeMediaNotificationPackages = null

        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val listener = wallpaperColorsListener
            if(listener != null) {
                wallpaperManager?.removeOnColorsChangedListener(listener)
            }
        }
        wallpaperColorsListener = null
        wallpaperManager = null
    }

    private fun refreshWidget() {
        syncActiveMediaNotifications()
        MediaSessionHelper.syncFromSessions(this)
        NowPlayingWidgetProvider.updateAll(this)
    }

    companion object {
        @Volatile
        var activeMediaNotificationPackages: Set<String>? = null
    }
}
