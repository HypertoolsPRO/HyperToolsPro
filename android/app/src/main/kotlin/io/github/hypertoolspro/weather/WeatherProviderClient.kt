package io.github.hypertoolspro.weather

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock

/** Snapshot returned by the Xiaomi Weather ContentProvider. */
internal data class WeatherProviderSnapshot(
    val location: String = "",
    val temperature: String = "",
    val condition: String = "",
    val airQuality: String = "",
    val aqi: String = "",
) {
    fun hasData(): Boolean =
        location.isNotBlank() || temperature.isNotBlank() || condition.isNotBlank()
}

/**
 * Reads current weather from the official provider interface exported by
 * com.miui.weather2. HyperOS 4 no longer fills the legacy /weather endpoint on
 * all devices, so query the documented /actualWeatherData DATA_TYPE first.
 */
internal object WeatherProviderClient {
    // Island/status-bar refreshes can ask for weather far more often than the
    // provider data changes. Cache complete snapshots for a few minutes (and
    // empty results briefly) so a 1s UI refresh cannot flood the provider.
    private const val FULL_CACHE_MS = 5 * 60 * 1000L
    private const val MISS_CACHE_MS = 20 * 1000L

    private val queryUris = listOf(
        "content://weather/actualWeatherData/1",
        "content://weather/actualWeatherData/2",
        "content://weather/actualWeatherData/0",
        "content://weather/actualWeatherData",
        "content://weather/weatherData",
        "content://weather/weather",
        "content://weather/realtimeLocalWeatherData",
        "content://weather/locationCityWeather",
    )
    private val selectedCityQueries = listOf(
        "content://weather/selected_city",
        "content://weather/selectedCity",
    )
    private val actualWeatherProjection = arrayOf(
        "city_name",
        "city_id",
        "description",
        "temperature",
        "aqilevel",
        "weather_type",
        "temperature_unit",
    )

    private var cached: WeatherProviderSnapshot? = null
    private var cachedAt = 0L

    private val locationColumns = listOf("city_name", "city", "location", "cityName")
    private val conditionColumns =
        listOf("description", "weather", "weather_description", "condition", "weather_text")
    private val temperatureColumns =
        listOf("temperature", "temp", "current_temp", "temperature_value")
    private val airQualityColumns = listOf(
        "air_quality",
        "airQuality",
        "air_level",
        "airLevel",
        "air_quality_level",
        "quality",
        "air_quality_text",
    )
    private val aqiColumns =
        listOf("aqi", "AQI", "aqilevel", "air_quality_index", "airQualityIndex")

    @Synchronized
    fun read(context: Context): WeatherProviderSnapshot? {
        val now = SystemClock.elapsedRealtime()
        if (cachedAt != 0L) {
            val ttl = if (cached?.hasCurrentWeather() == true) FULL_CACHE_MS else MISS_CACHE_MS
            if (now - cachedAt < ttl) return cached
        }
        val result = queryProvider(context)
        cached = result
        cachedAt = SystemClock.elapsedRealtime()
        return result
    }

    private fun WeatherProviderSnapshot?.hasCurrentWeather(): Boolean =
        this != null && (temperature.isNotBlank() || condition.isNotBlank())

    private fun queryProvider(context: Context): WeatherProviderSnapshot? {
        var fallback: WeatherProviderSnapshot? = null
        var weather: WeatherProviderSnapshot? = null
        for (rawUri in queryUris) {
            val snapshot = readWeatherUri(context, rawUri) ?: continue
            if (snapshot.temperature.isNotBlank() || snapshot.condition.isNotBlank()) {
                weather = snapshot
                break
            }
            if (fallback == null) fallback = snapshot
        }
        var result = weather ?: fallback
        if (result != null && result.location.isBlank()) {
            val location = readLocation(context)
            if (!location.isNullOrBlank()) result = result.copy(location = location)
        }
        return result
    }

    private fun readWeatherUri(context: Context, rawUri: String): WeatherProviderSnapshot? {
        val uri = Uri.parse(rawUri)
        // The documented actualWeatherData fields. Some provider builds only
        // populate the cursor when a projection is supplied.
        if (rawUri.startsWith("content://weather/actualWeatherData")) {
            return readUri(context, uri, actualWeatherProjection)
                ?: readUri(context, uri)
        }
        return readUri(context, uri)
    }

    private fun readLocation(context: Context): String? {
        for (rawUri in selectedCityQueries) {
            val snapshot = readUri(context, Uri.parse(rawUri)) ?: continue
            if (snapshot.location.isNotBlank()) return snapshot.location
        }
        return null
    }

    private fun readUri(
        context: Context,
        uri: Uri,
        projection: Array<String>? = null,
    ): WeatherProviderSnapshot? = runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            WeatherProviderSnapshot(
                location = column(cursor, locationColumns),
                temperature = column(cursor, temperatureColumns),
                condition = column(cursor, conditionColumns),
                airQuality = column(cursor, airQualityColumns),
                aqi = column(cursor, aqiColumns),
            ).takeIf(WeatherProviderSnapshot::hasData)
        }
    }.getOrNull()

    private fun column(cursor: Cursor, candidates: List<String>): String {
        val names = cursor.columnNames
        for (candidate in candidates) {
            val index = names.indexOfFirst { it.equals(candidate, ignoreCase = true) }
            if (index < 0) continue
            val value = runCatching { cursor.getString(index) }.getOrNull()?.trim().orEmpty()
            if (value.isNotEmpty()) return value
        }
        return ""
    }
}
