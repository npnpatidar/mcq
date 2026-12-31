package com.mcqapp

import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.SnapshotFormat
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Shared pure-JVM test fixtures for the snapshot format and folder. */

internal val SNAPSHOT_TEST_DEVICE = "11111111-2222-4333-8444-555555555555"
internal val SNAPSHOT_TEST_DEVICE8 = "11111111"

internal fun snapshotHash(seed: String): String =
    SnapshotFormat.sha256Hex(seed.toByteArray(Charsets.UTF_8))

internal fun minimalStudyJson(): String =
    """{"cardState":[],"reviewLog":[],"paperCreated":[],"panels":[],"blueprints":[],""" +
        """"ladderVersions":[],"studySessions":[],"inProgressTest":null}"""

internal fun emptyProgressJson(): ByteArray =
    SnapshotFormat.json
        .encodeToString(SnapshotFormat.ProgressFile.serializer(), SnapshotFormat.ProgressFile())
        .toByteArray(Charsets.UTF_8)

internal fun emptySettingsJson(): ByteArray =
    SnapshotFormat.encodeSettings(McqBackupFormat.SettingsFile())

internal suspend fun buildProgressArchive(
    contentHash: String = snapshotHash("library"),
    exportedAt: Long = 1_800_000_000_000L,
    deviceId: String = SNAPSHOT_TEST_DEVICE,
    manifest: SnapshotFormat.ProgressManifest = SnapshotFormat.ProgressManifest(
        contentHash = contentHash,
        deviceId = deviceId,
        exportedAt = exportedAt,
        dbVersion = 30,
        papers = 1,
        questions = 2,
        attempts = 0,
        reviews = 0,
        bookmarks = 0
    ),
    progressJson: ByteArray = emptyProgressJson(),
    settingsJson: ByteArray = emptySettingsJson(),
    attemptsJson: ByteArray = "[]".toByteArray(Charsets.UTF_8),
    study: suspend (OutputStream) -> Unit = { it.write(minimalStudyJson().toByteArray(Charsets.UTF_8)) }
): ByteArray {
    val out = ByteArrayOutputStream()
    SnapshotFormat.writeProgressArchive(
        output = out,
        manifest = manifest,
        progressJson = progressJson,
        settingsJson = settingsJson,
        study = study,
        attempts = { it.write(attemptsJson) }
    )
    return out.toByteArray()
}

internal suspend fun buildContentArchive(
    contentHash: String = snapshotHash("library"),
    manifest: SnapshotFormat.ContentManifest = SnapshotFormat.ContentManifest(
        contentHash = contentHash,
        exportedAt = 1_800_000_000_000L,
        dbVersion = 30,
        papers = 1,
        questions = 2
    ),
    contentJson: ByteArray = minimalContentJson().toByteArray(Charsets.UTF_8)
): ByteArray {
    val out = ByteArrayOutputStream()
    SnapshotFormat.writeContentArchive(
        output = out,
        manifest = manifest,
        content = { it.write(contentJson) }
    )
    return out.toByteArray()
}

internal fun minimalContentJson(): String =
    """{"version":2,"papers":[],"bookmarks":[],"attempts":[],"warnings":[],"scheduling":{},"passages":[]}"""
