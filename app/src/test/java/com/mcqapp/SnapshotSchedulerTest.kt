package com.mcqapp

import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.PersistableBundle
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotJobService
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.SnapshotScheduler
import com.mcqapp.data.snapshot.resetSnapshotDataStoreForTests
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset

/**
 * The hourly schedule uses the framework JobScheduler (no WorkManager) and the
 * manifest declares the job service and the boot-completed permission that
 * setPersisted requires. CI x86_64 is authoritative for Robolectric tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SnapshotSchedulerTest {

    private lateinit var context: Context
    private lateinit var scheduler: JobScheduler
    private val testUri = Uri.parse("content://com.mcqapp.test/tree/snapshots")

    @Before
    fun setUp() {
        resetSnapshotDataStoreForTests()
        context = ApplicationProvider.getApplicationContext()
        scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        SnapshotScheduler.cancel(context)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                testUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        runBlocking { SnapshotPreferences(context).setFolderUri(null) }
    }

    @After
    fun tearDown() {
        SnapshotScheduler.cancel(context)
        runBlocking { SnapshotPreferences(context).setFolderUri(null) }
        resetSnapshotDataStoreForTests()
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                testUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    @Test
    fun manifestDeclaresTheSnapshotServiceAndBootPermission() {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        assertTrue(
            "setPersisted(true) needs RECEIVE_BOOT_COMPLETED in the manifest",
            packageInfo.requestedPermissions?.contains(
                android.Manifest.permission.RECEIVE_BOOT_COMPLETED
            ) == true
        )
        val info = context.packageManager.getServiceInfo(
            ComponentName(context, SnapshotJobService::class.java),
            0
        )
        assertFalse("the job service must not be exported", info.exported)
        assertEquals(
            "the job service must require BIND_JOB_SERVICE",
            "android.permission.BIND_JOB_SERVICE",
            info.permission
        )
    }

    @Test
    fun intervalIsOneHour() {
        assertEquals(3_600_000L, SnapshotScheduler.INTERVAL_MS)
    }

    @Test
    fun scheduleRegistersAPersistedPeriodicJobAndCancelRemovesIt() {
        val shadow = shadowOf(scheduler)
        assertNull(shadow.getPendingJob(SnapshotScheduler.JOB_ID))

        SnapshotScheduler.schedule(context)
        val job = shadow.getPendingJob(SnapshotScheduler.JOB_ID)
        assertNotNull("the snapshot job must be scheduled", job)
        assertEquals(SnapshotScheduler.INTERVAL_MS, job!!.intervalMillis)
        assertTrue("the job must survive reboots", job.isPersisted)
        assertTrue("snapshots must not wait for device idle", !job.isRequireDeviceIdle)
        assertTrue("snapshots must run on battery", !job.isRequireCharging)
        assertEquals(
            ComponentName(context.applicationContext, SnapshotJobService::class.java),
            job.service
        )

        SnapshotScheduler.cancel(context)
        assertNull(shadow.getPendingJob(SnapshotScheduler.JOB_ID))
    }

    @Test
    fun startupReconciliationCancelsWithoutAFolder() = runBlocking {
        SnapshotScheduler.schedule(context)
        assertNotNull(shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID))
        runBlocking { SnapshotPreferences(context).setFolderUri(null) }
        SnapshotScheduler.syncFromPreferences(context)
        assertNull(shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID))
    }

    @Test
    fun startupReconciliationSchedulesConfiguredFolderWithPermission() = runBlocking {
        runBlocking { SnapshotPreferences(context).setFolderUri(testUri.toString()) }
        context.contentResolver.takePersistableUriPermission(
            testUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        assertNull(shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID))
        SnapshotScheduler.syncFromPreferences(context)
        val job = shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID)
        assertNotNull("configured + permission must schedule", job)
        assertEquals(
            ComponentName(context.applicationContext, SnapshotJobService::class.java),
            job!!.service
        )
        assertEquals(SnapshotScheduler.INTERVAL_MS, job.intervalMillis)
        assertTrue(job.isPersisted)
    }

    @Test
    fun startupReconciliationKeepsAnExistingPendingJobWithoutRescheduling() = runBlocking {
        runBlocking { SnapshotPreferences(context).setFolderUri(testUri.toString()) }
        context.contentResolver.takePersistableUriPermission(
            testUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        SnapshotScheduler.syncFromPreferences(context)
        val before = shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID)
        assertNotNull(before)
        SnapshotScheduler.syncFromPreferences(context)
        val after = shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID)
        assertSame("the pending job must not be replaced/restarted", before, after)
    }

    @Test
    fun startupReconciliationCancelsWhenPermissionWasLost() = runBlocking {
        runBlocking { SnapshotPreferences(context).setFolderUri(testUri.toString()) }
        SnapshotScheduler.schedule(context)
        assertNotNull(shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID))
        SnapshotScheduler.syncFromPreferences(context)
        assertNull(shadowOf(scheduler).getPendingJob(SnapshotScheduler.JOB_ID))
    }

    @Test
    fun jobServiceRunsTheSnapshotManagerAndFinishesTheJob() {
        val app = ApplicationProvider.getApplicationContext<McqApplication>()
        assertTrue(app is TestMcqApplication)
        val workDir = Files.createTempDirectory("snapshot-job").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val folder = InMemorySnapshotFolder()
        val prefs = SnapshotPreferences(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(workDir, "snapshot.preferences_pb")
            }
        )
        runBlocking { prefs.setFolderUri("in-memory://job") }
        val manager = SnapshotManager(
            db = app.repository.db(),
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = File(workDir, "cache").apply { mkdirs() },
            appVersion = "test-1.0",
            readSettings = { app.repository.settingsSnapshot() },
            readInProgress = { app.repository.testProgressForBackup() },
            clock = { 1_800_000_000_000L },
            zone = ZoneOffset.UTC
        )
        app.snapshotManagerForTests = manager
        val controller = Robolectric.buildService(SnapshotJobService::class.java).create()
        val service = controller.get()
        val shadowService =
            shadowOf(service) as org.robolectric.shadows.ShadowJobService
        try {
            val params = jobParameters()
            assertTrue(service.onStartJob(params))
            val deadline = System.currentTimeMillis() + 30_000
            while (System.currentTimeMillis() < deadline) {
                if (shadowService.isJobFinished) break
                Thread.sleep(10)
            }
            assertTrue(
                "onStartJob must call jobFinished after writeSnapshot",
                shadowService.isJobFinished
            )
            assertTrue(
                "the job must have written through the test snapshot manager",
                folder.names().any { it.startsWith("progress-") }
            )
            assertFalse("a stopped periodic job asks for no immediate retry",
                service.onStopJob(params))
        } finally {
            app.snapshotManagerForTests = null
            controller.destroy()
            scope.cancel()
            workDir.deleteRecursively()
        }
    }

    private fun jobParameters(): JobParameters {
        val ctor = JobParameters::class.java.declaredConstructors.firstOrNull {
            it.parameterTypes.size == 13
        } ?: error("no 13-arg JobParameters constructor")
        ctor.isAccessible = true
        return ctor.newInstance(
            null as IBinder?,
            "snapshot-test",
            SnapshotScheduler.JOB_ID,
            PersistableBundle(),
            Bundle(),
            null,
            0,
            false,
            false,
            false,
            null,
            null,
            null
        ) as JobParameters
    }
}
