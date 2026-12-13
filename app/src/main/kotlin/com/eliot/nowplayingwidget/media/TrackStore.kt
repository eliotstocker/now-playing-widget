package com.eliot.nowplayingwidget.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.eliot.nowplayingwidget.widget.ArtShape
import com.eliot.nowplayingwidget.widget.DEFAULT_ART_SIZE_SCALE
import com.eliot.nowplayingwidget.widget.DEFAULT_PROGRESS_HEIGHT_DP
import com.eliot.nowplayingwidget.widget.DEFAULT_TEXT_SIZE_SCALE
import com.eliot.nowplayingwidget.widget.resolveProgressHeightDp
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object TrackStore {
    private const val PREFS_NAME = "now_playing_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_PACKAGE = "package"
    private const val KEY_PLAYING = "is_playing"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_TEXT_TONE = "text_tone"
    private const val KEY_WALLPAPER_THRESHOLD = "wallpaper_threshold"
    private const val KEY_TEXT_SIZE_SCALE = "text_size_scale"
    private const val KEY_ART_SIZE_SCALE = "art_size_scale"
    private const val KEY_PROGRESS_HEIGHT_DP = "progress_height_dp"
    private const val KEY_ART_SHAPE = "art_shape"
    private const val KEY_CONTROL_COLOR_MODE = "control_color_mode"
    private const val KEY_SESSION_PACKAGES = "session_packages"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_POSITION_MS = "position_ms"
    private const val ART_FILE_NAME = "last_art_src.png"
    private const val ART_SIZE_PX = 256
    private const val COLLAPSED_ART_SIZE_PX = 144
    private const val APP_ICON_SIZE_PX = 48
    private const val MAX_SESSIONS = 4

    val stateFlow = MutableStateFlow(TrackState())
    val toneModeFlow = MutableStateFlow(TextToneMode.AUTO)
    val thresholdFlow = MutableStateFlow(DEFAULT_DARK_TEXT_THRESHOLD)
    val textSizeScaleFlow = MutableStateFlow(DEFAULT_TEXT_SIZE_SCALE)
    val artSizeScaleFlow = MutableStateFlow(DEFAULT_ART_SIZE_SCALE)
    val progressHeightDpFlow = MutableStateFlow(DEFAULT_PROGRESS_HEIGHT_DP)
    val artShapeFlow = MutableStateFlow(ArtShape.CIRCLE)
    val controlColorModeFlow = MutableStateFlow(ControlColorMode.ALBUM_ART)

    private var sourceArt: Bitmap? = null
    private var cachedArt: Bitmap? = null
    private var cachedGrayscaleArt: Bitmap? = null
    private var cachedShape: ArtShape? = null
    private var lastArtSignature: Long? = null

    private val sourceArtByPkg = mutableMapOf<String, Bitmap>()
    private val cachedArtByPkg = mutableMapOf<String, Bitmap>()
    private val cachedGrayByPkg = mutableMapOf<String, Bitmap>()
    private val cachedShapeByPkg = mutableMapOf<String, ArtShape>()
    private val artSignatureByPkg = mutableMapOf<String, Long>()
    private val cachedAppBadges = mutableMapOf<String, Bitmap>()
    private val placeholderCache = mutableMapOf<Pair<ArtShape, Boolean>, Bitmap>()

    fun load(context: Context): TrackState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val state = TrackState(
            title = prefs.getString(KEY_TITLE, "") ?: "",
            artist = prefs.getString(KEY_ARTIST, "") ?: "",
            packageName = prefs.getString(KEY_PACKAGE, "") ?: "",
            isPlaying = prefs.getBoolean(KEY_PLAYING, false),
            accentColor = prefs.getInt(KEY_ACCENT_COLOR, COLOR_WHITE),
            durationMs = prefs.getLong(KEY_DURATION_MS, 0L),
            positionMs = prefs.getLong(KEY_POSITION_MS, 0L)
        )
        stateFlow.value = state
        return state
    }

    fun loadToneMode(context: Context): TextToneMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TEXT_TONE, TextToneMode.AUTO.name) ?: TextToneMode.AUTO.name
        val mode = try {
            TextToneMode.valueOf(raw)
        } catch(_: IllegalArgumentException) {
            TextToneMode.AUTO
        }
        toneModeFlow.value = mode
        return mode
    }

    fun saveToneMode(context: Context, mode: TextToneMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TEXT_TONE, mode.name).apply()
        toneModeFlow.value = mode
    }

    fun loadWallpaperThreshold(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getFloat(KEY_WALLPAPER_THRESHOLD, DEFAULT_DARK_TEXT_THRESHOLD)
        val clamped = raw.coerceIn(0.05f, 0.95f)
        thresholdFlow.value = clamped
        return clamped
    }

    fun saveWallpaperThreshold(context: Context, threshold: Float) {
        val clamped = threshold.coerceIn(0.05f, 0.95f)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_WALLPAPER_THRESHOLD, clamped).apply()
        thresholdFlow.value = clamped
    }

    fun loadTextSizeScale(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getFloat(KEY_TEXT_SIZE_SCALE, DEFAULT_TEXT_SIZE_SCALE)
        val clamped = raw.coerceIn(0.75f, 1.60f)
        textSizeScaleFlow.value = clamped
        return clamped
    }

    fun saveTextSizeScale(context: Context, scale: Float) {
        val clamped = scale.coerceIn(0.75f, 1.60f)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_TEXT_SIZE_SCALE, clamped).apply()
        textSizeScaleFlow.value = clamped
    }

    fun loadArtSizeScale(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getFloat(KEY_ART_SIZE_SCALE, DEFAULT_ART_SIZE_SCALE)
        val clamped = raw.coerceIn(0.70f, 1.50f)
        artSizeScaleFlow.value = clamped
        return clamped
    }

    fun saveArtSizeScale(context: Context, scale: Float) {
        val clamped = scale.coerceIn(0.70f, 1.50f)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_ART_SIZE_SCALE, clamped).apply()
        artSizeScaleFlow.value = clamped
    }

    fun loadProgressHeightDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getInt(KEY_PROGRESS_HEIGHT_DP, DEFAULT_PROGRESS_HEIGHT_DP)
        val clamped = resolveProgressHeightDp(raw)
        progressHeightDpFlow.value = clamped
        return clamped
    }

    fun saveProgressHeightDp(context: Context, heightDp: Int) {
        val clamped = resolveProgressHeightDp(heightDp)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_PROGRESS_HEIGHT_DP, clamped).apply()
        progressHeightDpFlow.value = clamped
    }

    fun loadArtShape(context: Context): ArtShape {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ART_SHAPE, ArtShape.CIRCLE.name) ?: ArtShape.CIRCLE.name
        val shape = try {
            ArtShape.valueOf(raw)
        } catch(_: IllegalArgumentException) {
            ArtShape.CIRCLE
        }
        artShapeFlow.value = shape
        return shape
    }

    @Synchronized
    fun saveArtShape(context: Context, shape: ArtShape) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ART_SHAPE, shape.name).apply()
        artShapeFlow.value = shape
        //clear shaped caches so the unmasked source re-renders in the new shape immediately
        cachedArt = null
        cachedGrayscaleArt = null
        cachedShape = null
        cachedArtByPkg.clear()
        cachedGrayByPkg.clear()
        cachedShapeByPkg.clear()
    }

    fun loadControlColorMode(context: Context): ControlColorMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CONTROL_COLOR_MODE, ControlColorMode.ALBUM_ART.name)
            ?: ControlColorMode.ALBUM_ART.name
        val mode = try {
            ControlColorMode.valueOf(raw)
        } catch(_: IllegalArgumentException) {
            ControlColorMode.ALBUM_ART
        }
        controlColorModeFlow.value = mode
        return mode
    }

    fun saveControlColorMode(context: Context, mode: ControlColorMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CONTROL_COLOR_MODE, mode.name).apply()
        controlColorModeFlow.value = mode
    }

    fun saveSessionPackages(context: Context, packages: List<String>) {
        val cleaned = packages
            .filter { pkg -> pkg.isNotBlank() }
            .distinct()
            .take(MAX_SESSIONS)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SESSION_PACKAGES, cleaned.joinToString(",")).apply()
    }

    fun loadSessionPackages(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SESSION_PACKAGES, "") ?: ""
        val parsed = raw.split(',')
            .map { entry -> entry.trim() }
            .filter { entry -> entry.isNotBlank() }
            .distinct()
            .take(MAX_SESSIONS)
        if(parsed.isNotEmpty()) {
            return parsed
        }
        val fallback = load(context).packageName
        return if(fallback.isNotBlank()) listOf(fallback) else emptyList()
    }

    @Synchronized
    fun save(context: Context, state: TrackState, rawArt: Bitmap?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TITLE, state.title)
            .putString(KEY_ARTIST, state.artist)
            .putString(KEY_PACKAGE, state.packageName)
            .putBoolean(KEY_PLAYING, state.isPlaying)
            .putInt(KEY_ACCENT_COLOR, state.accentColor)
            .putLong(KEY_DURATION_MS, state.durationMs)
            .putLong(KEY_POSITION_MS, state.positionMs)
            .apply()
        stateFlow.value = state

        if(rawArt == null || rawArt.isRecycled) {
            return
        }
        val signature = artSignature(rawArt)
        if(signature == lastArtSignature && sourceArt != null) {
            return
        }
        val cropped = cropSquareSource(rawArt)
        sourceArt = cropped
        cachedArt = null
        cachedGrayscaleArt = null
        cachedShape = null
        lastArtSignature = signature
        writeBitmapFile(context, ART_FILE_NAME, cropped)
    }

    @Synchronized
    fun savePackageArt(context: Context, packageName: String, rawArt: Bitmap?) {
        if(packageName.isBlank() || rawArt == null || rawArt.isRecycled) {
            return
        }
        val signature = artSignature(rawArt)
        if(signature == artSignatureByPkg[packageName] && sourceArtByPkg[packageName] != null) {
            return
        }
        val cropped = cropSquareSource(rawArt)
        sourceArtByPkg[packageName] = cropped
        cachedArtByPkg.remove(packageName)
        cachedGrayByPkg.remove(packageName)
        cachedShapeByPkg.remove(packageName)
        artSignatureByPkg[packageName] = signature
        writeBitmapFile(context, packageArtFileName(packageName), cropped)
    }

    @Synchronized
    fun loadArt(context: Context): Bitmap? {
        val shape = loadArtShape(context)
        val inMemory = cachedArt
        if(inMemory != null && !inMemory.isRecycled && cachedShape == shape) {
            return inMemory
        }
        val src = loadPrimarySource(context) ?: return null
        val masked = applyShapeMask(src, shape)
        cachedArt = masked
        cachedGrayscaleArt = null
        cachedShape = shape
        return masked
    }

    @Synchronized
    fun loadGrayscaleArt(context: Context): Bitmap? {
        val shape = loadArtShape(context)
        val inMemory = cachedGrayscaleArt
        if(inMemory != null && !inMemory.isRecycled && cachedShape == shape) {
            return inMemory
        }
        val colorArt = loadArt(context) ?: return null
        val gray = toGrayscaleBitmap(colorArt, dimOverlay = true)
        cachedGrayscaleArt = gray
        return gray
    }

    @Synchronized
    fun loadGrayscaleArtForPackage(context: Context, packageName: String): Bitmap? {
        if(packageName.isBlank()) {
            return loadGrayscaleArt(context)
        }
        val shape = loadArtShape(context)
        val cachedGray = cachedGrayByPkg[packageName]
        if(cachedGray != null && !cachedGray.isRecycled && cachedShapeByPkg[packageName] == shape) {
            return cachedGray
        }
        val src = loadPackageSource(context, packageName)
        if(src != null) {
            val shapedColor = applyShapeMask(src, shape)
            val gray = toGrayscaleBitmap(shapedColor, dimOverlay = true)
            cachedArtByPkg[packageName] = shapedColor
            cachedGrayByPkg[packageName] = gray
            cachedShapeByPkg[packageName] = shape
            return gray
        }
        if(packageName == load(context).packageName) {
            return loadGrayscaleArt(context)
        }
        return null
    }

    @Synchronized
    fun loadPlaceholderArt(shape: ArtShape, dimmed: Boolean): Bitmap {
        val key = shape to dimmed
        val existing = placeholderCache[key]
        if(existing != null && !existing.isRecycled) {
            return existing
        }
        val size = ART_SIZE_PX
        val solid = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(solid)
        canvas.drawColor(if(dimmed) 0x7A000000 else 0x4D000000)
        val masked = applyShapeMask(solid, shape)
        solid.recycle()
        placeholderCache[key] = masked
        return masked
    }

    @Synchronized
    fun loadAppBadge(context: Context, packageName: String): Bitmap? {
        if(packageName.isBlank()) {
            return null
        }
        val cached = cachedAppBadges[packageName]
        if(cached != null && !cached.isRecycled) {
            return cached
        }
        val icon = try {
            context.packageManager.getApplicationIcon(packageName)
        } catch(_: Exception) {
            return null
        }
        val badge = renderCircularBadge(icon)
        cachedAppBadges[packageName] = badge
        return badge
    }

    private fun loadPrimarySource(context: Context): Bitmap? {
        val inMemory = sourceArt
        if(inMemory != null && !inMemory.isRecycled) {
            return inMemory
        }
        val decoded = readBitmapFile(context, ART_FILE_NAME) ?: return null
        sourceArt = decoded
        return decoded
    }

    private fun loadPackageSource(context: Context, packageName: String): Bitmap? {
        val inMemory = sourceArtByPkg[packageName]
        if(inMemory != null && !inMemory.isRecycled) {
            return inMemory
        }
        val decoded = readBitmapFile(context, packageArtFileName(packageName)) ?: return null
        sourceArtByPkg[packageName] = decoded
        return decoded
    }

    private fun cropSquareSource(raw: Bitmap): Bitmap {
        val target = ART_SIZE_PX
        val output = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val srcWidth = raw.width.coerceAtLeast(1)
        val srcHeight = raw.height.coerceAtLeast(1)
        val scale = target.toFloat() / min(srcWidth, srcHeight).toFloat()
        val dx = (target - srcWidth * scale) / 2f
        val dy = (target - srcHeight * scale) / 2f

        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
        }
        canvas.drawBitmap(raw, matrix, paint)
        return output
    }

    fun applyShapeMask(squareSource: Bitmap, shape: ArtShape): Bitmap {
        val size = squareSource.width.coerceAtLeast(1)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val shader = BitmapShader(squareSource, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
            isFilterBitmap = true
        }
        val fSize = size.toFloat()
        val rect = RectF(0f, 0f, fSize, fSize)

        when(shape) {
            ArtShape.CIRCLE -> {
                val radius = fSize / 2f
                canvas.drawCircle(radius, radius, radius, paint)
            }
            ArtShape.SQUIRCLE -> {
                val radius = fSize * 0.28f
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            ArtShape.SQUARE -> {
                val radius = fSize * 0.12f
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            ArtShape.COOKIE -> {
                canvas.drawPath(buildCookiePath(fSize), paint)
            }
        }
        return output
    }

    private fun buildCookiePath(size: Float): Path {
        val path = Path()
        val cx = size / 2f
        val cy = size / 2f
        val steps = 96
        for(i in 0 until steps) {
            val theta = (2.0 * PI * i) / steps
            val r = size * (0.455f + 0.045f * cos(8.0 * theta).toFloat())
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if(i == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        path.close()
        return path
    }

    private fun renderCircularBadge(icon: Drawable): Bitmap {
        val size = APP_ICON_SIZE_PX
        val innerSize = size - 4
        val raw = Bitmap.createBitmap(innerSize, innerSize, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)
        icon.setBounds(0, 0, innerSize, innerSize)
        icon.draw(rawCanvas)

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDD181818.toInt()
        }
        val outerRadius = size / 2f
        canvas.drawCircle(outerRadius, outerRadius, outerRadius, ringPaint)

        val matrix = Matrix().apply {
            postTranslate(2f, 2f)
        }
        val shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
            isFilterBitmap = true
        }
        canvas.drawCircle(outerRadius, outerRadius, innerSize / 2f, iconPaint)
        raw.recycle()
        return output
    }

    private fun toGrayscaleBitmap(source: Bitmap, dimOverlay: Boolean): Bitmap {
        val targetSize = min(source.width, COLLAPSED_ART_SIZE_PX).coerceAtLeast(1)
        val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
            isFilterBitmap = true
        }
        val dst = RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat())
        canvas.drawBitmap(source, null, dst, paint)
        if(dimOverlay) {
            val dimPaint = Paint().apply {
                color = 0x66000000
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
            canvas.drawRect(0f, 0f, targetSize.toFloat(), targetSize.toFloat(), dimPaint)
        }
        return output
    }

    private fun packageArtFileName(packageName: String): String {
        return "art_src_${packageName.hashCode().toUInt()}.png"
    }

    private fun readBitmapFile(context: Context, fileName: String): Bitmap? {
        val file = File(context.filesDir, fileName)
        if(!file.exists()) {
            return null
        }
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    private fun writeBitmapFile(context: Context, fileName: String, bitmap: Bitmap) {
        val file = File(context.filesDir, fileName)
        try {
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        } catch(_: Exception) {
            //ignore transient cache write failures
        }
    }

    private fun artSignature(bitmap: Bitmap): Long {
        val w = bitmap.width
        val h = bitmap.height
        if(w < 1 || h < 1) {
            return 0L
        }
        var hash = w.toLong() * 31L + h.toLong()
        for(i in 0 until 4) {
            val x = ((w - 1) * i) / 3
            for(j in 0 until 4) {
                val y = ((h - 1) * j) / 3
                hash = hash * 31L + bitmap.getPixel(x, y).toLong()
            }
        }
        return hash
    }
}
