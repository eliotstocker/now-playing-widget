package com.eliot.nowplayingwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.media.session.MediaController
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.eliot.nowplayingwidget.MainActivity
import com.eliot.nowplayingwidget.R
import com.eliot.nowplayingwidget.media.ControlColorMode
import com.eliot.nowplayingwidget.media.MediaSessionHelper
import com.eliot.nowplayingwidget.media.TrackState
import com.eliot.nowplayingwidget.media.TrackStore
import com.eliot.nowplayingwidget.media.buildExpressivePalette
import com.eliot.nowplayingwidget.media.computeProgressPermille
import com.eliot.nowplayingwidget.media.isWallpaperLight
import com.eliot.nowplayingwidget.media.loadMaterialYouPalette
import com.eliot.nowplayingwidget.media.shouldUseDarkText
import com.eliot.nowplayingwidget.media.tintArtistColor
import com.eliot.nowplayingwidget.media.tintTitleColor

class NowPlayingWidgetProvider : AppWidgetProvider() {

    private data class CollapsedSlotIds(
        val slotId: Int,
        val circleId: Int,
        val artId: Int,
        val playId: Int,
        val badgeId: Int
    )

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val (state, controller) = MediaSessionHelper.syncFromSessions(context)
        val art = TrackStore.loadArt(context)
        val hasAccess = MediaSessionHelper.isNotificationAccessEnabled(context)

        for(widgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            val views = buildRemoteViews(context, options, state, controller, art, hasAccess)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val (state, controller) = MediaSessionHelper.syncFromSessions(context)
        val art = TrackStore.loadArt(context)
        val hasAccess = MediaSessionHelper.isNotificationAccessEnabled(context)
        val views = buildRemoteViews(context, newOptions, state, controller, art, hasAccess)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when(intent.action) {
            ACTION_PLAY_PAUSE -> {
                MediaSessionHelper.playPause(context)
                updateAll(context)
            }
            ACTION_PLAY_SESSION -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
                MediaSessionHelper.playPackage(context, pkg)
                updateAll(context)
            }
            ACTION_NEXT -> {
                MediaSessionHelper.skipNext(context)
                updateAll(context)
            }
            ACTION_PREV -> {
                MediaSessionHelper.skipPrevious(context)
                updateAll(context)
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        options: Bundle,
        state: TrackState,
        controller: MediaController?,
        art: Bitmap?,
        hasAccess: Boolean
    ): RemoteViews {
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val rowSpan = options.getInt(OPTION_SEM_ROW_SPAN, 0)
        val artScale = TrackStore.loadArtSizeScale(context)
        val artShape = TrackStore.loadArtShape(context)
        val pausedArtSizeDp = resolvePausedArtSizeDp(artScale)

        if(!hasAccess) {
            return buildSetupCollapsedViews(context, state.packageName, pausedArtSizeDp, artShape)
        }

        val mode = resolveLayoutMode(state.isPlaying, widthDp)
        if(mode == WidgetLayoutMode.COLLAPSED) {
            return buildCollapsedViews(context, state.packageName, widthDp, pausedArtSizeDp, artShape)
        }

        val useTallLayout = isTallLayout(heightDp, rowSpan)
            && mode != WidgetLayoutMode.COMPACT_PLAYING
        val playingArtSizeDp = if(useTallLayout) {
            resolveTallArtSizeDp(heightDp, artScale)
        } else {
            resolveArtSizeDp(heightDp, artScale)
        }
        return buildExpandedViews(
            context = context,
            mode = mode,
            useTallLayout = useTallLayout,
            widthDp = widthDp,
            state = state,
            controller = controller,
            art = art,
            artSizeDp = playingArtSizeDp,
            artShape = artShape
        )
    }

    private fun buildSetupCollapsedViews(
        context: Context,
        fallbackPackage: String,
        artSizeDp: Int,
        artShape: ArtShape
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_collapsed)
        val openSetupIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_SETUP,
            openSetupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val firstSlot = COLLAPSED_SLOTS[0]
        val badgeSizeDp = resolveBadgeSizeDp(artSizeDp)
        val playIconSizeDp = resolvePlayIconSizeDp(artSizeDp)
        views.setViewVisibility(firstSlot.slotId, View.VISIBLE)
        applyViewSquareSize(views, firstSlot.slotId, artSizeDp + 2)
        applyViewSquareSize(views, firstSlot.circleId, artSizeDp)
        applyViewSquareSize(views, firstSlot.playId, playIconSizeDp)
        applyViewSquareSize(views, firstSlot.badgeId, badgeSizeDp)
        applyAlbumArt(views, firstSlot.artId, TrackStore.loadGrayscaleArt(context), artShape, dimmed = true)
        applyAppBadge(views, firstSlot.badgeId, TrackStore.loadAppBadge(context, fallbackPackage))
        views.setOnClickPendingIntent(firstSlot.slotId, pendingIntent)

        for(i in 1 until COLLAPSED_SLOTS.size) {
            views.setViewVisibility(COLLAPSED_SLOTS[i].slotId, View.GONE)
        }
        return views
    }

    private fun buildCollapsedViews(
        context: Context,
        fallbackPackage: String,
        widthDp: Int,
        artSizeDp: Int,
        artShape: ArtShape
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_now_playing_collapsed)
        val packages = TrackStore.loadSessionPackages(context)
        val slotCount = resolveCollapsedSlotCount(packages.size, widthDp, artSizeDp)
        val badgeSizeDp = resolveBadgeSizeDp(artSizeDp)
        val playIconSizeDp = resolvePlayIconSizeDp(artSizeDp)

        for(i in COLLAPSED_SLOTS.indices) {
            val slot = COLLAPSED_SLOTS[i]
            if(i >= slotCount) {
                views.setViewVisibility(slot.slotId, View.GONE)
                continue
            }

            val pkg = packages.getOrNull(i) ?: fallbackPackage
            val art = TrackStore.loadGrayscaleArtForPackage(context, pkg)
                ?: if(i == 0) TrackStore.loadGrayscaleArt(context) else null

            views.setViewVisibility(slot.slotId, View.VISIBLE)
            applyViewSquareSize(views, slot.slotId, artSizeDp + 2)
            applyViewSquareSize(views, slot.circleId, artSizeDp)
            applyViewSquareSize(views, slot.playId, playIconSizeDp)
            applyViewSquareSize(views, slot.badgeId, badgeSizeDp)
            applyAlbumArt(views, slot.artId, art, artShape, dimmed = true)
            applyAppBadge(views, slot.badgeId, TrackStore.loadAppBadge(context, pkg))
            views.setOnClickPendingIntent(
                slot.slotId,
                playSessionPendingIntent(context, pkg, REQ_PLAY_SLOT_BASE + i)
            )
        }
        return views
    }

    private fun buildExpandedViews(
        context: Context,
        mode: WidgetLayoutMode,
        useTallLayout: Boolean,
        widthDp: Int,
        state: TrackState,
        controller: MediaController?,
        art: Bitmap?,
        artSizeDp: Int,
        artShape: ArtShape
    ): RemoteViews {
        val threshold = TrackStore.loadWallpaperThreshold(context)
        val useDarkText = shouldUseDarkText(
            TrackStore.loadToneMode(context),
            isWallpaperLight(context, threshold)
        )
        val layoutRes = when {
            useTallLayout && useDarkText -> R.layout.widget_now_playing_tall_dark
            useTallLayout -> R.layout.widget_now_playing_tall
            useDarkText -> R.layout.widget_now_playing_expanded_dark
            else -> R.layout.widget_now_playing_expanded
        }
        val views = RemoteViews(context.packageName, layoutRes)
        val badgeSizeDp = resolveBadgeSizeDp(artSizeDp)
        val containerPaddingDp = if(useTallLayout) 4 else 2
        applyViewSquareSize(views, R.id.art_container, artSizeDp + containerPaddingDp)
        applyViewSquareSize(views, R.id.album_art, artSizeDp)
        applyViewSquareSize(views, R.id.app_icon_badge, badgeSizeDp)
        applyAlbumArt(views, R.id.album_art, art, artShape, dimmed = false)
        applyAppBadge(views, R.id.app_icon_badge, TrackStore.loadAppBadge(context, state.packageName))

        val displayTitle = state.title.ifBlank { context.getString(R.string.app_name) }
        val textScale = TrackStore.loadTextSizeScale(context)
        views.setTextViewText(R.id.track_title, displayTitle)
        views.setTextViewTextSize(
            R.id.track_title,
            TypedValue.COMPLEX_UNIT_SP,
            resolveTitleTextSp(textScale)
        )
        views.setTextColor(R.id.track_title, tintTitleColor(state.accentColor, useDarkText))
        if(state.artist.isBlank()) {
            views.setViewVisibility(R.id.track_artist, View.GONE)
        } else {
            views.setViewVisibility(R.id.track_artist, View.VISIBLE)
            views.setTextViewText(R.id.track_artist, state.artist)
            views.setTextViewTextSize(
                R.id.track_artist,
                TypedValue.COMPLEX_UNIT_SP,
                resolveArtistTextSp(textScale)
            )
            views.setTextColor(R.id.track_artist, tintArtistColor(state.accentColor, useDarkText))
        }

        if(useTallLayout) {
            views.setViewVisibility(R.id.track_info, View.VISIBLE)
            views.setViewVisibility(R.id.btn_next, View.VISIBLE)
            views.setViewVisibility(
                R.id.btn_prev,
                if(widthDp in 150..189) View.GONE else View.VISIBLE
            )
        } else {
            when(mode) {
                WidgetLayoutMode.COMPACT_PLAYING -> {
                    views.setViewVisibility(R.id.track_info, View.GONE)
                    views.setViewVisibility(R.id.btn_prev, View.GONE)
                    views.setViewVisibility(R.id.btn_next, View.GONE)
                }
                WidgetLayoutMode.MEDIUM_PLAYING -> {
                    views.setViewVisibility(R.id.track_info, View.VISIBLE)
                    views.setViewVisibility(R.id.btn_prev, View.GONE)
                    views.setViewVisibility(R.id.btn_next, View.VISIBLE)
                }
                WidgetLayoutMode.FULL_PLAYING -> {
                    views.setViewVisibility(R.id.track_info, View.VISIBLE)
                    views.setViewVisibility(R.id.btn_prev, View.VISIBLE)
                    views.setViewVisibility(R.id.btn_next, View.VISIBLE)
                }
                WidgetLayoutMode.COLLAPSED -> Unit
            }
        }

        val palette = when(TrackStore.loadControlColorMode(context)) {
            ControlColorMode.ALBUM_ART -> buildExpressivePalette(state.accentColor, useDarkText)
            ControlColorMode.MATERIAL_YOU -> loadMaterialYouPalette(
                context,
                state.accentColor,
                useDarkText
            )
        }
        views.setImageViewResource(
            R.id.btn_play_pause_icon,
            if(state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
        views.setInt(R.id.btn_prev_bg, "setColorFilter", palette.secondaryBg)
        views.setInt(R.id.btn_prev_icon, "setColorFilter", palette.secondaryIcon)
        views.setInt(R.id.btn_play_pause_bg, "setColorFilter", palette.primaryBg)
        views.setInt(R.id.btn_play_pause_icon, "setColorFilter", palette.primaryIcon)
        views.setInt(R.id.btn_next_bg, "setColorFilter", palette.secondaryBg)
        views.setInt(R.id.btn_next_icon, "setColorFilter", palette.secondaryIcon)

        if(useTallLayout) {
            applyProgressBar(
                views = views,
                state = state,
                fillColor = palette.primaryBg,
                trackColor = palette.progressTrackBg,
                heightDp = TrackStore.loadProgressHeightDp(context)
            )
        }

        views.setOnClickPendingIntent(
            R.id.btn_prev,
            actionPendingIntent(context, ACTION_PREV, REQ_PREV)
        )
        views.setOnClickPendingIntent(
            R.id.btn_play_pause,
            actionPendingIntent(context, ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE)
        )
        views.setOnClickPendingIntent(
            R.id.btn_next,
            actionPendingIntent(context, ACTION_NEXT, REQ_NEXT)
        )

        val openAppIntent = MediaSessionHelper.buildOpenAppPendingIntent(
            context,
            controller,
            state.packageName
        )
        if(openAppIntent != null) {
            views.setOnClickPendingIntent(R.id.art_container, openAppIntent)
            views.setOnClickPendingIntent(R.id.track_info, openAppIntent)
        }
        return views
    }

    private fun applyProgressBar(
        views: RemoteViews,
        state: TrackState,
        fillColor: Int,
        trackColor: Int,
        heightDp: Int
    ) {
        val permille = computeProgressPermille(state, SystemClock.elapsedRealtime())
        if(permille < 0) {
            views.setViewVisibility(R.id.track_progress, View.GONE)
            return
        }
        views.setViewVisibility(R.id.track_progress, View.VISIBLE)
        views.setProgressBar(R.id.track_progress, PROGRESS_MAX, permille, false)
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewLayoutHeight(
                R.id.track_progress,
                resolveProgressHeightDp(heightDp).toFloat(),
                TypedValue.COMPLEX_UNIT_DIP
            )
            views.setColorStateList(
                R.id.track_progress,
                "setProgressTintList",
                ColorStateList.valueOf(fillColor)
            )
            views.setColorStateList(
                R.id.track_progress,
                "setProgressBackgroundTintList",
                ColorStateList.valueOf(trackColor)
            )
        }
    }

    private fun applyAlbumArt(
        views: RemoteViews,
        viewId: Int,
        art: Bitmap?,
        shape: ArtShape,
        dimmed: Boolean
    ) {
        val resolved = if(art != null && !art.isRecycled) {
            art
        } else {
            TrackStore.loadPlaceholderArt(shape, dimmed)
        }
        views.setImageViewBitmap(viewId, resolved)
    }

    private fun applyAppBadge(views: RemoteViews, badgeViewId: Int, badge: Bitmap?) {
        if(badge != null && !badge.isRecycled) {
            views.setViewVisibility(badgeViewId, View.VISIBLE)
            views.setImageViewBitmap(badgeViewId, badge)
        } else {
            views.setViewVisibility(badgeViewId, View.GONE)
        }
    }

    private fun applyViewSquareSize(views: RemoteViews, viewId: Int, sizeDp: Int) {
        if(Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return
        }
        val size = sizeDp.toFloat()
        views.setViewLayoutWidth(viewId, size, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(viewId, size, TypedValue.COMPLEX_UNIT_DIP)
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, NowPlayingWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun playSessionPendingIntent(
        context: Context,
        packageName: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, NowPlayingWidgetProvider::class.java).apply {
            action = ACTION_PLAY_SESSION
            putExtra(EXTRA_PACKAGE_NAME, packageName)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.eliot.nowplayingwidget.ACTION_PLAY_PAUSE"
        const val ACTION_PLAY_SESSION = "com.eliot.nowplayingwidget.ACTION_PLAY_SESSION"
        const val ACTION_NEXT = "com.eliot.nowplayingwidget.ACTION_NEXT"
        const val ACTION_PREV = "com.eliot.nowplayingwidget.ACTION_PREV"
        const val EXTRA_PACKAGE_NAME = "package_name"

        private const val OPTION_SEM_ROW_SPAN = "semAppWidgetRowSpan"
        private const val PROGRESS_MAX = 1000
        private const val REQ_PLAY_PAUSE = 100
        private const val REQ_NEXT = 101
        private const val REQ_PREV = 102
        private const val REQ_OPEN_SETUP = 103
        private const val REQ_PLAY_SLOT_BASE = 200

        private val COLLAPSED_SLOTS = listOf(
            CollapsedSlotIds(R.id.slot_0, R.id.slot_0_circle, R.id.slot_0_art, R.id.slot_0_play, R.id.slot_0_badge),
            CollapsedSlotIds(R.id.slot_1, R.id.slot_1_circle, R.id.slot_1_art, R.id.slot_1_play, R.id.slot_1_badge),
            CollapsedSlotIds(R.id.slot_2, R.id.slot_2_circle, R.id.slot_2_art, R.id.slot_2_play, R.id.slot_2_badge),
            CollapsedSlotIds(R.id.slot_3, R.id.slot_3_circle, R.id.slot_3_art, R.id.slot_3_play, R.id.slot_3_badge)
        )

        fun hasTallWidget(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NowPlayingWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for(id in ids) {
                if(isWidgetTall(manager.getAppWidgetOptions(id))) {
                    return true
                }
            }
            return false
        }

        fun updateProgressOnly(context: Context, state: TrackState) {
            val permille = computeProgressPermille(state, SystemClock.elapsedRealtime())
            if(permille < 0) {
                return
            }
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NowPlayingWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for(id in ids) {
                if(!isWidgetTall(manager.getAppWidgetOptions(id))) {
                    continue
                }
                val views = RemoteViews(context.packageName, R.layout.widget_now_playing_tall)
                views.setProgressBar(R.id.track_progress, PROGRESS_MAX, permille, false)
                manager.partiallyUpdateAppWidget(id, views)
            }
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NowPlayingWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if(ids.isEmpty()) {
                return
            }
            val provider = NowPlayingWidgetProvider()
            provider.onUpdate(context, manager, ids)
        }

        private fun isWidgetTall(options: Bundle): Boolean {
            val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val rowSpan = options.getInt(OPTION_SEM_ROW_SPAN, 0)
            return isTallLayout(heightDp, rowSpan)
        }
    }
}
