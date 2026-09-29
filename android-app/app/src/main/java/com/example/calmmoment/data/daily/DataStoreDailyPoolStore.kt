package com.example.calmmoment.data.daily

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

class DataStoreDailyPoolStore(
    private val dataStore: DataStore<Preferences>,
) : DailyPoolStore {
    override suspend fun installId(): String {
        dataStore.data.first()[INSTALL_ID]?.let { return it }
        var value = ""
        dataStore.edit { preferences ->
            value = preferences[INSTALL_ID] ?: UUID.randomUUID().toString().also {
                preferences[INSTALL_ID] = it
            }
        }
        return value
    }

    override suspend fun load(): DailyPoolSnapshot? = runCatching {
        val preferences = dataStore.data.first()
        val date = LocalDate.parse(requireNotNull(preferences[LOCAL_DATE]))
        val packId = requireNotNull(preferences[PACK_ID])
        val policyVersion = requireNotNull(preferences[POLICY_VERSION])
        val targetSize = requireNotNull(preferences[TARGET_SIZE])
        val itemIds = decodeList(requireNotNull(preferences[ITEM_IDS]))
        val displayOrder = decodeList(requireNotNull(preferences[DISPLAY_ORDER]))
        val cursor = requireNotNull(preferences[CURSOR])
        val round = requireNotNull(preferences[ROUND])
        require(targetSize >= 0 && itemIds.size == targetSize)
        require(displayOrder.size == targetSize && displayOrder.toSet() == itemIds.toSet())
        require(cursor in 0..(displayOrder.lastIndex.coerceAtLeast(0)))
        require(round >= 0)
        DailyPoolSnapshot(date, packId, policyVersion, targetSize, itemIds, displayOrder, cursor, round)
    }.getOrNull()

    override suspend fun save(snapshot: DailyPoolSnapshot) {
        dataStore.edit { preferences ->
            preferences[LOCAL_DATE] = snapshot.localDate.toString()
            preferences[PACK_ID] = snapshot.packId
            preferences[POLICY_VERSION] = snapshot.policyVersion
            preferences[TARGET_SIZE] = snapshot.targetSize
            preferences[ITEM_IDS] = encodeList(snapshot.itemIds)
            preferences[DISPLAY_ORDER] = encodeList(snapshot.displayOrder)
            preferences[CURSOR] = snapshot.cursor
            preferences[ROUND] = snapshot.round
        }
    }

    private fun encodeList(values: List<String>): String =
        JsonArray(values.map(::JsonPrimitive)).toString()

    private fun decodeList(value: String): List<String> =
        Json.parseToJsonElement(value).let { element ->
            require(element is JsonArray)
            element.map { it.jsonPrimitive.content }
        }

    private companion object {
        val INSTALL_ID = stringPreferencesKey("daily_install_id")
        val LOCAL_DATE = stringPreferencesKey("daily_local_date")
        val PACK_ID = stringPreferencesKey("daily_pack_id")
        val POLICY_VERSION = intPreferencesKey("daily_policy_version")
        val TARGET_SIZE = intPreferencesKey("daily_target_size")
        val ITEM_IDS = stringPreferencesKey("daily_item_ids")
        val DISPLAY_ORDER = stringPreferencesKey("daily_display_order")
        val CURSOR = intPreferencesKey("daily_cursor")
        val ROUND = intPreferencesKey("daily_round")
    }
}
