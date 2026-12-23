package io.github.hypertoolspro.pet

import android.app.PendingIntent
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import io.github.hypertoolspro.MainActivity
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.theme.PREF_GLASS_EFFECTS_ENABLED
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_ASSISTANT
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_HOME
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Second 4x2 pet widget with a larger pet portrait, a big stacked clock,
 * pet status on the right, and feed/play/rest buttons.
 *
 * It is a separate AppWidgetProvider so both layouts can coexist and are
 * independently selectable in the launcher's widget picker.
 */
class PetWidgetLargeProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        val pending = goAsync()
        executor.execute {
            try {
                updateAll(app)
            } catch (error: Throwable) {
                Log.w(TAG, "Large pet widget update failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_WALLPAPER_CHANGED ||
            action == Intent.ACTION_LOCALE_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == ACTION_REFRESH ||
            action == ACTION_CARE_FEED ||
            action == ACTION_CARE_PLAY ||
            action == ACTION_CARE_REST
        ) {
            val app = context.applicationContext
            val pending = goAsync()
            executor.execute {
                try {
                    handle(app, action)
                } catch (error: Throwable) {
                    Log.w(TAG, "Large pet widget update failed", error)
                } finally {
                    pending.finish()
                }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        synchronized(thumbnailLock) {
            cachedThumbnailId = null
            cachedThumbnailRevision = -1L
            cachedThumbnail = null
        }
        super.onDisabled(context)
    }

    private fun handle(context: Context, action: String?) {
        when (action) {
            ACTION_CARE_FEED -> care(context, CatCare.Feed)
            ACTION_CARE_PLAY -> care(context, CatCare.Play)
            ACTION_CARE_REST -> care(context, CatCare.Rest)
            else -> updateAll(context)
        }
    }

    private fun care(context: Context, action: CatCare) {
        val prefs = FlutterPrefsRepository(context)
        val id = prefs.getString(CatDenSettings.MODEL_ID)
        if (!isPetModelId(id)) return
        val result = CatDenStore(context, id).care(action) ?: return
        if (result.feedback != PetCareFeedback.Success) return
        val showOnIsland = prefs.getBoolean(CatDenSettings.SHOW_ON_ISLAND, CatDenSettings.SHOW_ON_ISLAND_DEFAULT)
        val expandable = prefs.getBoolean(CatDenSettings.EXPANDABLE, CatDenSettings.EXPANDABLE_DEFAULT)
        val separate = CatDenSettings.displayMode(prefs.getString(CatDenSettings.DISPLAY_MODE)) == CatDenSettings.SEPARATE
        if (showOnIsland && expandable && separate) {
            PetIslandNotification.refresh(context, action, result.feedback)
        }
    }

    private fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, PetWidgetLargeProvider::class.java))
        if (ids.isEmpty()) return
        val prefs = FlutterPrefsRepository(context)
        val glassEnabled = prefs.getBoolean(PREF_GLASS_EFFECTS_ENABLED, true)
        val homeGlass = prefs.getBoolean(PREF_PET_WIDGET_GLASS_HOME, false)
        val assistantGlass = prefs.getBoolean(PREF_PET_WIDGET_GLASS_ASSISTANT, false)
        val widgetGlass = homeGlass || assistantGlass
        val blurLevel = PET_WIDGET_FIXED_GLASS_LEVEL
        val cache = HashMap<Boolean, RemoteViews>()
        for (widgetId in ids) {
            val glass = glassEnabled && widgetGlass
            val views = cache.getOrPut(glass) { buildViews(context, glass, blurLevel) }
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildViews(context: Context, glass: Boolean, blurLevel: Int): RemoteViews {
        val app = context.applicationContext
        val views = RemoteViews(app.packageName, R.layout.pet_widget_large)
        val prefs = FlutterPrefsRepository(app)
        val id = prefs.getString(CatDenSettings.MODEL_ID)
        val state = if (isPetModelId(id)) CatDenStore(app, id).read() else null
        val model = if (state != null && isPetModelId(id)) PetModelStore(app).model(id) else null
        val title = app.getString(R.string.cat_den_title)
        val displayName = if (state == null) {
            title
        } else {
            state.nickname?.takeIf(String::isNotBlank) ?: model?.name?.takeIf(String::isNotBlank) ?: title
        }
        val active = prefs.getBoolean(CatDenSettings.WIDGET_ACTIVE, CatDenSettings.WIDGET_ACTIVE_DEFAULT)
        val frames = if (active && state != null && model != null && isPetModelId(id)) {
            PetWidgetFrameCache.frames(app, id)
        } else {
            emptyList()
        }
        var hasPetImage = false
        if (frames.isNotEmpty()) {
            hasPetImage = true
            val count = minOf(frames.size, FRAME_IDS.size)
            for (index in 0 until count) {
                views.setImageViewBitmap(FRAME_IDS[index], frames[index])
            }
            views.setOnClickPendingIntent(R.id.pet_widget_flipper, openAppIntent(app))
            views.setViewVisibility(R.id.pet_widget_flipper, View.VISIBLE)
            views.setViewVisibility(R.id.pet_widget_image, View.GONE)
            views.setContentDescription(R.id.pet_widget_flipper, displayName)
        } else {
            val thumbnail = if (state != null && isPetModelId(id)) largeThumbnail(app, id) else null
            views.setViewVisibility(R.id.pet_widget_flipper, View.GONE)
            views.setViewVisibility(R.id.pet_widget_image, View.VISIBLE)
            if (thumbnail != null) {
                hasPetImage = true
                views.setImageViewBitmap(R.id.pet_widget_image, thumbnail)
            } else {
                views.setImageViewResource(R.id.pet_widget_image, R.drawable.ic_pet_widget_placeholder)
            }
            views.setContentDescription(R.id.pet_widget_image, displayName)
        }
        views.setTextViewText(R.id.pet_widget_large_date, dateLabel())
        views.setTextViewText(R.id.pet_widget_name, displayName)
        views.setTextViewText(
            R.id.pet_widget_stats,
            if (state == null) {
                app.getString(R.string.pet_widget_empty)
            } else {
                app.getString(
                    R.string.pet_widget_large_status,
                    state.fullness,
                    state.mood,
                    state.energy,
                    state.affection,
                )
            },
        )
        views.setViewVisibility(R.id.pet_widget_actions, if (state == null) View.GONE else View.VISIBLE)
        views.setOnClickPendingIntent(R.id.pet_widget_root, openAppIntent(app))
        if (state != null) {
            views.setTextViewText(R.id.pet_widget_feed, app.getString(R.string.cat_den_feed))
            views.setTextViewText(R.id.pet_widget_play, app.getString(R.string.cat_den_play))
            views.setTextViewText(R.id.pet_widget_rest, app.getString(R.string.pet_care_rest))
            views.setOnClickPendingIntent(R.id.pet_widget_feed, careIntent(app, ACTION_CARE_FEED, REQUEST_FEED))
            views.setOnClickPendingIntent(R.id.pet_widget_play, careIntent(app, ACTION_CARE_PLAY, REQUEST_PLAY))
            views.setOnClickPendingIntent(R.id.pet_widget_rest, careIntent(app, ACTION_CARE_REST, REQUEST_REST))
        }
        applyStyle(app, views, glass, hasPetImage, blurLevel)
        return views
    }

    private fun applyStyle(
        app: Context,
        views: RemoteViews,
        glass: Boolean,
        hasPetImage: Boolean,
        blurLevel: Int,
    ) {
        val light = isLightWallpaper(app)
        val darkIcons = light
        val level = blurLevel.coerceIn(0, PET_WIDGET_GLASS_LEVEL_COUNT - 1)
        val card = when {
            !glass -> if (light) {
                R.drawable.pet_widget_dashboard_card_light
            } else {
                R.drawable.pet_widget_dashboard_card
            }
            light -> PET_WIDGET_GLASS_CARD_LIGHT[level]
            else -> PET_WIDGET_GLASS_CARD_DARK[level]
        }
        val button = when {
            !glass -> if (light) {
                R.drawable.pet_widget_action_button_light
            } else {
                R.drawable.pet_widget_action_button
            }
            light -> PET_WIDGET_GLASS_BUTTON_LIGHT[level]
            else -> PET_WIDGET_GLASS_BUTTON_DARK[level]
        }
        views.setTextViewText(R.id.pet_widget_glass_state, "${if (glass) 1 else 0}:$level")
        views.setInt(R.id.pet_widget_root, "setBackgroundResource", android.R.color.transparent)
        views.setInt(R.id.pet_widget_large_card, "setBackgroundResource", card)
        val actionIds = intArrayOf(
            R.id.pet_widget_feed,
            R.id.pet_widget_play,
            R.id.pet_widget_rest,
        )
        for (actionId in actionIds) {
            views.setInt(actionId, "setBackgroundResource", button)
        }

        val name = if (light) 0xFF14202E.toInt() else 0xFFF3F8FF.toInt()
        val secondary = if (light) 0xFF42526B.toInt() else 0xFFD3DDEA.toInt()
        val date = if (light) 0xFF334155.toInt() else 0xFFE8F0F8.toInt()
        val time = if (light) 0xFF14202E.toInt() else 0xFFFFFFFF.toInt()
        val action = if (light) 0xFF1F2937.toInt() else 0xFFEFF5FA.toInt()
        views.setTextColor(R.id.pet_widget_name, name)
        views.setTextColor(R.id.pet_widget_stats, secondary)
        views.setTextColor(R.id.pet_widget_large_date, date)
        views.setTextColor(R.id.pet_widget_large_hour, time)
        views.setTextColor(R.id.pet_widget_large_minute, time)
        for (actionId in actionIds) {
            views.setTextColor(actionId, action)
        }
        views.setTextViewCompoundDrawablesRelative(
            R.id.pet_widget_feed,
            if (darkIcons) R.drawable.ic_pet_widget_feed_dark else R.drawable.ic_pet_widget_feed,
            0, 0, 0,
        )
        views.setTextViewCompoundDrawablesRelative(
            R.id.pet_widget_play,
            if (darkIcons) R.drawable.ic_pet_widget_play_dark else R.drawable.ic_pet_widget_play,
            0, 0, 0,
        )
        views.setTextViewCompoundDrawablesRelative(
            R.id.pet_widget_rest,
            if (darkIcons) R.drawable.ic_pet_widget_rest_dark else R.drawable.ic_pet_widget_rest,
            0, 0, 0,
        )
        if (!hasPetImage) {
            views.setImageViewResource(
                R.id.pet_widget_image,
                if (darkIcons) R.drawable.ic_pet_widget_placeholder_dark
                else R.drawable.ic_pet_widget_placeholder,
            )
        }
    }

    private fun isLightWallpaper(app: Context): Boolean {
        val hints = runCatching {
            WallpaperManager.getInstance(app).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.colorHints
        }.getOrNull()
        if (hints != null) {
            return (hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        }
        val night = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return !night
    }

    private fun dateLabel(): String {
        val today = LocalDate.now()
        val locale = Locale.getDefault()
        val pattern = if (locale.language.equals("zh", ignoreCase = true)) {
            "M月d日EEE"
        } else {
            "MMM d EEE"
        }
        return today.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    private fun largeThumbnail(context: Context, id: String): Bitmap? {
        val store = PetModelStore(context)
        val revision = store.revision(id)
        synchronized(thumbnailLock) {
            if (cachedThumbnailId == id && cachedThumbnailRevision == revision) return cachedThumbnail
        }
        val bitmap = runCatching {
            store.atlas(id)?.previewBitmap(
                motion = PetMotion.Idle,
                elapsed = 0L,
                size = LARGE_THUMBNAIL_SIZE,
                config = Bitmap.Config.ARGB_8888,
                fill = true,
            )
        }.getOrNull()
        if (bitmap != null) {
            synchronized(thumbnailLock) {
                cachedThumbnailId = id
                cachedThumbnailRevision = revision
                cachedThumbnail = bitmap
            }
        }
        return bitmap
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(context, REQUEST_OPEN_APP, intent, pendingFlags)
    }

    private fun careIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, PetWidgetLargeProvider::class.java).apply {
            this.action = action
            data = Uri.parse("hypertools://pet-widget-large/$action")
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, pendingFlags)
    }

    companion object {
        private const val TAG = "PetWidgetLarge"
        private const val ACTION_REFRESH = "io.github.hypertoolspro.pet.action.WIDGET_REFRESH"
        private const val ACTION_CARE_FEED = "io.github.hypertoolspro.pet.action.WIDGET_CARE_FEED"
        private const val ACTION_CARE_PLAY = "io.github.hypertoolspro.pet.action.WIDGET_CARE_PLAY"
        private const val ACTION_CARE_REST = "io.github.hypertoolspro.pet.action.WIDGET_CARE_REST"
        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_FEED = 101
        private const val REQUEST_PLAY = 102
        private const val REQUEST_REST = 103
        private const val LARGE_THUMBNAIL_SIZE = 256
        private val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        private val thumbnailLock = Any()
        private var cachedThumbnailId: String? = null
        private var cachedThumbnailRevision = -1L
        private var cachedThumbnail: Bitmap? = null
        private val executor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "PetWidgetLarge").apply { isDaemon = true }
        }
        private val FRAME_IDS = intArrayOf(
            R.id.pet_widget_frame_0, R.id.pet_widget_frame_1, R.id.pet_widget_frame_2,
            R.id.pet_widget_frame_3, R.id.pet_widget_frame_4, R.id.pet_widget_frame_5,
            R.id.pet_widget_frame_6, R.id.pet_widget_frame_7, R.id.pet_widget_frame_8,
            R.id.pet_widget_frame_9, R.id.pet_widget_frame_10, R.id.pet_widget_frame_11,
            R.id.pet_widget_frame_12, R.id.pet_widget_frame_13, R.id.pet_widget_frame_14,
            R.id.pet_widget_frame_15, R.id.pet_widget_frame_16, R.id.pet_widget_frame_17,
            R.id.pet_widget_frame_18, R.id.pet_widget_frame_19, R.id.pet_widget_frame_20,
            R.id.pet_widget_frame_21, R.id.pet_widget_frame_22, R.id.pet_widget_frame_23,
            R.id.pet_widget_frame_24, R.id.pet_widget_frame_25, R.id.pet_widget_frame_26,
            R.id.pet_widget_frame_27, R.id.pet_widget_frame_28, R.id.pet_widget_frame_29,
            R.id.pet_widget_frame_30, R.id.pet_widget_frame_31, R.id.pet_widget_frame_32,
            R.id.pet_widget_frame_33, R.id.pet_widget_frame_34, R.id.pet_widget_frame_35,
            R.id.pet_widget_frame_36, R.id.pet_widget_frame_37, R.id.pet_widget_frame_38,
            R.id.pet_widget_frame_39, R.id.pet_widget_frame_40, R.id.pet_widget_frame_41,
            R.id.pet_widget_frame_42, R.id.pet_widget_frame_43, R.id.pet_widget_frame_44,
            R.id.pet_widget_frame_45, R.id.pet_widget_frame_46, R.id.pet_widget_frame_47,
            R.id.pet_widget_frame_48, R.id.pet_widget_frame_49, R.id.pet_widget_frame_50,
            R.id.pet_widget_frame_51, R.id.pet_widget_frame_52, R.id.pet_widget_frame_53,
            R.id.pet_widget_frame_54, R.id.pet_widget_frame_55,
        )
    }
}
