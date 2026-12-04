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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Import action button at the bottom of the preview. */
private const val TARGET_IMPORT = "import"

/**
 * The import flow, played as a scene a script loops through.
 *
 * From the import screen, a learner picks a file, sees a preview of the
 * questions with badges and counts, taps Import, and then reads the completion
 * report. A large-bank notice tells them when the preview covers only the first
 * rows while the full file will be imported. Backup ZIP files are not imported
 * from this screen. No real file picker runs in this demo.
 *
 * The scene uses the same strings the real import screen uses for its labels,
 * notice, badges, and report lines, drawn with the app's theme tokens so it
 * reads in light and dark, at every text size and in both languages. The stage
 * it sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read.
 */
@Composable
internal fun ImportPreviewDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var reportOpen by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the import finished and the report is shown.
            importing = false
            reportOpen = true
            finger.hide()
        },
        script = {
            reportOpen = false
            importing = false
            finger.hide()
            delay(700)
            // 1. A file has been picked and the preview is ready.
            finger.show(targets.center(TARGET_IMPORT) + Offset(0f, 140f))
            delay(500)
            // 2. Tap Import.
            finger.moveTo(targets.center(TARGET_IMPORT))
            finger.tap()
            importing = true
            delay(700)
            // 3. The import completes and the report opens.
            importing = false
            reportOpen = true
            delay(2200)
            // Final frame holds the report.
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                text = stringResource(R.string.import_questions),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.paper_details),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            FakeField(
                label = stringResource(R.string.paper_title),
                value = stringResource(R.string.demo_import_preview_paper_name)
            )
            Spacer(Modifier.height(4.dp))
            FakeField(
                label = stringResource(R.string.category_name_for_all_questions),
                value = stringResource(R.string.demo_import_preview_category_name)
            )
            Spacer(Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = stringResource(R.string.import_large_bank_notice, 20, 240),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = pluralStringResource(R.plurals.import_preview_new_count, 1, 1),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(4.dp))
            PreviewRow(
                label = stringResource(R.string.demo_import_preview_question_new),
                value = stringResource(R.string.demo_import_preview_option_new),
                badges = emptyList(),
                dimmed = false
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.import_preview_duplicate_count, 1),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.matched_by_question_text_options),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            PreviewRow(
                label = stringResource(R.string.demo_import_preview_question_duplicate),
                value = null,
                badges = listOf(
                    R.string.r2_import_badge_flashcard,
                    R.string.r2_import_badge_duplicate
                ),
                dimmed = true
            )

            Spacer(Modifier.weight(1f))
            Button(
                onClick = {},
                enabled = !importing,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_IMPORT)
            ) {
                Text(
                    text = if (importing) {
                        stringResource(R.string.demo_import_preview_button_importing)
                    } else {
                        stringResource(R.string.demo_import_preview_button_label)
                    }
                )
            }
        }

        if (reportOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.import_complete),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = pluralStringResource(R.plurals.followup_import_new_questions, 1, 1),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = pluralStringResource(R.plurals.followup_import_duplicate_questions, 1, 1),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.ok))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

@Composable
private fun FakeField(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreviewRow(
    label: String,
    value: String?,
    badges: List<Int>,
    dimmed: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (dimmed) 0.65f else 1f),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (badges.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        badges.forEach { badge ->
                            Text(
                                text = stringResource(badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (value != null) {
                Spacer(Modifier.height(4.dp))
                Row {
                    Text(
                        text = "○",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(16.dp)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
