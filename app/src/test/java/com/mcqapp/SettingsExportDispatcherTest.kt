package com.mcqapp

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.R
import com.mcqapp.ui.settings.SettingsViewModel
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.concurrent.Executors

/**
 * "Export all data (JSON)" used to serialize the whole bank and write the
 * file on the calling dispatcher; `backupAll`/`restoreBackup` in the same
 * file wrap in `Dispatchers.IO`, and the JSON export was the one sibling
 * that never hopped.
 *
 * What is tested here is the seam, not the UI gesture: the body must run on
 * the dispatcher it is given. A single-threaded executor acts as the
 * recording dispatcher — whichever thread invoked the body (and the stream
 * open, which happens inside the same context) is the proof. The public
 * `exportAll` hard-codes `Dispatchers.IO` exactly like its siblings;
 * observing THAT call needs instrumentation and is pinned by review, which
 * is stated plainly in the commit message.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class SettingsExportDispatcherTest {

    @Test
    fun theExportBodyRunsOnTheDispatcherItIsGiven() {
        // The worker is recorded, not looked up by name: kotlinx-coroutines
        // decorates worker thread names with " @coroutine#<id>" whenever its
        // debug mode is on (a per-run condition), so the name is not the
        // contract — the thread is.
        var worker: Thread? = null
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "export-recording").also { worker = it }
        }
        val dispatcher = executor.asCoroutineDispatcher()
        val viewModel = SettingsViewModel(
            ApplicationProvider.getApplicationContext() as McqApplication
        )
        try {
            var openedOn: Thread? = null
            val wrote = ByteArrayOutputStream()
            runBlocking {
                viewModel.exportAllOn(
                    Uri.parse("content://unused/export.json"),
                    onError = {},
                    dispatcher = dispatcher,
                    open = { _: String ->
                        openedOn = Thread.currentThread()
                        // Fake sink: the exporter is under test, not the file.
                        object : OutputStream() {
                            override fun write(b: Int) = Unit
                            override fun write(b: ByteArray, off: Int, len: Int) {
                                wrote.write(b, off, len)
                            }
                        }
                    }
                )
            }
            assertSame(
                "the export body must run on the given dispatcher, not on the caller",
                worker, openedOn
            )
            assertNotEquals(Thread.currentThread(), openedOn)
            // The body did not just hop — the exporter walked the (empty) bank.
            assertTrue("export produced no bytes: ${wrote.size()}", wrote.size() > 0)
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun aStreamThatFailsToOpenIsReported() {
        val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "export-recording") }
        val dispatcher = executor.asCoroutineDispatcher()
        val viewModel = SettingsViewModel(
            ApplicationProvider.getApplicationContext() as McqApplication
        )
        try {
            val reported = mutableListOf<String>()
            runBlocking {
                viewModel.exportAllOn(
                    Uri.parse("content://unused/export.json"),
                    onError = { reported += it },
                    dispatcher = dispatcher,
                    open = { _: String -> null }
                )
            }
            val friendly = ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.final_open_for_write_failed)
            assertEquals(listOf(friendly), reported)
            assertFalse(
                "raw failure detail must not reach the learner: $reported",
                reported.any { "Exception" in it || "null" in it }
            )
        } finally {
            executor.shutdown()
        }
    }
}
