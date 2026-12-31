package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedWriter
import java.io.StringWriter

/**
 * Pins the shape of the plain-JSON export: the default export still carries
 * bookmarks, attempts and schedules for the share/re-import paths, while the
 * split-snapshot content blob passes all three flags false and gets empty
 * tails. CI x86_64 is authoritative for this Room-backed test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExporterSnapshotShapeTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        SnapshotDbFixtures.seed(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun export(
        withScheduling: Boolean = true,
        withBookmarks: Boolean = true,
        withAttempts: Boolean = true
    ): String {
        val text = StringWriter()
        val writer = BufferedWriter(text)
        Exporter(db).exportAllTo(
            writer,
            withScheduling = withScheduling,
            withBookmarks = withBookmarks,
            withAttempts = withAttempts
        )
        writer.flush()
        return text.toString()
    }

    @Test
    fun defaultExportCarriesBookmarksAttemptsAndScheduling() = runBlocking {
        // Call the real defaults with NO flags so a changed default is caught.
        val text = StringWriter()
        val writer = BufferedWriter(text)
        Exporter(db).exportAllTo(writer)
        writer.flush()
        val root = Json.parseToJsonElement(text.toString()).jsonObject
        assertEquals(1, root.getValue("bookmarks").jsonArray.size)
        assertEquals(1, root.getValue("attempts").jsonArray.size)
        assertTrue(
            "default export must keep the schedule map",
            root.getValue("scheduling").jsonObject.isNotEmpty()
        )
    }

    @Test
    fun snapshotContentShapeHasEmptyBookmarksAttemptsAndSchedulingTails() = runBlocking {
        val root = Json.parseToJsonElement(
            export(withScheduling = false, withBookmarks = false, withAttempts = false)
        ).jsonObject
        assertTrue(root.getValue("bookmarks").jsonArray.isEmpty())
        assertTrue(root.getValue("attempts").jsonArray.isEmpty())
        assertTrue(root.getValue("scheduling").jsonObject.isEmpty())
        assertTrue(root.getValue("papers").jsonArray.isNotEmpty())
    }
}
