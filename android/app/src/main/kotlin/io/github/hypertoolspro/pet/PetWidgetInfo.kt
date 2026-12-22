package io.github.hypertoolspro.pet

import android.content.Context
import android.os.SystemClock
import io.github.hypertoolspro.weather.WeatherProviderClient

internal data class PetWidgetWeather(
    val location: String = "",
    val temperature: String = "",
    val condition: String = "",
    val airQuality: String = "",
    val aqi: String = "",
) {
    fun hasData(): Boolean =
        location.isNotBlank() || temperature.isNotBlank() || condition.isNotBlank()

    fun temperatureText(): String {
        val raw = temperature.trim()
        if (raw.isEmpty()) return "--°"
        if (raw.endsWith("°") || raw.endsWith("℃") || raw.endsWith("°C")) return raw
        return "$raw°"
    }

    fun airLine(): String {
        val quality = airQuality.trim()
        val index = aqi.trim()
        if (quality.isNotEmpty()) {
            val prefix = if (quality.startsWith("空气")) quality else "空气$quality"
            return if (index.isNotEmpty() && !prefix.contains(index)) "$prefix $index" else prefix
        }
        return if (index.isNotEmpty()) "空气 $index" else ""
    }

    fun subtitle(): String {
        val condition = condition.trim()
        val air = airLine()
        return when {
            condition.isNotEmpty() && air.isNotEmpty() -> "$condition · $air"
            condition.isNotEmpty() -> condition
            air.isNotEmpty() -> air
            else -> "—"
        }
    }

    fun description(): String = buildList {
        if (location.isNotBlank()) add(location.trim())
        add(temperatureText())
        if (condition.isNotBlank()) add(condition.trim())
        airLine().takeIf(String::isNotBlank)?.let(::add)
    }.joinToString(" · ")
}

internal data class PetWidgetInfo(
    val weather: PetWidgetWeather,
    val calendarDescription: String,
)

/** Shared storage written by PetWidgetWeatherReceiver and read by the widget. */
internal object PetWidgetWeatherStore {
    const val PREF_FILE = "pet_widget_weather"
    const val KEY_LOCATION = "location"
    const val KEY_TEMPERATURE = "temperature"
    const val KEY_CONDITION = "condition"
    const val KEY_AIR_QUALITY = "air_quality"
    const val KEY_AQI = "aqi"

    fun read(context: Context): PetWidgetWeather? {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val weather = PetWidgetWeather(
            location = prefs.getString(KEY_LOCATION, "").orEmpty(),
            temperature = prefs.getString(KEY_TEMPERATURE, "").orEmpty(),
            condition = prefs.getString(KEY_CONDITION, "").orEmpty(),
            airQuality = prefs.getString(KEY_AIR_QUALITY, "").orEmpty(),
            aqi = prefs.getString(KEY_AQI, "").orEmpty(),
        )
        return weather.takeIf(PetWidgetWeather::hasData)
    }

    fun save(context: Context, weather: PetWidgetWeather): Boolean {
        val old = read(context)
        if (old == weather) return false
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LOCATION, weather.location)
            .putString(KEY_TEMPERATURE, weather.temperature)
            .putString(KEY_CONDITION, weather.condition)
            .putString(KEY_AIR_QUALITY, weather.airQuality)
            .putString(KEY_AQI, weather.aqi)
            .apply()
        return true
    }
}

/** Live weather/calendar labels for the home-screen and negative-screen pet widgets. */
internal object PetWidgetInfoProvider {
    private const val WEATHER_TTL_MS = 10 * 60 * 1000L

    @Volatile
    private var cachedDirect: PetWidgetWeather? = null

    @Volatile
    private var cachedDirectAt = 0L

    fun get(context: Context): PetWidgetInfo = PetWidgetInfo(
        weather = weather(context.applicationContext),
        calendarDescription = PetWidgetCalendarRenderer.description(),
    )

    private fun weather(context: Context): PetWidgetWeather {
        // The SystemUI/Weather-process bridge is the reliable source on MIUI: our app
        // process usually has no permission to read the weather provider.
        PetWidgetWeatherStore.read(context)?.let { return it }

        val now = SystemClock.elapsedRealtime()
        val cached = cachedDirect
        if (cached != null && now - cachedDirectAt in 0 until WEATHER_TTL_MS) return cached

        val loaded = directWeather(context)
        if (loaded != null) {
            cachedDirect = loaded
            cachedDirectAt = now
            return loaded
        }
        return cached ?: PetWidgetWeather()
    }

    private fun directWeather(context: Context): PetWidgetWeather? =
        WeatherProviderClient.read(context)?.let { snapshot ->
            PetWidgetWeather(
                location = snapshot.location,
                temperature = snapshot.temperature,
                condition = snapshot.condition,
                airQuality = snapshot.airQuality,
                aqi = snapshot.aqi,
            ).takeIf(PetWidgetWeather::hasData)
        }
}
