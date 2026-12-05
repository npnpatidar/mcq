package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Math content-block toggle the finger taps. */
private const val TARGET_MATH = "math-toggle"

/** The Copy schema action, shown with Save as the end of the flow. */
private const val TARGET_COPY = "copy-schema"

/**
 * The AI schema generator, played as a scene a script loops through.
 *
 * The real generator lets a learner pick question type and content blocks,
 * then builds a JSON Schema, a prompt and an example for an AI. Toggling an
 * option updates the generated output, and the learner can copy or save it.
 * This scene shows that: a schema screen with toggles and a preview, the
 * finger turns the Math block on, the preview updates, and the Copy/Save
 * actions are visible. No clipboard or file picker is used.
 *
 * The scene uses the real AI-schema strings the generator shows, drawn with
 * the app's theme tokens so it reads in light and dark, at every text size
 * and in both languages. The stage it sits in clears the semantics and
 * carries the written description instead, because an animation cannot be
 * read.
 */
@Composable
internal fun AiSchemaDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var mathOn by remember { mutableStateOf(false) }

    // A small, believable size change so the "output updates" moment is visible.
    val charCount = if (mathOn) 1248 else 986
    val schemaPreview = when {
        mathOn -> stringResource(R.string.demo_ai_schema_preview_with_math)
        else -> stringResource(R.string.demo_ai_schema_preview_without_math)
    }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Math toggled on, updated preview, and the
            // Copy/Save actions visible.
            mathOn = true
            finger.hide()
        },
        script = {
            mathOn = false
            finger.hide()
            delay(700)
            // 1. Move to the Math block toggle.
            finger.show(targets.center(TARGET_MATH) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MATH))
            finger.tap()
            // 2. Toggle Math on; the preview/size update.
            mathOn = true
            delay(1000)
            // 3. Move to Copy schema so Copy/Save actions are in focus.
            finger.moveTo(targets.center(TARGET_COPY))
            delay(900)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Question type.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_question_type),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_kind_flashcards)) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_kind_mcq)) }
                        )
                        FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_kind_mixed)) }
                        )
                    }
                }
            }

            // Content blocks (toggles). Math is the one the script taps.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_blocks),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = true,
                            enabled = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_block_text_always)) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_block_table)) }
                        )
                        FilterChip(
                            selected = mathOn,
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_MATH),
                            label = { Text(stringResource(R.string.ai_schema_block_math)) }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_block_image)) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {},
                            label = { Text(stringResource(R.string.ai_schema_block_chem)) }
                        )
                    }
                }
            }

            // Size line updates when a toggle changes, like the real screen.
            Text(
                text = stringResource(R.string.ai_schema_size, charCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Generated schema preview.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_output_schema),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = schemaPreview,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            modifier = Modifier.padding(8.dp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Copy/Save actions, as in the real generator.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {},
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_COPY)
                ) {
                    Text(
                        text = stringResource(R.string.ai_schema_copy_schema),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {},
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.ai_schema_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        finger.Draw()
    }
}
