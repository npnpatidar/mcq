package com.mcqapp

import com.mcqapp.data.snapshot.SnapshotListEntry
import com.mcqapp.data.snapshot.SnapshotNaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Pure-JVM naming/timestamp/sorting rules; no Android or database. */
class SnapshotNamingTest {

    @Test
    fun contentBlobNamesCarryTheHash16() {
        val hash = snapshotHash("library")
        val name = SnapshotNaming.contentBlobName(hash)
        assertEquals("content-${hash.take(16)}.zip", name)
        assertEquals(hash.take(16), SnapshotNaming.parseContentName(name))
        assertNull(SnapshotNaming.parseContentName("content-${hash.take(16)}.zip.tmp"))
        assertNull(SnapshotNaming.parseContentName("content-${hash.take(15)}.zip"))
        assertNull(SnapshotNaming.parseContentName("content-${hash.take(16).uppercase()}.zip"))
        assertNull(SnapshotNaming.parseContentName("other-content-${hash.take(16)}.zip"))
    }

    @Test
    fun contentBlobNameRejectsAMalformedHash() {
        assertThrows(IllegalArgumentException::class.java) {
            SnapshotNaming.contentBlobName("not-a-hash")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SnapshotNaming.contentBlobName("A".repeat(64))
        }
    }

    @Test
    fun progressNamesUseUtcAndTheDeviceId8() {
        val timestamp = Instant.parse("2026-12-31T10:20:30Z").toEpochMilli()
        assertEquals("20261231-102030", SnapshotNaming.formatTimestamp(timestamp))
        assertEquals(timestamp, SnapshotNaming.parseTimestamp("20261231-102030"))

        val name = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, timestamp)
        assertEquals("progress-11111111-20261231-102030.zip", name)
        val parsed = SnapshotNaming.parseProgressName(name)
        assertNotNull(parsed)
        assertEquals(SNAPSHOT_TEST_DEVICE8, parsed!!.deviceId8)
        assertEquals(timestamp, parsed.timestampMs)
    }

    @Test
    fun malformedProgressNamesAreRejected() {
        assertNull(SnapshotNaming.parseProgressName("progress-11111111-20261340-000000.zip"))
        assertNull(SnapshotNaming.parseProgressName("progress-11111111-20261231-250000.zip"))
        assertNull(SnapshotNaming.parseProgressName("progress-11111111-20261231-102030.zip.tmp"))
        assertNull(SnapshotNaming.parseProgressName("progress-1111111-20261231-102030.zip"))
        assertNull(SnapshotNaming.parseProgressName("progress-GGGGGGGG-20261231-102030.zip"))
        assertNull(SnapshotNaming.parseProgressName("notes.txt"))
    }

    @Test
    fun tempAndManagedNamesOnlyMatchOurProtocol() {
        val hash = snapshotHash("library")
        val progress = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, 1_800_000_000_000L)
        val content = SnapshotNaming.contentBlobName(hash)
        assertTrue(SnapshotNaming.isManagedName(progress))
        assertTrue(SnapshotNaming.isManagedName(content))
        assertFalse(SnapshotNaming.isManagedName("syncthing.tmp"))
        assertFalse(SnapshotNaming.isManagedName("content-${hash.take(16)}.zip.tmp"))
        assertEquals("$progress.tmp", SnapshotNaming.tempName(progress))
        assertTrue(SnapshotNaming.isTempName("$progress.tmp"))
        assertTrue(SnapshotNaming.isTempName("$content.tmp"))
        assertFalse(SnapshotNaming.isTempName("foreign.zip.tmp"))
    }

    @Test
    fun timestampsRoundTripAtDayAndYearBoundaries() {
        val values = listOf(
            Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(),
            Instant.parse("2026-12-31T23:59:59Z").toEpochMilli(),
            Instant.parse("2024-02-29T12:00:00Z").toEpochMilli()
        )
        for (value in values) {
            assertEquals(value, SnapshotNaming.parseTimestamp(SnapshotNaming.formatTimestamp(value)))
        }
    }

    @Test
    fun listEntriesSortNewestFirst() {
        fun entry(name: String, exportedAt: Long) = SnapshotListEntry(
            name = name,
            exportedAt = exportedAt,
            deviceId = SNAPSHOT_TEST_DEVICE,
            papers = 1,
            questions = 1,
            reviews = 0,
            attempts = 0,
            bookmarks = 0,
            sizeBytes = 1,
            contentHash = snapshotHash("x"),
            contentBlobName = "content-x.zip",
            contentBlobPresent = true,
            contentBlobSizeBytes = 1
        )
        val entries = listOf(
            entry("progress-11111111-20260101-000000.zip", 100L),
            entry("progress-11111111-20260103-000000.zip", 300L),
            entry("progress-11111111-20260102-000000.zip", 200L),
            entry("progress-22222222-20260103-000000.zip", 300L)
        )
        val sorted = entries.sortedWith(SnapshotListEntry.NEWEST_FIRST)
        assertEquals(300L, sorted[0].exportedAt)
        assertEquals("progress-22222222-20260103-000000.zip", sorted[0].name)
        assertEquals("progress-11111111-20260103-000000.zip", sorted[1].name)
        assertEquals(200L, sorted[2].exportedAt)
        assertEquals(100L, sorted[3].exportedAt)
    }
}
