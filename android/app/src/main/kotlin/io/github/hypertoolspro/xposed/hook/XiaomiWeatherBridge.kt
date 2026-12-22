package io.github.hypertoolspro.xposed.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reads the MIUI/HyperOS weather content provider from SystemUI (which has
 * access to it) and forwards the snapshot to the pet widget, whose process is
 * normally denied that provider.
 */
internal object XiaomiWeatherBridge {
    private const val TAG = "HyperTools[WeatherBridge]"
    private const val ACTION = "io.github.hypertoolspro.action.PET_WIDGET_WEATHER"
    private const val APP_PACKAGE = "io.github.hypertoolspro"
    private const val RECEIVER = "io.github.hypertoolspro.pet.PetWidgetWeatherReceiver"
    private const val WEATHER_URI = "content://weather/weather"
    private const val HEARTBEAT_MS = 6 * 60 * 60 * 1000L
    private val startupDelays = longArrayOf(1_200L, 30_000L, 60_000L, 180_000L)
    private const val INTERVAL_MS = 15 * 60 * 1000L

    private val started = AtomicBoolean(false)

    @Volatile
    private var lastSentWeather: WeatherData? = null

    @Volatile
    private var lastSentAt = 0L

    private val locationColumns = listOf("city_name", "city", "location", "cityName")
    private val conditionColumns = listOf("description", "weather", "weather_description", "condition", "weather_text")
    private val temperatureColumns = listOf("temperature", "temp", "current_temp", "temperature_value")
    private val airQualityColumns = listOf(
        "air_quality",
        "airQuality",
        "air_level",
        "airLevel",
        "air_quality_level",
        "quality",
        "air_quality_text",
    )
    private val aqiColumns = listOf("aqi", "AQI", "air_quality_index", "airQualityIndex")

    private data class WeatherData(
        val location: String,
        val temperature: String,
        val condition: String,
        val airQuality: String,
        val aqi: String,
    )

    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        runCatching {
            val app = context.applicationContext
            val thread = HandlerThread("HyperToolsWeatherBridge").apply {
                isDaemon = true
                start()
            }
            val handler = Handler(thread.looper)
            var nextDelayIndex = 1
            val task = object : Runnable {
                override fun run() {
                    val hasWeather = runCatching { publish(app) }.getOrDefault(false)
                    val delay = when {
                        hasWeather -> INTERVAL_MS
                        nextDelayIndex < startupDelays.size -> startupDelays[nextDelayIndex++]
                        else -> INTERVAL_MS
                    }
                    handler.postDelayed(this, delay)
                }
            }
            handler.postDelayed(task, startupDelays[0])
        }.onFailure {
            started.set(false)
            Log.w(TAG, "Weather bridge failed to start", it)
        }
    }

    private fun publish(context: Context): Boolean {
        val weather = readWeather(context) ?: return false
        val now = SystemClock.elapsedRealtime()
        if (weather == lastSentWeather && now - lastSentAt < HEARTBEAT_MS) return true
        val intent = Intent(ACTION).apply {
            component = ComponentName(APP_PACKAGE, RECEIVER)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra("location", weather.location)
            putExtra("temperature", weather.temperature)
            putExtra("condition", weather.condition)
            putExtra("air_quality", weather.airQuality)
            putExtra("aqi", weather.aqi)
        }
        val error = runCatching { context.sendBroadcast(intent) }.exceptionOrNull()
        if (error != null) {
            Log.w(TAG, "Weather broadcast failed", error)
            return false
        }
        lastSentWeather = weather
        lastSentAt = now
        return true
    }

    private fun readWeather(context: Context): WeatherData? = runCatching {
        context.contentResolver.query(Uri.parse(WEATHER_URI), null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val weather = WeatherData(
                location = column(cursor, locationColumns),
                temperature = column(cursor, temperatureColumns),
                condition = column(cursor, conditionColumns),
                airQuality = column(cursor, airQualityColumns),
                aqi = column(cursor, aqiColumns),
            )
            if (weather.location.isBlank() && weather.temperature.isBlank() && weather.condition.isBlank()) {
                null
            } else {
                weather
            }
        }
    }.getOrNull()

    private fun column(cursor: android.database.Cursor, candidates: List<String>): String {
        val names = cursor.columnNames
        for (candidate in candidates) {
            val index = names.indexOfFirst { it.equals(candidate, ignoreCase = true) }
            if (index < 0) continue
            val value = cursor.getString(index)?.trim().orEmpty()
            if (value.isNotEmpty()) return value
        }
        return ""
    }
}
