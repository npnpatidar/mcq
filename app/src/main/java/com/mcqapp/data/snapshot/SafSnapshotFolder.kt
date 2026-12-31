package com.mcqapp.data.snapshot

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream

/** Whether the persisted SAF tree permission is still held for [uri]. */
object SnapshotFolderPermissions {
    fun isHeld(context: Context, uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }

    fun isHeld(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            isHeld(context, uriString.toUri())
        } catch (e: Exception) {
            false
        }
    }
}

/** The thin DocumentsContract surface [SafSnapshotFolder] needs. */
internal interface SafDocuments {
    fun query(uri: Uri, projection: Array<String>): Cursor?
    fun createDocument(parent: Uri, mimeType: String, displayName: String): Uri?
    fun renameDocument(uri: Uri, displayName: String): Uri?
    fun deleteDocument(uri: Uri): Boolean
    fun openInputStream(uri: Uri): InputStream?
    fun openOutputStream(uri: Uri, mode: String): OutputStream?
}

private class ResolverSafDocuments(private val resolver: ContentResolver) : SafDocuments {
    override fun query(uri: Uri, projection: Array<String>): Cursor? =
        resolver.query(uri, projection, null, null, null)

    override fun createDocument(parent: Uri, mimeType: String, displayName: String): Uri? =
        DocumentsContract.createDocument(resolver, parent, mimeType, displayName)

    override fun renameDocument(uri: Uri, displayName: String): Uri? =
        DocumentsContract.renameDocument(resolver, uri, displayName)

    override fun deleteDocument(uri: Uri): Boolean =
        DocumentsContract.deleteDocument(resolver, uri)

    override fun openInputStream(uri: Uri): InputStream? =
        resolver.openInputStream(uri)

    override fun openOutputStream(uri: Uri, mode: String): OutputStream? =
        resolver.openOutputStream(uri, mode)
}

/**
 * SAF implementation over a tree URI from `ACTION_OPEN_DOCUMENT_TREE`.
 * Documents are addressed through [DocumentsContract]; every operation maps a
 * missing/revoked tree (`SecurityException`, `FileNotFoundException`) or a
 * provider refusal/runtime failure to a clean [SnapshotStorageException], never
 * a crash.
 *
 * `delete` refuses names that do not match our exact snapshot/temp patterns,
 * so a foreign document in the tree is never touched.
 */
class SafSnapshotFolder internal constructor(
    context: Context,
    private val treeUri: Uri,
    documents: SafDocuments? = null
) : SnapshotFolder {

    private val appContext: Context = context.applicationContext
    private val documents: SafDocuments =
        documents ?: ResolverSafDocuments(appContext.contentResolver)

    private data class Child(
        val documentId: String,
        val name: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long?
    )

    private fun rootDocumentUri(): Uri =
        DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )

    private fun documentUri(documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    private fun storageException(e: Throwable, fallback: String): SnapshotStorageException {
        if (e is CancellationException) throw e
        return when (e) {
            is SnapshotStorageException -> e
            is SecurityException ->
                SnapshotStorageException("Snapshot folder permission was lost.", e)
            is FileNotFoundException ->
                SnapshotStorageException("The snapshot folder no longer exists.", e)
            else -> SnapshotStorageException(fallback, e)
        }
    }

    private fun children(): List<Child> {
        val parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val out = ArrayList<Child>()
        try {
            documents.query(uri, projection)?.use { cursor ->
                val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modifiedIndex =
                    cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idIndex < 0 || nameIndex < 0) return out
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        cursor.getLong(sizeIndex)
                    } else {
                        0L
                    }
                    val modified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) {
                        cursor.getLong(modifiedIndex)
                    } else {
                        null
                    }
                    out += Child(id, name, size, modified)
                }
            }
        } catch (e: Exception) {
            throw storageException(e, "The snapshot folder is not available.")
        }
        return out
    }

    private fun findChild(name: String): Child? = children().firstOrNull { it.name == name }

    private fun displayNameOf(uri: Uri): String? = try {
        documents.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
            ?.use { cursor ->
            val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    } catch (e: Exception) {
        throw storageException(e, "The snapshot folder is not available.")
    }

    /**
     * Creates [name] and verifies the provider honoured it exactly. Some
     * providers silently append " (1)" to duplicates; that stray document is
     * deleted and the operation fails so [writeAtomically] can fall back.
     *
     * The display-name check stays deliberately strict. Android's SAF provider
     * (DocumentsUI / ExternalStorageProvider) appends an extension matching
     * `application/zip` when the requested display name has no extension it
     * recognises for that MIME type — a temp named `content-….zip.tmp` was
     * created as `content-….zip.tmp.zip` and every write failed here. Snapshot
     * temp names therefore end in `.zip` ([SnapshotNaming.tempName]), so the
     * provider has nothing to append and the check still catches duplicates.
     */
    private fun createDocumentChecked(name: String): Uri {
        val created = try {
            documents.createDocument(rootDocumentUri(), MIME_TYPE, name)
        } catch (e: Exception) {
            throw storageException(e, "Could not create '$name' in the snapshot folder.")
        } ?: throw SnapshotStorageException("Could not create '$name' in the snapshot folder.")
        val actual = try {
            displayNameOf(created)
        } catch (e: Exception) {
            runCatching { documents.deleteDocument(created) }
            throw e
        }
        if (actual != name) {
            runCatching { documents.deleteDocument(created) }
            throw SnapshotStorageException(
                "The provider created '$actual' instead of '$name' in the snapshot folder."
            )
        }
        return created
    }

    private fun openInput(uri: Uri, name: String): InputStream {
        val stream = try {
            documents.openInputStream(uri)
        } catch (e: Exception) {
            throw storageException(e, "Could not open '$name' for reading.")
        }
        return stream
            ?: throw SnapshotStorageException("Could not open '$name' for reading.")
    }

    private fun deleteUri(uri: Uri, name: String) {
        val deleted = try {
            documents.deleteDocument(uri)
        } catch (e: FileNotFoundException) {
            // Already gone.
            return
        } catch (e: Exception) {
            throw storageException(e, "Could not delete '$name' from the snapshot folder.")
        }
        if (!deleted) {
            throw SnapshotStorageException("Could not delete '$name' from the snapshot folder.")
        }
    }

    override suspend fun list(): List<SnapshotFile> = withContext(Dispatchers.IO) {
        children().map {
            SnapshotFile(it.name, it.sizeBytes, it.lastModifiedMs, it.documentId)
        }
    }

    override suspend fun exists(name: String): Boolean = withContext(Dispatchers.IO) {
        findChild(name) != null
    }

    override suspend fun read(name: String): InputStream = withContext(Dispatchers.IO) {
        val child = findChild(name)
            ?: throw SnapshotStorageException("Snapshot file '$name' is missing from the folder.")
        openInput(documentUri(child.documentId), name)
    }

    override suspend fun read(file: SnapshotFile): InputStream = withContext(Dispatchers.IO) {
        val uri = file.documentId?.let { documentUri(it) }
            ?: findChild(file.name)?.let { documentUri(it.documentId) }
            ?: throw SnapshotStorageException(
                "Snapshot file '${file.name}' is missing from the folder."
            )
        openInput(uri, file.name)
    }

    override suspend fun write(name: String, source: InputStream) = withContext(Dispatchers.IO) {
        if (!SnapshotNaming.isManagedName(name) && !SnapshotNaming.isTempName(name)) {
            throw SnapshotStorageException("Refusing to write a non-snapshot file name: $name")
        }
        val existing = try {
            findChild(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw storageException(e, "Could not write '$name' to the snapshot folder.")
        }
        if (existing != null) {
            // Snapshot and temp names are unique (content-addressed blobs need
            // deleting before a rewrite; progress names carry the timestamp).
            // Opening an existing document with "wt" truncates it before the
            // replacement bytes arrive, so a failed or cancelled write could
            // destroy the old document. Never overwrite in place: treat an
            // unexpected existing target as a clean error instead.
            throw SnapshotStorageException(
                "Snapshot file '$name' already exists; refusing to overwrite it in place."
            )
        }
        val docUri = try {
            createDocumentChecked(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw storageException(e, "Could not write '$name' to the snapshot folder.")
        }
        try {
            val out = try {
                documents.openOutputStream(docUri, "wt")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw storageException(e, "Could not write '$name' to the snapshot folder.")
            } ?: throw SnapshotStorageException("Could not open '$name' for writing.")
            out.use { target ->
                source.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        target.write(buf, 0, n)
                    }
                }
            }
        } catch (e: Throwable) {
            // Only a document this call created is deleted; no pre-existing
            // document is ever opened or touched by this write path.
            runCatching { documents.deleteDocument(docUri) }
            if (e is CancellationException) throw e
            throw storageException(e, "Could not write '$name' to the snapshot folder.")
        }
    }

    override suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        if (!SnapshotNaming.isManagedName(name) && !SnapshotNaming.isTempName(name)) return@withContext
        val child = findChild(name) ?: return@withContext
        deleteUri(documentUri(child.documentId), name)
    }

    override suspend fun delete(file: SnapshotFile) = withContext(Dispatchers.IO) {
        if (!SnapshotNaming.isManagedName(file.name) &&
            !SnapshotNaming.isTempName(file.name)
        ) return@withContext
        val uri = file.documentId?.let { documentUri(it) }
            ?: findChild(file.name)?.let { documentUri(it.documentId) }
            ?: return@withContext
        deleteUri(uri, file.name)
    }

    override suspend fun rename(from: String, to: String): Boolean = withContext(Dispatchers.IO) {
        if (!SnapshotNaming.isManagedName(from) && !SnapshotNaming.isTempName(from)) {
            return@withContext false
        }
        if (!SnapshotNaming.isManagedName(to)) return@withContext false
        val child = findChild(from) ?: return@withContext false
        val renamed = try {
            documents.renameDocument(documentUri(child.documentId), to)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw SnapshotStorageException("Snapshot folder permission was lost.", e)
        } catch (e: FileNotFoundException) {
            return@withContext false
        } catch (e: Exception) {
            return@withContext false
        } ?: return@withContext false
        val actual = try {
            displayNameOf(renamed)
        } catch (e: Exception) {
            runCatching { documents.deleteDocument(renamed) }
            throw e
        }
        if (actual != to) {
            runCatching { documents.deleteDocument(renamed) }
            throw SnapshotStorageException(
                "The provider renamed '$from' to '$actual' instead of '$to'."
            )
        }
        true
    }

    override suspend fun displayName(): String? = withContext(Dispatchers.IO) {
        try {
            displayNameOf(rootDocumentUri())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun permissionHeld(): Boolean =
        SnapshotFolderPermissions.isHeld(appContext, treeUri)

    private companion object {
        const val MIME_TYPE = "application/zip"
    }
}
