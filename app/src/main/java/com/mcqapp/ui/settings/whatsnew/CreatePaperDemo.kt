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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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

/** The "Add your first question" button on the empty paper card. */
private const val TARGET_ADD_FIRST = "add-first-question"

/**
 * The create-paper / add-first-question nudge, played as a scene.
 *
 * A brand-new paper has no questions, so it cannot be studied or tested. The
 * paper card says so and offers "Add your first question" right there; tapping
 * it makes sure the paper has a category and opens the editor for a new
 * question. The scene shows that path: an empty paper card, the nudge is
 * tapped, and the editor opens. The final frame holds the editor open so a
 * parked stage still shows where the learner lands.
 */
@Composable
internal fun CreatePaperDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var editorOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the editor is open, the end of the flow.
            editorOpen = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the empty paper card.
            editorOpen = false
            finger.hide()
            delay(700)
            // 1. The paper is empty; the learner taps "Add your first question".
            finger.show(targets.center(TARGET_ADD_FIRST) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_ADD_FIRST))
            finger.tap()
            editorOpen = true
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!editorOpen) {
            EmptyPaperCard(targets = targets, modifier = Modifier.fillMaxSize())
        } else {
            NewQuestionEditorFrame(modifier = Modifier.fillMaxSize())
        }
        finger.Draw()
    }
}

/** A small stand-in for an empty paper card on the Library screen. */
@Composable
private fun EmptyPaperCard(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = stringResource(R.string.demo_create_paper_paper_name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.demo_create_paper_question_count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.of_empty_paper_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                // The real nudge: opens the editor and ensures the paper has a
                // category, so the first question has somewhere to go.
                Button(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_ADD_FIRST)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.of_add_first_question))
                }
            }
        }
    }
}

/** A simple stand-in for the new-question editor the nudge opens. */
@Composable
private fun NewQuestionEditorFrame(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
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
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.question)) },
                    placeholder = {
                        Text(stringResource(R.string.demo_create_paper_question_placeholder))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.demo_create_paper_editor_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
