package io.github.hypertoolspro.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemotePrefsRoutingTest {
    @Test
    fun bluetoothEventsStayInTheExistingCoreGroup() {
        val key = "pref_bluetooth_island_events"

        assertEquals("HyperToolsXposedCore", RemotePrefsRouting.nameForKey(key))
        assertNull(RemotePrefsRouting.shardIndexForKey(key))
    }

    @Test
    fun appConfigKeepsItsExistingShard() {
        val key = "pref_app_config_com.example"

        assertEquals(8, RemotePrefsRouting.shardIndexForKey(key))
        assertEquals("HyperToolsXposedShard8", RemotePrefsRouting.nameForKey(key))
    }
}
