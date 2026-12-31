package com.mcqapp

import com.mcqapp.data.backup.SnapshotFormat
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.pruneSnapshotFolder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** Pure-JVM folder pruning (no Android, no database). */
class SnapshotPrunerTest {

    private val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
    private val zone = ZoneOffset.UTC

    @Test
    fun prunesExpiredProgressAndUnreferencedBlobsButKeepsReferencedOnes() = runBlocking {
        val oldHash = snapshotHash("old")
        val newHash = snapshotHash("new")
        val unreferencedHash = snapshotHash("orphan")
        val oldTime = now - 40 * 86_400_000L
        val oldName = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, oldTime)
        val keptName = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now - 3_600_000L)
        val folder = InMemorySnapshotFolder(
            mapOf(
                oldName to buildProgressArchive(contentHash = oldHash, exportedAt = oldTime),
                keptName to buildProgressArchive(contentHash = newHash, exportedAt = now - 3_600_000L),
                SnapshotNaming.contentBlobName(oldHash) to byteArrayOf(1),
                SnapshotNaming.contentBlobName(newHash) to byteArrayOf(2),
                SnapshotNaming.contentBlobName(unreferencedHash) to byteArrayOf(3),
                "readme.txt" to "keep me".toByteArray(),
                "syncthing.tmp" to byteArrayOf(9)
            )
        )
        val current = snapshotHash("current")
        val result = pruneSnapshotFolder(
            folder = folder,
            nowMs = now,
            protectContentHash = current,
            zone = zone,
            hourlyKeep = 1,
            dailyDays = 14
        )
        assertEquals(listOf(oldName), result.deletedProgress)
        assertEquals(listOf(keptName), result.keptProgress)
        assertFalse(result.skippedContentPrune)
        // old blob and orphan blob are unreferenced now; the current blob is
        // protected even though no progress file references it yet.
        assertEquals(
            listOf(
                SnapshotNaming.contentBlobName(oldHash),
                SnapshotNaming.contentBlobName(unreferencedHash)
            ).sorted(),
            result.deletedContent.sorted()
        )
        assertTrue(folder.exists(SnapshotNaming.contentBlobName(newHash)))
        assertTrue(folder.exists("readme.txt"))
        assertTrue(folder.exists("syncthing.tmp"))
        assertFalse(folder.exists(oldName))
    }

    @Test
    fun prunesStaleManagedTempsButNeverAFreshOrForeignTemp() = runBlocking {
        val hash = snapshotHash("x")
        val progressBase = SnapshotNaming.progressName(
            SNAPSHOT_TEST_DEVICE,
            now - 2 * 86_400_000L
        )
        val contentBase = SnapshotNaming.contentBlobName(hash)
        val newTemp = SnapshotNaming.tempName(progressBase)
        val legacyTemp = "$progressBase.tmp"
        val mangledLegacyTemp = "$legacyTemp.zip"
        val freshTemp = SnapshotNaming.tempName(contentBase)
        val staleMs = now - 25 * 3_600_000L
        val folder = InMemorySnapshotFolder()
        folder.put(newTemp, byteArrayOf(1), lastModifiedMs = staleMs)
        folder.put(legacyTemp, byteArrayOf(2), lastModifiedMs = staleMs)
        folder.put(mangledLegacyTemp, byteArrayOf(3), lastModifiedMs = staleMs)
        folder.put(freshTemp, byteArrayOf(4), lastModifiedMs = now - 3_600_000L)
        folder.put("syncthing.tmp", byteArrayOf(5), lastModifiedMs = staleMs)
        folder.put("foreign.tmp.zip", byteArrayOf(6), lastModifiedMs = staleMs)
        val result = pruneSnapshotFolder(folder, now, hash, zone)
        assertEquals(
            setOf(newTemp, legacyTemp, mangledLegacyTemp),
            result.deletedTemps.toSet()
        )
        assertFalse(folder.exists(newTemp))
        assertFalse(folder.exists(legacyTemp))
        assertFalse(folder.exists(mangledLegacyTemp))
        assertTrue("a fresh temp may belong to an in-flight write", folder.exists(freshTemp))
        assertTrue("foreign temps are never touched", folder.exists("syncthing.tmp"))
        assertTrue("foreign .tmp.zip files are never touched", folder.exists("foreign.tmp.zip"))
    }

    @Test
    fun unreadableKeptManifestSkipsAllContentBlobDeletion() = runBlocking {
        val hash = snapshotHash("keep")
        val orphan = snapshotHash("orphan")
        val keptName = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now - 1000)
        val folder = InMemorySnapshotFolder(
            mapOf(
                keptName to "not a zip".toByteArray(),
                SnapshotNaming.contentBlobName(hash) to byteArrayOf(1),
                SnapshotNaming.contentBlobName(orphan) to byteArrayOf(2)
            )
        )
        val result = pruneSnapshotFolder(folder, now, snapshotHash("current"), zone)
        assertTrue(result.skippedContentPrune)
        assertEquals(emptyList<String>(), result.deletedContent)
        assertTrue(folder.exists(SnapshotNaming.contentBlobName(hash)))
        assertTrue(folder.exists(SnapshotNaming.contentBlobName(orphan)))
    }

    @Test
    fun prunesByRetentionWindowAndNeverTouchesForeignFiles() = runBlocking {
        val hash = snapshotHash("x")
        val expiredTime = now - 20 * 86_400_000L
        val expired = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, expiredTime)
        val recent = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now - 1000)
        val folder = InMemorySnapshotFolder(
            mapOf(
                expired to buildProgressArchive(contentHash = hash, exportedAt = expiredTime),
                recent to buildProgressArchive(contentHash = hash, exportedAt = now - 1000),
                SnapshotNaming.contentBlobName(hash) to byteArrayOf(1),
                "notes.md" to byteArrayOf(2)
            )
        )
        val result = pruneSnapshotFolder(folder, now, hash, zone, hourlyKeep = 1, dailyDays = 14)
        assertEquals(listOf(expired), result.deletedProgress)
        assertTrue(folder.exists(recent))
        assertTrue(folder.exists(SnapshotNaming.contentBlobName(hash)))
        assertTrue(folder.exists("notes.md"))
        assertEquals(0, result.deletedContent.size)
    }

    @Test
    fun progressSnapshotWithMalformedManifestIsStillParsedAsKeptButSkipsBlobDeletion() = runBlocking {
        val keptName = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now - 1000)
        val folder = InMemorySnapshotFolder(
            mapOf(
                keptName to byteArrayOf(1, 2, 3),
                SnapshotNaming.contentBlobName(snapshotHash("any")) to byteArrayOf(4)
            )
        )
        val result = pruneSnapshotFolder(folder, now, snapshotHash("current"), zone)
        assertTrue(result.skippedContentPrune)
        assertTrue(folder.exists(keptName))
        assertEquals(emptyList<String>(), result.deletedContent)
    }
}
