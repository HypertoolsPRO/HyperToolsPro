package io.github.hypertoolspro.pet

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository

/** Shared state for the desktop / negative-screen pet widget switches. */
internal object PetWidgetSwitches {
    /**
     * MIUI/HyperOS places a pinned widget in the first free cell and opens a new
     * home-screen page when the current pages are full. The normal launcher
     * shortcut permission is required for that flow.
     */
    fun setDesktopEnabled(
        context: Context,
        prefs: FlutterPrefsRepository,
        enabled: Boolean,
    ): Boolean {
        if (!enabled) {
            prefs.putBoolean(CatDenSettings.WIDGET_HOME_ENABLED, false)
            return true
        }
        val manager = AppWidgetManager.getInstance(context)
        // HyperOS ignores unknown extras; its launcher pin flow can honor this one
        // to add the widget without showing a confirmation sheet.
        val extras = Bundle().apply { putBoolean("skipConfirmDialog", true) }
        val requested = runCatching {
            manager.isRequestPinAppWidgetSupported &&
                manager.requestPinAppWidget(
                    ComponentName(context, PetWidgetProvider::class.java),
                    extras,
                    null,
                )
        }.getOrDefault(false)
        if (requested) {
            prefs.putBoolean(CatDenSettings.WIDGET_HOME_ENABLED, true)
            return true
        }
        prefs.putBoolean(CatDenSettings.WIDGET_HOME_ENABLED, false)
        Toast.makeText(context, R.string.pet_widget_home_failed, Toast.LENGTH_SHORT).show()
        return false
    }

    /**
     * The Smart Assistant hook watches this switch and inserts the widget into
     * the negative screen when that screen is entered.
     */
    fun setAssistantEnabled(
        prefs: FlutterPrefsRepository,
        enabled: Boolean,
    ) {
        prefs.putBoolean(CatDenSettings.WIDGET_ASSISTANT_ENABLED, enabled)
    }

    fun setActivityEnabled(
        context: Context,
        prefs: FlutterPrefsRepository,
        enabled: Boolean,
    ) {
        prefs.putBoolean(CatDenSettings.WIDGET_ACTIVE, enabled)
        PetWidgetProvider.requestUpdate(context)
    }
}
