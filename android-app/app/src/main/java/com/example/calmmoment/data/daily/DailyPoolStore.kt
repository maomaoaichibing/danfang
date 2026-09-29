package com.example.calmmoment.data.daily

import com.example.calmmoment.domain.daily.DailyPoolSnapshot

interface DailyPoolStore {
    suspend fun installId(): String
    suspend fun load(): DailyPoolSnapshot?
    suspend fun save(snapshot: DailyPoolSnapshot)
}
