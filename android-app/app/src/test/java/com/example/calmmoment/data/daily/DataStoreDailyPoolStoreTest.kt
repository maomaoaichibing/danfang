package com.example.calmmoment.data.daily

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreDailyPoolStoreTest {
    @Test
    fun `install id is a generated UUID and remains stable`() = runTest {
        val store = store("install").store
        val first = store.installId()

        assertEquals(first, store.installId())
        assertTrue(Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$").matches(first))
        assertNotEquals(System.getProperty("user.name"), first)
    }

    @Test
    fun `daily snapshot round trips and corrupt state is ignored`() = runTest {
        val fixture = store("roundtrip")
        val store = fixture.store
        val snapshot = DailyPoolSnapshot(
            LocalDate.of(2026, 9, 29), "pack-1", 2, 4,
            listOf("a", "b", "c", "d"), listOf("c", "a", "d", "b"), 2, 1,
        )
        store.save(snapshot)
        assertEquals(snapshot, store.load())

        fixture.dataStore.edit {
            it[stringPreferencesKey("daily_local_date")] = "not-a-date"
            it[stringPreferencesKey("daily_item_ids")] = "["
        }
        assertNull(store.load())
    }

    private fun TestScope.store(name: String): Fixture {
        val file = File(requireNotNull(System.getProperty("java.io.tmpdir")), "danfang-$name-${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        return Fixture(DataStoreDailyPoolStore(dataStore), dataStore)
    }

    private data class Fixture(
        val store: DataStoreDailyPoolStore,
        val dataStore: DataStore<Preferences>,
    )
}
