package io.github.hypertoolspro.compose.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseServiceTest {
    @Test fun comparesSemanticVersions() {
        assertTrue(ReleaseService.isNewer("3.0.2", "3.0.1"))
        assertTrue(ReleaseService.isNewer("3.1.0", "3.0.9"))
        assertTrue(ReleaseService.isNewer("4.0", "3.9.9"))
        assertTrue(ReleaseService.isNewer("v3.0.10", "v3.0.9"))
    }

    @Test fun treatsSameOrOlderVersionsAsNotNewer() {
        assertFalse(ReleaseService.isNewer("3.0.1", "3.0.1"))
        assertFalse(ReleaseService.isNewer("3.0.0", "3.0.1"))
        assertFalse(ReleaseService.isNewer("v3.0.1-alpha", "3.0.1"))
        assertFalse(ReleaseService.isNewer("3.0.1-dev.9", "3.0.1"))
    }
}
