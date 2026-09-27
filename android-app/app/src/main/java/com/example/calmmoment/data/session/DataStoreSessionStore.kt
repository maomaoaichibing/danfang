package com.example.calmmoment.data.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant
import kotlinx.coroutines.flow.first

class DataStoreSessionStore(
    private val dataStore: DataStore<Preferences>,
) : SessionStore {
    override suspend fun load(): SessionSnapshot? {
        val preferences = dataStore.data.first()
        val itemId = preferences[ITEM_ID] ?: return null
        val packVersion = preferences[PACK_VERSION] ?: return null
        val selectedAt = preferences[SELECTED_AT]?.safeInstant() ?: return null
        val backgroundedMillis = preferences[BACKGROUNDED_AT]
        val backgroundedAt = backgroundedMillis?.safeInstant()
        if (backgroundedMillis != null && backgroundedAt == null) return null
        return SessionSnapshot(itemId, packVersion, selectedAt, backgroundedAt)
    }

    override suspend fun save(snapshot: SessionSnapshot) {
        dataStore.edit { preferences ->
            preferences[ITEM_ID] = snapshot.itemId
            preferences[PACK_VERSION] = snapshot.packVersion
            preferences[SELECTED_AT] = snapshot.selectedAt.toEpochMilli()
            if (snapshot.backgroundedAt == null) {
                preferences.remove(BACKGROUNDED_AT)
            } else {
                preferences[BACKGROUNDED_AT] = snapshot.backgroundedAt.toEpochMilli()
            }
        }
    }

    override suspend fun markBackgrounded(at: Instant) {
        dataStore.edit { preferences ->
            if (preferences[ITEM_ID] != null) preferences[BACKGROUNDED_AT] = at.toEpochMilli()
        }
    }

    private fun Long.safeInstant(): Instant? =
        if (this < 0) null else runCatching { Instant.ofEpochMilli(this) }.getOrNull()

    private companion object {
        val ITEM_ID = stringPreferencesKey("session_item_id")
        val PACK_VERSION = stringPreferencesKey("session_pack_version")
        val SELECTED_AT = longPreferencesKey("session_selected_at")
        val BACKGROUNDED_AT = longPreferencesKey("session_backgrounded_at")
    }
}
