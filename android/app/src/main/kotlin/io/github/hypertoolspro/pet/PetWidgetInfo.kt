package io.github.hypertoolspro.pet

import android.content.Context
import android.net.Uri
import android.os.SystemClock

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

    fun subtitle(): String = airLine().ifBlank { condition.trim() }.ifBlank { "—" }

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
    private const val WEATHER_URI = "content://weather/weather"
    private const val WEATHER_TTL_MS = 10 * 60 * 1000L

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

    @Volatile
    private var cachedDirect: PetWidgetWeather? = null

    @Volatile
    private var cachedDirectAt = 0L

    fun get(context: Context): PetWidgetInfo = PetWidgetInfo(
        weather = weather(context.applicationContext),
        calendarDescription = PetWidgetCalendarRenderer.description(),
    )

    private fun weather(context: Context): PetWidgetWeather {
        // The SystemUI weather hook is the reliable source on MIUI: our app
        // process usually has no permission to read content://weather/weather.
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

    private fun directWeather(context: Context): PetWidgetWeather? = runCatching {
        context.contentResolver.query(Uri.parse(WEATHER_URI), null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val weather = PetWidgetWeather(
                location = column(cursor, locationColumns),
                condition = column(cursor, conditionColumns),
                temperature = column(cursor, temperatureColumns),
                airQuality = column(cursor, airQualityColumns),
                aqi = column(cursor, aqiColumns),
            )
            weather.takeIf(PetWidgetWeather::hasData)
        }
    }.getOrNull()

    private fun column(
        cursor: android.database.Cursor,
        candidates: List<String>,
    ): String {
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
