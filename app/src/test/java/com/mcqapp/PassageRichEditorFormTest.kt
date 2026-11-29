package com.mcqapp

import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Paper
import com.mcqapp.domain.Passage
import com.mcqapp.ui.editor.EditorBlockType
import com.mcqapp.ui.editor.PassageFormStore
import com.mcqapp.ui.editor.isPassageFormDirty
import com.mcqapp.ui.editor.passageContentChanged
import com.mcqapp.ui.editor.seedCategoryForNewPassage
import com.mcqapp.util.CellEditPart
import com.mcqapp.util.cellEditParts
import com.mcqapp.util.cellImageTag
import com.mcqapp.util.chemCellHtml
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BEHAVIOUR: the passage editor edits the passage's real element list, not a
 * flattened text run. Editing one text block used to replace every other block
 * with a single TextElement (the in-app dialog's data loss); these pure-JVM
 * tests pin the element/block-id invariants the new screen relies on.
 */
class PassageRichEditorFormTest {

    private val png = "data:image/png;base64,AAAA"
    private val formulaCell = "<math><mi>y</mi></math>"
    private val pictureCell = cellImageTag(png)
    private val structureCell = chemCellHtml(
        ContentElement.ChemElement(
            smiles = "CCO",
            formula = "C2H5OH",
            caption = "ethanol",
            spoken = "ethanol"
        ),
        includePng = false
    )
    private val table = ContentElement.TableElement(
        listOf(listOf("plain", formulaCell, pictureCell, structureCell))
    )
    private val formula = ContentElement.MathElement("<math><mi>x</mi></math>")
    private val chemistry = ContentElement.ChemElement(
        smiles = "c1ccccc1",
        formula = "C6H6",
        caption = "benzene",
        spoken = "benzene"
    )
    private val original = Passage(
        id = "p1",
        categoryId = "c1",
        title = "Rich",
        elements = listOf(ContentElement.TextElement("intro"), table, formula, chemistry),
        image = png
    )

    @Test
    fun openingSeedsParallelBlocksAndKeepsThePicture() {
        val store = PassageFormStore()
        store.open(original)

        val form = store.form!!
        assertEquals(original.elements, form.elements)
        assertEquals(original.elements.size, form.blockIds.size)
        assertEquals(form.blockIds.size, form.blockIds.distinct().size)
        assertEquals(png, form.image)
        assertEquals("p1", form.original!!.id)
    }

    @Test
    fun editingOneTextBlockKeepsEveryOtherElement() {
        val store = PassageFormStore()
        store.open(original)
        val idsBefore = store.form!!.blockIds

        store.updateBlock(0, ContentElement.TextElement("changed"))

        val form = store.form!!
        assertEquals(ContentElement.TextElement("changed"), form.elements[0])
        // The data-loss regression: the table, formula and chemistry must still
        // be there, and the scalar picture must not be dropped.
        assertEquals(table, form.elements[1])
        assertEquals(formula, form.elements[2])
        assertEquals(chemistry, form.elements[3])
        assertEquals(png, form.image)
        assertEquals(idsBefore, form.blockIds)
    }

    @Test
    fun addingABlockKeepsEveryIdPairedWithItsElement() {
        val store = PassageFormStore()
        store.open(original)
        val oldIds = store.form!!.blockIds.toList()

        store.addBlock(EditorBlockType.IMAGE)

        val form = store.form!!
        assertEquals(original.elements.size + 1, form.elements.size)
        assertEquals(form.elements.size, form.blockIds.size)
        assertEquals(oldIds, form.blockIds.take(oldIds.size))
        assertTrue("a new block needs a fresh id", form.blockIds.last() !in oldIds)
        assertEquals(ContentElement.ImageElement(""), form.elements.last())
    }

    @Test
    fun movingABlockCarriesItsIdAndElementTogether() {
        val store = PassageFormStore()
        store.open(original)
        val (text, tableBlock, math, chem) = store.form!!.elements
        val ids = store.form!!.blockIds

        store.moveBlockDown(0)

        val moved = store.form!!
        assertEquals(listOf(tableBlock, text, math, chem), moved.elements)
        assertEquals(listOf(ids[1], ids[0], ids[2], ids[3]), moved.blockIds)

        store.moveBlockUp(3)

        val back = store.form!!
        assertEquals(listOf(tableBlock, text, chem, math), back.elements)
        assertEquals(listOf(ids[1], ids[0], ids[3], ids[2]), back.blockIds)
    }

    @Test
    fun removingABlockDropsOnlyItsId() {
        val store = PassageFormStore()
        store.open(original)
        val (_, tableBlock, math, chem) = store.form!!.elements
        val ids = store.form!!.blockIds

        store.removeBlock(0)

        val remaining = store.form!!
        assertEquals(listOf(tableBlock, math, chem), remaining.elements)
        assertEquals(listOf(ids[1], ids[2], ids[3]), remaining.blockIds)
        assertEquals(png, remaining.image)
    }

    @Test
    fun cellTextAndRichPartsApplyThroughTheBlockId() {
        val store = PassageFormStore()
        store.open(original)
        val tableId = store.form!!.blockIds[1]

        // Text edits keep the cell's rich parts and every other cell.
        store.updateTableCellText(tableId, 0, 0, "edited")
        var updated = store.form!!.elements[1] as ContentElement.TableElement
        assertEquals("edited", updated.rows[0][0])
        assertEquals(formulaCell, updated.rows[0][1])
        assertEquals(pictureCell, updated.rows[0][2])
        assertEquals(structureCell, updated.rows[0][3])

        // Insert a formula, a picture and a structure into the same cell.
        val formulaMml = "<math><mi>z</mi></math>"
        store.setTableCellPart(tableId, 0, 1, null, CellEditPart.Formula(formulaMml))
        store.setTableCellPart(
            tableId, 0, 1, null,
            CellEditPart.Image(cellImageTag(png))
        )
        store.setTableCellPart(
            tableId, 0, 1, null,
            CellEditPart.Structure(ContentElement.ChemElement(smiles = "CCC"))
        )

        updated = store.form!!.elements[1] as ContentElement.TableElement
        val parts = cellEditParts(updated.rows[0][1])
        assertTrue(parts.any { it is CellEditPart.Formula && it.mathml == formulaMml })
        assertTrue(parts.any { it is CellEditPart.Image })
        assertTrue(parts.any { it is CellEditPart.Structure && it.element.smiles == "CCC" })

        // Remove the structure again; the rest of the cell survives.
        val structureIndex = parts.indexOfFirst { it is CellEditPart.Structure }
        store.removeTableCellPart(tableId, 0, 1, structureIndex)
        updated = store.form!!.elements[1] as ContentElement.TableElement
        val after = cellEditParts(updated.rows[0][1])
        assertTrue(after.none { it is CellEditPart.Structure })
        assertTrue(after.any { it is CellEditPart.Formula })
        assertTrue(after.any { it is CellEditPart.Image })

        // Everything outside the edited table is untouched.
        assertEquals(formula, store.form!!.elements[2])
        assertEquals(chemistry, store.form!!.elements[3])
    }

    @Test
    fun toPassageWritesTheElementsAndPictureNeverAFlattenedTextRun() {
        val store = PassageFormStore()
        store.open(original)
        store.updateBlock(0, ContentElement.TextElement("changed"))
        store.setTitle("  New title  ")

        val passage = store.form!!.toPassage("c2")

        assertEquals("p1", passage.id)
        assertEquals("c2", passage.categoryId)
        assertEquals("New title", passage.title)
        assertEquals(store.form!!.elements, passage.elements)
        assertEquals(png, passage.image)
        assertTrue(passage.elements.any { it is ContentElement.TableElement })
        assertTrue(passage.elements.any { it is ContentElement.MathElement })
        assertTrue(passage.elements.any { it is ContentElement.ChemElement })
    }

    @Test
    fun aNewFormGetsABlankId() {
        val store = PassageFormStore()
        store.open(null)
        store.setTitle("Fresh")

        val passage = store.form!!.toPassage("c1")

        assertEquals("", passage.id)
        assertEquals("Fresh", passage.title)
        assertTrue(passage.elements.isEmpty())
    }

    @Test
    fun aPreviewCaptureLandsOnTheNamedStructureAndRejectsAStaleKey() {
        val capturedPng = "data:image/png;base64,iVBORw0KGgo="
        val otherPng = "data:image/png;base64,iVBORw0KGgoAAA=="
        val store = PassageFormStore()
        store.open(original)
        // A capture is applied only after the block list itself changed; the
        // preview rasterising an untouched form must not count as an edit.
        store.updateBlock(0, ContentElement.TextElement("edited intro"))
        val tableId = store.form!!.blockIds[1]
        val chemistryId = store.form!!.blockIds[3]

        // A structure inside a table cell is keyed by table id, row/column and
        // the SMILES that drew it.
        store.applyChemCapture("$tableId#0:3@CCO", capturedPng)
        val cell = (store.form!!.elements[1] as ContentElement.TableElement).rows[0][3]
        assertTrue("the cell structure must carry the captured PNG: $cell", "data-png=" in cell)

        // A top-level chem block is keyed by its block id and SMILES.
        store.applyChemCapture("$chemistryId@c1ccccc1", capturedPng)
        assertEquals(
            capturedPng,
            (store.form!!.elements[3] as ContentElement.ChemElement).diagram
        )

        // A capture drawn from a SMILES the block no longer holds writes
        // nothing and leaves the list instance alone.
        val before = store.form!!.elements
        store.applyChemCapture("$chemistryId@CCO", otherPng)
        assertSame(before, store.form!!.elements)
    }

    @Test
    fun capturesOnAnUntouchedFormAreIgnoredAndDoNotDirty() {
        val capturedPng = "data:image/png;base64,iVBORw0KGgo="
        val store = PassageFormStore()
        store.open(original)
        val before = store.form!!.elements
        val tableId = store.form!!.blockIds[1]
        val chemistryId = store.form!!.blockIds[3]

        store.applyChemCapture("$tableId#0:3@CCO", capturedPng)
        store.applyChemCapture("$chemistryId@c1ccccc1", capturedPng)

        // The untouched form keeps its exact elements: no diagram/data-png was
        // written, so the form stays clean and a Save cannot reset schedules.
        assertSame(before, store.form!!.elements)
        assertFalse(isPassageFormDirty(store.form!!))
        assertFalse(passageContentChanged(store.form!!))
    }

    @Test
    fun aNewFormBecomesCapturableOnceItHasABlock() {
        val capturedPng = "data:image/png;base64,iVBORw0KGgo="
        val store = PassageFormStore()
        store.open(null)

        // An empty new form has nothing to capture into.
        store.applyChemCapture("pb0@c1ccccc1", capturedPng)
        assertTrue(store.form!!.elements.isEmpty())

        store.addBlock(EditorBlockType.CHEM)
        val blockId = store.form!!.blockIds.single()
        store.applyChemCapture("$blockId@c1ccccc1", capturedPng)
        assertEquals(
            capturedPng,
            (store.form!!.elements.single() as ContentElement.ChemElement).diagram
        )
    }

    @Test
    fun aCategoryOnlySaveKeepsTheOriginalElementsAndDoesNotWarn() {
        val store = PassageFormStore()
        store.open(original)
        store.setCategory("c2")

        assertTrue("category still asks before closing", isPassageFormDirty(store.form!!))
        assertFalse("a category move resets no schedule", passageContentChanged(store.form!!))
        val passage = store.form!!.toPassage("c2")
        assertEquals(original.elements, passage.elements)
        assertEquals(original.image, passage.image)
    }

    @Test
    fun contentChangedUsesTheTrimmedTitleAndTheStoredSide() {
        val store = PassageFormStore()
        store.open(original)
        assertFalse(passageContentChanged(store.form!!))

        // A whitespace-only title edit is not content: Save trims it away.
        store.setTitle("  Rich  ")
        assertFalse(isPassageFormDirty(store.form!!))
        assertFalse(passageContentChanged(store.form!!))

        store.setTitle("Edited")
        assertTrue(isPassageFormDirty(store.form!!))
        assertTrue(passageContentChanged(store.form!!))

        // A stored title with edge whitespace changes on save even when the
        // draft is otherwise untouched: the notice must be honest about it.
        val untrimmed = PassageFormStore()
        untrimmed.open(original.copy(title = " Rich "))
        assertFalse("trim vs trim ignores a whitespace-only edit", isPassageFormDirty(untrimmed.form!!))
        assertTrue(
            "save would rewrite the stored untrimmed title",
            passageContentChanged(untrimmed.form!!)
        )
    }

    @Test
    fun newPassageSeedFollowsTheAppliedPaperScope() {
        fun category(id: String, paperId: String) =
            CategoryNode(id = id, paperId = paperId, title = id, parentId = null)
        val first = Paper(
            id = "paper-1",
            title = "First",
            categories = listOf(category("c1", "paper-1"))
        )
        val second = Paper(
            id = "paper-2",
            title = "Second",
            categories = listOf(category("c2", "paper-2"))
        )
        val empty = Paper(id = "paper-3", title = "Empty")

        assertEquals(
            "c2",
            seedCategoryForNewPassage(listOf(first, second, empty), "paper-2")
        )
        assertEquals(
            "the all-papers list starts at the first paper's first category",
            "c1",
            seedCategoryForNewPassage(listOf(first, second, empty), null)
        )
        assertEquals(
            "an empty scoped paper falls back to the first category overall",
            "c1",
            seedCategoryForNewPassage(listOf(empty, first, second), "paper-3")
        )
    }

    @Test
    fun thePassagePreviewWiresCellCaptureAndTheScalarPicture() {
        val screen = File("src/main/java/com/mcqapp/ui/editor/PassagesScreen.kt").readText()
        val preview = screen.substringAfter("testTag(\"passage-preview\")")
        assertTrue(
            "preview must key cell structures by the passage block ids: $preview",
            preview.contains("cellBlockIds = form.blockIds")
        )
        assertTrue(
            "preview must forward the capture callback: $preview",
            preview.contains("onChemDiagram = onChemDiagram")
        )
        assertTrue(
            "preview must draw the scalar passage picture",
            preview.contains("QuestionImage(") &&
                preview.contains("src = form.image") &&
                preview.contains("contentDescription = stringResource(R.string.passage_image)")
        )
    }

    @Test
    fun anUntouchedSeededFormIsNotDirty() {
        val store = PassageFormStore()
        store.open(original)
        store.seedCategory("c1")
        assertFalse(isPassageFormDirty(store.form!!))

        val fresh = PassageFormStore()
        fresh.open(null)
        fresh.seedCategory("c1")
        assertFalse("an untouched new form closes without a prompt", isPassageFormDirty(fresh.form!!))
    }

    @Test
    fun titleElementImageAndCategoryChangesAreDirty() {
        fun opened(): PassageFormStore = PassageFormStore().apply { open(original) }

        val byTitle = opened().apply { setTitle("Edited") }
        assertTrue(isPassageFormDirty(byTitle.form!!))

        val byElement = opened().apply { updateBlock(0, ContentElement.TextElement("Edited")) }
        assertTrue(isPassageFormDirty(byElement.form!!))

        val byImage = opened().apply { setImage(null) }
        assertTrue(isPassageFormDirty(byImage.form!!))

        val byCategory = opened().apply { setCategory("c2") }
        assertTrue(isPassageFormDirty(byCategory.form!!))

        // On a new form, the auto-seeded category is not content, but a pick
        // that differs from it is.
        val newCategory = PassageFormStore().apply {
            open(null)
            seedCategory("c1")
            setCategory("c2")
        }
        assertTrue(isPassageFormDirty(newCategory.form!!))

        val dirtyNew = PassageFormStore().apply {
            open(null)
            seedCategory("c1")
            setTitle("Something")
        }
        assertTrue(isPassageFormDirty(dirtyNew.form!!))
    }
}
