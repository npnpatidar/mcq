package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The menu button in the Library top bar. */
private const val TARGET_MENU = "menu"
/** The Import action at the bottom of the drawer. */
private const val TARGET_IMPORT_DRAWER = "importDrawer"
/** The Import button at the bottom of the preview screen. */
private const val TARGET_IMPORT = "import"

/**
 * Which half of the real import preview the scene shows. The real screen is
 * one scrolling column: the paper-details form first, then the preview rows.
 * A single scene that draws both is roughly twice the stage height, so the
 * scene plays the two halves as two states, in the same order.
 */
private enum class PreviewPane { FORM, ROWS }

/**
 * The new-question count the previewed rows carry: the same count the pane's
 * own `import_preview_new_count` header reads. The real Import button's label
 * is built in Kotlin (ImportViewModel.importButton(), ImportViewModel.kt:412-418)
 * and carries this count, so the scene's label retypes that shape as a plural:
 * one new question reads "Import 1 new question", not "1 new questions".
 */
private const val PREVIEW_NEW_QUESTIONS = 1

/**
 * The import flow, played as a scene a script loops through.
 *
 * From the main Library screen, the learner opens the menu, taps Import, picks a
 * file, and lands on the import preview screen. The preview shows the paper
 * details, a large-bank notice, and the rows that will be imported with their
 * counts and badges, so they know what will happen before anything is added.
 * Tapping Import adds the new questions and shows the completion report with its
 * follow-up actions. Backup ZIP files are not imported from this screen. No real
 * file picker runs in this demo.
 *
 * The scene uses the same strings the real screens use for their labels, notice,
 * badges, and report lines, drawn with the app's theme tokens so it reads in
 * light and dark, at every text size and in both languages. The stage it sits in
 * clears the semantics and carries the written description instead, because an
 * animation cannot be read.
 */
@Composable
internal fun ImportPreviewDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var drawerOpen by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var pane by remember { mutableStateOf(PreviewPane.FORM) }
    var importing by remember { mutableStateOf(false) }
    var reportOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the import finished and the report is
            // shown, with its follow-up actions.
            drawerOpen = false
            showPreview = true
            pane = PreviewPane.ROWS
            importing = false
            reportOpen = true
            finger.hide()
        },
        script = {
            drawerOpen = false
            showPreview = false
            pane = PreviewPane.FORM
            importing = false
            reportOpen = false
            finger.hide()
            delay(700)
            // 1. The main Library screen is visible.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            delay(500)
            // 2. Open the menu.
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            drawerOpen = true
            delay(800)
            // 3. Tap Import in the drawer.
            finger.moveTo(targets.center(TARGET_IMPORT_DRAWER))
            finger.tap()
            drawerOpen = false
            delay(350)
            // 4. A file is picked and the preview opens on the paper details.
            showPreview = true
            pane = PreviewPane.FORM
            delay(1000)
            // 5. The rows the preview lists.
            pane = PreviewPane.ROWS
            delay(900)
            // 6. Review the preview, then tap Import.
            finger.moveTo(targets.center(TARGET_IMPORT))
            delay(350)
            finger.tap()
            importing = true
            delay(700)
            // 7. The import completes and the report opens.
            importing = false
            reportOpen = true
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!showPreview) {
            LibraryFakeScreen(targets = targets)
            if (drawerOpen) {
                ImportDrawerOverlay(targets = targets)
            }
        } else {
            ImportPreviewFakeScreen(
                pane = pane,
                importing = importing,
                targets = targets
            )
            if (reportOpen) {
                ReportOverlay()
            }
        }
        finger.Draw()
    }
}

/** A compact stand-in for the main Library screen. */
@Composable
private fun LibraryFakeScreen(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like the real Library screen.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.demoTarget(targets, TARGET_MENU).size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(R.string.open_menu)
                    )
                }
                Text(
                    text = stringResource(R.string.mcq_app),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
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

        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            // The first paper is the real library card, so the entry point
            // reads like the shipped screen: Study and Test are the card's own
            // labelled buttons, and the rest of the row is icon-only.
            LibraryPaperCard(
                nameRes = R.string.demo_import_preview_library_paper_name,
                metaRes = R.string.demo_import_preview_library_paper_meta
            )

            Spacer(Modifier.height(12.dp))

            // A second paper, so the screen reads as a library.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_name_two),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_meta_two),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The real library paper card, so Import's entry point is the shipped one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryPaperCard(
    nameRes: Int,
    metaRes: Int
) {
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
                        stringResource(nameRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(metaRes),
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.of_more_actions)
                    )
                }
            }
        }
    }
}

/** The drawer overlay, showing the Import entry point like the real app. */
@Composable
private fun ImportDrawerOverlay(targets: DemoTargets) {
    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.78f),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = stringResource(R.string.menu),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(16.dp)
                )
                HorizontalDivider()
                // The real drawer's destinations, in their shipped order, with
                // the real drawer's own icons.
                ImportDrawerRow(R.string.history, Icons.Default.History)
                ImportDrawerRow(R.string.sessions, Icons.Default.DateRange)
                ImportDrawerRow(R.string.stats, Icons.Default.QueryStats)
                ImportDrawerRow(R.string.bookmarks, Icons.Default.Bookmark)
                ImportDrawerRow(R.string.tags_screen_title, Icons.Default.Sell)
                ImportDrawerRow(R.string.search, Icons.Default.Search)
                ImportDrawerRow(R.string.passages, Icons.AutoMirrored.Filled.Notes)
                ImportDrawerRow(R.string.settings, Icons.Default.Settings)
                ImportDrawerRow(R.string.ai_schemas, Icons.AutoMirrored.Filled.Notes)
                HorizontalDivider()
                ImportDrawerRow(
                    R.string.demo_import_preview_library_paper_name,
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                )
                Spacer(Modifier.weight(1f))
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_IMPORT_DRAWER)
                    ) {
                        Icon(
                            Icons.Default.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.import_questions))
                    }
                }
            }
        }
        // Scrim over the rest of the library.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
        )
    }
}

@Composable
private fun ImportDrawerRow(@StringRes labelRes: Int, icon: ImageVector) {
    Row(
        // The real drawer's rows are 48dp tall and its list scrolls. Drawn
        // tighter here, so every destination fits the stage at once and the
        // Import action below them stays on screen with no scroll.
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The import preview screen, laid out like the real Import screen. */
@Composable
private fun ImportPreviewFakeScreen(
    pane: PreviewPane,
    importing: Boolean,
    targets: DemoTargets
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like the real Import screen's TopAppBar.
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
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.import_questions),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HorizontalDivider()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            when (pane) {
                // The form half: the paper details the learner can still edit.
                PreviewPane.FORM -> {
                    Text(
                        text = stringResource(R.string.paper_details),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = stringResource(R.string.demo_import_preview_paper_name),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.paper_title)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = stringResource(R.string.demo_import_preview_description),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.description_optional)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = "30",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.duration_min)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = "0.25",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.negative_marking)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = stringResource(R.string.demo_import_preview_category_name),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.category_name_for_all_questions)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.weight(1f))

                    // A large bank previews its first rows only; the whole file
                    // still imports.
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.import_large_bank_notice, 20, 240),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {},
                        enabled = !importing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_IMPORT)
                    ) {
                        Text(
                            text = if (importing) {
                                stringResource(R.string.demo_import_preview_button_importing)
                            } else {
                                // The real button's label shape, as a plural:
                                // one new question reads "Import 1 new question".
                                pluralStringResource(
                                    R.plurals.demo_import_preview_button_label,
                                    PREVIEW_NEW_QUESTIONS,
                                    PREVIEW_NEW_QUESTIONS
                                )
                            }
                        )
                    }
                }

                // The rows half: the counts, the badges and every option of the
                // sample questions, with the real tick and circle marks.
                PreviewPane.ROWS -> {
                    Text(
                        text = pluralStringResource(R.plurals.import_preview_new_count, 1, 1),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    PreviewRow(
                        label = stringResource(R.string.demo_import_preview_question_new),
                        options = listOf(
                            R.string.demo_import_preview_option_new_a,
                            R.string.demo_import_preview_option_new_b,
                            R.string.demo_import_preview_option_new_c,
                            R.string.demo_import_preview_option_new_d
                        ),
                        correctIndex = 0,
                        badges = emptyList(),
                        dimmed = false
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.import_preview_duplicate_count, 1),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.matched_by_question_text_options),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    PreviewRow(
                        label = stringResource(R.string.demo_import_preview_question_duplicate),
                        options = listOf(
                            R.string.demo_import_preview_option_duplicate_a,
                            R.string.demo_import_preview_option_duplicate_b,
                            R.string.demo_import_preview_option_duplicate_c,
                            R.string.demo_import_preview_option_duplicate_d
                        ),
                        correctIndex = 0,
                        badges = listOf(
                            R.string.r2_import_badge_flashcard,
                            R.string.r2_import_badge_duplicate
                        ),
                        dimmed = true
                    )

                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {},
                        enabled = !importing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_IMPORT)
                    ) {
                        Text(
                            text = if (importing) {
                                stringResource(R.string.demo_import_preview_button_importing)
                            } else {
                                // The real button's label shape, as a plural:
                                // one new question reads "Import 1 new question".
                                pluralStringResource(
                                    R.plurals.demo_import_preview_button_label,
                                    PREVIEW_NEW_QUESTIONS,
                                    PREVIEW_NEW_QUESTIONS
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

/** The completion report shown after the import finishes. */
@Composable
private fun ReportOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.import_complete),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = pluralStringResource(R.plurals.followup_import_new_questions, 1, 1),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.followup_import_duplicate_questions, 1, 1),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                // The follow-up actions the real report offers for a paper it
                // can name, then the single OK action.
                listOf(
                    R.string.of_study_now,
                    R.string.of_take_test,
                    R.string.of_open_paper
                ).forEach { actionRes ->
                    TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(actionRes))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}

/**
 * One question row in the preview, with its badges and every option listed the
 * way the real row lists them: a tick on the correct option, a circle on the
 * rest. The Delete and Edit actions are 48 dp boxes, as the real IconButtons.
 */
@Composable
private fun PreviewRow(
    label: String,
    options: List<Int>,
    correctIndex: Int,
    badges: List<Int>,
    dimmed: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (dimmed) 0.55f else 1f),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (badges.isNotEmpty()) {
                    badges.forEach { badge ->
                        Text(
                            text = stringResource(badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.remove_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            options.forEachIndexed { index, optionRes ->
                val isCorrect = index == correctIndex
                Row(modifier = Modifier.padding(vertical = 1.dp)) {
                    Text(
                        text = if (isCorrect) "✓" else "○",
                        color = if (isCorrect) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.width(18.dp),
                        fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        text = stringResource(optionRes),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}