package com.mcqapp.data.snapshot

import android.app.job.JobParameters
import android.app.job.JobService
import com.mcqapp.McqApplication
import com.mcqapp.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Runs one snapshot attempt for the periodic job and always calls
 * [jobFinished] when the work was not stopped. The work is a single, idempotent
 * write; a failure is recorded in snapshot preferences by [SnapshotManager]
 * and never crashes the process.
 */
class SnapshotJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var stopped = false

    @Volatile
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as? McqApplication
        if (app == null) {
            Logger.w("SNAPSHOT", "SnapshotJobService needs McqApplication; skipping this run")
            return false
        }
        stopped = false
        running = scope.launch {
            try {
                val result = app.snapshotManager.writeSnapshot()
                Logger.i("SNAPSHOT", "Scheduled snapshot finished: $result")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SNAPSHOT", "Scheduled snapshot failed", e)
            } finally {
                // A stopped job must not report jobFinished after onStopJob.
                if (!stopped) {
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped = true
        running?.cancel()
        running = null
        // The periodic job recurs on its own; do not ask for an immediate retry.
        return false
    }

    override fun onDestroy() {
        stopped = true
        running?.cancel()
        running = null
        scope.cancel()
        super.onDestroy()
    }
}
