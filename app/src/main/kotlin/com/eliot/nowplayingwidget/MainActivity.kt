package com.eliot.nowplayingwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import com.eliot.nowplayingwidget.media.MediaSessionHelper
import com.eliot.nowplayingwidget.media.TextToneMode
import com.eliot.nowplayingwidget.media.TrackState
import com.eliot.nowplayingwidget.media.TrackStore
import com.eliot.nowplayingwidget.media.WallpaperSnapshot
import com.eliot.nowplayingwidget.media.buildExpressivePalette
import com.eliot.nowplayingwidget.media.inspectWallpaper
import com.eliot.nowplayingwidget.media.isSystemLightMode
import com.eliot.nowplayingwidget.media.isWallpaperBrightnessLight
import com.eliot.nowplayingwidget.media.loadMaterialYouPalette
import com.eliot.nowplayingwidget.media.shouldUseDarkText
import com.eliot.nowplayingwidget.media.tintArtistColor
import com.eliot.nowplayingwidget.media.tintTitleColor
import com.eliot.nowplayingwidget.ui.theme.NowPlayingWidgetTheme
import com.eliot.nowplayingwidget.widget.ArtShape
import com.eliot.nowplayingwidget.widget.NowPlayingWidgetProvider
import com.eliot.nowplayingwidget.widget.resolveArtSizeDp
import com.eliot.nowplayingwidget.widget.resolveArtistTextSp
import com.eliot.nowplayingwidget.widget.resolveBadgeSizeDp
import com.eliot.nowplayingwidget.widget.resolvePlayIconSizeDp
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

@Composable
private fun WidgetLivePreviewCard(
    trackState: TrackState,
    toneMode: TextToneMode,
    wallpaperSnapshot: WallpaperSnapshot,
    threshold: Float,
    systemLight: Boolean,
    textScale: Float,
    artScale: Float,
    artShape: ArtShape,
    controlColorMode: ControlColorMode
) {
    val context = LocalContext.current
    var previewPaused by remember { mutableStateOf(false) }

    val wallpaperIsLight = isWallpaperBrightnessLight(
        wallpaperSnapshot.luminance,
        wallpaperSnapshot.supportsDarkTextHint,
        threshold,
        systemLight
    )
    val useDarkText = shouldUseDarkText(toneMode, wallpaperIsLight)
    val artSizeDp = resolveArtSizeDp(0, artScale)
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
                    options = listOf(false to "Playing", true to "Paused"),
                    selected = previewPaused,
                    spacing = 6.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) { paused ->
                    previewPaused = paused
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = (artSizeDp + 24).coerceAtLeast(84).dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(stageColors))
                    .padding(12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if(!previewPaused) {
                    val artBitmap = remember(artShape, trackState.title, trackState.packageName) {
                        TrackStore.loadArt(context)
                            ?: TrackStore.loadPlaceholderArt(artShape, dimmed = false)
                    }
                    val badgeBitmap = remember(trackState.packageName) {
                        TrackStore.loadAppBadge(context, trackState.packageName)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size((artSizeDp + 2).dp)) {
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

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(palette.secondaryBg)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_skip_previous),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(Color(palette.secondaryIcon)),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(palette.primaryBg)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_pause),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(Color(palette.primaryIcon)),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(palette.secondaryBg)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_skip_next),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(Color(palette.secondaryIcon)),
                                    modifier = Modifier.size(20.dp)
                                )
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
