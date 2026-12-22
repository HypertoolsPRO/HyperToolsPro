package io.github.hypertoolspro.pet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives a weather snapshot from the SystemUI bridge hook. */
class PetWidgetWeatherReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val weather = PetWidgetWeather(
            location = intent.getStringExtra("location").orEmpty(),
            temperature = intent.getStringExtra("temperature").orEmpty(),
            condition = intent.getStringExtra("condition").orEmpty(),
            airQuality = intent.getStringExtra("air_quality").orEmpty(),
            aqi = intent.getStringExtra("aqi").orEmpty(),
        )
        if (!weather.hasData()) return
        if (PetWidgetWeatherStore.save(context.applicationContext, weather)) {
            PetWidgetProvider.requestUpdate(context)
        }
    }

    private companion object {
        private const val ACTION = "io.github.hypertoolspro.action.PET_WIDGET_WEATHER"
    }
}
