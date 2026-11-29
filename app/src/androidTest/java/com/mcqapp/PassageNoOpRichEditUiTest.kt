package com.mcqapp

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.ui.editor.PassagesScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A title-only save must keep every rich body element (tables, formulas,
 * images) intact.
 *
 * The editor now seeds its element list from the passage itself (the old
 * dialog seeded a plain text field from [Passage.text], the flattened
 * textContent, and replaced every element with one TextElement when it looked
 * edited). This test changes only the title; the true untouched-body no-op
 * guarantee is covered by `PassageRichEditorFormTest` and the preview-capture
 * tests. It waits for the persisted title change before asserting, so a late
 * write cannot slip past the assertions. Runs on the CI emulator with the real
 * repository.
 */
@RunWith(AndroidJUnit4::class)
class PassageNoOpRichEditUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    private lateinit var passageId: String

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory("nop-edit-paper", "NoOp Paper", "nop-c1", "NoOp Cat")
        passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = "nop-c1",
                title = "Rich passage",
                elements = listOf(
                    ContentElement.TextElement("  Rich intro with edge spaces  "),
                    ContentElement.TableElement(listOf(listOf("cell"))),
                    ContentElement.MathElement("<math><mi>x</mi></math>")
                )
            )
        )
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper("nop-edit-paper")
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun savingAnUntouchedRichPassageKeepsItsElements() = runBlocking {
        // The stored flattened text really does have edge whitespace — that is
        // the precondition the old comparison mishandled.
        assertEquals("  Rich intro with edge spaces  ", repository.getPassage(passageId)!!.text)

        compose.setContent { PassagesScreen(repository, rememberNavController()) }
        waitFor("Rich passage")
        compose.onNodeWithTag("passage-edit-$passageId").performClick()
        waitFor("Passage title")

        // Change only the title, leaving every body block untouched. The
        // persisted title gives a false→true signal that the async write
        // actually landed before the assertions below.
        compose.onNode(hasSetTextAction() and hasText("Rich passage"))
            .performTextReplacement("Rich passage edited")
        compose.onNodeWithTag("passage-editor-save").performClick()
        compose.waitUntil(60_000) {
            runBlocking { repository.getPassage(passageId)!!.title } == "Rich passage edited"
        }

        val elements = repository.getPassage(passageId)!!.elements
        assertEquals("no-op save must not flatten rich content", 3, elements.size)
        assertTrue(
            "the table must survive",
            elements.any { it is ContentElement.TableElement }
        )
        assertTrue(
            "the formula must survive",
            elements.any { it is ContentElement.MathElement }
        )
    }
}
