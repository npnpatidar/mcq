package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The AI question schemas section header on the Settings screen. */
private const val TARGET_SECTION = "ai-schema-section"

/** The Open generator action inside the expanded Settings section. */
private const val TARGET_OPEN = "open-generator"

/** The Math content-block toggle the finger taps. */
private const val TARGET_MATH = "math-toggle"

/** The Copy schema action on the generator screen. */
private const val TARGET_COPY = "copy-schema"

/**
 * The AI schema generator, played as a scene a script loops through.
 *
 * The real generator lives behind Settings: the learner opens the "AI question
 * schemas" section, taps Open generator, then picks question type and content
 * blocks to build a JSON Schema, a prompt and an example for an AI. Toggling an
 * option updates the generated output, and the learner can copy or save it.
 *
 * This scene starts on the main Settings screen so the learner sees where the
 * AI schema help lives, opens that section, taps Open generator, then on the
 * generator screen turns the Math block on, watches the preview and size
 * update, and taps Copy schema. No clipboard or file picker is used.
 *
 * The scene uses the real AI-schema strings the generator and Settings screen
 * show, drawn with the app's theme tokens so it reads in light and dark, at
 * every text size and in both languages. The stage it sits in clears the
 * semantics and carries the written description instead, because an animation
 * cannot be read.
 */
@Composable
internal fun AiSchemaDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var onSettings by remember { mutableStateOf(true) }
    var sectionExpanded by remember { mutableStateOf(false) }
    var mathOn by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    // A small, believable size change so the "output updates" moment is visible.
    val charCount = if (mathOn) 1248 else 986
    val schemaPreview = when {
        mathOn -> stringResource(R.string.demo_ai_schema_preview_with_math)
        else -> stringResource(R.string.demo_ai_schema_preview_without_math)
    }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the generator screen is open with Math on,
            // the updated preview visible, and the Copy/Save actions in view.
            onSettings = false
            sectionExpanded = true
            mathOn = true
            copied = false
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Settings screen.
            onSettings = true
            sectionExpanded = false
            mathOn = false
            copied = false
            finger.hide()
            delay(700)
            // 1. On Settings: point to where the AI schema generator lives.
            finger.show(targets.center(TARGET_SECTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SECTION))
            finger.tap()
            // 2. Expand the section to show the help text and Open generator.
            sectionExpanded = true
            delay(900)
            // 3. Open the generator.
            finger.moveTo(targets.center(TARGET_OPEN))
            finger.tap()
            onSettings = false
            delay(900)
            // 4. Turn the Math block on; the preview and size update.
            finger.moveTo(targets.center(TARGET_MATH))
            finger.tap()
            mathOn = true
            delay(1000)
            // 5. Move to Copy schema so the copy action is in focus, then tap it.
            finger.moveTo(targets.center(TARGET_COPY))
            finger.tap()
            copied = true
            delay(1200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (onSettings) {
            SettingsHomeFrame(
                sectionExpanded = sectionExpanded,
                targets = targets
            )
        } else {
            SchemaGeneratorFrame(
                mathOn = mathOn,
                charCount = charCount,
                schemaPreview = schemaPreview,
                copied = copied,
                targets = targets
            )
        }

        finger.Draw()
    }
}

/**
 * A compact stand-in for the real Settings screen, showing where the AI schema
 * generator lives. The AI question schemas section is the one the script opens.
 */
@Composable
private fun SettingsHomeFrame(
    sectionExpanded: Boolean,
    targets: DemoTargets
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top app bar: back + "Settings", like the real Settings screen.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .size(22.dp)
                )
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // A collapsed section above, for genuine Settings context.
            SettingsSectionHeader(
                titleRes = R.string.settings_section_appearance,
                expanded = false
            )

            // The AI question schemas section: where the generator lives.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_SECTION)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (sectionExpanded) {
                                Icons.Default.KeyboardArrowDown
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_schema_settings_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (sectionExpanded) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.ai_schema_settings_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_OPEN)
                        ) {
                            Text(stringResource(R.string.ai_schema_open))
                        }
                    }
                }
            }

            // A collapsed section below, for genuine Settings context.
            if (!sectionExpanded) {
                SettingsSectionHeader(
                    titleRes = R.string.settings_section_backup_data,
                    expanded = false
                )
            }
        }
    }
}

/** A collapsed Settings section header, used for context around the real one. */
@Composable
private fun SettingsSectionHeader(@StringRes titleRes: Int, expanded: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.KeyboardArrowDown
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * A compact stand-in for the real AI schema generator screen: question type,
 * content blocks, size, schema preview, and copy/save actions.
 */
@Composable
private fun SchemaGeneratorFrame(
    mathOn: Boolean,
    charCount: Int,
    schemaPreview: String,
    copied: Boolean,
    targets: DemoTargets
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top app bar: back + "AI question schemas", like the real screen.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .size(22.dp)
                )
                Text(
                    text = stringResource(R.string.ai_schema_settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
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

            if (copied) {
                Text(
                    text = stringResource(R.string.ai_schema_schema_copied),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
