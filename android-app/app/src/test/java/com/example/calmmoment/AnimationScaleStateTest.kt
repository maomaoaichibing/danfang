package com.example.calmmoment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationScaleStateTest {
    @Test
    fun `refresh reflects animation setting changed while activity was away`() {
        var scale = 1f
        val state = AnimationScaleState { scale }
        assertFalse(state.reduceMotion)

        scale = 0f
        state.refresh()

        assertTrue(state.reduceMotion)
    }
}
