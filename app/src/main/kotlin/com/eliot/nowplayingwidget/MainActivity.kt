package com.eliot.nowplayingwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eliot.nowplayingwidget.media.COLOR_WHITE
import com.eliot.nowplayingwidget.media.ControlColorMode
import com.eliot.nowplayingwidget.media.ExpressivePalette
import com.eliot.nowplayingwidget.media.MediaSessionHelper
import com.eliot.nowplayingwidget.media.TextToneMode
import com.eliot.nowplayingwidget.media.TrackState
import com.eliot.nowplayingwidget.media.TrackStore
import com.eliot.nowplayingwidget.media.WallpaperSnapshot
import com.eliot.nowplayingwidget.media.buildExpressivePalette
import com.eliot.nowplayingwidget.media.computeProgressPermille
import com.eliot.nowplayingwidget.media.inspectWallpaper
import com.eliot.nowplayingwidget.media.isSystemLightMode
import com.eliot.nowplayingwidget.media.isWallpaperBrightnessLight
import com.eliot.nowplayingwidget.media.loadMaterialYouPalette
import com.eliot.nowplayingwidget.media.shouldUseDarkText
import com.eliot.nowplayingwidget.media.tintArtistColor
import com.eliot.nowplayingwidget.media.tintTitleColor
import com.eliot.nowplayingwidget.ui.theme.NowPlayingWidgetTheme
import com.eliot.nowplayingwidget.widget.ArtShape
import com.eliot.nowplayingwidget.widget.MAX_PROGRESS_HEIGHT_DP
import com.eliot.nowplayingwidget.widget.MIN_PROGRESS_HEIGHT_DP
import com.eliot.nowplayingwidget.widget.NowPlayingWidgetProvider
import com.eliot.nowplayingwidget.widget.resolveArtSizeDp
import com.eliot.nowplayingwidget.widget.resolveArtistTextSp
import com.eliot.nowplayingwidget.widget.resolveBadgeSizeDp
import com.eliot.nowplayingwidget.widget.resolvePausedArtSizeDp
import com.eliot.nowplayingwidget.widget.resolvePlayIconSizeDp
import com.eliot.nowplayingwidget.widget.resolveProgressHeightDp
import com.eliot.nowplayingwidget.widget.resolveTallArtSizeDp
import com.eliot.nowplayingwidget.widget.resolveTitleTextSp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val isReconfigure = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        if(isReconfigure) {
            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultIntent)
        }

        setContent {
            NowPlayingWidgetTheme {
                SetupScreen(
                    isReconfigure = isReconfigure,
                    onDone = {
                        NowPlayingWidgetProvider.updateAll(this)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun SetupScreen(
    isReconfigure: Boolean,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAccess by remember {
        mutableStateOf(MediaSessionHelper.isNotificationAccessEnabled(context))
    }
    var wallpaperSnapshot by remember {
        mutableStateOf(inspectWallpaper(context))
    }
    var systemLight by remember {
        mutableStateOf(isSystemLightMode(context))
    }
    val trackState by TrackStore.stateFlow.collectAsStateWithLifecycle()
    val toneMode by TrackStore.toneModeFlow.collectAsStateWithLifecycle()
    val threshold by TrackStore.thresholdFlow.collectAsStateWithLifecycle()
    val textScale by TrackStore.textSizeScaleFlow.collectAsStateWithLifecycle()
    val artScale by TrackStore.artSizeScaleFlow.collectAsStateWithLifecycle()
    val progressHeightDp by TrackStore.progressHeightDpFlow.collectAsStateWithLifecycle()
    val artShape by TrackStore.artShapeFlow.collectAsStateWithLifecycle()
    val controlColorMode by TrackStore.controlColorModeFlow.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner, context) {
        val syncNow = {
            hasAccess = MediaSessionHelper.isNotificationAccessEnabled(context)
            wallpaperSnapshot = inspectWallpaper(context)
            systemLight = isSystemLightMode(context)
            TrackStore.loadToneMode(context)
            TrackStore.loadWallpaperThreshold(context)
            TrackStore.loadTextSizeScale(context)
            TrackStore.loadArtSizeScale(context)
            TrackStore.loadProgressHeightDp(context)
            TrackStore.loadArtShape(context)
            TrackStore.loadControlColorMode(context)
            MediaSessionHelper.syncFromSessions(context)
            NowPlayingWidgetProvider.updateAll(context)
        }
        syncNow()
        val observer = LifecycleEventObserver { _, event ->
            if(event == Lifecycle.Event.ON_RESUME) {
                syncNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }
    val canPinWidget = remember(appWidgetManager) { appWidgetManager.isRequestPinAppWidgetSupported }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Now Playing Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            if(!hasAccess) {
                NotificationAccessCard(hasAccess = false)
            }

            WidgetLivePreviewCard(
                trackState = trackState,
                toneMode = toneMode,
                wallpaperSnapshot = wallpaperSnapshot,
                threshold = threshold,
                systemLight = systemLight,
                textScale = textScale,
                artScale = artScale,
                progressHeightDp = progressHeightDp,
                artShape = artShape,
                controlColorMode = controlColorMode
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Text size: ${(textScale * 100f).roundToInt()}% (${resolveTitleTextSp(textScale).roundToInt()}sp)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = textScale,
                        onValueChange = { next ->
                            TrackStore.saveTextSizeScale(context, next)
                        },
                        onValueChangeFinished = {
                            NowPlayingWidgetProvider.updateAll(context)
                        },
                        valueRange = 0.75f..1.60f
                    )
                    Text(
                        text = "Album art size: ${(artScale * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = artScale,
                        onValueChange = { next ->
                            TrackStore.saveArtSizeScale(context, next)
                        },
                        onValueChangeFinished = {
                            NowPlayingWidgetProvider.updateAll(context)
                        },
                        valueRange = 0.70f..1.50f
                    )
                    Text(
                        text = "Progress bar height: ${progressHeightDp}dp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = progressHeightDp.toFloat(),
                        onValueChange = { next ->
                            TrackStore.saveProgressHeightDp(context, next.roundToInt())
                        },
                        onValueChangeFinished = {
                            NowPlayingWidgetProvider.updateAll(context)
                        },
                        valueRange = MIN_PROGRESS_HEIGHT_DP.toFloat()..MAX_PROGRESS_HEIGHT_DP.toFloat(),
                        steps = MAX_PROGRESS_HEIGHT_DP - MIN_PROGRESS_HEIGHT_DP - 1
                    )
                    Text(
                        text = "Album art shape",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OptionRow(
                        options = listOf(
                            ArtShape.CIRCLE to "Circle",
                            ArtShape.SQUIRCLE to "Squircle",
                            ArtShape.COOKIE to "Cookie",
                            ArtShape.SQUARE to "Square"
                        ),
                        selected = artShape,
                        spacing = 6.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) { shape ->
                        TrackStore.saveArtShape(context, shape)
                        NowPlayingWidgetProvider.updateAll(context)
                    }
                    Text(
                        text = "Button colors",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OptionRow(
                        options = listOf(
                            ControlColorMode.ALBUM_ART to "Album Art",
                            ControlColorMode.MATERIAL_YOU to "Material You"
                        ),
                        selected = controlColorMode
                    ) { mode ->
                        TrackStore.saveControlColorMode(context, mode)
                        NowPlayingWidgetProvider.updateAll(context)
                    }
                    val lum = wallpaperSnapshot.luminance
                    val readoutText = if(lum != null) {
                        val pct = (lum * 100f).roundToInt()
                        val autoDark = isWallpaperBrightnessLight(
                            lum,
                            wallpaperSnapshot.supportsDarkTextHint,
                            threshold,
                            systemLight
                        )
                        "Wallpaper brightness: $pct% (${if(autoDark) "Dark text" else "Light text"})"
                    } else {
                        val fallbackLabel = if(systemLight) "Light mode (Dark text)" else "Dark mode (Light text)"
                        "Live wallpaper doesn't report brightness. Auto follows system $fallbackLabel."
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = readoutText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if(wallpaperSnapshot.swatchColors.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for(argb in wallpaperSnapshot.swatchColors) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Auto follows wallpaper brightness. Use Light or Dark to lock one style.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OptionRow(
                        options = listOf(
                            TextToneMode.AUTO to "Auto",
                            TextToneMode.LIGHT_TEXT to "Light",
                            TextToneMode.DARK_TEXT to "Dark"
                        ),
                        selected = toneMode
                    ) { mode ->
                        TrackStore.saveToneMode(context, mode)
                        NowPlayingWidgetProvider.updateAll(context)
                    }
                    if(toneMode == TextToneMode.AUTO && lum != null) {
                        Text(
                            text = "Switch to dark text above: ${(threshold * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = threshold,
                            onValueChange = { next ->
                                TrackStore.saveWallpaperThreshold(context, next)
                            },
                            onValueChangeFinished = {
                                NowPlayingWidgetProvider.updateAll(context)
                            },
                            valueRange = 0.05f..0.95f
                        )
                    }
                }
            }

            if(hasAccess) {
                NotificationAccessCard(hasAccess = true)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Home Screen Widget",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Drag the edges on your home screen to resize between compact, medium, and full controls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if(isReconfigure) {
                        Button(onClick = onDone) {
                            Text("Done")
                        }
                    } else if(canPinWidget) {
                        Button(
                            onClick = {
                                val provider = ComponentName(
                                    context,
                                    NowPlayingWidgetProvider::class.java
                                )
                                appWidgetManager.requestPinAppWidget(provider, null, null)
                            }
                        ) {
                            Text("Add Widget")
                        }
                    }
                }
            }
        }
    }
}

private enum class PreviewMode {
    ONE_ROW,
    TWO_ROW,
    PAUSED
}

@Composable
private fun WidgetLivePreviewCard(
    trackState: TrackState,
    toneMode: TextToneMode,
    wallpaperSnapshot: WallpaperSnapshot,
    threshold: Float,
    systemLight: Boolean,
    textScale: Float,
    artScale: Float,
    progressHeightDp: Int,
    artShape: ArtShape,
    controlColorMode: ControlColorMode
) {
    val context = LocalContext.current
    var previewMode by remember { mutableStateOf(PreviewMode.ONE_ROW) }

    val wallpaperIsLight = isWallpaperBrightnessLight(
        wallpaperSnapshot.luminance,
        wallpaperSnapshot.supportsDarkTextHint,
        threshold,
        systemLight
    )
    val useDarkText = shouldUseDarkText(toneMode, wallpaperIsLight)
    val artSizeDp = when(previewMode) {
        PreviewMode.ONE_ROW -> resolveArtSizeDp(0, artScale)
        PreviewMode.TWO_ROW -> resolveTallArtSizeDp(200, artScale)
        PreviewMode.PAUSED -> resolvePausedArtSizeDp(artScale)
    }
    val badgeSizeDp = resolveBadgeSizeDp(artSizeDp)
    val playIconSizeDp = resolvePlayIconSizeDp(artSizeDp)

    val palette = when(controlColorMode) {
        ControlColorMode.ALBUM_ART -> buildExpressivePalette(trackState.accentColor, useDarkText)
        ControlColorMode.MATERIAL_YOU -> loadMaterialYouPalette(
            context,
            trackState.accentColor,
            useDarkText
        )
    }

    val stageColors = if(useDarkText) {
        listOf(Color(0xFFDCE8F8), Color(0xFFB9D2F2))
    } else {
        listOf(Color(0xFF1A2230), Color(0xFF293548))
    }
    val textShadow = Shadow(
        color = Color(if(useDarkText) 0x80FFFFFF else 0xB3000000),
        offset = Offset(0f, 1f),
        blurRadius = 3f
    )
    val minStageHeightDp = if(previewMode == PreviewMode.TWO_ROW) {
        (artSizeDp + 28).coerceAtLeast(148)
    } else {
        (artSizeDp + 24).coerceAtLeast(84)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Preview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OptionRow(
                    options = listOf(
                        PreviewMode.ONE_ROW to "1-Row",
                        PreviewMode.TWO_ROW to "2-Row",
                        PreviewMode.PAUSED to "Paused"
                    ),
                    selected = previewMode,
                    spacing = 5.dp,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)
                ) { mode ->
                    previewMode = mode
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minStageHeightDp.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(stageColors))
                    .padding(12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if(previewMode != PreviewMode.PAUSED) {
                    val artBitmap = remember(artShape, trackState.title, trackState.packageName) {
                        TrackStore.loadArt(context)
                            ?: TrackStore.loadPlaceholderArt(artShape, dimmed = false)
                    }
                    val badgeBitmap = remember(trackState.packageName) {
                        TrackStore.loadAppBadge(context, trackState.packageName)
                    }
                    val containerPad = if(previewMode == PreviewMode.TWO_ROW) 4 else 2

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size((artSizeDp + containerPad).dp)) {
                            Image(
                                bitmap = artBitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(artSizeDp.dp)
                                    .align(Alignment.TopStart)
                            )
                            if(badgeBitmap != null) {
                                Image(
                                    bitmap = badgeBitmap.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(badgeSizeDp.dp)
                                        .align(Alignment.BottomEnd)
                                )
                            }
                        }

                        if(previewMode == PreviewMode.ONE_ROW) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 10.dp, end = 8.dp)
                            ) {
                                Text(
                                    text = trackState.title.ifBlank { "Now Playing" },
                                    color = Color(tintTitleColor(trackState.accentColor, useDarkText)),
                                    fontSize = resolveTitleTextSp(textScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = textShadow)
                                )
                                Text(
                                    text = trackState.artist.ifBlank { "Sample Artist" },
                                    color = Color(tintArtistColor(trackState.accentColor, useDarkText)),
                                    fontSize = resolveArtistTextSp(textScale).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = textShadow)
                                )
                            }
                            PreviewExpressiveControls(
                                palette = palette,
                                secondarySize = 34.dp,
                                primarySize = 42.dp,
                                secondaryIconSize = 20.dp,
                                primaryIconSize = 24.dp,
                                spacing = 8.dp
                            )
                        } else {
                            val permille = computeProgressPermille(
                                trackState,
                                SystemClock.elapsedRealtime()
                            )
                            val progressFraction = if(permille >= 0) permille / 1000f else 0.42f
                            val trackBg = Color(palette.progressTrackBg)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp, end = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = trackState.title.ifBlank { "Now Playing" },
                                    color = Color(tintTitleColor(trackState.accentColor, useDarkText)),
                                    fontSize = resolveTitleTextSp(textScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    style = TextStyle(shadow = textShadow)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = trackState.artist.ifBlank { "Sample Artist" },
                                    color = Color(tintArtistColor(trackState.accentColor, useDarkText)),
                                    fontSize = resolveArtistTextSp(textScale).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    style = TextStyle(shadow = textShadow)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                PreviewExpressiveControls(
                                    palette = palette,
                                    secondarySize = 38.dp,
                                    primarySize = 48.dp,
                                    secondaryIconSize = 22.dp,
                                    primaryIconSize = 26.dp,
                                    spacing = 16.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(resolveProgressHeightDp(progressHeightDp).dp)
                                        .clip(CircleShape)
                                        .background(trackBg)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(Color(palette.primaryBg))
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val packages = remember(trackState.packageName, artShape) {
                        TrackStore.loadSessionPackages(context)
                            .ifEmpty { listOf(trackState.packageName) }
                            .take(4)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for(pkg in packages) {
                            val grayBitmap = remember(pkg, artShape) {
                                TrackStore.loadGrayscaleArtForPackage(context, pkg)
                                    ?: TrackStore.loadGrayscaleArt(context)
                                    ?: TrackStore.loadPlaceholderArt(artShape, dimmed = true)
                            }
                            val badgeBitmap = remember(pkg) {
                                TrackStore.loadAppBadge(context, pkg)
                            }
                            Box(modifier = Modifier.size((artSizeDp + 2).dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(artSizeDp.dp)
                                        .align(Alignment.TopStart),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = grayBitmap.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Image(
                                        painter = painterResource(R.drawable.ic_play),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(Color(COLOR_WHITE)),
                                        modifier = Modifier.size(playIconSizeDp.dp)
                                    )
                                }
                                if(badgeBitmap != null) {
                                    Image(
                                        bitmap = badgeBitmap.asImageBitmap(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(badgeSizeDp.dp)
                                            .align(Alignment.BottomEnd)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewExpressiveControls(
    palette: ExpressivePalette,
    secondarySize: Dp,
    primarySize: Dp,
    secondaryIconSize: Dp,
    primaryIconSize: Dp,
    spacing: Dp
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(secondarySize)
                .clip(CircleShape)
                .background(Color(palette.secondaryBg)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color(palette.secondaryIcon)),
                modifier = Modifier.size(secondaryIconSize)
            )
        }
        Box(
            modifier = Modifier
                .size(primarySize)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(palette.primaryBg)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_pause),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color(palette.primaryIcon)),
                modifier = Modifier.size(primaryIconSize)
            )
        }
        Box(
            modifier = Modifier
                .size(secondarySize)
                .clip(CircleShape)
                .background(Color(palette.secondaryBg)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color(palette.secondaryIcon)),
                modifier = Modifier.size(secondaryIconSize)
            )
        }
    }
}

@Composable
private fun NotificationAccessCard(hasAccess: Boolean) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if(hasAccess) "Notification Access: Enabled" else "Notification Access: Needed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if(hasAccess) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
            Text(
                text = "Required so the widget can read active media sessions and album art.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "If restricted on Android 13+, open App Info, tap the 3-dot menu, and allow restricted settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        )
                    }
                ) {
                    Text(if(hasAccess) "Listener Settings" else "Grant Access")
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                ) {
                    Text("App Info")
                }
            }
        }
    }
}

@Composable
private fun <T> OptionRow(
    options: List<Pair<T, String>>,
    selected: T,
    spacing: Dp = 8.dp,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    onSelect: (T) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
        for((value, label) in options) {
            if(selected == value) {
                Button(onClick = { onSelect(value) }, contentPadding = contentPadding) {
                    Text(label)
                }
            } else {
                OutlinedButton(onClick = { onSelect(value) }, contentPadding = contentPadding) {
                    Text(label)
                }
            }
        }
    }
}
