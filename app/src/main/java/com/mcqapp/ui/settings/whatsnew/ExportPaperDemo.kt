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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.mcqapp.data.export.ExportFormat
import kotlinx.coroutines.delay

/** The Export action on the paper. */
private const val TARGET_EXPORT = "export"

/** The format row the finger picks in the chooser. */
private const val TARGET_FORMAT = "format-pdf"

/** The Save action in the chooser. */
private const val TARGET_SAVE = "save"

/**
 * The export-paper feature, played as a scene a script loops through.
 *
 * From the library, a learner taps Export on a paper, picks a format in the
 * in-app chooser, then saves the file. The chooser shows each format's note
 * (including the content-only caveat where it applies) so the learner knows
 * what the export includes. A whole paper can be exported, or a selection of
 * its categories. This scene shows the whole-paper flow: tap Export on a
 * paper, the format picker opens, a format is chosen, and Save is tapped. The
 * real system picker is never shown.
 *
 * The scene uses the same strings and format metadata the real export dialog
 * uses, drawn with the app's theme tokens so it reads in light and dark, at
 * every text size and in both languages. The stage it sits in clears the
 * semantics and carries the written description instead, because an animation
 * cannot be read.
 */
@Composable
internal fun ExportPaperDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.JSON_INLINE) }

    // A small, representative set: one format with a content-only caveat and
    // two without, so the chooser reads like the real one without crowding the
    // phone screen.
    val formats = remember {
        listOf(ExportFormat.JSON_INLINE, ExportFormat.PDF, ExportFormat.HTML_QUIZ)
    }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the chooser open with a chosen format and
            // the Save/Share actions visible.
            dialogOpen = true
            selectedFormat = ExportFormat.PDF
            finger.hide()
        },
        script = {
            dialogOpen = false
            selectedFormat = ExportFormat.JSON_INLINE
            finger.hide()
            delay(700)
            // 1. Tap Export on the paper.
            finger.show(targets.center(TARGET_EXPORT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_EXPORT))
            finger.tap()
            // 2. The format picker opens.
            dialogOpen = true
            delay(1000)
            // 3. Choose a format.
            finger.moveTo(targets.center(TARGET_FORMAT))
            finger.tap()
            selectedFormat = ExportFormat.PDF
            delay(900)
            // 4. Tap Save. No system picker is shown in this demo.
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            delay(700)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // A paper row, like the library list.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.demo_export_paper_paper_name),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.demo_export_paper_paper_meta),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_EXPORT)
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.export),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.demo_export_paper_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (dialogOpen) {
            // Scrim behind the chooser, so it reads as a dialog like the real one.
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
                        text = stringResource(R.string.r2_lib_export_format_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))

                    formats.forEach { format ->
                        val baseDescription = stringResource(format.descriptionRes)
                        val caveat = if (format.contentOnlyNoteRes != 0) {
                            stringResource(format.contentOnlyNoteRes)
                        } else {
                            ""
                        }
                        val descriptionWithNote = format.descriptionWithCaveat { id ->
                            if (id == format.contentOnlyNoteRes) caveat else baseDescription
                        }
                        val rowModifier = if (format == ExportFormat.PDF) {
                            Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_FORMAT)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                        Row(
                            modifier = rowModifier.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = selectedFormat == format,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(format.titleRes),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = descriptionWithNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    // Save/Share actions, as in the real export dialog. No system
                    // picker is shown in this demo.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_SAVE)
                        ) {
                            Text(stringResource(R.string.share_save))
                        }
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.share_share))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}
