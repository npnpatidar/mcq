package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Try the sample" option the script highlights and taps. */
private const val TARGET_SAMPLE = "welcome-sample"

/** The "Create a paper" option the finger points at on the way. */
private const val TARGET_CREATE = "welcome-create"

/** The "Import a bank" option the finger points at on the way. */
private const val TARGET_IMPORT = "welcome-import"

private enum class WelcomeOption { NONE, CREATE, IMPORT, SAMPLE }

/**
 * The first-run welcome chooser, played as a scene a script loops through.
 *
 * On a genuine first run the library shows a chooser with three ways to begin:
 * try the bundled sample, create a paper, or import a bank. This pass shows that
 * chooser over the real empty-library screen, then moves the finger across the
 * options and taps "Try the sample", the option that loads the sample and opens
 * its first Study card.
 *
 * The final frame leaves the chooser on screen with the sample option
 * highlighted, so a parked stage still shows the three choices and where to tap
 * to start with the sample.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun WelcomeChooserDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The chooser is visible on the initial (first-run) screen.
    var dialogVisible by remember { mutableStateOf(true) }
    // Which option is currently pointed at / selected by the script.
    var highlighted by remember { mutableStateOf(WelcomeOption.NONE) }
    // After the sample is chosen the library shows the loaded sample paper.
    var sampleLoaded by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the full first-run screen stays visible
            // with the chooser open and the sample option highlighted, so a
            // parked stage shows the three choices and where to tap.
            dialogVisible = true
            highlighted = WelcomeOption.SAMPLE
            sampleLoaded = false
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the genuine first-run screen:
            // the empty library with the welcome chooser on top.
            dialogVisible = true
            highlighted = WelcomeOption.NONE
            sampleLoaded = false
            finger.hide()
            delay(900)

            // 1. Point to "Create a paper" so the viewer reads that option.
            finger.show(targets.center(TARGET_CREATE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_CREATE))
            highlighted = WelcomeOption.CREATE
            delay(900)

            // 2. Point to "Import a bank" to show the other way to bring
            // questions in.
            finger.moveTo(targets.center(TARGET_IMPORT))
            highlighted = WelcomeOption.IMPORT
            delay(900)

            // 3. Move to "Try the sample" and tap it to choose it.
            finger.moveTo(targets.center(TARGET_SAMPLE))
            highlighted = WelcomeOption.SAMPLE
            finger.tap()
            delay(1200)

            // 4. The chooser closes and the sample paper loads into the
            // library, ready to study.
            dialogVisible = false
            sampleLoaded = true
            delay(1600)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        LibraryFirstRunFrame(
            sampleLoaded = sampleLoaded,
            modifier = Modifier.fillMaxSize()
        )

        if (dialogVisible) {
            // Scrim behind the dialog, like a real modal dialog over the
            // library.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            WelcomeChooserDialog(
                highlighted = highlighted,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )
        }

        finger.Draw()
    }
}

/** A faithful stand-in for the Library screen on a genuine first run. */
@Composable
private fun LibraryFirstRunFrame(
    sampleLoaded: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top app bar, like the real Library screen.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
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

                if (sampleLoaded) {
                    // After choosing "Try the sample" the sample paper appears
                    // in the library.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        SamplePaperCard()
                    }
                } else {
                    // The real empty state: no papers yet, with a shortcut to
                    // load the sample paper.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.no_papers_yet),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = {}) {
                                Text(stringResource(R.string.load_sample_paper))
                            }
                        }
                    }
                }
            }

            // The real add-paper action is a FAB.
            FloatingActionButton(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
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

/** The sample paper card shown after the sample is loaded. */
@Composable
private fun SamplePaperCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.demo_welcome_chooser_sample_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.demo_welcome_chooser_sample_meta),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The welcome chooser dialog, modelled on the real first-run AlertDialog.
 *
 * It uses the real title/body/option strings and keeps the same three choices
 * in the same order as the real chooser: Try the sample (primary), then Create
 * a paper, then Import a bank.
 */
@Composable
private fun WelcomeChooserDialog(
    highlighted: WelcomeOption,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.of_welcome_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.of_welcome_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            // The three options, in the same order as the real chooser. The
            // sample is the primary action; create and import follow.
            ChooserOptionButton(
                label = stringResource(R.string.of_welcome_sample),
                highlighted = highlighted == WelcomeOption.SAMPLE,
                modifier = Modifier
                    .align(Alignment.End)
                    .demoTarget(targets, TARGET_SAMPLE)
            )
            ChooserOptionButton(
                label = stringResource(R.string.of_welcome_create),
                highlighted = highlighted == WelcomeOption.CREATE,
                modifier = Modifier
                    .align(Alignment.End)
                    .demoTarget(targets, TARGET_CREATE)
            )
            ChooserOptionButton(
                label = stringResource(R.string.of_welcome_import),
                highlighted = highlighted == WelcomeOption.IMPORT,
                modifier = Modifier
                    .align(Alignment.End)
                    .demoTarget(targets, TARGET_IMPORT)
            )
        }
    }
}

/** One option button inside the welcome chooser dialog. */
@Composable
private fun ChooserOptionButton(
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val border = if (highlighted) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }
    TextButton(
        onClick = {},
        border = border,
        colors = if (highlighted) {
            ButtonDefaults.textButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        } else {
            ButtonDefaults.textButtonColors()
        },
        modifier = modifier
    ) {
        Text(label)
    }
}
