package io.github.hypertoolspro.compose.service

import io.github.hypertoolspro.compose.data.ConfigSectionGroups
import io.github.hypertoolspro.data.RemotePrefsRouting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusNotificationCardConfigTest {
    private val key = "pref_focus_notification_match_normal"

    @Test fun settingFollowsIslandConfigAndIsBackedUp() {
        assertTrue(ConfigBackupService.isBackupKey(key))

        val island = ConfigSectionGroups.firstNotNullOfOrNull { it.find("default_config") }
        assertNotNull(island)
        assertTrue(island!!.matches(key))

        val theme = ConfigSectionGroups.firstNotNullOfOrNull { it.find("theme") }
        assertFalse(theme?.matches(key) == true)
    }

    @Test fun settingStaysInCoreRemotePrefsForSystemUiHook() {
        assertEquals("HyperToolsXposedCore", RemotePrefsRouting.nameForKey(key))
        assertNull(RemotePrefsRouting.shardIndexForKey(key))
    }
}
