package com.eliot.nowplayingwidget.media

import android.app.Notification
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.eliot.nowplayingwidget.widget.NowPlayingWidgetProvider

data class NotificationMediaText(
    val title: String,
    val text: String,
    val subText: String
)

class MediaListenerService : NotificationListenerService() {
    private var sessionManager: MediaSessionManager? = null
    private var wallpaperManager: WallpaperManager? = null
    private var wallpaperColorsListener: WallpaperManager.OnColorsChangedListener? = null
    private var screenOnReceiver: BroadcastReceiver? = null
    private val attachedControllers = mutableListOf<MediaController>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tickerRunning = false

    private val progressTicker = object : Runnable {
        override fun run() {
            if(!shouldTickProgress()) {
                tickerRunning = false
                return
            }
            NowPlayingWidgetProvider.updateProgressOnly(
                this@MediaListenerService,
                TrackStore.stateFlow.value
            )
            mainHandler.postDelayed(this, PROGRESS_TICK_MS)
        }
    }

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
        registerScreenOnReceiver()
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
        manager.addOnColorsChangedListener(listener, mainHandler)
        wallpaperManager = manager
        wallpaperColorsListener = listener
    }

    private fun registerScreenOnReceiver() {
        if(screenOnReceiver != null) {
            return
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if(intent?.action == Intent.ACTION_SCREEN_ON) {
                    updateProgressTicker()
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, filter)
        }
        screenOnReceiver = receiver
    }

    private fun shouldTickProgress(): Boolean {
        val state = TrackStore.stateFlow.value
        if(!state.isPlaying || state.durationMs <= 0L) {
            return false
        }
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if(power != null && !power.isInteractive) {
            return false
        }
        return NowPlayingWidgetProvider.hasTallWidget(this)
    }

    private fun updateProgressTicker() {
        if(!shouldTickProgress()) {
            stopProgressTicker()
            return
        }
        NowPlayingWidgetProvider.updateProgressOnly(this, TrackStore.stateFlow.value)
        if(!tickerRunning) {
            tickerRunning = true
            mainHandler.postDelayed(progressTicker, PROGRESS_TICK_MS)
        }
    }

    private fun stopProgressTicker() {
        if(!tickerRunning) {
            return
        }
        tickerRunning = false
        mainHandler.removeCallbacks(progressTicker)
    }

    private fun syncActiveMediaNotifications() {
        val current = try {
            activeNotifications
        } catch(_: Exception) {
            return
        } ?: return

        val packages = HashSet<String>()
        val byToken = HashMap<MediaSession.Token, NotificationMediaText>()
        val byPackage = HashMap<String, NotificationMediaText>()
        for(sbn in current) {
            if(isMediaNotification(sbn)) {
                val pkg = sbn.packageName
                if(!pkg.isNullOrBlank()) {
                    packages.add(pkg)
                }
                val extras = sbn.notification?.extras
                val notifTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val notifText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                val notifSubText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
                if(notifTitle.isNotEmpty() || notifText.isNotEmpty() || notifSubText.isNotEmpty()) {
                    val entry = NotificationMediaText(notifTitle, notifText, notifSubText)
                    val token = extractMediaSessionToken(extras)
                    if(token != null) {
                        byToken[token] = entry
                    }
                    if(!pkg.isNullOrBlank()) {
                        byPackage[pkg] = entry
                    }
                }
            }
        }
        activeMediaNotificationPackages = packages
        activeMediaNotificationTextByToken = byToken
        activeMediaNotificationTextByPackage = byPackage
    }

    private fun extractMediaSessionToken(extras: android.os.Bundle?): MediaSession.Token? {
        if(extras == null) {
            return null
        }
        return if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
        }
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
        stopProgressTicker()
        val receiver = screenOnReceiver
        if(receiver != null) {
            try {
                unregisterReceiver(receiver)
            } catch(_: Exception) {
                //receiver already unregistered
            }
        }
        screenOnReceiver = null

        for(controller in attachedControllers) {
            controller.unregisterCallback(controllerCallback)
        }
        attachedControllers.clear()
        sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        sessionManager = null
        activeMediaNotificationPackages = null
        activeMediaNotificationTextByToken = emptyMap()
        activeMediaNotificationTextByPackage = emptyMap()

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
        updateProgressTicker()
    }

    companion object {
        private const val PROGRESS_TICK_MS = 2000L

        @Volatile
        var activeMediaNotificationPackages: Set<String>? = null

        @Volatile
        var activeMediaNotificationTextByToken: Map<MediaSession.Token, NotificationMediaText> = emptyMap()

        @Volatile
        var activeMediaNotificationTextByPackage: Map<String, NotificationMediaText> = emptyMap()
    }
}
