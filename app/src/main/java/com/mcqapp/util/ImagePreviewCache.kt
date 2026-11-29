package com.mcqapp.util

import android.graphics.Bitmap

/**
 * One bounded LRU of decoded data-URI previews, keyed by the full data URI —
 * correctness first; the entries are bounded, so the keys are too.
 *
 * Bounded twice: by the bitmap bytes held (ten 1600 px photos and ten icons
 * must not cost the same) and by entry count, so thousands of tiny images
 * cannot grow the key set without bound. Both limits are enforced on insert;
 * access order means the last drawn preview survives.
 *
 * An evicted bitmap is never recycled. A composition may still be drawing the
 * bitmap it read a moment ago, and recycling under it would crash the
 * renderer; dropping the reference and letting the GC free it once nothing
 * draws it is the safe trade.
 */
internal class PreviewBitmapCache(
    private val maxBytes: Int,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val bytesOf: (Bitmap) -> Int = { it.byteCount }
) {
    // Access-ordered: a get counts as a use, so eviction takes the preview
    // that has gone longest without being drawn.
    private val entries = LinkedHashMap<String, Bitmap>(16, 0.75f, true)
    private var heldBytes = 0

    @Synchronized
    fun bitmap(src: String): Bitmap? = entries[src]

    @Synchronized
    fun put(src: String, bitmap: Bitmap) {
        entries.put(src, bitmap)?.let { heldBytes -= bytesOf(it) }
        heldBytes += bytesOf(bitmap)
        trim()
    }

    @Synchronized
    fun sizeBytes(): Int = heldBytes

    @Synchronized
    fun count(): Int = entries.size

    /** Drops least-recently-used entries; a dropped bitmap is never recycled. */
    private fun trim() {
        val oldest = entries.entries.iterator()
        while ((entries.size > maxEntries || heldBytes > maxBytes) && oldest.hasNext()) {
            val entry = oldest.next()
            oldest.remove()
            heldBytes -= bytesOf(entry.value)
        }
    }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 256
    }
}

/**
 * The app-wide preview cache: a hit draws on the first frame, so scrolling back
 * to an image never decodes it again.
 */
internal object ImagePreviewCache {
    /** An eighth of the process heap, capped so a big-heap device stays modest. */
    private const val MAX_BYTES = 24 * 1024 * 1024

    /** Alongside the byte budget: thousands of tiny previews must not pin keys. */
    private const val MAX_ENTRIES = 256

    private val cache by lazy {
        PreviewBitmapCache(
            maxBytes = (Runtime.getRuntime().maxMemory() / 8)
                .coerceAtMost(MAX_BYTES.toLong())
                .coerceAtLeast(1L shl 20)
                .toInt(),
            maxEntries = MAX_ENTRIES
        )
    }

    fun decoded(src: String): Bitmap? = cache.bitmap(src)

    fun put(src: String, bitmap: Bitmap) = cache.put(src, bitmap)
}
