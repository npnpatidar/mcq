package com.mcqapp.data.snapshot

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.mcqapp.data.repository.editPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

/**
 * Snapshot backup state lives in its own DataStore file, NOT the settings
 * store: settings.preferences_pb is exported into every backup's
 * settings.json and included in Android cloud backup, while the folder URI,
 * device id and last-run status are device-local state that must never
 * travel. The backup rules are an allow-list, so this file is excluded
 * automatically.
 */
internal const val SNAPSHOT_DATASTORE_NAME = "snapshot"

/**
 * Builds the snapshot DataStore so a corrupt preferences file resets to empty
 * state instead of crashing Settings on first read. Shared with the corruption
 * test, which feeds it a garbage file.
 */
internal fun createSnapshotDataStore(
    scope: CoroutineScope,
    produceFile: () -> File
): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
    produceFile = produceFile
)

private var snapshotStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

@Volatile
private var snapshotStoreInstance: DataStore<Preferences>? = null

/** Drops the process-wide store between Robolectric tests (each has its own files dir). */
@androidx.annotation.VisibleForTesting
internal fun resetSnapshotDataStoreForTests() {
    synchronized(SnapshotPreferences::class.java) {
        snapshotStoreInstance = null
        snapshotStoreScope.cancel()
        snapshotStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    }
}

internal val Context.snapshotDataStore: DataStore<Preferences>
    get() {
        snapshotStoreInstance?.let { return it }
        val app = applicationContext
        return synchronized(SnapshotPreferences::class.java) {
            snapshotStoreInstance ?: createSnapshotDataStore(snapshotStoreScope) {
                app.preferencesDataStoreFile(SNAPSHOT_DATASTORE_NAME)
            }.also { snapshotStoreInstance = it }
        }
    }

object SnapshotPrefsKeys {
    val FOLDER_URI = stringPreferencesKey("folder_uri")
    val DEVICE_ID = stringPreferencesKey("device_id")
    val LAST_SNAPSHOT_AT = longPreferencesKey("last_snapshot_at")
    val LAST_CHECKED_AT = longPreferencesKey("last_checked_at")
    val LAST_SNAPSHOT_NAME = stringPreferencesKey("last_snapshot_name")
    val LAST_CONTENT_HASH = stringPreferencesKey("last_content_hash")
    val LAST_PROGRESS_HASH = stringPreferencesKey("last_progress_hash")
    val LAST_ERROR = stringPreferencesKey("last_error")
    val LAST_SNAPSHOT_BYTES = longPreferencesKey("last_snapshot_bytes")
}

/** The values the manager and Phase 2 UI read. Null keys are unset. */
data class SnapshotState(
    val folderUri: String? = null,
    val deviceId: String? = null,
    val lastSnapshotAt: Long? = null,
    val lastCheckedAt: Long? = null,
    val lastSnapshotName: String? = null,
    val lastContentHash: String? = null,
    val lastProgressHash: String? = null,
    val lastError: String? = null,
    val lastSnapshotBytes: Long? = null
)

class SnapshotPreferences(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.snapshotDataStore)

    suspend fun state(): SnapshotState = dataStore.data.first().toState()

    fun stateFlow(): Flow<SnapshotState> = dataStore.data.map { it.toState() }

    suspend fun folderUri(): String? = dataStore.data.first()[SnapshotPrefsKeys.FOLDER_URI]

    suspend fun setFolderUri(uri: String?) {
        dataStore.editPreferences { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(SnapshotPrefsKeys.FOLDER_URI)
            else prefs[SnapshotPrefsKeys.FOLDER_URI] = uri
        }
    }

    /**
     * The random device id used in progress snapshot names, generated once
     * and persisted. A corrupt stored value is replaced rather than trusted.
     */
    suspend fun deviceId(): String {
        val existing = dataStore.data.first()[SnapshotPrefsKeys.DEVICE_ID]
        if (isCanonicalUuid(existing)) return existing!!
        val created = UUID.randomUUID().toString()
        dataStore.editPreferences { it[SnapshotPrefsKeys.DEVICE_ID] = created }
        return created
    }

    internal suspend fun recordWritten(
        snapshotName: String,
        snapshotAt: Long,
        snapshotBytes: Long,
        contentHash: String,
        progressHash: String
    ) {
        dataStore.editPreferences { prefs ->
            prefs[SnapshotPrefsKeys.LAST_SNAPSHOT_AT] = snapshotAt
            prefs[SnapshotPrefsKeys.LAST_CHECKED_AT] = snapshotAt
            prefs[SnapshotPrefsKeys.LAST_SNAPSHOT_NAME] = snapshotName
            prefs[SnapshotPrefsKeys.LAST_SNAPSHOT_BYTES] = snapshotBytes
            prefs[SnapshotPrefsKeys.LAST_CONTENT_HASH] = contentHash
            prefs[SnapshotPrefsKeys.LAST_PROGRESS_HASH] = progressHash
            prefs.remove(SnapshotPrefsKeys.LAST_ERROR)
        }
    }

    /**
     * Records a run that found nothing changed. lastSnapshotAt/Name stay at
     * the last actual snapshot; lastCheckedAt moves to this check.
     */
    internal suspend fun recordChecked(checkedAt: Long) {
        dataStore.editPreferences { prefs ->
            prefs[SnapshotPrefsKeys.LAST_CHECKED_AT] = checkedAt
            prefs.remove(SnapshotPrefsKeys.LAST_ERROR)
        }
    }

    internal suspend fun recordError(message: String) {
        dataStore.editPreferences { prefs ->
            prefs[SnapshotPrefsKeys.LAST_ERROR] = message
        }
    }

    internal suspend fun clearError() {
        dataStore.editPreferences { it.remove(SnapshotPrefsKeys.LAST_ERROR) }
    }

    private fun Preferences.toState() = SnapshotState(
        folderUri = this[SnapshotPrefsKeys.FOLDER_URI],
        deviceId = this[SnapshotPrefsKeys.DEVICE_ID],
        lastSnapshotAt = this[SnapshotPrefsKeys.LAST_SNAPSHOT_AT],
        lastCheckedAt = this[SnapshotPrefsKeys.LAST_CHECKED_AT],
        lastSnapshotName = this[SnapshotPrefsKeys.LAST_SNAPSHOT_NAME],
        lastContentHash = this[SnapshotPrefsKeys.LAST_CONTENT_HASH],
        lastProgressHash = this[SnapshotPrefsKeys.LAST_PROGRESS_HASH],
        lastError = this[SnapshotPrefsKeys.LAST_ERROR],
        lastSnapshotBytes = this[SnapshotPrefsKeys.LAST_SNAPSHOT_BYTES]
    )

    companion object {
        fun isCanonicalUuid(value: String?): Boolean {
            if (value == null) return false
            return try {
                UUID.fromString(value).toString() == value.lowercase()
            } catch (e: IllegalArgumentException) {
                false
            }
        }
    }
}
