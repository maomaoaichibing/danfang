package com.example.calmmoment.feature.experience

data class ExperienceTimeline(
    val itemId: String,
    val revealAtMillis: List<Long>,
    val elapsedMillis: Long = 0L,
) {
    fun visibleBeatCount(
        elapsedMillis: Long,
        revealAll: Boolean,
    ): Int = if (revealAll) {
        revealAtMillis.size
    } else {
        revealAtMillis.count { elapsedMillis >= it }
    }

    fun advance(nextItemId: String, deltaMillis: Long): ExperienceTimeline =
        if (nextItemId != itemId) {
            copy(itemId = nextItemId, elapsedMillis = 0L)
        } else {
            copy(elapsedMillis = elapsedMillis + deltaMillis.coerceAtLeast(0L))
        }
}
