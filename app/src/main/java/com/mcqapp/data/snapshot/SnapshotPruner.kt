package com.mcqapp.data.snapshot

import com.mcqapp.data.backup.SnapshotFormat
import com.mcqapp.util.Logger
import java.time.ZoneId

/** Outcome of one pruning pass, with counts for logs/status. */
data class PruneResult(
    val deletedProgress: List<String> = emptyList(),
    val deletedContent: List<String> = emptyList(),
    val deletedTemps: List<String> = emptyList(),
    val keptProgress: List<String> = emptyList(),
    val skippedContentPrune: Boolean = false
)

/**
 * Deletes expired progress snapshots, stale temp writes, then content blobs no
 * remaining progress snapshot references. Only names matching our exact file
 * patterns are ever considered. If any remaining progress manifest cannot be
 * read, content blob deletion is skipped for the whole round — keeping an
 * unused blob is harmless, deleting a referenced one is data loss.
 */
suspend fun pruneSnapshotFolder(
    folder: SnapshotFolder,
    nowMs: Long,
    protectContentHash: String,
    zone: ZoneId = ZoneId.systemDefault(),
    hourlyKeep: Int = SnapshotRetention.HOURLY_KEEP,
    dailyDays: Int = SnapshotRetention.DAILY_DAYS,
    tempMaxAgeMs: Long = SnapshotRetention.TEMP_MAX_AGE_MS
): PruneResult {
    val entries = folder.list()
    val entriesByName = entries.associateBy { it.name }
    // Stale temp files from an interrupted write are ours (current `.tmp.zip`,
    // legacy `.tmp`, and provider-mangled legacy `.tmp.zip` shapes); a fresh
    // temp belongs to a write still in flight.
    val staleTemps = entries.mapNotNull { file ->
        file.takeIf {
            SnapshotNaming.isTempName(it.name) &&
                it.lastModifiedMs != null &&
                nowMs - it.lastModifiedMs > tempMaxAgeMs
        }
    }
    val deletedTemps = ArrayList<String>()
    for (file in staleTemps) {
        try {
            folder.delete(file)
            deletedTemps += file.name
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Could not prune stale temp ${file.name}", e)
        }
    }
    val liveEntries = entries.filter { it.name !in deletedTemps }
    val plan = SnapshotRetention.selectRetention(
        names = liveEntries.map { it.name },
        nowMs = nowMs,
        zone = zone,
        hourlyKeep = hourlyKeep,
        dailyDays = dailyDays
    )
    val deletedProgress = ArrayList<String>()
    for (name in plan.delete) {
        try {
            val listed = entriesByName[name]
            if (listed != null) folder.delete(listed) else folder.delete(name)
            deletedProgress += name
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Could not prune progress snapshot $name", e)
        }
    }

    // Re-list so a delete that failed keeps its content hash referenced.
    val remaining = try {
        folder.list()
    } catch (e: Exception) {
        Logger.w("SNAPSHOT", "Could not list folder for content pruning", e)
        return PruneResult(
            deletedProgress = deletedProgress,
            deletedTemps = deletedTemps,
            keptProgress = plan.keep,
            skippedContentPrune = true
        )
    }
    val remainingByName = remaining.associateBy { it.name }
    val keptProgress = remaining.mapNotNull { it.name }
        .filter { SnapshotNaming.parseProgressName(it) != null }
    val referenced = HashSet<String>()
    if (SnapshotNaming.isHexHash(protectContentHash)) {
        referenced += SnapshotNaming.contentHash16(protectContentHash)
    }
    var skippedContent = false
    for (name in keptProgress) {
        val listed = remainingByName[name]
        val manifest = try {
            val stream = if (listed != null) folder.read(listed) else folder.read(name)
            stream.use { SnapshotFormat.readProgressManifest(it) }
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Kept snapshot $name is unreadable; skipping content prune", e)
            skippedContent = true
            break
        }
        if (!SnapshotNaming.isHexHash(manifest.contentHash)) {
            skippedContent = true
            break
        }
        referenced += SnapshotNaming.contentHash16(manifest.contentHash)
    }
    if (skippedContent) {
        return PruneResult(
            deletedProgress = deletedProgress,
            deletedTemps = deletedTemps,
            keptProgress = keptProgress,
            skippedContentPrune = true
        )
    }
    val contentNames = remaining.mapNotNull { it.name }
        .filter { SnapshotNaming.parseContentName(it) != null }
    val toDelete = SnapshotRetention.unreferencedContentBlobs(
        names = contentNames,
        referencedHashes16 = referenced,
        protectHashes16 = setOfNotNull(
            protectContentHash.takeIf { SnapshotNaming.isHexHash(it) }?.let {
                SnapshotNaming.contentHash16(it)
            }
        )
    )
    val deletedContent = ArrayList<String>()
    for (name in toDelete) {
        try {
            val listed = remainingByName[name]
            if (listed != null) folder.delete(listed) else folder.delete(name)
            deletedContent += name
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Could not prune content blob $name", e)
        }
    }
    return PruneResult(
        deletedProgress = deletedProgress,
        deletedContent = deletedContent,
        deletedTemps = deletedTemps,
        keptProgress = keptProgress,
        skippedContentPrune = false
    )
}
