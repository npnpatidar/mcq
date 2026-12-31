package com.mcqapp

import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.SnapshotStorageException
import com.mcqapp.data.snapshot.writeAtomically
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM writeAtomically fallback and cleanup behaviour. */
class SnapshotFolderWriteTest {

    private val name = SnapshotNaming.contentBlobName(snapshotHash("library"))
    private val temp = SnapshotNaming.tempName(name)

    @Test
    fun directFallbackWritesTheTargetAndLeavesNoTemp() = runBlocking {
        val folder = InMemorySnapshotFolder(renameSupported = false)
        folder.writeAtomically(name) { "payload".toByteArray().inputStream() }
        assertEquals("payload", folder.bytes(name)!!.toString(Charsets.UTF_8))
        assertFalse("the temp must be removed after the direct fallback", folder.exists(temp))
        assertTrue("the temp was attempted before falling back", temp in folder.writes)
    }

    @Test
    fun failedFallbackOverwriteLeavesNoTempAndKeepsTheExistingTarget() = runBlocking {
        val folder = InMemorySnapshotFolder(
            initial = mapOf(name to "old valid".toByteArray()),
            renameSupported = false
        )
        folder.failingWrites += name
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking {
                folder.writeAtomically(name) { "new".toByteArray().inputStream() }
            }
        }
        assertEquals("old valid", folder.bytes(name)!!.toString(Charsets.UTF_8))
        assertFalse("a failed fallback must not leave its temp", folder.exists(temp))
        assertFalse("the existing target must not be deleted", name in folder.deletes)
    }

    @Test
    fun failedTempWriteLeavesNoTempAndKeepsTheExistingTarget() = runBlocking {
        val folder = InMemorySnapshotFolder(
            initial = mapOf(name to "old valid".toByteArray())
        )
        folder.failingWrites += temp
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking {
                folder.writeAtomically(name) { "new".toByteArray().inputStream() }
            }
        }
        assertEquals("old valid", folder.bytes(name)!!.toString(Charsets.UTF_8))
        assertFalse(folder.exists(temp))
    }
}
