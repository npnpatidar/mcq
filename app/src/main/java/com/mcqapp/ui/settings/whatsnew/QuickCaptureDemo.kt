package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Save action in the "Save to bank" dialog. */
private const val TARGET_SAVE = "save-card"

/**
 * The quick-capture (share-to-app) feature, played as a scene a script loops through.
 *
 * Sharing plain text from another app opens the in-app "Save to bank" dialog with the
 * shared text already in the front field. The learner can adjust it and tap Save to
 * store it as a card in their bank. This scene shows that in-app dialog with the
 * shared text preview and the Save action, then taps Save and shows the saved
 * confirmation. The real system share sheet is never shown.
 *
 * The scene uses the same strings the real dialog uses
 * ([R.string.of_quick_capture_title], [R.string.of_quick_capture_front],
 * [R.string.of_quick_capture_save], [R.string.of_quick_capture_saved]) drawn with the
 * app's theme tokens so it reads in light and dark, at every text size and in both
 * languages. The stage it sits in clears the semantics and carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun QuickCaptureDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(true) }
    var saved by remember { mutableStateOf(false) }
    val sharedText = stringResource(R.string.demo_quick_capture_shared_text)

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the card was saved and the confirmation is visible.
            dialogOpen = false
            saved = true
            finger.hide()
        },
        script = {
            dialogOpen = true
            saved = false
            finger.hide()
            delay(700)
            // 1. The "Save to bank" dialog is open with the shared text previewed.
            finger.show(targets.center(TARGET_SAVE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            // 2. Save the card; the dialog closes and a confirmation appears.
            dialogOpen = false
            saved = true
            delay(1800)
            // Final frame holds the saved confirmation.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {

        if (dialogOpen) {
            // Scrim behind the dialog, so it reads as a dialog like the real one.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.of_quick_capture_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = sharedText,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.of_quick_capture_front)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.of_quick_capture_back)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_SAVE)
                        ) {
                            Text(stringResource(R.string.of_quick_capture_save))
                        }
                    }
                }
            }
        }

        if (saved) {
            // Saved confirmation, like the real snackbar shown after capture.
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = stringResource(R.string.of_quick_capture_saved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        finger.Draw()
    }
}
