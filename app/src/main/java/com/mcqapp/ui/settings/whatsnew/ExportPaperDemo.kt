package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.data.export.ExportFormat
import kotlinx.coroutines.delay

/** The Export action on the paper card. */
private const val TARGET_EXPORT = "export"

/**
 * The sample paper's real counts, for the card the export starts from: the
 * one canonical demo-paper spec every Library demo that draws the "General
 * Science" paper agrees on (see LibraryHomeDemo).
 */
private const val QUESTIONS = 120
private const val MINUTES = 30
private const val NEGATIVE = 0.25

/** The format row the finger picks in the chooser. */
private const val TARGET_FORMAT = "format-pdf"

/** An alternate format row, so the demo shows a real choice being made. */
private const val TARGET_FORMAT_HTML = "format-html-quiz"

// No Save target: the real Save opens the system document picker, and this
// scene never shows a system picker, so a tap on Save would have no visible
// effect to play. The button stays on screen as part of the chooser layout.

/**
 * The export-paper feature, played as a scene a script loops through.
 *
 * From the main Library screen, a learner taps Export on a paper and picks a
 * format in the in-app chooser. The chooser shows all eight formats in their
 * real order in a scrolling list (LibraryScreen.kt:955-958: the eight plus
 * their caveats do not fit on a phone), each format's note — including the
 * content-only caveat where it applies, in full — so the learner knows what
 * the export includes. A whole paper can be exported, or a selection of its
 * categories. This scene shows the whole-paper flow up to the choice: the
 * full Library screen with a paper card, tap Export, the format picker opens,
 * and a format is chosen. Saving runs from the real system picker, which this
 * scene never shows; the sharing-in-progress state (spinner row, disabled
 * actions) is a disclosed slice this scene does not draw.
 *
 * The scene uses the same strings and format metadata the real export dialog
 * uses, drawn with the app's theme tokens so it reads in light and dark, at
 * every text size and in both languages. The stage it sits in clears the
 * semantics and carries the written description instead, because an animation
 * cannot be read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExportPaperDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The library list and the chooser's format column: the two regions that
    // scroll on the real screens.
    val libraryScroll = remember { DemoScroll() }
    val formatScroll = remember { DemoScroll() }
    var dialogOpen by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.JSON_INLINE) }

    // All eight real formats, in the real enum's order (ExportFormat.kt:29-96).
    // The chooser's column scrolls, exactly as the real dialog's does.
    val formats = remember { ExportFormat.entries.toList() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the chooser open with a chosen format and
            // the Save/Share actions visible, scrolled to the chosen row.
            dialogOpen = true
            selectedFormat = ExportFormat.PDF
            delay(400)
            formatScroll.scrollToTarget(targets, TARGET_FORMAT)
            finger.hide()
        },
        script = {
            dialogOpen = false
            selectedFormat = ExportFormat.JSON_INLINE
            finger.hide()
            libraryScroll.state.scrollTo(0)
            formatScroll.state.scrollTo(0)
            delay(700)
            // 1. On the Library screen, move to Export on the paper card.
            libraryScroll.scrollToTarget(targets, TARGET_EXPORT)
            finger.show(targets.center(TARGET_EXPORT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_EXPORT))
            finger.tap()
            // 2. The format picker opens.
            dialogOpen = true
            delay(900)
            // 3. Pick a format to see its note. The formats scroll, so scroll
            // the row into view before re-reading its centre.
            finger.hide()
            formatScroll.scrollToTarget(targets, TARGET_FORMAT_HTML)
            finger.show(targets.center(TARGET_FORMAT_HTML) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FORMAT_HTML))
            finger.tap()
            selectedFormat = ExportFormat.HTML_QUIZ
            delay(900)
            // 4. Choose PDF.
            finger.hide()
            formatScroll.scrollToTarget(targets, TARGET_FORMAT)
            finger.show(targets.center(TARGET_FORMAT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FORMAT))
            finger.tap()
            selectedFormat = ExportFormat.PDF
            delay(900)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The main Library screen (full-screen, genuine layout).
        Column(modifier = Modifier.fillMaxSize()) {
            // Top app bar, like LibraryScreen.
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.open_menu)
                        )
                    }
                    Text(
                        text = stringResource(R.string.mcq_app),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_more_actions)
                        )
                    }
                }
            }
            HorizontalDivider()

            // The real library list is a LazyColumn with 16dp content
            // padding; the card sits in its scroll viewport.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(libraryScroll)
            ) {
            // Paper card, modelled on the real library card.
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.demo_export_paper_paper_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // The real card's summary line: the question
                            // plural, the minute term and the negative
                            // term, joined with the real " • ".
                            Text(
                                text = buildString {
                                    append(
                                        pluralStringResource(
                                            R.plurals.r2_lib_questions_count,
                                            QUESTIONS,
                                            QUESTIONS
                                        )
                                    )
                                    append(" • ")
                                    append(stringResource(R.string.r2_lib_minutes, MINUTES))
                                    append(" • ")
                                    append(stringResource(R.string.r2_lib_negative, NEGATIVE))
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // The description line the real card shows when
                            // the paper has one.
                            Text(
                                text = stringResource(R.string.demo_export_paper_paper_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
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
                        Text(stringResource(R.string.paper_study_due_new, 3, 2))
                    }
                    Spacer(Modifier.height(8.dp))
                    // Mirrors the real paper card's action row exactly as
                    // shipped: Test and Browse are labelled buttons,
                    // everything else is icon-only, and Add question sits
                    // icon-only after Browse. The leech and Mistakes icons
                    // only appear on a real card when their counts are
                    // non-zero; this demo paper has neither, so — like a real
                    // card with zero leeches and mistakes — they are omitted.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {}) {
                            Icon(Icons.Default.FactCheck, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.of_test))
                        }
                        Box(
                            modifier = Modifier.demoTarget(targets, TARGET_EXPORT).size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.FileDownload,
                                contentDescription = stringResource(R.string.export),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(onClick = {}) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.of_browse))
                        }
                        // Add question: icon-only, positioned after Browse
                        // (the real card's compact Add IconButton), labelled
                        // only by its content description — no visible text,
                        // no Button.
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

            // Decorative FAB, like the Library's "New paper" action.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                FloatingActionButton(onClick = {}) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_paper))
                }
            }
        }

        if (dialogOpen) {
            // Scrim behind the chooser, so it reads as a dialog like the real one.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            // The chooser is height-bounded, as the real AlertDialog is: its
            // format column scrolls inside while the actions stay pinned.
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.r2_lib_export_format_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))

                    Column(modifier = Modifier.weight(1f).viewport(formatScroll)) {
                    formats.forEach { format ->
                        val baseDescription = stringResource(format.descriptionRes)
                        val caveat = if (format.contentOnlyNoteRes != 0) {
                            stringResource(format.contentOnlyNoteRes)
                        } else {
                            ""
                        }
                        val descriptionWithNote = format.descriptionWithCaveat { id ->
                            if (id == format.contentOnlyNoteRes) caveat else baseDescription
                        }
                        val isSelected = selectedFormat == format
                        val rowModifier = when (format) {
                            ExportFormat.PDF ->
                                Modifier.fillMaxWidth().demoTarget(targets, TARGET_FORMAT)
                            ExportFormat.HTML_QUIZ ->
                                Modifier.fillMaxWidth().demoTarget(targets, TARGET_FORMAT_HTML)
                            else -> Modifier.fillMaxWidth()
                        }
                        // A real row: it selects the format, exactly as the
                        // real dialog's row does.
                        Row(
                            modifier = rowModifier
                                .clickable { selectedFormat = format }
                                .semantics { selected = isSelected }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedFormat = format }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(format.titleRes),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                // Unbounded, as the real row's text is inside
                                // its scroll column: the content-only caveat
                                // must never be ellipsised away mid-sentence.
                                Text(
                                    text = descriptionWithNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    }
                    Spacer(Modifier.height(8.dp))
                    // One bottom row, exactly as the real AlertDialog lays its
                    // slots out: Cancel (dismiss) beside Save to file and
                    // Share (confirm), all wrap-content — never a full-width
                    // Cancel stacked underneath. No system picker is shown in
                    // this demo, so the finger never taps Save here.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        TextButton(
                            onClick = {}
                        ) {
                            Text(stringResource(R.string.share_save))
                        }
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.share_share))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}
