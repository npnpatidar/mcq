package com.mcqapp.data.snapshot

import java.time.Instant
import java.time.ZoneId

/**
 * Pure retention rules over the folder's file names.
 *
 * Progress snapshots: keep the union of the newest [HOURLY_KEEP] snapshots
 * and the newest snapshot of each local calendar day across the last
 * [DAILY_DAYS] days (today inclusive). Everything else matching our progress
 * name pattern is deleted. Foreign files and unparseable names are never
 * selected.
 *
 * Content blobs: keep every `content-<hash16>.zip` referenced by a kept
 * progress snapshot (plus the current one); delete the rest.
 */
object SnapshotRetention {

    const val HOURLY_KEEP = 48
    const val DAILY_DAYS = 14

    /**
     * Stale temp snapshot writes (`.tmp.zip`, legacy `.tmp` and provider-mangled
     * legacy `.tmp.zip` shapes) older than this are cleaned up.
     */
    const val TEMP_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    data class Plan(
        /** Kept progress snapshot names, newest first. */
        val keep: List<String>,
        /** Progress snapshot names to delete, sorted for determinism. */
        val delete: List<String>
    )

    fun selectRetention(
        names: Collection<String>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        hourlyKeep: Int = HOURLY_KEEP,
        dailyDays: Int = DAILY_DAYS
    ): Plan {
        val parsed = names.mapNotNull { name ->
            SnapshotNaming.parseProgressName(name)?.let { name to it }
        }
        val sorted = parsed.sortedWith(
            compareByDescending<Pair<String, SnapshotNaming.ProgressName>> { it.second.timestampMs }
                .thenByDescending { it.first }
        )
        val keep = LinkedHashSet<String>()
        if (hourlyKeep > 0) {
            sorted.take(hourlyKeep).forEach { keep += it.first }
        }
        if (dailyDays > 0 && sorted.isNotEmpty()) {
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            val start = today.minusDays((dailyDays - 1).toLong())
            val newestPerDay = HashMap<java.time.LocalDate, String>()
            for ((name, info) in sorted) {
                val date = Instant.ofEpochMilli(info.timestampMs).atZone(zone).toLocalDate()
                if (date < start || date > today) continue
                // Sorted newest first, so the first name seen for a date is
                // that day's newest snapshot.
                if (date !in newestPerDay) newestPerDay[date] = name
            }
            keep += newestPerDay.values
        }
        val delete = parsed.map { it.first }.filter { it !in keep }.sorted()
        return Plan(
            keep = sorted.map { it.first }.filter { it in keep },
            delete = delete
        )
    }

    /**
     * Content blobs whose hash16 is not in [referencedHashes16] or
     * [protectHashes16]. Only exact `content-<16hex>.zip` names match.
     */
    fun unreferencedContentBlobs(
        names: Collection<String>,
        referencedHashes16: Set<String>,
        protectHashes16: Set<String> = emptySet()
    ): List<String> =
        names.mapNotNull { name ->
            SnapshotNaming.parseContentName(name)?.let { name to it }
        }.filter { (_, hash16) ->
            hash16 !in referencedHashes16 && hash16 !in protectHashes16
        }.map { it.first }.sorted()
}
