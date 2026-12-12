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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LinkOff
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The menu button on the Library top bar. */
private const val TARGET_MENU = "menu"

/** The Passages row in the Library drawer. */
private const val TARGET_PASSAGES_DRAWER = "passages-drawer"

/** The "Show questions" control on a passage card. */
private const val TARGET_SHOW_QUESTIONS = "show-questions"

/** The add-passage FAB on the Passages screen. */
private const val TARGET_ADD_PASSAGE = "add-passage"

/**
 * Passages manager, played as a small scene a script loops through.
 *
 * A passage keeps a group of questions together. The scene shows the real
 * path: it starts on the Library screen, opens the drawer menu and taps
 * Passages to reach the Passages manager, expands a passage to see its member
 * questions, then taps + to open the New passage editor.
 *
 * The final frame leaves the New passage editor open, so a parked stage still
 * shows the end of the flow.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun PassagesManagerDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var drawerOpen by remember { mutableStateOf(false) }
    var showPassagesScreen by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showNewPassage by remember { mutableStateOf(false) }
    val drawerScroll = remember { DemoScroll() }
    val listScroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the New passage editor is open.
            drawerOpen = false
            showPassagesScreen = true
            expanded = true
            showNewPassage = true
            finger.hide()
        },
        script = {
            drawerOpen = false
            showPassagesScreen = false
            expanded = false
            showNewPassage = false
            drawerScroll.state.animateScrollTo(0)
            listScroll.state.animateScrollTo(0)
            finger.hide()
            delay(700)
            // 1. Open the menu on the Library screen.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            drawerOpen = true
            delay(900)
            // 2. Scroll the drawer's Passages row (seventh of its nine
            // destinations) into view and tap it.
            drawerScroll.scrollToTarget(targets, TARGET_PASSAGES_DRAWER)
            delay(200)
            finger.moveTo(targets.center(TARGET_PASSAGES_DRAWER))
            finger.tap()
            drawerOpen = false
            showPassagesScreen = true
            finger.hide()
            delay(700)
            // 3. Scroll the passage card's Show-questions control into view
            // and expand the passage to see its member questions.
            listScroll.scrollToTarget(targets, TARGET_SHOW_QUESTIONS)
            finger.show(targets.center(TARGET_SHOW_QUESTIONS) + Offset(0f, 100f))
            finger.moveTo(targets.center(TARGET_SHOW_QUESTIONS))
            finger.tap()
            expanded = true
            delay(1100)
            // 4. Tap + to add a new passage.
            finger.moveTo(targets.center(TARGET_ADD_PASSAGE))
            finger.tap()
            showNewPassage = true
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when {
            showNewPassage -> NewPassageEditorFrame(modifier = Modifier.fillMaxSize())
            showPassagesScreen -> PassagesListFrame(
                expanded = expanded,
                targets = targets,
                scroll = listScroll,
                modifier = Modifier.fillMaxSize()
            )
            else -> LibraryFrame(
                drawerOpen = drawerOpen,
                targets = targets,
                drawerScroll = drawerScroll,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** The Library home screen, with the drawer optionally open. */
@Composable
private fun LibraryFrame(
    drawerOpen: Boolean,
    targets: DemoTargets,
    drawerScroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    val libraryScroll = remember { DemoScroll() }
    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top app bar: menu, title, search.
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // The real Library bar's overflow, not a Search action: Search
                    // lives inside the drawer.
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_more_actions)
                        )
                    }
                }
            }
            HorizontalDivider()

            // A couple of paper cards in the Library list's scrolling
            // viewport, like the real Library LazyColumn, with the real
            // 16dp content padding and the 88dp bottom padding that keeps
            // the add-paper FAB from covering a row.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(libraryScroll)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 88.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryPaperCard(
                    titleRes = R.string.demo_passages_manager_library_paper_title,
                    questionCount = 3,
                    minutes = 10,
                    negative = 1
                )
                LibraryPaperCard(
                    titleRes = R.string.demo_passages_manager_library_paper_title_two,
                    questionCount = 2,
                    minutes = 5,
                    negative = 0
                )
            }
        }

        // The new-paper FAB the Library home carries, like the real screen.
        FloatingActionButton(
            onClick = {},
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.new_paper)
            )
        }

        // Drawer overlay, like the real Library drawer.
        if (drawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.72f),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.menu),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    HorizontalDivider()
                    // All nine destinations in the real drawer order
                    // (LibraryDrawer), in the drawer's own scrolling list:
                    // Passages is the seventh row, below the fold until the
                    // script scrolls to it.
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .viewport(drawerScroll)
                    ) {
                        DrawerRow(
                            icon = { Icon(Icons.Default.History, contentDescription = null) },
                            label = stringResource(R.string.history)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            label = stringResource(R.string.sessions)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.QueryStats, contentDescription = null) },
                            label = stringResource(R.string.stats)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                            label = stringResource(R.string.bookmarks)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.Sell, contentDescription = null) },
                            label = stringResource(R.string.tags_screen_title)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.Search, contentDescription = null) },
                            label = stringResource(R.string.search)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                            label = stringResource(R.string.passages),
                            modifier = Modifier.demoTarget(targets, TARGET_PASSAGES_DRAWER)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = stringResource(R.string.settings)
                        )
                        DrawerRow(
                            icon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                            label = stringResource(R.string.ai_schemas)
                        )
                    }
                }
            }
        }
    }
}

/**
 * A Library paper card shaped like the real one: the paper's own title and
 * its summary line (questions, plus minutes and negative marking only when
 * non-zero, exactly as the real summary omits zero segments) in a column,
 * the two category actions at the right of that title row, and Study alone
 * on its own full-width row. The real card's second action row (Test,
 * Browse, export and the rest) is trimmed in this excerpt, as the scene's
 * cards already were.
 */
@Composable
private fun LibraryPaperCard(
    @StringRes titleRes: Int,
    questionCount: Int,
    minutes: Int,
    negative: Int,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The title row, as the real card draws it: the title and summary
            // in a weighted column, the Show and Manage actions at its right.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    // The paper's own summary, in the real card's own format:
                    // zero minutes and zero negative marking are omitted
                    // entirely, never drawn as "0 min" / "-0 neg".
                    Text(
                        text = buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    questionCount,
                                    questionCount
                                )
                            )
                            if (minutes > 0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_minutes, minutes))
                            }
                            if (negative > 0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_negative, negative))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // The card's two icon actions, drawn as stand-ins: the finger
                // is theatre, so a focusable button that does nothing reads
                // as broken.
                DrawnRowAction(Icons.Default.Visibility, R.string.show_categories)
                DrawnRowAction(Icons.Default.Tune, R.string.manage)
            }
            Spacer(Modifier.height(8.dp))
            // Study alone on its own full-width row, as the real card draws it.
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
        }
    }
}

/** One row in the Library drawer menu. */
@Composable
private fun DrawerRow(
    icon: @Composable () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The Passages manager screen: scope trigger, passage card, and add FAB. */
@Composable
private fun PassagesListFrame(
    expanded: Boolean,
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top app bar: back + title.
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                    Text(
                        text = stringResource(R.string.passages),
                        style = MaterialTheme.typography.titleLarge,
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
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                // The scope trigger the real Passages screen draws: the shared
                // filled Button, not a pill of the scene's own.
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.search_filter_all_papers),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                // The passage list (card and its expanded members) scrolls
                // in the viewport under the fixed scope trigger, as the
                // real Passages LazyColumn does.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .viewport(scroll)
                ) {
                    PassageCard(
                        expanded = expanded,
                        targets = targets,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // The add-passage FAB, like the real Passages screen.
        FloatingActionButton(
            onClick = {},
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .demoTarget(targets, TARGET_ADD_PASSAGE)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.new_passage)
            )
        }
    }
}

/** One passage card, mirroring the real Passages screen row. */
@Composable
private fun PassageCard(
    expanded: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val memberCount = 2
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_passages_manager_passage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_passages_manager_library_paper_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.passage_member_count, memberCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                DrawnRowAction(Icons.Default.Edit, R.string.edit_passage)
                DrawnRowAction(Icons.Default.Delete, R.string.delete_passage)
            }
            Text(
                text = stringResource(R.string.demo_passages_manager_passage_preview),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_SHOW_QUESTIONS)
            ) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.hide_passage_questions
                        else R.string.show_passage_questions,
                        memberCount
                    ),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (expanded) {
                HorizontalDivider()
                MemberRow(
                    index = 1,
                    text = stringResource(R.string.demo_passages_manager_member_one),
                    modifier = Modifier.fillMaxWidth()
                )
                MemberRow(
                    index = 2,
                    text = stringResource(R.string.demo_passages_manager_member_two),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** A member question row, like the real Passages screen member list. */
@Composable
private fun MemberRow(index: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.editor_index, index),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // The real row's unassign action, named with the real string.
        Box(
            modifier = Modifier.padding(start = 8.dp).size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.LinkOff,
                contentDescription = stringResource(R.string.passage_unassign_member),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * The real editor's category picker: menu-anchored with no trailing icon,
 * seeded with the first category (the real form's effective category falls
 * back to the first category and a new form is seeded with the scoped
 * paper's first category), so it reads that category's title here — never
 * the "Select category" placeholder while papers are loaded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickerField() {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = stringResource(R.string.demo_passages_manager_editor_category),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.demo_passages_manager_editor_category)) },
                onClick = { expanded = false }
            )
        }
    }
}

/** The New passage editor, like the real full-screen editor. */
@Composable
private fun NewPassageEditorFrame(modifier: Modifier = Modifier) {
    val scroll = remember { DemoScroll() }
    Column(modifier = modifier.fillMaxSize()) {
        // Top app bar: Cancel, title, Save - like the real editor.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                Text(
                    text = stringResource(R.string.new_passage),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                TextButton(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.save))
                }
            }
        }
        HorizontalDivider()

        // The editor body scrolls under the fixed top bar, as the real
        // editor's verticalScroll body does.
        Column(
            modifier = Modifier
                .weight(1f)
                .viewport(scroll)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                label = { Text(stringResource(R.string.passage_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                readOnly = true
            )
            // The seeded category picker (see CategoryPickerField).
            CategoryPickerField()
            // The picture row, exactly as the real editor draws it above the
            // block editor: its label, then a wrap-content Pick button (not
            // a full-width one) while no picture is chosen.
            Text(
                text = stringResource(R.string.passage_image),
                style = MaterialTheme.typography.labelMedium
            )
            OutlinedButton(onClick = {}) {
                Text(stringResource(R.string.pick))
            }
            // A brand-new form opens empty: no blocks yet, just the real
            // Add-block control blocks are added from, drawing the real
            // editor's own add_block copy directly.
            OutlinedButton(onClick = {}) {
                Text(stringResource(R.string.add_block))
            }
            // The live preview the real editor draws under the block editor.
            // It renders the form's own elements — empty for a new passage —
            // so the preview card is empty here, never sample text.
            Text(
                text = stringResource(R.string.preview),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(12.dp))
            }
        }
    }
}
