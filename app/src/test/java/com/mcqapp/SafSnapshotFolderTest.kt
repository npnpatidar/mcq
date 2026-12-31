package com.mcqapp

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.snapshot.SafDocuments
import com.mcqapp.data.snapshot.SafSnapshotFolder
import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.SnapshotStorageException
import com.mcqapp.data.snapshot.writeAtomically
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * SAF folder behaviour against a fake Documents surface: provider duplicate
 * suffixes on create/rename are rejected, failed overwrites keep the old
 * document, provider runtime failures map to SnapshotStorageException and
 * deleteDocument's false answer is honoured. CI x86_64 authoritative.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SafSnapshotFolderTest {

    private lateinit var context: Context
    private lateinit var docs: FakeSafDocuments
    private lateinit var folder: SafSnapshotFolder

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        docs = FakeSafDocuments()
        val treeUri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, FakeSafDocuments.ROOT_ID)
        folder = SafSnapshotFolder(context, treeUri, docs)
    }

    private val name = "content-0123456789abcdef.zip"

    @Test
    fun createWithMangledDisplayNameIsRejectedAndStrayDeleted() = runBlocking {
        docs.mangleCreateNames = true
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking {
                folder.write(name, "payload".toByteArray().inputStream())
            }
        }
        assertTrue(
            "the stray mangled document must be deleted",
            docs.documents.isEmpty()
        )
    }

    @Test
    fun renameWithMangledDisplayNameFallsBackToDirectWriteAndDeletesStray() = runBlocking {
        docs.mangleRenameNames = true
        folder.writeAtomically(name) { "payload".toByteArray().inputStream() }
        assertEquals(
            mapOf(name to "payload"),
            docs.snapshotNamesToContent()
        )
        assertEquals(
            "only the direct-written target may remain",
            1,
            docs.documents.size
        )
    }

    @Test
    fun existingTargetIsRefusedWithoutOpeningOrTruncatingTheOldDocument() = runBlocking {
        folder.write(name, "old valid".toByteArray().inputStream())
        val before = docs.snapshotNamesToContent()
        val opensBefore = docs.outputOpenCount
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking {
                folder.write(name, "new".toByteArray().inputStream())
            }
        }
        assertEquals(
            "an existing target must be left intact",
            before,
            docs.snapshotNamesToContent()
        )
        assertEquals(
            "no in-place output stream may be opened for an existing target",
            opensBefore,
            docs.outputOpenCount
        )
    }

    @Test
    fun deleteHonoursADeleteDocumentFalseAnswer() = runBlocking {
        folder.write(name, "payload".toByteArray().inputStream())
        docs.deleteReturnsFalse = true
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking { folder.delete(name) }
        }
        assertTrue(docs.documents.values.any { it.displayName == name })
    }

    @Test
    fun providerRuntimeFailureIsMappedToSnapshotStorageException() {
        runBlocking {
            docs.throwOnCreate = UnsupportedOperationException("no provider")
            assertThrows(SnapshotStorageException::class.java) {
                runBlocking {
                    folder.write(name, "payload".toByteArray().inputStream())
                }
            }
        }
    }

    @Test
    fun providerExtensionAppendingStillWritesSnapshotViaTempNameEndingInZip() = runBlocking {
        docs.appendZipExtension = true
        val finalName = SnapshotNaming.progressName(SNAPSHOT_TEST_DEVICE, 1_800_000_000_000L)
        val tempName = SnapshotNaming.tempName(finalName)
        assertTrue(
            "temp name must end with .zip so SAF has no extension to append",
            tempName.endsWith(".zip")
        )
        assertFalse("temp name must not end with .tmp", tempName.endsWith(".tmp"))

        folder.writeAtomically(finalName) { "payload".toByteArray().inputStream() }

        assertEquals(listOf(tempName), docs.createRequestedNames)
        assertEquals(mapOf(finalName to "payload"), docs.snapshotNamesToContent())
        assertTrue(
            "no temp document may remain",
            docs.documents.values.none { it.displayName.contains(".tmp") }
        )

        // The old 0.0.92 temp shape (`<final>.tmp`) has no .zip extension and
        // is mangled by this provider, which the strict check rejects — so the
        // test proves the fix direction.
        val oldTempName = "$finalName.tmp"
        assertFalse(oldTempName.endsWith(".zip"))
        assertThrows(SnapshotStorageException::class.java) {
            runBlocking {
                folder.write(oldTempName, "payload".toByteArray().inputStream())
            }
        }
        assertEquals("mangled old temp must be deleted", 1, docs.documents.size)
        assertEquals(mapOf(finalName to "payload"), docs.snapshotNamesToContent())
    }

    private companion object {
        const val AUTHORITY = "com.mcqapp.test.documents"
    }
}

/** Minimal fake Documents surface for SafSnapshotFolder. */
private class FakeSafDocuments : SafDocuments {

    data class Doc(val id: String, var displayName: String, var bytes: ByteArray)

    val documents = LinkedHashMap<String, Doc>()
    val createRequestedNames = ArrayList<String>()
    var outputOpenCount = 0
    var mangleCreateNames = false
    var mangleRenameNames = false
    var appendZipExtension = false
    var deleteReturnsFalse = false
    var throwOnCreate: RuntimeException? = null

    fun snapshotNamesToContent(): Map<String, String> =
        documents.values.associate { it.displayName to it.bytes.toString(Charsets.UTF_8) }

    private fun isChildren(uri: Uri): Boolean = uri.pathSegments.contains("children")

    private fun docId(uri: Uri): String = uri.pathSegments.last()

    private fun documentUri(id: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(
            DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID),
            id
        )

    override fun query(uri: Uri, projection: Array<String>): Cursor? {
        val cols = projection
        if (isChildren(uri)) {
            val cursor = MatrixCursor(cols)
            for (doc in documents.values) {
                cursor.addRow(
                    cols.map { col ->
                        when (col) {
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID -> doc.id
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME -> doc.displayName
                            DocumentsContract.Document.COLUMN_SIZE -> doc.bytes.size.toLong()
                            DocumentsContract.Document.COLUMN_LAST_MODIFIED -> 1_000L
                            else -> null
                        }
                    }.toTypedArray()
                )
            }
            return cursor
        }
        val id = docId(uri)
        val displayName = if (id == ROOT_ID) {
            "Fake folder"
        } else {
            documents[id]?.displayName
        } ?: return null
        val cursor = MatrixCursor(cols)
        cursor.addRow(
            cols.map { col ->
                when (col) {
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID -> id
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME -> displayName
                    DocumentsContract.Document.COLUMN_SIZE ->
                        if (id == ROOT_ID) 0L else documents[id]?.bytes?.size?.toLong() ?: 0L
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED -> 1_000L
                    else -> null
                }
            }.toTypedArray()
        )
        return cursor
    }

    override fun createDocument(parent: Uri, mimeType: String, displayName: String): Uri? {
        throwOnCreate?.let { throw it }
        createRequestedNames += displayName
        val withExtension = if (
            appendZipExtension && mimeType == "application/zip" && !displayName.endsWith(".zip")
        ) {
            "$displayName.zip"
        } else {
            displayName
        }
        val actual = if (mangleCreateNames) "$withExtension (1)" else withExtension
        val id = UUID.randomUUID().toString()
        documents[id] = Doc(id, actual, ByteArray(0))
        return documentUri(id)
    }

    override fun renameDocument(uri: Uri, displayName: String): Uri? {
        val id = docId(uri)
        val doc = documents[id] ?: return null
        doc.displayName = if (mangleRenameNames) "$displayName (1)" else displayName
        return documentUri(id)
    }

    override fun deleteDocument(uri: Uri): Boolean {
        if (deleteReturnsFalse) return false
        return documents.remove(docId(uri)) != null
    }

    override fun openInputStream(uri: Uri): InputStream? {
        val id = docId(uri)
        val doc = documents[id] ?: throw FileNotFoundException("missing $id")
        return ByteArrayInputStream(doc.bytes)
    }

    override fun openOutputStream(uri: Uri, mode: String): OutputStream? {
        val id = docId(uri)
        val doc = documents[id] ?: throw FileNotFoundException("missing $id")
        outputOpenCount++
        val out = ByteArrayOutputStream()
        return object : OutputStream() {
            override fun write(b: Int) = out.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun close() {
                val prefix = if (mode == "wt") ByteArray(0) else doc.bytes
                doc.bytes = prefix + out.toByteArray()
            }
        }
    }

    companion object {
        const val AUTHORITY = "com.mcqapp.test.documents"
        const val ROOT_ID = "root"
    }
}
