package com.mcqapp.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mcqapp.R

/** The bounded area the report and the actions are laid out inside. */
internal const val COMPLETION_DIALOG_VIEWPORT_TAG = "completion-dialog-viewport"

/** Tag for the dialog heading, so a UI test can pin the dialog's identity. */
internal const val COMPLETION_DIALOG_TITLE_TAG = "completion-dialog-title"

/** Tag for the single dismiss/confirm button, shared by import and restore. */
internal const val COMPLETION_OK_TAG = "import-completion-ok"

/**
 * Tag for the tappable area outside the card. With `usePlatformDefaultWidth =
 * false` the dialog window is MATCH_PARENT, so there is no platform-detected
 * dim area left; this scrim is what restores outside-tap dismissal.
 */
internal const val COMPLETION_DIALOG_SCRIM_TAG = "completion-dialog-scrim"

/**
 * A bounded host for a finished import/restore report.
 *
 * Material3's [androidx.compose.material3.AlertDialog] puts its `dismissButton`
 * in a bottom row that is neither scrollable nor height-constrained. A
 * [CompletionActions] column of three or four buttons there grew taller than a
 * small phone screen: the report and OK were visible but the follow-up actions
 * were clipped below the window. This host gives the whole dialog the screen as
 * its maximum, keeps the report in a weight-bounded (and already scrollable)
 * slot, and pins the actions and a single OK button below it, so nothing can be
 * drawn over the background.
 *
 * [modifier] is applied last to the viewport box; callers normally leave it
 * alone, and a UI test can pass a fixed size to reproduce a small screen.
 *
 * The caller still owns dismissing its own dialog in [onDismissRequest] and
 * [onOk]: the import report deliberately ignores outside/back taps while the
 * restore report closes on them, and that difference must survive the shared
 * layout. A tappable scrim behind the card restores outside-tap dismissal,
 * which the platform cannot detect once the window fills the screen; back
 * press still goes through [Dialog]'s own `dismissOnBackPress`.
 */
@Composable
internal fun CompletionReportDialog(
    @androidx.annotation.StringRes titleRes: Int,
    onDismissRequest: () -> Unit,
    onOk: () -> Unit,
    paperId: String?,
    onStudy: (String) -> Unit,
    onTest: (String) -> Unit,
    onOpenPaper: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    report: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            // The window fills the screen, so there is no platform "outside"
            // to detect. The scrim below owns outside taps; back is unchanged.
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // The dialog decor does not consume the bars, so pad here: no
                // action can end up underneath a status/navigation bar.
                .safeDrawingPadding()
                .padding(16.dp)
                .then(modifier)
                .testTag(COMPLETION_DIALOG_VIEWPORT_TAG),
            contentAlignment = Alignment.Center
        ) {
            // First child = behind the card. Taps on the report, actions or OK
            // land on the card above and never reach this scrim.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onDismissRequest)
                    .testTag(COMPLETION_DIALOG_SCRIM_TAG)
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
                // Same maximum card width as Material3's AlertDialog on a tablet.
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.testTag(COMPLETION_DIALOG_TITLE_TAG)
                    )
                    Spacer(Modifier.height(12.dp))
                    // Bounded by the viewport: the report scrolls inside this
                    // slot, while the actions below always stay on screen.
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) { report() }
                    Spacer(Modifier.height(12.dp))
                    CompletionActions(
                        paperId = paperId,
                        onStudy = onStudy,
                        onTest = onTest,
                        onOpenPaper = onOpenPaper,
                        onOpenLibrary = onOpenLibrary
                    )
                    TextButton(
                        onClick = onOk,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag(COMPLETION_OK_TAG)
                    ) { Text(stringResource(R.string.ok)) }
                }
            }
        }
    }
}
