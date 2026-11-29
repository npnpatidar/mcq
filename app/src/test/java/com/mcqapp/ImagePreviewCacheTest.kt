package com.mcqapp

import android.graphics.Bitmap
import com.mcqapp.util.PreviewBitmapCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The decoded-preview cache is what stops a data-URI picture from being
 * base64-decoded and bitmap-decoded again every time a Browse row scrolls back
 * into view. It must return the identical bitmap, and it must stay bounded by
 * the bytes it holds *and* by entry count, so thousands of tiny images cannot
 * grow its key set without limit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImagePreviewCacheTest {

    private fun bitmap(size: Int = 32): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    @Test
    fun aStoredPreviewComesBackAsTheSameBitmap() {
        val cache = PreviewBitmapCache(maxBytes = 1 shl 20)
        val src = "data:image/png;base64,AAAA"
        val first = bitmap()
        cache.put(src, first)

        // Identical instance, not a re-decode: that is the whole point.
        assertSame(first, cache.bitmap(src))
        assertNull(cache.bitmap("data:image/png;base64,BBBB"))
    }

    @Test
    fun theByteBudgetEvictsTheOldestPreview() {
        // A fixed byte size per entry keeps the test independent of how the
        // shadow/JVM reports a bitmap's own byteCount.
        val cache = PreviewBitmapCache(maxBytes = 2_000) { 1_000 }
        val oldest = bitmap()
        cache.put("one", oldest)
        cache.put("two", bitmap())
        assertEquals(2_000, cache.sizeBytes())

        cache.put("three", bitmap())
        // Three entries of 1000 bytes cannot fit a 2000-byte budget.
        assertNull("the oldest entry is evicted", cache.bitmap("one"))
        assertEquals(2_000, cache.sizeBytes())
        // Eviction drops the reference; it never recycles a bitmap that a
        // composition may still be drawing.
        assertFalse("an evicted bitmap must not be recycled", oldest.isRecycled)
    }

    @Test
    fun theEntryBudgetBoundsTinyPreviewsThatCostNoBytes() {
        // A byte-only bound would let an unbounded key set through when the
        // images are 1x1; the entry cap is what stops it.
        val cache = PreviewBitmapCache(maxBytes = 1 shl 20, maxEntries = 2) { 1 }
        cache.put("one", bitmap(1))
        cache.put("two", bitmap(1))
        assertEquals(2, cache.count())

        cache.put("three", bitmap(1))
        assertEquals("entry count is capped", 2, cache.count())
        assertNull("the least recently used preview is evicted", cache.bitmap("one"))
        assertSame(cache.bitmap("three"), cache.bitmap("three"))
        // The byte accounting still matches what is held.
        assertEquals(2, cache.sizeBytes())
    }

    @Test
    fun aGetPromotesAPreviewSoTheUnusedOneIsEvictedFirst() {
        val cache = PreviewBitmapCache(maxBytes = 1 shl 20, maxEntries = 2) { 1 }
        val kept = bitmap(1)
        cache.put("kept", kept)
        cache.put("stale", bitmap(1))
        // Drawing "kept" again makes "stale" the least recently used.
        assertSame(kept, cache.bitmap("kept"))

        cache.put("new", bitmap(1))
        assertSame("a drawn preview survives", kept, cache.bitmap("kept"))
        assertNull("the untouched preview goes", cache.bitmap("stale"))
        assertSame(cache.bitmap("new"), cache.bitmap("new"))
    }

    @Test
    fun replacingAPreviewDoesNotDoubleCountItsBytes() {
        val cache = PreviewBitmapCache(maxBytes = 4_000) { 1_000 }
        cache.put("one", bitmap())
        cache.put("one", bitmap())
        // The old bitmap under the same key is released, not added on top.
        assertEquals(1_000, cache.sizeBytes())
        assertEquals(1, cache.count())
        cache.put("two", bitmap())
        assertEquals(2_000, cache.sizeBytes())
    }
}
