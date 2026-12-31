package com.mcqapp

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.mcqapp.data.snapshot.SnapshotPrefsKeys
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.createSnapshotDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Pure-JVM DataStore test for the snapshot preferences file. */
class SnapshotPreferencesTest {

    private fun withStore(
        block: suspend (DataStore<Preferences>, SnapshotPreferences) -> Unit
    ) = runBlocking {
        val dir = Files.createTempDirectory("snapshot-prefs").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) {
                File(dir, "snapshot.preferences_pb")
            }
            block(store, SnapshotPreferences(store))
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    private fun withPrefs(block: suspend (SnapshotPreferences) -> Unit) =
        withStore { _, prefs -> block(prefs) }

    @Test
    fun freshStateIsEmptyAndFolderUriRoundTrips() = withPrefs { prefs ->
        val initial = prefs.state()
        assertNull(initial.folderUri)
        assertNull(initial.deviceId)
        assertNull(initial.lastSnapshotAt)
        assertNull(initial.lastError)

        prefs.setFolderUri("content://tree/primary%3AMCQ")
        assertEquals("content://tree/primary%3AMCQ", prefs.folderUri())
        assertEquals("content://tree/primary%3AMCQ", prefs.state().folderUri)

        prefs.setFolderUri(null)
        assertNull(prefs.folderUri())
    }

    @Test
    fun deviceIdIsGeneratedOnceThenStableAndValid() = withPrefs { prefs ->
        val first = prefs.deviceId()
        assertTrue(SnapshotPreferences.isCanonicalUuid(first))
        assertEquals(first, UUID.fromString(first).toString())
        assertEquals(first, prefs.deviceId())
        assertEquals(first, prefs.state().deviceId)
    }

    @Test
    fun canonicalUuidValidatorRejectsMalformedAndDeviceIdIsStable() = withPrefs { prefs ->
        assertFalse(SnapshotPreferences.isCanonicalUuid("not-a-uuid"))
        assertFalse(SnapshotPreferences.isCanonicalUuid(""))
        assertFalse(SnapshotPreferences.isCanonicalUuid(null))
        assertFalse(SnapshotPreferences.isCanonicalUuid("1-1-1-1-1"))
        val first = prefs.deviceId()
        val second = prefs.deviceId()
        assertEquals(first, second)
        assertNotEquals("", second)
    }

    @Test
    fun recordWrittenSetsAllFieldsAndClearsError() = withPrefs { prefs ->
        prefs.recordError("boom")
        assertEquals("boom", prefs.state().lastError)

        prefs.setFolderUri("content://tree/x")
        prefs.recordWritten(
            snapshotName = "progress-11111111-20261231-102030.zip",
            snapshotAt = 500L,
            snapshotBytes = 1234L,
            contentHash = snapshotHash("content"),
            progressHash = snapshotHash("progress")
        )
        val state = prefs.state()
        assertEquals("progress-11111111-20261231-102030.zip", state.lastSnapshotName)
        assertEquals(500L, state.lastSnapshotAt)
        assertEquals(500L, state.lastCheckedAt)
        assertEquals(1234L, state.lastSnapshotBytes)
        assertEquals(snapshotHash("content"), state.lastContentHash)
        assertEquals(snapshotHash("progress"), state.lastProgressHash)
        assertNull(state.lastError)
        assertEquals("content://tree/x", state.folderUri)
    }

    @Test
    fun recordCheckedMovesOnlyLastCheckedAndKeepsLastSnapshot() = withPrefs { prefs ->
        prefs.recordWritten(
            snapshotName = "progress-11111111-20261231-102030.zip",
            snapshotAt = 500L,
            snapshotBytes = 10L,
            contentHash = snapshotHash("c"),
            progressHash = snapshotHash("p")
        )
        prefs.recordError("old error")
        prefs.recordChecked(900L)
        val state = prefs.state()
        assertEquals(500L, state.lastSnapshotAt)
        assertEquals(900L, state.lastCheckedAt)
        assertEquals("progress-11111111-20261231-102030.zip", state.lastSnapshotName)
        assertNull(state.lastError)
    }

    @Test
    fun stateFlowExposesTheSameValues() = withPrefs { prefs ->
        prefs.setFolderUri("content://tree/y")
        assertEquals("content://tree/y", prefs.stateFlow().first().folderUri)
    }

    @Test
    fun corruptStoredDeviceIdIsRepairedToCanonicalUuidAndPersisted() =
        withStore { store, prefs ->
            store.edit { it[SnapshotPrefsKeys.DEVICE_ID] = "not-a-uuid" }
            assertEquals("not-a-uuid", store.data.first()[SnapshotPrefsKeys.DEVICE_ID])
            val repaired = prefs.deviceId()
            assertTrue(SnapshotPreferences.isCanonicalUuid(repaired))
            assertEquals(repaired, UUID.fromString(repaired).toString())
            assertEquals(repaired, store.data.first()[SnapshotPrefsKeys.DEVICE_ID])
            assertEquals(repaired, prefs.deviceId())
        }

    @Test
    fun corruptDataStoreFileResetsToEmptyStateInsteadOfCrashing() = runBlocking {
        val dir = Files.createTempDirectory("snapshot-corrupt").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val file = File(dir, "snapshot.preferences_pb")
            file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
            val store = createSnapshotDataStore(scope) { file }
            val prefs = SnapshotPreferences(store)
            val state = prefs.state()
            assertNull(state.folderUri)
            assertNull(state.lastSnapshotAt)
            // The store remains usable after the corruption reset.
            assertTrue(SnapshotPreferences.isCanonicalUuid(prefs.deviceId()))
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }
}
