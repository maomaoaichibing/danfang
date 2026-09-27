package com.example.calmmoment.data.session

import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant

interface SessionStore {
    suspend fun load(): SessionSnapshot?
    suspend fun save(snapshot: SessionSnapshot)
    suspend fun markBackgrounded(at: Instant)
}
