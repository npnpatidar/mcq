package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Study action on the paper card. */
private const val TARGET_STUDY = "library-home-study"

/**
 * The Library home, played as a scene a script loops through.
 *
 * The library shows each paper as a card with its due/new counts and the main
 * actions. This pass shows one paper card: the Study button carries the due and
 * new counts, and Test and Browse sit alongside it. The finger taps Study to
 * open the study session for that paper.
 *
 * The final frame leaves the Study action highlighted, so a parked stage still
 * shows where to tap to start studying.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun LibraryHomeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // Whether the Study action is highlighted (the end state after the tap).
    var studyHighlighted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the Study action is highlighted, so a
            // parked stage points at the action that opens study.
            studyHighlighted = true
            finger.hide()
        },
        script = {
            // Reset so every loop starts before the tap.
            studyHighlighted = false
            finger.hide()
            delay(700)
            // 1. Move to the Study action and tap it to open study.
            finger.show(targets.center(TARGET_STUDY) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_STUDY))
            finger.tap()
            studyHighlighted = true
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Top
        ) {
            PaperCardScene(
                studyHighlighted = studyHighlighted,
                targets = targets,
                modifier = Modifier.fillMaxWidth()
            )
        }

        finger.Draw()
    }
}

/** One paper card, modelled on the real library card. */
@Composable
private fun PaperCardScene(
    studyHighlighted: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                stringResource(R.string.demo_library_home_paper_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.demo_library_home_paper_meta),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            // The Study action carries the due/new counts, like the real card.
            val studyBorder = if (studyHighlighted) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.onTertiaryContainer)
            } else {
                null
            }
            Button(
                onClick = {},
                border = studyBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_STUDY),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.paper_study_due_new, 3, 2))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {}) {
                    Icon(Icons.Default.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_test))
                }
                Button(onClick = {}) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_browse))
                }
            }
        }
    }
}
