package com.mcqapp.data.snapshot

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import com.mcqapp.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hourly snapshot scheduling through the framework [JobScheduler] — no
 * WorkManager and no new dependency. The job is persisted across reboots
 * (which is why the manifest asks for RECEIVE_BOOT_COMPLETED, a normal
 * permission). JobScheduler is inexact: Doze and battery optimisations may
 * delay a run past the hour, so this is a best-effort hourly backup, not an
 * exact alarm.
 */
object SnapshotScheduler {

    const val JOB_ID = 7100

    /** One hour; JobScheduler's periodic minimum is 15 minutes. */
    const val INTERVAL_MS = 60L * 60L * 1000L

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        val info = JobInfo.Builder(
            JOB_ID,
            ComponentName(context.applicationContext, SnapshotJobService::class.java)
        )
            .setPeriodic(INTERVAL_MS)
            .setPersisted(true)
            // Offline folder writes: no network constraint, no charging/device
            // idle requirement. The manager skips when nothing changed.
            .build()
        try {
            val result = scheduler.schedule(info)
            if (result != JobScheduler.RESULT_SUCCESS) {
                Logger.w("SNAPSHOT", "JobScheduler refused the snapshot job (result=$result)")
            }
        } catch (e: Exception) {
            Logger.e("SNAPSHOT", "Could not schedule the snapshot job", e)
        }
    }

    /** Whether [pending] already describes this periodic job in this app. */
    internal fun isCurrentJob(pending: JobInfo?, context: Context): Boolean {
        if (pending == null) return false
        val expected = ComponentName(
            context.applicationContext,
            SnapshotJobService::class.java
        )
        return pending.service == expected &&
            pending.isPeriodic &&
            pending.isPersisted &&
            pending.intervalMillis == INTERVAL_MS
    }

    fun cancel(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        runCatching { scheduler.cancel(JOB_ID) }
            .onFailure { Logger.w("SNAPSHOT", "Could not cancel the snapshot job", it) }
    }

    /**
     * Cheap app-start reconciliation: keep the periodic job only while a
     * folder is configured and its persisted permission is still held. Reads
     * only the snapshot DataStore (never Room or settings), on IO.
     */
    suspend fun syncFromPreferences(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = SnapshotPreferences(appContext)
        val uri = prefs.folderUri()
        if (uri.isNullOrBlank()) {
            cancel(appContext)
            return@withContext
        }
        if (SnapshotFolderPermissions.isHeld(appContext, uri)) {
            val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE)
                as? JobScheduler
            val pending = runCatching { scheduler?.getPendingJob(JOB_ID) }.getOrNull()
            // Re-scheduling an existing id replaces the pending job and
            // restarts its period; only schedule when it is absent or stale.
            if (!isCurrentJob(pending, appContext)) schedule(appContext)
        } else {
            cancel(appContext)
        }
    }
}
