package io.github.hypertoolspro.xposed.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import io.github.hypertoolspro.weather.WeatherProviderClient
import io.github.hypertoolspro.weather.WeatherProviderSnapshot
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Polls the Xiaomi Weather provider from SystemUI and from the Weather app
 * process (where the provider is always available), then forwards changed
 * snapshots to the pet widget.
 */
internal object XiaomiWeatherBridge {
    private const val TAG = "HyperTools[WeatherBridge]"
    private const val ACTION = "io.github.hypertoolspro.action.PET_WIDGET_WEATHER"
    private const val APP_PACKAGE = "io.github.hypertoolspro"
    private const val RECEIVER = "io.github.hypertoolspro.pet.PetWidgetWeatherReceiver"
    private const val HEARTBEAT_MS = 6 * 60 * 60 * 1000L
    private val startupDelays = longArrayOf(1_200L, 30_000L, 60_000L, 180_000L)
    private const val INTERVAL_MS = 15 * 60 * 1000L

    private val started = AtomicBoolean(false)

    @Volatile
    private var lastSentWeather: WeatherProviderSnapshot? = null

    @Volatile
    private var lastSentAt = 0L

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
        val weather = WeatherProviderClient.read(context) ?: return false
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
}
