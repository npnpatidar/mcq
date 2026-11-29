package com.mcqapp

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.ui.editor.PassagesScreen
import com.mcqapp.util.cellImageTag
import com.mcqapp.util.chemCellHtml
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The passage editor edits the real block list, not a flattened text field.
 *
 * These tests seed rich passages, open the editor through the list, change one
 * text block and save. They fail on the old dialog, which rendered a single
 * plain text field seeded from [Passage.text] and replaced every table, formula
 * and picture with one TextElement on save. Runs on the CI emulator (x86_64);
 * the local ARM64 host cannot run instrumentation.
 */
@RunWith(AndroidJUnit4::class)
class PassageRichEditUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    // A real 1×1 PNG: the picture row must take the decode path, not fall back
    // to the invalid-image text a fake payload produces.
    private val png =
        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    private val formulaCell = "<math><mi>y</mi></math>"
    private val structureCell = chemCellHtml(
        ContentElement.ChemElement(
            smiles = "CCO",
            formula = "C2H5OH",
            caption = "ethanol",
            spoken = "ethanol"
        ),
        includePng = false
    )

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory("rich-edit-paper", "Rich Paper", "rich-c1", "Rich Cat")
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper("rich-edit-paper")
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForGone(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun waitForStored(passageId: String, condition: (Passage) -> Boolean) {
        compose.waitUntil(60_000) {
            runBlocking { repository.getPassage(passageId)?.let(condition) == true }
        }
    }

    private fun openEditor(passageId: String, title: String) {
        compose.setContent { PassagesScreen(repository, rememberNavController()) }
        waitFor(title)
        compose.onNodeWithTag("passage-edit-$passageId").performClick()
        waitFor("Passage title")
    }

    @Test
    fun editingOneTextBlockKeepsEveryBlockCellAndPicture() = runBlocking<Unit> {
        val chemistry = ContentElement.ChemElement(
            smiles = "c1ccccc1",
            formula = "C6H6",
            caption = "benzene",
            spoken = "benzene"
        )
        val formula = ContentElement.MathElement("<math><mi>x</mi></math>")
        val table = ContentElement.TableElement(
            listOf(listOf("plain", formulaCell, cellImageTag(png), structureCell))
        )
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "Rich passage",
                elements = listOf(
                    ContentElement.TextElement("Intro text"),
                    table,
                    formula,
                    chemistry
                ),
                image = png
            )
        )

        openEditor(passageId, "Rich passage")
        waitFor("Intro text")
        compose.onNodeWithTag("passage-picture-remove").assertExists()
        compose.waitUntil(60_000) {
            compose.onAllNodes(
                hasContentDescription("Passage image") and
                    hasAnyAncestor(hasTestTag("passage-preview"))
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("Intro text"))
            .performScrollTo()
            .performTextReplacement("Edited intro")
        compose.onNodeWithTag("passage-editor-save").performClick()

        waitForStored(passageId) { stored ->
            (stored.elements.firstOrNull() as? ContentElement.TextElement)?.text == "Edited intro"
        }

        val stored = repository.getPassage(passageId)!!
        assertEquals("editing text must not drop or add blocks", 4, stored.elements.size)
        assertEquals(
            ContentElement.TextElement("Edited intro"),
            stored.elements[0]
        )
        val storedTable = stored.elements[1] as ContentElement.TableElement
        assertEquals("plain", storedTable.rows[0][0])
        assertEquals(formulaCell, storedTable.rows[0][1])
        assertEquals(cellImageTag(png), storedTable.rows[0][2])
        assertTrue(
            "the structure cell must survive: ${storedTable.rows[0][3]}",
            storedTable.rows[0][3].contains("CCO")
        )
        assertEquals(formula, stored.elements[2])
        assertEquals(
            "c1ccccc1",
            (stored.elements[3] as ContentElement.ChemElement).smiles
        )
        assertEquals("the passage picture must survive", png, stored.image)
    }

    @Test
    fun addingATableBlockStoresATable() = runBlocking<Unit> {
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "Text only",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )

        openEditor(passageId, "Text only")
        waitFor("Body")
        compose.onNodeWithText("Add block").performScrollTo().performClick()
        compose.onNodeWithText("Table").performClick()
        compose.onNodeWithTag("passage-editor-save").performClick()

        waitForStored(passageId) { stored ->
            stored.elements.any { it is ContentElement.TableElement }
        }

        val stored = repository.getPassage(passageId)!!
        assertTrue(
            "the added table must be stored",
            stored.elements.any { it is ContentElement.TableElement }
        )
        assertTrue(
            "the original text block must remain",
            stored.elements.any { it is ContentElement.TextElement && it.text == "Body" }
        )
    }

    @Test
    fun thePassagePictureRowOffersPickWhenEmptyAndRemoveOnlyWhenSet() = runBlocking<Unit> {
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "No picture",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )

        openEditor(passageId, "No picture")
        waitFor("Passage image")
        compose.onNodeWithTag("passage-picture-pick").assertExists()
        compose.onNodeWithTag("passage-picture-remove").assertDoesNotExist()
    }

    @Test
    fun unsavedChangesPromptCanCancelDiscardOrSave() = runBlocking<Unit> {
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "Discard me",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )

        openEditor(passageId, "Discard me")
        compose.onNodeWithTag("passage-title-field").performTextReplacement("Changed title")

        // Cancel in the prompt keeps the editor and the draft.
        compose.onNodeWithTag("passage-editor-cancel").performClick()
        waitFor("Unsaved changes")
        compose.onNodeWithTag("passage-discard-cancel").performClick()
        waitForGone("Unsaved changes")
        compose.onNodeWithTag("passage-title-field").assert(hasText("Changed title"))

        // Discard closes the editor and writes nothing.
        compose.onNodeWithTag("passage-editor-cancel").performClick()
        waitFor("Unsaved changes")
        compose.onNodeWithTag("passage-discard-discard").performClick()
        waitForGone("Passage title")
        assertEquals("Discard me", repository.getPassage(passageId)!!.title)

        // Reopen, change, then Save from the prompt.
        compose.onNodeWithTag("passage-edit-$passageId").performClick()
        waitFor("Passage title")
        compose.onNodeWithTag("passage-title-field").performTextReplacement("Saved title")
        compose.onNodeWithTag("passage-editor-cancel").performClick()
        waitFor("Unsaved changes")
        compose.onNodeWithTag("passage-discard-save").performClick()
        waitForStored(passageId) { it.title == "Saved title" }
    }

    @Test
    fun aBlankTitlePromptExplainsWhySaveIsDisabled() = runBlocking<Unit> {
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "Needs a title",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )

        openEditor(passageId, "Needs a title")
        compose.onNodeWithTag("passage-title-field").performTextClearance()
        compose.onNodeWithTag("passage-editor-cancel").performClick()
        waitFor("Unsaved changes")

        val invalid = ApplicationProvider.getApplicationContext<McqApplication>()
            .getString(R.string.unsaved_changes_invalid)
        compose.onNodeWithTag("passage-discard-save").assertIsNotEnabled()
        compose.onNodeWithText(invalid).assertExists()
        compose.onNodeWithTag("passage-discard-cancel").performClick()
        waitForGone("Unsaved changes")
    }

    @Test
    fun aTableCellPopupOpensAndClosesInsideThePassageEditor() = runBlocking<Unit> {
        val passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "rich-c1",
                title = "Table passage",
                elements = listOf(
                    ContentElement.TableElement(listOf(listOf("Tap me")))
                )
            )
        )

        openEditor(passageId, "Table passage")
        // The chip's contentDescription names its row/column and preview.
        compose.onNode(hasContentDescription("Row 1, column 1", substring = true))
            .performScrollTo()
            .performClick()
        compose.onNode(hasText("Done") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(60_000) {
            compose.onAllNodes(hasText("Done") and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isEmpty()
        }
    }
}
