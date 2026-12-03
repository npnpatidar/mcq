package com.mcqapp

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.R
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.ui.settings.SettingsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter

/**
 * Regression for the whole-bank JSON export: it used to open the picker's
 * document first and stream into it, so a failure part-way through the render
 * left a truncated `.json` at the user's URI. The export now renders into a
 * scratch file and copies only finished bytes, using the injectable `open`
 * seam to observe whether the document was touched at all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class SettingsExportTruncationTest {

    private val app: McqApplication
        get() = ApplicationProvider.getApplicationContext<Context>() as McqApplication

    @After
    fun tearDown() {
        // The failure case closes the process-wide database; never let the
        // next test inherit that closed instance.
        AppDatabase.resetInstanceForTests()
    }

    @Test
    fun aMidRenderFailureNeverOpensThePickedDocument() {
        val viewModel = SettingsViewModel(app)
        // Exporter writes its header, then fails on the first DAO query of a
        // closed database: a genuine mid-render failure, not an open failure.
        app.repository.db().close()
        var opens = 0
        val picked = ByteArrayOutputStream()
        val reported = mutableListOf<String>()

        runBlocking {
            viewModel.exportAllOn(
                Uri.parse("content://unused/export.json"),
                onError = { reported += it },
                open = { _: String -> opens++; picked }
            )
        }

        assertEquals("a failed render must not open the SAF URI", 0, opens)
        assertEquals("no truncated JSON may reach the picked document", 0, picked.size())
        assertEquals(listOf(app.getString(R.string.final_export_failed)), reported)
    }

    @Test
    fun aSuccessfulExportCopiesExactlyTheRenderedBytes() {
        val viewModel = SettingsViewModel(app)
        val expected = ByteArrayOutputStream()
        runBlocking {
            Exporter(app.repository.db()).exportAllTo(
                BufferedWriter(OutputStreamWriter(expected, Charsets.UTF_8), 1 shl 14)
            )
        }
        val picked = ByteArrayOutputStream()
        val modes = mutableListOf<String>()
        val reported = mutableListOf<String>()

        runBlocking {
            viewModel.exportAllOn(
                Uri.parse("content://unused/export.json"),
                onError = { reported += it },
                open = { mode -> modes += mode; picked }
            )
        }

        assertArrayEquals(
            "the picked document must hold exactly the rendered bytes",
            expected.toByteArray(),
            picked.toByteArray()
        )
        assertEquals(listOf("wt"), modes)
        assertTrue("no failure should be reported: $reported", reported.isEmpty())
        assertTrue("export must still be the same format", String(picked.toByteArray(), Charsets.UTF_8)
            .startsWith("{\"version\":2"))
    }
}
