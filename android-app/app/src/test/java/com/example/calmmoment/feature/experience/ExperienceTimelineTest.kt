package com.example.calmmoment.feature.experience

import org.junit.Assert.assertEquals
import org.junit.Test

class ExperienceTimelineTest {
    private val timeline = ExperienceTimeline(
        itemId = "item-a",
        revealAtMillis = listOf(0L, 1_000L, 2_500L),
    )

    @Test
    fun `beat count changes on exact boundaries`() {
        assertEquals(0, timeline.visibleBeatCount(-1, revealAll = false))
        assertEquals(1, timeline.visibleBeatCount(0, revealAll = false))
        assertEquals(1, timeline.visibleBeatCount(999, revealAll = false))
        assertEquals(2, timeline.visibleBeatCount(1_000, revealAll = false))
        assertEquals(3, timeline.visibleBeatCount(2_500, revealAll = false))
    }

    @Test
    fun `new item resets elapsed time instead of inheriting prior progress`() {
        val advanced = timeline.advance(nextItemId = "item-a", deltaMillis = 1_400)
        val reset = advanced.advance(nextItemId = "item-b", deltaMillis = 900)

        assertEquals(1_400, advanced.elapsedMillis)
        assertEquals(0, reset.elapsedMillis)
        assertEquals(1, reset.visibleBeatCount(reset.elapsedMillis, revealAll = false))
    }

    @Test
    fun `reduce motion reveals every beat without waiting`() {
        assertEquals(3, timeline.visibleBeatCount(0, revealAll = true))
    }
}
