package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ai.AiSchemaGenerator
import com.mcqapp.domain.ai.QuestionKind
import com.mcqapp.domain.ai.SchemaOptions
import kotlinx.coroutines.delay

/** The AI question schemas section header on the Settings screen. */
private const val TARGET_SECTION = "ai-schema-section"

/** The Open generator action inside the expanded Settings section. */
private const val TARGET_OPEN = "open-generator"

/** The Math content-block toggle the finger taps. */
private const val TARGET_MATH = "math-toggle"

/** The output size line, which updates when an option changes. */
private const val TARGET_SIZE = "size-line"

/** The Copy schema action on the generator screen. */
private const val TARGET_COPY = "copy-schema"

/** How much of the generated schema the scene shows as its output card. */
private const val SCHEMA_PREVIEW_CHARS = 156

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
 * generator screen turns the Math block on, watches the output size update, and
 * taps Copy schema. No clipboard or file picker is used.
 *
 * The scene's schema card and its size line are read from the app's own
 * [AiSchemaGenerator], so the output on the stage is the output the app makes:
 * no invented JSON shape and no invented character count. The action rows, the
 * chip rows and the section cards use the real screen's own copy and layout.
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
    val settingsScroll = remember { DemoScroll() }
    val generatorScroll = remember { DemoScroll() }
    // The blocks chip row scrolls sideways on the real screen; the script
    // scrolls it to bring Math into view before tapping, as a learner must.
    val blocksRowScroll = rememberScrollState()
    val density = LocalDensity.current

    // The screen's own defaults: mixed questions, the two root containers on,
    // everything else off. The size line and the schema card are therefore the
    // real generator's, for the same options the real screen starts with.
    val generated = remember(mathOn) {
        AiSchemaGenerator.generate(
            SchemaOptions(
                kind = QuestionKind.MIXED,
                math = mathOn,
                includePapers = true,
                includeCategories = true,
                includePassages = false
            )
        )
    }
    val charCount = generated.characterCount
    // The first property keys of the real compact schema (the card shows a
    // bounded preview with no appended ellipsis of its own invention).
    val schemaPreview = generated.schema.take(SCHEMA_PREVIEW_CHARS)

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the generator screen is open with Math on,
            // the updated output visible, and the Copy/Save actions in view.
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
            settingsScroll.state.animateScrollTo(0)
            generatorScroll.state.animateScrollTo(0)
            blocksRowScroll.scrollTo(0)
            finger.hide()
            delay(700)
            // 1. On Settings: point to where the AI schema generator lives.
            settingsScroll.scrollToTarget(targets, TARGET_SECTION)
            finger.show(targets.center(TARGET_SECTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SECTION))
            finger.tap()
            // 2. Expand the section to show the help text and Open generator.
            sectionExpanded = true
            delay(900)
            // 3. Open the generator.
            settingsScroll.scrollToTarget(targets, TARGET_OPEN)
            finger.moveTo(targets.center(TARGET_OPEN))
            finger.tap()
            onSettings = false
            delay(900)
            // 4. Scroll the blocks row sideways to bring Math into view (as a
            // learner must on a narrow screen), then turn it on; the output
            // size updates.
            blocksRowScroll.animateScrollTo(with(density) { 140.dp.roundToPx() })
            finger.moveTo(targets.center(TARGET_MATH))
            finger.tap()
            mathOn = true
            delay(1000)
            // 5. Point at the size line, so the updated output is noticed.
            generatorScroll.scrollToTarget(targets, TARGET_SIZE)
            finger.moveTo(targets.center(TARGET_SIZE))
            delay(700)
            // 6. Move to Copy schema so the copy action is in focus, then tap it.
            generatorScroll.scrollToTarget(targets, TARGET_COPY)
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
                targets = targets,
                scroll = settingsScroll
            )
        } else {
            SchemaGeneratorFrame(
                mathOn = mathOn,
                charCount = charCount,
                schemaPreview = schemaPreview,
                targets = targets,
                scroll = generatorScroll,
                blocksRowScroll = blocksRowScroll
            )
        }

        if (copied) {
            // A copy is reported as a snackbar on the real screen.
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
                    text = stringResource(R.string.ai_schema_schema_copied),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        finger.Draw()
    }
}

/**
 * A compact stand-in for the real Settings screen, showing where the AI schema
 * generator lives. The AI question schemas section is the one the script opens;
 * the sections around it keep the real order (Appearance, Tests, Study,
 * Backup & data, AI question schemas, What's new). The list scrolls in its
 * own viewport, as the real Settings column does.
 */
@Composable
private fun SettingsHomeFrame(
    sectionExpanded: Boolean,
    targets: DemoTargets,
    scroll: DemoScroll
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
                    contentDescription = stringResource(R.string.back),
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
                .weight(1f)
                .viewport(scroll)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The real Settings order: Appearance, Tests, Study, Backup & data,
            // then the AI question schemas section, then What's new.
            SettingsSectionHeader(
                titleRes = R.string.settings_section_appearance,
                expanded = false
            )
            SettingsSectionHeader(
                titleRes = R.string.demo_ai_schema_settings_tests,
                expanded = false
            )
            SettingsSectionHeader(
                titleRes = R.string.demo_ai_schema_settings_study,
                expanded = false
            )
            SettingsSectionHeader(
                titleRes = R.string.settings_section_backup_data,
                expanded = false
            )

            // The AI question schemas section: where the generator lives.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

            SettingsSectionHeader(
                titleRes = R.string.whats_new_settings_label,
                expanded = false
            )
        }
    }
}

/** A collapsed Settings section header, used for context around the real one. */
@Composable
private fun SettingsSectionHeader(@StringRes titleRes: Int, expanded: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A compact stand-in for the real AI schema generator screen: question type,
 * content blocks, containers, size, schema output, and the copy/save/share
 * actions. The body scrolls in its own viewport, as the real screen's column
 * does; the Prompt and Example output cards the real screen shows under the
 * schema are trimmed here (the card copy says so).
 */
@Composable
private fun SchemaGeneratorFrame(
    mathOn: Boolean,
    charCount: Int,
    schemaPreview: String,
    targets: DemoTargets,
    scroll: DemoScroll,
    blocksRowScroll: ScrollState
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
                    contentDescription = stringResource(R.string.back),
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
                .weight(1f)
                .viewport(scroll)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Question type, like the real screen's control card.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_question_type),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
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

            // Content blocks (toggles), one horizontally-scrollable row of five
            // chips like the real control card. Math is the one the script taps.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_blocks),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(blocksRowScroll)
                    ) {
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

            // Containers, between blocks and size as on the real screen, with
            // its real defaults: papers and categories in, passages out.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_containers),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    ContainerToggleRow(labelRes = R.string.ai_schema_include_papers, checked = true)
                    ContainerToggleRow(labelRes = R.string.ai_schema_include_categories, checked = true)
                    ContainerToggleRow(labelRes = R.string.ai_schema_include_passages, checked = false)
                    Text(
                        text = stringResource(R.string.ai_schema_questions_always),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Size line, from the real generator, in the real screen's style.
            Text(
                text = stringResource(R.string.ai_schema_size, charCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_SIZE)
            )

            // Generated schema: the first property keys of the app's own
            // compact schema, so the card cannot teach a shape the generator
            // never emits.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_schema_output_schema),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(6.dp))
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
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Actions, in the real screen's pairs plus its full-width Share.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            text = stringResource(R.string.ai_schema_copy_all),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_schema_copy_prompt),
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
                OutlinedButton(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.ai_schema_share),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** One containers-card toggle row, drawn as the real screen draws it. */
@Composable
private fun ContainerToggleRow(@StringRes labelRes: Int, checked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}
