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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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

/** The add-paper FAB on the library screen. */
private const val TARGET_FAB = "create-paper-fab"

/** The paper name field inside the new-paper dialog. */
private const val TARGET_NAME_FIELD = "create-paper-name"

/** The Save action inside the new-paper dialog. */
private const val TARGET_SAVE = "create-paper-save"

/**
 * The create-paper flow, played as a scene.
 *
 * Starts on the main Library screen so the learner sees where papers live and
 * where the add action is. Tapping the add button opens the New paper dialog;
 * the learner types a name and taps Save. The paper is created and appears in
 * the library. The final frame holds the library with the new paper visible so
 * a parked stage still shows the result of the flow.
 */
@Composable
internal fun CreatePaperDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }
    var typedName by remember { mutableStateOf("") }
    var paperCreated by remember { mutableStateOf(false) }

    val fullName = stringResource(R.string.demo_create_paper_name_value)

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the paper was created and is visible in
            // the library.
            dialogOpen = false
            typedName = fullName
            paperCreated = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Library screen.
            dialogOpen = false
            typedName = ""
            paperCreated = false
            finger.hide()
            delay(900)

            // 1. The learner is on the Library screen and taps Add paper.
            finger.show(targets.center(TARGET_FAB) + Offset(-40f, -120f))
            delay(200)
            finger.moveTo(targets.center(TARGET_FAB))
            finger.tap()
            dialogOpen = true
            delay(900)

            // 2. The New paper dialog opens; the learner taps the title field.
            finger.moveTo(targets.center(TARGET_NAME_FIELD))
            finger.tap()
            delay(500)

            // 3. The learner types the paper name.
            val step = (fullName.length / 3).coerceAtLeast(1)
            var i = step
            while (i < fullName.length) {
                typedName = fullName.substring(0, i)
                delay(180)
                i += step
            }
            typedName = fullName
            delay(700)

            // 4. The name is ready; the learner taps Save.
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            delay(250)
            dialogOpen = false
            paperCreated = true
            delay(1800)

            finger.hide()
            delay(500)
        }
    )

    val createdPaperLabel = typedName.ifBlank { fullName }

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        LibraryScreenFrame(
            paperCreated = paperCreated,
            label = createdPaperLabel,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (dialogOpen) {
            // Scrim behind the dialog, like a real modal dialog.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            NewPaperDialogFrame(
                typedName = typedName,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
        }

        finger.Draw()
    }
}

/** A faithful stand-in for the main Library screen. */
@Composable
private fun LibraryScreenFrame(
    paperCreated: Boolean,
    label: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top app bar, like the real Library screen.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(R.string.open_menu),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.mcq_app),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.library_more_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (paperCreated) {
                        PaperRowCard(
                            label = label,
                            metaRes = R.string.demo_create_paper_new_meta,
                            highlighted = true
                        )
                    }
                    PaperRowCard(
                        label = stringResource(R.string.demo_create_paper_existing_paper),
                        metaRes = R.string.demo_create_paper_existing_meta,
                        highlighted = false
                    )
                }
            }

            // The real add action is a FAB.
            FloatingActionButton(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .demoTarget(targets, TARGET_FAB),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_paper)
                )
            }
        }
    }
}

/** A small paper card row, like the library list. */
@Composable
private fun PaperRowCard(label: String, @StringRes metaRes: Int, highlighted: Boolean) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(metaRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A faithful stand-in for the real New paper dialog. */
@Composable
private fun NewPaperDialogFrame(
    typedName: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.new_paper),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = typedName,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.title)) },
                placeholder = { Text(stringResource(R.string.demo_create_paper_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_NAME_FIELD)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.description)) },
                singleLine = false,
                minLines = 2,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.duration_minutes_0_untimed)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.negative_marking_e_g_0_33)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {},
                    enabled = typedName.isNotBlank(),
                    modifier = Modifier.demoTarget(targets, TARGET_SAVE)
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}
