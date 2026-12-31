package com.mcqapp.data.snapshot

import com.mcqapp.util.Logger
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.InputStream
import java.time.ZoneId

/**
 * One child of the snapshot folder. [lastModifiedMs] is the provider's
 * reported modification time when it offers one (used to age temp files);
 * [documentId] is the provider's own id, so a caller that already listed the
 * folder can read/delete without listing it again.
 */
data class SnapshotFile(
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long? = null,
    val documentId: String? = null
)

/** A clean storage failure: missing/revoked tree, provider refusal, missing file. */
class SnapshotStorageException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * The folder a snapshot lives in. Production is a SAF tree
 * ([SafSnapshotFolder]); tests use [InMemorySnapshotFolder]. All operations
 * are suspend and expected to hop to IO in their implementation.
 */
interface SnapshotFolder {
    suspend fun list(): List<SnapshotFile>
    suspend fun exists(name: String): Boolean
    suspend fun read(name: String): InputStream
    suspend fun write(name: String, source: InputStream)
    suspend fun delete(name: String)
    /** Rename within the folder; false when the provider cannot. */
    suspend fun rename(from: String, to: String): Boolean
    suspend fun displayName(): String?
    /** Whether the persisted tree permission (read + write) is still held. */
    suspend fun permissionHeld(): Boolean

    /** Reads an already-listed file without another folder listing. */
    suspend fun read(file: SnapshotFile): InputStream = read(file.name)

    /** Deletes an already-listed file without another folder listing. */
    suspend fun delete(file: SnapshotFile) = delete(file.name)
}

/**
 * Writes [name] through its temp name — `<base>.tmp.zip` for a managed
 * `<base>.zip` name ([SnapshotNaming.tempName]) — and renames it into place,
 * falling back to a direct write when rename is unavailable or fails. The temp
 * is always removed on failure; [open] supplies a fresh stream for the fallback.
 */
internal suspend fun SnapshotFolder.writeAtomically(name: String, open: () -> InputStream) {
    require(SnapshotNaming.isManagedName(name) || SnapshotNaming.isTempName(name)) {
        "not a snapshot file name: $name"
    }
    val temp = SnapshotNaming.tempName(name)
    runCatching { if (exists(temp)) delete(temp) }
    val tempWritten = try {
        open().use { write(temp, it) }
        true
    } catch (e: Throwable) {
        runCatching { if (exists(temp)) delete(temp) }
        throw e
    }
    if (tempWritten) {
        val renamed = try {
            rename(temp, name)
        } catch (e: CancellationException) {
            runCatching { if (exists(temp)) delete(temp) }
            throw e
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Provider refused rename $temp -> $name; writing directly", e)
            false
        }
        if (renamed) return
        runCatching { if (exists(temp)) delete(temp) }
    }
    // Fallback: direct write. Record whether the target existed so a failed
    // fallback write does not delete someone else's earlier document.
    val targetExisted = runCatching { exists(name) }.getOrDefault(false)
    try {
        open().use { write(name, it) }
    } catch (e: Throwable) {
        if (!targetExisted) runCatching { if (exists(name)) delete(name) }
        throw e
    }
}

/**
 * In-memory folder for pure-JVM tests. Records writes and deletes so tests can
 * prove the content blob is not rewritten when only progress changed.
 */
class InMemorySnapshotFolder(
    initial: Map<String, ByteArray> = emptyMap(),
    var folderDisplayName: String? = "In-memory folder",
    var permitted: Boolean = true,
    var renameSupported: Boolean = true
) : SnapshotFolder {

    private val files = LinkedHashMap<String, ByteArray>()
    private val modified = HashMap<String, Long>()
    private val lock = Any()
    val writes: MutableList<String> = ArrayList()
    val deletes: MutableList<String> = ArrayList()
    val renames: MutableList<Pair<String, String>> = ArrayList()

    /** Names whose next write fails, to exercise failure/cleanup paths. */
    val failingWrites: MutableSet<String> = HashSet()

    init {
        files.putAll(initial)
        val now = System.currentTimeMillis()
        initial.keys.forEach { modified[it] = now }
    }

    fun names(): List<String> = synchronized(lock) { files.keys.sorted() }

    fun bytes(name: String): ByteArray? = synchronized(lock) { files[name] }

    fun put(name: String, bytes: ByteArray, lastModifiedMs: Long? = null) {
        synchronized(lock) {
            files[name] = bytes
            modified[name] = lastModifiedMs ?: System.currentTimeMillis()
        }
    }

    override suspend fun list(): List<SnapshotFile> = synchronized(lock) {
        checkPermitted()
        files.map { (name, bytes) ->
            SnapshotFile(name, bytes.size.toLong(), modified[name])
        }.sortedBy { it.name }
    }

    override suspend fun exists(name: String): Boolean = synchronized(lock) {
        checkPermitted()
        name in files
    }

    override suspend fun read(name: String): InputStream {
        val bytes = synchronized(lock) {
            checkPermitted()
            files[name] ?: throw SnapshotStorageException("Missing snapshot file '$name'.")
        }
        return bytes.inputStream()
    }

    override suspend fun write(name: String, source: InputStream) {
        val bytes = source.use { it.readBytes() }
        synchronized(lock) {
            checkPermitted()
            if (name in failingWrites) {
                throw SnapshotStorageException("Simulated write failure for '$name'.")
            }
            writes += name
            files[name] = bytes
            modified[name] = System.currentTimeMillis()
        }
    }

    override suspend fun delete(name: String) {
        synchronized(lock) {
            checkPermitted()
            deletes += name
            files.remove(name)
            modified.remove(name)
        }
    }

    override suspend fun rename(from: String, to: String): Boolean = synchronized(lock) {
        checkPermitted()
        if (!renameSupported) return@synchronized false
        val bytes = files[from] ?: return@synchronized false
        files.remove(from)
        files[to] = bytes
        modified.remove(from)
        modified[to] = System.currentTimeMillis()
        renames += from to to
        true
    }

    override suspend fun displayName(): String? = folderDisplayName

    override suspend fun permissionHeld(): Boolean = permitted

    private fun checkPermitted() {
        if (!permitted) throw SnapshotStorageException("Snapshot folder permission was lost.")
    }
}
