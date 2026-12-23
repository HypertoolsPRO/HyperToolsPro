package io.github.hypertoolspro.compose.service

import io.github.hypertoolspro.compose.data.findConfigSection
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.pet.CatDenSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigBackupKeyPolicyTest {
    @Test fun secretsAndInstallLocalStateStayOutOfBackups() {
        assertFalse(ConfigBackupService.isBackupKey("pref_ai_api_key"))
        assertFalse(ConfigBackupService.isBackupKey("pref_home_assistant_token"))
        assertFalse(ConfigBackupService.isBackupKey(CatDenSettings.ADOPTED))
        assertFalse(ConfigBackupService.isBackupKey(CatDenSettings.MODEL_ID))
        assertFalse(ConfigBackupService.isBackupKey(CatDenSettings.RESTORE_KEEP_MODE_V1))
        assertTrue(ConfigBackupService.isBackupKey(CatDenSettings.IGNORE_TERRAIN))
        assertFalse(ConfigBackupService.isBackupKey("not_a_pref"))
    }

    @Test fun portableModulePreferencesStayInBackups() {
        assertTrue(ConfigBackupService.isBackupKey("pref_smooth_island"))
        assertTrue(ConfigBackupService.isBackupKey("pref_app_config_com.example"))
        assertTrue(ConfigBackupService.isBackupKey("pref_generic_whitelist"))
        assertTrue(ConfigBackupService.isBackupKey("pref_focus_notification_match_normal"))
    }

    @Test fun petWidgetGlassBlurIsPortableAndRegistered() {
        assertTrue(ConfigBackupService.isBackupKey(PREF_PET_WIDGET_GLASS_BLUR))
        val section = requireNotNull(findConfigSection("theme"))
        assertTrue(section.matches(PREF_PET_WIDGET_GLASS_BLUR))
    }
}
