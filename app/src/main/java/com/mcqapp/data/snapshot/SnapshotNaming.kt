package com.mcqapp.data.snapshot

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * Snapshot file names in the user's folder. The names are the protocol: the
 * content hash and snapshot timestamp live in them, so listing/pruning can
 * classify files without opening them.
 */
object SnapshotNaming {

    const val CONTENT_PREFIX = "content-"
    const val PROGRESS_PREFIX = "progress-"
    const val SUFFIX = ".zip"
    const val TMP_SUFFIX = ".tmp"

    private const val HASH16_LENGTH = 16
    private const val DEVICE8_LENGTH = 8

    private val CONTENT_RE = Regex("""^content-([0-9a-f]{16})\.zip$""")
    private val PROGRESS_RE = Regex("""^progress-([0-9a-f]{8})-(\d{8}-\d{6})\.zip$""")

    private val TIMESTAMP_PARSER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").withResolverStyle(ResolverStyle.STRICT)
    private val TIMESTAMP_FORMATTER = TIMESTAMP_PARSER.withZone(ZoneOffset.UTC)

    /** Parsed `progress-<deviceId8>-<yyyyMMdd-HHmmss>.zip`. */
    data class ProgressName(val deviceId8: String, val timestampMs: Long)

    fun isHexHash(contentHash: String): Boolean =
        contentHash.length == 64 && contentHash.all { it in '0'..'9' || it in 'a'..'f' }

    fun contentHash16(contentHash: String): String {
        require(isHexHash(contentHash)) { "not a lowercase SHA-256 hex digest" }
        return contentHash.take(HASH16_LENGTH)
    }

    fun contentBlobName(contentHash: String): String =
        "$CONTENT_PREFIX${contentHash16(contentHash)}$SUFFIX"

    /** The hash16 of a content blob's file name, or null for any other name. */
    fun parseContentName(name: String): String? =
        CONTENT_RE.matchEntire(name)?.groupValues?.get(1)

    fun deviceId8(deviceId: String): String {
        val hex = deviceId.lowercase().replace("-", "")
        require(hex.length >= DEVICE8_LENGTH && hex.take(DEVICE8_LENGTH).all {
            it in '0'..'9' || it in 'a'..'f'
        }) { "not a device id" }
        return hex.take(DEVICE8_LENGTH)
    }

    fun progressName(deviceId: String, timestampMs: Long): String =
        "$PROGRESS_PREFIX${deviceId8(deviceId)}-${formatTimestamp(timestampMs)}$SUFFIX"

    fun parseProgressName(name: String): ProgressName? {
        val match = PROGRESS_RE.matchEntire(name) ?: return null
        val timestampMs = parseTimestamp(match.groupValues[2]) ?: return null
        return ProgressName(match.groupValues[1], timestampMs)
    }

    /** UTC `yyyyMMdd-HHmmss`, the timestamp embedded in progress names. */
    fun formatTimestamp(epochMs: Long): String =
        TIMESTAMP_FORMATTER.format(Instant.ofEpochMilli(epochMs))

    fun parseTimestamp(text: String): Long? = try {
        LocalDateTime.parse(text, TIMESTAMP_PARSER).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (e: DateTimeParseException) {
        null
    }

    /**
     * The temporary name a snapshot is written under before being renamed into
     * place: `<base>.tmp.zip` for a managed `<base>.zip` name. The temp keeps a
     * `.zip` extension because Android's SAF provider (DocumentsUI /
     * ExternalStorageProvider) appends an extension matching `application/zip`
     * when `createDocument` is given a display name without one — a `<name>.tmp`
     * temp would be created as `<name>.tmp.zip`. Non-`.zip` inputs fall back to
     * appending `.tmp`.
     */
    fun tempName(name: String): String = if (name.endsWith(SUFFIX)) {
        name.removeSuffix(SUFFIX) + TMP_SUFFIX + SUFFIX
    } else {
        name + TMP_SUFFIX
    }

    /**
     * True for a temp write of a managed snapshot in every shape we produce or
     * a provider may have mangled it into:
     *  - `<base>.tmp.zip` (current form: `.tmp` inserted before `.zip`),
     *  - `<managed>.tmp` (legacy form),
     *  - `<managed>.tmp.zip` (legacy `.tmp` name after a provider appended
     *    `.zip`, e.g. `content-<hash16>.zip.tmp.zip`).
     * No final managed name matches.
     */
    fun isTempName(name: String): Boolean {
        if (name.endsWith(TMP_SUFFIX + SUFFIX)) {
            val base = name.removeSuffix(TMP_SUFFIX + SUFFIX)
            // Current form: base + ".zip" is the managed name; legacy mangled
            // form: base itself is the managed name.
            if (isManagedName(base + SUFFIX) || isManagedName(base)) return true
        }
        return name.endsWith(TMP_SUFFIX) &&
            isManagedName(name.removeSuffix(TMP_SUFFIX))
    }

    fun isManagedName(name: String): Boolean =
        parseContentName(name) != null || parseProgressName(name) != null

    /** Cache-dir scratch file names; not part of the folder protocol. */
    fun cacheTempName(prefix: String, nonce: String): String =
        "snapshot-$prefix-$nonce.tmp"
}

/**
 * One restore-picker row. Pure data: sorting is pinned here so the
 * newest-first order is a JVM-testable rule.
 */
data class SnapshotListEntry(
    val name: String,
    val exportedAt: Long,
    val deviceId: String,
    val papers: Int,
    val questions: Int,
    val reviews: Int,
    val attempts: Int,
    val bookmarks: Int,
    val sizeBytes: Long,
    val contentHash: String,
    val contentBlobName: String,
    val contentBlobPresent: Boolean,
    val contentBlobSizeBytes: Long?
) {
    companion object {
        val NEWEST_FIRST: Comparator<SnapshotListEntry> =
            compareByDescending<SnapshotListEntry> { it.exportedAt }
                .thenByDescending { it.name }
    }
}
