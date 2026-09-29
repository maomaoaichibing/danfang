package com.example.calmmoment.domain.daily

import java.time.LocalDate

data class DailyPoolSnapshot(
    val localDate: LocalDate,
    val packId: String,
    val policyVersion: Int,
    val targetSize: Int,
    val itemIds: List<String>,
    val displayOrder: List<String>,
    val cursor: Int,
    val round: Int,
)
