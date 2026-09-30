package com.example.calmmoment.domain.daily

data class DailyPoolOpenPolicy(
    val regenerateOnFirstOpen: Boolean,
    val seedSalt: String?,
) {
    companion object {
        val Release = DailyPoolOpenPolicy(
            regenerateOnFirstOpen = false,
            seedSalt = null,
        )

        fun debug(processNonce: String): DailyPoolOpenPolicy {
            require(processNonce.isNotBlank()) { "process nonce must not be blank" }
            return DailyPoolOpenPolicy(
                regenerateOnFirstOpen = true,
                seedSalt = processNonce,
            )
        }
    }
}
