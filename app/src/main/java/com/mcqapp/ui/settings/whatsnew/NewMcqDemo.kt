package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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

private enum class NewMcqPhase { BROWSE, EDITOR }

/** The Add-question action on the Browse top bar. */
private const val TARGET_ADD = "add-question"
/** The question text field in the editor. */
private const val TARGET_QUESTION = "question-field"
/** The first option row's text field. */
private const val TARGET_OPTION_A = "option-a"
/** The second option row's text field. */
private const val TARGET_OPTION_B = "option-b"
/** The third option row's text field. */
private const val TARGET_OPTION_C = "option-c"
/** The correct-answer tick for option B. */
private const val TARGET_CORRECT_B = "correct-b"
/** The Save action in the editor. */
private const val TARGET_SAVE = "save-question"

/**
 * The "new question + Save (MCQ)" flow, played as a scene.
 *
 * It starts on the main Browse screen for a paper (top bar with the paper
 * title and the Add-question action, search, and the question list), opens the
 * new-question editor, fills the question and its options, marks the correct
 * answer, and taps Save. The final frame holds the saved confirmation so the
 * ready/saved state is clear.
 */
@Composable
internal fun NewMcqDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var phase by remember { mutableStateOf(NewMcqPhase.BROWSE) }
    // Typing progress as fractions (0f..1f), not character counts: the script
    // is not a composable and must not query resources, so it cannot know the
    // locale-specific lengths. The editor resolves the full text itself and
    // shows the fraction of it typed so far; 1f is always the full text.
    var questionFraction by remember { mutableFloatStateOf(0f) }
    var optionAFraction by remember { mutableFloatStateOf(0f) }
    var optionBFraction by remember { mutableFloatStateOf(0f) }
    var optionCFraction by remember { mutableFloatStateOf(0f) }
    var correctIndex by remember { mutableIntStateOf(-1) }
    var saved by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the question was saved, confirmation visible.
            phase = NewMcqPhase.EDITOR
            questionFraction = 1f
            optionAFraction = 1f
            optionBFraction = 1f
            optionCFraction = 1f
            correctIndex = 1
            saved = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the Browse list.
            phase = NewMcqPhase.BROWSE
            questionFraction = 0f
            optionAFraction = 0f
            optionBFraction = 0f
            optionCFraction = 0f
            correctIndex = -1
            saved = false
            finger.hide()
            delay(900)

            // 1. On the Browse screen, move to the Add question action.
            finger.show(targets.center(TARGET_ADD) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_ADD))
            delay(150)
            // 2. Tap Add question to open the new-question editor.
            finger.tap()
            phase = NewMcqPhase.EDITOR
            delay(900)

            // 3. Tap the question field and type the question. Step counts
            // match the English sample lengths (40/5/4/7) so the pacing stays
            // character-by-character in English; the fraction keeps the same
            // timing in Hindi, whose lengths differ.
            finger.moveTo(targets.center(TARGET_QUESTION))
            finger.tap()
            delay(250)
            for (step in 1..40) {
                questionFraction = step / 40f
                delay(35)
            }
            delay(500)

            // 4. Tap option A and type it.
            finger.moveTo(targets.center(TARGET_OPTION_A))
            finger.tap()
            delay(200)
            for (step in 1..5) {
                optionAFraction = step / 5f
                delay(45)
            }
            delay(350)

            // 5. Tap option B and type it.
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            delay(200)
            for (step in 1..4) {
                optionBFraction = step / 4f
                delay(45)
            }
            delay(350)

            // 6. Tap option C and type it.
            finger.moveTo(targets.center(TARGET_OPTION_C))
            finger.tap()
            delay(200)
            for (step in 1..7) {
                optionCFraction = step / 7f
                delay(45)
            }
            delay(450)

            // 7. Mark option B as the correct answer.
            finger.moveTo(targets.center(TARGET_CORRECT_B))
            finger.tap()
            correctIndex = 1
            delay(700)

            // 8. Save the question.
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            saved = true
            delay(1800)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            NewMcqPhase.BROWSE -> BrowseListPhase(targets = targets)
            NewMcqPhase.EDITOR -> EditorPhase(
                questionFraction = questionFraction,
                optionAFraction = optionAFraction,
                optionBFraction = optionBFraction,
                optionCFraction = optionCFraction,
                correctIndex = correctIndex,
                saved = saved,
                targets = targets
            )
        }

        if (saved) {
            // Saved confirmation, like the real save feedback.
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
                    text = stringResource(R.string.saved),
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

/** The main Browse screen for a paper: top bar, search, and question rows. */
@Composable
private fun BrowseListPhase(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like the real Browse screen (back, paper title, actions).
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.demo_new_mcq_paper_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Add question action (the target the script taps).
                Box(
                    modifier = Modifier.demoTarget(targets, TARGET_ADD).size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Search row, like Browse: field + filter toggle.
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text(
                            text = stringResource(R.string.search_text_tags_options),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    enabled = false,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp).size(24.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            BrowseQuestionCard(
                index = 1,
                textRes = R.string.demo_new_mcq_list_q1
            )
            Spacer(Modifier.height(8.dp))
            BrowseQuestionCard(
                index = 2,
                textRes = R.string.demo_new_mcq_list_q2
            )
        }
    }
}

/** A compact question row like Browse's list card. */
@Composable
private fun BrowseQuestionCard(index: Int, @StringRes textRes: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "$index.",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** The full-screen new-question editor, with the real editor's key controls. */
@Composable
private fun EditorPhase(
    questionFraction: Float,
    optionAFraction: Float,
    optionBFraction: Float,
    optionCFraction: Float,
    correctIndex: Int,
    saved: Boolean,
    targets: DemoTargets
) {
    val fullQuestion = stringResource(R.string.demo_new_mcq_question_text)
    val fullA = stringResource(R.string.demo_new_mcq_option_a)
    val fullB = stringResource(R.string.demo_new_mcq_option_b)
    val fullC = stringResource(R.string.demo_new_mcq_option_c)

    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar like the real editor: back + "New question" title.
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.new_question_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        HorizontalDivider()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.question),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = fullQuestion.substring(0, (fullQuestion.length * questionFraction).toInt()),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.question)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_QUESTION),
                minLines = 3,
                maxLines = 4
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.options),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.tick_the_correct_answer_s),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            OptionEditorRowDemo(
                label = "A",
                value = fullA.substring(0, (fullA.length * optionAFraction).toInt()),
                correct = correctIndex == 0,
                fieldTarget = TARGET_OPTION_A,
                checkboxTarget = "correct-a",
                targets = targets
            )
            Spacer(Modifier.height(8.dp))
            OptionEditorRowDemo(
                label = "B",
                value = fullB.substring(0, (fullB.length * optionBFraction).toInt()),
                correct = correctIndex == 1,
                fieldTarget = TARGET_OPTION_B,
                checkboxTarget = TARGET_CORRECT_B,
                targets = targets
            )
            Spacer(Modifier.height(8.dp))
            OptionEditorRowDemo(
                label = "C",
                value = fullC.substring(0, (fullC.length * optionCFraction).toInt()),
                correct = correctIndex == 2,
                fieldTarget = TARGET_OPTION_C,
                checkboxTarget = "correct-c",
                targets = targets
            )

            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_option))
            }

            Spacer(Modifier.height(16.dp))
            // Marks row, a small bit of editor nitty-gritty.
            OutlinedTextField(
                value = "1",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.marks_default_1)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {},
                    enabled = !saved,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_SAVE)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A compact option row mirroring the real editor: tick, label, field, move/remove icons. */
@Composable
private fun OptionEditorRowDemo(
    label: String,
    value: String,
    correct: Boolean,
    fieldTarget: String,
    checkboxTarget: String,
    targets: DemoTargets
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = correct,
                onCheckedChange = {},
                modifier = Modifier.demoTarget(targets, checkboxTarget)
            )
            Text(
                text = stringResource(R.string.option_label, label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
            Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.option_label, label)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp)
                .demoTarget(targets, fieldTarget),
            singleLine = true
        )
    }
}
