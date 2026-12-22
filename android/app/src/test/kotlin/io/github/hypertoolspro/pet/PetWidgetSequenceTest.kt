package io.github.hypertoolspro.pet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetWidgetSequenceTest {
    @Test
    fun shortSequencesArePaddedWithIdleFrames() {
        val frames = PetMotion.entries.take(4).flatMap { motion ->
            List(2) { index -> PetWidgetFrame(motion, index * 100L) }
        }

        val fitted = PetWidgetSequence.fitWidgetFrames(frames)

        assertEquals(PetWidgetSequence.CAPACITY, fitted.size)
        assertEquals(frames, fitted.take(frames.size))
        assertTrue(fitted.drop(frames.size).all { it.motion == PetMotion.Idle })
    }

    @Test
    fun oversizedSequencesAreThinnedWithoutDroppingMotions() {
        val frames = PetMotion.entries.flatMap { motion ->
            List(9) { index -> PetWidgetFrame(motion, index * 100L) }
        }

        val fitted = PetWidgetSequence.fitWidgetFrames(frames)

        assertEquals(PetWidgetSequence.CAPACITY, fitted.size)
        assertEquals(PetMotion.entries.toSet(), fitted.map { it.motion }.toSet())
        assertTrue(fitted.groupBy { it.motion }.values.all { it.size <= 9 })
    }

    @Test
    fun exactSequenceIsLeftUntouched() {
        val frames = List(PetWidgetSequence.CAPACITY) { index ->
            PetWidgetFrame(PetMotion.Idle, index.toLong())
        }

        assertEquals(frames, PetWidgetSequence.fitWidgetFrames(frames))
    }
}
