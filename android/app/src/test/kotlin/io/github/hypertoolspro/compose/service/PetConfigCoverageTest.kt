package io.github.hypertoolspro.compose.service

import io.github.hypertoolspro.compose.data.findConfigSection
import io.github.hypertoolspro.pet.CatDenSettings
import org.junit.Assert.assertTrue
import org.junit.Test

class PetConfigCoverageTest {
    @Test
    fun portablePetSettingsAreBackedUpAndRegisteredForPresets() {
        val section = requireNotNull(findConfigSection("cat_den"))
        val portableKeys = listOf(
            CatDenSettings.SHOW_ON_ISLAND,
            CatDenSettings.QUIET,
            CatDenSettings.IGNORE_TERRAIN,
            CatDenSettings.REFRESH_RATE,
            CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY,
            CatDenSettings.DISPLAY_MODE,
            CatDenSettings.EXPANDABLE,
            CatDenSettings.FIXED_WIDTH_ENABLED,
            CatDenSettings.FIXED_WIDTH,
            CatDenSettings.SHOW_IN_BOTTOM_BAR,
            CatDenSettings.WIDGET_HOME_ENABLED,
            CatDenSettings.WIDGET_ASSISTANT_ENABLED,
            CatDenSettings.WIDGET_ACTIVE,
        )

        portableKeys.forEach { key ->
            assertTrue("$key should be backed up", ConfigBackupService.isBackupKey(key))
            assertTrue("$key should be in the cat_den preset section", section.matches(key))
        }
    }
}
