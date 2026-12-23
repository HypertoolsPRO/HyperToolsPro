package io.github.hypertoolspro.xposed.hook.home

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import android.widget.TextView
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.data.IslandMaterialConfig
import io.github.hypertoolspro.compose.data.IslandMaterialType
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.xposed.hook.SystemUI.LiqudGlass.LiquidGlassEdgeHighlight
import io.github.hypertoolspro.xposed.hook.SystemUI.LiqudGlass.LiquidGlassEdgeState
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import org.json.JSONObject
import java.lang.ref.WeakReference
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Real-time liquid glass for the desktop pet widget.
 *
 * The home launcher owns the widget views, so a widget's RemoteViews cannot use
 * the SystemUI LiquidGlassDrawable directly. This module hook decorates the
 * inflated card views inside com.miui.home. The glass backdrop is rendered from
 * the current system wallpaper crop with the module's liquid-glass lens and SDR
 * edge parameters; it is recomputed by HWUI as the card moves or the wallpaper
 * changes, instead of shipping a pre-rendered bitmap.
 */
object PetWidgetLiquidGlassHook {
    private const val TAG = "HyperTools[PetGlass]"
    private const val TARGET_PACKAGE = "io.github.hypertoolspro"
    private const val TARGET_PROVIDER = "io.github.hypertoolspro.pet.PetWidgetProvider"
    private const val KEY_MATERIAL_BIG = "pref_island_material_big_config"
    private const val KEY_MATERIAL_SMALL = "pref_island_material_small_config"
    private const val KEY_MATERIAL_SMALL_FOLLOW = "pref_island_material_small_follow_big"
    private const val KEY_GLASS_MASTER = "pref_glass_effects_enabled"
    private const val KEY_GLASS_HOME = "pref_pet_widget_glass_home"
    private const val KEY_GLASS_ASSISTANT = "pref_pet_widget_glass_assistant"
    private const val KEY_GLASS_BLUR = "pref_pet_widget_glass_blur"

    private val cardIds = intArrayOf(
        R.id.pet_widget_weather_card,
        R.id.pet_widget_calendar_card,
    )
    private val buttonIds = intArrayOf(
        R.id.pet_widget_feed,
        R.id.pet_widget_play,
        R.id.pet_widget_rest,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var initialized = false
    @Volatile private var context: WeakReference<Context>? = null

    fun init(module: XposedModule, param: PackageLoadedParam) {
        if (param.packageName != "com.miui.home") return
        if (initialized) return
        val method = runCatching {
            AppWidgetHostView::class.java.getMethod("updateAppWidget", RemoteViews::class.java)
        }.getOrNull() ?: return
        initialized = true
        runCatching {
            module.hook(method).setId("ht_pet_widget_live_glass").intercept { chain ->
                val result = chain.proceed()
                val host = chain.thisObject as? AppWidgetHostView
                if (host != null) {
                    host.post {
                        if (isPetWidget(host)) {
                            runCatching { decorate(host) }.onFailure {
                                Log.w(TAG, "live glass decoration failed", it)
                            }
                        }
                    }
                }
                result
            }
        }.onFailure {
            Log.w(TAG, "unable to hook AppWidgetHostView", it)
        }
        registerMaterialRefresh()
    }

    private fun isPetWidget(host: AppWidgetHostView): Boolean {
        val provider = runCatching { host.appWidgetInfo.provider }.getOrNull() ?: return false
        return provider.packageName == TARGET_PACKAGE && provider.className == TARGET_PROVIDER
    }

    private fun decorate(host: AppWidgetHostView) {
        val state = readGlassState(host) ?: return
        context = WeakReference(host.context.applicationContext)
        val scene = WallpaperScene.obtain(host.context) ?: return
        val spec = readSpec(state.blurLevel) ?: return
        val density = host.resources.displayMetrics.density
        val targets = ArrayList<Pair<View, Float>>(cardIds.size + buttonIds.size)
        for (id in cardIds) host.findViewById<View>(id)?.let { targets += it to 18f * density }
        for (id in buttonIds) host.findViewById<View>(id)?.let { targets += it to 14f * density }
        if (targets.isEmpty()) return
        for ((view, radius) in targets) {
            val background = runCatching {
                LiquidGlassBackground(view, scene, spec, radius)
            }.getOrNull() ?: continue
            view.background = background
        }
    }

    private data class WidgetGlassState(val blurLevel: Int)

    private fun readGlassState(host: AppWidgetHostView): WidgetGlassState? {
        val marker = host.findViewById<TextView>(R.id.pet_widget_glass_state)?.text?.toString()
        if (marker != null) {
            val parts = marker.split(':')
            if (parts.firstOrNull() != "1") return null
            val level = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 20) ?: return WidgetGlassState(10)
            return WidgetGlassState(level)
        }
        // Kept for widgets inflated from a layout that predates the state marker.
        val master = ConfigManager.getBoolean("pref_glass_effects_enabled", true)
        val enabled = ConfigManager.getBoolean("pref_pet_widget_glass_home", false) ||
            ConfigManager.getBoolean("pref_pet_widget_glass_assistant", false)
        if (!master || !enabled) return null
        val blur = ConfigManager.getInt("pref_pet_widget_glass_blur", 50).coerceIn(0, 100)
        return WidgetGlassState((blur / 5).coerceIn(0, 20))
    }

    private fun readSpec(blurLevel: Int): LiquidGlassSpec? {
        val material = readLiquidMaterial()
        return LiquidGlassSpec(
            edgeWidth = (material?.edgeThickness ?: 16).coerceIn(4, 40) / 100f,
            refraction = (material?.refraction ?: 16).coerceIn(0, 40) / 100f,
            depthEffect = (material?.depthEffect ?: 100).coerceIn(0, 100) / 100f,
            highlight = when {
                material == null -> 0.42f
                material.highlight -> material.reflectionStrength.coerceIn(0, 200) / 100f
                else -> 0f
            },
            shadow = (material?.darker ?: 14).coerceIn(0, 100) / 100f,
            lightDirection = (material?.lightDirection ?: 243).coerceIn(0, 359),
            dispersion = (material?.dispersion ?: 18).coerceIn(0, 100) / 100f,
            tintColor = parseColor(material?.blendColor ?: "#FFFFFF"),
            tintAlpha = (material?.blendOpacity ?: 13).coerceIn(0, 100),
            blurPercent = (blurLevel.coerceIn(0, 20) * 5),
        )
    }

    private fun readLiquidMaterial(): IslandMaterialConfig? {
        fun parse(raw: String): IslandMaterialConfig? {
            if (raw.isBlank()) return null
            return runCatching { IslandMaterialConfig.fromJson(JSONObject(raw)) }.getOrNull()
        }
        val big = parse(ConfigManager.getString(KEY_MATERIAL_BIG, ""))
        val small = parse(ConfigManager.getString(KEY_MATERIAL_SMALL, ""))
        val smallFollowsBig = ConfigManager.getBoolean(KEY_MATERIAL_SMALL_FOLLOW, true)
        val preferred = if (smallFollowsBig) (big ?: small) else (small ?: big)
        return listOfNotNull(preferred, big, small).firstOrNull {
            it.type == IslandMaterialType.LiquidGlass
        }
    }

    private fun parseColor(raw: String): Int = runCatching { Color.parseColor(raw) }.getOrDefault(Color.WHITE)

    private fun registerMaterialRefresh() {
        // Material changes do not normally rebuild the widget's RemoteViews.
        // Ask the provider for one refresh so the next decoration uses new data.
        val refresh = Runnable {
            val appContext = context?.get() ?: return@Runnable
            runCatching {
                val intent = android.content.Intent(
                    "io.github.hypertoolspro.pet.action.WIDGET_REFRESH",
                ).setComponent(
                    android.content.ComponentName(TARGET_PACKAGE, TARGET_PROVIDER),
                )
                appContext.sendBroadcast(intent)
            }.onFailure { Log.w(TAG, "unable to refresh pet widget", it) }
        }
        for (key in listOf(
            KEY_MATERIAL_BIG,
            KEY_MATERIAL_SMALL,
            KEY_MATERIAL_SMALL_FOLLOW,
            KEY_GLASS_MASTER,
            KEY_GLASS_HOME,
            KEY_GLASS_ASSISTANT,
            KEY_GLASS_BLUR,
        )) {
            runCatching {
                ConfigManager.addChangeListener(key) { mainHandler.post(refresh) }
            }.onFailure { Log.w(TAG, "unable to observe $key", it) }
        }
    }
}

private data class LiquidGlassSpec(
    val edgeWidth: Float,
    val refraction: Float,
    val depthEffect: Float,
    val highlight: Float,
    val shadow: Float,
    val lightDirection: Int,
    val dispersion: Float,
    val tintColor: Int,
    val tintAlpha: Int,
    val blurPercent: Int,
)

private class WallpaperScene private constructor(
    val bitmap: Bitmap,
    val screenWidth: Int,
    val screenHeight: Int,
) {
    companion object {
        private var cached: WallpaperScene? = null
        private var cachedId = -1

        @Synchronized
        fun obtain(context: Context): WallpaperScene? {
            val manager = WallpaperManager.getInstance(context)
            val id = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
            val size = screenSize(context)
            val existing = cached
            if (existing != null && existing.screenWidth == size.x && existing.screenHeight == size.y &&
                id >= 0 && id == cachedId
            ) {
                return existing
            }
            val wallpaper = loadWallpaper(context, manager, size.x, size.y) ?: return null
            val scene = WallpaperScene(wallpaper, size.x, size.y)
            cached = scene
            cachedId = id
            return scene
        }

        private fun screenSize(context: Context): Point {
            val point = Point()
            val display = context.display
            if (display != null) {
                runCatching { display.getRealSize(point) }
                if (point.x > 0 && point.y > 0) return point
            }
            val metrics = context.resources.displayMetrics
            point.set(metrics.widthPixels, metrics.heightPixels)
            return point
        }

        @SuppressLint("MissingPermission")
        private fun loadWallpaper(context: Context, manager: WallpaperManager, width: Int, height: Int): Bitmap? {
            val drawable = runCatching { manager.getDrawable() }.getOrNull()
            if (drawable != null) {
                runCatching { renderDrawable(drawable, width, height) }.getOrNull()?.let { return it }
            }
            val file = runCatching {
                manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull() ?: return null
            return runCatching {
                file.use { descriptor ->
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = 2
                    }
                    BitmapFactory.decodeFileDescriptor(descriptor.fileDescriptor, null, options)
                }
            }.getOrNull()?.let { renderBitmap(it, width, height) }
        }

        private fun renderDrawable(drawable: Drawable, width: Int, height: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)
            val srcWidth = drawable.intrinsicWidth
            val srcHeight = drawable.intrinsicHeight
            if (srcWidth > 0 && srcHeight > 0) {
                val scale = max(width.toFloat() / srcWidth, height.toFloat() / srcHeight)
                val drawWidth = (srcWidth * scale).roundToInt().coerceAtLeast(width)
                val drawHeight = (srcHeight * scale).roundToInt().coerceAtLeast(height)
                val left = (width - drawWidth) / 2
                val top = (height - drawHeight) / 2
                drawable.setBounds(left, top, left + drawWidth, top + drawHeight)
            } else {
                drawable.setBounds(0, 0, width, height)
            }
            drawable.draw(canvas)
            return bitmap
        }

        private fun renderBitmap(source: Bitmap, width: Int, height: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)
            val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
            val drawWidth = (source.width * scale).roundToInt().coerceAtLeast(width)
            val drawHeight = (source.height * scale).roundToInt().coerceAtLeast(height)
            val left = (width - drawWidth) / 2
            val top = (height - drawHeight) / 2
            canvas.drawBitmap(
                source,
                null,
                Rect(left, top, left + drawWidth, top + drawHeight),
                null,
            )
            return bitmap
        }
    }

}

private class LiquidGlassBackground(
    private val host: View,
    private val scene: WallpaperScene,
    private val spec: LiquidGlassSpec,
    private val radiusPx: Float,
) : Drawable() {
    private val density = host.resources.displayMetrics.density
    private val node = RenderNode("HyperToolsPetWidgetGlass")
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(
            (spec.tintAlpha * 255 / 100),
            Color.red(spec.tintColor),
            Color.green(spec.tintColor),
            Color.blue(spec.tintColor),
        )
    }
    private val clipPath = Path()
    private var edgeHighlight: LiquidGlassEdgeHighlight? =
        runCatching { LiquidGlassEdgeHighlight(host.context, host) }.getOrNull()
    private var nodeWidth = -1
    private var nodeHeight = -1
    private var nodeLeft = Int.MIN_VALUE
    private var nodeTop = Int.MIN_VALUE
    private var effectWidth = -1
    private var effectHeight = -1
    private var effect: RenderEffect? = null
    private var hasEffect = false
    private var drawableAlpha = 255

    override fun draw(canvas: Canvas) {
        val width = bounds.width()
        val height = bounds.height()
        if (width <= 0 || height <= 0) return
        val location = IntArray(2)
        host.getLocationOnScreen(location)
        if (nodeWidth != width || nodeHeight != height) {
            nodeWidth = width
            nodeHeight = height
            node.setPosition(0, 0, width, height)
            updateEffect(width, height)
        }
        if (nodeLeft != location[0] || nodeTop != location[1] || !node.hasDisplayList()) {
            nodeLeft = location[0]
            nodeTop = location[1]
            recordWallpaper(nodeLeft, nodeTop, width, height)
        }
        val save = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(
            bounds.left.toFloat(),
            bounds.top.toFloat(),
            bounds.right.toFloat(),
            bounds.bottom.toFloat(),
            radiusPx,
            radiusPx,
            Path.Direction.CW,
        )
        canvas.clipPath(clipPath)
        if (node.hasDisplayList()) {
            canvas.drawRenderNode(node)
        }
        if (Color.alpha(tintPaint.color) > 0) {
            canvas.drawRoundRect(
                bounds.left.toFloat(),
                bounds.top.toFloat(),
                bounds.right.toFloat(),
                bounds.bottom.toFloat(),
                radiusPx,
                radiusPx,
                tintPaint,
            )
        }
        drawEdge(canvas, width, height)
        canvas.restoreToCount(save)
    }

    private fun updateEffect(width: Int, height: Int) {
        if (effectWidth == width && effectHeight == height) return
        effectWidth = width
        effectHeight = height
        effect = runCatching {
            val minDimension = min(width, height).toFloat().coerceAtLeast(1f)
            val refractionHeight = (minDimension * spec.edgeWidth * 1.25f).coerceAtLeast(1f)
            val refractionAmount = -minDimension * spec.refraction * 2f
            val shader = if (spec.dispersion > 0.0001f) {
                RuntimeShader(PET_WIDGET_LIQUID_REFRACTION_DISPERSION_SHADER)
            } else {
                RuntimeShader(PET_WIDGET_LIQUID_REFRACTION_SHADER)
            }
            shader.setFloatUniform("size", width.toFloat(), height.toFloat())
            shader.setFloatUniform("offset", 0f, 0f)
            shader.setFloatUniform("cornerRadii", radiusPx, radiusPx, radiusPx, radiusPx)
            shader.setFloatUniform("refractionHeight", refractionHeight)
            shader.setFloatUniform("refractionAmount", refractionAmount)
            shader.setFloatUniform("depthEffect", spec.depthEffect)
            if (spec.dispersion > 0.0001f) {
                shader.setFloatUniform("chromaticAberration", spec.dispersion * 0.12f)
            }
            val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
            val sigmaPx = density * (spec.blurPercent.coerceIn(0, 100) / 100f) * 12f
            if (sigmaPx <= 0.5f) {
                lens
            } else {
                val radius = (sigmaPx - 0.5f) / 0.57735f
                val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                RenderEffect.createChainEffect(lens, blur)
            }
        }.getOrNull()
        hasEffect = effect != null
        node.setRenderEffect(effect)
    }

    private fun recordWallpaper(left: Int, top: Int, width: Int, height: Int) {
        val canvas = node.beginRecording(width, height)
        try {
            val bitmap = scene.bitmap
            val sourceLeft = left.coerceIn(0, max(0, bitmap.width - 1))
            val sourceTop = top.coerceIn(0, max(0, bitmap.height - 1))
            val sourceRight = (left + width).coerceIn(sourceLeft + 1, bitmap.width)
            val sourceBottom = (top + height).coerceIn(sourceTop + 1, bitmap.height)
            val destinationLeft = sourceLeft - left
            val destinationTop = sourceTop - top
            val destinationRight = destinationLeft + (sourceRight - sourceLeft)
            val destinationBottom = destinationTop + (sourceBottom - sourceTop)
            canvas.drawBitmap(
                bitmap,
                Rect(sourceLeft, sourceTop, sourceRight, sourceBottom),
                Rect(destinationLeft, destinationTop, destinationRight, destinationBottom),
                null,
            )
        } finally {
            node.endRecording()
        }
    }

    private fun drawEdge(canvas: Canvas, width: Int, height: Int) {
        val highlight = edgeHighlight ?: return
        runCatching {
            val angle = Math.toRadians(spec.lightDirection.toDouble())
            highlight.draw(
                canvas,
                LiquidGlassEdgeState(
                    bounds = RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    cornerRadius = radiusPx,
                    lightX = cos(angle).toFloat(),
                    lightY = sin(angle).toFloat(),
                    edgeWidth = (height * spec.edgeWidth).coerceAtLeast(1f),
                    highlight = spec.highlight * drawableAlpha / 255f,
                    shadow = spec.shadow * drawableAlpha / 255f,
                    // Refraction is already applied by the backdrop lens shader.
                    refraction = 0f,
                    dispersion = spec.dispersion,
                    hdrEnabled = false,
                ),
            )
        }.onFailure { Log.w("HyperTools[PetGlass]", "edge drawing failed", it) }
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha.coerceIn(0, 255)
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setBounds(left: Int, top: Int, right: Int, bottom: Int) {
        super.setBounds(left, top, right, bottom)
        nodeLeft = Int.MIN_VALUE
        nodeTop = Int.MIN_VALUE
        invalidateSelf()
    }
}
