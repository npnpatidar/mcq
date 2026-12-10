package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.study.OptionMark
import kotlinx.coroutines.delay

/** The "Try the sample" option the script highlights and taps. */
private const val TARGET_SAMPLE = "welcome-sample"

/** The "Create a paper" option the finger points at on the way. */
private const val TARGET_CREATE = "welcome-create"

/** The "Import a bank" option the finger points at on the way. */
private const val TARGET_IMPORT = "welcome-import"

private enum class WelcomeOption { NONE, CREATE, IMPORT, SAMPLE }

/**
 * The bundled sample paper exactly as the asset ships it
 * (`assets/sample_paper.json`): its stored title and description are shown
 * as-is in both locales, so they are drawable constants here, never
 * localized demo strings. 66 question entries, 20 minutes, -0.25 negative
 * marking — the real card therefore reads "66 questions • 20 min •
 * -0.25 neg" under its description line.
 */
private const val SAMPLE_PAPER_TITLE = "Sample Bank — English + हिन्दी"
private const val SAMPLE_DESCRIPTION =
    "A showcase bank: MathML formulas and chemical equations, tables and " +
        "pictures in the question, the options and the explanation, single " +
        "and multiple correct answers, English and Hindi, reading passages " +
        "shared by a group of questions, flashcards with text, table, " +
        "formula and picture backs, plus deliberate edge cases."
private const val SAMPLE_QUESTIONS = 66
private const val SAMPLE_MINUTES = 20
private const val SAMPLE_NEGATIVE = 0.25

/**
 * A real card of the bundled sample (q-sci-1, the asset's first Science
 * card): a four-option multi-correct question, drawn with its stored
 * English text as-is in both locales, as the app draws stored content.
 */
private const val SAMPLE_STUDY_QUESTION =
    "Which two statements about the states of matter are correct?"
private const val SAMPLE_STUDY_OPTION_A = "A gas has a fixed volume but no fixed shape."
private const val SAMPLE_STUDY_OPTION_B =
    "A liquid keeps its volume but takes the shape of its container."
private const val SAMPLE_STUDY_OPTION_C = "A solid has both a fixed shape and a fixed volume."
private const val SAMPLE_STUDY_OPTION_D =
    "All three states are compressible to the same degree."

/**
 * The first-run welcome chooser, played as a scene a script loops through.
 *
 * On a genuine first run the library shows a chooser with three ways to begin:
 * try the bundled sample, create a paper, or import a bank. This pass shows that
 * chooser over the real empty-library screen, then moves the finger across the
 * options and taps "Try the sample", the option that loads the sample. The
 * sample then appears in the library as the real paper card, and the app leaves
 * the library and opens its first card in Study.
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
    // The real action's end: the app leaves the library and opens the first
    // card of the loaded sample in Study (LibraryViewModel.trySampleAndStudy).
    var studyOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the full first-run screen stays visible
            // with the chooser open and the sample option highlighted, so a
            // parked stage shows the three choices and where to tap.
            dialogVisible = true
            highlighted = WelcomeOption.SAMPLE
            sampleLoaded = false
            studyOpen = false
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the genuine first-run screen:
            // the empty library with the welcome chooser on top.
            dialogVisible = true
            highlighted = WelcomeOption.NONE
            sampleLoaded = false
            studyOpen = false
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
            delay(600)

            // 4. The chooser closes and the sample paper loads into the
            // library, ready to study. In real life the chooser is marked
            // shown and the study route queued in the same step, so the
            // card in the library is at most a flash before Study opens
            // (LibraryViewModel.kt:1292-1296); the demo keeps only a short
            // load beat here.
            dialogVisible = false
            sampleLoaded = true
            delay(500)

            // 5. The app then leaves the library and opens the first card
            // of the loaded sample in Study.
            finger.hide()
            studyOpen = true
            delay(1800)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (studyOpen) {
            // The loaded sample opens in Study: the real study screen's frame.
            SampleStudyFrame(modifier = Modifier.fillMaxSize())
        } else {
            LibraryFirstRunFrame(
                sampleLoaded = sampleLoaded,
                modifier = Modifier.fillMaxSize()
            )
        }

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
                    .padding(horizontal = 20.dp, vertical = 16.dp)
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
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.open_menu),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.mcq_app),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider()

                if (sampleLoaded) {
                    // After choosing "Try the sample" the sample paper appears
                    // in the library, as the real paper card the library shows.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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

/**
 * The real study screen, opened on the loaded sample paper: the sticky header
 * (back, the paper title with no scope line — a whole-paper sitting shows none
 * — the card overflow, the bookmark toggle and Done), the first card with its
 * options, and the pre-reveal footer with the guess toggle and Check
 * (StudyScreen.kt:1018-1256, 1387-1536, 830-935).
 */
@Composable
private fun SampleStudyFrame(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = SAMPLE_PAPER_TITLE,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }
            // The header's second, always-present row: the session tally and
            // minutes beside the dwell clock (StudyScreen.kt:1244-1380). A
            // just-opened sitting has reviewed nothing and banked no dwell,
            // so both read zero with the clock running in its neutral band.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, 0),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(min = 20.dp)
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = com.mcqapp.domain.Dwell.format(0),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            stringResource(R.string.r2_study_band_neutral)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider()

            // The sample card, as Study opens it. The question body scrolls
            // on the real screen (StudyBody's weight(1f) scroll column), so
            // the card sits in a height-bounded scroll viewport here.
            val studyScroll = remember { DemoScroll() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(studyScroll)
                    .padding(12.dp)
            ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // A never-studied sample card is pulled as NEW, so the
                    // card carries its reason label (StudyScreen.kt:1431-1461).
                    Text(
                        text = stringResource(R.string.new_question),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = SAMPLE_STUDY_QUESTION,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    SampleStudyOptionRow(text = SAMPLE_STUDY_OPTION_A)
                    Spacer(Modifier.height(8.dp))
                    SampleStudyOptionRow(text = SAMPLE_STUDY_OPTION_B)
                    Spacer(Modifier.height(8.dp))
                    SampleStudyOptionRow(text = SAMPLE_STUDY_OPTION_C)
                    Spacer(Modifier.height(8.dp))
                    SampleStudyOptionRow(text = SAMPLE_STUDY_OPTION_D)
                }
            }
            }

            // The pre-reveal footer: the guess toggle and the Check action.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.guessing))
                        Text(
                            stringResource(R.string.guessing_this_is_a_guess),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = false, onCheckedChange = {})
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.check))
                }
            }
        }
    }
}

/**
 * One study option row, drawn like Study's: the mark and bodyLarge text at
 * a 48dp minimum height. The sample card is multi-correct, so its
 * unselected mark is a square, not Study's single-choice circle
 * (StudyScreen.kt:1486-1496).
 */
@Composable
private fun SampleStudyOptionRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = "▢", color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/** The sample paper card, drawn as the real library paper card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SamplePaperCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = SAMPLE_PAPER_TITLE,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // The sample's stored description line, shown as the
                    // real card shows it (at most two lines).
                    Text(
                        text = SAMPLE_DESCRIPTION,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    SAMPLE_QUESTIONS,
                                    SAMPLE_QUESTIONS
                                )
                            )
                            append(" • ")
                            append(stringResource(R.string.r2_lib_minutes, SAMPLE_MINUTES))
                            append(" • ")
                            append(stringResource(R.string.r2_lib_negative, SAMPLE_NEGATIVE))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.show_categories)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = stringResource(R.string.manage)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.study))
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = {}) {
                    Icon(Icons.Default.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_test))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.FileDownload,
                        contentDescription = stringResource(R.string.export)
                    )
                }
                Button(onClick = {}) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_browse))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.CreateNewFolder,
                        contentDescription = stringResource(R.string.add_category)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_paper)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.of_more_actions)
                    )
                }
            }
        }
    }
}

/**
 * The welcome chooser, drawn as the real first-run AlertDialog: its title and
 * body, "Try the sample" as the confirm action, and "Create a paper" and
 * "Import a bank" in the dismiss column, in that order.
 */
@Composable
private fun WelcomeChooserDialog(
    highlighted: WelcomeOption,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = {},
        modifier = modifier,
        title = { Text(stringResource(R.string.of_welcome_title)) },
        text = { Text(stringResource(R.string.of_welcome_body)) },
        confirmButton = {
            TextButton(
                onClick = {},
                border = optionBorder(highlighted == WelcomeOption.SAMPLE),
                modifier = Modifier.demoTarget(targets, TARGET_SAMPLE)
            ) {
                Text(
                    stringResource(R.string.of_welcome_sample),
                    color = if (highlighted == WelcomeOption.SAMPLE) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        },
        dismissButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(
                    onClick = {},
                    border = optionBorder(highlighted == WelcomeOption.CREATE),
                    modifier = Modifier.demoTarget(targets, TARGET_CREATE)
                ) {
                    Text(stringResource(R.string.of_welcome_create))
                }
                TextButton(
                    onClick = {},
                    border = optionBorder(highlighted == WelcomeOption.IMPORT),
                    modifier = Modifier.demoTarget(targets, TARGET_IMPORT)
                ) {
                    Text(stringResource(R.string.of_welcome_import))
                }
            }
        }
    )
}

/** The highlight border the finger's pointer leaves on the option it names. */
@Composable
private fun optionBorder(highlighted: Boolean): BorderStroke? =
    if (highlighted) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null