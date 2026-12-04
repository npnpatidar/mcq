package com.mcqapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.ui.settings.AiSchemaScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * G24: the schema screen could share the whole text and copy the prompt, but
 * not copy just the JSON or the exact text Share writes. The clipboard is
 * injected so the test can assert the bytes without depending on emulator
 * clipboard focus; the real screen still uses [android.content.ClipboardManager].
 * Runs on CI only — instrumented tests do not run on this ARM64 host.
 */
@RunWith(AndroidJUnit4::class)
class AiSchemaCopyActionsUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val copies = mutableListOf<Pair<String, String>>()

    @Before
    fun setUp() {
        copies.clear()
        compose.setContent {
            Box(Modifier.width(320.dp).height(640.dp)) {
                AiSchemaScreen(
                    navController = rememberNavController(),
                    clipboardWriter = { label, text -> copies += label to text }
                )
            }
        }
        // A distinctive, non-default schema so a stale or hard-coded clip fails.
        compose.onNodeWithTag("ai-schema-block-chem").performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun copySchemaPutsOnlyTheVisibleJsonOnTheClipboard() {
        val schema = outputText("ai-schema-output-schema-text")
        val prompt = outputText("ai-schema-output-prompt-text")
        val example = outputText("ai-schema-output-example-text")
        assertTrue("chem arm not generated", schema.contains("\"const\":\"chem\""))
        assertTrue("prompt is empty", prompt.isNotBlank())
        assertTrue("example is empty", example.isNotBlank())

        compose.onNodeWithTag("ai-schema-copy-schema")
            .performScrollTo().assertIsEnabled().assertHasClickAction().performClick()
        compose.waitForIdle()

        assertEquals("one clip per tap", 1, copies.size)
        assertEquals("clip label must name the JSON", outputLabel("ai-schema-output-schema"), copies[0].first)
        val copied = copies[0].second
        assertEquals("clip must be exactly the JSON shown on screen", schema, copied)
        assertFalse("prompt text leaked into the schema copy", copied.contains(prompt))
        assertFalse("example text leaked into the schema copy", copied.contains(example))
        assertFalse("prompt heading leaked into the schema copy", copied.contains(outputLabel("ai-schema-output-prompt")))
        assertFalse("example heading leaked into the schema copy", copied.contains(outputLabel("ai-schema-output-example")))
    }

    @Test
    fun copyAllPutsTheExactShareTextOnTheClipboard() {
        val schemaLabel = outputLabel("ai-schema-output-schema")
        val promptLabel = outputLabel("ai-schema-output-prompt")
        val exampleLabel = outputLabel("ai-schema-output-example")
        val expected = "$schemaLabel\n${outputText("ai-schema-output-schema-text")}\n\n" +
            "$promptLabel\n${outputText("ai-schema-output-prompt-text")}\n\n" +
            "$exampleLabel\n${outputText("ai-schema-output-example-text")}\n"

        compose.onNodeWithTag("ai-schema-copy-all")
            .performScrollTo().assertIsEnabled().assertHasClickAction().performClick()
        compose.waitForIdle()

        assertEquals("one clip per tap", 1, copies.size)
        assertEquals("Copy all must match the share-file text byte for byte", expected, copies[0].second)
        assertTrue("Copy all must include the schema", copies[0].second.contains(outputText("ai-schema-output-schema-text")))
        assertTrue("Copy all must include the prompt", copies[0].second.contains(outputText("ai-schema-output-prompt-text")))
        assertTrue("Copy all must include the example", copies[0].second.contains(outputText("ai-schema-output-example-text")))
    }

    @Test
    fun bothCopyActionsStayReadableAt320dp() {
        val tags = listOf("ai-schema-copy-schema", "ai-schema-copy-all")
        compose.onNodeWithTag(tags.last()).performScrollTo()
        compose.waitForIdle()
        tags.forEach { compose.onNodeWithTag(it).assertIsDisplayed().assertIsEnabled().assertHasClickAction() }

        val bounds = tags.map { compose.onNodeWithTag(it).getBoundsInRoot() }
        tags.zip(bounds).forEach { (tag, box) ->
            assertTrue("$tag squeezed to ${box.w()}", box.w() >= 96.dp)
            assertTrue("$tag stacked its letters vertically", box.w() > box.h())
        }
        assertTrue(
            "Copy schema and Copy all must share a readable row",
            abs(bounds[0].top.value - bounds[1].top.value) < 1f
        )
    }

    /** The JSON itself lives on a tagged Text node, invisible in the merged tree. */
    private fun outputText(tag: String): String =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
            .firstOrNull()?.config
            ?.getOrElse(SemanticsProperties.Text) { emptyList() }
            ?.joinToString("\n") { it.text } ?: ""

    /** Read the card heading from the rendered tree so locale never skews the comparison. */
    private fun outputLabel(tag: String): String {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        return allText(node).firstOrNull().orEmpty()
    }

    private fun allText(node: SemanticsNode): List<String> =
        node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } +
            node.children.flatMap(::allText)

    private fun DpRect.w(): Dp = right - left
    private fun DpRect.h(): Dp = bottom - top
}
