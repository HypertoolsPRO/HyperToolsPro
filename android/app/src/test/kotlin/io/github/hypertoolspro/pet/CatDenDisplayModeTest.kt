package io.github.hypertoolspro.pet

import org.junit.Assert.assertEquals
import org.junit.Test

class CatDenDisplayModeTest {
    @Test
    fun keepDisplayModeIsRestored() {
        assertEquals(CatDenSettings.KEEP, CatDenSettings.displayMode(CatDenSettings.KEEP))
        assertEquals(CatDenSettings.KEEP, CatDenSettings.displayMode(""))
        assertEquals(CatDenSettings.KEEP, CatDenSettings.displayMode("unknown"))
    }

    @Test
    fun separateDisplayModeIsStillAvailable() {
        assertEquals(CatDenSettings.SEPARATE, CatDenSettings.displayMode(CatDenSettings.SEPARATE))
    }
}
