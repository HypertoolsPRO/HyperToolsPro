package io.github.hypertoolspro.pet

import org.junit.Assert.assertEquals
import org.junit.Test

class PetWidgetWeatherTest {
    @Test
    fun formatsTemperatureAndAirQuality() {
        val weather = PetWidgetWeather(
            location = "蚌山区",
            temperature = "9",
            condition = "多云",
            airQuality = "优",
            aqi = "34",
        )

        assertEquals("9°", weather.temperatureText())
        assertEquals("空气优 34", weather.airLine())
        assertEquals("多云 · 空气优 34", weather.subtitle())
        assertEquals("蚌山区 · 9° · 多云 · 空气优 34", weather.description())
    }

    @Test
    fun fallsBackToConditionWhenAirQualityIsUnavailable() {
        val weather = PetWidgetWeather(temperature = "9", condition = "多云")

        assertEquals("", weather.airLine())
        assertEquals("多云", weather.subtitle())
    }

    @Test
    fun emptyWeatherUsesPlaceholders() {
        val weather = PetWidgetWeather()

        assertEquals("--°", weather.temperatureText())
        assertEquals("—", weather.subtitle())
    }
}
