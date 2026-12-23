package io.github.hypertoolspro.compose.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PixelBlurTest {
    @Test
    fun zeroRadiusReturnsCopy() {
        val source = intArrayOf(0xFF102030.toInt(), 0xFF405060.toInt())
        val result = boxBlurPixels(source, width = 2, height = 1, radius = 0, horizontal = true)
        assertArrayEquals(source, result)
        result[0] = 0
        assertEquals(0xFF102030.toInt(), source[0])
    }

    @Test
    fun uniformColorStaysUniform() {
        val source = IntArray(5 * 3) { 0xFF203040.toInt() }
        val result = boxBlurPixels(source, width = 5, height = 3, radius = 2, horizontal = true)
        assertArrayEquals(source, result)
    }

    @Test
    fun horizontalBlurAveragesNeighbors() {
        val source = intArrayOf(
            0xFF000000.toInt(),
            0xFFFF0000.toInt(),
            0xFF000000.toInt(),
        )
        val result = boxBlurPixels(source, width = 3, height = 1, radius = 1, horizontal = true)
        assertEquals(0xFF550000.toInt(), result[0])
        assertEquals(0xFF550000.toInt(), result[1])
        assertEquals(0xFF550000.toInt(), result[2])
    }

    @Test
    fun verticalBlurAveragesNeighbors() {
        val source = intArrayOf(
            0xFF000000.toInt(),
            0xFFFF0000.toInt(),
            0xFF000000.toInt(),
        )
        val result = boxBlurPixels(source, width = 1, height = 3, radius = 1, horizontal = false)
        assertEquals(0xFF550000.toInt(), result[0])
        assertEquals(0xFF550000.toInt(), result[1])
        assertEquals(0xFF550000.toInt(), result[2])
    }
}
