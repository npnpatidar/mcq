package com.mcqapp

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The shared bulk-bookmark row at the narrowest supported width, hosted the
 * way both screens host it: a 320 dp screen with the 16 dp side padding
 * SearchScreen and BrowseScreen give their controls, so the row is 288 dp
 * wide.
 *
 * A Row measures its children in order, so before the fix the unweighted
 * action button took its full label width and left the busy progress line
 * whatever width it had not used: Hindi's "सभी (1234) बुकमार्क करें" beside
 * "1234 प्रश्न बुकमार्क हो रहे हैं…" wrapped that sentence into a sliver
 * several lines tall, which reads as the message having been clipped away.
 * The action now carries a `weight(1f, fill = false)` and may ellipsise while
 * the progress line is capped to one ellipsised line, so both fit. The strings
 * are unchanged; this pins the layout, not a screen's arrangement, and it runs
 * in the test device's locale (English on CI) because the defect is the row's
 * own measurement, not a translation.
 */
class MatchInBulkRowWidthTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun host(busy: Boolean) {
        compose.setContent {
            MaterialTheme {
                Box(
                    Modifier
                        .requiredSize(320.dp, 480.dp)
                        .testTag("bulk-row-root")
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        MatchInBulkBookmarkActions(
                            total = 1234,
                            allBookmarked = false,
                            busy = busy,
                            onBookmarkAll = {},
                            onClearAll = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("match-in-bulk-row")
                        )
                        // The busy row's own sentence, laid out under the row
                        // where nothing competes for its width: its height is
                        // the one line the row's copy has to keep.
                        Text(
                            stringResource(R.string.search_bookmark_all_progress, 1234),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("progress-reference")
                        )
                    }
                }
            }
        }
    }

    /**
     * The regression. The progress line used to be measured with whatever
     * width the wide button left it, so it wrapped into a multi-line sliver —
     * invisible, effectively clipped — on the narrowest screen. It is exactly
     * one line now, as tall as the same sentence laid out on its own.
     */
    @Test
    fun theBusyProgressLineStaysOneLine() {
        host(busy = true)

        val progress = compose.onNodeWithTag("match-in-bulk-progress").getBoundsInRoot()
        val reference = compose.onNodeWithTag("progress-reference").getBoundsInRoot()
        val progressHeight = (progress.bottom - progress.top).value
        val referenceHeight = (reference.bottom - reference.top).value
        assertEquals(
            "the progress line wraps to more than one line: $progressHeight dp vs one line $referenceHeight dp",
            referenceHeight,
            progressHeight,
            1f
        )
        // And it is still the whole sentence where it fits, not ellipsised to
        // nothing: the ellipsis only bites when the row cannot hold it.
        assertTrue(
            "the progress line is squeezed to nothing (${(progress.right - progress.left).value} dp)",
            (progress.right - progress.left).value > 0f
        )
    }

    /** Both children stay inside the 320 dp screen while the write runs. */
    @Test
    fun theBusyRowKeepsTheActionAndProgressInsideTheSmallScreen() {
        host(busy = true)

        val root = compose.onNodeWithTag("bulk-row-root").getBoundsInRoot()
        val action = compose.onNodeWithTag("match-in-bookmark-all").getBoundsInRoot()
        val progress = compose.onNodeWithTag("match-in-bulk-progress").getBoundsInRoot()
        assertTrue(
            "the action overflows the screen: ${action.right} > ${root.right}",
            action.right <= root.right
        )
        assertTrue(
            "the progress line overflows the screen: ${progress.right} > ${root.right}",
            progress.right <= root.right
        )
        assertTrue(
            "the action is squeezed to nothing (${(action.right - action.left).value} dp)",
            (action.right - action.left).value > 0f
        )
        compose.onNodeWithTag("match-in-bookmark-all").assertIsDisplayed()
        compose.onNodeWithTag("match-in-bulk-progress").assertIsDisplayed()
    }

    /**
     * At rest the row holds only the action, still inside the screen, and the
     * progress line is not composed at all.
     */
    @Test
    fun theRestingRowKeepsTheActionInsideTheSmallScreen() {
        host(busy = false)

        val root = compose.onNodeWithTag("bulk-row-root").getBoundsInRoot()
        val action = compose.onNodeWithTag("match-in-bookmark-all").getBoundsInRoot()
        assertTrue(
            "the action overflows the screen: ${action.right} > ${root.right}",
            action.right <= root.right
        )
        compose.onNodeWithTag("match-in-bookmark-all").assertIsDisplayed()
        compose.onNodeWithTag("match-in-bulk-progress").assertDoesNotExist()
        // The reference is only a measuring stick for the busy row.
        compose.onNodeWithTag("progress-reference").assertIsDisplayed()
    }
}