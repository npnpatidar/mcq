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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

/** The Save action in the editor. */
private const val TARGET_SAVE = "save-question"

/**
 * The "new question + Save (MCQ)" flow, played as a scene.
 *
 * The editor opens with the question stem and its options filled in and the
 * correct option ticked. The Save action is only meaningful once the question
 * is ready like this; tapping Save stores the question. The scene shows that
 * ready editor, taps Save, and ends on a saved confirmation so the final frame
 * makes the saved/ready state clear.
 */
@Composable
internal fun NewMcqDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var saved by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the question was saved, confirmation visible.
            saved = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the ready-to-save editor.
            saved = false
            finger.hide()
            delay(700)
            // 1. The question and options are filled and the correct answer is
            //    ticked; the learner taps Save.
            finger.show(targets.center(TARGET_SAVE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            // 2. The question is saved and a confirmation appears.
            saved = true
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        NewQuestionForm(saved = saved, targets = targets, modifier = Modifier.fillMaxSize())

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

/** A small stand-in for the new-question editor, filled and ready to save. */
@Composable
private fun NewQuestionForm(
    saved: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.new_question_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = stringResource(R.string.demo_new_mcq_question_text),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.question)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 2
                )
                Spacer(Modifier.height(10.dp))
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
                Spacer(Modifier.height(4.dp))

                val options = listOf(
                    R.string.demo_new_mcq_option_a,
                    R.string.demo_new_mcq_option_b,
                    R.string.demo_new_mcq_option_c
                )
                options.forEachIndexed { index, optionRes ->
                    val correct = index == 1
                    OptionRow(
                        label = ('A' + index).toString(),
                        value = stringResource(optionRes),
                        correct = correct
                    )
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {},
                    enabled = !saved,
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_SAVE)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}

/** A compact option row: a correct-answer tick and the option text. */
@Composable
private fun OptionRow(label: String, value: String, correct: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = correct, onCheckedChange = {})
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
