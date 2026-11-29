package com.mcqapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.ImageDownscale
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.ui.editor.PassageImageTarget
import com.mcqapp.ui.editor.PassagesViewModel
import com.mcqapp.util.CellEditPart
import com.mcqapp.util.canonicalCellImageSrc
import com.mcqapp.util.cellEditParts
import com.mcqapp.util.cellImageAllowed
import com.mcqapp.util.imgTagSrc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

/**
 * BEHAVIOUR: the passage form's gallery targets write the encoded picture into
 * exactly the place that asked for it — the scalar passage picture, one image
 * block, or one table cell. Cell picks go through the same 800 px / canonical
 * / 512 KB contract as the question editor, and an unreadable pick writes
 * nothing while reporting the failing target.
 *
 * Robolectric because the picker decodes real bitmaps; CI's x86_64 runner is
 * authoritative (the ARM64 host has no Robolectric native runtime).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class PassagePictureImageTest {

    private lateinit var app: McqApplication

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        app.repository.ensurePaperAndCategory("pic-paper", "Picture Paper", "pic-c1", "Picture Cat")
    }

    @After
    fun tearDown() {
        try {
            AppDatabase::class.java
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .set(null, null)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun pumpUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("timed out waiting for the pick", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).runToEndOfTasks()
            Thread.sleep(20)
        }
    }

    private fun newPassage(vararg elements: ContentElement, image: String? = null): String =
        runBlocking {
            app.repository.savePassage(
                Passage(
                    id = "",
                    categoryId = "pic-c1",
                    title = "Picture passage",
                    elements = elements.toList(),
                    image = image
                )
            )
        }

    /** A real PNG file; [noise] keeps a large picture incompressible. */
    private fun pngUri(width: Int, height: Int, noise: Boolean = false): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (noise) {
            val pixels = IntArray(width * height)
            val random = kotlin.random.Random(7)
            for (i in pixels.indices) {
                pixels[i] = 0xFF000000.toInt() or (random.nextInt() and 0x00FFFFFF)
            }
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        } else {
            bitmap.eraseColor(0xFF3366CC.toInt())
        }
        val file = File(app.cacheDir, "passage-pick-$width-$height-$noise.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    private fun bounds(src: String): Pair<Int, Int> {
        val (_, bytes) = ImageDownscale.parseDataUri(src) ?: error("not a data URI: $src")
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return options.outWidth to options.outHeight
    }

    @Test
    fun theScalarPictureTargetWritesAndClearsThePassageImage() {
        val pid = newPassage(ContentElement.TextElement("Body"))
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        assertNull(vm.form.value!!.image)

        vm.beginImagePick(PassageImageTarget.Picture)
        vm.onImagePicked(pngUri(120, 90))
        pumpUntil { vm.form.value?.image != null }

        val src = vm.form.value!!.image!!
        assertTrue("the picked picture is stored as a data URI: $src", src.startsWith("data:image/"))
        assertNull(vm.imageError.value)

        // Removing it is the null form the store persists.
        vm.setFormImage(null)
        assertNull(vm.form.value!!.image)
    }

    @Test
    fun theBlockTargetWritesOnlyThatImageBlock() {
        val pid = newPassage(
            ContentElement.TextElement("Body"),
            ContentElement.TableElement(listOf(listOf("cell"))),
            ContentElement.ImageElement("")
        )
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        val blockId = vm.form.value!!.blockIds[2]

        vm.beginImagePick(PassageImageTarget.Block(blockId))
        vm.onImagePicked(pngUri(64, 32))
        pumpUntil { (vm.form.value!!.elements[2] as ContentElement.ImageElement).src.isNotEmpty() }

        val image = vm.form.value!!.elements[2] as ContentElement.ImageElement
        assertTrue("the block holds the encoded source: ${image.src}", image.src.startsWith("data:image/"))
        assertEquals(ContentElement.TextElement("Body"), vm.form.value!!.elements[0])
        assertEquals(
            ContentElement.TableElement(listOf(listOf("cell"))),
            vm.form.value!!.elements[1]
        )
    }

    @Test
    fun theCellTargetGoesThroughTheCellDownscaleContract() {
        val pid = newPassage(
            ContentElement.TextElement("Body"),
            ContentElement.TableElement(listOf(listOf("cell")))
        )
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        val tableId = vm.form.value!!.blockIds[1]

        vm.beginImagePick(PassageImageTarget.Cell(tableId, 0, 0))
        vm.onImagePicked(pngUri(1600, 200))
        pumpUntil {
            val table = vm.form.value!!.elements[1] as ContentElement.TableElement
            table.rows[0][0].contains("<img") || vm.imageError.value != null
        }
        assertNull("the cell pick must not fail: ${vm.imageError.value}", vm.imageError.value)

        val table = vm.form.value!!.elements[1] as ContentElement.TableElement
        val tag = cellEditParts(table.rows[0][0]).filterIsInstance<CellEditPart.Image>().single().tag
        val src = imgTagSrc(tag)
        assertNotNull("the inserted tag is drawable", src)
        val source = src!!
        assertEquals("stored in the canonical unwrapped form", source, canonicalCellImageSrc(source))
        assertTrue("the picture is inside the cell cap", cellImageAllowed(source))
        val (width, height) = bounds(source)
        assertEquals("long edge capped at the cell dimension", 800, maxOf(width, height))
        assertEquals(100, height)
    }

    @Test
    fun aPickStartedOnAnotherFormNeverLands() {
        val first = newPassage(ContentElement.TextElement("First"))
        val second = newPassage(ContentElement.TextElement("Second"))
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(first) })
        vm.beginImagePick(PassageImageTarget.Picture)

        // The user closes A and opens B before the gallery result comes back.
        vm.openForm(runBlocking { app.repository.getPassage(second) })
        val before = vm.form.value!!.image
        vm.onImagePicked(pngUri(32, 32))
        // Give any late continuation a chance to land before asserting.
        repeat(5) {
            shadowOf(Looper.getMainLooper()).runToEndOfTasks()
            Thread.sleep(10)
        }

        assertEquals("B must keep its own picture", before, vm.form.value!!.image)
        assertNull("a dropped pick is not an error", vm.imageError.value)
    }

    @Test
    fun aPickDeliveredAfterCloseWritesNothing() {
        val existing = "data:image/png;base64,iVBORw0KGgo="
        val pid = newPassage(ContentElement.TextElement("Body"), image = existing)
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        vm.beginImagePick(PassageImageTarget.Picture)
        vm.closeForm()

        vm.onImagePicked(pngUri(32, 32))

        assertNull("no form is open to receive the result", vm.form.value)
        assertEquals(
            "the stored passage is untouched",
            existing,
            runBlocking { app.repository.getPassage(pid) }!!.image
        )
    }

    @Test
    fun anOversizedCellPickWritesNothingAndReportsTheCellMessage() {
        val pid = newPassage(
            ContentElement.TextElement("Body"),
            ContentElement.TableElement(listOf(listOf("cell")))
        )
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        val tableId = vm.form.value!!.blockIds[1]
        val before = (vm.form.value!!.elements[1] as ContentElement.TableElement).rows[0][0]

        vm.beginImagePick(PassageImageTarget.Cell(tableId, 0, 0))
        vm.onImagePicked(pngUri(1600, 1600, noise = true))
        pumpUntil { vm.imageError.value != null }

        assertEquals(
            R.string.editor_cell_image_too_large,
            vm.imageError.value!!.messageRes
        )
        assertEquals(
            PassageImageTarget.Cell(tableId, 0, 0),
            vm.imageError.value!!.target
        )
        assertEquals(
            "an oversized cell picture must not be stored",
            before,
            (vm.form.value!!.elements[1] as ContentElement.TableElement).rows[0][0]
        )
    }

    @Test
    fun anUnreadablePickWritesNothingAndReportsItsTarget() {
        val pid = newPassage(ContentElement.TextElement("Body"))
        val vm = PassagesViewModel(app)
        vm.openForm(runBlocking { app.repository.getPassage(pid) })
        val before = vm.form.value!!.elements
        val missing = Uri.fromFile(File(app.cacheDir, "does-not-exist.png"))

        vm.beginImagePick(PassageImageTarget.Block(vm.form.value!!.blockIds[0]))
        vm.onImagePicked(missing)
        pumpUntil { vm.imageError.value != null }

        assertSame("nothing may be written", before, vm.form.value!!.elements)
        assertEquals(R.string.editor_image_unreadable, vm.imageError.value!!.messageRes)
        assertEquals(PassageImageTarget.Block(vm.form.value!!.blockIds[0]), vm.imageError.value!!.target)
    }
}
