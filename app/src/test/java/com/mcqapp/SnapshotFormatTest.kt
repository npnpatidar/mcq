package com.mcqapp

import com.mcqapp.data.ZipLimitException
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.SnapshotFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Pure-JVM split snapshot format: readers, validators, caps, hashes. */
class SnapshotFormatTest {

    @Test
    fun contentArchiveRoundTripsItsManifestAndContent() = runBlocking {
        val hash = snapshotHash("library")
        val manifest = SnapshotFormat.ContentManifest(
            contentHash = hash,
            exportedAt = 123L,
            appVersion = "1.2.3",
            dbVersion = 30,
            papers = 2,
            questions = 7
        )
        val content = minimalContentJson().toByteArray()
        val bytes = buildContentArchive(contentHash = hash, manifest = manifest, contentJson = content)
        val read = SnapshotFormat.readContentManifest(ByteArrayInputStream(bytes))
        assertEquals(manifest, read)

        val zip = SnapshotFormat.SnapshotZip(ByteArrayInputStream(bytes))
        try {
            assertEquals(manifest, SnapshotFormat.readContentHead(zip))
            assertEquals(String(content), zip.stream().readBytes().toString(Charsets.UTF_8))
            zip.drain()
        } finally {
            zip.close()
        }
    }

    @Test
    fun progressArchiveRoundTripsManifestProgressAndSettings() = runBlocking {
        val hash = snapshotHash("library")
        val progress = SnapshotFormat.ProgressFile(
            bookmarks = listOf("q1", "q2")
        )
        val attemptsJson = """[{"paperId":"p1","title":"First","finishedAt":11},""" +
            """{"paperId":"p1","title":"Second","finishedAt":22}]"""
        val progressJson = SnapshotFormat.json
            .encodeToString(SnapshotFormat.ProgressFile.serializer(), progress)
            .toByteArray()
        val settings = McqBackupFormat.SettingsFile(
            preferences = mapOf(
                "theme_mode" to McqBackupFormat.PreferenceEntry(
                    "string",
                    kotlinx.serialization.json.JsonPrimitive("dark")
                )
            )
        )
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = hash,
            deviceId = SNAPSHOT_TEST_DEVICE,
            exportedAt = 456L,
            appVersion = "1.2.3",
            dbVersion = 30,
            papers = 2,
            questions = 7,
            attempts = 2,
            reviews = 9,
            bookmarks = 2
        )
        val bytes = buildProgressArchive(
            manifest = manifest,
            progressJson = progressJson,
            settingsJson = SnapshotFormat.encodeSettings(settings),
            attemptsJson = attemptsJson.toByteArray()
        )
        assertEquals(manifest, SnapshotFormat.readProgressManifest(ByteArrayInputStream(bytes)))

        val zip = SnapshotFormat.SnapshotZip(ByteArrayInputStream(bytes))
        try {
            val head = SnapshotFormat.readProgressHead(zip)
            assertEquals(manifest, head.manifest)
            assertEquals(progress, head.progress)
            assertEquals(settings, head.settings)
            // The head leaves attempts.json current, then study.json follows.
            val attempts = ArrayList<com.mcqapp.data.io.AttemptDto>()
            SnapshotFormat.readAttemptsStreaming(zip.stream()) { page -> attempts += page }
            assertEquals(listOf("First", "Second"), attempts.map { it.title })
            zip.drain()
            assertEquals(SnapshotFormat.STUDY, zip.nextEntry())
            assertEquals(minimalStudyJson(), zip.stream().readBytes().toString(Charsets.UTF_8))
            zip.drain()
        } finally {
            zip.close()
        }
    }

    @Test
    fun progressArchiveStreamsAttemptsInBoundedPages() = runBlocking {
        val json = (0 until 7).joinToString(prefix = "[", postfix = "]") { i ->
            """{"paperId":"p1","title":"Attempt $i","finishedAt":$i}"""
        }
        val bytes = buildProgressArchive(attemptsJson = json.toByteArray())
        val zip = SnapshotFormat.SnapshotZip(ByteArrayInputStream(bytes))
        try {
            SnapshotFormat.readProgressHead(zip)
            val pages = ArrayList<List<String>>()
            var count = 0
            SnapshotFormat.readAttemptsStreaming(zip.stream(), pageSize = 2) { page ->
                pages += page.map { it.title }
                count += page.size
            }
            assertEquals(7, count)
            assertEquals(listOf(2, 2, 2, 1), pages.map { it.size })
        } finally {
            zip.close()
        }
    }

    @Test
    fun wrongFormatAndVersionAreRejected() {
        runBlocking {
        val hash = snapshotHash("library")
        val wrongProgressFormat = buildProgressArchive(
            manifest = SnapshotFormat.ProgressManifest(
                format = "something-else",
                contentHash = hash,
                deviceId = SNAPSHOT_TEST_DEVICE
            )
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readProgressManifest(ByteArrayInputStream(wrongProgressFormat))
        }
        val wrongProgressVersion = buildProgressArchive(
            manifest = SnapshotFormat.ProgressManifest(
                version = 2,
                contentHash = hash,
                deviceId = SNAPSHOT_TEST_DEVICE
            )
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readProgressManifest(ByteArrayInputStream(wrongProgressVersion))
        }
        val wrongContentFormat = buildContentArchive(
            manifest = SnapshotFormat.ContentManifest(
                format = "wrong",
                contentHash = hash
            )
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readContentManifest(ByteArrayInputStream(wrongContentFormat))
        }
        val wrongContentVersion = buildContentArchive(
            manifest = SnapshotFormat.ContentManifest(version = 2, contentHash = hash)
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readContentManifest(ByteArrayInputStream(wrongContentVersion))
        }
        val badHash = buildContentArchive(
            manifest = SnapshotFormat.ContentManifest(contentHash = "abc")
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readContentManifest(ByteArrayInputStream(badHash))
        }
        }
    }

    @Test
    fun missingArchiveEntriesAreRejected() {
        runBlocking {
        // Progress archive with a manifest but no progress/settings/study.
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = SNAPSHOT_TEST_DEVICE
        )
        val onlyManifest = zipOf(
            SnapshotFormat.MANIFEST to SnapshotFormat.json
                .encodeToString(SnapshotFormat.ProgressManifest.serializer(), manifest)
        )
        val e1 = assertThrows(SnapshotFormat.Invalid::class.java) {
            runBlocking { SnapshotFormat.readProgressHead(SnapshotFormat.SnapshotZip(onlyManifest.inputStream())) }
        }
        assertTrue(e1.message!!.contains("missing"))

        // Content archive with a manifest but no content.json.
        val contentManifest = SnapshotFormat.ContentManifest(contentHash = snapshotHash("library"))
        val contentOnlyManifest = zipOf(
            SnapshotFormat.MANIFEST to SnapshotFormat.json
                .encodeToString(SnapshotFormat.ContentManifest.serializer(), contentManifest)
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readContentHead(SnapshotFormat.SnapshotZip(contentOnlyManifest.inputStream()))
        }

        // Empty archive / non-zip bytes are clean errors.
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readProgressManifest(ByteArrayInputStream(ByteArray(0)))
        }
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.readProgressManifest(ByteArrayInputStream("not zip".toByteArray()))
        }
        }
    }

    @Test
    fun progressArchiveWithoutItsAttemptsEntryIsRejected() {
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = SNAPSHOT_TEST_DEVICE
        )
        val progress = emptyProgressJson().toString(Charsets.UTF_8)
        val settings = emptySettingsJson().toString(Charsets.UTF_8)
        val noAttempts = zipOf(
            SnapshotFormat.MANIFEST to SnapshotFormat.json
                .encodeToString(SnapshotFormat.ProgressManifest.serializer(), manifest),
            SnapshotFormat.PROGRESS to progress,
            SnapshotFormat.SETTINGS to settings,
            SnapshotFormat.STUDY to minimalStudyJson()
        )
        val error = assertThrows(SnapshotFormat.Invalid::class.java) {
            runBlocking {
                SnapshotFormat.readProgressHead(
                    SnapshotFormat.SnapshotZip(noAttempts.inputStream())
                )
            }
        }
        assertTrue(error.message!!.contains(SnapshotFormat.ATTEMPTS))
    }

    @Test
    fun progressPartsWrittenOutOfOrderBeforeStudyAreRejected() {
        runBlocking {
        // study.json before progress.json cannot be restored single-pass.
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = SNAPSHOT_TEST_DEVICE
        )
        val bytes = zipOf(
            SnapshotFormat.MANIFEST to SnapshotFormat.json
                .encodeToString(SnapshotFormat.ProgressManifest.serializer(), manifest),
            SnapshotFormat.STUDY to minimalStudyJson()
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            runBlocking {
                SnapshotFormat.readProgressHead(SnapshotFormat.SnapshotZip(bytes.inputStream()))
            }
        }
        }
    }

    @Test
    fun writeCapsRejectOversizedPartsAndEntries() {
        runBlocking {
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = SNAPSHOT_TEST_DEVICE
        )
        // Part cap: progress payload larger than the seam's part limit.
        assertThrows(SnapshotFormat.TooLargeException::class.java) {
            runBlocking {
                SnapshotFormat.writeProgressArchive(
                    output = ByteArrayOutputStream(),
                    manifest = manifest,
                    progressJson = ByteArray(64),
                    settingsJson = emptySettingsJson(),
                    study = { it.write(ByteArray(4)) },
                    maxEntryBytes = 1024,
                    maxTotalBytes = 4096,
                    maxPartBytes = 32
                )
            }
        }
        // Entry cap: study.json larger than the seam entry limit.
        assertThrows(SnapshotFormat.TooLargeException::class.java) {
            runBlocking {
                SnapshotFormat.writeProgressArchive(
                    output = ByteArrayOutputStream(),
                    manifest = manifest,
                    progressJson = ByteArray(4),
                    settingsJson = emptySettingsJson(),
                    study = { it.write(ByteArray(2048)) },
                    maxEntryBytes = 1024,
                    maxTotalBytes = 1_000_000,
                    maxPartBytes = 1024
                )
            }
        }
        // Total cap.
        assertThrows(SnapshotFormat.TooLargeException::class.java) {
            runBlocking {
                SnapshotFormat.writeProgressArchive(
                    output = ByteArrayOutputStream(),
                    manifest = manifest,
                    progressJson = ByteArray(300),
                    settingsJson = emptySettingsJson(),
                    study = { it.write(ByteArray(300)) },
                    maxEntryBytes = 1024,
                    maxTotalBytes = 700,
                    maxPartBytes = 1024
                )
            }
        }
        // Content entry cap.
        assertThrows(SnapshotFormat.TooLargeException::class.java) {
            runBlocking {
                SnapshotFormat.writeContentArchive(
                    output = ByteArrayOutputStream(),
                    manifest = SnapshotFormat.ContentManifest(contentHash = snapshotHash("x")),
                    content = { it.write(ByteArray(2048)) },
                    maxEntryBytes = 1024,
                    maxTotalBytes = 1_000_000,
                    maxPartBytes = 1024
                )
            }
        }
        }
    }

    @Test
    fun readCapsRejectAnOversizedEntry() {
        runBlocking {
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = SNAPSHOT_TEST_DEVICE
        )
        val bytes = buildProgressArchive(manifest = manifest)
        val zip = SnapshotFormat.SnapshotZip(
            ByteArrayInputStream(bytes),
            maxEntryBytes = 16,
            maxTotalBytes = 1024 * 1024
        )
        try {
            zip.nextEntry()
            assertThrows(ZipLimitException::class.java) {
                zip.stream().readBytes()
            }
        } finally {
            zip.close()
        }
        }
    }

    @Test
    fun progressHashIgnoresManifestAndChangesWithAnyPayload() = runBlocking {
        val study = minimalStudyJson().toByteArray()
        val progress = emptyProgressJson()
        val attempts = "[]".toByteArray()
        val settings = emptySettingsJson()
        val first = SnapshotFormat.progressHash(
            byteArrayInputStream(study), byteArrayInputStream(progress), settings,
            byteArrayInputStream(attempts)
        )
        val second = SnapshotFormat.progressHash(
            byteArrayInputStream(study), byteArrayInputStream(progress), settings,
            byteArrayInputStream(attempts)
        )
        assertEquals(first, second)
        val changedProgress = SnapshotFormat.progressHash(
            byteArrayInputStream(study),
            byteArrayInputStream("""{"bookmarks":["q1"]}""".toByteArray()),
            settings,
            byteArrayInputStream(attempts)
        )
        assertTrue(first != changedProgress)
        val changedStudy = SnapshotFormat.progressHash(
            byteArrayInputStream(study + ' '.code.toByte()), byteArrayInputStream(progress), settings,
            byteArrayInputStream(attempts)
        )
        assertTrue(first != changedStudy)
        val changedSettings = SnapshotFormat.progressHash(
            byteArrayInputStream(study), byteArrayInputStream(progress),
            """{"preferences":{}}""".toByteArray(),
            byteArrayInputStream(attempts)
        )
        assertTrue(first != changedSettings)
        val changedAttempts = SnapshotFormat.progressHash(
            byteArrayInputStream(study), byteArrayInputStream(progress), settings,
            byteArrayInputStream("""[{"paperId":"p1","title":"T"}]""".toByteArray())
        )
        assertTrue(first != changedAttempts)

        // The manifest is excluded: two archives with different exportedAt
        // but the same payloads hash identically.
        val hashA = snapshotHash("library")
        val manifestA = SnapshotFormat.ProgressManifest(
            contentHash = hashA, deviceId = SNAPSHOT_TEST_DEVICE, exportedAt = 1L
        )
        val manifestB = manifestA.copy(exportedAt = 2L)
        val archiveA = buildProgressArchive(manifest = manifestA)
        val archiveB = buildProgressArchive(manifest = manifestB)
        assertTrue(!archiveA.contentEquals(archiveB))
        suspend fun payloadHash(archive: ByteArray): String {
            val zip = SnapshotFormat.SnapshotZip(ByteArrayInputStream(archive))
            try {
                val head = SnapshotFormat.readProgressHead(zip)
                val attemptsBytes = zip.stream().readBytes()
                zip.drain()
                assertEquals(SnapshotFormat.STUDY, zip.nextEntry())
                val studyBytes = zip.stream().readBytes()
                zip.drain()
                return SnapshotFormat.progressHash(
                    byteArrayInputStream(studyBytes),
                    byteArrayInputStream(
                        SnapshotFormat.json.encodeToString(
                            SnapshotFormat.ProgressFile.serializer(), head.progress
                        ).toByteArray()
                    ),
                    SnapshotFormat.encodeSettings(head.settings),
                    byteArrayInputStream(attemptsBytes)
                )
            } finally {
                zip.close()
            }
        }
        assertEquals(payloadHash(archiveA), payloadHash(archiveB))
    }

    @Test
    fun progressArchiveStreamsAStudyTableRowByRow() {
        runBlocking {
            val rows = 5_000
            val hash = snapshotHash("library")
            val bytes = buildProgressArchive(
                manifest = SnapshotFormat.ProgressManifest(
                    contentHash = hash,
                    deviceId = SNAPSHOT_TEST_DEVICE,
                    exportedAt = 1L,
                    dbVersion = 30
                ),
                study = { out ->
                    val w = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8), 1 shl 14)
                    w.write("{\"cardState\":[")
                    for (i in 0 until rows) {
                        if (i > 0) w.write(",")
                        w.write(
                            """{"paperId":"p1","questionId":"q$i","ease":2.5,""" +
                                """"intervalDays":3,"dueAt":90,"reps":2,"lapses":0,""" +
                                """"leech":false,"lastReviewedAt":50,"contentHash":"h$i"}"""
                        )
                    }
                    w.write("],\"reviewLog\":[],\"paperCreated\":[],\"panels\":[]," +
                        """"blueprints":[],"ladderVersions":[],"studySessions":[],""" +
                        """"inProgressTest":null}""")
                    w.flush()
                }
            )
            val zip = SnapshotFormat.SnapshotZip(ByteArrayInputStream(bytes))
            try {
                val head = SnapshotFormat.readProgressHead(zip)
                assertEquals(hash, head.manifest.contentHash)
                zip.drain()
                assertEquals(SnapshotFormat.STUDY, zip.nextEntry())
                var count = 0
                McqBackupFormat.readStudyStreaming(
                    zip.stream(),
                    object : McqBackupFormat.StreamingSink {
                        override suspend fun cardState(row: McqBackupFormat.CardStateRow) {
                            count++
                        }
                    }
                )
                assertEquals(rows, count)
                zip.drain()
            } finally {
                zip.close()
            }
        }
    }

    @Test
    fun archivesAreByteIdenticalForTheSamePayload() = runBlocking {
        val hash = snapshotHash("library")
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = hash,
            deviceId = SNAPSHOT_TEST_DEVICE,
            exportedAt = 777L
        )
        val a = buildProgressArchive(manifest = manifest)
        val b = buildProgressArchive(manifest = manifest)
        assertTrue(a.contentEquals(b))
        val contentManifest = SnapshotFormat.ContentManifest(contentHash = hash)
        val c = buildContentArchive(manifest = contentManifest)
        val d = buildContentArchive(manifest = contentManifest)
        assertTrue(c.contentEquals(d))
    }

    @Test
    fun manifestValidationRejectsMissingDeviceId() {
        val manifest = SnapshotFormat.ProgressManifest(
            contentHash = snapshotHash("library"),
            deviceId = ""
        )
        assertThrows(SnapshotFormat.Invalid::class.java) {
            SnapshotFormat.validateProgressManifest(manifest)
        }
    }

    private fun byteArrayInputStream(bytes: ByteArray) = ByteArrayInputStream(bytes)

    private fun zipOf(vararg parts: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, text) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
