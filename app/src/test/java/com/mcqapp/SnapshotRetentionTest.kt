package com.mcqapp

import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.SnapshotRetention
import com.mcqapp.data.snapshot.SnapshotWritePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Pure-JVM retention selection and change-detection decisions. */
class SnapshotRetentionTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun nameAt(epochMs: Long): String =
        SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, epochMs)

    @Test
    fun keepsTheLast48HourlySnapshotsAndDeletesOlderUnrepresentedOnes() {
        val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        // 70 hourly snapshots across ~3 days.
        val names = (0 until 70).map { hoursAgo ->
            nameAt(now - hoursAgo * 3_600_000L)
        }
        val plan = SnapshotRetention.selectRetention(names, now, zone)
        // The newest 48 hourly snapshots (h=0..47) plus the newest snapshot
        // of the older local day still inside the 14-day daily window: h=66
        // (2026-12-28 23:30 IST) is the newest of the Dec-28 IST snapshots
        // h=66..69; h=0..17 are Dec 31 IST, h=18..41 Dec 30 and h=42..65
        // Dec 29, all already covered by the hourly keep.
        val expectedKeep = (0 until 48).map { nameAt(now - it * 3_600_000L) }.toSet() +
            nameAt(now - 66 * 3_600_000L)
        assertEquals(expectedKeep, plan.keep.toSet())
        assertEquals(70 - expectedKeep.size, plan.delete.size)
        assertEquals(
            names.toSet() - expectedKeep,
            plan.delete.toSet()
        )
    }

    @Test
    fun dailyRuleHandlesSpringForwardDayBoundariesInNewYork() {
        // America/New_York springs forward on 2026-03-08 (02:00 EST -> 03:00
        // EDT). Calendar days must still group snapshots by local date.
        val ny = ZoneId.of("America/New_York")
        val now = Instant.parse("2026-03-09T12:00:00Z").toEpochMilli()
        // Mar 7 23:30 EST, Mar 8 00:30 EST, Mar 8 03:30 EDT (after the jump),
        // Mar 8 23:30 EDT, Mar 9 00:30 EDT.
        val mar7Late = Instant.parse("2026-03-08T04:30:00Z").toEpochMilli()
        val mar8Early = Instant.parse("2026-03-08T05:30:00Z").toEpochMilli()
        val mar8AfterJump = Instant.parse("2026-03-08T07:30:00Z").toEpochMilli()
        val mar8Late = Instant.parse("2026-03-09T03:30:00Z").toEpochMilli()
        val mar9Early = Instant.parse("2026-03-09T04:30:00Z").toEpochMilli()
        val names = listOf(mar7Late, mar8Early, mar8AfterJump, mar8Late, mar9Early)
            .map { nameAt(it) }
        val plan = SnapshotRetention.selectRetention(
            names, now, ny, hourlyKeep = 0, dailyDays = 14
        )
        assertEquals(
            setOf(nameAt(mar7Late), nameAt(mar9Early), nameAt(mar8Late)),
            plan.keep.toSet()
        )
        // Same instants under UTC would not split Mar 7 / Mar 8 the same way:
        // 04:30Z is Mar 8 in UTC, 03:30Z Mar 9 is Mar 8 in both, and 04:30Z
        // Mar 9 is Mar 9.
        val utc = SnapshotRetention.selectRetention(
            names, now, ZoneId.of("UTC"), hourlyKeep = 0, dailyDays = 14
        )
        assertEquals(
            setOf(nameAt(mar8AfterJump), nameAt(mar9Early)),
            utc.keep.toSet()
        )
    }

    @Test
    fun dailyRuleKeepsOneNewestSnapshotPerLocalDayFor14Days() {
        val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        // Small hourly keep so the daily rule is observable in isolation.
        val today = Instant.parse("2026-12-31T06:00:00Z").toEpochMilli() // 11:30 IST
        val names = mutableListOf<String>()
        // Two snapshots on each of days -0 .. -13, and two on day -14.
        for (day in 0..14) {
            val base = today - day * 86_400_000L
            val morning = nameAt(base - 3_600_000L)
            val later = nameAt(base)
            names += morning
            names += later
        }
        val plan = SnapshotRetention.selectRetention(
            names, now, zone, hourlyKeep = 1, dailyDays = 14
        )
        for (day in 0..13) {
            val base = today - day * 86_400_000L
            assertTrue("day -$day newest kept", nameAt(base) in plan.keep)
            assertTrue("day -$day older dropped", nameAt(base - 3_600_000L) !in plan.keep)
        }
        // Day -14 is outside the 14-day window (today inclusive) and not the
        // single hourly keep.
        assertTrue(nameAt(today - 14 * 86_400_000L) !in plan.keep)
    }

    @Test
    fun dayBoundaryUsesTheProvidedZone() {
        // 2026-12-30T19:00Z is 2026-12-31 00:30 IST; 2026-12-30T18:00Z is
        // 2026-12-30 23:30 IST. In UTC both are Dec 30; in IST they are two
        // calendar days, so each day's newest is kept.
        val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        val lateIst = Instant.parse("2026-12-30T19:00:00Z").toEpochMilli()
        val earlyIst = Instant.parse("2026-12-30T18:00:00Z").toEpochMilli()
        val names = listOf(nameAt(lateIst), nameAt(earlyIst))
        val ist = SnapshotRetention.selectRetention(
            names, now, ZoneId.of("Asia/Kolkata"), hourlyKeep = 1, dailyDays = 14
        )
        assertEquals(setOf(nameAt(lateIst), nameAt(earlyIst)), ist.keep.toSet())
        val utc = SnapshotRetention.selectRetention(
            names, now, ZoneId.of("UTC"), hourlyKeep = 1, dailyDays = 14
        )
        assertEquals(setOf(nameAt(lateIst)), utc.keep.toSet())
        assertEquals(listOf(nameAt(earlyIst)), utc.delete)
    }

    @Test
    fun foreignTempsAndContentBlobsAreNeverSelectedForDeletion() {
        val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        val old = nameAt(now - 40 * 86_400_000L)
        val recent = nameAt(now - 3_600_000L)
        val hash = snapshotHash("library")
        val names = listOf(
            old,
            recent,
            "content-${hash.take(16)}.zip",
            "readme.txt",
            "progress-11111111-bad.zip",
            ".syncthing.foo.tmp"
        )
        val plan = SnapshotRetention.selectRetention(names, now, zone, hourlyKeep = 1)
        assertEquals(listOf(old), plan.delete)
        assertEquals(listOf(recent), plan.keep)
        assertFalse(plan.delete.any { it.contains("content-") || it.contains("readme") })
    }

    @Test
    fun blobPruningOnlyDeletesUnreferencedContentNames() {
        val keep = snapshotHash("keep")
        val drop = snapshotHash("drop")
        val current = snapshotHash("current")
        val names = listOf(
            SnapshotNaming.contentBlobName(keep),
            SnapshotNaming.contentBlobName(drop),
            SnapshotNaming.contentBlobName(current),
            "foreign-${keep.take(16)}.zip",
            "content-short.zip"
        )
        val delete = SnapshotRetention.unreferencedContentBlobs(
            names = names,
            referencedHashes16 = setOf(keep.take(16)),
            protectHashes16 = setOf(current.take(16))
        )
        assertEquals(listOf(SnapshotNaming.contentBlobName(drop)), delete)
    }

    @Test
    fun writePlanSkipsUnchangedAndWritesWhenContentOrBlobChanges() {
        val content = snapshotHash("content")
        val progress = snapshotHash("progress")
        val blob = SnapshotNaming.contentBlobName(content)
        val snapshot = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, 1_800_000_000_000L)
        val folder = setOf(blob, snapshot)

        val unchanged = SnapshotWritePlan.decide(
            content, progress, content, progress, snapshot, folder
        )
        assertFalse(unchanged.writeContentBlob)
        assertFalse(unchanged.writeProgressSnapshot)

        val progressChanged = SnapshotWritePlan.decide(
            content, snapshotHash("progress2"), content, progress, snapshot, folder
        )
        assertFalse(progressChanged.writeContentBlob)
        assertTrue(progressChanged.writeProgressSnapshot)

        val newContent = snapshotHash("content2")
        val contentChanged = SnapshotWritePlan.decide(
            newContent, progress, content, progress, snapshot, folder
        )
        assertTrue(contentChanged.writeContentBlob)
        assertTrue(contentChanged.writeProgressSnapshot)

        // A library revert to a hash whose blob is still in the folder reuses
        // the blob but still writes a new progress snapshot.
        val reverting = SnapshotWritePlan.decide(
            content, progress, newContent, progress, snapshot, folder
        )
        assertFalse(reverting.writeContentBlob)
        assertTrue(reverting.writeProgressSnapshot)

        // A deleted snapshot file forces a new snapshot even when unchanged.
        val missingSnapshot = SnapshotWritePlan.decide(
            content, progress, content, progress, snapshot, setOf(blob)
        )
        assertFalse(missingSnapshot.writeContentBlob)
        assertTrue(missingSnapshot.writeProgressSnapshot)

        // A deleted blob is restored; the unchanged progress file is kept.
        val missingBlob = SnapshotWritePlan.decide(
            content, progress, content, progress, snapshot, setOf(snapshot)
        )
        assertTrue(missingBlob.writeContentBlob)
        assertFalse(missingBlob.writeProgressSnapshot)

        // A blob present by name but corrupt/unreadable is rewritten too.
        val invalidBlob = SnapshotWritePlan.decide(
            content, progress, content, progress, snapshot, setOf(blob, snapshot),
            blobValid = false
        )
        assertTrue(invalidBlob.writeContentBlob)
        assertFalse(invalidBlob.writeProgressSnapshot)
    }

    @Test
    fun nextProgressTimestampAdvancesPastTakenNames() {
        val now = Instant.parse("2026-12-31T10:20:30.900Z").toEpochMilli()
        val taken = setOf(
            SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now),
            SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, now + 1000)
        )
        val next = SnapshotWritePlan.nextProgressTimestamp(now, SNAPSHOT_TEST_DEVICE, taken)
        assertEquals(now + 2000, next)
        assertTrue(SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, next) !in taken)
    }
}
