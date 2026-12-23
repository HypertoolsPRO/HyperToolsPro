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
import java.util.concurrent.Executors

/** Home-screen / negative-screen widget for the currently selected pet. */
class PetWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        val pending = goAsync()
        executor.execute {
            try {
                updateAll(app)
            } catch (error: Throwable) {
                Log.w(TAG, "Pet widget update failed", error)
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
                    Log.w(TAG, "Pet widget update failed", error)
                } finally {
                    pending.finish()
                }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        PetWidgetFrameCache.clear()
        PetWidgetCalendarRenderer.clear()
        clearThumbnailCache()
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

    companion object {
        private const val TAG = "PetWidget"
        private const val ACTION_REFRESH = "io.github.hypertoolspro.pet.action.WIDGET_REFRESH"
        private const val KEY_WIDGET_VERSION = "widget_version"
        private const val WIDGET_LAYOUT_REVISION = 14L
        private const val ACTION_CARE_FEED = "io.github.hypertoolspro.pet.action.WIDGET_CARE_FEED"
        private const val ACTION_CARE_PLAY = "io.github.hypertoolspro.pet.action.WIDGET_CARE_PLAY"
        private const val ACTION_CARE_REST = "io.github.hypertoolspro.pet.action.WIDGET_CARE_REST"
        private const val REQUEST_OPEN_APP = 0
        private const val REQUEST_FEED = 1
        private const val REQUEST_PLAY = 2
        private const val REQUEST_REST = 3
        private const val REQUEST_WEATHER = 5
        private const val REQUEST_CALENDAR = 6
        private const val REQUEST_CLOCK = 7
        private const val WEATHER_PACKAGE = "com.miui.weather2"
        private const val CALENDAR_PACKAGE = "com.android.calendar"
        private const val CLOCK_PACKAGE = "com.android.deskclock"
        private val FRAME_IDS = intArrayOf(
            R.id.pet_widget_frame_0,
            R.id.pet_widget_frame_1,
            R.id.pet_widget_frame_2,
            R.id.pet_widget_frame_3,
            R.id.pet_widget_frame_4,
            R.id.pet_widget_frame_5,
            R.id.pet_widget_frame_6,
            R.id.pet_widget_frame_7,
            R.id.pet_widget_frame_8,
            R.id.pet_widget_frame_9,
            R.id.pet_widget_frame_10,
            R.id.pet_widget_frame_11,
            R.id.pet_widget_frame_12,
            R.id.pet_widget_frame_13,
            R.id.pet_widget_frame_14,
            R.id.pet_widget_frame_15,
            R.id.pet_widget_frame_16,
            R.id.pet_widget_frame_17,
            R.id.pet_widget_frame_18,
            R.id.pet_widget_frame_19,
            R.id.pet_widget_frame_20,
            R.id.pet_widget_frame_21,
            R.id.pet_widget_frame_22,
            R.id.pet_widget_frame_23,
            R.id.pet_widget_frame_24,
            R.id.pet_widget_frame_25,
            R.id.pet_widget_frame_26,
            R.id.pet_widget_frame_27,
            R.id.pet_widget_frame_28,
            R.id.pet_widget_frame_29,
            R.id.pet_widget_frame_30,
            R.id.pet_widget_frame_31,
            R.id.pet_widget_frame_32,
            R.id.pet_widget_frame_33,
            R.id.pet_widget_frame_34,
            R.id.pet_widget_frame_35,
            R.id.pet_widget_frame_36,
            R.id.pet_widget_frame_37,
            R.id.pet_widget_frame_38,
            R.id.pet_widget_frame_39,
            R.id.pet_widget_frame_40,
            R.id.pet_widget_frame_41,
            R.id.pet_widget_frame_42,
            R.id.pet_widget_frame_43,
            R.id.pet_widget_frame_44,
            R.id.pet_widget_frame_45,
            R.id.pet_widget_frame_46,
            R.id.pet_widget_frame_47,
            R.id.pet_widget_frame_48,
            R.id.pet_widget_frame_49,
            R.id.pet_widget_frame_50,
            R.id.pet_widget_frame_51,
            R.id.pet_widget_frame_52,
            R.id.pet_widget_frame_53,
            R.id.pet_widget_frame_54,
            R.id.pet_widget_frame_55,
        )
        private val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private val CALENDAR_WEEKDAY_IDS = intArrayOf(
            R.id.pet_widget_calendar_weekday_0,
            R.id.pet_widget_calendar_weekday_1,
            R.id.pet_widget_calendar_weekday_2,
            R.id.pet_widget_calendar_weekday_3,
            R.id.pet_widget_calendar_weekday_4,
            R.id.pet_widget_calendar_weekday_5,
            R.id.pet_widget_calendar_weekday_6,
        )
        private val CALENDAR_DATE_IDS = intArrayOf(
            R.id.pet_widget_calendar_date_0,
            R.id.pet_widget_calendar_date_1,
            R.id.pet_widget_calendar_date_2,
            R.id.pet_widget_calendar_date_3,
            R.id.pet_widget_calendar_date_4,
            R.id.pet_widget_calendar_date_5,
            R.id.pet_widget_calendar_date_6,
        )
        private val CALENDAR_TODAY_IDS = intArrayOf(
            R.id.pet_widget_calendar_today_0,
            R.id.pet_widget_calendar_today_1,
            R.id.pet_widget_calendar_today_2,
            R.id.pet_widget_calendar_today_3,
            R.id.pet_widget_calendar_today_4,
            R.id.pet_widget_calendar_today_5,
            R.id.pet_widget_calendar_today_6,
        )
        private const val CALENDAR_DATE_COLOR = 0xFFC9D4E2.toInt()
        private const val CALENDAR_TODAY_COLOR = 0xFFFFFFFF.toInt()
        private val executor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "PetWidget").apply { isDaemon = true }
        }
        private var cachedThumbnailId: String? = null
        private var cachedThumbnail: Bitmap? = null

        fun requestUpdate(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val targets = listOf(
                PetWidgetProvider::class.java,
                PetWidgetLargeProvider::class.java,
            )
            var requested = false
            for (provider in targets) {
                val component = ComponentName(app, provider)
                if (manager.getAppWidgetIds(component).isEmpty()) continue
                app.sendBroadcast(Intent(app, provider).setAction(ACTION_REFRESH))
                requested = true
            }
            if (!requested) return
        }

        /**
         * Ask the provider to rebuild its RemoteViews from another process (for
         * example the negative-screen assistant after it marks a widget host).
         */
        fun requestUpdateFromAnotherProcess(context: Context) {
            for (provider in listOf(
                PetWidgetProvider::class.java.name,
                PetWidgetLargeProvider::class.java.name,
            )) {
                context.sendBroadcast(
                    Intent(ACTION_REFRESH).setComponent(
                        ComponentName("io.github.hypertoolspro", provider),
                    ),
                )
            }
        }

        /**
         * Avoid rebuilding the (large) frame RemoteViews on every app launch.
         * One refresh per installed version still ensures an upgraded widget
         * picks up a changed layout; ordinary config changes already refresh
         * through their own listeners.
         */
        fun requestUpdateIfVersionChanged(context: Context) {
            val app = context.applicationContext
            val version = runCatching {
                app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode
            }.getOrNull() ?: return
            val revision = version * 10L + WIDGET_LAYOUT_REVISION
            val prefs = app.getSharedPreferences("pet_widget_runtime", Context.MODE_PRIVATE)
            if (prefs.getLong(KEY_WIDGET_VERSION, -1L) == revision) return
            requestUpdate(app)
            prefs.edit().putLong(KEY_WIDGET_VERSION, revision).apply()
        }

        private fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PetWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val prefs = FlutterPrefsRepository(context)
            val glassEnabled = prefs.getBoolean(PREF_GLASS_EFFECTS_ENABLED, true)
            val homeGlass = prefs.getBoolean(PREF_PET_WIDGET_GLASS_HOME, false)
            val assistantGlass = prefs.getBoolean(PREF_PET_WIDGET_GLASS_ASSISTANT, false)
            // The desktop and negative-screen widgets share one blur control.
            val widgetGlass = homeGlass || assistantGlass
            // The pet-card blur slider was removed; the card material is
            // intentionally fixed at 0% (the live lens/highlight remain active).
            val blurLevel = PET_WIDGET_FIXED_GLASS_LEVEL
            val cache = HashMap<Pair<Boolean, Int>, RemoteViews>()
            for (widgetId in ids) {
                val glass = glassEnabled && widgetGlass
                val views = cache.getOrPut(glass to blurLevel) {
                    buildViews(context, glass, blurLevel)
                }
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildViews(context: Context, glass: Boolean, blurLevel: Int): RemoteViews {
            val app = context.applicationContext
            val views = RemoteViews(app.packageName, R.layout.pet_widget_v7)
            val prefs = FlutterPrefsRepository(app)
            val id = prefs.getString(CatDenSettings.MODEL_ID)
            val state = if (isPetModelId(id)) CatDenStore(app, id).read() else null
            val modelStore = PetModelStore(app)
            val model = if (state != null && isPetModelId(id)) modelStore.model(id) else null
            val title = app.getString(R.string.cat_den_title)
            val displayName = if (state == null) {
                title
            } else {
                state.nickname?.takeIf(String::isNotBlank) ?: model?.name?.takeIf(String::isNotBlank) ?: title
            }
            val active = prefs.getBoolean(CatDenSettings.WIDGET_ACTIVE, CatDenSettings.WIDGET_ACTIVE_DEFAULT)
            var hasPetImage = false
            if (!active || state == null) PetWidgetFrameCache.clear()
            val frames = if (active && state != null && model != null && isPetModelId(id)) {
                PetWidgetFrameCache.frames(app, id)
            } else {
                emptyList()
            }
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
                val thumbnail = if (state != null && isPetModelId(id)) thumbnail(app, id) else null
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
            val info = PetWidgetInfoProvider.get(app)
            val weather = info.weather
            val weatherCondition = weather.condition
            views.setTextViewText(
                R.id.pet_widget_weather_city,
                weather.location.ifBlank { app.getString(R.string.keep_island_category_weather) },
            )
            views.setTextViewText(R.id.pet_widget_weather_temperature, weather.temperatureText())
            views.setTextViewText(R.id.pet_widget_weather_subtitle, weather.subtitle())
            views.setImageViewResource(R.id.pet_widget_weather_icon, weatherIconRes(weather.condition))
            views.setContentDescription(R.id.pet_widget_weather_card, weather.description())
            val calendar = PetWidgetCalendarRenderer.content()
            views.setTextViewText(R.id.pet_widget_calendar_year, calendar.yearMonth)
            views.setTextViewText(R.id.pet_widget_calendar_lunar, calendar.label)
            for (index in 0..6) {
                views.setTextViewText(
                    CALENDAR_WEEKDAY_IDS[index],
                    calendar.weekdayLabels.getOrElse(index) { "" },
                )
                views.setTextViewText(
                    CALENDAR_DATE_IDS[index],
                    calendar.dayNumbers.getOrElse(index) { "" },
                )
                val isToday = index == calendar.todayIndex
                views.setTextColor(
                    CALENDAR_DATE_IDS[index],
                    if (isToday) CALENDAR_TODAY_COLOR else CALENDAR_DATE_COLOR,
                )
                views.setViewVisibility(
                    CALENDAR_TODAY_IDS[index],
                    if (isToday) View.VISIBLE else View.GONE,
                )
            }
            views.setContentDescription(R.id.pet_widget_calendar_card, info.calendarDescription)
            views.setOnClickPendingIntent(
                R.id.pet_widget_weather_card,
                launchAppIntent(app, WEATHER_PACKAGE, REQUEST_WEATHER) ?: openAppIntent(app),
            )
            views.setOnClickPendingIntent(
                R.id.pet_widget_calendar_card,
                launchAppIntent(app, CALENDAR_PACKAGE, REQUEST_CALENDAR) ?: openAppIntent(app),
            )
            views.setOnClickPendingIntent(
                R.id.pet_widget_time,
                launchAppIntent(app, CLOCK_PACKAGE, REQUEST_CLOCK) ?: openAppIntent(app),
            )
            views.setTextViewText(R.id.pet_widget_name, displayName)
            views.setTextViewText(
                R.id.pet_widget_stats,
                if (state == null) {
                    app.getString(R.string.pet_widget_empty)
                } else {
                    app.getString(R.string.pet_den_mini_status, state.fullness, state.mood, state.energy, state.affection)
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
            applyStyle(app, views, calendar, weatherCondition, glass, hasPetImage, blurLevel)
            return views
        }

        private fun applyStyle(
            app: Context,
            views: RemoteViews,
            calendar: PetWidgetCalendarContent,
            weatherCondition: String,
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
            // The outer pet panel stays transparent; only the inner cards carry the glass effect.
            // Use native rounded backgrounds so card/button corner radii render cleanly.
            // The home-side liquid-glass hook reads this hidden marker; keeping it
            // in RemoteViews avoids a preference-sync race with an external process.
            views.setTextViewText(
                R.id.pet_widget_glass_state,
                "${if (glass) 1 else 0}:$level",
            )
            views.setInt(R.id.pet_widget_root, "setBackgroundResource", android.R.color.transparent)
            views.setInt(R.id.pet_widget_weather_card, "setBackgroundResource", card)
            views.setInt(R.id.pet_widget_calendar_card, "setBackgroundResource", card)
            val actionIds = intArrayOf(
                R.id.pet_widget_feed,
                R.id.pet_widget_play,
                R.id.pet_widget_rest,
            )
            for (actionId in actionIds) {
                views.setInt(actionId, "setBackgroundResource", button)
            }

            val name = if (light) 0xFF14202E.toInt() else 0xFFDEE4EC.toInt()
            val secondary = if (light) 0xFF42526B.toInt() else 0xFFC4CEDA.toInt()
            val time = if (light) 0xFF14202E.toInt() else 0xFFD5DDE8.toInt()
            val weatherCity = if (light) 0xFF4B5A6D.toInt() else 0xFFD3DEEB.toInt()
            val weatherTemperature = if (light) 0xFF1D2935.toInt() else 0xFFF2F7FD.toInt()
            val weatherSubtitle = if (light) 0xFF58697F.toInt() else 0xFFC3D0E0.toInt()
            val calendarYear = if (light) 0xFF334155.toInt() else 0xFFE8F0F8.toInt()
            val calendarLunar = if (light) 0xFF5C6B7E.toInt() else 0xFFCCD8E6.toInt()
            val weekday = if (light) 0xFF68788D.toInt() else 0xFFBCC9D9.toInt()
            val date = if (light) 0xFF2A394D.toInt() else 0xFFDAE4F0.toInt()
            val action = if (light) 0xFF1F2937.toInt() else 0xFFEFF5FA.toInt()

            views.setTextColor(R.id.pet_widget_name, name)
            views.setTextColor(R.id.pet_widget_stats, secondary)
            views.setTextColor(R.id.pet_widget_time, time)
            views.setTextColor(R.id.pet_widget_weather_city, weatherCity)
            views.setTextColor(R.id.pet_widget_weather_temperature, weatherTemperature)
            views.setTextColor(R.id.pet_widget_weather_subtitle, weatherSubtitle)
            views.setTextColor(R.id.pet_widget_calendar_year, calendarYear)
            views.setTextColor(R.id.pet_widget_calendar_lunar, calendarLunar)
            for (index in 0..6) {
                views.setTextColor(CALENDAR_WEEKDAY_IDS[index], weekday)
                views.setTextColor(
                    CALENDAR_DATE_IDS[index],
                    if (index == calendar.todayIndex) CALENDAR_TODAY_COLOR else date,
                )
            }
            for (actionId in actionIds) {
                views.setTextColor(actionId, action)
            }

            views.setImageViewResource(
                R.id.pet_widget_weather_icon,
                weatherIconRes(weatherCondition, darkIcons),
            )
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

        @Synchronized
        private fun clearThumbnailCache() {
            cachedThumbnailId = null
            cachedThumbnail = null
        }

        private fun weatherIconRes(condition: String, dark: Boolean = false): Int {
            val normal = when {
                condition.contains("雨") || condition.contains("rain", ignoreCase = true) ||
                    condition.contains("storm", ignoreCase = true) -> R.drawable.ic_pet_widget_weather_rain
                condition.contains("雪") || condition.contains("snow", ignoreCase = true) ||
                    condition.contains("sleet", ignoreCase = true) -> R.drawable.ic_pet_widget_weather_snow
                condition.contains("雾") || condition.contains("霾") ||
                    condition.contains("haze", ignoreCase = true) ||
                    condition.contains("fog", ignoreCase = true) -> R.drawable.ic_pet_widget_weather_haze
                condition.contains("多云") || condition.contains("partly", ignoreCase = true) ->
                    R.drawable.ic_pet_widget_weather_partly
                condition.contains("晴") || condition.contains("sun", ignoreCase = true) ->
                    R.drawable.ic_pet_widget_weather_sunny
                condition.contains("阴") || condition.contains("cloud", ignoreCase = true) ||
                    condition.contains("overcast", ignoreCase = true) -> R.drawable.ic_pet_widget_weather_cloudy
                else -> R.drawable.ic_pet_widget_weather_partly
            }
            if (!dark) return normal
            return when (normal) {
                R.drawable.ic_pet_widget_weather_rain -> R.drawable.ic_pet_widget_weather_rain_dark
                R.drawable.ic_pet_widget_weather_snow -> R.drawable.ic_pet_widget_weather_snow_dark
                R.drawable.ic_pet_widget_weather_haze -> R.drawable.ic_pet_widget_weather_haze_dark
                R.drawable.ic_pet_widget_weather_sunny -> R.drawable.ic_pet_widget_weather_sunny_dark
                R.drawable.ic_pet_widget_weather_cloudy -> R.drawable.ic_pet_widget_weather_cloudy_dark
                R.drawable.ic_pet_widget_weather_partly -> R.drawable.ic_pet_widget_weather_partly_dark
                else -> normal
            }
        }

        @Synchronized
        private fun thumbnail(context: Context, id: String): Bitmap? {
            if (cachedThumbnailId == id) return cachedThumbnail
            val bitmap = runCatching { PetModelStore(context).widgetThumbnail(id) }.getOrNull()
            cachedThumbnailId = id
            cachedThumbnail = bitmap
            return bitmap
        }

        private fun launchAppIntent(
            context: Context,
            packageName: String,
            requestCode: Int,
        ): PendingIntent? {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return null
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return PendingIntent.getActivity(context, requestCode, launch, pendingFlags)
        }

        private fun openAppIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(context, REQUEST_OPEN_APP, intent, pendingFlags)
        }

        private fun careIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, PetWidgetProvider::class.java).apply {
                this.action = action
                data = Uri.parse("hypertools://pet-widget/$action")
            }
            return PendingIntent.getBroadcast(context, requestCode, intent, pendingFlags)
        }
    }
}
